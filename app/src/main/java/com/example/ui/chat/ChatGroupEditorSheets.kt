package com.example.ui.chat

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Check
import androidx.compose.material.icons.outlined.ContentCopy
import androidx.compose.material.icons.outlined.Lock
import androidx.compose.material.icons.outlined.PersonAddAlt
import androidx.compose.material.icons.outlined.Public
import androidx.compose.material.icons.outlined.Refresh
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.example.chat.ChatMember
import com.example.chat.ChatRules
import com.example.chat.ConversationType
import com.example.chat.MemberRole
import com.example.profile.ProfileValidator
import com.example.profile.UserProfile
import com.example.ui.profile.ProfileAvatarImage
import com.example.ui.profile.ProfilePalette

@Composable
internal fun GroupTypeEditorDialog(
    palette: ProfilePalette,
    isPublic: Boolean,
    username: String,
    userEmail: String,
    canEdit: Boolean,
    onDismiss: () -> Unit,
    onConfirm: (Boolean, String) -> Unit
) {
    var selectedPublic by remember { mutableStateOf(isPublic) }
    var draftUsername by remember { mutableStateOf(username) }

    val usernameErr = if (selectedPublic && draftUsername.isNotBlank()) {
        ProfileValidator.validateUsername(draftUsername, userEmail)
    } else {
        null
    }
    val canSave = !selectedPublic || ProfileValidator.validateUsername(draftUsername, userEmail) == null

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Surface(
            shape = RoundedCornerShape(24.dp),
            color = palette.card,
            border = BorderStroke(1.dp, palette.border),
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 18.dp)
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(18.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Text(
                    text = "Guruh turi",
                    color = palette.textPrimary,
                    fontSize = 18.sp,
                    fontWeight = FontWeight.Bold
                )

                GroupTypeOptionCard(
                    palette = palette,
                    selected = !selectedPublic,
                    enabled = canEdit,
                    icon = Icons.Outlined.Lock,
                    title = "Yopiq",
                    subtitle = "A'zolarni faqat guruh egasi qo'shadi",
                    onClick = { selectedPublic = false }
                )

                GroupTypeOptionCard(
                    palette = palette,
                    selected = selectedPublic,
                    enabled = canEdit,
                    icon = Icons.Outlined.Public,
                    title = "Ommaviy",
                    subtitle = "Qidiruvda ko'rinadi (@username orqali)",
                    onClick = { selectedPublic = true }
                )

                if (selectedPublic) {
                    OutlinedTextField(
                        value = draftUsername,
                        onValueChange = { if (canEdit) draftUsername = ProfileValidator.normalizeUsernameInput(it) },
                        enabled = canEdit,
                        label = { Text("Guruh havolasi") },
                        prefix = { Text("@", color = palette.accent, fontWeight = FontWeight.Bold) },
                        isError = usernameErr != null,
                        supportingText = usernameErr?.let { err ->
                            { Text(err, color = palette.danger, fontSize = 11.5.sp) }
                        },
                        singleLine = true,
                        shape = RoundedCornerShape(14.dp),
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedBorderColor = palette.accent,
                            unfocusedBorderColor = palette.border,
                            focusedTextColor = palette.textPrimary,
                            unfocusedTextColor = palette.textPrimary,
                            focusedContainerColor = palette.cardMuted,
                            unfocusedContainerColor = palette.cardMuted
                        ),
                        modifier = Modifier.fillMaxWidth()
                    )
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    OutlinedButton(
                        onClick = onDismiss,
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier
                            .weight(1f)
                            .height(48.dp)
                    ) {
                        Text("Bekor", color = palette.textSecondary)
                    }
                    Button(
                        onClick = {
                            onConfirm(selectedPublic, draftUsername)
                            onDismiss()
                        },
                        enabled = canEdit && canSave,
                        shape = RoundedCornerShape(14.dp),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = palette.accent,
                            contentColor = Color.White
                        ),
                        modifier = Modifier
                            .weight(1f)
                            .height(48.dp)
                    ) {
                        Text("Tanlash", fontWeight = FontWeight.Bold)
                    }
                }
            }
        }
    }
}

@Composable
private fun GroupTypeOptionCard(
    palette: ProfilePalette,
    selected: Boolean,
    enabled: Boolean,
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    title: String,
    subtitle: String,
    onClick: () -> Unit
) {
    Surface(
        shape = RoundedCornerShape(16.dp),
        color = if (selected) palette.accentSoft else palette.cardMuted,
        border = BorderStroke(if (selected) 1.5.dp else 1.dp, if (selected) palette.accent else palette.border),
        modifier = Modifier
            .fillMaxWidth()
            .clickable(enabled = enabled, onClick = onClick)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Box(
                modifier = Modifier
                    .size(38.dp)
                    .clip(CircleShape)
                    .background(if (selected) palette.accent else palette.card),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = icon,
                    contentDescription = title,
                    tint = if (selected) Color.White else palette.textSecondary,
                    modifier = Modifier.size(20.dp)
                )
            }
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = title,
                    color = palette.textPrimary,
                    fontSize = 15.sp,
                    fontWeight = FontWeight.SemiBold
                )
                Text(
                    text = subtitle,
                    color = palette.textSecondary,
                    fontSize = 12.sp
                )
            }
            if (selected) {
                Icon(
                    imageVector = Icons.Outlined.Check,
                    contentDescription = "Tanlangan",
                    tint = palette.accent,
                    modifier = Modifier.size(20.dp)
                )
            }
        }
    }
}

@Composable
internal fun GroupPermissionsDialog(
    palette: ProfilePalette,
    disabledPermissions: Set<String>,
    canEdit: Boolean,
    onDismiss: () -> Unit,
    onTogglePermission: (String) -> Unit
) {
    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Surface(
            shape = RoundedCornerShape(24.dp),
            color = palette.card,
            border = BorderStroke(1.dp, palette.border),
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 24.dp)
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(18.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "Ruxsatlar",
                        color = palette.textPrimary,
                        fontSize = 18.sp,
                        fontWeight = FontWeight.Bold
                    )
                    val granted = ChatRules.ALL_PERMISSIONS.size - disabledPermissions.count { key ->
                        ChatRules.ALL_PERMISSIONS.any { it.key == key }
                    }
                    Surface(shape = CircleShape, color = palette.accentSoft) {
                        Text(
                            text = "$granted/${ChatRules.ALL_PERMISSIONS.size}",
                            color = palette.accent,
                            fontSize = 12.5.sp,
                            fontWeight = FontWeight.Bold,
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                        )
                    }
                }

                LazyColumn(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(max = 380.dp)
                ) {
                    items(ChatRules.ALL_PERMISSIONS, key = { it.key }) { item ->
                        val enabled = item.key !in disabledPermissions
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(min = 50.dp)
                                .clickable(enabled = canEdit) { onTogglePermission(item.key) }
                                .padding(vertical = 4.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text(
                                text = item.labelUz,
                                color = palette.textPrimary,
                                fontSize = 14.5.sp,
                                modifier = Modifier.weight(1f)
                            )
                            Switch(
                                checked = enabled,
                                onCheckedChange = { if (canEdit) onTogglePermission(item.key) },
                                enabled = canEdit,
                                colors = SwitchDefaults.colors(
                                    checkedThumbColor = Color.White,
                                    checkedTrackColor = palette.accent,
                                    uncheckedThumbColor = Color.White,
                                    uncheckedTrackColor = palette.border
                                )
                            )
                        }
                        HorizontalDivider(color = palette.border, thickness = 0.6.dp)
                    }
                }

                Button(
                    onClick = onDismiss,
                    shape = RoundedCornerShape(14.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = palette.accent,
                        contentColor = Color.White
                    ),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(48.dp)
                ) {
                    Text("Tayyor", fontWeight = FontWeight.Bold)
                }
            }
        }
    }
}

@Composable
internal fun GroupInviteLinkDialog(
    palette: ProfilePalette,
    isPublic: Boolean,
    username: String,
    inviteCode: String,
    isOwner: Boolean,
    onDismiss: () -> Unit,
    onRegenerateCode: () -> Unit
) {
    @Suppress("DEPRECATION")
    val clipboard = LocalClipboardManager.current
    var copied by remember { mutableStateOf(false) }

    val displayValue = if (isPublic) {
        if (username.isNotBlank()) "e.me/@$username" else "@username tanlanmagan"
    } else {
        if (inviteCode.isNotBlank()) "e.me/join/$inviteCode" else "Yaratilganda tayyor bo'ladi"
    }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Surface(
            shape = RoundedCornerShape(24.dp),
            color = palette.card,
            border = BorderStroke(1.dp, palette.border),
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 18.dp)
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(18.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Text(
                    text = "Taklif havolasi",
                    color = palette.textPrimary,
                    fontSize = 18.sp,
                    fontWeight = FontWeight.Bold
                )
                Text(
                    text = if (isPublic) {
                        "Ommaviy guruh havolasi orqali hamma qo'shila oladi."
                    } else {
                        "Yopiq guruhga a'zolarni egasi @username orqali qo'shadi. Quyidagi kod zaxira uchun."
                    },
                    color = palette.textSecondary,
                    fontSize = 13.sp,
                    lineHeight = 18.sp
                )
                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = palette.cardMuted,
                    border = BorderStroke(1.dp, palette.border),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 14.dp, vertical = 14.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text(
                            text = displayValue,
                            color = palette.accent,
                            fontSize = 14.5.sp,
                            fontWeight = FontWeight.Bold,
                            modifier = Modifier.weight(1f),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        if (isPublic && username.isNotBlank() || !isPublic && inviteCode.isNotBlank()) {
                            Icon(
                                imageVector = if (copied) Icons.Outlined.Check else Icons.Outlined.ContentCopy,
                                contentDescription = "Nusxalash",
                                tint = palette.accent,
                                modifier = Modifier
                                    .clip(CircleShape)
                                    .clickable {
                                        clipboard.setText(AnnotatedString(displayValue))
                                        copied = true
                                    }
                                    .padding(6.dp)
                                    .size(20.dp)
                            )
                        }
                    }
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    if (!isPublic && isOwner && inviteCode.isNotBlank()) {
                        OutlinedButton(
                            onClick = {
                                copied = false
                                onRegenerateCode()
                            },
                            shape = RoundedCornerShape(14.dp),
                            modifier = Modifier
                                .weight(1f)
                                .height(48.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.Refresh,
                                contentDescription = null,
                                tint = palette.accent,
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(Modifier.width(6.dp))
                            Text("Yangilash", color = palette.accent, fontWeight = FontWeight.SemiBold)
                        }
                    }
                    Button(
                        onClick = onDismiss,
                        shape = RoundedCornerShape(14.dp),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = palette.accent,
                            contentColor = Color.White
                        ),
                        modifier = Modifier
                            .weight(1f)
                            .height(48.dp)
                    ) {
                        Text("Yopish", fontWeight = FontWeight.Bold)
                    }
                }
            }
        }
    }
}

@Composable
internal fun GroupMembersDialog(
    palette: ProfilePalette,
    title: String,
    adminsOnly: Boolean,
    conversationType: ConversationType,
    myRole: MemberRole,
    currentUserId: String,
    members: List<ChatMember>,
    pickerUsers: List<UserProfile>,
    pendingUsernames: List<String>,
    isCreateMode: Boolean,
    onSearchUsers: (String) -> Unit,
    onAddMemberUsername: (String) -> Unit,
    onRemovePendingUsername: (String) -> Unit,
    onKickMember: (ChatMember) -> Unit,
    onToggleAdmin: (ChatMember) -> Unit,
    onDismiss: () -> Unit
) {
    var query by remember { mutableStateOf("") }
    val canAdd = if (isCreateMode) {
        true
    } else {
        ChatRules.canAddMember(myRole, conversationType)
    }

    val filteredMembers = remember(members, adminsOnly) {
        if (adminsOnly) members.filter { it.role == MemberRole.OWNER || it.role == MemberRole.ADMIN }
        else members
    }
    val memberUsernames = remember(members, pendingUsernames) {
        (members.map { it.profile.username.lowercase() } + pendingUsernames.map { it.lowercase() }).toSet()
    }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Surface(
            shape = RoundedCornerShape(24.dp),
            color = palette.card,
            border = BorderStroke(1.dp, palette.border),
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 20.dp)
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(18.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = title,
                        color = palette.textPrimary,
                        fontSize = 18.sp,
                        fontWeight = FontWeight.Bold
                    )
                    Surface(shape = CircleShape, color = palette.accentSoft) {
                        Text(
                            text = if (isCreateMode) {
                                "${1 + pendingUsernames.size}"
                            } else {
                                "${filteredMembers.size}"
                            },
                            color = palette.accent,
                            fontSize = 12.5.sp,
                            fontWeight = FontWeight.Bold,
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                        )
                    }
                }

                if (!adminsOnly && conversationType == ConversationType.PRIVATE_GROUP) {
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = palette.accentSoft,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(
                            text = if (canAdd) {
                                "Yopiq guruh: foydalanuvchilarni @username orqali o'zingiz qo'shing."
                            } else {
                                "Yopiq guruhga faqat guruh egasi a'zo qo'sha oladi."
                            },
                            color = palette.accent,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Medium,
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp)
                        )
                    }
                }

                if (!adminsOnly && canAdd) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        OutlinedTextField(
                            value = query,
                            onValueChange = {
                                query = ProfileValidator.normalizeUsernameInput(it)
                                onSearchUsers(query)
                            },
                            placeholder = { Text("@username", color = palette.textTertiary, fontSize = 13.5.sp) },
                            leadingIcon = {
                                Icon(
                                    imageVector = Icons.Outlined.Search,
                                    contentDescription = null,
                                    tint = palette.textTertiary,
                                    modifier = Modifier.size(18.dp)
                                )
                            },
                            singleLine = true,
                            shape = RoundedCornerShape(14.dp),
                            colors = OutlinedTextFieldDefaults.colors(
                                focusedBorderColor = palette.accent,
                                unfocusedBorderColor = palette.border,
                                focusedContainerColor = palette.cardMuted,
                                unfocusedContainerColor = palette.cardMuted,
                                focusedTextColor = palette.textPrimary,
                                unfocusedTextColor = palette.textPrimary
                            ),
                            modifier = Modifier
                                .weight(1f)
                                .testTag("group_add_member_input")
                        )
                        Button(
                            onClick = {
                                if (query.isNotBlank()) {
                                    onAddMemberUsername(query)
                                    query = ""
                                    onSearchUsers("")
                                }
                            },
                            enabled = query.isNotBlank(),
                            shape = RoundedCornerShape(14.dp),
                            colors = ButtonDefaults.buttonColors(
                                containerColor = palette.accent,
                                contentColor = Color.White
                            ),
                            modifier = Modifier
                                .height(52.dp)
                                .testTag("group_add_member_button")
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.PersonAddAlt,
                                contentDescription = "Qo'shish",
                                modifier = Modifier.size(19.dp)
                            )
                        }
                    }

                    val candidates = pickerUsers.filter { it.username.lowercase() !in memberUsernames }
                    if (candidates.isNotEmpty()) {
                        Text(
                            text = "Tezkor qo'shish",
                            color = palette.textTertiary,
                            fontSize = 11.5.sp,
                            fontWeight = FontWeight.Bold
                        )
                        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            candidates.take(4).forEach { user ->
                                Surface(
                                    shape = RoundedCornerShape(14.dp),
                                    color = palette.cardMuted,
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(horizontal = 10.dp, vertical = 8.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                                    ) {
                                        ProfileAvatarImage(user.avatarUrl, "", user.fullName, palette, 34.dp)
                                        Column(modifier = Modifier.weight(1f)) {
                                            Text(
                                                text = user.fullName,
                                                color = palette.textPrimary,
                                                fontSize = 13.5.sp,
                                                fontWeight = FontWeight.SemiBold,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                            Text(
                                                text = "@${user.username}",
                                                color = palette.accent,
                                                fontSize = 11.5.sp
                                            )
                                        }
                                        TextButton(
                                            onClick = { onAddMemberUsername(user.username) },
                                            modifier = Modifier.height(48.dp)
                                        ) {
                                            Text("Qo'shish", color = palette.accent, fontWeight = FontWeight.Bold)
                                        }
                                    }
                                }
                            }
                        }
                    }
                }

                HorizontalDivider(color = palette.border)

                LazyColumn(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(max = 260.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    if (isCreateMode) {
                        item(key = "creator_self") {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(vertical = 6.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                ProfileAvatarImage("", "", "Siz", palette, 36.dp)
                                Column(modifier = Modifier.weight(1f)) {
                                    Text("Siz", color = palette.textPrimary, fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
                                    Text("Egasi", color = Color(0xFFF59E0B), fontSize = 11.5.sp, fontWeight = FontWeight.Bold)
                                }
                            }
                        }
                        if (!adminsOnly) {
                            items(pendingUsernames, key = { "pending_$it" }) { uname ->
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(vertical = 4.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                                ) {
                                    ProfileAvatarImage("", "", uname, palette, 36.dp)
                                    Text(
                                        text = "@$uname",
                                        color = palette.textPrimary,
                                        fontSize = 14.sp,
                                        fontWeight = FontWeight.Medium,
                                        modifier = Modifier.weight(1f)
                                    )
                                    TextButton(onClick = { onRemovePendingUsername(uname) }) {
                                        Text("Olish", color = palette.danger, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                                    }
                                }
                            }
                        }
                    } else {
                        items(filteredMembers, key = { it.userId }) { member ->
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(vertical = 4.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                ProfileAvatarImage(
                                    avatarUrl = member.profile.avatarUrl,
                                    localPath = "",
                                    displayName = member.profile.fullName,
                                    palette = palette,
                                    size = 36.dp
                                )
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = member.profile.fullName.ifBlank { "@${member.profile.username}" },
                                        color = palette.textPrimary,
                                        fontSize = 14.sp,
                                        fontWeight = FontWeight.SemiBold,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    Text(
                                        text = when {
                                            member.role == MemberRole.OWNER -> "Egasi"
                                            member.role == MemberRole.ADMIN -> "Admin"
                                            member.profile.username.isNotBlank() -> "@${member.profile.username}"
                                            else -> "A'zo"
                                        },
                                        color = when (member.role) {
                                            MemberRole.OWNER -> Color(0xFFF59E0B)
                                            MemberRole.ADMIN -> palette.accent
                                            MemberRole.MEMBER -> palette.textSecondary
                                        },
                                        fontSize = 11.5.sp,
                                        fontWeight = if (member.role != MemberRole.MEMBER) FontWeight.Bold else FontWeight.Normal
                                    )
                                }
                                if (member.userId != currentUserId && ChatRules.canToggleAdmin(myRole, member.role)) {
                                    TextButton(onClick = { onToggleAdmin(member) }) {
                                        Text(
                                            text = if (member.role == MemberRole.ADMIN) "A'zo" else "Admin",
                                            color = palette.accent,
                                            fontSize = 12.sp,
                                            fontWeight = FontWeight.Bold
                                        )
                                    }
                                }
                                if (!adminsOnly && member.userId != currentUserId && ChatRules.canKickMember(myRole, member.role)) {
                                    TextButton(onClick = { onKickMember(member) }) {
                                        Text(
                                            text = "Chiqar",
                                            color = palette.danger,
                                            fontSize = 12.sp,
                                            fontWeight = FontWeight.Bold
                                        )
                                    }
                                }
                            }
                        }
                    }
                }

                Button(
                    onClick = onDismiss,
                    shape = RoundedCornerShape(14.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = palette.accent,
                        contentColor = Color.White
                    ),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(48.dp)
                ) {
                    Text("Yopish", fontWeight = FontWeight.Bold)
                }
            }
        }
    }
}
