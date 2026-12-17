package com.anixart.desktop.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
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
import androidx.compose.ui.window.Dialog
import coil3.compose.AsyncImage
import com.anixart.desktop.data.api.AnixartApiClient
import com.anixart.desktop.data.model.*
import com.anixart.desktop.data.session.SessionManager
import com.anixart.desktop.ui.theme.*
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.io.File

fun pickImageFile(title: String = "Выберите изображение"): File? {
    val dialog = java.awt.FileDialog(null as java.awt.Frame?, title, java.awt.FileDialog.LOAD)
    dialog.setFilenameFilter { _, name -> name.lowercase().let { it.endsWith(".jpg") || it.endsWith(".jpeg") || it.endsWith(".png") || it.endsWith(".webp") || it.endsWith(".gif") } }
    dialog.file = "*.jpg;*.jpeg;*.png;*.webp;*.gif"
    dialog.isVisible = true
    val f = dialog.files?.firstOrNull()
    dialog.dispose()
    return f?.takeIf { it.exists() }
}

@Composable
fun editorFieldColors() = OutlinedTextFieldDefaults.colors(
    focusedTextColor = Color.White, unfocusedTextColor = Color.White,
    focusedBorderColor = AnixLavender, unfocusedBorderColor = AnixSurfaceElevated,
    focusedLabelColor = AnixLavender, unfocusedLabelColor = AnixTextSecondary, cursorColor = AnixLavender
)

@Composable
fun CollectionEditorDialog(
    apiClient: AnixartApiClient,
    existing: CollectionItem?,
    initialReleases: List<AnixRelease> = emptyList(),
    onDismiss: () -> Unit,
    onSaved: (CollectionItem) -> Unit,
    onDeleted: () -> Unit = {}
) {
    val scope = rememberCoroutineScope()
    var title by remember { mutableStateOf(existing?.title.orEmpty()) }
    var description by remember { mutableStateOf(existing?.description.orEmpty()) }
    var isPrivate by remember { mutableStateOf(existing?.isPrivate ?: false) }
    var releases by remember { mutableStateOf(initialReleases) }
    var cover by remember { mutableStateOf(existing?.image) }
    var pendingCover by remember { mutableStateOf<File?>(null) }
    var loadingReleases by remember { mutableStateOf(existing != null) }
    var saving by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }
    var confirmDelete by remember { mutableStateOf(false) }
    var query by remember { mutableStateOf("") }
    var results by remember { mutableStateOf<List<AnixRelease>>(emptyList()) }

    LaunchedEffect(existing?.id) {
        if (existing != null) {
            releases = apiClient.getMyCollectionReleases(existing.id)
            loadingReleases = false
        }
    }
    LaunchedEffect(query) {
        if (query.isBlank()) { results = emptyList(); return@LaunchedEffect }
        delay(400)
        results = apiClient.searchReleases(query.trim(), 0).take(15)
    }

    fun save() {
        if (title.isBlank()) { error = "Введите название"; return }
        if (releases.isEmpty()) { error = "Добавьте хотя бы один релиз"; return }
        saving = true
        error = null
        scope.launch {
            val req = CollectionEditRequest(title.trim(), description.trim(), releases.map { it.id }, isPrivate)
            val res = if (existing == null) apiClient.createCollection(req) else apiClient.editCollection(existing.id, req)
            if (res.code != 0) {
                error = res.message ?: apiClient.lastError ?: "Не удалось сохранить"
                saving = false
                return@launch
            }
            var saved = res.collection ?: (existing ?: CollectionItem()).copy(title = req.title, description = req.description, isPrivate = isPrivate, releaseCount = releases.size)
            pendingCover?.let { f ->
                val url = apiClient.editCollectionImage(saved.id, f)
                if (url != null) saved = saved.copy(image = url) else error = "Коллекция сохранена, но обложку загрузить не удалось"
            }
            saving = false
            onSaved(saved)
            if (error == null) onDismiss()
        }
    }

    Dialog(onDismissRequest = onDismiss) {
        Surface(color = AnixSurface, shape = RoundedCornerShape(22.dp), modifier = Modifier.width(760.dp).heightIn(max = 820.dp)) {
            Column(Modifier.padding(22.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(if (existing == null) "Новая коллекция" else "Редактирование коллекции", color = Color.White, fontSize = 20.sp, fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f))
                    IconButton(onClick = onDismiss) { Icon(Icons.Default.Close, "Закрыть", tint = AnixTextSecondary) }
                }
                Spacer(Modifier.height(12.dp))
                Row {
                    Box(
                        Modifier.width(220.dp).height(130.dp).clip(RoundedCornerShape(14.dp)).background(AnixSurfaceElevated)
                            .clickable { pickImageFile("Обложка коллекции")?.let { pendingCover = it } },
                        contentAlignment = Alignment.Center
                    ) {
                        val model: Any? = pendingCover ?: cover
                        if (model != null) AsyncImage(model, null, contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize())
                        Box(Modifier.align(Alignment.BottomCenter).fillMaxWidth().background(Color.Black.copy(alpha = 0.55f)).padding(6.dp), contentAlignment = Alignment.Center) {
                            Text(if (model == null) "Выбрать обложку" else "Сменить обложку", color = Color.White, fontSize = 12.sp)
                        }
                    }
                    Spacer(Modifier.width(16.dp))
                    Column(Modifier.weight(1f)) {
                        OutlinedTextField(
                            value = title, onValueChange = { if (it.length <= 60) title = it },
                            label = { Text("Название") }, singleLine = true, colors = editorFieldColors(), modifier = Modifier.fillMaxWidth()
                        )
                        Spacer(Modifier.height(6.dp))
                        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.clickable { isPrivate = !isPrivate }) {
                            Switch(checked = isPrivate, onCheckedChange = { isPrivate = it }, colors = SwitchDefaults.colors(checkedTrackColor = AnixActiveIndicator, checkedThumbColor = AnixLavender))
                            Spacer(Modifier.width(10.dp))
                            Column {
                                Text("Приватная коллекция", color = Color.White, fontSize = 14.sp)
                                Text("Видна только вам", color = AnixTextSecondary, fontSize = 12.sp)
                            }
                        }
                    }
                }
                Spacer(Modifier.height(10.dp))
                OutlinedTextField(
                    value = description, onValueChange = { if (it.length <= 1000) description = it },
                    label = { Text("Описание") }, minLines = 2, maxLines = 4, colors = editorFieldColors(), modifier = Modifier.fillMaxWidth()
                )
                Spacer(Modifier.height(14.dp))
                Text("Релизы (${releases.size})", color = Color.White, fontSize = 15.sp, fontWeight = FontWeight.SemiBold)
                Spacer(Modifier.height(6.dp))
                Box {
                    OutlinedTextField(
                        value = query, onValueChange = { query = it }, singleLine = true,
                        placeholder = { Text("Найти релиз, чтобы добавить", color = AnixTextSecondary) },
                        leadingIcon = { Icon(Icons.Default.Search, null, tint = AnixTextSecondary) },
                        colors = editorFieldColors(), modifier = Modifier.fillMaxWidth()
                    )
                }
                if (results.isNotEmpty()) {
                    Surface(color = AnixSurfaceElevated, shape = RoundedCornerShape(12.dp), modifier = Modifier.fillMaxWidth().padding(top = 4.dp)) {
                        LazyColumn(Modifier.heightIn(max = 220.dp)) {
                            items(results, key = { it.id }) { r ->
                                val added = releases.any { it.id == r.id }
                                ReleaseLine(r) {
                                    IconButton(onClick = {
                                        releases = if (added) releases.filterNot { it.id == r.id } else releases + r
                                    }) {
                                        Icon(if (added) Icons.Default.Check else Icons.Default.Add, null, tint = AnixLavender)
                                    }
                                }
                            }
                        }
                    }
                }
                Spacer(Modifier.height(8.dp))
                Box(Modifier.weight(1f, fill = false).heightIn(min = 60.dp)) {
                    if (loadingReleases) CircularProgressIndicator(color = AnixLavender, modifier = Modifier.align(Alignment.Center))
                    else if (releases.isEmpty()) Text("Коллекция пуста — найдите релизы через поиск выше", color = AnixTextSecondary, fontSize = 13.sp, modifier = Modifier.padding(8.dp))
                    else LazyColumn {
                        items(releases, key = { it.id }) { r ->
                            val i = releases.indexOf(r)
                            ReleaseLine(r) {
                                IconButton(enabled = i > 0, onClick = {
                                    releases = releases.toMutableList().apply { add(i - 1, removeAt(i)) }
                                }) { Icon(Icons.Default.KeyboardArrowUp, "Выше", tint = if (i > 0) AnixTextSecondary else AnixSurfaceElevated) }
                                IconButton(enabled = i < releases.size - 1, onClick = {
                                    releases = releases.toMutableList().apply { add(i + 1, removeAt(i)) }
                                }) { Icon(Icons.Default.KeyboardArrowDown, "Ниже", tint = if (i < releases.size - 1) AnixTextSecondary else AnixSurfaceElevated) }
                                IconButton(onClick = { releases = releases.filterNot { it.id == r.id } }) {
                                    Icon(Icons.Default.DeleteOutline, "Убрать", tint = AnixTextSecondary)
                                }
                            }
                        }
                    }
                }
                error?.let { Text(it, color = Color(0xFFF2A7A5), fontSize = 13.sp, modifier = Modifier.padding(top = 8.dp)) }
                Spacer(Modifier.height(12.dp))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    if (existing != null) {
                        TextButton(onClick = { confirmDelete = true }) { Text("Удалить коллекцию", color = Color(0xFFF2A7A5)) }
                    }
                    Spacer(Modifier.weight(1f))
                    TextButton(onClick = onDismiss) { Text("Отмена", color = AnixTextSecondary) }
                    Spacer(Modifier.width(8.dp))
                    Button(onClick = { save() }, enabled = !saving, colors = ButtonDefaults.buttonColors(containerColor = AnixActiveIndicator)) {
                        if (saving) CircularProgressIndicator(color = AnixLavender, strokeWidth = 2.dp, modifier = Modifier.size(16.dp))
                        else Text(if (existing == null) "Создать" else "Сохранить", color = AnixLavender)
                    }
                }
            }
        }
    }

    if (confirmDelete && existing != null) {
        AlertDialog(
            onDismissRequest = { confirmDelete = false },
            containerColor = AnixSurface,
            title = { Text("Удалить коллекцию?", color = Color.White) },
            text = { Text("«${existing.title}» будет удалена вместе с комментариями. Это действие нельзя отменить.", color = AnixTextSecondary) },
            confirmButton = {
                TextButton(onClick = {
                    confirmDelete = false
                    scope.launch {
                        if (apiClient.deleteCollection(existing.id)) { onDismiss(); onDeleted() }
                        else error = apiClient.lastError ?: "Не удалось удалить коллекцию"
                    }
                }) { Text("Удалить", color = Color(0xFFF2A7A5)) }
            },
            dismissButton = { TextButton(onClick = { confirmDelete = false }) { Text("Отмена", color = AnixTextSecondary) } }
        )
    }
}

@Composable
private fun ReleaseLine(r: AnixRelease, actions: @Composable RowScope.() -> Unit) {
    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth().padding(horizontal = 6.dp, vertical = 4.dp)) {
        AsyncImage(r.image ?: r.poster, null, contentScale = ContentScale.Crop, modifier = Modifier.width(36.dp).height(50.dp).clip(RoundedCornerShape(6.dp)).background(AnixSurface))
        Spacer(Modifier.width(10.dp))
        Column(Modifier.weight(1f)) {
            Text(r.displayTitle, color = Color.White, fontSize = 13.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text(listOfNotNull(r.year, r.category?.name).joinToString(" • "), color = AnixTextSecondary, fontSize = 11.sp)
        }
        actions()
    }
}

@Composable
fun AddToCollectionDialog(
    apiClient: AnixartApiClient,
    release: AnixRelease,
    onDismiss: () -> Unit
) {
    val scope = rememberCoroutineScope()
    var collections by remember { mutableStateOf<List<CollectionItem>>(emptyList()) }
    var isLoading by remember { mutableStateOf(true) }
    var status by remember { mutableStateOf<String?>(null) }
    var added by remember { mutableStateOf(setOf<Long>()) }
    var creating by remember { mutableStateOf(false) }

    suspend fun load() {
        isLoading = true
        val all = mutableListOf<CollectionItem>()
        var p = 0
        while (p < 10) {
            val chunk = apiClient.getMyCollectionsForRelease(release.id, p)
            all += chunk
            if (chunk.size < 25) break
            p++
        }
        if (all.isEmpty()) {
            SessionManager.currentSession?.profileId?.let { all += apiClient.getProfileCollections(it, 0) }
        }
        collections = all
        isLoading = false
    }
    LaunchedEffect(release.id) { load() }

    Dialog(onDismissRequest = onDismiss) {
        Surface(color = AnixSurface, shape = RoundedCornerShape(22.dp), modifier = Modifier.width(520.dp).heightIn(max = 640.dp)) {
            Column(Modifier.padding(22.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text("Добавить в коллекцию", color = Color.White, fontSize = 19.sp, fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f))
                    IconButton(onClick = onDismiss) { Icon(Icons.Default.Close, "Закрыть", tint = AnixTextSecondary) }
                }
                Text(release.displayTitle, color = AnixTextSecondary, fontSize = 13.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Spacer(Modifier.height(12.dp))
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).background(AnixSurfaceElevated).clickable { creating = true }.padding(12.dp)
                ) {
                    Icon(Icons.Default.Add, null, tint = AnixLavender)
                    Spacer(Modifier.width(10.dp))
                    Text("Новая коллекция с этим релизом", color = AnixLavender, fontSize = 14.sp)
                }
                Spacer(Modifier.height(10.dp))
                Box(Modifier.weight(1f, fill = false)) {
                    when {
                        isLoading -> CircularProgressIndicator(color = AnixLavender, modifier = Modifier.padding(30.dp).align(Alignment.Center))
                        collections.isEmpty() -> Text("У вас пока нет коллекций", color = AnixTextSecondary, modifier = Modifier.padding(12.dp))
                        else -> LazyColumn(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            items(collections, key = { it.id }) { c ->
                                val isAdded = c.id in added
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).background(AnixSurfaceElevated)
                                        .clickable(enabled = !isAdded) {
                                            scope.launch {
                                                val code = apiClient.addReleaseToCollection(c.id, release.id)
                                                if (code == 0) { added = added + c.id; status = "Добавлено в «${c.title}»" }
                                                else status = releaseAddMessage(code) ?: apiClient.lastError
                                            }
                                        }
                                        .padding(10.dp)
                                ) {
                                    AsyncImage(c.image, null, contentScale = ContentScale.Crop, modifier = Modifier.width(64.dp).height(40.dp).clip(RoundedCornerShape(8.dp)).background(AnixSurface))
                                    Spacer(Modifier.width(12.dp))
                                    Column(Modifier.weight(1f)) {
                                        Row(verticalAlignment = Alignment.CenterVertically) {
                                            if (c.isPrivate) { Icon(Icons.Default.Lock, null, tint = AnixTextSecondary, modifier = Modifier.size(13.dp)); Spacer(Modifier.width(4.dp)) }
                                            Text(c.title, color = Color.White, fontSize = 14.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                        }
                                        Text("${c.count + if (isAdded) 1 else 0} тайтлов", color = AnixTextSecondary, fontSize = 12.sp)
                                    }
                                    if (isAdded) Icon(Icons.Default.Check, null, tint = AnixLavender)
                                }
                            }
                        }
                    }
                }
                status?.let { Text(it, color = AnixLavender, fontSize = 13.sp, modifier = Modifier.padding(top = 10.dp)) }
            }
        }
    }

    if (creating) {
        CollectionEditorDialog(
            apiClient = apiClient,
            existing = null,
            initialReleases = listOf(release),
            onDismiss = { creating = false },
            onSaved = { c -> status = "Создана коллекция «${c.title}»"; scope.launch { load() } }
        )
    }
}
