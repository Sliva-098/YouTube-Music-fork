package com.ytmusic.fork.ui

import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.PowerManager
import android.provider.Settings
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Explore
import androidx.compose.material.icons.outlined.Home
import androidx.compose.material.icons.outlined.LibraryMusic
import androidx.compose.material.icons.rounded.Explore
import androidx.compose.material.icons.rounded.Home
import androidx.compose.material.icons.rounded.LibraryMusic
import androidx.compose.material3.Icon
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SnackbarResult
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.ytmusic.fork.YtmApplication
import com.ytmusic.fork.data.model.CardType
import com.ytmusic.fork.data.model.DownloadStatus
import com.ytmusic.fork.data.model.MusicCardItem
import com.ytmusic.fork.data.model.NavRoute
import com.ytmusic.fork.data.model.Track
import com.ytmusic.fork.data.prefs.PlaybackVisualId
import com.ytmusic.fork.ui.components.AccountBottomSheet
import com.ytmusic.fork.ui.components.FlowingWaveIcon
import com.ytmusic.fork.ui.components.FullScreenPlayerSheet
import com.ytmusic.fork.ui.components.MiniPlayerBar
import com.ytmusic.fork.ui.components.TrackOptionsBottomSheet
import com.ytmusic.fork.ui.components.WaveSettingsBottomSheet
import com.ytmusic.fork.ui.components.WelcomeOnboardingScreen
import com.ytmusic.fork.ui.screens.BrowseDetailScreen
import com.ytmusic.fork.ui.screens.ExploreScreen
import com.ytmusic.fork.ui.screens.HomeScreen
import com.ytmusic.fork.ui.screens.LibraryScreen
import com.ytmusic.fork.ui.screens.MyWaveScreen
import com.ytmusic.fork.ui.screens.SearchScreen
import com.ytmusic.fork.ui.theme.YtmColors
import kotlinx.coroutines.launch

@Composable
fun YtmApp(
    app: YtmApplication,
    onLaunchGoogleSignIn: (forceChooser: Boolean, pickSystemAccount: Boolean) -> Unit
) {
    val palette = YtmColors.current
    val scope = rememberCoroutineScope()
    val snackbarHostState = remember { SnackbarHostState() }

    val playerState by app.playerController.state.collectAsState()
    val accountInfo by app.authManager.accountInfo.collectAsState()
    val hasCompletedOnboarding by app.authManager.hasCompletedOnboarding.collectAsState()
    val selectedTheme by app.themeManager.selectedTheme.collectAsState()
    val selectedVisual by app.themeManager.selectedVisual.collectAsState()
    val waveConfig by app.myWaveEngine.config.collectAsState()
    val downloads by app.downloadManager.downloads.collectAsState()
    val likedIds by app.localDb.likedIds.collectAsState()

    val backStack = remember { mutableStateListOf<NavRoute>(NavRoute.Home) }
    val currentRoute = backStack.lastOrNull() ?: NavRoute.Home

    var isPlayerExpanded by remember { mutableStateOf(false) }
    var optionsTrack by remember { mutableStateOf<Track?>(null) }
    var showAccountSheet by remember { mutableStateOf(false) }
    var showWaveSettings by remember { mutableStateOf(false) }

    // First-launch onboarding choice: Sign in with Google OR Continue as Guest
    if (!hasCompletedOnboarding && !accountInfo.isSignedIn) {
        WelcomeOnboardingScreen(
            onSignInGoogle = { onLaunchGoogleSignIn(false, true) },
            onContinueGuest = { app.authManager.completeOnboarding() }
        )
        return
    }

    LaunchedEffect(playerState.errorMessage) {
        val msg = playerState.errorMessage
        if (!msg.isNullOrBlank()) {
            snackbarHostState.showSnackbar(msg)
            app.playerController.dismissError()
        }
    }

    LaunchedEffect(Unit) {
        // Silently pre-warm Wave queue & Track #1 stream URL so hitting Play is instant!
        app.playerController.prewarmWave()
    }

    LaunchedEffect(currentRoute) {
        if (currentRoute is NavRoute.Wave && !playerState.isWaveMode) {
            app.playerController.prewarmWave()
        }
    }

    LaunchedEffect(accountInfo.isSignedIn) {
        if (accountInfo.isSignedIn) {
            app.repository.refreshAccountProfile()
            app.repository.syncCloudLibrary()
        }
    }

    fun handleToggleLike(track: Track) {
        scope.launch {
            val (nowLiked, syncedToCloud) = app.repository.toggleLike(track)
            if (nowLiked && !accountInfo.isSignedIn) {
                val res = snackbarHostState.showSnackbar(
                    message = "Сохранено локально. Войдите в Google для синхронизации с ПК.",
                    actionLabel = "Войти",
                    duration = SnackbarDuration.Short
                )
                if (res == SnackbarResult.ActionPerformed) {
                    onLaunchGoogleSignIn(false, true)
                }
            } else if (nowLiked && syncedToCloud) {
                snackbarHostState.showSnackbar("Добавлено в любимое YouTube Music")
            }
        }
    }

    fun navigateTo(route: NavRoute) {
        if (route is NavRoute.Home || route is NavRoute.Wave || route is NavRoute.Explore || route is NavRoute.Library) {
            backStack.clear()
            backStack.add(route)
        } else {
            if (backStack.lastOrNull() != route) {
                backStack.add(route)
            }
        }
    }

    fun popBack(): Boolean {
        return if (backStack.size > 1) {
            backStack.removeAt(backStack.lastIndex)
            true
        } else {
            false
        }
    }

    fun openCard(item: MusicCardItem) {
        val browseId = item.browseId ?: return
        navigateTo(NavRoute.Browse(browseId = browseId, title = item.title, type = item.type))
    }

    fun toggleDownload(track: Track) {
        val rec = downloads[track.videoId]
        if (rec?.status == DownloadStatus.DOWNLOADED ||
            rec?.status == DownloadStatus.DOWNLOADING ||
            rec?.status == DownloadStatus.QUEUED
        ) {
            app.downloadManager.cancelOrRemove(track.videoId)
            scope.launch { snackbarHostState.showSnackbar("Удалено из Music/YTMusicFork") }
        } else {
            app.downloadManager.downloadTrack(track)
            scope.launch { snackbarHostState.showSnackbar("Скачивание в Music/YTMusicFork...") }
        }
    }

    fun handlePlayWaveClick() {
        if (playerState.isWaveMode && playerState.currentTrack != null) {
            app.playerController.togglePlayPause()
        } else {
            app.playerController.startMyWave(shake = false)
        }
    }

    BackHandler(enabled = isPlayerExpanded || backStack.size > 1) {
        if (isPlayerExpanded) {
            isPlayerExpanded = false
        } else {
            popBack()
        }
    }

    val showBottomBar = currentRoute is NavRoute.Home ||
        currentRoute is NavRoute.Wave ||
        currentRoute is NavRoute.Explore ||
        currentRoute is NavRoute.Library
    val hasActiveTrack = playerState.currentTrack != null
    val bottomListPadding = PaddingValues(
        bottom = when {
            showBottomBar && hasActiveTrack -> 156.dp
            showBottomBar -> 92.dp
            hasActiveTrack -> 90.dp
            else -> 24.dp
        }
    )

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(palette.background)
    ) {
        // Screen content
        Box(
            modifier = Modifier
                .fillMaxSize()
                .statusBarsPadding()
        ) {
            when (val route = currentRoute) {
                is NavRoute.Home -> {
                    HomeScreen(
                        repository = app.repository,
                        accountInfo = accountInfo,
                        currentTrackId = playerState.currentTrack?.videoId,
                        isPlaying = playerState.isPlaying,
                        downloads = downloads,
                        bottomContentPadding = bottomListPadding,
                        onSearchClick = { navigateTo(NavRoute.Search) },
                        onAccountClick = { showAccountSheet = true },
                        onTrackClick = { track, queue ->
                            app.playerController.playTrack(track, queue)
                        },
                        onCardClick = ::openCard,
                        onTrackMoreClick = { optionsTrack = it }
                    )
                }

                is NavRoute.Wave -> {
                    MyWaveScreen(
                        accountInfo = accountInfo,
                        waveConfig = waveConfig,
                        selectedVisual = selectedVisual,
                        audioAnalyzer = app.liveAudioAnalyzer,
                        playerState = playerState,
                        bottomContentPadding = bottomListPadding,
                        onSearchClick = { navigateTo(NavRoute.Search) },
                        onAccountClick = { showAccountSheet = true },
                        onPlayWaveClick = ::handlePlayWaveClick,
                        onTuneWaveClick = { showWaveSettings = true },
                        onShakeWaveClick = {
                            app.playerController.startMyWave(shake = true)
                            scope.launch { snackbarHostState.showSnackbar("Обновляем поток...") }
                        },
                        onCycleVisualClick = {
                            val entries = PlaybackVisualId.entries
                            val next = entries[(entries.indexOf(selectedVisual) + 1) % entries.size]
                            app.themeManager.setVisual(next)
                            scope.launch { snackbarHostState.showSnackbar("Визуал: ${next.displayName} (${next.numberLabel})") }
                        },
                        onApplyPreset = { presetConfig ->
                            app.playerController.applyWaveConfigAndStart(presetConfig)
                            scope.launch { snackbarHostState.showSnackbar("Волна: ${presetConfig.summaryText()}") }
                        }
                    )
                }

                is NavRoute.Explore -> {
                    ExploreScreen(
                        repository = app.repository,
                        accountInfo = accountInfo,
                        currentTrackId = playerState.currentTrack?.videoId,
                        isPlaying = playerState.isPlaying,
                        downloads = downloads,
                        bottomContentPadding = bottomListPadding,
                        onSearchClick = { navigateTo(NavRoute.Search) },
                        onAccountClick = { showAccountSheet = true },
                        onTrackClick = { track, queue ->
                            app.playerController.playTrack(track, queue)
                        },
                        onCardClick = ::openCard,
                        onTrackMoreClick = { optionsTrack = it }
                    )
                }

                is NavRoute.Library -> {
                    LibraryScreen(
                        repository = app.repository,
                        accountInfo = accountInfo,
                        publicMusicFolder = app.downloadManager.publicFolderDisplayPath,
                        currentTrackId = playerState.currentTrack?.videoId,
                        isPlaying = playerState.isPlaying,
                        downloads = downloads,
                        bottomContentPadding = bottomListPadding,
                        onSearchClick = { navigateTo(NavRoute.Search) },
                        onAccountClick = { showAccountSheet = true },
                        onSignInClick = { onLaunchGoogleSignIn(false, true) },
                        onTrackClick = { track, queue ->
                            app.playerController.playTrack(track, queue)
                        },
                        onCardClick = ::openCard,
                        onTrackMoreClick = { optionsTrack = it }
                    )
                }

                is NavRoute.Search -> {
                    SearchScreen(
                        repository = app.repository,
                        currentTrackId = playerState.currentTrack?.videoId,
                        isPlaying = playerState.isPlaying,
                        downloads = downloads,
                        bottomContentPadding = bottomListPadding,
                        onBackClick = { popBack() },
                        onTrackClick = { track, queue ->
                            app.playerController.playTrack(track, queue)
                        },
                        onCardClick = ::openCard,
                        onTrackMoreClick = { optionsTrack = it }
                    )
                }

                is NavRoute.Browse -> {
                    BrowseDetailScreen(
                        browseId = route.browseId,
                        fallbackTitle = route.title,
                        fallbackType = route.type,
                        repository = app.repository,
                        currentTrackId = playerState.currentTrack?.videoId,
                        isPlaying = playerState.isPlaying,
                        downloads = downloads,
                        bottomContentPadding = bottomListPadding,
                        onBackClick = { popBack() },
                        onTrackClick = { track, queue, playlistId ->
                            app.playerController.playTrack(track, queue, playlistId)
                        },
                        onCardClick = ::openCard,
                        onTrackMoreClick = { optionsTrack = it },
                        onDownloadAllClick = { tracks ->
                            app.downloadManager.downloadTracks(tracks)
                            scope.launch {
                                snackbarHostState.showSnackbar("Скачивание ${tracks.size} трек(ов) в Music/YTMusicFork")
                            }
                        }
                    )
                }
            }
        }

        // Bottom dock: Mini-Player + Bottom Navigation Bar
        Column(
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .fillMaxWidth()
        ) {
            if (hasActiveTrack) {
                MiniPlayerBar(
                    state = playerState,
                    onExpand = { isPlayerExpanded = true },
                    onTogglePlayPause = { app.playerController.togglePlayPause() },
                    onNext = { app.playerController.skipToNext() },
                    onPrevious = { app.playerController.skipToPrevious() },
                    modifier = if (!showBottomBar) Modifier.navigationBarsPadding() else Modifier
                )
            }

            if (showBottomBar) {
                NavigationBar(
                    containerColor = palette.surface,
                    tonalElevation = 0.dp
                ) {
                    NavigationBarItem(
                        selected = currentRoute is NavRoute.Home,
                        onClick = { navigateTo(NavRoute.Home) },
                        icon = {
                            Icon(
                                imageVector = if (currentRoute is NavRoute.Home) Icons.Rounded.Home else Icons.Outlined.Home,
                                contentDescription = "Главная"
                            )
                        },
                        label = { Text("Главная", fontSize = 11.sp, maxLines = 1) },
                        colors = NavigationBarItemDefaults.colors(
                            selectedIconColor = palette.textPrimary,
                            selectedTextColor = palette.textPrimary,
                            unselectedIconColor = palette.textSecondary,
                            unselectedTextColor = palette.textSecondary,
                            indicatorColor = Color.Transparent
                        )
                    )
                    NavigationBarItem(
                        selected = currentRoute is NavRoute.Wave,
                        onClick = { navigateTo(NavRoute.Wave) },
                        icon = {
                            val isWaveSelected = currentRoute is NavRoute.Wave
                            FlowingWaveIcon(
                                tint = if (isWaveSelected) palette.textPrimary else palette.textSecondary,
                                size = 24.dp,
                                filled = isWaveSelected
                            )
                        },
                        label = { Text("Волна", fontSize = 11.sp, maxLines = 1) },
                        colors = NavigationBarItemDefaults.colors(
                            selectedIconColor = palette.textPrimary,
                            selectedTextColor = palette.textPrimary,
                            unselectedIconColor = palette.textSecondary,
                            unselectedTextColor = palette.textSecondary,
                            indicatorColor = Color.Transparent
                        )
                    )
                    NavigationBarItem(
                        selected = currentRoute is NavRoute.Explore,
                        onClick = { navigateTo(NavRoute.Explore) },
                        icon = {
                            Icon(
                                imageVector = if (currentRoute is NavRoute.Explore) Icons.Rounded.Explore else Icons.Outlined.Explore,
                                contentDescription = "Обзор"
                            )
                        },
                        label = { Text("Обзор", fontSize = 11.sp, maxLines = 1) },
                        colors = NavigationBarItemDefaults.colors(
                            selectedIconColor = palette.textPrimary,
                            selectedTextColor = palette.textPrimary,
                            unselectedIconColor = palette.textSecondary,
                            unselectedTextColor = palette.textSecondary,
                            indicatorColor = Color.Transparent
                        )
                    )
                    NavigationBarItem(
                        selected = currentRoute is NavRoute.Library,
                        onClick = { navigateTo(NavRoute.Library) },
                        icon = {
                            Icon(
                                imageVector = if (currentRoute is NavRoute.Library) Icons.Rounded.LibraryMusic else Icons.Outlined.LibraryMusic,
                                contentDescription = "Библиотека"
                            )
                        },
                        label = { Text("Библиотека", fontSize = 11.sp, maxLines = 1) },
                        colors = NavigationBarItemDefaults.colors(
                            selectedIconColor = palette.textPrimary,
                            selectedTextColor = palette.textPrimary,
                            unselectedIconColor = palette.textSecondary,
                            unselectedTextColor = palette.textSecondary,
                            indicatorColor = Color.Transparent
                        )
                    )
                }
            }
        }

        // Full-Screen Swipeable Player Sheet
        AnimatedVisibility(
            visible = isPlayerExpanded && hasActiveTrack,
            enter = slideInVertically(initialOffsetY = { it }) + fadeIn(),
            exit = slideOutVertically(targetOffsetY = { it }) + fadeOut(),
            modifier = Modifier.fillMaxSize()
        ) {
            val activeTrack = playerState.currentTrack
            FullScreenPlayerSheet(
                state = playerState,
                waveConfig = waveConfig,
                selectedVisual = selectedVisual,
                audioAnalyzer = app.liveAudioAnalyzer,
                isLiked = activeTrack != null && likedIds.contains(activeTrack.videoId),
                downloadRecord = activeTrack?.let { downloads[it.videoId] },
                onCollapse = { isPlayerExpanded = false },
                onTogglePlayPause = { app.playerController.togglePlayPause() },
                onNext = { app.playerController.skipToNext() },
                onPrevious = { app.playerController.skipToPrevious() },
                onSeek = { app.playerController.seekTo(it) },
                onToggleShuffle = { app.playerController.toggleShuffle() },
                onCycleRepeat = { app.playerController.cycleRepeatMode() },
                onToggleLike = {
                    activeTrack?.let { handleToggleLike(it) }
                },
                onDislike = {
                    activeTrack?.let { t ->
                        app.playerController.dislikeTrack(t)
                        scope.launch { snackbarHostState.showSnackbar("Трек скрыт из Моей волны") }
                    }
                },
                onToggleDownload = {
                    activeTrack?.let { toggleDownload(it) }
                },
                onStartTrackWave = {
                    activeTrack?.let { t ->
                        val alreadySeeded = playerState.isWaveMode && playerState.waveSeedTrack?.videoId == t.videoId
                        app.playerController.startWaveFromTrack(t, shake = alreadySeeded)
                        scope.launch {
                            snackbarHostState.showSnackbar(
                                if (alreadySeeded) "Обновляем похожие на «${t.title}»…"
                                else "Волна по треку «${t.title}»"
                            )
                        }
                    }
                },
                onTuneWave = { showWaveSettings = true },
                onShakeWave = {
                    val seed = playerState.waveSeedTrack
                    if (seed != null) {
                        app.playerController.startWaveFromTrack(seed, shake = true)
                        scope.launch { snackbarHostState.showSnackbar("Обновляем похожие на «${seed.title}»…") }
                    } else {
                        app.playerController.startMyWave(shake = true)
                        scope.launch { snackbarHostState.showSnackbar("Обновляем поток Моей волны...") }
                    }
                },
                onOpenOptions = { optionsTrack = it },
                onQueueItemClick = { idx -> app.playerController.playQueueAt(idx) },
                onRemoveQueueItem = { idx -> app.playerController.removeFromQueue(idx) }
            )
        }

        // Clean, centered, swipe-to-dismiss floating pill toast at the top (never overlaps mini-player!)
        SnackbarHost(
            hostState = snackbarHostState,
            modifier = Modifier
                .align(Alignment.TopCenter)
                .statusBarsPadding()
                .padding(top = 56.dp, start = 20.dp, end = 20.dp)
        ) { data ->
            Surface(
                color = palette.surfaceElevated.copy(alpha = 0.96f),
                shape = RoundedCornerShape(22.dp),
                border = BorderStroke(1.dp, Color.White.copy(alpha = 0.14f)),
                shadowElevation = 8.dp,
                modifier = Modifier
                    .clip(RoundedCornerShape(22.dp))
                    .pointerInput(data) {
                        detectDragGestures { _, dragAmount ->
                            if (kotlin.math.abs(dragAmount.y) > 10f || kotlin.math.abs(dragAmount.x) > 16f) {
                                data.dismiss()
                            }
                        }
                    }
                    .clickable { data.dismiss() }
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = data.visuals.message,
                        color = palette.textPrimary,
                        fontSize = 13.sp,
                        fontWeight = FontWeight.Medium,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f, fill = false)
                    )
                    val actionLabel = data.visuals.actionLabel
                    if (!actionLabel.isNullOrBlank()) {
                        Spacer(modifier = Modifier.width(12.dp))
                        Text(
                            text = actionLabel,
                            color = palette.accent,
                            fontSize = 13.sp,
                            fontWeight = FontWeight.Bold,
                            modifier = Modifier
                                .clip(RoundedCornerShape(10.dp))
                                .clickable { data.performAction() }
                                .padding(horizontal = 6.dp, vertical = 2.dp)
                        )
                    }
                }
            }
        }
    }

    // Track Context Options Sheet
    optionsTrack?.let { track ->
        TrackOptionsBottomSheet(
            track = track,
            isLiked = likedIds.contains(track.videoId),
            downloadRecord = downloads[track.videoId],
            onDismiss = { optionsTrack = null },
            onPlayNext = {
                app.playerController.playNext(track)
                scope.launch { snackbarHostState.showSnackbar("Будет играть следующим") }
            },
            onAddToQueue = {
                app.playerController.addToQueue(track)
                scope.launch { snackbarHostState.showSnackbar("Добавлено в очередь") }
            },
            onStartTrackWave = {
                app.playerController.startWaveFromTrack(track)
                scope.launch { snackbarHostState.showSnackbar("Волна по треку «${track.title}»") }
            },
            onToggleLike = {
                handleToggleLike(track)
            },
            onDislike = {
                app.playerController.dislikeTrack(track)
                scope.launch { snackbarHostState.showSnackbar("Трек исключён из Моей волны") }
            },
            onToggleDownload = { toggleDownload(track) },
            onGoToArtist = track.artistId?.let { artistId ->
                {
                    isPlayerExpanded = false
                    navigateTo(NavRoute.Browse(artistId, track.artist.ifBlank { "Исполнитель" }, CardType.ARTIST))
                }
            },
            onGoToAlbum = track.albumId?.let { albumId ->
                {
                    isPlayerExpanded = false
                    navigateTo(NavRoute.Browse(albumId, track.album.ifBlank { "Альбом" }, CardType.ALBUM))
                }
            }
        )
    }

    // My Wave Tuning Sheet
    if (showWaveSettings) {
        WaveSettingsBottomSheet(
            currentConfig = waveConfig,
            onDismiss = { showWaveSettings = false },
            onApplyAndPlay = { newConfig ->
                app.playerController.applyWaveConfigAndStart(newConfig)
                scope.launch { snackbarHostState.showSnackbar("Моя волна: ${newConfig.summaryText()}") }
            }
        )
    }

    // Account, 5 Themes & Storage Sheet
    if (showAccountSheet) {
        val context = LocalContext.current
        val isBatteryUnrestricted = remember(showAccountSheet) {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
                val pm = context.getSystemService(PowerManager::class.java)
                pm?.isIgnoringBatteryOptimizations(context.packageName) == true
            } else {
                true
            }
        }
        val downloadedCount = downloads.values.count { it.status == DownloadStatus.DOWNLOADED }
        AccountBottomSheet(
            accountInfo = accountInfo,
            selectedTheme = selectedTheme,
            selectedVisual = selectedVisual,
            publicMusicFolder = app.downloadManager.publicFolderDisplayPath,
            cacheSizeBytes = app.audioCacheProvider.cacheSizeBytes(),
            downloadedSizeBytes = app.downloadManager.totalDownloadedBytes(),
            downloadedCount = downloadedCount,
            onDismiss = { showAccountSheet = false },
            onSelectTheme = { theme ->
                app.themeManager.setTheme(theme)
            },
            onSelectVisual = { visual ->
                app.themeManager.setVisual(visual)
            },
            onSignInClick = { onLaunchGoogleSignIn(false, true) },
            onSwitchAccountClick = { onLaunchGoogleSignIn(true, true) },
            onSignOutClick = {
                app.authManager.signOut(clearWebViewCookies = false)
                scope.launch { snackbarHostState.showSnackbar("Переключено в гостевой режим") }
            },
            onClearCacheClick = {
                app.audioCacheProvider.clearCache()
                scope.launch { snackbarHostState.showSnackbar("Кэш потоков очищен") }
            },
            isBatteryUnrestricted = isBatteryUnrestricted,
            onOpenBatterySettings = {
                try {
                    val intent = Intent(Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS).apply {
                        addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                    }
                    context.startActivity(intent)
                } catch (_: Exception) {
                    runCatching {
                        val fallback = Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS).apply {
                            data = Uri.fromParts("package", context.packageName, null)
                            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                        }
                        context.startActivity(fallback)
                    }
                }
            }
        )
    }
}
