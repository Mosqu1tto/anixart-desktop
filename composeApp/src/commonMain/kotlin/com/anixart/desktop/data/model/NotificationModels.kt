package com.anixart.desktop.data.model

import kotlinx.serialization.json.*

data class AppNotification(
    val id: Long,
    val type: String,
    val timestamp: Long,
    val isNew: Boolean,
    val title: String,
    val text: String,
    val image: String?,
    val releaseId: Long?,
    val profileId: Long? = null
) {
    companion object {
        private fun JsonElement?.o() = this as? JsonObject
        private fun JsonElement?.s() = (this as? JsonPrimitive)?.contentOrNull?.takeIf { it.isNotBlank() }
        private fun JsonElement?.l() = (this as? JsonPrimitive)?.longOrNull
        private fun JsonElement?.b() = (this as? JsonPrimitive)?.booleanOrNull

        private fun findRelease(obj: JsonObject?): JsonObject? {
            if (obj == null) return null
            obj["release"].o()?.let { return it }
            for (key in listOf("episode", "comment", "related")) {
                findRelease(obj[key].o())?.let { return it }
            }
            return null
        }

        private fun releaseTitle(r: JsonObject?) =
            r?.get("title_ru").s() ?: r?.get("title_original").s() ?: r?.get("title").s()

        fun fromJson(el: JsonElement): AppNotification? {
            val o = el.o() ?: return null
            val type = o["type"].s() ?: "unknown"
            val release = findRelease(o)
            val profile = o["by_profile"].o() ?: o["comment"].o()?.get("profile").o() ?: o["profile"].o()
            val login = profile?.get("login").s()
            val commentText = o["comment"].o()?.get("message").s()
            val (title, text) = when (type) {
                "episode" -> {
                    val ep = o["episode"].o()
                    val epName = ep?.get("name").s() ?: ep?.get("position").s()?.let { "$it серия" } ?: "Новая серия"
                    val src = ep?.get("source").o()?.get("type").o()?.get("name").s()
                        ?: ep?.get("source").o()?.get("name").s()
                    (releaseTitle(release) ?: "Новая серия") to listOfNotNull(epName, src).joinToString(" • ")
                }
                "friend" -> (login ?: "Друзья") to when (o["status"].s()) {
                    "1", "ACCEPT" -> "Добавил(а) вас в друзья"
                    else -> "Хочет добавить вас в друзья"
                }
                "releaseComment", "collectionComment", "articleComment", "myCollection", "myArticle" ->
                    (login?.let { "$it ответил(а) на комментарий" } ?: "Новый ответ") to (commentText ?: releaseTitle(release) ?: "")
                "relatedRelease" -> (releaseTitle(release) ?: "Связанный релиз") to "Вышел связанный релиз"
                "article" -> (o["article"].o()?.get("channel").o()?.get("title").s() ?: "Новая публикация") to
                    (o["article"].o()?.get("payload").o()?.get("text").s() ?: "")
                else -> "Уведомление" to ""
            }
            return AppNotification(
                id = o["id"].l() ?: 0,
                type = type,
                timestamp = o["timestamp"].l() ?: 0,
                isNew = o["is_new"].b() ?: false,
                title = title,
                text = text,
                image = release?.get("image").s() ?: profile?.get("avatar").s(),
                releaseId = release?.get("id").l(),
                profileId = if (type == "friend") profile?.get("id").l() else null
            )
        }
    }
}
