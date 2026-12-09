package com.ytmusic.fork.playback

import android.content.Context
import android.net.Uri
import androidx.annotation.OptIn
import androidx.media3.common.util.UnstableApi
import androidx.media3.database.StandaloneDatabaseProvider
import androidx.media3.datasource.DataSource
import androidx.media3.datasource.DefaultDataSource
import androidx.media3.datasource.ResolvingDataSource
import androidx.media3.datasource.cache.CacheDataSource
import androidx.media3.datasource.cache.LeastRecentlyUsedCacheEvictor
import androidx.media3.datasource.cache.SimpleCache
import androidx.media3.datasource.okhttp.OkHttpDataSource
import com.ytmusic.fork.data.api.StreamResolver
import okhttp3.OkHttpClient
import java.io.File

@OptIn(UnstableApi::class)
class AudioCacheProvider(
    context: Context,
    okHttpClient: OkHttpClient,
    private val streamResolver: StreamResolver
) {

    private val cacheDir = File(context.cacheDir, "audio_stream_cache_v2").apply {
        mkdirs()
        // Clean up legacy v1 AAC cache once so previously played tracks upgrade cleanly to Opus
        val legacyDir = File(context.cacheDir, "audio_stream_cache")
        if (legacyDir.exists()) {
            legacyDir.deleteRecursively()
        }
    }
    private val databaseProvider = StandaloneDatabaseProvider(context)
    val simpleCache: SimpleCache = SimpleCache(
        cacheDir,
        LeastRecentlyUsedCacheEvictor(MAX_CACHE_BYTES),
        databaseProvider
    )

    private val okHttpFactory = OkHttpDataSource.Factory(okHttpClient)
    private val defaultUpstreamFactory = DefaultDataSource.Factory(context, okHttpFactory)
    private val chunkedUpstreamFactory = ChunkedYoutubeDataSource.Factory(
        upstreamFactory = defaultUpstreamFactory,
        chunkSizeBytes = ChunkedYoutubeDataSource.DEFAULT_CHUNK_SIZE
    )

    private val resolvingUpstreamFactory = ResolvingDataSource.Factory(chunkedUpstreamFactory) { dataSpec ->
        val uri = dataSpec.uri
        if (uri.scheme == YTM_SCHEME) {
            val videoId = uri.lastPathSegment?.takeIf { it.isNotBlank() }
                ?: uri.host?.takeIf { it.isNotBlank() }
                ?: throw IllegalArgumentException("Missing videoId in URI: $uri")
            val resolved = streamResolver.resolveBlocking(videoId)
            val headers = if (resolved.isLocalFile) {
                emptyMap()
            } else {
                mapOf("User-Agent" to resolved.userAgent)
            }
            dataSpec.buildUpon()
                .setUri(Uri.parse(resolved.url))
                .setHttpRequestHeaders(headers)
                .build()
        } else {
            dataSpec
        }
    }

    val mediaDataSourceFactory: DataSource.Factory = CacheDataSource.Factory()
        .setCache(simpleCache)
        .setUpstreamDataSourceFactory(resolvingUpstreamFactory)
        .setFlags(CacheDataSource.FLAG_IGNORE_CACHE_ON_ERROR)

    fun cacheSizeBytes(): Long {
        return try {
            simpleCache.cacheSpace
        } catch (_: Exception) {
            0L
        }
    }

    fun clearCache() {
        try {
            val keys = simpleCache.keys.toList()
            for (key in keys) {
                simpleCache.removeResource(key)
            }
        } catch (_: Exception) {
        }
    }

    companion object {
        const val YTM_SCHEME = "ytm"
        private const val MAX_CACHE_BYTES = 512L * 1024L * 1024L // 512 MB LRU audio cache
    }
}
