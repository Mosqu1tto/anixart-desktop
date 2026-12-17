package com.anixart.desktop.data.model

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

@Serializable
data class ProfileFull(
    val id: Long = 0,
    val login: String = "",
    val avatar: String? = null,
    val status: String? = null,
    @SerialName("badge_url") val badgeUrl: String? = null,
    @SerialName("last_activity_time") val lastActivityTime: Long = 0,
    @SerialName("register_date") val registerDate: Long = 0,
    @SerialName("vk_page") val vkPage: String? = null,
    @SerialName("tg_page") val tgPage: String? = null,
    @SerialName("inst_page") val instPage: String? = null,
    @SerialName("tt_page") val ttPage: String? = null,
    @SerialName("discord_page") val discordPage: String? = null,
    @SerialName("watching_count") val watchingCount: Int = 0,
    @SerialName("plan_count") val planCount: Int = 0,
    @SerialName("completed_count") val completedCount: Int = 0,
    @SerialName("hold_on_count") val holdOnCount: Int = 0,
    @SerialName("dropped_count") val droppedCount: Int = 0,
    @SerialName("favorite_count") val favoriteCount: Int = 0,
    @SerialName("comment_count") val commentCount: Int = 0,
    @SerialName("collection_count") val collectionCount: Int = 0,
    @SerialName("friend_count") val friendCount: Int = 0,
    @SerialName("watched_episode_count") val watchedEpisodeCount: Int = 0,
    @SerialName("watched_time") val watchedTime: Long = 0,
    @SerialName("rating_score") val ratingScore: Int = 0,
    @SerialName("is_private") val isPrivate: Boolean = false,
    @SerialName("is_online") val isOnline: Boolean = false,
    @SerialName("is_verified") val isVerified: Boolean = false,
    @SerialName("is_sponsor") val isSponsor: Boolean = false,
    @SerialName("is_banned") val isBanned: Boolean = false,
    @SerialName("is_stats_hidden") val isStatsHidden: Boolean = false,
    @SerialName("is_counts_hidden") val isCountsHidden: Boolean = false,
    @SerialName("is_social_hidden") val isSocialHidden: Boolean = false,
    @SerialName("is_blocked") val isBlocked: Boolean = false,
    @SerialName("is_me_blocked") val isMeBlocked: Boolean = false,
    @SerialName("is_friend_requests_disallowed") val isFriendRequestsDisallowed: Boolean = false,
    @SerialName("friend_status") val friendStatus: Int? = null
) {
    val friendBlockReason: String?
        get() = when {
            isFriendRequestsDisallowed -> "Пользователь ограничил входящие заявки"
            isMeBlocked -> "Пользователь заблокировал вас"
            isBlocked -> "Вы заблокировали этого пользователя"
            else -> null
        }

    val socialLinks: List<Pair<String, String>>
        get() = listOfNotNull(
            vkPage?.takeIf { it.isNotBlank() }?.let { "VK" to "https://vk.com/$it" },
            tgPage?.takeIf { it.isNotBlank() }?.let { "Telegram" to "https://t.me/$it" },
            instPage?.takeIf { it.isNotBlank() }?.let { "Instagram" to "https://instagram.com/$it" },
            ttPage?.takeIf { it.isNotBlank() }?.let { "TikTok" to "https://tiktok.com/@$it" },
            discordPage?.takeIf { it.isNotBlank() }?.let { "Discord" to it }
        )
}

data class ProfileDetails(
    val profile: ProfileFull,
    val history: List<AnixRelease>,
    val friends: List<CommentProfile>,
    val collections: List<CollectionItem>,
    val comments: List<ProfileComment>,
    val watchDynamics: List<Pair<Int, Int>>
)
