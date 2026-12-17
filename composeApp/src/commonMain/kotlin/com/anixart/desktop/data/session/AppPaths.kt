package com.anixart.desktop.data.session

import java.io.File

object AppPaths {
    val dataDir: File by lazy { File(System.getProperty("user.home"), ".anixart").apply { mkdirs() } }

    val webDataDir: File get() = File(System.getProperty("user.home"), ".anixart-desktop/edge-webview2-data")
}
