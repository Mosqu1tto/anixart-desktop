package com.anixart.desktop.data.parser

import io.ktor.client.*
import io.ktor.client.plugins.*
import io.ktor.client.request.*
import io.ktor.client.request.forms.*
import io.ktor.client.statement.*
import io.ktor.http.*
import kotlinx.serialization.json.*
import java.net.URI
import java.net.URLDecoder
import java.util.Locale
import java.util.UUID

abstract class VideoParser(val url: String) {
    val qualities = LinkedHashMap<String, String>()

    val directQualities = LinkedHashMap<String, String>()

    var referer: String = ""
    var cookie: String = ""

    protected fun put(quality: String, link: String) {
        qualities[quality] = link
        directQualities[quality] = link
    }

    abstract suspend fun parse()
}

internal object ParserHttp {
    const val DEFAULT_UA =
        "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/86.0.4240.198 Safari/537.36"
    private const val ACCEPT =
        "text/html,application/xhtml+xml,application/xml;q=0.9,image/avif,image/webp,image/apng,*/*;q=0.8,application/signed-exchange;v=b3;q=0.9"

    private val follow = HttpClient {
        followRedirects = true
        expectSuccess = false
        install(HttpTimeout) {
            requestTimeoutMillis = 20_000
            connectTimeoutMillis = 15_000
            socketTimeoutMillis = 20_000
        }
    }
    private val noFollow = HttpClient {
        followRedirects = false
        expectSuccess = false
        install(HttpTimeout) {
            requestTimeoutMillis = 20_000
            connectTimeoutMillis = 15_000
            socketTimeoutMillis = 20_000
        }
    }

    private suspend fun request(
        url: String,
        followRedirects: Boolean,
        headers: Map<String, String>,
        form: Map<String, String>,
        userAgent: String
    ): HttpResponse {
        val client = if (followRedirects) follow else noFollow
        val ua = userAgent.ifEmpty { DEFAULT_UA }
        val block: HttpRequestBuilder.() -> Unit = {
            header(HttpHeaders.UserAgent, ua)
            header(HttpHeaders.Accept, ACCEPT)
            headers.forEach { (k, v) -> header(k, v) }
        }
        return if (form.isEmpty()) {
            client.get(url, block)
        } else {
            client.submitForm(url, Parameters.build { form.forEach { (k, v) -> append(k, v) } }, block = block)
        }
    }

    suspend fun body(
        url: String,
        headers: Map<String, String> = emptyMap(),
        form: Map<String, String> = emptyMap(),
        userAgent: String = ""
    ): String = try {
        request(url, true, headers, form, userAgent).bodyAsText()
    } catch (e: Exception) {
        println("[Parser] GET $url failed: ${e.message}")
        ""
    }

    suspend fun location(url: String, headers: Map<String, String> = emptyMap(), userAgent: String = ""): String? = try {
        request(url, false, headers, emptyMap(), userAgent).headers[HttpHeaders.Location]
    } catch (e: Exception) {
        println("[Parser] Location $url failed: ${e.message}")
        null
    }

    suspend fun response(url: String): HttpResponse? = try {
        request(url, true, emptyMap(), emptyMap(), "")
    } catch (e: Exception) {
        null
    }
}

private val json = Json { ignoreUnknownKeys = true; isLenient = true }

private fun JsonElement?.str(): String? = (this as? JsonPrimitive)?.contentOrNull?.takeIf { it.isNotBlank() }
private fun JsonElement?.obj(): JsonObject? = this as? JsonObject
private fun JsonElement?.arr(): JsonArray? = this as? JsonArray

object ParserFactory {
    val KODIK = listOf("kodik.cc", "kodik.info", "aniqit.com", "kodikplayer.com")
    val STUDIOMIR = listOf("studiomir.club", "api.studiomir.club")
    val MYVI = listOf("www.myvi.top", "myvi.top")
    val ALLVIDEO = listOf("secvideo1.online", "csst.online", "sstrge.online")
    val ANILIBRIA = listOf("anilibria.tv", "new.anilib.one", "anixart.libria.fun", "anilibria.top")
    val VKVIDEO = listOf("vkvideo.ru", "vk.com")
    val RUTUBE = listOf("rutube.ru")
    val OKRU = listOf("ok.ru", "m.ok.ru")

    fun host(url: String): String = try {
        URI(url).host ?: url
    } catch (e: Exception) {
        url
    }

    fun isKodik(url: String) = host(url) in KODIK

    fun create(url: String): VideoParser? {
        val h = host(url)
        return when {
            h in KODIK -> KodikParser(url)
            h == "video.sibnet.ru" -> SibnetParser(url)
            h == "sovetromantica.com" -> SovetRomanticaParser(url)
            h == "my.mail.ru" -> MailRuParser(url)
            h in MYVI -> MyviParser(url)
            h in ALLVIDEO -> AllvideoParser(url)
            h in ANILIBRIA -> AniLibriaParser(url)
            h in STUDIOMIR -> StudioMirParser(url)
            h in VKVIDEO -> VKVideoParser(url)
            h in RUTUBE -> RuTubeParser(url)
            h in OKRU -> OKParser(url)
            else -> null
        }
    }
}

class KodikParser(url: String) : VideoParser(url) {
    companion object {
        const val API = "https://kodikres.com/api/video-links"

        fun toManifest(s: String) = s.replace(":hls:hls.m3u8", ":hls:manifest.m3u8")
        fun toDirect(s: String) = s.replace(":hls:manifest.m3u8", "").replace(":hls:hls.m3u8", "")
    }

    override suspend fun parse() {
        val parts = url.split("d=", limit = 2)
        if (parts.size < 2) {
            println("[Kodik] url has no d= param: $url")
            return
        }
        val token = com.anixart.desktop.data.AppKeys.kodik ?: return
        val link = parts[0].dropLast(1).replace("https://", "//")
        val content = ParserHttp.body("$API?p=$token&link=$link&d=${parts[1]}")
        if (content.isEmpty()) {
            println("[Kodik] video-links response is empty")
            return
        }
        for (q in listOf("360", "480", "720", "1080")) {
            val m = Regex("\"$q\":\\{\"[sS]rc\":\"(.*?)\"").find(content) ?: continue
            var src = m.groupValues[1].replace("\\/", "/")
            if (!Regex("(https://|http://)").containsMatchIn(src)) src = "https:$src"
            qualities["${q}p"] = toManifest(src)
            directQualities["${q}p"] = toDirect(src)
        }
    }
}

class SibnetParser(url: String) : VideoParser(url) {
    override suspend fun parse() {
        val html = ParserHttp.body(url)
        val m = Regex("src: \"(.*?)\"").find(html) ?: return
        var link = "https://video.sibnet.ru" + m.groupValues[1]
        val loc = ParserHttp.location(link, mapOf("Referer" to url))
        if (loc != null) {
            val first = if (loc.startsWith("http")) loc else "https:$loc"
            val loc2 = ParserHttp.location(first)?.replace(":443", "")
            link = loc2?.let { if (it.startsWith("http")) it else "https:$it" } ?: first
        }
        put("Default", link)
    }
}

class SovetRomanticaParser(url: String) : VideoParser(url) {
    override suspend fun parse() {
        val m = Regex("\"file\":\"(.*?)\"").find(ParserHttp.body(url)) ?: return
        val file = m.groupValues[1].replace("\\/", "/")
        val base = Regex("(.*/).*.m3u8").find(file)?.groupValues?.get(1) ?: ""
        val playlist = ParserHttp.body(file)
        var found = false
        Regex("RESOLUTION=.*x(.*)\\n(.*)").findAll(playlist).forEach { r ->
            val res = r.groupValues[1].trim()
            val path = r.groupValues[2].trim()
            if (res in listOf("360", "480", "720", "1080")) {
                put("${res}p", base + path)
                found = true
            }
        }
        if (!found) put("Default", file)
    }
}

class MailRuParser(url: String) : VideoParser(url) {
    override suspend fun parse() {
        val id = Regex("embed/([0-9]*)").find(url)?.groupValues?.get(1) ?: return
        val resp = ParserHttp.response("https://my.mail.ru/+/video/meta/$id") ?: return
        cookie = resp.headers.getAll(HttpHeaders.SetCookie)
            ?.joinToString("; ") { it.substringBefore(';') } ?: ""
        val root = runCatching { json.parseToJsonElement(resp.bodyAsText()).obj() }.getOrNull() ?: return
        root["videos"].arr()?.forEach { v ->
            val key = v.obj()?.get("key").str() ?: return@forEach
            val u = v.obj()?.get("url").str() ?: return@forEach
            val full = if (u.startsWith("http")) u else "https:$u"
            when {
                "1080" in key -> put("1080p", full)
                "720" in key -> put("720p", full)
                "480" in key -> put("480p", full)
                "360" in key -> put("360p", full)
            }
        }
    }
}

class MyviParser(url: String) : VideoParser(url) {
    override suspend fun parse() {
        val m = Regex("CreatePlayer\\(\"v=(.*?)\\\\u0026").find(ParserHttp.body(url)) ?: return
        put("Default", URLDecoder.decode(m.groupValues[1], "UTF-8"))
    }
}

private fun VideoParser.parsePlaylistString(file: String, putter: (String, String) -> Unit) {
    val matches = Regex("\\[([0-9]*p)](.*?)(,|$)").findAll(file).toList()
    if (matches.isEmpty()) {
        putter("Default", file.replace("\\/", "/"))
        return
    }
    for (r in matches) {
        val q = r.groupValues[1]
        if (q in listOf("360p", "480p", "720p", "1080p")) putter(q, r.groupValues[2].replace("\\/", "/"))
    }
}

class AllvideoParser(url: String) : VideoParser(url) {
    override suspend fun parse() {
        val m = Regex("file:\"(.*?)\"").find(ParserHttp.body(url)) ?: return
        parsePlaylistString(m.groupValues[1]) { q, u -> put(q, u) }
    }
}

class AniLibriaParser(url: String) : VideoParser(url) {
    override suspend fun parse() {
        val m = Regex("id=(\\d+)&ep=(\\d+)").find(url) ?: return
        val releaseId = m.groupValues[1]
        val ep = m.groupValues[2].toIntOrNull() ?: return
        runCatching {
            val root = json.parseToJsonElement(
                ParserHttp.body("https://anilibria.top/api/v1/anime/releases/$releaseId")
            ).obj()
            val episode = root?.get("episodes").arr()
                ?.firstOrNull { it.obj()?.get("ordinal")?.jsonPrimitive?.intOrNull == ep }?.obj()
            episode?.get("hls_1080").str()?.let { put("1080p", it) }
            episode?.get("hls_720").str()?.let { put("720p", it) }
            episode?.get("hls_480").str()?.let { put("480p", it) }
        }
        if (qualities.isEmpty()) {
            val f = Regex("\"s$ep\".*?\"file\":\"(.*?)\"").find(ParserHttp.body(url)) ?: return
            parsePlaylistString(f.groupValues[1]) { q, u -> put(q, u) }
        }
    }
}

class StudioMirParser(url: String) : VideoParser(url) {
    override suspend fun parse() {
        val ani = Regex("[?&]ani=(\\d+)").find(url)?.groupValues?.get(1) ?: return
        val ep = Regex("[&?]ep=(\\d+)").find(url)?.groupValues?.get(1)?.toIntOrNull() ?: return
        val apiKey = com.anixart.desktop.data.AppKeys.studioMir ?: return
        val body = ParserHttp.body("https://api.studiomir.club/api?ani=$ani&apikey=$apiKey")
        if (body.isBlank()) return
        val tsm = runCatching {
            json.parseToJsonElement(body).arr()?.firstOrNull()?.obj()?.get("players").obj()?.get("tsm").arr()
        }.getOrNull() ?: return
        val candidates = tsm.mapNotNull { it.obj() }.filter { it["episode"]?.jsonPrimitive?.intOrNull == ep }
        val chosen = candidates.firstOrNull { it["type"].str() == "TV" }
            ?: candidates.firstOrNull { it["type"].str() != "TR" }
            ?: candidates.firstOrNull()
            ?: return
        val hls = chosen["hls"].obj()
        hls?.get("2160p").str()?.let { put("2160p", it) }
        hls?.get("1080p").str()?.let { put("1080p", it) }
        hls?.get("720p").str()?.let { put("720p", it) }
        if (qualities.isEmpty()) chosen["url"].str()?.let { put("Default", it) }
    }
}

class VKVideoParser(url: String) : VideoParser(url) {
    companion object {
        const val UA = "com.vk.vkvideo.prod/822 (iPhone, iOS 16.7.7, iPhone10,4, Scale/2.0) SAK/1.119"
        private val VIDEO_RE = Regex("(?:video|clip)(-?\\d+)_(\\d+)(?:_([a-f0-9]+))?")
    }

    private data class Params(val owner: String, val id: String, val key: String?)

    private fun parseUrl(raw: String): Params? {
        val s = runCatching { URLDecoder.decode(raw, "UTF-8") }.getOrDefault(raw)
        if ("video_ext.php" in s) {
            val oid = Regex("[?&]oid=(-?\\d+)").find(s)?.groupValues?.get(1)
            val id = Regex("[?&]id=(\\d+)").find(s)?.groupValues?.get(1)
            val hash = Regex("[?&]hash=([a-f0-9]+)").find(s)?.groupValues?.get(1)
            if (oid != null && id != null) return Params(oid, id, hash)
        }
        VIDEO_RE.find(s)?.let { return Params(it.groupValues[1], it.groupValues[2], it.groupValues[3].ifEmpty { null }) }
        Regex("[?&]z=([^&]+)").find(s)?.groupValues?.get(1)?.let { z ->
            VIDEO_RE.find(z)?.let { return Params(it.groupValues[1], it.groupValues[2], it.groupValues[3].ifEmpty { null }) }
        }
        return null
    }

    override suspend fun parse() {
        val p = parseUrl(url) ?: return
        val clientId = com.anixart.desktop.data.AppKeys.vkClientId ?: return
        val clientSecret = com.anixart.desktop.data.AppKeys.vkClientSecret ?: return
        val deviceId = UUID.randomUUID().toString().uppercase(Locale.ROOT)
        val tokenBody = ParserHttp.body(
            "https://oauth.vk.com/oauth/get_anonym_token?client_id=$clientId&client_secret=$clientSecret&device_id=$deviceId",
            userAgent = UA
        )
        val token = runCatching { json.parseToJsonElement(tokenBody).obj()?.get("token").str() }.getOrNull() ?: return
        val videos = buildString {
            append(p.owner).append('_').append(p.id)
            p.key?.let { append('_').append(it) }
        }
        val body = ParserHttp.body(
            "https://api.vk.com/method/video.get",
            form = mapOf("anonymous_token" to token, "device_id" to deviceId, "lang" to "en", "v" to "5.244", "videos" to videos),
            userAgent = UA
        )
        val root = runCatching { json.parseToJsonElement(body).obj() }.getOrNull() ?: return
        if (root["error"] != null) {
            println("[VK] API error: ${root["error"]}")
            return
        }
        val item = root["response"].obj()?.get("items").arr()?.firstOrNull()?.obj() ?: return
        if (item["restriction"] != null && item["restriction"] !is JsonNull) {
            println("[VK] video restricted: ${item["restriction"]}")
            return
        }
        val files = item["files"].obj() ?: return
        for (res in listOf("2160", "1440", "1080", "720", "480", "360")) {
            files["mp4_$res"].str()?.let { put("${res}p", it) }
        }
    }
}

class RuTubeParser(url: String) : VideoParser(url) {
    private fun extractId(s: String): Pair<String, String?>? {
        Regex("rutube\\.ru/video/private/([a-f0-9]{32})(?:\\?p=([^&]+))?").find(s)?.let {
            return it.groupValues[1] to it.groupValues.getOrNull(2)?.ifEmpty { null }
        }
        for (re in listOf("rutube\\.ru/video/([a-f0-9]{32})", "rutube\\.ru/play/embed/([a-f0-9]{32})", "rutube\\.ru/shorts/([a-f0-9]{32})")) {
            Regex(re).find(s)?.let { return it.groupValues[1] to null }
        }
        return null
    }

    override suspend fun parse() {
        val (id, key) = extractId(url) ?: return
        referer = "https://rutube.ru/"
        var api = "https://rutube.ru/api/play/options/$id/?no_404=true&referer&pver=v2"
        if (key != null) api += "&p=$key"
        val body = ParserHttp.body(api, mapOf("Referer" to referer))
        val root = runCatching { json.parseToJsonElement(body).obj() }.getOrNull() ?: return
        if (root["detail"] != null && root["detail"] !is JsonNull) {
            println("[RuTube] unavailable: ${root["detail"]}")
            return
        }
        if (root["live_streams"].obj()?.get("hls").str() != null) return
        val m3u8 = root["video_balancer"].obj()?.get("m3u8").str() ?: return
        val playlist = ParserHttp.body(m3u8, mapOf("Referer" to referer))
        val lines = playlist.trim().split("\n")
        data class V(val w: Int, val h: Int, val bw: Long, val u: String)
        val variants = mutableListOf<V>()
        for (i in lines.indices) {
            val line = lines[i]
            if (!line.startsWith("#EXT-X-STREAM-INF:")) continue
            val res = Regex("RESOLUTION=(\\d+)x(\\d+)").find(line) ?: continue
            val bw = Regex("BANDWIDTH=(\\d+)").find(line)?.groupValues?.get(1)?.toLongOrNull() ?: 0L
            val next = lines.getOrNull(i + 1)?.trim() ?: continue
            if (next.isNotEmpty() && !next.startsWith("#")) {
                variants += V(res.groupValues[1].toIntOrNull() ?: 0, res.groupValues[2].toIntOrNull() ?: 0, bw, next)
            }
        }
        for (v in variants.sortedByDescending { it.bw }) {
            val m = maxOf(v.w, v.h)
            val q = when {
                m >= 3840 -> "2160p"
                m >= 2560 -> "1440p"
                m >= 1920 -> "1080p"
                m >= 1280 -> "720p"
                m >= 854 -> "480p"
                m >= 640 -> "360p"
                else -> null
            } ?: continue
            put(q, v.u)
        }
        if (qualities.isEmpty()) put("Default", m3u8)
    }
}

class OKParser(url: String) : VideoParser(url) {
    override suspend fun parse() {
        val html = ParserHttp.body(url)
        if (html.isEmpty()) return
        val raw = Regex("data-options=\"(.*?)\"").find(html)?.groupValues?.get(1) ?: return
        val opts = raw.replace("&quot;", "\"").replace("\\\"", "\"").replace("\\\\", "\\").replace("&amp;", "&")
        if ("\"provider\":\"UPLOADED_ODKL\"" !in opts || "\"is_live\":true" in opts) return
        Regex("\"name\":\"(\\w+)\".*?\"url\":\"(.*?)\"").findAll(opts).forEach { r ->
            val link = r.groupValues[2].replace("\\u0026", "&")
            if (!link.startsWith("http") || "disallowed" in link) return@forEach
            when (r.groupValues[1]) {
                "low" -> put("360p", link)
                "sd" -> put("480p", link)
                "hd" -> put("720p", link)
                "full" -> put("1080p", link)
                "quad" -> put("1440p", link)
                "ultra" -> put("2160p", link)
            }
        }
    }
}
