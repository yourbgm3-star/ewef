package com.example.ui.chat

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.outlined.Check
import androidx.compose.material.icons.outlined.ContentCopy
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material.icons.outlined.Link
import androidx.compose.material.icons.outlined.Lock
import androidx.compose.material.icons.outlined.Logout
import androidx.compose.material.icons.outlined.NotificationsActive
import androidx.compose.material.icons.outlined.NotificationsOff
import androidx.compose.material.icons.outlined.PersonAddAlt
import androidx.compose.material.icons.outlined.Public
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import com.example.chat.ChatConversation
import com.example.chat.ChatMember
import com.example.chat.ChatMessage
import com.example.chat.ChatMessageType
import com.example.chat.ChatRules
import com.example.chat.ConversationType
import com.example.chat.MemberRole
import com.example.profile.UserProfile
import com.example.ui.components.EmeAnimatedIcon
import com.example.ui.profile.ProfileAvatarImage
import com.example.ui.profile.ProfilePalette
import java.io.File

/**
 * Rich Telegram-style Group Profile Hub opened when tapping the group header / settings button.
 * Distinct from BOTH the Create Group Wizard AND the full Edit Group screen.
 * Tapping the top-right Edit pencil opens ChatGroupEditorScreen (Telegram Edit layout).
 */
@Composable
internal fun GroupInfoScreen(
    conversation: ChatConversation,
    members: List<ChatMember>,
    messages: List<ChatMessage>,
    pickerUsers: List<UserProfile>,
    currentUserId: String,
    savedMessageIds: Set<String>,
    palette: ProfilePalette,
    onBack: () -> Unit,
    onOpenEdit: () -> Unit,
    onToggleMute: () -> Unit,
    onRegenerateInviteCode: () -> Unit,
    onSearchUsers: (String) -> Unit,
    onAddMember: (String) -> Unit,
    onKickMember: (ChatMember) -> Unit,
    onToggleAdmin: (ChatMember) -> Unit,
    onModuleCardAction: (ChatMessage) -> Unit,
    onLeaveGroup: () -> Unit,
    modifier: Modifier = Modifier
) {
    @Suppress("DEPRECATION")
    val clipboard = LocalClipboardManager.current
    var activeTab by remember { mutableIntStateOf(0) } // 0=A'zolar, 1=Kartalar, 2=Havolalar
    var showAddMemberSheet by remember { mutableStateOf(false) }
    var showInviteSheet by remember { mutableStateOf(false) }
    var linkCopied by remember { mutableStateOf(false) }

    val canEdit = ChatRules.canEditGroup(conversation.myRole)
    val canAdd = ChatRules.canAddMember(conversation.myRole, conversation.type)
    val isPublic = conversation.type == ConversationType.PUBLIC_GROUP
    val isOwner = conversation.myRole == MemberRole.OWNER

    val sortedMembers = remember(members) {
        members.sortedWith(
            compareBy<ChatMember> {
                when (it.role) {
                    MemberRole.OWNER -> 0
                    MemberRole.ADMIN -> 1
                    MemberRole.MEMBER -> 2
                }
            }.thenBy { it.profile.fullName.lowercase() }
        )
    }

    val sharedCards = remember(messages) {
        messages.filter { it.type != ChatMessageType.TEXT }.reversed()
    }

    val sharedLinks = remember(messages) {
        val urlRegex = Regex("https?://\\S+")
        messages.flatMap { msg ->
            urlRegex.findAll(msg.content).map { it.value to msg.senderName }.toList()
        }.reversed()
    }

    BackHandler(onBack = onBack)

    val screenBg = if (palette.isDark) Color(0xFF070C17) else Color(0xFFF2F4F8)
    val cardBg = if (palette.isDark) Color(0xFF10192B) else Color(0xFFFFFFFF)
    val dividerColor = if (palette.isDark) Color(0xFF20304C) else Color(0xFFEAECEF)
    val telegramBlue = Color(0xFF2B8CEE)

    val linkText = if (isPublic) {
        if (conversation.username.isNotBlank()) "e.me/@${conversation.username}" else "@username"
    } else {
        if (conversation.inviteCode.isNotBlank()) "e.me/join/${conversation.inviteCode}" else "Yopiq guruh"
    }

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(screenBg)
            .statusBarsPadding()
            .navigationBarsPadding()
    ) {
        // Floating Top Bar: Back + Edit Pencil (for Owner/Admin)
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Surface(
                shape = CircleShape,
                color = cardBg,
                border = if (palette.isDark) BorderStroke(1.dp, palette.border) else null,
                shadowElevation = if (palette.isDark) 0.dp else 4.dp,
                onClick = onBack,
                modifier = Modifier
                    .size(48.dp)
                    .testTag("group_info_back")
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Outlined.ArrowBack,
                        contentDescription = "Orqaga",
                        tint = palette.textPrimary,
                        modifier = Modifier.size(22.dp)
                    )
                }
            }

            if (canEdit) {
                Surface(
                    shape = CircleShape,
                    color = cardBg,
                    border = if (palette.isDark) BorderStroke(1.dp, palette.border) else null,
                    shadowElevation = if (palette.isDark) 0.dp else 4.dp,
                    onClick = onOpenEdit,
                    modifier = Modifier
                        .size(48.dp)
                        .testTag("group_info_edit_button")
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(
                            imageVector = Icons.Outlined.Edit,
                            contentDescription = "Tahrirlash",
                            tint = palette.textPrimary,
                            modifier = Modifier.size(21.dp)
                        )
                    }
                }
            } else {
                Spacer(Modifier.size(48.dp))
            }
        }

        LazyColumn(
            modifier = Modifier.weight(1f),
            contentPadding = PaddingValues(start = 14.dp, end = 14.dp, bottom = 28.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            // HERO AVATAR + TITLE + MEMBER COUNT
            item {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(top = 4.dp, bottom = 4.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .size(92.dp)
                            .clip(CircleShape)
                            .background(Color(0xFF4291E8)),
                        contentAlignment = Alignment.Center
                    ) {
                        val hasLocal = conversation.avatarLocalPath.isNotBlank() &&
                            File(conversation.avatarLocalPath).exists()
                        when {
                            hasLocal -> AsyncImage(
                                model = File(conversation.avatarLocalPath),
                                contentDescription = conversation.title,
                                contentScale = ContentScale.Crop,
                                modifier = Modifier.fillMaxSize()
                            )
                            conversation.avatarUrl.isNotBlank() -> AsyncImage(
                                model = conversation.avatarUrl,
                                contentDescription = conversation.title,
                                contentScale = ContentScale.Crop,
                                modifier = Modifier.fillMaxSize()
                            )
                            conversation.emojiBadge.isNotBlank() -> Text(conversation.emojiBadge, fontSize = 40.sp)
                            else -> Text(
                                text = conversation.title.trim().firstOrNull()?.uppercase() ?: "G",
                                color = Color.White,
                                fontSize = 36.sp,
                                fontWeight = FontWeight.Bold
                            )
                        }
                    }

                    Spacer(Modifier.height(4.dp))
                    Text(
                        text = conversation.title,
                        color = palette.textPrimary,
                        fontSize = 22.sp,
                        fontWeight = FontWeight.ExtraBold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = "${members.size.coerceAtLeast(conversation.memberCount)} a'zo · ${
                            if (isPublic) "Ommaviy guruh" else "Yopiq guruh"
                        }",
                        color = palette.textSecondary,
                        fontSize = 13.5.sp
                    )
                }
            }

            // 4 QUICK ACTION PILLS (Telegram style)
            item {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    if (canAdd) {
                        QuickActionPill(
                            icon = Icons.Outlined.PersonAddAlt,
                            label = "Qo'shish",
                            tint = telegramBlue,
                            cardBg = cardBg,
                            palette = palette,
                            onClick = { showAddMemberSheet = true },
                            modifier = Modifier.weight(1f),
                            testTag = "group_info_add_action"
                        )
                    }
                    QuickActionPill(
                        icon = if (conversation.isMuted) Icons.Outlined.NotificationsOff else Icons.Outlined.NotificationsActive,
                        label = if (conversation.isMuted) "Yoqish" else "Ovozsiz",
                        tint = if (conversation.isMuted) palette.textSecondary else telegramBlue,
                        cardBg = cardBg,
                        palette = palette,
                        onClick = onToggleMute,
                        modifier = Modifier.weight(1f),
                        testTag = "group_info_mute_action"
                    )
                    QuickActionPill(
                        icon = Icons.Outlined.Link,
                        label = "Havola",
                        tint = telegramBlue,
                        cardBg = cardBg,
                        palette = palette,
                        onClick = { showInviteSheet = true },
                        modifier = Modifier.weight(1f),
                        testTag = "group_info_link_action"
                    )
                    if (canEdit) {
                        QuickActionPill(
                            icon = Icons.Outlined.Edit,
                            label = "Tahrir",
                            tint = telegramBlue,
                            cardBg = cardBg,
                            palette = palette,
                            onClick = onOpenEdit,
                            modifier = Modifier.weight(1f),
                            testTag = "group_info_edit_action"
                        )
                    } else if (ChatRules.canLeaveGroup(conversation.myRole)) {
                        QuickActionPill(
                            icon = Icons.Outlined.Logout,
                            label = "Chiqish",
                            tint = palette.danger,
                            cardBg = cardBg,
                            palette = palette,
                            onClick = onLeaveGroup,
                            modifier = Modifier.weight(1f),
                            testTag = "group_info_leave_action"
                        )
                    }
                }
            }

            // INFO CARD (Description + Link / Type)
            item {
                InfoCard(cardBg = cardBg, palette = palette) {
                    Column(modifier = Modifier.fillMaxWidth()) {
                        if (conversation.description.isNotBlank()) {
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 18.dp, vertical = 14.dp),
                                verticalArrangement = Arrangement.spacedBy(3.dp)
                            ) {
                                Text(
                                    text = conversation.description,
                                    color = palette.textPrimary,
                                    fontSize = 15.sp,
                                    lineHeight = 20.sp
                                )
                                Text(
                                    text = "Tavsif",
                                    color = palette.textSecondary,
                                    fontSize = 12.sp
                                )
                            }
                            HorizontalDivider(color = dividerColor, thickness = 0.7.dp)
                        }

                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable {
                                    clipboard.setText(AnnotatedString(linkText))
                                    linkCopied = true
                                }
                                .padding(horizontal = 18.dp, vertical = 14.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                Text(
                                    text = linkText,
                                    color = telegramBlue,
                                    fontSize = 15.sp,
                                    fontWeight = FontWeight.Medium,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Text(
                                    text = if (isPublic) "Ommaviy havola" else "Taklif kodi (yopiq guruh)",
                                    color = palette.textSecondary,
                                    fontSize = 12.sp
                                )
                            }
                            Icon(
                                imageVector = if (linkCopied) Icons.Outlined.Check else Icons.Outlined.ContentCopy,
                                contentDescription = "Nusxalash",
                                tint = telegramBlue,
                                modifier = Modifier.size(19.dp)
                            )
                        }

                        HorizontalDivider(color = dividerColor, thickness = 0.7.dp)

                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 18.dp, vertical = 13.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Icon(
                                imageVector = if (isPublic) Icons.Outlined.Public else Icons.Outlined.Lock,
                                contentDescription = null,
                                tint = palette.textSecondary,
                                modifier = Modifier.size(18.dp)
                            )
                            Text(
                                text = if (isPublic) {
                                    "Har kim qidiruv orqali qo'shila oladi"
                                } else {
                                    "Yopiq · a'zolarni faqat egasi qo'shadi"
                                },
                                color = palette.textSecondary,
                                fontSize = 12.5.sp
                            )
                        }
                    }
                }
            }

            // TABBED BOTTOM CARD: A'zolar | Kartalar | Havolalar
            item {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(16.dp))
                        .background(cardBg)
                        .padding(4.dp),
                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    val tabs = listOf(
                        "A'zolar (${sortedMembers.size})",
                        "Kartalar (${sharedCards.size})",
                        "Havolalar (${sharedLinks.size})"
                    )
                    tabs.forEachIndexed { idx, label ->
                        val selected = activeTab == idx
                        Surface(
                            shape = RoundedCornerShape(12.dp),
                            color = if (selected) palette.accentSoft else Color.Transparent,
                            onClick = { activeTab = idx },
                            modifier = Modifier
                                .weight(1f)
                                .heightIn(min = 44.dp)
                        ) {
                            Box(contentAlignment = Alignment.Center, modifier = Modifier.padding(horizontal = 6.dp)) {
                                Text(
                                    text = label,
                                    color = if (selected) telegramBlue else palette.textSecondary,
                                    fontSize = 12.5.sp,
                                    fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }
                    }
                }
            }

            when (activeTab) {
                0 -> {
                    item {
                        InfoCard(cardBg = cardBg, palette = palette) {
                            Column(modifier = Modifier.fillMaxWidth()) {
                                if (canAdd) {
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .heightIn(min = 56.dp)
                                            .clickable { showAddMemberSheet = true }
                                            .padding(horizontal = 18.dp, vertical = 12.dp)
                                            .testTag("group_info_add_member_row"),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(16.dp)
                                    ) {
                                        Icon(
                                            imageVector = Icons.Outlined.PersonAddAlt,
                                            contentDescription = "A'zo qo'shish",
                                            tint = telegramBlue,
                                            modifier = Modifier.size(22.dp)
                                        )
                                        Text(
                                            text = "A'zo qo'shish",
                                            color = telegramBlue,
                                            fontSize = 15.5.sp,
                                            fontWeight = FontWeight.Medium
                                        )
                                    }
                                    HorizontalDivider(
                                        color = dividerColor,
                                        thickness = 0.7.dp,
                                        modifier = Modifier.padding(start = 56.dp)
                                    )
                                }

                                sortedMembers.forEachIndexed { index, member ->
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(horizontal = 16.dp, vertical = 10.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                                    ) {
                                        ProfileAvatarImage(
                                            avatarUrl = member.profile.avatarUrl,
                                            localPath = "",
                                            displayName = member.profile.fullName,
                                            palette = palette,
                                            size = 42.dp
                                        )
                                        Column(modifier = Modifier.weight(1f)) {
                                            Text(
                                                text = member.profile.fullName.ifBlank { "@${member.profile.username}" },
                                                color = palette.textPrimary,
                                                fontSize = 15.sp,
                                                fontWeight = FontWeight.SemiBold,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                            Text(
                                                text = if (member.profile.username.isNotBlank()) "@${member.profile.username}" else "A'zo",
                                                color = palette.textSecondary,
                                                fontSize = 12.sp
                                            )
                                        }
                                        if (member.role != MemberRole.MEMBER) {
                                            Surface(
                                                shape = CircleShape,
                                                color = if (member.role == MemberRole.OWNER) {
                                                    Color(0xFFF59E0B).copy(alpha = 0.14f)
                                                } else {
                                                    palette.accentSoft
                                                }
                                            ) {
                                                Text(
                                                    text = member.role.badgeUz,
                                                    color = if (member.role == MemberRole.OWNER) Color(0xFFD97706) else telegramBlue,
                                                    fontSize = 11.sp,
                                                    fontWeight = FontWeight.Bold,
                                                    modifier = Modifier.padding(horizontal = 9.dp, vertical = 4.dp)
                                                )
                                            }
                                        }
                                        if (member.userId != currentUserId && ChatRules.canKickMember(conversation.myRole, member.role)) {
                                            TextButton(
                                                onClick = { onKickMember(member) },
                                                modifier = Modifier.heightIn(min = 48.dp)
                                            ) {
                                                Text("Chiqar", color = palette.danger, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                                            }
                                        }
                                    }
                                    if (index != sortedMembers.lastIndex) {
                                        HorizontalDivider(
                                            color = dividerColor,
                                            thickness = 0.6.dp,
                                            modifier = Modifier.padding(start = 70.dp)
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
                1 -> {
                    item {
                        InfoCard(cardBg = cardBg, palette = palette) {
                            if (sharedCards.isEmpty()) {
                                Box(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(24.dp),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Text(
                                        text = "Hali modul kartalari ulashilmagan",
                                        color = palette.textSecondary,
                                        fontSize = 13.5.sp
                                    )
                                }
                            } else {
                                Column(modifier = Modifier.fillMaxWidth()) {
                                    sharedCards.forEachIndexed { idx, cardMsg ->
                                        val isSaved = cardMsg.id in savedMessageIds
                                        Row(
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .padding(horizontal = 16.dp, vertical = 12.dp),
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(12.dp)
                                        ) {
                                            Box(
                                                modifier = Modifier
                                                    .size(40.dp)
                                                    .clip(RoundedCornerShape(12.dp))
                                                    .background(cardMsg.type.accentColor.copy(alpha = 0.16f)),
                                                contentAlignment = Alignment.Center
                                            ) {
                                                EmeAnimatedIcon(
                                                    kind = iconForModule(cardMsg.type),
                                                    tint = cardMsg.type.accentColor,
                                                    size = 20.dp
                                                )
                                            }
                                            Column(modifier = Modifier.weight(1f)) {
                                                Text(
                                                    text = cardMsg.metadata["title"].orEmpty().ifBlank { cardMsg.content },
                                                    color = palette.textPrimary,
                                                    fontSize = 14.5.sp,
                                                    fontWeight = FontWeight.SemiBold,
                                                    maxLines = 1,
                                                    overflow = TextOverflow.Ellipsis
                                                )
                                                Text(
                                                    text = cardMsg.type.labelUz +
                                                        (cardMsg.senderName.takeIf { it.isNotBlank() }?.let { " · $it" } ?: ""),
                                                    color = cardMsg.type.accentColor,
                                                    fontSize = 11.5.sp,
                                                    fontWeight = FontWeight.Medium
                                                )
                                            }
                                            TextButton(
                                                onClick = { onModuleCardAction(cardMsg) },
                                                enabled = !isSaved,
                                                modifier = Modifier.heightIn(min = 48.dp)
                                            ) {
                                                Text(
                                                    text = if (isSaved) "Saqlangan ✓" else cardMsg.type.actionLabelUz,
                                                    color = if (isSaved) palette.success else cardMsg.type.accentColor,
                                                    fontSize = 12.5.sp,
                                                    fontWeight = FontWeight.Bold
                                                )
                                            }
                                        }
                                        if (idx != sharedCards.lastIndex) {
                                            HorizontalDivider(
                                                color = dividerColor,
                                                thickness = 0.6.dp,
                                                modifier = Modifier.padding(start = 68.dp)
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
                else -> {
                    item {
                        InfoCard(cardBg = cardBg, palette = palette) {
                            if (sharedLinks.isEmpty()) {
                                Box(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(24.dp),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Text(
                                        text = "Hali havolalar yuborilmagan",
                                        color = palette.textSecondary,
                                        fontSize = 13.5.sp
                                    )
                                }
                            } else {
                                Column(modifier = Modifier.fillMaxWidth()) {
                                    sharedLinks.forEachIndexed { idx, (url, sender) ->
                                        Row(
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .clickable { clipboard.setText(AnnotatedString(url)) }
                                                .padding(horizontal = 16.dp, vertical = 12.dp),
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(12.dp)
                                        ) {
                                            Icon(
                                                imageVector = Icons.Outlined.Link,
                                                contentDescription = null,
                                                tint = telegramBlue,
                                                modifier = Modifier.size(20.dp)
                                            )
                                            Column(modifier = Modifier.weight(1f)) {
                                                Text(
                                                    text = url,
                                                    color = telegramBlue,
                                                    fontSize = 14.sp,
                                                    maxLines = 1,
                                                    overflow = TextOverflow.Ellipsis
                                                )
                                                if (sender.isNotBlank()) {
                                                    Text(sender, color = palette.textSecondary, fontSize = 11.5.sp)
                                                }
                                            }
                                        }
                                        if (idx != sharedLinks.lastIndex) {
                                            HorizontalDivider(color = dividerColor, thickness = 0.6.dp, modifier = Modifier.padding(start = 48.dp))
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    if (showAddMemberSheet) {
        GroupMembersDialog(
            palette = palette,
            title = "A'zo qo'shish",
            adminsOnly = false,
            conversationType = conversation.type,
            myRole = conversation.myRole,
            currentUserId = currentUserId,
            members = members,
            pickerUsers = pickerUsers,
            pendingUsernames = emptyList(),
            isCreateMode = false,
            onSearchUsers = onSearchUsers,
            onAddMemberUsername = onAddMember,
            onRemovePendingUsername = {},
            onKickMember = onKickMember,
            onToggleAdmin = onToggleAdmin,
            onDismiss = { showAddMemberSheet = false }
        )
    }

    if (showInviteSheet) {
        GroupInviteLinkDialog(
            palette = palette,
            isPublic = isPublic,
            username = conversation.username,
            inviteCode = conversation.inviteCode,
            isOwner = isOwner,
            onDismiss = { showInviteSheet = false },
            onRegenerateCode = onRegenerateInviteCode
        )
    }
}

@Composable
private fun InfoCard(
    cardBg: Color,
    palette: ProfilePalette,
    content: @Composable () -> Unit
) {
    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .then(
                if (!palette.isDark) {
                    Modifier.shadow(5.dp, RoundedCornerShape(22.dp), ambientColor = Color(0x0D0F172A))
                } else Modifier
            ),
        shape = RoundedCornerShape(22.dp),
        color = cardBg,
        border = if (palette.isDark) BorderStroke(1.dp, palette.border) else null,
        content = content
    )
}

@Composable
private fun QuickActionPill(
    icon: ImageVector,
    label: String,
    tint: Color,
    cardBg: Color,
    palette: ProfilePalette,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    testTag: String
) {
    Surface(
        shape = RoundedCornerShape(16.dp),
        color = cardBg,
        border = if (palette.isDark) BorderStroke(1.dp, palette.border) else null,
        shadowElevation = if (palette.isDark) 0.dp else 3.dp,
        onClick = onClick,
        modifier = modifier
            .heightIn(min = 66.dp)
            .testTag(testTag)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(vertical = 10.dp, horizontal = 6.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            Icon(
                imageVector = icon,
                contentDescription = label,
                tint = tint,
                modifier = Modifier.size(21.dp)
            )
            Text(
                text = label,
                color = tint,
                fontSize = 11.5.sp,
                fontWeight = FontWeight.SemiBold,
                maxLines = 1
            )
        }
    }
}
