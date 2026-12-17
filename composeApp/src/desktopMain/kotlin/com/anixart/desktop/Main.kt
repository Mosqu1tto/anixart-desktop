package com.anixart.desktop

import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Window
import androidx.compose.ui.window.WindowState
import androidx.compose.ui.window.application
import com.anixart.desktop.ui.AnixartApp

fun main(args: Array<String>) {
    System.setProperty("jna.encoding", "UTF-8")
    if (args.firstOrNull() == "--probe") {
        runProbe(args.drop(1).mapNotNull { it.toLongOrNull() }.ifEmpty { listOf(1L) })
        return
    }
    if (args.firstOrNull() == "--api-probe") {
        runApiProbe()
        return
    }
    if (args.firstOrNull() == "--host-probe") {
        runHostProbe()
        return
    }
    if (args.firstOrNull() == "--secure-probe") {
        runSecureStoreProbe()
        return
    }
    if (args.firstOrNull() == "--mpv-file") {
        runMpvFileProbe(args[1]); kotlin.system.exitProcess(0)
    }
    if (args.firstOrNull() == "--fs-probe") {
        runFullscreenProbe(); kotlin.system.exitProcess(0)
    }
    if (args.firstOrNull() == "--a4k-probe") {
        runAnime4KProbe(args[1], args.getOrElse(2) { "A" }, args.getOrElse(3) { "BALANCED" }); kotlin.system.exitProcess(0)
    }
    if (args.firstOrNull() == "--dl-probe") {
        runDownloadProbe(args.getOrNull(1)?.toLongOrNull() ?: 21L, args.getOrNull(2) == "keep")
        kotlin.system.exitProcess(0)
    }
    if (args.firstOrNull() == "--mpv-probe") {
        runMpvProbe(args.getOrNull(1)?.toLongOrNull() ?: 21L)
        return
    }
    if (System.getProperty("compose.layers.type") == null) {
        System.setProperty("compose.layers.type", "WINDOW")
    }
    java.awt.Toolkit.getDefaultToolkit().addAWTEventListener({ e ->
        if (e.id == java.awt.event.WindowEvent.WINDOW_OPENED) {
            val d = e.source as? javax.swing.JDialog
            if (d != null && d.isUndecorated && d.isAlwaysOnTop && d.owner != null) d.isAlwaysOnTop = false
        }
    }, java.awt.AWTEvent.WINDOW_EVENT_MASK)
    application {
        val windowState = androidx.compose.ui.window.rememberWindowState(width = 1280.dp, height = 800.dp)
        Window(
            onCloseRequest = ::exitApplication,
            title = "Anixart",
            icon = androidx.compose.ui.res.painterResource("icon.png"),
            state = windowState
        ) {
            com.anixart.desktop.ui.theme.AnixartTheme {
                val background = androidx.compose.material3.MaterialTheme.colorScheme.background
                androidx.compose.runtime.LaunchedEffect(background) { WindowChrome.apply(window, background) }
            }
            var isFullscreen by androidx.compose.runtime.remember { androidx.compose.runtime.mutableStateOf(false) }
            val fullscreen = androidx.compose.runtime.remember(window) {
                com.anixart.desktop.ui.FullscreenController(
                    isOn = { isFullscreen },
                    set = { on ->
                        if (on != isFullscreen) {
                            if (BorderlessFullscreen.isSupported) {
                                if (on) { if (BorderlessFullscreen.enter(window)) isFullscreen = true }
                                else { BorderlessFullscreen.exit(window); isFullscreen = false }
                            } else {
                                windowState.placement = if (on) androidx.compose.ui.window.WindowPlacement.Fullscreen
                                    else androidx.compose.ui.window.WindowPlacement.Floating
                                isFullscreen = on
                            }
                        }
                    }
                )
            }
            androidx.compose.runtime.CompositionLocalProvider(com.anixart.desktop.ui.LocalFullscreen provides fullscreen) {
                AnixartApp()
            }
        }
    }
}
