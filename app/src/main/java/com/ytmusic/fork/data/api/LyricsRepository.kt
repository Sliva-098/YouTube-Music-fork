package com.ytmusic.fork.data.api

import com.ytmusic.fork.data.model.LyricLine
import com.ytmusic.fork.data.model.LyricsData
import com.ytmusic.fork.data.model.Track
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.HttpUrl.Companion.toHttpUrl
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONArray
import org.json.JSONObject
import java.util.concurrent.ConcurrentHashMap

class LyricsRepository(
    private val okHttpClient: OkHttpClient,
    private val innerTubeClient: InnerTubeClient
) {

    private val cache = ConcurrentHashMap<String, LyricsData>()

    suspend fun getLyrics(track: Track, lyricsBrowseId: String? = null): LyricsData {
        cache[track.videoId]?.let { return it }

        // 1. Try LRCLIB first for time-synced lyrics
        val lrclib = fetchFromLrcLib(track)
        if (lrclib != null && !lrclib.isEmpty) {
            cache[track.videoId] = lrclib
            return lrclib
        }

        // 2. Fallback: official YouTube Music lyrics via InnerTube
        val browseId = lyricsBrowseId ?: run {
            try {
                val nextJson = innerTubeClient.next(track.videoId)
                InnerTubeParsers.parseNextQueue(nextJson).second
            } catch (_: Exception) {
                null
            }
        }
        if (!browseId.isNullOrBlank()) {
            try {
                val browseJson = innerTubeClient.browse(browseId = browseId)
                val plain = InnerTubeParsers.parseLyricsFromBrowse(browseJson)
                if (plain.isNotBlank()) {
                    val data = LyricsData(plainLyrics = plain, source = "YouTube Music")
                    cache[track.videoId] = data
                    return data
                }
            } catch (_: Exception) {
            }
        }

        val empty = LyricsData()
        cache[track.videoId] = empty
        return empty
    }

    private suspend fun fetchFromLrcLib(track: Track): LyricsData? = withContext(Dispatchers.IO) {
        val cleanTitle = cleanQuery(track.title)
        val cleanArtist = cleanQuery(track.artist)
        if (cleanTitle.isBlank()) return@withContext null

        // Exact match endpoint
        try {
            val urlBuilder = "https://lrclib.net/api/get".toHttpUrl().newBuilder()
                .addQueryParameter("track_name", cleanTitle)
                .addQueryParameter("artist_name", cleanArtist)
            if (track.durationSec > 0L) {
                urlBuilder.addQueryParameter("duration", track.durationSec.toString())
            }
            val req = Request.Builder()
                .url(urlBuilder.build())
                .header("User-Agent", "YTMusicFork/2.0 (Android)")
                .build()
            okHttpClient.newCall(req).execute().use { resp ->
                if (resp.isSuccessful) {
                    val obj = JSONObject(resp.body?.string().orEmpty())
                    parseLrcLibObject(obj)?.let { return@withContext it }
                }
            }
        } catch (_: Exception) {
        }

        // Search fallback
        try {
            val url = "https://lrclib.net/api/search".toHttpUrl().newBuilder()
                .addQueryParameter("q", "$cleanArtist $cleanTitle".trim())
                .build()
            val req = Request.Builder()
                .url(url)
                .header("User-Agent", "YTMusicFork/2.0 (Android)")
                .build()
            okHttpClient.newCall(req).execute().use { resp ->
                if (resp.isSuccessful) {
                    val arr = JSONArray(resp.body?.string().orEmpty())
                    for (i in 0 until arr.length()) {
                        val parsed = parseLrcLibObject(arr.optJSONObject(i) ?: continue)
                        if (parsed != null && !parsed.isEmpty) {
                            return@withContext parsed
                        }
                    }
                }
            }
        } catch (_: Exception) {
        }

        null
    }

    private fun parseLrcLibObject(obj: JSONObject): LyricsData? {
        val synced = obj.optString("syncedLyrics")
        val plain = obj.optString("plainLyrics")
        val lines = parseSyncedLrc(synced)
        if (lines.isEmpty() && plain.isBlank()) return null
        return LyricsData(
            plainLyrics = plain.ifBlank { lines.joinToString("\n") { it.text } },
            syncedLines = lines,
            source = "LRCLIB"
        )
    }

    private fun parseSyncedLrc(lrc: String): List<LyricLine> {
        if (lrc.isBlank()) return emptyList()
        val result = mutableListOf<LyricLine>()
        for (rawLine in lrc.lineSequence()) {
            val match = LRC_LINE_REGEX.find(rawLine) ?: continue
            val min = match.groupValues[1].toLongOrNull() ?: continue
            val sec = match.groupValues[2].toLongOrNull() ?: continue
            val fracStr = match.groupValues[3]
            val millis = when (fracStr.length) {
                2 -> (fracStr.toLongOrNull() ?: 0L) * 10L
                3 -> fracStr.toLongOrNull() ?: 0L
                else -> 0L
            }
            val text = rawLine.substring(match.range.last + 1).trim()
            if (text.isNotEmpty()) {
                result.add(LyricLine(timeMs = (min * 60L + sec) * 1000L + millis, text = text))
            }
        }
        return result.sortedBy { it.timeMs }
    }

    private fun cleanQuery(text: String): String {
        return text
            .replace(Regex("\\s*\\((Official|Lyrics|Audio|Video|HD|HQ|Visualizer)[^)]*\\)", RegexOption.IGNORE_CASE), "")
            .replace(Regex("\\s*\\[(Official|Lyrics|Audio|Video|HD|HQ|Visualizer)[^]]*]", RegexOption.IGNORE_CASE), "")
            .trim()
    }

    companion object {
        private val LRC_LINE_REGEX = Regex("\\[(\\d{1,2}):(\\d{2})(?:\\.(\\d{2,3}))?]")
    }
}
