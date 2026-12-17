package com.anixart.desktop.player

import com.sun.jna.Pointer
import kotlinx.serialization.json.*
import java.io.File
import kotlin.concurrent.thread
import kotlin.math.abs

object Mp4Remuxer {
    private const val READ_TIMEOUT_MS = 10 * 60_000L
    private const val DUMP_TIMEOUT_MS = 10 * 60_000L

    fun remux(source: File, target: File, checkActive: () -> Unit = {}) {
        val lib = LibMpv.instance ?: throw IllegalStateException("libmpv не найден")
        if (target.absoluteFile.parentFile.usableSpace < source.length() * 2 + (200L shl 20)) throw IllegalStateException("мало места на диске")

        val before = open(lib, source, cacheDir = target.absoluteFile.parentFile) { h ->
            val end = waitCached(lib, h, checkActive)
            val info = info(lib, h)
            val done = java.util.concurrent.CountDownLatch(1)
            val watchdog = thread(isDaemon = true, name = "mp4-remux-watchdog") {
                if (!done.await(DUMP_TIMEOUT_MS, java.util.concurrent.TimeUnit.MILLISECONDS)) lib.mpv_command(h, arrayOf("quit", null))
            }
            val rc = try {
                lib.mpv_command(h, arrayOf("dump-cache", "0", end.toString(), target.absolutePath, null))
            } finally {
                done.countDown()
                watchdog.join()
            }
            if (rc < 0) throw IllegalStateException("dump-cache: код $rc")
            info
        }
        val after = open(lib, target, cacheDir = null) { h -> info(lib, h) }
        if (after.tracks != before.tracks) throw IllegalStateException("дорожки не совпали: ${before.tracks} и ${after.tracks}")
        if (abs(after.duration - before.duration) > 2.0) throw IllegalStateException("длительность не совпала: ${before.duration} и ${after.duration}")
        if (target.length() < source.length() / 2) throw IllegalStateException("файл слишком мал")
    }

    private data class Info(val duration: Double, val tracks: List<String>)

    private fun <T> open(lib: LibMpv, file: File, cacheDir: File?, block: (Pointer) -> T): T {
        val h = lib.mpv_create() ?: throw IllegalStateException("libmpv не запустился")
        try {
            val options = mutableMapOf("vo" to "null", "ao" to "null", "pause" to "yes", "hwdec" to "no", "config" to "no", "sub-auto" to "no", "audio-file-auto" to "no")
            if (cacheDir != null) options += mapOf(
                "cache" to "yes", "cache-secs" to "360000", "demuxer-readahead-secs" to "360000",
                "demuxer-max-bytes" to "8GiB", "cache-on-disk" to "yes", "demuxer-cache-dir" to cacheDir.absolutePath
            )
            options.forEach { (k, v) -> lib.mpv_set_option_string(h, k, v) }
            if (lib.mpv_initialize(h) < 0) throw IllegalStateException("libmpv не запустился")
            lib.mpv_command(h, arrayOf("loadfile", file.absolutePath, null))
            val started = System.currentTimeMillis()
            while (duration(lib, h) <= 0.0) {
                val waited = System.currentTimeMillis() - started
                if (waited > 30_000 || (waited > 1000 && string(lib, h, "idle-active") == "yes")) throw IllegalStateException("файл не открылся: ${file.name}")
                Thread.sleep(50)
            }
            return block(h)
        } finally {
            lib.mpv_terminate_destroy(h)
        }
    }

    private fun waitCached(lib: LibMpv, h: Pointer, checkActive: () -> Unit): Double {
        val deadline = System.currentTimeMillis() + READ_TIMEOUT_MS
        while (System.currentTimeMillis() < deadline) {
            checkActive()
            val state = string(lib, h, "demuxer-cache-state")?.let { runCatching { Json.parseToJsonElement(it).jsonObject }.getOrNull() }
            if (state?.get("eof-cached")?.jsonPrimitive?.booleanOrNull == true) {
                val ranges = state["seekable-ranges"]?.jsonArray.orEmpty()
                if (state["bof-cached"]?.jsonPrimitive?.booleanOrNull != true || ranges.size != 1) throw IllegalStateException("файл прочитан не целиком")
                return ranges[0].jsonObject["end"]!!.jsonPrimitive.double
            }
            Thread.sleep(100)
        }
        throw IllegalStateException("файл читается слишком долго")
    }

    private fun duration(lib: LibMpv, h: Pointer) = string(lib, h, "duration")?.toDoubleOrNull() ?: 0.0

    private fun info(lib: LibMpv, h: Pointer): Info {
        val count = string(lib, h, "track-list/count")?.toIntOrNull() ?: 0
        val tracks = (0 until count).mapNotNull { i ->
            val type = string(lib, h, "track-list/$i/type")
            if (type == "video" || type == "audio") "$type:${string(lib, h, "track-list/$i/codec")}" else null
        }.sorted()
        if (tracks.none { it.startsWith("video") }) throw IllegalStateException("в файле нет видео")
        return Info(duration(lib, h), tracks)
    }

    private fun string(lib: LibMpv, h: Pointer, name: String): String? {
        val p = lib.mpv_get_property_string(h, name) ?: return null
        return try { p.getString(0, "UTF-8") } finally { lib.mpv_free(p) }
    }
}
