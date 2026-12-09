package com.ytmusic.fork.ui.components

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.unit.IntOffset
import androidx.activity.compose.BackHandler
import kotlinx.coroutines.launch
import kotlin.math.roundToInt
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Login
import androidx.compose.material.icons.automirrored.rounded.Logout
import androidx.compose.material.icons.automirrored.rounded.PlaylistAdd
import androidx.compose.material.icons.automirrored.rounded.QueueMusic
import androidx.compose.material.icons.rounded.AccountCircle
import androidx.compose.material.icons.rounded.Album
import androidx.compose.material.icons.rounded.BatteryChargingFull
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.CleaningServices
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.Explicit
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material.icons.rounded.FavoriteBorder
import androidx.compose.material.icons.rounded.FolderOpen
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material.icons.rounded.MusicNote
import androidx.compose.material.icons.rounded.Person
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.ThumbDown
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil3.compose.AsyncImage
import com.ytmusic.fork.data.model.AccountInfo
import com.ytmusic.fork.data.model.CardType
import com.ytmusic.fork.data.model.DownloadRecord
import com.ytmusic.fork.data.model.DownloadStatus
import com.ytmusic.fork.data.model.HomeSection
import com.ytmusic.fork.data.model.MusicCardItem
import com.ytmusic.fork.data.model.Track
import com.ytmusic.fork.data.prefs.AppThemeId
import com.ytmusic.fork.data.prefs.PlaybackVisualId
import com.ytmusic.fork.ui.theme.YtmColors
import com.ytmusic.fork.ui.theme.YtmDivider
import com.ytmusic.fork.ui.theme.YtmGreen
import com.ytmusic.fork.ui.theme.YtmRed
import com.ytmusic.fork.ui.theme.YtmSurface
import com.ytmusic.fork.ui.theme.YtmSurfaceElevated
import com.ytmusic.fork.ui.theme.YtmTextPrimary
import com.ytmusic.fork.ui.theme.YtmTextSecondary
import com.ytmusic.fork.ui.theme.paletteForTheme
import java.util.Locale

@Composable
fun YtmTopBar(
    title: String? = null,
    accountInfo: AccountInfo,
    onSearchClick: () -> Unit,
    onAccountClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Row(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        if (title == null) {
            val palette = YtmColors.current
            Box(
                modifier = Modifier
                    .size(30.dp)
                    .clip(CircleShape)
                    .background(if (palette.isLightweight) Color.White else palette.accent),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = Icons.Rounded.PlayArrow,
                    contentDescription = null,
                    tint = if (palette.isLightweight) Color.Black else Color.White,
                    modifier = Modifier.size(20.dp)
                )
            }
            Spacer(modifier = Modifier.width(8.dp))
            Text(
                text = "Music",
                style = MaterialTheme.typography.headlineMedium,
                color = palette.textPrimary
            )
        } else {
            Text(
                text = title,
                style = MaterialTheme.typography.headlineMedium,
                color = YtmTextPrimary
            )
        }

        Spacer(modifier = Modifier.weight(1f))

        IconButton(onClick = onSearchClick) {
            Icon(
                imageVector = Icons.Rounded.Search,
                contentDescription = "Поиск",
                tint = YtmTextPrimary,
                modifier = Modifier.size(26.dp)
            )
        }

        Spacer(modifier = Modifier.width(4.dp))

        Box(
            modifier = Modifier
                .size(34.dp)
                .clip(CircleShape)
                .background(YtmSurfaceElevated)
                .clickable(onClick = onAccountClick),
            contentAlignment = Alignment.Center
        ) {
            if (accountInfo.isSignedIn && accountInfo.avatarUrl.isNotBlank()) {
                AsyncImage(
                    model = accountInfo.avatarUrl,
                    contentDescription = "Аккаунт",
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize()
                )
            } else {
                Icon(
                    imageVector = Icons.Rounded.AccountCircle,
                    contentDescription = "Аккаунт",
                    tint = if (accountInfo.isSignedIn) YtmRed else YtmTextSecondary,
                    modifier = Modifier.size(30.dp)
                )
            }
        }
    }
}

@Composable
fun ArtworkImage(
    url: String,
    contentDescription: String?,
    modifier: Modifier = Modifier,
    cornerRadius: Dp = 8.dp,
    isCircular: Boolean = false
) {
    val shape = if (isCircular) CircleShape else RoundedCornerShape(cornerRadius)
    Box(
        modifier = modifier
            .clip(shape)
            .background(YtmSurfaceElevated),
        contentAlignment = Alignment.Center
    ) {
        Icon(
            imageVector = Icons.Rounded.MusicNote,
            contentDescription = null,
            tint = YtmTextSecondary.copy(alpha = 0.4f),
            modifier = Modifier.size(28.dp)
        )
        if (url.isNotBlank()) {
            AsyncImage(
                model = url,
                contentDescription = contentDescription,
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize()
            )
        }
    }
}

@Composable
fun TrackRow(
    track: Track,
    isCurrent: Boolean,
    isPlaying: Boolean,
    downloadRecord: DownloadRecord?,
    onClick: () -> Unit,
    onMoreClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Row(
        modifier = modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(horizontal = 16.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(modifier = Modifier.size(52.dp)) {
            ArtworkImage(
                url = track.thumbnailUrl,
                contentDescription = track.title,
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
                        imageVector = if (isPlaying) Icons.Rounded.GraphicEq else Icons.Rounded.PlayArrow,
                        contentDescription = null,
                        tint = YtmRed,
                        modifier = Modifier.size(24.dp)
                    )
                }
            }
        }

        Spacer(modifier = Modifier.width(12.dp))

        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = track.title,
                style = MaterialTheme.typography.bodyLarge.copy(
                    fontWeight = if (isCurrent) FontWeight.Bold else FontWeight.Medium
                ),
                color = if (isCurrent) YtmRed else YtmTextPrimary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Spacer(modifier = Modifier.height(2.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                if (downloadRecord?.status == DownloadStatus.DOWNLOADED) {
                    Icon(
                        imageVector = Icons.Rounded.CheckCircle,
                        contentDescription = "Скачано",
                        tint = YtmGreen,
                        modifier = Modifier
                            .size(14.dp)
                            .padding(end = 3.dp)
                    )
                }
                if (track.isExplicit) {
                    Icon(
                        imageVector = Icons.Rounded.Explicit,
                        contentDescription = "Explicit",
                        tint = YtmTextSecondary,
                        modifier = Modifier
                            .size(14.dp)
                            .padding(end = 3.dp)
                    )
                }
                val subtitle = listOf(track.artist, track.durationText)
                    .filter { it.isNotBlank() }
                    .joinToString(" • ")
                Text(
                    text = subtitle.ifBlank { "Трек" },
                    style = MaterialTheme.typography.bodyMedium,
                    color = YtmTextSecondary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }

        if (downloadRecord?.status == DownloadStatus.DOWNLOADING || downloadRecord?.status == DownloadStatus.QUEUED) {
            CircularProgressIndicator(
                progress = { downloadRecord.progress.coerceIn(0.05f, 1f) },
                modifier = Modifier
                    .padding(end = 6.dp)
                    .size(20.dp),
                strokeWidth = 2.dp,
                color = YtmRed
            )
        }

        IconButton(onClick = onMoreClick) {
            Icon(
                imageVector = Icons.Rounded.MoreVert,
                contentDescription = "Ещё",
                tint = YtmTextSecondary,
                modifier = Modifier.size(20.dp)
            )
        }
    }
}

@Composable
fun MusicSectionBlock(
    section: HomeSection,
    currentTrackId: String?,
    isPlaying: Boolean,
    downloads: Map<String, DownloadRecord>,
    onTrackClick: (Track, List<Track>) -> Unit,
    onCardClick: (MusicCardItem) -> Unit,
    onTrackMoreClick: (Track) -> Unit,
    modifier: Modifier = Modifier
) {
    Column(modifier = modifier.fillMaxWidth()) {
        Column(modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp)) {
            if (section.subtitle.isNotBlank()) {
                Text(
                    text = section.subtitle.uppercase(Locale.getDefault()),
                    style = MaterialTheme.typography.labelMedium,
                    color = YtmTextSecondary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            Text(
                text = section.title,
                style = MaterialTheme.typography.titleLarge,
                color = YtmTextPrimary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }

        val trackItems = section.items.mapNotNull { it.track }
        if (section.isQuickPicks && trackItems.size >= 4) {
            // Authentic YT Music 4-row horizontal column pager for Quick Picks!
            val columns = trackItems.chunked(4)
            LazyRow(
                contentPadding = PaddingValues(horizontal = 8.dp),
                horizontalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                items(columns) { columnTracks ->
                    Column(modifier = Modifier.width(324.dp)) {
                        columnTracks.forEach { track ->
                            TrackRow(
                                track = track,
                                isCurrent = track.videoId == currentTrackId,
                                isPlaying = isPlaying,
                                downloadRecord = downloads[track.videoId],
                                onClick = { onTrackClick(track, trackItems) },
                                onMoreClick = { onTrackMoreClick(track) }
                            )
                        }
                    }
                }
            }
        } else if (section.items.all { it.type == CardType.TRACK } && trackItems.size <= 6) {
            Column {
                trackItems.forEach { track ->
                    TrackRow(
                        track = track,
                        isCurrent = track.videoId == currentTrackId,
                        isPlaying = isPlaying,
                        downloadRecord = downloads[track.videoId],
                        onClick = { onTrackClick(track, trackItems) },
                        onMoreClick = { onTrackMoreClick(track) }
                    )
                }
            }
        } else {
            LazyRow(
                contentPadding = PaddingValues(horizontal = 16.dp),
                horizontalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                items(section.items, key = { "${section.title}_${it.id}_${it.title}" }) { item ->
                    MusicCardTile(
                        item = item,
                        onClick = {
                            if (item.type == CardType.TRACK && item.track != null) {
                                onTrackClick(item.track, trackItems.ifEmpty { listOf(item.track) })
                            } else {
                                onCardClick(item)
                            }
                        }
                    )
                }
            }
        }
        Spacer(modifier = Modifier.height(14.dp))
    }
}

@Composable
fun MusicCardTile(
    item: MusicCardItem,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val isArtist = item.type == CardType.ARTIST
    Column(
        modifier = modifier
            .width(148.dp)
            .clip(RoundedCornerShape(10.dp))
            .clickable(onClick = onClick),
        horizontalAlignment = if (isArtist) Alignment.CenterHorizontally else Alignment.Start
    ) {
        ArtworkImage(
            url = item.thumbnailUrl,
            contentDescription = item.title,
            modifier = Modifier
                .fillMaxWidth()
                .aspectRatio(1f),
            cornerRadius = 10.dp,
            isCircular = isArtist
        )
        Spacer(modifier = Modifier.height(8.dp))
        Text(
            text = item.title,
            style = MaterialTheme.typography.bodyLarge.copy(fontWeight = FontWeight.SemiBold),
            color = YtmTextPrimary,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis
        )
        if (item.subtitle.isNotBlank()) {
            Spacer(modifier = Modifier.height(2.dp))
            Text(
                text = item.subtitle,
                style = MaterialTheme.typography.bodyMedium,
                color = YtmTextSecondary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun TrackOptionsBottomSheet(
    track: Track,
    isLiked: Boolean,
    downloadRecord: DownloadRecord?,
    onDismiss: () -> Unit,
    onPlayNext: () -> Unit,
    onAddToQueue: () -> Unit,
    onStartTrackWave: (() -> Unit)? = null,
    onToggleLike: () -> Unit,
    onDislike: () -> Unit,
    onToggleDownload: () -> Unit,
    onGoToArtist: (() -> Unit)?,
    onGoToAlbum: (() -> Unit)?
) {
    val palette = YtmColors.current
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = palette.surface
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(bottom = 28.dp)
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp, vertical = 12.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                ArtworkImage(
                    url = track.thumbnailUrl,
                    contentDescription = track.title,
                    modifier = Modifier.size(54.dp),
                    cornerRadius = 8.dp
                )
                Spacer(modifier = Modifier.width(12.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = track.title,
                        style = MaterialTheme.typography.titleMedium,
                        color = palette.textPrimary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = track.artist.ifBlank { "Исполнитель" },
                        style = MaterialTheme.typography.bodyMedium,
                        color = palette.textSecondary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }

            HorizontalDivider(color = palette.divider)

            if (onStartTrackWave != null) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable { onStartTrackWave(); onDismiss() }
                        .padding(horizontal = 20.dp, vertical = 14.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    FlowingWaveIcon(
                        tint = palette.accent,
                        size = 22.dp,
                        filled = true
                    )
                    Spacer(modifier = Modifier.width(16.dp))
                    Text(
                        text = "Моя волна по треку",
                        style = MaterialTheme.typography.bodyLarge.copy(fontWeight = FontWeight.SemiBold),
                        color = palette.textPrimary
                    )
                }
            }

            SheetActionItem(
                icon = Icons.AutoMirrored.Rounded.PlaylistAdd,
                label = "Включить следующим",
                onClick = { onPlayNext(); onDismiss() }
            )
            SheetActionItem(
                icon = Icons.AutoMirrored.Rounded.QueueMusic,
                label = "Добавить в очередь",
                onClick = { onAddToQueue(); onDismiss() }
            )
            SheetActionItem(
                icon = if (isLiked) Icons.Rounded.Favorite else Icons.Rounded.FavoriteBorder,
                label = if (isLiked) "Убрать из понравившихся" else "Нравится",
                tint = if (isLiked) palette.accent else palette.textPrimary,
                onClick = { onToggleLike(); onDismiss() }
            )
            SheetActionItem(
                icon = Icons.Rounded.ThumbDown,
                label = "Не предлагать в Моей волне",
                tint = palette.textSecondary,
                onClick = { onDislike(); onDismiss() }
            )

            val isDownloaded = downloadRecord?.status == DownloadStatus.DOWNLOADED
            val isDownloading = downloadRecord?.status == DownloadStatus.DOWNLOADING ||
                downloadRecord?.status == DownloadStatus.QUEUED
            SheetActionItem(
                icon = when {
                    isDownloaded -> Icons.Rounded.Delete
                    else -> Icons.Rounded.Download
                },
                label = when {
                    isDownloaded -> "Удалить из скачанных"
                    isDownloading -> "Отменить скачивание"
                    else -> "Скачать в Music/YTMusicFork"
                },
                tint = if (isDownloaded) palette.green else palette.textPrimary,
                onClick = { onToggleDownload(); onDismiss() }
            )

            if (onGoToArtist != null) {
                SheetActionItem(
                    icon = Icons.Rounded.Person,
                    label = "Перейти к исполнителю",
                    onClick = { onGoToArtist(); onDismiss() }
                )
            }
            if (onGoToAlbum != null) {
                SheetActionItem(
                    icon = Icons.Rounded.Album,
                    label = "Перейти к альбому",
                    onClick = { onGoToAlbum(); onDismiss() }
                )
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AccountBottomSheet(
    accountInfo: AccountInfo,
    selectedTheme: AppThemeId,
    selectedVisual: PlaybackVisualId,
    publicMusicFolder: String,
    cacheSizeBytes: Long,
    downloadedSizeBytes: Long,
    downloadedCount: Int,
    onDismiss: () -> Unit,
    onSelectTheme: (AppThemeId) -> Unit,
    onSelectVisual: (PlaybackVisualId) -> Unit,
    onSignInClick: () -> Unit,
    onSwitchAccountClick: () -> Unit,
    onSignOutClick: () -> Unit,
    onClearCacheClick: () -> Unit,
    isBatteryUnrestricted: Boolean = false,
    onOpenBatterySettings: () -> Unit = {}
) {
    val palette = YtmColors.current
    val scope = rememberCoroutineScope()
    val offsetY = remember { Animatable(900f) }

    LaunchedEffect(Unit) {
        offsetY.animateTo(0f, animationSpec = tween(220))
    }

    fun dismissSmoothly() {
        scope.launch {
            offsetY.animateTo(1200f, animationSpec = tween(180))
            onDismiss()
        }
    }

    BackHandler(onBack = ::dismissSmoothly)

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color.Black.copy(alpha = (0.62f * (1f - (offsetY.value / 1200f).coerceIn(0f, 1f)))))
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
                onClick = ::dismissSmoothly
            ),
        contentAlignment = Alignment.BottomCenter
    ) {
        Surface(
            color = palette.surface,
            shape = RoundedCornerShape(topStart = 24.dp, topEnd = 24.dp),
            tonalElevation = 8.dp,
            modifier = Modifier
                .fillMaxWidth()
                .fillMaxHeight(0.86f)
                .offset { IntOffset(0, offsetY.value.roundToInt().coerceAtLeast(0)) }
                .clickable(
                    interactionSource = remember { MutableInteractionSource() },
                    indication = null,
                    onClick = {}
                )
        ) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .navigationBarsPadding()
            ) {
                // Dedicated draggable handle + header (zero nested-scroll fight, 100% smooth fast-swipe dismiss!)
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .pointerInput(Unit) {
                            detectVerticalDragGestures(
                                onVerticalDrag = { _, dragAmount ->
                                    scope.launch {
                                        offsetY.snapTo((offsetY.value + dragAmount).coerceAtLeast(0f))
                                    }
                                },
                                onDragEnd = {
                                    if (offsetY.value > 180f) {
                                        dismissSmoothly()
                                    } else {
                                        scope.launch { offsetY.animateTo(0f, animationSpec = tween(180)) }
                                    }
                                },
                                onDragCancel = {
                                    scope.launch { offsetY.animateTo(0f, animationSpec = tween(180)) }
                                }
                            )
                        }
                ) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(top = 12.dp, bottom = 10.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Box(
                            modifier = Modifier
                                .width(38.dp)
                                .height(4.dp)
                                .clip(CircleShape)
                                .background(Color.White.copy(alpha = 0.28f))
                        )
                    }

                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(start = 20.dp, end = 12.dp, bottom = 12.dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .size(52.dp)
                                .clip(CircleShape)
                                .background(palette.surfaceElevated),
                            contentAlignment = Alignment.Center
                        ) {
                            if (accountInfo.isSignedIn && accountInfo.avatarUrl.isNotBlank()) {
                                AsyncImage(
                                    model = accountInfo.avatarUrl,
                                    contentDescription = null,
                                    contentScale = ContentScale.Crop,
                                    modifier = Modifier.fillMaxSize()
                                )
                            } else {
                                Icon(
                                    imageVector = Icons.Rounded.AccountCircle,
                                    contentDescription = null,
                                    tint = palette.textSecondary,
                                    modifier = Modifier.size(44.dp)
                                )
                            }
                        }
                        Spacer(modifier = Modifier.width(14.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = if (accountInfo.isSignedIn) accountInfo.name else "Гостевой режим",
                                style = MaterialTheme.typography.titleMedium,
                                color = palette.textPrimary
                            )
                            Text(
                                text = if (accountInfo.isSignedIn) {
                                    accountInfo.email.ifBlank { "Синхронизировано с YouTube Music (ПК и телефон)" }
                                } else {
                                    "История и скачивания локально. Войдите для синхронизации лайков с ПК."
                                },
                                style = MaterialTheme.typography.bodyMedium,
                                color = if (accountInfo.isSignedIn) palette.green else palette.textSecondary
                            )
                        }
                        IconButton(onClick = ::dismissSmoothly) {
                            Icon(
                                imageVector = Icons.Rounded.Close,
                                contentDescription = "Закрыть",
                                tint = palette.textSecondary,
                                modifier = Modifier.size(22.dp)
                            )
                        }
                    }
                }

                // Independent scrollable body (fixed height container -> zero anchor jitter!)
                Column(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth()
                        .verticalScroll(rememberScrollState())
                        .padding(start = 20.dp, end = 20.dp, bottom = 28.dp)
                ) {
                    Spacer(modifier = Modifier.height(2.dp))
                    if (!accountInfo.isSignedIn) {
                Button(
                    onClick = { onSignInClick(); onDismiss() },
                    modifier = Modifier.fillMaxWidth(),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = Color.White,
                        contentColor = Color.Black
                    ),
                    shape = RoundedCornerShape(24.dp)
                ) {
                    Icon(Icons.AutoMirrored.Rounded.Login, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.width(8.dp))
                    Text("Выбрать аккаунт Google", fontWeight = FontWeight.SemiBold)
                }
            } else {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Button(
                        onClick = { onSwitchAccountClick(); onDismiss() },
                        modifier = Modifier.weight(1f),
                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 10.dp),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = palette.surfaceElevated,
                            contentColor = palette.textPrimary
                        ),
                        shape = RoundedCornerShape(24.dp)
                    ) {
                        Text("Сменить аккаунт", fontWeight = FontWeight.SemiBold, maxLines = 1)
                    }
                    OutlinedButton(
                        onClick = { onSignOutClick(); onDismiss() },
                        modifier = Modifier.weight(1f),
                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 10.dp),
                        shape = RoundedCornerShape(24.dp)
                    ) {
                        Icon(Icons.AutoMirrored.Rounded.Logout, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("Режим гостя", maxLines = 1)
                    }
                }
            }

            Spacer(modifier = Modifier.height(18.dp))
            HorizontalDivider(color = palette.divider)
            Spacer(modifier = Modifier.height(14.dp))

            // 5 Visual Themes Selector
            Text(
                text = "Оформление (5 тем)",
                style = MaterialTheme.typography.titleMedium,
                color = palette.textPrimary
            )
            Spacer(modifier = Modifier.height(10.dp))

            LazyRow(
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                items(AppThemeId.entries, key = { it.id }) { theme ->
                    val preview = paletteForTheme(theme)
                    val isSelected = theme == selectedTheme
                    Surface(
                        color = preview.surface,
                        shape = RoundedCornerShape(14.dp),
                        border = BorderStroke(
                            width = if (isSelected) 2.dp else 1.dp,
                            color = if (isSelected) Color.White else preview.divider
                        ),
                        modifier = Modifier
                            .width(146.dp)
                            .clip(RoundedCornerShape(14.dp))
                            .clickable { onSelectTheme(theme) }
                    ) {
                        Column(modifier = Modifier.padding(12.dp)) {
                            Row(
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(16.dp)
                                        .clip(CircleShape)
                                        .background(preview.background)
                                )
                                Box(
                                    modifier = Modifier
                                        .size(16.dp)
                                        .clip(CircleShape)
                                        .background(preview.accent)
                                )
                                Box(
                                    modifier = Modifier
                                        .size(16.dp)
                                        .clip(CircleShape)
                                        .background(preview.waveGradientStart)
                                )
                                if (theme.isLightweight) {
                                    Spacer(modifier = Modifier.weight(1f))
                                    Text(
                                        text = "ЭКО",
                                        fontSize = 10.sp,
                                        fontWeight = FontWeight.Bold,
                                        color = preview.green
                                    )
                                }
                            }
                            Spacer(modifier = Modifier.height(10.dp))
                            Text(
                                text = theme.displayName,
                                style = MaterialTheme.typography.bodyLarge.copy(fontWeight = FontWeight.SemiBold),
                                color = preview.textPrimary,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                text = theme.subtitle,
                                style = MaterialTheme.typography.labelMedium,
                                color = preview.textSecondary,
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                }
            }

            Spacer(modifier = Modifier.height(18.dp))
            HorizontalDivider(color = palette.divider)
            Spacer(modifier = Modifier.height(14.dp))

            // 4 Audio-Reactive Visuals Selector (#10 Ferro, #07 Orbital, #01 Silk, #12 Liquid Glass + Eco OFF)
            Text(
                text = "Визуал под ритм музыки",
                style = MaterialTheme.typography.titleMedium,
                color = palette.textPrimary
            )
            Spacer(modifier = Modifier.height(10.dp))

            LazyRow(
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                items(PlaybackVisualId.entries, key = { it.id }) { visual ->
                    val isSelected = visual == selectedVisual
                    Surface(
                        color = if (isSelected) Color.White.copy(alpha = 0.14f) else palette.surfaceElevated,
                        shape = RoundedCornerShape(14.dp),
                        border = BorderStroke(
                            width = if (isSelected) 2.dp else 1.dp,
                            color = if (isSelected) Color.White else palette.divider
                        ),
                        modifier = Modifier
                            .width(142.dp)
                            .clip(RoundedCornerShape(14.dp))
                            .clickable { onSelectVisual(visual) }
                    ) {
                        Column(modifier = Modifier.padding(12.dp)) {
                            Text(
                                text = visual.numberLabel,
                                fontSize = 11.sp,
                                fontWeight = FontWeight.Bold,
                                color = if (isSelected) Color.White else palette.accent
                            )
                            Spacer(modifier = Modifier.height(6.dp))
                            Text(
                                text = visual.displayName,
                                style = MaterialTheme.typography.bodyLarge.copy(fontWeight = FontWeight.SemiBold),
                                color = palette.textPrimary,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                text = visual.subtitle,
                                style = MaterialTheme.typography.labelMedium,
                                color = palette.textSecondary,
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                }
            }

            Spacer(modifier = Modifier.height(18.dp))
            HorizontalDivider(color = palette.divider)
            Spacer(modifier = Modifier.height(14.dp))

            Text(
                text = "Хранилище и офлайн",
                style = MaterialTheme.typography.titleMedium,
                color = palette.textPrimary
            )
            Spacer(modifier = Modifier.height(8.dp))
            Surface(
                color = palette.surfaceElevated,
                shape = RoundedCornerShape(12.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(14.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(
                            imageVector = Icons.Rounded.FolderOpen,
                            contentDescription = null,
                            tint = palette.accent,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text = publicMusicFolder,
                            color = palette.textPrimary,
                            fontSize = 13.sp,
                            fontWeight = FontWeight.Medium
                        )
                    }
                    Spacer(modifier = Modifier.height(10.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text("Скачанные треки ($downloadedCount)", color = palette.textSecondary, fontSize = 14.sp)
                        Text(formatFileSize(downloadedSizeBytes), color = palette.textPrimary, fontWeight = FontWeight.Medium, fontSize = 14.sp)
                    }
                    Spacer(modifier = Modifier.height(6.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text("Кэш аудиопотоков", color = palette.textSecondary, fontSize = 14.sp)
                        Text(formatFileSize(cacheSizeBytes), color = palette.textPrimary, fontWeight = FontWeight.Medium, fontSize = 14.sp)
                    }
                }
            }

            Spacer(modifier = Modifier.height(10.dp))

            SheetActionItem(
                icon = Icons.Rounded.BatteryChargingFull,
                label = if (isBatteryUnrestricted) {
                    "Фоновая работа: без ограничений ✓"
                } else {
                    "Фоновая работа (для Xiaomi / HyperOS)"
                },
                tint = if (isBatteryUnrestricted) palette.green else palette.textPrimary,
                onClick = { onOpenBatterySettings(); onDismiss() }
            )

            SheetActionItem(
                icon = Icons.Rounded.CleaningServices,
                label = "Очистить кэш потоков",
                onClick = { onClearCacheClick(); dismissSmoothly() }
            )
                }
            }
        }
    }
}

@Composable
fun WelcomeOnboardingScreen(
    onSignInGoogle: () -> Unit,
    onContinueGuest: () -> Unit
) {
    val palette = YtmColors.current
    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(palette.background)
            .statusBarsPadding()
            .navigationBarsPadding()
            .padding(horizontal = 28.dp),
        contentAlignment = Alignment.Center
    ) {
        Column(
            modifier = Modifier.fillMaxWidth(),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            // Double-vinyl YouTube Music emblem
            Box(
                modifier = Modifier
                    .size(88.dp)
                    .clip(CircleShape)
                    .background(Color(0xFFFF0033)),
                contentAlignment = Alignment.Center
            ) {
                Box(
                    modifier = Modifier
                        .size(56.dp)
                        .clip(CircleShape)
                        .background(Color.Transparent)
                        .padding(2.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Surface(
                        color = Color.Transparent,
                        shape = CircleShape,
                        border = BorderStroke(3.dp, Color.White),
                        modifier = Modifier.fillMaxSize()
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(
                                imageVector = Icons.Rounded.PlayArrow,
                                contentDescription = null,
                                tint = Color.White,
                                modifier = Modifier.size(32.dp)
                            )
                        }
                    }
                }
            }

            Spacer(modifier = Modifier.height(24.dp))

            Text(
                text = "YouTube Music",
                style = MaterialTheme.typography.headlineMedium.copy(
                    fontWeight = FontWeight.Bold,
                    fontSize = 28.sp
                ),
                color = palette.textPrimary
            )

            Spacer(modifier = Modifier.height(10.dp))

            Text(
                text = "Войдите в аккаунт Google для синхронизации лайков и персональной ленты, или начните сразу в гостевом режиме.",
                style = MaterialTheme.typography.bodyLarge,
                color = palette.textSecondary,
                textAlign = androidx.compose.ui.text.style.TextAlign.Center
            )

            Spacer(modifier = Modifier.height(36.dp))

            Button(
                onClick = onSignInGoogle,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(52.dp),
                shape = RoundedCornerShape(26.dp),
                colors = ButtonDefaults.buttonColors(
                    containerColor = Color.White,
                    contentColor = Color.Black
                )
            ) {
                Icon(
                    imageVector = Icons.AutoMirrored.Rounded.Login,
                    contentDescription = null,
                    modifier = Modifier.size(20.dp)
                )
                Spacer(modifier = Modifier.width(10.dp))
                Text(
                    text = "Войти через Google",
                    style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold)
                )
            }

            Spacer(modifier = Modifier.height(12.dp))

            OutlinedButton(
                onClick = onContinueGuest,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(52.dp),
                shape = RoundedCornerShape(26.dp),
                border = BorderStroke(1.dp, Color.White.copy(alpha = 0.24f))
            ) {
                Text(
                    text = "Продолжить гостем",
                    style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Medium),
                    color = Color.White
                )
            }

            Spacer(modifier = Modifier.height(18.dp))

            Text(
                text = "В гостевом режиме история, лайки и скачанные треки сохраняются локально на устройстве.",
                style = MaterialTheme.typography.labelMedium,
                color = palette.textSecondary.copy(alpha = 0.72f),
                textAlign = androidx.compose.ui.text.style.TextAlign.Center
            )
        }
    }
}

@Composable
private fun SheetActionItem(
    icon: ImageVector,
    label: String,
    tint: Color = YtmTextPrimary,
    onClick: () -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(horizontal = 20.dp, vertical = 14.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(imageVector = icon, contentDescription = null, tint = tint, modifier = Modifier.size(22.dp))
        Spacer(modifier = Modifier.width(16.dp))
        Text(text = label, style = MaterialTheme.typography.bodyLarge, color = YtmTextPrimary)
    }
}

fun formatDuration(ms: Long): String {
    if (ms <= 0L) return "0:00"
    val totalSec = ms / 1000L
    val hours = totalSec / 3600L
    val mins = (totalSec % 3600L) / 60L
    val secs = totalSec % 60L
    return if (hours > 0) {
        String.format(Locale.US, "%d:%02d:%02d", hours, mins, secs)
    } else {
        String.format(Locale.US, "%d:%02d", mins, secs)
    }
}

fun formatFileSize(bytes: Long): String {
    if (bytes <= 0L) return "0 МБ"
    val mb = bytes / (1024.0 * 1024.0)
    return if (mb >= 1024.0) {
        String.format(Locale.US, "%.2f ГБ", mb / 1024.0)
    } else {
        String.format(Locale.US, "%.1f МБ", mb)
    }
}
