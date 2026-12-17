package com.anixart.desktop

import com.sun.jna.Native
import com.sun.jna.Pointer
import com.sun.jna.Structure
import com.sun.jna.win32.StdCallLibrary
import java.awt.Window

object BorderlessFullscreen {
    @Structure.FieldOrder("left", "top", "right", "bottom")
    open class Rect : Structure() {
        @JvmField var left = 0
        @JvmField var top = 0
        @JvmField var right = 0
        @JvmField var bottom = 0
    }

    @Structure.FieldOrder("cbSize", "rcMonitor", "rcWork", "dwFlags")
    open class MonitorInfo : Structure() {
        @JvmField var cbSize = 40
        @JvmField var rcMonitor = Rect()
        @JvmField var rcWork = Rect()
        @JvmField var dwFlags = 0
    }

    @Suppress("FunctionName")
    private interface User32 : StdCallLibrary {
        fun GetWindowLongPtrW(hwnd: Pointer, index: Int): Long
        fun SetWindowLongPtrW(hwnd: Pointer, index: Int, value: Long): Long
        fun GetWindowRect(hwnd: Pointer, rect: Rect): Boolean
        fun IsZoomed(hwnd: Pointer): Boolean
        fun MonitorFromWindow(hwnd: Pointer, flags: Int): Pointer?
        fun GetMonitorInfoW(monitor: Pointer, info: MonitorInfo): Boolean
        fun SetWindowPos(hwnd: Pointer, after: Pointer?, x: Int, y: Int, cx: Int, cy: Int, flags: Int): Boolean
        fun SendMessageW(hwnd: Pointer, msg: Int, wParam: Long, lParam: Long): Long
    }

    private const val GWL_STYLE = -16
    private const val GWL_EXSTYLE = -20
    private const val WS_CAPTION = 0x00C00000L
    private const val WS_THICKFRAME = 0x00040000L
    private const val WS_EX_DLGMODALFRAME = 0x00000001L
    private const val WS_EX_WINDOWEDGE = 0x00000100L
    private const val WS_EX_CLIENTEDGE = 0x00000200L
    private const val WS_EX_STATICEDGE = 0x00020000L
    private const val MONITOR_DEFAULTTONEAREST = 2
    private const val SWP_NOZORDER = 0x0004
    private const val SWP_NOACTIVATE = 0x0010
    private const val SWP_FRAMECHANGED = 0x0020
    private const val WM_SYSCOMMAND = 0x0112
    private const val SC_MAXIMIZE = 0xF030L
    private const val SC_RESTORE = 0xF120L

    val isSupported: Boolean = System.getProperty("os.name").orEmpty().lowercase().contains("win")

    private val user32: User32? by lazy { runCatching { Native.load("user32", User32::class.java) }.getOrNull() }

    private class Saved(val style: Long, val exStyle: Long, val rect: Rect, val maximized: Boolean)
    private var saved: Saved? = null

    val isActive: Boolean get() = saved != null

    fun enter(window: Window): Boolean {
        if (saved != null) return true
        val u = user32 ?: return false
        val hwnd = runCatching { Native.getComponentPointer(window) }.getOrNull() ?: return false
        val maximized = u.IsZoomed(hwnd)
        if (maximized) u.SendMessageW(hwnd, WM_SYSCOMMAND, SC_RESTORE, 0)
        val rect = Rect().also { u.GetWindowRect(hwnd, it) }
        val style = u.GetWindowLongPtrW(hwnd, GWL_STYLE)
        val exStyle = u.GetWindowLongPtrW(hwnd, GWL_EXSTYLE)
        saved = Saved(style, exStyle, rect, maximized)

        u.SetWindowLongPtrW(hwnd, GWL_STYLE, style and (WS_CAPTION or WS_THICKFRAME).inv())
        u.SetWindowLongPtrW(
            hwnd, GWL_EXSTYLE,
            exStyle and (WS_EX_DLGMODALFRAME or WS_EX_WINDOWEDGE or WS_EX_CLIENTEDGE or WS_EX_STATICEDGE).inv()
        )
        val monitor = u.MonitorFromWindow(hwnd, MONITOR_DEFAULTTONEAREST)
        val info = MonitorInfo()
        if (monitor == null || !u.GetMonitorInfoW(monitor, info)) {
            exit(window)
            return false
        }
        val m = info.rcMonitor
        u.SetWindowPos(hwnd, null, m.left, m.top, m.right - m.left, m.bottom - m.top, SWP_NOZORDER or SWP_NOACTIVATE or SWP_FRAMECHANGED)
        return true
    }

    fun exit(window: Window) {
        val s = saved ?: return
        saved = null
        val u = user32 ?: return
        val hwnd = runCatching { Native.getComponentPointer(window) }.getOrNull() ?: return
        u.SetWindowLongPtrW(hwnd, GWL_STYLE, s.style)
        u.SetWindowLongPtrW(hwnd, GWL_EXSTYLE, s.exStyle)
        val r = s.rect
        u.SetWindowPos(hwnd, null, r.left, r.top, r.right - r.left, r.bottom - r.top, SWP_NOZORDER or SWP_NOACTIVATE or SWP_FRAMECHANGED)
        if (s.maximized) u.SendMessageW(hwnd, WM_SYSCOMMAND, SC_MAXIMIZE, 0)
    }
}
