package com.anixart.desktop.data.model

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.*

@Serializable
data class ArticleChannel(
    val id: Long = 0,
    val title: String = "",
    val description: String? = null,
    val avatar: String? = null,
    val cover: String? = null,
    @SerialName("article_count") val articleCount: Int = 0,
    @SerialName("subscriber_count") val subscriberCount: Int = 0,
    @SerialName("creation_date") val creationDate: Long = 0,
    @SerialName("is_blog") val isBlog: Boolean = false,
    @SerialName("is_verified") val isVerified: Boolean = false,
    @SerialName("is_subscribed") val isSubscribed: Boolean = false,
    @SerialName("is_muted") val isMuted: Boolean = false,
    @SerialName("is_commenting_enabled") val isCommentingEnabled: Boolean = true,
    @SerialName("blog_profile_id") val blogProfileId: Long? = null,
    @SerialName("channel_badge_url") val badgeUrl: String? = null
)

sealed interface ArticleBlock {
    data class Paragraph(val html: String) : ArticleBlock
    data class Header(val html: String, val level: Int) : ArticleBlock
    data class Quote(val html: String, val caption: String?) : ArticleBlock
    data class Media(val items: List<MediaFile>) : ArticleBlock
    data class ListBlock(val items: List<String>, val ordered: Boolean) : ArticleBlock
    data object Delimiter : ArticleBlock
    data class Embed(
        val url: String?, val title: String?, val description: String?, val image: String?,
        val siteName: String?, val service: String?,
        val player: String? = null, val width: Int = 0, val height: Int = 0
    ) : ArticleBlock
    data class Unsupported(val type: String) : ArticleBlock

    data class MediaFile(val url: String, val width: Int, val height: Int)

    companion object {
        private fun JsonElement?.s() = (this as? JsonPrimitive)?.contentOrNull
        private fun JsonElement?.i() = (this as? JsonPrimitive)?.intOrNull

        fun parse(el: JsonElement): ArticleBlock? {
            val o = el as? JsonObject ?: return null
            val type = o["type"].s() ?: o["name"].s() ?: return null
            val d = o["data"] as? JsonObject ?: JsonObject(emptyMap())
            return when (type) {
                "paragraph" -> Paragraph(d["text"].s().orEmpty())
                "header" -> Header(d["text"].s().orEmpty(), d["level"].i() ?: 2)
                "quote" -> Quote(d["text"].s().orEmpty(), d["caption"].s())
                "media", "image" -> Media(
                    (d["items"] as? JsonArray).orEmpty().mapNotNull { m ->
                        val mo = m as? JsonObject ?: return@mapNotNull null
                        val url = mo["url"].s() ?: return@mapNotNull null
                        MediaFile(url, mo["width"].i() ?: 0, mo["height"].i() ?: 0)
                    }
                )
                "list" -> ListBlock(
                    (d["items"] as? JsonArray).orEmpty().mapNotNull { it.s() ?: (it as? JsonObject)?.get("content").s() },
                    d["style"].s() == "ordered"
                )
                "delimiter" -> Delimiter
                "embed", "link" -> Embed(
                    d["url"].s() ?: d["link"].s() ?: d["source"].s(), d["title"].s(), d["description"].s(), d["image"].s(),
                    d["site_name"].s(), d["service"].s(), d["embed"].s(), d["width"].i() ?: 0, d["height"].i() ?: 0
                )
                else -> Unsupported(type)
            }
        }
    }
}

data class PopularComment(val id: Long, val message: String, val voteCount: Int, val profile: CommentProfile?)

data class ArticleItem(
    val id: Long,
    val channel: ArticleChannel?,
    val author: CommentProfile?,
    val blocks: List<ArticleBlock>,
    val vote: Int,
    val voteCount: Int,
    val commentCount: Int,
    val repostCount: Int,
    val creationDate: Long,
    val isPinned: Boolean,
    val isDeleted: Boolean,
    val repost: ArticleItem?,
    val popularComment: PopularComment?,
    val isSigned: Boolean = false,
    val isExpandAvailable: Boolean = false,
    val fetchedAt: Long = 0
) {
    val previewText: String
        get() = blocks.firstNotNullOfOrNull {
            when (it) {
                is ArticleBlock.Paragraph -> it.html
                is ArticleBlock.Header -> it.html
                is ArticleBlock.Quote -> it.html
                else -> null
            }?.let(::stripHtml)?.takeIf { s -> s.isNotBlank() }
        } ?: ""

    val firstImage: String?
        get() = blocks.firstNotNullOfOrNull { (it as? ArticleBlock.Media)?.items?.firstOrNull()?.url ?: (it as? ArticleBlock.Embed)?.image }

    companion object {
        private val json = Json { ignoreUnknownKeys = true; isLenient = true; coerceInputValues = true }
        private fun JsonElement?.s() = (this as? JsonPrimitive)?.contentOrNull
        private fun JsonElement?.l() = (this as? JsonPrimitive)?.longOrNull
        private fun JsonElement?.i() = (this as? JsonPrimitive)?.intOrNull
        private fun JsonElement?.b() = (this as? JsonPrimitive)?.booleanOrNull

        fun fromJson(el: JsonElement?): ArticleItem? {
            val o = el as? JsonObject ?: return null
            val payload: JsonObject? = when (val p = o["payload"]) {
                is JsonObject -> p
                is JsonPrimitive -> p.contentOrNull?.let { runCatching { json.parseToJsonElement(it) as? JsonObject }.getOrNull() }
                else -> null
            }
            val pc = o["popular_comment"] as? JsonObject
            val rawBlocks = (payload?.get("blocks") as? JsonArray).orEmpty()
            val repost = fromJson(o["repost_article"])
            val expand = rawBlocks.size < (payload?.get("block_count").i() ?: 0) ||
                rawBlocks.any { b ->
                    val d = (b as? JsonObject)?.get("data") as? JsonObject
                    (d?.get("text").s()?.length ?: Int.MAX_VALUE) < (d?.get("text_length").i() ?: 0) ||
                        ((d?.get("items") as? JsonArray)?.size ?: Int.MAX_VALUE) < (d?.get("item_count").i() ?: 0)
                } || (o["contains_repost_article"].b() == true && repost == null)
            return ArticleItem(
                id = o["id"].l() ?: return null,
                channel = (o["channel"] as? JsonObject)?.let { runCatching { json.decodeFromJsonElement(ArticleChannel.serializer(), it) }.getOrNull() },
                author = (o["author"] as? JsonObject)?.let { runCatching { json.decodeFromJsonElement(CommentProfile.serializer(), it) }.getOrNull() },
                blocks = rawBlocks.mapNotNull { ArticleBlock.parse(it) },
                vote = o["vote"].i() ?: 0,
                voteCount = o["vote_count"].i() ?: 0,
                commentCount = o["comment_count"].i() ?: 0,
                repostCount = o["repost_count"].i() ?: 0,
                creationDate = o["creation_date"].l() ?: 0,
                isPinned = o["is_pinned"].b() ?: false,
                isDeleted = o["is_deleted"].b() ?: false,
                repost = repost,
                isSigned = o["is_signed"].b() ?: false,
                isExpandAvailable = expand,
                fetchedAt = System.nanoTime(),
                popularComment = pc?.let {
                    PopularComment(
                        it["id"].l() ?: 0, it["message"].s().orEmpty(), it["vote_count"].i() ?: 0,
                        (it["profile"] as? JsonObject)?.let { p -> runCatching { json.decodeFromJsonElement(CommentProfile.serializer(), p) }.getOrNull() }
                    )
                }
            )
        }
    }
}

fun stripHtml(html: String): String = decodeEntities(html.replace(Regex("<br\\s*/?>", RegexOption.IGNORE_CASE), "\n").replace(Regex("<[^>]+>"), ""))

fun decodeEntities(s: String): String = s
    .replace(Regex("&#x([0-9a-fA-F]+);")) { m -> m.groupValues[1].toIntOrNull(16)?.let { String(Character.toChars(it)) } ?: m.value }
    .replace(Regex("&#(\\d+);")) { m -> m.groupValues[1].toIntOrNull()?.let { String(Character.toChars(it)) } ?: m.value }
    .replace("&nbsp;", " ").replace("&quot;", "\"").replace("&lt;", "<").replace("&gt;", ">").replace("&amp;", "&")
