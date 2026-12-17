package com.anixart.desktop.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil3.compose.AsyncImage
import com.anixart.desktop.data.api.AnixartApiClient
import com.anixart.desktop.data.model.ArticleChannel
import com.anixart.desktop.data.model.ArticleItem
import com.anixart.desktop.data.model.stripHtml
import com.anixart.desktop.ui.LaunchedInScreen
import com.anixart.desktop.ui.rememberInScreen
import com.anixart.desktop.ui.components.*
import com.anixart.desktop.ui.theme.*
import kotlinx.coroutines.launch

@Composable
fun ChannelScreen(
    preview: ArticleChannel,
    apiClient: AnixartApiClient,
    onBack: () -> Unit,
    onOpenArticle: (ArticleItem) -> Unit,
    onChannelClick: (ArticleChannel) -> Unit,
    onProfileClick: (Long) -> Unit,
    onRequireAuth: () -> Unit
) {
    val scope = rememberCoroutineScope()
    var channel by rememberInScreen("channel") { mutableStateOf(preview) }
    val pager = rememberInScreen("articles") { Pager<ArticleItem> { it.id } }
    val listState = rememberInScreen("list") { LazyListState() }
    val load: suspend (Int) -> List<ArticleItem> = { apiClient.getChannelArticles(preview.id, it) }

    LaunchedInScreen("info", preview.id, api = apiClient) { apiClient.getChannel(preview.id)?.let { channel = it } }
    LaunchedInScreen("load", preview.id, api = apiClient) { pager.refresh(apiClient, load) }
    LoadMoreEffect(listState, pager.items.size) { scope.launch { pager.more(apiClient, load) } }

    LazyColumn(
        state = listState,
        modifier = Modifier.fillMaxSize().background(AnixDarkBackground),
        contentPadding = PaddingValues(horizontal = 32.dp, vertical = 20.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        item {
            Column(Modifier.widthIn(max = ArticleColumnWidth).fillMaxWidth()) {
                IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Filled.ArrowBack, "Назад", tint = Color.White) }
                Spacer(Modifier.height(8.dp))
                Box(Modifier.fillMaxWidth().height(200.dp).clip(RoundedCornerShape(18.dp)).background(AnixSurface)) {
                    if (!channel.cover.isNullOrBlank()) {
                        AsyncImage(channel.cover, null, contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize())
                    }
                    Box(Modifier.fillMaxSize().background(Brush.verticalGradient(listOf(Color.Transparent, Color.Black.copy(alpha = 0.8f)))))
                    Row(Modifier.align(Alignment.BottomStart).padding(18.dp), verticalAlignment = Alignment.CenterVertically) {
                        ChannelAvatar(channel, size = 72)
                        Spacer(Modifier.width(14.dp))
                        Column(Modifier.weight(1f)) {
                            ChannelTitle(channel, 22)
                            Text(
                                listOfNotNull(
                                    if (channel.isBlog) "Блог" else "Канал",
                                    "${channel.subscriberCount} подписчиков",
                                    "${channel.articleCount} записей",
                                    channel.creationDate.takeIf { it > 0 }?.let { "создан ${formatRelativeTime(it)}" }
                                ).joinToString(" • "),
                                color = AnixTextSecondary, fontSize = 13.sp
                            )
                        }
                        SubscribeButton(channel, apiClient, onRequireAuth) { sub ->
                            channel = channel.copy(isSubscribed = sub, subscriberCount = channel.subscriberCount + if (sub) 1 else -1)
                        }
                    }
                }
                channel.description?.takeIf { it.isNotBlank() }?.let {
                    Spacer(Modifier.height(12.dp))
                    Text(stripHtml(it), color = Color(0xFFD8D8E2), fontSize = 14.sp, lineHeight = 20.sp)
                }
                if (channel.isBlog && channel.blogProfileId != null) {
                    TextButton(onClick = { onProfileClick(channel.blogProfileId!!) }) { Text("Профиль автора", color = AnixLavender) }
                }
                Spacer(Modifier.height(6.dp))
                Text("Записи", color = Color.White, fontSize = 18.sp, fontWeight = FontWeight.SemiBold)
            }
        }
        when {
            pager.isLoading && pager.items.isEmpty() -> item { CircularProgressIndicator(color = AnixLavender, modifier = Modifier.padding(30.dp)) }
            pager.items.isEmpty() -> item { Text(apiClient.lastError ?: "Записей пока нет", color = AnixTextSecondary, modifier = Modifier.padding(30.dp)) }
            else -> items(pager.items, key = { it.id }) { a ->
                ArticleCard(a, apiClient, onOpenArticle, { if (it.id != channel.id) onChannelClick(it) }, onProfileClick, onRequireAuth)
            }
        }
        if (pager.isLoadingMore) item { CircularProgressIndicator(color = AnixLavender, modifier = Modifier.padding(16.dp).size(28.dp)) }
    }
}
