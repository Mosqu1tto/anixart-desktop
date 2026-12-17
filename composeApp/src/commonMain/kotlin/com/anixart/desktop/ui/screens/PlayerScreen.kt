package com.anixart.desktop.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.focusable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.PlaylistPlay
import androidx.compose.material.icons.automirrored.filled.VolumeOff
import androidx.compose.material.icons.automirrored.filled.VolumeUp
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.key.*
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.awt.SwingPanel
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.MutableTransitionState
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.input.pointer.PointerEventType
import androidx.compose.ui.input.pointer.onPointerEvent
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.ui.input.pointer.PointerIcon
import androidx.compose.ui.input.pointer.pointerHoverIcon
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.window.Popup
import androidx.compose.ui.window.PopupProperties
import kotlinx.coroutines.delay
import java.awt.MouseInfo
import com.anixart.desktop.data.model.AnixRelease
import com.anixart.desktop.data.model.EpisodeItem
import com.anixart.desktop.data.model.ResolvedStream
import com.anixart.desktop.player.KodikWebViewPlayer
import com.anixart.desktop.player.MpvController
import com.anixart.desktop.player.Anime4K
import com.anixart.desktop.data.session.AppSettings
import com.anixart.desktop.ui.theme.*
import java.awt.Canvas
import java.awt.Color as AwtColor
import javax.swing.SwingUtilities

private enum class ResizeMode(val label: String, val keepAspect: Boolean, val panscan: Double) {
    FIT("По экрану", true, 0.0),
    CROP("Обрезать", true, 1.0),
    FILL("Растянуть", false, 0.0)
}

@OptIn(ExperimentalComposeUiApi::class)
@Composable
fun PlayerScreen(
    release: AnixRelease,
    stream: ResolvedStream,
    episodes: List<EpisodeItem> = emptyList(),
    defaultQuality: String = AppSettings.data.defaultQuality,
    autoNextEpisode: Boolean = AppSettings.data.autoNextEpisode,
    onSelectEpisode: ((EpisodeItem) -> Unit)? = null,
    onClose: () -> Unit,
    onNextEpisode: (() -> Unit)? = null,
    onPrevEpisode: (() -> Unit)? = null,
    onSyncProgress: ((releaseId: Long, sourceId: Long, position: Int) -> Unit)? = null
) {
    var selectedQuality by remember(stream) {
        mutableStateOf(AppSettings.pickQuality(stream.qualities.keys, defaultQuality) ?: stream.defaultQuality)
    }
    val useWebView = stream.embedUrl != null && !stream.canPlayNative
    var useDirect by remember(stream) { mutableStateOf(false) }
    val sourceMap = if (useDirect && stream.directQualities.isNotEmpty()) stream.directQualities else stream.qualities
    val currentUrl = sourceMap[selectedQuality] ?: sourceMap.values.firstOrNull() ?: ""

    val mpv = remember(useWebView) { MpvController() }
    val focusRequester = remember { FocusRequester() }
    val fullscreen = com.anixart.desktop.ui.LocalFullscreen.current
    DisposableEffect(Unit) { onDispose { fullscreen.setFullscreen(false) } }

    var isMuted by remember { mutableStateOf(false) }
    var volume by remember { mutableStateOf(AppSettings.data.volume) }
    var playbackSpeed by remember { mutableStateOf(AppSettings.data.playbackSpeed) }
    var resizeMode by remember { mutableStateOf(ResizeMode.FIT) }
    var showSpeedMenu by remember { mutableStateOf(false) }
    var showEnhanceMenu by remember { mutableStateOf(false) }
    var enhanceMode by remember { mutableStateOf(Anime4K.mode(AppSettings.data.anime4kMode)) }
    var enhanceLevel by remember { mutableStateOf(Anime4K.level(AppSettings.data.anime4kLevel)) }
    var showEpisodeDrawer by remember { mutableStateOf(false) }
    var isDragging by remember { mutableStateOf(false) }
    var dragFraction by remember { mutableStateOf(0f) }
    var endedCounter by remember { mutableStateOf(0) }
    val currentOnNext by rememberUpdatedState(onNextEpisode)
    val currentAutoNext by rememberUpdatedState(autoNextEpisode)

    fun formatTime(sec: Double): String {
        if (sec <= 0.0 || sec.isNaN()) return "00:00"
        val totalSec = sec.toInt()
        val h = totalSec / 3600
        val m = (totalSec % 3600) / 60
        val s = totalSec % 60
        return if (h > 0) "%d:%02d:%02d".format(h, m, s) else "%02d:%02d".format(m, s)
    }

    val episodeKey = Triple(release.id, stream.sourceId, stream.position)
    var loadedKey by remember(mpv) { mutableStateOf<Triple<Long, Long, Int>?>(null) }

    fun savePosition() {
        if (useWebView || !mpv.hasStarted || loadedKey != episodeKey) return
        AppSettings.savePosition(release.id, stream.sourceId, stream.position, mpv.positionSec, mpv.durationSec)
    }

    LaunchedEffect(Unit) {
        focusRequester.requestFocus()
    }

    LaunchedEffect(endedCounter) {
        if (endedCounter > 0 && currentAutoNext) {
            currentOnNext?.invoke()
        }
    }

    LaunchedEffect(mpv, currentUrl, useWebView) {
        if (useWebView || currentUrl.isBlank() || !mpv.isAvailable) return@LaunchedEffect
        mpv.onEndOfFile = { endedCounter++ }
        val previous = loadedKey
        val sameEpisode = previous == episodeKey
        if (previous != null && !sameEpisode && mpv.hasStarted && mpv.positionSec > 1) {
            AppSettings.savePosition(previous.first, previous.second, previous.third, mpv.positionSec, mpv.durationSec)
        }
        val resume = AppSettings.savedPosition(release.id, stream.sourceId, stream.position)
        val start = if (sameEpisode && mpv.hasStarted && mpv.positionSec > 1) mpv.positionSec else resume
        loadedKey = episodeKey
        mpv.play(currentUrl, start, stream.referer, stream.cookie, stream.userAgent)
        mpv.setVolume(volume)
        mpv.setSpeed(playbackSpeed)
    }

    LaunchedEffect(mpv, enhanceMode, enhanceLevel) {
        mpv.setAnime4K(enhanceMode, enhanceLevel)
    }

    LaunchedEffect(mpv.lastError) {
        if (mpv.lastError != null && !useDirect && stream.directQualities.isNotEmpty()) {
            println("[Player] HLS failed, retrying with direct MP4")
            useDirect = true
        }
    }

    LaunchedEffect(mpv, stream) {
        while (true) {
            kotlinx.coroutines.delay(5000)
            savePosition()
        }
    }

    LaunchedEffect(stream.sourceId, stream.position) {
        if (stream.sourceId != 0L) {
            onSyncProgress?.invoke(release.id, stream.sourceId, stream.position)
        }
    }

    DisposableEffect(mpv) {
        onDispose {
            savePosition()
            mpv.stop()
            mpv.release()
        }
    }

    val currentFraction = if (isDragging) {
        dragFraction
    } else if (mpv.durationSec > 0.0) {
        (mpv.positionSec / mpv.durationSec).toFloat().coerceIn(0f, 1f)
    } else {
        0f
    }

    var controlsVisible by remember { mutableStateOf(true) }
    var lastActivity by remember { mutableStateOf(System.currentTimeMillis()) }
    var videoCanvas by remember { mutableStateOf<Canvas?>(null) }
    var videoSize by remember { mutableStateOf(IntSize.Zero) }
    fun poke() {
        lastActivity = System.currentTimeMillis()
        controlsVisible = true
    }

    LaunchedEffect(useWebView) {
        if (useWebView) return@LaunchedEffect
        var last: java.awt.Point? = null
        while (true) {
            delay(120)
            val p = runCatching { MouseInfo.getPointerInfo()?.location }.getOrNull() ?: continue
            if (last != null && p != last) {
                val c = videoCanvas
                val inside = c != null && c.isShowing && runCatching {
                    val o = c.locationOnScreen
                    p.x >= o.x && p.x < o.x + c.width && p.y >= o.y && p.y < o.y + c.height
                }.getOrDefault(false)
                if (inside) poke()
            }
            last = p
        }
    }

    val keepVisible = !mpv.hasStarted || !mpv.isPlaying || showSpeedMenu || showEnhanceMenu || showEpisodeDrawer || isDragging || mpv.lastError != null
    LaunchedEffect(lastActivity, keepVisible) {
        if (keepVisible) {
            controlsVisible = true
            return@LaunchedEffect
        }
        delay(CONTROLS_HIDE_DELAY_MS)
        controlsVisible = false
    }

    val nativeMode = !useWebView && stream.canPlayNative && mpv.isAvailable

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color.Black)
            .focusRequester(focusRequester)
            .focusable()
            .onPreviewKeyEvent { event ->
                if (event.type == KeyEventType.KeyDown) {
                    poke()
                    when (event.key) {
                        Key.Spacebar -> { mpv.togglePause(); true }
                        Key.DirectionLeft -> { mpv.seekRelative(-10.0); true }
                        Key.DirectionRight -> { mpv.seekRelative(10.0); true }
                        Key.F -> { fullscreen.toggle(); true }
                        Key.Escape -> {
                            if (fullscreen.isFullscreen && !showSpeedMenu && !showEnhanceMenu && !showEpisodeDrawer) fullscreen.setFullscreen(false)
                            else if (showSpeedMenu || showEnhanceMenu) { showSpeedMenu = false; showEnhanceMenu = false }
                            else if (showEpisodeDrawer) showEpisodeDrawer = false else { mpv.stop(); onClose() }
                            true
                        }
                        else -> false
                    }
                } else false
            }
    ) {
        if (nativeMode) {
            Box(Modifier.fillMaxSize().onSizeChanged { videoSize = it }) {
                SwingPanel(
                    background = Color.Black,
                    modifier = Modifier.fillMaxSize(),
                    factory = {
                        Canvas().apply {
                            background = AwtColor.BLACK
                            videoCanvas = this
                            addHierarchyListener {
                                SwingUtilities.invokeLater {
                                    if (isDisplayable && isShowing) mpv.attachCanvas(this)
                                }
                            }
                        }
                    }
                )

                val overlayState = remember { MutableTransitionState(true) }
                overlayState.targetState = controlsVisible
                if (videoSize != IntSize.Zero) {
                    Popup(alignment = Alignment.TopStart, properties = PopupProperties(focusable = false)) {
                        val density = LocalDensity.current
                        Box(
                            Modifier
                                .size(with(density) { videoSize.width.toDp() }, with(density) { videoSize.height.toDp() })
                                .background(Color.Black.copy(alpha = 1f / 255f))
                                .pointerHoverIcon(if (controlsVisible) PointerIcon.Default else BlankPointerIcon)
                                .onPointerEvent(PointerEventType.Move) { poke() }
                                .pointerInput(mpv) {
                                    detectTapGestures(
                                        onTap = { poke(); mpv.togglePause() },
                                        onDoubleTap = { poke(); fullscreen.toggle() }
                                    )
                                }
                        ) {
                        AnimatedVisibility(visibleState = overlayState, enter = fadeIn(tween(150)), exit = fadeOut(tween(250)), modifier = Modifier.fillMaxSize()) {
                            Box(Modifier.fillMaxSize()) {
                                Box(
                                    Modifier.fillMaxWidth().height(120.dp).align(Alignment.TopCenter)
                                        .background(Brush.verticalGradient(listOf(Color.Black.copy(alpha = 0.75f), Color.Transparent)))
                                )
                                Box(
                                    Modifier.fillMaxWidth().height(170.dp).align(Alignment.BottomCenter)
                                        .background(Brush.verticalGradient(listOf(Color.Transparent, Color.Black.copy(alpha = 0.85f))))
                                )

                                Row(Modifier.fillMaxSize()) {
                                    Column(Modifier.weight(1f).fillMaxHeight()) {
                                        PlayerTopBar(release, stream, onBack = { mpv.stop(); onClose() }) {
                                            (mpv.lastError ?: mpv.anime4kStatus?.takeIf { enhanceMode != Anime4K.Mode.OFF })?.let { err ->
                                                Text(err, color = AnixPrimary, fontSize = 12.sp, maxLines = 1, modifier = Modifier.padding(end = 6.dp))
                                            }
                                            QualityChips(stream, selectedQuality) { q ->
                                                selectedQuality = q
                                                AppSettings.update { it.copy(defaultQuality = q) }
                                            }
                                            Box {
                                                Chip("${playbackSpeed}x", active = showSpeedMenu) { showEnhanceMenu = false; showSpeedMenu = !showSpeedMenu }
                                            }
                                            Box {
                                                Chip(
                                                    if (enhanceMode == Anime4K.Mode.OFF) "Улучшение" else enhanceMode.title,
                                                    Icons.Default.AutoAwesome,
                                                    active = enhanceMode != Anime4K.Mode.OFF || showEnhanceMenu
                                                ) { showSpeedMenu = false; showEnhanceMenu = !showEnhanceMenu }
                                            }
                                            Chip(resizeMode.label, Icons.Default.AspectRatio) {
                                                val modes = ResizeMode.entries
                                                val next = modes[(resizeMode.ordinal + 1) % modes.size]
                                                resizeMode = next
                                                mpv.setKeepAspect(next.keepAspect, next.panscan)
                                            }
                                            if (episodes.isNotEmpty() && onSelectEpisode != null) {
                                                Chip("Серии", Icons.AutoMirrored.Filled.PlaylistPlay, active = showEpisodeDrawer) {
                                                    showEpisodeDrawer = !showEpisodeDrawer
                                                }
                                            }
                                        }

                                        Box(Modifier.weight(1f).fillMaxWidth(), contentAlignment = Alignment.Center) {
                                            if (mpv.lastError == null && (mpv.isBuffering || !mpv.hasStarted)) {
                                                CircularProgressIndicator(color = AnixLavender, modifier = Modifier.size(48.dp), strokeWidth = 3.dp)
                                            } else {
                                                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(28.dp)) {
                                                    RoundButton(Icons.Default.Replay10, "Назад 10 сек", 52) { poke(); mpv.seekRelative(-10.0) }
                                                    RoundButton(
                                                        if (mpv.isPlaying) Icons.Default.Pause else Icons.Default.PlayArrow,
                                                        if (mpv.isPlaying) "Пауза" else "Воспроизведение", 72
                                                    ) { poke(); mpv.togglePause() }
                                                    RoundButton(Icons.Default.Forward10, "Вперёд 10 сек", 52) { poke(); mpv.seekRelative(10.0) }
                                                }
                                            }
                                        }

                                        Column(Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 10.dp)) {
                                            Row(modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                                                Text(formatTime(if (isDragging) dragFraction * mpv.durationSec else mpv.positionSec), color = Color.White, fontSize = 12.sp)
                                                Slider(
                                                    value = currentFraction,
                                                    onValueChange = { isDragging = true; dragFraction = it },
                                                    onValueChangeFinished = { isDragging = false; mpv.seekToFraction(dragFraction); poke() },
                                                    colors = SliderDefaults.colors(
                                                        thumbColor = AnixLavender, activeTrackColor = AnixPrimary,
                                                        inactiveTrackColor = Color.White.copy(alpha = 0.28f)
                                                    ),
                                                    modifier = Modifier.weight(1f).padding(horizontal = 12.dp)
                                                )
                                                Text(formatTime(mpv.durationSec), color = AnixTextSecondary, fontSize = 12.sp)
                                            }
                                            Row(
                                                modifier = Modifier.fillMaxWidth(),
                                                verticalAlignment = Alignment.CenterVertically,
                                                horizontalArrangement = Arrangement.SpaceBetween
                                            ) {
                                                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                                                    if (onPrevEpisode != null) IconButton(onClick = onPrevEpisode) { Icon(Icons.Default.SkipPrevious, "Предыдущая серия", tint = Color.White) }
                                                    IconButton(onClick = { poke(); mpv.togglePause() }) {
                                                        Icon(if (mpv.isPlaying) Icons.Default.Pause else Icons.Default.PlayArrow, null, tint = Color.White)
                                                    }
                                                    if (onNextEpisode != null) IconButton(onClick = onNextEpisode) { Icon(Icons.Default.SkipNext, "Следующая серия", tint = Color.White) }
                                                    Spacer(Modifier.width(10.dp))
                                                    Row(
                                                        verticalAlignment = Alignment.CenterVertically,
                                                        modifier = Modifier
                                                            .clip(RoundedCornerShape(16.dp))
                                                            .background(Color.White.copy(alpha = 0.10f))
                                                            .border(1.dp, Color.White.copy(alpha = 0.18f), RoundedCornerShape(16.dp))
                                                            .clickable { poke(); mpv.seekRelative(AppSettings.data.skipOpeningSeconds.toDouble()) }
                                                            .padding(horizontal = 12.dp, vertical = 6.dp)
                                                    ) {
                                                        Icon(Icons.Default.FastForward, null, tint = AnixLavender, modifier = Modifier.size(15.dp))
                                                        Spacer(Modifier.width(6.dp))
                                                        Text("Опенинг +${AppSettings.data.skipOpeningSeconds}с", color = Color.White, fontSize = 12.sp)
                                                    }
                                                }
                                                Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.width(224.dp)) {
                                                    IconButton(onClick = { isMuted = !isMuted; mpv.setMute(isMuted) }) {
                                                        Icon(
                                                            if (isMuted || volume == 0) Icons.AutoMirrored.Filled.VolumeOff else Icons.AutoMirrored.Filled.VolumeUp,
                                                            "Громкость", tint = Color.White
                                                        )
                                                    }
                                                    Slider(
                                                        value = volume / 100f,
                                                        onValueChange = {
                                                            poke()
                                                            volume = (it * 100).toInt()
                                                            isMuted = false
                                                            mpv.setMute(false)
                                                            mpv.setVolume(volume)
                                                        },
                                                        onValueChangeFinished = { AppSettings.update { it.copy(volume = volume) } },
                                                        colors = SliderDefaults.colors(
                                                            thumbColor = Color.White, activeTrackColor = AnixLavender,
                                                            inactiveTrackColor = Color.White.copy(alpha = 0.3f)
                                                        ),
                                                        modifier = Modifier.weight(1f)
                                                    )
                                                    IconButton(onClick = { poke(); fullscreen.toggle() }) {
                                                        Icon(
                                                            if (fullscreen.isFullscreen) Icons.Default.FullscreenExit else Icons.Default.Fullscreen,
                                                            if (fullscreen.isFullscreen) "Выйти из полноэкранного режима (F)" else "Полный экран (F)",
                                                            tint = Color.White
                                                        )
                                                    }
                                                }
                                            }
                                        }
                                    }
                                    if (showEpisodeDrawer && onSelectEpisode != null) {
                                        EpisodeDrawer(episodes, stream, onClose = { showEpisodeDrawer = false }) {
                                            showEpisodeDrawer = false
                                            onSelectEpisode(it)
                                        }
                                    }
                                }
                                if (showSpeedMenu) {
                                    PlayerMenuPanel(onDismiss = { showSpeedMenu = false }, width = 140) {
                                        listOf(0.5f, 0.75f, 1.0f, 1.25f, 1.5f, 2.0f).forEach { spd ->
                                            PlayerMenuItem("${spd}x", null, spd == playbackSpeed) {
                                                playbackSpeed = spd
                                                mpv.setSpeed(spd)
                                                AppSettings.update { it.copy(playbackSpeed = spd) }
                                                showSpeedMenu = false
                                            }
                                        }
                                    }
                                }
                                if (showEnhanceMenu) {
                                    PlayerMenuPanel(onDismiss = { showEnhanceMenu = false }, width = 330) {
                                        PlayerMenuHeader("Тип улучшения")
                                        Anime4K.Mode.entries.forEach { m ->
                                            PlayerMenuItem(m.title, m.description, m == enhanceMode) {
                                                enhanceMode = m
                                                AppSettings.update { it.copy(anime4kMode = m.name) }
                                            }
                                        }
                                        HorizontalDivider(color = Color.White.copy(alpha = 0.12f), modifier = Modifier.padding(vertical = 4.dp))
                                        PlayerMenuHeader("Режим обработки")
                                        Anime4K.Level.entries.forEach { l ->
                                            PlayerMenuItem(l.title, l.description, l == enhanceLevel) {
                                                enhanceLevel = l
                                                AppSettings.update { it.copy(anime4kLevel = l.name) }
                                            }
                                        }
                                        mpv.anime4kStatus?.let { st ->
                                            HorizontalDivider(color = Color.White.copy(alpha = 0.12f), modifier = Modifier.padding(vertical = 4.dp))
                                            Text(st, color = AnixPrimary, fontSize = 12.sp, modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp))
                                        }
                                    }
                                }
                            }
                            }
                        }
                    }
                }
            }
        } else {
            Column(Modifier.fillMaxSize()) {
                Box(Modifier.fillMaxWidth().background(Color(0xFF0E0E11))) {
                    PlayerTopBar(release, stream, onBack = { mpv.stop(); onClose() }) {
                        if (episodes.isNotEmpty() && onSelectEpisode != null) {
                            Chip("Серии", Icons.AutoMirrored.Filled.PlaylistPlay, active = showEpisodeDrawer) { showEpisodeDrawer = !showEpisodeDrawer }
                        }
                    }
                }
                Row(Modifier.weight(1f).fillMaxWidth()) {
                    Box(Modifier.weight(1f).fillMaxHeight().background(Color.Black), contentAlignment = Alignment.Center) {
                        when {
                            useWebView -> KodikWebViewPlayer(
                                embedUrl = stream.embedUrl!!,
                                modifier = Modifier.fillMaxSize(),
                                onEnded = { endedCounter++ }
                            )
                            !stream.canPlayNative -> PlayerMessage("Не удалось извлечь видеопоток", "Балансер ${stream.balancer} не поддерживается")
                            else -> PlayerMessage("libmpv-2.dll не найден", "Ожидается в папке mpv-x64/libmpv-2.dll")
                        }
                    }
                    if (showEpisodeDrawer && onSelectEpisode != null) {
                        EpisodeDrawer(episodes, stream, onClose = { showEpisodeDrawer = false }) {
                            showEpisodeDrawer = false
                            onSelectEpisode(it)
                        }
                    }
                }
            }
        }
    }
}

private const val CONTROLS_HIDE_DELAY_MS = 3000L

@Composable
private fun PlayerTopBar(release: AnixRelease, stream: ResolvedStream, onBack: () -> Unit, actions: @Composable RowScope.() -> Unit) {
    Row(
        modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        IconButton(onClick = onBack) {
            Icon(Icons.AutoMirrored.Filled.ArrowBack, "Назад", tint = Color.White, modifier = Modifier.size(22.dp))
        }
        Spacer(Modifier.width(8.dp))
        Column(Modifier.weight(1f)) {
            Text(release.displayTitle, color = Color.White, fontSize = 15.sp, fontWeight = FontWeight.Bold, maxLines = 1)
            Text("${stream.episodeName} • ${stream.voiceoverName}", color = Color(0xFFCFCFD6), fontSize = 12.sp, maxLines = 1)
        }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically, content = actions)
    }
}

@Composable
private fun QualityChips(stream: ResolvedStream, selected: String, onSelect: (String) -> Unit) {
    stream.qualities.keys.filter { it != "Default" }.sortedBy { it.replace("p", "").toIntOrNull() ?: 0 }.forEach { q ->
        Chip(q, active = q == selected) { onSelect(q) }
    }
}

private val BlankPointerIcon: PointerIcon by lazy {
    PointerIcon(
        java.awt.Toolkit.getDefaultToolkit().createCustomCursor(
            java.awt.image.BufferedImage(16, 16, java.awt.image.BufferedImage.TYPE_INT_ARGB), java.awt.Point(0, 0), "blank"
        )
    )
}

@Composable
private fun PlayerMenuPanel(onDismiss: () -> Unit, width: Int, content: @Composable ColumnScope.() -> Unit) {
    Box(
        Modifier.fillMaxSize()
            .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null, onClick = onDismiss)
    ) {
        Column(
            Modifier
                .align(Alignment.TopEnd)
                .padding(top = 52.dp, end = 16.dp, bottom = 16.dp)
                .width(width.dp)
                .clip(RoundedCornerShape(12.dp))
                .background(AnixSurface.copy(alpha = 0.97f))
                .border(1.dp, Color.White.copy(alpha = 0.08f), RoundedCornerShape(12.dp))
                .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null) {}
                .verticalScroll(rememberScrollState())
                .padding(vertical = 6.dp),
            content = content
        )
    }
}

@Composable
private fun PlayerMenuHeader(text: String) {
    Text(text, color = Color.White.copy(alpha = 0.55f), fontSize = 12.sp, modifier = Modifier.padding(horizontal = 16.dp, vertical = 6.dp))
}

@Composable
private fun PlayerMenuItem(title: String, description: String?, selected: Boolean, onClick: () -> Unit) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .background(if (selected) Color.White.copy(alpha = 0.06f) else Color.Transparent)
            .padding(horizontal = 16.dp, vertical = 7.dp)
    ) {
        Column(Modifier.weight(1f)) {
            Text(title, color = if (selected) AnixLavender else Color.White, fontSize = 14.sp, fontWeight = FontWeight.Medium)
            if (description != null) Text(description, color = Color.White.copy(alpha = 0.55f), fontSize = 11.sp, lineHeight = 14.sp)
        }
        if (selected) Icon(Icons.Default.Check, null, tint = AnixLavender, modifier = Modifier.padding(start = 8.dp).size(18.dp))
    }
}

@Composable
private fun Chip(label: String, icon: androidx.compose.ui.graphics.vector.ImageVector? = null, active: Boolean = false, onClick: () -> Unit) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier
            .clip(RoundedCornerShape(8.dp))
            .background(if (active) AnixActiveIndicator else Color.White.copy(alpha = 0.14f))
            .clickable(onClick = onClick)
            .padding(horizontal = 10.dp, vertical = 5.dp)
    ) {
        if (icon != null) {
            Icon(icon, null, tint = Color.White, modifier = Modifier.size(15.dp))
            Spacer(Modifier.width(4.dp))
        }
        Text(label, color = if (active) AnixLavender else Color.White, fontSize = 12.sp, fontWeight = if (active) FontWeight.Bold else FontWeight.Normal)
    }
}

@Composable
private fun RoundButton(icon: androidx.compose.ui.graphics.vector.ImageVector, description: String, size: Int, onClick: () -> Unit) {
    Box(
        Modifier.size(size.dp).clip(CircleShape).background(Color.Black.copy(alpha = 0.45f)).clickable(onClick = onClick),
        contentAlignment = Alignment.Center
    ) {
        Icon(icon, description, tint = Color.White, modifier = Modifier.size((size * 0.55f).dp))
    }
}

@Composable
private fun PlayerMessage(title: String, subtitle: String) {
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Icon(Icons.Default.Warning, null, tint = AnixPrimary, modifier = Modifier.size(56.dp))
        Spacer(Modifier.height(14.dp))
        Text(title, color = Color.White, fontSize = 16.sp, fontWeight = FontWeight.Bold)
        Spacer(Modifier.height(6.dp))
        Text(subtitle, color = AnixTextSecondary, fontSize = 13.sp)
    }
}

@Composable
private fun EpisodeDrawer(episodes: List<EpisodeItem>, stream: ResolvedStream, onClose: () -> Unit, onSelect: (EpisodeItem) -> Unit) {
    Surface(color = AnixSurface.copy(alpha = 0.96f), modifier = Modifier.fillMaxHeight().width(260.dp)) {
        Column(modifier = Modifier.padding(14.dp)) {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                Text("Список серий", color = Color.White, fontSize = 15.sp, fontWeight = FontWeight.Bold)
                IconButton(onClick = onClose) { Icon(Icons.Default.Close, "Закрыть", tint = AnixTextSecondary) }
            }
            Spacer(Modifier.height(6.dp))
            LazyColumn(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                items(episodes) { ep ->
                    val isCurrent = ep.position == stream.position
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(10.dp))
                            .background(if (isCurrent) AnixActiveIndicator else Color.White.copy(alpha = 0.06f))
                            .clickable { onSelect(ep) }
                            .padding(horizontal = 12.dp, vertical = 10.dp)
                    ) {
                        Icon(if (isCurrent) Icons.Default.Equalizer else Icons.Default.PlayArrow, null, tint = if (isCurrent) AnixLavender else Color.White, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(10.dp))
                        Text(ep.name, color = if (isCurrent) AnixLavender else Color.White, fontSize = 13.sp, fontWeight = if (isCurrent) FontWeight.SemiBold else FontWeight.Normal)
                    }
                }
            }
        }
    }
}
