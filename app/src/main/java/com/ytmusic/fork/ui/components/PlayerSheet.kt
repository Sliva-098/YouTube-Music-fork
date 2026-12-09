package com.ytmusic.fork.ui.components

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.interaction.collectIsDraggedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.ThumbDown
import androidx.compose.material.icons.outlined.ThumbUp
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material.icons.rounded.KeyboardArrowDown
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Repeat
import androidx.compose.material.icons.rounded.RepeatOne
import androidx.compose.material.icons.rounded.Shuffle
import androidx.compose.material.icons.rounded.SkipNext
import androidx.compose.material.icons.rounded.SkipPrevious
import androidx.compose.material.icons.rounded.ThumbUp
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.util.lerp as lerpFloat
import kotlin.math.absoluteValue
import androidx.media3.common.Player
import com.ytmusic.fork.data.model.DownloadRecord
import com.ytmusic.fork.data.model.DownloadStatus
import com.ytmusic.fork.data.model.Track
import com.ytmusic.fork.data.prefs.PlaybackVisualId
import com.ytmusic.fork.data.wave.WaveConfig
import com.ytmusic.fork.playback.LiveAudioAnalyzer
import com.ytmusic.fork.playback.PlayerUiState
import com.ytmusic.fork.ui.theme.YtmBackground
import com.ytmusic.fork.ui.theme.YtmColors
import com.ytmusic.fork.ui.theme.YtmGreen
import com.ytmusic.fork.ui.theme.YtmRed
import com.ytmusic.fork.ui.theme.YtmTextPrimary
import com.ytmusic.fork.ui.theme.YtmTextSecondary

private enum class PlayerTab(val label: String) {
    PLAYER("ПЛЕЕР"),
    QUEUE("ДАЛЕЕ"),
    LYRICS("ТЕКСТ")
}

@Composable
fun MiniPlayerBar(
    state: PlayerUiState,
    onExpand: () -> Unit,
    onTogglePlayPause: () -> Unit,
    onNext: () -> Unit,
    onPrevious: () -> Unit,
    modifier: Modifier = Modifier
) {
    val track = state.currentTrack ?: return
    val palette = YtmColors.current
    val animatedTint by animateColorAsState(
        targetValue = if (palette.isLightweight) {
            palette.surface
        } else {
            lerp(palette.surfaceElevated, state.dominantColor, 0.25f)
        },
        animationSpec = tween(if (palette.isLightweight) 0 else 450),
        label = "miniTint"
    )
    var horizDrag by remember { mutableFloatStateOf(0f) }
    var vertDrag by remember { mutableFloatStateOf(0f) }

    Surface(
        color = animatedTint,
        shape = RoundedCornerShape(12.dp),
        tonalElevation = 6.dp,
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 8.dp, vertical = 4.dp)
            .pointerInput(track.videoId) {
                detectHorizontalDragGestures(
                    onDragStart = { horizDrag = 0f },
                    onHorizontalDrag = { _, dragAmount -> horizDrag += dragAmount },
                    onDragEnd = {
                        when {
                            horizDrag < -90f -> onNext()
                            horizDrag > 90f -> onPrevious()
                        }
                        horizDrag = 0f
                    }
                )
            }
            .pointerInput(Unit) {
                detectVerticalDragGestures(
                    onDragStart = { vertDrag = 0f },
                    onVerticalDrag = { _, dragAmount -> vertDrag += dragAmount },
                    onDragEnd = {
                        if (vertDrag < -45f) onExpand()
                        vertDrag = 0f
                    }
                )
            }
            .clickable(onClick = onExpand)
    ) {
        Column(modifier = Modifier.fillMaxWidth()) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 10.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                ArtworkImage(
                    url = track.thumbnailUrl,
                    contentDescription = track.title,
                    modifier = Modifier.size(46.dp),
                    cornerRadius = 8.dp
                )

                Spacer(modifier = Modifier.width(12.dp))

                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = track.title,
                        style = MaterialTheme.typography.bodyLarge.copy(fontWeight = FontWeight.SemiBold),
                        color = YtmTextPrimary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = track.artist.ifBlank { "YouTube Music" },
                        style = MaterialTheme.typography.bodyMedium,
                        color = YtmTextSecondary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }

                IconButton(onClick = onTogglePlayPause) {
                    if (state.isBuffering && !state.isPlaying) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(22.dp),
                            strokeWidth = 2.dp,
                            color = Color.White
                        )
                    } else {
                        Icon(
                            imageVector = if (state.isPlaying) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                            contentDescription = if (state.isPlaying) "Пауза" else "Воспроизвести",
                            tint = Color.White,
                            modifier = Modifier.size(28.dp)
                        )
                    }
                }

                IconButton(onClick = onNext) {
                    Icon(
                        imageVector = Icons.Rounded.SkipNext,
                        contentDescription = "Следующий",
                        tint = Color.White,
                        modifier = Modifier.size(26.dp)
                    )
                }
            }

            val progress = if (state.durationMs > 0L) {
                (state.positionMs.toFloat() / state.durationMs.toFloat()).coerceIn(0f, 1f)
            } else {
                0f
            }
            LinearProgressIndicator(
                progress = { progress },
                modifier = Modifier
                    .fillMaxWidth()
                    .height(2.dp),
                color = Color.White,
                trackColor = Color.White.copy(alpha = 0.16f)
            )
        }
    }
}

@Composable
fun FullScreenPlayerSheet(
    state: PlayerUiState,
    waveConfig: WaveConfig,
    selectedVisual: PlaybackVisualId,
    audioAnalyzer: LiveAudioAnalyzer,
    isLiked: Boolean,
    downloadRecord: DownloadRecord?,
    onCollapse: () -> Unit,
    onTogglePlayPause: () -> Unit,
    onNext: () -> Unit,
    onPrevious: () -> Unit,
    onSeek: (Long) -> Unit,
    onToggleShuffle: () -> Unit,
    onCycleRepeat: () -> Unit,
    onToggleLike: () -> Unit,
    onDislike: () -> Unit,
    onToggleDownload: () -> Unit,
    onStartTrackWave: () -> Unit,
    onTuneWave: () -> Unit,
    onShakeWave: () -> Unit,
    onOpenOptions: (Track) -> Unit,
    onQueueItemClick: (Int) -> Unit,
    onRemoveQueueItem: (Int) -> Unit
) {
    val track = state.currentTrack ?: return
    val palette = YtmColors.current
    var activeTab by remember { mutableStateOf(PlayerTab.PLAYER) }
    var dragDownOffset by remember { mutableFloatStateOf(0f) }

    val topBgColor by animateColorAsState(
        targetValue = if (palette.isLightweight) Color.Black else lerp(palette.waveGradientStart, state.dominantColor, 0.65f),
        animationSpec = tween(if (palette.isLightweight) 0 else 550),
        label = "playerTopBg"
    )
    val midBgColor by animateColorAsState(
        targetValue = if (palette.isLightweight) Color.Black else lerp(palette.surface, state.dominantColor, 0.25f),
        animationSpec = tween(if (palette.isLightweight) 0 else 550),
        label = "playerMidBg"
    )

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(
                if (palette.isLightweight) {
                    Brush.verticalGradient(listOf(Color.Black, Color.Black))
                } else {
                    Brush.verticalGradient(
                        colors = listOf(topBgColor, midBgColor, palette.background)
                    )
                }
            )
    ) {
        // Real-time rhythm-reactive visual behind album art & lyrics (genre-colored smoothly!)
        if (!palette.isLightweight && selectedVisual != PlaybackVisualId.OFF) {
            val (genrePrimary, genreSecondary) = resolveGenreVisualColors(
                waveConfig = if (state.isWaveMode) waveConfig else null,
                currentTrack = state.currentTrack,
                dominantColor = state.dominantColor,
                fallbackPrimary = lerp(state.dominantColor, Color.White, 0.45f),
                fallbackSecondary = palette.accentSecondary
            )
            PlaybackVisualCanvas(
                visualId = selectedVisual,
                analyzer = audioAnalyzer,
                isPlaying = state.isPlaying,
                accentOverride = genrePrimary,
                secondaryOverride = genreSecondary,
                centerYFraction = 0.44f,
                intensity = if (activeTab == PlayerTab.PLAYER) 0.78f else 0.45f,
                modifier = Modifier.fillMaxSize()
            )
        }

        Column(
            modifier = Modifier
                .fillMaxSize()
                .statusBarsPadding()
                .navigationBarsPadding()
        ) {
        // Official YT Music-style top bar (chevron down | segmented Песня/Текст pill | tune/menu)
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .pointerInput(Unit) {
                    detectVerticalDragGestures(
                        onDragStart = { dragDownOffset = 0f },
                        onVerticalDrag = { _, dragAmount -> dragDownOffset += dragAmount },
                        onDragEnd = {
                            if (dragDownOffset > 90f) onCollapse()
                            dragDownOffset = 0f
                        }
                    )
                }
                .padding(horizontal = 8.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            IconButton(onClick = onCollapse) {
                Icon(
                    imageVector = Icons.Rounded.KeyboardArrowDown,
                    contentDescription = "Свернуть",
                    tint = Color.White,
                    modifier = Modifier.size(28.dp)
                )
            }

            Column(
                modifier = Modifier.weight(1f),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                if (activeTab == PlayerTab.PLAYER && state.isWaveMode) {
                    Surface(
                        color = Color.Black.copy(alpha = 0.28f),
                        shape = RoundedCornerShape(18.dp),
                        border = BorderStroke(1.dp, Color.White.copy(alpha = 0.12f))
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 14.dp, vertical = 6.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            FlowingWaveIcon(
                                tint = palette.accent,
                                size = 15.dp,
                                filled = true
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(
                                text = if (state.waveSeedTrack != null) {
                                    "Волна · ${state.waveSeedTrack.title}"
                                } else {
                                    "Моя волна"
                                },
                                style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
                                color = Color.White,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                } else {
                    // Official YT Music top center segmented pill (Трек | Текст)
                    Surface(
                        color = Color.Black.copy(alpha = 0.28f),
                        shape = RoundedCornerShape(18.dp),
                        border = BorderStroke(1.dp, Color.White.copy(alpha = 0.08f))
                    ) {
                        Row(
                            modifier = Modifier.padding(2.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            val isSongTab = activeTab != PlayerTab.LYRICS
                            Box(
                                modifier = Modifier
                                    .clip(RoundedCornerShape(16.dp))
                                    .background(if (isSongTab) Color.White.copy(alpha = 0.18f) else Color.Transparent)
                                    .clickable { activeTab = PlayerTab.PLAYER }
                                    .padding(horizontal = 14.dp, vertical = 5.dp)
                            ) {
                                Text(
                                    text = "Трек",
                                    style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
                                    color = if (isSongTab) Color.White else Color.White.copy(alpha = 0.6f)
                                )
                            }
                            Box(
                                modifier = Modifier
                                    .clip(RoundedCornerShape(16.dp))
                                    .background(if (!isSongTab) Color.White.copy(alpha = 0.18f) else Color.Transparent)
                                    .clickable { activeTab = PlayerTab.LYRICS }
                                    .padding(horizontal = 14.dp, vertical = 5.dp)
                            ) {
                                Text(
                                    text = "Текст",
                                    style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
                                    color = if (!isSongTab) Color.White else Color.White.copy(alpha = 0.6f)
                                )
                            }
                        }
                    }
                }
            }

            if (state.isWaveMode) {
                IconButton(onClick = onTuneWave) {
                    Icon(
                        imageVector = Icons.Rounded.Tune,
                        contentDescription = "Настроить волну",
                        tint = Color.White,
                        modifier = Modifier.size(22.dp)
                    )
                }
            }

            IconButton(onClick = { onOpenOptions(track) }) {
                Icon(
                    imageVector = Icons.Rounded.MoreVert,
                    contentDescription = "Ещё",
                    tint = Color.White,
                    modifier = Modifier.size(24.dp)
                )
            }
        }

        // Main content area
        Box(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
        ) {
            when (activeTab) {
                PlayerTab.PLAYER -> {
                    PlayerMainContent(
                        state = state,
                        track = track,
                        isLiked = isLiked,
                        downloadRecord = downloadRecord,
                        onCollapse = onCollapse,
                        onTogglePlayPause = onTogglePlayPause,
                        onNext = onNext,
                        onPrevious = onPrevious,
                        onQueueItemClick = onQueueItemClick,
                        onSeek = onSeek,
                        onToggleShuffle = onToggleShuffle,
                        onCycleRepeat = onCycleRepeat,
                        onToggleLike = onToggleLike,
                        onDislike = onDislike,
                        onToggleDownload = onToggleDownload,
                        onStartTrackWave = onStartTrackWave,
                        onShakeWave = onShakeWave
                    )
                }

                PlayerTab.QUEUE -> {
                    QueueTabContent(
                        state = state,
                        onTogglePlayPause = onTogglePlayPause,
                        onQueueItemClick = onQueueItemClick,
                        onRemoveQueueItem = onRemoveQueueItem
                    )
                }

                PlayerTab.LYRICS -> {
                    LyricsTabContent(
                        state = state,
                        onSeek = onSeek,
                        onTogglePlayPause = onTogglePlayPause
                    )
                }
            }
        }

        // Official YT Music rounded-top bottom sheet bar (ПЛЕЕР / ДАЛЕЕ / ТЕКСТ)
        Surface(
            color = Color.White.copy(alpha = 0.08f),
            shape = RoundedCornerShape(topStart = 20.dp, topEnd = 20.dp),
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 8.dp, bottom = 10.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Box(
                    modifier = Modifier
                        .width(34.dp)
                        .height(3.5.dp)
                        .clip(CircleShape)
                        .background(Color.White.copy(alpha = 0.28f))
                )
                Spacer(modifier = Modifier.height(6.dp))
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp),
                    horizontalArrangement = Arrangement.SpaceEvenly
                ) {
                    PlayerTab.entries.forEach { tab ->
                        val selected = tab == activeTab
                        Column(
                            modifier = Modifier
                                .clip(RoundedCornerShape(10.dp))
                                .clickable { activeTab = tab }
                                .padding(horizontal = 18.dp, vertical = 4.dp),
                            horizontalAlignment = Alignment.CenterHorizontally
                        ) {
                            Text(
                                text = tab.label,
                                style = MaterialTheme.typography.labelMedium.copy(
                                    fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                                    letterSpacing = 0.7.sp
                                ),
                                color = if (selected) Color.White else Color.White.copy(alpha = 0.58f)
                            )
                            Spacer(modifier = Modifier.height(4.dp))
                            Box(
                                modifier = Modifier
                                    .width(24.dp)
                                    .height(2.dp)
                                    .clip(CircleShape)
                                    .background(if (selected) Color.White else Color.Transparent)
                            )
                        }
                    }
                }
            }
        }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun PlayerMainContent(
    state: PlayerUiState,
    track: Track,
    isLiked: Boolean,
    downloadRecord: DownloadRecord?,
    onCollapse: () -> Unit,
    onTogglePlayPause: () -> Unit,
    onNext: () -> Unit,
    onPrevious: () -> Unit,
    onQueueItemClick: (Int) -> Unit,
    onSeek: (Long) -> Unit,
    onToggleShuffle: () -> Unit,
    onCycleRepeat: () -> Unit,
    onToggleLike: () -> Unit,
    onDislike: () -> Unit,
    onToggleDownload: () -> Unit,
    onStartTrackWave: () -> Unit,
    onShakeWave: () -> Unit
) {
    val palette = YtmColors.current
    var isScrubbing by remember { mutableStateOf(false) }
    var scrubPosition by remember { mutableFloatStateOf(0f) }
    var artDragY by remember { mutableFloatStateOf(0f) }

    // Real HorizontalPager over the live queue — smooth physical 1:1 YT Music swipe animation!
    val queueTracks = remember(state.queue, track.videoId) {
        if (state.queue.isNotEmpty()) state.queue else listOf(track)
    }
    val safeCurrentIndex = state.currentIndex.coerceIn(0, (queueTracks.size - 1).coerceAtLeast(0))
    val pagerState = rememberPagerState(
        initialPage = safeCurrentIndex,
        pageCount = { queueTracks.size }
    )
    val isPagerDragged by pagerState.interactionSource.collectIsDraggedAsState()
    var pendingUserSwipe by remember { mutableStateOf(false) }

    LaunchedEffect(isPagerDragged) {
        if (isPagerDragged) pendingUserSwipe = true
    }

    // Sync Player -> Pager (smoothly slide artwork when Next/Prev pressed or track auto-advances)
    LaunchedEffect(safeCurrentIndex, queueTracks.size) {
        if (safeCurrentIndex in queueTracks.indices &&
            pagerState.currentPage != safeCurrentIndex &&
            !pagerState.isScrollInProgress
        ) {
            val diff = (pagerState.currentPage - safeCurrentIndex).absoluteValue
            if (diff == 1) {
                pagerState.animateScrollToPage(safeCurrentIndex)
            } else {
                pagerState.scrollToPage(safeCurrentIndex)
            }
        }
    }

    // Sync Pager -> Player (only when the user physically swiped the artwork!)
    LaunchedEffect(pagerState.settledPage, pagerState.isScrollInProgress) {
        if (!pagerState.isScrollInProgress && pendingUserSwipe) {
            pendingUserSwipe = false
            val targetPage = pagerState.settledPage
            if (targetPage != safeCurrentIndex && targetPage in queueTracks.indices) {
                onQueueItemClick(targetPage)
            }
        }
    }

    Column(
        modifier = Modifier.fillMaxSize(),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.SpaceBetween
    ) {
        Spacer(modifier = Modifier.height(6.dp))

        // Full-width Smooth Swipeable Album Artwork Carousel (1:1 YT Music ViewPager feel)
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .weight(1f, fill = false)
                .padding(vertical = 8.dp)
                .pointerInput(Unit) {
                    detectVerticalDragGestures(
                        onDragStart = { artDragY = 0f },
                        onVerticalDrag = { _, amount -> artDragY += amount },
                        onDragEnd = {
                            if (artDragY > 120f) onCollapse()
                            artDragY = 0f
                        }
                    )
                },
            contentAlignment = Alignment.Center
        ) {
            HorizontalPager(
                state = pagerState,
                contentPadding = PaddingValues(horizontal = 24.dp),
                pageSpacing = 16.dp,
                beyondViewportPageCount = 1,
                modifier = Modifier.fillMaxWidth()
            ) { page ->
                val pageTrack = queueTracks.getOrElse(page) { track }
                val pageOffset = ((pagerState.currentPage - page) + pagerState.currentPageOffsetFraction).absoluteValue
                val scale = lerpFloat(0.90f, 1f, 1f - pageOffset.coerceIn(0f, 1f))
                val alpha = lerpFloat(0.55f, 1f, 1f - pageOffset.coerceIn(0f, 1f))

                Box(
                    modifier = Modifier.fillMaxWidth(),
                    contentAlignment = Alignment.Center
                ) {
                    ArtworkImage(
                        url = pageTrack.thumbnailUrl,
                        contentDescription = pageTrack.title,
                        cornerRadius = 12.dp,
                        modifier = Modifier
                            .fillMaxWidth()
                            .aspectRatio(1f)
                            .graphicsLayer {
                                scaleX = scale
                                scaleY = scale
                                this.alpha = alpha
                            }
                            .shadow(22.dp, RoundedCornerShape(12.dp))
                    )
                }
            }
        }

        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp)
        ) {
            // Smooth crossfade on Title & Artist (exact official YT Music typography)
            AnimatedContent(
                targetState = track,
                transitionSpec = { fadeIn(tween(220)) togetherWith fadeOut(tween(150)) },
                contentKey = { it.videoId },
                label = "playerTitleCrossfade"
            ) { displayTrack ->
                Column(modifier = Modifier.fillMaxWidth()) {
                    Text(
                        text = displayTrack.title,
                        style = MaterialTheme.typography.headlineMedium.copy(
                            fontSize = 24.sp,
                            fontWeight = FontWeight.Bold
                        ),
                        color = Color.White,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Spacer(modifier = Modifier.height(3.dp))
                    Text(
                        text = displayTrack.artist.ifBlank { "YouTube Music" },
                        style = MaterialTheme.typography.bodyLarge.copy(
                            fontSize = 16.sp,
                            fontWeight = FontWeight.Normal
                        ),
                        color = Color.White.copy(alpha = 0.72f),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }

            Spacer(modifier = Modifier.height(14.dp))

            // Official YT Music translucent 36dp action pills (Волна по треку, combined 👍|👎, Скачать, Встряхнуть)
            LazyRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                item {
                    val isTrackWaveForThis = state.isWaveMode && state.waveSeedTrack?.videoId == track.videoId
                    val isWaveBusy = state.isLoadingWave && isTrackWaveForThis
                    Surface(
                        color = if (isTrackWaveForThis) {
                            palette.accent.copy(alpha = 0.28f)
                        } else {
                            palette.accent.copy(alpha = 0.16f)
                        },
                        shape = RoundedCornerShape(18.dp),
                        border = BorderStroke(
                            width = 1.dp,
                            color = if (isTrackWaveForThis) {
                                palette.accent.copy(alpha = 0.8f)
                            } else {
                                palette.accent.copy(alpha = 0.45f)
                            }
                        ),
                        modifier = Modifier
                            .height(36.dp)
                            .clip(RoundedCornerShape(18.dp))
                            .clickable(onClick = onStartTrackWave)
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 13.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            if (isWaveBusy) {
                                CircularProgressIndicator(
                                    modifier = Modifier.size(15.dp),
                                    strokeWidth = 2.dp,
                                    color = Color.White
                                )
                            } else {
                                FlowingWaveIcon(
                                    tint = if (isTrackWaveForThis) Color.White else palette.accent,
                                    size = 16.dp,
                                    filled = isTrackWaveForThis
                                )
                            }
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(
                                text = when {
                                    isWaveBusy -> "Подбираем…"
                                    isTrackWaveForThis -> "По треку ✓"
                                    else -> "Волна по треку"
                                },
                                style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
                                color = Color.White
                            )
                        }
                    }
                }
                // Official YouTube Music combined Like | Dislike pill!
                item {
                    Surface(
                        color = Color.White.copy(alpha = 0.12f),
                        shape = RoundedCornerShape(18.dp),
                        modifier = Modifier.height(36.dp)
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Row(
                                modifier = Modifier
                                    .clip(RoundedCornerShape(topStart = 18.dp, bottomStart = 18.dp))
                                    .clickable(onClick = onToggleLike)
                                    .padding(start = 13.dp, end = 11.dp, top = 8.dp, bottom = 8.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Icon(
                                    imageVector = if (isLiked) Icons.Rounded.ThumbUp else Icons.Outlined.ThumbUp,
                                    contentDescription = "Нравится",
                                    tint = Color.White,
                                    modifier = Modifier.size(18.dp)
                                )
                                if (isLiked) {
                                    Spacer(modifier = Modifier.width(5.dp))
                                    Text(
                                        text = "Нравится",
                                        style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
                                        color = Color.White
                                    )
                                }
                            }
                            Box(
                                modifier = Modifier
                                    .width(1.dp)
                                    .height(18.dp)
                                    .background(Color.White.copy(alpha = 0.22f))
                            )
                            Box(
                                modifier = Modifier
                                    .clip(RoundedCornerShape(topEnd = 18.dp, bottomEnd = 18.dp))
                                    .clickable(onClick = onDislike)
                                    .padding(start = 11.dp, end = 13.dp, top = 8.dp, bottom = 8.dp),
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(
                                    imageVector = Icons.Outlined.ThumbDown,
                                    contentDescription = "Не нравится",
                                    tint = Color.White.copy(alpha = 0.9f),
                                    modifier = Modifier.size(18.dp)
                                )
                            }
                        }
                    }
                }
                item {
                    val dlStatus = downloadRecord?.status
                    val dlLabel = when (dlStatus) {
                        DownloadStatus.DOWNLOADED -> "Скачано"
                        DownloadStatus.DOWNLOADING -> "${((downloadRecord.progress) * 100).toInt()}%"
                        DownloadStatus.QUEUED -> "Очередь..."
                        DownloadStatus.FAILED -> "Повторить"
                        else -> "Скачать"
                    }
                    Surface(
                        color = if (dlStatus == DownloadStatus.DOWNLOADED) YtmGreen.copy(alpha = 0.2f) else Color.White.copy(alpha = 0.12f),
                        shape = RoundedCornerShape(18.dp),
                        modifier = Modifier
                            .height(36.dp)
                            .clip(RoundedCornerShape(18.dp))
                            .clickable(onClick = onToggleDownload)
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 13.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            when (dlStatus) {
                                DownloadStatus.DOWNLOADED -> Icon(
                                    imageVector = Icons.Rounded.CheckCircle,
                                    contentDescription = null,
                                    tint = YtmGreen,
                                    modifier = Modifier.size(17.dp)
                                )
                                DownloadStatus.DOWNLOADING, DownloadStatus.QUEUED -> CircularProgressIndicator(
                                    progress = { (downloadRecord.progress).coerceIn(0.05f, 1f) },
                                    modifier = Modifier.size(15.dp),
                                    strokeWidth = 2.dp,
                                    color = Color.White
                                )
                                else -> Icon(
                                    imageVector = Icons.Rounded.Download,
                                    contentDescription = null,
                                    tint = Color.White,
                                    modifier = Modifier.size(17.dp)
                                )
                            }
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(
                                text = dlLabel,
                                style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
                                color = if (dlStatus == DownloadStatus.DOWNLOADED) YtmGreen else Color.White
                            )
                        }
                    }
                }
                if (state.isWaveMode) {
                    item {
                        Surface(
                            color = Color.White.copy(alpha = 0.12f),
                            shape = RoundedCornerShape(18.dp),
                            modifier = Modifier
                                .height(36.dp)
                                .clip(RoundedCornerShape(18.dp))
                                .clickable(onClick = onShakeWave)
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 13.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.Refresh,
                                    contentDescription = null,
                                    tint = Color.White,
                                    modifier = Modifier.size(17.dp)
                                )
                                Spacer(modifier = Modifier.width(6.dp))
                                Text(
                                    text = "Встряхнуть",
                                    style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
                                    color = Color.White
                                )
                            }
                        }
                    }
                }
            }

            Spacer(modifier = Modifier.height(10.dp))

            // Official YT Music Seekbar & Timestamps
            val totalMs = state.durationMs.coerceAtLeast(1L)
            val displayPosMs = if (isScrubbing) {
                (scrubPosition * totalMs).toLong()
            } else {
                state.positionMs.coerceIn(0L, totalMs)
            }
            val sliderValue = if (isScrubbing) {
                scrubPosition
            } else {
                (displayPosMs.toFloat() / totalMs.toFloat()).coerceIn(0f, 1f)
            }
            val bufferedFraction = (state.bufferedPositionMs.toFloat() / totalMs.toFloat()).coerceIn(0f, 1f)
            val thumbSize by animateDpAsState(
                targetValue = if (isScrubbing) 16.dp else 12.dp,
                animationSpec = tween(140),
                label = "seekThumbSize"
            )

            Slider(
                value = sliderValue,
                onValueChange = {
                    isScrubbing = true
                    scrubPosition = it
                },
                onValueChangeFinished = {
                    isScrubbing = false
                    onSeek((scrubPosition * totalMs).toLong())
                },
                thumb = {
                    Box(
                        modifier = Modifier
                            .size(thumbSize)
                            .clip(CircleShape)
                            .background(Color.White)
                    )
                },
                track = { sliderState ->
                    val fraction = ((sliderState.value - sliderState.valueRange.start) /
                        (sliderState.valueRange.endInclusive - sliderState.valueRange.start)
                            .coerceAtLeast(0.0001f)).coerceIn(0f, 1f)
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(3.dp)
                            .clip(CircleShape)
                            .background(Color.White.copy(alpha = 0.20f))
                    ) {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth(bufferedFraction)
                                .height(3.dp)
                                .clip(CircleShape)
                                .background(Color.White.copy(alpha = 0.42f))
                        )
                        Box(
                            modifier = Modifier
                                .fillMaxWidth(fraction)
                                .height(3.dp)
                                .clip(CircleShape)
                                .background(Color.White)
                        )
                    }
                },
                modifier = Modifier.fillMaxWidth()
            )

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 2.dp),
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text(
                    text = formatDuration(displayPosMs),
                    style = MaterialTheme.typography.labelMedium.copy(fontSize = 12.sp),
                    color = Color.White.copy(alpha = 0.68f)
                )
                Text(
                    text = formatDuration(state.durationMs),
                    style = MaterialTheme.typography.labelMedium.copy(fontSize = 12.sp),
                    color = Color.White.copy(alpha = 0.68f)
                )
            }

            Spacer(modifier = Modifier.height(10.dp))

            // Official YT Music Transport Controls (exact proportions: 72dp white Play circle, white active dots)
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                IconButton(
                    onClick = onToggleShuffle,
                    modifier = Modifier.size(48.dp)
                ) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Icon(
                            imageVector = Icons.Rounded.Shuffle,
                            contentDescription = "Перемешать",
                            tint = if (state.shuffleEnabled) Color.White else Color.White.copy(alpha = 0.62f),
                            modifier = Modifier.size(24.dp)
                        )
                        if (state.shuffleEnabled) {
                            Spacer(modifier = Modifier.height(3.dp))
                            Box(
                                modifier = Modifier
                                    .size(4.dp)
                                    .clip(CircleShape)
                                    .background(Color.White)
                            )
                        }
                    }
                }

                IconButton(
                    onClick = onPrevious,
                    modifier = Modifier.size(54.dp)
                ) {
                    Icon(
                        imageVector = Icons.Rounded.SkipPrevious,
                        contentDescription = "Предыдущий",
                        tint = Color.White,
                        modifier = Modifier.size(36.dp)
                    )
                }

                Box(
                    modifier = Modifier
                        .size(72.dp)
                        .clip(CircleShape)
                        .background(Color.White)
                        .clickable(onClick = onTogglePlayPause),
                    contentAlignment = Alignment.Center
                ) {
                    if (state.isBuffering && !state.isPlaying) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(28.dp),
                            strokeWidth = 3.dp,
                            color = Color.Black
                        )
                    } else {
                        Icon(
                            imageVector = if (state.isPlaying) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                            contentDescription = if (state.isPlaying) "Пауза" else "Воспроизвести",
                            tint = Color.Black,
                            modifier = Modifier.size(38.dp)
                        )
                    }
                }

                IconButton(
                    onClick = onNext,
                    modifier = Modifier.size(54.dp)
                ) {
                    Icon(
                        imageVector = Icons.Rounded.SkipNext,
                        contentDescription = "Следующий",
                        tint = Color.White,
                        modifier = Modifier.size(36.dp)
                    )
                }

                IconButton(
                    onClick = onCycleRepeat,
                    modifier = Modifier.size(48.dp)
                ) {
                    val repeatIcon = if (state.repeatMode == Player.REPEAT_MODE_ONE) {
                        Icons.Rounded.RepeatOne
                    } else {
                        Icons.Rounded.Repeat
                    }
                    val isRepeatActive = state.repeatMode != Player.REPEAT_MODE_OFF
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Icon(
                            imageVector = repeatIcon,
                            contentDescription = "Повтор",
                            tint = if (isRepeatActive) Color.White else Color.White.copy(alpha = 0.62f),
                            modifier = Modifier.size(24.dp)
                        )
                        if (isRepeatActive) {
                            Spacer(modifier = Modifier.height(3.dp))
                            Box(
                                modifier = Modifier
                                    .size(4.dp)
                                    .clip(CircleShape)
                                    .background(Color.White)
                            )
                        }
                    }
                }
            }

            Spacer(modifier = Modifier.height(14.dp))
        }
    }
}

@Composable
private fun CompactNowPlayingStrip(
    state: PlayerUiState,
    onTogglePlayPause: () -> Unit
) {
    val track = state.currentTrack ?: return
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .background(Color.Black.copy(alpha = 0.25f))
            .padding(horizontal = 16.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        ArtworkImage(
            url = track.thumbnailUrl,
            contentDescription = track.title,
            modifier = Modifier.size(44.dp),
            cornerRadius = 6.dp
        )
        Spacer(modifier = Modifier.width(12.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = track.title,
                style = MaterialTheme.typography.bodyLarge.copy(fontWeight = FontWeight.SemiBold),
                color = Color.White,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                text = track.artist,
                style = MaterialTheme.typography.bodyMedium,
                color = Color.White.copy(alpha = 0.7f),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
        IconButton(onClick = onTogglePlayPause) {
            Icon(
                imageVector = if (state.isPlaying) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                contentDescription = null,
                tint = Color.White,
                modifier = Modifier.size(28.dp)
            )
        }
    }
}

@Composable
private fun QueueTabContent(
    state: PlayerUiState,
    onTogglePlayPause: () -> Unit,
    onQueueItemClick: (Int) -> Unit,
    onRemoveQueueItem: (Int) -> Unit
) {
    Column(modifier = Modifier.fillMaxSize()) {
        CompactNowPlayingStrip(state = state, onTogglePlayPause = onTogglePlayPause)

        if (state.queue.isEmpty()) {
            Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                Text("Очередь пуста", color = Color.White.copy(alpha = 0.65f))
            }
        } else {
            LazyColumn(
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(vertical = 8.dp)
            ) {
                itemsIndexed(
                    items = state.queue,
                    key = { idx, item -> "q_${idx}_${item.videoId}" }
                ) { index, item ->
                    val isCurrent = index == state.currentIndex
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .background(if (isCurrent) Color.White.copy(alpha = 0.12f) else Color.Transparent)
                            .clickable { onQueueItemClick(index) }
                            .padding(horizontal = 16.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Box(modifier = Modifier.size(46.dp)) {
                            ArtworkImage(
                                url = item.thumbnailUrl,
                                contentDescription = item.title,
                                modifier = Modifier.fillMaxSize(),
                                cornerRadius = 6.dp
                            )
                            if (isCurrent) {
                                Box(
                                    modifier = Modifier
                                        .fillMaxSize()
                                        .clip(RoundedCornerShape(6.dp))
                                        .background(Color.Black.copy(alpha = 0.55f)),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.GraphicEq,
                                        contentDescription = null,
                                        tint = YtmRed,
                                        modifier = Modifier.size(20.dp)
                                    )
                                }
                            }
                        }
                        Spacer(modifier = Modifier.width(12.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = item.title,
                                style = MaterialTheme.typography.bodyLarge.copy(
                                    fontWeight = if (isCurrent) FontWeight.Bold else FontWeight.Medium
                                ),
                                color = if (isCurrent) YtmRed else Color.White,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                text = item.artist,
                                style = MaterialTheme.typography.bodyMedium,
                                color = Color.White.copy(alpha = 0.68f),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                        if (!isCurrent) {
                            IconButton(onClick = { onRemoveQueueItem(index) }) {
                                Icon(
                                    imageVector = Icons.Rounded.Close,
                                    contentDescription = "Убрать",
                                    tint = Color.White.copy(alpha = 0.6f),
                                    modifier = Modifier.size(18.dp)
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun LyricsTabContent(
    state: PlayerUiState,
    onSeek: (Long) -> Unit,
    onTogglePlayPause: () -> Unit
) {
    val listState = rememberLazyListState()
    val lyrics = state.lyrics

    val activeLineIndex = remember(lyrics.syncedLines, state.positionMs) {
        if (lyrics.syncedLines.isEmpty()) -1
        else lyrics.syncedLines.indexOfLast { it.timeMs <= state.positionMs + 250L }
    }

    LaunchedEffect(activeLineIndex) {
        if (activeLineIndex >= 0) {
            listState.animateScrollToItem((activeLineIndex - 2).coerceAtLeast(0))
        }
    }

    Column(modifier = Modifier.fillMaxSize()) {
        CompactNowPlayingStrip(state = state, onTogglePlayPause = onTogglePlayPause)

        when {
            state.isLoadingLyrics -> {
                Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    CircularProgressIndicator(color = Color.White)
                }
            }
            lyrics.syncedLines.isNotEmpty() -> {
                LazyColumn(
                    state = listState,
                    modifier = Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(horizontal = 24.dp, vertical = 28.dp),
                    verticalArrangement = Arrangement.spacedBy(16.dp)
                ) {
                    itemsIndexed(lyrics.syncedLines) { idx, line ->
                        val isActive = idx == activeLineIndex
                        val color by animateColorAsState(
                            targetValue = when {
                                isActive -> Color.White
                                idx < activeLineIndex -> Color.White.copy(alpha = 0.45f)
                                else -> Color.White.copy(alpha = 0.55f)
                            },
                            label = "lyricColor"
                        )
                        Text(
                            text = line.text,
                            fontSize = if (isActive) 22.sp else 18.sp,
                            lineHeight = if (isActive) 30.sp else 26.sp,
                            fontWeight = if (isActive) FontWeight.Bold else FontWeight.Medium,
                            color = color,
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(8.dp))
                                .clickable { onSeek(line.timeMs) }
                                .padding(vertical = 2.dp)
                        )
                    }
                    item {
                        Text(
                            text = "Источник: ${lyrics.source}",
                            style = MaterialTheme.typography.labelMedium,
                            color = Color.White.copy(alpha = 0.4f),
                            modifier = Modifier.padding(top = 16.dp)
                        )
                    }
                }
            }
            lyrics.plainLyrics.isNotBlank() -> {
                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .verticalScroll(rememberScrollState())
                        .padding(horizontal = 24.dp, vertical = 24.dp)
                ) {
                    Text(
                        text = lyrics.plainLyrics,
                        fontSize = 18.sp,
                        lineHeight = 28.sp,
                        color = Color.White.copy(alpha = 0.92f)
                    )
                    if (lyrics.source.isNotBlank()) {
                        Spacer(modifier = Modifier.height(20.dp))
                        Text(
                            text = "Источник: ${lyrics.source}",
                            style = MaterialTheme.typography.labelMedium,
                            color = Color.White.copy(alpha = 0.45f)
                        )
                    }
                }
            }
            else -> {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(32.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = "Текст для этого трека не найден",
                        style = MaterialTheme.typography.bodyLarge,
                        color = Color.White.copy(alpha = 0.65f),
                        textAlign = TextAlign.Center
                    )
                }
            }
        }
    }
}

@Composable
private fun PlayerActionPill(
    icon: ImageVector,
    label: String,
    tint: Color,
    backgroundColor: Color,
    onClick: () -> Unit
) {
    Surface(
        color = backgroundColor,
        shape = RoundedCornerShape(20.dp),
        modifier = Modifier
            .clip(RoundedCornerShape(20.dp))
            .clickable(onClick = onClick)
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 14.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = tint,
                modifier = Modifier.size(18.dp)
            )
            Spacer(modifier = Modifier.width(6.dp))
            Text(
                text = label,
                style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
                color = tint
            )
        }
    }
}
