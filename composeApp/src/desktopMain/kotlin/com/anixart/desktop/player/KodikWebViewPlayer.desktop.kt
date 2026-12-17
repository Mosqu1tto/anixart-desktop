package com.anixart.desktop.player

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.awt.SwingPanel
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.anixart.desktop.ui.theme.AnixLavender
import com.anixart.desktop.ui.theme.AnixPrimary
import com.anixart.desktop.ui.theme.AnixTextSecondary
import org.eclipse.swt.SWT
import org.eclipse.swt.awt.SWT_AWT
import org.eclipse.swt.browser.Browser
import org.eclipse.swt.browser.BrowserFunction
import org.eclipse.swt.browser.LocationEvent
import org.eclipse.swt.browser.LocationListener
import org.eclipse.swt.browser.ProgressEvent
import org.eclipse.swt.browser.ProgressListener
import org.eclipse.swt.layout.FillLayout
import org.eclipse.swt.widgets.Display
import org.eclipse.swt.widgets.Shell
import java.awt.Canvas
import java.awt.event.ComponentAdapter
import java.awt.event.ComponentEvent
import java.awt.event.HierarchyEvent
import java.io.File
import java.net.URI
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import java.awt.Color as AwtColor

internal object SwtEdgeHost {
    @Volatile
    private var display: Display? = null

    @Synchronized
    fun ensureDisplay(): Display {
        display?.takeIf { !it.isDisposed }?.let { return it }

        val edgeDataDir = com.anixart.desktop.data.session.AppPaths.webDataDir
        edgeDataDir.mkdirs()
        System.setProperty("org.eclipse.swt.browser.EdgeDataDir", edgeDataDir.absolutePath)
        System.setProperty("org.eclipse.swt.browser.DefaultType", "edge")
        System.setProperty(
            "org.eclipse.swt.browser.EdgeArgs",
            "--autoplay-policy=no-user-gesture-required --disable-features=msSmartScreenProtection"
        )

        val latch = CountDownLatch(1)
        var created: Display? = null
        val thread = Thread({
            val d = Display()
            created = d
            display = d
            latch.countDown()
            while (!d.isDisposed) {
                try {
                    if (!d.readAndDispatch()) d.sleep()
                } catch (t: Throwable) {
                    t.printStackTrace()
                }
            }
        }, "SWT-Edge-WebView2")
        thread.isDaemon = true
        thread.start()
        latch.await()
        return created!!
    }

    fun post(block: (Display) -> Unit) {
        val d = ensureDisplay()
        if (d.isDisposed) return
        d.asyncExec { if (!d.isDisposed) block(d) }
    }

    fun postAndWait(timeoutMs: Long, block: (Display) -> Unit) {
        val latch = CountDownLatch(1)
        post {
            try {
                block(it)
            } finally {
                latch.countDown()
            }
        }
        latch.await(timeoutMs, TimeUnit.MILLISECONDS)
    }
}

private val adHosts: Set<String> by lazy {
    val stream = Thread.currentThread().contextClassLoader?.getResourceAsStream("adblock.txt")
        ?: SwtEdgeHost::class.java.getResourceAsStream("/adblock.txt")
    stream?.bufferedReader()?.readLines()?.map { it.trim() }?.filter { it.isNotEmpty() }?.toSet() ?: emptySet()
}

private fun isAdUrl(url: String?): Boolean {
    if (url.isNullOrBlank()) return false
    val host = runCatching { URI(url).host }.getOrNull() ?: return false
    return adHosts.any { host == it || host.endsWith(".$it") }
}

private const val ENDED_HOOK_JS = """
(function(){
  if (window.__anixHooked) return; window.__anixHooked = true;
  function fire(){ try { if (!window.__anixEndedFired) { window.__anixEndedFired = true; anixartEnded(); } } catch(e){} }
  window.addEventListener('message', function(e){
    try {
      var d = e.data; if (typeof d === 'string') { try { d = JSON.parse(d); } catch(_){} }
      if (d && (d.key === 'kodik_player_video_ended' || d.event === 'ended')) fire();
      if (d && d.key === 'kodik_player_time_update') window.__anixEndedFired = false;
    } catch(_){}
  });
  function hook(v){ if (v.__anixHooked) return; v.__anixHooked = true;
    v.addEventListener('ended', fire);
    v.addEventListener('play', function(){ window.__anixEndedFired = false; });
  }
  setInterval(function(){ document.querySelectorAll('video').forEach(hook); }, 1000);
})();
"""

private class EdgeCanvas : Canvas() {
    @Volatile var shell: Shell? = null
    @Volatile var browser: Browser? = null
    @Volatile var disposed = false

    init {
        background = AwtColor.BLACK
    }

    fun disposeBrowser() {
        val s = shell
        shell = null
        browser = null
        if (s != null) {
            SwtEdgeHost.postAndWait(1500) { if (!s.isDisposed) s.dispose() }
        }
    }

    override fun removeNotify() {
        disposeBrowser()
        super.removeNotify()
    }
}

@Composable
actual fun KodikWebViewPlayer(
    embedUrl: String,
    modifier: Modifier,
    onEnded: (() -> Unit)?
) {
    val currentUrl by rememberUpdatedState(embedUrl)
    val currentOnEnded by rememberUpdatedState(onEnded)
    var errorMessage by remember { mutableStateOf<String?>(null) }
    var isLoading by remember { mutableStateOf(true) }
    val canvasHolder = remember { arrayOfNulls<EdgeCanvas>(1) }

    LaunchedEffect(embedUrl) {
        val b = canvasHolder[0]?.browser ?: return@LaunchedEffect
        isLoading = true
        SwtEdgeHost.post {
            if (!b.isDisposed && b.url != embedUrl) b.url = embedUrl
        }
    }

    DisposableEffect(Unit) {
        onDispose {
            canvasHolder[0]?.let {
                it.disposed = true
                it.disposeBrowser()
            }
        }
    }

    Box(modifier = modifier.fillMaxSize().background(Color.Black)) {
        if (errorMessage != null) {
            Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.padding(24.dp)) {
                    Icon(Icons.Default.Warning, null, tint = AnixPrimary, modifier = Modifier.size(48.dp))
                    Spacer(modifier = Modifier.height(12.dp))
                    Text("Ошибка запуска Edge WebView2", color = Color.White, fontSize = 15.sp, fontWeight = FontWeight.Bold)
                    Spacer(modifier = Modifier.height(6.dp))
                    Text(errorMessage ?: "", color = AnixTextSecondary, fontSize = 12.sp)
                    Spacer(modifier = Modifier.height(6.dp))
                    Text(
                        "Установите Microsoft Edge WebView2 Runtime или переключитесь на встроенный плеер",
                        color = AnixTextSecondary, fontSize = 12.sp
                    )
                }
            }
        } else {
            SwingPanel(
                background = Color.Black,
                modifier = Modifier.fillMaxSize(),
                factory = {
                    val canvas = EdgeCanvas()
                    canvasHolder[0] = canvas
                    var requested = false

                    fun tryInit() {
                        if (requested || canvas.disposed) return
                        if (!canvas.isDisplayable || !canvas.isShowing || canvas.width <= 0 || canvas.height <= 0) return
                        requested = true
                        val w = canvas.width
                        val h = canvas.height
                        SwtEdgeHost.post { display ->
                            if (canvas.disposed || !canvas.isDisplayable) return@post
                            try {
                                val shell = SWT_AWT.new_Shell(display, canvas)
                                shell.background = display.getSystemColor(SWT.COLOR_BLACK)
                                shell.layout = FillLayout()
                                shell.setSize(w, h)

                                val browser = Browser(shell, SWT.EDGE)
                                browser.addOpenWindowListener { event -> event.required = true }
                                browser.addLocationListener(object : LocationListener {
                                    override fun changing(event: LocationEvent) {
                                        if (isAdUrl(event.location)) {
                                            println("[WebView2] Blocked ad navigation: ${event.location}")
                                            event.doit = false
                                        }
                                    }

                                    override fun changed(event: LocationEvent) {
                                        println("[WebView2] Location: ${event.location}")
                                    }
                                })
                                object : BrowserFunction(browser, "anixartEnded") {
                                    override fun function(arguments: Array<out Any>?): Any? {
                                        println("[WebView2] video ended")
                                        javax.swing.SwingUtilities.invokeLater { currentOnEnded?.invoke() }
                                        return null
                                    }
                                }
                                browser.addProgressListener(object : ProgressListener {
                                    override fun changed(event: ProgressEvent) {}
                                    override fun completed(event: ProgressEvent) {
                                        isLoading = false
                                        runCatching { browser.execute(ENDED_HOOK_JS) }
                                    }
                                })
                                browser.url = currentUrl

                                shell.open()
                                shell.layout(true, true)

                                if (canvas.disposed) {
                                    shell.dispose()
                                    return@post
                                }
                                canvas.shell = shell
                                canvas.browser = browser
                                println("[WebView2] Created ${w}x$h, loading: $currentUrl")
                            } catch (t: Throwable) {
                                t.printStackTrace()
                                isLoading = false
                                errorMessage = t.message ?: t::class.java.simpleName
                            }
                        }
                    }

                    canvas.addHierarchyListener { e ->
                        if (e.changeFlags and (HierarchyEvent.SHOWING_CHANGED or HierarchyEvent.DISPLAYABILITY_CHANGED).toLong() != 0L) {
                            javax.swing.SwingUtilities.invokeLater { tryInit() }
                        }
                    }
                    canvas.addComponentListener(object : ComponentAdapter() {
                        override fun componentResized(e: ComponentEvent) {
                            tryInit()
                            val s = canvas.shell ?: return
                            val w = canvas.width
                            val h = canvas.height
                            if (w > 0 && h > 0) {
                                SwtEdgeHost.post { if (!s.isDisposed) { s.setSize(w, h); s.layout(true, true) } }
                            }
                        }

                        override fun componentShown(e: ComponentEvent) = tryInit()
                    })
                    javax.swing.SwingUtilities.invokeLater { tryInit() }
                    canvas
                }
            )
            if (isLoading) {
                Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    CircularProgressIndicator(color = AnixLavender, modifier = Modifier.size(36.dp))
                }
            }
        }
    }
}
