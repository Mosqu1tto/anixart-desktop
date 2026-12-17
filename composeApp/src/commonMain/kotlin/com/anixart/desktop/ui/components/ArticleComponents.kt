package com.anixart.desktop.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.focus.focusProperties
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.text.*
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil3.compose.AsyncImage
import com.anixart.desktop.data.api.AnixartApiClient
import com.anixart.desktop.data.model.ArticleBlock
import com.anixart.desktop.data.model.ArticleChannel
import com.anixart.desktop.data.model.ArticleItem
import com.anixart.desktop.data.model.decodeEntities
import com.anixart.desktop.data.model.stripHtml
import com.anixart.desktop.data.session.SessionManager
import com.anixart.desktop.ui.theme.*
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

fun Modifier.noFocusScroll(): Modifier = focusProperties { canFocus = false }

val ArticleColumnWidth = 720.dp
private val SIDE = 16.dp

private val INLINE = Regex("(?U)(https?://\\S+)|#(?=\\w*[a-zA-Zа-яА-ЯёЁ])(\\w{1,201})")
private val HTML_TAG = Regex("<(/?)([a-zA-Z0-9]+)([^>]*)>")
private val HREF = Regex("href\\s*=\\s*[\"']([^\"']*)[\"']")

fun htmlToAnnotated(html: String, onTag: ((String) -> Unit)? = null): AnnotatedString = buildAnnotatedString {
    var pos = 0
    val stack = ArrayDeque<String>()
    fun styles(color: Color) = TextLinkStyles(SpanStyle(color = color), hoveredStyle = SpanStyle(color = color, textDecoration = TextDecoration.Underline))
    fun appendText(raw: String) {
        val t = decodeEntities(raw)
        if ("a" in stack) { append(t); return }
        var from = 0
        for (m in INLINE.findAll(t)) {
            append(t.substring(from, m.range.first))
            from = m.range.last + 1
            val tag = m.groupValues[2]
            if (tag.isEmpty()) {
                val url = m.value.trimEnd('.', ',', ';', ':', '!', '?', ')', '»', '"')
                withLink(LinkAnnotation.Url(url, styles(AnixLink))) { append(url) }
                append(m.value.substring(url.length))
            } else if (onTag != null) {
                withLink(LinkAnnotation.Clickable(tag, styles(AnixHashtag)) { onTag(tag) }) { append(m.value) }
            } else {
                withStyle(SpanStyle(color = AnixHashtag)) { append(m.value) }
            }
        }
        append(t.substring(from))
    }
    for (m in HTML_TAG.findAll(html)) {
        appendText(html.substring(pos, m.range.first))
        pos = m.range.last + 1
        val closing = m.groupValues[1] == "/"
        val name = when (val n = m.groupValues[2].lowercase()) { "strong" -> "b"; "em" -> "i"; "strike", "del" -> "s"; else -> n }
        if (name == "br") { append('\n'); continue }
        if (!closing) {
            val style = when (name) {
                "b" -> SpanStyle(fontWeight = FontWeight.Bold)
                "i" -> SpanStyle(fontStyle = FontStyle.Italic)
                "u" -> SpanStyle(textDecoration = TextDecoration.Underline)
                "s" -> SpanStyle(textDecoration = TextDecoration.LineThrough)
                "code", "mark" -> SpanStyle(background = Color.White.copy(alpha = 0.08f))
                else -> null
            }
            if (style != null) {
                pushStyle(style)
                stack.addLast(name)
            } else if (name == "a") {
                HREF.find(m.groupValues[3])?.groupValues?.get(1)?.let(::decodeEntities)
                    ?.takeIf(com.anixart.desktop.ui.SafeLinks::isSafe)?.let {
                        pushLink(LinkAnnotation.Url(it, styles(AnixLink)))
                        stack.addLast("a")
                    }
            }
        } else if (name in stack) {
            while (stack.isNotEmpty()) { val t = stack.removeLast(); pop(); if (t == name) break }
        }
    }
    appendText(html.substring(pos))
    while (stack.isNotEmpty()) { stack.removeLast(); pop() }
}

@Composable
fun ChannelAvatar(channel: ArticleChannel?, size: Int = 40, onClick: (() -> Unit)? = null) {
    Box(
        modifier = Modifier.size(size.dp).clip(CircleShape).background(AnixActiveIndicator)
            .then(if (onClick != null) Modifier.clickable(onClick = onClick) else Modifier),
        contentAlignment = Alignment.Center
    ) {
        if (!channel?.avatar.isNullOrBlank()) {
            AsyncImage(channel?.avatar, null, contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize())
        } else {
            Text(channel?.title?.take(1)?.uppercase() ?: "?", color = AnixLavender, fontWeight = FontWeight.Bold, fontSize = (size / 2.4).sp)
        }
    }
}

@Composable
fun ChannelTitle(channel: ArticleChannel, fontSize: Int = 14) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Text(
            channel.title, color = AnixArticleText, fontSize = fontSize.sp, fontWeight = FontWeight.Medium,
            maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f, fill = false)
        )
        if (channel.isVerified) {
            Spacer(Modifier.width(4.dp))
            Icon(AnixartIcons.Verified, "Подтверждён", tint = Color.Unspecified, modifier = Modifier.size((fontSize + 4).dp))
        }
    }
}

private fun gapBefore(prev: ArticleBlock?, cur: ArticleBlock): Dp {
    if (prev == null) return 8.dp
    val text = cur is ArticleBlock.Paragraph
    val base = when {
        prev is ArticleBlock.Header -> if (text) 6 else 12
        prev is ArticleBlock.Paragraph && text -> 12
        prev is ArticleBlock.Paragraph && cur is ArticleBlock.Header -> 16
        else -> 20
    }
    val delimiters = (if (prev is ArticleBlock.Delimiter) 8 else 0) + (if (cur is ArticleBlock.Delimiter) 8 else 0)
    return (base - delimiters).coerceAtLeast(0).dp
}

private fun ArticleBlock.isAttachment() = this is ArticleBlock.Media || this is ArticleBlock.Embed
private fun ArticleBlock.isVisible() = when (this) {
    is ArticleBlock.Unsupported -> false
    is ArticleBlock.Paragraph -> html.isNotBlank()
    is ArticleBlock.Media -> items.isNotEmpty()
    else -> true
}

@Composable
fun ArticleBlocks(blocks: List<ArticleBlock>, onTag: ((String) -> Unit)? = null, onExpand: (() -> Unit)? = null) {
    val family = articleFontFamily()
    val body = remember(family) { TextStyle(color = AnixArticleText, fontFamily = family, fontSize = 17.sp, lineHeight = 24.sp) }
    val openTag by rememberUpdatedState(onTag)
    val tagsClickable = onTag != null

    @Composable
    fun html(text: String, style: TextStyle = body, modifier: Modifier = Modifier) {
        val annotated = remember(text, tagsClickable) {
            htmlToAnnotated(text, if (tagsClickable) ({ t -> openTag?.invoke(t) }) else null)
        }
        Text(annotated, style = style, modifier = modifier)
    }

    @Composable
    fun expand() = Text(
        "Показать ещё", style = body.copy(color = AnixLavender),
        modifier = Modifier.padding(top = 20.dp).clickable { onExpand?.invoke() }.padding(horizontal = SIDE)
    )

    val shown = remember(blocks) { blocks.filter { it.isVisible() } }
    val expandAt = shown.indexOfLast { !it.isAttachment() } + 1

    Column(Modifier.fillMaxWidth()) {
        shown.forEachIndexed { i, b ->
            if (onExpand != null && i == expandAt) expand()
            Spacer(Modifier.height(gapBefore(shown.getOrNull(i - 1), b)))
            val side = Modifier.fillMaxWidth().padding(horizontal = SIDE)
            when (b) {
                is ArticleBlock.Paragraph -> html(b.html, modifier = side)
                is ArticleBlock.Header -> html(b.html, body.copy(fontSize = 18.sp, fontWeight = FontWeight.Medium), side)
                is ArticleBlock.Quote -> Row(side.height(IntrinsicSize.Min)) {
                    Box(Modifier.padding(vertical = 4.dp).width(4.dp).fillMaxHeight().background(AnixLavender, RoundedCornerShape(2.dp)))
                    Column(Modifier.padding(start = 12.dp)) {
                        html(b.html)
                        b.caption?.takeIf { it.isNotBlank() }?.let { html(it, body.copy(color = AnixTextSecondary, fontSize = 15.sp, lineHeight = 22.sp)) }
                    }
                }
                is ArticleBlock.Media -> ArticleMedia(b.items)
                is ArticleBlock.ListBlock -> Column(Modifier.fillMaxWidth().padding(end = SIDE)) {
                    b.items.forEachIndexed { n, item ->
                        Row {
                            Box(Modifier.widthIn(min = 26.dp).height(24.dp), contentAlignment = Alignment.CenterEnd) {
                                if (b.ordered) Text("${n + 1}.", style = body, maxLines = 1, modifier = Modifier.padding(start = 8.dp))
                                else Box(Modifier.padding(end = 4.dp).size(6.dp).background(AnixArticleText, CircleShape))
                            }
                            html(item, modifier = Modifier.padding(start = 8.dp).weight(1f))
                        }
                    }
                }
                ArticleBlock.Delimiter -> Icon(
                    AnixartIcons.ArticleDelimiter, null, tint = AnixArticleText,
                    modifier = Modifier.fillMaxWidth().padding(vertical = 8.dp).size(44.dp, 10.dp)
                )
                is ArticleBlock.Embed -> ArticleEmbed(b, Modifier.fillMaxWidth().padding(horizontal = 8.dp))
                is ArticleBlock.Unsupported -> Unit
            }
        }
        if (onExpand != null && expandAt == shown.size) expand()
    }
}

@Composable
private fun ArticleEmbed(b: ArticleBlock.Embed, modifier: Modifier) {
    val uri = LocalUriHandler.current
    var noImage by remember(b.image) { mutableStateOf(b.image.isNullOrBlank()) }
    Column(
        modifier.clip(RoundedCornerShape(16.dp)).background(AnixSurfaceElevated)
            .clickable(enabled = com.anixart.desktop.ui.SafeLinks.isSafe(b.url)) { b.url?.let { runCatching { uri.openUri(it) } } }.padding(20.dp)
    ) {
        Text(b.siteName ?: b.service ?: "Ссылка", color = AnixTextSecondary, fontSize = 16.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
        Text(
            b.title?.let(::decodeEntities) ?: b.url.orEmpty(), color = AnixArticleText, fontSize = 16.sp, fontWeight = FontWeight.SemiBold,
            maxLines = 2, overflow = TextOverflow.Ellipsis, modifier = Modifier.padding(top = 4.dp)
        )
        b.description?.takeIf { it.isNotBlank() }?.let {
            Text(
                decodeEntities(it), color = AnixArticleText, fontFamily = articleFontFamily(), fontSize = 16.sp, lineHeight = 22.sp,
                maxLines = 4, overflow = TextOverflow.Ellipsis, modifier = Modifier.padding(top = 4.dp)
            )
        }
        if (!noImage) {
            val ratio = if (b.width > 0 && b.height > 0) (b.width.toFloat() / b.height).coerceIn(0.75f, 3f) else 16f / 9f
            Box(Modifier.padding(top = 12.dp).fillMaxWidth().aspectRatio(ratio).background(AnixSurfaceVariant), contentAlignment = Alignment.Center) {
                AsyncImage(b.image, null, contentScale = ContentScale.Crop, onError = { noImage = true }, modifier = Modifier.fillMaxSize())
                if (b.player != null) {
                    Box(Modifier.size(74.dp, 50.dp).background(Color.Black.copy(alpha = 0.6f), RoundedCornerShape(12.dp)), contentAlignment = Alignment.Center) {
                        Icon(Icons.Default.PlayArrow, "Смотреть", tint = Color.White, modifier = Modifier.size(42.dp))
                    }
                }
            }
        }
    }
}

private fun previewOf(blocks: List<ArticleBlock>): List<ArticleBlock> {
    var text = 0
    var attachments = 0
    return blocks.filter { b ->
        when {
            b is ArticleBlock.Delimiter || !b.isVisible() -> false
            b.isAttachment() -> attachments++ == 0
            else -> text++ < 2
        }
    }
}

private fun hasHidden(article: ArticleItem, preview: List<ArticleBlock>) =
    article.isExpandAvailable || preview.size < article.blocks.count { it !is ArticleBlock.Delimiter && it.isVisible() }

@Composable
fun ArticleHeader(
    article: ArticleItem,
    apiClient: AnixartApiClient,
    onChannelClick: (ArticleChannel) -> Unit,
    onProfileClick: (Long) -> Unit,
    onRequireAuth: () -> Unit,
    showSubscribe: Boolean = false,
    showMenu: Boolean = true
) {
    val channel = article.channel
    Row(
        Modifier.fillMaxWidth().padding(start = SIDE, end = if (showMenu) 4.dp else SIDE).height(42.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        if (article.isPinned) {
            Icon(AnixartIcons.Pin, "Закреплено", tint = AnixTextTertiary, modifier = Modifier.size(16.dp).rotate(45f))
            Spacer(Modifier.width(8.dp))
        }
        ChannelAvatar(channel, size = 36, onClick = channel?.let { c -> { onChannelClick(c) } })
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            if (channel != null) Box(Modifier.clickable { onChannelClick(channel) }) { ChannelTitle(channel) }
            Text(formatRelativeTime(article.creationDate), color = AnixTextTertiary, fontSize = 12.sp)
        }
        if (showSubscribe && channel != null && !channel.isBlog && !SubscriptionStore.of(channel.id, channel.isSubscribed)) {
            SubscribeButton(channel, apiClient, onRequireAuth)
        }
        if (showMenu) ArticleMenu(article, apiClient, onProfileClick)
    }
}

@Composable
fun ArticleMenu(article: ArticleItem, apiClient: AnixartApiClient, onProfileClick: (Long) -> Unit) {
    val clipboard = LocalClipboardManager.current
    var open by remember { mutableStateOf(false) }
    var showVoters by remember(article.id) { mutableStateOf(false) }
    if (showVoters) {
        VotersDialog(
            title = "Оценили",
            withSort = true,
            load = { page, sort -> apiClient.getArticleVotes(article.id, page, sort) },
            onProfileClick = { showVoters = false; onProfileClick(it) },
            onDismiss = { showVoters = false }
        )
    }
    Box {
        IconButton(onClick = { open = true }) { Icon(Icons.Default.MoreVert, "Ещё", tint = AnixTextTertiary) }
        DropdownMenu(open, { open = false }, containerColor = AnixSurfaceElevated) {
            DropdownMenuItem({ Text("Оценили", color = AnixArticleText, fontSize = 15.sp) }, { open = false; showVoters = true })
            DropdownMenuItem({ Text("Скопировать ссылку", color = AnixArticleText, fontSize = 15.sp) }, {
                open = false
                clipboard.setText(AnnotatedString("https://anixart-app.com/article/${article.id}"))
            })
        }
    }
}

@Composable
private fun ArticleRepost(
    repost: ArticleItem,
    inCard: Boolean,
    onOpen: (ArticleItem) -> Unit,
    onChannelClick: (ArticleChannel) -> Unit,
    onTag: ((String) -> Unit)?
) {
    Column(Modifier.fillMaxWidth().padding(top = 12.dp).noFocusScroll().clickable { onOpen(repost) }) {
        Row(Modifier.fillMaxWidth().padding(horizontal = SIDE, vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
            Icon(AnixartIcons.RepostAlt, "Репост", tint = AnixTextTertiary, modifier = Modifier.size(20.dp))
            Spacer(Modifier.width(8.dp))
            val c = repost.channel
            ChannelAvatar(c, size = 24, onClick = c?.let { { onChannelClick(it) } })
            Spacer(Modifier.width(8.dp))
            if (c != null) Box(Modifier.weight(1f, fill = false).clickable { onChannelClick(c) }) { ChannelTitle(c) }
            Spacer(Modifier.width(8.dp))
            Text(formatRelativeTime(repost.creationDate), color = AnixTextTertiary, fontSize = 12.sp, maxLines = 1)
        }
        if (repost.isDeleted) {
            Text("Запись удалена", color = AnixTextSecondary, fontSize = 15.sp, modifier = Modifier.padding(horizontal = SIDE, vertical = 8.dp))
        } else {
            val blocks = if (inCard) remember(repost) { previewOf(repost.blocks) } else repost.blocks
            val hidden = if (inCard) hasHidden(repost, blocks) else repost.isExpandAvailable
            ArticleBlocks(blocks, onTag, onExpand = if (hidden) ({ onOpen(repost) }) else null)
        }
    }
}

@Composable
fun ArticleContent(
    article: ArticleItem,
    inCard: Boolean,
    onOpen: (ArticleItem) -> Unit,
    onChannelClick: (ArticleChannel) -> Unit,
    onTag: ((String) -> Unit)? = null
) {
    if (article.isDeleted) {
        Text("Запись удалена", color = AnixTextSecondary, fontSize = 15.sp, modifier = Modifier.padding(horizontal = SIDE, vertical = 12.dp))
        return
    }
    val content: @Composable () -> Unit = {
        Column(Modifier.fillMaxWidth()) {
            val blocks = if (inCard) remember(article) { previewOf(article.blocks) } else article.blocks
            if (blocks.isNotEmpty()) {
                ArticleBlocks(blocks, onTag, onExpand = if (inCard && hasHidden(article, blocks)) ({ onOpen(article) }) else null)
            }
            article.repost?.let { ArticleRepost(it, inCard, onOpen, onChannelClick, onTag) }
        }
    }
    if (inCard) content() else SelectionContainer(content = content)
}

@Composable
private fun CountChip(icon: ImageVector, label: String, value: Int, onClick: (() -> Unit)?) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier.clip(RoundedCornerShape(32.dp)).background(AnixSurfaceElevated)
            .then(if (onClick != null) Modifier.clickable(onClick = onClick) else Modifier)
            .padding(horizontal = 12.dp, vertical = 4.dp)
    ) {
        Icon(icon, label, tint = AnixTextTertiary, modifier = Modifier.size(24.dp))
        Spacer(Modifier.width(6.dp))
        Text("$value", color = AnixTextTertiary, fontSize = 13.sp, fontWeight = FontWeight.Medium)
    }
}

@Composable
private fun VoteArrow(icon: ImageVector, label: String, tint: Color, onClick: () -> Unit) {
    IconButton(onClick, Modifier.size(48.dp)) { Icon(icon, label, tint = tint, modifier = Modifier.size(40.dp)) }
}

private val voteScope = CoroutineScope(SupervisorJob() + Dispatchers.Default)

@Composable
fun ArticleFooter(
    article: ArticleItem,
    apiClient: AnixartApiClient,
    onProfileClick: (Long) -> Unit,
    onRequireAuth: () -> Unit,
    onComments: () -> Unit
) {
    val stats = ArticleStatsStore.of(article)
    var busy by remember(article.id) { mutableStateOf(false) }
    var error by remember(article.id) { mutableStateOf<String?>(null) }
    LaunchedEffect(error) { if (error != null) { delay(5000); error = null } }

    fun vote(target: Int) {
        if (SessionManager.currentSession == null) { onRequireAuth(); return }
        if (busy) return
        busy = true
        error = null
        ArticleStatsStore.vote(article, target)
        voteScope.launch {
            val code = apiClient.voteArticle(article.id, target)
            if (code != 0) {
                ArticleStatsStore.set(article.id, stats)
                error = when (code) {
                    null -> "Нет связи с сервером, голос не учтён"
                    2 -> "Вы превысили дневной лимит на отрицательные оценки"
                    4 -> "Создатель или администратор канала внёс Вас в блоклист. Вы не можете ставить оценки записям."
                    5 -> "Вы зарегистрированы совсем недавно — оценки станут доступны немного позже"
                    402 -> "Вы не можете голосовать, поскольку ваш аккаунт заблокирован"
                    else -> "Не удалось поставить оценку"
                }
            }
            busy = false
        }
    }

    Column(Modifier.fillMaxWidth()) {
        val author = article.author
        if (article.isSigned && author != null) {
            Text(
                "Автор: ${author.login}", color = AnixTextSecondary, fontSize = 14.sp,
                modifier = Modifier.padding(top = 8.dp).clickable { onProfileClick(author.id) }.padding(horizontal = SIDE)
            )
        }
        Row(Modifier.fillMaxWidth().padding(start = SIDE, end = 4.dp, top = 4.dp), verticalAlignment = Alignment.CenterVertically) {
            CountChip(AnixartIcons.Message, "Комментарии", stats.commentCount, onComments)
            Spacer(Modifier.width(12.dp))
            CountChip(AnixartIcons.Repost, "Репосты", article.repostCount, null)
            Spacer(Modifier.weight(1f))
            VoteArrow(AnixartIcons.VoteMinus, "Минус", if (stats.vote == 1) AnixVoteNegative else AnixTextTertiary) { vote(1) }
            Text(
                "${stats.voteCount}".replace('-', '–'), fontSize = 13.sp, fontWeight = FontWeight.Medium,
                color = when { stats.voteCount > 0 -> AnixVotePositive; stats.voteCount < 0 -> AnixVoteNegative; else -> AnixTextTertiary }
            )
            VoteArrow(AnixartIcons.VotePlus, "Плюс", if (stats.vote == 2) AnixVotePositive else AnixTextTertiary) { vote(2) }
        }
        error?.let { Text(it, color = AnixStatusDroppedIcon, fontSize = 13.sp, modifier = Modifier.padding(horizontal = SIDE, vertical = 4.dp)) }
    }
}

@Composable
fun ArticleCard(
    article: ArticleItem,
    apiClient: AnixartApiClient,
    onOpen: (ArticleItem) -> Unit,
    onChannelClick: (ArticleChannel) -> Unit,
    onProfileClick: (Long) -> Unit,
    onRequireAuth: () -> Unit,
    showSubscribe: Boolean = false
) {
    val shape = RoundedCornerShape(28.dp)
    Column(
        Modifier.widthIn(max = ArticleColumnWidth).fillMaxWidth().clip(shape).border(1.dp, AnixSeparator, shape)
            .noFocusScroll().clickable { onOpen(article) }.padding(top = 16.dp, bottom = 8.dp)
    ) {
        ArticleHeader(article, apiClient, onChannelClick, onProfileClick, onRequireAuth, showSubscribe)
        ArticleContent(article, inCard = true, onOpen, onChannelClick)
        Spacer(Modifier.height(8.dp))
        ArticleFooter(article, apiClient, onProfileClick, onRequireAuth) { onOpen(article) }
        article.popularComment?.takeIf { it.message.isNotBlank() }?.let { pc ->
            Row(Modifier.fillMaxWidth().padding(horizontal = SIDE, vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                Avatar(pc.profile, size = 28)
                Spacer(Modifier.width(12.dp))
                Text(stripHtml(pc.message), color = AnixArticleText, fontSize = 15.sp, lineHeight = 20.sp, maxLines = 2, overflow = TextOverflow.Ellipsis)
            }
        }
    }
}

@Composable
fun ChannelRow(
    channel: ArticleChannel,
    apiClient: AnixartApiClient,
    onClick: (ArticleChannel) -> Unit,
    onRequireAuth: () -> Unit
) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp)).background(AnixSurface)
            .clickable { onClick(channel) }.padding(12.dp)
    ) {
        ChannelAvatar(channel, size = 46)
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            ChannelTitle(channel, 15)
            Text(
                listOfNotNull(
                    if (channel.isBlog) "Блог" else null,
                    "${channel.subscriberCount} подписчиков",
                    "${channel.articleCount} записей"
                ).joinToString(" • "),
                color = AnixTextSecondary, fontSize = 12.sp
            )
            channel.description?.takeIf { it.isNotBlank() }?.let {
                Text(com.anixart.desktop.data.model.stripHtml(it), color = Color(0xFFBDBDC6), fontSize = 12.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
        }
        Spacer(Modifier.width(10.dp))
        SubscribeButton(channel, apiClient, onRequireAuth)
    }
}

@Composable
fun SubscribeButton(channel: ArticleChannel, apiClient: AnixartApiClient, onRequireAuth: () -> Unit, onChanged: (Boolean) -> Unit = {}) {
    val scope = rememberCoroutineScope()
    val subscribed = SubscriptionStore.of(channel.id, channel.isSubscribed)
    var busy by remember(channel.id) { mutableStateOf(false) }
    val click = {
        if (SessionManager.currentSession == null) onRequireAuth()
        else if (!busy) {
            busy = true
            val target = !subscribed
            scope.launch {
                val ok = if (target) apiClient.subscribeChannel(channel.id) else apiClient.unsubscribeChannel(channel.id)
                if (ok) { SubscriptionStore.set(channel.id, target); onChanged(target) }
                busy = false
            }
        }
    }
    if (subscribed) {
        OutlinedButton(onClick = click, shape = RoundedCornerShape(12.dp)) { Text("Вы подписаны", color = AnixTextSecondary, fontSize = 13.sp) }
    } else {
        Button(onClick = click, shape = RoundedCornerShape(12.dp), colors = ButtonDefaults.buttonColors(containerColor = AnixActiveIndicator)) {
            Text("Подписаться", color = AnixLavender, fontSize = 13.sp)
        }
    }
}
