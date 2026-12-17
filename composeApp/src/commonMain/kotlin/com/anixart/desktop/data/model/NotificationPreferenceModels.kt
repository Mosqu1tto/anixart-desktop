package com.anixart.desktop.data.model

import kotlinx.serialization.json.*

data class NotificationPreferences(
    val episodes: Boolean = false,
    val firstEpisodeOnly: Boolean = false,
    val relatedReleases: Boolean = false,
    val articles: Boolean = false,
    val comments: Boolean = false,
    val myCollectionComments: Boolean = false,
    val myArticleComments: Boolean = false,
    val reportProcess: Boolean = false,
    val releaseTypes: Boolean = false,
    val statuses: Set<Int> = emptySet(),
    val types: Set<Long> = emptySet()
) {
    companion object {
        private val STATUS_NAMES = mapOf(
            "STATUS_WATCHING" to 1, "STATUS_PLAN" to 2, "STATUS_COMPLETED" to 3, "STATUS_HOLD_ON" to 4, "STATUS_DROPPED" to 5
        )

        private fun JsonElement.intOrNull(): Int? = (this as? JsonPrimitive)?.let { p -> p.intOrNull ?: STATUS_NAMES[p.content] }

        fun fromJson(o: JsonObject): NotificationPreferences {
            fun b(k: String) = (o[k] as? JsonPrimitive)?.booleanOrNull ?: false
            val statuses = (o["profileStatusNotificationPreferences"] as? JsonArray).orEmpty().mapNotNull { e ->
                e.intOrNull() ?: (e as? JsonObject)?.let { obj ->
                    obj["status"]?.let { s -> s.intOrNull() ?: (s as? JsonObject)?.get("value")?.intOrNull() } ?: obj["value"]?.intOrNull()
                }
            }.toSet()
            val types = (o["profileTypeNotificationPreferences"] as? JsonArray).orEmpty().mapNotNull { e ->
                (e as? JsonPrimitive)?.longOrNull ?: (e as? JsonObject)?.let { obj ->
                    ((obj["type"] as? JsonObject)?.get("id") as? JsonPrimitive)?.longOrNull
                        ?: (obj["type"] as? JsonPrimitive)?.longOrNull
                        ?: (obj["type_id"] as? JsonPrimitive)?.longOrNull
                }
            }.toSet()
            return NotificationPreferences(
                episodes = b("is_episode_notifications_enabled"),
                firstEpisodeOnly = b("is_first_episode_notification_enabled"),
                relatedReleases = b("is_related_release_notifications_enabled"),
                articles = b("is_article_notifications_enabled"),
                comments = b("is_comment_notifications_enabled"),
                myCollectionComments = b("is_my_collection_comment_notifications_enabled"),
                myArticleComments = b("is_my_article_comment_notifications_enabled"),
                reportProcess = b("is_report_process_notifications_enabled"),
                releaseTypes = b("is_release_type_notifications_enabled"),
                statuses = statuses,
                types = types
            )
        }
    }
}
