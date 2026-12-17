package com.anixart.desktop

import com.anixart.desktop.data.api.AnixartApiClient
import com.anixart.desktop.data.parser.StreamResolver
import kotlinx.coroutines.runBlocking

fun runProbe(releaseIds: List<Long>) = runBlocking {
    val api = AnixartApiClient()
    val resolver = StreamResolver(api)
    for (releaseId in releaseIds) {
        println("=== Release $releaseId")
        for (type in api.getVoiceoverTypes(releaseId).take(6)) {
            for (src in api.getSources(releaseId, type.id)) {
                val ep = api.getEpisodes(releaseId, type.id, src.id).firstOrNull() ?: continue
                val res = runCatching { resolver.resolveStream(releaseId, src.id, ep.position, type.name, ep.name) }
                res.onSuccess {
                    println("  [${type.name} / ${src.name}] ${it.balancer}: ${it.qualities.keys} referer=${it.referer.take(60)}")
                    it.qualities.values.lastOrNull()?.let { u -> println("      URL $u") }
                }.onFailure { println("  [${type.name} / ${src.name}] FAILED: ${it.message}") }
            }
        }
    }
}

fun runMpvProbe(releaseId: Long) = runBlocking {
    val lib = com.anixart.desktop.player.LibMpv.instance ?: run { println("libmpv not found"); return@runBlocking }
    val api = AnixartApiClient()
    val type = api.getVoiceoverTypes(releaseId).first()
    val src = api.getSources(releaseId, type.id).first()
    val ep = api.getEpisodes(releaseId, type.id, src.id).first()
    val stream = StreamResolver(api).resolveStream(releaseId, src.id, ep.position, type.name, ep.name)
    val url = stream.qualities[stream.defaultQuality] ?: return@runBlocking
    println("Playing ${stream.balancer} ${stream.defaultQuality}: $url")
    val h = lib.mpv_create()!!
    lib.mpv_set_option_string(h, "vo", "null")
    lib.mpv_set_option_string(h, "ao", "null")
    lib.mpv_set_option_string(h, "cache", "yes")
    lib.mpv_set_option_string(h, "user-agent", stream.userAgent)
    lib.mpv_set_option_string(h, "http-header-fields", "Referer: ${stream.referer}")
    lib.mpv_initialize(h)
    lib.mpv_command(h, arrayOf("loadfile", url, "replace", null))
    val mem = com.sun.jna.Memory(8)
    repeat(15) {
        Thread.sleep(2000)
        val pos = if (lib.mpv_get_property(h, "time-pos", 5, mem) == 0) mem.getDouble(0) else -1.0
        val dur = if (lib.mpv_get_property(h, "duration", 5, mem) == 0) mem.getDouble(0) else -1.0
        val cache = if (lib.mpv_get_property(h, "demuxer-cache-duration", 5, mem) == 0) mem.getDouble(0) else -1.0
        println("t=${(it + 1) * 2}s pos=%.1f dur=%.1f cache=%.1fs".format(pos, dur, cache))
    }
    lib.mpv_terminate_destroy(h)
}

fun runApiProbe() = runBlocking {
    val api = AnixartApiClient()
    val col = api.getCollections(0).first()
    println("collection ${col.id}: ${api.getCollection(col.id)?.title} releases=${api.getCollectionReleases(col.id, 0).size}")
    val rel = api.getReleaseDetails(1)
    println("release 1 related=${rel?.related?.id} -> ${api.getRelated(rel?.related?.id ?: 0).map { it.displayTitle }.take(5)}")
    println("release 1 collections=${api.getReleaseCollections(1, 0).size}")
    val comments = api.getReleaseComments(1, 0, 1)
    val withReplies = comments.firstOrNull { it.replyCount > 0 }
    println("comments=${comments.size} likes=${comments.map { it.likesCount }.take(5)} replies(${withReplies?.replyCount})=${withReplies?.let { api.getCommentReplies(it.id, 0).size }}")
    val pid = col.creator?.id ?: 1
    val d = api.getProfileDetails(pid)
    println("profile $pid ${d?.profile?.login}: history=${d?.history?.size} friends=${d?.friends?.size} cols=${d?.collections?.size} comments=${d?.comments?.size} dyn=${d?.watchDynamics?.size}")
    println("friends=${api.getFriends(pid, 0).size} profileComments=${api.getProfileComments(com.anixart.desktop.data.model.CommentKind.RELEASE, pid, 0, 1)?.items?.size} list1=${api.getProfileListOf(pid, 1, 0).size} profileCols=${api.getProfileCollections(pid, 0).size}")
    val recs = api.getChannelRecommendations(0)
    val all = api.getChannels(0)
    val blogs = api.getChannels(0, isBlog = true)
    val found = api.searchChannels(0, "аниме")
    println("channels: recs=${recs.size} all=${all.size} blogs=${blogs.size} search=${found.size} first=${all.firstOrNull()?.title}")
    val ch = all.firstOrNull { it.articleCount > 0 } ?: recs.first()
    val full = api.getChannel(ch.id)
    val arts = api.getChannelArticles(ch.id, 0)
    println("channel ${ch.id} '${full?.title}' subs=${full?.subscriberCount} articles=${arts.size}")
    arts.take(3).forEach { a ->
        println("  article ${a.id} blocks=${a.blocks.map { it::class.simpleName }} votes=${a.voteCount} comments=${a.commentCount} preview='${a.previewText.take(60)}' img=${a.firstImage != null}")
    }
    val withComments = arts.firstOrNull { it.commentCount > 0 }
    if (withComments != null) {
        val single = api.getArticle(withComments.id)
        val ac = api.getArticleComments(withComments.id, 0, 0)
        val rc = ac.firstOrNull { it.replyCount > 0 }
        println("article ${withComments.id}: single=${single?.blocks?.size} comments=${ac.size} replies(${rc?.replyCount})=${rc?.let { api.getArticleCommentReplies(it.id, 0).size }}")
    }
    for (t in 0..3) {
        val top = api.getTop(t, 0)
        val p1 = api.getTop(t, 1)
        println("top[$t] size=${top.size} page1=${p1.size} first=${top.take(3).map { "${it.displayTitle} (${it.grade}/${it.voteCount}, ${it.category?.name}, ${it.status?.let { s -> s.toString().take(40) }})" }}")
    }
    val cols = api.getCollections(0)
    val cc = cols.firstOrNull { it.commentCount > 0 }
    if (cc != null) {
        val cm = api.getCollectionComments(cc.id, 0, 0)
        val rc = cm.firstOrNull { it.replyCount > 0 }
        println("collection ${cc.id} commentCount=${cc.commentCount} loaded=${cm.size} first='${cm.firstOrNull()?.message?.take(40)}' replies(${rc?.replyCount})=${rc?.let { api.getCollectionCommentReplies(it.id, 0).size }}")
    } else println("no collection with comments in page 0")
    run {
        val rcm = api.getReleaseComments(1L, 0, 1).maxByOrNull { it.voteCount }
        if (rcm != null) for (sort in listOf(0, 1, 2)) {
            val v = api.getReleaseCommentVotes(rcm.id, 0, sort)
            println("release comment ${rcm.id} votes(sort=$sort): ${v.size} votes=${v.map { it.vote }.distinct()} p1=${api.getReleaseCommentVotes(rcm.id, 1, sort).size}")
        }
        val voted = arts.maxByOrNull { it.voteCount }
        if (voted != null) println("article ${voted.id} voteCount=${voted.voteCount} voters=${api.getArticleVotes(voted.id, 0).let { l -> "${l.size} ${l.map { it.vote }.distinct()}" }}")
        val acm = withComments?.let { api.getArticleComments(it.id, 0, 1).maxByOrNull { c -> c.voteCount } }
        if (acm != null) println("article comment ${acm.id} voteCount=${acm.voteCount} voters=${api.getArticleCommentVotes(acm.id, 0, 0).size}")
        val ccm = cc?.let { api.getCollectionComments(it.id, 0, 1).maxByOrNull { c -> c.voteCount } }
        if (ccm != null) println("collection comment ${ccm.id} voteCount=${ccm.voteCount} voters=${api.getCollectionCommentVotes(ccm.id, 0, 0).size}")
        val blogOwner = blogs.firstOrNull()
        println("blog channel ${blogOwner?.id} '${blogOwner?.title}'")
    }
    val sess = com.anixart.desktop.data.session.SessionManager.currentSession
    if (sess != null) {
        api.token = sess.token
        val pr = api.getPreferences()
        val np = api.getNotificationPreferences()
        println("notif prefs: loaded=${np != null} episodes=${np?.episodes} statuses=${np?.statuses} types=${np?.types?.size} comments=${np?.comments}")
        val allTypes = api.getAllTypes()
        println("types/all: ${allTypes.size} first=${allTypes.take(3).map { it.name }}")
        val exp = api.exportBookmarks(listOf(1, 2, 3, 4, 5))
        println("export: ${exp?.size} first=${exp?.firstOrNull()?.titleRu}")
        println("pickQuality: max=${com.anixart.desktop.data.session.AppSettings.pickQuality(listOf("360p","480p","720p"), "max")} min=${com.anixart.desktop.data.session.AppSettings.pickQuality(listOf("360p","480p","720p"), "min")} 1080->${com.anixart.desktop.data.session.AppSettings.pickQuality(listOf("360p","480p","720p"), "1080p")} 240->${com.anixart.desktop.data.session.AppSettings.pickQuality(listOf("360p","480p","720p"), "240p")}")
        println("prefs: code=${pr?.code} privacy=${pr?.privacyStats}/${pr?.privacyCounts}/${pr?.privacySocial}/${pr?.privacyFriendRequests} incognito=${pr?.isIncognito} avatarSet=${!pr?.avatar.isNullOrBlank()}")
        val so = api.getSocialPages()
        println("social: loaded=${so != null} filled=${so?.let { listOf(it.vk, it.tg, it.inst, it.tt, it.discord).count { v -> v.isNotBlank() } }}")
        val li = api.getLoginChangeInfo()
        println("loginInfo: code=${li?.code} available=${li?.isChangeAvailable} next>0=${(li?.nextChangeAvailableAt ?: 0) > 0}")
        val mine = api.getMyCollectionsForRelease(1, 0)
        println("myCollectionsForRelease(1): ${mine.size}")
        mine.firstOrNull()?.let { println("myCollection releases (edit list): ${api.getMyCollectionReleases(it.id).size} of ${it.count}") }
    } else println("no session — preference endpoints skipped")
    val guest = AnixartApiClient()
    val qr = guest.createQrAuth("Anixart Desktop (probe)")
    println("qr create: code=${qr?.code} key=${qr?.key?.length} secret=${qr?.secret != null} pin=${qr?.pin?.length} expires=${qr?.expiresIn} poll=${qr?.pollInterval}")
    if (qr?.key != null && qr.secret != null) {
        val st = guest.qrAuthStatus(qr.key, qr.secret)
        println("qr status: code=${st?.code} status=${st?.status}")
        val m = com.google.zxing.qrcode.QRCodeWriter().encode("https://anixart-app.com/sign-in/qr?key=${qr.key}", com.google.zxing.BarcodeFormat.QR_CODE, 0, 0)
        println("qr matrix ${m.width}x${m.height}")
    }
    val (v, c) = com.anixart.desktop.auth.TelegramOAuth.newPkce()
    val tgUrl = com.anixart.desktop.auth.TelegramOAuth.authUrl(c)
    val conn = java.net.URL(tgUrl).openConnection() as java.net.HttpURLConnection
    conn.instanceFollowRedirects = false
    println("telegram auth page: HTTP ${conn.responseCode} verifier=${v.length} ${conn.getHeaderField("Location")?.take(80) ?: ""}")
    val body = runCatching { conn.inputStream.bufferedReader().readText() }.getOrDefault("")
    println("telegram page title: ${Regex("<title>([^<]*)</title>").find(body)?.groupValues?.get(1)} invalid=${body.contains("invalid", true)}")
    println("parse redirect: ${com.anixart.desktop.auth.TelegramOAuth.parseRedirect("${com.anixart.desktop.auth.TelegramOAuth.REDIRECT_URI}?code=abc123&state=x")}")
    println("lastError=${api.lastError} guestError=${guest.lastError}")
}

fun runDownloadProbe(releaseId: Long, keep: Boolean) = runBlocking {
    val dm = com.anixart.desktop.data.download.DownloadManager
    val api = AnixartApiClient()
    val type = api.getVoiceoverTypes(releaseId).first()
    val src = api.getSources(releaseId, type.id).first()
    val ep = api.getEpisodes(releaseId, type.id, src.id).first()
    val stream = StreamResolver(api).resolveStream(releaseId, src.id, ep.position, type.name, ep.name)
    println("stream ${stream.balancer}: hls=${stream.qualities.keys} mp4=${stream.directQualities.keys}")
    dm.init(StreamResolver(api))
    dm.enqueue(releaseId, "Probe $releaseId", null, type.id, type.name, src.id, src.name, ep.position, ep.name, "720p")
    val id = com.anixart.desktop.data.download.EpisodeDownload.key(releaseId, src.id, ep.position)
    fun show(tag: String) = dm.find(releaseId, src.id, ep.position)?.let {
        println("$tag status=${it.status} q=${it.quality} fmt=${it.format} seg=${it.segmentIndex}/${it.segmentCount} bytes=${it.downloadedBytes / 1024}K/${it.totalBytes / 1024}K err=${it.error} file=${java.io.File(it.filePath).name}")
    }
    repeat(5) { Thread.sleep(5000); show("t=" + (it + 1) * 5) }
    dm.pause(id); Thread.sleep(1500); show("paused")
    dm.resume(id)
    repeat(3) { Thread.sleep(5000); show("resumed " + (it + 1) * 5) }
    if (keep) {
        while (dm.find(releaseId, src.id, ep.position)?.status == com.anixart.desktop.data.download.DownloadStatus.DOWNLOADING) { Thread.sleep(5000); show("…") }
        show("final")
    } else {
        dm.remove(id); Thread.sleep(1000)
        println("removed: left=${dm.tasks.size}")
    }
}

fun runMpvFileProbe(path: String) {
    val lib = com.anixart.desktop.player.LibMpv.instance ?: run { println("libmpv not found"); return }
    val h = lib.mpv_create()!!
    lib.mpv_set_option_string(h, "vo", "null")
    lib.mpv_set_option_string(h, "ao", "null")
    lib.mpv_initialize(h)
    lib.mpv_command(h, arrayOf("loadfile", path, "replace", null))
    val mem = com.sun.jna.Memory(8)
    fun d(name: String) = if (lib.mpv_get_property(h, name, 5, mem) == 0) mem.getDouble(0) else -1.0
    Thread.sleep(3000)
    val dur = d("duration")
    println("file dur=%.1f pos=%.1f".format(dur, d("time-pos")))
    if (dur > 0) {
        lib.mpv_command(h, arrayOf("seek", (dur / 2).toString(), "absolute", null))
        Thread.sleep(2500)
        println("after seek pos=%.1f".format(d("time-pos")))
    }
    lib.mpv_terminate_destroy(h)
}

fun runAnime4KProbe(path: String, modeName: String, levelName: String) {
    val frame = javax.swing.JFrame("a4k-probe")
    val canvas = java.awt.Canvas().apply { background = java.awt.Color.BLACK }
    frame.contentPane.add(canvas)
    frame.setSize(1600, 900)
    frame.isVisible = true
    Thread.sleep(500)
    val c = com.anixart.desktop.player.MpvController()
    javax.swing.SwingUtilities.invokeAndWait { c.attachCanvas(canvas) }
    c.setMute(true)
    c.play(path, 120.0)
    Thread.sleep(4000)
    val out = java.io.File(System.getProperty("java.io.tmpdir"), "a4k")
    out.mkdirs()
    c.setPaused(true)
    Thread.sleep(500)
    c.command("screenshot-to-file", java.io.File(out, "off.png").absolutePath, "window")
    val mode = com.anixart.desktop.player.Anime4K.mode(modeName)
    val level = com.anixart.desktop.player.Anime4K.level(levelName)
    c.setAnime4K(mode, level)
    Thread.sleep(4000)
    println("glsl-shaders=" + c.propertyString("glsl-shaders"))
    println("status=" + c.anime4kStatus)
    c.command("screenshot-to-file", java.io.File(out, "on.png").absolutePath, "window")
    c.setPaused(false)
    Thread.sleep(8000)
    println("pos=" + c.propertyString("time-pos") + " drops=" + c.propertyString("frame-drop-count") +
        " vo-drops=" + c.propertyString("vo-drop-frame-count") + " fps=" + c.propertyString("estimated-display-fps") +
        " container-fps=" + c.propertyString("container-fps"))
    println("after-play status=" + c.anime4kStatus + " shaders=" + c.propertyString("glsl-shaders")?.split(';')?.size)
    c.setAnime4K(com.anixart.desktop.player.Anime4K.Mode.OFF, level)
    Thread.sleep(1000)
    println("off glsl-shaders='" + c.propertyString("glsl-shaders") + "'")
    println("shots: " + out.absolutePath)
    c.release()
    frame.dispose()
}

fun runFullscreenProbe() {
    fun ui(block: () -> Unit) = javax.swing.SwingUtilities.invokeAndWait(block)
    val screen = java.awt.GraphicsEnvironment.getLocalGraphicsEnvironment().defaultScreenDevice.defaultConfiguration.bounds
    val frame = javax.swing.JFrame("fs-probe")
    val canvas = java.awt.Canvas()
    ui { frame.contentPane.add(canvas); frame.setBounds(200, 150, 900, 600); frame.isVisible = true }
    Thread.sleep(700)
    for (maximized in listOf(false, true)) {
        if (maximized) { ui { frame.extendedState = java.awt.Frame.MAXIMIZED_BOTH }; Thread.sleep(700) }
        val before = frame.bounds
        println("--- ${if (maximized) "развёрнутое" else "обычное"} окно: до=$before state=${frame.extendedState}")
        ui { println("enter=" + BorderlessFullscreen.enter(frame)) }
        Thread.sleep(800)
        println("в полном экране: frame=${frame.bounds} insets=${frame.insets} canvas=${canvas.width}x${canvas.height} экран=${screen.width}x${screen.height}")
        val other = javax.swing.JFrame("other")
        ui { other.setBounds(300, 300, 400, 300); other.isVisible = true; other.toFront(); other.requestFocus() }
        Thread.sleep(1200)
        println("после клика в другое окно: iconified=${(frame.extendedState and java.awt.Frame.ICONIFIED) != 0} showing=${frame.isShowing} frame=${frame.bounds}")
        ui { other.dispose() }
        ui { BorderlessFullscreen.exit(frame) }
        Thread.sleep(900)
        println("после выхода: frame=${frame.bounds} insets=${frame.insets} state=${frame.extendedState} (MAXIMIZED_BOTH=${java.awt.Frame.MAXIMIZED_BOTH})")
    }
    ui { frame.dispose() }
}

fun runHostProbe() = runBlocking {
    val host = com.anixart.desktop.data.api.ApiHost
    val settings = com.anixart.desktop.data.session.AppSettings
    val before = settings.data.altApiUrl
    val api = AnixartApiClient()
    try {
        host.disableAlternative()
        println("main ${host.current}: озвучек ${api.getVoiceoverTypes(21L).size}, ошибка ${api.lastError}")
        println("enable: ${host.enableAlternative()}")
        println("alt ${host.current}: озвучек ${api.getVoiceoverTypes(21L).size}, ошибка ${api.lastError}")
    } finally {
        settings.update { it.copy(altApiUrl = before) }
    }
}

fun runSecureStoreProbe() {
    val store = com.anixart.desktop.data.session.SecureStore
    println("DPAPI доступен: ${store.isAvailable}")
    val plain = "{\"token\":\"probe-${java.util.UUID.randomUUID()}\"}".toByteArray()
    val enc = store.protect(plain)
    println("зашифровано: ${enc?.size} байт, открытый текст внутри: ${enc?.let { String(it, Charsets.ISO_8859_1).contains("probe-") }}")
    val dec = enc?.let { store.unprotect(it) }
    println("расшифровка совпала: ${dec?.contentEquals(plain)}")
    val broken = enc?.copyOf()?.also { it[it.size / 2] = (it[it.size / 2] + 1).toByte() }
    println("испорченный файл отвергнут: ${broken?.let { store.unprotect(it) } == null}")

    listOf("https://anixart.tv/x", "http://t.me/a", "file://evil/share", "file:///C:/Windows", "search-ms:query=x",
        "ms-msdt:/id", "javascript:alert(1)", "\\\\evil\\share", "https:///nohost", " HTTPS://Example.com ").forEach {
        println("ссылка ${it.trim()} -> ${if (com.anixart.desktop.ui.SafeLinks.isSafe(it)) "открывается" else "блок"}")
    }
    val home = kotlin.io.path.createTempDirectory("anixart-secure-probe").toFile()
    try {
        System.setProperty("user.home", home.absolutePath)
        val dir = com.anixart.desktop.data.session.AppPaths.dataDir
        java.io.File(dir, "session.json").writeText("{\"token\":\"fake-probe-token\",\"profileId\":1,\"login\":\"probe\"}")
        val sm = com.anixart.desktop.data.session.SessionManager
        println("перенос: сессия прочитана = ${sm.currentSession?.login}, session.json остался = ${java.io.File(dir, "session.json").exists()}")
        val dat = java.io.File(dir, "session.dat")
        println("session.dat есть = ${dat.exists()}, токен виден в файле = ${dat.readBytes().toString(Charsets.ISO_8859_1).contains("fake-probe-token")}")
        println("повторная загрузка: ${sm.loadSession()?.token == "fake-probe-token"}")
        sm.clearSession()
        println("после выхода файлов нет: ${!dat.exists() && !java.io.File(dir, "session.json").exists()}")
    } finally {
        home.deleteRecursively()
    }
}
