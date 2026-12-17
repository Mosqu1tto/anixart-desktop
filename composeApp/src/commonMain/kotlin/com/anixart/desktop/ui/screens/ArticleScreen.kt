package com.anixart.desktop.ui.screens

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.BringIntoViewSpec
import androidx.compose.foundation.gestures.LocalBringIntoViewSpec
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.anixart.desktop.data.api.AnixartApiClient
import com.anixart.desktop.data.model.ArticleChannel
import com.anixart.desktop.data.model.ArticleItem
import com.anixart.desktop.data.model.ReleaseComment
import com.anixart.desktop.ui.LaunchedInScreen
import com.anixart.desktop.ui.components.*
import com.anixart.desktop.ui.rememberInScreen
import com.anixart.desktop.ui.theme.*
import kotlinx.coroutines.launch

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun ArticleScreen(
    preview: ArticleItem,
    apiClient: AnixartApiClient,
    onBack: () -> Unit,
    onOpenArticle: (ArticleItem) -> Unit,
    onChannelClick: (ArticleChannel) -> Unit,
    onProfileClick: (Long) -> Unit,
    onRequireAuth: () -> Unit,
    onTagClick: (String) -> Unit = {},
    focus: com.anixart.desktop.data.model.CommentFocus? = null
) {
    val scope = rememberCoroutineScope()
    var article by rememberInScreen("article") { mutableStateOf(preview) }
    LaunchedInScreen("load", preview.id, api = apiClient) {
        apiClient.getArticle(preview.id)?.let { article = it; ArticleStatsStore.publish(it) }
    }
    val backend = remember(preview.id) {
        val api = articleCommentBackend(apiClient, preview.id)
        object : CommentBackend by api {
            override suspend fun add(text: String, spoiler: Boolean, parent: ReleaseComment?) =
                api.add(text, spoiler, parent).also { if (it == 0) ArticleStatsStore.addComments(article, 1) }
            override suspend fun delete(commentId: Long) =
                api.delete(commentId).also { if (it) ArticleStatsStore.addComments(article, -1) }
        }
    }
    val listState = rememberInScreen("list") { LazyListState() }
    FocusedCommentThread(backend, preview.id, focus, onProfileClick, onRequireAuth)

    Column(Modifier.fillMaxSize().background(AnixDarkBackground)) {
        ScreenToolbar("Запись", onBack) { ArticleMenu(article, apiClient, onProfileClick) }
        CompositionLocalProvider(LocalBringIntoViewSpec provides NoAutoScroll) {
        LazyColumn(
            state = listState,
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(start = 32.dp, end = 32.dp, top = 8.dp, bottom = 24.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            item {
                Column(Modifier.widthIn(max = ArticleColumnWidth).fillMaxWidth()) {
                    ArticleHeader(article, apiClient, onChannelClick, onProfileClick, onRequireAuth, showSubscribe = true, showMenu = false)
                    ArticleContent(article, inCard = false, onOpenArticle, onChannelClick, onTagClick)
                    Spacer(Modifier.height(8.dp))
                    ArticleFooter(article, apiClient, onProfileClick, onRequireAuth) { scope.launch { listState.animateScrollToItem(1) } }
                    Spacer(Modifier.height(16.dp))
                }
            }
            item {
                Box(Modifier.widthIn(max = ArticleColumnWidth).fillMaxWidth()) {
                    if (article.channel?.isCommentingEnabled == false) {
                        Text("Комментарии отключены", color = AnixTextSecondary, fontSize = 14.sp, modifier = Modifier.padding(horizontal = 16.dp))
                    } else {
                        CommentsSection(backend, preview.id, onProfileClick, onRequireAuth)
                    }
                }
            }
        }
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
private val NoAutoScroll = object : BringIntoViewSpec {
    override fun calculateScrollDistance(offset: Float, size: Float, containerSize: Float) = 0f
}

@Composable
fun ScreenToolbar(title: String, onBack: () -> Unit, actions: @Composable RowScope.() -> Unit = {}) {
    Box(Modifier.fillMaxWidth().padding(horizontal = 32.dp), contentAlignment = Alignment.Center) {
        Row(Modifier.widthIn(max = ArticleColumnWidth).fillMaxWidth().height(56.dp), verticalAlignment = Alignment.CenterVertically) {
            IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Filled.ArrowBack, "Назад", tint = Color.White) }
            Spacer(Modifier.width(8.dp))
            Text(
                title, color = AnixArticleText, fontSize = 20.sp, fontWeight = FontWeight.Bold,
                maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f)
            )
            actions()
        }
    }
}
