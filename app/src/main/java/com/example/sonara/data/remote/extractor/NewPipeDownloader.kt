package com.example.sonara.data.remote.extractor

import org.schabi.newpipe.extractor.downloader.Downloader
import org.schabi.newpipe.extractor.downloader.Request
import org.schabi.newpipe.extractor.downloader.Response
import java.net.HttpURLConnection
import java.net.URL
import java.util.Locale

/**
 * Small NewPipe Downloader backed by the JDK HTTP stack already used by Sonara's backend client.
 * It returns HTTP failures as NewPipe responses and lets transport failures propagate as IO errors.
 */
class NewPipeDownloader(
    private val connectTimeoutMs: Int = DEFAULT_CONNECT_TIMEOUT_MS,
    private val readTimeoutMs: Int = DEFAULT_READ_TIMEOUT_MS,
    private val connectionFactory: (String) -> HttpURLConnection = { url ->
        URL(url).openConnection() as HttpURLConnection
    },
    val soundcloudMetadata: SoundcloudMetadataCache = SoundcloudMetadataCache()
) : Downloader() {

    override fun execute(request: Request): Response {
        var connection: HttpURLConnection? = null
        return try {
            val urlString = request.url()
            // The active fetch scope claims this exact request revision before any response arrives.
            val metadataRevision = if (SoundcloudMetadataCache.isMetadataUrl(urlString)) {
                soundcloudMetadata.beginRequest()
            } else null
            val host = runCatching { URL(urlString).host }.getOrNull()
            val hasCallerUserAgent = request.headers().keys.any {
                it.equals(HEADER_USER_AGENT, ignoreCase = true)
            }

            connection = connectionFactory(urlString).apply {
                requestMethod = request.httpMethod()
                connectTimeout = connectTimeoutMs
                readTimeout = readTimeoutMs
                instanceFollowRedirects = true
                doInput = true

                // Preserve all caller-provided headers with their original names and values
                request.headers().forEach { (name, values) ->
                    values.forEach { value -> setRequestProperty(name, value) }
                }

                // If targeting approved SoundCloud or YouTube/GoogleVideo domains and caller did not provide
                // a User-Agent, supply a stable desktop browser User-Agent so providers do not reject
                // mobile/Dalvik User-Agents.
                if (!hasCallerUserAgent && (isSoundcloudHost(host) || isYoutubeOrGooglevideoHost(host))) {
                    setRequestProperty(HEADER_USER_AGENT, DEFAULT_BROWSER_USER_AGENT)
                }
            }

            val requestBody = request.dataToSend()
            if (requestBody != null) {
                connection.doOutput = true
                connection.outputStream.use { it.write(requestBody) }
            }

            val responseCode = connection.responseCode
            val responseBody = when {
                request.httpMethod().equals("HEAD", ignoreCase = true) -> ""
                responseCode >= HttpURLConnection.HTTP_BAD_REQUEST ->
                    connection.errorStream?.bufferedReader(Charsets.UTF_8)?.use { it.readText() }
                        .orEmpty()
                else -> connection.inputStream.bufferedReader(Charsets.UTF_8).use { it.readText() }
            }

            val responseUrl = connection.url.toString()
            if (metadataRevision != null) {
                soundcloudMetadata.capture(metadataRevision, urlString, responseUrl, responseCode, responseBody)
            }

            Response(
                responseCode,
                connection.responseMessage.orEmpty(),
                connection.headerFields.entries
                    .mapNotNull { (name, values) ->
                        if (name != null && values != null) name to values else null
                    }
                    .toMap(),
                responseBody,
                responseUrl
            )
        } finally {
            connection?.disconnect()
        }
    }

    companion object {
        const val DEFAULT_CONNECT_TIMEOUT_MS = 15_000
        const val DEFAULT_READ_TIMEOUT_MS = 30_000

        const val HEADER_USER_AGENT = "User-Agent"

        /**
         * Stable desktop browser User-Agent used for SoundCloud, YouTube, and GoogleVideo requests.
         * Prevents providers from returning HTTP 307 redirects or bot verification blocks.
         */
        const val DEFAULT_BROWSER_USER_AGENT =
            "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/120.0.0.0 Safari/537.36"

        const val SOUNDCLOUD_DESKTOP_USER_AGENT = DEFAULT_BROWSER_USER_AGENT

        /**
         * Case-insensitive, boundary-safe host matcher for approved YouTube and GoogleVideo domains.
         * Matches youtube.com, youtu.be, googlevideo.com, ytimg.com, and legitimate subdomains,
         * while rejecting lookalikes.
         */
        fun isYoutubeOrGooglevideoHost(host: String?): Boolean {
            if (host.isNullOrBlank()) return false
            val normalized = host.lowercase(Locale.ROOT)
            return normalized == "youtube.com" ||
                normalized.endsWith(".youtube.com") ||
                normalized == "youtu.be" ||
                normalized.endsWith(".youtu.be") ||
                normalized == "googlevideo.com" ||
                normalized.endsWith(".googlevideo.com") ||
                normalized == "ytimg.com" ||
                normalized.endsWith(".ytimg.com")
        }

        /**
         * Case-insensitive, boundary-safe host matcher for approved SoundCloud domains.
         * Matches soundcloud.com, sndcdn.com, and legitimate subdomains (e.g., api-v2.soundcloud.com,
         * a-v2.sndcdn.com), while rejecting lookalikes (e.g., not-soundcloud.com, soundcloud.com.evil.org).
         */
        fun isSoundcloudHost(host: String?): Boolean {
            if (host.isNullOrBlank()) return false
            val normalized = host.lowercase(Locale.ROOT)
            return normalized == "soundcloud.com" ||
                normalized.endsWith(".soundcloud.com") ||
                normalized == "sndcdn.com" ||
                normalized.endsWith(".sndcdn.com")
        }
    }
}
