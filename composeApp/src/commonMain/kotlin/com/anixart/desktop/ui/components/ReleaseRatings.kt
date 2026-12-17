package com.anixart.desktop.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.hoverable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsHoveredAsState
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.filled.StarBorder
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.anixart.desktop.data.api.AnixartApiClient
import com.anixart.desktop.data.model.AnixRelease
import com.anixart.desktop.data.session.SessionManager
import com.anixart.desktop.ui.theme.*
import kotlinx.coroutines.launch
import java.util.Locale

private val StarColor = Color(0xFFF2C46D)
private val BarFill = Color(0xFFE0E0E0)
private val BarTrack = Color(0xFF424242)
private val ErrorColor = Color(0xFFF2A7A5)
private val Ru = Locale("ru")

private const val STATUS_ANNOUNCEMENT = 3L

private val ratingNames = listOf("Ужасно", "Плохо", "Нормально", "Хорошо", "Отлично")

private fun spaced(n: Int): String = n.toString().reversed().chunked(3).joinToString("\u00A0").reversed()

private fun shortCount(n: Int): String {
    fun part(d: Double): String {
        if (d >= 10) return d.toInt().toString()
        val tenths = (d * 10).toInt()
        return if (tenths % 10 == 0) (tenths / 10).toString() else String.format(Ru, "%.1f", tenths / 10.0)
    }
    return when {
        n >= 1_000_000 -> "${part(n / 1_000_000.0)} млн"
        n >= 1_000 -> "${part(n / 1_000.0)} тыс."
        else -> n.toString()
    }
}

private fun votesWord(n: Int): String = when {
    n % 100 in 11..14 -> "оценок"
    n % 10 == 1 -> "оценка"
    n % 10 in 2..4 -> "оценки"
    else -> "оценок"
}

@Composable
fun ReleaseRatingsSection(
    release: AnixRelease,
    apiClient: AnixartApiClient,
    onVoteChanged: (Int?) -> Unit,
    onCommentSent: () -> Unit,
    onRequireAuth: () -> Unit
) {
    val statusId = release.status?.id ?: 0L
    val announcement = statusId == STATUS_ANNOUNCEMENT
    var dialogRating by remember(release.id) { mutableStateOf<Int?>(null) }

    Column {
        Text(
            if (announcement) "Списки" else "Оценки и списки",
            color = Color.White, fontSize = 18.sp, fontWeight = FontWeight.SemiBold
        )
        Spacer(Modifier.height(12.dp))
        if (announcement) {
            ListsCard(release, statusId, Modifier.fillMaxWidth())
        } else {
            val rate: (Int) -> Unit = { if (SessionManager.currentSession == null) onRequireAuth() else dialogRating = it }
            BoxWithConstraints(Modifier.fillMaxWidth()) {
                if (maxWidth >= 820.dp) {
                    Row(Modifier.height(IntrinsicSize.Min), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        GradesCard(release, Modifier.weight(1f).fillMaxHeight())
                        Column(Modifier.weight(1f).fillMaxHeight(), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                            VoteCard(release.yourVote, rate)
                            ListsCard(release, statusId, Modifier.fillMaxWidth().weight(1f))
                        }
                    }
                } else {
                    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                        GradesCard(release, Modifier.fillMaxWidth())
                        VoteCard(release.yourVote, rate)
                        ListsCard(release, statusId, Modifier.fillMaxWidth())
                    }
                }
            }
        }
    }

    dialogRating?.let { initial ->
        RatingDialog(
            releaseId = release.id,
            initial = initial,
            current = release.yourVote?.takeIf { it in 1..5 },
            apiClient = apiClient,
            onVoteChanged = onVoteChanged,
            onCommentSent = onCommentSent,
            onDismiss = { dialogRating = null }
        )
    }
}

@Composable
private fun RatingsCard(modifier: Modifier = Modifier, content: @Composable ColumnScope.() -> Unit) {
    Column(
        modifier = modifier.clip(RoundedCornerShape(16.dp)).background(AnixSurface).padding(20.dp),
        verticalArrangement = Arrangement.Center,
        content = content
    )
}

@Composable
private fun GradesCard(release: AnixRelease, modifier: Modifier) = RatingsCard(modifier) {
    val votes = release.voteCount ?: 0
    if (votes <= 50) {
        Text("Недостаточно голосов для отображения рейтинга", color = AnixTextSecondary, fontSize = 14.sp)
        return@RatingsCard
    }
    Row(verticalAlignment = Alignment.CenterVertically) {
        Column {
            val grade = String.format(Ru, "%.2f", release.grade ?: 0.0)
            Text(
                buildAnnotatedString {
                    append(grade.dropLast(1))
                    withStyle(SpanStyle(fontSize = 27.sp)) { append(grade.last()) }
                },
                color = Color.White, fontSize = 45.sp, fontWeight = FontWeight.Bold, maxLines = 1
            )
            Text("${spaced(votes)} ${votesWord(votes)}", color = AnixTextSecondary, fontSize = 13.sp, maxLines = 1)
        }
        Spacer(Modifier.width(28.dp))
        val counts = listOf(release.vote5Count, release.vote4Count, release.vote3Count, release.vote2Count, release.vote1Count)
        val total = counts.sumOf { it.toLong() }
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(5.dp)) {
            counts.forEachIndexed { i, count ->
                val percent = if (total > 0) (count * 100L / total).toInt() else 0
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text("${5 - i}", color = AnixTextSecondary, fontSize = 12.sp, modifier = Modifier.width(16.dp))
                    Box(Modifier.weight(1f).height(6.dp).clip(RoundedCornerShape(3.dp)).background(BarTrack)) {
                        Box(Modifier.fillMaxWidth(percent / 100f).fillMaxHeight().clip(RoundedCornerShape(3.dp)).background(BarFill))
                    }
                    Text(
                        "$percent%", color = AnixTextSecondary, fontSize = 12.sp, textAlign = TextAlign.End, maxLines = 1,
                        modifier = Modifier.width(40.dp)
                    )
                }
            }
        }
    }
}

@Composable
private fun VoteCard(yourVote: Int?, onRate: (Int) -> Unit) {
    val vote = yourVote?.takeIf { it in 1..5 } ?: 0
    Row(
        modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp)).background(AnixSurface)
            .heightIn(min = 64.dp).padding(start = 20.dp, end = 12.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text("Ваша оценка", color = Color.White, fontSize = 15.sp, fontWeight = FontWeight.Medium, modifier = Modifier.weight(1f))
        if (vote > 0) {
            Row(horizontalArrangement = Arrangement.spacedBy(2.dp)) {
                for (i in 1..5) {
                    Icon(
                        if (i <= vote) Icons.Default.Star else Icons.Default.StarBorder,
                        contentDescription = if (i == 1) "Вы поставили $vote" else null,
                        tint = if (i <= vote) StarColor else AnixTextSecondary,
                        modifier = Modifier.size(20.dp)
                    )
                }
            }
            TextButton(onClick = { onRate(vote) }) { Text("Изменить", color = AnixLavender, fontSize = 14.sp) }
        } else {
            StarPicker(0, 26.dp, onRate)
        }
    }
}

@Composable
private fun StarPicker(selected: Int, starSize: Dp, onPick: (Int) -> Unit) {
    val sources = remember { List(5) { MutableInteractionSource() } }
    var hovered = 0
    sources.forEachIndexed { i, s ->
        val over by s.collectIsHoveredAsState()
        if (over) hovered = i + 1
    }
    val shown = if (hovered > 0) hovered else selected
    Row {
        for (i in 1..5) {
            Box(
                modifier = Modifier.clip(CircleShape).hoverable(sources[i - 1]).clickable { onPick(i) }.padding(5.dp),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    if (i <= shown) Icons.Default.Star else Icons.Default.StarBorder,
                    contentDescription = "Оценить на $i",
                    tint = if (i <= shown) StarColor else AnixTextSecondary,
                    modifier = Modifier.size(starSize)
                )
            }
        }
    }
}

private class ListShare(val name: String, val count: Int, val color: Color)

@Composable
private fun ListsCard(release: AnixRelease, statusId: Long, modifier: Modifier) = RatingsCard(modifier) {
    val shares = listOf(
        ListShare("Смотрю", if (statusId != STATUS_ANNOUNCEMENT) release.watchingCount else 0, Color(0xFF70A873)),
        ListShare("В планах", release.planCount, Color(0xFFA770AC)),
        ListShare("Просмотрено", if (statusId == 0L || statusId == 1L) release.completedCount else 0, Color(0xFF6974AD)),
        ListShare("Отложено", release.holdOnCount, Color(0xFFDB9D39)),
        ListShare("Брошено", release.droppedCount, Color(0xFFC24F4E))
    ).filter { it.count > 0 }

    Row(verticalAlignment = Alignment.CenterVertically) {
        Text("В списках у людей", color = Color.White, fontSize = 15.sp, fontWeight = FontWeight.Medium, modifier = Modifier.weight(1f))
        Text(shortCount(shares.sumOf { it.count }), color = AnixTextSecondary, fontSize = 14.sp)
    }
    if (shares.isNotEmpty()) {
        Spacer(Modifier.height(12.dp))
        Row(
            Modifier.fillMaxWidth().height(10.dp).clip(RoundedCornerShape(5.dp)),
            horizontalArrangement = Arrangement.spacedBy(2.dp)
        ) {
            shares.forEach { Box(Modifier.weight(it.count.toFloat()).fillMaxHeight().background(it.color)) }
        }
        Spacer(Modifier.height(12.dp))
        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
            shares.chunked(3).forEach { row ->
                Row(Modifier.fillMaxWidth()) {
                    row.forEach {
                        Row(Modifier.weight(1f), verticalAlignment = Alignment.CenterVertically) {
                            Box(Modifier.size(8.dp).clip(CircleShape).background(it.color))
                            Spacer(Modifier.width(6.dp))
                            Text("${it.name} ${shortCount(it.count)}", color = AnixTextSecondary, fontSize = 13.sp, maxLines = 1)
                        }
                    }
                    repeat(3 - row.size) { Spacer(Modifier.weight(1f)) }
                }
            }
        }
    }
}

@Composable
private fun RatingDialog(
    releaseId: Long,
    initial: Int,
    current: Int?,
    apiClient: AnixartApiClient,
    onVoteChanged: (Int?) -> Unit,
    onCommentSent: () -> Unit,
    onDismiss: () -> Unit
) {
    val scope = rememberCoroutineScope()
    val previous = remember { current }
    var rating by remember { mutableStateOf(initial) }
    var accepted by remember { mutableStateOf(false) }
    var busy by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }
    var comment by remember { mutableStateOf("") }
    var spoiler by remember { mutableStateOf(false) }
    var confirmDiscard by remember { mutableStateOf(false) }

    val close: () -> Unit = {
        when {
            busy -> Unit
            accepted && comment.isNotBlank() -> confirmDiscard = true
            else -> onDismiss()
        }
    }

    fun run(block: suspend () -> Unit) {
        if (busy) return
        busy = true
        error = null
        scope.launch {
            try { block() } finally { busy = false }
        }
    }

    AlertDialog(
        onDismissRequest = close,
        containerColor = AnixSurface,
        title = {
            Text(
                if (accepted) "Оценка принята" else ratingNames[rating - 1],
                color = Color.White, textAlign = TextAlign.Center, modifier = Modifier.fillMaxWidth()
            )
        },
        text = {
            Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
                if (!accepted) {
                    StarPicker(rating, 44.dp) { if (!busy) rating = it }
                    if (previous != null) {
                        TextButton(
                            enabled = !busy,
                            onClick = {
                                run {
                                    if (apiClient.deleteReleaseVote(releaseId)) { onVoteChanged(null); onDismiss() }
                                    else error = "Произошла ошибка при удалении голоса."
                                }
                            }
                        ) { Text("Удалить оценку", color = ErrorColor) }
                    }
                } else {
                    Text(
                        "Поделитесь впечатлениями — что понравилось, а что разочаровало",
                        color = AnixTextSecondary, fontSize = 14.sp, textAlign = TextAlign.Center
                    )
                    Spacer(Modifier.height(14.dp))
                    OutlinedTextField(
                        value = comment,
                        onValueChange = { comment = it },
                        label = { Text("Ваш комментарий") },
                        minLines = 4, maxLines = 6,
                        supportingText = {
                            Text(
                                "${comment.trim().length} / 720", textAlign = TextAlign.End, modifier = Modifier.fillMaxWidth(),
                                color = if (comment.trim().length > 720) ErrorColor else AnixTextSecondary
                            )
                        },
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedTextColor = Color.White, unfocusedTextColor = Color.White,
                            focusedBorderColor = AnixLavender, focusedLabelColor = AnixLavender, cursorColor = AnixLavender
                        ),
                        modifier = Modifier.fillMaxWidth()
                    )
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(8.dp)).clickable { spoiler = !spoiler }
                    ) {
                        Checkbox(checked = spoiler, onCheckedChange = { spoiler = it }, colors = CheckboxDefaults.colors(checkedColor = AnixLavender))
                        Text("Содержит спойлер", color = AnixTextSecondary, fontSize = 13.sp)
                    }
                }
                error?.let {
                    Spacer(Modifier.height(8.dp))
                    Text(it, color = ErrorColor, fontSize = 13.sp, textAlign = TextAlign.Center)
                }
            }
        },
        confirmButton = {
            Button(
                enabled = !busy && (accepted || rating != previous),
                colors = ButtonDefaults.buttonColors(containerColor = AnixLavender, contentColor = Color(0xFF121212), disabledContainerColor = AnixSurfaceElevated, disabledContentColor = AnixTextSecondary),
                onClick = {
                    if (!accepted) run {
                        val sent = rating
                        when (apiClient.voteRelease(releaseId, sent, previous)) {
                            AnixartApiClient.VoteResult.OK -> { onVoteChanged(sent); accepted = true }
                            AnixartApiClient.VoteResult.FAILED -> error = "Произошла ошибка при отправке голоса."
                            AnixartApiClient.VoteResult.OLD_REMOVED -> {
                                onVoteChanged(null)
                                error = "Прежняя оценка снята, но новую сервер не принял. Попробуйте ещё раз."
                            }
                        }
                    } else run {
                        val text = comment.trim()
                        if (text.isEmpty()) onDismiss()
                        else if (text.length > 720) error = commentError(6)
                        else {
                            error = if (text.length < 5) commentError(5) else commentError(apiClient.addReleaseComment(releaseId, text, spoiler))
                            if (error == null) { onCommentSent(); onDismiss() }
                        }
                    }
                }
            ) {
                if (busy) CircularProgressIndicator(Modifier.size(18.dp), color = Color(0xFF121212), strokeWidth = 2.dp)
                else Text("Отправить")
            }
        },
        dismissButton = {
            TextButton(onClick = close, enabled = !busy) { Text(if (accepted) "Нет, спасибо" else "Отмена", color = AnixTextSecondary) }
        }
    )

    if (confirmDiscard) {
        AlertDialog(
            onDismissRequest = { confirmDiscard = false },
            containerColor = AnixSurface,
            title = { Text("Отменить комментарий?", color = Color.White) },
            text = { Text("Вы уверены, что хотите закрыть окно? Введённый комментарий будет потерян.", color = AnixTextSecondary) },
            confirmButton = { TextButton(onClick = onDismiss) { Text("Да, закрыть", color = AnixLavender) } },
            dismissButton = { TextButton(onClick = { confirmDiscard = false }) { Text("Отмена", color = AnixTextSecondary) } }
        )
    }
}
