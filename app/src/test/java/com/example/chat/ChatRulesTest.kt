package com.example.chat

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ChatRulesTest {

    @Test
    fun rolePermissions_enforceOwnerAdminMemberHierarchy() {
        // Edit / Add
        assertTrue(ChatRules.canEditGroup(MemberRole.OWNER))
        assertTrue(ChatRules.canEditGroup(MemberRole.ADMIN))
        assertFalse(ChatRules.canEditGroup(MemberRole.MEMBER))

        assertTrue(ChatRules.canAddMember(MemberRole.OWNER))
        assertTrue(ChatRules.canAddMember(MemberRole.ADMIN))
        assertFalse(ChatRules.canAddMember(MemberRole.MEMBER))

        // Kick rules (admin cannot kick owner or fellow admin)
        assertTrue(ChatRules.canKickMember(MemberRole.OWNER, MemberRole.ADMIN))
        assertTrue(ChatRules.canKickMember(MemberRole.OWNER, MemberRole.MEMBER))
        assertFalse(ChatRules.canKickMember(MemberRole.OWNER, MemberRole.OWNER))
        assertTrue(ChatRules.canKickMember(MemberRole.ADMIN, MemberRole.MEMBER))
        assertFalse(ChatRules.canKickMember(MemberRole.ADMIN, MemberRole.OWNER))
        assertFalse(ChatRules.canKickMember(MemberRole.ADMIN, MemberRole.ADMIN))
        assertFalse(ChatRules.canKickMember(MemberRole.MEMBER, MemberRole.MEMBER))

        // Promote/demote & delete (owner only)
        assertTrue(ChatRules.canToggleAdmin(MemberRole.OWNER, MemberRole.MEMBER))
        assertTrue(ChatRules.canToggleAdmin(MemberRole.OWNER, MemberRole.ADMIN))
        assertFalse(ChatRules.canToggleAdmin(MemberRole.OWNER, MemberRole.OWNER))
        assertFalse(ChatRules.canToggleAdmin(MemberRole.ADMIN, MemberRole.MEMBER))

        assertTrue(ChatRules.canDeleteGroup(MemberRole.OWNER))
        assertFalse(ChatRules.canDeleteGroup(MemberRole.ADMIN))
        assertFalse(ChatRules.canDeleteGroup(MemberRole.MEMBER))

        // Leave (admin & member only)
        assertFalse(ChatRules.canLeaveGroup(MemberRole.OWNER))
        assertTrue(ChatRules.canLeaveGroup(MemberRole.ADMIN))
        assertTrue(ChatRules.canLeaveGroup(MemberRole.MEMBER))
    }

    @Test
    fun inviteCode_hasExpectedLengthAndSafeAlphabet() {
        val code = ChatRules.generateInviteCode(8)
        assertEquals(8, code.length)
        assertTrue(code.all { it in "ABCDEFGHJKLMNPQRSTUVWXYZ23456789" })
    }

    @Test
    fun moduleMessageTypes_roundTripRawAndUzbekLabels() {
        assertEquals(ChatMessageType.NOTE, ChatMessageType.fromRaw("note"))
        assertEquals(ChatMessageType.SCHEDULE, ChatMessageType.fromRaw("schedule"))
        assertEquals(ChatMessageType.LECTURE, ChatMessageType.fromRaw("lecture"))
        assertEquals(ChatMessageType.LIBRARY, ChatMessageType.fromRaw("library"))
        assertEquals(ChatMessageType.FOCUS_INVITE, ChatMessageType.fromRaw("focus_invite"))
        assertEquals(ChatMessageType.TEXT, ChatMessageType.fromRaw("unknown"))
        assertEquals("Focus", ChatMessageType.FOCUS_INVITE.labelUz)
    }

    @Test
    fun privateGroup_allowsOnlyOwnerToAddMembers() {
        assertTrue(ChatRules.canAddMember(MemberRole.OWNER, ConversationType.PRIVATE_GROUP))
        assertFalse(ChatRules.canAddMember(MemberRole.ADMIN, ConversationType.PRIVATE_GROUP))
        assertFalse(ChatRules.canAddMember(MemberRole.MEMBER, ConversationType.PRIVATE_GROUP))

        assertTrue(ChatRules.canAddMember(MemberRole.OWNER, ConversationType.PUBLIC_GROUP))
        assertTrue(ChatRules.canAddMember(MemberRole.ADMIN, ConversationType.PUBLIC_GROUP))
        assertFalse(ChatRules.canAddMember(MemberRole.MEMBER, ConversationType.PUBLIC_GROUP))

        assertFalse(ChatRules.canAddMember(MemberRole.OWNER, ConversationType.DIRECT))
    }

    @Test
    fun quickReactions_containsSixUniqueEmojis() {
        assertEquals(6, ChatRules.QUICK_REACTIONS.size)
        assertEquals(6, ChatRules.QUICK_REACTIONS.toSet().size)
        assertTrue(ChatRules.QUICK_REACTIONS.all { it.isNotBlank() })
    }

    @Test
    fun computeUnreadCount_ignoresOwnReadAndOlderMessages() {
        val msgs = listOf(
            ChatMessage("1", "c1", "me", content = "salom", isRead = false, createdAtMillis = 1000L),
            ChatMessage("2", "c1", "peer", content = "old", isRead = false, createdAtMillis = 900L),
            ChatMessage("3", "c1", "peer", content = "already read", isRead = true, createdAtMillis = 1200L),
            ChatMessage("4", "c1", "peer", content = "new 1", isRead = false, createdAtMillis = 1100L),
            ChatMessage("5", "c1", "peer", content = "new 2", isRead = false, createdAtMillis = 1500L)
        )
        assertEquals(2, ChatRules.computeUnreadCount(msgs, "me", lastReadAtMillis = 1000L))
        assertEquals(0, ChatRules.computeUnreadCount(msgs, "me", lastReadAtMillis = 2000L))
        assertEquals(0, ChatRules.computeUnreadCount(msgs, "", lastReadAtMillis = 0L))
    }

    @Test
    fun formatBadgeCount_capsAt99Plus() {
        assertEquals("", ChatRules.formatBadgeCount(0))
        assertEquals("", ChatRules.formatBadgeCount(-3))
        assertEquals("1", ChatRules.formatBadgeCount(1))
        assertEquals("99", ChatRules.formatBadgeCount(99))
        assertEquals("99+", ChatRules.formatBadgeCount(100))
        assertEquals("99+", ChatRules.formatBadgeCount(245))
    }

    @Test
    fun extractNewMessagesToNotify_filtersOwnMutedNotifiedAndActiveChat() {
        val msgs = listOf(
            ChatMessage("m1", "c1", "peer", content = "notify me", isRead = false, createdAtMillis = 2000L),
            ChatMessage("m2", "c1", "me", content = "own", isRead = false, createdAtMillis = 2100L),
            ChatMessage("m3", "c1", "peer", content = "already notified", isRead = false, createdAtMillis = 2200L),
            ChatMessage("m4", "c_muted", "peer", content = "muted", isRead = false, createdAtMillis = 2300L),
            ChatMessage("m5", "c_active", "peer", content = "active", isRead = false, createdAtMillis = 2400L),
            ChatMessage("m6", "c1", "peer", content = "before read", isRead = false, createdAtMillis = 500L),
            ChatMessage("m7", "c2", "peer", content = "also notify", isRead = false, createdAtMillis = 2500L)
        )
        val result = ChatRules.extractNewMessagesToNotify(
            messages = msgs,
            currentUserId = "me",
            lastReadAtByConversation = mapOf("c1" to 1000L),
            notifiedMessageIds = setOf("m3"),
            mutedConversationIds = setOf("c_muted"),
            activeConversationId = "c_active"
        )
        assertEquals(listOf("m1", "m7"), result.map { it.id })
    }

    @Test
    fun chatUiState_totalUnreadCount_sumsAllConversations() {
        val state = ChatUiState(
            conversations = listOf(
                ChatConversation("1", ConversationType.DIRECT, "Mirshod", unreadCount = 3),
                ChatConversation("2", ConversationType.PUBLIC_GROUP, "Dasturlash", unreadCount = 5),
                ChatConversation("3", ConversationType.PRIVATE_GROUP, "Jamoa", unreadCount = 0)
            )
        )
        assertEquals(8, state.totalUnreadCount)
    }
}
