package com.anixart.desktop.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.FolderOpen
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil3.compose.AsyncImage
import com.anixart.desktop.data.download.DownloadManager
import com.anixart.desktop.data.download.DownloadStatus
import com.anixart.desktop.data.download.EpisodeDownload
import com.anixart.desktop.ui.theme.*
import java.io.File

fun formatBytes(bytes: Long): String = when {
    bytes >= 1L shl 30 -> "%.1f ГБ".format(bytes / (1L shl 30).toDouble())
    bytes >= 1L shl 20 -> "%d МБ".format(bytes / (1L shl 20))
    bytes >= 1L shl 10 -> "%d КБ".format(bytes / (1L shl 10))
    else -> "$bytes Б"
}

fun openInExplorer(file: File) {
    runCatching {
        val target = if (file.isFile) file else file.takeIf { it.isDirectory } ?: file.parentFile
        if (file.isFile && System.getProperty("os.name").lowercase().contains("win")) {
            ProcessBuilder("explorer.exe", "/select,", file.absolutePath).start()
        } else {
            target?.let { java.awt.Desktop.getDesktop().open(it) }
        }
    }
}

@Composable
fun DownloadsScreen(
    onPlay: (EpisodeDownload) -> Unit,
    onOpenRelease: (EpisodeDownload) -> Unit
) {
    val tasks = DownloadManager.tasks
    val groups = remember(tasks) {
        tasks.groupBy { it.releaseId }.values
            .map { list -> list.sortedWith(compareBy({ it.typeName }, { it.position })) }
            .sortedByDescending { list -> list.maxOf { it.addedDate } }
    }
    var expanded by remember { mutableStateOf<Set<Long>>(emptySet()) }
    var confirmDelete by remember { mutableStateOf<Pair<String, () -> Unit>?>(null) }

    confirmDelete?.let { (text, action) ->
        AlertDialog(
            onDismissRequest = { confirmDelete = null },
            containerColor = AnixSurface,
            title = { Text("Удалить загрузку?", color = Color.White) },
            text = { Text(text, color = AnixTextSecondary) },
            confirmButton = {
                TextButton(onClick = { action(); confirmDelete = null }) { Text("Удалить", color = AnixStatusDroppedIcon) }
            },
            dismissButton = { TextButton(onClick = { confirmDelete = null }) { Text("Отмена", color = AnixLavender) } }
        )
    }

    Column(Modifier.fillMaxSize()) {
        val active = tasks.count { it.status == DownloadStatus.QUEUED || it.status == DownloadStatus.DOWNLOADING }
        val stopped = tasks.count { it.status == DownloadStatus.PAUSED || it.status == DownloadStatus.FAILED }
        val total = tasks.filter { it.status == DownloadStatus.COMPLETED }.sumOf { it.totalBytes }
        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth().padding(bottom = 12.dp)) {
            Column(Modifier.weight(1f)) {
                Text("Загрузки", color = Color.White, fontSize = 22.sp, fontWeight = FontWeight.SemiBold)
                Text(
                    listOfNotNull(
                        "${tasks.count { it.status == DownloadStatus.COMPLETED }} скачано",
                        active.takeIf { it > 0 }?.let { "$it в очереди" },
                        total.takeIf { it > 0 }?.let { formatBytes(it) }
                    ).joinToString(" • "),
                    color = AnixTextSecondary, fontSize = 13.sp
                )
            }
            if (active > 0) {
                TextButton(onClick = { DownloadManager.pauseAll() }) {
                    Icon(Icons.Default.Pause, null, tint = AnixLavender, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(6.dp)); Text("Пауза для всех", color = AnixLavender)
                }
            }
            if (stopped > 0) {
                TextButton(onClick = { DownloadManager.resumeAll() }) {
                    Icon(Icons.Default.PlayArrow, null, tint = AnixLavender, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(6.dp)); Text("Продолжить все", color = AnixLavender)
                }
            }
            TextButton(onClick = { DownloadManager.defaultDirectory.mkdirs(); openInExplorer(DownloadManager.defaultDirectory) }) {
                Icon(Icons.Outlined.FolderOpen, null, tint = AnixLavender, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(6.dp)); Text("Открыть папку", color = AnixLavender)
            }
        }

        if (groups.isEmpty()) {
            Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Icon(Icons.Default.Download, null, tint = AnixTextSecondary, modifier = Modifier.size(64.dp))
                    Spacer(Modifier.height(16.dp))
                    Text("Здесь будут скачанные серии", color = AnixTextPrimary, fontSize = 16.sp, fontWeight = FontWeight.SemiBold)
                    Spacer(Modifier.height(8.dp))
                    Text(
                        "Нажмите на значок загрузки у серии на странице релиза — её можно будет смотреть без интернета",
                        color = AnixTextSecondary, fontSize = 13.sp
                    )
                }
            }
            return
        }

        LazyColumn(verticalArrangement = Arrangement.spacedBy(10.dp), contentPadding = PaddingValues(bottom = 24.dp)) {
            items(groups, key = { it.first().releaseId }) { list ->
                val head = list.first()
                val isOpen = head.releaseId in expanded || list.size <= 3
                ReleaseGroup(
                    list = list,
                    isOpen = isOpen,
                    onToggle = { expanded = if (head.releaseId in expanded) expanded - head.releaseId else expanded + head.releaseId },
                    onOpenRelease = { onOpenRelease(head) },
                    onPlay = onPlay,
                    onDelete = { t -> confirmDelete = "«${t.episodeName}» (${t.typeName}) будет удалена с диска." to { DownloadManager.remove(t.id) } },
                    onDeleteAll = {
                        confirmDelete = "Все загруженные серии «${head.releaseTitle}» (${list.size}) будут удалены с диска." to {
                            DownloadManager.removeRelease(head.releaseId)
                        }
                    }
                )
            }
        }
    }
}

@Composable
private fun ReleaseGroup(
    list: List<EpisodeDownload>,
    isOpen: Boolean,
    onToggle: () -> Unit,
    onOpenRelease: () -> Unit,
    onPlay: (EpisodeDownload) -> Unit,
    onDelete: (EpisodeDownload) -> Unit,
    onDeleteAll: () -> Unit
) {
    val head = list.first()
    val done = list.count { it.status == DownloadStatus.COMPLETED }
    val size = list.sumOf { if (it.status == DownloadStatus.COMPLETED) it.totalBytes else it.downloadedBytes }
    Surface(color = AnixSurface, shape = RoundedCornerShape(16.dp), modifier = Modifier.fillMaxWidth()) {
        Column(Modifier.padding(14.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).clickable(onClick = onToggle)) {
                AsyncImage(
                    model = head.releaseImage, contentDescription = null, contentScale = ContentScale.Crop,
                    modifier = Modifier.width(54.dp).height(76.dp).clip(RoundedCornerShape(10.dp)).background(AnixSurfaceElevated)
                )
                Spacer(Modifier.width(14.dp))
                Column(Modifier.weight(1f)) {
                    Text(
                        head.releaseTitle, color = Color.White, fontSize = 16.sp, fontWeight = FontWeight.SemiBold,
                        maxLines = 2, overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.clickable(onClick = onOpenRelease)
                    )
                    Spacer(Modifier.height(4.dp))
                    Text(
                        "$done из ${list.size} серий • ${formatBytes(size)} • ${list.map { it.typeName }.distinct().joinToString()}",
                        color = AnixTextSecondary, fontSize = 12.sp, maxLines = 1, overflow = TextOverflow.Ellipsis
                    )
                }
                IconButton(onClick = onDeleteAll) { Icon(Icons.Outlined.DeleteOutline, "Удалить все", tint = AnixTextSecondary) }
                Icon(if (isOpen) Icons.Default.ExpandLess else Icons.Default.ExpandMore, null, tint = AnixTextSecondary)
            }
            if (isOpen) {
                Spacer(Modifier.height(8.dp))
                list.forEach { t -> EpisodeDownloadRow(t, onPlay, onDelete) }
            }
        }
    }
}

@Composable
private fun EpisodeDownloadRow(t: EpisodeDownload, onPlay: (EpisodeDownload) -> Unit, onDelete: (EpisodeDownload) -> Unit) {
    val completed = t.status == DownloadStatus.COMPLETED
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(10.dp))
            .clickable(enabled = completed) { onPlay(t) }
            .padding(horizontal = 8.dp, vertical = 6.dp)
    ) {
        Box(Modifier.size(36.dp).clip(RoundedCornerShape(10.dp)).background(AnixSurfaceElevated), contentAlignment = Alignment.Center) {
            when (t.status) {
                DownloadStatus.COMPLETED -> Icon(Icons.Default.PlayArrow, "Смотреть", tint = AnixLavender, modifier = Modifier.size(20.dp))
                DownloadStatus.DOWNLOADING -> CircularProgressIndicator(
                    progress = { t.progress }, color = AnixLavender, trackColor = AnixActiveIndicator,
                    strokeWidth = 3.dp, modifier = Modifier.size(22.dp)
                )
                DownloadStatus.QUEUED -> Icon(Icons.Default.Schedule, null, tint = AnixTextSecondary, modifier = Modifier.size(18.dp))
                DownloadStatus.PAUSED -> Icon(Icons.Default.Pause, null, tint = AnixTextSecondary, modifier = Modifier.size(18.dp))
                DownloadStatus.FAILED -> Icon(Icons.Default.ErrorOutline, null, tint = AnixStatusDroppedIcon, modifier = Modifier.size(18.dp))
            }
        }
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            Text(
                "${t.episodeName} • ${t.typeName}" + (t.quality.takeIf { it.isNotBlank() }?.let { " • $it" } ?: ""),
                color = Color.White, fontSize = 14.sp, maxLines = 1, overflow = TextOverflow.Ellipsis
            )
            val sub = when (t.status) {
                DownloadStatus.COMPLETED -> formatBytes(t.totalBytes)
                DownloadStatus.DOWNLOADING ->
                    if (t.downloadedBytes == 0L && t.segmentCount == 0) "Подготовка…"
                    else "${(t.progress * 100).toInt()}% • ${formatBytes(t.downloadedBytes)}" +
                        (t.totalBytes.takeIf { it > 0 }?.let { " из ~${formatBytes(it)}" } ?: "")
                DownloadStatus.QUEUED -> "В очереди"
                DownloadStatus.PAUSED -> "Пауза • ${(t.progress * 100).toInt()}%"
                DownloadStatus.FAILED -> "Ошибка: ${t.error ?: "неизвестно"}"
            }
            Text(
                sub, color = if (t.status == DownloadStatus.FAILED) AnixStatusDroppedIcon else AnixTextSecondary,
                fontSize = 12.sp, maxLines = 1, overflow = TextOverflow.Ellipsis
            )
            if (t.status == DownloadStatus.DOWNLOADING || t.status == DownloadStatus.PAUSED) {
                Spacer(Modifier.height(4.dp))
                LinearProgressIndicator(
                    progress = { t.progress }, color = AnixLavender, trackColor = AnixActiveIndicator,
                    modifier = Modifier.fillMaxWidth().height(3.dp).clip(RoundedCornerShape(2.dp))
                )
            }
        }
        Spacer(Modifier.width(8.dp))
        when (t.status) {
            DownloadStatus.DOWNLOADING, DownloadStatus.QUEUED ->
                IconButton(onClick = { DownloadManager.pause(t.id) }) { Icon(Icons.Default.Pause, "Пауза", tint = AnixTextSecondary) }
            DownloadStatus.PAUSED ->
                IconButton(onClick = { DownloadManager.resume(t.id) }) { Icon(Icons.Default.PlayArrow, "Продолжить", tint = AnixLavender) }
            DownloadStatus.FAILED ->
                IconButton(onClick = { DownloadManager.resume(t.id) }) { Icon(Icons.Default.Refresh, "Повторить", tint = AnixLavender) }
            DownloadStatus.COMPLETED ->
                IconButton(onClick = { openInExplorer(File(t.filePath)) }) { Icon(Icons.Outlined.FolderOpen, "Показать в папке", tint = AnixTextSecondary) }
        }
        IconButton(onClick = { onDelete(t) }) { Icon(Icons.Outlined.DeleteOutline, "Удалить", tint = AnixTextSecondary) }
    }
}
