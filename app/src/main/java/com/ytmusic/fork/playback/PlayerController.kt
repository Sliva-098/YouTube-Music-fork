package com.ytmusic.fork.playback

import android.content.ComponentName
import android.content.Context
import android.graphics.Bitmap
import android.net.Uri
import android.os.Bundle
import android.util.Log
import androidx.compose.ui.graphics.Color
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.MediaMetadata
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.session.MediaController
import androidx.media3.session.SessionToken
import androidx.palette.graphics.Palette
import coil3.ImageLoader
import coil3.request.ImageRequest
import coil3.request.allowHardware
import coil3.toBitmap
import com.ytmusic.fork.data.MusicRepository
import com.ytmusic.fork.data.model.LyricsData
import com.ytmusic.fork.data.model.Track
import com.ytmusic.fork.data.prefs.ThemeManager
import com.ytmusic.fork.data.wave.MyWaveEngine
import com.ytmusic.fork.data.wave.WaveConfig
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.guava.await
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File

data class PlayerUiState(
    val currentTrack: Track? = null,
    val queue: List<Track> = emptyList(),
    val currentIndex: Int = -1,
    val isPlaying: Boolean = false,
    val isBuffering: Boolean = false,
    val isWaveMode: Boolean = false,
    val waveSeedTrack: Track? = null,
    val isLoadingWave: Boolean = false,
    val positionMs: Long = 0L,
    val bufferedPositionMs: Long = 0L,
    val durationMs: Long = 0L,
    val shuffleEnabled: Boolean = false,
    val repeatMode: Int = Player.REPEAT_MODE_OFF,
    val errorMessage: String? = null,
    val lyrics: LyricsData = LyricsData(),
    val isLoadingLyrics: Boolean = false,
    val dominantColor: Color = Color(0xFF282024)
)

class PlayerController(
    private val context: Context,
    private val repository: MusicRepository,
    private val myWaveEngine: MyWaveEngine,
    private val themeManager: ThemeManager,
    private val imageLoader: ImageLoader
) {

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private var controller: MediaController? = null
    private var connectJob: Job? = null
    private var progressJob: Job? = null
    private var lyricsJob: Job? = null
    private var radioJob: Job? = null
    private var waveJob: Job? = null
    private var waveRefillJob: Job? = null
    private var prewarmJob: Job? = null
    private var paletteJob: Job? = null
    private var prefetchJob: Job? = null

    private var lastLoadedLyricsTrackId: String? = null
    private var lastPaletteArtworkUrl: String? = null
    private var latestLyricsBrowseId: String? = null
    private var lastTrackedTrack: Track? = null

    private val _state = MutableStateFlow(PlayerUiState())
    val state: StateFlow<PlayerUiState> = _state.asStateFlow()

    private val playerListener = object : Player.Listener {
        override fun onIsPlayingChanged(isPlaying: Boolean) {
            syncFromPlayer()
        }

        override fun onPlaybackStateChanged(playbackState: Int) {
            syncFromPlayer()
        }

        override fun onMediaItemTransition(mediaItem: MediaItem?, reason: Int) {
            val prevTrack = lastTrackedTrack
            if (prevTrack != null && reason == Player.MEDIA_ITEM_TRANSITION_REASON_AUTO) {
                myWaveEngine.notifyTrackComplete(prevTrack)
            }

            syncFromPlayer()
            val track = mediaItem?.toTrack()
            lastTrackedTrack = track
            if (track != null) {
                repository.recordPlay(track)
                loadLyricsFor(track)
                extractDominantColor(track.thumbnailUrl)
                prefetchNextTrackStream()
                maybeRefillWaveQueue()
            }
        }

        override fun onTimelineChanged(timeline: androidx.media3.common.Timeline, reason: Int) {
            syncFromPlayer()
        }

        override fun onShuffleModeEnabledChanged(shuffleModeEnabled: Boolean) {
            syncFromPlayer()
        }

        override fun onRepeatModeChanged(repeatMode: Int) {
            syncFromPlayer()
        }

        override fun onPlayerError(error: PlaybackException) {
            Log.e(TAG, "Player error: ${error.errorCodeName}: ${error.message}")
            _state.update {
                it.copy(
                    isBuffering = false,
                    errorMessage = "Ошибка воспроизведения: ${error.cause?.message ?: error.errorCodeName}"
                )
            }
        }
    }

    fun connect() {
        if (controller != null || connectJob?.isActive == true) return
        connectJob = scope.launch {
            try {
                val token = SessionToken(
                    context,
                    ComponentName(context, MusicPlaybackService::class.java)
                )
                val built = MediaController.Builder(context, token).buildAsync().await()
                controller = built
                built.addListener(playerListener)
                syncFromPlayer()
                startProgressLoop()
            } catch (e: Exception) {
                Log.e(TAG, "Failed to connect MediaController", e)
            }
        }
    }

    private suspend fun requireController(): MediaController? {
        controller?.let { return it }
        connect()
        connectJob?.join()
        return controller
    }

    fun prewarmWave() {
        if (prewarmJob?.isActive == true) return
        prewarmJob = scope.launch {
            myWaveEngine.prewarmIfNeeded()
        }
    }

    fun startMyWave(shake: Boolean = false) {
        waveJob?.cancel()
        waveRefillJob?.cancel()
        waveJob = scope.launch {
            val ctrl = requireController() ?: return@launch
            _state.update { it.copy(isLoadingWave = true, errorMessage = null) }
            try {
                if (!shake) {
                    myWaveEngine.resetSessionMemory()
                }
                val exclude = if (shake) {
                    _state.value.queue.map { it.videoId }.toSet()
                } else {
                    emptySet()
                }

                // 1. Instant path: consume pre-warmed batch (0ms!) if available and not shaking
                val prewarmed = if (!shake) myWaveEngine.consumePrewarmedBatch() else null
                val batch = prewarmed ?: myWaveEngine.generateWaveBatch(
                    excludeVideoIds = exclude,
                    targetCount = 16,
                    shakeMode = shake,
                    fastStartOnly = true // Fast Phase-1: never block on 2nd-hop radio!
                )

                if (batch.isEmpty()) {
                    _state.update {
                        it.copy(
                            isLoadingWave = false,
                            errorMessage = "Не удалось подобрать треки для Моей волны — проверьте сеть"
                        )
                    }
                    return@launch
                }

                val first = batch.first()
                lastTrackedTrack = first
                _state.update {
                    it.copy(
                        currentTrack = first,
                        queue = batch,
                        currentIndex = 0,
                        isWaveMode = true,
                        waveSeedTrack = null,
                        isLoadingWave = false,
                        isBuffering = true,
                        errorMessage = null
                    )
                }

                ctrl.shuffleModeEnabled = false
                ctrl.setMediaItems(batch.map { toMediaItem(it) }, 0, 0L)
                ctrl.prepare()
                ctrl.play()

                repository.recordPlay(first)
                extractDominantColor(first.thumbnailUrl)
                latestLyricsBrowseId = null
                loadLyricsFor(first, null)
                prefetchNextTrackStream()

                // 2. Phase-2: silently enrich queue with 2nd-hop neural radio in background!
                waveRefillJob = scope.launch {
                    try {
                        val existingIds = batch.map { it.videoId }.toSet()
                        val expanded = myWaveEngine.expandWaveInBackground(
                            seedTrack = first,
                            excludeVideoIds = existingIds,
                            targetCount = 16
                        )
                        if (expanded.isNotEmpty() && _state.value.isWaveMode) {
                            ctrl.addMediaItems(expanded.map { toMediaItem(it) })
                            syncFromPlayer()
                        }
                    } catch (_: Exception) {
                    }
                }
            } catch (e: Exception) {
                Log.e(TAG, "startMyWave failed", e)
                _state.update {
                    it.copy(
                        isLoadingWave = false,
                        errorMessage = "Ошибка Моей волны: ${e.message}"
                    )
                }
            }
        }
    }

    fun applyWaveConfigAndStart(config: WaveConfig) {
        myWaveEngine.updateConfig(config)
        startMyWave(shake = false)
    }

    /**
     * "Моя волна по треку" — launches an endless motif-matched Wave anchored to [seedTrack].
     * If [seedTrack] is already playing, keeps playback completely uninterrupted and seamlessly
     * replaces only the upcoming queue with similar-vibe Wave tracks!
     */
    fun startWaveFromTrack(seedTrack: Track, shake: Boolean = false) {
        waveJob?.cancel()
        waveRefillJob?.cancel()
        radioJob?.cancel()
        waveJob = scope.launch {
            val ctrl = requireController() ?: return@launch
            val isAlreadyCurrent = ctrl.currentMediaItem?.mediaId == seedTrack.videoId
            if (!shake) {
                myWaveEngine.resetSessionMemory()
            }

            if (isAlreadyCurrent) {
                // Seamless upgrade: zero audio interruption!
                _state.update {
                    it.copy(
                        isWaveMode = true,
                        waveSeedTrack = seedTrack,
                        isLoadingWave = true,
                        errorMessage = null
                    )
                }
            } else {
                // Direct launch from 3-dot menu on another track: start playing seedTrack immediately!
                lastTrackedTrack = seedTrack
                _state.update {
                    it.copy(
                        currentTrack = seedTrack,
                        queue = listOf(seedTrack),
                        currentIndex = 0,
                        isWaveMode = true,
                        waveSeedTrack = seedTrack,
                        isLoadingWave = true,
                        isBuffering = true,
                        errorMessage = null
                    )
                }
                ctrl.shuffleModeEnabled = false
                ctrl.setMediaItems(listOf(toMediaItem(seedTrack)), 0, 0L)
                ctrl.prepare()
                ctrl.play()
                repository.recordPlay(seedTrack)
                extractDominantColor(seedTrack.thumbnailUrl)
                latestLyricsBrowseId = null
                loadLyricsFor(seedTrack, null)
            }

            try {
                val exclude = if (shake) {
                    _state.value.queue.map { it.videoId }.toSet()
                } else {
                    setOf(seedTrack.videoId)
                }

                // Phase 1: Fast Hop-1 motif neighbors (~1s)
                val firstBatch = myWaveEngine.generateTrackWaveBatch(
                    seedTrack = seedTrack,
                    excludeVideoIds = exclude,
                    targetCount = 16,
                    shakeMode = shake,
                    fastStartOnly = true
                )

                if (!_state.value.isWaveMode || _state.value.waveSeedTrack?.videoId != seedTrack.videoId) {
                    return@launch
                }

                if (firstBatch.isNotEmpty()) {
                    val curIdx = ctrl.currentMediaItemIndex.coerceAtLeast(0)
                    val removeFrom = curIdx + 1
                    if (removeFrom < ctrl.mediaItemCount) {
                        ctrl.removeMediaItems(removeFrom, ctrl.mediaItemCount)
                    }
                    ctrl.shuffleModeEnabled = false
                    ctrl.addMediaItems(firstBatch.map { toMediaItem(it) })
                    syncFromPlayer()
                    prefetchNextTrackStream()
                }
                _state.update { it.copy(isLoadingWave = false) }

                // Phase 2: Silently enrich with Hop-2 motif expansion in background
                waveRefillJob = scope.launch {
                    try {
                        val existingIds = (0 until ctrl.mediaItemCount)
                            .mapNotNull { ctrl.getMediaItemAt(it).mediaId }
                            .toSet()
                        val expanded = myWaveEngine.generateTrackWaveBatch(
                            seedTrack = seedTrack,
                            excludeVideoIds = existingIds,
                            targetCount = 16,
                            shakeMode = false,
                            fastStartOnly = false
                        )
                        if (expanded.isNotEmpty() &&
                            _state.value.isWaveMode &&
                            _state.value.waveSeedTrack?.videoId == seedTrack.videoId
                        ) {
                            ctrl.addMediaItems(expanded.map { toMediaItem(it) })
                            syncFromPlayer()
                        }
                    } catch (_: Exception) {
                    }
                }
            } catch (e: Exception) {
                Log.e(TAG, "startWaveFromTrack failed", e)
                _state.update {
                    it.copy(
                        isLoadingWave = false,
                        errorMessage = "Ошибка волны по треку: ${e.message}"
                    )
                }
            }
        }
    }

    fun playTrack(track: Track, queue: List<Track> = listOf(track), playlistId: String? = null) {
        waveJob?.cancel()
        waveRefillJob?.cancel()
        scope.launch {
            val ctrl = requireController() ?: return@launch
            val cleanQueue = if (queue.any { it.videoId == track.videoId }) {
                queue
            } else {
                listOf(track) + queue
            }
            val startIndex = cleanQueue.indexOfFirst { it.videoId == track.videoId }.coerceAtLeast(0)
            lastTrackedTrack = track

            _state.update {
                it.copy(
                    currentTrack = track,
                    queue = cleanQueue,
                    currentIndex = startIndex,
                    isWaveMode = false,
                    waveSeedTrack = null,
                    isLoadingWave = false,
                    isBuffering = true,
                    errorMessage = null
                )
            }

            val items = cleanQueue.map { toMediaItem(it) }
            ctrl.setMediaItems(items, startIndex, 0L)
            ctrl.prepare()
            ctrl.play()

            repository.recordPlay(track)
            extractDominantColor(track.thumbnailUrl)
            latestLyricsBrowseId = null

            if (cleanQueue.size <= 1) {
                fetchAndAppendUpNextRadio(track, playlistId)
            } else {
                loadLyricsFor(track)
                prefetchNextTrackStream()
            }
        }
    }

    fun playQueueAt(index: Int) {
        val ctrl = controller ?: return
        if (index in 0 until ctrl.mediaItemCount) {
            ctrl.seekToDefaultPosition(index)
            ctrl.prepare()
            ctrl.play()
        }
    }

    fun playNext(track: Track) {
        scope.launch {
            val ctrl = requireController() ?: return@launch
            if (ctrl.mediaItemCount == 0) {
                playTrack(track)
                return@launch
            }
            val insertIdx = (ctrl.currentMediaItemIndex + 1).coerceAtMost(ctrl.mediaItemCount)
            ctrl.addMediaItem(insertIdx, toMediaItem(track))
            syncFromPlayer()
        }
    }

    fun addToQueue(track: Track) {
        scope.launch {
            val ctrl = requireController() ?: return@launch
            if (ctrl.mediaItemCount == 0) {
                playTrack(track)
                return@launch
            }
            ctrl.addMediaItem(toMediaItem(track))
            syncFromPlayer()
        }
    }

    fun removeFromQueue(index: Int) {
        val ctrl = controller ?: return
        if (index in 0 until ctrl.mediaItemCount && index != ctrl.currentMediaItemIndex) {
            ctrl.removeMediaItem(index)
            syncFromPlayer()
        }
    }

    fun togglePlayPause() {
        val ctrl = controller ?: return
        if (ctrl.isPlaying) {
            ctrl.pause()
        } else {
            if (ctrl.playbackState == Player.STATE_IDLE) {
                ctrl.prepare()
            }
            ctrl.play()
        }
    }

    fun skipToNext() {
        val ctrl = controller ?: return
        val current = _state.value.currentTrack
        if (current != null) {
            val pos = ctrl.currentPosition
            val dur = ctrl.duration.takeIf { it > 0L } ?: (current.durationSec * 1000L)
            val isEarlySkip = (dur > 0L && pos < (dur * 0.25).toLong()) || (dur <= 0L && pos < 20_000L)
            val isComplete = dur > 0L && pos >= (dur * 0.70).toLong()
            if (isEarlySkip) {
                val shouldPivot = myWaveEngine.notifyEarlySkip(current)
                if (shouldPivot && _state.value.isWaveMode) {
                    pivotWaveQueue()
                }
            } else if (isComplete) {
                myWaveEngine.notifyTrackComplete(current)
            }
        }

        if (ctrl.hasNextMediaItem()) {
            ctrl.seekToNextMediaItem()
            ctrl.play()
        } else if (_state.value.isWaveMode) {
            val seed = _state.value.waveSeedTrack
            if (seed != null) startWaveFromTrack(seed, shake = true) else startMyWave(shake = true)
        }
    }

    fun dislikeTrack(track: Track) {
        myWaveEngine.notifyDislike(track)
        val ctrl = controller ?: return
        val curIdx = ctrl.currentMediaItemIndex
        val isCurrent = _state.value.currentTrack?.videoId == track.videoId
        if (isCurrent) {
            if (ctrl.hasNextMediaItem()) {
                ctrl.seekToNextMediaItem()
                ctrl.play()
                if (curIdx in 0 until ctrl.mediaItemCount) {
                    ctrl.removeMediaItem(curIdx)
                }
                if (_state.value.isWaveMode) {
                    pivotWaveQueue()
                }
            } else if (_state.value.isWaveMode) {
                val seed = _state.value.waveSeedTrack
                if (seed != null) startWaveFromTrack(seed, shake = true) else startMyWave(shake = true)
            } else {
                ctrl.pause()
            }
            syncFromPlayer()
        }
    }

    fun skipToPrevious() {
        val ctrl = controller ?: return
        if (ctrl.currentPosition > 4000L || !ctrl.hasPreviousMediaItem()) {
            ctrl.seekTo(0L)
        } else {
            ctrl.seekToPreviousMediaItem()
            ctrl.play()
        }
    }

    fun seekTo(positionMs: Long) {
        val ctrl = controller ?: return
        ctrl.seekTo(positionMs.coerceAtLeast(0L))
        _state.update { it.copy(positionMs = positionMs.coerceAtLeast(0L)) }
    }

    fun toggleShuffle() {
        val ctrl = controller ?: return
        ctrl.shuffleModeEnabled = !ctrl.shuffleModeEnabled
        syncFromPlayer()
    }

    fun cycleRepeatMode() {
        val ctrl = controller ?: return
        ctrl.repeatMode = when (ctrl.repeatMode) {
            Player.REPEAT_MODE_OFF -> Player.REPEAT_MODE_ALL
            Player.REPEAT_MODE_ALL -> Player.REPEAT_MODE_ONE
            else -> Player.REPEAT_MODE_OFF
        }
        syncFromPlayer()
    }

    fun dismissError() {
        _state.update { it.copy(errorMessage = null) }
    }

    /**
     * When the user skips >= 2 tracks early in My Wave, silently replace stale upcoming
     * queue entries with a freshly adapted exploratory batch!
     */
    private fun pivotWaveQueue() {
        if (!_state.value.isWaveMode) return
        waveRefillJob?.cancel()
        waveRefillJob = scope.launch {
            try {
                val ctrl = controller ?: return@launch
                val curIdx = ctrl.currentMediaItemIndex
                val keepThrough = (curIdx + 1).coerceAtMost(ctrl.mediaItemCount - 1)
                val existingIds = (0 until ctrl.mediaItemCount)
                    .mapNotNull { ctrl.getMediaItemAt(it).mediaId }
                    .toSet()

                val seed = _state.value.waveSeedTrack
                val freshBatch = if (seed != null) {
                    myWaveEngine.generateTrackWaveBatch(
                        seedTrack = seed,
                        excludeVideoIds = existingIds,
                        targetCount = 18,
                        shakeMode = true
                    )
                } else {
                    myWaveEngine.generateWaveBatch(
                        excludeVideoIds = existingIds,
                        targetCount = 18,
                        shakeMode = true
                    )
                }
                if (freshBatch.isEmpty() || !_state.value.isWaveMode) return@launch

                val removeFrom = keepThrough + 1
                if (removeFrom < ctrl.mediaItemCount) {
                    ctrl.removeMediaItems(removeFrom, ctrl.mediaItemCount)
                }
                ctrl.addMediaItems(freshBatch.map { toMediaItem(it) })
                syncFromPlayer()
                Log.i(TAG, "Wave pivoted live after consecutive skips (+${freshBatch.size} fresh tracks)")
            } catch (e: Exception) {
                Log.w(TAG, "Wave pivot failed: ${e.message}")
            }
        }
    }

    private fun maybeRefillWaveQueue() {
        if (!_state.value.isWaveMode) return
        val ctrl = controller ?: return
        val remaining = ctrl.mediaItemCount - 1 - ctrl.currentMediaItemIndex
        if (remaining > 4 || waveRefillJob?.isActive == true) return

        waveRefillJob = scope.launch {
            try {
                val existingIds = (0 until ctrl.mediaItemCount)
                    .mapNotNull { ctrl.getMediaItemAt(it).mediaId }
                    .toSet()
                val seed = _state.value.waveSeedTrack
                val more = if (seed != null) {
                    myWaveEngine.generateTrackWaveBatch(
                        seedTrack = seed,
                        excludeVideoIds = existingIds,
                        targetCount = 20,
                        shakeMode = false
                    )
                } else {
                    myWaveEngine.generateWaveBatch(
                        excludeVideoIds = existingIds,
                        targetCount = 20,
                        shakeMode = false
                    )
                }
                if (more.isNotEmpty() && _state.value.isWaveMode) {
                    ctrl.addMediaItems(more.map { toMediaItem(it) })
                    syncFromPlayer()
                }
            } catch (e: Exception) {
                Log.w(TAG, "Wave refill failed: ${e.message}")
            }
        }
    }

    private fun fetchAndAppendUpNextRadio(seedTrack: Track, playlistId: String?) {
        radioJob?.cancel()
        radioJob = scope.launch {
            try {
                val (radioTracks, lyricsId) = repository.getUpNextRadio(seedTrack.videoId, playlistId)
                latestLyricsBrowseId = lyricsId
                val ctrl = controller ?: return@launch
                if (ctrl.currentMediaItem?.mediaId == seedTrack.videoId) {
                    val existingIds = (0 until ctrl.mediaItemCount)
                        .mapNotNull { ctrl.getMediaItemAt(it).mediaId }
                        .toSet()
                    val toAdd = radioTracks
                        .filter { it.videoId !in existingIds && !repository.localDb.isDisliked(it.videoId) }
                        .take(25)
                        .map { toMediaItem(it) }
                    if (toAdd.isNotEmpty()) {
                        ctrl.addMediaItems(toAdd)
                        syncFromPlayer()
                        prefetchNextTrackStream()
                    }
                }
                loadLyricsFor(seedTrack, lyricsId)
            } catch (e: Exception) {
                Log.w(TAG, "Up Next radio failed: ${e.message}")
                loadLyricsFor(seedTrack, null)
            }
        }
    }

    private fun loadLyricsFor(track: Track, lyricsBrowseId: String? = latestLyricsBrowseId) {
        if (lastLoadedLyricsTrackId == track.videoId && !_state.value.lyrics.isEmpty) return
        lastLoadedLyricsTrackId = track.videoId
        lyricsJob?.cancel()
        lyricsJob = scope.launch {
            _state.update { it.copy(lyrics = LyricsData(), isLoadingLyrics = true) }
            val result = try {
                repository.getLyrics(track, lyricsBrowseId)
            } catch (_: Exception) {
                LyricsData()
            }
            if (_state.value.currentTrack?.videoId == track.videoId) {
                _state.update { it.copy(lyrics = result, isLoadingLyrics = false) }
            }
        }
    }

    private fun prefetchNextTrackStream() {
        val ctrl = controller ?: return
        val nextIdx = ctrl.nextMediaItemIndex
        if (nextIdx == C.INDEX_UNSET || nextIdx !in 0 until ctrl.mediaItemCount) return
        val nextId = ctrl.getMediaItemAt(nextIdx).mediaId
        if (nextId.isBlank()) return
        prefetchJob?.cancel()
        prefetchJob = scope.launch(Dispatchers.IO) {
            try {
                repository.streamResolver.resolveBlocking(nextId)
            } catch (_: Exception) {
            }
        }
    }

    private fun extractDominantColor(artworkUrl: String) {
        // Lightweight AMOLED eco mode skips Palette decoding to save CPU/RAM/battery!
        if (themeManager.selectedTheme.value.isLightweight) {
            _state.update { it.copy(dominantColor = Color.Black) }
            return
        }
        if (artworkUrl.isBlank() || artworkUrl == lastPaletteArtworkUrl) return
        lastPaletteArtworkUrl = artworkUrl
        paletteJob?.cancel()
        paletteJob = scope.launch(Dispatchers.IO) {
            try {
                val request = ImageRequest.Builder(context)
                    .data(artworkUrl)
                    .size(128)
                    .allowHardware(false)
                    .build()
                val result = imageLoader.execute(request)
                val bitmap: Bitmap? = result.image?.toBitmap()
                if (bitmap != null) {
                    val palette = Palette.from(bitmap).generate()
                    val swatch = palette.darkVibrantSwatch
                        ?: palette.vibrantSwatch
                        ?: palette.darkMutedSwatch
                        ?: palette.mutedSwatch
                        ?: palette.dominantSwatch
                    if (swatch != null) {
                        val color = Color(swatch.rgb)
                        withContext(Dispatchers.Main) {
                            _state.update { it.copy(dominantColor = color) }
                        }
                    }
                }
            } catch (_: Exception) {
            }
        }
    }

    private fun startProgressLoop() {
        progressJob?.cancel()
        progressJob = scope.launch {
            while (isActive) {
                val ctrl = controller
                if (ctrl != null && ctrl.mediaItemCount > 0) {
                    val pos = ctrl.currentPosition.coerceAtLeast(0L)
                    val buf = ctrl.bufferedPosition.coerceAtLeast(pos)
                    val dur = ctrl.duration.takeIf { it > 0L }
                        ?: (_state.value.currentTrack?.durationSec?.times(1000L) ?: 0L)
                    val playing = ctrl.isPlaying
                    val buffering = ctrl.playbackState == Player.STATE_BUFFERING && !playing
                    _state.update {
                        if (it.positionMs != pos || it.bufferedPositionMs != buf || it.durationMs != dur ||
                            it.isPlaying != playing || it.isBuffering != buffering
                        ) {
                            it.copy(
                                positionMs = pos,
                                bufferedPositionMs = buf,
                                durationMs = dur,
                                isPlaying = playing,
                                isBuffering = buffering
                            )
                        } else {
                            it
                        }
                    }
                }
                delay(400L)
            }
        }
    }

    private fun syncFromPlayer() {
        val ctrl = controller ?: return
        val count = ctrl.mediaItemCount
        val queue = (0 until count).mapNotNull { ctrl.getMediaItemAt(it).toTrack() }
        val idx = ctrl.currentMediaItemIndex.takeIf { it in queue.indices } ?: -1
        val current = queue.getOrNull(idx)
        val dur = ctrl.duration.takeIf { it > 0L }
            ?: (current?.durationSec?.times(1000L) ?: 0L)

        _state.update { prev ->
            prev.copy(
                currentTrack = current ?: prev.currentTrack,
                queue = queue,
                currentIndex = idx,
                isPlaying = ctrl.isPlaying,
                isBuffering = ctrl.playbackState == Player.STATE_BUFFERING && !ctrl.isPlaying,
                positionMs = ctrl.currentPosition.coerceAtLeast(0L),
                bufferedPositionMs = ctrl.bufferedPosition.coerceAtLeast(0L),
                durationMs = dur,
                shuffleEnabled = ctrl.shuffleModeEnabled,
                repeatMode = ctrl.repeatMode,
                errorMessage = if (ctrl.isPlaying) null else prev.errorMessage
            )
        }
    }

    private fun toMediaItem(track: Track): MediaItem {
        val downloaded = repository.localDb.getDownloadedTrack(track.videoId)
        val localPath = downloaded?.filePath
        val hasLocal = !localPath.isNullOrBlank() && repository.localDb.isDownloadAccessible(localPath)

        val uri = if (hasLocal) {
            if (localPath!!.startsWith("content://")) {
                Uri.parse(localPath)
            } else {
                Uri.fromFile(File(localPath))
            }
        } else {
            Uri.parse("${AudioCacheProvider.YTM_SCHEME}://track/${track.videoId}")
        }

        val extras = Bundle().apply {
            putString(EXTRA_ARTIST_ID, track.artistId)
            putString(EXTRA_ALBUM_ID, track.albumId)
            putString(EXTRA_THUMB_URL, track.thumbnailUrl)
            putLong(EXTRA_DURATION_SEC, track.durationSec)
            putString(EXTRA_DURATION_TEXT, track.durationText)
        }

        val metadata = MediaMetadata.Builder()
            .setTitle(track.title)
            .setArtist(track.artist)
            .setAlbumTitle(track.album)
            .setArtworkUri(track.thumbnailUrl.takeIf { it.isNotBlank() }?.let(Uri::parse))
            .setExtras(extras)
            .build()

        val builder = MediaItem.Builder()
            .setMediaId(track.videoId)
            .setUri(uri)
            .setMediaMetadata(metadata)

        if (!hasLocal) {
            builder.setCustomCacheKey(track.videoId)
        }

        return builder.build()
    }

    private fun MediaItem.toTrack(): Track? {
        if (mediaId.isBlank()) return null
        val meta = mediaMetadata
        val extras = meta.extras
        return Track(
            videoId = mediaId,
            title = meta.title?.toString().orEmpty().ifBlank { "Без названия" },
            artist = meta.artist?.toString().orEmpty(),
            artistId = extras?.getString(EXTRA_ARTIST_ID),
            album = meta.albumTitle?.toString().orEmpty(),
            albumId = extras?.getString(EXTRA_ALBUM_ID),
            thumbnailUrl = extras?.getString(EXTRA_THUMB_URL)
                ?: meta.artworkUri?.toString().orEmpty(),
            durationSec = extras?.getLong(EXTRA_DURATION_SEC, 0L) ?: 0L,
            durationText = extras?.getString(EXTRA_DURATION_TEXT).orEmpty()
        )
    }

    companion object {
        private const val TAG = "PlayerController"
        private const val EXTRA_ARTIST_ID = "artist_id"
        private const val EXTRA_ALBUM_ID = "album_id"
        private const val EXTRA_THUMB_URL = "thumb_url"
        private const val EXTRA_DURATION_SEC = "duration_sec"
        private const val EXTRA_DURATION_TEXT = "duration_text"
    }
}
