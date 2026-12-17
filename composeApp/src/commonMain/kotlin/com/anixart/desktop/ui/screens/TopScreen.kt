package com.anixart.desktop.ui.screens

import com.anixart.desktop.ui.rememberInScreen
import com.anixart.desktop.ui.LaunchedInScreen
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Star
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
import com.anixart.desktop.data.api.AnixartApiClient
import com.anixart.desktop.data.model.AnixRelease
import com.anixart.desktop.ui.theme.*
import kotlinx.coroutines.launch

@Composable
fun TopScreen(apiClient: AnixartApiClient, onReleaseClick: (AnixRelease) -> Unit) {
    var tab by rememberInScreen("topTab") { mutableStateOf(0) }
    val tabs = listOf("Онгоинги", "Завершённые", "Фильмы", "OVA")

    Column(Modifier.fillMaxSize()) {
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            tabs.forEachIndexed { i, t ->
                val active = i == tab
                Box(
                    Modifier.clip(RoundedCornerShape(12.dp))
                        .background(if (active) AnixLavender else AnixSurfaceElevated)
                        .clickable { tab = i }
                        .padding(horizontal = 16.dp, vertical = 6.dp)
                ) {
                    Text(t, color = if (active) Color(0xFF121212) else Color.White, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
                }
            }
        }
        Spacer(Modifier.height(14.dp))
        key(tab) { TopList(apiClient, tab, onReleaseClick) }
    }
}

@Composable
private fun TopList(apiClient: AnixartApiClient, tab: Int, onReleaseClick: (AnixRelease) -> Unit) {
    val scope = rememberCoroutineScope()
    var releases by rememberInScreen("top$tab.releases") { mutableStateOf<List<AnixRelease>>(emptyList()) }
    var page by rememberInScreen("top$tab.page") { mutableStateOf(0) }
    var isLoading by rememberInScreen("top$tab.isLoading") { mutableStateOf(true) }
    var isLoadingMore by remember { mutableStateOf(false) }
    var canLoadMore by rememberInScreen("top$tab.canLoadMore") { mutableStateOf(true) }
    val listState = rememberInScreen("top$tab.list") { androidx.compose.foundation.lazy.LazyListState() }

    LaunchedInScreen("topLoad$tab", api = apiClient) {
        releases = apiClient.getTop(tab, 0)
        canLoadMore = releases.isNotEmpty()
        isLoading = false
    }
    val nearEnd by remember { derivedStateOf { listState.layoutInfo.visibleItemsInfo.lastOrNull()?.index?.let { it >= listState.layoutInfo.totalItemsCount - 5 } ?: false } }
    LaunchedEffect(nearEnd) {
        if (nearEnd && !isLoading && !isLoadingMore && canLoadMore) {
            isLoadingMore = true
            scope.launch {
                val next = apiClient.getTop(tab, page + 1)
                page += 1
                canLoadMore = next.isNotEmpty()
                releases = releases + next.filter { n -> releases.none { it.id == n.id } }
                isLoadingMore = false
            }
        }
    }

    when {
        isLoading -> Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) { CircularProgressIndicator(color = AnixLavender) }
        releases.isEmpty() -> Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            Text(apiClient.lastError?.let { "Не удалось загрузить: $it" } ?: "Список пуст", color = AnixTextSecondary)
        }
        else -> LazyColumn(state = listState, verticalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxSize()) {
            itemsIndexed(releases, key = { _, r -> r.id }) { i, r -> TopRow(i + 1, r) { onReleaseClick(r) } }
            if (isLoadingMore) item {
                Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
                    CircularProgressIndicator(color = AnixLavender, modifier = Modifier.padding(16.dp).size(28.dp))
                }
            }
        }
    }
}

@Composable
private fun TopRow(rank: Int, r: AnixRelease, onClick: () -> Unit) {
    val rankColor = when (rank) {
        1 -> Color(0xFFF2C46D)
        2 -> Color(0xFFD0D0D8)
        3 -> Color(0xFFD99A6C)
        else -> AnixTextSecondary
    }
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp)).background(AnixSurface).clickable(onClick = onClick).padding(10.dp)
    ) {
        Text("$rank", color = rankColor, fontSize = if (rank <= 3) 26.sp else 20.sp, fontWeight = FontWeight.Bold, modifier = Modifier.width(56.dp).wrapContentWidth(Alignment.CenterHorizontally))
        AsyncImage(
            r.image ?: r.poster, null, contentScale = ContentScale.Crop,
            modifier = Modifier.width(62.dp).height(88.dp).clip(RoundedCornerShape(8.dp)).background(AnixSurfaceElevated)
        )
        Spacer(Modifier.width(14.dp))
        Column(Modifier.weight(1f)) {
            Text(r.displayTitle, color = Color.White, fontSize = 15.sp, fontWeight = FontWeight.SemiBold, maxLines = 2, overflow = TextOverflow.Ellipsis)
            r.titleOriginal?.takeIf { it.isNotBlank() && it != r.displayTitle }?.let {
                Text(it, color = AnixTextSecondary, fontSize = 12.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
            Spacer(Modifier.height(4.dp))
            Text(
                listOfNotNull(r.year, r.category?.name, (r.episodesReleased ?: r.episodesTotal)?.let { "${r.episodesReleased ?: "?"} из ${r.episodesTotal ?: "?"} эп" }, r.genres?.split(",")?.take(3)?.joinToString(", ")).joinToString(" • "),
                color = AnixTextSecondary, fontSize = 12.sp, maxLines = 1, overflow = TextOverflow.Ellipsis
            )
        }
        r.grade?.takeIf { it > 0 }?.let { g ->
            Column(horizontalAlignment = Alignment.End, modifier = Modifier.padding(horizontal = 10.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Default.Star, null, tint = Color(0xFFF2C46D), modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(4.dp))
                    Text(String.format("%.1f", g), color = Color.White, fontSize = 15.sp, fontWeight = FontWeight.SemiBold)
                }
                r.voteCount?.let { Text("$it голосов", color = AnixTextSecondary, fontSize = 11.sp) }
            }
        }
    }
}
