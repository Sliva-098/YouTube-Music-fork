package com.ytmusic.fork.ui.components

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.unit.dp
import com.ytmusic.fork.data.model.Track
import com.ytmusic.fork.data.prefs.PlaybackVisualId
import com.ytmusic.fork.data.wave.WaveActivity
import com.ytmusic.fork.data.wave.WaveConfig
import com.ytmusic.fork.data.wave.WaveGenre
import com.ytmusic.fork.data.wave.WaveMood
import com.ytmusic.fork.playback.LiveAudioAnalyzer
import com.ytmusic.fork.playback.LiveAudioMetrics
import com.ytmusic.fork.ui.theme.YtmColors
import java.util.Locale
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.pow
import kotlin.math.sin

/**
 * Resolves a calm, curated (primary, secondary) color signature for the background visual
 * based on the active Wave genre/mood OR inferred from the currently playing track's
 * title/artist/album (just like Yandex Music's genre-colored Wave!).
 */
fun resolveGenreVisualColors(
    waveConfig: WaveConfig?,
    currentTrack: Track?,
    dominantColor: Color,
    fallbackPrimary: Color,
    fallbackSecondary: Color
): Pair<Color, Color> {
    // 1. Explicit Genre selected in My Wave takes top priority
    if (waveConfig != null && waveConfig.genre != WaveGenre.ANY) {
        return colorsForGenre(waveConfig.genre)
    }

    // 2. Infer genre from currently playing track metadata (title + artist + album)
    if (currentTrack != null) {
        val text = "${currentTrack.title} ${currentTrack.artist} ${currentTrack.album}".lowercase(Locale.getDefault())
        inferredGenreColors(text)?.let { return it }
    }

    // 3. Explicit Mood / Activity selected in My Wave
    if (waveConfig != null && waveConfig.mood != WaveMood.ANY) {
        return colorsForMood(waveConfig.mood)
    }
    if (waveConfig != null && waveConfig.activity != WaveActivity.ANY) {
        return when (waveConfig.activity) {
            WaveActivity.WORKOUT -> Color(0xFFFB923C) to Color(0xFFF43F5E)
            WaveActivity.DRIVING -> Color(0xFFA855F7) to Color(0xFF6366F1)
            WaveActivity.WORK -> Color(0xFF34D399) to Color(0xFF14B8A6)
            WaveActivity.PARTY -> Color(0xFFEC4899) to Color(0xFFA855F7)
            WaveActivity.WALK -> Color(0xFF2DD4BF) to Color(0xFF38BDF8)
            WaveActivity.SLEEP -> Color(0xFF60A5FA) to Color(0xFF3B82F6)
            WaveActivity.ANY -> fallbackPrimary to fallbackSecondary
        }
    }

    // 4. Fallback: softly lift the track's extracted cover art dominant color if available
    if (currentTrack != null && dominantColor != Color.Black && dominantColor != Color(0xFF282024)) {
        val lifted = lerp(dominantColor, Color.White, 0.32f)
        val softer = lerp(dominantColor, fallbackSecondary, 0.35f)
        return lifted to softer
    }

    return fallbackPrimary to fallbackSecondary
}

private fun colorsForGenre(genre: WaveGenre): Pair<Color, Color> = when (genre) {
    WaveGenre.PHONK_ELECTRONIC -> Color(0xFFA855F7) to Color(0xFFE11D48) // Electric Violet + Magenta
    WaveGenre.HIPHOP -> Color(0xFFF97316) to Color(0xFFF59E0B)           // Warm Amber Orange + Gold
    WaveGenre.POP -> Color(0xFFF43F5E) to Color(0xFFFB7185)              // Soft Coral Rose + Peach
    WaveGenre.ROCK -> Color(0xFFDC2626) to Color(0xFF991B1B)             // Deep Crimson + Ruby
    WaveGenre.INDIE -> Color(0xFF2DD4BF) to Color(0xFF0EA5E9)            // Seafoam Teal + Sky
    WaveGenre.LOFI_CHILL -> Color(0xFF818CF8) to Color(0xFF6366F1)       // Soft Lavender + Indigo
    WaveGenre.JAZZ_CLASSICAL -> Color(0xFFEAB308) to Color(0xFFCA8A04)   // Champagne Gold + Warm Bronze
    WaveGenre.ANY -> Color(0xFF94A3B8) to Color(0xFF64748B)
}

private fun colorsForMood(mood: WaveMood): Pair<Color, Color> = when (mood) {
    WaveMood.ENERGETIC -> Color(0xFFFB923C) to Color(0xFFF43F5E)
    WaveMood.UPBEAT -> Color(0xFFFBBF24) to Color(0xFFFB923C)
    WaveMood.HAPPY -> Color(0xFFFACC15) to Color(0xFFFB7185)
    WaveMood.CALM -> Color(0xFF38BDF8) to Color(0xFF3B82F6)
    WaveMood.SAD -> Color(0xFF60A5FA) to Color(0xFF4F46E5)
    WaveMood.DARK -> Color(0xFF9333EA) to Color(0xFFBE123C)
    WaveMood.FOCUS -> Color(0xFF34D399) to Color(0xFF14B8A6)
    WaveMood.ANY -> Color(0xFF94A3B8) to Color(0xFF64748B)
}

private fun inferredGenreColors(text: String): Pair<Color, Color>? = when {
    text.contains("phonk") || text.contains("фонк") || text.contains("slowed") ||
        text.contains("techno") || text.contains("house") || text.contains("synth") ||
        text.contains("edm") || text.contains("dnb") || text.contains("drift") ->
        colorsForGenre(WaveGenre.PHONK_ELECTRONIC)

    text.contains("jazz") || text.contains("джаз") || text.contains("piano") ||
        text.contains("classic") || text.contains("symphon") || text.contains("orchestr") ->
        colorsForGenre(WaveGenre.JAZZ_CLASSICAL)

    text.contains("rock") || text.contains("рок") || text.contains("metal") ||
        text.contains("метал") || text.contains("punk") || text.contains("панк") ||
        text.contains("guitar") ->
        colorsForGenre(WaveGenre.ROCK)

    text.contains("lofi") || text.contains("lo-fi") || text.contains("chill") ||
        text.contains("ambient") || text.contains("чилл") || text.contains("relax") ||
        text.contains("sleep") || text.contains("calm") ->
        colorsForGenre(WaveGenre.LOFI_CHILL)

    text.contains("rap") || text.contains("рэп") || text.contains("hip hop") ||
        text.contains("hip-hop") || text.contains("trap") || text.contains("drill") ->
        colorsForGenre(WaveGenre.HIPHOP)

    text.contains("indie") || text.contains("инди") || text.contains("dream pop") ||
        text.contains("acoustic") || text.contains("folk") ->
        colorsForGenre(WaveGenre.INDIE)

    text.contains("pop") || text.contains("поп") || text.contains("dance") ->
        colorsForGenre(WaveGenre.POP)

    else -> null
}

/**
 * Live 60fps rhythm-reactive playback background powered by real decoded PCM audio
 * from [LiveAudioAnalyzer] (ExoPlayer TeeAudioProcessor — zero microphone permissions).
 */
@Composable
fun PlaybackVisualCanvas(
    visualId: PlaybackVisualId,
    analyzer: LiveAudioAnalyzer,
    isPlaying: Boolean,
    accentOverride: Color? = null,
    secondaryOverride: Color? = null,
    centerYFraction: Float = 0.40f,
    intensity: Float = 1.0f,
    modifier: Modifier = Modifier
) {
    val palette = YtmColors.current
    val disabled = palette.isLightweight || visualId == PlaybackVisualId.OFF
    if (disabled) return

    val primaryColor by animateColorAsState(
        targetValue = accentOverride ?: palette.accent,
        animationSpec = tween(durationMillis = 900),
        label = "visualPrimaryColor"
    )
    val secondaryColor by animateColorAsState(
        targetValue = secondaryOverride ?: palette.accentSecondary,
        animationSpec = tween(durationMillis = 900),
        label = "visualSecondaryColor"
    )

    var animTime by remember { mutableFloatStateOf(0f) }
    var metrics by remember { mutableStateOf(LiveAudioMetrics()) }
    val seismoRing = remember { FloatArray(64) }
    var seismoPtr by remember { mutableStateOf(0) }

    LaunchedEffect(visualId, isPlaying) {
        var lastNanos = 0L
        while (true) {
            withFrameNanos { frameNanos ->
                val dt = if (lastNanos == 0L) 0.016f else ((frameNanos - lastNanos) / 1_000_000_000f).coerceIn(0f, 0.05f)
                lastNanos = frameNanos
                val sampled = analyzer.sampleForFrame(isPlaying)
                metrics = sampled
                // Advance time organically faster during energetic beats and calm down when paused
                val speedFactor = if (isPlaying) (0.75f + sampled.energy * 0.85f) else 0.22f
                animTime += dt * speedFactor
                if (visualId == PlaybackVisualId.LASER_SEISMOGRAPH) {
                    val waveSample = if (isPlaying) {
                        val carrier = (sin(animTime * 22.0) * 0.42 + cos(animTime * 11.5) * 0.58).toFloat()
                        carrier * (0.10f + sampled.bass * 0.75f + sampled.beatPulse * 0.55f)
                    } else {
                        sin(animTime * 4.0).toFloat() * 0.04f
                    }
                    seismoRing[seismoPtr] = waveSample
                    seismoPtr = (seismoPtr + 1) % seismoRing.size
                }
            }
        }
    }

    Canvas(modifier = modifier.fillMaxSize()) {
        when (visualId) {
            PlaybackVisualId.SILK_RIBBONS -> drawSilkRibbons(
                t = animTime,
                m = metrics,
                isPlaying = isPlaying,
                primary = primaryColor,
                centerYFraction = centerYFraction,
                intensity = intensity
            )

            PlaybackVisualId.ORBITAL_PULSE -> drawOrbitalPulse(
                t = animTime,
                m = metrics,
                isPlaying = isPlaying,
                primary = primaryColor,
                secondary = secondaryColor,
                centerYFraction = centerYFraction,
                intensity = intensity
            )

            PlaybackVisualId.FERRO_MESH -> drawFerroSpikesMesh(
                t = animTime,
                m = metrics,
                isPlaying = isPlaying,
                primary = primaryColor,
                secondary = secondaryColor,
                centerYFraction = centerYFraction,
                intensity = intensity
            )

            PlaybackVisualId.LIQUID_GLASS -> drawLiquidGlass(
                t = animTime,
                m = metrics,
                isPlaying = isPlaying,
                primary = primaryColor,
                centerYFraction = centerYFraction,
                intensity = intensity
            )

            PlaybackVisualId.CHLADNI_CYMATICS -> drawChladniCymatics(
                t = animTime,
                m = metrics,
                isPlaying = isPlaying,
                primary = primaryColor,
                secondary = secondaryColor,
                centerYFraction = centerYFraction,
                intensity = intensity
            )

            PlaybackVisualId.HARMONIC_HELIX -> drawHarmonicHelix(
                t = animTime,
                m = metrics,
                isPlaying = isPlaying,
                primary = primaryColor,
                secondary = secondaryColor,
                intensity = intensity
            )

            PlaybackVisualId.LASER_SEISMOGRAPH -> drawLaserSeismograph(
                ring = seismoRing,
                head = seismoPtr,
                m = metrics,
                isPlaying = isPlaying,
                primary = primaryColor,
                centerYFraction = centerYFraction,
                intensity = intensity
            )

            PlaybackVisualId.MONOLITH_CUBE -> drawMonolithCube(
                t = animTime,
                m = metrics,
                isPlaying = isPlaying,
                primary = primaryColor,
                secondary = secondaryColor,
                centerYFraction = centerYFraction,
                intensity = intensity
            )

            PlaybackVisualId.OFF -> Unit
        }
    }
}

/**
 * #01 — Шёлковые нити (Silk Ribbons)
 * 4 silky translucent wave ribbons driven individually by Bass, Low-Mid, High-Mid, and Treble.
 */
private fun DrawScope.drawSilkRibbons(
    t: Float,
    m: LiveAudioMetrics,
    isPlaying: Boolean,
    primary: Color,
    centerYFraction: Float,
    intensity: Float
) {
    val w = size.width
    val h = size.height
    val cx = w * 0.5f
    val cy = h * centerYFraction

    // Subtle soft ambient mist reacting to bass
    val haloRadius = w * (0.55f + m.bass * 0.14f)
    drawCircle(
        brush = Brush.radialGradient(
            colors = listOf(
                primary.copy(alpha = ((if (isPlaying) 0.10f + m.bass * 0.12f else 0.04f) * intensity).coerceIn(0f, 0.28f)),
                Color.Transparent
            ),
            center = Offset(cx, cy),
            radius = haloRadius
        ),
        radius = haloRadius,
        center = Offset(cx, cy)
    )

    val bandDrives = floatArrayOf(
        (m.bass * 0.75f + m.beatPulse * 0.45f).coerceIn(0f, 1.3f),
        (m.bands.getOrElse(2) { m.mid } * 0.8f + m.mid * 0.3f).coerceIn(0f, 1.2f),
        (m.bands.getOrElse(4) { m.mid } * 0.8f + m.treble * 0.3f).coerceIn(0f, 1.2f),
        (m.treble * 0.9f + m.energy * 0.2f).coerceIn(0f, 1.2f)
    )

    val stepPx = 12f
    for (i in 0 until 4) {
        val drive = if (isPlaying) bandDrives[i] else 0.08f
        val baseY = cy + (i - 1.5f) * h * 0.032f
        val ampPx = (if (isPlaying) (14f + drive * 38f) else 6f).dp.toPx() * intensity
        val freq = 1.6f + i * 0.48f
        val phaseShift = t * (1.1f + i * 0.28f) + i * 1.4f

        val path = Path()
        var x = 0f
        var started = false
        while (x <= w + stepPx) {
            val nx = (x / w).coerceIn(0f, 1f)
            val env = sin(nx * PI).toFloat().pow(1.15f)
            val harmonic = sin(nx * 2.0 * PI * freq + phaseShift).toFloat() +
                0.35f * sin(nx * 2.0 * PI * (freq * 1.8f) - phaseShift * 1.3f).toFloat() * drive
            val y = baseY + harmonic * ampPx * env
            if (!started) {
                path.moveTo(x, y)
                started = true
            } else {
                path.lineTo(x, y)
            }
            x += stepPx
        }

        val alpha = when (i) {
            0 -> (0.16f + drive * 0.34f) * intensity
            else -> ((0.14f + drive * 0.20f) - i * 0.025f) * intensity
        }.coerceIn(0.03f, 0.58f)

        val color = if (i == 0) primary.copy(alpha = alpha) else Color.White.copy(alpha = alpha)
        drawPath(
            path = path,
            color = color,
            style = Stroke(
                width = (2.0f - i * 0.28f + drive * 0.7f).dp.toPx(),
                cap = StrokeCap.Round
            )
        )
    }
}

/**
 * #07 — Круговая волна (Orbital Pulse)
 * 3 organic harmonic closed soundwave rings pulsing around the center in real time with 8 FFT bands.
 */
private fun DrawScope.drawOrbitalPulse(
    t: Float,
    m: LiveAudioMetrics,
    isPlaying: Boolean,
    primary: Color,
    secondary: Color,
    centerYFraction: Float,
    intensity: Float
) {
    val w = size.width
    val h = size.height
    val cx = w * 0.5f
    val cy = h * centerYFraction

    // Ambient center glow pulsing softly with bass beat
    val glowR = w * (0.48f + m.beatPulse * 0.14f)
    drawCircle(
        brush = Brush.radialGradient(
            colors = listOf(
                primary.copy(alpha = ((if (isPlaying) 0.12f + m.bass * 0.14f else 0.04f) * intensity).coerceIn(0f, 0.3f)),
                Color.Transparent
            ),
            center = Offset(cx, cy),
            radius = glowR
        ),
        radius = glowR,
        center = Offset(cx, cy)
    )

    val steps = 84
    val bands = m.bands

    for (layer in 0 until 3) {
        val path = Path()
        val baseR = w * (0.23f + layer * 0.062f) + (if (isPlaying) (m.bass * 14f + m.beatPulse * 12f).dp.toPx() * intensity else 0f)
        val spin = t * (0.55f + layer * 0.22f) * (if (layer % 2 == 0) 1f else -1f)

        for (i in 0..steps) {
            val a = (i.toFloat() / steps) * (2.0 * PI).toFloat()
            val bandIdx = (i * 8 / steps) % 8
            val bandVal = if (isPlaying) bands.getOrElse(bandIdx) { m.mid } else 0.05f

            val lobe1 = sin(a * 3f + spin).toFloat() * (if (isPlaying) (6f + m.bass * 16f + bandVal * 12f) else 2.2f)
            val lobe2 = cos(a * 5f - spin * 1.4f + layer).toFloat() * (if (isPlaying) (4f + m.mid * 12f + m.beatPulse * 10f) else 1.4f)
            val lobe3 = sin(a * 8f + spin * 2.1f).toFloat() * (if (isPlaying) (m.treble * 9f) else 0.5f)

            val r = baseR + (lobe1 + lobe2 + lobe3).dp.toPx() * intensity * (1f - layer * 0.12f)
            val px = cx + cos(a.toDouble()).toFloat() * r
            val py = cy + sin(a.toDouble()).toFloat() * r
            if (i == 0) path.moveTo(px, py) else path.lineTo(px, py)
        }
        path.close()

        val fillAlpha = ((if (isPlaying) 0.065f + m.bass * 0.05f else 0.02f) * (1f - layer * 0.28f) * intensity).coerceIn(0f, 0.14f)
        val strokeAlpha = ((if (isPlaying) 0.26f + m.energy * 0.28f else 0.10f) * (1f - layer * 0.22f) * intensity).coerceIn(0.04f, 0.55f)

        val ringColor = when (layer) {
            0 -> primary
            1 -> lerp(primary, Color.White, 0.45f)
            else -> lerp(secondary, Color.White, 0.6f)
        }

        drawPath(path = path, color = ringColor.copy(alpha = fillAlpha))
        drawPath(
            path = path,
            color = ringColor.copy(alpha = strokeAlpha),
            style = Stroke(width = (1.6f - layer * 0.25f).dp.toPx())
        )
    }
}

/**
 * #10 — Ферро-шипы (Ferrofluid Acoustic Mesh)
 * 3D tilted ferrofluid dot & filament surface where sharp magnetic spikes erupt UPWARD
 * at different drifting locations across the field in real time on kicks, bass, vocals & hi-hats!
 */
private fun DrawScope.drawFerroSpikesMesh(
    t: Float,
    m: LiveAudioMetrics,
    isPlaying: Boolean,
    primary: Color,
    secondary: Color,
    centerYFraction: Float,
    intensity: Float
) {
    val w = size.width
    val h = size.height
    val cx = w * 0.5f
    val bands = m.bands

    // Subtle deep ambient magnetic glow near the horizon
    val horizonY = h * (centerYFraction + 0.14f)
    drawCircle(
        brush = Brush.radialGradient(
            colors = listOf(
                primary.copy(alpha = ((if (isPlaying) 0.09f + m.bass * 0.13f else 0.03f) * intensity).coerceIn(0f, 0.24f)),
                Color.Transparent
            ),
            center = Offset(cx, horizonY),
            radius = w * 0.72f
        ),
        radius = w * 0.72f,
        center = Offset(cx, horizonY)
    )

    // 6 magnetic ferrofluid spike zones drifting slowly across the 3D surface (u in -1..1, v in 0..1)
    // Each zone is locked to a distinct live frequency band so spikes pop up in DIFFERENT places on the beat!
    val spikeU = floatArrayOf(
        -0.46f + sin(t * 0.41f).toFloat() * 0.24f,        // Zone 0: Sub-bass kick (left-front)
        0.44f + cos(t * 0.37f + 1.2f).toFloat() * 0.25f,  // Zone 1: Punch bass (right-front)
        sin(t * 0.53f + 2.4f).toFloat() * 0.34f,          // Zone 2: Center beat punch
        -0.58f + cos(t * 0.49f + 0.7f).toFloat() * 0.22f, // Zone 3: Low-mid snare/guitar (mid-left)
        0.52f + sin(t * 0.57f + 3.1f).toFloat() * 0.22f,  // Zone 4: Vocals/synth (mid-right)
        cos(t * 0.63f + 4.5f).toFloat() * 0.55f           // Zone 5: Hi-hats/treble needle (back)
    )
    val spikeV = floatArrayOf(
        0.64f + cos(t * 0.33f).toFloat() * 0.18f,
        0.58f + sin(t * 0.39f + 1.0f).toFloat() * 0.20f,
        0.46f + cos(t * 0.45f + 2.0f).toFloat() * 0.18f,
        0.34f + sin(t * 0.41f + 3.0f).toFloat() * 0.15f,
        0.30f + cos(t * 0.47f + 4.0f).toFloat() * 0.15f,
        0.18f + sin(t * 0.51f + 5.0f).toFloat() * 0.12f
    )
    val spikeEnergy = floatArrayOf(
        if (isPlaying) (bands.getOrElse(0) { m.bass } * 0.85f + m.beatPulse * 0.65f).coerceIn(0f, 1.35f) else 0.06f,
        if (isPlaying) (bands.getOrElse(1) { m.bass } * 0.85f + m.beatPulse * 0.45f).coerceIn(0f, 1.25f) else 0.05f,
        if (isPlaying) (m.beatPulse * 0.95f + m.bass * 0.45f).coerceIn(0f, 1.35f) else 0.05f,
        if (isPlaying) (bands.getOrElse(3) { m.mid } * 0.95f + m.mid * 0.35f).coerceIn(0f, 1.2f) else 0.04f,
        if (isPlaying) (bands.getOrElse(5) { m.mid } * 0.95f + m.treble * 0.3f).coerceIn(0f, 1.2f) else 0.04f,
        if (isPlaying) (bands.getOrElse(7) { m.treble } * 1.05f + m.treble * 0.3f).coerceIn(0f, 1.15f) else 0.04f
    )
    // Tighter sigma = sharper, more pointed ferrofluid spikes!
    val spikeSigmaSq = floatArrayOf(0.042f, 0.040f, 0.036f, 0.032f, 0.032f, 0.026f)

    val cols = 21
    val rows = 13
    val maxSpikePx = 76.dp.toPx() * intensity
    val topY = h * (centerYFraction - 0.04f)
    val spanY = h * 0.48f

    val rowPath = Path()

    for (r in 0 until rows) {
        val v = r.toFloat() / (rows - 1) // 0 = far horizon, 1 = close foreground
        val depthScale = 0.52f + v * 0.78f
        val yBase = topY + (v.pow(1.22f)) * spanY

        rowPath.reset()
        var rowStarted = false

        for (c in 0 until cols) {
            val u = ((c.toFloat() / (cols - 1)) * 2f) - 1f // -1..1
            val x = cx + u * (w * 0.52f) * depthScale

            // Sum pointed ferrofluid spikes from all 6 frequency emitters
            var spikeSum = 0f
            for (s in 0 until 6) {
                val du = u - spikeU[s]
                val dv = (v - spikeV[s]) * 1.15f
                val distSq = du * du + dv * dv
                val rawGaussian = exp((-distSq / spikeSigmaSq[s]).toDouble()).toFloat()
                // Raise to 1.65 power to create crisp pointed magnetic ferrofluid cusps!
                spikeSum += rawGaussian.pow(1.65f) * spikeEnergy[s]
            }

            // Gentle underlying liquid ripple
            val baseRipple = sin(u * 4.5f + t * 1.2f).toFloat() *
                cos(v * 4.0f - t * 0.9f).toFloat() *
                (if (isPlaying) 5f + m.energy * 6f else 2f).dp.toPx()

            val elevation = (spikeSum.coerceAtMost(1.35f) * maxSpikePx * (0.45f + v * 0.65f))
            val y = yBase - elevation + baseRipple

            if (!rowStarted) {
                rowPath.moveTo(x, y)
                rowStarted = true
            } else {
                rowPath.lineTo(x, y)
            }

            val edgeFade = (1f - (u * u) * 0.72f).coerceIn(0f, 1f)
            val normPeak = (spikeSum / 0.85f).coerceIn(0f, 1f)

            // Draw vertical ferrofluid spine filament rising from base plane up to pointed spike tip!
            if (normPeak > 0.16f && edgeFade > 0.05f) {
                val spineAlpha = (normPeak * 0.34f * edgeFade * (0.45f + v * 0.55f) * intensity).coerceIn(0f, 0.45f)
                val spineColor = lerp(secondary, primary, normPeak)
                drawLine(
                    color = spineColor.copy(alpha = spineAlpha),
                    start = Offset(x, yBase + baseRipple),
                    end = Offset(x, y),
                    strokeWidth = (0.8f + normPeak * 1.1f).dp.toPx(),
                    cap = StrokeCap.Round
                )
            }

            // Ferrofluid particle dot: dim silver at rest -> accent -> luminous white tip on spike peak!
            val dotAlpha = ((0.08f + v * 0.18f + normPeak * 0.62f) * edgeFade * intensity).coerceIn(0f, 0.92f)
            if (dotAlpha > 0.02f) {
                val dotColor = when {
                    normPeak > 0.62f -> lerp(primary, Color.White, ((normPeak - 0.62f) / 0.38f).coerceIn(0f, 1f))
                    normPeak > 0.22f -> lerp(Color.White.copy(alpha = 0.7f), primary, ((normPeak - 0.22f) / 0.40f).coerceIn(0f, 1f))
                    else -> Color.White
                }
                val dotRadius = (1.0f + v * 1.1f + normPeak * 2.1f).dp.toPx()
                drawCircle(
                    color = dotColor.copy(alpha = dotAlpha),
                    radius = dotRadius,
                    center = Offset(x, y)
                )
            }
        }

        // Subtle connecting surface contour thread along each row so spikes visibly pull the mesh upward
        val meshAlpha = ((0.04f + v * 0.07f + m.energy * 0.05f) * intensity).coerceIn(0.02f, 0.18f)
        drawPath(
            path = rowPath,
            color = lerp(Color.White, primary, v * 0.45f).copy(alpha = meshAlpha),
            style = Stroke(width = 0.75.dp.toPx())
        )
    }
}

/**
 * #12 — Жидкое стекло (Liquid Glass)
 * Two organic frosted dark-glass metaball forms with luminous edge rims that swell & morph to bass/mids.
 */
private fun DrawScope.drawLiquidGlass(
    t: Float,
    m: LiveAudioMetrics,
    isPlaying: Boolean,
    primary: Color,
    centerYFraction: Float,
    intensity: Float
) {
    val w = size.width
    val h = size.height
    val cx = w * 0.5f
    val cy = h * centerYFraction

    val steps = 72
    for (b in 0 until 2) {
        val path = Path()
        val driftX = sin(t * (0.42f + b * 0.18f) + b * 2.1f).toFloat() * w * (0.11f + m.mid * 0.04f)
        val driftY = cos(t * (0.34f + b * 0.14f) + b * 2.6f).toFloat() * h * (0.045f + m.bass * 0.02f)
        val bx = cx + driftX
        val by = cy + driftY
        val baseRad = w * (0.31f - b * 0.055f) + (if (isPlaying) (m.bass * 18f + m.beatPulse * 14f).dp.toPx() * intensity else 0f)

        for (i in 0..steps) {
            val a = (i.toFloat() / steps) * (2.0 * PI).toFloat()
            val band = if (isPlaying) m.bands.getOrElse((i * 8 / steps) % 8) { m.mid } else 0.08f
            val k1 = sin(a * 2f + t * 0.85f + b * 1.7f).toFloat() * (if (isPlaying) (10f + m.bass * 16f) else 5f)
            val k2 = cos(a * 3f - t * 0.72f + b).toFloat() * (if (isPlaying) (6f + band * 14f) else 3f)
            val r = baseRad + (k1 + k2).dp.toPx() * intensity
            val px = bx + cos(a.toDouble()).toFloat() * r
            val py = by + sin(a.toDouble()).toFloat() * r
            if (i == 0) path.moveTo(px, py) else path.lineTo(px, py)
        }
        path.close()

        val fillColor = if (b == 0) primary else Color.White
        val fillAlpha = ((if (isPlaying) 0.075f + m.energy * 0.06f else 0.03f) * intensity).coerceIn(0.015f, 0.16f)
        val rimAlpha = ((if (isPlaying) 0.18f + m.treble * 0.22f + m.beatPulse * 0.14f else 0.08f) * intensity).coerceIn(0.04f, 0.45f)

        drawPath(path = path, color = fillColor.copy(alpha = fillAlpha))
        drawPath(
            path = path,
            color = lerp(Color.White, primary, if (b == 0) 0.35f else 0.1f).copy(alpha = rimAlpha),
            style = Stroke(width = (1.25f + m.beatPulse * 0.5f).dp.toPx())
        )
    }
}

/**
 * #09 — Киматика Хладни (Chladni Cymatics)
 * Acoustic standing-wave nodal patterns that morph symmetrically as frequencies shift.
 */
private fun DrawScope.drawChladniCymatics(
    t: Float,
    m: LiveAudioMetrics,
    isPlaying: Boolean,
    primary: Color,
    secondary: Color,
    centerYFraction: Float,
    intensity: Float
) {
    val w = size.width
    val h = size.height
    val cx = w * 0.5f
    val cy = h * centerYFraction

    val modeM = 2 + (((sin(t * 0.35).toFloat() + 1f) * 1.5f).toInt()).coerceIn(0, 3)
    val modeN = 3 + (if (isPlaying) (m.mid * 3.2f).toInt() else 0).coerceIn(0, 3)
    val steps = 140

    // Subtle resonance halo
    drawCircle(
        brush = Brush.radialGradient(
            colors = listOf(
                primary.copy(alpha = ((if (isPlaying) 0.10f + m.bass * 0.12f else 0.03f) * intensity).coerceIn(0f, 0.25f)),
                Color.Transparent
            ),
            center = Offset(cx, cy),
            radius = w * 0.54f
        ),
        radius = w * 0.54f,
        center = Offset(cx, cy)
    )

    for (k in 0 until 3) {
        val path = Path()
        val baseR = w * (0.21f + k * 0.082f) + (if (isPlaying) (m.beatPulse * 10f).dp.toPx() * intensity else 0f)
        for (i in 0..steps) {
            val a = (i.toFloat() / steps) * (2.0 * PI).toFloat()
            val cym = cos(modeM * a + t * 0.75).toFloat() * sin(modeN * a - t * 0.55).toFloat()
            val amp = if (isPlaying) (12f + m.bass * 20f + m.beatPulse * 12f) else 4f
            val r = baseR + cym * amp.dp.toPx() * intensity
            val px = cx + cos(a.toDouble()).toFloat() * r
            val py = cy + sin(a.toDouble()).toFloat() * r
            if (i == 0) path.moveTo(px, py) else path.lineTo(px, py)
        }
        path.close()
        val strokeColor = when (k) {
            0 -> primary.copy(alpha = ((if (isPlaying) 0.52f + m.energy * 0.32f else 0.18f) * intensity).coerceIn(0.05f, 0.85f))
            1 -> secondary.copy(alpha = ((if (isPlaying) 0.36f + m.mid * 0.25f else 0.12f) * intensity).coerceIn(0.04f, 0.65f))
            else -> Color.White.copy(alpha = ((if (isPlaying) 0.20f + m.treble * 0.22f else 0.08f) * intensity).coerceIn(0.03f, 0.45f))
        }
        drawPath(
            path = path,
            color = strokeColor,
            style = Stroke(width = (if (k == 0) 1.8f else 1.15f).dp.toPx())
        )
    }
}

/**
 * #12b — 3D Спираль ДНК (Harmonic Helix)
 * Rotating 3D double helix of glowing nodes and rungs expanding to bass and frequency bands.
 */
private fun DrawScope.drawHarmonicHelix(
    t: Float,
    m: LiveAudioMetrics,
    isPlaying: Boolean,
    primary: Color,
    secondary: Color,
    intensity: Float
) {
    val w = size.width
    val h = size.height
    val cx = w * 0.5f
    val rungs = 24

    for (i in 0 until rungs) {
        val f = i.toFloat() / (rungs - 1)
        val y = h * (0.10f + f * 0.78f)
        val ang = f * (PI * 3.4).toFloat() + t * 1.35f
        val band = if (isPlaying) m.bands.getOrElse(i % 8) { m.mid } else 0.08f
        val amp = w * (0.24f + (if (isPlaying) band * 0.11f + m.beatPulse * 0.06f else 0f) * intensity)
        val x1 = cx + sin(ang.toDouble()).toFloat() * amp
        val x2 = cx - sin(ang.toDouble()).toFloat() * amp
        val z = cos(ang.toDouble()).toFloat()

        val rungAlpha = ((0.06f + kotlin.math.abs(z) * 0.16f + band * 0.14f) * intensity).coerceIn(0.02f, 0.38f)
        drawLine(
            color = Color.White.copy(alpha = rungAlpha),
            start = Offset(x1, y),
            end = Offset(x2, y),
            strokeWidth = 0.9.dp.toPx()
        )

        val r1 = (2.4f + (z + 1f) * 1.4f + band * 1.6f).dp.toPx()
        val r2 = (2.4f + (1f - z) * 1.4f + band * 1.6f).dp.toPx()
        drawCircle(
            color = primary.copy(alpha = ((0.35f + (z + 1f) * 0.28f) * intensity).coerceIn(0.08f, 0.92f)),
            radius = r1,
            center = Offset(x1, y)
        )
        drawCircle(
            color = secondary.copy(alpha = ((0.35f + (1f - z) * 0.28f) * intensity).coerceIn(0.08f, 0.92f)),
            radius = r2,
            center = Offset(x2, y)
        )
    }
}

/**
 * #13 — Лазерный сейсмограф (Laser Seismograph)
 * Razor-sharp real-time audio impulse trace sweeping across the horizon with afterglow echo.
 */
private fun DrawScope.drawLaserSeismograph(
    ring: FloatArray,
    head: Int,
    m: LiveAudioMetrics,
    isPlaying: Boolean,
    primary: Color,
    centerYFraction: Float,
    intensity: Float
) {
    val w = size.width
    val h = size.height
    val cy = h * centerYFraction
    val len = ring.size

    // Subtle reference axis
    drawLine(
        color = Color.White.copy(alpha = 0.08f * intensity),
        start = Offset(0f, cy),
        end = Offset(w, cy),
        strokeWidth = 1.dp.toPx()
    )

    for (pass in 0 until 2) {
        val path = Path()
        val gain = (if (pass == 0) 92f else 48f).dp.toPx() * intensity
        for (i in 0 until len) {
            val idx = (head + i) % len
            val nx = i.toFloat() / (len - 1)
            val env = sin(nx * PI).toFloat()
            val x = nx * w
            val y = cy + ring[idx] * gain * env
            if (i == 0) path.moveTo(x, y) else path.lineTo(x, y)
        }
        val alpha = if (pass == 0) {
            ((if (isPlaying) 0.72f + m.beatPulse * 0.25f else 0.25f) * intensity).coerceIn(0.1f, 0.95f)
        } else {
            ((if (isPlaying) 0.28f + m.energy * 0.18f else 0.10f) * intensity).coerceIn(0.05f, 0.5f)
        }
        drawPath(
            path = path,
            color = if (pass == 0) primary.copy(alpha = alpha) else Color.White.copy(alpha = alpha),
            style = Stroke(
                width = (if (pass == 0) 2.2f + m.beatPulse * 0.8f else 1.1f).dp.toPx(),
                cap = StrokeCap.Round
            )
        )
    }
}

/**
 * #14 — 3D Стеклянный монолит (Nested 3D Wireframe Cubes)
 * Two sleek obsidian-light 3D cubes rotating in perspective behind the Play button, expanding on kicks.
 */
private fun DrawScope.drawMonolithCube(
    t: Float,
    m: LiveAudioMetrics,
    isPlaying: Boolean,
    primary: Color,
    secondary: Color,
    centerYFraction: Float,
    intensity: Float
) {
    val w = size.width
    val h = size.height
    val cx = w * 0.5f
    val cy = h * centerYFraction

    val verts = arrayOf(
        floatArrayOf(-1f, -1f, -1f), floatArrayOf(1f, -1f, -1f),
        floatArrayOf(1f, 1f, -1f), floatArrayOf(-1f, 1f, -1f),
        floatArrayOf(-1f, -1f, 1f), floatArrayOf(1f, -1f, 1f),
        floatArrayOf(1f, 1f, 1f), floatArrayOf(-1f, 1f, 1f)
    )
    val edges = arrayOf(
        intArrayOf(0, 1), intArrayOf(1, 2), intArrayOf(2, 3), intArrayOf(3, 0),
        intArrayOf(4, 5), intArrayOf(5, 6), intArrayOf(6, 7), intArrayOf(7, 4),
        intArrayOf(0, 4), intArrayOf(1, 5), intArrayOf(2, 6), intArrayOf(3, 7)
    )

    drawCircle(
        brush = Brush.radialGradient(
            colors = listOf(
                primary.copy(alpha = ((if (isPlaying) 0.12f + m.bass * 0.14f else 0.04f) * intensity).coerceIn(0f, 0.28f)),
                Color.Transparent
            ),
            center = Offset(cx, cy),
            radius = w * 0.50f
        ),
        radius = w * 0.50f,
        center = Offset(cx, cy)
    )

    val proj = Array(8) { Offset.Zero }
    for (cube in 0 until 2) {
        val baseSize = w * (if (cube == 0) 0.25f else 0.145f)
        val scale = baseSize * (1f + (if (isPlaying) m.bass * 0.18f + m.beatPulse * 0.15f else 0f) * intensity)
        val ax = t * (0.58f + cube * 0.34f) * (if (cube == 0) 1f else -1f)
        val ay = t * (0.78f + cube * 0.24f)
        val cosX = cos(ax.toDouble()).toFloat()
        val sinX = sin(ax.toDouble()).toFloat()
        val cosY = cos(ay.toDouble()).toFloat()
        val sinY = sin(ay.toDouble()).toFloat()
        val camDist = w * 1.15f

        for (i in 0 until 8) {
            val vx = verts[i][0]
            val vy = verts[i][1]
            val vz = verts[i][2]
            val x1 = vx * cosY - vz * sinY
            val z1 = vx * sinY + vz * cosY
            val y2 = vy * cosX - z1 * sinX
            val z2 = vy * sinX + z1 * cosX
            val persp = camDist / (camDist - z2 * scale).coerceAtLeast(80f)
            proj[i] = Offset(cx + x1 * scale * persp, cy + y2 * scale * persp)
        }

        val edgeColor = if (cube == 0) {
            primary.copy(alpha = ((if (isPlaying) 0.52f + m.beatPulse * 0.35f else 0.22f) * intensity).coerceIn(0.08f, 0.9f))
        } else {
            lerp(Color.White, secondary, 0.3f).copy(alpha = ((if (isPlaying) 0.34f + m.energy * 0.32f else 0.15f) * intensity).coerceIn(0.06f, 0.72f))
        }
        val strokeW = (if (cube == 0) 1.65f else 1.1f).dp.toPx()
        for (edge in edges) {
            drawLine(
                color = edgeColor,
                start = proj[edge[0]],
                end = proj[edge[1]],
                strokeWidth = strokeW,
                cap = StrokeCap.Round
            )
        }
    }
}
