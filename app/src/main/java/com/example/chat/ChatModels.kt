package com.example.chat

import androidx.compose.ui.graphics.Color
import com.example.profile.UserProfile
import java.security.SecureRandom

enum class ConversationType(val raw: String) {
    DIRECT("direct"),
    PUBLIC_GROUP("public_group"),
    PRIVATE_GROUP("private_group");

    companion object {
        fun fromRaw(raw: String?): ConversationType =
            entries.firstOrNull { it.raw == raw } ?: DIRECT
    }
}

enum class MemberRole(val raw: String, val badgeUz: String) {
    OWNER("owner", "Egasi"),
    ADMIN("admin", "Admin"),
    MEMBER("member", "A'zo");

    companion object {
        fun fromRaw(raw: String?): MemberRole =
            entries.firstOrNull { it.raw == raw } ?: MEMBER
    }
}

enum class ChatMessageType(
    val raw: String,
    val labelUz: String,
    val actionLabelUz: String,
    val accentHex: Long
) {
    TEXT("text", "Matn", "", 0xFF3B82F6),
    NOTE("note", "Eslatma", "Qo'shish", 0xFFF59E0B),
    SCHEDULE("schedule", "Dars jadvali", "Saqlash", 0xFFEC4899),
    LECTURE("lecture", "Ma'ruza", "Saqlash", 0xFF8B5CF6),
    LIBRARY("library", "Kutubxona", "Saqlash", 0xFF10B981),
    FOCUS_INVITE("focus_invite", "Focus", "Qo'shilish", 0xFF3B82F6);

    val accentColor: Color
        get() = Color(accentHex)

    companion object {
        fun fromRaw(raw: String?): ChatMessageType =
            entries.firstOrNull { it.raw == raw } ?: TEXT
    }
}

data class GroupPermissionItem(
    val key: String,
    val labelUz: String
)

data class ChatConversation(
    val id: String,
    val type: ConversationType,
    val title: String,
    val description: String = "",
    val username: String = "",
    val avatarUrl: String = "",
    val avatarLocalPath: String = "",
    val emojiBadge: String = "",
    val ownerId: String = "",
    val inviteCode: String = "",
    val peerUserId: String = "",
    val peerProfile: UserProfile? = null,
    val isJoined: Boolean = true,
    val myRole: MemberRole = MemberRole.MEMBER,
    val lastMessagePreview: String = "",
    val updatedAtMillis: Long = 0L,
    val memberCount: Int = 0,
    val chatHistoryVisible: Boolean = false,
    val topicsEnabled: Boolean = false,
    val reactionsAll: Boolean = true,
    val welcomeEnabled: Boolean = false,
    val isMuted: Boolean = false,
    val unreadCount: Int = 0,
    val disabledPermissions: Set<String> = ChatRules.DEFAULT_DISABLED_PERMISSIONS
) {
    val permissionsGrantedCount: Int
        get() = (ChatRules.ALL_PERMISSIONS.size - disabledPermissions.count { key ->
            ChatRules.ALL_PERMISSIONS.any { it.key == key }
        }).coerceIn(0, ChatRules.ALL_PERMISSIONS.size)

    val permissionsTotalCount: Int
        get() = ChatRules.ALL_PERMISSIONS.size
}

data class ChatMember(
    val id: String,
    val conversationId: String,
    val userId: String,
    val role: MemberRole,
    val profile: UserProfile,
    val joinedAtMillis: Long = 0L
)

data class ChatMessage(
    val id: String,
    val conversationId: String,
    val senderId: String,
    val senderName: String = "",
    val content: String,
    val type: ChatMessageType = ChatMessageType.TEXT,
    val metadata: Map<String, String> = emptyMap(),
    val isRead: Boolean = false,
    val createdAtMillis: Long = System.currentTimeMillis(),
    val reactions: Map<String, Set<String>> = emptyMap()
)

data class ChatSearchResults(
    val users: List<UserProfile> = emptyList(),
    val publicGroups: List<ChatConversation> = emptyList()
)

data class ChatUiState(
    val isAuthenticated: Boolean = false,
    val isDemoMode: Boolean = false,
    val isLoading: Boolean = false,
    val isSearching: Boolean = false,
    val isSending: Boolean = false,
    val currentUserId: String = "",
    val currentUserName: String = "",
    val currentUserEmail: String = "",
    val searchQuery: String = "",
    val conversations: List<ChatConversation> = emptyList(),
    val searchResults: ChatSearchResults = ChatSearchResults(),
    val memberPickerUsers: List<UserProfile> = emptyList(),
    val activeConversation: ChatConversation? = null,
    val activeMembers: List<ChatMember> = emptyList(),
    val activeMessages: List<ChatMessage> = emptyList(),
    val composerText: String = "",
    val isAttachmentSheetOpen: Boolean = false,
    val isCreateGroupOpen: Boolean = false,
    val isGroupDrawerOpen: Boolean = false,
    val isGroupEditOpen: Boolean = false,
    val savedMessageIds: Set<String> = emptySet(),
    val bookmarkedMessageIds: Set<String> = emptySet(),
    val realtimeConnected: Boolean = false,
    val schemaWarning: String? = null,
    val feedbackMessage: String? = null,
    val isFeedbackError: Boolean = false
) {
    val totalUnreadCount: Int
        get() = conversations.sumOf { it.unreadCount }.coerceAtLeast(0)
}

object ChatRules {
    private val random = SecureRandom()
    private val CODE_CHARS = "ABCDEFGHJKLMNPQRSTUVWXYZ23456789"

    val QUICK_REACTIONS: List<String> = listOf("👍", "❤️", "😂", "😮", "🔥", "👏")

    val ALL_PERMISSIONS: List<GroupPermissionItem> = listOf(
        GroupPermissionItem("send_messages", "Xabar yuborish"),
        GroupPermissionItem("send_media", "Rasm va video"),
        GroupPermissionItem("send_files", "Fayllar yuborish"),
        GroupPermissionItem("send_links", "Havola yuborish"),
        GroupPermissionItem("send_voice", "Ovozli xabarlar"),
        GroupPermissionItem("send_notes", "Eslatma kartalari"),
        GroupPermissionItem("send_schedule", "Dars jadvali kartalari"),
        GroupPermissionItem("send_lectures", "Ma'ruza kartalari"),
        GroupPermissionItem("send_library", "Kutubxona kartalari"),
        GroupPermissionItem("send_focus", "Focus takliflari"),
        GroupPermissionItem("send_reactions", "Reaksiyalar"),
        GroupPermissionItem("create_topics", "Mavzu yaratish"),
        GroupPermissionItem("send_polls", "So'rovnomalar"),
        GroupPermissionItem("add_members", "A'zo qo'shish"),
        GroupPermissionItem("pin_messages", "Xabarlarni qadash")
    )

    val DEFAULT_DISABLED_PERMISSIONS: Set<String> = setOf("pin_messages")

    fun generateInviteCode(length: Int = 8): String {
        return buildString(length) {
            repeat(length) {
                append(CODE_CHARS[random.nextInt(CODE_CHARS.length)])
            }
        }
    }

    fun canEditGroup(actorRole: MemberRole): Boolean =
        actorRole == MemberRole.OWNER || actorRole == MemberRole.ADMIN

    fun canAddMember(actorRole: MemberRole): Boolean =
        actorRole == MemberRole.OWNER || actorRole == MemberRole.ADMIN

    /**
     * Private groups strictly allow ONLY the group owner to add users directly.
     * Public groups allow both owner and admins to add members.
     */
    fun canAddMember(actorRole: MemberRole, conversationType: ConversationType): Boolean {
        return when (conversationType) {
            ConversationType.PRIVATE_GROUP -> actorRole == MemberRole.OWNER
            ConversationType.PUBLIC_GROUP -> actorRole == MemberRole.OWNER || actorRole == MemberRole.ADMIN
            ConversationType.DIRECT -> false
        }
    }

    fun canKickMember(actorRole: MemberRole, targetRole: MemberRole): Boolean {
        return when (actorRole) {
            MemberRole.OWNER -> targetRole != MemberRole.OWNER
            MemberRole.ADMIN -> targetRole == MemberRole.MEMBER
            MemberRole.MEMBER -> false
        }
    }

    fun canToggleAdmin(actorRole: MemberRole, targetRole: MemberRole): Boolean =
        actorRole == MemberRole.OWNER && targetRole != MemberRole.OWNER

    fun canDeleteGroup(actorRole: MemberRole): Boolean =
        actorRole == MemberRole.OWNER

    fun canLeaveGroup(actorRole: MemberRole): Boolean =
        actorRole == MemberRole.ADMIN || actorRole == MemberRole.MEMBER

    fun computeUnreadCount(
        messages: List<ChatMessage>,
        currentUserId: String,
        lastReadAtMillis: Long
    ): Int {
        if (currentUserId.isBlank()) return 0
        return messages.count { msg ->
            msg.senderId != currentUserId &&
                !msg.isRead &&
                msg.createdAtMillis > lastReadAtMillis
        }
    }

    fun formatBadgeCount(count: Int): String = when {
        count <= 0 -> ""
        count > 99 -> "99+"
        else -> count.toString()
    }

    fun messagePreviewText(message: ChatMessage): String {
        return when (message.type) {
            ChatMessageType.TEXT -> message.content.trim().ifBlank { "Yangi xabar" }
            else -> "${message.type.labelUz} · ${message.content.trim()}".trimEnd(' ', '·')
        }
    }

    fun extractNewMessagesToNotify(
        messages: List<ChatMessage>,
        currentUserId: String,
        lastReadAtByConversation: Map<String, Long>,
        notifiedMessageIds: Set<String>,
        mutedConversationIds: Set<String>,
        activeConversationId: String?
    ): List<ChatMessage> {
        if (currentUserId.isBlank()) return emptyList()
        return messages
            .filter { msg ->
                msg.senderId != currentUserId &&
                    !msg.isRead &&
                    msg.id.isNotBlank() &&
                    msg.id !in notifiedMessageIds &&
                    msg.conversationId !in mutedConversationIds &&
                    msg.conversationId != activeConversationId &&
                    msg.createdAtMillis > (lastReadAtByConversation[msg.conversationId] ?: 0L)
            }
            .sortedBy { it.createdAtMillis }
    }
}
