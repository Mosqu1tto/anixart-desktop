package com.anixart.desktop.ui.screens

import com.anixart.desktop.ui.rememberInScreen
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.anixart.desktop.data.api.AnixartApiClient
import com.anixart.desktop.data.model.AnixRelease
import com.anixart.desktop.ui.components.AnimeCatalogGrid
import com.anixart.desktop.ui.theme.AnixActiveIndicator
import com.anixart.desktop.ui.theme.AnixLavender
import com.anixart.desktop.ui.theme.AnixSurfaceElevated
import com.anixart.desktop.ui.theme.AnixTextSecondary
import kotlinx.coroutines.launch

@Composable
fun SearchScreen(
    apiClient: AnixartApiClient,
    onBack: () -> Unit,
    onReleaseClick: (AnixRelease) -> Unit
) {
    val scope = rememberCoroutineScope()
    var query by rememberInScreen("query") { mutableStateOf("") }
    var results by rememberInScreen("results") { mutableStateOf<List<AnixRelease>>(emptyList()) }
    var isLoading by remember { mutableStateOf(false) }
    var hasSearched by rememberInScreen("hasSearched") { mutableStateOf(false) }
    var currentPage by rememberInScreen("currentPage") { mutableStateOf(0) }
    var isLoadingMore by remember { mutableStateOf(false) }
    var canLoadMore by rememberInScreen("canLoadMore") { mutableStateOf(true) }

    var searchId by rememberInScreen("searchId") { mutableStateOf(0) }

    fun performSearch(reset: Boolean = true) {
        val q = query.trim()
        if (q.isEmpty()) return
        scope.launch {
            if (reset) {
                isLoading = true
                currentPage = 0
                canLoadMore = true
                val items = apiClient.searchReleases(q, page = 0)
                searchId++
                results = items
                canLoadMore = items.size >= 15
                hasSearched = true
                isLoading = false
            } else {
                if (!canLoadMore || isLoadingMore) return@launch
                isLoadingMore = true
                val nextPage = currentPage + 1
                val more = apiClient.searchReleases(q, page = nextPage)
                if (more.isEmpty()) {
                    canLoadMore = false
                } else {
                    currentPage = nextPage
                    results = results + more
                }
                isLoadingMore = false
            }
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = 24.dp, vertical = 16.dp)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .height(52.dp)
                .clip(RoundedCornerShape(26.dp))
                .background(AnixSurfaceElevated)
                .padding(horizontal = 8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            IconButton(onClick = onBack) {
                Icon(
                    imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                    contentDescription = "Назад",
                    tint = Color.White
                )
            }

            TextField(
                value = query,
                onValueChange = { query = it },
                placeholder = {
                    Text(
                        "Поиск аниме по названию...",
                        color = AnixTextSecondary,
                        fontSize = 15.sp
                    )
                },
                singleLine = true,
                colors = TextFieldDefaults.colors(
                    focusedContainerColor = Color.Transparent,
                    unfocusedContainerColor = Color.Transparent,
                    focusedIndicatorColor = Color.Transparent,
                    unfocusedIndicatorColor = Color.Transparent,
                    focusedTextColor = Color.White,
                    unfocusedTextColor = Color.White,
                    cursorColor = AnixLavender
                ),
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                keyboardActions = KeyboardActions(onSearch = { performSearch(true) }),
                modifier = Modifier.weight(1f)
            )

            if (query.isNotEmpty()) {
                IconButton(onClick = {
                    query = ""
                    results = emptyList()
                    hasSearched = false
                }) {
                    Icon(
                        imageVector = Icons.Default.Close,
                        contentDescription = "Очистить",
                        tint = AnixTextSecondary
                    )
                }
            }

            Box(
                modifier = Modifier
                    .clip(RoundedCornerShape(20.dp))
                    .background(AnixActiveIndicator)
                    .clickable { performSearch(true) }
                    .padding(horizontal = 16.dp, vertical = 8.dp)
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(
                        imageVector = Icons.Default.Search,
                        contentDescription = "Найти",
                        tint = AnixLavender,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(
                        "Найти",
                        color = AnixLavender,
                        fontSize = 13.sp,
                        fontWeight = FontWeight.Medium
                    )
                }
            }
            Spacer(modifier = Modifier.width(4.dp))
        }

        Spacer(modifier = Modifier.height(20.dp))

        when {
            isLoading -> {
                Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    CircularProgressIndicator(color = AnixLavender)
                }
            }
            !hasSearched -> {
                Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Icon(
                            imageVector = Icons.Default.Search,
                            contentDescription = null,
                            tint = AnixTextSecondary.copy(alpha = 0.4f),
                            modifier = Modifier.size(64.dp)
                        )
                        Spacer(modifier = Modifier.height(12.dp))
                        Text(
                            "Введите название аниме и нажмите Enter",
                            color = AnixTextSecondary,
                            fontSize = 15.sp
                        )
                    }
                }
            }
            results.isEmpty() -> {
                Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    Text(
                        "По запросу «$query» ничего не найдено",
                        color = AnixTextSecondary,
                        fontSize = 15.sp
                    )
                }
            }
            else -> {
                AnimeCatalogGrid(
                    releases = results,
                    stateKey = "grid",
                    stateVersion = searchId,
                    onReleaseClick = onReleaseClick,
                    onLoadMore = { performSearch(false) },
                    isLoadingMore = isLoadingMore
                )
            }
        }
    }
}
