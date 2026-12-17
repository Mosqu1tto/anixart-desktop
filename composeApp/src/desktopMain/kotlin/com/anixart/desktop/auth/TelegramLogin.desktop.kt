package com.anixart.desktop.auth

import com.anixart.desktop.player.SwtEdgeHost
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.suspendCancellableCoroutine
import org.eclipse.swt.SWT
import org.eclipse.swt.browser.Browser
import org.eclipse.swt.browser.LocationEvent
import org.eclipse.swt.browser.LocationListener
import org.eclipse.swt.layout.FillLayout
import org.eclipse.swt.widgets.Shell
import java.net.URI
import kotlin.coroutines.resume

actual suspend fun openTelegramLoginWindow(authUrl: String, redirectHost: String): String? =
    suspendCancellableCoroutine { cont ->
        var shellRef: Shell? = null
        var done = false
        fun finish(result: String?) {
            if (done) return
            done = true
            if (cont.isActive) cont.resume(result)
        }
        SwtEdgeHost.post { display ->
            try {
                val shell = Shell(display, SWT.SHELL_TRIM or SWT.ON_TOP)
                shellRef = shell
                shell.text = "Вход через Telegram"
                shell.layout = FillLayout()
                shell.setSize(560, 720)
                display.primaryMonitor?.bounds?.let { b -> shell.setLocation(b.x + (b.width - 560) / 2, b.y + (b.height - 720) / 2) }
                val browser = Browser(shell, SWT.EDGE)
                fun check(url: String?): Boolean {
                    val host = runCatching { URI(url ?: return false).host }.getOrNull() ?: return false
                    if (!host.equals(redirectHost, ignoreCase = true)) return false
                    finish(url)
                    display.asyncExec { if (!shell.isDisposed) shell.dispose() }
                    return true
                }
                browser.addLocationListener(object : LocationListener {
                    override fun changing(event: LocationEvent) { if (check(event.location)) event.doit = false }
                    override fun changed(event: LocationEvent) { check(event.location) }
                })
                shell.addListener(SWT.Dispose) { finish(null) }
                browser.url = authUrl
                shell.open()
                shell.forceActive()
            } catch (t: Throwable) {
                t.printStackTrace()
                finish(null)
            }
        }
        cont.invokeOnCancellation {
            SwtEdgeHost.post { shellRef?.takeIf { !it.isDisposed }?.dispose() }
        }
    }
