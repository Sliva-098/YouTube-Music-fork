package com.ytmusic.fork.data.local

import android.content.ContentValues
import android.content.Context
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import android.util.Log
import com.ytmusic.fork.data.api.StreamResolver
import com.ytmusic.fork.data.model.DownloadRecord
import com.ytmusic.fork.data.model.DownloadStatus
import com.ytmusic.fork.data.model.Track
import com.ytmusic.fork.playback.ChunkedYoutubeDataSource
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.File
import java.io.FileOutputStream
import java.io.IOException
import java.io.OutputStream
import java.util.concurrent.ConcurrentHashMap

class TrackDownloadManager(
    context: Context,
    private val okHttpClient: OkHttpClient,
    private val streamResolver: StreamResolver,
    private val localDb: LocalMusicDb
) {

    private val appContext = context.applicationContext
    private val fallbackDir = File(
        appContext.getExternalFilesDir(Environment.DIRECTORY_MUSIC) ?: appContext.filesDir,
        PUBLIC_SUBFOLDER
    ).apply { mkdirs() }

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val activeJobs = ConcurrentHashMap<String, Job>()

    private val _downloads = MutableStateFlow<Map<String, DownloadRecord>>(emptyMap())
    val downloads: StateFlow<Map<String, DownloadRecord>> = _downloads.asStateFlow()

    val publicFolderDisplayPath: String
        get() = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            "Внутреннее хранилище / Music / $PUBLIC_SUBFOLDER"
        } else {
            fallbackDir.absolutePath
        }

    init {
        scope.launch {
            localDb.downloadedRecords.collect { persisted ->
                _downloads.update { current ->
                    val merged = LinkedHashMap<String, DownloadRecord>()
                    for (rec in persisted) {
                        merged[rec.track.videoId] = rec
                    }
                    for ((id, rec) in current) {
                        if (rec.status == DownloadStatus.QUEUED || rec.status == DownloadStatus.DOWNLOADING) {
                            merged[id] = rec
                        }
                    }
                    merged
                }
            }
        }
    }

    fun isDownloaded(videoId: String): Boolean {
        return _downloads.value[videoId]?.status == DownloadStatus.DOWNLOADED
    }

    fun downloadTrack(track: Track) {
        val existing = _downloads.value[track.videoId]
        if (existing?.status == DownloadStatus.DOWNLOADED ||
            existing?.status == DownloadStatus.DOWNLOADING
        ) {
            return
        }

        _downloads.update {
            it + (track.videoId to DownloadRecord(track = track, status = DownloadStatus.QUEUED, progress = 0f))
        }

        val job = scope.launch {
            val startedAt = System.currentTimeMillis()
            var pendingMediaUri: Uri? = null
            var tempFallbackFile: File? = null

            try {
                _downloads.update {
                    it + (track.videoId to DownloadRecord(track = track, status = DownloadStatus.DOWNLOADING, progress = 0.02f))
                }

                val stream = streamResolver.resolveBlocking(track.videoId, preferM4aForStorage = true)
                if (stream.isLocalFile) {
                    return@launch
                }

                // Android 14-16 MediaStore.Audio.Media rejects "audio/webm"; always use M4A when available
                // or map Opus/WebM cleanly to "audio/ogg" (.opus) so MediaStore accepts it everywhere.
                val isWebm = stream.mimeType.contains("webm", ignoreCase = true)
                val ext = if (isWebm) "opus" else "m4a"
                val mimeType = if (isWebm) "audio/ogg" else "audio/mp4"
                val fileName = buildReadableFileName(track, ext)

                var storedPath = ""
                var displayPath = ""
                var totalBytesWritten = 0L

                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                    // Enterprise Scoped Storage: save visibly into /storage/emulated/0/Music/YTMusicFork/
                    val resolver = appContext.contentResolver
                    val collection = MediaStore.Audio.Media.getContentUri(MediaStore.VOLUME_EXTERNAL_PRIMARY)
                    val relativePath = "${Environment.DIRECTORY_MUSIC}/$PUBLIC_SUBFOLDER"

                    val values = ContentValues().apply {
                        put(MediaStore.Audio.Media.DISPLAY_NAME, fileName)
                        put(MediaStore.Audio.Media.MIME_TYPE, mimeType)
                        put(MediaStore.Audio.Media.TITLE, track.title)
                        put(MediaStore.Audio.Media.ARTIST, track.artist.ifBlank { "YouTube Music" })
                        if (track.album.isNotBlank()) {
                            put(MediaStore.Audio.Media.ALBUM, track.album)
                        }
                        if (track.durationSec > 0L) {
                            put(MediaStore.Audio.Media.DURATION, track.durationSec * 1000L)
                        }
                        put(MediaStore.Audio.Media.IS_MUSIC, 1)
                        put(MediaStore.Audio.Media.RELATIVE_PATH, relativePath)
                        put(MediaStore.Audio.Media.IS_PENDING, 1)
                    }

                    val insertedUri = resolver.insert(collection, values)
                        ?: throw IOException("MediaStore insert returned null")
                    pendingMediaUri = insertedUri

                    resolver.openOutputStream(insertedUri)?.use { output ->
                        totalBytesWritten = writeStreamChunked(track, stream.url, stream.userAgent, output)
                    } ?: throw IOException("Failed to open MediaStore OutputStream")

                    if (!isActive || totalBytesWritten < 1024L) {
                        resolver.delete(insertedUri, null, null)
                        pendingMediaUri = null
                        return@launch
                    }

                    val finalizeValues = ContentValues().apply {
                        put(MediaStore.Audio.Media.IS_PENDING, 0)
                    }
                    resolver.update(insertedUri, finalizeValues, null, null)
                    pendingMediaUri = null

                    storedPath = insertedUri.toString()
                    displayPath = "Music/$PUBLIC_SUBFOLDER/$fileName"
                } else {
                    val finalFile = File(fallbackDir, fileName)
                    val tempFile = File(fallbackDir, "$fileName.part")
                    tempFallbackFile = tempFile

                    FileOutputStream(tempFile).use { output ->
                        totalBytesWritten = writeStreamChunked(track, stream.url, stream.userAgent, output)
                    }

                    if (!isActive || totalBytesWritten < 1024L) {
                        tempFile.delete()
                        tempFallbackFile = null
                        return@launch
                    }

                    if (finalFile.exists()) finalFile.delete()
                    if (!tempFile.renameTo(finalFile)) {
                        tempFile.copyTo(finalFile, overwrite = true)
                        tempFile.delete()
                    }
                    tempFallbackFile = null

                    storedPath = finalFile.absolutePath
                    displayPath = finalFile.absolutePath
                }

                val elapsedMs = (System.currentTimeMillis() - startedAt).coerceAtLeast(1L)
                val kbps = (totalBytesWritten * 1000L / elapsedMs) / 1024L
                Log.i(TAG, "Saved ${track.videoId} to $displayPath (${totalBytesWritten / 1024} KB) in ${elapsedMs}ms (${kbps} KB/s)")

                localDb.upsertDownload(track, storedPath, displayPath, totalBytesWritten)
                _downloads.update { map ->
                    map + (track.videoId to DownloadRecord(
                        track = track,
                        status = DownloadStatus.DOWNLOADED,
                        progress = 1f,
                        filePath = storedPath,
                        displayPath = displayPath,
                        fileSizeBytes = totalBytesWritten,
                        downloadedAtMs = System.currentTimeMillis()
                    ))
                }
            } catch (e: CancellationException) {
                pendingMediaUri?.let { uri ->
                    runCatching { appContext.contentResolver.delete(uri, null, null) }
                }
                tempFallbackFile?.let { runCatching { it.delete() } }
                _downloads.update { it - track.videoId }
                throw e
            } catch (e: Exception) {
                Log.e(TAG, "Download failed for ${track.videoId}: ${e.message}")
                pendingMediaUri?.let { uri ->
                    runCatching { appContext.contentResolver.delete(uri, null, null) }
                }
                tempFallbackFile?.let { runCatching { it.delete() } }
                _downloads.update { map ->
                    map + (track.videoId to DownloadRecord(
                        track = track,
                        status = DownloadStatus.FAILED,
                        progress = 0f
                    ))
                }
            } finally {
                activeJobs.remove(track.videoId)
            }
        }

        activeJobs[track.videoId] = job
    }

    private fun kotlinx.coroutines.CoroutineScope.writeStreamChunked(
        track: Track,
        streamUrl: String,
        userAgent: String,
        output: OutputStream
    ): Long {
        val uri = Uri.parse(streamUrl)
        val clen = uri.getQueryParameter("clen")?.toLongOrNull() ?: 0L
        val isYoutube = uri.host?.lowercase().orEmpty().contains("googlevideo.com")
        val buffer = ByteArray(32 * 1024)
        var totalWritten = 0L
        var lastReported = 0f

        if (isYoutube && clen > 0L) {
            val cleanUrl = ChunkedYoutubeDataSource.stripRangeParam(streamUrl)
            val separator = if (cleanUrl.contains("?")) "&" else "?"

            while (totalWritten < clen && isActive) {
                val end = minOf(totalWritten + CHUNK_SIZE - 1L, clen - 1L)
                val chunkUrl = "$cleanUrl${separator}range=$totalWritten-$end"
                val req = Request.Builder()
                    .url(chunkUrl)
                    .header("User-Agent", userAgent)
                    .build()

                okHttpClient.newCall(req).execute().use { response ->
                    if (!response.isSuccessful) {
                        throw IOException("Chunk HTTP ${response.code} for range $totalWritten-$end")
                    }
                    val body = response.body ?: throw IOException("Empty chunk body")
                    body.byteStream().use { input ->
                        while (isActive) {
                            val read = input.read(buffer)
                            if (read == -1) break
                            output.write(buffer, 0, read)
                            totalWritten += read
                            val progress = (totalWritten.toFloat() / clen.toFloat()).coerceIn(0f, 0.99f)
                            if (progress - lastReported >= 0.03f) {
                                lastReported = progress
                                _downloads.update { map ->
                                    map + (track.videoId to DownloadRecord(
                                        track = track,
                                        status = DownloadStatus.DOWNLOADING,
                                        progress = progress
                                    ))
                                }
                            }
                        }
                    }
                }
            }
        } else {
            val request = Request.Builder()
                .url(streamUrl)
                .header("User-Agent", userAgent)
                .build()
            okHttpClient.newCall(request).execute().use { response ->
                if (!response.isSuccessful) throw IOException("HTTP ${response.code}")
                val body = response.body ?: throw IOException("Empty response body")
                val contentLength = body.contentLength()
                body.byteStream().use { input ->
                    while (isActive) {
                        val read = input.read(buffer)
                        if (read == -1) break
                        output.write(buffer, 0, read)
                        totalWritten += read
                        if (contentLength > 0L) {
                            val progress = (totalWritten.toFloat() / contentLength.toFloat()).coerceIn(0f, 0.99f)
                            if (progress - lastReported >= 0.03f) {
                                lastReported = progress
                                _downloads.update { map ->
                                    map + (track.videoId to DownloadRecord(
                                        track = track,
                                        status = DownloadStatus.DOWNLOADING,
                                        progress = progress
                                    ))
                                }
                            }
                        }
                    }
                }
            }
        }
        output.flush()
        return totalWritten
    }

    fun downloadTracks(tracks: List<Track>) {
        tracks.forEach { downloadTrack(it) }
    }

    fun cancelOrRemove(videoId: String) {
        activeJobs.remove(videoId)?.cancel()
        val removedFromDisk = localDb.deleteDownload(videoId)
        _downloads.update { it - videoId }
        Log.i(TAG, "Removed download $videoId (deletedFromDeviceStorage=$removedFromDisk)")
    }

    fun totalDownloadedBytes(): Long {
        return localDb.downloadedRecords.value.sumOf { it.fileSizeBytes }
    }

    private fun buildReadableFileName(track: Track, ext: String): String {
        val raw = listOf(track.artist, track.title)
            .filter { it.isNotBlank() }
            .joinToString(" - ")
            .ifBlank { track.videoId }
        val sanitized = raw
            .replace(Regex("[\\\\/:*?\"<>|\\r\\n]"), " ")
            .replace(Regex("\\s{2,}"), " ")
            .trim()
            .take(85)
            .trimEnd('.', ' ')
        val shortId = track.videoId.take(6)
        return "$sanitized [$shortId].$ext"
    }

    companion object {
        private const val TAG = "TrackDownloadManager"
        const val PUBLIC_SUBFOLDER = "YTMusicFork"
        private const val CHUNK_SIZE = 512L * 1024L
    }
}
