package com.anixart.desktop.player

import java.io.File

object Anime4K {
    enum class Mode(val title: String, val description: String) {
        OFF("Выкл", "Без улучшения изображения"),
        A("Чёткость", "Делает картинку чётче, хорошо подходит для 720p"),
        B("Баланс", "Рекомендуется для 720p: лучше качество без лишней резкости"),
        C("Очистка", "Сглаживает шум и «мыло», полезно для 480p и 720p"),
        A_PLUS("Чёткость+", "Ещё чётче, но сильнее нагружает видеокарту"),
        B_PLUS("Баланс+", "Сильнее улучшает без лишней резкости, нагрузка выше"),
        C_PLUS("Восстановление", "Очищает мыльное 480p и добавляет чёткость, нагрузка выше")
    }

    enum class Level(val title: String, val description: String, val suffix: String) {
        FAST("Легко", "Меньше нагрузка, подойдёт почти любой видеокарте", "S"),
        BALANCED("Оптимально", "Лучшее качество при умеренной нагрузке", "M"),
        HIGH("Максимум", "Максимальная обработка, нужна мощная видеокарта", "L")
    }

    private val FILES = listOf(
        "Anime4K_AutoDownscalePre_x2.glsl", "Anime4K_Clamp_Highlights.glsl",
        "Anime4K_Restore_CNN_S.glsl", "Anime4K_Restore_CNN_M.glsl", "Anime4K_Restore_CNN_L.glsl",
        "Anime4K_Restore_CNN_Soft_S.glsl", "Anime4K_Restore_CNN_Soft_M.glsl", "Anime4K_Restore_CNN_Soft_L.glsl",
        "Anime4K_Upscale_CNN_x2_S.glsl", "Anime4K_Upscale_CNN_x2_M.glsl", "Anime4K_Upscale_CNN_x2_L.glsl",
        "Anime4K_Upscale_Denoise_CNN_x2_S.glsl", "Anime4K_Upscale_Denoise_CNN_x2_M.glsl", "Anime4K_Upscale_Denoise_CNN_x2_L.glsl"
    )

    private val shaderDir = File(com.anixart.desktop.data.session.AppPaths.dataDir, "shaders")
    @Volatile private var extracted = false

    fun mode(name: String): Mode = Mode.entries.firstOrNull { it.name == name } ?: Mode.OFF
    fun level(name: String): Level = Level.entries.firstOrNull { it.name == name } ?: Level.BALANCED

    @Synchronized
    fun ensureExtracted(): Boolean {
        if (extracted) return true
        return try {
            shaderDir.mkdirs()
            val loader = Anime4K::class.java.classLoader
            for (name in FILES) {
                val bytes = loader.getResourceAsStream("shaders/$name")?.use { it.readBytes() } ?: return false
                val target = File(shaderDir, name)
                if (!target.isFile || target.length() != bytes.size.toLong()) target.writeBytes(bytes)
            }
            extracted = true
            true
        } catch (e: Exception) {
            println("[Anime4K] extract failed: ${e.message}")
            false
        }
    }

    fun chain(mode: Mode, level: Level): List<String> {
        if (mode == Mode.OFF) return emptyList()
        val s = level.suffix
        val restore = "Anime4K_Restore_CNN_$s.glsl"
        val restoreSoft = "Anime4K_Restore_CNN_Soft_$s.glsl"
        val upscale = "Anime4K_Upscale_CNN_x2_$s.glsl"
        val upscaleDenoise = "Anime4K_Upscale_Denoise_CNN_x2_$s.glsl"
        val downscale = "Anime4K_AutoDownscalePre_x2.glsl"
        val names = listOf("Anime4K_Clamp_Highlights.glsl") + when (mode) {
            Mode.A -> listOf(restore, upscale, downscale, upscale)
            Mode.B -> listOf(restoreSoft, upscale, downscale, upscale)
            Mode.C -> listOf(upscaleDenoise, downscale, upscale)
            Mode.A_PLUS -> listOf(restore, upscale, downscale, restore, upscale)
            Mode.B_PLUS -> listOf(restoreSoft, upscale, downscale, restoreSoft, upscale)
            Mode.C_PLUS -> listOf(upscaleDenoise, downscale, restore, upscale)
            Mode.OFF -> emptyList()
        }
        return names.map { File(shaderDir, it).absolutePath }
    }
}
