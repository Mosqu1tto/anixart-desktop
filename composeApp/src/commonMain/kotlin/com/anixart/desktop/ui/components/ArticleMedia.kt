package com.anixart.desktop.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.focusable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.Close
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.key.*
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.coerceAtMost
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import coil3.compose.AsyncImage
import com.anixart.desktop.data.model.ArticleBlock
import com.anixart.desktop.ui.theme.AnixSurfaceElevated

private val GAP = 4.dp
private val ArticleBlock.MediaFile.ratio: Float
    get() = if (width > 0 && height > 0) width.toFloat() / height else 16f / 9f

@Composable
fun ArticleMedia(items: List<ArticleBlock.MediaFile>, modifier: Modifier = Modifier) {
    if (items.isEmpty()) return
    var opened by remember { mutableStateOf<Int?>(null) }
    opened?.let { ImageViewer(items, it) { opened = null } }

    BoxWithConstraints(modifier.fillMaxWidth()) {
        val w = maxWidth
        val first = items[0].ratio

        @Composable
        fun tile(i: Int, width: Dp, height: Dp) =
            MediaTile(items[i], width, height, more = if (i == 2) items.size - 3 else 0) { opened = i }

        when {
            items.size == 1 -> tile(0, w, (w / first).coerceAtMost(720.dp))
            items.size == 2 && first >= 1.2f && items[1].ratio >= 1.2f -> Column(verticalArrangement = Arrangement.spacedBy(GAP)) {
                tile(0, w, w / 1.85f)
                tile(1, w, w / 1.85f)
            }
            items.size == 2 -> {
                val half = (w - GAP) / 2
                val h = (half / 0.75f).coerceAtMost(600.dp)
                Row(horizontalArrangement = Arrangement.spacedBy(GAP)) { tile(0, half, h); tile(1, half, h) }
            }
            first >= 1.2f -> Column(verticalArrangement = Arrangement.spacedBy(GAP)) {
                tile(0, w, w / 1.78f)
                val half = (w - GAP) / 2
                Row(horizontalArrangement = Arrangement.spacedBy(GAP)) { tile(1, half, half / 1.33f); tile(2, half, half / 1.33f) }
            }
            else -> {
                val side = (w - GAP) / 3
                Row(horizontalArrangement = Arrangement.spacedBy(GAP)) {
                    tile(0, side * 2, side * 2 + GAP)
                    Column(verticalArrangement = Arrangement.spacedBy(GAP)) { tile(1, side, side); tile(2, side, side) }
                }
            }
        }
    }
}

@Composable
private fun MediaTile(m: ArticleBlock.MediaFile, width: Dp, height: Dp, more: Int, onClick: () -> Unit) {
    Box(
        Modifier.size(width, height).clipToBounds().background(AnixSurfaceElevated).noFocusScroll().clickable(onClick = onClick),
        contentAlignment = Alignment.Center
    ) {
        AsyncImage(m.url, null, contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize())
        if (more > 0) {
            Box(Modifier.fillMaxSize().background(Color.Black.copy(alpha = 0.5f)), contentAlignment = Alignment.Center) {
                Text("+$more", color = Color.White, fontSize = 24.sp)
            }
        }
    }
}

@Composable
private fun ImageViewer(items: List<ArticleBlock.MediaFile>, start: Int, onDismiss: () -> Unit) {
    var index by remember { mutableStateOf(start) }
    fun go(step: Int) { index = (index + step).coerceIn(0, items.lastIndex) }
    val focus = remember { FocusRequester() }
    Dialog(onDismissRequest = onDismiss, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        LaunchedEffect(Unit) { focus.requestFocus() }
        Box(
            Modifier.fillMaxSize().background(Color.Black.copy(alpha = 0.92f))
                .onPreviewKeyEvent {
                    if (it.type != KeyEventType.KeyDown) return@onPreviewKeyEvent false
                    when (it.key) {
                        Key.DirectionLeft -> { go(-1); true }
                        Key.DirectionRight -> { go(1); true }
                        Key.Escape -> { onDismiss(); true }
                        else -> false
                    }
                }
                .focusRequester(focus).focusable()
                .clickable(remember { MutableInteractionSource() }, indication = null, onClick = onDismiss),
            contentAlignment = Alignment.Center
        ) {
            AsyncImage(
                items[index].url, null, contentScale = ContentScale.Fit,
                modifier = Modifier.fillMaxSize().padding(horizontal = 72.dp, vertical = 48.dp)
            )
            if (index > 0) ViewerButton(Icons.AutoMirrored.Filled.KeyboardArrowLeft, "Предыдущая", Modifier.align(Alignment.CenterStart)) { go(-1) }
            if (index < items.lastIndex) ViewerButton(Icons.AutoMirrored.Filled.KeyboardArrowRight, "Следующая", Modifier.align(Alignment.CenterEnd)) { go(1) }
            ViewerButton(Icons.Default.Close, "Закрыть", Modifier.align(Alignment.TopEnd), onDismiss)
            if (items.size > 1) {
                Text("${index + 1} из ${items.size}", color = Color.White, fontSize = 14.sp, modifier = Modifier.align(Alignment.TopCenter).padding(20.dp))
            }
        }
    }
}

@Composable
private fun ViewerButton(icon: ImageVector, label: String, modifier: Modifier, onClick: () -> Unit) {
    IconButton(onClick, modifier.padding(12.dp).background(Color.White.copy(alpha = 0.1f), CircleShape)) {
        Icon(icon, label, tint = Color.White)
    }
}
