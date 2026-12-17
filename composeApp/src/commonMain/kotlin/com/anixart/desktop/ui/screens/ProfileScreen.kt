package com.anixart.desktop.ui.screens

import com.anixart.desktop.ui.rememberInScreen
import com.anixart.desktop.ui.LaunchedInScreen
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ExitToApp
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.PersonAdd
import androidx.compose.material.icons.filled.PersonRemove
import androidx.compose.material.icons.filled.Verified
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.automirrored.filled.Article
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.anixart.desktop.data.api.AnixartApiClient
import com.anixart.desktop.data.model.*
import com.anixart.desktop.data.session.AppSettings
import com.anixart.desktop.data.session.SessionManager
import com.anixart.desktop.ui.components.*
import com.anixart.desktop.ui.theme.*
import kotlinx.coroutines.launch
import java.text.SimpleDateFormat
import java.util.Date

private enum class ProfileTab(val label: String) {
    OVERVIEW("Обзор"), LISTS("Списки"), COLLECTIONS("Коллекции"), COMMENTS("Комментарии"), FRIENDS("Друзья")
}

@Composable
fun ProfileScreen(
    profileId: Long,
    apiClient: AnixartApiClient,
    onBack: () -> Unit,
    onReleaseClick: (AnixRelease) -> Unit,
    onCollectionClick: (CollectionItem) -> Unit,
    onProfileClick: (Long) -> Unit,
    onRequireAuth: () -> Unit,
    onEditProfile: () -> Unit = {},
    onLogout: (() -> Unit)? = null,
    onChannelClick: (com.anixart.desktop.data.model.ArticleChannel) -> Unit = {},
    onCommentClick: (ProfileComment) -> Unit = {}
) {
    val scope = rememberCoroutineScope()
    var creatingCollection by remember { mutableStateOf(false) }
    var confirmLogout by remember { mutableStateOf(false) }
    if (confirmLogout && onLogout != null) {
        AlertDialog(
            onDismissRequest = { confirmLogout = false },
            containerColor = AnixSurface,
            title = { Text("Выйти из аккаунта?", color = Color.White) },
            confirmButton = { TextButton(onClick = { confirmLogout = false; onLogout() }) { Text("Выйти", color = Color(0xFFF2A7A5)) } },
            dismissButton = { TextButton(onClick = { confirmLogout = false }) { Text("Отмена", color = AnixLavender) } }
        )
    }
    var details by rememberInScreen("details", profileId) { mutableStateOf<ProfileDetails?>(null) }
    var isLoading by rememberInScreen("isLoading", profileId) { mutableStateOf(true) }
    var tab by rememberInScreen("tab", profileId) { mutableStateOf(ProfileTab.OVERVIEW) }
    var listStatus by rememberInScreen("listStatus", profileId) { mutableStateOf(1) }
    val isMe = SessionManager.currentSession?.profileId == profileId
    var blog by rememberInScreen("blog", profileId) { mutableStateOf<com.anixart.desktop.data.model.ArticleChannel?>(null) }
    LaunchedInScreen("blog", profileId) { blog = apiClient.getBlog(profileId) }

    var releases by rememberInScreen("releases", profileId) { mutableStateOf<List<AnixRelease>>(emptyList()) }
    var collections by rememberInScreen("collections", profileId) { mutableStateOf<List<CollectionItem>>(emptyList()) }
    var commentKind by rememberInScreen("commentKind", profileId) { mutableStateOf<CommentKind?>(null) }
    var commentSort by rememberInScreen("commentSort", profileId) { mutableStateOf(1) }
    val commentFeed = rememberInScreen("commentFeed", profileId, commentKind, commentSort) {
        ProfileCommentFeed(apiClient, profileId, commentKind, commentSort) to Pager(ProfileComment::uid)
    }
    val (commentSource, commentPager) = commentFeed
    val comments = commentPager.items.filterNot { it in DeletedComments }
    var friends by rememberInScreen("friends", profileId) { mutableStateOf<List<CommentProfile>>(emptyList()) }
    var page by rememberInScreen("page", profileId) { mutableStateOf(0) }
    var canLoadMore by rememberInScreen("canLoadMore", profileId) { mutableStateOf(false) }
    var tabLoading by remember(profileId) { mutableStateOf(false) }

    LaunchedInScreen("details", profileId, api = apiClient) {
        details = apiClient.getProfileDetails(profileId)
        details?.profile?.let { p ->
            SessionManager.currentSession?.profileId?.takeIf { it != profileId }
                ?.let { FriendStates[profileId] = FriendState.of(it, profileId, p.friendStatus) }
        }
        isLoading = false
    }

    val friendHub = rememberInScreen("friendHub", profileId) { FriendHub(apiClient) }
    val friendSearch = rememberInScreen("friendSearch", profileId, isMe) { FriendSearch(apiClient, profileId, everyone = isMe) }
    var friendError by remember(profileId) { mutableStateOf<String?>(null) }
    var removing by remember { mutableStateOf<CommentProfile?>(null) }
    LaunchedInScreen("friendHub", profileId, isMe, api = apiClient) { if (isMe) friendHub.load() }
    LaunchedEffect(friendSearch, friendSearch.query) { kotlinx.coroutines.delay(400); friendSearch.search() }
    LaunchedEffect(tab) { friendError = null }
    fun doToggleFriend(u: CommentProfile) { friendError = null; scope.launch { friendError = FriendStates.toggle(apiClient, u) } }
    fun toggleFriend(u: CommentProfile) { if (FriendStates[u.id] == FriendState.FRIENDS) removing = u else doToggleFriend(u) }
    removing?.let { u -> RemoveFriendDialog(u.login, onDismiss = { removing = null }) { doToggleFriend(u) } }

    var countedWatch by rememberInScreen("countedWatch", profileId) { mutableStateOf<Pair<Int, Long>?>(null) }
    val needWatchCount = isMe && details?.profile?.let { it.watchedEpisodeCount == 0 && it.watchedTime == 0L } == true
    LaunchedInScreen("countedWatch", profileId, needWatchCount) {
        if (needWatchCount) countedWatch = apiClient.countWatched()
    }

    suspend fun loadTab(p: Int) {
        when (tab) {
            ProfileTab.LISTS -> apiClient.getProfileListOf(profileId, listStatus, p).let { releases = if (p == 0) it else releases + it; canLoadMore = it.isNotEmpty() }
            ProfileTab.COLLECTIONS -> apiClient.getProfileCollections(profileId, p).let { collections = if (p == 0) it else collections + it; canLoadMore = it.isNotEmpty() }
            ProfileTab.FRIENDS -> apiClient.getFriends(profileId, p).let { 
                friends = if (p == 0) it else (friends + it).distinctBy { f -> f.id }; canLoadMore = it.isNotEmpty()
                if (isMe) it.forEach { f -> FriendStates[f.id] = FriendState.FRIENDS }
            }
            ProfileTab.COMMENTS, ProfileTab.OVERVIEW -> canLoadMore = false
        }
    }

    LaunchedInScreen("tabData", profileId, tab, listStatus, api = apiClient) {
        page = 0
        tabLoading = true
        loadTab(0)
        tabLoading = false
    }

    LaunchedInScreen("comments", tab == ProfileTab.COMMENTS, commentFeed, api = apiClient) {
        if (tab == ProfileTab.COMMENTS && commentPager.items.isEmpty()) commentPager.refresh(apiClient) { commentSource.next() }
    }

    fun loadMore() {
        if (tabLoading || !canLoadMore) return
        tabLoading = true
        scope.launch {
            loadTab(page + 1)
            page += 1
            tabLoading = false
        }
    }

    LazyVerticalGrid(
        state = rememberInScreen("grid", profileId) { androidx.compose.foundation.lazy.grid.LazyGridState() },
        columns = GridCells.Adaptive(minSize = 155.dp),
        horizontalArrangement = Arrangement.spacedBy(14.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp),
        contentPadding = PaddingValues(horizontal = 32.dp, vertical = 20.dp),
        modifier = Modifier.fillMaxSize().background(AnixDarkBackground)
    ) {
        item(span = { GridItemSpan(maxLineSpan) }) {
            Row { IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Filled.ArrowBack, "Назад", tint = Color.White) } }
        }
        val d = details
        if (isLoading || d == null) {
            item(span = { GridItemSpan(maxLineSpan) }) {
                Box(Modifier.fillMaxWidth().padding(60.dp), contentAlignment = Alignment.Center) {
                    if (isLoading) CircularProgressIndicator(color = AnixLavender)
                    else Text(apiClient.lastError ?: "Профиль не найден", color = AnixTextSecondary)
                }
            }
            return@LazyVerticalGrid
        }
        val p = d.profile

        item(span = { GridItemSpan(maxLineSpan) }) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box {
                    Avatar(CommentProfile(p.id, p.login, p.avatar), size = 96)
                    if (p.isOnline) {
                        Box(
                            Modifier.align(Alignment.BottomEnd).padding(4.dp).size(16.dp).clip(CircleShape)
                                .background(AnixDarkBackground).padding(3.dp).clip(CircleShape).background(Color(0xFF4CAF50))
                        )
                    }
                }
                Spacer(Modifier.width(20.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(p.login, color = Color.White, fontSize = 26.sp, fontWeight = FontWeight.Bold)
                        if (p.isVerified) {
                            Spacer(Modifier.width(6.dp))
                            Icon(Icons.Default.Verified, "Подтверждён", tint = AnixLavender, modifier = Modifier.size(20.dp))
                        }
                        if (p.isSponsor) {
                            Spacer(Modifier.width(8.dp))
                            Box(Modifier.clip(RoundedCornerShape(6.dp)).background(AnixPrimary.copy(alpha = 0.25f)).padding(horizontal = 6.dp, vertical = 2.dp)) {
                                Text("Спонсор", color = AnixPrimary, fontSize = 11.sp)
                            }
                        }
                    }
                    if (!p.status.isNullOrBlank()) Text(p.status, color = Color(0xFFD8D8E2), fontSize = 14.sp)
                    Text(
                        listOfNotNull(
                            if (p.isOnline) "В сети" else p.lastActivityTime.takeIf { it > 0 }?.let { "Был(а) ${formatRelativeTime(it)}" },
                            p.registerDate.takeIf { it > 0 }?.let { "На сайте с ${SimpleDateFormat("dd.MM.yyyy").format(Date(it * 1000))}" },
                            if (p.isBanned) "Заблокирован" else null
                        ).joinToString(" • "),
                        color = AnixTextSecondary, fontSize = 12.sp
                    )
                    if (!isMe && FriendStates[profileId] == FriendState.INCOMING) {
                        Text("Отправил(а) Вам заявку в друзья", color = AnixLavender, fontSize = 13.sp, modifier = Modifier.padding(top = 4.dp))
                    }
                    if (!isMe) friendError?.let { Text(it, color = Color(0xFFF2A7A5), fontSize = 13.sp, modifier = Modifier.padding(top = 4.dp)) }
                    val uri = LocalUriHandler.current
                    if (p.socialLinks.isNotEmpty()) {
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.padding(top = 6.dp)) {
                            p.socialLinks.forEach { (name, link) ->
                                Box(
                                    Modifier.clip(RoundedCornerShape(8.dp)).background(AnixSurfaceElevated)
                                        .clickable { if (com.anixart.desktop.ui.SafeLinks.isSafe(link)) runCatching { uri.openUri(link) } }
                                        .padding(horizontal = 10.dp, vertical = 4.dp)
                                ) { Text(name, color = AnixLavender, fontSize = 12.sp) }
                            }
                        }
                    }
                }
                blog?.let { b ->
                    Button(
                        onClick = { onChannelClick(b) },
                        colors = ButtonDefaults.buttonColors(containerColor = AnixSurfaceElevated),
                        shape = RoundedCornerShape(12.dp)
                    ) {
                        Icon(Icons.AutoMirrored.Filled.Article, null, tint = AnixLavender)
                        Spacer(Modifier.width(8.dp))
                        Text("Блог", color = AnixLavender)
                    }
                    Spacer(Modifier.width(8.dp))
                }
                if (isMe) {
                    Button(
                        onClick = onEditProfile,
                        colors = ButtonDefaults.buttonColors(containerColor = AnixSurfaceElevated),
                        shape = RoundedCornerShape(12.dp)
                    ) {
                        Icon(Icons.Default.Edit, null, tint = AnixLavender)
                        Spacer(Modifier.width(8.dp))
                        Text("Редактировать профиль", color = AnixLavender)
                    }
                    if (onLogout != null) {
                        Spacer(Modifier.width(8.dp))
                        Button(
                            onClick = { confirmLogout = true },
                            colors = ButtonDefaults.buttonColors(containerColor = AnixSurfaceElevated),
                            shape = RoundedCornerShape(12.dp)
                        ) {
                            Icon(androidx.compose.material.icons.Icons.AutoMirrored.Filled.ExitToApp, null, tint = Color(0xFFF2A7A5))
                            Spacer(Modifier.width(8.dp))
                            Text("Выйти", color = Color(0xFFF2A7A5))
                        }
                    }
                }
                if (!isMe) {
                    val fs = FriendStates[profileId] ?: FriendState.NONE
                    val blocked = if (fs == FriendState.NONE) p.friendBlockReason else null
                    Button(
                        onClick = {
                            when {
                                SessionManager.currentSession == null -> onRequireAuth()
                                blocked != null -> friendError = blocked
                                else -> toggleFriend(CommentProfile(p.id, p.login, p.avatar, isOnline = p.isOnline, friendCount = p.friendCount))
                            }
                        },
                        enabled = !FriendStates.isBusy(profileId),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = if (fs == FriendState.INCOMING) AnixActiveIndicator else AnixSurfaceElevated,
                            disabledContainerColor = AnixSurfaceElevated
                        ),
                        shape = RoundedCornerShape(12.dp)
                    ) {
                        val (icon, label) = when (fs) {
                            FriendState.OUTGOING -> Icons.Default.PersonRemove to "Отменить заявку"
                            FriendState.FRIENDS -> Icons.Default.PersonRemove to "Удалить из друзей"
                            FriendState.INCOMING -> Icons.Default.PersonAdd to "Принять заявку"
                            FriendState.NONE -> Icons.Default.PersonAdd to "Добавить в друзья"
                        }
                        val tint = if (blocked != null) AnixTextSecondary else AnixLavender
                        Icon(icon, null, tint = tint)
                        Spacer(Modifier.width(8.dp))
                        Text(label, color = tint)
                    }
                }
            }
        }

        if (!p.isCountsHidden || isMe) {
            item(span = { GridItemSpan(maxLineSpan) }) {
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.fillMaxWidth()) {
                    StatTile("Смотрю", p.watchingCount, AnixStatusWatchingBg, AnixStatusWatchingIcon, Modifier.weight(1f)) { tab = ProfileTab.LISTS; listStatus = 1 }
                    StatTile("В планах", p.planCount, AnixStatusPlanBg, AnixStatusPlanIcon, Modifier.weight(1f)) { tab = ProfileTab.LISTS; listStatus = 2 }
                    StatTile("Просмотрено", p.completedCount, AnixStatusCompletedBg, AnixStatusCompletedIcon, Modifier.weight(1f)) { tab = ProfileTab.LISTS; listStatus = 3 }
                    StatTile("Отложено", p.holdOnCount, AnixStatusHoldOnBg, AnixStatusHoldOnIcon, Modifier.weight(1f)) { tab = ProfileTab.LISTS; listStatus = 4 }
                    StatTile("Брошено", p.droppedCount, AnixStatusDroppedBg, AnixStatusDroppedIcon, Modifier.weight(1f)) { tab = ProfileTab.LISTS; listStatus = 5 }
                }
            }
        }
        if (!p.isStatsHidden || isMe) {
            item(span = { GridItemSpan(maxLineSpan) }) {
                val episodes = if (needWatchCount) countedWatch?.first ?: 0 else p.watchedEpisodeCount
                val minutes = if (needWatchCount) countedWatch?.second ?: 0 else p.watchedTime
                Text(
                    listOfNotNull(
                        if (episodes > 0) "$episodes ${pluralRu(episodes, "серия просмотрена", "серии просмотрено", "серий просмотрено")}" else null,
                        if (minutes > 0) "~ " + watchedTimeText(minutes, AppSettings.data.watchedTimeFormat == 0) else null,
                        "${p.favoriteCount} в избранном",
                        "${p.commentCount} комментариев",
                        "рейтинг ${p.ratingScore}"
                    ).joinToString(" • "),
                    color = AnixTextSecondary, fontSize = 13.sp
                )
            }
        }

        item(span = { GridItemSpan(maxLineSpan) }) {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                val requestCount = if (isMe) friendHub.incoming.count else 0
                ProfileTab.entries.forEach { t ->
                    val active = tab == t
                    Box(
                        Modifier.clip(RoundedCornerShape(12.dp)).background(if (active) AnixActiveChip else AnixSurfaceElevated)
                            .clickable { tab = t }.padding(horizontal = 14.dp, vertical = 8.dp)
                    ) { Text(if (t == ProfileTab.FRIENDS && requestCount > 0) "${t.label} • $requestCount" else t.label, color = if (active) AnixLavender else Color.White, fontSize = 13.sp) }
                }
            }
        }

        val shownFriends = if (!isMe) friends else
            (FriendStates.touchedWith(FriendState.FRIENDS) + friends).distinctBy { it.id }.filter { (FriendStates[it.id] ?: FriendState.FRIENDS) == FriendState.FRIENDS }
        when (tab) {
            ProfileTab.OVERVIEW -> {
                if (d.watchDynamics.isNotEmpty()) {
                    item(span = { GridItemSpan(maxLineSpan) }) { WatchDynamicsChart(d.watchDynamics) }
                }
                if (d.history.isNotEmpty()) {
                    item(span = { GridItemSpan(maxLineSpan) }) { SectionTitle("Недавно просмотренное") }
                    item(span = { GridItemSpan(maxLineSpan) }) {
                        LazyRow(horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                            items(d.history.size) { i ->
                                Box(Modifier.width(140.dp)) { AnimeCard(d.history[i]) { onReleaseClick(d.history[i]) } }
                            }
                        }
                    }
                }
                if (d.friends.isNotEmpty()) {
                    item(span = { GridItemSpan(maxLineSpan) }) { SectionTitle("Друзья • ${p.friendCount}") }
                    item(span = { GridItemSpan(maxLineSpan) }) {
                        LazyRow(horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                            items(d.friends.size) { i -> FriendChip(d.friends[i]) { onProfileClick(d.friends[i].id) } }
                        }
                    }
                }
                if (d.collections.isNotEmpty()) {
                    item(span = { GridItemSpan(maxLineSpan) }) { SectionTitle("Коллекции • ${p.collectionCount}") }
                    item(span = { GridItemSpan(maxLineSpan) }) {
                        LazyRow(horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                            items(d.collections.size) { i ->
                                CollectionCard(d.collections[i], { onCollectionClick(d.collections[i]) }, Modifier.width(280.dp))
                            }
                        }
                    }
                }
                if (d.comments.isNotEmpty()) {
                    item(span = { GridItemSpan(maxLineSpan) }) { SectionTitle("Последние комментарии") }
                    item(span = { GridItemSpan(maxLineSpan) }) {
                        CommentKindChips(null, allLabel = "Все комментарии", highlight = false) { commentKind = it; tab = ProfileTab.COMMENTS }
                    }
                    val recent = d.comments.filterNot { it in DeletedComments }.sortedByDescending { it.comment.timestamp }
                    items(recent.size, span = { GridItemSpan(maxLineSpan) }) { i ->
                        ProfileCommentCard(recent[i], { onCommentClick(recent[i]) }, onProfileClick)
                    }
                }
            }
            ProfileTab.LISTS -> {
                item(span = { GridItemSpan(maxLineSpan) }) {
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        listOf(1 to "Смотрю", 2 to "В планах", 3 to "Просмотрено", 4 to "Отложено", 5 to "Брошено").forEach { (s, l) ->
                            FilterChip(selected = listStatus == s, onClick = { listStatus = s }, label = { Text(l) },
                                colors = FilterChipDefaults.filterChipColors(selectedContainerColor = AnixActiveIndicator, selectedLabelColor = AnixLavender, labelColor = Color.White))
                        }
                    }
                }
                itemsIndexed(releases, key = { i, r -> "l${r.id}_$i" }) { i, r ->
                    if (i >= releases.size - 6) LaunchedEffect(releases.size) { loadMore() }
                    AnimeCard(r) { onReleaseClick(r) }
                }
            }
            ProfileTab.COLLECTIONS -> {
                if (isMe) item(span = { GridItemSpan(maxLineSpan) }) {
                    Row {
                        Button(
                            onClick = { creatingCollection = true },
                            colors = ButtonDefaults.buttonColors(containerColor = AnixActiveIndicator),
                            shape = RoundedCornerShape(12.dp)
                        ) {
                            Icon(Icons.Default.Add, null, tint = AnixLavender)
                            Spacer(Modifier.width(8.dp))
                            Text("Создать коллекцию", color = AnixLavender)
                        }
                    }
                }
                itemsIndexed(collections, span = { _, _ -> GridItemSpan(2.coerceAtMost(maxLineSpan)) }) { i, c ->
                if (i >= collections.size - 4) LaunchedEffect(collections.size) { loadMore() }
                CollectionCard(c, { onCollectionClick(c) })
            }
            }
            ProfileTab.COMMENTS -> {
                item(span = { GridItemSpan(maxLineSpan) }) {
                    CommentKindChips(commentKind, allLabel = "Все") { commentKind = it }
                }
                item(span = { GridItemSpan(maxLineSpan) }) {
                    Box { Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.widthIn(max = ArticleColumnWidth).fillMaxWidth()) {
                        Text(if (commentPager.isLoading) "" else "Всего: ${commentSource.total}", color = AnixTextSecondary, fontSize = 13.sp, modifier = Modifier.weight(1f))
                        listOf(1 to "Сначала новые", 2 to "Сначала старые", 3 to "Сначала популярные").forEach { (s, label) ->
                            Text(
                                label, color = if (commentSort == s) AnixLavender else AnixTextSecondary, fontSize = 13.sp,
                                modifier = Modifier.clip(RoundedCornerShape(8.dp)).clickable { commentSort = s }.padding(horizontal = 8.dp, vertical = 4.dp)
                            )
                        }
                    } }
                }
                itemsIndexed(comments, key = { _, c -> "c${c.uid}" }, span = { _, _ -> GridItemSpan(maxLineSpan) }) { i, c ->
                    if (i >= comments.size - 3) LaunchedEffect(comments.size) {
                        scope.launch { commentPager.more(apiClient) { commentSource.next() } }
                    }
                    ProfileCommentCard(c, { onCommentClick(c) }, onProfileClick)
                }
            }
            ProfileTab.FRIENDS -> if (!p.isPrivate || isMe) {
                item(key = "friendSearch", span = { GridItemSpan(maxLineSpan) }) {
                    FriendSearchField(friendSearch.query, if (isMe) "Найти пользователя по логину" else "Поиск среди друзей") { friendSearch.query = it }
                }
                if (isMe) friendError?.let { item(key = "friendError", span = { GridItemSpan(maxLineSpan) }) { Text(it, color = Color(0xFFF2A7A5), fontSize = 13.sp) } }
                if (friendSearch.isActive) {
                    friendSearchItems(
                        friendSearch, isMe, onProfileClick, ::toggleFriend,
                        onMoreFriends = { scope.launch { friendSearch.moreFriends() } }, onMoreAll = { scope.launch { friendSearch.moreAll() } }
                    )
                } else {
                    if (isMe) {
                        friendHubItems(
                            friendHub, onProfileClick, ::toggleFriend,
                            onHide = { u -> friendError = null; scope.launch { friendError = FriendStates.hide(apiClient, u.id) } },
                            onMore = { scope.launch { it.more() } }
                        )
                        if (shownFriends.isNotEmpty()) item(key = "friendsHeader", span = { GridItemSpan(maxLineSpan) }) { SectionTitle("Мои друзья") }
                    }
                    itemsIndexed(shownFriends) { i, f ->
                        if (i >= shownFriends.size - 6) LaunchedEffect(friends.size) { loadMore() }
                        FriendChip(f) { onProfileClick(f.id) }
                    }
                }
            }
        }
        val emptyTab = when (tab) {
            ProfileTab.LISTS -> releases.isEmpty()
            ProfileTab.COLLECTIONS -> collections.isEmpty()
            ProfileTab.COMMENTS -> comments.isEmpty()
            ProfileTab.FRIENDS -> shownFriends.isEmpty() && !friendSearch.isActive
            ProfileTab.OVERVIEW -> false
        }
        val loadingNow = when {
            tab == ProfileTab.COMMENTS -> commentPager.isLoading || commentPager.isLoadingMore
            tab == ProfileTab.FRIENDS && friendSearch.isActive -> false
            else -> tabLoading
        }
        if (loadingNow || emptyTab) {
            item(span = { GridItemSpan(maxLineSpan) }) {
                Box(Modifier.fillMaxWidth().padding(24.dp), contentAlignment = Alignment.Center) {
                    if (loadingNow) CircularProgressIndicator(color = AnixLavender, modifier = Modifier.size(28.dp))
                    else if (tab == ProfileTab.COMMENTS && !(p.isPrivate && !isMe)) Text(apiClient.lastError ?: commentKind?.emptyText ?: "Пользователь не оставлял ни одного комментария", color = AnixTextSecondary)
                    else Text(if (p.isPrivate && !isMe) "Профиль скрыт" else if (tab == ProfileTab.FRIENDS) "Друзей пока нет" else "Здесь пока пусто", color = AnixTextSecondary)
                }
            }
        }
    }
    if (creatingCollection) {
        com.anixart.desktop.ui.components.CollectionEditorDialog(
            apiClient = apiClient,
            existing = null,
            onDismiss = { creatingCollection = false },
            onSaved = { c -> collections = listOf(c) + collections; onCollectionClick(c) }
        )
    }
}

@Composable
private fun CommentKindChips(selected: CommentKind?, allLabel: String, highlight: Boolean = true, onSelect: (CommentKind?) -> Unit) {
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        (listOf<CommentKind?>(null) + CommentKind.entries).forEach { kind ->
            FilterChip(
                selected = highlight && selected == kind, onClick = { onSelect(kind) }, label = { Text(kind?.label ?: allLabel) },
                colors = FilterChipDefaults.filterChipColors(selectedContainerColor = AnixActiveIndicator, selectedLabelColor = AnixLavender, labelColor = Color.White)
            )
        }
    }
}

@Composable
private fun SectionTitle(text: String) {
    Text(text, color = Color.White, fontSize = 18.sp, fontWeight = FontWeight.SemiBold, modifier = Modifier.padding(top = 8.dp))
}

@Composable
private fun StatTile(label: String, value: Int, bg: Color, fg: Color, modifier: Modifier, onClick: () -> Unit) {
    Column(
        modifier = modifier.clip(RoundedCornerShape(14.dp)).background(bg).clickable(onClick = onClick).padding(14.dp)
    ) {
        Text("$value", color = fg, fontSize = 22.sp, fontWeight = FontWeight.Bold)
        Text(label, color = fg.copy(alpha = 0.85f), fontSize = 12.sp)
    }
}

@Composable
private fun FriendChip(profile: CommentProfile, onClick: () -> Unit) {
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        modifier = Modifier.width(84.dp).clip(RoundedCornerShape(12.dp)).clickable(onClick = onClick).padding(6.dp)
    ) {
        Avatar(profile, size = 56)
        Spacer(Modifier.height(6.dp))
        Text(profile.login, color = Color.White, fontSize = 12.sp, maxLines = 1)
    }
}

@Composable
private fun WatchDynamicsChart(data: List<Pair<Int, Int>>) {
    val max = (data.maxOfOrNull { it.second } ?: 0).coerceAtLeast(1)
    Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp)).background(AnixSurface).padding(16.dp)) {
        Text("Динамика просмотра", color = Color.White, fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
        Text("серий за день, всего ${data.sumOf { it.second }}", color = AnixTextSecondary, fontSize = 11.sp)
        Spacer(Modifier.height(10.dp))
        Row(Modifier.fillMaxWidth().height(90.dp), verticalAlignment = Alignment.Bottom, horizontalArrangement = Arrangement.spacedBy(3.dp)) {
            data.forEach { (_, count) ->
                Box(
                    Modifier.weight(1f).fillMaxHeight((count.toFloat() / max).coerceAtLeast(0.03f))
                        .clip(RoundedCornerShape(topStart = 3.dp, topEnd = 3.dp))
                        .background(if (count > 0) AnixLavender else AnixSurfaceElevated)
                )
            }
        }
    }
}

private fun watchedTimeText(minutes: Long, withDays: Boolean): String {
    val hours = minutes / 60
    return when {
        hours == 0L -> "$minutes мин."
        withDays && hours >= 24 -> "${hours / 24} дн. ${hours % 24} ч."
        else -> "$hours ч."
    }
}
