package com.anixart.desktop.data.model

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

@Serializable
data class ProfilePreferences(
    val code: Int = 0,
    val avatar: String? = null,
    val status: String? = null,
    @SerialName("email_hint") val emailHint: String? = null,
    @SerialName("privacy_stats") val privacyStats: Int = 0,
    @SerialName("privacy_counts") val privacyCounts: Int = 0,
    @SerialName("privacy_social") val privacySocial: Int = 0,
    @SerialName("privacy_friend_requests") val privacyFriendRequests: Int = 0,
    @SerialName("is_incognito") val isIncognito: Boolean = false,
    @SerialName("is_change_avatar_banned") val isChangeAvatarBanned: Boolean = false,
    @SerialName("ban_change_avatar_expires") val banChangeAvatarExpires: Long = 0,
    @SerialName("is_change_login_banned") val isChangeLoginBanned: Boolean = false,
    @SerialName("ban_change_login_expires") val banChangeLoginExpires: Long = 0,
    @SerialName("is_vk_bound") val isVkBound: Boolean = false,
    @SerialName("is_telegram_bound") val isTelegramBound: Boolean = false,
    @SerialName("is_google_bound") val isGoogleBound: Boolean = false,
    @SerialName("is_yandex_bound") val isYandexBound: Boolean = false
)

@Serializable
data class SocialPages(
    @SerialName("vk_page") val vk: String = "",
    @SerialName("tg_page") val tg: String = "",
    @SerialName("inst_page") val inst: String = "",
    @SerialName("tt_page") val tt: String = "",
    @SerialName("discord_page") val discord: String = ""
)

@Serializable
data class SocialPagesEditRequest(
    val vkPage: String, val tgPage: String, val instPage: String, val ttPage: String, val discordPage: String
)

@Serializable
data class LoginChangeInfo(
    val code: Int = 0,
    val login: String = "",
    @SerialName("is_change_available") val isChangeAvailable: Boolean = false,
    @SerialName("last_change_at") val lastChangeAt: Long = 0,
    @SerialName("next_change_available_at") val nextChangeAvailableAt: Long = 0
)

@Serializable
data class LoginChangeResult(
    val code: Int = 0,
    @SerialName("suggested_logins") val suggestedLogins: List<String> = emptyList()
) {
    val message: String? get() = when (code) {
        0 -> null
        2 -> "Недопустимый никнейм"
        3 -> "Никнейм уже занят"
        4 -> "Никнейм можно менять не чаще, чем разрешено правилами"
        else -> "Ошибка (код $code)"
    }
}

@Serializable
data class PasswordChangeResult(val code: Int = 0, val token: String? = null) {
    val message: String? get() = when (code) {
        0 -> null
        2 -> "Недопустимый новый пароль"
        3 -> "Неверный текущий пароль"
        else -> "Ошибка (код $code)"
    }
}

@Serializable
data class CollectionEditRequest(
    val title: String,
    val description: String,
    val releases: List<Long>,
    @SerialName("is_private") val isPrivate: Boolean
)

data class CollectionEditResult(val code: Int, val collection: CollectionItem?) {
    val message: String? get() = when (code) {
        0 -> null
        2 -> "Недопустимое название"
        3 -> "Недопустимое описание"
        4 -> "Недопустимый список релизов"
        5 -> "Достигнут лимит коллекций"
        6 -> "Коллекция не найдена"
        7 -> "Это не ваша коллекция"
        8 -> "Коллекция удалена"
        9 -> "Достигнут лимит релизов в коллекции"
        else -> "Ошибка (код $code)"
    }
}

fun releaseAddMessage(code: Int): String? = when (code) {
    0 -> null
    2 -> "Коллекция не найдена"
    3 -> "Это не ваша коллекция"
    4 -> "Недопустимый релиз"
    5 -> "Релиз уже в коллекции"
    6 -> "Коллекция удалена"
    7 -> "Достигнут лимит релизов в коллекции"
    else -> "Ошибка (код $code)"
}
