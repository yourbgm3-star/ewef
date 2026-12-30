package com.example.ui.chat

import android.net.Uri
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.VerticalDivider
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.chat.ChatConversation
import com.example.chat.ChatMember
import com.example.chat.ChatMessage
import com.example.chat.ChatMessageType
import com.example.chat.ChatUiState
import com.example.chat.ConversationType
import com.example.data.ThemeMode
import com.example.profile.UserProfile
import com.example.ui.components.EmeAnimatedIcon
import com.example.ui.components.EmeIconKind
import com.example.ui.profile.GoogleLogoBadge
import com.example.ui.profile.ProfileAvatarImage
import com.example.ui.profile.ProfilePalette
import com.example.ui.profile.profilePalette
import kotlinx.coroutines.delay

@Composable
fun ChatScreen(
    uiState: ChatUiState,
    isDark: Boolean,
    onToggleTheme: (ThemeMode) -> Unit,
    onBack: () -> Unit,
    onSearchQueryChanged: (String) -> Unit,
    onOpenDirectWithUser: (UserProfile) -> Unit,
    onOpenConversation: (ChatConversation) -> Unit,
    onCloseConversation: () -> Unit,
    onComposerTextChanged: (String) -> Unit,
    onSendText: () -> Unit,
    onOpenAttachment: () -> Unit,
    onDismissAttachment: () -> Unit,
    onSendModule: (ChatMessageType, String, String) -> Unit,
    onModuleCardAction: (ChatMessage) -> Unit,
    onToggleReaction: (ChatMessage, String) -> Unit,
    onStartGoogleSignIn: () -> Unit,
    onOpenCreateGroup: () -> Unit,
    onDismissCreateGroup: () -> Unit,
    onCreateGroup: (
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
    onOpenGroupDrawer: () -> Unit,
    onDismissGroupDrawer: () -> Unit,
    onOpenGroupEdit: () -> Unit,
    onDismissGroupEdit: () -> Unit,
    onToggleMuteGroup: () -> Unit,
    onJoinPublicGroup: () -> Unit,
    onUpdateGroup: (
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
    onProcessGroupPhoto: (Uri, String, (String) -> Unit) -> Unit,
    onSearchUsersForMemberPicker: (String) -> Unit,
    onRegenerateInviteCode: () -> Unit,
    onAddMember: (String) -> Unit,
    onKickMember: (ChatMember) -> Unit,
    onToggleAdmin: (ChatMember) -> Unit,
    onLeaveGroup: () -> Unit,
    onDeleteGroup: () -> Unit,
    onConsumeFeedback: () -> Unit,
    modifier: Modifier = Modifier
) {
    val palette = profilePalette(isDark)

    BackHandler {
        if (uiState.activeConversation != null) {
            onCloseConversation()
        } else {
            onBack()
        }
    }

    LaunchedEffect(uiState.feedbackMessage) {
        if (uiState.feedbackMessage != null) {
            delay(2400L)
            onConsumeFeedback()
        }
    }

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(palette.bg)
    ) {
        BoxWithConstraints(
            modifier = Modifier
                .fillMaxSize()
                .statusBarsPadding()
                .navigationBarsPadding()
                .imePadding()
        ) {
            val isSplit = maxWidth >= 700.dp

            if (!uiState.isAuthenticated) {
                ChatSignInRequiredView(
                    palette = palette,
                    onBack = onBack,
                    onStartGoogleSignIn = onStartGoogleSignIn,
                    modifier = Modifier.fillMaxSize()
                )
            } else if (isSplit) {
                Row(modifier = Modifier.fillMaxSize()) {
                    ChatSidebarPane(
                        uiState = uiState,
                        isDark = isDark,
                        palette = palette,
                        onBack = onBack,
                        onToggleTheme = onToggleTheme,
                        onSearchQueryChanged = onSearchQueryChanged,
                        onOpenCreateGroup = onOpenCreateGroup,
                        onOpenDirectWithUser = onOpenDirectWithUser,
                        onOpenConversation = onOpenConversation,
                        modifier = Modifier.width(330.dp).fillMaxHeight()
                    )
                    VerticalDivider(color = palette.border, thickness = 1.dp)
                    Box(modifier = Modifier.weight(1f).fillMaxHeight()) {
                        val active = uiState.activeConversation
                        if (active == null) {
                            EmptyConversationPlaceholder(palette)
                        } else {
                            ActiveConversationPane(
                                conversation = active,
                                uiState = uiState,
                                palette = palette,
                                showBackArrow = false,
                                onBack = onCloseConversation,
                                onOpenGroupDrawer = onOpenGroupDrawer,
                                onComposerTextChanged = onComposerTextChanged,
                                onSendText = onSendText,
                                onOpenAttachment = onOpenAttachment,
                                onModuleCardAction = onModuleCardAction,
                                onToggleReaction = onToggleReaction,
                                onJoinPublicGroup = onJoinPublicGroup
                            )
                        }
                    }
                }
            } else {
                val active = uiState.activeConversation
                if (active == null) {
                    ChatSidebarPane(
                        uiState = uiState,
                        isDark = isDark,
                        palette = palette,
                        onBack = onBack,
                        onToggleTheme = onToggleTheme,
                        onSearchQueryChanged = onSearchQueryChanged,
                        onOpenCreateGroup = onOpenCreateGroup,
                        onOpenDirectWithUser = onOpenDirectWithUser,
                        onOpenConversation = onOpenConversation,
                        modifier = Modifier.fillMaxSize()
                    )
                } else {
                    ActiveConversationPane(
                        conversation = active,
                        uiState = uiState,
                        palette = palette,
                        showBackArrow = true,
                        onBack = onCloseConversation,
                        onOpenGroupDrawer = onOpenGroupDrawer,
                        onComposerTextChanged = onComposerTextChanged,
                        onSendText = onSendText,
                        onOpenAttachment = onOpenAttachment,
                        onModuleCardAction = onModuleCardAction,
                        onToggleReaction = onToggleReaction,
                        onJoinPublicGroup = onJoinPublicGroup
                    )
                }
            }
        }

        AnimatedVisibility(
            visible = uiState.feedbackMessage != null,
            enter = slideInVertically(initialOffsetY = { it }) + fadeIn(),
            exit = slideOutVertically(targetOffsetY = { it }) + fadeOut(),
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .navigationBarsPadding()
                .padding(bottom = 78.dp, start = 20.dp, end = 20.dp)
        ) {
            Surface(
                shape = RoundedCornerShape(14.dp),
                color = if (uiState.isFeedbackError) palette.danger else Color(0xFF0F172A),
                shadowElevation = 10.dp
            ) {
                Text(
                    text = uiState.feedbackMessage.orEmpty(),
                    color = Color.White,
                    fontSize = 13.sp,
                    fontWeight = FontWeight.Medium,
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 11.dp)
                )
            }
        }
        // 1. NEW GROUP -> Fast 2-step Telegram Wizard (Select Members -> Name/Photo/Type)
        AnimatedVisibility(
            visible = uiState.isAuthenticated && uiState.isCreateGroupOpen,
            enter = slideInVertically(initialOffsetY = { it / 3 }) + fadeIn(),
            exit = slideOutVertically(targetOffsetY = { it / 3 }) + fadeOut()
        ) {
            CreateGroupWizardScreen(
                pickerUsers = uiState.memberPickerUsers,
                userEmail = uiState.currentUserEmail,
                palette = palette,
                onProcessPhoto = onProcessGroupPhoto,
                onSearchUsers = onSearchUsersForMemberPicker,
                onBack = onDismissCreateGroup,
                onCreate = onCreateGroup
            )
        }

        val drawerConv = uiState.activeConversation
        val showGroupInfo = uiState.isGroupDrawerOpen &&
            !uiState.isGroupEditOpen &&
            drawerConv != null &&
            drawerConv.type != ConversationType.DIRECT
        val showGroupEdit = uiState.isGroupEditOpen &&
            drawerConv != null &&
            drawerConv.type != ConversationType.DIRECT

        // 2. GROUP SETTINGS/HEADER -> Rich Group Profile Hub (Hero avatar, 4 actions, tabbed A'zolar/Kartalar/Havolalar)
        AnimatedVisibility(
            visible = showGroupInfo,
            enter = slideInVertically(initialOffsetY = { it / 3 }) + fadeIn(),
            exit = slideOutVertically(targetOffsetY = { it / 3 }) + fadeOut()
        ) {
            if (drawerConv != null) {
                GroupInfoScreen(
                    conversation = drawerConv,
                    members = uiState.activeMembers,
                    messages = uiState.activeMessages,
                    pickerUsers = uiState.memberPickerUsers,
                    currentUserId = uiState.currentUserId,
                    savedMessageIds = uiState.savedMessageIds,
                    palette = palette,
                    onBack = onDismissGroupDrawer,
                    onOpenEdit = onOpenGroupEdit,
                    onToggleMute = onToggleMuteGroup,
                    onRegenerateInviteCode = onRegenerateInviteCode,
                    onSearchUsers = onSearchUsersForMemberPicker,
                    onAddMember = onAddMember,
                    onKickMember = onKickMember,
                    onToggleAdmin = onToggleAdmin,
                    onModuleCardAction = onModuleCardAction,
                    onLeaveGroup = onLeaveGroup
                )
            }
        }

        // 3. EDIT PENCIL INSIDE GROUP PROFILE -> Full Telegram-style Edit Screen
        AnimatedVisibility(
            visible = showGroupEdit,
            enter = slideInVertically(initialOffsetY = { it / 3 }) + fadeIn(),
            exit = slideOutVertically(targetOffsetY = { it / 3 }) + fadeOut()
        ) {
            if (drawerConv != null) {
                ChatGroupEditorScreen(
                    isCreateMode = false,
                    conversation = drawerConv,
                    members = uiState.activeMembers,
                    pickerUsers = uiState.memberPickerUsers,
                    currentUserId = uiState.currentUserId,
                    userEmail = uiState.currentUserEmail,
                    palette = palette,
                    onProcessPhoto = onProcessGroupPhoto,
                    onSearchUsers = onSearchUsersForMemberPicker,
                    onBack = onDismissGroupEdit,
                    onCreate = onCreateGroup,
                    onUpdate = onUpdateGroup,
                    onRegenerateInviteCode = onRegenerateInviteCode,
                    onAddMember = onAddMember,
                    onKickMember = onKickMember,
                    onToggleAdmin = onToggleAdmin,
                    onLeaveGroup = onLeaveGroup,
                    onDeleteGroup = onDeleteGroup
                )
            }
        }
    }

    if (uiState.isAttachmentSheetOpen) {
        ModuleAttachmentDialog(
            palette = palette,
            onDismiss = onDismissAttachment,
            onSendModule = onSendModule
        )
    }
}

@Composable
private fun ChatSidebarPane(
    uiState: ChatUiState,
    isDark: Boolean,
    palette: ProfilePalette,
    onBack: () -> Unit,
    onToggleTheme: (ThemeMode) -> Unit,
    onSearchQueryChanged: (String) -> Unit,
    onOpenCreateGroup: () -> Unit,
    onOpenDirectWithUser: (UserProfile) -> Unit,
    onOpenConversation: (ChatConversation) -> Unit,
    modifier: Modifier = Modifier
) {
    Column(modifier = modifier.background(palette.bg)) {
        // Header
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            IconButton(onClick = onBack, modifier = Modifier.testTag("chat_back_button")) {
                EmeAnimatedIcon(kind = EmeIconKind.CHEVRON_LEFT, tint = palette.textPrimary, size = 20.dp)
            }
            Text(
                text = "Aloqa",
                color = palette.textPrimary,
                fontSize = 20.sp,
                fontWeight = FontWeight.ExtraBold,
                modifier = Modifier.weight(1f)
            )
            IconButton(
                onClick = { onToggleTheme(if (isDark) ThemeMode.LIGHT else ThemeMode.DARK) },
                modifier = Modifier.testTag("chat_theme_toggle")
            ) {
                EmeAnimatedIcon(
                    kind = if (isDark) EmeIconKind.SUN else EmeIconKind.MOON,
                    tint = palette.textPrimary,
                    size = 18.dp
                )
            }
            IconButton(onClick = onOpenCreateGroup, modifier = Modifier.testTag("chat_new_group_button")) {
                Surface(
                    shape = CircleShape,
                    color = palette.accent,
                    modifier = Modifier.size(34.dp)
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        EmeAnimatedIcon(kind = EmeIconKind.ADD, tint = Color.White, size = 18.dp)
                    }
                }
            }
        }

        // Search input
        OutlinedTextField(
            value = uiState.searchQuery,
            onValueChange = onSearchQueryChanged,
            placeholder = { Text("@username / guruh", color = palette.textTertiary, fontSize = 13.5.sp) },
            leadingIcon = { EmeAnimatedIcon(kind = EmeIconKind.SEARCH, tint = palette.textTertiary, size = 17.dp) },
            singleLine = true,
            shape = CircleShape,
            colors = OutlinedTextFieldDefaults.colors(
                focusedBorderColor = palette.accent,
                unfocusedBorderColor = palette.border,
                focusedContainerColor = palette.card,
                unfocusedContainerColor = palette.card,
                focusedTextColor = palette.textPrimary,
                unfocusedTextColor = palette.textPrimary
            ),
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp)
                .testTag("chat_search_input")
        )

        Spacer(Modifier.height(8.dp))

        val hasSearch = uiState.searchQuery.trim().isNotEmpty()
        LazyColumn(
            modifier = Modifier.weight(1f),
            contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            if (hasSearch) {
                if (uiState.searchResults.users.isNotEmpty()) {
                    item {
                        Text(
                            text = "Foydalanuvchilar",
                            color = palette.textTertiary,
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Bold,
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                        )
                    }
                    items(uiState.searchResults.users, key = { "u_${it.id}" }) { user ->
                        Surface(
                            shape = RoundedCornerShape(14.dp),
                            color = palette.card,
                            modifier = Modifier.fillMaxWidth().clickable { onOpenDirectWithUser(user) }
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 9.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                ProfileAvatarImage(user.avatarUrl, "", user.fullName, palette, 38.dp)
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(user.fullName, color = palette.textPrimary, fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
                                    Text("@${user.username}", color = palette.accent, fontSize = 12.sp)
                                }
                            }
                        }
                    }
                }
                if (uiState.searchResults.publicGroups.isNotEmpty()) {
                    item {
                        Text(
                            text = "Guruhlar",
                            color = palette.textTertiary,
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Bold,
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                        )
                    }
                    items(uiState.searchResults.publicGroups, key = { "g_${it.id}" }) { grp ->
                        ConversationListRow(grp, false, palette) { onOpenConversation(grp) }
                    }
                }
            } else {
                items(uiState.conversations, key = { it.id }) { conv ->
                    ConversationListRow(
                        conversation = conv,
                        selected = uiState.activeConversation?.id == conv.id,
                        palette = palette,
                        onClick = { onOpenConversation(conv) }
                    )
                }
            }
        }
    }
}

@Composable
private fun ActiveConversationPane(
    conversation: ChatConversation,
    uiState: ChatUiState,
    palette: ProfilePalette,
    showBackArrow: Boolean,
    onBack: () -> Unit,
    onOpenGroupDrawer: () -> Unit,
    onComposerTextChanged: (String) -> Unit,
    onSendText: () -> Unit,
    onOpenAttachment: () -> Unit,
    onModuleCardAction: (ChatMessage) -> Unit,
    onToggleReaction: (ChatMessage, String) -> Unit,
    onJoinPublicGroup: () -> Unit
) {
    val listState = rememberLazyListState()
    var reactionTargetMessageId by remember { mutableStateOf<String?>(null) }
    val reactionsAllowed = conversation.type == ConversationType.DIRECT || conversation.reactionsAll

    LaunchedEffect(conversation.id) {
        reactionTargetMessageId = null
    }

    LaunchedEffect(uiState.activeMessages.size) {
        if (uiState.activeMessages.isNotEmpty()) {
            listState.animateScrollToItem(uiState.activeMessages.lastIndex)
        }
    }

    Column(modifier = Modifier.fillMaxSize().background(palette.bg)) {
        // Conversation Header
        Surface(color = palette.card) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable(enabled = conversation.type != ConversationType.DIRECT) { onOpenGroupDrawer() }
                    .padding(horizontal = 10.dp, vertical = 9.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                if (showBackArrow) {
                    IconButton(onClick = onBack) {
                        EmeAnimatedIcon(kind = EmeIconKind.CHEVRON_LEFT, tint = palette.textPrimary, size = 20.dp)
                    }
                }
                if (conversation.type != ConversationType.DIRECT &&
                    conversation.avatarLocalPath.isBlank() &&
                    conversation.avatarUrl.isBlank() &&
                    conversation.emojiBadge.isNotBlank()
                ) {
                    Box(
                        modifier = Modifier
                            .size(38.dp)
                            .clip(CircleShape)
                            .background(palette.accentSoft),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(text = conversation.emojiBadge, fontSize = 18.sp)
                    }
                } else {
                    ProfileAvatarImage(
                        avatarUrl = conversation.avatarUrl,
                        localPath = conversation.avatarLocalPath,
                        displayName = conversation.title,
                        palette = palette,
                        size = 38.dp
                    )
                }
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = conversation.title,
                        color = palette.textPrimary,
                        fontSize = 15.sp,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = when {
                            conversation.type == ConversationType.DIRECT && conversation.username.isNotBlank() ->
                                "@${conversation.username}"
                            conversation.type == ConversationType.PUBLIC_GROUP -> "Ommaviy"
                            conversation.type == ConversationType.PRIVATE_GROUP -> "Yopiq"
                            else -> if (uiState.realtimeConnected) "Jonli" else ""
                        },
                        color = if (uiState.realtimeConnected) palette.success else palette.textTertiary,
                        fontSize = 11.5.sp
                    )
                }
                if (conversation.type != ConversationType.DIRECT) {
                    IconButton(onClick = onOpenGroupDrawer) {
                        EmeAnimatedIcon(kind = EmeIconKind.SETTINGS_GEAR, tint = palette.textSecondary, size = 18.dp)
                    }
                }
            }
        }
        HorizontalDivider(color = palette.border)

        // Messages List
        LazyColumn(
            state = listState,
            modifier = Modifier.weight(1f).fillMaxWidth(),
            contentPadding = PaddingValues(horizontal = 14.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            items(uiState.activeMessages, key = { it.id }) { msg ->
                ChatMessageBubble(
                    message = msg,
                    isMine = msg.senderId == uiState.currentUserId,
                    showSender = conversation.type != ConversationType.DIRECT,
                    isSaved = msg.id in uiState.savedMessageIds,
                    currentUserId = uiState.currentUserId,
                    isReactionPickerOpen = reactionTargetMessageId == msg.id,
                    reactionsAllowed = reactionsAllowed,
                    palette = palette,
                    onMessageTap = {
                        reactionTargetMessageId = if (reactionTargetMessageId == msg.id) null else msg.id
                    },
                    onToggleReaction = { emoji ->
                        onToggleReaction(msg, emoji)
                        reactionTargetMessageId = null
                    },
                    onModuleAction = { onModuleCardAction(msg) }
                )
            }
        }

        // Composer OR Public Group Join bar
        HorizontalDivider(color = palette.border)
        if (conversation.type == ConversationType.PUBLIC_GROUP && !conversation.isJoined) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(palette.card)
                    .padding(14.dp)
            ) {
                Button(
                    onClick = onJoinPublicGroup,
                    shape = RoundedCornerShape(14.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = palette.accent, contentColor = Color.White),
                    modifier = Modifier.fillMaxWidth().height(50.dp).testTag("chat_join_group_button")
                ) {
                    Text("Qo'shilish", fontSize = 15.sp, fontWeight = FontWeight.Bold)
                }
            }
        } else {
            Surface(color = palette.card) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 10.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    IconButton(onClick = onOpenAttachment, modifier = Modifier.testTag("chat_attach_button")) {
                        Surface(
                            shape = CircleShape,
                            color = palette.cardMuted,
                            border = BorderStroke(1.dp, palette.border),
                            modifier = Modifier.size(36.dp)
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                EmeAnimatedIcon(kind = EmeIconKind.ADD, tint = palette.accent, size = 18.dp)
                            }
                        }
                    }
                    OutlinedTextField(
                        value = uiState.composerText,
                        onValueChange = onComposerTextChanged,
                        placeholder = { Text("Xabar...", color = palette.textTertiary, fontSize = 14.sp) },
                        singleLine = true,
                        shape = CircleShape,
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedBorderColor = palette.accent,
                            unfocusedBorderColor = palette.border,
                            focusedContainerColor = palette.cardMuted,
                            unfocusedContainerColor = palette.cardMuted,
                            focusedTextColor = palette.textPrimary,
                            unfocusedTextColor = palette.textPrimary
                        ),
                        modifier = Modifier.weight(1f).testTag("chat_composer_input")
                    )
                    IconButton(
                        onClick = onSendText,
                        enabled = uiState.composerText.isNotBlank() && !uiState.isSending,
                        modifier = Modifier.testTag("chat_send_button")
                    ) {
                        Surface(
                            shape = CircleShape,
                            color = if (uiState.composerText.isNotBlank()) palette.accent else palette.cardMuted,
                            modifier = Modifier.size(38.dp)
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                EmeAnimatedIcon(
                                    kind = EmeIconKind.SEND,
                                    tint = if (uiState.composerText.isNotBlank()) Color.White else palette.textTertiary,
                                    size = 18.dp
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun ChatSignInRequiredView(
    palette: ProfilePalette,
    onBack: () -> Unit,
    onStartGoogleSignIn: () -> Unit,
    modifier: Modifier = Modifier
) {
    Column(modifier = modifier.background(palette.bg)) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            IconButton(onClick = onBack, modifier = Modifier.testTag("chat_signin_back_button")) {
                EmeAnimatedIcon(kind = EmeIconKind.CHEVRON_LEFT, tint = palette.textPrimary, size = 20.dp)
            }
            Text(
                text = "Aloqa",
                color = palette.textPrimary,
                fontSize = 20.sp,
                fontWeight = FontWeight.ExtraBold,
                textAlign = TextAlign.Center,
                modifier = Modifier.weight(1f)
            )
            Spacer(Modifier.size(48.dp))
        }

        Box(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
                .padding(horizontal = 24.dp),
            contentAlignment = Alignment.Center
        ) {
            Surface(
                shape = RoundedCornerShape(24.dp),
                color = palette.card,
                border = BorderStroke(1.dp, palette.border),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier.padding(horizontal = 24.dp, vertical = 32.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(14.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .size(64.dp)
                            .clip(CircleShape)
                            .background(palette.accentSoft),
                        contentAlignment = Alignment.Center
                    ) {
                        EmeAnimatedIcon(
                            kind = EmeIconKind.LOCK_CHECK,
                            tint = palette.accent,
                            size = 28.dp
                        )
                    }
                    Text(
                        text = "Ro'yxatdan o'tish talab qilinadi",
                        color = palette.textPrimary,
                        fontSize = 18.sp,
                        fontWeight = FontWeight.Bold,
                        textAlign = TextAlign.Center
                    )
                    Text(
                        text = "Aloqa bo'limidan foydalanish uchun Google hisobingiz bilan kiring.",
                        color = palette.textSecondary,
                        fontSize = 13.5.sp,
                        textAlign = TextAlign.Center,
                        lineHeight = 19.sp
                    )
                    Spacer(Modifier.height(4.dp))
                    Button(
                        onClick = onStartGoogleSignIn,
                        shape = RoundedCornerShape(14.dp),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = palette.cardMuted,
                            contentColor = palette.textPrimary
                        ),
                        border = BorderStroke(1.dp, palette.border),
                        elevation = ButtonDefaults.buttonElevation(defaultElevation = 0.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(52.dp)
                            .testTag("chat_google_sign_in_button")
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            GoogleLogoBadge(size = 20.dp)
                            Text(
                                text = "Google orqali kirish",
                                fontSize = 15.sp,
                                fontWeight = FontWeight.SemiBold,
                                color = palette.textPrimary
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun EmptyConversationPlaceholder(palette: ProfilePalette) {
    Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
        Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Box(
                modifier = Modifier.size(56.dp).clip(CircleShape).background(palette.accentSoft),
                contentAlignment = Alignment.Center
            ) {
                EmeAnimatedIcon(kind = EmeIconKind.SEND, tint = palette.accent, size = 24.dp)
            }
            Text("Suhbat tanlang", color = palette.textSecondary, fontSize = 14.5.sp, fontWeight = FontWeight.Medium)
        }
    }
}
