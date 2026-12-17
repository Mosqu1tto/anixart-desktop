package com.anixart.desktop.ui

import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Login
import androidx.compose.material.icons.filled.AccountCircle
import androidx.compose.material.icons.filled.CloudOff
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material.icons.outlined.BookmarkBorder
import androidx.compose.material.icons.outlined.Notifications
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material.icons.outlined.FileDownload
import androidx.compose.material.icons.filled.FileDownload
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil3.compose.AsyncImage
import com.anixart.desktop.data.api.AnixartApiClient
import com.anixart.desktop.data.model.*
import com.anixart.desktop.data.parser.StreamResolver
import com.anixart.desktop.data.session.AppSettings
import com.anixart.desktop.data.session.SessionManager
import com.anixart.desktop.ui.components.*
import com.anixart.desktop.ui.screens.*
import com.anixart.desktop.ui.theme.*
import com.anixart.desktop.data.api.ApiHost
import com.anixart.desktop.ui.screens.CollectionScreen
import com.anixart.desktop.ui.screens.ProfileScreen
import androidx.compose.runtime.mutableStateListOf
import kotlinx.coroutines.launch

@Composable
fun AnixartApp() {
    AnixartTheme {
        val scope = rememberCoroutineScope()
        val apiClient = remember {
            AnixartApiClient().apply {
                token = SessionManager.currentSession?.token
            }
        }
        val streamResolver = remember { StreamResolver(apiClient) }
        coil3.compose.setSingletonImageLoaderFactory { ctx -> com.anixart.desktop.data.cache.ImageCache.newImageLoader(ctx) }
        LaunchedEffect(Unit) { com.anixart.desktop.data.download.DownloadManager.init(streamResolver) }

        var currentSession by remember { mutableStateOf(SessionManager.currentSession) }
        var isAuthDialogOpen by remember { mutableStateOf(false) }
        var isProfileEditOpen by remember { mutableStateOf(false) }
        var isSettingsDialogOpen by remember { mutableStateOf(false) }
        var isNotificationsDialogOpen by remember { mutableStateOf(false) }
        var isFilterDialogOpen by remember { mutableStateOf(false) }

        val defaultQuality = AppSettings.data.defaultQuality
        val autoNextEpisode = AppSettings.data.autoNextEpisode

        var selectedNavIndex by remember { mutableStateOf(0) }
        var isSearchOpen by remember { mutableStateOf(false) }

        var selectedCategoryIndex by remember { mutableStateOf(AppSettings.data.homeDefaultPage.coerceIn(0, 8)) }
        var myTabFilter by remember { mutableStateOf(AppSettings.data.myTabFilter) }
        var myTabName by remember { mutableStateOf(AppSettings.data.myTabName) }
        var isRenameMyTabOpen by remember { mutableStateOf(false) }
        var customFilter by remember { mutableStateOf(homeFilterFor(selectedCategoryIndex, myTabFilter)) }

        var selectedBookmarkTab by remember { mutableStateOf(AppSettings.data.bookmarksDefaultPage.coerceIn(0, 7)) }

        var releases by remember { mutableStateOf<List<AnixRelease>>(emptyList()) }
        var bookmarkCollections by remember { mutableStateOf<List<CollectionItem>>(emptyList()) }
        var isLoading by remember { mutableStateOf(true) }
        var currentPage by remember { mutableStateOf(0) }
        var isLoadingMore by remember { mutableStateOf(false) }
        var canLoadMore by remember { mutableStateOf(true) }

        var selectedRelease by remember { mutableStateOf<AnixRelease?>(null) }
        val pageStack = remember { mutableStateListOf<AppPage>() }
        val stores = remember { ScreenStores() }
        var listVersion by remember { mutableStateOf(0) }
        var listJob by remember { mutableStateOf<kotlinx.coroutines.Job?>(null) }

        fun openPage(page: AppPage) {
            selectedRelease?.let { pageStack.add(AppPage.Release(it)) }
            selectedRelease = null
            pageStack.add(page)
        }

        fun restoreReleaseFromStack() {
            val top = pageStack.lastOrNull()
            if (top is AppPage.Release) {
                pageStack.removeAt(pageStack.lastIndex)
                selectedRelease = top.release
            }
        }

        fun closePage() {
            if (pageStack.isNotEmpty()) pageStack.removeAt(pageStack.lastIndex)
            restoreReleaseFromStack()
        }

        var releaseFocus by remember { mutableStateOf<Pair<Long, CommentFocus>?>(null) }
        LaunchedEffect(selectedRelease) { if (selectedRelease == null) releaseFocus = null }

        fun openRelease(r: AnixRelease, focus: CommentFocus? = null) {
            selectedRelease?.let { if (it.id != r.id) pageStack.add(AppPage.Release(it)) }
            selectedRelease = r
            releaseFocus = focus?.let { r.id to it }
        }

        fun closeRelease() {
            selectedRelease = null
            restoreReleaseFromStack()
        }

        fun openProfile(id: Long) = openPage(AppPage.Profile(id))
        fun openCollection(c: CollectionItem) = openPage(AppPage.Collection(c))
        fun openArticle(a: com.anixart.desktop.data.model.ArticleItem) = openPage(AppPage.Article(a))
        fun openComment(c: ProfileComment) {
            c.release?.let { openRelease(it, c.focus) }
            c.collection?.let { openPage(AppPage.Collection(it, c.focus)) }
            c.article?.let { openPage(AppPage.Article(it, c.focus)) }
        }
        fun openTag(tag: String, from: com.anixart.desktop.data.model.ArticleChannel?) {
            if ((pageStack.lastOrNull() as? AppPage.Tag)?.tag != tag) openPage(AppPage.Tag(tag, from))
        }
        fun openChannel(c: com.anixart.desktop.data.model.ArticleChannel) = openPage(AppPage.Channel(c))
        var activeStream by remember { mutableStateOf<ResolvedStream?>(null) }
        var activeEpisodes by remember { mutableStateOf<List<EpisodeItem>>(emptyList()) }
        var activeVoiceover by remember { mutableStateOf<VoiceoverType?>(null) }
        var activeSourceId by remember { mutableStateOf<Long?>(null) }

        fun buildHomeFilter(categoryIndex: Int): FilterRequestBody = homeFilterFor(categoryIndex, myTabFilter)

        suspend fun fetchReleasesPage(page: Int): List<AnixRelease> {
            return when (selectedNavIndex) {
                0 -> apiClient.getReleases(page = page, filter = customFilter)
                1 -> when (selectedBookmarkTab) {
                    1 -> if (currentSession != null) apiClient.getHistory(page = page) else emptyList()
                    2 -> if (currentSession != null) apiClient.getFavorites(page = page) else emptyList()
                    3 -> if (currentSession != null) apiClient.getProfileList(1, page) else emptyList()
                    4 -> if (currentSession != null) apiClient.getProfileList(2, page) else emptyList()
                    5 -> if (currentSession != null) apiClient.getProfileList(3, page) else emptyList()
                    6 -> if (currentSession != null) apiClient.getProfileList(4, page) else emptyList()
                    7 -> if (currentSession != null) apiClient.getProfileList(5, page) else emptyList()
                    else -> emptyList()
                }
                else -> emptyList()
            }
        }

        fun refreshCurrentSection() {
            if (selectedNavIndex >= 2) return
            listJob?.cancel()
            listJob = scope.launch {
                isLoading = true
                apiClient.clearError()
                currentPage = 0
                canLoadMore = true
                isLoadingMore = false
                listVersion++
                if (selectedNavIndex == 1 && selectedBookmarkTab == 0) {
                    bookmarkCollections = if (currentSession != null) apiClient.getFavoriteCollections(0) else emptyList()
                    releases = emptyList()
                    canLoadMore = false
                } else {
                    val items = fetchReleasesPage(0)
                    releases = items
                    canLoadMore = items.size >= 15
                }
                isLoading = false
            }
        }

        fun loadMore() {
            if (isLoadingMore || !canLoadMore || isLoading) return
            val version = listVersion
            scope.launch {
                isLoadingMore = true
                val nextPage = currentPage + 1
                val more = fetchReleasesPage(nextPage)
                if (version != listVersion) return@launch
                if (more.isEmpty()) {
                    canLoadMore = false
                } else {
                    currentPage = nextPage
                    releases = releases + more
                }
                isLoadingMore = false
            }
        }

        LaunchedEffect(selectedNavIndex, selectedCategoryIndex, customFilter, selectedBookmarkTab, currentSession) {
            refreshCurrentSection()
        }

        fun onAccountChanged() {
            com.anixart.desktop.ui.components.ArticleStatsStore.clear()
            com.anixart.desktop.ui.components.SubscriptionStore.clear()
            stores.resetRoots()
        }

        if (isAuthDialogOpen) {
            AuthDialog(
                apiClient = apiClient,
                onDismiss = { isAuthDialogOpen = false },
                onSuccess = { session ->
                    currentSession = session
                    apiClient.token = session.token
                    isAuthDialogOpen = false
                    onAccountChanged()
                    refreshCurrentSection()
                }
            )
        }

        if (isProfileEditOpen && currentSession != null) {
            ProfileEditDialog(
                apiClient = apiClient,
                session = currentSession!!,
                onDismiss = {
                    isProfileEditOpen = false
                    stores.resetPages("profile:${currentSession?.profileId}", "tab")
                },
                onSessionChanged = { s ->
                    SessionManager.saveSession(s)
                    currentSession = s
                    apiClient.token = s.token
                }
            )
        }

        if (isSettingsDialogOpen) {
            AppSettingsDialog(apiClient = apiClient, onDismiss = { isSettingsDialogOpen = false })
        }

        if (isNotificationsDialogOpen) {
            NotificationsDialog(
                apiClient = apiClient,
                isLoggedIn = currentSession != null,
                onOpenRelease = { releaseId ->
                    isNotificationsDialogOpen = false
                    scope.launch {
                        apiClient.getReleaseDetails(releaseId)?.let {
                            openRelease(it)
                        }
                    }
                },
                onOpenProfile = { isNotificationsDialogOpen = false; openProfile(it) },
                onDismiss = { isNotificationsDialogOpen = false }
            )
        }

        fun saveMyTab(filter: FilterRequestBody?) {
            myTabFilter = filter
            AppSettings.update { it.copy(myTabFilter = filter) }
            if (selectedCategoryIndex == 0) customFilter = buildHomeFilter(0)
        }

        if (isFilterDialogOpen) {
            val onMyTab = selectedCategoryIndex == 0
            FilterDialog(
                initialFilter = customFilter,
                title = if (onMyTab) "Настроить «$myTabName»" else "Фильтры каталога",
                myTabName = myTabName,
                onDismiss = { isFilterDialogOpen = false },
                onApply = { newFilter ->
                    if (onMyTab) {
                        saveMyTab(newFilter.takeIf { it != FilterRequestBody() })
                    } else {
                        customFilter = newFilter
                    }
                    isFilterDialogOpen = false
                },
                onSetToMyTab = if (onMyTab) null else { f ->
                    saveMyTab(f)
                    selectedCategoryIndex = 0
                    customFilter = f
                    isFilterDialogOpen = false
                }
            )
        }

        if (isRenameMyTabOpen) {
            RenameMyTabDialog(
                current = myTabName,
                onDismiss = { isRenameMyTabOpen = false },
                onSave = { name ->
                    myTabName = name
                    AppSettings.update { it.copy(myTabName = name) }
                    isRenameMyTabOpen = false
                }
            )
        }

        fun playSpecificEpisode(ep: EpisodeItem) {
            val rel = selectedRelease ?: return
            val srcId = activeSourceId ?: return
            com.anixart.desktop.data.download.DownloadManager.localStream(rel.id, srcId, ep.position)?.let {
                activeStream = it
                return
            }
            scope.launch {
                try {
                    activeStream = streamResolver.resolveStream(
                        releaseId = rel.id,
                        sourceId = srcId,
                        position = ep.position,
                        voiceoverName = activeVoiceover?.name ?: "Озвучка",
                        episodeName = ep.name
                    )
                } catch (e: Exception) {
                    println("[App] Failed to resolve ${ep.name}: ${e.message}")
                }
            }
        }

        if (activeStream != null && selectedRelease != null) {
            val currentEpIndex = activeEpisodes.indexOfFirst { it.position == activeStream?.position }
            val hasNextEp = currentEpIndex != -1 && currentEpIndex < activeEpisodes.size - 1
            val hasPrevEp = currentEpIndex > 0

            PlayerScreen(
                release = selectedRelease!!,
                stream = activeStream!!,
                episodes = activeEpisodes,
                defaultQuality = defaultQuality,
                autoNextEpisode = autoNextEpisode,
                onSelectEpisode = { ep -> playSpecificEpisode(ep) },
                onClose = { activeStream = null },
                onNextEpisode = if (hasNextEp && activeSourceId != null) {
                    { playSpecificEpisode(activeEpisodes[currentEpIndex + 1]) }
                } else null,
                onPrevEpisode = if (hasPrevEp && activeSourceId != null) {
                    { playSpecificEpisode(activeEpisodes[currentEpIndex - 1]) }
                } else null,
                onSyncProgress = { releaseId, sourceId, position ->
                    if (currentSession != null) {
                        scope.launch {
                            apiClient.markEpisodeWatched(releaseId, sourceId, position)
                            apiClient.addToHistory(releaseId, sourceId, position)
                        }
                    }
                }
            )
            return@AnixartTheme
        }

        Row(
            modifier = Modifier
                .fillMaxSize()
                .background(AnixDarkBackground)
        ) {
            NavigationSidebar(
                selectedIndex = selectedNavIndex,
                isSearchActive = isSearchOpen,
                onSearchClick = {
                    isSearchOpen = true
                    selectedRelease = null
                    pageStack.clear()
                },
                onSelect = { idx ->
                    val atRoot = selectedRelease == null && pageStack.isEmpty() && !isSearchOpen
                    if (idx == selectedNavIndex && atRoot) {
                        com.anixart.desktop.ui.components.SubscriptionStore.clear()
                        stores.of(0, "nav:$idx").reset("tab", "channels.sub", "selectedSubTab", "topTab", "selectedDayIndex")
                        refreshCurrentSection()
                    } else if (idx == 2 && selectedNavIndex != 2) {
                        stores.of(0, "nav:2").reset("selectedSubTab", "topTab", "selectedDayIndex")
                    }
                    selectedNavIndex = idx
                    isSearchOpen = false
                    selectedRelease = null
                    pageStack.clear()
                }
            )

            val screen = ScreenState(
                release = selectedRelease,
                page = pageStack.lastOrNull(),
                search = isSearchOpen,
                nav = selectedNavIndex,
                depth = pageStack.size + (if (selectedRelease != null) 1 else 0) + (if (isSearchOpen) 1 else 0)
            )
            SideEffect { stores.prune(screen.depth, screen.key) }
            androidx.compose.animation.AnimatedContent(
                targetState = screen,
                contentKey = { it.key },
                transitionSpec = { screenTransition(initialState, targetState) },
                modifier = Modifier.fillMaxSize()
            ) { target ->
            val store = remember(target.key) { stores.of(target.depth, target.key) }
            CompositionLocalProvider(LocalScreenStore provides store) {
            Box(modifier = Modifier.fillMaxSize()) {
                when {
                    target.release != null -> {
                        ReleaseDetailsScreen(
                            release = target.release,
                            apiClient = apiClient,
                            onBack = { closeRelease() },
                            onReleaseClick = { openRelease(it) },
                            onCollectionClick = { openCollection(it) },
                            onProfileClick = { openProfile(it) },
                            onPlayStream = { stream, episodes, voiceover, sourceId ->
                                activeEpisodes = episodes
                                activeVoiceover = voiceover
                                activeSourceId = sourceId
                                activeStream = stream
                            },
                            onRequireAuth = { isAuthDialogOpen = true },
                            focus = releaseFocus?.takeIf { it.first == target.release.id }?.second
                        )
                    }
                    target.page != null -> {
                        when (val page = target.page!!) {
                            is AppPage.Collection -> CollectionScreen(
                                preview = page.collection,
                                apiClient = apiClient,
                                onBack = { closePage() },
                                onReleaseClick = { openRelease(it) },
                                onProfileClick = { openProfile(it) },
                                onRequireAuth = { isAuthDialogOpen = true },
                                focus = page.focus
                            )
                            is AppPage.Profile -> key(page.profileId) {
                                ProfileScreen(
                                    profileId = page.profileId,
                                    apiClient = apiClient,
                                    onBack = { closePage() },
                                    onReleaseClick = { openRelease(it) },
                                    onCollectionClick = { openCollection(it) },
                                    onProfileClick = { if (it != page.profileId) openProfile(it) },
                                    onRequireAuth = { isAuthDialogOpen = true },
                                    onEditProfile = { isProfileEditOpen = true },
                                    onLogout = if (page.profileId == currentSession?.profileId) {
                                        {
                                            SessionManager.clearSession()
                                            currentSession = null
                                            apiClient.token = null
                                            closePage()
                                            onAccountChanged()
                                            refreshCurrentSection()
                                        }
                                    } else null,
                                    onChannelClick = { openChannel(it) },
                                    onCommentClick = { openComment(it) }
                                )
                            }
                            is AppPage.Article -> ArticleScreen(
                                preview = page.article,
                                apiClient = apiClient,
                                onBack = { closePage() },
                                onOpenArticle = { if (it.id != page.article.id) openArticle(it) },
                                onTagClick = { openTag(it, page.article.channel) },
                                focus = page.focus,
                                onChannelClick = { openChannel(it) },
                                onProfileClick = { openProfile(it) },
                                onRequireAuth = { isAuthDialogOpen = true }
                            )
                            is AppPage.Channel -> ChannelScreen(
                                preview = page.channel,
                                apiClient = apiClient,
                                onBack = { closePage() },
                                onOpenArticle = { openArticle(it) },
                                onChannelClick = { openChannel(it) },
                                onProfileClick = { openProfile(it) },
                                onRequireAuth = { isAuthDialogOpen = true }
                            )
                            is AppPage.Tag -> TagScreen(
                                tag = page.tag,
                                channel = page.channel,
                                apiClient = apiClient,
                                onBack = { closePage() },
                                onOpenArticle = { openArticle(it) },
                                onChannelClick = { openChannel(it) },
                                onProfileClick = { openProfile(it) },
                                onRequireAuth = { isAuthDialogOpen = true }
                            )
                            is AppPage.Release -> LaunchedEffect(page) { restoreReleaseFromStack() }
                        }
                    }
                    target.search -> {
                        SearchScreen(
                            apiClient = apiClient,
                            onBack = { isSearchOpen = false },
                            onReleaseClick = { selectedRelease = it }
                        )
                    }
                    else -> {
                        val selectedNavIndex = target.nav
                        Column(
                            modifier = Modifier
                                .fillMaxSize()
                                .padding(horizontal = 24.dp, vertical = 14.dp)
                        ) {
                            TopBarHeader(
                                selectedNavIndex = selectedNavIndex,
                                selectedCategory = selectedCategoryIndex,
                                onSelectCategory = { idx ->
                                    selectedCategoryIndex = idx
                                    customFilter = buildHomeFilter(idx)
                                },
                                selectedBookmarkTab = selectedBookmarkTab,
                                onSelectBookmarkTab = { selectedBookmarkTab = it },
                                currentSession = currentSession,
                                myTabName = myTabName,
                                onOpenFilter = { isFilterDialogOpen = true },
                                onOpenSettings = { isSettingsDialogOpen = true },
                                onOpenNotifications = { isNotificationsDialogOpen = true },
                                onProfileClick = {
                                    val me = currentSession
                                    if (me == null) isAuthDialogOpen = true
                                    else if ((pageStack.lastOrNull() as? AppPage.Profile)?.profileId != me.profileId || selectedRelease != null) openProfile(me.profileId)
                                }
                            )

                            Spacer(modifier = Modifier.height(16.dp))

                            when (selectedNavIndex) {
                                2 -> DiscoverScreen(
                                    apiClient = apiClient,
                                    onReleaseClick = { selectedRelease = it },
                                    onCollectionClick = { openCollection(it) }
                                )
                                4 -> DownloadsScreen(
                                    onPlay = { t ->
                                        val dm = com.anixart.desktop.data.download.DownloadManager
                                        val rel = AnixRelease(id = t.releaseId, titleRu = t.releaseTitle, image = t.releaseImage)
                                        activeEpisodes = dm.tasks
                                            .filter { it.releaseId == t.releaseId && it.sourceId == t.sourceId && it.status == com.anixart.desktop.data.download.DownloadStatus.COMPLETED }
                                            .sortedBy { it.position }
                                            .map { EpisodeItem(position = it.position, name = it.episodeName, sourceId = it.sourceId, releaseId = it.releaseId) }
                                        activeVoiceover = null
                                        activeSourceId = t.sourceId
                                        selectedRelease = rel
                                        activeStream = dm.localStream(t.releaseId, t.sourceId, t.position)
                                    },
                                    onOpenRelease = { t -> selectedRelease = AnixRelease(id = t.releaseId, titleRu = t.releaseTitle, image = t.releaseImage) }
                                )
                                3 -> FeedScreen(
                                    apiClient = apiClient,
                                    isAuthorized = currentSession != null,
                                    onRequireAuth = { isAuthDialogOpen = true },
                                    onOpenArticle = { openArticle(it) },
                                    onChannelClick = { openChannel(it) },
                                    onProfileClick = { openProfile(it) }
                                )
                                else -> Column {
                                    val isMyTab = selectedNavIndex == 0 && selectedCategoryIndex == 0
                                    if (isMyTab) {
                                        MyTabHeader(
                                            filter = myTabFilter,
                                            name = myTabName,
                                            onCustomize = { isFilterDialogOpen = true },
                                            onRename = { isRenameMyTabOpen = true },
                                            onReset = { saveMyTab(null) }
                                        )
                                        Spacer(Modifier.height(14.dp))
                                    }
                                    if (isLoading) {
                                        Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                                            CircularProgressIndicator(color = AnixLavender)
                                        }
                                    } else if (releases.isEmpty() && apiClient.lastError != null &&
                                        !(selectedNavIndex == 1 && (currentSession == null || selectedBookmarkTab == 0))
                                    ) {
                                        Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                                            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                                Icon(Icons.Default.CloudOff, null, tint = AnixTextSecondary, modifier = Modifier.size(64.dp))
                                                Spacer(modifier = Modifier.height(16.dp))
                                                Text(apiClient.lastError.orEmpty(), color = AnixTextPrimary, fontSize = 16.sp, fontWeight = FontWeight.SemiBold)
                                                Spacer(modifier = Modifier.height(20.dp))
                                                Button(
                                                    onClick = { refreshCurrentSection() },
                                                    colors = ButtonDefaults.buttonColors(containerColor = AnixActiveIndicator),
                                                    shape = RoundedCornerShape(12.dp)
                                                ) {
                                                    Icon(Icons.Default.Refresh, null, tint = AnixLavender)
                                                    Spacer(modifier = Modifier.width(8.dp))
                                                    Text("Повторить", color = AnixLavender)
                                                }
                                                if (!ApiHost.isAlternative) {
                                                    var switching by remember { mutableStateOf(false) }
                                                    var failed by remember { mutableStateOf(false) }
                                                    Spacer(modifier = Modifier.height(8.dp))
                                                    TextButton(
                                                        enabled = !switching,
                                                        onClick = {
                                                            switching = true; failed = false
                                                            scope.launch {
                                                                if (ApiHost.enableAlternative()) refreshCurrentSection() else failed = true
                                                                switching = false
                                                            }
                                                        }
                                                    ) {
                                                        Text(
                                                            if (switching) "Ищем доступный адрес…" else "Включить альтернативное соединение",
                                                            color = if (switching) AnixTextSecondary else AnixLavender
                                                        )
                                                    }
                                                    Text(
                                                        if (failed) "Запасные адреса тоже не отвечают. Проверьте интернет или VPN"
                                                        else "Помогает, если провайдер блокирует сервер Anixart",
                                                        color = AnixTextSecondary, fontSize = 12.sp
                                                    )
                                                }
                                            }
                                        }
                                    } else if (selectedNavIndex == 1 && currentSession == null) {
                                        Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                                            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                                Icon(
                                                    imageVector = Icons.Outlined.BookmarkBorder,
                                                    contentDescription = null,
                                                    tint = AnixTextSecondary,
                                                    modifier = Modifier.size(64.dp)
                                                )
                                                Spacer(modifier = Modifier.height(16.dp))
                                                Text(
                                                    text = "Войдите в аккаунт для синхронизации закладок",
                                                    color = AnixTextPrimary,
                                                    fontSize = 16.sp,
                                                    fontWeight = FontWeight.SemiBold
                                                )
                                                Spacer(modifier = Modifier.height(8.dp))
                                                Text(
                                                    text = "История, избранное, списки и коллекции синхронизируются с Anixart",
                                                    color = AnixTextSecondary,
                                                    fontSize = 13.sp
                                                )
                                                Spacer(modifier = Modifier.height(20.dp))
                                                Button(
                                                    onClick = { isAuthDialogOpen = true },
                                                    colors = ButtonDefaults.buttonColors(containerColor = AnixActiveIndicator),
                                                    shape = RoundedCornerShape(12.dp)
                                                ) {
                                                    Icon(Icons.AutoMirrored.Filled.Login, null, tint = AnixLavender)
                                                    Spacer(modifier = Modifier.width(8.dp))
                                                    Text("Войти в профиль", color = AnixLavender)
                                                }
                                            }
                                        }
                                    } else if (selectedNavIndex == 1 && selectedBookmarkTab == 0) {
                                        if (bookmarkCollections.isEmpty()) {
                                            Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                                                Text("Избранных коллекций пока нет", color = AnixTextSecondary, fontSize = 15.sp)
                                            }
                                        } else {
                                            LazyColumn(
                                                state = rememberInScreen("collections", listVersion) { androidx.compose.foundation.lazy.LazyListState() },
                                                verticalArrangement = Arrangement.spacedBy(12.dp)
                                            ) {
                                                items(bookmarkCollections) { col ->
                                                    Surface(
                                                        color = AnixSurfaceElevated,
                                                        shape = RoundedCornerShape(14.dp),
                                                        modifier = Modifier.fillMaxWidth().clickable { openCollection(col) }
                                                    ) {
                                                        Column(modifier = Modifier.padding(16.dp)) {
                                                            Text(col.title, color = Color.White, fontSize = 16.sp, fontWeight = FontWeight.SemiBold)
                                                            if (!col.description.isNullOrBlank()) {
                                                                Spacer(modifier = Modifier.height(4.dp))
                                                                Text(col.description, color = AnixTextSecondary, fontSize = 13.sp, maxLines = 2, overflow = TextOverflow.Ellipsis)
                                                            }
                                                            Spacer(modifier = Modifier.height(6.dp))
                                                            Text("Тайтлов: ${col.releasesCount}", color = AnixLavender, fontSize = 12.sp)
                                                        }
                                                    }
                                                }
                                            }
                                        }
                                    } else if (releases.isEmpty()) {
                                        Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                                            Text(
                                                if (isMyTab) "К сожалению, не удалось ничего найти\nпо указанным вами фильтрам" else "Здесь пока ничего нет",
                                                color = AnixTextSecondary, fontSize = 15.sp, textAlign = androidx.compose.ui.text.style.TextAlign.Center
                                            )
                                        }
                                    } else {
                                        AnimeCatalogGrid(
                                            releases = releases,
                                            stateKey = "grid",
                                            stateVersion = listVersion,
                                            onReleaseClick = { selectedRelease = it },
                                            onLoadMore = { loadMore() },
                                            isLoadingMore = isLoadingMore
                                        )
                                    }
                                }
                            }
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
fun NavigationSidebar(
    selectedIndex: Int,
    isSearchActive: Boolean,
    onSearchClick: () -> Unit,
    onSelect: (Int) -> Unit
) {
    val navItems = listOf(
        Triple(AnixartIcons.HomeOutline, AnixartIcons.HomeFilled, "Главная"),
        Triple(AnixartIcons.BookmarksOutline, AnixartIcons.BookmarksFilled, "Закладки"),
        Triple(AnixartIcons.DiscoverOutline, AnixartIcons.DiscoverFilled, "Обзор"),
        Triple(AnixartIcons.FeedOutline, AnixartIcons.FeedFilled, "Лента"),
        Triple(Icons.Outlined.FileDownload, Icons.Filled.FileDownload, "Загрузки")
    )

    Column(
        modifier = Modifier
            .width(76.dp)
            .fillMaxHeight()
            .background(Color(0xFF101012))
            .padding(vertical = 18.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Box(
            modifier = Modifier
                .size(44.dp)
                .clip(CircleShape)
                .background(if (isSearchActive) AnixActiveIndicator else AnixRailActionBg)
                .clickable(onClick = onSearchClick),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                imageVector = Icons.Default.Search,
                contentDescription = "Поиск",
                tint = if (isSearchActive) AnixLavender else Color(0xFFE0E0E0),
                modifier = Modifier.size(22.dp)
            )
        }

        Spacer(modifier = Modifier.weight(1f))

        navItems.forEachIndexed { index, (outlineIcon, filledIcon, label) ->
            val isSelected = !isSearchActive && selectedIndex == index
            SidebarItem(
                icon = if (isSelected) filledIcon else outlineIcon,
                label = label,
                isSelected = isSelected,
                onClick = { onSelect(index) }
            )
            Spacer(modifier = Modifier.height(14.dp))
        }

        Spacer(modifier = Modifier.weight(1f))
    }
}

@Composable
fun SidebarItem(
    icon: ImageVector,
    label: String,
    isSelected: Boolean,
    onClick: () -> Unit
) {
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        modifier = Modifier
            .fillMaxWidth()
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
                onClick = onClick
            )
            .padding(vertical = 4.dp)
    ) {
        Box(
            modifier = Modifier
                .width(52.dp)
                .height(32.dp)
                .clip(RoundedCornerShape(16.dp))
                .background(if (isSelected) AnixActiveIndicator else Color.Transparent),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                imageVector = icon,
                contentDescription = label,
                tint = if (isSelected) AnixLavender else AnixNavIconUnselected,
                modifier = Modifier.size(22.dp)
            )
        }
        if (isSelected) {
            Spacer(modifier = Modifier.height(4.dp))
            Text(
                text = label,
                fontSize = 11.sp,
                color = AnixLavender,
                fontWeight = FontWeight.Medium,
                maxLines = 1
            )
        }
    }
}

@Composable
fun TopBarHeader(
    selectedNavIndex: Int,
    selectedCategory: Int,
    onSelectCategory: (Int) -> Unit,
    selectedBookmarkTab: Int,
    onSelectBookmarkTab: (Int) -> Unit,
    currentSession: UserSession?,
    myTabName: String,
    onOpenFilter: () -> Unit,
    onOpenSettings: () -> Unit,
    onOpenNotifications: () -> Unit,
    onProfileClick: () -> Unit
) {
    val categories = listOf(
        myTabName, "Аниме", "Дунхуа", "Последнее", "Онгоинги",
        "Анонсы", "Завершенные", "Фильмы", "OVA"
    )

    val bookmarkTabs = listOf(
        "Коллекции", "История", "Избранное", "Смотрю",
        "В планах", "Просмотрено", "Отложено", "Брошено"
    )

    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically
    ) {
        AnixartLogo(size = 34.dp)

        Spacer(modifier = Modifier.width(16.dp))

        Row(
            modifier = Modifier
                .weight(1f)
                .horizontalScroll(rememberScrollState()),
            verticalAlignment = Alignment.CenterVertically
        ) {
            when (selectedNavIndex) {
                0 -> {
                    Row(
                        modifier = Modifier
                            .clip(RoundedCornerShape(22.dp))
                            .background(Color(0xFF1C1B22))
                            .padding(horizontal = 6.dp, vertical = 4.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        IconButton(
                            onClick = onOpenFilter,
                            modifier = Modifier.size(32.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Default.Tune,
                                contentDescription = "Фильтры",
                                tint = Color(0xFFB0B0BC),
                                modifier = Modifier.size(18.dp)
                            )
                        }

                        categories.forEachIndexed { index, title ->
                            val isSelected = index == selectedCategory
                            Box(
                                modifier = Modifier
                                    .padding(horizontal = 2.dp)
                                    .clip(RoundedCornerShape(18.dp))
                                    .background(if (isSelected) AnixActiveChip else Color.Transparent)
                                    .clickable { onSelectCategory(index) }
                                    .padding(horizontal = 14.dp, vertical = 6.dp)
                            ) {
                                Text(
                                    text = title,
                                    color = if (isSelected) Color.White else Color(0xFFB0B0BC),
                                    fontSize = 13.sp,
                                    fontWeight = if (isSelected) FontWeight.Medium else FontWeight.Normal
                                )
                            }
                        }
                    }
                }
                1 -> {
                    Row(
                        modifier = Modifier
                            .clip(RoundedCornerShape(22.dp))
                            .background(Color(0xFF1C1B22))
                            .padding(horizontal = 6.dp, vertical = 4.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        bookmarkTabs.forEachIndexed { index, title ->
                            val isSelected = index == selectedBookmarkTab
                            Box(
                                modifier = Modifier
                                    .padding(horizontal = 2.dp)
                                    .clip(RoundedCornerShape(18.dp))
                                    .background(if (isSelected) AnixActiveChip else Color.Transparent)
                                    .clickable { onSelectBookmarkTab(index) }
                                    .padding(horizontal = 14.dp, vertical = 6.dp)
                            ) {
                                Text(
                                    text = title,
                                    color = if (isSelected) Color.White else Color(0xFFB0B0BC),
                                    fontSize = 13.sp,
                                    fontWeight = if (isSelected) FontWeight.Medium else FontWeight.Normal
                                )
                            }
                        }
                    }
                }
                2 -> {
                    Text(
                        text = "Обзор",
                        color = Color.White,
                        fontSize = 20.sp,
                        fontWeight = FontWeight.Bold,
                        modifier = Modifier.padding(start = 6.dp)
                    )
                }
                3 -> {
                    Text(
                        text = "Лента",
                        color = Color.White,
                        fontSize = 20.sp,
                        fontWeight = FontWeight.Bold,
                        modifier = Modifier.padding(start = 6.dp)
                    )
                }
            }
        }

        Spacer(modifier = Modifier.width(12.dp))

        Row(verticalAlignment = Alignment.CenterVertically) {
            IconButton(onClick = onOpenSettings) {
                Icon(
                    imageVector = Icons.Outlined.Settings,
                    contentDescription = "Настройки",
                    tint = AnixNavIconUnselected,
                    modifier = Modifier.size(22.dp)
                )
            }
            IconButton(onClick = onOpenNotifications) {
                Icon(
                    imageVector = Icons.Outlined.Notifications,
                    contentDescription = "Уведомления",
                    tint = AnixNavIconUnselected,
                    modifier = Modifier.size(22.dp)
                )
            }

            Spacer(modifier = Modifier.width(6.dp))

            if (currentSession != null) {
                Box(
                    modifier = Modifier
                        .size(34.dp)
                        .clip(CircleShape)
                        .background(AnixActiveIndicator)
                        .clickable(onClick = onProfileClick),
                    contentAlignment = Alignment.Center
                ) {
                    if (!currentSession.avatar.isNullOrBlank()) {
                        AsyncImage(
                            model = currentSession.avatar,
                            contentDescription = currentSession.login,
                            contentScale = ContentScale.Crop,
                            modifier = Modifier.fillMaxSize()
                        )
                    } else {
                        Text(
                            text = currentSession.login.take(1).uppercase(),
                            color = AnixLavender,
                            fontSize = 14.sp,
                            fontWeight = FontWeight.Bold
                        )
                    }
                }
            } else {
                Button(
                    onClick = onProfileClick,
                    colors = ButtonDefaults.buttonColors(containerColor = AnixActiveIndicator),
                    shape = RoundedCornerShape(16.dp),
                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp)
                ) {
                    Icon(
                        imageVector = Icons.Default.AccountCircle,
                        contentDescription = "Войти",
                        tint = AnixLavender,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("Войти", color = AnixLavender, fontSize = 13.sp)
                }
            }
        }
    }
}

sealed interface AppPage {
    data class Release(val release: AnixRelease) : AppPage
    data class Collection(val collection: CollectionItem, val focus: CommentFocus? = null) : AppPage
    data class Profile(val profileId: Long) : AppPage
    data class Article(val article: com.anixart.desktop.data.model.ArticleItem, val focus: CommentFocus? = null) : AppPage
    data class Channel(val channel: com.anixart.desktop.data.model.ArticleChannel) : AppPage
    data class Tag(val tag: String, val channel: com.anixart.desktop.data.model.ArticleChannel?) : AppPage

    val key: String get() = when (this) {
        is Release -> "release:${release.id}"
        is Collection -> "collection:${collection.id}"
        is Profile -> "profile:$profileId"
        is Article -> "article:${article.id}"
        is Channel -> "channel:${channel.id}"
        is Tag -> "tag:$tag"
    }
}

private fun homeFilterFor(categoryIndex: Int, myTabFilter: FilterRequestBody?): FilterRequestBody = when (categoryIndex) {
    1 -> FilterRequestBody(categoryId = 1)
    2 -> FilterRequestBody(categoryId = 2)
    3 -> FilterRequestBody(sort = 0)
    4 -> FilterRequestBody(statusId = 2)
    5 -> FilterRequestBody(statusId = 3)
    6 -> FilterRequestBody(statusId = 1)
    7 -> FilterRequestBody(types = listOf(2L))
    8 -> FilterRequestBody(types = listOf(3L))
    0 -> myTabFilter ?: FilterRequestBody()
    else -> FilterRequestBody()
}

@Composable
private fun MyTabHeader(
    filter: FilterRequestBody?,
    name: String,
    onCustomize: () -> Unit,
    onRename: () -> Unit,
    onReset: () -> Unit
) {
    Surface(color = AnixSurfaceElevated, shape = RoundedCornerShape(16.dp), modifier = Modifier.fillMaxWidth()) {
        Row(Modifier.padding(horizontal = 18.dp, vertical = 14.dp), verticalAlignment = Alignment.CenterVertically) {
            Box(
                Modifier.size(42.dp).clip(CircleShape).background(AnixActiveIndicator),
                contentAlignment = Alignment.Center
            ) { Icon(Icons.Default.Tune, null, tint = AnixLavender, modifier = Modifier.size(22.dp)) }
            Spacer(Modifier.width(14.dp))
            Column(Modifier.weight(1f)) {
                if (filter == null) {
                    Text("Откройте для себя все возможности своей вкладки", color = Color.White, fontSize = 15.sp, fontWeight = FontWeight.SemiBold)
                    Text(
                        "Выберите с помощью фильтров то, что хотите видеть на своей вкладке: жанры, годы, статус, " +
                            "без того, что уже в закладках. Пока вкладка не настроена, здесь показано всё подряд.",
                        color = AnixTextSecondary, fontSize = 12.sp
                    )
                } else {
                    Text(name, color = Color.White, fontSize = 15.sp, fontWeight = FontWeight.SemiBold)
                    Text(filter.summary().ifBlank { "Все релизы" }, color = AnixTextSecondary, fontSize = 12.sp, maxLines = 2, overflow = TextOverflow.Ellipsis)
                }
            }
            Spacer(Modifier.width(12.dp))
            if (filter != null) {
                TextButton(onClick = onReset) { Text("Сбросить", color = AnixTextSecondary) }
            }
            TextButton(onClick = onRename) { Text("Переименовать", color = AnixTextSecondary) }
            Spacer(Modifier.width(4.dp))
            Button(
                onClick = onCustomize,
                colors = ButtonDefaults.buttonColors(containerColor = AnixActiveIndicator),
                shape = RoundedCornerShape(12.dp)
            ) { Text(if (filter == null) "Настроить" else "Изменить", color = AnixLavender) }
        }
    }
}

@Composable
private fun RenameMyTabDialog(current: String, onDismiss: () -> Unit, onSave: (String) -> Unit) {
    var text by remember { mutableStateOf(current) }
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = AnixSurface,
        title = { Text("Название вкладки", color = Color.White) },
        text = {
            OutlinedTextField(
                value = text,
                onValueChange = { text = it.take(24) },
                singleLine = true,
                colors = OutlinedTextFieldDefaults.colors(
                    focusedBorderColor = AnixLavender, focusedTextColor = Color.White, unfocusedTextColor = Color.White, cursorColor = AnixLavender
                )
            )
        },
        confirmButton = {
            TextButton(onClick = { onSave(text.trim().ifBlank { "Моя вкладка" }) }) { Text("Сохранить", color = AnixLavender) }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Отмена", color = AnixTextSecondary) } }
    )
}

private data class ScreenState(
    val release: AnixRelease?,
    val page: AppPage?,
    val search: Boolean,
    val nav: Int,
    val depth: Int
) {
    val key: Any get() = when {
        release != null -> "release:${release.id}"
        page != null -> page.key
        search -> "search"
        else -> "nav:$nav"
    }
}

private fun screenTransition(from: ScreenState, to: ScreenState): androidx.compose.animation.ContentTransform {
    val spec = androidx.compose.animation.core.tween<androidx.compose.ui.unit.IntOffset>(280, easing = androidx.compose.animation.core.FastOutSlowInEasing)
    val fade = androidx.compose.animation.core.tween<Float>(220)
    return when {
        to.depth > from.depth ->
            (androidx.compose.animation.slideInHorizontally(spec) { it / 10 } + androidx.compose.animation.fadeIn(fade)) togetherWith
                androidx.compose.animation.fadeOut(androidx.compose.animation.core.tween(160))
        to.depth < from.depth ->
            (androidx.compose.animation.slideInHorizontally(spec) { -it / 10 } + androidx.compose.animation.fadeIn(fade)) togetherWith
                (androidx.compose.animation.slideOutHorizontally(spec) { it / 10 } + androidx.compose.animation.fadeOut(androidx.compose.animation.core.tween(160)))
        else -> androidx.compose.animation.fadeIn(fade) togetherWith androidx.compose.animation.fadeOut(androidx.compose.animation.core.tween(160))
    }
}
