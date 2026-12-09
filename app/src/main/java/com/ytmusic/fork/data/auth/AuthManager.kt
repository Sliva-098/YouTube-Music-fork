package com.ytmusic.fork.data.auth

import android.content.Context
import android.webkit.CookieManager
import com.ytmusic.fork.data.model.AccountInfo
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.security.MessageDigest

class AuthManager(context: Context) {

    private val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    private val _accountInfo = MutableStateFlow(loadAccountInfo())
    val accountInfo: StateFlow<AccountInfo> = _accountInfo.asStateFlow()

    private val _hasCompletedOnboarding = MutableStateFlow(
        prefs.getBoolean(KEY_ONBOARDING_DONE, false) || isSignedIn
    )
    val hasCompletedOnboarding: StateFlow<Boolean> = _hasCompletedOnboarding.asStateFlow()

    fun completeOnboarding() {
        prefs.edit().putBoolean(KEY_ONBOARDING_DONE, true).apply()
        _hasCompletedOnboarding.value = true
    }

    val isSignedIn: Boolean
        get() = !cookieString.isNullOrBlank() && extractSapisid(cookieString) != null

    var cookieString: String?
        get() = prefs.getString(KEY_COOKIES, null)
        private set(value) {
            prefs.edit().putString(KEY_COOKIES, value).apply()
        }

    var visitorData: String?
        get() = prefs.getString(KEY_VISITOR_DATA, null)
        set(value) {
            prefs.edit().putString(KEY_VISITOR_DATA, value).apply()
        }

    var dataSyncId: String?
        get() = prefs.getString(KEY_DATA_SYNC_ID, null)
        set(value) {
            prefs.edit().putString(KEY_DATA_SYNC_ID, value).apply()
        }

    fun saveSession(
        cookies: String,
        visitorData: String? = null,
        dataSyncId: String? = null,
        name: String? = null,
        email: String? = null,
        avatarUrl: String? = null
    ) {
        prefs.edit().apply {
            putString(KEY_COOKIES, cookies)
            putBoolean(KEY_ONBOARDING_DONE, true)
            if (!visitorData.isNullOrBlank()) putString(KEY_VISITOR_DATA, visitorData)
            if (!dataSyncId.isNullOrBlank()) putString(KEY_DATA_SYNC_ID, dataSyncId)
            if (!name.isNullOrBlank()) putString(KEY_NAME, name)
            if (!email.isNullOrBlank()) putString(KEY_EMAIL, email)
            if (!avatarUrl.isNullOrBlank()) putString(KEY_AVATAR, avatarUrl)
        }.apply()
        _hasCompletedOnboarding.value = true
        _accountInfo.value = loadAccountInfo()
    }

    fun updateProfile(name: String, email: String, avatarUrl: String) {
        prefs.edit().apply {
            if (name.isNotBlank()) putString(KEY_NAME, name)
            if (email.isNotBlank()) putString(KEY_EMAIL, email)
            if (avatarUrl.isNotBlank()) putString(KEY_AVATAR, avatarUrl)
        }.apply()
        _accountInfo.value = loadAccountInfo()
    }

    fun signOut(clearWebViewCookies: Boolean = false) {
        prefs.edit()
            .remove(KEY_COOKIES)
            .remove(KEY_DATA_SYNC_ID)
            .remove(KEY_NAME)
            .remove(KEY_EMAIL)
            .remove(KEY_AVATAR)
            .apply()
        if (clearWebViewCookies) {
            try {
                val cm = CookieManager.getInstance()
                cm.removeAllCookies(null)
                cm.flush()
            } catch (_: Exception) {
            }
        }
        _accountInfo.value = AccountInfo(isSignedIn = false)
    }

    fun buildSapisidHash(origin: String = YTM_ORIGIN): String? {
        val sapisid = extractSapisid(cookieString) ?: return null
        val timestamp = System.currentTimeMillis() / 1000L
        val raw = "$timestamp $sapisid $origin"
        val digest = MessageDigest.getInstance("SHA-1")
            .digest(raw.toByteArray(Charsets.UTF_8))
        val hex = digest.joinToString("") { "%02x".format(it) }
        return "SAPISIDHASH ${timestamp}_$hex"
    }

    private fun extractSapisid(cookies: String?): String? {
        if (cookies.isNullOrBlank()) return null
        val map = cookies.split(";")
            .mapNotNull { part ->
                val idx = part.indexOf('=')
                if (idx <= 0) null
                else part.substring(0, idx).trim() to part.substring(idx + 1).trim()
            }
            .toMap()
        return map["SAPISID"]
            ?: map["__Secure-3PAPISID"]
            ?: map["__Secure-1PAPISID"]
    }

    private fun loadAccountInfo(): AccountInfo {
        val signedIn = isSignedIn
        if (!signedIn) return AccountInfo(isSignedIn = false)
        return AccountInfo(
            isSignedIn = true,
            name = prefs.getString(KEY_NAME, "Google Аккаунт").orEmpty().ifBlank { "Google Аккаунт" },
            email = prefs.getString(KEY_EMAIL, "").orEmpty(),
            avatarUrl = prefs.getString(KEY_AVATAR, "").orEmpty()
        )
    }

    companion object {
        const val YTM_ORIGIN = "https://music.youtube.com"
        private const val PREFS_NAME = "ytm_auth_prefs"
        private const val KEY_COOKIES = "cookies"
        private const val KEY_VISITOR_DATA = "visitor_data"
        private const val KEY_DATA_SYNC_ID = "data_sync_id"
        private const val KEY_NAME = "account_name"
        private const val KEY_EMAIL = "account_email"
        private const val KEY_AVATAR = "account_avatar"
        private const val KEY_ONBOARDING_DONE = "onboarding_done"
    }
}
