package com.anixart.desktop.ui

import androidx.compose.runtime.staticCompositionLocalOf

class FullscreenController(
    private val isOn: () -> Boolean = { false },
    private val set: (Boolean) -> Unit = {}
) {
    val isFullscreen: Boolean get() = isOn()
    fun setFullscreen(value: Boolean) = set(value)
    fun toggle() = set(!isOn())
}

val LocalFullscreen = staticCompositionLocalOf { FullscreenController() }
