package com.ytmusic.fork.ui.screens

import androidx.compose.foundation.background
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
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Shuffle
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.ytmusic.fork.data.MusicRepository
import com.ytmusic.fork.data.model.BrowseDetail
import com.ytmusic.fork.data.model.CardType
import com.ytmusic.fork.data.model.DownloadRecord
import com.ytmusic.fork.data.model.MusicCardItem
import com.ytmusic.fork.data.model.Track
import com.ytmusic.fork.ui.components.ArtworkImage
import com.ytmusic.fork.ui.components.MusicSectionBlock
import com.ytmusic.fork.ui.components.TrackRow
import com.ytmusic.fork.ui.theme.YtmBackground
import com.ytmusic.fork.ui.theme.YtmRed
import com.ytmusic.fork.ui.theme.YtmSurfaceElevated
import com.ytmusic.fork.ui.theme.YtmTextPrimary
import com.ytmusic.fork.ui.theme.YtmTextSecondary

@Composable
fun BrowseDetailScreen(
    browseId: String,
    fallbackTitle: String,
    fallbackType: CardType,
    repository: MusicRepository,
    currentTrackId: String?,
    isPlaying: Boolean,
    downloads: Map<String, DownloadRecord>,
    bottomContentPadding: PaddingValues,
    onBackClick: () -> Unit,
    onTrackClick: (Track, List<Track>, String?) -> Unit,
    onCardClick: (MusicCardItem) -> Unit,
    onTrackMoreClick: (Track) -> Unit,
    onDownloadAllClick: (List<Track>) -> Unit
) {
    var detail by remember(browseId) { mutableStateOf<BrowseDetail?>(null) }
    var isLoading by remember(browseId) { mutableStateOf(true) }
    var errorText by remember(browseId) { mutableStateOf<String?>(null) }

    LaunchedEffect(browseId) {
        isLoading = true
        errorText = null
        try {
            detail = repository.getBrowseDetail(browseId, fallbackType)
        } catch (e: Exception) {
            errorText = e.message ?: "Не удалось загрузить страницу"
        } finally {
            isLoading = false
        }
    }

    Column(modifier = Modifier.fillMaxSize()) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 8.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            IconButton(onClick = onBackClick) {
                Icon(
                    imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                    contentDescription = "Назад",
                    tint = YtmTextPrimary
                )
            }
            Text(
                text = detail?.title ?: fallbackTitle,
                style = MaterialTheme.typography.titleMedium,
                color = YtmTextPrimary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f)
            )
        }

        when {
            isLoading -> {
                Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    CircularProgressIndicator(color = YtmRed)
                }
            }
            errorText != null -> {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(24.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Text(errorText.orEmpty(), color = YtmTextSecondary, textAlign = TextAlign.Center)
                }
            }
            detail != null -> {
                val page = detail!!
                LazyColumn(
                    modifier = Modifier.fillMaxSize(),
                    contentPadding = bottomContentPadding
                ) {
                    item(key = "detail_header") {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .background(
                                    Brush.verticalGradient(
                                        listOf(Color(0xFF261C22), YtmBackground)
                                    )
                                )
                                .padding(horizontal = 24.dp, vertical = 16.dp),
                            horizontalAlignment = Alignment.CenterHorizontally
                        ) {
                            ArtworkImage(
                                url = page.thumbnailUrl,
                                contentDescription = page.title,
                                modifier = Modifier.size(210.dp),
                                cornerRadius = 14.dp,
                                isCircular = page.type == CardType.ARTIST
                            )
                            Spacer(modifier = Modifier.height(16.dp))
                            Text(
                                text = page.title,
                                style = MaterialTheme.typography.headlineMedium,
                                color = YtmTextPrimary,
                                textAlign = TextAlign.Center
                            )
                            if (page.subtitle.isNotBlank()) {
                                Spacer(modifier = Modifier.height(4.dp))
                                Text(
                                    text = page.subtitle,
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = YtmTextSecondary,
                                    textAlign = TextAlign.Center
                                )
                            }

                            if (page.tracks.isNotEmpty()) {
                                Spacer(modifier = Modifier.height(16.dp))
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Button(
                                        onClick = {
                                            onTrackClick(page.tracks.first(), page.tracks, page.playlistId)
                                        },
                                        modifier = Modifier.weight(1f),
                                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 10.dp),
                                        colors = ButtonDefaults.buttonColors(
                                            containerColor = Color.White,
                                            contentColor = Color.Black
                                        ),
                                        shape = RoundedCornerShape(24.dp)
                                    ) {
                                        Icon(Icons.Rounded.PlayArrow, contentDescription = null, modifier = Modifier.size(18.dp))
                                        Spacer(modifier = Modifier.width(4.dp))
                                        Text(
                                            text = "Слушать",
                                            fontWeight = FontWeight.SemiBold,
                                            maxLines = 1,
                                            softWrap = false,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }

                                    Button(
                                        onClick = {
                                            val shuffled = page.tracks.shuffled()
                                            onTrackClick(shuffled.first(), shuffled, page.playlistId)
                                        },
                                        modifier = Modifier.weight(1f),
                                        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 10.dp),
                                        colors = ButtonDefaults.buttonColors(
                                            containerColor = YtmSurfaceElevated,
                                            contentColor = YtmTextPrimary
                                        ),
                                        shape = RoundedCornerShape(24.dp)
                                    ) {
                                        Icon(Icons.Rounded.Shuffle, contentDescription = null, modifier = Modifier.size(16.dp))
                                        Spacer(modifier = Modifier.width(4.dp))
                                        Text(
                                            text = "Перемешать",
                                            fontWeight = FontWeight.SemiBold,
                                            maxLines = 1,
                                            softWrap = false,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }

                                    IconButton(
                                        onClick = { onDownloadAllClick(page.tracks) },
                                        modifier = Modifier
                                            .size(44.dp)
                                            .clip(CircleShape)
                                            .background(YtmSurfaceElevated)
                                    ) {
                                        Icon(
                                            imageVector = Icons.Rounded.Download,
                                            contentDescription = "Скачать всё",
                                            tint = YtmTextPrimary
                                        )
                                    }
                                }
                            }
                        }
                    }

                    if (page.type != CardType.ARTIST && page.tracks.isNotEmpty()) {
                        items(page.tracks, key = { "trk_${it.videoId}" }) { track ->
                            TrackRow(
                                track = track,
                                isCurrent = track.videoId == currentTrackId,
                                isPlaying = isPlaying,
                                downloadRecord = downloads[track.videoId],
                                onClick = { onTrackClick(track, page.tracks, page.playlistId) },
                                onMoreClick = { onTrackMoreClick(track) }
                            )
                        }
                    }

                    items(
                        items = page.sections,
                        key = { "sec_${it.title}_${it.items.size}" }
                    ) { section ->
                        MusicSectionBlock(
                            section = section,
                            currentTrackId = currentTrackId,
                            isPlaying = isPlaying,
                            downloads = downloads,
                            onTrackClick = { t, q -> onTrackClick(t, q, page.playlistId) },
                            onCardClick = onCardClick,
                            onTrackMoreClick = onTrackMoreClick
                        )
                    }
                }
            }
        }
    }
}
