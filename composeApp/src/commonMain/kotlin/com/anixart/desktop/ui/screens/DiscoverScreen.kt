package com.anixart.desktop.ui.screens

import com.anixart.desktop.ui.rememberInScreen
import com.anixart.desktop.ui.LaunchedInScreen
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.anixart.desktop.data.api.AnixartApiClient
import com.anixart.desktop.data.model.AnixRelease
import com.anixart.desktop.data.model.CollectionItem
import com.anixart.desktop.data.model.FilterRequestBody
import com.anixart.desktop.data.model.ScheduleResponse
import com.anixart.desktop.ui.components.AnimeCatalogGrid
import com.anixart.desktop.ui.theme.*
import kotlinx.coroutines.launch

@Composable
fun DiscoverScreen(
    apiClient: AnixartApiClient,
    onReleaseClick: (AnixRelease) -> Unit,
    onCollectionClick: (CollectionItem) -> Unit = {}
) {
    var selectedSubTab by rememberInScreen("selectedSubTab") { mutableStateOf(0) }
    val subTabs = listOf(
        "Расписание" to Icons.Outlined.CalendarToday,
        "Рекомендации" to Icons.Outlined.AutoAwesome,
        "Топ" to Icons.Outlined.EmojiEvents,
        "Смотрят сейчас" to Icons.Outlined.Visibility,
        "Коллекции" to Icons.Outlined.CollectionsBookmark
    )

    var schedule by rememberInScreen("schedule") { mutableStateOf<ScheduleResponse?>(null) }
    var selectedDayIndex by rememberInScreen("selectedDayIndex") { mutableStateOf(0) }
    val days = listOf("Пн", "Вт", "Ср", "Чт", "Пт", "Сб", "Вс")

    var releases by rememberInScreen("releases") { mutableStateOf<List<AnixRelease>>(emptyList()) }
    var collections by rememberInScreen("collections") { mutableStateOf<List<CollectionItem>>(emptyList()) }
    var isLoading by rememberInScreen("isLoading") { mutableStateOf(true) }

    LaunchedInScreen("load", selectedSubTab, api = apiClient) {
        isLoading = true
        when (selectedSubTab) {
            0 -> {
                if (schedule == null) {
                    schedule = apiClient.getSchedule()
                }
            }
            1 -> releases = apiClient.getRecommendations(0)
            2 -> Unit
            3 -> releases = apiClient.getWatchingNow(0)
            4 -> collections = apiClient.getCollections(0)
        }
        isLoading = false
    }

    Column(modifier = Modifier.fillMaxSize()) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberInScreen("tabsScroll") { androidx.compose.foundation.ScrollState(0) }),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            subTabs.forEachIndexed { index, (title, icon) ->
                val isSelected = index == selectedSubTab
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier
                        .clip(RoundedCornerShape(18.dp))
                        .background(if (isSelected) AnixActiveIndicator else AnixSurfaceElevated)
                        .clickable { selectedSubTab = index }
                        .padding(horizontal = 14.dp, vertical = 8.dp)
                ) {
                    Icon(
                        imageVector = icon,
                        contentDescription = null,
                        tint = if (isSelected) AnixLavender else AnixTextSecondary,
                        modifier = Modifier.size(16.dp)
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(
                        text = title,
                        color = if (isSelected) AnixLavender else AnixTextSecondary,
                        fontSize = 13.sp,
                        fontWeight = if (isSelected) FontWeight.SemiBold else FontWeight.Normal
                    )
                }
            }
        }

        Spacer(modifier = Modifier.height(16.dp))

        if (isLoading) {
            Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                CircularProgressIndicator(color = AnixLavender)
            }
        } else {
            when (selectedSubTab) {
                0 -> {
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        modifier = Modifier.padding(bottom = 16.dp)
                    ) {
                        days.forEachIndexed { idx, day ->
                            val active = idx == selectedDayIndex
                            Box(
                                modifier = Modifier
                                    .clip(RoundedCornerShape(12.dp))
                                    .background(if (active) AnixLavender else AnixSurfaceElevated)
                                    .clickable { selectedDayIndex = idx }
                                    .padding(horizontal = 16.dp, vertical = 6.dp)
                            ) {
                                Text(
                                    text = day,
                                    color = if (active) Color(0xFF121212) else Color.White,
                                    fontSize = 13.sp,
                                    fontWeight = FontWeight.SemiBold
                                )
                            }
                        }
                    }

                    val dayReleases = when (selectedDayIndex) {
                        0 -> schedule?.monday
                        1 -> schedule?.tuesday
                        2 -> schedule?.wednesday
                        3 -> schedule?.thursday
                        4 -> schedule?.friday
                        5 -> schedule?.saturday
                        6 -> schedule?.sunday
                        else -> emptyList()
                    } ?: emptyList()

                    if (dayReleases.isEmpty()) {
                        Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                            Text("На этот день релизов нет", color = AnixTextSecondary)
                        }
                    } else {
                        AnimeCatalogGrid(
                            releases = dayReleases,
                            stateKey = "schedule$selectedDayIndex",
                            onReleaseClick = onReleaseClick
                        )
                    }
                }
                2 -> TopScreen(apiClient, onReleaseClick)
                4 -> {
                    if (collections.isEmpty()) {
                        Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                            Text("Коллекции не найдены", color = AnixTextSecondary)
                        }
                    } else {
                        LazyColumn(
                            state = rememberInScreen("collectionsList") { androidx.compose.foundation.lazy.LazyListState() },
                            verticalArrangement = Arrangement.spacedBy(12.dp),
                            modifier = Modifier.fillMaxSize()
                        ) {
                            items(collections) { col ->
                                Surface(
                                    color = AnixSurfaceElevated,
                                    shape = RoundedCornerShape(14.dp),
                                    modifier = Modifier.fillMaxWidth().clickable { onCollectionClick(col) }
                                ) {
                                    Row(
                                        modifier = Modifier.padding(16.dp),
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Column(modifier = Modifier.weight(1f)) {
                                            Text(
                                                text = col.title,
                                                color = Color.White,
                                                fontSize = 16.sp,
                                                fontWeight = FontWeight.SemiBold
                                            )
                                            if (!col.description.isNullOrBlank()) {
                                                Spacer(modifier = Modifier.height(4.dp))
                                                Text(
                                                    text = col.description,
                                                    color = AnixTextSecondary,
                                                    fontSize = 13.sp,
                                                    maxLines = 2,
                                                    overflow = TextOverflow.Ellipsis
                                                )
                                            }
                                            Spacer(modifier = Modifier.height(6.dp))
                                            Text(
                                                text = "Тайтлов: ${col.releasesCount} • В избранном: ${col.favoritesCount}",
                                                color = AnixLavender,
                                                fontSize = 12.sp
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
                else -> {
                    if (releases.isEmpty()) {
                        Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                            if (selectedSubTab == 1) NoRecommendationsHint()
                            else Text("Список пуст", color = AnixTextSecondary)
                        }
                    } else {
                        AnimeCatalogGrid(
                            releases = releases,
                            stateKey = "grid$selectedSubTab",
                            onReleaseClick = onReleaseClick
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun NoRecommendationsHint() {
    var showInfo by remember { mutableStateOf(false) }
    Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.widthIn(max = 480.dp)) {
        Text(
            "Продолжайте смотреть и оценивать аниме. Чем честнее выставлены оценки, тем точнее будут подобраны рекомендации.",
            color = AnixTextSecondary, fontSize = 14.sp, lineHeight = 20.sp,
            textAlign = androidx.compose.ui.text.style.TextAlign.Center
        )
        Spacer(modifier = Modifier.height(8.dp))
        TextButton(onClick = { showInfo = true }) { Text("Подробнее", color = AnixLavender) }
    }
    if (showInfo) {
        AlertDialog(
            onDismissRequest = { showInfo = false },
            containerColor = AnixSurface,
            title = { Text("Рекомендации", color = Color.White) },
            text = {
                Text(
                    "Рекомендации подбираются автоматически на основе выставленных вами оценок.\n\n" +
                        "Для подбора вы должны положительно оценить не менее 20 релизов, однако помните: чем честнее выставлены оценки, тем точнее будут подобраны рекомендации.\n\n" +
                        "Обновление происходит раз в сутки.",
                    color = AnixTextSecondary
                )
            },
            confirmButton = { TextButton(onClick = { showInfo = false }) { Text("Понятно", color = AnixLavender) } }
        )
    }
}
