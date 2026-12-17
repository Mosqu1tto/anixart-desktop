package com.anixart.desktop.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.OpenInNew
import androidx.compose.material.icons.automirrored.filled.HelpOutline
import androidx.compose.material.icons.filled.*
import androidx.compose.material.icons.outlined.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import com.anixart.desktop.data.api.AnixartApiClient
import com.anixart.desktop.data.api.ApiHost
import com.anixart.desktop.data.cache.ImageCache
import com.anixart.desktop.data.download.DownloadManager
import com.anixart.desktop.data.download.DownloadStatus
import com.anixart.desktop.data.model.AnixRelease
import com.anixart.desktop.data.model.NotificationPreferences
import com.anixart.desktop.data.model.VoiceoverType
import com.anixart.desktop.data.session.AppSettings
import com.anixart.desktop.data.session.SessionManager
import com.anixart.desktop.ui.screens.formatBytes
import com.anixart.desktop.ui.screens.openInExplorer
import com.anixart.desktop.ui.theme.*
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File

private enum class SettingsSection(val title: String, val summary: String, val icon: ImageVector) {
    PLAYBACK("Воспроизведение", "Качество, перемотка, автовоспроизведение", Icons.Outlined.PlayCircle),
    DOWNLOADS("Загрузки", "Качество, папка, место на диске", Icons.Outlined.FileDownload),
    NOTIFICATIONS("Уведомления", "Новые серии и релизы, записи, комментарии", Icons.Outlined.Notifications),
    APPEARANCE("Внешний вид", "Вкладки по умолчанию, формат времени", Icons.Outlined.Palette),
    DATA("Данные", "Соединение, экспорт закладок, кэш", Icons.Outlined.Storage),
    ABOUT("Помощь", "Помощь и правила сообщества", Icons.AutoMirrored.Filled.HelpOutline)
}

private const val SITE = "https://anixart-app.com/"

private val QUALITY_OPTIONS = listOf(
    "max" to "Максимальное", "min" to "Минимальное",
    "360p" to "360p", "480p" to "480p", "720p" to "720p", "1080p" to "1080p", "1440p" to "1440p", "2160p" to "2160p"
)

private val LIST_NAMES = listOf(1 to "Смотрю", 2 to "В планах", 3 to "Просмотрено", 4 to "Отложено", 5 to "Брошено")

@Composable
fun AppSettingsDialog(apiClient: AnixartApiClient, onDismiss: () -> Unit) {
    var section by remember { mutableStateOf(SettingsSection.PLAYBACK) }
    var message by remember { mutableStateOf<Pair<Boolean, String>?>(null) }
    fun ok(t: String) { message = true to t }
    fun fail(t: String?) { message = false to (t ?: apiClient.lastError ?: "Не удалось сохранить") }

    Dialog(onDismissRequest = onDismiss) {
        Surface(color = AnixSurface, shape = RoundedCornerShape(22.dp), modifier = Modifier.width(860.dp).height(640.dp)) {
            Row(Modifier.fillMaxSize()) {
                Column(Modifier.width(250.dp).fillMaxHeight().background(Color(0xFF151517)).padding(12.dp)) {
                    Text("Настройки", color = Color.White, fontSize = 20.sp, fontWeight = FontWeight.Bold, modifier = Modifier.padding(8.dp, 6.dp, 8.dp, 14.dp))
                    SettingsSection.entries.forEach { s ->
                        val active = s == section
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp))
                                .background(if (active) AnixActiveIndicator else Color.Transparent)
                                .clickable { section = s; message = null }
                                .padding(horizontal = 10.dp, vertical = 9.dp)
                        ) {
                            Icon(s.icon, null, tint = if (active) AnixLavender else AnixTextSecondary, modifier = Modifier.size(20.dp))
                            Spacer(Modifier.width(10.dp))
                            Column {
                                Text(s.title, color = if (active) AnixLavender else Color.White, fontSize = 14.sp, fontWeight = FontWeight.Medium)
                                Text(s.summary, color = AnixTextSecondary, fontSize = 11.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            }
                        }
                        Spacer(Modifier.height(2.dp))
                    }
                }
                Column(Modifier.weight(1f).fillMaxHeight().padding(20.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(section.title, color = Color.White, fontSize = 18.sp, fontWeight = FontWeight.SemiBold, modifier = Modifier.weight(1f))
                        IconButton(onClick = onDismiss) { Icon(Icons.Default.Close, "Закрыть", tint = AnixTextSecondary) }
                    }
                    message?.let { (success, text) ->
                        Text(text, color = if (success) Color(0xFF8BD18F) else Color(0xFFF2A7A5), fontSize = 13.sp, modifier = Modifier.padding(bottom = 6.dp))
                    }
                    Column(Modifier.weight(1f).verticalScroll(rememberScrollState())) {
                        when (section) {
                            SettingsSection.PLAYBACK -> PlaybackSection()
                            SettingsSection.DOWNLOADS -> DownloadsSection(::ok, ::fail)
                            SettingsSection.NOTIFICATIONS -> NotificationsSection(apiClient, ::fail)
                            SettingsSection.APPEARANCE -> AppearanceSection()
                            SettingsSection.DATA -> DataSection(apiClient, ::ok, ::fail)
                            SettingsSection.ABOUT -> AboutSection()
                        }
                        Spacer(Modifier.height(12.dp))
                    }
                }
            }
        }
    }
}

@Composable
private fun Category(title: String) {
    Text(title, color = AnixLavender, fontSize = 13.sp, fontWeight = FontWeight.SemiBold, modifier = Modifier.padding(top = 14.dp, bottom = 6.dp))
}

@Composable
private fun SwitchRow(title: String, summary: String?, checked: Boolean, enabled: Boolean = true, onChange: (Boolean) -> Unit) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).clickable(enabled = enabled) { onChange(!checked) }
            .padding(horizontal = 8.dp, vertical = 8.dp)
    ) {
        Column(Modifier.weight(1f)) {
            Text(title, color = if (enabled) Color.White else AnixTextSecondary, fontSize = 14.sp)
            summary?.let { Text(it, color = AnixTextSecondary, fontSize = 12.sp) }
        }
        Spacer(Modifier.width(12.dp))
        Switch(
            checked = checked, onCheckedChange = onChange, enabled = enabled,
            colors = SwitchDefaults.colors(checkedThumbColor = AnixLavender, checkedTrackColor = AnixActiveIndicator)
        )
    }
}

@Composable
private fun <T> ChoiceRow(title: String, summary: String? = null, options: List<Pair<T, String>>, selected: T, onSelect: (T) -> Unit) {
    Column(Modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = 8.dp)) {
        Text(title, color = Color.White, fontSize = 14.sp)
        summary?.let { Text(it, color = AnixTextSecondary, fontSize = 12.sp) }
        Spacer(Modifier.height(8.dp))
        @OptIn(ExperimentalLayoutApi::class)
        FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            options.forEach { (value, label) -> ChoiceChip(label, value == selected) { onSelect(value) } }
        }
    }
}

@Composable
private fun ChoiceChip(label: String, active: Boolean, onClick: () -> Unit) {
    Box(
        Modifier.clip(RoundedCornerShape(12.dp)).background(if (active) AnixActiveIndicator else AnixSurfaceElevated)
            .clickable(onClick = onClick).padding(horizontal = 12.dp, vertical = 7.dp)
    ) {
        Text(label, color = if (active) AnixLavender else Color.White, fontSize = 13.sp, fontWeight = if (active) FontWeight.SemiBold else FontWeight.Normal)
    }
}

@Composable
private fun ActionRow(title: String, summary: String?, icon: ImageVector? = null, danger: Boolean = false, enabled: Boolean = true, onClick: () -> Unit) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).clickable(enabled = enabled, onClick = onClick)
            .padding(horizontal = 8.dp, vertical = 10.dp)
    ) {
        Column(Modifier.weight(1f)) {
            Text(title, color = if (!enabled) AnixTextSecondary else if (danger) Color(0xFFF2A7A5) else Color.White, fontSize = 14.sp)
            summary?.let { Text(it, color = AnixTextSecondary, fontSize = 12.sp) }
        }
        icon?.let { Icon(it, null, tint = AnixTextSecondary, modifier = Modifier.size(20.dp)) }
    }
}

@Composable
private fun ConfirmDialog(title: String, text: String, confirm: String, onConfirm: () -> Unit, onDismiss: () -> Unit) {
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = AnixSurface,
        title = { Text(title, color = Color.White) },
        text = { Text(text, color = AnixTextSecondary) },
        confirmButton = { TextButton(onClick = { onConfirm(); onDismiss() }) { Text(confirm, color = Color(0xFFF2A7A5)) } },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Отмена", color = AnixLavender) } }
    )
}

@Composable
private fun PlaybackSection() {
    val s = AppSettings.data
    ChoiceRow(
        "Приоритет качества во встроенном плеере", "Если выбранного качества нет, берётся ближайшее ниже",
        QUALITY_OPTIONS, s.defaultQuality
    ) { q -> AppSettings.update { it.copy(defaultQuality = q) } }
    ChoiceRow(
        "Время перемотки опенингов", "Кнопка «Опенинг» в плеере перематывает вперёд на это время",
        listOf(30, 60, 75, 80, 85, 90, 100, 120).map { it to "$it с" }, s.skipOpeningSeconds
    ) { v -> AppSettings.update { it.copy(skipOpeningSeconds = v) } }
    SwitchRow(
        "Автовоспроизведение", "Сразу после окончания видео начинает воспроизводиться следующая серия",
        s.autoNextEpisode
    ) { v -> AppSettings.update { it.copy(autoNextEpisode = v) } }
    Category("Дополнительно")
    SwitchRow(
        "Продолжать с прошлого просмотра",
        "Серии сразу открываются в озвучке и источнике прошлого просмотра",
        s.rememberTypeSource
    ) { v -> AppSettings.update { it.copy(rememberTypeSource = v) } }
    Category("Улучшение видео (Anime4K)")
    ChoiceRow(
        "Тип улучшения", com.anixart.desktop.player.Anime4K.mode(s.anime4kMode).description,
        com.anixart.desktop.player.Anime4K.Mode.entries.map { it.name to it.title }, s.anime4kMode
    ) { v -> AppSettings.update { it.copy(anime4kMode = v) } }
    ChoiceRow(
        "Режим обработки", com.anixart.desktop.player.Anime4K.level(s.anime4kLevel).description,
        com.anixart.desktop.player.Anime4K.Level.entries.map { it.name to it.title }, s.anime4kLevel
    ) { v -> AppSettings.update { it.copy(anime4kLevel = v) } }
}

@Composable
private fun DownloadsSection(ok: (String) -> Unit, fail: (String?) -> Unit) {
    val s = AppSettings.data
    var confirmDelete by remember { mutableStateOf(false) }
    val tasks = DownloadManager.tasks
    var used by remember { mutableStateOf<Long?>(null) }
    LaunchedEffect(tasks.size, tasks.count { it.status == DownloadStatus.COMPLETED }) {
        used = withContext(Dispatchers.IO) { tasks.sumOf { t -> File(t.filePath).takeIf { it.isFile }?.length() ?: File(t.filePath + ".part").takeIf { it.isFile }?.length() ?: 0L } }
    }

    ChoiceRow(
        "Качество загрузки", null,
        listOf("" to "Как в плеере") + QUALITY_OPTIONS, s.downloadQuality
    ) { q -> AppSettings.update { it.copy(downloadQuality = q) } }

    Category("Хранилище")
    val dir = DownloadManager.defaultDirectory
    ActionRow("Папка загрузок", dir.absolutePath, Icons.Outlined.FolderOpen) {
        val chooser = javax.swing.JFileChooser(dir.takeIf { it.isDirectory } ?: dir.parentFile).apply {
            fileSelectionMode = javax.swing.JFileChooser.DIRECTORIES_ONLY
            dialogTitle = "Папка для загрузок"
        }
        if (chooser.showOpenDialog(null) == javax.swing.JFileChooser.APPROVE_OPTION) {
            val f = chooser.selectedFile
            if (f.isDirectory || f.mkdirs()) {
                AppSettings.update { it.copy(downloadDir = f.absolutePath) }
                ok("Новые загрузки будут сохраняться в ${f.absolutePath}")
            } else fail("Папка недоступна для записи")
        }
    }
    if (s.downloadDir != null) {
        ActionRow("Папка по умолчанию", DownloadManager.standardDirectory.absolutePath) {
            AppSettings.update { it.copy(downloadDir = null) }
        }
    }
    ActionRow("Открыть папку", null, Icons.AutoMirrored.Filled.OpenInNew) { dir.mkdirs(); openInExplorer(dir) }
    ActionRow(
        "Занято загрузками",
        used?.let { "${formatBytes(it)} • ${tasks.count { it.status == DownloadStatus.COMPLETED }} скачано, ${tasks.count { it.status != DownloadStatus.COMPLETED }} в очереди" } ?: "Подсчёт…",
        enabled = false
    ) {}
    ActionRow("Удалить все загрузки", "Скачанные видео и очередь", Icons.Outlined.DeleteOutline, danger = true, enabled = tasks.isNotEmpty()) { confirmDelete = true }
    if (confirmDelete) {
        ConfirmDialog(
            "Удалить все загрузки?", "${tasks.size} серий и их файлы будут удалены с диска. Отменить это нельзя.", "Удалить",
            onConfirm = { DownloadManager.removeAll(); ok("Загрузки удалены") }, onDismiss = { confirmDelete = false }
        )
    }
}

@Composable
private fun NotificationsSection(apiClient: AnixartApiClient, fail: (String?) -> Unit) {
    if (SessionManager.currentSession == null) {
        Text("Войдите в аккаунт, чтобы настроить уведомления", color = AnixTextSecondary, fontSize = 14.sp, modifier = Modifier.padding(8.dp))
        return
    }
    val scope = rememberCoroutineScope()
    var prefs by remember { mutableStateOf<NotificationPreferences?>(null) }
    var loading by remember { mutableStateOf(true) }
    var allTypes by remember { mutableStateOf<List<VoiceoverType>>(emptyList()) }
    var typePicker by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) {
        prefs = apiClient.getNotificationPreferences()
        loading = false
        allTypes = apiClient.getAllTypes()
    }
    val p = prefs
    if (loading) { Box(Modifier.fillMaxWidth().padding(40.dp), contentAlignment = Alignment.Center) { CircularProgressIndicator(color = AnixLavender) }; return }
    if (p == null) { Text("Не удалось загрузить настройки уведомлений", color = AnixTextSecondary, modifier = Modifier.padding(8.dp)); return }

    fun toggle(key: String, value: Boolean, set: (NotificationPreferences, Boolean) -> NotificationPreferences) {
        val before = prefs ?: return
        prefs = set(before, value)
        scope.launch { if (!apiClient.toggleNotificationPreference(key)) { prefs = before; fail(null) } }
    }

    Category("Уведомления о сериях")
    SwitchRow("Получать уведомления", "О выходе новых серий", p.episodes) { v -> toggle("episode", v) { x, b -> x.copy(episodes = b) } }
    Column(Modifier.padding(horizontal = 8.dp, vertical = 6.dp)) {
        Text("Уведомления из списков", color = if (p.episodes) Color.White else AnixTextSecondary, fontSize = 14.sp)
        Text("О новых сериях релизов из выбранных списков", color = AnixTextSecondary, fontSize = 12.sp)
        Spacer(Modifier.height(8.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            LIST_NAMES.forEach { (st, name) ->
                ChoiceChip(name, st in p.statuses) {
                    val before = p
                    val next = if (st in p.statuses) p.statuses - st else p.statuses + st
                    prefs = p.copy(statuses = next)
                    scope.launch { if (!apiClient.editNotificationStatuses(next)) { prefs = before; fail(null) } }
                }
            }
        }
    }
    Column(Modifier.padding(horizontal = 8.dp, vertical = 6.dp)) {
        Text("Уведомления от озвучек", color = if (p.episodes) Color.White else AnixTextSecondary, fontSize = 14.sp)
        Text(
            if (p.types.isEmpty()) "От всех озвучек" else "Только от выбранных: ${p.types.size}",
            color = AnixTextSecondary, fontSize = 12.sp
        )
        Spacer(Modifier.height(8.dp))
        @OptIn(ExperimentalLayoutApi::class)
        FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            p.types.forEach { id ->
                val name = allTypes.firstOrNull { it.id == id }?.name ?: "#$id"
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.clip(RoundedCornerShape(12.dp)).background(AnixActiveIndicator).padding(start = 12.dp, end = 4.dp)
                ) {
                    Text(name, color = AnixLavender, fontSize = 13.sp)
                    IconButton(onClick = {
                        val before = p; val next = p.types - id
                        prefs = p.copy(types = next)
                        scope.launch { if (!apiClient.editNotificationTypes(next)) { prefs = before; fail(null) } }
                    }, modifier = Modifier.size(28.dp)) { Icon(Icons.Default.Close, "Убрать", tint = AnixLavender, modifier = Modifier.size(14.dp)) }
                }
            }
            ChoiceChip("+ Добавить озвучку", false) { typePicker = true }
        }
    }
    SwitchRow(
        "Получать только одно уведомление", "Только от одной из выбранных озвучек, новая серия от которой выйдет первее",
        p.firstEpisodeOnly
    ) { v -> toggle("episode/first", v) { x, b -> x.copy(firstEpisodeOnly = b) } }

    Category("Уведомления о новых релизах")
    SwitchRow("Получать уведомления", "Если добавлен связанный релиз, который находится у вас в закладках", p.relatedReleases) { v ->
        toggle("related/release", v) { x, b -> x.copy(relatedReleases = b) }
    }
    Category("Уведомления о новых записях")
    SwitchRow("Получать уведомления", "Если в блоге или канале, на который вы подписаны, опубликовали запись", p.articles) { v ->
        toggle("article", v) { x, b -> x.copy(articles = b) }
    }
    Category("Уведомления о комментариях")
    SwitchRow("Уведомления об ответах", "Если кто-то отвечает на ваши комментарии", p.comments) { v -> toggle("comment", v) { x, b -> x.copy(comments = b) } }
    SwitchRow("Комментарии к коллекциям", "Если кто-то комментирует ваши коллекции", p.myCollectionComments) { v ->
        toggle("my/collection/comment", v) { x, b -> x.copy(myCollectionComments = b) }
    }
    SwitchRow("Комментарии к записям", "Если кто-то комментирует записи в вашем блоге", p.myArticleComments) { v ->
        toggle("my/article/comment", v) { x, b -> x.copy(myArticleComments = b) }
    }
    Category("Уведомления о жалобах")
    SwitchRow("Получать уведомления", "Если отправленная вами жалоба была обработана модератором", p.reportProcess) { v ->
        toggle("report/process", v) { x, b -> x.copy(reportProcess = b) }
    }

    if (typePicker) {
        TypePickerDialog(allTypes, p.types, onDismiss = { typePicker = false }) { id ->
            val before = prefs ?: return@TypePickerDialog
            val next = before.types + id
            prefs = before.copy(types = next)
            scope.launch { if (!apiClient.editNotificationTypes(next)) { prefs = before; fail(null) } }
        }
    }
}

@Composable
private fun TypePickerDialog(all: List<VoiceoverType>, selected: Set<Long>, onDismiss: () -> Unit, onPick: (Long) -> Unit) {
    var query by remember { mutableStateOf("") }
    Dialog(onDismissRequest = onDismiss) {
        Surface(color = AnixSurface, shape = RoundedCornerShape(20.dp), modifier = Modifier.width(420.dp).height(520.dp)) {
            Column(Modifier.padding(18.dp)) {
                Text("Озвучки для уведомлений", color = Color.White, fontSize = 17.sp, fontWeight = FontWeight.SemiBold)
                Spacer(Modifier.height(10.dp))
                OutlinedTextField(
                    value = query, onValueChange = { query = it }, singleLine = true,
                    placeholder = { Text("Поиск озвучки", color = AnixTextSecondary) },
                    colors = editorFieldColors(), modifier = Modifier.fillMaxWidth()
                )
                Spacer(Modifier.height(8.dp))
                val list = remember(all, query, selected) {
                    all.filter { it.id !in selected && (query.isBlank() || it.name.contains(query.trim(), ignoreCase = true)) }
                }
                if (all.isEmpty()) {
                    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) { CircularProgressIndicator(color = AnixLavender) }
                } else {
                    androidx.compose.foundation.lazy.LazyColumn(Modifier.weight(1f)) {
                        items(list.size) { i ->
                            val t = list[i]
                            Text(
                                t.name, color = Color.White, fontSize = 14.sp,
                                modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(10.dp))
                                    .clickable { onPick(t.id); onDismiss() }.padding(horizontal = 10.dp, vertical = 9.dp)
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun AppearanceSection() {
    val s = AppSettings.data
    ChoiceRow(
        "Вкладка на главной по умолчанию", "Применится при следующем запуске",
        listOf("Моя вкладка", "Аниме", "Дунхуа", "Последнее", "Онгоинги", "Анонсы", "Завершенные", "Фильмы", "OVA").mapIndexed { i, t -> i to t },
        s.homeDefaultPage
    ) { v -> AppSettings.update { it.copy(homeDefaultPage = v) } }
    ChoiceRow(
        "Вкладка в закладках по умолчанию", "Применится при следующем запуске",
        listOf("Коллекции", "История", "Избранное", "Смотрю", "В планах", "Просмотрено", "Отложено", "Брошено").mapIndexed { i, t -> i to t },
        s.bookmarksDefaultPage
    ) { v -> AppSettings.update { it.copy(bookmarksDefaultPage = v) } }
    ChoiceRow(
        "Формат времени просмотра в профиле", null,
        listOf(0 to "Дни и часы", 1 to "Часы"), s.watchedTimeFormat
    ) { v -> AppSettings.update { it.copy(watchedTimeFormat = v) } }
}

@Composable
private fun DataSection(apiClient: AnixartApiClient, ok: (String) -> Unit, fail: (String?) -> Unit) {
    val scope = rememberCoroutineScope()
    var exportOpen by remember { mutableStateOf(false) }
    var cacheUsed by remember { mutableStateOf<Long?>(null) }
    var cacheVersion by remember { mutableStateOf(0) }
    var confirmWeb by remember { mutableStateOf(false) }
    LaunchedEffect(cacheVersion) { cacheUsed = withContext(Dispatchers.IO) { ImageCache.usedBytes() } }

    var switchingHost by remember { mutableStateOf(false) }
    Category("Соединение")
    SwitchRow(
        "Альтернативное соединение",
        if (switchingHost) "Ищем доступный адрес…" else "Включите, если провайдер блокирует сервер Anixart. На загрузку видео не влияет",
        ApiHost.isAlternative, enabled = !switchingHost
    ) { v ->
        if (!v) {
            ApiHost.disableAlternative()
            ok("Используется основной адрес сервера")
        } else {
            switchingHost = true
            scope.launch {
                try {
                    if (ApiHost.enableAlternative()) ok("Альтернативное соединение включено") else fail("Запасные адреса тоже не отвечают")
                } finally {
                    switchingHost = false
                }
            }
        }
    }

    Category("Закладки")
    ActionRow(
        "Экспорт закладок", "Выгрузить закладки из приложения таблицей CSV на компьютер", Icons.Outlined.Upload,
        enabled = SessionManager.currentSession != null
    ) { exportOpen = true }
    if (SessionManager.currentSession == null) Text("Для экспорта нужно войти в аккаунт", color = AnixTextSecondary, fontSize = 12.sp, modifier = Modifier.padding(horizontal = 8.dp))

    Category("Кэш изображений")
    ActionRow("Занято", cacheUsed?.let { formatBytes(it) } ?: "Подсчёт…", enabled = false) {}
    ChoiceRow(
        "Размер кэша изображений", "Новый лимит применится после перезапуска",
        listOf(100, 250, 500, 1000, 2000).map { it to (if (it >= 1000) "${it / 1000} ГБ" else "$it МБ") },
        AppSettings.data.imageCacheMb
    ) { v -> AppSettings.update { it.copy(imageCacheMb = v) } }
    ActionRow("Очистить кэш", "Обложки и аватары загрузятся заново", Icons.Outlined.DeleteOutline) {
        scope.launch {
            withContext(Dispatchers.IO) { ImageCache.clear() }
            cacheVersion++
            ok("Кэш изображений очищен")
        }
    }

    Category("Веб-плеер")
    ActionRow("Очистить веб-кэш", "Для решения проблем с загрузкой веб-плеера балансера", Icons.Outlined.DeleteOutline) { confirmWeb = true }
    if (confirmWeb) {
        ConfirmDialog(
            "Очистить веб-кэш?", "Будут удалены куки и кэш встроенного веб-плеера. Если он сейчас открыт, часть файлов удалится после перезапуска.", "Очистить",
            onConfirm = {
                scope.launch {
                    val dir = com.anixart.desktop.data.session.AppPaths.webDataDir
                    val left = withContext(Dispatchers.IO) {
                        dir.walkBottomUp().filter { it != dir }.forEach { it.delete() }
                        dir.walkTopDown().count { it.isFile }
                    }
                    if (left == 0) ok("Веб-кэш очищен") else ok("Веб-кэш очищен частично: $left файлов заняты, перезапустите приложение")
                }
            },
            onDismiss = { confirmWeb = false }
        )
    }

    if (exportOpen) BookmarksExportDialog(apiClient, onDismiss = { exportOpen = false }, ok = ok, fail = fail)
}

@Composable
private fun BookmarksExportDialog(apiClient: AnixartApiClient, onDismiss: () -> Unit, ok: (String) -> Unit, fail: (String?) -> Unit) {
    val scope = rememberCoroutineScope()
    var lists by remember { mutableStateOf(setOf(1, 2, 3, 4, 5)) }
    var withOriginal by remember { mutableStateOf(true) }
    var withAlt by remember { mutableStateOf(false) }
    var withStatus by remember { mutableStateOf(true) }
    var withVote by remember { mutableStateOf(true) }
    var busy by remember { mutableStateOf(false) }

    Dialog(onDismissRequest = { if (!busy) onDismiss() }) {
        Surface(color = AnixSurface, shape = RoundedCornerShape(20.dp), modifier = Modifier.width(440.dp)) {
            Column(Modifier.padding(20.dp)) {
                Text("Экспорт закладок", color = Color.White, fontSize = 18.sp, fontWeight = FontWeight.SemiBold)
                Text("Ваши закладки будут выгружены в виде таблицы CSV", color = AnixTextSecondary, fontSize = 12.sp)
                Spacer(Modifier.height(12.dp))
                Text("Списки", color = AnixLavender, fontSize = 13.sp)
                Spacer(Modifier.height(6.dp))
                @OptIn(ExperimentalLayoutApi::class)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    LIST_NAMES.forEach { (st, name) -> ChoiceChip(name, st in lists) { lists = if (st in lists) lists - st else lists + st } }
                }
                Spacer(Modifier.height(12.dp))
                Text("Дополнительные данные", color = AnixLavender, fontSize = 13.sp)
                listOf(
                    Triple("Оригинальное название", withOriginal) { v: Boolean -> withOriginal = v },
                    Triple("Альтернативные названия", withAlt) { v: Boolean -> withAlt = v },
                    Triple("Избранное и статус просмотра", withStatus) { v: Boolean -> withStatus = v },
                    Triple("Ваша оценка", withVote) { v: Boolean -> withVote = v }
                ).forEach { (label, value, set) ->
                    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth().clickable { set(!value) }) {
                        Checkbox(checked = value, onCheckedChange = set, colors = CheckboxDefaults.colors(checkedColor = AnixLavender))
                        Text(label, color = Color.White, fontSize = 14.sp)
                    }
                }
                Spacer(Modifier.height(14.dp))
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End, verticalAlignment = Alignment.CenterVertically) {
                    if (busy) CircularProgressIndicator(color = AnixLavender, modifier = Modifier.size(22.dp).padding(end = 8.dp), strokeWidth = 2.dp)
                    TextButton(onClick = onDismiss, enabled = !busy) { Text("Отмена", color = AnixTextSecondary) }
                    Button(
                        onClick = {
                            val target = pickSaveFile("anixart_bookmarks.csv") ?: return@Button
                            busy = true
                            scope.launch {
                                val releases = apiClient.exportBookmarks(lists.sorted())
                                if (releases == null) { busy = false; fail(null); return@launch }
                                val result = runCatching {
                                    withContext(Dispatchers.IO) { writeBookmarksCsv(target, releases, withOriginal, withAlt, withStatus, withVote) }
                                }
                                busy = false
                                result.onSuccess {
                                    ok("Экспортировано ${releases.size} тайтлов: ${target.absolutePath}")
                                    onDismiss()
                                }.onFailure { fail("Не удалось записать файл: ${it.message}") }
                            }
                        },
                        enabled = !busy && lists.isNotEmpty(),
                        colors = ButtonDefaults.buttonColors(containerColor = AnixLavender),
                        shape = RoundedCornerShape(12.dp)
                    ) { Text("Сохранить CSV", color = Color(0xFF121212), fontWeight = FontWeight.SemiBold) }
                }
            }
        }
    }
}

private fun pickSaveFile(defaultName: String): File? {
    val dialog = java.awt.FileDialog(null as java.awt.Frame?, "Сохранить экспорт", java.awt.FileDialog.SAVE)
    dialog.file = defaultName
    dialog.isVisible = true
    val dir = dialog.directory
    val name = dialog.file
    dialog.dispose()
    if (dir == null || name == null) return null
    return File(dir, if (name.lowercase().endsWith(".csv")) name else "$name.csv")
}

private fun writeBookmarksCsv(
    file: File, releases: List<AnixRelease>,
    original: Boolean, alt: Boolean, status: Boolean, vote: Boolean
) {
    fun cell(v: String) = "\"" + (if (v.firstOrNull() in setOf('=', '+', '-', '@', '\t', '\r')) "'$v" else v).replace("\"", "\"\"") + "\""
    val header = buildList {
        add("#"); add("Русское название")
        if (original) add("Оригинальное название")
        if (alt) add("Альтернативные названия")
        if (status) { add("В избранном"); add("Статус просмотра") }
        if (vote) add("Ваша оценка")
    }
    val statusNames = mapOf(1 to "Смотрю", 2 to "В планах", 3 to "Просмотрено", 4 to "Отложено", 5 to "Брошено")
    val rows = releases.mapIndexed { i, r ->
        buildList {
            add("${i + 1}")
            add(r.titleRu?.takeIf { it.isNotBlank() } ?: "Не указано русское название")
            if (original) add(r.titleOriginal?.takeIf { it.isNotBlank() } ?: "Не указано")
            if (alt) add(r.titleAlt?.takeIf { it.isNotBlank() } ?: "Не указаны")
            if (status) {
                add(if (r.isFavorite == true) "Добавлено" else "Не добавлено")
                add(statusNames[r.profileListStatus ?: 0] ?: "Не добавлено")
            }
            if (vote) add(r.yourVote?.takeIf { it > 0 }?.let { "$it из 5" } ?: "Не оценено")
        }
    }
    file.writeText("﻿" + (listOf(header) + rows).joinToString("\r\n") { r -> r.joinToString(",") { cell(it) } }, Charsets.UTF_8)
}

@Composable
private fun AboutSection() {
    val uri = LocalUriHandler.current
    fun link(path: String) = "$SITE$path?dark=true"
    ActionRow("Помощь", "Ответы на частые вопросы", Icons.AutoMirrored.Filled.OpenInNew) { runCatching { uri.openUri(link("faq")) } }
    ActionRow("Правила сообщества", "Правила поведения в комментариях и на сайте", Icons.AutoMirrored.Filled.OpenInNew) { runCatching { uri.openUri(link("rules")) } }
    Spacer(Modifier.height(16.dp))
    Text("Anixart Desktop — неофициальный клиент для ПК", color = AnixTextSecondary, fontSize = 12.sp, modifier = Modifier.padding(horizontal = 8.dp))
}
