package com.anixart.desktop.ui.screens

import com.anixart.desktop.ui.rememberInScreen
import com.anixart.desktop.ui.LaunchedInScreen
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.filled.*
import androidx.compose.material.icons.outlined.*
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
import com.anixart.desktop.data.model.CollectionItem
import com.anixart.desktop.data.model.EpisodeItem
import com.anixart.desktop.data.model.ReleaseComment
import com.anixart.desktop.data.model.ResolvedStream
import com.anixart.desktop.data.model.VoiceoverSource
import com.anixart.desktop.data.model.VoiceoverType
import com.anixart.desktop.data.parser.StreamResolver
import com.anixart.desktop.data.download.DownloadManager
import com.anixart.desktop.data.download.DownloadStatus
import com.anixart.desktop.data.download.EpisodeDownload
import com.anixart.desktop.data.session.AppSettings
import com.anixart.desktop.data.session.SessionManager
import com.anixart.desktop.ui.theme.*
import kotlinx.coroutines.launch

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun ReleaseDetailsScreen(
    release: AnixRelease,
    apiClient: AnixartApiClient,
    onBack: () -> Unit,
    onPlayStream: (stream: ResolvedStream, episodes: List<EpisodeItem>, voiceover: VoiceoverType?, sourceId: Long?) -> Unit,
    onRequireAuth: () -> Unit,
    onReleaseClick: (AnixRelease) -> Unit = {},
    onCollectionClick: (CollectionItem) -> Unit = {},
    onProfileClick: (Long) -> Unit = {},
    focus: com.anixart.desktop.data.model.CommentFocus? = null
) {
    val scope = rememberCoroutineScope()
    com.anixart.desktop.ui.components.FocusedCommentThread(remember(release.id) { com.anixart.desktop.ui.components.releaseCommentBackend(apiClient, release.id) }, release.id, focus, onProfileClick, onRequireAuth)
    var related by rememberInScreen("related", release.id) { mutableStateOf<List<AnixRelease>>(emptyList()) }
    var releaseCollections by rememberInScreen("releaseCollections", release.id) { mutableStateOf<List<CollectionItem>>(emptyList()) }
    val streamResolver = remember { StreamResolver(apiClient) }
    val scrollState = rememberInScreen("scroll") { androidx.compose.foundation.ScrollState(0) }

    var fullRelease by rememberInScreen("fullRelease") { mutableStateOf(release) }
    var voiceovers by rememberInScreen("voiceovers") { mutableStateOf<List<VoiceoverType>>(emptyList()) }
    var selectedVoiceover by rememberInScreen("selectedVoiceover") { mutableStateOf<VoiceoverType?>(null) }
    var sources by rememberInScreen("sources") { mutableStateOf<List<VoiceoverSource>>(emptyList()) }
    var selectedSource by rememberInScreen("selectedSource") { mutableStateOf<VoiceoverSource?>(null) }
    var episodes by rememberInScreen("episodes") { mutableStateOf<List<EpisodeItem>>(emptyList()) }
    var currentSourceId by rememberInScreen("currentSourceId") { mutableStateOf<Long?>(null) }

    var isResolvingStream by remember { mutableStateOf(false) }
    var resolvingEpisodeName by remember { mutableStateOf("") }
    var errorMessage by remember { mutableStateOf<String?>(null) }

    var isFavorite by rememberInScreen("isFavorite") { mutableStateOf(release.isFavorite ?: false) }
    var addToCollectionOpen by remember { mutableStateOf(false) }
    var profileListStatus by rememberInScreen("profileListStatus") { mutableStateOf(release.profileListStatus ?: 0) }
    var watchedPositions by rememberInScreen("watchedPositions") { mutableStateOf<Set<Int>>(emptySet()) }
    var isListMenuExpanded by remember { mutableStateOf(false) }
    var isDescriptionExpanded by rememberInScreen("isDescriptionExpanded") { mutableStateOf(false) }

    var comments by rememberInScreen("comments") { mutableStateOf<List<ReleaseComment>>(emptyList()) }
    var commentText by rememberInScreen("commentText") { mutableStateOf("") }
    var commentsVersion by rememberInScreen("commentsVersion") { mutableStateOf(0) }
    var showCommentsSection by rememberInScreen("showCommentsSection") { mutableStateOf(true) }

    LaunchedEffect(release.id) {
        if (SessionManager.currentSession != null) {
            apiClient.getWatchedEpisodes(release.id).toSet().let { if (it.isNotEmpty()) watchedPositions = it }
        }
    }
    LaunchedInScreen("load", release.id, api = apiClient) {
        val details = apiClient.getReleaseDetails(release.id)
        if (details != null) {
            fullRelease = details
            details.isFavorite?.let { isFavorite = it }
            details.profileListStatus?.let { profileListStatus = it }
        }
        val types = apiClient.getVoiceoverTypes(release.id)
        voiceovers = types
        if (types.isNotEmpty()) {
            val last = if (AppSettings.data.rememberTypeSource) AppSettings.lastTypeSource(release.id) else null
            selectedVoiceover = types.firstOrNull { it.id == last?.first } ?: types.first()
        }
        fullRelease.related?.takeIf { it.id > 0 }?.let { related = apiClient.getRelated(it.id) }
        releaseCollections = apiClient.getReleaseCollections(release.id, 0)
    }

    LaunchedInScreen("voiceover", selectedVoiceover, api = apiClient) {
        val voice = selectedVoiceover ?: return@LaunchedInScreen
        val loadedSources = apiClient.getSources(release.id, voice.id)
        sources = loadedSources
        val last = if (AppSettings.data.rememberTypeSource) AppSettings.lastTypeSource(release.id) else null
        val preferredSource = loadedSources.find { last != null && last.first == voice.id && it.id == last.second }
            ?: loadedSources.find { it.name.contains("Kodik", ignoreCase = true) }
            ?: loadedSources.firstOrNull()
        selectedSource = preferredSource
        if (preferredSource != null) {
            currentSourceId = preferredSource.id
            episodes = apiClient.getEpisodes(release.id, voice.id, preferredSource.id)
        } else {
            currentSourceId = null
            episodes = emptyList()
        }
    }

    LaunchedInScreen("source", selectedSource, api = apiClient) {
        val voice = selectedVoiceover ?: return@LaunchedInScreen
        val src = selectedSource ?: return@LaunchedInScreen
        if (src.id != currentSourceId) {
            currentSourceId = src.id
            episodes = emptyList()
            episodes = apiClient.getEpisodes(release.id, voice.id, src.id)
        }
    }

    fun downloadEpisode(episode: EpisodeItem) {
        val sourceId = currentSourceId ?: return
        DownloadManager.enqueue(
            releaseId = release.id,
            releaseTitle = fullRelease.displayTitle,
            releaseImage = fullRelease.image ?: release.image,
            typeId = selectedVoiceover?.id ?: 0,
            typeName = selectedVoiceover?.name ?: "Озвучка",
            sourceId = sourceId,
            sourceName = selectedSource?.name ?: "",
            position = episode.position,
            episodeName = episode.name,
            quality = AppSettings.data.downloadQuality.ifBlank { AppSettings.data.defaultQuality }
        )
    }

    fun playEpisode(episode: EpisodeItem) {
        val sourceId = currentSourceId ?: return
        selectedVoiceover?.let { AppSettings.saveTypeSource(release.id, it.id, sourceId) }
        DownloadManager.localStream(release.id, sourceId, episode.position)?.let { local ->
            if (SessionManager.currentSession != null) watchedPositions = watchedPositions + episode.position
            onPlayStream(local, episodes, selectedVoiceover, sourceId)
            return
        }
        scope.launch {
            isResolvingStream = true
            resolvingEpisodeName = episode.name
            errorMessage = null

            val resolved = try {
                streamResolver.resolveStream(
                    releaseId = release.id,
                    sourceId = sourceId,
                    position = episode.position,
                    voiceoverName = selectedVoiceover?.name ?: "Озвучка",
                    episodeName = episode.name
                )
            } catch (e: Exception) {
                errorMessage = "${episode.name}: ${e.message ?: "не удалось извлечь видеопоток"}"
                null
            }
            isResolvingStream = false

            if (resolved != null) {
                if (SessionManager.currentSession != null) {
                    watchedPositions = watchedPositions + episode.position
                }
                onPlayStream(resolved, episodes, selectedVoiceover, sourceId)
            }
        }
    }

    val listStatuses = listOf(
        0 to "Добавить в список",
        1 to "Смотрю",
        2 to "В планах",
        3 to "Просмотрено",
        4 to "Отложено",
        5 to "Брошено"
    )
    val currentStatusName = listStatuses.firstOrNull { it.first == profileListStatus }?.second ?: "Добавить в список"

    val (statusTileBg, statusTileIconTint) = when (profileListStatus) {
        1 -> AnixStatusWatchingBg to AnixStatusWatchingIcon
        2 -> AnixStatusPlanBg to AnixStatusPlanIcon
        3 -> AnixStatusCompletedBg to AnixStatusCompletedIcon
        4 -> AnixStatusHoldOnBg to AnixStatusHoldOnIcon
        5 -> AnixStatusDroppedBg to AnixStatusDroppedIcon
        else -> AnixTileDefaultBg to AnixTileDefaultIcon
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(AnixDarkBackground)
            .verticalScroll(scrollState)
            .padding(horizontal = 32.dp, vertical = 20.dp)
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            IconButton(
                onClick = onBack,
                modifier = Modifier
                    .size(40.dp)
                    .clip(CircleShape)
                    .background(AnixTileDefaultBg)
            ) {
                Icon(
                    imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                    contentDescription = "Назад",
                    tint = Color.White,
                    modifier = Modifier.size(20.dp)
                )
            }
            Spacer(modifier = Modifier.width(12.dp))
            Text(
                text = "Назад к каталогу",
                color = AnixTextSecondary,
                fontSize = 14.sp,
                modifier = Modifier.clickable { onBack() }
            )
        }

        Spacer(modifier = Modifier.height(20.dp))

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.Top
        ) {
            Column(modifier = Modifier.weight(1f).padding(end = 32.dp)) {
                Text(
                    text = fullRelease.displayTitle,
                    fontFamily = anixartDisplayFontFamily(),
                    fontSize = 30.sp,
                    fontWeight = FontWeight.Bold,
                    color = Color.White,
                    lineHeight = 36.sp,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )

                if (!fullRelease.titleOriginal.isNullOrBlank()) {
                    Spacer(modifier = Modifier.height(4.dp))
                    Text(
                        text = fullRelease.titleOriginal!!,
                        color = AnixTextSecondary,
                        fontSize = 14.sp,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }

                Spacer(modifier = Modifier.height(14.dp))

                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    modifier = Modifier.horizontalScroll(rememberScrollState())
                ) {
                    if (fullRelease.grade != null && fullRelease.grade!! > 0.0) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(Icons.Default.Star, null, tint = Color(0xFFF2C46D), modifier = Modifier.size(18.dp))
                            Spacer(modifier = Modifier.width(4.dp))
                            Text(
                                text = fullRelease.displayRating,
                                color = Color.White,
                                fontSize = 15.sp,
                                fontWeight = FontWeight.Bold
                            )
                            fullRelease.voteCount?.let { votes ->
                                if (votes > 0) {
                                    Text(
                                        text = " ($votes)",
                                        color = AnixTextSecondary,
                                        fontSize = 13.sp
                                    )
                                }
                            }
                        }
                        Text("•", color = AnixTextSecondary)
                    }

                    val epText = "${fullRelease.episodesReleased ?: "?"} из ${fullRelease.episodesTotal ?: "?"} эп"
                    Text(epText, color = AnixTextSecondary, fontSize = 14.sp)

                    fullRelease.year?.takeIf { it.isNotBlank() }?.let { y ->
                        Text("•", color = AnixTextSecondary)
                        val seasonLabel = fullRelease.displaySeason?.let { "$it $y" } ?: y
                        Text(seasonLabel, color = AnixTextSecondary, fontSize = 14.sp)
                    }

                    fullRelease.displayAgeRating?.let { age ->
                        Box(
                            modifier = Modifier
                                .clip(RoundedCornerShape(6.dp))
                                .border(1.dp, Color.White.copy(alpha = 0.25f), RoundedCornerShape(6.dp))
                                .padding(horizontal = 6.dp, vertical = 2.dp)
                        ) {
                            Text(age, color = Color.White, fontSize = 11.sp, fontWeight = FontWeight.Bold)
                        }
                    }
                }

                if (!fullRelease.genres.isNullOrBlank()) {
                    Spacer(modifier = Modifier.height(12.dp))
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        fullRelease.genres!!.split(",").map { it.trim() }.filter { it.isNotEmpty() }.forEach { genre ->
                            Box(
                                modifier = Modifier
                                    .clip(RoundedCornerShape(12.dp))
                                    .border(1.dp, Color.White.copy(alpha = 0.16f), RoundedCornerShape(12.dp))
                                    .padding(horizontal = 10.dp, vertical = 4.dp)
                            ) {
                                Text(genre, color = Color(0xFFD0D0DC), fontSize = 12.sp)
                            }
                        }
                    }
                }

                if (!fullRelease.description.isNullOrBlank()) {
                    Spacer(modifier = Modifier.height(14.dp))
                    Text(
                        text = fullRelease.description!!,
                        color = Color(0xFFDCDCE6),
                        fontSize = 14.sp,
                        lineHeight = 20.sp,
                        maxLines = if (isDescriptionExpanded) Int.MAX_VALUE else 3,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier
                            .clip(RoundedCornerShape(8.dp))
                            .clickable { isDescriptionExpanded = !isDescriptionExpanded }
                            .padding(vertical = 2.dp)
                    )
                }

                Spacer(modifier = Modifier.height(22.dp))

                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    modifier = Modifier.height(48.dp)
                ) {
                    val targetEpisode = episodes.firstOrNull { it.position !in watchedPositions } ?: episodes.firstOrNull()
                    Box(
                        modifier = Modifier
                            .fillMaxHeight()
                            .clip(RoundedCornerShape(24.dp))
                            .background(if (targetEpisode != null) Color(0xFFF0F0F5) else AnixTileDefaultBg)
                            .clickable(enabled = targetEpisode != null && !isResolvingStream) {
                                targetEpisode?.let { playEpisode(it) }
                            }
                            .padding(horizontal = 22.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            if (isResolvingStream) {
                                CircularProgressIndicator(
                                    color = Color(0xFF121212),
                                    modifier = Modifier.size(18.dp),
                                    strokeWidth = 2.dp
                                )
                                Spacer(modifier = Modifier.width(8.dp))
                                Text(
                                    text = "Загрузка...",
                                    color = Color(0xFF121212),
                                    fontSize = 14.sp,
                                    fontWeight = FontWeight.SemiBold
                                )
                            } else {
                                Icon(
                                    imageVector = Icons.Default.PlayArrow,
                                    contentDescription = null,
                                    tint = if (targetEpisode != null) Color(0xFF121212) else AnixTextSecondary,
                                    modifier = Modifier.size(22.dp)
                                )
                                Spacer(modifier = Modifier.width(6.dp))
                                Text(
                                    text = if (watchedPositions.isNotEmpty() && targetEpisode != null) {
                                        "Смотреть ${targetEpisode.position} эп"
                                    } else {
                                        "Смотреть"
                                    },
                                    color = if (targetEpisode != null) Color(0xFF121212) else AnixTextSecondary,
                                    fontSize = 14.sp,
                                    fontWeight = FontWeight.SemiBold
                                )
                            }
                        }
                    }

                    Box {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier
                                .fillMaxHeight()
                                .clip(RoundedCornerShape(14.dp))
                                .background(statusTileBg)
                                .clickable {
                                    if (SessionManager.currentSession == null) {
                                        onRequireAuth()
                                    } else {
                                        isListMenuExpanded = true
                                    }
                                }
                                .padding(horizontal = 16.dp)
                        ) {
                            Icon(
                                imageVector = if (profileListStatus == 0) Icons.Default.Add else Icons.Default.Check,
                                contentDescription = null,
                                tint = statusTileIconTint,
                                modifier = Modifier.size(20.dp)
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(
                                text = currentStatusName,
                                color = if (profileListStatus == 0) Color.White else statusTileIconTint,
                                fontSize = 13.sp,
                                fontWeight = FontWeight.Medium
                            )
                        }

                        DropdownMenu(
                            expanded = isListMenuExpanded,
                            onDismissRequest = { isListMenuExpanded = false },
                            modifier = Modifier.background(AnixSurfaceElevated)
                        ) {
                            listStatuses.forEach { (statusId, statusTitle) ->
                                DropdownMenuItem(
                                    text = {
                                        Text(
                                            text = if (statusId == 0) "Убрать из списка" else statusTitle,
                                            color = if (statusId == profileListStatus) AnixLavender else Color.White
                                        )
                                    },
                                    onClick = {
                                        isListMenuExpanded = false
                                        scope.launch {
                                            val prevStatus = profileListStatus
                                            if (statusId == 0 && prevStatus != 0) {
                                                if (apiClient.deleteFromProfileList(prevStatus, release.id)) {
                                                    profileListStatus = 0
                                                }
                                            } else if (statusId != 0) {
                                                if (apiClient.addToProfileList(statusId, release.id)) {
                                                    profileListStatus = statusId
                                                }
                                            }
                                        }
                                    }
                                )
                            }
                        }
                    }

                    Box(
                        modifier = Modifier
                            .size(48.dp)
                            .clip(RoundedCornerShape(14.dp))
                            .background(if (isFavorite) AnixFavoriteActiveBg else AnixTileDefaultBg)
                            .clickable {
                                if (SessionManager.currentSession == null) {
                                    onRequireAuth()
                                } else {
                                    scope.launch {
                                        val success = if (isFavorite) {
                                            apiClient.deleteFromFavorites(release.id)
                                        } else {
                                            apiClient.addToFavorites(release.id)
                                        }
                                        if (success) isFavorite = !isFavorite
                                    }
                                }
                            },
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = if (isFavorite) Icons.Default.Favorite else Icons.Outlined.FavoriteBorder,
                            contentDescription = "Избранное",
                            tint = if (isFavorite) AnixFavoriteActiveIcon else AnixTileDefaultIcon,
                            modifier = Modifier.size(22.dp)
                        )
                    }

                    Box(
                        modifier = Modifier
                            .size(48.dp)
                            .clip(RoundedCornerShape(14.dp))
                            .background(if (showCommentsSection) AnixActiveIndicator else AnixTileDefaultBg)
                            .clickable { showCommentsSection = !showCommentsSection },
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.ChatBubbleOutline,
                            contentDescription = "Комментарии",
                            tint = if (showCommentsSection) AnixLavender else AnixTileDefaultIcon,
                            modifier = Modifier.size(20.dp)
                        )
                    }

                    Box(
                        modifier = Modifier
                            .size(48.dp)
                            .clip(RoundedCornerShape(14.dp))
                            .background(AnixTileDefaultBg)
                            .clickable { if (SessionManager.currentSession == null) onRequireAuth() else addToCollectionOpen = true },
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = Icons.Default.PlaylistAdd,
                            contentDescription = "В коллекцию",
                            tint = AnixTileDefaultIcon,
                            modifier = Modifier.size(22.dp)
                        )
                    }
                }
            }

            Box(
                modifier = Modifier
                    .width(230.dp)
                    .height(330.dp)
                    .clip(RoundedCornerShape(16.dp))
                    .background(AnixSurface)
                    .border(1.dp, Color.White.copy(alpha = 0.08f), RoundedCornerShape(16.dp))
            ) {
                val imageUrl = fullRelease.image ?: fullRelease.poster
                if (imageUrl != null) {
                    AsyncImage(
                        model = imageUrl,
                        contentDescription = fullRelease.displayTitle,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier.fillMaxSize()
                    )
                }
            }
        }

        if (errorMessage != null) {
            Spacer(modifier = Modifier.height(14.dp))
            Text(errorMessage!!, color = Color(0xFFF2A7A5), fontSize = 13.sp)
        }

        Spacer(modifier = Modifier.height(28.dp))

        if (voiceovers.isNotEmpty()) {
            Text(
                text = "Озвучка и серии",
                color = Color.White,
                fontSize = 18.sp,
                fontWeight = FontWeight.SemiBold
            )
            Spacer(modifier = Modifier.height(12.dp))

            Row(
                modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                voiceovers.forEach { voice ->
                    val isSelected = voice.id == selectedVoiceover?.id
                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(14.dp))
                            .background(if (isSelected) AnixActiveIndicator else AnixSurfaceElevated)
                            .clickable { selectedVoiceover = voice }
                            .padding(horizontal = 14.dp, vertical = 8.dp)
                    ) {
                        Text(
                            text = "${voice.name} (${voice.episodesCount})",
                            color = if (isSelected) AnixLavender else Color.White,
                            fontSize = 13.sp,
                            fontWeight = if (isSelected) FontWeight.SemiBold else FontWeight.Normal
                        )
                    }
                }
            }

            if (sources.isNotEmpty()) {
                Spacer(modifier = Modifier.height(10.dp))
                Row(
                    modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text("Плеер:", color = AnixTextSecondary, fontSize = 12.sp)
                    sources.forEach { src ->
                        val active = src.id == selectedSource?.id
                        Box(
                            modifier = Modifier
                                .clip(RoundedCornerShape(10.dp))
                                .background(if (active) AnixActiveIndicator else AnixSurface)
                                .border(1.dp, if (active) AnixLavender.copy(alpha = 0.5f) else Color.White.copy(alpha = 0.08f), RoundedCornerShape(10.dp))
                                .clickable { selectedSource = src }
                                .padding(horizontal = 12.dp, vertical = 5.dp)
                        ) {
                            Text(
                                text = src.name,
                                color = if (active) AnixLavender else AnixTextSecondary,
                                fontSize = 12.sp,
                                fontWeight = if (active) FontWeight.SemiBold else FontWeight.Normal
                            )
                        }
                    }
                }
            }

            Spacer(modifier = Modifier.height(16.dp))

            if (episodes.isNotEmpty() && currentSourceId != null) {
                val srcId = currentSourceId!!
                val notQueued = episodes.filter { DownloadManager.find(release.id, srcId, it.position) == null }
                Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth().padding(bottom = 8.dp)) {
                    val have = episodes.size - notQueued.size
                    if (have > 0) Text("Загружено или в очереди: $have из ${episodes.size}", color = AnixTextSecondary, fontSize = 12.sp)
                    Spacer(Modifier.weight(1f))
                    if (notQueued.isNotEmpty()) {
                        TextButton(onClick = { notQueued.forEach { downloadEpisode(it) } }) {
                            Icon(Icons.Default.Download, null, tint = AnixLavender, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(6.dp))
                            Text(if (notQueued.size == episodes.size) "Скачать все серии" else "Скачать остальные (${notQueued.size})", color = AnixLavender, fontSize = 13.sp)
                        }
                    }
                }
            }

            if (episodes.isEmpty()) {
                Box(modifier = Modifier.fillMaxWidth().padding(24.dp), contentAlignment = Alignment.Center) {
                    CircularProgressIndicator(color = AnixLavender, modifier = Modifier.size(28.dp))
                }
            } else {
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    episodes.forEach { episode ->
                        val isWatched = episode.position in watchedPositions
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier
                                .clip(RoundedCornerShape(12.dp))
                                .background(if (isWatched) Color(0xFF1F2B21) else AnixSurfaceElevated)
                                .border(
                                    1.dp,
                                    if (isWatched) AnixStatusWatchingBadge else Color.White.copy(alpha = 0.06f),
                                    RoundedCornerShape(12.dp)
                                )
                                .clickable { playEpisode(episode) }
                                .padding(horizontal = 16.dp, vertical = 10.dp)
                        ) {
                            Icon(
                                imageVector = if (isWatched) Icons.Default.CheckCircle else Icons.Default.PlayArrow,
                                contentDescription = null,
                                tint = if (isWatched) AnixStatusWatchingIcon else AnixLavender,
                                modifier = Modifier.size(16.dp)
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(
                                text = episode.name,
                                color = if (isWatched) AnixStatusWatchingIcon else Color.White,
                                fontSize = 13.sp,
                                fontWeight = FontWeight.Medium
                            )
                            currentSourceId?.let { srcId ->
                                Spacer(modifier = Modifier.width(8.dp))
                                EpisodeDownloadButton(DownloadManager.find(release.id, srcId, episode.position)) { downloadEpisode(episode) }
                            }
                        }
                    }
                }
            }
        }

        if (related.isNotEmpty()) {
            Spacer(modifier = Modifier.height(32.dp))
            Text(
                "Связанные релизы" + (fullRelease.related?.nameRu?.takeIf { it.isNotBlank() }?.let { " • $it" } ?: ""),
                color = Color.White, fontSize = 18.sp, fontWeight = FontWeight.SemiBold
            )
            Spacer(modifier = Modifier.height(12.dp))
            androidx.compose.foundation.lazy.LazyRow(horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                items(related.size) { i ->
                    val r = related[i]
                    Box(modifier = Modifier.width(140.dp)) {
                        com.anixart.desktop.ui.components.AnimeCard(release = r, onClick = { if (r.id != release.id) onReleaseClick(r) })
                        if (r.id == release.id) {
                            Box(
                                Modifier.align(Alignment.TopStart).padding(6.dp).clip(RoundedCornerShape(6.dp))
                                    .background(AnixActiveIndicator).padding(horizontal = 6.dp, vertical = 2.dp)
                            ) { Text("Текущий", color = AnixLavender, fontSize = 10.sp) }
                        }
                    }
                }
            }
        }

        Spacer(modifier = Modifier.height(32.dp))
        com.anixart.desktop.ui.components.ReleaseRatingsSection(
            release = fullRelease,
            apiClient = apiClient,
            onVoteChanged = { fullRelease = fullRelease.copy(yourVote = it) },
            onCommentSent = { commentsVersion++ },
            onRequireAuth = onRequireAuth
        )

        if (releaseCollections.isNotEmpty()) {
            Spacer(modifier = Modifier.height(32.dp))
            Text("В коллекциях", color = Color.White, fontSize = 18.sp, fontWeight = FontWeight.SemiBold)
            Spacer(modifier = Modifier.height(12.dp))
            androidx.compose.foundation.lazy.LazyRow(horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                items(releaseCollections.size) { i ->
                    com.anixart.desktop.ui.components.CollectionCard(
                        collection = releaseCollections[i],
                        onClick = { onCollectionClick(releaseCollections[i]) },
                        modifier = Modifier.width(280.dp)
                    )
                }
            }
        }

        if (showCommentsSection) {
            Spacer(modifier = Modifier.height(32.dp))
            com.anixart.desktop.ui.components.CommentsSection(
                backend = remember(release.id) { com.anixart.desktop.ui.components.releaseCommentBackend(apiClient, release.id) },
                key = "${release.id}#$commentsVersion",
                onProfileClick = onProfileClick,
                onRequireAuth = onRequireAuth
            )
        }
    }
    if (addToCollectionOpen) {
        com.anixart.desktop.ui.components.AddToCollectionDialog(apiClient, fullRelease, onDismiss = { addToCollectionOpen = false })
    }
}

@Composable
private fun EpisodeDownloadButton(task: EpisodeDownload?, onDownload: () -> Unit) {
    Box(
        modifier = Modifier.size(24.dp).clip(androidx.compose.foundation.shape.CircleShape).clickable {
            when (task?.status) {
                null -> onDownload()
                DownloadStatus.DOWNLOADING, DownloadStatus.QUEUED -> DownloadManager.pause(task.id)
                DownloadStatus.PAUSED, DownloadStatus.FAILED -> DownloadManager.resume(task.id)
                DownloadStatus.COMPLETED -> {}
            }
        },
        contentAlignment = Alignment.Center
    ) {
        when (task?.status) {
            null -> Icon(Icons.Default.Download, "Скачать", tint = AnixTextSecondary, modifier = Modifier.size(16.dp))
            DownloadStatus.COMPLETED -> Icon(Icons.Default.DownloadDone, "Скачано", tint = AnixStatusWatchingIcon, modifier = Modifier.size(16.dp))
            DownloadStatus.DOWNLOADING -> CircularProgressIndicator(
                progress = { task.progress }, color = AnixLavender, trackColor = AnixActiveIndicator,
                strokeWidth = 2.dp, modifier = Modifier.size(16.dp)
            )
            DownloadStatus.QUEUED -> Icon(Icons.Default.Schedule, "В очереди", tint = AnixTextSecondary, modifier = Modifier.size(15.dp))
            DownloadStatus.PAUSED -> Icon(Icons.Default.Pause, "Пауза", tint = AnixTextSecondary, modifier = Modifier.size(15.dp))
            DownloadStatus.FAILED -> Icon(Icons.Default.ErrorOutline, task.error ?: "Ошибка", tint = AnixStatusDroppedIcon, modifier = Modifier.size(15.dp))
        }
    }
}
