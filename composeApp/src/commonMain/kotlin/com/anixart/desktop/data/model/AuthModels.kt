package com.anixart.desktop.data.model

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

@Serializable
data class SignInApiResponse(
    val code: Int = 0,
    val profile: ProfileData? = null,
    @SerialName("profileToken") val profileToken: ProfileTokenData? = null
)

@Serializable
data class ProfileTokenData(
    val token: String? = null
)

@Serializable
data class ProfileData(
    val id: Long = 0,
    val login: String? = null,
    val avatar: String? = null,
    val status: String? = null,
    @SerialName("rating_score") val ratingScore: Int = 0,
    @SerialName("watching_count") val watchingCount: Int = 0,
    @SerialName("plan_count") val planCount: Int = 0,
    @SerialName("completed_count") val completedCount: Int = 0,
    @SerialName("hold_on_count") val holdOnCount: Int = 0,
    @SerialName("dropped_count") val droppedCount: Int = 0,
    @SerialName("favorite_count") val favoriteCount: Int = 0
)

@Serializable
data class UserSession(
    val token: String,
    val profileId: Long,
    val login: String,
    val avatar: String? = null,
    val status: String? = null
)

@kotlinx.serialization.Serializable
data class ProfileApiResponse(
    val code: Int = 0,
    val profile: ProfileData? = null
)
