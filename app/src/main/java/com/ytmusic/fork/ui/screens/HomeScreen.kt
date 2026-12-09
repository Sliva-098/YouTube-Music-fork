package com.ytmusic.fork.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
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
import com.ytmusic.fork.ui.theme.YtmColors
import kotlinx.coroutines.launch

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun HomeScreen(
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
    val palette = YtmColors.current
    val scope = rememberCoroutineScope()
    var feed by remember { mutableStateOf<HomeFeed?>(null) }
    var selectedChipParams by remember { mutableStateOf<String?>(null) }
    var isLoading by remember { mutableStateOf(true) }
    var isRefreshing by remember { mutableStateOf(false) }
    var errorText by remember { mutableStateOf<String?>(null) }

    fun loadHome(params: String? = selectedChipParams, asRefresh: Boolean = false) {
        scope.launch {
            if (asRefresh) isRefreshing = true else isLoading = true
            errorText = null
            try {
                val loaded = repository.getHome(params = params)
                feed = if (params != null && loaded.chips.isEmpty() && feed != null) {
                    loaded.copy(chips = feed!!.chips)
                } else {
                    loaded
                }
            } catch (e: Exception) {
                errorText = e.message ?: "Не удалось загрузить главную"
            } finally {
                isLoading = false
                isRefreshing = false
            }
        }
    }

    LaunchedEffect(accountInfo.isSignedIn) {
        loadHome(selectedChipParams, asRefresh = false)
    }

    Column(modifier = Modifier.fillMaxSize()) {
        YtmTopBar(
            title = null,
            accountInfo = accountInfo,
            onSearchClick = onSearchClick,
            onAccountClick = onAccountClick
        )

        PullToRefreshBox(
            isRefreshing = isRefreshing,
            onRefresh = { loadHome(selectedChipParams, asRefresh = true) },
            modifier = Modifier.fillMaxSize()
        ) {
            when {
                isLoading && feed == null -> {
                    Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                        CircularProgressIndicator(color = palette.accent)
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
                        Text(
                            text = "Нет подключения к YouTube Music",
                            style = MaterialTheme.typography.titleMedium,
                            color = palette.textPrimary
                        )
                        Spacer(modifier = Modifier.height(6.dp))
                        Text(
                            text = errorText.orEmpty(),
                            style = MaterialTheme.typography.bodyMedium,
                            color = palette.textSecondary
                        )
                        Spacer(modifier = Modifier.height(16.dp))
                        Button(
                            onClick = { loadHome(selectedChipParams) },
                            colors = ButtonDefaults.buttonColors(
                                containerColor = Color.White,
                                contentColor = Color.Black
                            )
                        ) {
                            Text("Повторить")
                        }
                    }
                }
                else -> {
                    val data = feed ?: HomeFeed()
                    LazyColumn(
                        modifier = Modifier.fillMaxSize(),
                        contentPadding = bottomContentPadding
                    ) {
                        if (data.chips.isNotEmpty()) {
                            item(key = "mood_chips") {
                                LazyRow(
                                    contentPadding = PaddingValues(horizontal = 16.dp, vertical = 6.dp),
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    items(data.chips, key = { it.params }) { chip ->
                                        val selected = selectedChipParams == chip.params
                                        FilterChip(
                                            selected = selected,
                                            onClick = {
                                                val next = if (selected) null else chip.params
                                                selectedChipParams = next
                                                loadHome(next)
                                            },
                                            label = { Text(chip.title) },
                                            shape = RoundedCornerShape(10.dp),
                                            colors = FilterChipDefaults.filterChipColors(
                                                containerColor = palette.surfaceElevated,
                                                labelColor = palette.textPrimary,
                                                selectedContainerColor = Color.White,
                                                selectedLabelColor = Color.Black
                                            ),
                                            border = null
                                        )
                                    }
                                }
                                Spacer(modifier = Modifier.height(4.dp))
                            }
                        }

                        items(
                            items = data.sections,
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

                        if (!data.continuation.isNullOrBlank()) {
                            item(key = "load_more") {
                                Box(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(vertical = 12.dp),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Button(
                                        onClick = {
                                            val token = data.continuation
                                            scope.launch {
                                                try {
                                                    val more = repository.getHome(continuation = token)
                                                    feed = data.copy(
                                                        sections = data.sections + more.sections,
                                                        continuation = more.continuation
                                                    )
                                                } catch (_: Exception) {
                                                }
                                            }
                                        },
                                        colors = ButtonDefaults.buttonColors(
                                            containerColor = palette.surfaceElevated,
                                            contentColor = palette.textPrimary
                                        )
                                    ) {
                                        Text("Загрузить ещё")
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
