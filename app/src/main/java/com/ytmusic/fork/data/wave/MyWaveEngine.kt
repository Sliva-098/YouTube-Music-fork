package com.ytmusic.fork.data.wave

import android.content.Context
import android.util.Log
import com.ytmusic.fork.data.MusicRepository
import com.ytmusic.fork.data.local.LocalMusicDb
import com.ytmusic.fork.data.model.ArtistAffinity
import com.ytmusic.fork.data.model.SearchFilter
import com.ytmusic.fork.data.model.Track
import com.ytmusic.fork.data.model.TrackSignal
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import java.util.Collections
import java.util.Locale
import kotlin.math.ln
import kotlin.random.Random

/**
 * Production "Моя волна" recommendation engine (v2 — True Multi-Filter Intersection):
 *
 * Key upgrades over naive recommendation engines:
 * 1. True Mood × Activity × Genre × Language synthesis:
 *    - When Genre + Mood/Activity are combined (e.g., Calm + Phonk, Calm + Rock, Driving + Rock),
 *      synthesizes cohesive sub-genre intersection queries ("ambient chill phonk", "acoustic soft rock")
 *      AND seeds a 2nd-hop neural YouTube Music radio from the top matching intersection track!
 *    - When explicit filters are active, unrelated personal history does NOT drown out the chosen vibe.
 * 2. Strict Anti-Repetition (24h / 7d / 30d cooldowns + rotated seed ring + query history rotation).
 * 3. Real-time feedback learning (likes, completes, early skips, hard-banned dislikes, artist affinity).
 * 4. Stochastic MMR diversity re-ranking with strict artist spacing.
 */
class MyWaveEngine(
    context: Context,
    private val repository: MusicRepository
) {

    private val prefs = context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    private val _config = MutableStateFlow(loadConfig())
    val config: StateFlow<WaveConfig> = _config.asStateFlow()

    private val recentlyUsedSeeds = LinkedHashSet<String>()
    private val recentlyUsedQueries = LinkedHashSet<String>()
    private val sessionSkippedArtists = Collections.synchronizedSet(HashSet<String>())
    private var consecutiveEarlySkips = 0

    // Pre-warmed ready-to-play Wave cache for instant (< 0.3s) startup!
    @Volatile
    private var prewarmedConfig: WaveConfig? = null
    @Volatile
    private var prewarmedTracks: List<Track> = emptyList()
    @Volatile
    private var prewarmedAtMs: Long = 0L

    fun updateConfig(newConfig: WaveConfig) {
        val changed = _config.value != newConfig
        _config.value = newConfig
        saveConfig(newConfig)
        if (changed) {
            consecutiveEarlySkips = 0
            sessionSkippedArtists.clear()
            recentlyUsedQueries.clear()
            prewarmedTracks = emptyList()
            prewarmedConfig = null
        }
    }

    /**
     * Silently pre-generates a Wave batch and pre-resolves Track #1's stream URL in background
     * so tapping "Моя волна" starts playing almost instantaneously!
     */
    suspend fun prewarmIfNeeded() = withContext(Dispatchers.IO) {
        val cfg = _config.value
        val now = System.currentTimeMillis()
        if (prewarmedConfig == cfg && prewarmedTracks.isNotEmpty() && (now - prewarmedAtMs) < 10 * 60_000L) {
            return@withContext
        }
        try {
            val batch = generateWaveBatch(
                excludeVideoIds = emptySet(),
                targetCount = 16,
                shakeMode = false,
                fastStartOnly = true
            )
            if (batch.isNotEmpty()) {
                prewarmedConfig = cfg
                prewarmedTracks = batch
                prewarmedAtMs = System.currentTimeMillis()
                // Pre-resolve Track #1 stream URL so ExoPlayer starts with 0ms extraction delay!
                runCatching { repository.streamResolver.resolveBlocking(batch.first().videoId) }
                Log.i(TAG, "Pre-warmed Wave (${batch.size} tracks) & first stream for [${cfg.summaryText()}]")
            }
        } catch (e: Exception) {
            Log.w(TAG, "Wave prewarm skipped: ${e.message}")
        }
    }

    fun consumePrewarmedBatch(): List<Track>? {
        val cfg = _config.value
        val now = System.currentTimeMillis()
        val cached = prewarmedTracks
        if (prewarmedConfig == cfg && cached.isNotEmpty() && (now - prewarmedAtMs) < 15 * 60_000L) {
            prewarmedTracks = emptyList()
            prewarmedConfig = null
            return cached
        }
        return null
    }

    fun resetSessionMemory() {
        consecutiveEarlySkips = 0
        sessionSkippedArtists.clear()
    }

    fun notifyEarlySkip(track: Track): Boolean {
        repository.localDb.recordEarlySkip(track)
        val artistKey = LocalMusicDb.normalizeArtistKey(track.artist)
        if (artistKey.isNotBlank()) {
            sessionSkippedArtists.add(artistKey)
        }
        consecutiveEarlySkips += 1
        return consecutiveEarlySkips >= 2
    }

    fun notifyTrackComplete(track: Track) {
        consecutiveEarlySkips = 0
        repository.localDb.recordTrackComplete(track)
    }

    fun notifyDislike(track: Track) {
        repository.localDb.setDisliked(track, true)
        val artistKey = LocalMusicDb.normalizeArtistKey(track.artist)
        if (artistKey.isNotBlank()) {
            sessionSkippedArtists.add(artistKey)
        }
        consecutiveEarlySkips += 1
    }

    /**
     * "Моя волна по треку" (Track-Seeded Wave — Yandex Music + Spotify Song Radio hybrid):
     *
     * Builds an endless, motif-matched recommendation stream anchored to [seedTrack]:
     * 1. Hop-1 Neural Radio: YouTube Music's collaborative-filtering acoustic neighbors of [seedTrack].
     * 2. Hop-2 Motif Expansion: picks top different-artist neighbors from Hop-1 and pulls their radios
     *    in parallel so the wave never loops back to 1 artist or runs dry.
     * 3. Anti-Repetition & Artist Spacing: respects dislikes, early skips, 24h cooldowns, and caps
     *    the seed artist so the queue feels like a true sonic vibe wave.
     */
    suspend fun generateTrackWaveBatch(
        seedTrack: Track,
        excludeVideoIds: Set<String> = emptySet(),
        targetCount: Int = 20,
        shakeMode: Boolean = false,
        fastStartOnly: Boolean = false
    ): List<Track> = withContext(Dispatchers.IO) {
        val startedAt = System.currentTimeMillis()
        val now = System.currentTimeMillis()
        val signals = repository.localDb.getAllTrackSignals()
        val affinities = repository.localDb.getAllArtistAffinities()
        val likedIds = repository.localDb.likedIds.value

        if (shakeMode) {
            consecutiveEarlySkips = 0
        }

        val allExcluded = HashSet<String>(excludeVideoIds.size + 1).apply {
            addAll(excludeVideoIds)
            add(seedTrack.videoId)
        }
        val seedArtistKey = LocalMusicDb.normalizeArtistKey(seedTrack.artist)

        val candidatesById = LinkedHashMap<String, WaveCandidate>()
        val hop1RankById = HashMap<String, Int>()

        // 1. Hop-1: Primary neural radio directly from seedTrack
        val hop1Tracks = withTimeoutOrNull(6_000L) {
            runCatching { repository.getUpNextRadio(seedTrack.videoId).first }.getOrDefault(emptyList())
        }.orEmpty()

        hop1Tracks.forEachIndexed { idx, track ->
            if (track.videoId !in allExcluded && signals[track.videoId]?.disliked != true) {
                hop1RankById.putIfAbsent(track.videoId, idx)
                candidatesById.putIfAbsent(
                    track.videoId,
                    WaveCandidate(
                        track = track,
                        source = CandidateSource.FILTER_RADIO,
                        cluster = "track_hop1:${seedTrack.videoId}"
                    )
                )
            }
        }

        // 2. Hop-2: Motif expansion via 2 distinct-artist neighbors from Hop-1
        val needHop2 = !fastStartOnly || candidatesById.size < targetCount
        if (needHop2 && hop1Tracks.isNotEmpty()) {
            val hop2Seeds = hop1Tracks
                .filter { t ->
                    t.videoId != seedTrack.videoId &&
                        signals[t.videoId]?.disliked != true &&
                        LocalMusicDb.normalizeArtistKey(t.artist) != seedArtistKey
                }
                .let { list -> if (shakeMode) list.shuffled() else list.take(8).shuffled() }
                .distinctBy { LocalMusicDb.normalizeArtistKey(it.artist) }
                .take(2)

            if (hop2Seeds.isNotEmpty()) {
                coroutineScope {
                    val hop2Jobs = hop2Seeds.map { neighbor ->
                        async {
                            withTimeoutOrNull(5_000L) {
                                runCatching { repository.getUpNextRadio(neighbor.videoId).first }
                                    .getOrDefault(emptyList())
                                    .map { t ->
                                        WaveCandidate(
                                            track = t,
                                            source = CandidateSource.DEEP_EXPLORATION,
                                            cluster = "track_hop2:${neighbor.videoId}"
                                        )
                                    }
                            }.orEmpty()
                        }
                    }
                    hop2Jobs.awaitAll().flatten().forEach { cand ->
                        if (cand.track.videoId !in allExcluded && signals[cand.track.videoId]?.disliked != true) {
                            candidatesById.putIfAbsent(cand.track.videoId, cand)
                        }
                    }
                }
            }
        }

        // 3. Fallback search if radio returned very few tracks (e.g. niche/indie upload)
        if (candidatesById.size < 6 && seedTrack.artist.isNotBlank()) {
            val query = "${seedTrack.artist} ${seedTrack.title.take(28)}".trim()
            val searched = withTimeoutOrNull(4_500L) {
                runCatching { repository.search(query, SearchFilter.SONGS, saveToHistory = false).tracks }
                    .getOrDefault(emptyList())
            }.orEmpty()
            searched.forEach { t ->
                if (t.videoId !in allExcluded && signals[t.videoId]?.disliked != true) {
                    candidatesById.putIfAbsent(
                        t.videoId,
                        WaveCandidate(t, CandidateSource.DEEP_EXPLORATION, "track_search")
                    )
                }
            }
        }

        val candidates = candidatesById.values.toList()
        if (candidates.isEmpty()) return@withContext emptyList()

        // Score specifically for track motif similarity + freshness + taste feedback
        val scored = candidates.map { cand ->
            val t = cand.track
            val sig = signals[t.videoId]
            val artistKey = LocalMusicDb.normalizeArtistKey(t.artist)
            val aff = affinities[artistKey]

            var score = when (cand.source) {
                CandidateSource.FILTER_RADIO -> {
                    val rank = hop1RankById[t.videoId] ?: 20
                    // Closest motif neighbors near the top of Hop-1 get strongest anchor weight
                    7.8 - (rank * 0.10).coerceAtMost(2.2)
                }
                else -> 5.6
            }

            // Slight preference for other artists with the same vibe over flooding with seed artist
            if (artistKey.isNotBlank() && artistKey == seedArtistKey) {
                score -= 0.9
            }

            // Anti-repetition cooldowns
            if (sig != null && sig.lastPlayedAtMs > 0L) {
                val hoursSince = (now - sig.lastPlayedAtMs).toDouble() / (3600.0 * 1000.0)
                when {
                    hoursSince < 12.0 -> score -= 5.0
                    hoursSince < 24.0 -> score -= 3.2
                    hoursSince < 72.0 -> score -= 1.2
                }
            }
            if (sig != null) {
                score -= sig.earlySkipCount * 2.5
                score += (sig.completeCount.coerceAtMost(4)) * 0.35
            }
            if (artistKey in sessionSkippedArtists) {
                score -= 4.5
            }
            if (aff != null) {
                score += (aff.score * 0.25).coerceIn(-2.5, 1.5)
            }
            if (t.videoId in likedIds) {
                score += 0.45
            }
            if (t.durationSec in 75L..450L) {
                score += 0.5
            } else if (t.durationSec > 600L || (t.durationSec in 1L..40L)) {
                score -= 2.5
            }

            // Stochastic jitter so shaking or re-running produces a fresh order
            val jitter = if (shakeMode) Random.nextDouble(-1.4, 1.4) else Random.nextDouble(-0.65, 0.65)
            ScoredCandidate(cand, score + jitter)
        }

        // MMR diversity re-ranking with strict artist spacing
        val trackWaveCfg = _config.value.copy(character = WaveCharacter.BALANCED)
        val result = mmrRerank(scored, trackWaveCfg, targetCount)
        val elapsed = System.currentTimeMillis() - startedAt
        Log.i(TAG, "Track Wave for '${seedTrack.title}' -> ${result.size} tracks in ${elapsed}ms (hop1=${hop1Tracks.size}, pool=${candidates.size}, fast=$fastStartOnly)")
        result
    }

    suspend fun generateWaveBatch(
        excludeVideoIds: Set<String> = emptySet(),
        targetCount: Int = 24,
        shakeMode: Boolean = false,
        fastStartOnly: Boolean = false
    ): List<Track> = withContext(Dispatchers.IO) {
        val startedAt = System.currentTimeMillis()
        val cfg = _config.value
        val now = System.currentTimeMillis()
        val signals = repository.localDb.getAllTrackSignals()
        val affinities = repository.localDb.getAllArtistAffinities()
        val likedIds = repository.localDb.likedIds.value

        if (shakeMode) {
            consecutiveEarlySkips = 0
        }

        val candidates = collectCandidates(cfg, signals, affinities, shakeMode, fastStartOnly)

        val validPool = candidates.filter { cand ->
            val vid = cand.track.videoId
            if (vid.isBlank() || vid in excludeVideoIds) return@filter false
            val sig = signals[vid]
            if (sig?.disliked == true) return@filter false
            true
        }.distinctBy { it.track.videoId }

        if (validPool.isEmpty()) {
            Log.w(TAG, "Wave candidate pool empty; falling back to Explore")
            return@withContext fallbackExploreTracks(excludeVideoIds, signals).take(targetCount)
        }

        val effectiveCooldownMs = if (cfg.character == WaveCharacter.FAVORITES) {
            6L * 3600_000L
        } else {
            cfg.freshness.cooldownHours * 3600_000L
        }

        val freshPool = validPool.filter { cand ->
            val sig = signals[cand.track.videoId] ?: return@filter true
            if (sig.cooldownUntilMs > now && sig.earlySkipCount > 0) return@filter false
            if (sig.lastPlayedAtMs > 0L && (now - sig.lastPlayedAtMs) < effectiveCooldownMs) {
                return@filter false
            }
            true
        }

        val workingPool = if (freshPool.size >= minOf(10, targetCount)) {
            freshPool
        } else {
            (freshPool + validPool.filterNot { it in freshPool }).distinctBy { it.track.videoId }
        }

        val scored = workingPool.map { cand ->
            val score = scoreCandidate(cand, cfg, signals, affinities, likedIds, now)
            ScoredCandidate(cand, score)
        }

        val selected = mmrRerank(scored, cfg, targetCount)
        val elapsedMs = System.currentTimeMillis() - startedAt
        Log.i(
            TAG,
            "Generated Wave batch in ${elapsedMs}ms: ${selected.size} tracks (fast=$fastStartOnly, pool=${validPool.size}, fresh=${freshPool.size}, cfg=${cfg.summaryText()})"
        )
        selected
    }

    /**
     * Phase-2 silent enrichment: expands a currently playing Wave using 2nd-hop neural radio
     * seeded from the already-playing track so playback starts immediately without waiting!
     */
    suspend fun expandWaveInBackground(
        seedTrack: Track,
        excludeVideoIds: Set<String>,
        targetCount: Int = 18
    ): List<Track> = withContext(Dispatchers.IO) {
        val cfg = _config.value
        val now = System.currentTimeMillis()
        val signals = repository.localDb.getAllTrackSignals()
        val affinities = repository.localDb.getAllArtistAffinities()
        val likedIds = repository.localDb.likedIds.value

        val radioTracks = withTimeoutOrNull(4_000L) {
            runCatching { repository.getUpNextRadio(seedTrack.videoId).first }.getOrDefault(emptyList())
        }.orEmpty()

        val extraQuery = buildCohesiveQueries(cfg, count = 1).firstOrNull()
        val searchTracks = if (!extraQuery.isNullOrBlank()) {
            withTimeoutOrNull(3_500L) {
                runCatching { repository.search(extraQuery, SearchFilter.SONGS, saveToHistory = false).tracks }
                    .getOrDefault(emptyList())
            }.orEmpty()
        } else {
            emptyList()
        }

        val candidates = (
            radioTracks.map { WaveCandidate(it, CandidateSource.FILTER_RADIO, cluster = "hop2_${seedTrack.videoId}") } +
                searchTracks.map { WaveCandidate(it, CandidateSource.FILTER_INTERSECTION, cluster = extraQuery.orEmpty()) }
            ).filter { cand ->
                cand.track.videoId.isNotBlank() &&
                    cand.track.videoId !in excludeVideoIds &&
                    signals[cand.track.videoId]?.disliked != true
            }.distinctBy { it.track.videoId }

        if (candidates.isEmpty()) return@withContext emptyList()
        val scored = candidates.map { ScoredCandidate(it, scoreCandidate(it, cfg, signals, affinities, likedIds, now)) }
        mmrRerank(scored, cfg, targetCount)
    }

    private suspend fun collectCandidates(
        cfg: WaveConfig,
        signals: Map<String, TrackSignal>,
        affinities: Map<String, ArtistAffinity>,
        shakeMode: Boolean,
        fastStartOnly: Boolean
    ): List<WaveCandidate> = coroutineScope {
        val likedLocal = repository.localDb.likedTracks.value
        val history = repository.localDb.playHistory.value
        val hasVibeFilter = cfg.mood != WaveMood.ANY ||
            cfg.activity != WaveActivity.ANY ||
            cfg.genre != WaveGenre.ANY ||
            cfg.language != WaveLanguage.ANY

        val jobs = mutableListOf<kotlinx.coroutines.Deferred<List<WaveCandidate>>>()

        // 1. Cohesive Intersection Queries:
        //    - When user set explicit Mood/Activity/Genre/Language filters -> primary source (2-3 queries).
        //    - When default personal Wave (!hasVibeFilter) and user has personal taste history ->
        //      keep generic discovery queries light (0-1) so YOUR personal taste radios dominate!
        val hasPersonalHistory = likedLocal.isNotEmpty() || history.size >= 3
        val queryCount = when {
            hasVibeFilter -> if (fastStartOnly) 2 else 3
            !hasPersonalHistory -> 2 // Cold-start new user: rely on curated discovery
            cfg.character == WaveCharacter.FAVORITES -> 0
            cfg.character == WaveCharacter.BALANCED -> 1
            else -> if (fastStartOnly) 1 else 2
        }
        val queries = if (queryCount > 0) buildCohesiveQueries(cfg, count = queryCount) else emptyList()
        if (queries.isNotEmpty()) {
            Log.i(TAG, "Wave queries for [${cfg.summaryText()}]: $queries")
        }

        for (query in queries) {
            jobs += async {
                withTimeoutOrNull(3_500L) {
                    try {
                        val res = repository.search(query, SearchFilter.SONGS, saveToHistory = false)
                        res.tracks.map { WaveCandidate(it, CandidateSource.FILTER_INTERSECTION, cluster = query) }
                    } catch (e: Exception) {
                        Log.w(TAG, "Wave query '$query' failed: ${e.message}")
                        emptyList()
                    }
                }.orEmpty()
            }
        }

        // 2. Personal Taste Radio (runs 2 rotated seeds in parallel when no explicit vibe/genre filter!)
        val personalSeedCount = when {
            hasVibeFilter -> 0
            cfg.character == WaveCharacter.DISCOVERY -> 1
            else -> 2
        }
        val personalSeeds = if (personalSeedCount > 0) {
            pickRotatedSeeds(likedLocal, history, signals, affinities, count = personalSeedCount)
        } else {
            emptyList()
        }

        for (seed in personalSeeds) {
            jobs += async {
                withTimeoutOrNull(3_500L) {
                    try {
                        val (radioTracks, _) = repository.getUpNextRadio(seed.videoId)
                        radioTracks.map { WaveCandidate(it, CandidateSource.PERSONAL_RADIO, cluster = seed.videoId) }
                    } catch (e: Exception) {
                        Log.w(TAG, "Radio seed ${seed.videoId} failed: ${e.message}")
                        emptyList()
                    }
                }.orEmpty()
            }
        }

        // 3. Explore / Trending / New Releases (skipped during fastStartOnly unless cold-start with no seeds)
        val needExplore = !hasVibeFilter && (
            personalSeeds.isEmpty() ||
                (!fastStartOnly && (cfg.character == WaveCharacter.POPULAR || cfg.character == WaveCharacter.NEW_RELEASES))
            )
        if (needExplore) {
            jobs += async {
                withTimeoutOrNull(3_500L) {
                    try {
                        val explore = repository.getExplore()
                        explore.sections
                            .flatMap { sec -> sec.items.mapNotNull { it.track } }
                            .map { WaveCandidate(it, CandidateSource.CHARTS_NEW, cluster = "explore") }
                    } catch (_: Exception) {
                        emptyList()
                    }
                }.orEmpty()
            }
        }

        // 4. Favorites injection (instant local DB read — 0ms!)
        if (!hasVibeFilter && (cfg.character == WaveCharacter.FAVORITES ||
                (cfg.character == WaveCharacter.BALANCED && likedLocal.isNotEmpty()))
        ) {
            val favCandidates = (likedLocal + history.take(25))
                .distinctBy { it.videoId }
                .shuffled()
                .take(if (cfg.character == WaveCharacter.FAVORITES) 18 else 6)
                .map { WaveCandidate(it, CandidateSource.FAVORITES, cluster = "favorites") }
            jobs += async { favCandidates }
        }

        val firstPass = jobs.awaitAll().flatten()

        // Never block fastStartOnly on a second sequential network hop!
        // Phase-2 background expansion handles hop-2 after playback already started.
        if (fastStartOnly) {
            return@coroutineScope firstPass
        }

        val shouldExpandHop2 = (hasVibeFilter || cfg.character == WaveCharacter.DISCOVERY || shakeMode) &&
            firstPass.isNotEmpty()
        if (shouldExpandHop2) {
            val seedCandidates = firstPass
                .filter { it.source == CandidateSource.FILTER_INTERSECTION }
                .ifEmpty { firstPass }
                .filter { signals[it.track.videoId]?.disliked != true }
                .distinctBy { it.track.videoId }
                .shuffled()
                .take(1)

            val hop2Jobs = seedCandidates.map { seed ->
                async {
                    withTimeoutOrNull(3_500L) {
                        runCatching {
                            repository.getUpNextRadio(seed.track.videoId).first
                                .map {
                                    WaveCandidate(
                                        track = it,
                                        source = if (hasVibeFilter) CandidateSource.FILTER_RADIO else CandidateSource.DEEP_EXPLORATION,
                                        cluster = "hop2_${seed.track.videoId}"
                                    )
                                }
                        }.getOrDefault(emptyList())
                    }.orEmpty()
                }
            }
            return@coroutineScope firstPass + hop2Jobs.awaitAll().flatten()
        }

        firstPass
    }

    /**
     * Synthesizes natural, high-recall YouTube Music queries that ALWAYS respect the intersection
     * of Mood × Activity × Genre × Language × Character instead of dropping one dimension.
     */
    private fun buildCohesiveQueries(cfg: WaveConfig, count: Int): List<String> {
        val mood = cfg.mood
        val activity = cfg.activity
        val genre = cfg.genre
        val language = cfg.language
        val character = cfg.character

        val useRu = when (language) {
            WaveLanguage.RUSSIAN -> true
            WaveLanguage.FOREIGN, WaveLanguage.INSTRUMENTAL -> false
            WaveLanguage.ANY -> genre != WaveGenre.PHONK_ELECTRONIC && genre != WaveGenre.LOFI_CHILL && Random.nextBoolean()
        }

        val yearTag = if (character == WaveCharacter.NEW_RELEASES) " 2026" else ""
        val popTag = if (character == WaveCharacter.POPULAR) (if (useRu) " хиты" else " hits") else ""
        val instTag = if (language == WaveLanguage.INSTRUMENTAL) " instrumental" else ""
        val ruTag = if (language == WaveLanguage.RUSSIAN) " русский" else ""

        val synthesized = mutableListOf<String>()

        // Case 1: Curated natural musical intersections for (Mood/Activity + Genre)
        if (genre != WaveGenre.ANY && (mood != WaveMood.ANY || activity != WaveActivity.ANY)) {
            synthesized.addAll(curatedIntersectionQueries(mood, activity, genre, language, useRu))
        }

        // Case 2: Algorithmic combination when Genre is set (guarantees Genre is in EVERY query!)
        if (genre != WaveGenre.ANY) {
            val genreTokens = genreShortTokens(genre, useRu)
            val moodTokens = moodModifierTokens(mood, useRu)
            val actTokens = activityModifierTokens(activity, useRu)

            for (g in genreTokens) {
                when {
                    moodTokens.isNotEmpty() && actTokens.isNotEmpty() -> {
                        synthesized.add("${moodTokens.random()} $g ${actTokens.random()}$instTag$yearTag".trim())
                        synthesized.add("${moodTokens.first()} $g$ruTag$instTag$popTag".trim())
                    }
                    moodTokens.isNotEmpty() -> {
                        for (m in moodTokens.take(2)) {
                            synthesized.add("$m $g$ruTag$instTag$yearTag$popTag".trim())
                        }
                    }
                    actTokens.isNotEmpty() -> {
                        for (a in actTokens.take(2)) {
                            synthesized.add("$g $a$ruTag$instTag$yearTag$popTag".trim())
                        }
                    }
                    else -> {
                        synthesized.add("$g$ruTag$instTag$yearTag$popTag".trim())
                    }
                }
            }
        } else if (mood != WaveMood.ANY && activity != WaveActivity.ANY) {
            // Both Mood and Activity without Genre: combine both modifiers cleanly
            val moodTokens = moodModifierTokens(mood, useRu)
            val actTokens = activityModifierTokens(activity, useRu)
            for (m in moodTokens.take(2)) {
                for (a in actTokens.take(2)) {
                    synthesized.add("$m $a$ruTag$instTag$yearTag".trim())
                }
            }
        } else if (mood != WaveMood.ANY) {
            val raw = if (useRu) mood.ruKeywords else mood.enKeywords
            raw.forEach { synthesized.add("$it$instTag$yearTag$popTag".trim()) }
        } else if (activity != WaveActivity.ANY) {
            val raw = if (useRu) activity.ruKeywords else activity.enKeywords
            raw.forEach { synthesized.add("$it$instTag$yearTag$popTag".trim()) }
        } else {
            // Pure default Wave (no vibe filters): rich rotating discovery bank
            val defaults = when (language) {
                WaveLanguage.RUSSIAN -> listOf(
                    "русская музыка новинки 2026",
                    "русский инди поп хиты",
                    "русский рэп и хип хоп 2026",
                    "современный русский рок пост панк",
                    "русская электронная музыка драйв",
                    "красивые русские треки атмосфера"
                )
                WaveLanguage.FOREIGN -> listOf(
                    "global top music hits 2026",
                    "indie electronic fresh tracks",
                    "phonk drift bass music",
                    "alt pop dark vibes 2026",
                    "modern hip hop fresh beats",
                    "melodic techno house vibes"
                )
                WaveLanguage.INSTRUMENTAL -> listOf(
                    "instrumental lofi chill beats",
                    "synthwave instrumental night drive",
                    "cinematic ambient instrumental",
                    "modern jazz instrumental groove",
                    "electronic instrumental focus"
                )
                WaveLanguage.ANY -> listOf(
                    "новые хиты музыки 2026",
                    "fresh indie electronic 2026",
                    "атмосферные треки в дорогу",
                    "phonk electronic energy",
                    "modern alt pop hits 2026",
                    "русский инди и электроника",
                    "melodic house chill vibes",
                    "хип хоп новинки 2026"
                )
            }
            synthesized.addAll(defaults)
        }

        val cleanPool = synthesized
            .map { it.replace(Regex("\\s{2,}"), " ").trim() }
            .filter { it.isNotBlank() }
            .distinct()

        val freshQueries = cleanPool.filterNot { it in recentlyUsedQueries }
        val source = if (freshQueries.size >= count) freshQueries else {
            recentlyUsedQueries.clear()
            cleanPool
        }

        val chosen = source.shuffled().take(count)
        recentlyUsedQueries.addAll(chosen)
        return chosen
    }

    /**
     * Hand-crafted real musical sub-genres for popular tricky combinations like
     * "Calm + Phonk", "Calm + Rock", "Driving + Phonk", "Dark + Rock", etc.
     */
    private fun curatedIntersectionQueries(
        mood: WaveMood,
        activity: WaveActivity,
        genre: WaveGenre,
        language: WaveLanguage,
        useRu: Boolean
    ): List<String> {
        val list = mutableListOf<String>()
        val isCalm = mood == WaveMood.CALM || mood == WaveMood.SAD || activity == WaveActivity.SLEEP
        val isFocus = mood == WaveMood.FOCUS || activity == WaveActivity.WORK
        val isDriving = activity == WaveActivity.DRIVING
        val isEnergetic = mood == WaveMood.ENERGETIC || mood == WaveMood.UPBEAT || activity == WaveActivity.WORKOUT || activity == WaveActivity.PARTY
        val isDark = mood == WaveMood.DARK

        when (genre) {
            WaveGenre.PHONK_ELECTRONIC -> {
                if (isCalm) {
                    list += listOf("chill phonk atmospheric", "ambient phonk slowed", "cloud phonk relaxing", "спокойный атмосферный фонк")
                }
                if (isDriving) {
                    list += listOf("night drive phonk", "car bass drift phonk", "фонк в машину ночная трасса", "synthwave night drive")
                }
                if (isEnergetic) {
                    list += listOf("aggressive drift phonk workout", "brazilian phonk gym", "энергичный фонк электроника")
                }
                if (isDark) {
                    list += listOf("dark atmospheric phonk", "memphis dark phonk", "darkwave electronic")
                }
                if (isFocus) {
                    list += listOf("deep focus electronic synthwave", "chillwave ambient electronic")
                }
            }
            WaveGenre.ROCK -> {
                if (isCalm) {
                    list += if (useRu || language == WaveLanguage.RUSSIAN) {
                        listOf("спокойный русский рок акустика", "лирический рок баллады", "меланхоличный инди рок")
                    } else {
                        listOf("soft acoustic rock chill", "slow rock ballads", "calm indie rock")
                    }
                }
                if (isDriving) {
                    list += if (useRu || language == WaveLanguage.RUSSIAN) {
                        listOf("русский рок в машину", "драйвовый рок трасса")
                    } else {
                        listOf("road trip rock anthems", "night drive alternative rock")
                    }
                }
                if (isEnergetic) {
                    list += listOf("hard rock workout energy", "alt metal gym tracks", "бодрый альтернативный рок")
                }
                if (isDark) {
                    list += listOf("russian post punk dark", "goth post punk rock", "мрачный пост панк")
                }
            }
            WaveGenre.HIPHOP -> {
                if (isCalm) {
                    list += if (useRu || language == WaveLanguage.RUSSIAN) {
                        listOf("спокойный русский рэп лирика", "чиловый хип хоп")
                    } else {
                        listOf("chill hip hop mellow rap", "cloud rap late night", "jazz rap chill")
                    }
                }
                if (isDriving) {
                    list += listOf("rap bass car music", "ночной рэп в машину", "trap night drive")
                }
                if (isEnergetic) {
                    list += listOf("hype rap workout", "aggressive trap gym", "качовый рэп драйв")
                }
            }
            WaveGenre.POP -> {
                if (isCalm) {
                    list += listOf("soft dream pop chill", "спокойный инди поп", "acoustic pop ballads")
                }
                if (isEnergetic) {
                    list += listOf("upbeat dance pop hits", "энергичный поп 2026", "club pop bangers")
                }
            }
            WaveGenre.INDIE -> {
                if (isCalm) list += listOf("dream pop bedroom indie", "спокойное инди вечер", "acoustic indie folk")
                if (isDriving) list += listOf("indie night drive", "атмосферное инди в дорогу")
                if (isDark) list += listOf("dark indie post punk", "мрачное инди")
            }
            WaveGenre.LOFI_CHILL -> {
                if (isFocus) list += listOf("lofi hip hop study focus", "chillhop deep work beats")
                if (isCalm) list += listOf("sleep lofi ambient chill", "rainy night lofi beats")
                if (isDriving) list += listOf("night drive lofi chill", "midnight chillhop")
            }
            WaveGenre.JAZZ_CLASSICAL -> {
                if (isCalm || isFocus) list += listOf("calm piano jazz chill", "neoclassical focus piano")
                if (isEnergetic) list += listOf("electro swing nu jazz upbeat", "acid jazz groove")
            }
            WaveGenre.ANY -> Unit
        }

        return when (language) {
            WaveLanguage.RUSSIAN -> list.filter { CYRILLIC_REGEX.containsMatchIn(it) }.ifEmpty {
                list.map { "$it русский" }
            }
            WaveLanguage.FOREIGN -> list.filterNot { CYRILLIC_REGEX.containsMatchIn(it) }.ifEmpty { list }
            WaveLanguage.INSTRUMENTAL -> list.map { "$it instrumental" }
            WaveLanguage.ANY -> list
        }
    }

    private fun genreShortTokens(genre: WaveGenre, useRu: Boolean): List<String> = when (genre) {
        WaveGenre.ANY -> emptyList()
        WaveGenre.PHONK_ELECTRONIC -> if (useRu) listOf("фонк", "электроника") else listOf("phonk", "electronic")
        WaveGenre.HIPHOP -> if (useRu) listOf("русский рэп", "хип хоп") else listOf("hip hop", "rap")
        WaveGenre.POP -> if (useRu) listOf("русский поп", "поп") else listOf("pop", "alt pop")
        WaveGenre.ROCK -> if (useRu) listOf("русский рок", "рок") else listOf("rock", "alt rock")
        WaveGenre.INDIE -> if (useRu) listOf("русское инди", "инди") else listOf("indie", "dream pop")
        WaveGenre.LOFI_CHILL -> if (useRu) listOf("лоу фай", "чилл") else listOf("lofi", "chillhop")
        WaveGenre.JAZZ_CLASSICAL -> if (useRu) listOf("джаз", "неоклассика") else listOf("nu jazz", "neoclassical")
    }

    private fun moodModifierTokens(mood: WaveMood, useRu: Boolean): List<String> = when (mood) {
        WaveMood.ANY -> emptyList()
        WaveMood.ENERGETIC -> if (useRu) listOf("энергичный", "драйвовый") else listOf("high energy", "hype")
        WaveMood.UPBEAT -> if (useRu) listOf("бодрый", "позитивный") else listOf("upbeat", "feel good")
        WaveMood.HAPPY -> if (useRu) listOf("весёлый", "танцевальный") else listOf("happy", "sunny")
        WaveMood.CALM -> if (useRu) listOf("спокойный", "чилл") else listOf("chill", "calm")
        WaveMood.SAD -> if (useRu) listOf("грустный", "лирический") else listOf("sad", "melancholic")
        WaveMood.DARK -> if (useRu) listOf("мрачный", "ночной") else listOf("dark", "moody")
        WaveMood.FOCUS -> if (useRu) listOf("для фокуса", "атмосферный") else listOf("focus", "ambient")
    }

    private fun activityModifierTokens(activity: WaveActivity, useRu: Boolean): List<String> = when (activity) {
        WaveActivity.ANY -> emptyList()
        WaveActivity.WORKOUT -> if (useRu) listOf("для тренировки", "спорт") else listOf("workout", "gym")
        WaveActivity.DRIVING -> if (useRu) listOf("в машину", "ночная трасса") else listOf("night drive", "road trip")
        WaveActivity.WORK -> if (useRu) listOf("для работы", "учёба") else listOf("study", "deep work")
        WaveActivity.PARTY -> if (useRu) listOf("вечеринка", "клубный") else listOf("party", "club")
        WaveActivity.WALK -> if (useRu) listOf("для прогулки", "городской") else listOf("walk", "sunset")
        WaveActivity.SLEEP -> if (useRu) listOf("для сна", "тихий") else listOf("sleep", "soft night")
    }

    private fun pickRotatedSeeds(
        liked: List<Track>,
        history: List<Track>,
        signals: Map<String, TrackSignal>,
        affinities: Map<String, ArtistAffinity>,
        count: Int
    ): List<Track> {
        val pool = (liked + history)
            .distinctBy { it.videoId }
            .filter { t ->
                val sig = signals[t.videoId]
                val artistKey = LocalMusicDb.normalizeArtistKey(t.artist)
                sig?.disliked != true &&
                    (sig?.earlySkipCount ?: 0) == 0 &&
                    artistKey !in sessionSkippedArtists &&
                    (affinities[artistKey]?.score ?: 0.0) >= -1.0
            }
        if (pool.isEmpty()) return emptyList()

        val unused = pool.filterNot { it.videoId in recentlyUsedSeeds }
        val source = if (unused.size >= count) unused else {
            recentlyUsedSeeds.clear()
            pool
        }

        val picked = source.shuffled().take(count)
        picked.forEach { recentlyUsedSeeds.add(it.videoId) }
        if (recentlyUsedSeeds.size > 30) {
            val iter = recentlyUsedSeeds.iterator()
            repeat(10) { if (iter.hasNext()) { iter.next(); iter.remove() } }
        }
        return picked
    }

    private fun scoreCandidate(
        cand: WaveCandidate,
        cfg: WaveConfig,
        signals: Map<String, TrackSignal>,
        affinities: Map<String, ArtistAffinity>,
        likedIds: Set<String>,
        now: Long
    ): Double {
        val track = cand.track
        val sig = signals[track.videoId]
        val artistKey = LocalMusicDb.normalizeArtistKey(track.artist)
        val artistAff = affinities[artistKey]?.score ?: 0.0
        val hasVibeFilter = cfg.mood != WaveMood.ANY || cfg.activity != WaveActivity.ANY || cfg.genre != WaveGenre.ANY

        var score = 0.0

        score += when (cand.source) {
            CandidateSource.FILTER_INTERSECTION -> if (hasVibeFilter) 4.4 else 1.7
            CandidateSource.FILTER_RADIO -> if (hasVibeFilter) 3.4 else 2.2
            CandidateSource.PERSONAL_RADIO -> when (cfg.character) {
                WaveCharacter.FAVORITES -> 4.0
                WaveCharacter.BALANCED -> 3.8
                WaveCharacter.DISCOVERY -> 2.4
                else -> 2.6
            }
            CandidateSource.DEEP_EXPLORATION -> if (cfg.character == WaveCharacter.DISCOVERY) 3.6 else 2.0
            CandidateSource.CHARTS_NEW -> when (cfg.character) {
                WaveCharacter.POPULAR, WaveCharacter.NEW_RELEASES -> 3.5
                else -> 1.8
            }
            CandidateSource.FAVORITES -> if (cfg.character == WaveCharacter.FAVORITES) 4.2 else 1.2
        }

        // Scale down personal affinity slightly when user deliberately explores a specific genre/mood
        val affMultiplier = if (hasVibeFilter) cfg.character.affinityWeight * 0.45 else cfg.character.affinityWeight
        score += artistAff * affMultiplier

        if (artistKey in sessionSkippedArtists) {
            score -= 5.0
        }

        val playCount = sig?.playCount ?: 0
        if (playCount == 0) {
            score += cfg.character.noveltyBonus
        } else {
            val hoursSincePlay = if (sig != null && sig.lastPlayedAtMs > 0L) {
                ((now - sig.lastPlayedAtMs) / 3600_000.0).coerceAtLeast(0.1)
            } else {
                999.0
            }
            val recencyPenalty = (3.5 / ln(hoursSincePlay + 2.0)) + (playCount * 0.35)
            score -= if (cfg.character == WaveCharacter.FAVORITES) recencyPenalty * 0.4 else recencyPenalty
        }

        if (sig != null && sig.earlySkipCount > 0) {
            score -= sig.earlySkipCount * 2.5
        }

        if (track.videoId in likedIds && cfg.character == WaveCharacter.FAVORITES && !hasVibeFilter) {
            score += 2.5
        }

        score += languageMatchScore(track, cfg.language)

        if (track.durationSec in 90L..420L) {
            score += 0.7
        } else if (track.durationSec > 600L || (track.durationSec in 1L..45L)) {
            score -= 2.5
        }

        score += Random.nextDouble(-0.85, 0.85)
        return score
    }

    private fun mmrRerank(
        scored: List<ScoredCandidate>,
        cfg: WaveConfig,
        targetCount: Int
    ): List<Track> {
        val remaining = scored.toMutableList()
        val selected = mutableListOf<WaveCandidate>()
        val lambda = cfg.character.mmrLambda

        while (selected.size < targetCount && remaining.isNotEmpty()) {
            var bestIdx = 0
            var bestMmr = Double.NEGATIVE_INFINITY

            val recentWindow = selected.takeLast(6)
            val lastArtist = selected.lastOrNull()?.let { LocalMusicDb.normalizeArtistKey(it.track.artist) }
            val lastCluster = selected.lastOrNull()?.cluster

            for (i in remaining.indices) {
                val item = remaining[i]
                val candArtist = LocalMusicDb.normalizeArtistKey(item.candidate.track.artist)

                var maxSim = 0.0
                if (candArtist.isNotBlank() && candArtist == lastArtist) {
                    maxSim = 1.0
                } else if (candArtist.isNotBlank()) {
                    val artistInWindow = recentWindow.indexOfLast {
                        LocalMusicDb.normalizeArtistKey(it.track.artist) == candArtist
                    }
                    if (artistInWindow >= 0) {
                        maxSim = maxOf(maxSim, 0.75)
                    }
                }
                if (item.candidate.cluster == lastCluster) {
                    maxSim = maxOf(maxSim, 0.35)
                }

                val artistCountInBatch = if (candArtist.isNotBlank()) {
                    selected.count { LocalMusicDb.normalizeArtistKey(it.track.artist) == candArtist }
                } else {
                    0
                }
                val capPenalty = if (artistCountInBatch >= 2) 6.0 else 0.0

                val mmr = (lambda * item.score) - ((1.0 - lambda) * maxSim * 5.0) - capPenalty
                if (mmr > bestMmr) {
                    bestMmr = mmr
                    bestIdx = i
                }
            }

            selected.add(remaining.removeAt(bestIdx).candidate)
        }

        return selected.map { it.track }
    }

    private fun languageMatchScore(track: Track, language: WaveLanguage): Double {
        if (language == WaveLanguage.ANY) return 0.0
        val combined = "${track.title} ${track.artist}"
        val hasCyrillic = CYRILLIC_REGEX.containsMatchIn(combined)
        val lower = combined.lowercase(Locale.getDefault())
        return when (language) {
            WaveLanguage.RUSSIAN -> if (hasCyrillic) 2.8 else -2.2
            WaveLanguage.FOREIGN -> if (!hasCyrillic) 2.2 else -2.8
            WaveLanguage.INSTRUMENTAL -> {
                val isInst = lower.contains("instrumental") ||
                    lower.contains("beat") ||
                    lower.contains("lofi") ||
                    lower.contains("lo-fi") ||
                    lower.contains("ambient") ||
                    lower.contains("piano") ||
                    lower.contains("soundtrack") ||
                    lower.contains("без слов")
                if (isInst) 3.0 else -1.0
            }
            WaveLanguage.ANY -> 0.0
        }
    }

    private suspend fun fallbackExploreTracks(
        excludeVideoIds: Set<String>,
        signals: Map<String, TrackSignal>
    ): List<Track> {
        return try {
            val explore = repository.getExplore()
            explore.sections
                .flatMap { sec -> sec.items.mapNotNull { it.track } }
                .filter { it.videoId !in excludeVideoIds && signals[it.videoId]?.disliked != true }
                .shuffled()
        } catch (_: Exception) {
            emptyList()
        }
    }

    private fun loadConfig(): WaveConfig {
        return WaveConfig(
            mood = enumByNameOrDefault(prefs.getString(KEY_MOOD, null), WaveMood.ANY),
            activity = enumByNameOrDefault(prefs.getString(KEY_ACTIVITY, null), WaveActivity.ANY),
            character = enumByNameOrDefault(prefs.getString(KEY_CHARACTER, null), WaveCharacter.BALANCED),
            language = enumByNameOrDefault(prefs.getString(KEY_LANGUAGE, null), WaveLanguage.ANY),
            genre = enumByNameOrDefault(prefs.getString(KEY_GENRE, null), WaveGenre.ANY),
            freshness = enumByNameOrDefault(prefs.getString(KEY_FRESHNESS, null), WaveFreshness.STRICT)
        )
    }

    private fun saveConfig(cfg: WaveConfig) {
        prefs.edit()
            .putString(KEY_MOOD, cfg.mood.name)
            .putString(KEY_ACTIVITY, cfg.activity.name)
            .putString(KEY_CHARACTER, cfg.character.name)
            .putString(KEY_LANGUAGE, cfg.language.name)
            .putString(KEY_GENRE, cfg.genre.name)
            .putString(KEY_FRESHNESS, cfg.freshness.name)
            .apply()
    }

    private inline fun <reified T : Enum<T>> enumByNameOrDefault(name: String?, default: T): T {
        if (name.isNullOrBlank()) return default
        return runCatching { enumValueOf<T>(name) }.getOrDefault(default)
    }

    private enum class CandidateSource {
        FILTER_INTERSECTION,
        FILTER_RADIO,
        PERSONAL_RADIO,
        DEEP_EXPLORATION,
        CHARTS_NEW,
        FAVORITES
    }

    private data class WaveCandidate(
        val track: Track,
        val source: CandidateSource,
        val cluster: String
    )

    private data class ScoredCandidate(
        val candidate: WaveCandidate,
        val score: Double
    )

    companion object {
        private const val TAG = "MyWaveEngine"
        private const val PREFS_NAME = "ytm_wave_prefs"
        private const val KEY_MOOD = "wave_mood"
        private const val KEY_ACTIVITY = "wave_activity"
        private const val KEY_CHARACTER = "wave_character"
        private const val KEY_LANGUAGE = "wave_language"
        private const val KEY_GENRE = "wave_genre"
        private const val KEY_FRESHNESS = "wave_freshness"
        private val CYRILLIC_REGEX = Regex("[\\u0400-\\u04FF]")
    }
}
