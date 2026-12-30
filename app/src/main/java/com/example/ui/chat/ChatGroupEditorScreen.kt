package com.example.ui.chat

import android.net.Uri
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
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
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.outlined.AddAPhoto
import androidx.compose.material.icons.outlined.AdminPanelSettings
import androidx.compose.material.icons.outlined.ChatBubbleOutline
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.FavoriteBorder
import androidx.compose.material.icons.outlined.FormatListBulleted
import androidx.compose.material.icons.outlined.Group
import androidx.compose.material.icons.outlined.Link
import androidx.compose.material.icons.outlined.Logout
import androidx.compose.material.icons.outlined.PeopleOutline
import androidx.compose.material.icons.outlined.SentimentSatisfied
import androidx.compose.material.icons.outlined.VpnKey
import androidx.compose.material.icons.outlined.WavingHand
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import com.example.chat.ChatConversation
import com.example.chat.ChatMember
import com.example.chat.ChatRules
import com.example.chat.ConversationType
import com.example.chat.MemberRole
import com.example.profile.ProfileValidator
import com.example.profile.UserProfile
import com.example.ui.profile.ProfilePalette
import java.io.File

private val QUICK_GROUP_EMOJIS = listOf("📚", "💻", "🎯", "🔥", "🚀", "🧠", "⚡", "🎓")

/**
 * Full-screen Telegram-style Group Creation & Edit screen matching the user's reference layout.
 */
@Composable
internal fun ChatGroupEditorScreen(
    isCreateMode: Boolean,
    conversation: ChatConversation?,
    members: List<ChatMember>,
    pickerUsers: List<UserProfile>,
    currentUserId: String,
    userEmail: String,
    palette: ProfilePalette,
    onProcessPhoto: (Uri, String, (String) -> Unit) -> Unit,
    onSearchUsers: (String) -> Unit,
    onBack: () -> Unit,
    onCreate: (
        title: String,
        description: String,
        isPublic: Boolean,
        username: String,
        avatarLocalPath: String,
        emojiBadge: String,
        chatHistoryVisible: Boolean,
        topicsEnabled: Boolean,
        reactionsAll: Boolean,
        welcomeEnabled: Boolean,
        disabledPermissions: Set<String>,
        initialMemberUsernames: List<String>
    ) -> Unit,
    onUpdate: (
        title: String,
        description: String,
        isPublic: Boolean,
        username: String,
        avatarLocalPath: String,
        emojiBadge: String,
        chatHistoryVisible: Boolean,
        topicsEnabled: Boolean,
        reactionsAll: Boolean,
        welcomeEnabled: Boolean,
        disabledPermissions: Set<String>
    ) -> Unit,
    onRegenerateInviteCode: () -> Unit,
    onAddMember: (String) -> Unit,
    onKickMember: (ChatMember) -> Unit,
    onToggleAdmin: (ChatMember) -> Unit,
    onLeaveGroup: () -> Unit,
    onDeleteGroup: () -> Unit,
    modifier: Modifier = Modifier
) {
    val myRole = if (isCreateMode) MemberRole.OWNER else (conversation?.myRole ?: MemberRole.MEMBER)
    val canEdit = isCreateMode || ChatRules.canEditGroup(myRole)
    val isOwner = isCreateMode || myRole == MemberRole.OWNER

    var title by remember(conversation?.id, isCreateMode) {
        mutableStateOf(if (isCreateMode) "" else conversation?.title.orEmpty())
    }
    var description by remember(conversation?.id, isCreateMode) {
        mutableStateOf(if (isCreateMode) "" else conversation?.description.orEmpty())
    }
    var isPublic by remember(conversation?.id, isCreateMode) {
        mutableStateOf(if (isCreateMode) false else conversation?.type == ConversationType.PUBLIC_GROUP)
    }
    var username by remember(conversation?.id, isCreateMode) {
        mutableStateOf(if (isCreateMode) "" else conversation?.username.orEmpty())
    }
    var avatarLocalPath by remember(conversation?.id, isCreateMode) {
        mutableStateOf(if (isCreateMode) "" else conversation?.avatarLocalPath.orEmpty())
    }
    var emojiBadge by remember(conversation?.id, isCreateMode) {
        mutableStateOf(if (isCreateMode) "" else conversation?.emojiBadge.orEmpty())
    }
    var chatHistoryVisible by remember(conversation?.id, isCreateMode) {
        mutableStateOf(if (isCreateMode) false else (conversation?.chatHistoryVisible ?: false))
    }
    var topicsEnabled by remember(conversation?.id, isCreateMode) {
        mutableStateOf(if (isCreateMode) false else (conversation?.topicsEnabled ?: false))
    }
    var reactionsAll by remember(conversation?.id, isCreateMode) {
        mutableStateOf(if (isCreateMode) true else (conversation?.reactionsAll ?: true))
    }
    var welcomeEnabled by remember(conversation?.id, isCreateMode) {
        mutableStateOf(if (isCreateMode) false else (conversation?.welcomeEnabled ?: false))
    }
    var disabledPermissions by remember(conversation?.id, isCreateMode) {
        mutableStateOf(
            if (isCreateMode) ChatRules.DEFAULT_DISABLED_PERMISSIONS
            else (conversation?.disabledPermissions ?: ChatRules.DEFAULT_DISABLED_PERMISSIONS)
        )
    }
    var pendingMembers by remember(isCreateMode) { mutableStateOf<List<String>>(emptyList()) }

    var showEmojiPicker by remember { mutableStateOf(false) }
    var showTypeDialog by remember { mutableStateOf(false) }
    var showPermissionsDialog by remember { mutableStateOf(false) }
    var showInviteDialog by remember { mutableStateOf(false) }
    var showAdminsDialog by remember { mutableStateOf(false) }
    var showMembersDialog by remember { mutableStateOf(false) }
    var confirmDelete by remember { mutableStateOf(false) }
    var titleFocused by remember { mutableStateOf(false) }

    val photoPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri ->
        if (uri != null) {
            onProcessPhoto(uri, conversation?.id ?: "new_group") { path ->
                avatarLocalPath = path
            }
        }
    }

    BackHandler(onBack = onBack)

    val usernameInvalid = isPublic && ProfileValidator.validateUsername(username, userEmail) != null
    val canSubmit = canEdit && title.trim().length >= 2 && !usernameInvalid

    val grantedPermissions = ChatRules.ALL_PERMISSIONS.size - disabledPermissions.count { key ->
        ChatRules.ALL_PERMISSIONS.any { it.key == key }
    }
    val adminCount = if (isCreateMode) 1 else members.count {
        it.role == MemberRole.OWNER || it.role == MemberRole.ADMIN
    }.coerceAtLeast(1)
    val memberCount = if (isCreateMode) 1 + pendingMembers.size else members.size.coerceAtLeast(conversation?.memberCount ?: 1)

    val screenBg = if (palette.isDark) Color(0xFF070C17) else Color(0xFFF2F4F8)
    val cardBg = if (palette.isDark) Color(0xFF10192B) else Color(0xFFFFFFFF)
    val dividerColor = if (palette.isDark) Color(0xFF20304C) else Color(0xFFEAECEF)
    val telegramBlue = Color(0xFF2B8CEE)

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(screenBg)
            .statusBarsPadding()
            .navigationBarsPadding()
            .imePadding()
    ) {
        // Floating pill Top Bar matching reference screenshot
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
                    .testTag("group_editor_back")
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

            Text(
                text = if (isCreateMode) "Yangi guruh" else "Tahrirlash",
                color = palette.textPrimary,
                fontSize = 18.sp,
                fontWeight = FontWeight.Bold
            )

            if (canEdit) {
                Surface(
                    shape = CircleShape,
                    color = if (canSubmit) cardBg else cardBg.copy(alpha = 0.6f),
                    border = if (palette.isDark) BorderStroke(1.dp, palette.border) else null,
                    shadowElevation = if (palette.isDark) 0.dp else 4.dp,
                    onClick = {
                        if (isCreateMode) {
                            onCreate(
                                title,
                                description,
                                isPublic,
                                username,
                                avatarLocalPath,
                                emojiBadge,
                                chatHistoryVisible,
                                topicsEnabled,
                                reactionsAll,
                                welcomeEnabled,
                                disabledPermissions,
                                pendingMembers
                            )
                        } else {
                            onUpdate(
                                title,
                                description,
                                isPublic,
                                username,
                                avatarLocalPath,
                                emojiBadge,
                                chatHistoryVisible,
                                topicsEnabled,
                                reactionsAll,
                                welcomeEnabled,
                                disabledPermissions
                            )
                        }
                    },
                    enabled = canSubmit,
                    modifier = Modifier
                        .height(48.dp)
                        .testTag(if (isCreateMode) "chat_create_group_confirm" else "group_editor_save")
                ) {
                    Box(
                        modifier = Modifier.padding(horizontal = 20.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = if (isCreateMode) "Yaratish" else "Saqlash",
                            color = if (canSubmit) palette.textPrimary else palette.textTertiary,
                            fontSize = 15.sp,
                            fontWeight = FontWeight.Bold
                        )
                    }
                }
            } else {
                Spacer(Modifier.size(48.dp))
            }
        }

        LazyColumn(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth(),
            contentPadding = PaddingValues(start = 14.dp, end = 14.dp, top = 4.dp, bottom = 28.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            // CARD 1: Avatar + Name + Set Photo + Description
            item {
                EditorCard(palette = palette, cardBg = cardBg) {
                    Column(modifier = Modifier.fillMaxWidth()) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 16.dp, vertical = 14.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(16.dp)
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(62.dp)
                                    .clip(CircleShape)
                                    .background(Color(0xFF4291E8))
                                    .clickable(enabled = canEdit) {
                                        photoPicker.launch(
                                            PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                                        )
                                    },
                                contentAlignment = Alignment.Center
                            ) {
                                val hasLocalFile = avatarLocalPath.isNotBlank() && File(avatarLocalPath).exists()
                                val remoteUrl = if (isCreateMode) "" else conversation?.avatarUrl.orEmpty()
                                when {
                                    hasLocalFile -> {
                                        AsyncImage(
                                            model = File(avatarLocalPath),
                                            contentDescription = "Guruh rasmi",
                                            contentScale = ContentScale.Crop,
                                            modifier = Modifier.fillMaxSize()
                                        )
                                    }
                                    remoteUrl.isNotBlank() -> {
                                        AsyncImage(
                                            model = remoteUrl,
                                            contentDescription = "Guruh rasmi",
                                            contentScale = ContentScale.Crop,
                                            modifier = Modifier.fillMaxSize()
                                        )
                                    }
                                    emojiBadge.isNotBlank() -> {
                                        Text(text = emojiBadge, fontSize = 28.sp)
                                    }
                                    else -> {
                                        Text(
                                            text = title.trim().firstOrNull()?.uppercase() ?: "G",
                                            color = Color.White,
                                            fontSize = 24.sp,
                                            fontWeight = FontWeight.Bold
                                        )
                                    }
                                }
                            }

                            Column(modifier = Modifier.weight(1f)) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Box(modifier = Modifier.weight(1f)) {
                                        if (title.isEmpty()) {
                                            Text(
                                                text = "Guruh nomi",
                                                color = palette.textTertiary,
                                                fontSize = 17.sp
                                            )
                                        }
                                        BasicTextField(
                                            value = title,
                                            onValueChange = { if (canEdit) title = it.take(50) },
                                            enabled = canEdit,
                                            singleLine = true,
                                            textStyle = TextStyle(
                                                color = palette.textPrimary,
                                                fontSize = 17.sp,
                                                fontWeight = FontWeight.Medium
                                            ),
                                            cursorBrush = SolidColor(telegramBlue),
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .onFocusChanged { titleFocused = it.isFocused }
                                                .testTag("group_editor_name_input")
                                        )
                                    }
                                    if (canEdit) {
                                        Box(
                                            modifier = Modifier
                                                .size(48.dp)
                                                .clip(CircleShape)
                                                .clickable { showEmojiPicker = !showEmojiPicker },
                                            contentAlignment = Alignment.Center
                                        ) {
                                            Icon(
                                                imageVector = Icons.Outlined.SentimentSatisfied,
                                                contentDescription = "Belgi",
                                                tint = palette.textSecondary,
                                                modifier = Modifier.size(23.dp)
                                            )
                                        }
                                    }
                                }
                                HorizontalDivider(
                                    color = if (titleFocused) telegramBlue else dividerColor,
                                    thickness = if (titleFocused) 1.8.dp else 1.dp
                                )
                            }
                        }

                        AnimatedVisibility(visible = showEmojiPicker && canEdit) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .horizontalScroll(rememberScrollState())
                                    .padding(start = 16.dp, end = 16.dp, bottom = 10.dp),
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                QUICK_GROUP_EMOJIS.forEach { emoji ->
                                    val selected = emojiBadge == emoji
                                    Surface(
                                        shape = CircleShape,
                                        color = if (selected) palette.accentSoft else palette.cardMuted,
                                        border = if (selected) BorderStroke(1.dp, telegramBlue) else null,
                                        onClick = {
                                            emojiBadge = if (selected) "" else emoji
                                            avatarLocalPath = ""
                                        },
                                        modifier = Modifier.size(48.dp)
                                    ) {
                                        Box(contentAlignment = Alignment.Center) {
                                            Text(text = emoji, fontSize = 20.sp)
                                        }
                                    }
                                }
                            }
                        }

                        HorizontalDivider(color = dividerColor, thickness = 0.7.dp)

                        // Set Photo row
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(min = 54.dp)
                                .clickable(enabled = canEdit) {
                                    photoPicker.launch(
                                        PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                                    )
                                }
                                .padding(horizontal = 20.dp, vertical = 12.dp)
                                .testTag("group_editor_set_photo"),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(20.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.AddAPhoto,
                                contentDescription = "Rasm qo'yish",
                                tint = telegramBlue,
                                modifier = Modifier.size(22.dp)
                            )
                            Text(
                                text = if (avatarLocalPath.isNotBlank()) "Rasmni almashtirish" else "Rasm qo'yish",
                                color = telegramBlue,
                                fontSize = 16.sp,
                                fontWeight = FontWeight.Medium
                            )
                        }

                        HorizontalDivider(color = dividerColor, thickness = 0.7.dp)

                        // Description row
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 20.dp, vertical = 16.dp)
                        ) {
                            if (description.isEmpty()) {
                                Text(
                                    text = "Tavsif (ixtiyoriy)",
                                    color = palette.textTertiary,
                                    fontSize = 15.5.sp
                                )
                            }
                            BasicTextField(
                                value = description,
                                onValueChange = { if (canEdit) description = it.take(150) },
                                enabled = canEdit,
                                maxLines = 3,
                                textStyle = TextStyle(
                                    color = palette.textPrimary,
                                    fontSize = 15.5.sp
                                ),
                                cursorBrush = SolidColor(telegramBlue),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("group_editor_desc_input")
                            )
                        }
                    }
                }
            }

            // CARD 2: Group Type, Chat History, Topics
            item {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    EditorCard(palette = palette, cardBg = cardBg) {
                        Column(modifier = Modifier.fillMaxWidth()) {
                            EditorRow(
                                icon = Icons.Outlined.Group,
                                label = "Guruh turi",
                                trailingText = if (isPublic) "Ommaviy" else "Yopiq",
                                trailingColor = telegramBlue,
                                palette = palette,
                                onClick = { showTypeDialog = true },
                                testTag = "group_editor_type_row"
                            )
                            HorizontalDivider(
                                color = dividerColor,
                                thickness = 0.7.dp,
                                modifier = Modifier.padding(start = 62.dp)
                            )
                            EditorRow(
                                icon = Icons.Outlined.ChatBubbleOutline,
                                label = "Xabarlar tarixi",
                                trailingText = if (chatHistoryVisible) "Ko'rinadi" else "Yashirin",
                                trailingColor = telegramBlue,
                                palette = palette,
                                onClick = { if (canEdit) chatHistoryVisible = !chatHistoryVisible },
                                testTag = "group_editor_history_row"
                            )
                            HorizontalDivider(
                                color = dividerColor,
                                thickness = 0.7.dp,
                                modifier = Modifier.padding(start = 62.dp)
                            )
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .heightIn(min = 56.dp)
                                    .clickable(enabled = canEdit) { topicsEnabled = !topicsEnabled }
                                    .padding(horizontal = 20.dp, vertical = 6.dp)
                                    .testTag("group_editor_topics_row"),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(20.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Outlined.FormatListBulleted,
                                    contentDescription = "Mavzular",
                                    tint = palette.textPrimary,
                                    modifier = Modifier.size(22.dp)
                                )
                                Text(
                                    text = "Mavzular",
                                    color = palette.textPrimary,
                                    fontSize = 16.sp,
                                    modifier = Modifier.weight(1f)
                                )
                                Switch(
                                    checked = topicsEnabled,
                                    onCheckedChange = { if (canEdit) topicsEnabled = it },
                                    enabled = canEdit,
                                    colors = SwitchDefaults.colors(
                                        checkedThumbColor = Color.White,
                                        checkedTrackColor = telegramBlue,
                                        uncheckedThumbColor = Color.White,
                                        uncheckedTrackColor = if (palette.isDark) Color(0xFF334155) else Color(0xFFA0AEB8),
                                        uncheckedBorderColor = Color.Transparent
                                    )
                                )
                            }
                        }
                    }

                    Text(
                        text = if (isPublic) {
                            "Ommaviy guruh @${username.ifBlank { "nomi" }} orqali topiladi. Mavzular guruhni bo'limlarga ajratadi."
                        } else {
                            "Yopiq guruhga a'zolarni egasi o'zi qo'shadi. Mavzular guruhni bo'limlarga ajratadi."
                        },
                        color = palette.textSecondary,
                        fontSize = 12.5.sp,
                        lineHeight = 17.sp,
                        modifier = Modifier.padding(horizontal = 16.dp)
                    )
                }
            }

            // CARD 3: Reactions, Welcome Message, Permissions, Invite Links, Administrators, Members
            item {
                EditorCard(palette = palette, cardBg = cardBg) {
                    Column(modifier = Modifier.fillMaxWidth()) {
                        EditorRow(
                            icon = Icons.Outlined.FavoriteBorder,
                            label = "Reaksiyalar",
                            trailingText = if (reactionsAll) "Barchasi" else "O'chiq",
                            trailingColor = telegramBlue,
                            palette = palette,
                            onClick = { if (canEdit) reactionsAll = !reactionsAll },
                            testTag = "group_editor_reactions_row"
                        )
                        HorizontalDivider(
                            color = dividerColor,
                            thickness = 0.7.dp,
                            modifier = Modifier.padding(start = 62.dp)
                        )
                        EditorRow(
                            icon = Icons.Outlined.WavingHand,
                            label = "Salomlashuv xabari",
                            trailingText = if (welcomeEnabled) "Yoniq" else "O'chiq",
                            trailingColor = telegramBlue,
                            palette = palette,
                            onClick = { if (canEdit) welcomeEnabled = !welcomeEnabled },
                            testTag = "group_editor_welcome_row"
                        )
                        HorizontalDivider(
                            color = dividerColor,
                            thickness = 0.7.dp,
                            modifier = Modifier.padding(start = 62.dp)
                        )
                        EditorRow(
                            icon = Icons.Outlined.VpnKey,
                            label = "Ruxsatlar",
                            trailingText = "$grantedPermissions/${ChatRules.ALL_PERMISSIONS.size}",
                            trailingColor = telegramBlue,
                            palette = palette,
                            onClick = { showPermissionsDialog = true },
                            testTag = "group_editor_permissions_row"
                        )
                        HorizontalDivider(
                            color = dividerColor,
                            thickness = 0.7.dp,
                            modifier = Modifier.padding(start = 62.dp)
                        )
                        EditorRow(
                            icon = Icons.Outlined.Link,
                            label = "Taklif havolasi",
                            trailingText = if (isPublic) "@" else "1",
                            trailingColor = telegramBlue,
                            palette = palette,
                            onClick = { showInviteDialog = true },
                            testTag = "group_editor_invite_row"
                        )
                        HorizontalDivider(
                            color = dividerColor,
                            thickness = 0.7.dp,
                            modifier = Modifier.padding(start = 62.dp)
                        )
                        EditorRow(
                            icon = Icons.Outlined.AdminPanelSettings,
                            label = "Administratorlar",
                            trailingText = "$adminCount",
                            trailingColor = telegramBlue,
                            palette = palette,
                            onClick = { showAdminsDialog = true },
                            testTag = "group_editor_admins_row"
                        )
                        HorizontalDivider(
                            color = dividerColor,
                            thickness = 0.7.dp,
                            modifier = Modifier.padding(start = 62.dp)
                        )
                        EditorRow(
                            icon = Icons.Outlined.PeopleOutline,
                            label = "A'zolar",
                            trailingText = "$memberCount",
                            trailingColor = telegramBlue,
                            palette = palette,
                            onClick = { showMembersDialog = true },
                            testTag = "group_editor_members_row"
                        )
                    }
                }
            }

            // CARD 4: Leave / Delete actions (Edit mode only)
            if (!isCreateMode && (ChatRules.canLeaveGroup(myRole) || ChatRules.canDeleteGroup(myRole))) {
                item {
                    EditorCard(palette = palette, cardBg = cardBg) {
                        Column(modifier = Modifier.fillMaxWidth()) {
                            if (ChatRules.canLeaveGroup(myRole)) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .heightIn(min = 56.dp)
                                        .clickable(onClick = onLeaveGroup)
                                        .padding(horizontal = 20.dp, vertical = 12.dp)
                                        .testTag("group_editor_leave"),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(20.dp)
                                ) {
                                    Icon(
                                        imageVector = Icons.Outlined.Logout,
                                        contentDescription = "Guruhdan chiqish",
                                        tint = palette.danger,
                                        modifier = Modifier.size(22.dp)
                                    )
                                    Text(
                                        text = "Guruhdan chiqish",
                                        color = palette.danger,
                                        fontSize = 16.sp,
                                        fontWeight = FontWeight.Medium
                                    )
                                }
                            }
                            if (ChatRules.canDeleteGroup(myRole)) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .heightIn(min = 56.dp)
                                        .clickable { confirmDelete = true }
                                        .padding(horizontal = 20.dp, vertical = 12.dp)
                                        .testTag("group_editor_delete"),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(20.dp)
                                ) {
                                    Icon(
                                        imageVector = Icons.Outlined.DeleteOutline,
                                        contentDescription = "Guruhni o'chirish",
                                        tint = palette.danger,
                                        modifier = Modifier.size(22.dp)
                                    )
                                    Text(
                                        text = "Guruhni o'chirish",
                                        color = palette.danger,
                                        fontSize = 16.sp,
                                        fontWeight = FontWeight.Medium
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    if (showTypeDialog) {
        GroupTypeEditorDialog(
            palette = palette,
            isPublic = isPublic,
            username = username,
            userEmail = userEmail,
            canEdit = canEdit,
            onDismiss = { showTypeDialog = false },
            onConfirm = { nextPublic, nextUsername ->
                isPublic = nextPublic
                username = if (nextPublic) nextUsername else ""
            }
        )
    }

    if (showPermissionsDialog) {
        GroupPermissionsDialog(
            palette = palette,
            disabledPermissions = disabledPermissions,
            canEdit = canEdit,
            onDismiss = { showPermissionsDialog = false },
            onTogglePermission = { key ->
                disabledPermissions = if (key in disabledPermissions) {
                    disabledPermissions - key
                } else {
                    disabledPermissions + key
                }
            }
        )
    }

    if (showInviteDialog) {
        GroupInviteLinkDialog(
            palette = palette,
            isPublic = isPublic,
            username = username,
            inviteCode = conversation?.inviteCode.orEmpty(),
            isOwner = isOwner,
            onDismiss = { showInviteDialog = false },
            onRegenerateCode = onRegenerateInviteCode
        )
    }

    if (showAdminsDialog) {
        GroupMembersDialog(
            palette = palette,
            title = "Administratorlar",
            adminsOnly = true,
            conversationType = if (isPublic) ConversationType.PUBLIC_GROUP else ConversationType.PRIVATE_GROUP,
            myRole = myRole,
            currentUserId = currentUserId,
            members = members,
            pickerUsers = pickerUsers,
            pendingUsernames = pendingMembers,
            isCreateMode = isCreateMode,
            onSearchUsers = onSearchUsers,
            onAddMemberUsername = {},
            onRemovePendingUsername = {},
            onKickMember = onKickMember,
            onToggleAdmin = onToggleAdmin,
            onDismiss = { showAdminsDialog = false }
        )
    }

    if (showMembersDialog) {
        GroupMembersDialog(
            palette = palette,
            title = "A'zolar",
            adminsOnly = false,
            conversationType = if (isPublic) ConversationType.PUBLIC_GROUP else ConversationType.PRIVATE_GROUP,
            myRole = myRole,
            currentUserId = currentUserId,
            members = members,
            pickerUsers = pickerUsers,
            pendingUsernames = pendingMembers,
            isCreateMode = isCreateMode,
            onSearchUsers = onSearchUsers,
            onAddMemberUsername = { uname ->
                val clean = ProfileValidator.normalizeUsernameInput(uname)
                if (clean.isNotBlank()) {
                    if (isCreateMode) {
                        if (clean !in pendingMembers) pendingMembers = pendingMembers + clean
                    } else {
                        onAddMember(clean)
                    }
                }
            },
            onRemovePendingUsername = { uname ->
                pendingMembers = pendingMembers.filterNot { it == uname }
            },
            onKickMember = onKickMember,
            onToggleAdmin = onToggleAdmin,
            onDismiss = { showMembersDialog = false }
        )
    }

    if (confirmDelete) {
        AlertDialog(
            onDismissRequest = { confirmDelete = false },
            containerColor = palette.card,
            title = {
                Text(
                    text = "Guruhni o'chirish?",
                    color = palette.textPrimary,
                    fontWeight = FontWeight.Bold
                )
            },
            text = {
                Text(
                    text = "Guruh va undagi barcha xabarlar o'chiriladi.",
                    color = palette.textSecondary,
                    fontSize = 13.5.sp
                )
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        confirmDelete = false
                        onDeleteGroup()
                    }
                ) {
                    Text("O'chirish", color = palette.danger, fontWeight = FontWeight.Bold)
                }
            },
            dismissButton = {
                TextButton(onClick = { confirmDelete = false }) {
                    Text("Bekor", color = palette.textSecondary)
                }
            }
        )
    }
}

@Composable
private fun EditorCard(
    palette: ProfilePalette,
    cardBg: Color,
    content: @Composable () -> Unit
) {
    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .then(
                if (!palette.isDark) {
                    Modifier.shadow(
                        elevation = 6.dp,
                        shape = RoundedCornerShape(22.dp),
                        ambientColor = Color(0x0E0F172A),
                        spotColor = Color(0x0A0F172A)
                    )
                } else {
                    Modifier
                }
            ),
        shape = RoundedCornerShape(22.dp),
        color = cardBg,
        border = if (palette.isDark) BorderStroke(1.dp, palette.border) else null,
        content = content
    )
}

@Composable
private fun EditorRow(
    icon: ImageVector,
    label: String,
    trailingText: String,
    trailingColor: Color,
    palette: ProfilePalette,
    onClick: () -> Unit,
    testTag: String
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 56.dp)
            .clickable(onClick = onClick)
            .padding(horizontal = 20.dp, vertical = 12.dp)
            .testTag(testTag),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(20.dp)
    ) {
        Icon(
            imageVector = icon,
            contentDescription = label,
            tint = palette.textPrimary,
            modifier = Modifier.size(22.dp)
        )
        Text(
            text = label,
            color = palette.textPrimary,
            fontSize = 16.sp,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f)
        )
        Text(
            text = trailingText,
            color = trailingColor,
            fontSize = 15.5.sp,
            fontWeight = FontWeight.Medium
        )
    }
}
