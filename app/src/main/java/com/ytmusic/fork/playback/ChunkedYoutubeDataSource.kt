package com.ytmusic.fork.playback

import android.net.Uri
import android.util.Log
import androidx.annotation.OptIn
import androidx.media3.common.C
import androidx.media3.common.util.UnstableApi
import androidx.media3.datasource.BaseDataSource
import androidx.media3.datasource.DataSource
import androidx.media3.datasource.DataSpec
import java.io.IOException

/**
 * Splits open-ended YouTube googlevideo.com requests into bounded 512 KB range chunks
 * (`&range=start-end`) so YouTube's CDN serves at full burst speed instead of throttling
 * single progressive connections to ~1x realtime bitrate.
 *
 * Non-googlevideo URIs (including local `file://` downloads) pass through untouched.
 */
@OptIn(UnstableApi::class)
class ChunkedYoutubeDataSource(
    private val upstream: DataSource,
    private val chunkSizeBytes: Long = DEFAULT_CHUNK_SIZE
) : BaseDataSource(/* isNetwork = */ true) {

    private var baseSpec: DataSpec? = null
    private var baseUrlWithoutRange: String? = null
    private var isYoutubeStream: Boolean = false
    private var currentPosition: Long = 0L
    private var totalRemaining: Long = C.LENGTH_UNSET.toLong()
    private var knownTotalLength: Long = C.LENGTH_UNSET.toLong()
    private var currentChunkRemaining: Long = 0L
    private var chunkOpen: Boolean = false
    private var opened: Boolean = false

    override fun open(dataSpec: DataSpec): Long {
        baseSpec = dataSpec
        val uri = dataSpec.uri
        val host = uri.host?.lowercase().orEmpty()
        val isHttp = uri.scheme == "http" || uri.scheme == "https"
        val clen = uri.getQueryParameter("clen")?.toLongOrNull()

        isYoutubeStream = isHttp && host.contains("googlevideo.com") && clen != null && clen > 0L

        if (!isYoutubeStream) {
            transferInitializing(dataSpec)
            val len = upstream.open(dataSpec)
            opened = true
            transferStarted(dataSpec)
            return len
        }

        val totalSize = clen!!
        knownTotalLength = totalSize
        currentPosition = dataSpec.position.coerceAtLeast(0L)
        if (currentPosition >= totalSize) {
            opened = true
            return 0L
        }

        totalRemaining = if (dataSpec.length != C.LENGTH_UNSET.toLong()) {
            minOf(dataSpec.length, totalSize - currentPosition)
        } else {
            totalSize - currentPosition
        }

        baseUrlWithoutRange = stripRangeParam(uri.toString())
        transferInitializing(dataSpec)
        openNextChunk()
        opened = true
        transferStarted(dataSpec)
        return totalRemaining
    }

    override fun read(buffer: ByteArray, offset: Int, length: Int): Int {
        if (length == 0) return 0
        if (!isYoutubeStream) {
            val read = upstream.read(buffer, offset, length)
            if (read > 0) bytesTransferred(read)
            return read
        }

        if (totalRemaining == 0L) return C.RESULT_END_OF_INPUT

        while (true) {
            if (!chunkOpen || currentChunkRemaining <= 0L) {
                if (totalRemaining <= 0L) return C.RESULT_END_OF_INPUT
                openNextChunk()
            }

            val toRead = minOf(length.toLong(), currentChunkRemaining, totalRemaining).toInt()
            val bytesRead = upstream.read(buffer, offset, toRead)
            if (bytesRead == C.RESULT_END_OF_INPUT) {
                closeCurrentChunk()
                if (totalRemaining <= 0L || currentPosition >= knownTotalLength) {
                    return C.RESULT_END_OF_INPUT
                }
                // Advance to next chunk if server closed slightly early
                continue
            }
            if (bytesRead > 0) {
                currentPosition += bytesRead
                currentChunkRemaining -= bytesRead
                totalRemaining -= bytesRead
                bytesTransferred(bytesRead)
                return bytesRead
            }
            return bytesRead
        }
    }

    override fun getUri(): Uri? {
        return if (isYoutubeStream) baseSpec?.uri else upstream.uri
    }

    override fun getResponseHeaders(): Map<String, List<String>> {
        return upstream.responseHeaders
    }

    override fun close() {
        closeCurrentChunk()
        if (opened) {
            opened = false
            transferEnded()
        }
        baseSpec = null
        baseUrlWithoutRange = null
    }

    private fun openNextChunk() {
        closeCurrentChunk()
        val spec = baseSpec ?: throw IOException("DataSpec missing")
        val cleanUrl = baseUrlWithoutRange ?: throw IOException("Base URL missing")

        val bytesToFetch = minOf(chunkSizeBytes, totalRemaining, knownTotalLength - currentPosition)
        if (bytesToFetch <= 0L) {
            currentChunkRemaining = 0L
            return
        }

        val start = currentPosition
        val end = start + bytesToFetch - 1L
        val separator = if (cleanUrl.contains("?")) "&" else "?"
        val chunkUrl = "$cleanUrl${separator}range=$start-$end"

        val chunkSpec = DataSpec.Builder()
            .setUri(Uri.parse(chunkUrl))
            .setPosition(0L)
            .setLength(C.LENGTH_UNSET.toLong())
            .setHttpRequestHeaders(spec.httpRequestHeaders)
            .build()

        try {
            val openedLen = upstream.open(chunkSpec)
            chunkOpen = true
            currentChunkRemaining = if (openedLen != C.LENGTH_UNSET.toLong() && openedLen > 0L) {
                minOf(openedLen, bytesToFetch)
            } else {
                bytesToFetch
            }
        } catch (e: IOException) {
            Log.w(TAG, "Chunked range=$start-$end failed (${e.message}), retrying via HTTP Range header")
            // Fallback to standard HTTP Range header if query range fails
            val fallbackSpec = DataSpec.Builder()
                .setUri(Uri.parse(cleanUrl))
                .setPosition(start)
                .setLength(bytesToFetch)
                .setHttpRequestHeaders(spec.httpRequestHeaders)
                .build()
            val openedLen = upstream.open(fallbackSpec)
            chunkOpen = true
            currentChunkRemaining = if (openedLen != C.LENGTH_UNSET.toLong() && openedLen > 0L) {
                minOf(openedLen, bytesToFetch)
            } else {
                bytesToFetch
            }
        }
    }

    private fun closeCurrentChunk() {
        if (chunkOpen) {
            chunkOpen = false
            try {
                upstream.close()
            } catch (_: Exception) {
            }
        }
    }

    class Factory(
        private val upstreamFactory: DataSource.Factory,
        private val chunkSizeBytes: Long = DEFAULT_CHUNK_SIZE
    ) : DataSource.Factory {
        override fun createDataSource(): DataSource {
            return ChunkedYoutubeDataSource(upstreamFactory.createDataSource(), chunkSizeBytes)
        }
    }

    companion object {
        private const val TAG = "ChunkedYTDataSource"
        const val DEFAULT_CHUNK_SIZE = 512L * 1024L // 512 KB chunks bypass googlevideo throttling

        fun stripRangeParam(url: String): String {
            return url
                .replace(Regex("[&?]range=[^&]*"), { match ->
                    if (match.value.startsWith("?")) "?" else ""
                })
                .replace("?&", "?")
                .trimEnd('?', '&')
        }
    }
}
