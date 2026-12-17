package com.anixart.desktop.data.model

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

@Serializable
data class QrAuthResponse(
    val code: Int = 0,
    val key: String? = null,
    val secret: String? = null,
    val pin: String? = null,
    @SerialName("expires_in") val expiresIn: Long? = null,
    @SerialName("poll_interval") val pollInterval: Int? = null,
    val status: Int? = null,
    val profile: ProfileData? = null,
    @SerialName("profileToken") val profileToken: ProfileTokenData? = null
)

@Serializable
data class SocialAuthResponse(
    val code: Int = 0,
    val profile: ProfileData? = null,
    @SerialName("profileToken") val profileToken: ProfileTokenData? = null,
    val hash: String = "",
    @SerialName("code_length") val codeLength: Int? = null,
    @SerialName("code_time_left") val codeTimeLeft: Long? = null,
    @SerialName("suggested_logins") val suggestedLogins: List<String> = emptyList()
) {
    val signUpMessage: String? get() = when (code) {
        0 -> null
        2 -> "Некорректный запрос"
        3 -> "Аккаунт не зарегистрирован"
        4 -> "Недопустимый никнейм"
        5 -> "Некорректный email"
        6 -> "Никнейм уже занят"
        7 -> "Этот email уже используется"
        8 -> "Код уже отправлен — проверьте почту"
        9 -> "Этот почтовый сервис не поддерживается"
        10 -> "Слишком много регистраций"
        1 -> FAILED_HINT
        else -> "Ошибка (код $code)"
    }
}

@Serializable
data class VerifyAuthResponse(
    val code: Int = 0,
    val profile: ProfileData? = null,
    @SerialName("profileToken") val profileToken: ProfileTokenData? = null,
    @SerialName("suggested_logins") val suggestedLogins: List<String> = emptyList()
) {
    val message: String? get() = when (code) {
        0 -> null
        2 -> "Недопустимый никнейм"
        3 -> "Некорректный email"
        5 -> "Никнейм уже занят"
        6 -> "Этот email уже используется"
        7 -> "Неверный код"
        8 -> "Срок действия кода истёк"
        9 -> "Сессия регистрации устарела, начните заново"
        10 -> "Этот почтовый сервис не поддерживается"
        11 -> "Слишком много регистраций"
        1 -> FAILED_HINT
        else -> "Ошибка (код $code)"
    }
}

const val FAILED_HINT = "Сервер отклонил запрос (код 1). Завершите регистрацию в мобильном приложении Anixart, " +
    "а здесь войдите через Telegram, QR-код или по паролю."

fun resendMessage(code: Int): String = when (code) {
    0 -> "Код отправлен повторно"
    1 -> FAILED_HINT
    3 -> "Некорректный email"
    5 -> "Сессия регистрации устарела, начните заново"
    6 -> "Не удалось отправить код"
    else -> "Не удалось отправить код повторно (код $code)"
}

fun sessionFrom(profile: ProfileData?, token: String?, fallbackLogin: String = ""): UserSession? {
    if (token.isNullOrBlank() || profile == null) return null
    return UserSession(token = token, profileId = profile.id, login = profile.login ?: fallbackLogin, avatar = profile.avatar, status = profile.status)
}
