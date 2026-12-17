package com.anixart.desktop.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.ThumbDown
import androidx.compose.material.icons.filled.ThumbUp
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.anixart.desktop.data.model.Voter
import com.anixart.desktop.ui.theme.*

private val VOTE_SORTS = listOf(0 to "Все", 2 to "Плюсы", 1 to "Минусы")

@Composable
fun VotersDialog(
    title: String,
    withSort: Boolean,
    load: suspend (page: Int, sort: Int) -> List<Voter>,
    onProfileClick: (Long) -> Unit,
    onDismiss: () -> Unit
) {
    var sort by remember { mutableStateOf(0) }
    var voters by remember { mutableStateOf<List<Voter>>(emptyList()) }
    var page by remember { mutableStateOf(0) }
    var canLoadMore by remember { mutableStateOf(true) }
    var isLoading by remember { mutableStateOf(true) }
    val listState = rememberLazyListState()

    LaunchedEffect(sort) {
        isLoading = true
        voters = emptyList()
        page = 0
        val first = load(0, sort)
        voters = first
        canLoadMore = first.isNotEmpty()
        isLoading = false
        listState.scrollToItem(0)
    }

    val nearEnd by remember {
        derivedStateOf {
            val last = listState.layoutInfo.visibleItemsInfo.lastOrNull()?.index ?: 0
            last >= listState.layoutInfo.totalItemsCount - 3
        }
    }
    LaunchedEffect(nearEnd, isLoading, canLoadMore) {
        if (!nearEnd || isLoading || !canLoadMore || voters.isEmpty()) return@LaunchedEffect
        isLoading = true
        val next = load(page + 1, sort)
        val known = voters.map { it.id }.toHashSet()
        val fresh = next.filter { it.id !in known }
        if (fresh.isEmpty()) canLoadMore = false else { voters = voters + fresh; page += 1 }
        isLoading = false
    }

    androidx.compose.ui.window.Dialog(onDismissRequest = onDismiss) {
        Surface(color = AnixSurface, shape = RoundedCornerShape(22.dp), modifier = Modifier.width(460.dp).heightIn(max = 640.dp)) {
            Column(Modifier.padding(20.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(title, color = Color.White, fontSize = 18.sp, fontWeight = FontWeight.SemiBold, modifier = Modifier.weight(1f))
                    IconButton(onClick = onDismiss) { Icon(Icons.Default.Close, "Закрыть", tint = AnixTextSecondary) }
                }
                if (withSort) {
                    Spacer(Modifier.height(8.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        VOTE_SORTS.forEach { (value, label) ->
                            FilterChip(
                                selected = sort == value,
                                onClick = { sort = value },
                                label = { Text(label, fontSize = 13.sp) },
                                colors = FilterChipDefaults.filterChipColors(
                                    containerColor = AnixSurfaceElevated,
                                    labelColor = AnixTextSecondary,
                                    selectedContainerColor = AnixLavender.copy(alpha = 0.25f),
                                    selectedLabelColor = Color.White
                                ),
                                border = null
                            )
                        }
                    }
                }
                Spacer(Modifier.height(10.dp))
                Box(Modifier.fillMaxWidth().heightIn(min = 120.dp)) {
                    when {
                        voters.isEmpty() && isLoading ->
                            CircularProgressIndicator(color = AnixLavender, modifier = Modifier.align(Alignment.Center).size(28.dp))
                        voters.isEmpty() ->
                            Text("Оценок пока нет", color = AnixTextSecondary, fontSize = 14.sp, modifier = Modifier.align(Alignment.Center))
                        else -> LazyColumn(state = listState, modifier = Modifier.fillMaxWidth()) {
                            items(voters, key = { it.id }) { v -> VoterRow(v) { onProfileClick(v.id) } }
                            if (isLoading) item {
                                Box(Modifier.fillMaxWidth().padding(8.dp), contentAlignment = Alignment.Center) {
                                    CircularProgressIndicator(color = AnixLavender, modifier = Modifier.size(22.dp), strokeWidth = 2.dp)
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun VoterRow(voter: Voter, onClick: () -> Unit) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).clickable(onClick = onClick)
            .padding(horizontal = 8.dp, vertical = 6.dp)
    ) {
        Box {
            Avatar(voter.asProfile(), size = 40)
            if (voter.isOnline) {
                Box(
                    Modifier.size(11.dp).align(Alignment.BottomEnd).clip(CircleShape)
                        .background(AnixSurface).padding(2.dp).clip(CircleShape).background(Color(0xFF6BD27A))
                )
            }
        }
        Spacer(Modifier.width(12.dp))
        Text(voter.login, color = Color.White, fontSize = 14.sp, fontWeight = FontWeight.Medium, modifier = Modifier.weight(1f), maxLines = 1)
        when (voter.vote) {
            2 -> Icon(Icons.Filled.ThumbUp, "Плюс", tint = Color(0xFF8BD18F), modifier = Modifier.size(18.dp))
            1 -> Icon(Icons.Filled.ThumbDown, "Минус", tint = Color(0xFFF2A7A5), modifier = Modifier.size(18.dp))
        }
    }
}
