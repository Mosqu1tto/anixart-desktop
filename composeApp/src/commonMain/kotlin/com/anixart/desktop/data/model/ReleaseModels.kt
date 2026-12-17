package com.anixart.desktop.data.model

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

@Serializable
data class PageableResponse<T>(
    val code: Int = 0,
    val content: List<T> = emptyList(),
    @SerialName("total_pages") val totalPages: Int? = null,
    val total: Int? = null
)

@Serializable
data class ReleaseCategory(
    val id: Long? = null,
    val name: String? = null
)

@Serializable
data class ReleaseStatus(
    val id: Long? = null,
    val name: String? = null
)

@Serializable
data class ReleaseDetailsApiResponse(
    val code: Int = 0,
    val release: AnixRelease? = null
)

@Serializable
data class AnixRelease(
    val id: Long,
    @SerialName("title_ru") val titleRu: String? = null,
    @SerialName("title_original") val titleOriginal: String? = null,
    val image: String? = null,
    val poster: String? = null,
    val genres: String? = null,
    val year: String? = null,
    val studio: String? = null,
    val country: String? = null,
    val duration: Int? = null,
    val season: Int? = null,
    val description: String? = null,
    val grade: Double? = null,
    @SerialName("vote_count") val voteCount: Int? = null,
    @SerialName("age_rating") val ageRating: Int? = null,
    val category: ReleaseCategory? = null,
    val status: ReleaseStatus? = null,
    @SerialName("episodes_released") val episodesReleased: Int? = null,
    @SerialName("episodes_total") val episodesTotal: Int? = null,
    @SerialName("is_favorite") val isFavorite: Boolean? = null,
    @SerialName("title_alt") val titleAlt: String? = null,
    @SerialName("your_vote") val yourVote: Int? = null,
    @SerialName("vote_1_count") val vote1Count: Int = 0,
    @SerialName("vote_2_count") val vote2Count: Int = 0,
    @SerialName("vote_3_count") val vote3Count: Int = 0,
    @SerialName("vote_4_count") val vote4Count: Int = 0,
    @SerialName("vote_5_count") val vote5Count: Int = 0,
    @SerialName("watching_count") val watchingCount: Int = 0,
    @SerialName("plan_count") val planCount: Int = 0,
    @SerialName("completed_count") val completedCount: Int = 0,
    @SerialName("hold_on_count") val holdOnCount: Int = 0,
    @SerialName("dropped_count") val droppedCount: Int = 0,
    @SerialName("profile_list_status") val profileListStatus: Int? = null,
    val related: RelatedInfo? = null
) {
    val displayTitle: String
        get() = titleRu?.takeIf { it.isNotBlank() } ?: titleOriginal ?: "Без названия"

    val displayEpisodes: String
        get() {
            val released = episodesReleased?.toString() ?: "?"
            val total = episodesTotal?.toString() ?: "?"
            val epPart = "$released из $total эп"
            return if (grade != null && grade > 0.0) {
                "$epPart • ${String.format("%.1f", grade)}"
            } else {
                epPart
            }
        }

    val displayRating: String
        get() = grade?.let { String.format("%.1f", it) } ?: "—"

    val displayAgeRating: String?
        get() = when (ageRating) {
            1 -> "0+"
            2 -> "6+"
            3 -> "12+"
            4 -> "16+"
            5 -> "18+"
            else -> null
        }

    val displaySeason: String?
        get() = when (season) {
            1 -> "Зима"
            2 -> "Весна"
            3 -> "Лето"
            4 -> "Осень"
            else -> null
        }
}

@Serializable
data class FilterRequestBody(
    @SerialName("category_id") val categoryId: Long? = null,
    val sort: Int? = 0,
    @SerialName("status_id") val statusId: Long? = null,
    val types: List<Long>? = null,
    val genres: List<String>? = null,
    @SerialName("start_year") val startYear: Int? = null,
    @SerialName("end_year") val endYear: Int? = null,
    @SerialName("age_ratings") val ageRatings: List<Int>? = null,
    @SerialName("episodes_from") val episodesFrom: Int? = null,
    @SerialName("episodes_to") val episodesTo: Int? = null,
    @SerialName("profile_list_exclusions") val profileListExclusions: List<Int>? = null,
    @SerialName("genres_mode") val genresMode: Int? = null,
    @SerialName("is_genres_exclude_mode_enabled") val genresExclude: Boolean? = null
)

@Serializable
data class SearchRequestBody(
    val query: String,
    @SerialName("searchBy") val searchBy: Int = 0
)

@Serializable
data class ReleaseSearchResponse(
    val code: Int = 0,
    val releases: List<AnixRelease> = emptyList(),
    val content: List<AnixRelease> = emptyList()
) {
    val items: List<AnixRelease>
        get() = releases.ifEmpty { content }
}

@Serializable
data class CommentProfile(
    val id: Long = 0,
    val login: String = "",
    val avatar: String? = null,
    @SerialName("badge_url") val badgeUrl: String? = null,
    @SerialName("is_verified") val isVerified: Boolean = false,
    @SerialName("is_sponsor") val isSponsor: Boolean = false,
    @SerialName("is_online") val isOnline: Boolean = false,
    @SerialName("friend_count") val friendCount: Int? = null
)

@Serializable
data class Voter(
    val id: Long = 0,
    val login: String = "",
    val avatar: String? = null,
    @SerialName("badge_url") val badgeUrl: String? = null,
    @SerialName("is_verified") val isVerified: Boolean = false,
    @SerialName("is_sponsor") val isSponsor: Boolean = false,
    @SerialName("is_online") val isOnline: Boolean = false,
    val vote: Int = 0
) {
    fun asProfile() = CommentProfile(id, login, avatar, badgeUrl, isVerified, isSponsor)
}

@Serializable
data class ReleaseComment(
    val id: Long = 0,
    val message: String = "",
    val timestamp: Long = 0,
    @SerialName("likes_count") val likesCount: Int = 0,
    @SerialName("reply_count") val replyCount: Int = 0,
    @SerialName("is_spoiler") val isSpoiler: Boolean = false,
    val profile: CommentProfile? = null,
    val vote: Int = 0,
    @SerialName("vote_count") val voteCount: Int = 0,
    @SerialName("parent_comment_id") val parentCommentId: Long? = null,
    @SerialName("is_reply") val isReply: Boolean = false,
    @SerialName("is_deleted") val isDeleted: Boolean = false,
    @SerialName("is_edited") val isEdited: Boolean = false,
    @SerialName("posted_at_episode") val postedAtEpisode: Int? = null
)

@Serializable
data class CommentAddRequest(
    val message: String,
    val parentCommentId: Long? = null,
    val replyToProfileId: Long? = null,
    val spoiler: Boolean = false
)

@Serializable
data class ScheduleResponse(
    val code: Int = 0,
    val monday: List<AnixRelease> = emptyList(),
    val tuesday: List<AnixRelease> = emptyList(),
    val wednesday: List<AnixRelease> = emptyList(),
    val thursday: List<AnixRelease> = emptyList(),
    val friday: List<AnixRelease> = emptyList(),
    val saturday: List<AnixRelease> = emptyList(),
    val sunday: List<AnixRelease> = emptyList()
)

@Serializable
data class CollectionItem(
    val id: Long = 0,
    val title: String = "",
    val description: String? = null,
    val image: String? = null,
    @SerialName("favorites_count") val favoritesCount: Int = 0,
    @SerialName("releases_count") val releasesCount: Int = 0,
    val creator: CommentProfile? = null,
    @SerialName("release_count") val releaseCount: Int = 0,
    @SerialName("comment_count") val commentCount: Int = 0,
    @SerialName("is_favorite") val isFavorite: Boolean = false,
    @SerialName("is_private") val isPrivate: Boolean = false,
    @SerialName("creation_date") val creationDate: Long = 0,
    @SerialName("last_update_date") val lastUpdateDate: Long = 0
) {
    val count: Int get() = maxOf(releaseCount, releasesCount)
}

@Serializable
data class CollectionApiResponse(
    val code: Int = 0,
    val collection: CollectionItem? = null
)

@Serializable
data class RelatedInfo(
    val id: Long = 0,
    val name: String? = null,
    @SerialName("name_ru") val nameRu: String? = null,
    val description: String? = null,
    @SerialName("release_count") val releaseCount: Int = 0
)
