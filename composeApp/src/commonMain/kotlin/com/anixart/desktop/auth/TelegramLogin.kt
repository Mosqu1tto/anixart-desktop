package com.anixart.desktop.auth

import com.anixart.desktop.data.AppKeys
import java.security.MessageDigest
import java.security.SecureRandom
import java.util.Base64

object TelegramOAuth {
    val CLIENT_ID: String get() = AppKeys.telegramClientId.orEmpty()
    val REDIRECT_URI: String get() = AppKeys.telegramRedirectUri.orEmpty()
    val REDIRECT_HOST: String get() = java.net.URI(REDIRECT_URI).host.orEmpty()
    val isConfigured: Boolean get() = CLIENT_ID.isNotEmpty() && REDIRECT_URI.isNotEmpty()
    private const val SCOPE = "openid profile"

    fun newPkce(): Pair<String, String> {
        val bytes = ByteArray(32).also { SecureRandom().nextBytes(it) }
        val enc = Base64.getUrlEncoder().withoutPadding()
        val verifier = enc.encodeToString(bytes)
        val challenge = enc.encodeToString(MessageDigest.getInstance("SHA-256").digest(verifier.toByteArray(Charsets.US_ASCII)))
        return verifier to challenge
    }

    fun authUrl(challenge: String): String {
        fun e(s: String) = java.net.URLEncoder.encode(s, "UTF-8")
        return "https://oauth.telegram.org/auth?client_id=${e(CLIENT_ID)}&response_type=code&scope=${e(SCOPE)}" +
            "&redirect_uri=${e(REDIRECT_URI)}&code_challenge=${e(challenge)}&code_challenge_method=S256"
    }

    fun parseRedirect(url: String): Result<String> {
        val query = url.substringAfter('?', "").substringBefore('#')
        val params = query.split('&').filter { '=' in it }.associate {
            java.net.URLDecoder.decode(it.substringBefore('='), "UTF-8") to java.net.URLDecoder.decode(it.substringAfter('='), "UTF-8")
        }
        params["error"]?.let { return Result.failure(IllegalStateException(params["error_description"] ?: it)) }
        val code = params["code"]?.takeIf { it.isNotBlank() } ?: return Result.failure(IllegalStateException("Telegram не вернул код авторизации"))
        return Result.success(code)
    }
}

expect suspend fun openTelegramLoginWindow(authUrl: String, redirectHost: String): String?
