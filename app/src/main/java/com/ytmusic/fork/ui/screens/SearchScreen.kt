package com.ytmusic.fork.ui.screens

import androidx.compose.foundation.background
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
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.History
import androidx.compose.material.icons.rounded.NorthWest
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.ytmusic.fork.data.MusicRepository
import com.ytmusic.fork.data.model.CardType
import com.ytmusic.fork.data.model.DownloadRecord
import com.ytmusic.fork.data.model.MusicCardItem
import com.ytmusic.fork.data.model.SearchFilter
import com.ytmusic.fork.data.model.SearchResponse
import com.ytmusic.fork.data.model.Track
import com.ytmusic.fork.ui.components.ArtworkImage
import com.ytmusic.fork.ui.components.TrackRow
import com.ytmusic.fork.ui.theme.YtmRed
import com.ytmusic.fork.ui.theme.YtmSurfaceElevated
import com.ytmusic.fork.ui.theme.YtmTextPrimary
import com.ytmusic.fork.ui.theme.YtmTextSecondary
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

@Composable
fun SearchScreen(
    repository: MusicRepository,
    currentTrackId: String?,
    isPlaying: Boolean,
    downloads: Map<String, DownloadRecord>,
    bottomContentPadding: PaddingValues,
    onBackClick: () -> Unit,
    onTrackClick: (Track, List<Track>) -> Unit,
    onCardClick: (MusicCardItem) -> Unit,
    onTrackMoreClick: (Track) -> Unit
) {
    val scope = rememberCoroutineScope()
    val keyboard = LocalSoftwareKeyboardController.current
    val focusRequester = remember { FocusRequester() }
    val searchHistory by repository.localDb.searchHistory.collectAsState()

    var query by remember { mutableStateOf("") }
    var submittedQuery by remember { mutableStateOf("") }
    var selectedFilter by remember { mutableStateOf(SearchFilter.ALL) }
    var suggestions by remember { mutableStateOf<List<String>>(emptyList()) }
    var searchResult by remember { mutableStateOf<SearchResponse?>(null) }
    var isSearching by remember { mutableStateOf(false) }
    var errorText by remember { mutableStateOf<String?>(null) }

    fun executeSearch(q: String, filter: SearchFilter = selectedFilter) {
        val trimmed = q.trim()
        if (trimmed.isBlank()) return
        query = trimmed
        submittedQuery = trimmed
        keyboard?.hide()
        scope.launch {
            isSearching = true
            errorText = null
            try {
                searchResult = repository.search(trimmed, filter)
            } catch (e: Exception) {
                errorText = e.message ?: "Ошибка поиска"
            } finally {
                isSearching = false
            }
        }
    }

    LaunchedEffect(Unit) {
        runCatching { focusRequester.requestFocus() }
    }

    LaunchedEffect(query) {
        if (query.isBlank() || query == submittedQuery) {
            suggestions = emptyList()
            return@LaunchedEffect
        }
        delay(220L)
        try {
            suggestions = repository.getSearchSuggestions(query)
        } catch (_: Exception) {
        }
    }

    Column(modifier = Modifier.fillMaxSize()) {
        // Native YT Music Search Bar
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 8.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            IconButton(onClick = onBackClick) {
                Icon(
                    imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                    contentDescription = "Назад",
                    tint = YtmTextPrimary
                )
            }

            Box(
                modifier = Modifier
                    .weight(1f)
                    .height(44.dp)
                    .clip(RoundedCornerShape(22.dp))
                    .background(YtmSurfaceElevated)
                    .padding(horizontal = 16.dp),
                contentAlignment = Alignment.CenterStart
            ) {
                if (query.isEmpty()) {
                    Text(
                        text = "Треки, альбомы, исполнители...",
                        style = MaterialTheme.typography.bodyLarge,
                        color = YtmTextSecondary
                    )
                }
                BasicTextField(
                    value = query,
                    onValueChange = {
                        query = it
                        if (it.isBlank()) {
                            submittedQuery = ""
                            searchResult = null
                        }
                    },
                    singleLine = true,
                    textStyle = MaterialTheme.typography.bodyLarge.copy(color = YtmTextPrimary),
                    cursorBrush = SolidColor(YtmRed),
                    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                    keyboardActions = KeyboardActions(onSearch = { executeSearch(query) }),
                    modifier = Modifier
                        .fillMaxWidth()
                        .focusRequester(focusRequester)
                )
            }

            if (query.isNotEmpty()) {
                IconButton(onClick = {
                    query = ""
                    submittedQuery = ""
                    searchResult = null
                    suggestions = emptyList()
                }) {
                    Icon(
                        imageVector = Icons.Rounded.Close,
                        contentDescription = "Очистить",
                        tint = YtmTextPrimary
                    )
                }
            }
        }

        val showingResults = submittedQuery.isNotBlank() && query == submittedQuery

        if (showingResults) {
            LazyRow(
                contentPadding = PaddingValues(horizontal = 16.dp, vertical = 4.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                items(SearchFilter.entries) { filter ->
                    val selected = filter == selectedFilter
                    FilterChip(
                        selected = selected,
                        onClick = {
                            selectedFilter = filter
                            executeSearch(submittedQuery, filter)
                        },
                        label = { Text(filter.label) },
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
        }

        when {
            isSearching -> {
                Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    CircularProgressIndicator(color = YtmRed)
                }
            }
            showingResults && searchResult != null -> {
                val res = searchResult!!
                if (res.sections.isEmpty()) {
                    Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                        Text("Ничего не найдено", color = YtmTextSecondary)
                    }
                } else {
                    LazyColumn(
                        modifier = Modifier.fillMaxSize(),
                        contentPadding = bottomContentPadding
                    ) {
                        res.sections.forEach { section ->
                            item(key = "header_${section.title}_${section.items.size}") {
                                Text(
                                    text = section.title,
                                    style = MaterialTheme.typography.titleMedium,
                                    color = YtmTextPrimary,
                                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 10.dp)
                                )
                            }
                            items(
                                items = section.items,
                                key = { "res_${section.title}_${it.id}_${it.title}" }
                            ) { item ->
                                if (item.type == CardType.TRACK && item.track != null) {
                                    TrackRow(
                                        track = item.track,
                                        isCurrent = item.track.videoId == currentTrackId,
                                        isPlaying = isPlaying,
                                        downloadRecord = downloads[item.track.videoId],
                                        onClick = {
                                            onTrackClick(
                                                item.track,
                                                res.tracks.ifEmpty { listOf(item.track) }
                                            )
                                        },
                                        onMoreClick = { onTrackMoreClick(item.track) }
                                    )
                                } else {
                                    SearchEntityRow(item = item, onClick = { onCardClick(item) })
                                }
                            }
                        }
                    }
                }
            }
            errorText != null -> {
                Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    Text(errorText.orEmpty(), color = YtmTextSecondary)
                }
            }
            else -> {
                LazyColumn(
                    modifier = Modifier.fillMaxSize(),
                    contentPadding = bottomContentPadding
                ) {
                    if (suggestions.isNotEmpty()) {
                        items(suggestions, key = { "sug_$it" }) { sug ->
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable { executeSearch(sug) }
                                    .padding(horizontal = 16.dp, vertical = 12.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Icon(Icons.Rounded.Search, contentDescription = null, tint = YtmTextSecondary, modifier = Modifier.size(20.dp))
                                Spacer(modifier = Modifier.width(14.dp))
                                Text(
                                    text = sug,
                                    style = MaterialTheme.typography.bodyLarge,
                                    color = YtmTextPrimary,
                                    modifier = Modifier.weight(1f),
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                IconButton(
                                    onClick = { query = sug },
                                    modifier = Modifier.size(32.dp)
                                ) {
                                    Icon(Icons.Rounded.NorthWest, contentDescription = null, tint = YtmTextSecondary, modifier = Modifier.size(18.dp))
                                }
                            }
                        }
                    } else if (searchHistory.isNotEmpty()) {
                        items(searchHistory, key = { "hist_$it" }) { hist ->
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable { executeSearch(hist) }
                                    .padding(horizontal = 16.dp, vertical = 12.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Icon(Icons.Rounded.History, contentDescription = null, tint = YtmTextSecondary, modifier = Modifier.size(20.dp))
                                Spacer(modifier = Modifier.width(14.dp))
                                Text(
                                    text = hist,
                                    style = MaterialTheme.typography.bodyLarge,
                                    color = YtmTextPrimary,
                                    modifier = Modifier.weight(1f),
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                IconButton(
                                    onClick = { repository.localDb.removeSearchQuery(hist) },
                                    modifier = Modifier.size(32.dp)
                                ) {
                                    Icon(Icons.Rounded.Close, contentDescription = "Удалить", tint = YtmTextSecondary, modifier = Modifier.size(18.dp))
                                }
                            }
                        }
                    } else {
                        item {
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(top = 64.dp),
                                contentAlignment = Alignment.Center
                            ) {
                                Text(
                                    text = "Начните вводить название трека или артиста",
                                    color = YtmTextSecondary,
                                    style = MaterialTheme.typography.bodyMedium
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
private fun SearchEntityRow(
    item: MusicCardItem,
    onClick: () -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(horizontal = 16.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        ArtworkImage(
            url = item.thumbnailUrl,
            contentDescription = item.title,
            modifier = Modifier.size(54.dp),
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
            val badge = when (item.type) {
                CardType.ARTIST -> "Исполнитель"
                CardType.ALBUM -> "Альбом"
                CardType.PLAYLIST -> "Плейлист"
                CardType.TRACK -> "Трек"
            }
            val sub = listOf(badge, item.subtitle).filter { it.isNotBlank() }.joinToString(" • ")
            Text(
                text = sub,
                style = MaterialTheme.typography.bodyMedium,
                color = YtmTextSecondary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}
