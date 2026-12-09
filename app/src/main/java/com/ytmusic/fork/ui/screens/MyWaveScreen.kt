package com.ytmusic.fork.ui.screens

import androidx.compose.foundation.BorderStroke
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
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.ytmusic.fork.data.model.AccountInfo
import com.ytmusic.fork.data.prefs.PlaybackVisualId
import com.ytmusic.fork.data.wave.WaveActivity
import com.ytmusic.fork.data.wave.WaveCharacter
import com.ytmusic.fork.data.wave.WaveConfig
import com.ytmusic.fork.data.wave.WaveFreshness
import com.ytmusic.fork.data.wave.WaveGenre
import com.ytmusic.fork.data.wave.WaveLanguage
import com.ytmusic.fork.data.wave.WaveMood
import com.ytmusic.fork.playback.LiveAudioAnalyzer
import com.ytmusic.fork.playback.PlayerUiState
import com.ytmusic.fork.ui.components.FlowingWaveIcon
import com.ytmusic.fork.ui.components.PlaybackVisualCanvas
import com.ytmusic.fork.ui.components.YtmTopBar
import com.ytmusic.fork.ui.components.resolveGenreVisualColors
import com.ytmusic.fork.ui.theme.YtmColors

private data class CalmWavePreset(
    val title: String,
    val config: WaveConfig
)

private val CALM_PRESETS = listOf(
    CalmWavePreset(
        title = "По вкусу",
        config = WaveConfig(character = WaveCharacter.BALANCED, freshness = WaveFreshness.STRICT)
    ),
    CalmWavePreset(
        title = "Открытия",
        config = WaveConfig(character = WaveCharacter.DISCOVERY, freshness = WaveFreshness.STRICT)
    ),
    CalmWavePreset(
        title = "В дороге",
        config = WaveConfig(activity = WaveActivity.DRIVING, mood = WaveMood.DARK, genre = WaveGenre.PHONK_ELECTRONIC)
    ),
    CalmWavePreset(
        title = "Спокойное",
        config = WaveConfig(mood = WaveMood.CALM, freshness = WaveFreshness.STRICT)
    ),
    CalmWavePreset(
        title = "Энергия",
        config = WaveConfig(mood = WaveMood.ENERGETIC, activity = WaveActivity.WORKOUT)
    ),
    CalmWavePreset(
        title = "Фокус",
        config = WaveConfig(mood = WaveMood.FOCUS, activity = WaveActivity.WORK, language = WaveLanguage.INSTRUMENTAL)
    ),
    CalmWavePreset(
        title = "Любимое",
        config = WaveConfig(character = WaveCharacter.FAVORITES, freshness = WaveFreshness.NORMAL)
    )
)

/**
 * Calm, minimalist full-screen "Моя волна" studio:
 * - Serene dark canvas with silky subtle animated wave lines (zero loud gradients).
 * - Central Play/Pause orb + concise active mix badge.
 * - Clean "Настроить" pill button opens the full tuning sheet on demand (not cluttering the screen).
 * - Minimal horizontal quick-vibe strip near the bottom.
 */
@Composable
fun MyWaveScreen(
    accountInfo: AccountInfo,
    waveConfig: WaveConfig,
    selectedVisual: PlaybackVisualId,
    audioAnalyzer: LiveAudioAnalyzer,
    playerState: PlayerUiState,
    bottomContentPadding: PaddingValues,
    onSearchClick: () -> Unit,
    onAccountClick: () -> Unit,
    onPlayWaveClick: () -> Unit,
    onTuneWaveClick: () -> Unit,
    onShakeWaveClick: () -> Unit,
    onCycleVisualClick: () -> Unit,
    onApplyPreset: (WaveConfig) -> Unit
) {
    val palette = YtmColors.current
    val isActivePlaying = playerState.isWaveMode && playerState.isPlaying

    val (genrePrimary, genreSecondary) = resolveGenreVisualColors(
        waveConfig = waveConfig,
        currentTrack = playerState.currentTrack,
        dominantColor = playerState.dominantColor,
        fallbackPrimary = palette.accent,
        fallbackSecondary = palette.accentSecondary
    )

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(palette.background)
    ) {
        // Real-time rhythm-reactive audio visual background with smooth genre-based color shifting!
        PlaybackVisualCanvas(
            visualId = selectedVisual,
            analyzer = audioAnalyzer,
            isPlaying = playerState.isPlaying,
            accentOverride = genrePrimary,
            secondaryOverride = genreSecondary,
            centerYFraction = 0.42f,
            intensity = 1.0f,
            modifier = Modifier.fillMaxSize()
        )

        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(bottom = bottomContentPadding.calculateBottomPadding()),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            YtmTopBar(
                title = "Моя волна",
                accountInfo = accountInfo,
                onSearchClick = onSearchClick,
                onAccountClick = onAccountClick
            )

            Spacer(modifier = Modifier.weight(1f))

            // Central Minimalist Play/Pause Orb
            Surface(
                shape = CircleShape,
                color = Color.White,
                shadowElevation = if (palette.isLightweight) 0.dp else 12.dp,
                modifier = Modifier
                    .size(96.dp)
                    .clip(CircleShape)
                    .clickable(onClick = onPlayWaveClick)
            ) {
                Box(contentAlignment = Alignment.Center) {
                    if (playerState.isLoadingWave || (playerState.isWaveMode && playerState.isBuffering && !playerState.isPlaying)) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(32.dp),
                            strokeWidth = 2.8.dp,
                            color = Color.Black
                        )
                    } else {
                        Icon(
                            imageVector = if (isActivePlaying) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                            contentDescription = if (isActivePlaying) "Пауза" else "Запустить Мою волну",
                            tint = Color.Black,
                            modifier = Modifier.size(48.dp)
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.height(22.dp))

            // Track Title or Serene Wave Heading
            Text(
                text = when {
                    playerState.isLoadingWave -> "Подбираем поток..."
                    playerState.isWaveMode && playerState.currentTrack != null -> playerState.currentTrack.title
                    else -> "Моя волна"
                },
                style = MaterialTheme.typography.headlineMedium,
                color = palette.textPrimary,
                textAlign = TextAlign.Center,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.padding(horizontal = 32.dp)
            )

            Spacer(modifier = Modifier.height(6.dp))

            // Artist or Active Config Subtitle
            val subtitleText = when {
                playerState.isWaveMode && playerState.currentTrack != null && !playerState.isLoadingWave -> {
                    val artist = playerState.currentTrack.artist
                    if (artist.isNotBlank()) "$artist • ${waveConfig.summaryText()}" else waveConfig.summaryText()
                }
                else -> "${waveConfig.summaryText()} • ${waveConfig.freshness.label}"
            }
            Text(
                text = subtitleText,
                style = MaterialTheme.typography.bodyMedium,
                color = palette.textSecondary,
                textAlign = TextAlign.Center,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.padding(horizontal = 32.dp)
            )

            Spacer(modifier = Modifier.height(26.dp))

            // Clean Calm Action Row: "Настроить" + "Встряхнуть"
            Row(
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Surface(
                    color = palette.surfaceElevated.copy(alpha = 0.88f),
                    shape = RoundedCornerShape(24.dp),
                    border = BorderStroke(
                        width = 1.dp,
                        color = if (waveConfig.hasActiveFilters) Color.White.copy(alpha = 0.45f) else palette.divider
                    ),
                    modifier = Modifier
                        .clip(RoundedCornerShape(24.dp))
                        .clickable(onClick = onTuneWaveClick)
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 20.dp, vertical = 12.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Tune,
                            contentDescription = null,
                            tint = palette.textPrimary,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text = "Настроить",
                            style = MaterialTheme.typography.bodyLarge.copy(fontWeight = FontWeight.Medium),
                            color = palette.textPrimary
                        )
                    }
                }

                Surface(
                    color = palette.surfaceElevated.copy(alpha = 0.65f),
                    shape = RoundedCornerShape(24.dp),
                    border = BorderStroke(1.dp, palette.divider),
                    modifier = Modifier
                        .clip(RoundedCornerShape(24.dp))
                        .clickable(onClick = onShakeWaveClick)
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 18.dp, vertical = 12.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Refresh,
                            contentDescription = null,
                            tint = palette.textSecondary,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(
                            text = "Встряхнуть",
                            style = MaterialTheme.typography.bodyLarge,
                            color = palette.textSecondary
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.weight(1.15f))

            // Subtle Quick-Vibe Strip at the Bottom
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(bottom = 12.dp)
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 20.dp, vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    FlowingWaveIcon(
                        tint = palette.textSecondary,
                        size = 15.dp
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(
                        text = "Быстрый выбор",
                        style = MaterialTheme.typography.labelMedium,
                        color = palette.textSecondary,
                        modifier = Modifier.weight(1f)
                    )
                    if (!palette.isLightweight) {
                        Surface(
                            color = palette.surfaceElevated.copy(alpha = 0.72f),
                            shape = RoundedCornerShape(14.dp),
                            border = BorderStroke(1.dp, palette.divider),
                            modifier = Modifier
                                .clip(RoundedCornerShape(14.dp))
                                .clickable(onClick = onCycleVisualClick)
                        ) {
                            Text(
                                text = "Фон: ${selectedVisual.displayName}",
                                fontSize = 11.sp,
                                color = palette.textSecondary,
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                            )
                        }
                    }
                }

                LazyRow(
                    contentPadding = PaddingValues(horizontal = 16.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    items(CALM_PRESETS, key = { it.title }) { preset ->
                        val selected = preset.config == waveConfig
                        Surface(
                            color = if (selected) Color.White else palette.surfaceElevated.copy(alpha = 0.72f),
                            shape = RoundedCornerShape(20.dp),
                            border = if (selected) null else BorderStroke(1.dp, palette.divider),
                            modifier = Modifier
                                .clip(RoundedCornerShape(20.dp))
                                .clickable { onApplyPreset(preset.config) }
                        ) {
                            Text(
                                text = preset.title,
                                fontSize = 13.sp,
                                fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal,
                                color = if (selected) Color.Black else palette.textPrimary,
                                modifier = Modifier.padding(horizontal = 16.dp, vertical = 9.dp)
                            )
                        }
                    }
                }
            }
        }
    }
}
