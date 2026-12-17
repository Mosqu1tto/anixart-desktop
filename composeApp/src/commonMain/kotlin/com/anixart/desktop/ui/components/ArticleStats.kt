package com.anixart.desktop.ui.components

import androidx.compose.runtime.mutableStateMapOf
import com.anixart.desktop.data.model.ArticleItem

data class ArticleStats(val vote: Int, val voteCount: Int, val commentCount: Int, val at: Long)

object ArticleStatsStore {
    private val changes = mutableStateMapOf<Long, ArticleStats>()

    fun of(a: ArticleItem): ArticleStats =
        changes[a.id]?.takeIf { it.at >= a.fetchedAt } ?: ArticleStats(a.vote, a.voteCount, a.commentCount, a.fetchedAt)

    fun publish(a: ArticleItem) { changes[a.id] = of(a) }

    fun vote(a: ArticleItem, target: Int) {
        val s = of(a)
        val new = if (s.vote == target) 0 else target
        changes[a.id] = s.copy(vote = new, voteCount = s.voteCount + weight(new) - weight(s.vote), at = System.nanoTime())
    }

    fun set(id: Long, stats: ArticleStats) { changes[id] = stats.copy(at = System.nanoTime()) }

    fun addComments(a: ArticleItem, delta: Int) {
        val s = of(a)
        set(a.id, s.copy(commentCount = (s.commentCount + delta).coerceAtLeast(0)))
    }

    fun clear() = changes.clear()

    private fun weight(vote: Int) = when (vote) { 2 -> 1; 1 -> -1; else -> 0 }
}

object SubscriptionStore {
    private val changes = mutableStateMapOf<Long, Boolean>()
    fun of(id: Long, fallback: Boolean) = changes[id] ?: fallback
    fun set(id: Long, value: Boolean) { changes[id] = value }
    fun clear() = changes.clear()
}
