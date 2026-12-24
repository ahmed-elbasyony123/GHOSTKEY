package com.ghostkey.app.ui.screens.chats

import com.ghostkey.app.ui.strings.ArStrings
import com.ghostkey.app.ui.strings.EnStrings
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Regression cover for the Saved Messages overflow menu.
 *
 * Reported bug: opening the overflow menu in Saved Messages offered "Delete Contact", copied
 * from a normal chat. For a self-chat that item reached `deleteContact`, which clears the
 * saved notes, so the label and the effect were both wrong.
 */
class ChatOverflowActionsTest {

    @Test
    fun groupConversationOffersLeaveGroup() {
        assertEquals(
            ChatDestructiveAction.LEAVE_GROUP,
            destructiveChatAction(isGroup = true, isSelfChat = false)
        )
    }

    @Test
    fun savedMessagesOffersTurnOffNotDeleteContact() {
        assertEquals(
            ChatDestructiveAction.TURN_OFF_SAVED_MESSAGES,
            destructiveChatAction(isGroup = false, isSelfChat = true)
        )
    }

    @Test
    fun directChatOffersDeleteContact() {
        assertEquals(
            ChatDestructiveAction.DELETE_CONTACT,
            destructiveChatAction(isGroup = false, isSelfChat = false)
        )
    }

    @Test
    fun savedMessagesNeverResolvesToDeleteContact() {
        for (isGroup in listOf(false, true)) {
            assertNotEquals(
                "Saved Messages must never expose Delete Contact",
                ChatDestructiveAction.DELETE_CONTACT,
                destructiveChatAction(isGroup = isGroup, isSelfChat = true)
            )
        }
    }

    @Test
    fun everyConversationKindHasADestructiveAction() {
        val combinations = listOf(false to false, false to true, true to false, true to true)
        for ((isGroup, isSelfChat) in combinations) {
            val action = destructiveChatAction(isGroup = isGroup, isSelfChat = isSelfChat)
            assertTrue(
                "No destructive action for isGroup=$isGroup isSelfChat=$isSelfChat",
                action in ChatDestructiveAction.entries
            )
        }
    }

    @Test
    fun savedMessagesWordingExistsInBothLocales() {
        assertTrue(EnStrings.turnOffSavedMessagesAction.isNotBlank())
        assertTrue(ArStrings.turnOffSavedMessagesAction.isNotBlank())
        assertTrue(EnStrings.turnOffSavedMessagesConfirmTitle.isNotBlank())
        assertTrue(ArStrings.turnOffSavedMessagesConfirmTitle.isNotBlank())
        assertTrue(EnStrings.turnOffSavedMessagesConfirmBody.isNotBlank())
        assertTrue(ArStrings.turnOffSavedMessagesConfirmBody.isNotBlank())
    }

    @Test
    fun turnOffWordingDoesNotClaimToDelete() {
        assertNotEquals(EnStrings.deleteContactAction, EnStrings.turnOffSavedMessagesAction)
        assertTrue(
            "Confirmation must say nothing is deleted",
            EnStrings.turnOffSavedMessagesConfirmBody.contains("Nothing is deleted")
        )
    }
}
