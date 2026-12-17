package com.anixart.desktop.data.parser

import com.anixart.desktop.data.api.AnixartApiClient
import com.anixart.desktop.data.model.ResolvedStream
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

class StreamResolutionException(message: String) : Exception(message)

class StreamResolver(
    private val apiClient: AnixartApiClient
) {
    suspend fun resolveStream(
        releaseId: Long,
        sourceId: Long,
        position: Int,
        voiceoverName: String,
        episodeName: String
    ): ResolvedStream = withContext(Dispatchers.IO) {
        val target = apiClient.getEpisodeTarget(releaseId, sourceId, position)
            ?: throw StreamResolutionException("Сервер Anixart не вернул ссылку на серию (проверьте соединение)")
        val raw = target.url?.takeIf { it.isNotBlank() }
            ?: throw StreamResolutionException("У серии нет ссылки на видео")
        val targetUrl = if (raw.startsWith("//")) "https:$raw" else raw

        val isDirectMedia = Regex("\\.(m3u8|mp4|mkv|webm)(\\?|$)", RegexOption.IGNORE_CASE).containsMatchIn(targetUrl)
        val parser = ParserFactory.create(targetUrl)

        if (parser != null) {
            try {
                parser.parse()
            } catch (e: Exception) {
                println("[StreamResolver] ${parser::class.simpleName} failed: ${e.message}")
            }
        }

        val qualities: Map<String, String> = when {
            parser != null -> parser.qualities
            isDirectMedia -> mapOf("Default" to targetUrl)
            else -> emptyMap()
        }
        println("[StreamResolver] ${ParserFactory.host(targetUrl)} -> ${qualities.keys}")

        val defaultQuality = listOf("1080p", "720p", "480p", "360p", "Default")
            .firstOrNull { qualities.containsKey(it) } ?: qualities.keys.firstOrNull() ?: ""

        ResolvedStream(
            episodeName = episodeName,
            voiceoverName = voiceoverName,
            qualities = qualities,
            defaultQuality = defaultQuality,
            defaultUrl = qualities[defaultQuality] ?: targetUrl,
            sourceId = sourceId,
            position = position,
            embedUrl = if (isDirectMedia) null else targetUrl,
            directQualities = parser?.directQualities ?: emptyMap(),
            referer = parser?.referer?.takeIf { it.isNotEmpty() } ?: targetUrl,
            cookie = parser?.cookie ?: "",
            balancer = parser?.let { it::class.simpleName?.removeSuffix("Parser") } ?: ParserFactory.host(targetUrl)
        )
    }
}
