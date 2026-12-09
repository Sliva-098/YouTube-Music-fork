package com.ytmusic.fork.data.local

import android.content.ContentValues
import android.content.Context
import android.content.res.AssetFileDescriptor
import android.database.Cursor
import android.database.sqlite.SQLiteDatabase
import android.database.sqlite.SQLiteOpenHelper
import android.net.Uri
import com.ytmusic.fork.data.model.ArtistAffinity
import com.ytmusic.fork.data.model.DownloadRecord
import com.ytmusic.fork.data.model.DownloadStatus
import com.ytmusic.fork.data.model.Track
import com.ytmusic.fork.data.model.TrackSignal
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.io.File
import java.util.Locale

class LocalMusicDb(context: Context) : SQLiteOpenHelper(context.applicationContext, DB_NAME, null, DB_VERSION) {

    private val appContext = context.applicationContext

    private val _downloadedRecords = MutableStateFlow<List<DownloadRecord>>(emptyList())
    val downloadedRecords: StateFlow<List<DownloadRecord>> = _downloadedRecords.asStateFlow()

    private val _likedTracks = MutableStateFlow<List<Track>>(emptyList())
    val likedTracks: StateFlow<List<Track>> = _likedTracks.asStateFlow()

    private val _likedIds = MutableStateFlow<Set<String>>(emptySet())
    val likedIds: StateFlow<Set<String>> = _likedIds.asStateFlow()

    private val _dislikedIds = MutableStateFlow<Set<String>>(emptySet())
    val dislikedIds: StateFlow<Set<String>> = _dislikedIds.asStateFlow()

    private val _playHistory = MutableStateFlow<List<Track>>(emptyList())
    val playHistory: StateFlow<List<Track>> = _playHistory.asStateFlow()

    private val _searchHistory = MutableStateFlow<List<String>>(emptyList())
    val searchHistory: StateFlow<List<String>> = _searchHistory.asStateFlow()

    init {
        reloadAll()
    }

    override fun onCreate(db: SQLiteDatabase) {
        db.execSQL(
            """
            CREATE TABLE downloaded_tracks (
                video_id TEXT PRIMARY KEY,
                title TEXT NOT NULL,
                artist TEXT NOT NULL,
                artist_id TEXT,
                album TEXT NOT NULL,
                album_id TEXT,
                thumbnail_url TEXT NOT NULL,
                duration_sec INTEGER NOT NULL DEFAULT 0,
                duration_text TEXT NOT NULL DEFAULT '',
                file_path TEXT NOT NULL,
                display_path TEXT NOT NULL DEFAULT '',
                file_size INTEGER NOT NULL DEFAULT 0,
                downloaded_at INTEGER NOT NULL DEFAULT 0
            )
            """.trimIndent()
        )
        db.execSQL(
            """
            CREATE TABLE liked_tracks (
                video_id TEXT PRIMARY KEY,
                title TEXT NOT NULL,
                artist TEXT NOT NULL,
                artist_id TEXT,
                album TEXT NOT NULL,
                album_id TEXT,
                thumbnail_url TEXT NOT NULL,
                duration_sec INTEGER NOT NULL DEFAULT 0,
                duration_text TEXT NOT NULL DEFAULT '',
                liked_at INTEGER NOT NULL DEFAULT 0
            )
            """.trimIndent()
        )
        db.execSQL(
            """
            CREATE TABLE play_history (
                video_id TEXT PRIMARY KEY,
                title TEXT NOT NULL,
                artist TEXT NOT NULL,
                artist_id TEXT,
                album TEXT NOT NULL,
                album_id TEXT,
                thumbnail_url TEXT NOT NULL,
                duration_sec INTEGER NOT NULL DEFAULT 0,
                duration_text TEXT NOT NULL DEFAULT '',
                played_at INTEGER NOT NULL DEFAULT 0
            )
            """.trimIndent()
        )
        db.execSQL(
            """
            CREATE TABLE search_history (
                query TEXT PRIMARY KEY,
                searched_at INTEGER NOT NULL DEFAULT 0
            )
            """.trimIndent()
        )
        createSignalTables(db)
    }

    override fun onUpgrade(db: SQLiteDatabase, oldVersion: Int, newVersion: Int) {
        if (oldVersion < 2) {
            try {
                db.execSQL("ALTER TABLE downloaded_tracks ADD COLUMN display_path TEXT NOT NULL DEFAULT ''")
            } catch (_: Exception) {
            }
            createSignalTables(db)
        }
    }

    private fun createSignalTables(db: SQLiteDatabase) {
        db.execSQL(
            """
            CREATE TABLE IF NOT EXISTS track_signals (
                video_id TEXT PRIMARY KEY,
                artist TEXT NOT NULL DEFAULT '',
                play_count INTEGER NOT NULL DEFAULT 0,
                complete_count INTEGER NOT NULL DEFAULT 0,
                early_skip_count INTEGER NOT NULL DEFAULT 0,
                disliked INTEGER NOT NULL DEFAULT 0,
                last_played_at INTEGER NOT NULL DEFAULT 0,
                last_skipped_at INTEGER NOT NULL DEFAULT 0,
                cooldown_until INTEGER NOT NULL DEFAULT 0
            )
            """.trimIndent()
        )
        db.execSQL(
            """
            CREATE TABLE IF NOT EXISTS artist_affinity (
                artist_key TEXT PRIMARY KEY,
                score REAL NOT NULL DEFAULT 0.0,
                likes INTEGER NOT NULL DEFAULT 0,
                completes INTEGER NOT NULL DEFAULT 0,
                early_skips INTEGER NOT NULL DEFAULT 0,
                dislikes INTEGER NOT NULL DEFAULT 0,
                updated_at INTEGER NOT NULL DEFAULT 0
            )
            """.trimIndent()
        )
    }

    fun reloadAll() {
        _downloadedRecords.value = loadDownloads()
        val liked = loadTracks("liked_tracks", "liked_at DESC")
        _likedTracks.value = liked
        _likedIds.value = liked.map { it.videoId }.toSet()
        _dislikedIds.value = loadDislikedIds()
        _playHistory.value = loadTracks("play_history", "played_at DESC LIMIT 120")
        _searchHistory.value = loadSearchHistory()
    }

    @Synchronized
    fun upsertDownload(track: Track, filePath: String, displayPath: String, fileSize: Long) {
        val values = trackValues(track).apply {
            put("file_path", filePath)
            put("display_path", displayPath)
            put("file_size", fileSize)
            put("downloaded_at", System.currentTimeMillis())
        }
        writableDatabase.insertWithOnConflict(
            "downloaded_tracks",
            null,
            values,
            SQLiteDatabase.CONFLICT_REPLACE
        )
        _downloadedRecords.value = loadDownloads()
    }

    @Synchronized
    fun deleteDownload(videoId: String): Boolean {
        var rawPath: String? = null
        readableDatabase.query(
            "downloaded_tracks",
            arrayOf("file_path"),
            "video_id = ?",
            arrayOf(videoId),
            null,
            null,
            null
        ).use { cursor ->
            if (cursor.moveToFirst()) {
                rawPath = cursor.getString(0)
            }
        }
        writableDatabase.delete("downloaded_tracks", "video_id = ?", arrayOf(videoId))
        var deletedFromStorage = false
        rawPath?.takeIf { it.isNotBlank() }?.let { path ->
            try {
                deletedFromStorage = if (path.startsWith("content://")) {
                    appContext.contentResolver.delete(Uri.parse(path), null, null) > 0
                } else {
                    File(path).delete()
                }
            } catch (_: Exception) {
            }
        }
        _downloadedRecords.value = loadDownloads()
        return deletedFromStorage
    }

    @Synchronized
    fun getDownloadedTrack(videoId: String): DownloadRecord? {
        readableDatabase.query(
            "downloaded_tracks",
            null,
            "video_id = ?",
            arrayOf(videoId),
            null,
            null,
            null
        ).use { cursor ->
            if (!cursor.moveToFirst()) return null
            val rec = cursorToDownloadRecord(cursor)
            return if (isDownloadAccessible(rec.filePath)) rec else null
        }
    }

    fun isDownloadAccessible(path: String?): Boolean {
        if (path.isNullOrBlank()) return false
        return try {
            if (path.startsWith("content://")) {
                appContext.contentResolver.openAssetFileDescriptor(Uri.parse(path), "r")?.use { afd ->
                    afd.length > 1024L || afd.length == AssetFileDescriptor.UNKNOWN_LENGTH
                } ?: false
            } else {
                val f = File(path)
                f.exists() && f.length() > 1024L
            }
        } catch (_: Exception) {
            false
        }
    }

    @Synchronized
    fun setLiked(track: Track, liked: Boolean) {
        if (liked) {
            val values = trackValues(track).apply {
                put("liked_at", System.currentTimeMillis())
            }
            writableDatabase.insertWithOnConflict(
                "liked_tracks",
                null,
                values,
                SQLiteDatabase.CONFLICT_REPLACE
            )
            // Clear dislike if user explicitly liked the track
            setDislikedInternal(track, false)
            adjustArtistAffinity(track.artist, scoreDelta = 3.0, likeDelta = 1)
        } else {
            writableDatabase.delete("liked_tracks", "video_id = ?", arrayOf(track.videoId))
            adjustArtistAffinity(track.artist, scoreDelta = -1.0, likeDelta = -1)
        }
        val list = loadTracks("liked_tracks", "liked_at DESC")
        _likedTracks.value = list
        _likedIds.value = list.map { it.videoId }.toSet()
    }

    fun isLiked(videoId: String): Boolean = _likedIds.value.contains(videoId)

    @Synchronized
    fun mergeCloudLikedTracks(cloudTracks: List<Track>) {
        if (cloudTracks.isEmpty()) return
        val db = writableDatabase
        val baseTime = System.currentTimeMillis()
        db.beginTransaction()
        try {
            cloudTracks.forEachIndexed { index, track ->
                if (track.videoId.isBlank()) return@forEachIndexed
                val values = trackValues(track).apply {
                    // Preserve cloud playlist ordering
                    put("liked_at", baseTime - index * 1000L)
                }
                db.insertWithOnConflict(
                    "liked_tracks",
                    null,
                    values,
                    SQLiteDatabase.CONFLICT_IGNORE
                )
            }
            db.setTransactionSuccessful()
        } finally {
            db.endTransaction()
        }
        val list = loadTracks("liked_tracks", "liked_at DESC")
        _likedTracks.value = list
        _likedIds.value = list.map { it.videoId }.toSet()
    }

    @Synchronized
    fun setDisliked(track: Track, disliked: Boolean) {
        setDislikedInternal(track, disliked)
        if (disliked) {
            writableDatabase.delete("liked_tracks", "video_id = ?", arrayOf(track.videoId))
            val list = loadTracks("liked_tracks", "liked_at DESC")
            _likedTracks.value = list
            _likedIds.value = list.map { it.videoId }.toSet()
            adjustArtistAffinity(track.artist, scoreDelta = -4.0, dislikeDelta = 1)
        }
    }

    private fun setDislikedInternal(track: Track, disliked: Boolean) {
        val existing = getTrackSignal(track.videoId)
        val now = System.currentTimeMillis()
        val values = ContentValues().apply {
            put("video_id", track.videoId)
            put("artist", track.artist)
            put("play_count", existing?.playCount ?: 0)
            put("complete_count", existing?.completeCount ?: 0)
            put("early_skip_count", existing?.earlySkipCount ?: 0)
            put("disliked", if (disliked) 1 else 0)
            put("last_played_at", existing?.lastPlayedAtMs ?: 0L)
            put("last_skipped_at", if (disliked) now else (existing?.lastSkippedAtMs ?: 0L))
            put("cooldown_until", if (disliked) Long.MAX_VALUE / 2L else (existing?.cooldownUntilMs ?: 0L))
        }
        writableDatabase.insertWithOnConflict(
            "track_signals",
            null,
            values,
            SQLiteDatabase.CONFLICT_REPLACE
        )
        _dislikedIds.value = loadDislikedIds()
    }

    fun isDisliked(videoId: String): Boolean = _dislikedIds.value.contains(videoId)

    @Synchronized
    fun recordPlay(track: Track) {
        val now = System.currentTimeMillis()
        val values = trackValues(track).apply {
            put("played_at", now)
        }
        writableDatabase.insertWithOnConflict(
            "play_history",
            null,
            values,
            SQLiteDatabase.CONFLICT_REPLACE
        )
        _playHistory.value = loadTracks("play_history", "played_at DESC LIMIT 120")

        val existing = getTrackSignal(track.videoId)
        val signalValues = ContentValues().apply {
            put("video_id", track.videoId)
            put("artist", track.artist)
            put("play_count", (existing?.playCount ?: 0) + 1)
            put("complete_count", existing?.completeCount ?: 0)
            put("early_skip_count", existing?.earlySkipCount ?: 0)
            put("disliked", if (existing?.disliked == true) 1 else 0)
            put("last_played_at", now)
            put("last_skipped_at", existing?.lastSkippedAtMs ?: 0L)
            put("cooldown_until", maxOf(existing?.cooldownUntilMs ?: 0L, now + 24L * 3600_000L))
        }
        writableDatabase.insertWithOnConflict(
            "track_signals",
            null,
            signalValues,
            SQLiteDatabase.CONFLICT_REPLACE
        )
    }

    @Synchronized
    fun recordTrackComplete(track: Track) {
        val existing = getTrackSignal(track.videoId)
        val now = System.currentTimeMillis()
        val signalValues = ContentValues().apply {
            put("video_id", track.videoId)
            put("artist", track.artist)
            put("play_count", maxOf(existing?.playCount ?: 0, 1))
            put("complete_count", (existing?.completeCount ?: 0) + 1)
            put("early_skip_count", existing?.earlySkipCount ?: 0)
            put("disliked", if (existing?.disliked == true) 1 else 0)
            put("last_played_at", now)
            put("last_skipped_at", existing?.lastSkippedAtMs ?: 0L)
            put("cooldown_until", maxOf(existing?.cooldownUntilMs ?: 0L, now + 24L * 3600_000L))
        }
        writableDatabase.insertWithOnConflict(
            "track_signals",
            null,
            signalValues,
            SQLiteDatabase.CONFLICT_REPLACE
        )
        adjustArtistAffinity(track.artist, scoreDelta = 1.2, completeDelta = 1)
    }

    @Synchronized
    fun recordEarlySkip(track: Track) {
        val existing = getTrackSignal(track.videoId)
        val now = System.currentTimeMillis()
        val skips = (existing?.earlySkipCount ?: 0) + 1
        // Escalating cooldown: 72h for first skip, 7 days for repeat skips!
        val cooldownHours = if (skips >= 2) 168L else 72L
        val signalValues = ContentValues().apply {
            put("video_id", track.videoId)
            put("artist", track.artist)
            put("play_count", maxOf(existing?.playCount ?: 0, 1))
            put("complete_count", existing?.completeCount ?: 0)
            put("early_skip_count", skips)
            put("disliked", if (existing?.disliked == true) 1 else 0)
            put("last_played_at", existing?.lastPlayedAtMs ?: now)
            put("last_skipped_at", now)
            put("cooldown_until", now + cooldownHours * 3600_000L)
        }
        writableDatabase.insertWithOnConflict(
            "track_signals",
            null,
            signalValues,
            SQLiteDatabase.CONFLICT_REPLACE
        )
        adjustArtistAffinity(track.artist, scoreDelta = -1.5, skipDelta = 1)
    }

    @Synchronized
    fun getTrackSignal(videoId: String): TrackSignal? {
        readableDatabase.query(
            "track_signals",
            null,
            "video_id = ?",
            arrayOf(videoId),
            null,
            null,
            null
        ).use { c ->
            if (!c.moveToFirst()) return null
            return cursorToSignal(c)
        }
    }

    @Synchronized
    fun getAllTrackSignals(): Map<String, TrackSignal> {
        val map = HashMap<String, TrackSignal>()
        readableDatabase.query("track_signals", null, null, null, null, null, null).use { c ->
            while (c.moveToNext()) {
                val sig = cursorToSignal(c)
                map[sig.videoId] = sig
            }
        }
        return map
    }

    @Synchronized
    fun getAllArtistAffinities(): Map<String, ArtistAffinity> {
        val map = HashMap<String, ArtistAffinity>()
        readableDatabase.query("artist_affinity", null, null, null, null, null, null).use { c ->
            while (c.moveToNext()) {
                val aff = ArtistAffinity(
                    artistKey = c.getString(c.getColumnIndexOrThrow("artist_key")),
                    score = c.getDouble(c.getColumnIndexOrThrow("score")),
                    likes = c.getInt(c.getColumnIndexOrThrow("likes")),
                    completes = c.getInt(c.getColumnIndexOrThrow("completes")),
                    earlySkips = c.getInt(c.getColumnIndexOrThrow("early_skips")),
                    dislikes = c.getInt(c.getColumnIndexOrThrow("dislikes")),
                    updatedAtMs = c.getLong(c.getColumnIndexOrThrow("updated_at"))
                )
                map[aff.artistKey] = aff
            }
        }
        return map
    }

    private fun adjustArtistAffinity(
        artistRaw: String,
        scoreDelta: Double,
        likeDelta: Int = 0,
        completeDelta: Int = 0,
        skipDelta: Int = 0,
        dislikeDelta: Int = 0
    ) {
        val key = normalizeArtistKey(artistRaw)
        if (key.isBlank()) return
        var curScore = 0.0
        var likes = 0
        var completes = 0
        var skips = 0
        var dislikes = 0

        readableDatabase.query(
            "artist_affinity",
            null,
            "artist_key = ?",
            arrayOf(key),
            null,
            null,
            null
        ).use { c ->
            if (c.moveToFirst()) {
                curScore = c.getDouble(c.getColumnIndexOrThrow("score"))
                likes = c.getInt(c.getColumnIndexOrThrow("likes"))
                completes = c.getInt(c.getColumnIndexOrThrow("completes"))
                skips = c.getInt(c.getColumnIndexOrThrow("early_skips"))
                dislikes = c.getInt(c.getColumnIndexOrThrow("dislikes"))
            }
        }

        val values = ContentValues().apply {
            put("artist_key", key)
            put("score", (curScore + scoreDelta).coerceIn(-12.0, 20.0))
            put("likes", (likes + likeDelta).coerceAtLeast(0))
            put("completes", (completes + completeDelta).coerceAtLeast(0))
            put("early_skips", (skips + skipDelta).coerceAtLeast(0))
            put("dislikes", (dislikes + dislikeDelta).coerceAtLeast(0))
            put("updated_at", System.currentTimeMillis())
        }
        writableDatabase.insertWithOnConflict(
            "artist_affinity",
            null,
            values,
            SQLiteDatabase.CONFLICT_REPLACE
        )
    }

    @Synchronized
    fun addSearchQuery(query: String) {
        val clean = query.trim()
        if (clean.isBlank()) return
        val values = ContentValues().apply {
            put("query", clean)
            put("searched_at", System.currentTimeMillis())
        }
        writableDatabase.insertWithOnConflict(
            "search_history",
            null,
            values,
            SQLiteDatabase.CONFLICT_REPLACE
        )
        _searchHistory.value = loadSearchHistory()
    }

    @Synchronized
    fun removeSearchQuery(query: String) {
        writableDatabase.delete("search_history", "query = ?", arrayOf(query))
        _searchHistory.value = loadSearchHistory()
    }

    private fun loadDownloads(): List<DownloadRecord> {
        val list = mutableListOf<DownloadRecord>()
        readableDatabase.query(
            "downloaded_tracks",
            null,
            null,
            null,
            null,
            null,
            "downloaded_at DESC"
        ).use { cursor ->
            while (cursor.moveToNext()) {
                val rec = cursorToDownloadRecord(cursor)
                if (isDownloadAccessible(rec.filePath)) {
                    list.add(rec)
                }
            }
        }
        return list
    }

    private fun loadDislikedIds(): Set<String> {
        val set = HashSet<String>()
        readableDatabase.query(
            "track_signals",
            arrayOf("video_id"),
            "disliked = 1",
            null,
            null,
            null,
            null
        ).use { c ->
            while (c.moveToNext()) {
                set.add(c.getString(0))
            }
        }
        return set
    }

    private fun loadTracks(table: String, orderBy: String): List<Track> {
        val list = mutableListOf<Track>()
        readableDatabase.query(table, null, null, null, null, null, orderBy).use { cursor ->
            while (cursor.moveToNext()) {
                list.add(cursorToTrack(cursor))
            }
        }
        return list
    }

    private fun loadSearchHistory(): List<String> {
        val list = mutableListOf<String>()
        readableDatabase.query(
            "search_history",
            arrayOf("query"),
            null,
            null,
            null,
            null,
            "searched_at DESC LIMIT 15"
        ).use { cursor ->
            while (cursor.moveToNext()) {
                list.add(cursor.getString(0))
            }
        }
        return list
    }

    private fun trackValues(track: Track): ContentValues = ContentValues().apply {
        put("video_id", track.videoId)
        put("title", track.title)
        put("artist", track.artist)
        put("artist_id", track.artistId)
        put("album", track.album)
        put("album_id", track.albumId)
        put("thumbnail_url", track.thumbnailUrl)
        put("duration_sec", track.durationSec)
        put("duration_text", track.durationText)
    }

    private fun cursorToTrack(cursor: Cursor): Track = Track(
        videoId = cursor.getString(cursor.getColumnIndexOrThrow("video_id")),
        title = cursor.getString(cursor.getColumnIndexOrThrow("title")),
        artist = cursor.getString(cursor.getColumnIndexOrThrow("artist")),
        artistId = cursor.getString(cursor.getColumnIndexOrThrow("artist_id")),
        album = cursor.getString(cursor.getColumnIndexOrThrow("album")),
        albumId = cursor.getString(cursor.getColumnIndexOrThrow("album_id")),
        thumbnailUrl = cursor.getString(cursor.getColumnIndexOrThrow("thumbnail_url")),
        durationSec = cursor.getLong(cursor.getColumnIndexOrThrow("duration_sec")),
        durationText = cursor.getString(cursor.getColumnIndexOrThrow("duration_text"))
    )

    private fun cursorToDownloadRecord(cursor: Cursor): DownloadRecord {
        val displayIdx = cursor.getColumnIndex("display_path")
        val display = if (displayIdx >= 0) cursor.getString(displayIdx).orEmpty() else ""
        return DownloadRecord(
            track = cursorToTrack(cursor),
            status = DownloadStatus.DOWNLOADED,
            progress = 1f,
            filePath = cursor.getString(cursor.getColumnIndexOrThrow("file_path")),
            displayPath = display,
            fileSizeBytes = cursor.getLong(cursor.getColumnIndexOrThrow("file_size")),
            downloadedAtMs = cursor.getLong(cursor.getColumnIndexOrThrow("downloaded_at"))
        )
    }

    private fun cursorToSignal(c: Cursor): TrackSignal = TrackSignal(
        videoId = c.getString(c.getColumnIndexOrThrow("video_id")),
        artist = c.getString(c.getColumnIndexOrThrow("artist")),
        playCount = c.getInt(c.getColumnIndexOrThrow("play_count")),
        completeCount = c.getInt(c.getColumnIndexOrThrow("complete_count")),
        earlySkipCount = c.getInt(c.getColumnIndexOrThrow("early_skip_count")),
        disliked = c.getInt(c.getColumnIndexOrThrow("disliked")) == 1,
        lastPlayedAtMs = c.getLong(c.getColumnIndexOrThrow("last_played_at")),
        lastSkippedAtMs = c.getLong(c.getColumnIndexOrThrow("last_skipped_at")),
        cooldownUntilMs = c.getLong(c.getColumnIndexOrThrow("cooldown_until"))
    )

    companion object {
        private const val DB_NAME = "ytm_fork_local.db"
        private const val DB_VERSION = 2

        fun normalizeArtistKey(artist: String): String {
            return artist
                .substringBefore(",")
                .substringBefore("&")
                .substringBefore("feat.")
                .substringBefore("ft.")
                .trim()
                .lowercase(Locale.getDefault())
        }
    }
}
