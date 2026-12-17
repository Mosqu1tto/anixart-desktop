package com.anixart.desktop.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.anixart.desktop.data.api.AnixartApiClient
import com.anixart.desktop.data.model.ArticleChannel
import com.anixart.desktop.data.model.ArticleItem
import com.anixart.desktop.ui.components.ArticleColumnWidth
import com.anixart.desktop.ui.rememberInScreen
import com.anixart.desktop.ui.theme.AnixDarkBackground

@Composable
fun TagScreen(
    tag: String,
    channel: ArticleChannel?,
    apiClient: AnixartApiClient,
    onBack: () -> Unit,
    onOpenArticle: (ArticleItem) -> Unit,
    onChannelClick: (ArticleChannel) -> Unit,
    onProfileClick: (Long) -> Unit,
    onRequireAuth: () -> Unit
) {
    var tab by rememberInScreen("tab") { mutableStateOf(0) }
    Column(Modifier.fillMaxSize().background(AnixDarkBackground)) {
        ScreenToolbar("#$tag", onBack)
        if (channel != null) {
            Box(Modifier.fillMaxWidth().padding(horizontal = 32.dp), contentAlignment = Alignment.Center) {
                Box(Modifier.widthIn(max = ArticleColumnWidth).fillMaxWidth()) {
                    ChipRow(listOf("Везде", "В канале «${channel.title}»"), tab) { tab = it }
                }
            }
            Spacer(Modifier.height(12.dp))
        }
        key(tab) {
            ArticleFeed(
                name = "tag$tab",
                load = { p ->
                    if (tab == 1 && channel != null) apiClient.searchChannelArticles(p, channel.id, tag)
                    else apiClient.searchFeedArticles(p, tag)
                },
                emptyText = "По этому хештегу ничего не найдено",
                apiClient = apiClient, onOpenArticle = onOpenArticle, onChannelClick = onChannelClick,
                onProfileClick = onProfileClick, onRequireAuth = onRequireAuth, showSubscribe = tab == 0,
                contentPadding = PaddingValues(start = 32.dp, end = 32.dp, bottom = 24.dp)
            )
        }
    }
}
