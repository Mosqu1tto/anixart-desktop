package com.anixart.desktop.ui.screens

import com.anixart.desktop.ui.rememberInScreen
import com.anixart.desktop.ui.LaunchedInScreen
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Bookmark
import androidx.compose.material.icons.filled.BookmarkBorder
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil3.compose.AsyncImage
import com.anixart.desktop.data.api.AnixartApiClient
import com.anixart.desktop.data.model.AnixRelease
import com.anixart.desktop.data.model.CollectionItem
import com.anixart.desktop.data.session.SessionManager
import com.anixart.desktop.ui.components.AnimeCard
import com.anixart.desktop.ui.components.Avatar
import com.anixart.desktop.ui.components.formatRelativeTime
import com.anixart.desktop.ui.theme.*
import kotlinx.coroutines.launch

@Composable
fun CollectionScreen(
    preview: CollectionItem,
    apiClient: AnixartApiClient,
    onBack: () -> Unit,
    onReleaseClick: (AnixRelease) -> Unit,
    onProfileClick: (Long) -> Unit,
    onRequireAuth: () -> Unit,
    focus: com.anixart.desktop.data.model.CommentFocus? = null
) {
    val scope = rememberCoroutineScope()
    var collection by rememberInScreen("collection", preview.id) { mutableStateOf(preview) }
    var isFavorite by rememberInScreen("isFavorite", preview.id) { mutableStateOf(preview.isFavorite) }
    var releases by rememberInScreen("releases", preview.id) { mutableStateOf<List<AnixRelease>>(emptyList()) }
    var page by rememberInScreen("page", preview.id) { mutableStateOf(0) }
    var canLoadMore by rememberInScreen("canLoadMore", preview.id) { mutableStateOf(true) }
    var isLoading by rememberInScreen("isLoading", preview.id) { mutableStateOf(true) }
    var isLoadingMore by remember(preview.id) { mutableStateOf(false) }
    var section by rememberInScreen("section", preview.id) { mutableStateOf(if (focus != null) 1 else 0) }
    var editing by remember(preview.id) { mutableStateOf(false) }
    var reloadKey by rememberInScreen("reloadKey", preview.id) { mutableStateOf(0) }
    val commentBackend = remember(preview.id) { com.anixart.desktop.ui.components.collectionCommentBackend(apiClient, preview.id) }
    com.anixart.desktop.ui.components.FocusedCommentThread(commentBackend, preview.id, focus, onProfileClick, onRequireAuth)

    LaunchedInScreen("load", preview.id, reloadKey, api = apiClient) {
        page = 0
        apiClient.getCollection(preview.id)?.let {
            collection = it
            isFavorite = it.isFavorite
        }
        releases = apiClient.getCollectionReleases(preview.id, 0)
        canLoadMore = releases.size >= 25
        isLoading = false
    }

    fun loadMore() {
        if (isLoadingMore || !canLoadMore) return
        isLoadingMore = true
        scope.launch {
            val next = apiClient.getCollectionReleases(preview.id, page + 1)
            page += 1
            canLoadMore = next.isNotEmpty()
            releases = releases + next.filter { n -> releases.none { it.id == n.id } }
            isLoadingMore = false
        }
    }

    LazyVerticalGrid(
        state = rememberInScreen("grid", preview.id) { androidx.compose.foundation.lazy.grid.LazyGridState() },
        columns = GridCells.Adaptive(minSize = 155.dp),
        horizontalArrangement = Arrangement.spacedBy(14.dp),
        verticalArrangement = Arrangement.spacedBy(18.dp),
        contentPadding = PaddingValues(horizontal = 32.dp, vertical = 20.dp),
        modifier = Modifier.fillMaxSize().background(AnixDarkBackground)
    ) {
        item(span = { GridItemSpan(maxLineSpan) }) {
            Column {
                IconButton(onClick = onBack) {
                    Icon(Icons.AutoMirrored.Filled.ArrowBack, "Назад", tint = Color.White)
                }
                Spacer(modifier = Modifier.height(8.dp))
                Box(
                    modifier = Modifier.fillMaxWidth().height(220.dp).clip(RoundedCornerShape(18.dp)).background(AnixSurface)
                ) {
                    if (!collection.image.isNullOrBlank()) {
                        AsyncImage(collection.image, null, contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize())
                    }
                    Box(
                        Modifier.fillMaxSize().background(
                            Brush.verticalGradient(listOf(Color.Transparent, Color.Black.copy(alpha = 0.85f)))
                        )
                    )
                    Column(modifier = Modifier.align(Alignment.BottomStart).padding(20.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            if (collection.isPrivate) {
                                Icon(Icons.Default.Lock, "Приватная", tint = AnixLavender, modifier = Modifier.size(18.dp))
                                Spacer(Modifier.width(6.dp))
                            }
                            Text(collection.title.trim(), color = Color.White, fontSize = 26.sp, fontWeight = FontWeight.Bold)
                        }
                        Spacer(Modifier.height(6.dp))
                        Text(
                            listOfNotNull(
                                "${collection.count} тайтлов",
                                "${collection.favoritesCount} в избранном",
                                collection.commentCount.takeIf { it > 0 }?.let { "$it комментариев" },
                                collection.lastUpdateDate.takeIf { it > 0 }?.let { "обновлена ${formatRelativeTime(it)}" }
                            ).joinToString(" • "),
                            color = AnixTextSecondary, fontSize = 13.sp
                        )
                    }
                }
                Spacer(Modifier.height(16.dp))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    collection.creator?.let { creator ->
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier.clip(RoundedCornerShape(12.dp)).clickable { onProfileClick(creator.id) }.padding(6.dp)
                        ) {
                            Avatar(creator, size = 32)
                            Spacer(Modifier.width(10.dp))
                            Column {
                                Text(creator.login, color = Color.White, fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
                                Text("Автор коллекции", color = AnixTextSecondary, fontSize = 11.sp)
                            }
                        }
                    }
                    Spacer(Modifier.weight(1f))
                    if (collection.creator?.id != null && collection.creator?.id == SessionManager.currentSession?.profileId) {
                        OutlinedButton(onClick = { editing = true }, shape = RoundedCornerShape(12.dp)) {
                            Icon(Icons.Default.Edit, null, tint = AnixLavender)
                            Spacer(Modifier.width(8.dp))
                            Text("Редактировать", color = AnixLavender)
                        }
                        Spacer(Modifier.width(8.dp))
                    }
                    Button(
                        onClick = {
                            if (SessionManager.currentSession == null) { onRequireAuth(); return@Button }
                            val target = !isFavorite
                            isFavorite = target
                            scope.launch {
                                val ok = if (target) apiClient.addFavoriteCollection(collection.id) else apiClient.deleteFavoriteCollection(collection.id)
                                if (!ok) isFavorite = !target
                                else collection = collection.copy(favoritesCount = collection.favoritesCount + if (target) 1 else -1)
                            }
                        },
                        colors = ButtonDefaults.buttonColors(containerColor = if (isFavorite) AnixActiveIndicator else AnixSurfaceElevated),
                        shape = RoundedCornerShape(12.dp)
                    ) {
                        Icon(if (isFavorite) Icons.Default.Bookmark else Icons.Default.BookmarkBorder, null, tint = AnixLavender)
                        Spacer(Modifier.width(8.dp))
                        Text(if (isFavorite) "В закладках" else "В закладки", color = AnixLavender)
                    }
                }
                if (!collection.description.isNullOrBlank()) {
                    Spacer(Modifier.height(12.dp))
                    Text(collection.description!!.trim(), color = Color(0xFFD8D8E2), fontSize = 14.sp, lineHeight = 20.sp)
                }
                Spacer(Modifier.height(16.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    listOf("Тайтлы (${collection.count})", "Комментарии (${collection.commentCount})").forEachIndexed { i, label ->
                        val active = section == i
                        Box(
                            Modifier.clip(RoundedCornerShape(18.dp))
                                .background(if (active) AnixActiveIndicator else AnixSurfaceElevated)
                                .clickable { section = i }
                                .padding(horizontal = 16.dp, vertical = 7.dp)
                        ) {
                            Text(label, color = if (active) AnixLavender else AnixTextSecondary, fontSize = 13.sp,
                                fontWeight = if (active) FontWeight.SemiBold else FontWeight.Normal)
                        }
                    }
                }
                Spacer(Modifier.height(16.dp))
                if (section == 1) {
                    com.anixart.desktop.ui.components.CommentsSection(commentBackend, preview.id, onProfileClick, onRequireAuth)
                } else if (isLoading) {
                    Box(Modifier.fillMaxWidth().padding(40.dp), contentAlignment = Alignment.Center) {
                        CircularProgressIndicator(color = AnixLavender)
                    }
                } else if (releases.isEmpty()) {
                    Text("В коллекции нет релизов", color = AnixTextSecondary)
                }
            }
        }
        if (section == 0) itemsIndexed(releases, key = { i, r -> "${r.id}_$i" }) { index, r ->
            if (index >= releases.size - 6) LaunchedEffect(releases.size) { loadMore() }
            AnimeCard(release = r, onClick = { onReleaseClick(r) })
        }
        if (isLoadingMore && section == 0) {
            item(span = { GridItemSpan(maxLineSpan) }) {
                Box(Modifier.fillMaxWidth().padding(16.dp), contentAlignment = Alignment.Center) {
                    CircularProgressIndicator(color = AnixLavender, modifier = Modifier.size(28.dp))
                }
            }
        }
    }
    if (editing) {
        com.anixart.desktop.ui.components.CollectionEditorDialog(
            apiClient = apiClient,
            existing = collection,
            onDismiss = { editing = false },
            onSaved = { c -> collection = collection.copy(title = c.title, description = c.description, isPrivate = c.isPrivate, image = c.image ?: collection.image); reloadKey++ },
            onDeleted = onBack
        )
    }
}
