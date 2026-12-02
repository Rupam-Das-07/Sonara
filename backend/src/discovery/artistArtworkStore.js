'use strict';

/**
 * artistArtworkStore.js — Persistent, Identity-Safe Artist Artwork Store.
 *
 * Persists canonical YouTube Music channel browseId -> verified Google CDN
 * portrait URL mappings to `backend/data/artist_artwork_cache.json` (or an
 * injected `storePath` for isolated tests).
 *
 * Guarantees:
 *   - Only valid canonical UC... browseIds (`BROWSE_ID_RE`) are persisted.
 *   - Only trusted HTTPS Google image URLs (`googleusercontent.com` / `ggpht.com`) are persisted.
 *   - Name-only lookups and negative misses are never persisted.
 *   - Bounded LRU eviction prevents unbounded disk/memory growth.
 *   - Debounced, serialized atomic writes (`.tmp` + `rename`) prevent corruption.
 */

const fs = require('node:fs/promises');
const path = require('node:path');
const logger = require('../utils/logger');
const { BROWSE_ID_RE } = require('./artistIdentity');

const DEFAULT_STORE_PATH = path.join(__dirname, '../../data/artist_artwork_cache.json');
const DEFAULT_MAX_SIZE = 2000;
const DEFAULT_TTL_MS = 7 * 24 * 60 * 60 * 1000; // 7 days
const DEFAULT_FLUSH_INTERVAL_MS = 30_000;

function isTrustedArtworkUrl(value) {
  if (typeof value !== 'string' || !value) return false;
  try {
    const parsed = new URL(value);
    const authority = value.trim().match(/^[a-z][a-z\d+.-]*:\/\/([^/?#]*)/i)?.[1] || '';
    const hostPort = authority.slice(authority.lastIndexOf('@') + 1);
    if (parsed.protocol !== 'https:' || parsed.username || parsed.password || parsed.port || hostPort.includes(':')) {
      return false;
    }
    const host = parsed.hostname.toLowerCase();
    return ['googleusercontent.com', 'ggpht.com'].some((suffix) => host === suffix || host.endsWith(`.${suffix}`));
  } catch {
    return false;
  }
}

class ArtistArtworkStore {
  /**
   * @param {object} [options]
   * @param {string|null} [options.storePath] - Explicit path; null disables disk I/O unless env is set.
   * @param {number} [options.maxSize=2000]
   * @param {number} [options.ttlMs=604800000]
   * @param {number} [options.flushIntervalMs=30000]
   */
  constructor(options = {}) {
    const hasExplicitPath = Object.prototype.hasOwnProperty.call(options, 'storePath');
    const isTestRunner = Boolean(process.env.NODE_TEST_CONTEXT) || process.env.NODE_ENV === 'test';
    const envPath = process.env.ARTIST_ARTWORK_CACHE_PATH || null;

    if (hasExplicitPath) {
      this._storePath = options.storePath;
    } else if (envPath) {
      this._storePath = envPath;
    } else {
      this._storePath = isTestRunner ? null : DEFAULT_STORE_PATH;
    }

    this._maxSize = Number.isInteger(options.maxSize) && options.maxSize > 0 ? options.maxSize : DEFAULT_MAX_SIZE;
    this._ttlMs = Number.isFinite(options.ttlMs) && options.ttlMs > 0 ? options.ttlMs : DEFAULT_TTL_MS;
    this._flushIntervalMs = Number.isFinite(options.flushIntervalMs) && options.flushIntervalMs > 0
      ? options.flushIntervalMs
      : DEFAULT_FLUSH_INTERVAL_MS;

    this._entries = new Map();
    this._dirty = false;
    this._flushTimer = null;
    this._writeQueue = Promise.resolve();
    this._seq = 0;
    this._ready = this._load();
  }

  async _load() {
    if (!this._storePath) {
      return;
    }
    try {
      const raw = await fs.readFile(this._storePath, 'utf8');
      const parsed = JSON.parse(raw);
      if (!parsed || typeof parsed !== 'object' || Array.isArray(parsed)) {
        logger.warn('[artistArtworkStore] Ignoring non-object artwork cache file; starting fresh.');
        return;
      }
      for (const [browseId, entry] of Object.entries(parsed)) {
        if (!BROWSE_ID_RE.test(browseId)) continue;
        if (!entry || typeof entry !== 'object' || Array.isArray(entry)) continue;
        if (!isTrustedArtworkUrl(entry.imageUrl)) continue;
        const expiresAt = Number(entry.expiresAt);
        const updatedAt = Number(entry.updatedAt);
        if (!Number.isFinite(expiresAt) || expiresAt <= 0) continue;

        this._entries.set(browseId, {
          browseId,
          imageUrl: entry.imageUrl,
          updatedAt: Number.isFinite(updatedAt) && updatedAt > 0 ? updatedAt : Date.now(),
          expiresAt,
          source: typeof entry.source === 'string' && entry.source ? entry.source : 'ytmusic',
        });
      }
      this._evictOverflow();
      logger.info(`[artistArtworkStore] Loaded ${this._entries.size} artist artwork entries from disk.`);
    } catch (err) {
      if (err.code === 'ENOENT') {
        logger.info('[artistArtworkStore] No existing artist_artwork_cache.json — starting fresh.');
      } else {
        logger.warn(`[artistArtworkStore] Failed to load artwork cache (${err.message}); starting fresh.`);
      }
    } finally {
      this._scheduleFlush();
    }
  }

  ready() {
    return this._ready;
  }

  /**
   * Returns stored entry (`{ browseId, imageUrl, updatedAt, expiresAt, source }`) or undefined.
   * Updates LRU recency on access. Returns stale entries too so callers can apply SWR.
   */
  get(browseId) {
    if (typeof browseId !== 'string' || !BROWSE_ID_RE.test(browseId)) return undefined;
    const entry = this._entries.get(browseId);
    if (!entry) return undefined;
    // Touch for LRU recency without marking disk dirty.
    this._entries.delete(browseId);
    this._entries.set(browseId, entry);
    return entry;
  }

  /**
   * Stores a verified canonical browseId -> imageUrl mapping.
   * Rejects invalid IDs, null/empty values, or untrusted URLs.
   *
   * @returns {boolean} true if stored
   */
  set(browseId, imageUrl, { ttlMs = this._ttlMs, source = 'ytmusic' } = {}) {
    if (typeof browseId !== 'string' || !BROWSE_ID_RE.test(browseId)) return false;
    if (!isTrustedArtworkUrl(imageUrl)) return false;
    const effectiveTtl = Number.isFinite(ttlMs) && ttlMs > 0 ? ttlMs : this._ttlMs;
    const now = Date.now();
    const record = {
      browseId,
      imageUrl,
      updatedAt: now,
      expiresAt: now + effectiveTtl,
      source: typeof source === 'string' && source ? source : 'ytmusic',
    };
    this._entries.delete(browseId);
    this._entries.set(browseId, record);
    this._evictOverflow();
    this._dirty = true;
    return true;
  }

  /**
   * Opportunistically warms an entry only if no fresh entry already exists.
   *
   * @returns {boolean} true if warmed
   */
  warm(browseId, imageUrl, options = {}) {
    if (typeof browseId !== 'string' || !BROWSE_ID_RE.test(browseId)) return false;
    if (!isTrustedArtworkUrl(imageUrl)) return false;
    const existing = this._entries.get(browseId);
    if (existing && existing.expiresAt > Date.now() && existing.imageUrl === imageUrl) {
      return false;
    }
    if (existing && existing.expiresAt > Date.now()) {
      return false;
    }
    return this.set(browseId, imageUrl, options);
  }

  has(browseId) {
    return typeof browseId === 'string' && BROWSE_ID_RE.test(browseId) && this._entries.has(browseId);
  }

  size() {
    return this._entries.size;
  }

  keys() {
    return Array.from(this._entries.keys());
  }

  clear() {
    this._entries.clear();
    this._dirty = false;
  }

  _evictOverflow() {
    while (this._entries.size > this._maxSize) {
      const oldestKey = this._entries.keys().next().value;
      this._entries.delete(oldestKey);
    }
  }

  _scheduleFlush() {
    if (!this._storePath || this._flushTimer) return;
    this._flushTimer = setInterval(() => {
      this._flush().catch(() => {});
    }, this._flushIntervalMs);
    if (this._flushTimer.unref) this._flushTimer.unref();
  }

  _flush() {
    const run = this._writeQueue.then(() => this._performFlush());
    this._writeQueue = run.catch(() => {});
    return run;
  }

  async _performFlush() {
    if (!this._storePath || !this._dirty) return;
    this._dirty = false;

    const payload = {};
    for (const [browseId, entry] of this._entries.entries()) {
      payload[browseId] = entry;
    }

    const dir = path.dirname(this._storePath);
    const tmpPath = `${this._storePath}.${process.pid}.${++this._seq}.tmp`;
    try {
      await fs.mkdir(dir, { recursive: true });
      await fs.writeFile(tmpPath, JSON.stringify(payload, null, 2), 'utf8');
      await fs.rename(tmpPath, this._storePath);
    } catch (err) {
      this._dirty = true;
      logger.warn(`[artistArtworkStore] Flush failed (${err.message})`);
      try {
        await fs.unlink(tmpPath);
      } catch {
        // Ignore cleanup failure for non-existent temp file.
      }
      throw err;
    }
  }

  async forceFlush() {
    await this._ready;
    if (!this._storePath) return;
    return this._flush();
  }

  close() {
    if (this._flushTimer) {
      clearInterval(this._flushTimer);
      this._flushTimer = null;
    }
  }
}

const artistArtworkStore = new ArtistArtworkStore();

module.exports = {
  ArtistArtworkStore,
  artistArtworkStore,
  DEFAULT_STORE_PATH,
  DEFAULT_MAX_SIZE,
  DEFAULT_TTL_MS,
  isTrustedArtworkUrl,
};
