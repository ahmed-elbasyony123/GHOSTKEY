package com.ghostkey.app.ui.screens.chats

/**
 * The single destructive action offered by a conversation's overflow menu.
 *
 * The chat screen serves three kinds of conversation, and the destructive item has to say
 * what it actually does to each one:
 *  - a group is left and deleted,
 *  - Saved Messages is a self-chat with no contact behind it, so the only honest action is
 *    turning Saved Messages off again,
 *  - a direct chat deletes the contact.
 *
 * Saved Messages previously fell through to [DELETE_CONTACT], which read as "Delete Contact"
 * and, for a self-chat, cleared the saved notes instead.
 */
internal enum class ChatDestructiveAction {
    LEAVE_GROUP,
    TURN_OFF_SAVED_MESSAGES,
    DELETE_CONTACT
}

internal fun destructiveChatAction(isGroup: Boolean, isSelfChat: Boolean): ChatDestructiveAction = when {
    isGroup -> ChatDestructiveAction.LEAVE_GROUP
    isSelfChat -> ChatDestructiveAction.TURN_OFF_SAVED_MESSAGES
    else -> ChatDestructiveAction.DELETE_CONTACT
}
