package com.anixart.desktop.data.model

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

@Serializable
data class TypesApiResponse(
    val code: Int = 0,
    val types: List<VoiceoverType> = emptyList()
)

@Serializable
data class VoiceoverType(
    val id: Long,
    val name: String,
    val icon: String? = null,
    @SerialName("episodes_count") val episodesCount: Int = 0,
    @SerialName("is_sub") val isSub: Boolean = false
)

@Serializable
data class SourcesApiResponse(
    val code: Int = 0,
    val sources: List<VoiceoverSource> = emptyList()
)

@Serializable
data class VoiceoverSource(
    val id: Long,
    val name: String,
    @SerialName("episodes_count") val episodesCount: Int = 0
)

@Serializable
data class EpisodesApiResponse(
    val code: Int = 0,
    val episodes: List<EpisodeItem> = emptyList()
)

@Serializable
data class EpisodeItem(
    val position: Int,
    val name: String,
    val url: String? = null,
    val sourceId: Long? = null,
    val releaseId: Long? = null,
    @SerialName("is_filler") val isFiller: Boolean = false
)

@Serializable
data class EpisodeTargetApiResponse(
    val code: Int = 0,
    val episode: EpisodeTargetData? = null
)

@Serializable
data class EpisodeTargetData(
    val position: Int,
    val name: String,
    val url: String? = null,
    val sourceId: Long? = null,
    val releaseId: Long? = null
)

@Serializable
data class WatchedSource(
    @SerialName("release_id") val releaseId: Long = 0,
    @SerialName("source_id") val sourceId: Long = 0,
    val positions: List<Int> = emptyList()
)

@Serializable
data class EpisodeWatchedResponse(
    val code: Int = 0,
    val sources: List<WatchedSource> = emptyList()
)

data class ResolvedStream(
    val episodeName: String,
    val voiceoverName: String,
    val qualities: Map<String, String>,
    val defaultQuality: String,
    val defaultUrl: String,
    val sourceId: Long = 0,
    val position: Int = 0,
    val embedUrl: String? = null,
    val directQualities: Map<String, String> = emptyMap(),
    val referer: String = "",
    val cookie: String = "",
    val userAgent: String = PLAYER_USER_AGENT,
    val balancer: String = ""
) {
    val canPlayNative: Boolean get() = qualities.isNotEmpty()

    companion object {
        const val PLAYER_USER_AGENT =
            "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/96.0.4664.45 Safari/537.36"
    }
}
