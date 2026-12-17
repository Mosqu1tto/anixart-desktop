package com.anixart.desktop.data.session

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import java.io.File

enum class PlayerMode { NATIVE, WEB }

@Serializable
data class SettingsData(
    val defaultQuality: String = "1080p",
    val autoNextEpisode: Boolean = true,
    val playerMode: PlayerMode = PlayerMode.NATIVE,
    val volume: Int = 100,
    val playbackSpeed: Float = 1.0f,
    val skipOpeningSeconds: Int = 85,
    val playbackPositions: Map<String, Double> = emptyMap(),
    val myTabFilter: com.anixart.desktop.data.model.FilterRequestBody? = null,
    val rememberTypeSource: Boolean = true,
    val lastTypeSource: Map<String, String> = emptyMap(),
    val downloadQuality: String = "",
    val downloadDir: String? = null,
    val bookmarksDefaultPage: Int = 2,
    val homeDefaultPage: Int = 1,
    val watchedTimeFormat: Int = 0,
    val imageCacheMb: Int = 250,
    val altApiUrl: String? = null,
    val anime4kMode: String = "OFF",
    val myTabName: String = "Моя вкладка",
    val anime4kLevel: String = "BALANCED",
    val qrDeviceName: String = ""
)

object AppSettings {
    private val json = Json { ignoreUnknownKeys = true; prettyPrint = true; encodeDefaults = true }
    private val file = File(AppPaths.dataDir, "settings.json")

    var data by mutableStateOf(load())
        private set

    private fun load(): SettingsData = try {
        if (file.exists()) json.decodeFromString(SettingsData.serializer(), file.readText()) else SettingsData()
    } catch (e: Exception) {
        println("[Settings] load failed: ${e.message}")
        SettingsData()
    }

    @Synchronized
    fun update(transform: (SettingsData) -> SettingsData) {
        data = transform(data)
        try {
            file.writeText(json.encodeToString(SettingsData.serializer(), data))
        } catch (e: Exception) {
            println("[Settings] save failed: ${e.message}")
        }
    }

    fun lastTypeSource(releaseId: Long): Pair<Long, Long>? =
        data.lastTypeSource[releaseId.toString()]?.split(':')?.let { p ->
            val t = p.getOrNull(0)?.toLongOrNull(); val src = p.getOrNull(1)?.toLongOrNull()
            if (t != null && src != null) t to src else null
        }

    fun saveTypeSource(releaseId: Long, typeId: Long, sourceId: Long) {
        if (!data.rememberTypeSource) return
        val v = "$typeId:$sourceId"
        if (data.lastTypeSource[releaseId.toString()] == v) return
        update { s ->
            val m = s.lastTypeSource.toMutableMap().apply { remove(releaseId.toString()); put(releaseId.toString(), v) }
            s.copy(lastTypeSource = if (m.size > 1000) m.entries.toList().takeLast(1000).associate { it.key to it.value } else m)
        }
    }

    fun pickQuality(available: Collection<String>, preferred: String): String? {
        fun h(q: String) = Regex("[0-9]+").find(q)?.value?.toIntOrNull() ?: 0
        val keys = available.distinct()
        if (keys.isEmpty()) return null
        return when (preferred) {
            "max" -> keys.maxByOrNull { h(it) }
            "min" -> keys.minByOrNull { h(it) }
            else -> keys.firstOrNull { it == preferred }
                ?: keys.filter { h(it) <= h(preferred) }.maxByOrNull { h(it) }
                ?: keys.minByOrNull { h(it) }
        }
    }

    private fun key(releaseId: Long, sourceId: Long, position: Int) = "$releaseId:$sourceId:$position"

    fun savedPosition(releaseId: Long, sourceId: Long, position: Int): Double =
        data.playbackPositions[key(releaseId, sourceId, position)] ?: 0.0

    fun savePosition(releaseId: Long, sourceId: Long, position: Int, seconds: Double, duration: Double) {
        val k = key(releaseId, sourceId, position)
        val finished = duration > 0 && seconds > duration * 0.95
        update { s ->
            val map = s.playbackPositions.toMutableMap()
            if (finished || seconds < 5) map.remove(k) else map[k] = seconds
            val trimmed = if (map.size > 500) map.entries.toList().takeLast(500).associate { it.key to it.value } else map
            s.copy(playbackPositions = trimmed)
        }
    }
}
