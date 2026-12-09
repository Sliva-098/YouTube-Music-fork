package com.ytmusic.fork.ui.components

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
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
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.DirectionsWalk
import androidx.compose.material.icons.automirrored.rounded.TrendingUp
import androidx.compose.material.icons.rounded.Album
import androidx.compose.material.icons.rounded.AllInclusive
import androidx.compose.material.icons.rounded.Bedtime
import androidx.compose.material.icons.rounded.Bolt
import androidx.compose.material.icons.rounded.Celebration
import androidx.compose.material.icons.rounded.CenterFocusStrong
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.DarkMode
import androidx.compose.material.icons.rounded.DirectionsCar
import androidx.compose.material.icons.rounded.Explore
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material.icons.rounded.FitnessCenter
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material.icons.rounded.Headphones
import androidx.compose.material.icons.rounded.Laptop
import androidx.compose.material.icons.rounded.Mic
import androidx.compose.material.icons.rounded.NewReleases
import androidx.compose.material.icons.rounded.Nightlife
import androidx.compose.material.icons.rounded.Piano
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Spa
import androidx.compose.material.icons.rounded.Star
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material.icons.rounded.WaterDrop
import androidx.compose.material.icons.rounded.WbSunny
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.ytmusic.fork.data.wave.WaveActivity
import com.ytmusic.fork.data.wave.WaveCharacter
import com.ytmusic.fork.data.wave.WaveConfig
import com.ytmusic.fork.data.wave.WaveFreshness
import com.ytmusic.fork.data.wave.WaveGenre
import com.ytmusic.fork.data.wave.WaveLanguage
import com.ytmusic.fork.data.wave.WaveMood
import com.ytmusic.fork.ui.theme.YtmColors
import kotlin.math.PI
import kotlin.math.sin

/**
 * Custom sleek flowing soundwave icon (Bottom Nav & Wave UI).
 */
@Composable
fun FlowingWaveIcon(
    tint: Color,
    modifier: Modifier = Modifier,
    size: Dp = 24.dp,
    filled: Boolean = false
) {
    Canvas(modifier = modifier.size(size)) {
        val w = this.size.width
        val h = this.size.height
        val centerY = h * 0.5f
        val strokeWidth = if (filled) w * 0.115f else w * 0.095f

        val barHeights = floatArrayOf(0.28f, 0.58f, 0.86f, 0.52f, 0.30f)
        val xPositions = floatArrayOf(0.14f, 0.32f, 0.50f, 0.68f, 0.86f)

        for (i in barHeights.indices) {
            val x = w * xPositions[i]
            val halfBar = (h * barHeights[i]) * 0.5f
            drawLine(
                color = tint,
                start = Offset(x, centerY - halfBar),
                end = Offset(x, centerY + halfBar),
                strokeWidth = strokeWidth,
                cap = StrokeCap.Round
            )
        }
    }
}

/**
 * Calm, minimalist silk-wave background canvas for the My Wave screen.
 */
@Composable
fun CalmWaveBackground(
    isActivePlaying: Boolean,
    modifier: Modifier = Modifier
) {
    val palette = YtmColors.current
    val waveTint = if (palette.isLightweight) Color.White else palette.accent

    val phase = if (palette.isLightweight) {
        0f
    } else {
        val transition = rememberInfiniteTransition(label = "calmWavePhase")
        val anim by transition.animateFloat(
            initialValue = 0f,
            targetValue = (2.0 * PI).toFloat(),
            animationSpec = infiniteRepeatable(
                animation = tween(
                    durationMillis = if (isActivePlaying) 7500 else 16000,
                    easing = LinearEasing
                ),
                repeatMode = RepeatMode.Restart
            ),
            label = "phaseAnim"
        )
        anim
    }

    val breathe = if (palette.isLightweight) {
        0.5f
    } else {
        val transition = rememberInfiniteTransition(label = "calmWaveBreathe")
        val anim by transition.animateFloat(
            initialValue = 0f,
            targetValue = 1f,
            animationSpec = infiniteRepeatable(
                animation = tween(
                    durationMillis = if (isActivePlaying) 3600 else 6500,
                    easing = LinearEasing
                ),
                repeatMode = RepeatMode.Reverse
            ),
            label = "breatheAnim"
        )
        anim
    }

    Canvas(modifier = modifier.fillMaxSize()) {
        val w = size.width
        val h = size.height
        val centerX = w * 0.5f
        val centerY = h * 0.38f

        if (!palette.isLightweight) {
            val baseRadius = w * (0.56f + breathe * 0.08f)
            drawCircle(
                brush = Brush.radialGradient(
                    colors = listOf(
                        waveTint.copy(alpha = if (isActivePlaying) 0.13f else 0.06f),
                        waveTint.copy(alpha = if (isActivePlaying) 0.04f else 0.015f),
                        Color.Transparent
                    ),
                    center = Offset(centerX, centerY),
                    radius = baseRadius
                ),
                radius = baseRadius,
                center = Offset(centerX, centerY)
            )

            val ringCount = if (isActivePlaying) 3 else 2
            for (r in 1..ringCount) {
                val radius = w * (0.20f + r * 0.11f) + breathe * (if (isActivePlaying) 14f else 5f)
                val alpha = (if (isActivePlaying) 0.11f else 0.05f) / r
                drawCircle(
                    color = Color.White.copy(alpha = alpha),
                    radius = radius,
                    center = Offset(centerX, centerY),
                    style = Stroke(width = 1.dp.toPx())
                )
            }
        }

        val ribbonConfigs = listOf(
            Triple(0.36f, if (isActivePlaying) 26f else 10f, 1.0f),
            Triple(0.39f, if (isActivePlaying) 19f else 7f, 1.35f),
            Triple(0.42f, if (isActivePlaying) 14f else 5f, 0.75f)
        )

        val stepPx = 16f
        ribbonConfigs.forEachIndexed { idx, (yRatio, ampDp, freq) ->
            val amp = ampDp.dp.toPx() * (if (palette.isLightweight) 0.4f else (0.85f + breathe * 0.25f))
            val baseY = h * yRatio
            val path = Path()
            var x = 0f
            var started = false
            while (x <= w + stepPx) {
                val nx = x / w
                val edgeEnvelope = sin(nx * PI).toFloat()
                val y = baseY + sin(nx * 2.0 * PI * freq + phase + idx * 1.4).toFloat() * amp * edgeEnvelope
                if (!started) {
                    path.moveTo(x, y)
                    started = true
                } else {
                    path.lineTo(x, y)
                }
                x += stepPx
            }

            val lineAlpha = when {
                palette.isLightweight -> 0.06f
                isActivePlaying -> 0.18f - idx * 0.04f
                else -> 0.08f - idx * 0.015f
            }.coerceAtLeast(0.03f)

            val strokeColor = if (idx == 0 && !palette.isLightweight) {
                waveTint.copy(alpha = lineAlpha * 1.2f)
            } else {
                Color.White.copy(alpha = lineAlpha)
            }

            drawPath(
                path = path,
                color = strokeColor,
                style = Stroke(
                    width = (1.6f - idx * 0.25f).dp.toPx(),
                    cap = StrokeCap.Round
                )
            )
        }
    }
}

private enum class TunerCategory(val label: String) {
    MOOD("Настроение"),
    ACTIVITY("Занятие"),
    GENRE("Жанр"),
    CHARACTER("Характер")
}

/**
 * Clean, spacious, tabbed Wave Tuner Bottom Sheet:
 * - Shows ONE clean category at a time (no "airplane cockpit" wall of 40 switches!).
 * - Visual 2-column icon cards with generous breathing room.
 * - Removable active filter tags above one clean Apply button.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun WaveSettingsBottomSheet(
    currentConfig: WaveConfig,
    onDismiss: () -> Unit,
    onApplyAndPlay: (WaveConfig) -> Unit
) {
    val palette = YtmColors.current
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    var draft by remember(currentConfig) { mutableStateOf(currentConfig) }
    var activeTab by remember { mutableStateOf(TunerCategory.MOOD) }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = palette.surface,
        dragHandle = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 12.dp, bottom = 6.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Surface(
                    color = palette.textSecondary.copy(alpha = 0.35f),
                    shape = RoundedCornerShape(4.dp),
                    modifier = Modifier
                        .width(38.dp)
                        .height(4.dp)
                ) {}
            }
        }
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(bottom = 26.dp)
        ) {
            // Header row: Title + quiet Reset link
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "Настройка волны",
                    style = MaterialTheme.typography.titleLarge,
                    color = palette.textPrimary,
                    modifier = Modifier.weight(1f)
                )
                if (draft.hasActiveFilters || draft.freshness != WaveFreshness.STRICT) {
                    Text(
                        text = "Сбросить",
                        style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.Medium),
                        color = palette.textSecondary,
                        modifier = Modifier
                            .clip(RoundedCornerShape(10.dp))
                            .clickable { draft = WaveConfig() }
                            .padding(horizontal = 10.dp, vertical = 6.dp)
                    )
                }
            }

            Spacer(modifier = Modifier.height(14.dp))

            // 4 Clean Category Tabs (with subtle active indicator dot)
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp),
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                TunerCategory.entries.forEach { tab ->
                    val isSelected = tab == activeTab
                    val hasValue = when (tab) {
                        TunerCategory.MOOD -> draft.mood != WaveMood.ANY
                        TunerCategory.ACTIVITY -> draft.activity != WaveActivity.ANY
                        TunerCategory.GENRE -> draft.genre != WaveGenre.ANY || draft.language != WaveLanguage.ANY
                        TunerCategory.CHARACTER -> draft.character != WaveCharacter.BALANCED
                    }
                    Surface(
                        color = if (isSelected) Color.White else palette.surfaceElevated,
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier
                            .weight(1f)
                            .clip(RoundedCornerShape(14.dp))
                            .clickable { activeTab = tab }
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 6.dp, vertical = 10.dp),
                            horizontalArrangement = Arrangement.Center,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = tab.label,
                                fontSize = 12.sp,
                                fontWeight = if (isSelected) FontWeight.SemiBold else FontWeight.Medium,
                                color = if (isSelected) Color.Black else palette.textSecondary,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            if (hasValue && !isSelected) {
                                Spacer(modifier = Modifier.width(4.dp))
                                Box(
                                    modifier = Modifier
                                        .size(5.dp)
                                        .clip(CircleShape)
                                        .background(Color.White)
                                )
                            }
                        }
                    }
                }
            }

            Spacer(modifier = Modifier.height(16.dp))

            // Spacious single-category visual content
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 300.dp, max = 390.dp)
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = 20.dp)
            ) {
                AnimatedContent(
                    targetState = activeTab,
                    transitionSpec = { fadeIn(tween(180)) togetherWith fadeOut(tween(140)) },
                    label = "tunerTabSwitch"
                ) { tab ->
                    when (tab) {
                        TunerCategory.MOOD -> {
                            TwoColumnVisualGrid(
                                items = WaveMood.entries,
                                selected = draft.mood,
                                label = { it.label },
                                icon = { moodIcon(it) },
                                onSelect = { draft = draft.copy(mood = it) }
                            )
                        }

                        TunerCategory.ACTIVITY -> {
                            TwoColumnVisualGrid(
                                items = WaveActivity.entries,
                                selected = draft.activity,
                                label = { it.label },
                                icon = { activityIcon(it) },
                                onSelect = { draft = draft.copy(activity = it) }
                            )
                        }

                        TunerCategory.GENRE -> {
                            Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
                                // Clean 4-item Language Segmented Bar
                                Column {
                                    Text(
                                        text = "Язык",
                                        style = MaterialTheme.typography.labelMedium,
                                        color = palette.textSecondary,
                                        modifier = Modifier.padding(bottom = 8.dp)
                                    )
                                    SegmentedChoiceBar(
                                        items = WaveLanguage.entries,
                                        selected = draft.language,
                                        label = { shortLanguageLabel(it) },
                                        onSelect = { draft = draft.copy(language = it) }
                                    )
                                }

                                // 2-Column Visual Genre Cards
                                Column {
                                    Text(
                                        text = "Жанр",
                                        style = MaterialTheme.typography.labelMedium,
                                        color = palette.textSecondary,
                                        modifier = Modifier.padding(bottom = 8.dp)
                                    )
                                    TwoColumnVisualGrid(
                                        items = WaveGenre.entries,
                                        selected = draft.genre,
                                        label = { it.label },
                                        icon = { genreIcon(it) },
                                        onSelect = { draft = draft.copy(genre = it) }
                                    )
                                }
                            }
                        }

                        TunerCategory.CHARACTER -> {
                            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                                WaveCharacter.entries.forEach { ch ->
                                    val isSelected = ch == draft.character
                                    Surface(
                                        color = if (isSelected) Color.White.copy(alpha = 0.12f) else palette.surfaceElevated,
                                        shape = RoundedCornerShape(16.dp),
                                        border = BorderStroke(
                                            width = if (isSelected) 1.5.dp else 1.dp,
                                            color = if (isSelected) Color.White.copy(alpha = 0.7f) else palette.divider
                                        ),
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .clip(RoundedCornerShape(16.dp))
                                            .clickable { draft = draft.copy(character = ch) }
                                    ) {
                                        Row(
                                            modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp),
                                            verticalAlignment = Alignment.CenterVertically
                                        ) {
                                            Box(
                                                modifier = Modifier
                                                    .size(36.dp)
                                                    .clip(CircleShape)
                                                    .background(if (isSelected) Color.White else palette.surface),
                                                contentAlignment = Alignment.Center
                                            ) {
                                                Icon(
                                                    imageVector = characterIcon(ch),
                                                    contentDescription = null,
                                                    tint = if (isSelected) Color.Black else palette.textSecondary,
                                                    modifier = Modifier.size(18.dp)
                                                )
                                            }
                                            Spacer(modifier = Modifier.width(12.dp))
                                            Column(modifier = Modifier.weight(1f)) {
                                                Text(
                                                    text = ch.label,
                                                    style = MaterialTheme.typography.bodyLarge.copy(fontWeight = FontWeight.SemiBold),
                                                    color = palette.textPrimary
                                                )
                                                Text(
                                                    text = ch.description,
                                                    style = MaterialTheme.typography.labelMedium,
                                                    color = palette.textSecondary
                                                )
                                            }
                                            if (isSelected) {
                                                Icon(
                                                    imageVector = Icons.Rounded.Check,
                                                    contentDescription = null,
                                                    tint = Color.White,
                                                    modifier = Modifier.size(20.dp)
                                                )
                                            }
                                        }
                                    }
                                }

                                Spacer(modifier = Modifier.height(6.dp))

                                Column {
                                    Text(
                                        text = "Защита от повторов",
                                        style = MaterialTheme.typography.labelMedium,
                                        color = palette.textSecondary,
                                        modifier = Modifier.padding(bottom = 8.dp)
                                    )
                                    SegmentedChoiceBar(
                                        items = WaveFreshness.entries,
                                        selected = draft.freshness,
                                        label = { shortFreshnessLabel(it) },
                                        onSelect = { draft = draft.copy(freshness = it) }
                                    )
                                }
                            }
                        }
                    }
                }
            }

            Spacer(modifier = Modifier.height(14.dp))
            HorizontalDivider(color = palette.divider)

            // Active Filter Tags Strip (only shown when user has chosen filters, each individually removable!)
            val activeTags = buildList<Pair<String, () -> Unit>> {
                if (draft.mood != WaveMood.ANY) add(draft.mood.label to { draft = draft.copy(mood = WaveMood.ANY) })
                if (draft.activity != WaveActivity.ANY) add(draft.activity.label to { draft = draft.copy(activity = WaveActivity.ANY) })
                if (draft.genre != WaveGenre.ANY) add(draft.genre.label to { draft = draft.copy(genre = WaveGenre.ANY) })
                if (draft.language != WaveLanguage.ANY) add(draft.language.label to { draft = draft.copy(language = WaveLanguage.ANY) })
                if (draft.character != WaveCharacter.BALANCED) add(draft.character.label to { draft = draft.copy(character = WaveCharacter.BALANCED) })
            }

            if (activeTags.isNotEmpty()) {
                LazyRow(
                    contentPadding = PaddingValues(horizontal = 20.dp, vertical = 10.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    items(activeTags, key = { it.first }) { (tagLabel, onRemove) ->
                        Surface(
                            color = palette.surfaceElevated,
                            shape = RoundedCornerShape(16.dp),
                            border = BorderStroke(1.dp, palette.divider),
                            modifier = Modifier
                                .clip(RoundedCornerShape(16.dp))
                                .clickable(onClick = onRemove)
                        ) {
                            Row(
                                modifier = Modifier.padding(start = 12.dp, end = 8.dp, top = 6.dp, bottom = 6.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = tagLabel,
                                    fontSize = 12.sp,
                                    color = palette.textPrimary,
                                    fontWeight = FontWeight.Medium
                                )
                                Spacer(modifier = Modifier.width(4.dp))
                                Icon(
                                    imageVector = Icons.Rounded.Close,
                                    contentDescription = "Убрать",
                                    tint = palette.textSecondary,
                                    modifier = Modifier.size(14.dp)
                                )
                            }
                        }
                    }
                }
            } else {
                Spacer(modifier = Modifier.height(14.dp))
            }

            // Single Clean Full-Width Apply CTA
            Button(
                onClick = {
                    onApplyAndPlay(draft)
                    onDismiss()
                },
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp),
                contentPadding = PaddingValues(vertical = 14.dp),
                colors = ButtonDefaults.buttonColors(
                    containerColor = Color.White,
                    contentColor = Color.Black
                ),
                shape = RoundedCornerShape(26.dp)
            ) {
                Icon(Icons.Rounded.PlayArrow, contentDescription = null, modifier = Modifier.size(20.dp))
                Spacer(modifier = Modifier.width(6.dp))
                Text(
                    text = "Применить и слушать",
                    fontSize = 15.sp,
                    fontWeight = FontWeight.SemiBold
                )
            }
        }
    }
}

@Composable
private fun <T> TwoColumnVisualGrid(
    items: List<T>,
    selected: T,
    label: (T) -> String,
    icon: (T) -> ImageVector,
    onSelect: (T) -> Unit
) {
    val palette = YtmColors.current
    val rows = items.chunked(2)
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        rows.forEach { pair ->
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                pair.forEach { item ->
                    val isSelected = item == selected
                    Surface(
                        color = if (isSelected) Color.White.copy(alpha = 0.13f) else palette.surfaceElevated,
                        shape = RoundedCornerShape(16.dp),
                        border = BorderStroke(
                            width = if (isSelected) 1.5.dp else 1.dp,
                            color = if (isSelected) Color.White.copy(alpha = 0.75f) else palette.divider
                        ),
                        modifier = Modifier
                            .weight(1f)
                            .clip(RoundedCornerShape(16.dp))
                            .clickable { onSelect(item) }
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 14.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(34.dp)
                                    .clip(CircleShape)
                                    .background(if (isSelected) Color.White else palette.surface),
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(
                                    imageVector = icon(item),
                                    contentDescription = null,
                                    tint = if (isSelected) Color.Black else palette.textSecondary,
                                    modifier = Modifier.size(18.dp)
                                )
                            }
                            Spacer(modifier = Modifier.width(10.dp))
                            Text(
                                text = label(item),
                                style = MaterialTheme.typography.bodyMedium.copy(
                                    fontSize = 13.5.sp,
                                    fontWeight = if (isSelected) FontWeight.SemiBold else FontWeight.Medium
                                ),
                                color = if (isSelected) Color.White else palette.textPrimary,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                }
                if (pair.size == 1) {
                    Spacer(modifier = Modifier.weight(1f))
                }
            }
        }
    }
}

@Composable
private fun <T> SegmentedChoiceBar(
    items: List<T>,
    selected: T,
    label: (T) -> String,
    onSelect: (T) -> Unit
) {
    val palette = YtmColors.current
    Surface(
        color = palette.surfaceElevated,
        shape = RoundedCornerShape(14.dp),
        border = BorderStroke(1.dp, palette.divider),
        modifier = Modifier.fillMaxWidth()
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(4.dp),
            horizontalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            items.forEach { item ->
                val isSelected = item == selected
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .clip(RoundedCornerShape(10.dp))
                        .background(if (isSelected) Color.White else Color.Transparent)
                        .clickable { onSelect(item) }
                        .padding(vertical = 9.dp, horizontal = 4.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = label(item),
                        fontSize = 12.sp,
                        fontWeight = if (isSelected) FontWeight.SemiBold else FontWeight.Medium,
                        color = if (isSelected) Color.Black else palette.textSecondary,
                        textAlign = TextAlign.Center,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
        }
    }
}

private fun moodIcon(mood: WaveMood): ImageVector = when (mood) {
    WaveMood.ANY -> Icons.Rounded.AllInclusive
    WaveMood.ENERGETIC -> Icons.Rounded.Bolt
    WaveMood.UPBEAT -> Icons.Rounded.WbSunny
    WaveMood.HAPPY -> Icons.Rounded.Celebration
    WaveMood.CALM -> Icons.Rounded.Spa
    WaveMood.SAD -> Icons.Rounded.WaterDrop
    WaveMood.DARK -> Icons.Rounded.DarkMode
    WaveMood.FOCUS -> Icons.Rounded.CenterFocusStrong
}

private fun activityIcon(activity: WaveActivity): ImageVector = when (activity) {
    WaveActivity.ANY -> Icons.Rounded.AllInclusive
    WaveActivity.WORKOUT -> Icons.Rounded.FitnessCenter
    WaveActivity.DRIVING -> Icons.Rounded.DirectionsCar
    WaveActivity.WORK -> Icons.Rounded.Laptop
    WaveActivity.PARTY -> Icons.Rounded.Nightlife
    WaveActivity.WALK -> Icons.AutoMirrored.Rounded.DirectionsWalk
    WaveActivity.SLEEP -> Icons.Rounded.Bedtime
}

private fun genreIcon(genre: WaveGenre): ImageVector = when (genre) {
    WaveGenre.ANY -> Icons.Rounded.AllInclusive
    WaveGenre.PHONK_ELECTRONIC -> Icons.Rounded.GraphicEq
    WaveGenre.HIPHOP -> Icons.Rounded.Mic
    WaveGenre.POP -> Icons.Rounded.Star
    WaveGenre.ROCK -> Icons.Rounded.Bolt
    WaveGenre.INDIE -> Icons.Rounded.Album
    WaveGenre.LOFI_CHILL -> Icons.Rounded.Headphones
    WaveGenre.JAZZ_CLASSICAL -> Icons.Rounded.Piano
}

private fun characterIcon(ch: WaveCharacter): ImageVector = when (ch) {
    WaveCharacter.BALANCED -> Icons.Rounded.Tune
    WaveCharacter.DISCOVERY -> Icons.Rounded.Explore
    WaveCharacter.POPULAR -> Icons.AutoMirrored.Rounded.TrendingUp
    WaveCharacter.FAVORITES -> Icons.Rounded.Favorite
    WaveCharacter.NEW_RELEASES -> Icons.Rounded.NewReleases
}

private fun shortLanguageLabel(lang: WaveLanguage): String = when (lang) {
    WaveLanguage.ANY -> "Любой"
    WaveLanguage.RUSSIAN -> "Русский"
    WaveLanguage.FOREIGN -> "Иностр."
    WaveLanguage.INSTRUMENTAL -> "Без слов"
}

private fun shortFreshnessLabel(f: WaveFreshness): String = when (f) {
    WaveFreshness.NORMAL -> "24 часа"
    WaveFreshness.STRICT -> "7 дней"
    WaveFreshness.ULTRA -> "30 дней"
}
