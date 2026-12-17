package com.anixart.desktop.player

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.sun.jna.*
import java.awt.Canvas
import java.io.File
import java.util.concurrent.atomic.AtomicBoolean

@Structure.FieldOrder("event_id", "error", "reply_userdata", "data")
open class MpvEvent : Structure() {
    @JvmField var event_id: Int = 0
    @JvmField var error: Int = 0
    @JvmField var reply_userdata: Long = 0
    @JvmField var data: Pointer? = null
}

@Structure.FieldOrder("reason", "error", "playlist_entry_id", "playlist_insert_id", "playlist_insert_num_entries")
open class MpvEventEndFile : Structure() {
    @JvmField var reason: Int = 0
    @JvmField var error: Int = 0
    @JvmField var playlist_entry_id: Long = 0
    @JvmField var playlist_insert_id: Long = 0
    @JvmField var playlist_insert_num_entries: Int = 0
}

@Structure.FieldOrder("prefix", "level", "text", "log_level")
open class MpvEventLogMessage : Structure() {
    @JvmField var prefix: String? = null
    @JvmField var level: String? = null
    @JvmField var text: String? = null
    @JvmField var log_level: Int = 0
}

interface LibMpv : Library {
    fun mpv_create(): Pointer?
    fun mpv_initialize(ctx: Pointer): Int
    fun mpv_terminate_destroy(ctx: Pointer)
    fun mpv_set_option_string(ctx: Pointer, name: String, data: String): Int
    fun mpv_set_property_string(ctx: Pointer, name: String, data: String): Int
    fun mpv_get_property(ctx: Pointer, name: String, format: Int, data: Pointer): Int
    fun mpv_command(ctx: Pointer, args: Array<String?>): Int
    fun mpv_request_log_messages(ctx: Pointer, min_level: String): Int
    fun mpv_wait_event(ctx: Pointer, timeout: Double): MpvEvent?
    fun mpv_get_property_string(ctx: Pointer, name: String): Pointer?
    fun mpv_free(data: Pointer)

    companion object {
        const val MPV_FORMAT_FLAG = 3
        const val MPV_FORMAT_INT64 = 4
        const val MPV_FORMAT_DOUBLE = 5

        const val MPV_EVENT_LOG_MESSAGE = 2
        const val MPV_EVENT_START_FILE = 6
        const val MPV_EVENT_END_FILE = 7
        const val MPV_EVENT_FILE_LOADED = 8

        val instance: LibMpv? by lazy {
            val candidates = listOfNotNull(
                System.getProperty("compose.application.resources.dir")?.let { File(it, "libmpv-2.dll") },
                File("mpv-x64/libmpv-2.dll"),
                File("../mpv-x64/libmpv-2.dll")
            )
            val dll = candidates.firstOrNull { it.exists() }
            if (dll != null) {
                println("[MPV] Loading libmpv from: ${dll.absolutePath}")
                try {
                    Native.load(dll.absolutePath, LibMpv::class.java)
                } catch (t: Throwable) {
                    println("[MPV] Failed to load libmpv: ${t.message}")
                    null
                }
            } else {
                println("[MPV] libmpv-2.dll not found in mpv-x64/")
                null
            }
        }
    }
}

class MpvController {
    private val mpv: LibMpv? = LibMpv.instance
    private var handle: Pointer? = null

    var isPlaying by mutableStateOf(false)
        private set
    var isBuffering by mutableStateOf(true)
        private set
    var hasStarted by mutableStateOf(false)
        private set
    var positionSec by mutableStateOf(0.0)
        private set
    var durationSec by mutableStateOf(0.0)
        private set
    var isAvailable by mutableStateOf(mpv != null)
        private set
    var lastError by mutableStateOf<String?>(null)
        private set
    var cachedSec by mutableStateOf(0.0)
        private set

    @Volatile private var anime4kChain: List<String> = emptyList()
    @Volatile private var anime4kDirty = false
    @Volatile private var anime4kApplied = false
    @Volatile private var anime4kFailed: String? = null
    var anime4kStatus by mutableStateOf<String?>(null)
        private set

    @Volatile
    private var eofNotified = false

    @Volatile
    var onEndOfFile: (() -> Unit)? = null

    private val released = AtomicBoolean(false)
    private val initialized = AtomicBoolean(false)
    private var eventThread: Thread? = null
    private var statusThread: Thread? = null
    private var pendingUrl: String? = null
    private var pendingStartSec: Double = 0.0

    @Synchronized
    fun attachCanvas(canvas: Canvas) {
        if (initialized.get() || released.get()) return
        val lib = mpv ?: return
        val wid = try {
            Native.getComponentID(canvas)
        } catch (t: Throwable) {
            println("[MPV] Failed to get canvas HWND: ${t.message}")
            return
        }
        if (wid <= 0L) return

        val h = lib.mpv_create() ?: return
        handle = h

        fun setOpt(name: String, value: String) {
            val res = lib.mpv_set_option_string(h, name, value)
            if (res < 0) {
                println("[MPV] Option '$name=$value' rejected with code $res")
            }
        }

        setOpt("wid", wid.toString())
        setOpt("vo", "gpu")
        setOpt("gpu-api", "d3d11")
        setOpt("hwdec", "auto-safe")
        setOpt("keep-open", "yes")
        setOpt("cache", "yes")
        setOpt("cache-pause", "yes")
        setOpt("cache-pause-initial", "yes")
        setOpt("cache-pause-wait", "2")
        setOpt("demuxer-max-bytes", "400MiB")
        setOpt("demuxer-max-back-bytes", "100MiB")
        setOpt("demuxer-readahead-secs", "600")
        setOpt("cache-secs", "600")
        setOpt("network-timeout", "20")
        setOpt("user-agent", com.anixart.desktop.data.model.ResolvedStream.PLAYER_USER_AGENT)
        setOpt("stream-lavf-o", "reconnect=1,reconnect_streamed=1,reconnect_on_network_error=1,reconnect_delay_max=8")
        setOpt("demuxer-lavf-o", "http_persistent=1,max_reload=10,seg_max_retry=5")
        setOpt("tls-verify", "no")
        setOpt("ytdl", "no")
        setOpt("input-default-bindings", "no")
        setOpt("input-vo-keyboard", "no")
        setOpt("osc", "no")
        setOpt("cursor-autohide", "3000")

        lib.mpv_request_log_messages(h, "warn")

        val rc = lib.mpv_initialize(h)
        if (rc < 0) {
            println("[MPV] mpv_initialize failed: $rc")
            lib.mpv_terminate_destroy(h)
            handle = null
            isAvailable = false
            return
        }

        initialized.set(true)
        isAvailable = true
        println("[MPV] GPU D3D11VA initialized on HWND=$wid")

        startEventLoop()
        startStatusLoop()

        pendingUrl?.let { url ->
            val start = pendingStartSec
            pendingUrl = null
            play(url, start, pendingReferer, pendingCookie, pendingUserAgent)
        }
    }

    private fun startEventLoop() {
        eventThread = Thread {
            val lib = mpv ?: return@Thread
            val h = handle ?: return@Thread
            while (!released.get()) {
                val ev = lib.mpv_wait_event(h, 0.25) ?: continue
                when (ev.event_id) {
                    LibMpv.MPV_EVENT_LOG_MESSAGE -> {
                        ev.data?.let { ptr ->
                            val msg = Structure.newInstance(MpvEventLogMessage::class.java, ptr)
                            msg.read()
                            println("[${System.currentTimeMillis()}] [MPV:${msg.prefix}/${msg.level}] ${msg.text?.trim()}")
                            if (anime4kApplied && msg.level in setOf("error", "fatal") && isShaderError(msg.prefix, msg.text)) {
                                anime4kFailed = msg.text?.trim()
                            }
                        }
                    }
                    LibMpv.MPV_EVENT_START_FILE -> isBuffering = true
                    LibMpv.MPV_EVENT_FILE_LOADED -> {
                        isBuffering = false
                        hasStarted = true
                        if (anime4kChain.isNotEmpty() || anime4kApplied) anime4kDirty = true
                    }
                    LibMpv.MPV_EVENT_END_FILE -> {
                        isBuffering = false
                        val reason = ev.data?.let { ptr ->
                            Structure.newInstance(MpvEventEndFile::class.java, ptr).also { it.read() }
                        }
                        when (reason?.reason) {
                            0 -> if (!eofNotified) { eofNotified = true; onEndOfFile?.invoke() }
                            4 -> lastError = "Не удалось загрузить видео (код ${reason.error})"
                        }
                    }
                }
            }
        }.apply {
            isDaemon = true
            name = "mpv-event-thread"
            start()
        }
    }

    private fun startStatusLoop() {
        statusThread = Thread {
            val lib = mpv ?: return@Thread
            val doubleMem = Memory(8)
            val flagMem = Memory(4)
            val longMem = Memory(8)

            while (!released.get()) {
                try {
                    Thread.sleep(250)
                    val h = handle ?: break
                    if (lib.mpv_get_property(h, "time-pos", LibMpv.MPV_FORMAT_DOUBLE, doubleMem) == 0) {
                        positionSec = doubleMem.getDouble(0)
                    }
                    if (lib.mpv_get_property(h, "duration", LibMpv.MPV_FORMAT_DOUBLE, doubleMem) == 0) {
                        durationSec = doubleMem.getDouble(0)
                    }
                    if (lib.mpv_get_property(h, "pause", LibMpv.MPV_FORMAT_FLAG, flagMem) == 0) {
                        isPlaying = flagMem.getInt(0) == 0
                    }
                    if (lib.mpv_get_property(h, "eof-reached", LibMpv.MPV_FORMAT_FLAG, flagMem) == 0) {
                        val eof = flagMem.getInt(0) != 0
                        if (eof && hasStarted && !eofNotified) {
                            eofNotified = true
                            onEndOfFile?.invoke()
                        }
                    }
                    if (lib.mpv_get_property(h, "demuxer-cache-duration", LibMpv.MPV_FORMAT_DOUBLE, doubleMem) == 0) {
                        cachedSec = doubleMem.getDouble(0)
                    }
                    if (lib.mpv_get_property(h, "paused-for-cache", LibMpv.MPV_FORMAT_FLAG, flagMem) == 0) {
                        isBuffering = flagMem.getInt(0) != 0
                    }
                    anime4kFailed?.let { reason ->
                        anime4kFailed = null
                        clearShaders(lib, h)
                        anime4kChain = emptyList()
                        anime4kDirty = false
                        anime4kStatus = "Видеокарта не справилась с шейдерами — улучшение выключено"
                        println("[Anime4K] disabled after shader error: $reason")
                    }
                    if (anime4kDirty) applyAnime4K(lib, h, longMem)
                } catch (_: InterruptedException) {
                    break
                } catch (_: Throwable) {
                }
            }
        }.apply {
            isDaemon = true
            name = "mpv-status-thread"
            start()
        }
    }

    private fun isShaderError(prefix: String?, text: String?): Boolean {
        val p = prefix.orEmpty()
        val t = text.orEmpty().lowercase()
        if (!p.startsWith("vo") && !p.contains("gpu") && !p.contains("d3d11") && !p.contains("spirv")) return false
        return listOf("shader", "glsl", "hook", "spirv", "compile", "user_shader", "failed").any { it in t }
    }

    private fun clearShaders(lib: LibMpv, h: Pointer) {
        lib.mpv_command(h, arrayOf("change-list", "glsl-shaders", "clr", "", null))
        anime4kApplied = false
    }

    private fun applyAnime4K(lib: LibMpv, h: Pointer, mem: Memory) {
        val chain = anime4kChain
        if (chain.isEmpty()) {
            if (anime4kApplied) clearShaders(lib, h)
            anime4kDirty = false
            anime4kStatus = null
            return
        }
        val w = if (lib.mpv_get_property(h, "video-params/w", LibMpv.MPV_FORMAT_INT64, mem) == 0) mem.getLong(0) else 0L
        val hgt = if (lib.mpv_get_property(h, "video-params/h", LibMpv.MPV_FORMAT_INT64, mem) == 0) mem.getLong(0) else 0L
        if (w <= 0 || hgt <= 0) return
        anime4kDirty = false
        if (w >= 3840 || hgt >= 2160) {
            if (anime4kApplied) clearShaders(lib, h)
            anime4kStatus = "Видео уже 4K — улучшение не требуется"
            return
        }
        if (!Anime4K.ensureExtracted()) {
            anime4kStatus = "Не удалось подготовить шейдеры"
            return
        }
        val sep = if (File.pathSeparatorChar == ';') ";" else ":"
        val rc = lib.mpv_set_property_string(h, "glsl-shaders", chain.joinToString(sep))
        if (rc < 0) {
            clearShaders(lib, h)
            anime4kStatus = "mpv отклонил шейдеры (код $rc)"
            println("[Anime4K] glsl-shaders rejected: $rc")
        } else {
            anime4kApplied = true
            anime4kStatus = null
            println("[Anime4K] applied ${chain.size} shaders for ${w}x$hgt")
        }
    }

    fun setAnime4K(mode: Anime4K.Mode, level: Anime4K.Level) {
        anime4kChain = Anime4K.chain(mode, level)
        anime4kFailed = null
        anime4kStatus = null
        anime4kDirty = true
    }

    private var pendingReferer: String = ""
    private var pendingCookie: String = ""
    private var pendingUserAgent: String = ""

    fun play(
        url: String,
        startSeconds: Double = 0.0,
        referer: String = "",
        cookie: String = "",
        userAgent: String = ""
    ) {
        if (!initialized.get()) {
            pendingUrl = url
            pendingStartSec = startSeconds
            pendingReferer = referer
            pendingCookie = cookie
            pendingUserAgent = userAgent
            return
        }
        val lib = mpv ?: return
        val h = handle ?: return
        println("[MPV] Playing direct: $url (start=${startSeconds.toInt()}s, referer=$referer)")
        lastError = null
        eofNotified = false
        isBuffering = true
        hasStarted = false
        positionSec = 0.0
        durationSec = 0.0
        val headers = buildList {
            if (referer.isNotEmpty()) add("Referer: $referer")
            if (cookie.isNotEmpty()) add("Cookie: $cookie")
        }
        lib.mpv_set_property_string(h, "http-header-fields", headers.joinToString(",") { "%${it.toByteArray().size}%$it" })
        if (userAgent.isNotEmpty()) lib.mpv_set_property_string(h, "user-agent", userAgent)
        if (startSeconds > 0.5) {
            lib.mpv_set_property_string(h, "start", "+${startSeconds.toInt()}")
        } else {
            lib.mpv_set_property_string(h, "start", "none")
        }
        lib.mpv_command(h, arrayOf("loadfile", url, "replace", null))
        lib.mpv_set_property_string(h, "pause", "no")
        isPlaying = true
    }

    fun togglePause() {
        val lib = mpv ?: return
        val h = handle ?: return
        lib.mpv_command(h, arrayOf("cycle", "pause", null))
    }

    fun seekToFraction(fraction: Float) {
        val lib = mpv ?: return
        val h = handle ?: return
        if (durationSec <= 0.0) return
        val target = (fraction.coerceIn(0f, 1f) * durationSec)
        lib.mpv_command(h, arrayOf("seek", target.toString(), "absolute", null))
    }

    fun seekRelative(seconds: Double) {
        val lib = mpv ?: return
        val h = handle ?: return
        lib.mpv_command(h, arrayOf("seek", seconds.toString(), "relative", null))
    }

    fun setVolume(vol: Int) {
        val lib = mpv ?: return
        val h = handle ?: return
        lib.mpv_set_property_string(h, "volume", vol.coerceIn(0, 150).toString())
    }

    fun setMute(muted: Boolean) {
        val lib = mpv ?: return
        val h = handle ?: return
        lib.mpv_set_property_string(h, "mute", if (muted) "yes" else "no")
    }

    fun setSpeed(speed: Float) {
        val lib = mpv ?: return
        val h = handle ?: return
        lib.mpv_set_property_string(h, "speed", speed.toString())
    }

    fun setKeepAspect(keep: Boolean, panscan: Double) {
        val lib = mpv ?: return
        val h = handle ?: return
        lib.mpv_set_property_string(h, "keepaspect", if (keep) "yes" else "no")
        lib.mpv_set_property_string(h, "panscan", panscan.toString())
    }

    fun stop() {
        val lib = mpv ?: return
        val h = handle ?: return
        lib.mpv_command(h, arrayOf("stop", null))
    }

    fun propertyString(name: String): String? {
        val lib = mpv ?: return null
        val h = handle ?: return null
        val p = lib.mpv_get_property_string(h, name) ?: return null
        return try { p.getString(0, "UTF-8") } finally { lib.mpv_free(p) }
    }

    fun command(vararg args: String): Int {
        val lib = mpv ?: return -1
        val h = handle ?: return -1
        return lib.mpv_command(h, arrayOf(*args, null))
    }

    fun setPaused(paused: Boolean) {
        val lib = mpv ?: return
        val h = handle ?: return
        lib.mpv_set_property_string(h, "pause", if (paused) "yes" else "no")
    }

    fun release() {
        if (!released.compareAndSet(false, true)) return
        onEndOfFile = null
        eventThread?.interrupt()
        statusThread?.interrupt()
        runCatching { eventThread?.join(1500) }
        runCatching { statusThread?.join(1500) }
        val lib = mpv ?: return
        val h = handle
        handle = null
        h?.let { lib.mpv_terminate_destroy(it) }
    }
}
