package com.anixart.desktop.ui.components

import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.runtime.*
import com.anixart.desktop.data.api.AnixartApiClient

class Pager<T>(private val id: (T) -> Long) {
    var items by mutableStateOf<List<T>>(emptyList())
        private set
    var isLoading by mutableStateOf(true)
        private set
    var isLoadingMore by mutableStateOf(false)
        private set
    private var canLoadMore = true
    private var page = 0

    suspend fun refresh(api: AnixartApiClient, load: suspend (Int) -> List<T>) {
        isLoading = true
        api.clearError()
        val first = load(0)
        page = 0
        items = first.distinctBy(id)
        canLoadMore = first.isNotEmpty()
        isLoading = false
    }

    suspend fun more(api: AnixartApiClient, load: suspend (Int) -> List<T>) {
        if (isLoading || isLoadingMore || !canLoadMore) return
        isLoadingMore = true
        try {
            api.clearError()
            val next = load(page + 1)
            if (next.isEmpty()) {
                if (api.lastError == null) canLoadMore = false
                return
            }
            page += 1
            items = (items + next).distinctBy(id)
        } finally {
            isLoadingMore = false
        }
    }
}

@Composable
fun LoadMoreEffect(listState: LazyListState, count: Int, threshold: Int = 4, loadMore: () -> Unit) {
    val nearEnd by remember(listState) {
        derivedStateOf {
            val info = listState.layoutInfo
            val last = info.visibleItemsInfo.lastOrNull()?.index ?: return@derivedStateOf false
            last >= info.totalItemsCount - threshold
        }
    }
    val load by rememberUpdatedState(loadMore)
    LaunchedEffect(listState, nearEnd, count) { if (nearEnd && count > 0) load() }
}
