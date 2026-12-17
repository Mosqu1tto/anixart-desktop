package com.anixart.desktop.data.model

enum class FriendState {
    NONE, FRIENDS,
    INCOMING,
    OUTGOING;

    companion object {
        fun of(myId: Long, otherId: Long, status: Int?): FriendState = when (status) {
            2 -> FRIENDS
            0 -> if (myId < otherId) OUTGOING else INCOMING
            1 -> if (myId < otherId) INCOMING else OUTGOING
            else -> NONE
        }
    }
}

data class FriendResult(val state: FriendState? = null, val error: String? = null)

data class ProfilePage(val items: List<CommentProfile>, val total: Int)
