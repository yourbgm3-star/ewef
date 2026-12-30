package com.example.ui.chat

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.chat.ChatConversation
import com.example.chat.ChatMessage
import com.example.chat.ChatMessageType
import com.example.chat.ChatRules
import com.example.chat.ConversationType
import com.example.ui.components.EmeAnimatedIcon
import com.example.ui.components.EmeIconKind
import com.example.ui.profile.ProfileAvatarImage
import com.example.ui.profile.ProfilePalette
import com.example.util.UzbekDateUtils

internal fun iconForModule(type: ChatMessageType): EmeIconKind = when (type) {
    ChatMessageType.NOTE -> EmeIconKind.NOTES
    ChatMessageType.SCHEDULE -> EmeIconKind.CALENDAR
    ChatMessageType.LECTURE -> EmeIconKind.LECTURE_MIC
    ChatMessageType.LIBRARY -> EmeIconKind.LIBRARY
    ChatMessageType.FOCUS_INVITE -> EmeIconKind.FOCUS_TIMER
    ChatMessageType.TEXT -> EmeIconKind.SEND
}

@Composable
internal fun ConversationListRow(
    conversation: ChatConversation,
    selected: Boolean,
    palette: ProfilePalette,
    onClick: () -> Unit
) {
    val bg = when {
        selected -> palette.accentSoft
        else -> Color.Transparent
    }
    Surface(
        shape = RoundedCornerShape(16.dp),
        color = bg,
        border = if (selected) BorderStroke(1.dp, palette.accent.copy(alpha = 0.28f)) else null,
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(11.dp)
        ) {
            if (conversation.type == ConversationType.DIRECT) {
                ProfileAvatarImage(
                    avatarUrl = conversation.avatarUrl,
                    localPath = "",
                    displayName = conversation.title,
                    palette = palette,
                    size = 44.dp
                )
            } else if (conversation.avatarLocalPath.isNotBlank() || conversation.avatarUrl.isNotBlank()) {
                ProfileAvatarImage(
                    avatarUrl = conversation.avatarUrl,
                    localPath = conversation.avatarLocalPath,
                    displayName = conversation.title,
                    palette = palette,
                    size = 44.dp
                )
            } else {
                Box(
                    modifier = Modifier
                        .size(44.dp)
                        .clip(CircleShape)
                        .background(
                            if (conversation.type == ConversationType.PUBLIC_GROUP) {
                                palette.accentSoft
                            } else {
                                Color(0xFF8B5CF6).copy(alpha = 0.16f)
                            }
                        ),
                    contentAlignment = Alignment.Center
                ) {
                    if (conversation.emojiBadge.isNotBlank()) {
                        Text(text = conversation.emojiBadge, fontSize = 20.sp)
                    } else {
                        EmeAnimatedIcon(
                            kind = if (conversation.type == ConversationType.PUBLIC_GROUP) {
                                EmeIconKind.SEND
                            } else {
                                EmeIconKind.LOCK_CHECK
                            },
                            tint = if (conversation.type == ConversationType.PUBLIC_GROUP) {
                                palette.accent
                            } else {
                                Color(0xFF8B5CF6)
                            },
                            size = 20.dp
                        )
                    }
                }
            }

            Column(modifier = Modifier.weight(1f)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = conversation.title,
                        color = palette.textPrimary,
                        fontSize = 14.5.sp,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f)
                    )
                    if (conversation.updatedAtMillis > 0L) {
                        Spacer(Modifier.width(6.dp))
                        Text(
                            text = UzbekDateUtils.formatTime(conversation.updatedAtMillis),
                            color = palette.textTertiary,
                            fontSize = 11.sp
                        )
                    }
                }
                Spacer(Modifier.height(2.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = conversation.lastMessagePreview.ifBlank {
                            when {
                                conversation.username.isNotBlank() -> "@${conversation.username}"
                                conversation.type == ConversationType.PRIVATE_GROUP -> "Yopiq guruh"
                                else -> "Suhbat"
                            }
                        },
                        color = if (conversation.unreadCount > 0) palette.textPrimary else palette.textSecondary,
                        fontSize = 12.5.sp,
                        fontWeight = if (conversation.unreadCount > 0) FontWeight.Medium else FontWeight.Normal,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f)
                    )
                    if (conversation.unreadCount > 0) {
                        Spacer(Modifier.width(8.dp))
                        val badgeLabel = ChatRules.formatBadgeCount(conversation.unreadCount)
                        Surface(
                            shape = CircleShape,
                            color = if (conversation.isMuted) palette.textTertiary else palette.accent,
                            modifier = Modifier.testTag("chat_row_unread_badge_${conversation.id}")
                        ) {
                            Text(
                                text = badgeLabel,
                                color = Color.White,
                                fontSize = 11.sp,
                                fontWeight = FontWeight.Bold,
                                maxLines = 1,
                                modifier = Modifier.padding(
                                    horizontal = if (badgeLabel.length == 1) 6.5.dp else 5.5.dp,
                                    vertical = 2.dp
                                )
                            )
                        }
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun ChatMessageBubble(
    message: ChatMessage,
    isMine: Boolean,
    showSender: Boolean,
    isSaved: Boolean,
    currentUserId: String,
    isReactionPickerOpen: Boolean,
    reactionsAllowed: Boolean,
    palette: ProfilePalette,
    onMessageTap: () -> Unit,
    onToggleReaction: (String) -> Unit,
    onModuleAction: () -> Unit
) {
    Column(
        modifier = Modifier.fillMaxWidth(),
        horizontalAlignment = if (isMine) Alignment.End else Alignment.Start
    ) {
        if (showSender && !isMine && message.senderName.isNotBlank()) {
            Text(
                text = message.senderName,
                color = palette.accent,
                fontSize = 11.sp,
                fontWeight = FontWeight.SemiBold,
                modifier = Modifier.padding(start = 8.dp, bottom = 3.dp)
            )
        }

        // Floating 6-emoji quick reaction picker shown when tapping a message
        AnimatedVisibility(
            visible = isReactionPickerOpen && reactionsAllowed,
            enter = scaleIn(initialScale = 0.85f) + fadeIn(),
            exit = scaleOut(targetScale = 0.85f) + fadeOut()
        ) {
            Surface(
                shape = CircleShape,
                color = palette.card,
                border = BorderStroke(1.dp, palette.border),
                modifier = Modifier
                    .padding(bottom = 6.dp)
                    .shadow(
                        elevation = if (palette.isDark) 4.dp else 10.dp,
                        shape = CircleShape,
                        ambientColor = Color(0x1F0F172A)
                    )
                    .testTag("chat_reaction_picker")
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 6.dp, vertical = 4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(2.dp)
                ) {
                    ChatRules.QUICK_REACTIONS.forEach { emoji ->
                        val reactedByMe = currentUserId in (message.reactions[emoji].orEmpty())
                        Box(
                            modifier = Modifier
                                .minimumInteractiveComponentSize()
                                .size(40.dp)
                                .clip(CircleShape)
                                .background(if (reactedByMe) palette.accentSoft else Color.Transparent)
                                .clickable { onToggleReaction(emoji) },
                            contentAlignment = Alignment.Center
                        ) {
                            Text(text = emoji, fontSize = 20.sp)
                        }
                    }
                }
            }
        }

        if (message.type == ChatMessageType.TEXT) {
            Surface(
                shape = RoundedCornerShape(
                    topStart = 18.dp,
                    topEnd = 18.dp,
                    bottomStart = if (isMine) 18.dp else 5.dp,
                    bottomEnd = if (isMine) 5.dp else 18.dp
                ),
                color = if (isMine) palette.accent else palette.card,
                border = if (isMine) null else BorderStroke(1.dp, palette.border),
                modifier = Modifier
                    .clip(
                        RoundedCornerShape(
                            topStart = 18.dp,
                            topEnd = 18.dp,
                            bottomStart = if (isMine) 18.dp else 5.dp,
                            bottomEnd = if (isMine) 5.dp else 18.dp
                        )
                    )
                    .clickable(enabled = reactionsAllowed, onClick = onMessageTap)
            ) {
                Column(
                    modifier = Modifier.padding(horizontal = 13.dp, vertical = 9.dp)
                ) {
                    Text(
                        text = message.content,
                        color = if (isMine) Color.White else palette.textPrimary,
                        fontSize = 14.sp,
                        lineHeight = 19.sp
                    )
                    Spacer(Modifier.height(2.dp))
                    Text(
                        text = UzbekDateUtils.formatTime(message.createdAtMillis),
                        color = if (isMine) Color.White.copy(alpha = 0.72f) else palette.textTertiary,
                        fontSize = 10.sp
                    )
                }
            }
        } else {
            InteractiveModuleChatCard(
                message = message,
                isSaved = isSaved,
                palette = palette,
                onAction = onModuleAction
            )
        }

        // Reaction chips row displayed under messages that have at least one reaction
        val activeReactions = message.reactions.entries.filter { it.value.isNotEmpty() }
        if (activeReactions.isNotEmpty()) {
            FlowRow(
                modifier = Modifier.padding(top = 4.dp),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                activeReactions.forEach { (emoji, users) ->
                    val reactedByMe = currentUserId in users
                    Surface(
                        shape = CircleShape,
                        color = if (reactedByMe) palette.accentSoft else palette.card,
                        border = BorderStroke(
                            width = 1.dp,
                            color = if (reactedByMe) palette.accent else palette.border
                        ),
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .clip(CircleShape)
                            .clickable(enabled = reactionsAllowed) { onToggleReaction(emoji) }
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 9.dp, vertical = 4.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            Text(text = emoji, fontSize = 13.5.sp)
                            Text(
                                text = "${users.size}",
                                color = if (reactedByMe) palette.accent else palette.textSecondary,
                                fontSize = 11.5.sp,
                                fontWeight = FontWeight.Bold
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun InteractiveModuleChatCard(
    message: ChatMessage,
    isSaved: Boolean,
    palette: ProfilePalette,
    onAction: () -> Unit
) {
    val accent = message.type.accentColor
    val title = message.metadata["title"].orEmpty().ifBlank { message.content }
    val subtitle = message.metadata["subtitle"].orEmpty()

    Surface(
        shape = RoundedCornerShape(18.dp),
        color = palette.card,
        border = BorderStroke(1.dp, accent.copy(alpha = 0.35f)),
        modifier = Modifier.fillMaxWidth(0.84f)
    ) {
        Column(
            modifier = Modifier.padding(13.dp),
            verticalArrangement = Arrangement.spacedBy(9.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(9.dp)
            ) {
                Box(
                    modifier = Modifier
                        .size(34.dp)
                        .clip(RoundedCornerShape(10.dp))
                        .background(accent.copy(alpha = 0.14f)),
                    contentAlignment = Alignment.Center
                ) {
                    EmeAnimatedIcon(
                        kind = iconForModule(message.type),
                        tint = accent,
                        size = 18.dp
                    )
                }
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = message.type.labelUz,
                        color = accent,
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        text = title,
                        color = palette.textPrimary,
                        fontSize = 14.sp,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
            if (subtitle.isNotBlank()) {
                Text(
                    text = subtitle,
                    color = palette.textSecondary,
                    fontSize = 12.sp,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
            }
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = UzbekDateUtils.formatTime(message.createdAtMillis),
                    color = palette.textTertiary,
                    fontSize = 10.5.sp
                )
                Button(
                    onClick = onAction,
                    enabled = !isSaved,
                    shape = CircleShape,
                    colors = ButtonDefaults.buttonColors(
                        containerColor = if (isSaved) palette.successSoft else accent,
                        contentColor = if (isSaved) palette.success else Color.White,
                        disabledContainerColor = palette.successSoft,
                        disabledContentColor = palette.success
                    ),
                    modifier = Modifier
                        .minimumInteractiveComponentSize()
                        .height(38.dp)
                ) {
                    Text(
                        text = if (isSaved) "Saqlangan ✓" else message.type.actionLabelUz,
                        fontSize = 12.5.sp,
                        fontWeight = FontWeight.Bold
                    )
                }
            }
        }
    }
}
