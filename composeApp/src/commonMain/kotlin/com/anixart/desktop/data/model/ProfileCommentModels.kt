package com.anixart.desktop.data.model

import kotlinx.serialization.json.*

enum class CommentKind(val path: String, val label: String, val emptyText: String) {
    RELEASE("release", "К релизам", "Пользователь не оставлял ни одного комментария к релизам"),
    COLLECTION("collection", "К коллекциям", "Пользователь не оставлял ни одного комментария к коллекциям"),
    ARTICLE("article", "К записям", "Пользователь не оставлял ни одного комментария к записям")
}

data class CommentFocus(val rootId: Long, val commentId: Long)

data class ProfileCommentPage(val items: List<ProfileComment>, val total: Int)

data class ProfileComment(
    val kind: CommentKind,
    val comment: ReleaseComment,
    val release: AnixRelease? = null,
    val collection: CollectionItem? = null,
    val article: ArticleItem? = null
) {
    val uid: Long get() = comment.id * CommentKind.entries.size + kind.ordinal
    val focus: CommentFocus get() = CommentFocus(comment.parentCommentId ?: comment.id, comment.id)
    val canOpen: Boolean get() = release != null || collection != null || article != null

    val targetLabel: String get() = when (kind) {
        CommentKind.RELEASE -> "к релизу"
        CommentKind.COLLECTION -> "к коллекции"
        CommentKind.ARTICLE -> if (article?.channel?.isBlog == true) "к записи в блоге" else "к записи на канале"
    }
    val targetTitle: String get() = when (kind) {
        CommentKind.RELEASE -> release?.titleRu
        CommentKind.COLLECTION -> collection?.title
        CommentKind.ARTICLE -> article?.channel?.title
    }.orEmpty()

    companion object {
        private val json = Json { ignoreUnknownKeys = true; isLenient = true; coerceInputValues = true }

        fun listFrom(content: JsonElement?, root: JsonElement): List<ProfileComment> {
            val refs = HashMap<Int, JsonObject>()
            fun index(el: JsonElement) {
                when (el) {
                    is JsonObject -> {
                        (el["@id"] as? JsonPrimitive)?.intOrNull?.let { refs[it] = el }
                        el.values.forEach(::index)
                    }
                    is JsonArray -> el.forEach(::index)
                    else -> {}
                }
            }
            index(root)
            fun resolve(el: JsonElement?): JsonObject? = el as? JsonObject ?: (el as? JsonPrimitive)?.intOrNull?.let(refs::get)
            return (content as? JsonArray).orEmpty().mapNotNull { el ->
                val o = resolve(el) ?: return@mapNotNull null
                val kind = CommentKind.entries.firstOrNull { it.path in o } ?: return@mapNotNull null
                val target = resolve(o[kind.path])
                runCatching {
                    val fields = o - "profile" + ("profile" to (resolve(o["profile"]) ?: JsonNull))
                    ProfileComment(
                        kind = kind,
                        comment = json.decodeFromJsonElement(ReleaseComment.serializer(), JsonObject(fields)),
                        release = target?.takeIf { kind == CommentKind.RELEASE }?.let { json.decodeFromJsonElement(AnixRelease.serializer(), it) },
                        collection = target?.takeIf { kind == CommentKind.COLLECTION }?.let { json.decodeFromJsonElement(CollectionItem.serializer(), it) },
                        article = target?.takeIf { kind == CommentKind.ARTICLE }?.let { ArticleItem.fromJson(it) }
                    )
                }.getOrNull()
            }
        }
    }
}
