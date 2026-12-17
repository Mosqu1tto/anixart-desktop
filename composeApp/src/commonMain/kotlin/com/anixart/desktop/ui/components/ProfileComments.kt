package com.anixart.desktop.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.anixart.desktop.data.api.AnixartApiClient
import com.anixart.desktop.data.model.CommentKind
import com.anixart.desktop.data.model.ProfileComment
import com.anixart.desktop.ui.theme.*
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope

object DeletedComments {
    private val ids = mutableStateMapOf<Pair<CommentKind, Long>, Unit>()
    fun add(kind: CommentKind, id: Long) { ids[kind to id] = Unit }
    operator fun contains(c: ProfileComment) = (c.kind to c.comment.id) in ids
}

class ProfileCommentFeed(private val api: AnixartApiClient, private val profileId: Long, kind: CommentKind?, private val sort: Int) {
    private class Source(val kind: CommentKind) {
        val buffer = ArrayDeque<ProfileComment>()
        var page = 0
        var ended = false
        var total = 0
    }

    private val sources = (kind?.let(::listOf) ?: CommentKind.entries).map(::Source)
    private val ready = ArrayDeque<ProfileComment>()
    var total by mutableStateOf(0)
        private set

    private val order: Comparator<ProfileComment> = when (sort) {
        2 -> compareBy { it.comment.timestamp }
        3 -> compareByDescending { it.comment.voteCount }
        else -> compareByDescending { it.comment.timestamp }
    }

    suspend fun next(): List<ProfileComment> {
        while (ready.size < PAGE) {
            val missing = sources.filter { !it.ended && it.buffer.isEmpty() }
            if (missing.isNotEmpty()) {
                val loaded = coroutineScope { missing.map { s -> async { s.load() } }.awaitAll() }
                if (loaded.any { !it }) break
                total = sources.sumOf { it.total }
                continue
            }
            val source = sources.filter { it.buffer.isNotEmpty() }.minWithOrNull { a, b -> order.compare(a.buffer.first(), b.buffer.first()) } ?: break
            ready += source.buffer.removeFirst()
        }
        return List(minOf(PAGE, ready.size)) { ready.removeFirst() }
    }

    private suspend fun Source.load(): Boolean {
        val result = api.getProfileComments(kind, profileId, page, sort) ?: return false
        page += 1
        total = result.total
        if (result.items.isEmpty()) ended = true else buffer += result.items
        return true
    }

    private companion object { const val PAGE = 25 }
}

@Composable
fun ProfileCommentCard(item: ProfileComment, onClick: () -> Unit, onProfileClick: (Long) -> Unit) {
    val c = item.comment
    var revealed by remember(item.uid) { mutableStateOf(!c.isSpoiler) }
    val shape = RoundedCornerShape(18.dp)
    Box(Modifier.fillMaxWidth()) {
    Column(
        Modifier.widthIn(max = ArticleColumnWidth).fillMaxWidth().clip(shape).background(AnixSurface)
            .border(1.dp, Color.White.copy(alpha = 0.06f), shape)
            .clickable(enabled = item.canOpen, onClick = onClick)
            .padding(16.dp)
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Avatar(c.profile, size = 40, onClick = c.profile?.let { p -> { onProfileClick(p.id) } })
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(c.profile?.login ?: "Аноним", color = Color.White, fontSize = 15.sp, fontWeight = FontWeight.Medium, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f, fill = false))
                    if (c.profile?.isVerified == true) {
                        Spacer(Modifier.width(4.dp))
                        Icon(AnixartIcons.Verified, "Подтверждён", tint = Color.Unspecified, modifier = Modifier.size(16.dp))
                    }
                }
                Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(top = 2.dp)) {
                    Text(item.targetLabel, color = AnixTextSecondary, fontSize = 13.sp, maxLines = 1)
                    Spacer(Modifier.width(4.dp))
                    Text(item.targetTitle, color = AnixTextSecondary, fontSize = 13.sp, fontWeight = FontWeight.Medium, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f, fill = false))
                    if (item.canOpen) Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, null, tint = AnixTextSecondary, modifier = Modifier.size(16.dp))
                }
            }
        }
        Spacer(Modifier.height(12.dp))
        when {
            c.isDeleted -> Text("Комментарий удалён", color = AnixTextSecondary, fontSize = 14.sp, fontStyle = FontStyle.Italic)
            !revealed -> Column(
                Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).background(AnixSurfaceElevated)
                    .clickable { revealed = true }.padding(horizontal = 12.dp, vertical = 8.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Text("Комментарий может содержать спойлер.", color = AnixTextSecondary, fontSize = 13.sp)
                Text("Нажмите, чтобы прочитать", color = AnixLavender, fontSize = 13.sp, fontWeight = FontWeight.Medium, modifier = Modifier.padding(top = 4.dp))
            }
            else -> Text(c.message, color = Color(0xFFD8D8E2), fontSize = 14.sp, lineHeight = 20.sp, maxLines = 4, overflow = TextOverflow.Ellipsis)
        }
        Spacer(Modifier.height(12.dp))
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(formatRelativeTime(c.timestamp), color = AnixTextSecondary, fontSize = 13.sp)
            if (c.isEdited) {
                Spacer(Modifier.width(6.dp))
                Icon(Icons.Default.Edit, "Изменён", tint = AnixTextSecondary, modifier = Modifier.size(14.dp))
            }
            Spacer(Modifier.weight(1f))
            val tint = if (c.voteCount > 0) Color(0xFF8BD18F) else if (c.voteCount < 0) Color(0xFFF2A7A5) else AnixTextSecondary
            Text(
                "${c.voteCount}".replace("-", "–"), color = tint, fontSize = 13.sp, fontWeight = FontWeight.Medium,
                modifier = Modifier.clip(RoundedCornerShape(10.dp)).background(tint.copy(alpha = 0.12f)).padding(horizontal = 8.dp, vertical = 2.dp)
            )
        }
    }
    }
}
