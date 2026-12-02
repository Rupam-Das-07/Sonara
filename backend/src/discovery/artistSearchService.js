'use strict';

/**
 * artistSearchService.js — Dedicated YTMusic artist search for Manual Featured Artists picker.
 *
 * Queries Python YTMusic (/api/artists/search), normalizes and validates query inputs,
 * enforces browseId + performer filters, deduplicates by exact channel ID, upgrades/sanitizes Google CDN artwork URLs, and caches cleanly.
 */

const config = require('../config/env');
const BoundedCache = require('../utils/BoundedCache');
const logger = require('../utils/logger');
const { nameKey } = require('./artistIdentity');
const { artistArtworkStore } = require('./artistArtworkStore');
const {
  extractCandidateImage,
  ENTITY_BLACKLIST,
  FAN_PARODY_RE,
  BROWSE_ID_RE,
} = require('./featuredArtistsService');

const ARTIST_SEARCH_TTL_MS = 15 * 60 * 1000;
const ARTIST_SEARCH_CACHE_MAX = 500;
const MAX_QUERY_LENGTH = 120;

const _artistSearchCache = new BoundedCache({
  maxSize: ARTIST_SEARCH_CACHE_MAX,
  ttlMs: ARTIST_SEARCH_TTL_MS,
});
const _inFlightSearches = new Map();

class ArtistSearchQueryError extends Error {
  constructor(message) {
    super(message);
    this.name = 'ArtistSearchQueryError';
    this.statusCode = 400;
    this.code = 'INVALID_QUERY';
  }
}

class ArtistSearchUpstreamError extends Error {
  constructor(message, statusCode = 502) {
    super(message);
    this.name = 'ArtistSearchUpstreamError';
    this.statusCode = statusCode;
    this.code = statusCode === 504 ? 'UPSTREAM_TIMEOUT' : 'UPSTREAM_ERROR';
  }
}

/**
 * Validates and normalizes an artist search query.
 * Rejects non-strings, empty/whitespace strings, control/surrogate chars, or overly long input.
 */
function validateSearchQuery(rawQuery) {
  if (typeof rawQuery !== 'string') {
    throw new ArtistSearchQueryError('Search query is required');
  }
  for (const ch of rawQuery) {
    if (/[\p{Cc}\p{Cs}]/u.test(ch) && ch !== '\t' && ch !== ' ') {
      throw new ArtistSearchQueryError('Search query contains unsupported characters');
    }
  }
  const trimmed = rawQuery.normalize('NFC').replace(/\s+/g, ' ').trim();
  if (!trimmed) {
    throw new ArtistSearchQueryError('Search query cannot be blank');
  }
  if (trimmed.length > MAX_QUERY_LENGTH) {
    throw new ArtistSearchQueryError(`Search query cannot exceed ${MAX_QUERY_LENGTH} characters`);
  }
  if (!/[\p{L}\p{N}]/u.test(trimmed)) {
    throw new ArtistSearchQueryError('Search query must include letters or numbers');
  }
  return trimmed;
}

/**
 * Normalizes, filters, and deduplicates raw Python artist search results.
 */
function normalizeArtistResults(rawArtists) {
  if (!Array.isArray(rawArtists)) {
    throw new ArtistSearchUpstreamError('Artist provider response requires an artists array');
  }

  const results = [];
  const seenBrowseIds = new Set();
  let hasValidIdentity = false;

  for (const item of rawArtists) {
    if (!item || typeof item !== 'object') continue;

    const browseId = typeof item.browseId === 'string' ? item.browseId : '';
    if (!BROWSE_ID_RE.test(browseId)) continue;

    const rawName = item.name ?? item.artist ?? item.title;
    if (nameKey(rawName) === null) continue;
    hasValidIdentity = true;
    const cleanName = rawName.normalize('NFC').replace(/\s+/g, ' ').trim();

    if (ENTITY_BLACKLIST.has(cleanName.toLowerCase())) continue;
    if (FAN_PARODY_RE.test(cleanName)) continue;

    if (seenBrowseIds.has(browseId)) continue;

    seenBrowseIds.add(browseId);

    const imageUrl = extractCandidateImage(item);
    if (imageUrl) {
      artistArtworkStore.warm(browseId, imageUrl, { source: 'ytmusic_search' });
    }

    results.push({
      id: browseId,
      browseId,
      name: cleanName,
      genre: '',
      imageUrl,
    });
  }

  if (rawArtists.length > 0 && !hasValidIdentity) {
    throw new ArtistSearchUpstreamError('Artist provider returned no valid artist records');
  }
  return results;
}

/**
 * Searches artists via Python YTMusic endpoint with caching and stampede coalescing.
 * Throws [ArtistSearchQueryError] on invalid query and [ArtistSearchUpstreamError] on failure.
 */
function searchArtists(rawQuery) {
  const cleanQuery = validateSearchQuery(rawQuery);
  const cacheKey = `artists:${nameKey(cleanQuery) || cleanQuery.toLowerCase()}`;
  return cachedArtistRequest(cacheKey, async () => ({
    query: cleanQuery,
    artists: await fetchPythonArtists(`/api/artists/search?q=${encodeURIComponent(cleanQuery)}&limit=20`),
  }));
}

// The provider publishes country ranks, not artist language tags. Interleave national charts
// so one large market cannot fill every slot before regional performers are considered.
const CHART_MARKETS = ['IN', 'BD', 'GB', 'LK', 'CA'];
const POPULAR_LIMIT = 40;

function getPopularArtists(revalidateEmpty = false) {
  return cachedArtistRequest('popular:charts', async () => {
    const charts = await Promise.allSettled(CHART_MARKETS.map(country =>
      fetchPythonArtists(`/api/charts/artists?country=${country}`)));
    const ranks = charts.filter(chart => chart.status === 'fulfilled')
      .map(chart => chart.value.filter(artist => artist.imageUrl));
    const artists = [];
    const ids = new Set();
    const maxRank = Math.max(0, ...ranks.map(chart => chart.length));
    for (let rank = 0; rank < maxRank && artists.length < POPULAR_LIMIT; rank++) {
      for (const chart of ranks) {
        const artist = chart[rank];
        if (!artist || ids.has(artist.browseId)) continue;
        artists.push(artist);
        ids.add(artist.browseId);
        if (artists.length === POPULAR_LIMIT) break;
      }
    }
    const failed = charts.find(chart => chart.status === 'rejected');
    if (!artists.length && failed) throw failed.reason;
    return { artists };
  }, revalidateEmpty);
}

async function fetchPythonArtists(path) {
  const timeoutMs = config.searchTimeoutMs || config.ytmusicTimeoutMs || 8000;
  try {
    const res = await fetch(config.pythonYtmusicUrl + path, {
      signal: AbortSignal.timeout(timeoutMs),
      headers: { Accept: 'application/json' },
    });
    if (!res.ok) {
      throw new ArtistSearchUpstreamError('Artist provider unavailable', res.status === 504 ? 504 : 502);
    }
    const payload = await res.json();
    return normalizeArtistResults(payload?.artists);
  } catch (err) {
    if (err instanceof ArtistSearchUpstreamError) throw err;
    const timeout = err?.name === 'TimeoutError' || err?.name === 'AbortError';
    logger.warn('[artistSearchService] Artist provider failed', { error: err?.message });
    throw new ArtistSearchUpstreamError(timeout ? 'Artist request timed out' : 'Artist provider unavailable', timeout ? 504 : 502);
  }
}

async function cachedArtistRequest(cacheKey, load, revalidateEmpty = false) {
  const cached = _artistSearchCache.get(cacheKey);
  if (cached && (!revalidateEmpty || cached.artists.length > 0)) {
    return cached;
  }

  if (_inFlightSearches.has(cacheKey)) {
    return _inFlightSearches.get(cacheKey);
  }

  const flight = load().then(response => {
    _artistSearchCache.set(cacheKey, response);
    return response;
  }).finally(() => _inFlightSearches.delete(cacheKey));
  _inFlightSearches.set(cacheKey, flight);
  return flight;
}

module.exports = {
  searchArtists,
  getPopularArtists,
  validateSearchQuery,
  normalizeArtistResults,
  ArtistSearchQueryError,
  ArtistSearchUpstreamError,
  _clearCache: () => {
    _artistSearchCache.clear();
    _inFlightSearches.clear();
  },
};
