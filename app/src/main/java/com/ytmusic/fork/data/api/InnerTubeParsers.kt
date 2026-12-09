package com.ytmusic.fork.data.api

import com.ytmusic.fork.data.model.AccountInfo
import com.ytmusic.fork.data.model.BrowseDetail
import com.ytmusic.fork.data.model.CardType
import com.ytmusic.fork.data.model.HomeFeed
import com.ytmusic.fork.data.model.HomeSection
import com.ytmusic.fork.data.model.MoodChip
import com.ytmusic.fork.data.model.MusicCardItem
import com.ytmusic.fork.data.model.SearchResponse
import com.ytmusic.fork.data.model.Track
import org.json.JSONArray
import org.json.JSONObject

object InnerTubeParsers {

    fun parseHomeFeed(root: JSONObject): HomeFeed {
        val tabs = root.optJSONObject("contents")
            ?.optJSONObject("singleColumnBrowseResultsRenderer")
            ?.optJSONArray("tabs")

        val tabContent = firstTabSectionList(tabs)
            ?: root.optJSONObject("continuationContents")?.optJSONObject("sectionListContinuation")
            ?: return HomeFeed()

        val chips = parseMoodChips(tabContent.optJSONObject("header"))
        val sections = parseSectionList(tabContent.optJSONArray("contents"))
        val continuation = extractContinuationToken(tabContent.optJSONArray("continuations"))
        return HomeFeed(chips = chips, sections = sections, continuation = continuation)
    }

    fun parseSearchResponse(root: JSONObject): SearchResponse {
        val tabs = root.optJSONObject("contents")
            ?.optJSONObject("tabbedSearchResultsRenderer")
            ?.optJSONArray("tabs")
        val sectionList = firstTabSectionList(tabs) ?: return SearchResponse()
        val sections = parseSectionList(sectionList.optJSONArray("contents"))
        val tracks = sections.flatMap { sec -> sec.items.mapNotNull { it.track } }.distinctBy { it.videoId }
        return SearchResponse(sections = sections, tracks = tracks)
    }

    fun parseSearchSuggestions(root: JSONObject): List<String> {
        val results = mutableListOf<String>()
        val contents = root.optJSONArray("contents") ?: return emptyList()
        for (i in 0 until contents.length()) {
            val section = contents.optJSONObject(i)
                ?.optJSONObject("searchSuggestionsSectionRenderer")
                ?.optJSONArray("contents") ?: continue
            for (j in 0 until section.length()) {
                val renderer = section.optJSONObject(j)
                    ?.optJSONObject("searchSuggestionRenderer") ?: continue
                val text = extractRunsText(renderer.optJSONObject("suggestion"))
                    .ifBlank {
                        renderer.optJSONObject("navigationEndpoint")
                            ?.optJSONObject("searchEndpoint")
                            ?.optString("query")
                            .orEmpty()
                    }
                if (text.isNotBlank()) results.add(text)
            }
        }
        return results.distinct().take(10)
    }

    fun parseBrowseDetail(browseId: String, root: JSONObject, fallbackType: CardType): BrowseDetail {
        val headerObj = root.optJSONObject("header")
        val twoCol = root.optJSONObject("contents")?.optJSONObject("twoColumnBrowseResultsRenderer")

        // Header can live in root.header OR in twoColumnBrowseResultsRenderer.tabs[0]
        val tabHeader = twoCol?.optJSONArray("tabs")
            ?.optJSONObject(0)
            ?.optJSONObject("tabRenderer")
            ?.optJSONObject("content")
            ?.optJSONObject("sectionListRenderer")
            ?.optJSONArray("contents")
            ?.optJSONObject(0)

        val responsiveHeader = tabHeader?.optJSONObject("musicResponsiveHeaderRenderer")
            ?: headerObj?.optJSONObject("musicResponsiveHeaderRenderer")
        val detailHeader = headerObj?.optJSONObject("musicDetailHeaderRenderer")
        val immersiveHeader = headerObj?.optJSONObject("musicImmersiveHeaderRenderer")
        val visualHeader = headerObj?.optJSONObject("musicVisualHeaderRenderer")

        var title = ""
        var subtitle = ""
        var description = ""
        var thumbnail = ""
        var resolvedType = fallbackType

        when {
            responsiveHeader != null -> {
                title = extractRunsText(responsiveHeader.optJSONObject("title"))
                subtitle = listOf(
                    extractRunsText(responsiveHeader.optJSONObject("straplineTextOne")),
                    extractRunsText(responsiveHeader.optJSONObject("subtitle")),
                    extractRunsText(responsiveHeader.optJSONObject("secondSubtitle"))
                ).filter { it.isNotBlank() }.joinToString(" • ")
                description = extractRunsText(
                    responsiveHeader.optJSONObject("description")
                        ?.optJSONObject("musicDescriptionShelfRenderer")
                        ?.optJSONObject("description")
                )
                thumbnail = extractThumbnail(responsiveHeader.optJSONObject("thumbnail"))
            }
            detailHeader != null -> {
                title = extractRunsText(detailHeader.optJSONObject("title"))
                subtitle = listOf(
                    extractRunsText(detailHeader.optJSONObject("subtitle")),
                    extractRunsText(detailHeader.optJSONObject("secondSubtitle"))
                ).filter { it.isNotBlank() }.joinToString(" • ")
                description = extractRunsText(detailHeader.optJSONObject("description"))
                thumbnail = extractThumbnail(detailHeader.optJSONObject("thumbnail"))
            }
            immersiveHeader != null -> {
                resolvedType = CardType.ARTIST
                title = extractRunsText(immersiveHeader.optJSONObject("title"))
                subtitle = extractRunsText(immersiveHeader.optJSONObject("monthlyListenerCount"))
                description = extractRunsText(immersiveHeader.optJSONObject("description"))
                thumbnail = extractThumbnail(immersiveHeader.optJSONObject("thumbnail"))
            }
            visualHeader != null -> {
                resolvedType = CardType.ARTIST
                title = extractRunsText(visualHeader.optJSONObject("title"))
                thumbnail = extractThumbnail(visualHeader.optJSONObject("thumbnail"))
            }
        }

        val secondarySections = twoCol?.optJSONObject("secondaryContents")
            ?.optJSONObject("sectionListRenderer")
            ?.optJSONArray("contents")

        val singleColSections = firstTabSectionList(
            root.optJSONObject("contents")
                ?.optJSONObject("singleColumnBrowseResultsRenderer")
                ?.optJSONArray("tabs")
        )?.optJSONArray("contents")

        val primarySections = twoCol?.optJSONArray("tabs")
            ?.optJSONObject(0)
            ?.optJSONObject("tabRenderer")
            ?.optJSONObject("content")
            ?.optJSONObject("sectionListRenderer")
            ?.optJSONArray("contents")

        val allSections = mutableListOf<HomeSection>()
        val tracks = mutableListOf<Track>()

        fun collectFromContents(arr: JSONArray?) {
            if (arr == null) return
            val parsed = parseSectionList(arr, fallbackArtwork = thumbnail, fallbackAlbum = title, fallbackArtist = subtitle.substringBefore(" •"))
            for (sec in parsed) {
                val secTracks = sec.items.mapNotNull { it.track }
                if (secTracks.isNotEmpty() && resolvedType != CardType.ARTIST) {
                    tracks.addAll(secTracks)
                } else if (secTracks.isNotEmpty() && tracks.isEmpty()) {
                    tracks.addAll(secTracks)
                    allSections.add(sec)
                } else if (sec.items.isNotEmpty()) {
                    allSections.add(sec)
                }
            }
        }

        collectFromContents(secondarySections)
        collectFromContents(singleColSections)
        if (tracks.isEmpty() && allSections.isEmpty()) {
            collectFromContents(primarySections)
        }

        val playlistId = browseId.removePrefix("VL").takeIf { browseId.startsWith("VL") }
            ?: responsiveHeader?.optJSONArray("buttons")
                ?.let { findPlaylistIdInButtons(it) }

        return BrowseDetail(
            browseId = browseId,
            title = title.ifBlank { "Плейлист" },
            subtitle = subtitle,
            description = description,
            thumbnailUrl = upgradeThumbnailUrl(thumbnail, 600),
            type = resolvedType,
            playlistId = playlistId,
            tracks = tracks.distinctBy { it.videoId },
            sections = allSections
        )
    }

    fun parseNextQueue(root: JSONObject): Pair<List<Track>, String?> {
        val watchNext = root.optJSONObject("contents")
            ?.optJSONObject("singleColumnMusicWatchNextResultsRenderer")
            ?.optJSONObject("tabbedRenderer")
            ?.optJSONObject("watchNextTabbedResultsRenderer")
            ?.optJSONArray("tabs") ?: return emptyList<Track>() to null

        val queueTracks = mutableListOf<Track>()
        var lyricsBrowseId: String? = null

        for (i in 0 until watchNext.length()) {
            val tab = watchNext.optJSONObject(i)?.optJSONObject("tabRenderer") ?: continue

            // Check lyrics tab browseEndpoint
            val endpointBrowseId = tab.optJSONObject("endpoint")
                ?.optJSONObject("browseEndpoint")
                ?.optString("browseId")
            if (!endpointBrowseId.isNullOrBlank() && endpointBrowseId.startsWith("MPLYt")) {
                lyricsBrowseId = endpointBrowseId
            }

            val panelContents = tab.optJSONObject("content")
                ?.optJSONObject("musicQueueRenderer")
                ?.optJSONObject("content")
                ?.optJSONObject("playlistPanelRenderer")
                ?.optJSONArray("contents") ?: continue

            for (j in 0 until panelContents.length()) {
                val item = panelContents.optJSONObject(j)
                val videoRenderer = item?.optJSONObject("playlistPanelVideoRenderer")
                    ?: item?.optJSONObject("playlistPanelVideoWrapperRenderer")
                        ?.optJSONObject("primaryRenderer")
                        ?.optJSONObject("playlistPanelVideoRenderer")
                    ?: continue

                val videoId = videoRenderer.optString("videoId")
                if (videoId.isBlank()) continue

                val title = extractRunsText(videoRenderer.optJSONObject("title"))
                val byline = videoRenderer.optJSONObject("longBylineText")
                    ?: videoRenderer.optJSONObject("shortBylineText")
                val (artist, artistId, album, albumId) = extractArtistAndAlbumFromRuns(byline)
                val durationText = extractRunsText(videoRenderer.optJSONObject("lengthText"))
                val thumb = extractThumbnailDirect(videoRenderer.optJSONObject("thumbnail"))

                queueTracks.add(
                    Track(
                        videoId = videoId,
                        title = title.ifBlank { "Без названия" },
                        artist = artist.ifBlank { extractRunsText(byline).substringBefore(" •") },
                        artistId = artistId,
                        album = album,
                        albumId = albumId,
                        thumbnailUrl = upgradeThumbnailUrl(thumb, 544),
                        durationSec = parseDurationToSeconds(durationText),
                        durationText = durationText
                    )
                )
            }
        }

        return queueTracks.distinctBy { it.videoId } to lyricsBrowseId
    }

    fun parseLyricsFromBrowse(root: JSONObject): String {
        val section = root.optJSONObject("contents")
            ?.optJSONObject("sectionListRenderer")
            ?.optJSONArray("contents") ?: return ""
        for (i in 0 until section.length()) {
            val desc = section.optJSONObject(i)
                ?.optJSONObject("musicDescriptionShelfRenderer")
                ?.optJSONObject("description")
            val text = extractRunsText(desc)
            if (text.isNotBlank()) return text
        }
        return ""
    }

    fun parseAccountInfo(root: JSONObject): AccountInfo? {
        val actions = root.optJSONArray("actions") ?: return null
        for (i in 0 until actions.length()) {
            val header = actions.optJSONObject(i)
                ?.optJSONObject("openPopupAction")
                ?.optJSONObject("popup")
                ?.optJSONObject("multiPageMenuRenderer")
                ?.optJSONObject("header")
                ?.optJSONObject("activeAccountHeaderRenderer") ?: continue
            val name = extractRunsText(header.optJSONObject("accountName"))
            val email = extractRunsText(header.optJSONObject("email"))
                .ifBlank { extractRunsText(header.optJSONObject("channelHandle")) }
            val avatar = extractThumbnailDirect(header.optJSONObject("accountPhoto"))
            if (name.isNotBlank() || email.isNotBlank()) {
                return AccountInfo(
                    isSignedIn = true,
                    name = name.ifBlank { "Google Аккаунт" },
                    email = email,
                    avatarUrl = upgradeThumbnailUrl(avatar, 256)
                )
            }
        }
        return null
    }

    fun parseLibraryPlaylists(root: JSONObject): List<MusicCardItem> {
        val tabs = root.optJSONObject("contents")
            ?.optJSONObject("singleColumnBrowseResultsRenderer")
            ?.optJSONArray("tabs")
        val sectionList = firstTabSectionList(tabs) ?: return emptyList()
        val sections = parseSectionList(sectionList.optJSONArray("contents"))
        return sections.flatMap { it.items }
    }

    private fun firstTabSectionList(tabs: JSONArray?): JSONObject? {
        if (tabs == null) return null
        for (i in 0 until tabs.length()) {
            val tab = tabs.optJSONObject(i)?.optJSONObject("tabRenderer") ?: continue
            val sectionList = tab.optJSONObject("content")?.optJSONObject("sectionListRenderer")
            if (sectionList != null) return sectionList
        }
        return null
    }

    private fun parseMoodChips(header: JSONObject?): List<MoodChip> {
        val chipsArray = header?.optJSONObject("chipCloudRenderer")?.optJSONArray("chips")
            ?: return emptyList()
        val result = mutableListOf<MoodChip>()
        for (i in 0 until chipsArray.length()) {
            val chip = chipsArray.optJSONObject(i)?.optJSONObject("chipCloudChipRenderer") ?: continue
            val title = extractRunsText(chip.optJSONObject("text"))
            val params = chip.optJSONObject("navigationEndpoint")
                ?.optJSONObject("browseEndpoint")
                ?.optString("params")
                .orEmpty()
            if (title.isNotBlank() && params.isNotBlank()) {
                result.add(MoodChip(title = title, params = params))
            }
        }
        return result
    }

    private fun parseSectionList(
        contents: JSONArray?,
        fallbackArtwork: String = "",
        fallbackAlbum: String = "",
        fallbackArtist: String = ""
    ): List<HomeSection> {
        if (contents == null) return emptyList()
        val sections = mutableListOf<HomeSection>()

        for (i in 0 until contents.length()) {
            val obj = contents.optJSONObject(i) ?: continue

            obj.optJSONObject("musicCarouselShelfRenderer")?.let { shelf ->
                val header = shelf.optJSONObject("header")
                    ?.optJSONObject("musicCarouselShelfBasicHeaderRenderer")
                val title = extractRunsText(header?.optJSONObject("title"))
                val subtitle = extractRunsText(header?.optJSONObject("strapline"))
                val moreBrowseId = header?.optJSONObject("moreContentButton")
                    ?.optJSONObject("buttonRenderer")
                    ?.optJSONObject("navigationEndpoint")
                    ?.optJSONObject("browseEndpoint")
                    ?.optString("browseId")
                    ?.takeIf { it.isNotBlank() }

                val items = parseShelfItems(
                    shelf.optJSONArray("contents"),
                    fallbackArtwork,
                    fallbackAlbum,
                    fallbackArtist
                )
                if (items.isNotEmpty()) {
                    val isQuickPicks = items.all { it.type == CardType.TRACK } &&
                        (shelf.optInt("numItemsPerColumn", 1) >= 2 ||
                            title.contains("подбор", ignoreCase = true) ||
                            title.contains("quick", ignoreCase = true) ||
                            title.contains("быстр", ignoreCase = true))
                    sections.add(
                        HomeSection(
                            title = title.ifBlank { "Рекомендации" },
                            subtitle = subtitle,
                            isQuickPicks = isQuickPicks,
                            items = items,
                            moreBrowseId = moreBrowseId
                        )
                    )
                }
            }

            obj.optJSONObject("musicShelfRenderer")?.let { shelf ->
                val title = extractRunsText(shelf.optJSONObject("title"))
                val moreBrowseId = shelf.optJSONObject("bottomEndpoint")
                    ?.optJSONObject("browseEndpoint")
                    ?.optString("browseId")
                    ?.takeIf { it.isNotBlank() }
                val items = parseShelfItems(
                    shelf.optJSONArray("contents"),
                    fallbackArtwork,
                    fallbackAlbum,
                    fallbackArtist
                )
                if (items.isNotEmpty()) {
                    sections.add(
                        HomeSection(
                            title = title.ifBlank { "Треки" },
                            items = items,
                            moreBrowseId = moreBrowseId
                        )
                    )
                }
            }

            obj.optJSONObject("musicPlaylistShelfRenderer")?.let { shelf ->
                val items = parseShelfItems(
                    shelf.optJSONArray("contents"),
                    fallbackArtwork,
                    fallbackAlbum,
                    fallbackArtist
                )
                if (items.isNotEmpty()) {
                    sections.add(
                        HomeSection(
                            title = "Треки",
                            items = items
                        )
                    )
                }
            }

            obj.optJSONObject("gridRenderer")?.let { grid ->
                val title = extractRunsText(
                    grid.optJSONObject("header")
                        ?.optJSONObject("gridHeaderRenderer")
                        ?.optJSONObject("title")
                )
                val items = parseShelfItems(
                    grid.optJSONArray("items"),
                    fallbackArtwork,
                    fallbackAlbum,
                    fallbackArtist
                )
                if (items.isNotEmpty()) {
                    sections.add(HomeSection(title = title.ifBlank { "Библиотека" }, items = items))
                }
            }

            obj.optJSONObject("musicCardShelfRenderer")?.let { cardShelf ->
                val title = extractRunsText(cardShelf.optJSONObject("title"))
                val subtitle = extractRunsText(cardShelf.optJSONObject("subtitle"))
                val thumb = extractThumbnail(cardShelf.optJSONObject("thumbnail"))
                val nav = cardShelf.optJSONObject("title")
                    ?.optJSONArray("runs")
                    ?.optJSONObject(0)
                    ?.optJSONObject("navigationEndpoint")
                val topItem = buildCardFromEndpoint(title, subtitle, thumb, nav)
                val subItems = parseShelfItems(cardShelf.optJSONArray("contents"))
                val combined = listOfNotNull(topItem) + subItems
                if (combined.isNotEmpty()) {
                    sections.add(HomeSection(title = "Лучший результат", items = combined))
                }
            }
        }

        return sections
    }

    private fun parseShelfItems(
        array: JSONArray?,
        fallbackArtwork: String = "",
        fallbackAlbum: String = "",
        fallbackArtist: String = ""
    ): List<MusicCardItem> {
        if (array == null) return emptyList()
        val result = mutableListOf<MusicCardItem>()
        for (i in 0 until array.length()) {
            val itemObj = array.optJSONObject(i) ?: continue
            itemObj.optJSONObject("musicResponsiveListItemRenderer")?.let {
                parseResponsiveListItem(it, fallbackArtwork, fallbackAlbum, fallbackArtist)?.let(result::add)
            }
            itemObj.optJSONObject("musicTwoRowItemRenderer")?.let {
                parseTwoRowItem(it)?.let(result::add)
            }
        }
        return result
    }

    private fun parseResponsiveListItem(
        renderer: JSONObject,
        fallbackArtwork: String,
        fallbackAlbum: String,
        fallbackArtist: String
    ): MusicCardItem? {
        val flexColumns = renderer.optJSONArray("flexColumns") ?: return null
        val firstCol = flexColumns.optJSONObject(0)
            ?.optJSONObject("musicResponsiveListItemFlexColumnRenderer")
            ?.optJSONObject("text")
        val secondCol = flexColumns.optJSONObject(1)
            ?.optJSONObject("musicResponsiveListItemFlexColumnRenderer")
            ?.optJSONObject("text")
        val thirdCol = flexColumns.optJSONObject(2)
            ?.optJSONObject("musicResponsiveListItemFlexColumnRenderer")
            ?.optJSONObject("text")

        val title = extractRunsText(firstCol)
        if (title.isBlank()) return null

        val fixedColText = renderer.optJSONArray("fixedColumns")
            ?.optJSONObject(0)
            ?.optJSONObject("musicResponsiveListItemFixedColumnRenderer")
            ?.optJSONObject("text")
            ?.let { extractRunsText(it) }
            .orEmpty()

        val videoId = renderer.optJSONObject("playlistItemData")?.optString("videoId").orEmpty()
            .ifBlank {
                firstCol?.optJSONArray("runs")
                    ?.optJSONObject(0)
                    ?.optJSONObject("navigationEndpoint")
                    ?.optJSONObject("watchEndpoint")
                    ?.optString("videoId")
                    .orEmpty()
            }
            .ifBlank {
                renderer.optJSONObject("overlay")
                    ?.optJSONObject("musicItemThumbnailOverlayRenderer")
                    ?.optJSONObject("content")
                    ?.optJSONObject("musicPlayButtonRenderer")
                    ?.optJSONObject("playNavigationEndpoint")
                    ?.optJSONObject("watchEndpoint")
                    ?.optString("videoId")
                    .orEmpty()
            }

        val thumb = extractThumbnail(renderer.optJSONObject("thumbnail"))
            .ifBlank { fallbackArtwork }
            .let { upgradeThumbnailUrl(it, 544) }

        val isExplicit = renderer.optJSONArray("badges")?.let { badges ->
            (0 until badges.length()).any { idx ->
                badges.optJSONObject(idx)
                    ?.optJSONObject("musicInlineBadgeRenderer")
                    ?.optJSONObject("icon")
                    ?.optString("iconType") == "MUSIC_EXPLICIT_BADGE"
            }
        } ?: false

        if (videoId.isNotBlank()) {
            val (artistParsed, artistId, albumParsed, albumId) = extractArtistAndAlbumFromRuns(secondCol)
            val subtitleRaw = extractRunsText(secondCol)
            val durationText = fixedColText.ifBlank { extractDurationFromRuns(secondCol) }
                .ifBlank { extractDurationFromRuns(thirdCol) }
            val cleanArtist = artistParsed
                .ifBlank { cleanArtistFromSubtitle(subtitleRaw) }
                .ifBlank { fallbackArtist }
            val cleanAlbum = albumParsed.ifBlank { fallbackAlbum }

            val track = Track(
                videoId = videoId,
                title = title,
                artist = cleanArtist,
                artistId = artistId,
                album = cleanAlbum,
                albumId = albumId,
                thumbnailUrl = thumb,
                durationSec = parseDurationToSeconds(durationText),
                durationText = durationText,
                isExplicit = isExplicit
            )
            return MusicCardItem(
                id = videoId,
                title = title,
                subtitle = listOf(cleanArtist, durationText).filter { it.isNotBlank() }.joinToString(" • "),
                thumbnailUrl = thumb,
                type = CardType.TRACK,
                track = track
            )
        }

        // Otherwise it's an Album, Artist, or Playlist row
        val nav = renderer.optJSONObject("navigationEndpoint")
            ?: firstCol?.optJSONArray("runs")?.optJSONObject(0)?.optJSONObject("navigationEndpoint")
        val subtitle = extractRunsText(secondCol)
        return buildCardFromEndpoint(title, subtitle, thumb, nav)
    }

    private fun parseTwoRowItem(renderer: JSONObject): MusicCardItem? {
        val title = extractRunsText(renderer.optJSONObject("title"))
        if (title.isBlank()) return null
        val subtitle = extractRunsText(renderer.optJSONObject("subtitle"))
        val thumb = upgradeThumbnailUrl(
            extractThumbnail(renderer.optJSONObject("thumbnailRenderer")),
            544
        )
        val nav = renderer.optJSONObject("navigationEndpoint")
        val watchEndpoint = nav?.optJSONObject("watchEndpoint")
        val videoId = watchEndpoint?.optString("videoId").orEmpty()

        if (videoId.isNotBlank()) {
            val (artistParsed, artistId, albumParsed, albumId) =
                extractArtistAndAlbumFromRuns(renderer.optJSONObject("subtitle"))
            val artist = artistParsed.ifBlank { cleanArtistFromSubtitle(subtitle) }
            val track = Track(
                videoId = videoId,
                title = title,
                artist = artist,
                artistId = artistId,
                album = albumParsed,
                albumId = albumId,
                thumbnailUrl = thumb
            )
            return MusicCardItem(
                id = videoId,
                title = title,
                subtitle = subtitle,
                thumbnailUrl = thumb,
                type = CardType.TRACK,
                track = track,
                playlistId = watchEndpoint?.optString("playlistId")?.takeIf { it.isNotBlank() }
            )
        }

        return buildCardFromEndpoint(title, subtitle, thumb, nav)
    }

    private fun buildCardFromEndpoint(
        title: String,
        subtitle: String,
        thumb: String,
        nav: JSONObject?
    ): MusicCardItem? {
        val watchEndpoint = nav?.optJSONObject("watchEndpoint")
        val videoId = watchEndpoint?.optString("videoId").orEmpty()
        if (videoId.isNotBlank()) {
            val track = Track(
                videoId = videoId,
                title = title,
                artist = cleanArtistFromSubtitle(subtitle),
                thumbnailUrl = upgradeThumbnailUrl(thumb, 544)
            )
            return MusicCardItem(
                id = videoId,
                title = title,
                subtitle = subtitle,
                thumbnailUrl = track.thumbnailUrl,
                type = CardType.TRACK,
                track = track
            )
        }

        val browseEndpoint = nav?.optJSONObject("browseEndpoint") ?: return null
        val browseId = browseEndpoint.optString("browseId")
        if (browseId.isBlank()) return null

        val pageType = browseEndpoint.optJSONObject("browseEndpointContextSupportedConfigs")
            ?.optJSONObject("browseEndpointContextMusicConfig")
            ?.optString("pageType")
            .orEmpty()

        val cardType = when {
            pageType.contains("ARTIST") || browseId.startsWith("UC") -> CardType.ARTIST
            pageType.contains("ALBUM") || browseId.startsWith("MPREb_") -> CardType.ALBUM
            else -> CardType.PLAYLIST
        }

        return MusicCardItem(
            id = browseId,
            title = title,
            subtitle = subtitle,
            thumbnailUrl = upgradeThumbnailUrl(thumb, 544),
            type = cardType,
            browseId = browseId,
            playlistId = browseId.removePrefix("VL").takeIf { browseId.startsWith("VL") }
        )
    }

    private fun extractRunsText(obj: JSONObject?): String {
        if (obj == null) return ""
        val simple = obj.optString("simpleText")
        if (simple.isNotBlank()) return simple
        val runs = obj.optJSONArray("runs") ?: return ""
        val sb = StringBuilder()
        for (i in 0 until runs.length()) {
            sb.append(runs.optJSONObject(i)?.optString("text").orEmpty())
        }
        return sb.toString().trim()
    }

    private data class ArtistAlbumMeta(
        val artist: String,
        val artistId: String?,
        val album: String,
        val albumId: String?
    )

    private fun extractArtistAndAlbumFromRuns(obj: JSONObject?): ArtistAlbumMeta {
        val runs = obj?.optJSONArray("runs") ?: return ArtistAlbumMeta("", null, "", null)
        val artists = mutableListOf<String>()
        var artistId: String? = null
        var album = ""
        var albumId: String? = null

        for (i in 0 until runs.length()) {
            val run = runs.optJSONObject(i) ?: continue
            val text = run.optString("text").trim()
            if (text.isBlank() || text == "•" || text == "&" || text == ",") continue

            val browse = run.optJSONObject("navigationEndpoint")?.optJSONObject("browseEndpoint")
            val browseId = browse?.optString("browseId").orEmpty()
            val pageType = browse?.optJSONObject("browseEndpointContextSupportedConfigs")
                ?.optJSONObject("browseEndpointContextMusicConfig")
                ?.optString("pageType")
                .orEmpty()

            when {
                pageType.contains("ARTIST") || browseId.startsWith("UC") -> {
                    artists.add(text)
                    if (artistId == null && browseId.isNotBlank()) artistId = browseId
                }
                pageType.contains("ALBUM") || browseId.startsWith("MPREb_") -> {
                    if (album.isBlank()) {
                        album = text
                        albumId = browseId.takeIf { it.isNotBlank() }
                    }
                }
            }
        }
        return ArtistAlbumMeta(artists.joinToString(", "), artistId, album, albumId)
    }

    private fun extractDurationFromRuns(obj: JSONObject?): String {
        val runs = obj?.optJSONArray("runs") ?: return ""
        for (i in runs.length() - 1 downTo 0) {
            val text = runs.optJSONObject(i)?.optString("text")?.trim().orEmpty()
            if (DURATION_REGEX.matches(text)) return text
        }
        return ""
    }

    private fun cleanArtistFromSubtitle(subtitle: String): String {
        val parts = subtitle.split("•").map { it.trim() }.filter { it.isNotBlank() }
        val filtered = parts.filterNot { part ->
            DURATION_REGEX.matches(part) ||
                part.equals("Song", ignoreCase = true) ||
                part.equals("Video", ignoreCase = true) ||
                part.equals("Трек", ignoreCase = true) ||
                part.equals("Видео", ignoreCase = true) ||
                part.contains("просмотр", ignoreCase = true) ||
                part.contains("views", ignoreCase = true) ||
                part.contains("plays", ignoreCase = true) ||
                part.contains("прослуш", ignoreCase = true)
        }
        return filtered.firstOrNull().orEmpty()
    }

    private fun extractThumbnail(wrapper: JSONObject?): String {
        if (wrapper == null) return ""
        val thumbObj = wrapper.optJSONObject("musicThumbnailRenderer")?.optJSONObject("thumbnail")
            ?: wrapper.optJSONObject("croppedSquareThumbnailRenderer")?.optJSONObject("thumbnail")
            ?: wrapper.optJSONObject("thumbnail")
            ?: wrapper
        return extractThumbnailDirect(thumbObj)
    }

    private fun extractThumbnailDirect(thumbObj: JSONObject?): String {
        val thumbs = thumbObj?.optJSONArray("thumbnails") ?: return ""
        if (thumbs.length() == 0) return ""
        var bestUrl = ""
        var bestWidth = -1
        for (i in 0 until thumbs.length()) {
            val t = thumbs.optJSONObject(i) ?: continue
            val url = t.optString("url")
            val w = t.optInt("width", 0)
            if (url.isNotBlank() && w >= bestWidth) {
                bestWidth = w
                bestUrl = url
            }
        }
        return if (bestUrl.startsWith("//")) "https:$bestUrl" else bestUrl
    }

    fun upgradeThumbnailUrl(url: String, size: Int = 544): String {
        if (url.isBlank()) return ""
        return url
            .replace(Regex("=w\\d+-h\\d+[^&\\s]*"), "=w$size-h$size-l90-rj")
            .replace(Regex("=s\\d+[^&\\s]*"), "=s$size-c-k-c0x00ffffff-no-rj")
    }

    fun parseDurationToSeconds(text: String): Long {
        if (!DURATION_REGEX.matches(text.trim())) return 0L
        val parts = text.trim().split(":").mapNotNull { it.toLongOrNull() }
        return when (parts.size) {
            2 -> parts[0] * 60L + parts[1]
            3 -> parts[0] * 3600L + parts[1] * 60L + parts[2]
            else -> 0L
        }
    }

    private fun extractContinuationToken(continuations: JSONArray?): String? {
        if (continuations == null) return null
        for (i in 0 until continuations.length()) {
            val token = continuations.optJSONObject(i)
                ?.optJSONObject("nextContinuationData")
                ?.optString("continuation")
            if (!token.isNullOrBlank()) return token
        }
        return null
    }

    private fun findPlaylistIdInButtons(buttons: JSONArray): String? {
        for (i in 0 until buttons.length()) {
            val btn = buttons.optJSONObject(i) ?: continue
            val pid = btn.optJSONObject("musicPlayButtonRenderer")
                ?.optJSONObject("playNavigationEndpoint")
                ?.optJSONObject("watchEndpoint")
                ?.optString("playlistId")
                ?.takeIf { it.isNotBlank() }
                ?: btn.optJSONObject("musicPlayButtonRenderer")
                    ?.optJSONObject("playNavigationEndpoint")
                    ?.optJSONObject("watchPlaylistEndpoint")
                    ?.optString("playlistId")
                    ?.takeIf { it.isNotBlank() }
            if (pid != null) return pid
        }
        return null
    }

    private val DURATION_REGEX = Regex("^\\d{1,2}:\\d{2}(:\\d{2})?$")
}
