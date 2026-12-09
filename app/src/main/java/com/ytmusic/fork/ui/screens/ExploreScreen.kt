package com.ytmusic.fork.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import com.ytmusic.fork.data.MusicRepository
import com.ytmusic.fork.data.model.AccountInfo
import com.ytmusic.fork.data.model.DownloadRecord
import com.ytmusic.fork.data.model.HomeFeed
import com.ytmusic.fork.data.model.MusicCardItem
import com.ytmusic.fork.data.model.Track
import com.ytmusic.fork.ui.components.MusicSectionBlock
import com.ytmusic.fork.ui.components.YtmTopBar
import com.ytmusic.fork.ui.theme.YtmRed
import com.ytmusic.fork.ui.theme.YtmTextPrimary
import com.ytmusic.fork.ui.theme.YtmTextSecondary
import kotlinx.coroutines.launch

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ExploreScreen(
    repository: MusicRepository,
    accountInfo: AccountInfo,
    currentTrackId: String?,
    isPlaying: Boolean,
    downloads: Map<String, DownloadRecord>,
    bottomContentPadding: PaddingValues,
    onSearchClick: () -> Unit,
    onAccountClick: () -> Unit,
    onTrackClick: (Track, List<Track>) -> Unit,
    onCardClick: (MusicCardItem) -> Unit,
    onTrackMoreClick: (Track) -> Unit
) {
    val scope = rememberCoroutineScope()
    var feed by remember { mutableStateOf<HomeFeed?>(null) }
    var isLoading by remember { mutableStateOf(true) }
    var isRefreshing by remember { mutableStateOf(false) }
    var errorText by remember { mutableStateOf<String?>(null) }

    fun load(asRefresh: Boolean = false) {
        scope.launch {
            if (asRefresh) isRefreshing = true else isLoading = true
            errorText = null
            try {
                feed = repository.getExplore()
            } catch (e: Exception) {
                errorText = e.message ?: "Ошибка загрузки раздела Обзор"
            } finally {
                isLoading = false
                isRefreshing = false
            }
        }
    }

    LaunchedEffect(Unit) { load() }

    Column(modifier = Modifier.fillMaxSize()) {
        YtmTopBar(
            title = "Обзор",
            accountInfo = accountInfo,
            onSearchClick = onSearchClick,
            onAccountClick = onAccountClick
        )

        PullToRefreshBox(
            isRefreshing = isRefreshing,
            onRefresh = { load(asRefresh = true) },
            modifier = Modifier.fillMaxSize()
        ) {
            when {
                isLoading && feed == null -> {
                    Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                        CircularProgressIndicator(color = YtmRed)
                    }
                }
                errorText != null && feed == null -> {
                    Column(
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(24.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.Center
                    ) {
                        Text("Не удалось загрузить Обзор", style = MaterialTheme.typography.titleMedium, color = YtmTextPrimary)
                        Spacer(modifier = Modifier.height(6.dp))
                        Text(errorText.orEmpty(), style = MaterialTheme.typography.bodyMedium, color = YtmTextSecondary)
                        Spacer(modifier = Modifier.height(14.dp))
                        Button(
                            onClick = { load() },
                            colors = ButtonDefaults.buttonColors(containerColor = Color.White, contentColor = Color.Black)
                        ) {
                            Text("Повторить")
                        }
                    }
                }
                else -> {
                    LazyColumn(
                        modifier = Modifier.fillMaxSize(),
                        contentPadding = bottomContentPadding
                    ) {
                        items(
                            items = feed?.sections.orEmpty(),
                            key = { "${it.title}_${it.items.size}_${it.items.firstOrNull()?.id}" }
                        ) { section ->
                            MusicSectionBlock(
                                section = section,
                                currentTrackId = currentTrackId,
                                isPlaying = isPlaying,
                                downloads = downloads,
                                onTrackClick = onTrackClick,
                                onCardClick = onCardClick,
                                onTrackMoreClick = onTrackMoreClick
                            )
                        }
                    }
                }
            }
        }
    }
}
