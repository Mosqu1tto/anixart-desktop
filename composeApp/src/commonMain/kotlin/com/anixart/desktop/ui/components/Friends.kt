package com.anixart.desktop.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyGridItemSpanScope
import androidx.compose.foundation.lazy.grid.LazyGridScope
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Search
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
import com.anixart.desktop.data.model.CommentProfile
import com.anixart.desktop.data.model.FriendResult
import com.anixart.desktop.data.model.FriendState
import com.anixart.desktop.data.model.ProfilePage
import com.anixart.desktop.data.session.SessionManager
import com.anixart.desktop.ui.theme.*
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.withContext

object FriendStates {
    private val states = mutableStateMapOf<Pair<Long, Long>, FriendState>()
    private val hidden = mutableStateMapOf<Pair<Long, Long>, Unit>()
    private val busy = mutableStateMapOf<Long, Unit>()
    private val touched = mutableStateMapOf<Pair<Long, Long>, CommentProfile>()
    private val me get() = SessionManager.currentSession?.profileId ?: 0L

    operator fun get(id: Long): FriendState? = states[me to id]
    operator fun set(id: Long, state: FriendState) { states[me to id] = state }
    fun isHidden(id: Long) = (me to id) in hidden
    fun isBusy(id: Long) = id in busy
    fun touchedWith(state: FriendState) = touched.filter { (key, _) -> key.first == me && states[key] == state }.values.toList()

    suspend fun toggle(api: AnixartApiClient, user: CommentProfile): String? = perform(api, user.id) {
        val id = user.id
        touched[me to id] = user
        when (val state = this[id]) {
            null -> addUnknown(api, id)
            FriendState.NONE, FriendState.INCOMING -> api.sendFriendRequest(id, state)
            FriendState.FRIENDS, FriendState.OUTGOING -> api.removeFriendRequest(id)
        }
    }

    private suspend fun addUnknown(api: AnixartApiClient, id: Long): FriendResult {
        val p = api.getProfileDetails(id)?.profile
            ?: return FriendResult(error = api.lastError ?: "Не удалось загрузить профиль")
        val state = FriendState.of(me, id, p.friendStatus)
        if (state != FriendState.NONE) return FriendResult(state)
        p.friendBlockReason?.let { return FriendResult(error = it) }
        return api.sendFriendRequest(id, state)
    }

    suspend fun hide(api: AnixartApiClient, id: Long): String? = perform(api, id) {
        if (api.hideFriendRequest(id)) {
            hidden[me to id] = Unit
            FriendResult()
        } else FriendResult(error = api.lastError ?: "Не удалось скрыть заявку")
    }

    private suspend fun perform(api: AnixartApiClient, id: Long, block: suspend () -> FriendResult): String? {
        if (id in busy) return null
        busy[id] = Unit
        return try {
            withContext(NonCancellable) {
                api.clearError()
                val r = block()
                r.state?.let { this@FriendStates[id] = it }
                r.error
            }
        } finally {
            busy.remove(id)
        }
    }
}

class FriendHub(private val api: AnixartApiClient) {
    inner class Requests(private val kind: FriendState) {
        val pager = Pager(CommentProfile::id)
        var expanded by mutableStateOf(false)
        private var total by mutableStateOf(0)

        private fun isActive(p: CommentProfile) = (FriendStates[p.id] ?: kind) == kind && !FriendStates.isHidden(p.id)
        private val added get() = FriendStates.touchedWith(kind).filter { t -> !FriendStates.isHidden(t.id) && pager.items.none { it.id == t.id } }
        val items get() = added + pager.items.filter(::isActive)
        val count get() = (total - pager.items.count { !isActive(it) } + added.size).coerceAtLeast(items.size)

        suspend fun refresh() = pager.refresh(api) { page(it) }
        suspend fun more() = pager.more(api) { page(it) }

        private suspend fun page(p: Int): List<CommentProfile> {
            val r: ProfilePage = api.getFriendRequests(incoming = kind == FriendState.INCOMING, page = p)
            if (r.items.isNotEmpty() || p == 0) total = r.total
            r.items.forEach { FriendStates[it.id] = kind }
            return r.items
        }
    }

    val incoming = Requests(FriendState.INCOMING)
    val outgoing = Requests(FriendState.OUTGOING)
    var recommendations by mutableStateOf<List<CommentProfile>>(emptyList())
        private set

    suspend fun load() {
        incoming.refresh()
        outgoing.refresh()
        recommendations = api.getFriendRecommendations()
    }
}

class FriendSearch(private val api: AnixartApiClient, private val ownerId: Long, private val everyone: Boolean) {
    var query by mutableStateOf("")
    val friends = Pager(CommentProfile::id)
    val all = Pager(CommentProfile::id)
    var error by mutableStateOf<String?>(null)
        private set
    private var searched by mutableStateOf("")
    val isActive get() = query.isNotBlank()
    val isLoading get() = searched != query.trim()

    suspend fun search() {
        val q = query.trim()
        if (q.isEmpty() || (q == searched && error == null)) return
        friends.refresh(api) { api.searchFriends(ownerId, q, it) }
        error = api.lastError
        if (everyone) {
            friends.items.forEach { FriendStates[it.id] = FriendState.FRIENDS }
            all.refresh(api) { api.searchProfiles(q, it) }
            error = error ?: api.lastError
        }
        searched = q
    }

    suspend fun moreFriends() = friends.more(api) { api.searchFriends(ownerId, searched, it) }
    suspend fun moreAll() = all.more(api) { api.searchProfiles(searched, it) }
}

private val RowWidth = 720.dp
private val FullSpan: LazyGridItemSpanScope.() -> GridItemSpan = { GridItemSpan(maxLineSpan) }

@Composable
fun FriendSearchField(query: String, placeholder: String, onChange: (String) -> Unit) {
    Box(Modifier.fillMaxWidth()) {
        OutlinedTextField(
            value = query, onValueChange = onChange, singleLine = true,
            placeholder = { Text(placeholder, color = AnixTextSecondary, fontSize = 13.sp) },
            leadingIcon = { Icon(Icons.Default.Search, null, tint = AnixTextSecondary) },
            trailingIcon = if (query.isEmpty()) null else {
                { IconButton(onClick = { onChange("") }) { Icon(Icons.Default.Close, "Очистить", tint = AnixTextSecondary) } }
            },
            colors = OutlinedTextFieldDefaults.colors(
                focusedTextColor = Color.White, unfocusedTextColor = Color.White,
                focusedBorderColor = AnixActiveIndicator, unfocusedBorderColor = AnixSurfaceElevated
            ),
            shape = RoundedCornerShape(14.dp),
            modifier = Modifier.widthIn(max = RowWidth).fillMaxWidth()
        )
    }
}

fun LazyGridScope.friendHubItems(
    hub: FriendHub,
    onProfileClick: (Long) -> Unit,
    onToggle: (CommentProfile) -> Unit,
    onHide: (CommentProfile) -> Unit,
    onMore: (FriendHub.Requests) -> Unit
) {
    if (hub.recommendations.isNotEmpty()) {
        item(key = "recHeader", span = FullSpan) { FriendHeader("Возможно, Вы подружитесь") }
        item(key = "rec", span = FullSpan) {
            LazyRow(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                items(hub.recommendations, key = { it.id }) { RecommendationCard(it, { onProfileClick(it.id) }) { onToggle(it) } }
            }
        }
    }
    requestItems("in", "Заявки в друзья", hub.incoming, onProfileClick, onToggle, onHide, onMore)
    requestItems("out", "Исходящие заявки", hub.outgoing, onProfileClick, onToggle, null, onMore)
}

private fun LazyGridScope.requestItems(
    key: String, title: String, requests: FriendHub.Requests,
    onProfileClick: (Long) -> Unit, onToggle: (CommentProfile) -> Unit, onHide: ((CommentProfile) -> Unit)?,
    onMore: (FriendHub.Requests) -> Unit
) {
    val all = requests.items
    val count = requests.count
    if (count == 0) return
    val shown = if (requests.expanded) all else all.take(3)
    item(key = "${key}Header", span = FullSpan) { FriendHeader("$title • $count") }
    items(shown.size, key = { "$key${shown[it].id}" }, span = { GridItemSpan(maxLineSpan) }) { i ->
        val p = shown[i]
        if (requests.expanded && i >= shown.size - 3) LaunchedEffect(requests.pager.items.size) { onMore(requests) }
        FriendRow(p, { onProfileClick(p.id) }, { onToggle(p) }, onHide?.let { { it(p) } })
    }
    if (count > shown.size && (!requests.expanded || shown.isEmpty())) item(key = "${key}All", span = FullSpan) {
        Box { TextButton(onClick = { requests.expanded = true; onMore(requests) }) { Text("Показать все", color = AnixLavender) } }
    }
}

fun LazyGridScope.friendSearchItems(
    search: FriendSearch, isMe: Boolean,
    onProfileClick: (Long) -> Unit, onToggle: (CommentProfile) -> Unit,
    onMoreFriends: () -> Unit, onMoreAll: () -> Unit
) {
    if (search.isLoading) {
        item(key = "searching", span = FullSpan) {
            Box(Modifier.fillMaxWidth().padding(24.dp), contentAlignment = Alignment.Center) {
                CircularProgressIndicator(color = AnixLavender, modifier = Modifier.size(28.dp))
            }
        }
        return
    }
    val friends = search.friends.items
    val friendIds = friends.mapTo(HashSet()) { it.id }
    val others = search.all.items.filter { it.id !in friendIds && it.id != SessionManager.currentSession?.profileId }
    if (friends.isNotEmpty()) {
        item(key = "sfHeader", span = FullSpan) { FriendHeader(if (isMe) "Мои друзья" else "Друзья") }
        items(friends.size, key = { "sf${friends[it].id}" }, span = { GridItemSpan(maxLineSpan) }) { i ->
            if (i >= friends.size - 3) LaunchedEffect(friends.size) { onMoreFriends() }
            FriendRow(friends[i], { onProfileClick(friends[i].id) }, if (isMe) { { onToggle(friends[i]) } } else null)
        }
    }
    if (others.isNotEmpty()) {
        item(key = "saHeader", span = FullSpan) { FriendHeader("Пользователи") }
        items(others.size, key = { "sa${others[it].id}" }, span = { GridItemSpan(maxLineSpan) }) { i ->
            if (i >= others.size - 3) LaunchedEffect(search.all.items.size) { onMoreAll() }
            FriendRow(others[i], { onProfileClick(others[i].id) }, { onToggle(others[i]) })
        }
    }
    if (friends.isEmpty() && others.isEmpty()) item(key = "sNone", span = FullSpan) {
        Box(Modifier.fillMaxWidth().padding(24.dp), contentAlignment = Alignment.Center) {
            Text(search.error ?: "Никого не нашли", color = AnixTextSecondary)
        }
    }
}

@Composable
fun FriendHeader(text: String) {
    Text(text, color = Color.White, fontSize = 18.sp, fontWeight = FontWeight.SemiBold, modifier = Modifier.padding(top = 8.dp))
}

@Composable
private fun FriendRow(profile: CommentProfile, onClick: () -> Unit, onToggle: (() -> Unit)?, onHide: (() -> Unit)? = null) {
    Box(Modifier.fillMaxWidth()) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier.widthIn(max = RowWidth).fillMaxWidth().clip(RoundedCornerShape(14.dp)).background(AnixSurface)
                .clickable(onClick = onClick).padding(horizontal = 14.dp, vertical = 10.dp)
        ) {
            Avatar(profile, size = 44)
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f)) {
                Text(profile.login, color = Color.White, fontSize = 14.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                val info = listOfNotNull(
                    if (profile.isOnline) "В сети" else null,
                    profile.friendCount?.takeIf { it > 0 }?.let { "$it ${pluralRu(it, "друг", "друга", "друзей")}" }
                ).joinToString(" • ")
                if (info.isNotEmpty()) Text(info, color = AnixTextSecondary, fontSize = 12.sp)
            }
            if (onToggle != null) FriendButton(profile.id, onToggle)
            if (onHide != null) {
                Spacer(Modifier.width(8.dp))
                SmallButton("Скрыть", primary = false, enabled = !FriendStates.isBusy(profile.id), onClick = onHide)
            }
        }
    }
}

@Composable
private fun RecommendationCard(profile: CommentProfile, onClick: () -> Unit, onToggle: () -> Unit) {
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        modifier = Modifier.width(140.dp).clip(RoundedCornerShape(14.dp)).background(AnixSurface).clickable(onClick = onClick).padding(12.dp)
    ) {
        Avatar(profile, size = 64)
        Spacer(Modifier.height(8.dp))
        Text(profile.login, color = Color.White, fontSize = 13.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
        Spacer(Modifier.height(8.dp))
        FriendButton(profile.id, onToggle)
    }
}

@Composable
private fun FriendButton(id: Long, onClick: () -> Unit) {
    val state = FriendStates[id] ?: FriendState.NONE
    SmallButton(
        when (state) {
            FriendState.NONE -> "Добавить"
            FriendState.FRIENDS -> "Удалить"
            FriendState.INCOMING -> "Принять"
            FriendState.OUTGOING -> "Отменить"
        },
        primary = state == FriendState.NONE || state == FriendState.INCOMING,
        enabled = !FriendStates.isBusy(id), onClick = onClick
    )
}

@Composable
private fun SmallButton(label: String, primary: Boolean, enabled: Boolean, onClick: () -> Unit) {
    Button(
        onClick = onClick, enabled = enabled,
        colors = ButtonDefaults.buttonColors(
            containerColor = if (primary) AnixActiveIndicator else AnixSurfaceElevated, contentColor = if (primary) AnixLavender else Color.White,
            disabledContainerColor = AnixSurfaceElevated, disabledContentColor = AnixTextSecondary
        ),
        shape = RoundedCornerShape(10.dp), contentPadding = PaddingValues(horizontal = 14.dp), modifier = Modifier.height(34.dp)
    ) { Text(label, fontSize = 13.sp, maxLines = 1) }
}

@Composable
fun RemoveFriendDialog(login: String, onDismiss: () -> Unit, onConfirm: () -> Unit) {
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = AnixSurface,
        title = { Text("Удалить $login из друзей?", color = Color.White) },
        confirmButton = { TextButton(onClick = { onDismiss(); onConfirm() }) { Text("Удалить", color = Color(0xFFF2A7A5)) } },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Отмена", color = AnixLavender) } }
    )
}

internal fun pluralRu(n: Int, one: String, few: String, many: String) = when {
    n % 10 == 1 && n % 100 != 11 -> one
    n % 10 in 2..4 && n % 100 !in 12..14 -> few
    else -> many
}
