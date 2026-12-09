package com.ytmusic.fork.data.api

import android.net.Uri
import android.util.Log
import com.ytmusic.fork.data.auth.AuthManager
import com.ytmusic.fork.data.local.LocalMusicDb
import com.ytmusic.fork.data.model.ResolvedStream
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.schabi.newpipe.extractor.NewPipe
import org.schabi.newpipe.extractor.ServiceList
import org.schabi.newpipe.extractor.downloader.Downloader
import org.schabi.newpipe.extractor.downloader.Request as NpRequest
import org.schabi.newpipe.extractor.downloader.Response as NpResponse
import org.schabi.newpipe.extractor.exceptions.ReCaptchaException
import java.io.File
import java.io.IOException
import java.util.concurrent.CompletableFuture
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.ExecutionException

class StreamResolver(
    private val okHttpClient: OkHttpClient,
    private val innerTubeClient: InnerTubeClient,
    private val authManager: AuthManager,
    private val localDb: LocalMusicDb
) {

    private val streamCache = ConcurrentHashMap<String, ResolvedStream>()
    private val inFlight = ConcurrentHashMap<String, CompletableFuture<ResolvedStream>>()

    init {
        initNewPipeOnce(okHttpClient, authManager)
    }

    /**
     * Resolves a playable audio stream URI for [videoId].
     * Blocking — call from IO / ExoPlayer loader thread.
     */
    fun resolveBlocking(videoId: String, preferM4aForStorage: Boolean = false): ResolvedStream {
        // 0. Prefer downloaded offline file (MediaStore content:// or local file://)
        val localRecord = localDb.getDownloadedTrack(videoId)
        val localPath = localRecord?.filePath
        if (!localPath.isNullOrBlank() && localDb.isDownloadAccessible(localPath)) {
            val localUri = if (localPath.startsWith("content://")) {
                localPath
            } else {
                Uri.fromFile(File(localPath)).toString()
            }
            Log.i(TAG, "Resolved $videoId from OFFLINE storage ($localUri)")
            return ResolvedStream(
                url = localUri,
                mimeType = "audio/mp4",
                userAgent = InnerTubeClient.WEB_USER_AGENT,
                isLocalFile = true
            )
        }

        // 1. Check in-memory URL cache (with 5-minute expiration buffer)
        val now = System.currentTimeMillis()
        if (!preferM4aForStorage) {
            streamCache[videoId]?.let { cached ->
                if (cached.expiresAtMs == 0L || cached.expiresAtMs > now + 5 * 60 * 1000L) {
                    Log.i(TAG, "Resolved $videoId from memory cache")
                    return cached
                }
            }
        }

        val flightKey = if (preferM4aForStorage) "${videoId}_m4a" else videoId

        // 1.5 Coalesce concurrent requests for the exact same videoId so NewPipe never runs twice in parallel!
        inFlight[flightKey]?.let { existingFuture ->
            return try {
                existingFuture.get()
            } catch (e: ExecutionException) {
                throw (e.cause as? Exception) ?: IOException(e.message, e)
            }
        }

        val myFuture = CompletableFuture<ResolvedStream>()
        val raceExisting = inFlight.putIfAbsent(flightKey, myFuture)
        if (raceExisting != null) {
            return try {
                raceExisting.get()
            } catch (e: ExecutionException) {
                throw (e.cause as? Exception) ?: IOException(e.message, e)
            }
        }

        val startedAt = System.currentTimeMillis()
        val errors = mutableListOf<String>()

        try {
            // 2. Primary: NewPipeExtractor (handles JS signature cipher + n-param throttling automatically)
            try {
                val extracted = resolveViaNewPipe(videoId, preferM4aForStorage)
                if (extracted != null) {
                    if (!preferM4aForStorage) {
                        streamCache[videoId] = extracted
                    }
                    val ms = System.currentTimeMillis() - startedAt
                    Log.i(TAG, "Resolved $videoId via NewPipe in ${ms}ms (${extracted.bitrate}kbps, ${extracted.mimeType})")
                    myFuture.complete(extracted)
                    return extracted
                }
            } catch (e: Exception) {
                Log.w(TAG, "NewPipe resolution failed for $videoId: ${e.message}")
                errors.add("NewPipe: ${e.message}")
            }

            // 3. Fallback waterfall: direct InnerTube /player clients
            val profiles = listOf(
                InnerTubeClient.PlayerClientProfile.ANDROID_VR to false,
                InnerTubeClient.PlayerClientProfile.IOS to false,
                InnerTubeClient.PlayerClientProfile.ANDROID_MUSIC to authManager.isSignedIn
            )
            for ((profile, withCookies) in profiles) {
                try {
                    val resolved = resolveViaInnerTubePlayer(videoId, profile, withCookies, preferM4aForStorage)
                    if (resolved != null) {
                        if (!preferM4aForStorage) {
                            streamCache[videoId] = resolved
                        }
                        myFuture.complete(resolved)
                        return resolved
                    }
                } catch (e: Exception) {
                    Log.w(TAG, "InnerTube ${profile.clientName} failed for $videoId: ${e.message}")
                    errors.add("${profile.clientName}: ${e.message}")
                }
            }

            val err = IOException("Не удалось получить аудиопоток для $videoId (${errors.joinToString("; ")})")
            myFuture.completeExceptionally(err)
            throw err
        } finally {
            inFlight.remove(flightKey, myFuture)
        }
    }

    fun invalidate(videoId: String) {
        streamCache.remove(videoId)
    }

    private fun resolveViaNewPipe(videoId: String, preferM4aForStorage: Boolean = false): ResolvedStream? {
        val url = "https://www.youtube.com/watch?v=$videoId"
        val extractor = ServiceList.YouTube.getStreamExtractor(url)
        extractor.fetchPage()

        val audioStreams = extractor.audioStreams
            .filter { !it.content.isNullOrBlank() }
        if (audioStreams.isEmpty()) return null

        // For streaming: prefer full-dynamic-range Opus (160-256kbps, official YT Music codec).
        // For offline MediaStore downloads: prefer non-DRC M4A (audio/mp4) which is universally accepted
        // by Android 14-16 MediaStore.Audio.Media and all system music players.
        val sorted = audioStreams.sortedWith(
            compareByDescending<org.schabi.newpipe.extractor.stream.AudioStream> { stream ->
                val trackType = stream.audioTrackType?.name.orEmpty().uppercase()
                when {
                    trackType.isEmpty() || trackType == "ORIGINAL" -> 2
                    trackType.contains("DUB") || trackType.contains("DESCRIPTIVE") -> 0
                    else -> 1
                }
            }.thenByDescending { stream ->
                val streamUrl = stream.content.orEmpty()
                val isDrc = streamUrl.contains("drc=1", ignoreCase = true) ||
                    stream.audioTrackId?.contains("drc", ignoreCase = true) == true
                if (isDrc) 0 else 1
            }.thenByDescending { stream ->
                val mime = stream.format?.mimeType.orEmpty().lowercase()
                val bitrate = stream.averageBitrate.coerceAtLeast(0)
                val codecBonus = if (preferM4aForStorage) {
                    when {
                        mime.contains("mp4") || mime.contains("m4a") -> 500
                        mime.contains("webm") || mime.contains("opus") -> 0
                        else -> -50
                    }
                } else {
                    when {
                        mime.contains("webm") || mime.contains("opus") -> 35
                        mime.contains("mp4") || mime.contains("m4a") -> 0
                        else -> -20
                    }
                }
                bitrate + codecBonus
            }
        )

        val chosen = sorted.first()
        val streamUrl = chosen.content
        return ResolvedStream(
            url = streamUrl,
            mimeType = chosen.format?.mimeType ?: "audio/mp4",
            userAgent = InnerTubeClient.WEB_USER_AGENT,
            bitrate = chosen.averageBitrate,
            expiresAtMs = extractExpireMs(streamUrl)
        )
    }

    private fun resolveViaInnerTubePlayer(
        videoId: String,
        profile: InnerTubeClient.PlayerClientProfile,
        includeCookies: Boolean,
        preferM4aForStorage: Boolean = false
    ): ResolvedStream? {
        val json = innerTubeClient.playerSync(videoId, profile, includeCookies)
        val status = json.optJSONObject("playabilityStatus")?.optString("status")
        if (status != "OK") {
            val reason = json.optJSONObject("playabilityStatus")?.optString("reason")
            throw IOException("playabilityStatus=$status ($reason)")
        }

        val adaptive = json.optJSONObject("streamingData")?.optJSONArray("adaptiveFormats")
            ?: return null

        var bestUrl: String? = null
        var bestMime = "audio/mp4"
        var bestScore = -1
        var bestBitrate = 0

        for (i in 0 until adaptive.length()) {
            val fmt = adaptive.optJSONObject(i) ?: continue
            val mime = fmt.optString("mimeType")
            if (!mime.startsWith("audio/")) continue
            val directUrl = fmt.optString("url")
            if (directUrl.isBlank()) continue

            val bitrate = fmt.optInt("bitrate", 0)
            val isDrc = directUrl.contains("drc=1", ignoreCase = true)
            val drcPenalty = if (isDrc) -500_000 else 0
            val codecBonus = if (preferM4aForStorage) {
                if (mime.contains("mp4") || mime.contains("m4a")) 500_000 else 0
            } else {
                if (mime.contains("opus") || mime.contains("webm")) 40_000 else 0
            }
            val score = bitrate + codecBonus + drcPenalty
            if (score > bestScore) {
                bestScore = score
                bestUrl = directUrl
                bestMime = mime.substringBefore(';')
                bestBitrate = bitrate / 1000
            }
        }

        val url = bestUrl ?: return null
        return ResolvedStream(
            url = url,
            mimeType = bestMime,
            userAgent = profile.userAgent,
            bitrate = bestBitrate,
            expiresAtMs = extractExpireMs(url)
        )
    }

    private fun extractExpireMs(url: String): Long {
        return try {
            val expireSec = Uri.parse(url).getQueryParameter("expire")?.toLongOrNull()
            if (expireSec != null && expireSec > 0L) expireSec * 1000L
            else System.currentTimeMillis() + 3 * 60 * 60 * 1000L
        } catch (_: Exception) {
            System.currentTimeMillis() + 3 * 60 * 60 * 1000L
        }
    }

    private class OkHttpNewPipeDownloader(
        private val client: OkHttpClient,
        private val authManager: AuthManager
    ) : Downloader() {

        override fun execute(request: NpRequest): NpResponse {
            val httpMethod = request.httpMethod()
            val url = request.url()
            val dataToSend = request.dataToSend()

            val body = dataToSend?.toRequestBody(null)
            val reqBuilder = Request.Builder()
                .method(httpMethod, body)
                .url(url)
                .header("User-Agent", InnerTubeClient.WEB_USER_AGENT)

            for ((headerName, values) in request.headers()) {
                reqBuilder.removeHeader(headerName)
                for (value in values) {
                    reqBuilder.addHeader(headerName, value)
                }
            }

            if (authManager.isSignedIn &&
                (url.contains("youtube.com") || url.contains("youtu.be")) &&
                request.headers()["Cookie"].isNullOrEmpty()
            ) {
                authManager.cookieString?.let { reqBuilder.header("Cookie", it) }
            }

            client.newCall(reqBuilder.build()).execute().use { response ->
                if (response.code == 429) {
                    throw ReCaptchaException("reCaptcha Challenge requested", url)
                }
                val responseBody = response.body?.string().orEmpty()
                return NpResponse(
                    response.code,
                    response.message,
                    response.headers.toMultimap(),
                    responseBody,
                    response.request.url.toString()
                )
            }
        }
    }

    companion object {
        private const val TAG = "StreamResolver"

        @Volatile
        private var newPipeInitialized = false

        private fun initNewPipeOnce(client: OkHttpClient, authManager: AuthManager) {
            if (newPipeInitialized) return
            synchronized(this) {
                if (!newPipeInitialized) {
                    NewPipe.init(OkHttpNewPipeDownloader(client, authManager))
                    newPipeInitialized = true
                }
            }
        }
    }
}
