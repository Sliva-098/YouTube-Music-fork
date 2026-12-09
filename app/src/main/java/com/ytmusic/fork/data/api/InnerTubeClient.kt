package com.ytmusic.fork.data.api

import com.ytmusic.fork.data.auth.AuthManager
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONObject
import java.io.IOException
import java.util.Locale

class InnerTubeClient(
    val okHttpClient: OkHttpClient,
    private val authManager: AuthManager
) {

    private val jsonMediaType = "application/json; charset=utf-8".toMediaType()

    private fun currentLang(): String {
        val lang = Locale.getDefault().language
        return if (lang.isBlank()) "ru" else lang
    }

    private fun currentRegion(): String {
        val country = Locale.getDefault().country
        return if (country.isBlank()) "US" else country
    }

    private fun buildWebRemixContext(): JSONObject {
        val client = JSONObject().apply {
            put("clientName", "WEB_REMIX")
            put("clientVersion", WEB_REMIX_VERSION)
            put("hl", currentLang())
            put("gl", currentRegion())
            put("utcOffsetMinutes", 0)
            authManager.visitorData?.takeIf { it.isNotBlank() }?.let {
                put("visitorData", it)
            }
        }
        val user = JSONObject().apply {
            put("lockedSafetyMode", false)
        }
        return JSONObject().apply {
            put("client", client)
            put("user", user)
        }
    }

    private suspend fun postWebRemix(
        endpoint: String,
        body: JSONObject,
        useAuth: Boolean = true
    ): JSONObject = withContext(Dispatchers.IO) {
        val payload = JSONObject(body.toString()).apply {
            put("context", buildWebRemixContext())
        }

        val url = "$YTM_BASE_URL/youtubei/v1/$endpoint?prettyPrint=false"
        val reqBuilder = Request.Builder()
            .url(url)
            .post(payload.toString().toRequestBody(jsonMediaType))
            .header("User-Agent", WEB_USER_AGENT)
            .header("Accept-Language", "${currentLang()}-${currentRegion()},${currentLang()};q=0.9,en;q=0.8")
            .header("Content-Type", "application/json")
            .header("Origin", YTM_BASE_URL)
            .header("Referer", "$YTM_BASE_URL/")
            .header("X-YouTube-Client-Name", "67")
            .header("X-YouTube-Client-Version", WEB_REMIX_VERSION)

        authManager.visitorData?.takeIf { it.isNotBlank() }?.let {
            reqBuilder.header("X-Goog-Visitor-Id", it)
        }

        if (useAuth && authManager.isSignedIn) {
            authManager.cookieString?.let { reqBuilder.header("Cookie", it) }
            authManager.buildSapisidHash(YTM_BASE_URL)?.let {
                reqBuilder.header("Authorization", it)
            }
            reqBuilder.header("X-Goog-AuthUser", "0")
            reqBuilder.header("X-Origin", YTM_BASE_URL)
        }

        okHttpClient.newCall(reqBuilder.build()).execute().use { response ->
            val text = response.body?.string().orEmpty()
            if (!response.isSuccessful) {
                throw IOException("InnerTube $endpoint failed: HTTP ${response.code}")
            }
            val json = JSONObject(text.ifBlank { "{}" })
            // Persist visitorData returned by YouTube so personalized recommendations stay consistent.
            val newVisitor = json.optJSONObject("responseContext")?.optString("visitorData")
            if (!newVisitor.isNullOrBlank() && authManager.visitorData.isNullOrBlank()) {
                authManager.visitorData = newVisitor
            }
            json
        }
    }

    suspend fun browse(
        browseId: String? = null,
        params: String? = null,
        continuation: String? = null
    ): JSONObject {
        val body = JSONObject()
        if (!continuation.isNullOrBlank()) {
            body.put("continuation", continuation)
        } else if (!browseId.isNullOrBlank()) {
            body.put("browseId", browseId)
            if (!params.isNullOrBlank()) {
                body.put("params", params)
            }
        }
        return postWebRemix("browse", body)
    }

    suspend fun search(query: String, params: String? = null): JSONObject {
        val body = JSONObject().apply {
            put("query", query)
            if (!params.isNullOrBlank()) {
                put("params", params)
            }
        }
        return postWebRemix("search", body)
    }

    suspend fun getSearchSuggestions(input: String): JSONObject {
        val body = JSONObject().apply {
            put("input", input)
        }
        return postWebRemix("music/get_search_suggestions", body)
    }

    suspend fun next(videoId: String, playlistId: String? = null): JSONObject {
        val body = JSONObject().apply {
            put("videoId", videoId)
            put("isAudioOnly", true)
            put("enablePersistentPlaylistPanel", true)
            put("tunerSettingValue", "AUTOMIX_SETTING_NORMAL")
            if (!playlistId.isNullOrBlank()) {
                put("playlistId", playlistId)
            } else {
                put("playlistId", "RDAMVM$videoId")
            }
        }
        return postWebRemix("next", body)
    }

    suspend fun likeVideo(videoId: String, like: Boolean): Boolean {
        if (!authManager.isSignedIn) return false
        return try {
            val endpoint = if (like) "like/like" else "like/removelike"
            val body = JSONObject().apply {
                put("target", JSONObject().put("videoId", videoId))
            }
            postWebRemix(endpoint, body, useAuth = true)
            true
        } catch (_: Exception) {
            false
        }
    }

    suspend fun fetchAccountMenu(): JSONObject {
        return postWebRemix("account/account_menu", JSONObject(), useAuth = true)
    }

    /**
     * Direct InnerTube /player call used as a multi-client fallback by StreamResolver.
     */
    fun playerSync(
        videoId: String,
        clientProfile: PlayerClientProfile,
        includeCookies: Boolean = false
    ): JSONObject {
        val clientJson = JSONObject().apply {
            put("clientName", clientProfile.clientName)
            put("clientVersion", clientProfile.clientVersion)
            put("hl", currentLang())
            put("gl", currentRegion())
            clientProfile.androidSdkVersion?.let { put("androidSdkVersion", it) }
            clientProfile.deviceMake?.let { put("deviceMake", it) }
            clientProfile.deviceModel?.let { put("deviceModel", it) }
            clientProfile.osName?.let { put("osName", it) }
            clientProfile.osVersion?.let { put("osVersion", it) }
            authManager.visitorData?.takeIf { it.isNotBlank() }?.let {
                put("visitorData", it)
            }
        }
        val payload = JSONObject().apply {
            put("context", JSONObject().put("client", clientJson))
            put("videoId", videoId)
            put("contentCheckOk", true)
            put("racyCheckOk", true)
        }

        val reqBuilder = Request.Builder()
            .url("${clientProfile.host}/youtubei/v1/player?prettyPrint=false")
            .post(payload.toString().toRequestBody(jsonMediaType))
            .header("User-Agent", clientProfile.userAgent)
            .header("Content-Type", "application/json")
            .header("X-YouTube-Client-Name", clientProfile.clientId.toString())
            .header("X-YouTube-Client-Version", clientProfile.clientVersion)

        authManager.visitorData?.takeIf { it.isNotBlank() }?.let {
            reqBuilder.header("X-Goog-Visitor-Id", it)
        }

        if (includeCookies && authManager.isSignedIn) {
            authManager.cookieString?.let { reqBuilder.header("Cookie", it) }
            authManager.buildSapisidHash(clientProfile.host)?.let {
                reqBuilder.header("Authorization", it)
            }
            reqBuilder.header("Origin", clientProfile.host)
            reqBuilder.header("X-Goog-AuthUser", "0")
        }

        okHttpClient.newCall(reqBuilder.build()).execute().use { response ->
            val text = response.body?.string().orEmpty()
            if (!response.isSuccessful) {
                throw IOException("Player ${clientProfile.clientName} HTTP ${response.code}")
            }
            return JSONObject(text.ifBlank { "{}" })
        }
    }

    enum class PlayerClientProfile(
        val clientName: String,
        val clientId: Int,
        val clientVersion: String,
        val userAgent: String,
        val host: String,
        val androidSdkVersion: Int? = null,
        val deviceMake: String? = null,
        val deviceModel: String? = null,
        val osName: String? = null,
        val osVersion: String? = null
    ) {
        ANDROID_VR(
            clientName = "ANDROID_VR",
            clientId = 28,
            clientVersion = "1.65.10",
            userAgent = "com.google.android.apps.youtube.vr.oculus/1.65.10 (Linux; U; Android 12L; eureka-user Build/SQ3A.220605.009.A1) gzip",
            host = "https://www.youtube.com",
            androidSdkVersion = 32,
            deviceMake = "Oculus",
            deviceModel = "Quest 3",
            osName = "Android",
            osVersion = "12L"
        ),
        IOS(
            clientName = "IOS",
            clientId = 5,
            clientVersion = "20.10.4",
            userAgent = "com.google.ios.youtube/20.10.4 (iPhone16,2; U; CPU iOS 18_3_2 like Mac OS X;)",
            host = "https://www.youtube.com",
            deviceMake = "Apple",
            deviceModel = "iPhone16,2",
            osName = "iPhone",
            osVersion = "18.3.2.22D82"
        ),
        ANDROID_MUSIC(
            clientName = "ANDROID_MUSIC",
            clientId = 21,
            clientVersion = "8.10.51",
            userAgent = "com.google.android.apps.youtube.music/8.10.51 (Linux; U; Android 14) gzip",
            host = "https://music.youtube.com",
            androidSdkVersion = 34,
            deviceMake = "Google",
            deviceModel = "Pixel 8",
            osName = "Android",
            osVersion = "14"
        )
    }

    companion object {
        const val YTM_BASE_URL = "https://music.youtube.com"
        const val WEB_REMIX_VERSION = "1.20250501.03.00"
        const val WEB_USER_AGENT =
            "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/135.0.0.0 Safari/537.36"
    }
}
