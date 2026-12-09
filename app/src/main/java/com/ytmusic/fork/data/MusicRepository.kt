package com.ytmusic.fork.data

import com.ytmusic.fork.data.api.InnerTubeClient
import com.ytmusic.fork.data.api.InnerTubeParsers
import com.ytmusic.fork.data.api.LyricsRepository
import com.ytmusic.fork.data.api.StreamResolver
import com.ytmusic.fork.data.auth.AuthManager
import com.ytmusic.fork.data.local.LocalMusicDb
import com.ytmusic.fork.data.local.TrackDownloadManager
import com.ytmusic.fork.data.model.AccountInfo
import com.ytmusic.fork.data.model.BrowseDetail
import com.ytmusic.fork.data.model.CardType
import com.ytmusic.fork.data.model.HomeFeed
import com.ytmusic.fork.data.model.LyricsData
import com.ytmusic.fork.data.model.MusicCardItem
import com.ytmusic.fork.data.model.SearchFilter
import com.ytmusic.fork.data.model.SearchResponse
import com.ytmusic.fork.data.model.Track

class MusicRepository(
    val innerTubeClient: InnerTubeClient,
    val streamResolver: StreamResolver,
    val lyricsRepository: LyricsRepository,
    val authManager: AuthManager,
    val localDb: LocalMusicDb,
    val downloadManager: TrackDownloadManager
) {

    suspend fun getHome(params: String? = null, continuation: String? = null): HomeFeed {
        val json = innerTubeClient.browse(
            browseId = if (continuation == null) "FEmusic_home" else null,
            params = params,
            continuation = continuation
        )
        return InnerTubeParsers.parseHomeFeed(json)
    }

    suspend fun getExplore(): HomeFeed {
        val json = innerTubeClient.browse(browseId = "FEmusic_explore")
        return InnerTubeParsers.parseHomeFeed(json)
    }

    suspend fun search(
        query: String,
        filter: SearchFilter = SearchFilter.ALL,
        saveToHistory: Boolean = true
    ): SearchResponse {
        if (saveToHistory) {
            localDb.addSearchQuery(query)
        }
        val json = innerTubeClient.search(query, filter.params)
        return InnerTubeParsers.parseSearchResponse(json)
    }

    suspend fun getSearchSuggestions(input: String): List<String> {
        if (input.isBlank()) return emptyList()
        val json = innerTubeClient.getSearchSuggestions(input)
        return InnerTubeParsers.parseSearchSuggestions(json)
    }

    suspend fun getBrowseDetail(browseId: String, fallbackType: CardType = CardType.PLAYLIST): BrowseDetail {
        val json = innerTubeClient.browse(browseId = browseId)
        return InnerTubeParsers.parseBrowseDetail(browseId, json, fallbackType)
    }

    suspend fun getUpNextRadio(videoId: String, playlistId: String? = null): Pair<List<Track>, String?> {
        val json = innerTubeClient.next(videoId, playlistId)
        return InnerTubeParsers.parseNextQueue(json)
    }

    suspend fun getLyrics(track: Track, lyricsBrowseId: String? = null): LyricsData {
        return lyricsRepository.getLyrics(track, lyricsBrowseId)
    }

    suspend fun getCloudPlaylists(): List<MusicCardItem> {
        if (!authManager.isSignedIn) return emptyList()
        return try {
            val json = innerTubeClient.browse(browseId = "FEmusic_liked_playlists")
            InnerTubeParsers.parseLibraryPlaylists(json)
        } catch (_: Exception) {
            emptyList()
        }
    }

    suspend fun getCloudLikedSongs(): List<Track> {
        if (!authManager.isSignedIn) return emptyList()
        for (browseId in listOf("VLLM", "FEmusic_liked_videos")) {
            try {
                val json = innerTubeClient.browse(browseId = browseId)
                val tracks = InnerTubeParsers.parseBrowseDetail(browseId, json, CardType.PLAYLIST).tracks
                if (tracks.isNotEmpty()) return tracks
            } catch (_: Exception) {
            }
        }
        return emptyList()
    }

    suspend fun syncCloudLibrary(): Int {
        if (!authManager.isSignedIn) return 0
        val cloudLiked = getCloudLikedSongs()
        if (cloudLiked.isNotEmpty()) {
            localDb.mergeCloudLikedTracks(cloudLiked)
        }
        return cloudLiked.size
    }

    suspend fun refreshAccountProfile(): AccountInfo? {
        if (!authManager.isSignedIn) return null
        return try {
            val json = innerTubeClient.fetchAccountMenu()
            val info = InnerTubeParsers.parseAccountInfo(json)
            if (info != null) {
                authManager.updateProfile(info.name, info.email, info.avatarUrl)
            }
            info
        } catch (_: Exception) {
            null
        }
    }

    suspend fun toggleLike(track: Track): Pair<Boolean, Boolean> {
        val newLiked = !localDb.isLiked(track.videoId)
        localDb.setLiked(track, newLiked)
        val syncedToCloud = if (authManager.isSignedIn) {
            innerTubeClient.likeVideo(track.videoId, newLiked)
        } else {
            false
        }
        return newLiked to syncedToCloud
    }

    fun recordPlay(track: Track) {
        localDb.recordPlay(track)
    }
}
