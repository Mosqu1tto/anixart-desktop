package com.anixart.desktop.data.download

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.anixart.desktop.data.model.ResolvedStream
import com.anixart.desktop.data.parser.StreamResolver
import kotlinx.coroutines.*
import kotlinx.serialization.Serializable
import kotlinx.serialization.builtins.ListSerializer
import kotlinx.serialization.json.Json
import java.io.File
import java.io.InputStream
import java.io.RandomAccessFile
import java.net.URI
import java.net.http.HttpClient
import java.net.http.HttpRequest
import java.net.http.HttpResponse
import java.time.Duration
import javax.crypto.Cipher
import javax.crypto.spec.IvParameterSpec
import javax.crypto.spec.SecretKeySpec

enum class DownloadStatus { QUEUED, DOWNLOADING, PAUSED, COMPLETED, FAILED }

@Serializable
data class EpisodeDownload(
    val releaseId: Long,
    val releaseTitle: String,
    val releaseImage: String? = null,
    val typeId: Long = 0,
    val typeName: String = "",
    val sourceId: Long,
    val sourceName: String = "",
    val position: Int,
    val episodeName: String,
    val requestedQuality: String = "1080p",
    val quality: String = "",
    val format: Int = 0,
    val status: DownloadStatus = DownloadStatus.QUEUED,
    val error: String? = null,
    val filePath: String = "",
    val downloadedBytes: Long = 0,
    val totalBytes: Long = 0,
    val segmentIndex: Int = 0,
    val segmentCount: Int = 0,
    val committedBytes: Long = 0,
    val addedDate: Long = System.currentTimeMillis(),
    val completedDate: Long = 0
) {
    val id: String get() = key(releaseId, sourceId, position)

    val progress: Float
        get() = when {
            status == DownloadStatus.COMPLETED -> 1f
            format == 1 && segmentCount > 0 -> segmentIndex.toFloat() / segmentCount
            totalBytes > 0 -> (downloadedBytes.toFloat() / totalBytes).coerceIn(0f, 1f)
            else -> 0f
        }

    companion object {
        fun key(releaseId: Long, sourceId: Long, position: Int) = "$releaseId:$sourceId:$position"
    }
}

object DownloadManager {
    private val json = Json { ignoreUnknownKeys = true; prettyPrint = true; encodeDefaults = true }
    private val dataDir = com.anixart.desktop.data.session.AppPaths.dataDir
    private val storeFile = File(dataDir, "downloads.json")

    val standardDirectory: File by lazy {
        val videos = File(System.getProperty("user.home"), "Videos")
        File(if (videos.isDirectory) videos else File(System.getProperty("user.home")), "Anixart")
    }

    val defaultDirectory: File
        get() = com.anixart.desktop.data.session.AppSettings.data.downloadDir?.let { File(it) } ?: standardDirectory

    fun removeAll() = tasks.forEach { remove(it.id) }

    var tasks by mutableStateOf(load())
        private set

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private var resolver: StreamResolver? = null
    private var activeId: String? = null
    private var activeJob: Job? = null
    private var lastSave = 0L

    private val http: HttpClient = HttpClient.newBuilder()
        .followRedirects(HttpClient.Redirect.NORMAL)
        .connectTimeout(Duration.ofSeconds(20))
        .build()

    @Synchronized
    fun init(streamResolver: StreamResolver) {
        if (resolver != null) return
        resolver = streamResolver
        mutate { list -> list.map { if (it.status == DownloadStatus.DOWNLOADING) it.copy(status = DownloadStatus.QUEUED) else it } }
        deleteLeftovers()
        pump()
    }

    fun find(releaseId: Long, sourceId: Long, position: Int): EpisodeDownload? =
        tasks.firstOrNull { it.id == EpisodeDownload.key(releaseId, sourceId, position) }

    fun completedFile(releaseId: Long, sourceId: Long, position: Int): File? =
        find(releaseId, sourceId, position)?.takeIf { it.status == DownloadStatus.COMPLETED }
            ?.let { File(it.filePath) }?.takeIf { it.isFile }

    fun localStream(releaseId: Long, sourceId: Long, position: Int): ResolvedStream? {
        val task = find(releaseId, sourceId, position) ?: return null
        val file = completedFile(releaseId, sourceId, position) ?: return null
        val q = task.quality.ifBlank { "Файл" }
        return ResolvedStream(
            episodeName = task.episodeName,
            voiceoverName = task.typeName,
            qualities = mapOf(q to file.absolutePath),
            defaultQuality = q,
            defaultUrl = file.absolutePath,
            sourceId = task.sourceId,
            position = task.position,
            balancer = "local"
        )
    }

    fun enqueue(
        releaseId: Long, releaseTitle: String, releaseImage: String?,
        typeId: Long, typeName: String, sourceId: Long, sourceName: String,
        position: Int, episodeName: String, quality: String
    ) {
        val key = EpisodeDownload.key(releaseId, sourceId, position)
        val existing = tasks.firstOrNull { it.id == key }
        if (existing != null) {
            if (existing.status == DownloadStatus.FAILED || existing.status == DownloadStatus.PAUSED) resume(key)
            return
        }
        mutate {
            it + EpisodeDownload(
                releaseId = releaseId, releaseTitle = releaseTitle, releaseImage = releaseImage,
                typeId = typeId, typeName = typeName, sourceId = sourceId, sourceName = sourceName,
                position = position, episodeName = episodeName, requestedQuality = quality
            )
        }
        pump()
    }

    fun pause(id: String) {
        synchronized(this) {
            if (activeId == id) activeJob?.cancel()
        }
        update(id) { if (it.status == DownloadStatus.QUEUED || it.status == DownloadStatus.DOWNLOADING) it.copy(status = DownloadStatus.PAUSED) else it }
        pump()
    }

    fun resume(id: String) {
        update(id) { if (it.status != DownloadStatus.COMPLETED) it.copy(status = DownloadStatus.QUEUED, error = null) else it }
        pump()
    }

    fun pauseAll() = tasks.filter { it.status == DownloadStatus.QUEUED || it.status == DownloadStatus.DOWNLOADING }.forEach { pause(it.id) }
    fun resumeAll() = tasks.filter { it.status == DownloadStatus.PAUSED || it.status == DownloadStatus.FAILED }.forEach { resume(it.id) }

    fun remove(id: String) {
        val task = tasks.firstOrNull { it.id == id } ?: return
        val running = synchronized(this) { if (activeId == id) activeJob?.also { it.cancel() } else null }
        mutate { list -> list.filter { it.id != id } }
        scope.launch {
            running?.join()
            if (task.filePath.isNotBlank()) {
                File(task.filePath).delete()
                File(task.filePath + ".part").delete()
                if (task.filePath.endsWith(".ts")) File(task.filePath.removeSuffix(".ts") + ".mp4").delete()
                File(task.filePath).parentFile?.takeIf { it.isDirectory && it.list()?.isEmpty() == true }?.delete()
            }
        }
        pump()
    }

    fun removeRelease(releaseId: Long) = tasks.filter { it.releaseId == releaseId }.forEach { remove(it.id) }

    @Synchronized
    private fun pump() {
        if (resolver == null || activeJob?.isActive == true) return
        val toConvert = tasks.firstOrNull { it.isConvertible && it.id !in convertFailed }
        val next = toConvert ?: tasks.filter { it.status == DownloadStatus.QUEUED }.minByOrNull { it.addedDate } ?: return
        activeId = next.id
        activeJob = scope.launch {
            try {
                if (toConvert != null) convertToMp4(next) else run(next.id)
            } catch (e: CancellationException) {
            } catch (e: Exception) {
                println("[Downloads] ${next.id} failed: ${e.message}")
                update(next.id) { it.copy(status = DownloadStatus.FAILED, error = e.message ?: e.javaClass.simpleName) }
            } finally {
                val self = coroutineContext[Job]
                synchronized(this@DownloadManager) { if (activeJob === self) { activeId = null; activeJob = null } }
                save(force = true)
                pump()
            }
        }
    }

    private suspend fun run(id: String) {
        val task0 = tasks.firstOrNull { it.id == id } ?: return
        update(id) { it.copy(status = DownloadStatus.DOWNLOADING, error = null) }
        val stream = resolver!!.resolveStream(task0.releaseId, task0.sourceId, task0.position, task0.typeName, task0.episodeName)
        if (!stream.canPlayNative && stream.directQualities.isEmpty()) {
            throw IllegalStateException("Этот плеер (${stream.balancer.ifBlank { "балансер" }}) не поддерживает скачивание")
        }
        val quality = com.anixart.desktop.data.session.AppSettings.pickQuality(stream.directQualities.keys + stream.qualities.keys, task0.requestedQuality)
            ?: throw IllegalStateException("Нет доступных качеств")
        val mp4Url = stream.directQualities[quality]
        val hlsUrl = stream.qualities[quality]
        val headers = buildMap {
            put("User-Agent", stream.userAgent)
            if (stream.referer.isNotBlank()) put("Referer", stream.referer)
            if (stream.cookie.isNotBlank()) put("Cookie", stream.cookie)
        }

        val preferMp4 = hlsUrl == null || (task0.format == 0 && task0.downloadedBytes > 0 && mp4Url != null)
        if (!preferMp4) {
            val file = targetFile(task0, quality, "ts")
            val sameFile = task0.format == 1 && task0.filePath == file.absolutePath
            update(id) {
                if (sameFile) it.copy(quality = quality) else
                    it.copy(quality = quality, format = 1, filePath = file.absolutePath, segmentIndex = 0, committedBytes = 0, downloadedBytes = 0)
            }
            try {
                downloadHls(id, hlsUrl!!, headers, file)
                return
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                if (mp4Url == null) throw e
                println("[Downloads] HLS failed (${e.message}), switching to MP4")
                File(file.absolutePath + ".part").delete()
                update(id) { it.copy(segmentIndex = 0, segmentCount = 0, committedBytes = 0, downloadedBytes = 0, totalBytes = 0) }
            }
        }
        val file = targetFile(task0, quality, "mp4")
        update(id) { it.copy(quality = quality, format = 0, filePath = file.absolutePath) }
        downloadFile(id, mp4Url ?: throw IllegalStateException("Нет ссылки на видео"), headers, file)
    }

    private val convertFailed = java.util.concurrent.ConcurrentHashMap.newKeySet<String>()

    private val EpisodeDownload.isConvertible: Boolean
        get() = status == DownloadStatus.COMPLETED && filePath.endsWith(".ts", ignoreCase = true)

    private suspend fun convertToMp4(task: EpisodeDownload) {
        val ts = File(task.filePath)
        val mp4 = File(ts.parentFile, ts.nameWithoutExtension + ".mp4")
        val tmp = File(ts.parentFile, ts.nameWithoutExtension + ".tmp.mp4")
        try {
            if (!ts.isFile) throw IllegalStateException("нет файла")
            tmp.delete()
            val context = currentCoroutineContext()
            com.anixart.desktop.player.Mp4Remuxer.remux(ts, tmp) { context.ensureActive() }
            currentCoroutineContext().ensureActive()
            mp4.delete()
            if (!tmp.renameTo(mp4)) throw IllegalStateException("не удалось переименовать файл")
        } catch (e: CancellationException) {
            throw e
        } catch (e: Throwable) {
            println("[Downloads] ${ts.name}: остаётся .ts (${e.message})")
            convertFailed += task.id
            return
        } finally {
            tmp.delete()
        }
        update(task.id) { it.copy(filePath = mp4.absolutePath, format = 0, downloadedBytes = mp4.length(), totalBytes = mp4.length()) }
        ts.delete()
    }

    private fun deleteLeftovers() {
        val used = tasks.map { it.filePath }.toSet()
        for (t in tasks) {
            if (t.status != DownloadStatus.COMPLETED || !t.filePath.endsWith(".mp4") || !File(t.filePath).isFile) continue
            val ts = File(t.filePath.removeSuffix(".mp4") + ".ts")
            if (ts.absolutePath !in used && ts.isFile) ts.delete()
        }
    }

    private fun targetFile(t: EpisodeDownload, quality: String, ext: String): File {
        fun clean(s: String) = s.replace(Regex("[\\\\/:*?\"<>|\\p{Cntrl}]"), " ").replace(Regex("\\s+"), " ").trim().take(80)
        val dir = File(defaultDirectory, clean(t.releaseTitle).ifBlank { "Release ${t.releaseId}" })
        dir.mkdirs()
        val name = "%02d. %s [%s, %s]".format(t.position, clean(t.episodeName), clean(t.typeName), quality)
        return File(dir, "$name.$ext")
    }

    private suspend fun downloadFile(id: String, url: String, headers: Map<String, String>, file: File) {
        val part = File(file.absolutePath + ".part")
        var offset = if (part.isFile) part.length() else 0L
        val resp = send(url, headers, if (offset > 0) "bytes=$offset-" else null)
        if (resp.statusCode() !in 200..299) {
            resp.body().close()
            throw IllegalStateException("HTTP ${resp.statusCode()}")
        }
        if (resp.statusCode() == 200) offset = 0
        val type = resp.headers().firstValue("content-type").orElse("")
        if (type.contains("text/html") || type.contains("mpegurl")) {
            resp.body().close()
            throw IllegalStateException("Сервер вернул не видео ($type)")
        }
        val length = resp.headers().firstValueAsLong("content-length").orElse(-1)
        val total = resp.headers().firstValue("content-range").orElse(null)?.substringAfter('/')?.toLongOrNull()
            ?: if (length > 0) offset + length else 0L
        update(id) { it.copy(totalBytes = total, downloadedBytes = offset) }
        RandomAccessFile(part, "rw").use { raf ->
            raf.setLength(offset)
            raf.seek(offset)
            copy(resp.body(), offset) { buf, n, done ->
                raf.write(buf, 0, n)
                progress(id) { it.copy(downloadedBytes = done) }
            }
        }
        if (total > 0 && part.length() < total) throw IllegalStateException("Соединение оборвалось, попробуйте продолжить")
        file.delete()
        if (!part.renameTo(file)) throw IllegalStateException("Не удалось сохранить файл")
        complete(id, file)
    }

    private data class Segment(val uri: String, val seq: Long, val key: KeyInfo?)
    private data class KeyInfo(val method: String, val uri: String?, val iv: ByteArray?)

    private suspend fun downloadHls(id: String, url: String, headers: Map<String, String>, file: File) {
        var playlistUrl = url
        var text = fetchText(playlistUrl, headers)
        if (text.contains("#EXT-X-STREAM-INF")) {
            val lines = text.lines()
            var best: String? = null
            var bestBw = -1L
            lines.forEachIndexed { i, line ->
                if (line.startsWith("#EXT-X-STREAM-INF")) {
                    val bw = Regex("BANDWIDTH=(\\d+)").find(line)?.groupValues?.get(1)?.toLongOrNull() ?: 0
                    val uri = lines.drop(i + 1).firstOrNull { it.isNotBlank() && !it.startsWith("#") }?.trim()
                    if (uri != null && bw > bestBw) { bestBw = bw; best = uri }
                }
            }
            playlistUrl = resolve(playlistUrl, best ?: throw IllegalStateException("Пустой master-плейлист"))
            text = fetchText(playlistUrl, headers)
        }
        val (initUri, segments) = parseMediaPlaylist(text, playlistUrl)
        if (segments.isEmpty()) throw IllegalStateException("В плейлисте нет сегментов")

        val part = File(file.absolutePath + ".part")
        var task = tasks.first { it.id == id }
        var startIndex = task.segmentIndex.coerceAtMost(segments.size)
        var written = task.committedBytes
        if (!part.isFile || part.length() < written || task.segmentCount != segments.size) {
            startIndex = 0; written = 0
        }
        update(id) { it.copy(segmentCount = segments.size, segmentIndex = startIndex, committedBytes = written, downloadedBytes = written) }

        val keyCache = HashMap<String, ByteArray>()
        RandomAccessFile(part, "rw").use { raf ->
            raf.setLength(written)
            raf.seek(written)
            if (startIndex == 0 && initUri != null) {
                val init = fetchBytes(resolve(playlistUrl, initUri), headers)
                raf.write(init); written += init.size
            }
            suspend fun fetchSegment(seg: Segment): ByteArray {
                var data = retry(4) { fetchBytes(seg.uri, headers) }
                seg.key?.takeIf { it.method == "AES-128" && it.uri != null }?.let { k ->
                    val keyUri = k.uri!!
                    val keyBytes = synchronized(keyCache) { keyCache[keyUri] } ?: retry(3) { fetchBytes(keyUri, headers) }.also { b -> synchronized(keyCache) { keyCache[keyUri] = b } }
                    val iv = k.iv ?: ByteArray(16).also { b -> var sq = seg.seq; for (j in 15 downTo 8) { b[j] = (sq and 0xFF).toByte(); sq = sq shr 8 } }
                    val cipher = Cipher.getInstance("AES/CBC/PKCS5Padding")
                    cipher.init(Cipher.DECRYPT_MODE, SecretKeySpec(keyBytes, "AES"), IvParameterSpec(iv))
                    data = cipher.doFinal(data)
                }
                return data
            }
            coroutineScope {
                val window = ArrayDeque<Deferred<ByteArray>>()
                var nextToStart = startIndex
                fun fill() {
                    while (window.size < PARALLEL_SEGMENTS && nextToStart < segments.size) {
                        val seg = segments[nextToStart++]
                        window.addLast(async(Dispatchers.IO) { fetchSegment(seg) })
                    }
                }
                fill()
                for (i in startIndex until segments.size) {
                    val data = window.removeFirst().await()
                    fill()
                    raf.write(data)
                    written += data.size
                    val done = i + 1
                    val avg = written / done
                    progress(id, force = done == segments.size) {
                        it.copy(segmentIndex = done, committedBytes = written, downloadedBytes = written, totalBytes = avg * segments.size)
                    }
                }
            }
        }
        file.delete()
        if (!part.renameTo(file)) throw IllegalStateException("Не удалось сохранить файл")
        complete(id, file)
    }

    private fun parseMediaPlaylist(text: String, base: String): Pair<String?, List<Segment>> {
        val out = ArrayList<Segment>()
        var seq = Regex("#EXT-X-MEDIA-SEQUENCE:(\\d+)").find(text)?.groupValues?.get(1)?.toLongOrNull() ?: 0L
        var key: KeyInfo? = null
        var init: String? = null
        for (raw in text.lines()) {
            val line = raw.trim()
            when {
                line.isEmpty() -> {}
                line.startsWith("#EXT-X-KEY") -> {
                    val method = Regex("METHOD=([A-Z0-9-]+)").find(line)?.groupValues?.get(1) ?: "NONE"
                    if (method != "NONE" && method != "AES-128") throw IllegalStateException("Шифрование $method не поддерживается")
                    key = if (method == "NONE") null else KeyInfo(
                        method,
                        Regex("URI=\"([^\"]+)\"").find(line)?.groupValues?.get(1)?.let { resolve(base, it) },
                        Regex("IV=0[xX]([0-9a-fA-F]+)").find(line)?.groupValues?.get(1)?.padStart(32, '0')?.chunked(2)?.map { it.toInt(16).toByte() }?.toByteArray()
                    )
                }
                line.startsWith("#EXT-X-MAP") -> init = Regex("URI=\"([^\"]+)\"").find(line)?.groupValues?.get(1)
                line.startsWith("#") -> {}
                else -> { out += Segment(resolve(base, line), seq, key); seq++ }
            }
        }
        return init to out
    }

    private fun resolve(base: String, ref: String): String =
        if (ref.startsWith("http://") || ref.startsWith("https://")) ref
        else if (ref.startsWith("//")) "https:$ref"
        else URI(base).resolve(ref.replace(" ", "%20")).toString()

    private fun request(url: String, headers: Map<String, String>, range: String?): HttpRequest {
        val b = HttpRequest.newBuilder(URI(url)).timeout(Duration.ofSeconds(60)).GET()
        headers.forEach { (k, v) -> b.header(k, v) }
        if (range != null) b.header("Range", range)
        return b.build()
    }

    private suspend fun send(url: String, headers: Map<String, String>, range: String? = null): HttpResponse<InputStream> =
        runInterruptible(Dispatchers.IO) { http.send(request(url, headers, range), HttpResponse.BodyHandlers.ofInputStream()) }

    private suspend fun fetchBytes(url: String, headers: Map<String, String>): ByteArray {
        val resp = runInterruptible(Dispatchers.IO) { http.send(request(url, headers, null), HttpResponse.BodyHandlers.ofByteArray()) }
        if (resp.statusCode() !in 200..299) throw IllegalStateException("HTTP ${resp.statusCode()}")
        return resp.body()
    }

    private suspend fun fetchText(url: String, headers: Map<String, String>): String =
        retry(3) { String(fetchBytes(url, headers), Charsets.UTF_8) }.also {
            if (!it.trimStart().startsWith("#EXTM3U")) throw IllegalStateException("Ссылка не является HLS-плейлистом")
        }

    private suspend fun <T> retry(times: Int, block: suspend () -> T): T {
        var last: Exception? = null
        repeat(times) { attempt ->
            try { return block() } catch (e: CancellationException) { throw e } catch (e: Exception) {
                last = e
                delay(1000L * (attempt + 1))
            }
        }
        throw last ?: IllegalStateException("Ошибка сети")
    }

    private suspend fun copy(input: InputStream, start: Long, sink: (ByteArray, Int, Long) -> Unit) {
        input.use { ins ->
            val buf = ByteArray(256 * 1024)
            var done = start
            while (true) {
                currentCoroutineContext().ensureActive()
                val n = runInterruptible(Dispatchers.IO) { ins.read(buf) }
                if (n < 0) break
                done += n
                sink(buf, n, done)
            }
        }
    }

    private fun complete(id: String, file: File) {
        update(id) {
            it.copy(
                status = DownloadStatus.COMPLETED, filePath = file.absolutePath, error = null,
                downloadedBytes = file.length(), totalBytes = file.length(), completedDate = System.currentTimeMillis()
            )
        }
        save(force = true)
    }

    private var lastUi = 0L

    private fun progress(id: String, force: Boolean = false, f: (EpisodeDownload) -> EpisodeDownload) {
        val now = System.currentTimeMillis()
        if (!force && now - lastUi < 250) {
            pending[id] = f
            return
        }
        lastUi = now
        val p = pending.remove(id)
        updateNoSave(id) { f(p?.invoke(it) ?: it) }
        save(force = force)
    }
    private const val PARALLEL_SEGMENTS = 6
    private val pending = java.util.concurrent.ConcurrentHashMap<String, (EpisodeDownload) -> EpisodeDownload>()

    private fun update(id: String, f: (EpisodeDownload) -> EpisodeDownload) {
        updateNoSave(id, f)
        save(force = true)
    }

    @Synchronized
    private fun updateNoSave(id: String, f: (EpisodeDownload) -> EpisodeDownload) {
        tasks = tasks.map { if (it.id == id) f(it) else it }
    }

    @Synchronized
    private fun mutate(f: (List<EpisodeDownload>) -> List<EpisodeDownload>) {
        tasks = f(tasks)
        save(force = true)
    }

    @Synchronized
    private fun save(force: Boolean) {
        val now = System.currentTimeMillis()
        if (!force && now - lastSave < 5000) return
        lastSave = now
        try {
            val tmp = File(dataDir, "downloads.json.tmp")
            tmp.writeText(json.encodeToString(ListSerializer(EpisodeDownload.serializer()), tasks))
            if (!tmp.renameTo(storeFile)) { storeFile.delete(); tmp.renameTo(storeFile) }
        } catch (e: Exception) {
            println("[Downloads] save failed: ${e.message}")
        }
    }

    private fun load(): List<EpisodeDownload> = try {
        if (storeFile.isFile) json.decodeFromString(ListSerializer(EpisodeDownload.serializer()), storeFile.readText()) else emptyList()
    } catch (e: Exception) {
        println("[Downloads] load failed: ${e.message}")
        emptyList()
    }
}
