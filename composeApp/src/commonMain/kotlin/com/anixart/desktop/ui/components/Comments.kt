package com.anixart.desktop.ui.components

import com.anixart.desktop.ui.rememberInScreen
import com.anixart.desktop.ui.LaunchedInScreen
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.ThumbDown
import androidx.compose.material.icons.filled.ThumbUp
import androidx.compose.material.icons.outlined.ThumbDown
import androidx.compose.material.icons.outlined.ThumbUp
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.blur
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil3.compose.AsyncImage
import com.anixart.desktop.data.api.AnixartApiClient
import com.anixart.desktop.data.model.CommentFocus
import com.anixart.desktop.data.model.CommentKind
import com.anixart.desktop.data.model.CommentProfile
import com.anixart.desktop.data.model.ReleaseComment
import com.anixart.desktop.data.model.Voter
import com.anixart.desktop.data.session.SessionManager
import com.anixart.desktop.ui.theme.*
import kotlinx.coroutines.launch
import java.text.SimpleDateFormat
import java.util.Date

private val ruLocale = java.util.Locale("ru")

fun formatRelativeTime(timestampSec: Long): String {
    if (timestampSec <= 0) return ""
    val diff = System.currentTimeMillis() / 1000 - timestampSec
    val zone = java.time.ZoneId.systemDefault()
    val at = java.time.Instant.ofEpochSecond(timestampSec).atZone(zone)
    val today = java.time.LocalDate.now(zone)
    fun f(pattern: String) = at.format(java.time.format.DateTimeFormatter.ofPattern(pattern, ruLocale))
    return when {
        diff < 5 -> "только что"
        diff < 60 -> "$diff сек назад"
        diff < 3600 -> "${diff / 60} мин назад"
        diff < 4 * 3600 -> "${diff / 3600} ч назад"
        at.toLocalDate() == today -> "сегодня в ${f("HH:mm")}"
        at.toLocalDate() == today.minusDays(1) -> "вчера в ${f("HH:mm")}"
        at.year == today.year -> "${f("d MMM")} в ${f("HH:mm")}"
        else -> "${f("d MMM yyyy")} в ${f("HH:mm")}"
    }
}

@Composable
fun Avatar(profile: CommentProfile?, size: Int = 34, onClick: (() -> Unit)? = null) {
    Box(
        modifier = Modifier
            .size(size.dp)
            .clip(CircleShape)
            .background(AnixActiveIndicator)
            .then(if (onClick != null) Modifier.clickable(onClick = onClick) else Modifier),
        contentAlignment = Alignment.Center
    ) {
        val av = profile?.avatar
        if (!av.isNullOrBlank()) {
            AsyncImage(model = av, contentDescription = null, contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize())
        } else {
            Text((profile?.login ?: "?").take(1).uppercase(), color = AnixLavender, fontSize = (size / 2.6).sp, fontWeight = FontWeight.Bold)
        }
    }
}

interface CommentBackend {
    suspend fun load(page: Int, sort: Int): List<ReleaseComment>
    suspend fun replies(commentId: Long): List<ReleaseComment>
    suspend fun comment(commentId: Long): ReleaseComment?
    suspend fun add(text: String, spoiler: Boolean, parent: ReleaseComment?): Int?
    suspend fun vote(commentId: Long, vote: Int): Boolean
    suspend fun delete(commentId: Long): Boolean
    suspend fun votes(commentId: Long, page: Int, sort: Int): List<Voter>
}

fun releaseCommentBackend(api: AnixartApiClient, releaseId: Long): CommentBackend = object : CommentBackend {
    override suspend fun load(page: Int, sort: Int) = api.getReleaseComments(releaseId, page, sort)
    override suspend fun replies(commentId: Long) = api.getCommentReplies(commentId)
    override suspend fun comment(commentId: Long) = api.getComment(CommentKind.RELEASE, commentId)
    override suspend fun add(text: String, spoiler: Boolean, parent: ReleaseComment?) = api.addReleaseComment(releaseId, text, spoiler, parent)
    override suspend fun vote(commentId: Long, vote: Int) = api.voteComment(commentId, vote)
    override suspend fun delete(commentId: Long) =
        api.deleteComment(commentId).also { if (it) DeletedComments.add(CommentKind.RELEASE, commentId) }
    override suspend fun votes(commentId: Long, page: Int, sort: Int) = api.getReleaseCommentVotes(commentId, page, sort)
}

fun articleCommentBackend(api: AnixartApiClient, articleId: Long): CommentBackend = object : CommentBackend {
    override suspend fun load(page: Int, sort: Int) = api.getArticleComments(articleId, page, sort)
    override suspend fun replies(commentId: Long) = api.getArticleCommentReplies(commentId)
    override suspend fun comment(commentId: Long) = api.getComment(CommentKind.ARTICLE, commentId)
    override suspend fun add(text: String, spoiler: Boolean, parent: ReleaseComment?) = api.addArticleComment(articleId, text, spoiler, parent)
    override suspend fun vote(commentId: Long, vote: Int) = api.voteArticleComment(commentId, vote)
    override suspend fun delete(commentId: Long) =
        api.deleteArticleComment(commentId).also { if (it) DeletedComments.add(CommentKind.ARTICLE, commentId) }
    override suspend fun votes(commentId: Long, page: Int, sort: Int) = api.getArticleCommentVotes(commentId, page, sort)
}

fun collectionCommentBackend(api: AnixartApiClient, collectionId: Long): CommentBackend = object : CommentBackend {
    override suspend fun load(page: Int, sort: Int) = api.getCollectionComments(collectionId, page, sort)
    override suspend fun replies(commentId: Long) = api.getCollectionCommentReplies(commentId)
    override suspend fun comment(commentId: Long) = api.getComment(CommentKind.COLLECTION, commentId)
    override suspend fun add(text: String, spoiler: Boolean, parent: ReleaseComment?) = api.addCollectionComment(collectionId, text, spoiler, parent)
    override suspend fun vote(commentId: Long, vote: Int) = api.voteCollectionComment(commentId, vote)
    override suspend fun delete(commentId: Long) =
        api.deleteCollectionComment(commentId).also { if (it) DeletedComments.add(CommentKind.COLLECTION, commentId) }
    override suspend fun votes(commentId: Long, page: Int, sort: Int) = api.getCollectionCommentVotes(commentId, page, sort)
}

@Composable
fun CommentItem(
    comment: ReleaseComment,
    apiClient: AnixartApiClient,
    onProfileClick: (Long) -> Unit,
    onReply: ((ReleaseComment) -> Unit)?,
    onShowReplies: ((ReleaseComment) -> Unit)?,
    onDeleted: (ReleaseComment) -> Unit,
    onRequireAuth: () -> Unit,
    subtitle: String? = null
) = CommentItem(comment, releaseCommentBackend(apiClient, 0), onProfileClick, onReply, onShowReplies, onDeleted, onRequireAuth, subtitle)

@Composable
fun CommentItem(
    comment: ReleaseComment,
    backend: CommentBackend,
    onProfileClick: (Long) -> Unit,
    onReply: ((ReleaseComment) -> Unit)?,
    onShowReplies: ((ReleaseComment) -> Unit)?,
    onDeleted: (ReleaseComment) -> Unit,
    onRequireAuth: () -> Unit,
    subtitle: String? = null
) {
    val scope = rememberCoroutineScope()
    var vote by remember(comment.id) { mutableStateOf(comment.vote) }
    var likes by remember(comment.id) { mutableStateOf(comment.likesCount) }
    var spoilerRevealed by remember(comment.id) { mutableStateOf(!comment.isSpoiler) }
    var showVoters by remember(comment.id) { mutableStateOf(false) }
    val myId = SessionManager.currentSession?.profileId
    val isMine = myId != null && comment.profile?.id == myId

    fun doVote(target: Int) {
        if (SessionManager.currentSession == null) { onRequireAuth(); return }
        val old = vote
        val oldLikes = likes
        val newVote = if (old == target) 0 else target
        likes += (if (newVote == 2) 1 else 0) - (if (old == 2) 1 else 0)
        vote = newVote
        scope.launch {
            if (!backend.vote(comment.id, target)) {
                vote = old
                likes = oldLikes
            }
        }
    }

    if (showVoters) {
        VotersDialog(
            title = "Оценки комментария",
            withSort = true,
            load = { page, sort -> backend.votes(comment.id, page, sort) },
            onProfileClick = { showVoters = false; onProfileClick(it) },
            onDismiss = { showVoters = false }
        )
    }

    Row(modifier = Modifier.fillMaxWidth().padding(vertical = 8.dp), verticalAlignment = Alignment.Top) {
        Avatar(comment.profile, onClick = comment.profile?.let { p -> { onProfileClick(p.id) } })
        Spacer(modifier = Modifier.width(12.dp))
        Column(modifier = Modifier.weight(1f)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    text = comment.profile?.login ?: "Аноним",
                    color = Color.White,
                    fontSize = 13.sp,
                    fontWeight = FontWeight.SemiBold,
                    modifier = Modifier.clickable(enabled = comment.profile != null) { comment.profile?.let { onProfileClick(it.id) } }
                )
                Spacer(modifier = Modifier.width(8.dp))
                Text(
                    listOfNotNull(
                        formatRelativeTime(comment.timestamp).ifEmpty { null },
                        comment.postedAtEpisode?.takeIf { it > 0 }?.let { "$it серия" },
                        if (comment.isEdited) "изменён" else null
                    ).joinToString(" • "),
                    color = AnixTextSecondary, fontSize = 11.sp
                )
            }
            subtitle?.let {
                Text(it, color = AnixLavender, fontSize = 11.sp, maxLines = 1)
            }
            Spacer(modifier = Modifier.height(3.dp))
            if (comment.isDeleted) {
                Text("Комментарий удалён", color = AnixTextSecondary, fontSize = 14.sp)
            } else if (!spoilerRevealed) {
                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(8.dp))
                        .background(AnixSurfaceElevated)
                        .clickable { spoilerRevealed = true }
                        .padding(horizontal = 10.dp, vertical = 6.dp)
                ) {
                    Text(comment.message, color = Color(0xFFD8D8E2), fontSize = 14.sp, modifier = Modifier.blur(6.dp))
                    Text("Спойлер — нажмите, чтобы показать", color = AnixLavender, fontSize = 12.sp, modifier = Modifier.align(Alignment.Center))
                }
            } else {
                Text(comment.message, color = Color(0xFFD8D8E2), fontSize = 14.sp, lineHeight = 19.sp)
            }
            Spacer(modifier = Modifier.height(4.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                IconButton(onClick = { doVote(2) }, modifier = Modifier.size(28.dp)) {
                    Icon(
                        if (vote == 2) Icons.Filled.ThumbUp else Icons.Outlined.ThumbUp, "Нравится",
                        tint = if (vote == 2) AnixLavender else AnixTextSecondary, modifier = Modifier.size(16.dp)
                    )
                }
                Text(
                    "$likes",
                    color = if (likes > 0) Color(0xFF8BD18F) else if (likes < 0) Color(0xFFF2A7A5) else AnixTextSecondary,
                    fontSize = 12.sp,
                    modifier = Modifier.clip(RoundedCornerShape(6.dp))
                        .clickable(enabled = comment.voteCount > 0 || vote != 0) { showVoters = true }
                        .padding(horizontal = 4.dp, vertical = 2.dp)
                )
                IconButton(onClick = { doVote(1) }, modifier = Modifier.size(28.dp)) {
                    Icon(
                        if (vote == 1) Icons.Filled.ThumbDown else Icons.Outlined.ThumbDown, "Не нравится",
                        tint = if (vote == 1) AnixLavender else AnixTextSecondary, modifier = Modifier.size(16.dp)
                    )
                }
                if (onReply != null && !comment.isDeleted) {
                    TextButton(onClick = {
                        if (SessionManager.currentSession == null) onRequireAuth() else onReply(comment)
                    }, contentPadding = PaddingValues(horizontal = 8.dp)) {
                        Text("Ответить", color = AnixTextSecondary, fontSize = 12.sp)
                    }
                }
                if (onShowReplies != null && comment.replyCount > 0) {
                    TextButton(onClick = { onShowReplies(comment) }, contentPadding = PaddingValues(horizontal = 8.dp)) {
                        Text("Ответы (${comment.replyCount})", color = AnixLavender, fontSize = 12.sp)
                    }
                }
                Spacer(modifier = Modifier.weight(1f))
                if (isMine && !comment.isDeleted) {
                    IconButton(onClick = {
                        scope.launch { if (backend.delete(comment.id)) onDeleted(comment) }
                    }, modifier = Modifier.size(28.dp)) {
                        Icon(Icons.Default.DeleteOutline, "Удалить", tint = AnixTextSecondary, modifier = Modifier.size(16.dp))
                    }
                }
            }
        }
    }
}

internal fun commentError(code: Int?): String? = when (code) {
    0 -> null
    2 -> "Комментировать нельзя: страница была удалена."
    3 -> "Комментарий, на который вы отвечаете, не найден."
    5 -> "Ваш комментарий слишком короткий. Дайте свободу мысли!"
    6 -> "Ваш комментарий слишком длинный. Краткость – сестра таланта!"
    7 -> "Вы превысили допустимый лимит по комментариям за сутки. Попробуйте оставить комментарий позже."
    8 -> "Пользователь внёс Вас в свой блоклист. Вы не можете отвечать на его комментарии."
    null -> "Не удалось отправить комментарий. Проверьте соединение."
    else -> "Сервер не принял комментарий (код $code)."
}

@Composable
fun CommentInput(
    replyTo: ReleaseComment?,
    onCancelReply: () -> Unit,
    onSend: suspend (text: String, spoiler: Boolean) -> String?,
    onRequireAuth: () -> Unit
) {
    var text by remember { mutableStateOf("") }
    var spoiler by remember { mutableStateOf(false) }
    var sending by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }
    val scope = rememberCoroutineScope()
    val loggedIn = SessionManager.currentSession != null
    Column {
        if (replyTo != null) {
            Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(bottom = 6.dp)) {
                Text("Ответ для ${replyTo.profile?.login ?: "комментария"}", color = AnixLavender, fontSize = 12.sp, modifier = Modifier.weight(1f))
                IconButton(onClick = onCancelReply, modifier = Modifier.size(24.dp)) {
                    Icon(Icons.Default.Close, "Отмена", tint = AnixTextSecondary, modifier = Modifier.size(16.dp))
                }
            }
        }
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp)).background(AnixSurfaceElevated).padding(horizontal = 12.dp, vertical = 4.dp)
        ) {
            TextField(
                value = text,
                onValueChange = { if (it.length <= 1000) text = it },
                placeholder = {
                    Text(if (loggedIn) "Написать комментарий..." else "Войдите, чтобы оставить комментарий", color = AnixTextSecondary, fontSize = 14.sp)
                },
                colors = TextFieldDefaults.colors(
                    focusedContainerColor = Color.Transparent, unfocusedContainerColor = Color.Transparent,
                    focusedIndicatorColor = Color.Transparent, unfocusedIndicatorColor = Color.Transparent,
                    focusedTextColor = Color.White, unfocusedTextColor = Color.White
                ),
                modifier = Modifier.weight(1f)
            )
            Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.clickable { spoiler = !spoiler }) {
                Checkbox(checked = spoiler, onCheckedChange = { spoiler = it }, colors = CheckboxDefaults.colors(checkedColor = AnixLavender))
                Text("Спойлер", color = AnixTextSecondary, fontSize = 12.sp)
            }
            IconButton(enabled = !sending, onClick = {
                if (!loggedIn) onRequireAuth()
                else if (text.isNotBlank()) {
                    sending = true
                    scope.launch {
                        val sent = text
                        error = onSend(sent.trim(), spoiler)
                        if (error == null && text == sent) { text = ""; spoiler = false }
                        sending = false
                    }
                }
            }) {
                Icon(Icons.AutoMirrored.Filled.Send, "Отправить", tint = if (sending) AnixTextSecondary else AnixLavender)
            }
        }
        error?.let { Text(it, color = Color(0xFFF2A7A5), fontSize = 12.sp, modifier = Modifier.padding(top = 6.dp)) }
    }
}

@Composable
fun CommentsSection(
    backend: CommentBackend,
    key: Any,
    onProfileClick: (Long) -> Unit,
    onRequireAuth: () -> Unit,
    defaultSort: Int = 1
) {
    val scope = rememberCoroutineScope()
    var sort by rememberInScreen("comments.sort", key) { mutableStateOf(defaultSort) }
    var comments by rememberInScreen("comments.comments", key) { mutableStateOf<List<ReleaseComment>>(emptyList()) }
    var page by rememberInScreen("comments.page", key) { mutableStateOf(0) }
    var canLoadMore by rememberInScreen("comments.canLoadMore", key) { mutableStateOf(true) }
    var isLoading by rememberInScreen("comments.isLoading", key) { mutableStateOf(true) }
    var replyTo by remember { mutableStateOf<ReleaseComment?>(null) }
    var repliesFor by remember { mutableStateOf<ReleaseComment?>(null) }

    suspend fun reload() {
        isLoading = true
        page = 0
        comments = backend.load(0, sort)
        canLoadMore = comments.size >= 10
        isLoading = false
    }

    fun changeReplyCount(rootId: Long, delta: Int) {
        comments = comments.map { if (it.id == rootId) it.copy(replyCount = (it.replyCount + delta).coerceAtLeast(0)) else it }
    }

    LaunchedInScreen("comments", key, sort) { reload() }

    Surface(color = AnixSurface, shape = RoundedCornerShape(18.dp), modifier = Modifier.fillMaxWidth()) {
        Column(modifier = Modifier.padding(20.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text("Комментарии", color = Color.White, fontSize = 18.sp, fontWeight = FontWeight.SemiBold, modifier = Modifier.weight(1f))
                listOf(3 to "Популярные", 1 to "Новые", 2 to "Старые").forEach { (s, label) ->
                    val active = sort == s
                    Box(
                        modifier = Modifier.padding(start = 6.dp).clip(RoundedCornerShape(10.dp))
                            .background(if (active) AnixActiveIndicator else AnixSurfaceElevated)
                            .clickable { sort = s }
                            .padding(horizontal = 10.dp, vertical = 5.dp)
                    ) {
                        Text(label, color = if (active) AnixLavender else AnixTextSecondary, fontSize = 12.sp)
                    }
                }
            }
            Spacer(modifier = Modifier.height(14.dp))
            CommentInput(
                replyTo = replyTo,
                onCancelReply = { replyTo = null },
                onSend = { text, spoiler ->
                    val parent = replyTo
                    val error = commentError(backend.add(text, spoiler, parent))
                    if (error == null) {
                        replyTo = null
                        if (parent != null) changeReplyCount(parent.parentCommentId ?: parent.id, 1)
                        else scope.launch { reload() }
                    }
                    error
                },
                onRequireAuth = onRequireAuth
            )
            Spacer(modifier = Modifier.height(12.dp))
            when {
                isLoading -> Box(Modifier.fillMaxWidth().padding(20.dp), contentAlignment = Alignment.Center) {
                    CircularProgressIndicator(color = AnixLavender, modifier = Modifier.size(28.dp))
                }
                comments.isEmpty() -> Text("Комментариев пока нет", color = AnixTextSecondary, fontSize = 14.sp)
                else -> {
                    comments.forEach { c ->
                        CommentItem(
                            comment = c,
                            backend = backend,
                            onProfileClick = onProfileClick,
                            onReply = { replyTo = it },
                            onShowReplies = { repliesFor = it },
                            onDeleted = { d -> comments = comments.filterNot { it.id == d.id } },
                            onRequireAuth = onRequireAuth
                        )
                        HorizontalDivider(color = Color.White.copy(alpha = 0.05f))
                    }
                    if (canLoadMore) {
                        TextButton(onClick = {
                            scope.launch {
                                val next = backend.load(page + 1, sort)
                                page += 1
                                canLoadMore = next.size >= 10
                                comments = comments + next.filter { n -> comments.none { it.id == n.id } }
                            }
                        }, modifier = Modifier.fillMaxWidth()) {
                            Text("Показать ещё", color = AnixLavender)
                        }
                    }
                }
            }
        }
    }

    repliesFor?.let { parent ->
        CommentRepliesDialog(
            backend = backend,
            parent = parent,
            onProfileClick = { repliesFor = null; onProfileClick(it) },
            onRequireAuth = onRequireAuth,
            onDismiss = { repliesFor = null },
            onCountChange = { changeReplyCount(parent.id, it) }
        )
    }
}

@Composable
fun FocusedCommentThread(
    backend: CommentBackend,
    key: Any,
    focus: CommentFocus?,
    onProfileClick: (Long) -> Unit,
    onRequireAuth: () -> Unit
) {
    var pending by rememberInScreen("comments.focus", key) { mutableStateOf(focus) }
    var comments by rememberInScreen("comments.comments", key) { mutableStateOf<List<ReleaseComment>>(emptyList()) }
    val target = pending ?: return
    var root by remember(target) { mutableStateOf<ReleaseComment?>(null) }
    var missing by remember(target) { mutableStateOf(false) }
    LaunchedEffect(target) {
        root = backend.comment(target.rootId)
        missing = root == null
    }
    root?.let { parent ->
        CommentRepliesDialog(
            backend = backend,
            parent = parent,
            onProfileClick = { pending = null; onProfileClick(it) },
            onRequireAuth = onRequireAuth,
            onDismiss = { pending = null },
            onCountChange = { delta ->
                comments = comments.map { if (it.id == parent.id) it.copy(replyCount = (it.replyCount + delta).coerceAtLeast(0)) else it }
            },
            highlightId = target.commentId
        )
    }
    if (missing) {
        AlertDialog(
            onDismissRequest = { pending = null },
            containerColor = AnixSurface,
            title = { Text("Не удалось открыть комментарий", color = Color.White) },
            text = { Text("Возможно, он был удалён или нет соединения с сервером.", color = AnixTextSecondary) },
            confirmButton = { TextButton(onClick = { pending = null }) { Text("Закрыть", color = AnixLavender) } }
        )
    }
}

@Composable
fun CommentRepliesDialog(
    backend: CommentBackend,
    parent: ReleaseComment,
    onProfileClick: (Long) -> Unit,
    onRequireAuth: () -> Unit,
    onDismiss: () -> Unit,
    onCountChange: (Int) -> Unit = {},
    highlightId: Long? = null
) {
    val scope = rememberCoroutineScope()
    var replies by remember { mutableStateOf<List<ReleaseComment>>(emptyList()) }
    var isLoading by remember { mutableStateOf(true) }
    var replyTo by remember { mutableStateOf<ReleaseComment?>(null) }

    val listState = androidx.compose.foundation.lazy.rememberLazyListState()

    suspend fun reload() {
        isLoading = true
        replies = backend.replies(parent.id)
        isLoading = false
    }
    LaunchedEffect(parent.id) {
        reload()
        val index = replies.indexOfFirst { it.id == highlightId }
        if (index >= 0) listState.scrollToItem(index)
    }

    androidx.compose.ui.window.Dialog(onDismissRequest = onDismiss) {
        Surface(color = AnixSurface, shape = RoundedCornerShape(22.dp), modifier = Modifier.width(620.dp).heightIn(max = 720.dp)) {
            Column(modifier = Modifier.padding(20.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text("Ответы", color = Color.White, fontSize = 18.sp, fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f))
                    IconButton(onClick = onDismiss) { Icon(Icons.Default.Close, "Закрыть", tint = AnixTextSecondary) }
                }
                CommentItem(parent, backend, onProfileClick, onReply = { replyTo = it }, onShowReplies = null, onDeleted = { onDismiss() }, onRequireAuth = onRequireAuth)
                HorizontalDivider(color = Color.White.copy(alpha = 0.1f))
                androidx.compose.foundation.lazy.LazyColumn(state = listState, modifier = Modifier.weight(1f, fill = false).padding(start = 24.dp)) {
                    if (isLoading) {
                        item { Box(Modifier.fillMaxWidth().padding(20.dp), contentAlignment = Alignment.Center) { CircularProgressIndicator(color = AnixLavender) } }
                    } else if (replies.isEmpty()) {
                        item { Text("Ответов пока нет", color = AnixTextSecondary, fontSize = 13.sp, modifier = Modifier.padding(12.dp)) }
                    }
                    items(replies.size) { i ->
                        Box(
                            if (replies[i].id == highlightId) Modifier.clip(RoundedCornerShape(12.dp)).background(AnixActiveIndicator.copy(alpha = 0.55f)).padding(horizontal = 10.dp)
                            else Modifier.padding(horizontal = 10.dp)
                        ) {
                            CommentItem(
                                replies[i], backend, onProfileClick,
                                onReply = { replyTo = it }, onShowReplies = null,
                                onDeleted = { d -> replies = replies.filterNot { it.id == d.id }; onCountChange(-1) },
                                onRequireAuth = onRequireAuth
                            )
                        }
                    }
                }
                Spacer(modifier = Modifier.height(10.dp))
                CommentInput(
                    replyTo = replyTo ?: parent,
                    onCancelReply = { replyTo = null },
                    onSend = { text, spoiler ->
                        val error = commentError(backend.add(text, spoiler, replyTo ?: parent))
                        if (error == null) {
                            replyTo = null
                            onCountChange(1)
                            scope.launch { reload(); if (replies.isNotEmpty()) listState.scrollToItem(replies.lastIndex) }
                        }
                        error
                    },
                    onRequireAuth = onRequireAuth
                )
            }
        }
    }
}
