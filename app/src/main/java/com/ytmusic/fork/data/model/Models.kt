package com.ytmusic.fork.data.model

data class Track(
    val videoId: String,
    val title: String,
    val artist: String,
    val artistId: String? = null,
    val album: String = "",
    val albumId: String? = null,
    val thumbnailUrl: String = "",
    val durationSec: Long = 0L,
    val durationText: String = "",
    val isExplicit: Boolean = false
)

enum class CardType {
    TRACK,
    ALBUM,
    PLAYLIST,
    ARTIST
}

data class MusicCardItem(
    val id: String,
    val title: String,
    val subtitle: String = "",
    val thumbnailUrl: String = "",
    val type: CardType,
    val track: Track? = null,
    val browseId: String? = null,
    val playlistId: String? = null
)

data class MoodChip(
    val title: String,
    val params: String
)

data class HomeSection(
    val title: String,
    val subtitle: String = "",
    val isQuickPicks: Boolean = false,
    val items: List<MusicCardItem> = emptyList(),
    val moreBrowseId: String? = null
)

data class HomeFeed(
    val chips: List<MoodChip> = emptyList(),
    val sections: List<HomeSection> = emptyList(),
    val continuation: String? = null
)

enum class SearchFilter(val label: String, val params: String?) {
    ALL("Все", null),
    SONGS("Треки", "EgWKAQIIAWoKEAkQBRAKEAMQBA=="),
    ALBUMS("Альбомы", "EgWKAQIYAWoKEAkQBRAKEAMQBA=="),
    ARTISTS("Исполнители", "EgWKAQIgAWoKEAkQBRAKEAMQBA=="),
    PLAYLISTS("Плейлисты", "EgeKAQQoAEABagoQAxAEEAoQCRAF")
}

data class SearchResponse(
    val sections: List<HomeSection> = emptyList(),
    val tracks: List<Track> = emptyList()
)

data class BrowseDetail(
    val browseId: String,
    val title: String,
    val subtitle: String = "",
    val description: String = "",
    val thumbnailUrl: String = "",
    val type: CardType = CardType.PLAYLIST,
    val playlistId: String? = null,
    val tracks: List<Track> = emptyList(),
    val sections: List<HomeSection> = emptyList()
)

data class LyricLine(
    val timeMs: Long,
    val text: String
)

data class LyricsData(
    val plainLyrics: String = "",
    val syncedLines: List<LyricLine> = emptyList(),
    val source: String = ""
) {
    val isEmpty: Boolean
        get() = plainLyrics.isBlank() && syncedLines.isEmpty()
}

data class AccountInfo(
    val isSignedIn: Boolean = false,
    val name: String = "",
    val email: String = "",
    val avatarUrl: String = ""
)

enum class DownloadStatus {
    NOT_DOWNLOADED,
    QUEUED,
    DOWNLOADING,
    DOWNLOADED,
    FAILED
}

data class DownloadRecord(
    val track: Track,
    val status: DownloadStatus,
    val progress: Float = 0f,
    val filePath: String? = null,
    val displayPath: String = "",
    val fileSizeBytes: Long = 0L,
    val downloadedAtMs: Long = 0L
)

data class TrackSignal(
    val videoId: String,
    val artist: String = "",
    val playCount: Int = 0,
    val completeCount: Int = 0,
    val earlySkipCount: Int = 0,
    val disliked: Boolean = false,
    val lastPlayedAtMs: Long = 0L,
    val lastSkippedAtMs: Long = 0L,
    val cooldownUntilMs: Long = 0L
)

data class ArtistAffinity(
    val artistKey: String,
    val score: Double = 0.0,
    val likes: Int = 0,
    val completes: Int = 0,
    val earlySkips: Int = 0,
    val dislikes: Int = 0,
    val updatedAtMs: Long = 0L
)

data class ResolvedStream(
    val url: String,
    val mimeType: String,
    val userAgent: String,
    val bitrate: Int = 0,
    val expiresAtMs: Long = 0L,
    val isLocalFile: Boolean = false
)

sealed interface NavRoute {
    data object Home : NavRoute
    data object Wave : NavRoute
    data object Explore : NavRoute
    data object Library : NavRoute
    data object Search : NavRoute
    data class Browse(
        val browseId: String,
        val title: String,
        val type: CardType = CardType.PLAYLIST
    ) : NavRoute
}
