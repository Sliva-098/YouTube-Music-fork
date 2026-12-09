package com.ytmusic.fork.ui.screens

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Login
import androidx.compose.material.icons.rounded.DownloadDone
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Shuffle
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.ytmusic.fork.data.MusicRepository
import com.ytmusic.fork.data.model.AccountInfo
import com.ytmusic.fork.data.model.CardType
import com.ytmusic.fork.data.model.DownloadRecord
import com.ytmusic.fork.data.model.DownloadStatus
import com.ytmusic.fork.data.model.MusicCardItem
import com.ytmusic.fork.data.model.Track
import com.ytmusic.fork.ui.components.ArtworkImage
import com.ytmusic.fork.ui.components.TrackRow
import com.ytmusic.fork.ui.components.YtmTopBar
import com.ytmusic.fork.ui.components.formatFileSize
import com.ytmusic.fork.ui.theme.YtmGreen
import com.ytmusic.fork.ui.theme.YtmRed
import com.ytmusic.fork.ui.theme.YtmSurfaceElevated
import com.ytmusic.fork.ui.theme.YtmTextPrimary
import com.ytmusic.fork.ui.theme.YtmTextSecondary

private enum class LibraryTab(val label: String) {
    DOWNLOADS("Скачанные"),
    LIKED("Понравившиеся"),
    HISTORY("История"),
    PLAYLISTS("Плейлисты")
}

@Composable
fun LibraryScreen(
    repository: MusicRepository,
    accountInfo: AccountInfo,
    publicMusicFolder: String,
    currentTrackId: String?,
    isPlaying: Boolean,
    downloads: Map<String, DownloadRecord>,
    bottomContentPadding: PaddingValues,
    onSearchClick: () -> Unit,
    onAccountClick: () -> Unit,
    onSignInClick: () -> Unit,
    onTrackClick: (Track, List<Track>) -> Unit,
    onCardClick: (MusicCardItem) -> Unit,
    onTrackMoreClick: (Track) -> Unit
) {
    var selectedTab by remember { mutableStateOf(LibraryTab.DOWNLOADS) }
    val localLiked by repository.localDb.likedTracks.collectAsState()
    val playHistory by repository.localDb.playHistory.collectAsState()

    var cloudPlaylists by remember { mutableStateOf<List<MusicCardItem>>(emptyList()) }
    var cloudLiked by remember { mutableStateOf<List<Track>>(emptyList()) }
    var isLoadingCloud by remember { mutableStateOf(false) }

    LaunchedEffect(accountInfo.isSignedIn) {
        if (accountInfo.isSignedIn) {
            isLoadingCloud = true
            cloudPlaylists = repository.getCloudPlaylists()
            cloudLiked = repository.getCloudLikedSongs()
            isLoadingCloud = false
        } else {
            cloudPlaylists = emptyList()
            cloudLiked = emptyList()
        }
    }

    val downloadedList = remember(downloads) {
        downloads.values
            .filter {
                it.status == DownloadStatus.DOWNLOADED ||
                    it.status == DownloadStatus.DOWNLOADING ||
                    it.status == DownloadStatus.QUEUED
            }
            .sortedByDescending { it.downloadedAtMs }
    }
    val downloadedTracks = remember(downloadedList) {
        downloadedList.filter { it.status == DownloadStatus.DOWNLOADED }.map { it.track }
    }
    val combinedLiked = remember(localLiked, cloudLiked) {
        (localLiked + cloudLiked).distinctBy { it.videoId }
    }

    Column(modifier = Modifier.fillMaxSize()) {
        YtmTopBar(
            title = "Библиотека",
            accountInfo = accountInfo,
            onSearchClick = onSearchClick,
            onAccountClick = onAccountClick
        )

        LazyRow(
            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 6.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            items(LibraryTab.entries) { tab ->
                val selected = tab == selectedTab
                FilterChip(
                    selected = selected,
                    onClick = { selectedTab = tab },
                    label = { Text(tab.label) },
                    shape = RoundedCornerShape(10.dp),
                    colors = FilterChipDefaults.filterChipColors(
                        containerColor = YtmSurfaceElevated,
                        labelColor = YtmTextPrimary,
                        selectedContainerColor = Color.White,
                        selectedLabelColor = Color.Black
                    ),
                    border = null
                )
            }
        }

        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = bottomContentPadding
        ) {
            if (!accountInfo.isSignedIn && (selectedTab == LibraryTab.PLAYLISTS || selectedTab == LibraryTab.LIKED)) {
                item(key = "signin_banner") {
                    Surface(
                        color = YtmSurfaceElevated,
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp, vertical = 8.dp)
                    ) {
                        Column(modifier = Modifier.padding(16.dp)) {
                            Text(
                                text = "Синхронизация с YouTube Music",
                                style = MaterialTheme.typography.titleMedium,
                                color = YtmTextPrimary
                            )
                            Spacer(modifier = Modifier.height(4.dp))
                            Text(
                                text = "Войдите в Google Аккаунт, чтобы открыть свои плейлисты, лайки и персональные рекомендации.",
                                style = MaterialTheme.typography.bodyMedium,
                                color = YtmTextSecondary
                            )
                            Spacer(modifier = Modifier.height(12.dp))
                            Button(
                                onClick = onSignInClick,
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = Color.White,
                                    contentColor = Color.Black
                                ),
                                shape = RoundedCornerShape(20.dp)
                            ) {
                                Icon(Icons.AutoMirrored.Rounded.Login, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(modifier = Modifier.width(8.dp))
                                Text("Войти через Google", fontWeight = FontWeight.SemiBold)
                            }
                        }
                    }
                }
            }

            when (selectedTab) {
                LibraryTab.DOWNLOADS -> {
                    if (downloadedList.isEmpty()) {
                        item {
                            EmptyLibraryPlaceholder(
                                title = "Нет скачанных треков",
                                subtitle = "Нажмите ⋮ рядом с любым треком или кнопку загрузки в плеере, чтобы слушать офлайн."
                            )
                        }
                    } else {
                        item(key = "downloads_summary") {
                            val totalBytes = downloadedList.sumOf { it.fileSizeBytes }
                            Surface(
                                color = YtmSurfaceElevated,
                                shape = RoundedCornerShape(14.dp),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 16.dp, vertical = 8.dp)
                            ) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(14.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.DownloadDone,
                                        contentDescription = null,
                                        tint = YtmGreen,
                                        modifier = Modifier.size(28.dp)
                                    )
                                    Spacer(modifier = Modifier.width(12.dp))
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = "Офлайн • ${downloadedTracks.size} трек(ов) • ${formatFileSize(totalBytes)}",
                                            style = MaterialTheme.typography.titleMedium,
                                            color = YtmTextPrimary
                                        )
                                        Text(
                                            text = publicMusicFolder,
                                            style = MaterialTheme.typography.bodyMedium,
                                            color = YtmTextSecondary,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }
                                    if (downloadedTracks.isNotEmpty()) {
                                        Button(
                                            onClick = { onTrackClick(downloadedTracks.first(), downloadedTracks) },
                                            colors = ButtonDefaults.buttonColors(
                                                containerColor = Color.White,
                                                contentColor = Color.Black
                                            ),
                                            contentPadding = PaddingValues(horizontal = 14.dp, vertical = 6.dp),
                                            shape = RoundedCornerShape(20.dp)
                                        ) {
                                            Icon(Icons.Rounded.PlayArrow, contentDescription = null, modifier = Modifier.size(18.dp))
                                            Spacer(modifier = Modifier.width(4.dp))
                                            Text("Слушать", fontWeight = FontWeight.SemiBold)
                                        }
                                    }
                                }
                            }
                        }

                        items(downloadedList, key = { "dl_${it.track.videoId}" }) { rec ->
                            TrackRow(
                                track = rec.track,
                                isCurrent = rec.track.videoId == currentTrackId,
                                isPlaying = isPlaying,
                                downloadRecord = rec,
                                onClick = {
                                    onTrackClick(rec.track, downloadedTracks.ifEmpty { listOf(rec.track) })
                                },
                                onMoreClick = { onTrackMoreClick(rec.track) }
                            )
                        }
                    }
                }

                LibraryTab.LIKED -> {
                    if (isLoadingCloud && combinedLiked.isEmpty()) {
                        item {
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(48.dp),
                                contentAlignment = Alignment.Center
                            ) {
                                CircularProgressIndicator(color = YtmRed)
                            }
                        }
                    } else if (combinedLiked.isEmpty()) {
                        item {
                            EmptyLibraryPlaceholder(
                                title = "Пока пусто",
                                subtitle = "Ставьте лайки любимым трекам — они сразу появятся здесь."
                            )
                        }
                    } else {
                        item(key = "liked_actions") {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 16.dp, vertical = 8.dp),
                                horizontalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                Button(
                                    onClick = { onTrackClick(combinedLiked.first(), combinedLiked) },
                                    modifier = Modifier.weight(1f),
                                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 10.dp),
                                    colors = ButtonDefaults.buttonColors(containerColor = Color.White, contentColor = Color.Black),
                                    shape = RoundedCornerShape(24.dp)
                                ) {
                                    Icon(Icons.Rounded.PlayArrow, contentDescription = null, modifier = Modifier.size(18.dp))
                                    Spacer(modifier = Modifier.width(4.dp))
                                    Text("Слушать", fontWeight = FontWeight.SemiBold, maxLines = 1, softWrap = false)
                                }
                                Button(
                                    onClick = {
                                        val shuffled = combinedLiked.shuffled()
                                        onTrackClick(shuffled.first(), shuffled)
                                    },
                                    modifier = Modifier.weight(1f),
                                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 10.dp),
                                    colors = ButtonDefaults.buttonColors(containerColor = YtmSurfaceElevated, contentColor = YtmTextPrimary),
                                    shape = RoundedCornerShape(24.dp)
                                ) {
                                    Icon(Icons.Rounded.Shuffle, contentDescription = null, modifier = Modifier.size(16.dp))
                                    Spacer(modifier = Modifier.width(4.dp))
                                    Text("Перемешать", fontWeight = FontWeight.SemiBold, maxLines = 1, softWrap = false)
                                }
                            }
                        }
                        items(combinedLiked, key = { "liked_${it.videoId}" }) { track ->
                            TrackRow(
                                track = track,
                                isCurrent = track.videoId == currentTrackId,
                                isPlaying = isPlaying,
                                downloadRecord = downloads[track.videoId],
                                onClick = { onTrackClick(track, combinedLiked) },
                                onMoreClick = { onTrackMoreClick(track) }
                            )
                        }
                    }
                }

                LibraryTab.HISTORY -> {
                    if (playHistory.isEmpty()) {
                        item {
                            EmptyLibraryPlaceholder(
                                title = "История пуста",
                                subtitle = "Недавно прослушанные треки будут отображаться здесь."
                            )
                        }
                    } else {
                        items(playHistory, key = { "hist_${it.videoId}" }) { track ->
                            TrackRow(
                                track = track,
                                isCurrent = track.videoId == currentTrackId,
                                isPlaying = isPlaying,
                                downloadRecord = downloads[track.videoId],
                                onClick = { onTrackClick(track, playHistory) },
                                onMoreClick = { onTrackMoreClick(track) }
                            )
                        }
                    }
                }

                LibraryTab.PLAYLISTS -> {
                    if (isLoadingCloud) {
                        item {
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(48.dp),
                                contentAlignment = Alignment.Center
                            ) {
                                CircularProgressIndicator(color = YtmRed)
                            }
                        }
                    } else if (cloudPlaylists.isEmpty()) {
                        item {
                            EmptyLibraryPlaceholder(
                                title = if (accountInfo.isSignedIn) "Плейлисты не найдены" else "Войдите в аккаунт",
                                subtitle = if (accountInfo.isSignedIn) {
                                    "Создайте плейлисты в YouTube Music — они появятся здесь."
                                } else {
                                    "После входа через Google здесь загрузятся ваши плейлисты."
                                }
                            )
                        }
                    } else {
                        items(cloudPlaylists, key = { "pl_${it.id}_${it.title}" }) { item ->
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable { onCardClick(item) }
                                    .padding(horizontal = 16.dp, vertical = 8.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                ArtworkImage(
                                    url = item.thumbnailUrl,
                                    contentDescription = item.title,
                                    modifier = Modifier.size(56.dp),
                                    cornerRadius = 8.dp,
                                    isCircular = item.type == CardType.ARTIST
                                )
                                Spacer(modifier = Modifier.width(12.dp))
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = item.title,
                                        style = MaterialTheme.typography.bodyLarge.copy(fontWeight = FontWeight.Medium),
                                        color = YtmTextPrimary,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    if (item.subtitle.isNotBlank()) {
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
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun EmptyLibraryPlaceholder(
    title: String,
    subtitle: String
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 32.dp, vertical = 56.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Text(
            text = title,
            style = MaterialTheme.typography.titleMedium,
            color = YtmTextPrimary
        )
        Spacer(modifier = Modifier.height(6.dp))
        Text(
            text = subtitle,
            style = MaterialTheme.typography.bodyMedium,
            color = YtmTextSecondary
        )
    }
}
