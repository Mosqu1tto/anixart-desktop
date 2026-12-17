package com.anixart.desktop.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.anixart.desktop.data.api.AnixartApiClient
import com.anixart.desktop.data.model.ArticleChannel
import com.anixart.desktop.data.model.ArticleItem
import com.anixart.desktop.ui.LaunchedInScreen
import com.anixart.desktop.ui.LocalScreenStore
import com.anixart.desktop.ui.rememberInScreen
import com.anixart.desktop.ui.components.*
import com.anixart.desktop.ui.theme.*
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

@Composable
fun FeedScreen(
    apiClient: AnixartApiClient,
    isAuthorized: Boolean,
    onRequireAuth: () -> Unit,
    onOpenArticle: (ArticleItem) -> Unit,
    onChannelClick: (ArticleChannel) -> Unit,
    onProfileClick: (Long) -> Unit
) {
    var selectedTab by rememberInScreen("tab") { mutableStateOf(if (isAuthorized) 0 else 2) }

    Column(modifier = Modifier.fillMaxSize()) {
        val store = LocalScreenStore.current
        Row(verticalAlignment = Alignment.CenterVertically) {
            ChipRow(listOf("Моя лента", "Последнее", "Каналы"), selectedTab) { selectedTab = it }
            Spacer(Modifier.width(4.dp))
            IconButton(onClick = { SubscriptionStore.clear(); store.reset("tab", "channels.sub") }, modifier = Modifier.size(32.dp)) {
                Icon(Icons.Default.Refresh, "Обновить", tint = AnixTextSecondary, modifier = Modifier.size(20.dp))
            }
        }
        Spacer(modifier = Modifier.height(16.dp))
        when (selectedTab) {
            0, 1 -> if (!isAuthorized) {
                Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Text("Войдите в аккаунт, чтобы видеть ленту", color = AnixTextSecondary, fontSize = 15.sp)
                        Spacer(Modifier.height(12.dp))
                        Button(onClick = onRequireAuth, colors = ButtonDefaults.buttonColors(containerColor = AnixActiveIndicator)) {
                            Text("Войти", color = AnixLavender)
                        }
                        TextButton(onClick = { selectedTab = 2 }) { Text("Смотреть каналы", color = AnixTextSecondary) }
                    }
                }
            } else {
                key(selectedTab) {
                    ArticleFeed(
                        name = "feed$selectedTab",
                        load = { p -> if (selectedTab == 0) apiClient.getFeedMy(p) else apiClient.getFeedLatest(p) },
                        emptyText = if (selectedTab == 0) "Подпишитесь на каналы, чтобы их записи появились здесь" else "Записей нет",
                        apiClient = apiClient, onOpenArticle = onOpenArticle, onChannelClick = onChannelClick,
                        onProfileClick = onProfileClick, onRequireAuth = onRequireAuth, showSubscribe = selectedTab == 1
                    )
                }
            }
            else -> ChannelsTab(apiClient, isAuthorized, onChannelClick, onRequireAuth)
        }
    }
}

@Composable
internal fun ChipRow(titles: List<String>, selected: Int, onSelect: (Int) -> Unit) {
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        titles.forEachIndexed { idx, title ->
            val isSelected = idx == selected
            Box(
                modifier = Modifier
                    .clip(RoundedCornerShape(18.dp))
                    .background(if (isSelected) AnixActiveIndicator else AnixSurfaceElevated)
                    .clickable { onSelect(idx) }
                    .padding(horizontal = 16.dp, vertical = 7.dp)
            ) {
                Text(
                    text = title,
                    color = if (isSelected) AnixLavender else AnixTextSecondary,
                    fontSize = 13.sp,
                    fontWeight = if (isSelected) FontWeight.SemiBold else FontWeight.Normal
                )
            }
        }
    }
}

@Composable
internal fun ArticleFeed(
    name: String,
    load: suspend (Int) -> List<ArticleItem>,
    emptyText: String,
    apiClient: AnixartApiClient,
    onOpenArticle: (ArticleItem) -> Unit,
    onChannelClick: (ArticleChannel) -> Unit,
    onProfileClick: (Long) -> Unit,
    onRequireAuth: () -> Unit,
    showSubscribe: Boolean = false,
    contentPadding: PaddingValues = PaddingValues(bottom = 24.dp)
) {
    val scope = rememberCoroutineScope()
    val pager = rememberInScreen("$name.articles") { Pager<ArticleItem> { it.id } }
    val listState = rememberInScreen("$name.list") { LazyListState() }
    LaunchedInScreen("$name.load", api = apiClient) { pager.refresh(apiClient, load) }
    LoadMoreEffect(listState, pager.items.size) { scope.launch { pager.more(apiClient, load) } }

    when {
        pager.isLoading && pager.items.isEmpty() ->
            Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) { CircularProgressIndicator(color = AnixLavender) }
        pager.items.isEmpty() -> Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Text(apiClient.lastError ?: emptyText, color = AnixTextSecondary, fontSize = 15.sp)
                TextButton(onClick = { scope.launch { pager.refresh(apiClient, load) } }) { Text("Обновить", color = AnixLavender) }
            }
        }
        else -> LazyColumn(
            state = listState,
            contentPadding = contentPadding,
            verticalArrangement = Arrangement.spacedBy(16.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            modifier = Modifier.fillMaxSize()
        ) {
            items(pager.items, key = { it.id }) { a ->
                ArticleCard(a, apiClient, onOpenArticle, onChannelClick, onProfileClick, onRequireAuth, showSubscribe)
            }
            if (pager.isLoadingMore) item { CircularProgressIndicator(color = AnixLavender, modifier = Modifier.padding(16.dp).size(28.dp)) }
        }
    }
}

@Composable
private fun ChannelsTab(
    apiClient: AnixartApiClient,
    isAuthorized: Boolean,
    onChannelClick: (ArticleChannel) -> Unit,
    onRequireAuth: () -> Unit
) {
    var sub by rememberInScreen("channels.sub") { mutableStateOf(0) }
    var query by rememberInScreen("channels.query") { mutableStateOf("") }
    val pager = rememberInScreen("channels.items", sub, query, isAuthorized) { Pager<ArticleChannel> { it.id } }
    val listState = rememberInScreen("channels.list", sub, query, isAuthorized) { LazyListState() }
    val scope = rememberCoroutineScope()

    suspend fun fetch(p: Int): List<ArticleChannel> = when {
        query.isNotBlank() -> apiClient.searchChannels(p, query.trim(), if (sub == 2) true else null)
        sub == 0 -> apiClient.getChannelRecommendations(p)
        sub == 1 -> apiClient.getChannels(p, isBlog = false)
        sub == 2 -> apiClient.getChannels(p, isBlog = true)
        else -> apiClient.getSubscriptions(p)
    }

    LaunchedInScreen("channels.load", sub, query, isAuthorized, api = apiClient) {
        if (query.isNotBlank()) delay(400)
        pager.refresh(apiClient, ::fetch)
    }
    LoadMoreEffect(listState, pager.items.size) { scope.launch { pager.more(apiClient, ::fetch) } }

    Column(Modifier.fillMaxSize()) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            ChipRow(listOf("Рекомендации", "Все каналы", "Блоги", "Подписки"), sub) {
                if (it == 3 && !isAuthorized) onRequireAuth() else sub = it
            }
            Spacer(Modifier.width(16.dp))
            OutlinedTextField(
                value = query,
                onValueChange = { query = it },
                singleLine = true,
                placeholder = { Text("Поиск каналов", color = AnixTextSecondary, fontSize = 13.sp) },
                leadingIcon = { Icon(Icons.Default.Search, null, tint = AnixTextSecondary) },
                colors = OutlinedTextFieldDefaults.colors(
                    focusedTextColor = Color.White, unfocusedTextColor = Color.White,
                    focusedBorderColor = AnixActiveIndicator, unfocusedBorderColor = AnixSurfaceElevated
                ),
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier.widthIn(max = 320.dp).weight(1f)
            )
        }
        Spacer(Modifier.height(12.dp))
        when {
            pager.isLoading && pager.items.isEmpty() -> Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) { CircularProgressIndicator(color = AnixLavender) }
            pager.items.isEmpty() -> Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                Text(
                    apiClient.lastError?.let { "Не удалось загрузить: $it" }
                        ?: if (sub == 3 && query.isBlank()) "Вы пока ни на что не подписаны" else "Ничего не найдено",
                    color = AnixTextSecondary, fontSize = 15.sp
                )
            }
            else -> LazyColumn(state = listState, verticalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxSize()) {
                items(pager.items, key = { it.id }) { c -> ChannelRow(c, apiClient, onChannelClick, onRequireAuth) }
                if (pager.isLoadingMore) item {
                    Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
                        CircularProgressIndicator(color = AnixLavender, modifier = Modifier.padding(16.dp).size(28.dp))
                    }
                }
            }
        }
    }
}
