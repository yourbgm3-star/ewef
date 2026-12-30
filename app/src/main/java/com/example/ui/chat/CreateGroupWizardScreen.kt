package com.example.ui.chat

import android.net.Uri
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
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
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.automirrored.outlined.ArrowForward
import androidx.compose.material.icons.outlined.AddAPhoto
import androidx.compose.material.icons.outlined.Check
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.Lock
import androidx.compose.material.icons.outlined.Public
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material.icons.outlined.SentimentSatisfied
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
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
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import com.example.chat.ChatRules
import com.example.profile.ProfileValidator
import com.example.profile.UserProfile
import com.example.ui.profile.ProfileAvatarImage
import com.example.ui.profile.ProfilePalette
import java.io.File

private val WIZARD_EMOJIS = listOf("📚", "💻", "🎯", "🔥", "🚀", "🧠", "⚡", "🎓")

/**
 * Fast, Telegram-style 2-step New Group Creation Wizard.
 * Step 0: Select initial members (owner picks users directly) with live search & chips.
 * Step 1: Set group avatar/emoji, name, optional description, and Yopiq / Ommaviy type.
 */
@Composable
internal fun CreateGroupWizardScreen(
    pickerUsers: List<UserProfile>,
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
    modifier: Modifier = Modifier
) {
    var step by remember { mutableIntStateOf(0) }
    var searchQuery by remember { mutableStateOf("") }
    var selectedUsers by remember { mutableStateOf<List<UserProfile>>(emptyList()) }

    var title by remember { mutableStateOf("") }
    var description by remember { mutableStateOf("") }
    var isPublic by remember { mutableStateOf(false) }
    var username by remember { mutableStateOf("") }
    var avatarLocalPath by remember { mutableStateOf("") }
    var emojiBadge by remember { mutableStateOf("") }
    var showEmojiPicker by remember { mutableStateOf(false) }
    var titleFocused by remember { mutableStateOf(false) }

    val photoPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri ->
        if (uri != null) {
            onProcessPhoto(uri, "new_group") { path ->
                avatarLocalPath = path
            }
        }
    }

    BackHandler {
        if (step == 1) step = 0 else onBack()
    }

    val screenBg = if (palette.isDark) Color(0xFF070C17) else Color(0xFFF2F4F8)
    val cardBg = if (palette.isDark) Color(0xFF10192B) else Color(0xFFFFFFFF)
    val dividerColor = if (palette.isDark) Color(0xFF20304C) else Color(0xFFEAECEF)
    val telegramBlue = Color(0xFF2B8CEE)

    val usernameErr = if (isPublic && username.isNotBlank()) {
        ProfileValidator.validateUsername(username, userEmail)
    } else {
        null
    }
    val canCreate = title.trim().length >= 2 &&
        (!isPublic || ProfileValidator.validateUsername(username, userEmail) == null)

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(screenBg)
            .statusBarsPadding()
            .navigationBarsPadding()
            .imePadding()
    ) {
        Column(modifier = Modifier.fillMaxSize()) {
            // Header
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 14.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Surface(
                    shape = CircleShape,
                    color = cardBg,
                    border = if (palette.isDark) BorderStroke(1.dp, palette.border) else null,
                    shadowElevation = if (palette.isDark) 0.dp else 4.dp,
                    onClick = { if (step == 1) step = 0 else onBack() },
                    modifier = Modifier
                        .size(48.dp)
                        .testTag("wizard_back_button")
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

                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "Yangi guruh",
                        color = palette.textPrimary,
                        fontSize = 18.sp,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        text = if (step == 0) {
                            if (selectedUsers.isEmpty()) "A'zolarni tanlang (1/2)"
                            else "${selectedUsers.size} ta tanlandi"
                        } else {
                            "Nomi va turi (2/2)"
                        },
                        color = palette.textSecondary,
                        fontSize = 12.sp
                    )
                }

                if (step == 1) {
                    Surface(
                        shape = CircleShape,
                        color = if (canCreate) telegramBlue else cardBg.copy(alpha = 0.6f),
                        shadowElevation = if (canCreate && !palette.isDark) 4.dp else 0.dp,
                        onClick = {
                            onCreate(
                                title,
                                description,
                                isPublic,
                                username,
                                avatarLocalPath,
                                emojiBadge,
                                false,
                                false,
                                true,
                                false,
                                ChatRules.DEFAULT_DISABLED_PERMISSIONS,
                                selectedUsers.map { it.username }.filter { it.isNotBlank() }
                            )
                        },
                        enabled = canCreate,
                        modifier = Modifier
                            .height(48.dp)
                            .testTag("chat_create_group_confirm")
                    ) {
                        Box(
                            modifier = Modifier.padding(horizontal = 20.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                text = "Yaratish",
                                color = if (canCreate) Color.White else palette.textTertiary,
                                fontSize = 14.5.sp,
                                fontWeight = FontWeight.Bold
                            )
                        }
                    }
                } else {
                    Surface(
                        shape = CircleShape,
                        color = cardBg,
                        border = if (palette.isDark) BorderStroke(1.dp, palette.border) else null,
                        onClick = { step = 1 },
                        modifier = Modifier
                            .height(48.dp)
                            .testTag("wizard_skip_button")
                    ) {
                        Box(
                            modifier = Modifier.padding(horizontal = 16.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                text = "Keyingi",
                                color = telegramBlue,
                                fontSize = 14.sp,
                                fontWeight = FontWeight.SemiBold
                            )
                        }
                    }
                }
            }

            AnimatedContent(
                targetState = step,
                transitionSpec = {
                    if (targetState > initialState) {
                        (slideInHorizontally { it / 3 } + fadeIn()) togetherWith
                            (slideOutHorizontally { -it / 3 } + fadeOut())
                    } else {
                        (slideInHorizontally { -it / 3 } + fadeIn()) togetherWith
                            (slideOutHorizontally { it / 3 } + fadeOut())
                    }
                },
                label = "create_group_step",
                modifier = Modifier.weight(1f)
            ) { activeStep ->
                if (activeStep == 0) {
                    // STEP 1: SELECT MEMBERS
                    Column(
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(horizontal = 14.dp)
                    ) {
                        OutlinedTextField(
                            value = searchQuery,
                            onValueChange = {
                                searchQuery = it
                                onSearchUsers(it)
                            },
                            placeholder = {
                                Text(
                                    text = "Kimlarni qo'shamiz? (@username)",
                                    color = palette.textTertiary,
                                    fontSize = 14.sp
                                )
                            },
                            leadingIcon = {
                                Icon(
                                    imageVector = Icons.Outlined.Search,
                                    contentDescription = null,
                                    tint = palette.textTertiary,
                                    modifier = Modifier.size(19.dp)
                                )
                            },
                            singleLine = true,
                            shape = RoundedCornerShape(18.dp),
                            colors = OutlinedTextFieldDefaults.colors(
                                focusedBorderColor = telegramBlue,
                                unfocusedBorderColor = if (palette.isDark) palette.border else Color.Transparent,
                                focusedContainerColor = cardBg,
                                unfocusedContainerColor = cardBg,
                                focusedTextColor = palette.textPrimary,
                                unfocusedTextColor = palette.textPrimary
                            ),
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("wizard_search_users")
                        )

                        AnimatedVisibility(visible = selectedUsers.isNotEmpty()) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .horizontalScroll(rememberScrollState())
                                    .padding(top = 10.dp),
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                selectedUsers.forEach { user ->
                                    Surface(
                                        shape = CircleShape,
                                        color = palette.accentSoft,
                                        border = BorderStroke(1.dp, telegramBlue.copy(alpha = 0.25f)),
                                        onClick = { selectedUsers = selectedUsers.filterNot { it.id == user.id } },
                                        modifier = Modifier.height(40.dp)
                                    ) {
                                        Row(
                                            modifier = Modifier.padding(start = 4.dp, end = 10.dp),
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                                        ) {
                                            ProfileAvatarImage(user.avatarUrl, "", user.fullName, palette, 30.dp)
                                            Text(
                                                text = user.fullName.substringBefore(" "),
                                                color = palette.textPrimary,
                                                fontSize = 13.sp,
                                                fontWeight = FontWeight.SemiBold,
                                                maxLines = 1
                                            )
                                            Icon(
                                                imageVector = Icons.Outlined.Close,
                                                contentDescription = "Olib tashlash",
                                                tint = palette.textSecondary,
                                                modifier = Modifier.size(15.dp)
                                            )
                                        }
                                    }
                                }
                            }
                        }

                        Spacer(Modifier.height(12.dp))

                        Surface(
                            shape = RoundedCornerShape(22.dp),
                            color = cardBg,
                            border = if (palette.isDark) BorderStroke(1.dp, palette.border) else null,
                            modifier = Modifier
                                .fillMaxWidth()
                                .weight(1f)
                        ) {
                            if (pickerUsers.isEmpty()) {
                                Box(
                                    modifier = Modifier
                                        .fillMaxSize()
                                        .padding(24.dp),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Text(
                                        text = "Qidirish uchun @username yozing yoki \"Keyingi\"ni bosing",
                                        color = palette.textSecondary,
                                        fontSize = 13.5.sp
                                    )
                                }
                            } else {
                                LazyColumn(
                                    contentPadding = PaddingValues(vertical = 8.dp, horizontal = 6.dp)
                                ) {
                                    items(pickerUsers, key = { it.id }) { user ->
                                        val isSelected = selectedUsers.any { it.id == user.id }
                                        Row(
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .clip(RoundedCornerShape(14.dp))
                                                .clickable {
                                                    selectedUsers = if (isSelected) {
                                                        selectedUsers.filterNot { it.id == user.id }
                                                    } else {
                                                        selectedUsers + user
                                                    }
                                                }
                                                .padding(horizontal = 12.dp, vertical = 10.dp),
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(12.dp)
                                        ) {
                                            ProfileAvatarImage(user.avatarUrl, "", user.fullName, palette, 44.dp)
                                            Column(modifier = Modifier.weight(1f)) {
                                                Text(
                                                    text = user.fullName.ifBlank { "@${user.username}" },
                                                    color = palette.textPrimary,
                                                    fontSize = 15.sp,
                                                    fontWeight = FontWeight.SemiBold,
                                                    maxLines = 1,
                                                    overflow = TextOverflow.Ellipsis
                                                )
                                                Text(
                                                    text = "@${user.username}",
                                                    color = if (isSelected) telegramBlue else palette.textSecondary,
                                                    fontSize = 12.5.sp
                                                )
                                            }
                                            Box(
                                                modifier = Modifier
                                                    .size(26.dp)
                                                    .clip(CircleShape)
                                                    .background(if (isSelected) telegramBlue else Color.Transparent)
                                                    .border(
                                                        width = 1.8.dp,
                                                        color = if (isSelected) telegramBlue else palette.border,
                                                        shape = CircleShape
                                                    ),
                                                contentAlignment = Alignment.Center
                                            ) {
                                                if (isSelected) {
                                                    Icon(
                                                        imageVector = Icons.Outlined.Check,
                                                        contentDescription = "Tanlangan",
                                                        tint = Color.White,
                                                        modifier = Modifier.size(16.dp)
                                                    )
                                                }
                                            }
                                        }
                                        HorizontalDivider(
                                            color = dividerColor,
                                            thickness = 0.6.dp,
                                            modifier = Modifier.padding(start = 68.dp, end = 12.dp)
                                        )
                                    }
                                }
                            }
                        }
                        Spacer(Modifier.height(14.dp))
                    }
                } else {
                    // STEP 2: GROUP NAME, AVATAR & TYPE (Super clean, zero edit-drawer clutter)
                    LazyColumn(
                        modifier = Modifier.fillMaxSize(),
                        contentPadding = PaddingValues(horizontal = 14.dp, vertical = 6.dp),
                        verticalArrangement = Arrangement.spacedBy(14.dp)
                    ) {
                        item {
                            Surface(
                                shape = RoundedCornerShape(22.dp),
                                color = cardBg,
                                border = if (palette.isDark) BorderStroke(1.dp, palette.border) else null,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .then(
                                        if (!palette.isDark) {
                                            Modifier.shadow(6.dp, RoundedCornerShape(22.dp), ambientColor = Color(0x0E0F172A))
                                        } else Modifier
                                    )
                            ) {
                                Column(modifier = Modifier.fillMaxWidth()) {
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(horizontal = 16.dp, vertical = 16.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(16.dp)
                                    ) {
                                        Box(
                                            modifier = Modifier
                                                .size(64.dp)
                                                .clip(CircleShape)
                                                .background(Color(0xFF4291E8))
                                                .clickable {
                                                    photoPicker.launch(
                                                        PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                                                    )
                                                },
                                            contentAlignment = Alignment.Center
                                        ) {
                                            val hasFile = avatarLocalPath.isNotBlank() && File(avatarLocalPath).exists()
                                            when {
                                                hasFile -> AsyncImage(
                                                    model = File(avatarLocalPath),
                                                    contentDescription = "Guruh rasmi",
                                                    contentScale = ContentScale.Crop,
                                                    modifier = Modifier.fillMaxSize()
                                                )
                                                emojiBadge.isNotBlank() -> Text(emojiBadge, fontSize = 28.sp)
                                                else -> Icon(
                                                    imageVector = Icons.Outlined.AddAPhoto,
                                                    contentDescription = "Rasm tanlash",
                                                    tint = Color.White,
                                                    modifier = Modifier.size(26.dp)
                                                )
                                            }
                                        }

                                        Column(modifier = Modifier.weight(1f)) {
                                            Row(verticalAlignment = Alignment.CenterVertically) {
                                                Box(modifier = Modifier.weight(1f)) {
                                                    if (title.isEmpty()) {
                                                        Text(
                                                            text = "Guruh nomini kiriting",
                                                            color = palette.textTertiary,
                                                            fontSize = 16.5.sp
                                                        )
                                                    }
                                                    BasicTextField(
                                                        value = title,
                                                        onValueChange = { title = it.take(50) },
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
                                                            .testTag("wizard_group_name_input")
                                                    )
                                                }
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
                                                        modifier = Modifier.size(22.dp)
                                                    )
                                                }
                                            }
                                            HorizontalDivider(
                                                color = if (titleFocused) telegramBlue else dividerColor,
                                                thickness = if (titleFocused) 1.8.dp else 1.dp
                                            )
                                        }
                                    }

                                    AnimatedVisibility(visible = showEmojiPicker) {
                                        Row(
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .horizontalScroll(rememberScrollState())
                                                .padding(start = 16.dp, end = 16.dp, bottom = 12.dp),
                                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                                        ) {
                                            WIZARD_EMOJIS.forEach { emoji ->
                                                val sel = emojiBadge == emoji
                                                Surface(
                                                    shape = CircleShape,
                                                    color = if (sel) palette.accentSoft else palette.cardMuted,
                                                    border = if (sel) BorderStroke(1.dp, telegramBlue) else null,
                                                    onClick = {
                                                        emojiBadge = if (sel) "" else emoji
                                                        avatarLocalPath = ""
                                                    },
                                                    modifier = Modifier.size(48.dp)
                                                ) {
                                                    Box(contentAlignment = Alignment.Center) {
                                                        Text(emoji, fontSize = 20.sp)
                                                    }
                                                }
                                            }
                                        }
                                    }

                                    HorizontalDivider(color = dividerColor, thickness = 0.7.dp)

                                    Box(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(horizontal = 20.dp, vertical = 16.dp)
                                    ) {
                                        if (description.isEmpty()) {
                                            Text("Tavsif (ixtiyoriy)", color = palette.textTertiary, fontSize = 15.sp)
                                        }
                                        BasicTextField(
                                            value = description,
                                            onValueChange = { description = it.take(150) },
                                            maxLines = 3,
                                            textStyle = TextStyle(color = palette.textPrimary, fontSize = 15.sp),
                                            cursorBrush = SolidColor(telegramBlue),
                                            modifier = Modifier.fillMaxWidth()
                                        )
                                    }
                                }
                            }
                        }

                        // Group Type segmented selector
                        item {
                            Surface(
                                shape = RoundedCornerShape(22.dp),
                                color = cardBg,
                                border = if (palette.isDark) BorderStroke(1.dp, palette.border) else null,
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Column(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(16.dp),
                                    verticalArrangement = Arrangement.spacedBy(12.dp)
                                ) {
                                    Text(
                                        text = "Guruh turi",
                                        color = palette.textPrimary,
                                        fontSize = 15.sp,
                                        fontWeight = FontWeight.Bold
                                    )

                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .clip(RoundedCornerShape(14.dp))
                                            .background(palette.cardMuted)
                                            .padding(4.dp),
                                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                                    ) {
                                        TypeSegmentButton(
                                            selected = !isPublic,
                                            icon = Icons.Outlined.Lock,
                                            label = "Yopiq",
                                            accent = telegramBlue,
                                            palette = palette,
                                            onClick = { isPublic = false },
                                            modifier = Modifier.weight(1f)
                                        )
                                        TypeSegmentButton(
                                            selected = isPublic,
                                            icon = Icons.Outlined.Public,
                                            label = "Ommaviy",
                                            accent = telegramBlue,
                                            palette = palette,
                                            onClick = { isPublic = true },
                                            modifier = Modifier.weight(1f)
                                        )
                                    }

                                    if (isPublic) {
                                        OutlinedTextField(
                                            value = username,
                                            onValueChange = { username = ProfileValidator.normalizeUsernameInput(it) },
                                            label = { Text("Guruh havolasi") },
                                            prefix = { Text("@", color = telegramBlue, fontWeight = FontWeight.Bold) },
                                            isError = usernameErr != null,
                                            supportingText = {
                                                val msg = usernameErr ?: if (username.isNotBlank()) "Bo'sh ✓" else "Qidiruvda ko'rinadi"
                                                Text(
                                                    text = msg,
                                                    color = when {
                                                        usernameErr != null -> palette.danger
                                                        username.isNotBlank() -> palette.success
                                                        else -> palette.textTertiary
                                                    },
                                                    fontSize = 11.5.sp
                                                )
                                            },
                                            singleLine = true,
                                            shape = RoundedCornerShape(14.dp),
                                            modifier = Modifier.fillMaxWidth()
                                        )
                                    } else {
                                        Text(
                                            text = "Yopiq guruhga a'zolarni faqat siz (guruh egasi) qo'sha olasiz.",
                                            color = palette.textSecondary,
                                            fontSize = 12.5.sp,
                                            lineHeight = 17.sp
                                        )
                                    }
                                }
                            }
                        }

                        // Preview of selected members
                        item {
                            Surface(
                                shape = RoundedCornerShape(22.dp),
                                color = cardBg,
                                border = if (palette.isDark) BorderStroke(1.dp, palette.border) else null,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable { step = 0 }
                            ) {
                                Column(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(16.dp),
                                    verticalArrangement = Arrangement.spacedBy(10.dp)
                                ) {
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Text(
                                            text = "A'zolar (${1 + selectedUsers.size})",
                                            color = palette.textPrimary,
                                            fontSize = 15.sp,
                                            fontWeight = FontWeight.Bold
                                        )
                                        Text(
                                            text = "O'zgartirish",
                                            color = telegramBlue,
                                            fontSize = 13.sp,
                                            fontWeight = FontWeight.SemiBold
                                        )
                                    }
                                    if (selectedUsers.isEmpty()) {
                                        Text(
                                            text = "Hozircha faqat siz. Yaratgandan keyin ham qo'sha olasiz.",
                                            color = palette.textSecondary,
                                            fontSize = 12.5.sp
                                        )
                                    } else {
                                        Row(
                                            modifier = Modifier.horizontalScroll(rememberScrollState()),
                                            horizontalArrangement = Arrangement.spacedBy(12.dp)
                                        ) {
                                            selectedUsers.forEach { user ->
                                                Column(
                                                    horizontalAlignment = Alignment.CenterHorizontally,
                                                    modifier = Modifier.width(56.dp)
                                                ) {
                                                    ProfileAvatarImage(user.avatarUrl, "", user.fullName, palette, 44.dp)
                                                    Spacer(Modifier.height(4.dp))
                                                    Text(
                                                        text = user.fullName.substringBefore(" "),
                                                        color = palette.textSecondary,
                                                        fontSize = 11.sp,
                                                        maxLines = 1,
                                                        overflow = TextOverflow.Ellipsis
                                                    )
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
        }

        // Bottom-right Next FAB on Step 1
        if (step == 0) {
            FloatingActionButton(
                onClick = { step = 1 },
                shape = CircleShape,
                containerColor = telegramBlue,
                contentColor = Color.White,
                modifier = Modifier
                    .align(Alignment.BottomEnd)
                    .padding(end = 20.dp, bottom = 22.dp)
                    .testTag("wizard_next_fab")
            ) {
                Icon(
                    imageVector = Icons.AutoMirrored.Outlined.ArrowForward,
                    contentDescription = "Davom etish",
                    modifier = Modifier.size(24.dp)
                )
            }
        }
    }
}

@Composable
private fun TypeSegmentButton(
    selected: Boolean,
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    label: String,
    accent: Color,
    palette: ProfilePalette,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Surface(
        shape = RoundedCornerShape(11.dp),
        color = if (selected) palette.card else Color.Transparent,
        shadowElevation = if (selected && !palette.isDark) 2.dp else 0.dp,
        onClick = onClick,
        modifier = modifier.heightIn(min = 48.dp)
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.Center
        ) {
            Icon(
                imageVector = icon,
                contentDescription = label,
                tint = if (selected) accent else palette.textSecondary,
                modifier = Modifier.size(18.dp)
            )
            Spacer(Modifier.width(6.dp))
            Text(
                text = label,
                color = if (selected) palette.textPrimary else palette.textSecondary,
                fontSize = 14.sp,
                fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium
            )
        }
    }
}
