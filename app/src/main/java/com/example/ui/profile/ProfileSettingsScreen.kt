package com.example.ui.profile

import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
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
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.profile.AvatarUploadState
import com.example.profile.ProfileUiState
import com.example.profile.ProfileValidator
import com.example.profile.UsernameCheckState
import com.example.ui.components.EmeAnimatedIcon
import com.example.ui.components.EmeIconKind
import kotlinx.coroutines.delay

@Composable
fun ProfileSettingsScreen(
    uiState: ProfileUiState,
    isDark: Boolean,
    onBack: () -> Unit,
    onStartGoogleSignIn: () -> Unit,
    onAvatarPicked: (android.net.Uri) -> Unit,
    onFullNameChanged: (String) -> Unit,
    onUsernameChanged: (String) -> Unit,
    onBioChanged: (String) -> Unit,
    onSaveProfile: () -> Unit,
    onRequestSignOut: () -> Unit,
    onDismissSignOut: () -> Unit,
    onConfirmSignOut: () -> Unit,
    onConsumeFeedback: () -> Unit,
    modifier: Modifier = Modifier
) {
    val palette = profilePalette(isDark)

    BackHandler(onBack = onBack)

    val photoPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri ->
        if (uri != null) onAvatarPicked(uri)
    }

    LaunchedEffect(uiState.feedbackMessage) {
        if (uiState.feedbackMessage != null) {
            delay(2800L)
            onConsumeFeedback()
        }
    }

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(palette.bg)
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .statusBarsPadding()
                .navigationBarsPadding()
                .imePadding()
        ) {
            // Top Bar
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 12.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                IconButton(
                    onClick = onBack,
                    modifier = Modifier.testTag("profile_back_button")
                ) {
                    Surface(
                        shape = CircleShape,
                        color = palette.card,
                        border = BorderStroke(1.dp, palette.border),
                        modifier = Modifier.size(40.dp)
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            EmeAnimatedIcon(
                                kind = EmeIconKind.CHEVRON_LEFT,
                                tint = palette.textPrimary,
                                size = 18.dp
                            )
                        }
                    }
                }

                Text(
                    text = if (uiState.isLoggedIn) "Profil sozlamalari" else "Hisobga kirish",
                    color = palette.textPrimary,
                    fontSize = 17.sp,
                    fontWeight = FontWeight.Bold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.weight(1f)
                )

                Spacer(Modifier.size(48.dp))
            }

            AnimatedContent(
                targetState = uiState.isLoggedIn,
                transitionSpec = { fadeIn() togetherWith fadeOut() },
                label = "profile_auth_state",
                modifier = Modifier.weight(1f)
            ) { loggedIn ->
                if (!loggedIn) {
                    LoggedOutSignInView(
                        uiState = uiState,
                        palette = palette,
                        onStartGoogleSignIn = onStartGoogleSignIn
                    )
                } else {
                    LoggedInProfileView(
                        uiState = uiState,
                        palette = palette,
                        onPickAvatar = {
                            photoPickerLauncher.launch(
                                PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                            )
                        },
                        onFullNameChanged = onFullNameChanged,
                        onUsernameChanged = onUsernameChanged,
                        onBioChanged = onBioChanged,
                        onSaveProfile = onSaveProfile,
                        onRequestSignOut = onRequestSignOut
                    )
                }
            }
        }

        // Animated floating toast banner
        AnimatedVisibility(
            visible = uiState.feedbackMessage != null,
            enter = slideInVertically(initialOffsetY = { it }) + fadeIn(),
            exit = slideOutVertically(targetOffsetY = { it }) + fadeOut(),
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .navigationBarsPadding()
                .padding(horizontal = 20.dp, vertical = 20.dp)
        ) {
            val message = uiState.feedbackMessage.orEmpty()
            val bg = if (uiState.isFeedbackError) palette.danger else Color(0xFF0F172A)
            Surface(
                shape = RoundedCornerShape(16.dp),
                color = bg,
                shadowElevation = 12.dp
            ) {
                Row(
                    modifier = Modifier
                        .clickable(onClick = onConsumeFeedback)
                        .padding(horizontal = 16.dp, vertical = 12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    EmeAnimatedIcon(
                        kind = if (uiState.isFeedbackError) EmeIconKind.WARNING else EmeIconKind.CHECK_CIRCLE,
                        tint = Color.White,
                        size = 18.dp
                    )
                    Text(
                        text = message,
                        color = Color.White,
                        fontSize = 13.5.sp,
                        fontWeight = FontWeight.Medium
                    )
                }
            }
        }
    }

    if (uiState.showSignOutDialog) {
        AlertDialog(
            onDismissRequest = onDismissSignOut,
            containerColor = palette.card,
            title = {
                Text(
                    text = "Hisobdan chiqish",
                    color = palette.textPrimary,
                    fontWeight = FontWeight.Bold
                )
            },
            text = {
                Text(
                    text = "e.me hisobingizdan chiqishni tasdiqlaysizmi? Mahalliy eslatmalaringiz saqlanib qoladi.",
                    color = palette.textSecondary,
                    fontSize = 14.sp
                )
            },
            confirmButton = {
                TextButton(
                    onClick = onConfirmSignOut,
                    modifier = Modifier.testTag("profile_confirm_sign_out")
                ) {
                    Text(
                        text = "Chiqish",
                        color = palette.danger,
                        fontWeight = FontWeight.Bold
                    )
                }
            },
            dismissButton = {
                TextButton(onClick = onDismissSignOut) {
                    Text(
                        text = "Bekor qilish",
                        color = palette.textSecondary,
                        fontWeight = FontWeight.SemiBold
                    )
                }
            }
        )
    }
}

@Composable
private fun LoggedOutSignInView(
    uiState: ProfileUiState,
    palette: ProfilePalette,
    onStartGoogleSignIn: () -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 20.dp, vertical = 24.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center
    ) {
        ProfileBentoCard(
            palette = palette,
            modifier = Modifier
                .fillMaxWidth()
                .widthIn(max = 420.dp)
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 24.dp, vertical = 28.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Box(
                    modifier = Modifier
                        .size(64.dp)
                        .clip(RoundedCornerShape(18.dp))
                        .background(palette.accentSoft),
                    contentAlignment = Alignment.Center
                ) {
                    EmeAnimatedIcon(
                        kind = EmeIconKind.LOCK_CHECK,
                        tint = palette.accent,
                        size = 30.dp
                    )
                }

                Spacer(Modifier.height(16.dp))
                Text(
                    text = "e.me",
                    color = palette.textPrimary,
                    fontSize = 30.sp,
                    fontWeight = FontWeight.ExtraBold,
                    letterSpacing = (-0.8).sp
                )
                Spacer(Modifier.height(6.dp))
                Text(
                    text = "O'qish va rivojlanish uchun yagona makon",
                    color = palette.textSecondary,
                    fontSize = 14.5.sp,
                    textAlign = TextAlign.Center,
                    lineHeight = 20.sp
                )

                if (uiState.isPrivilegedKeyDetected) {
                    Spacer(Modifier.height(16.dp))
                    Surface(
                        shape = RoundedCornerShape(14.dp),
                        color = palette.dangerSoft,
                        border = BorderStroke(1.dp, palette.danger.copy(alpha = 0.45f)),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            EmeAnimatedIcon(
                                kind = EmeIconKind.ERROR,
                                tint = palette.danger,
                                size = 18.dp
                            )
                            Text(
                                text = "SUPABASE_ANON_KEY o'rniga maxfiy (sb_secret_) kalit kiritilgan. Uni olib tashlab, public anon / sb_publishable_ kalitini kiriting.",
                                color = palette.textPrimary,
                                fontSize = 12.sp,
                                lineHeight = 16.sp
                            )
                        }
                    }
                } else if (!uiState.isSupabaseConfigured) {
                    Spacer(Modifier.height(16.dp))
                    Surface(
                        shape = RoundedCornerShape(14.dp),
                        color = palette.warningSoft,
                        border = BorderStroke(1.dp, palette.warning.copy(alpha = 0.35f)),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            EmeAnimatedIcon(
                                kind = EmeIconKind.WARNING,
                                tint = palette.warning,
                                size = 18.dp
                            )
                            Text(
                                text = "Supabase kalitlari hali kiritilmagan.",
                                color = palette.textPrimary,
                                fontSize = 12.sp,
                                lineHeight = 16.sp
                            )
                        }
                    }
                }

                Spacer(Modifier.height(22.dp))
                Button(
                    onClick = onStartGoogleSignIn,
                    enabled = !uiState.isAuthenticating,
                    shape = RoundedCornerShape(14.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = palette.accent,
                        contentColor = Color.White,
                        disabledContainerColor = palette.accent.copy(alpha = 0.55f)
                    ),
                    contentPadding = PaddingValues(vertical = 14.dp, horizontal = 18.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(52.dp)
                        .testTag("profile_google_sign_in_button")
                ) {
                    if (uiState.isAuthenticating) {
                        CircularProgressIndicator(
                            color = Color.White,
                            strokeWidth = 2.dp,
                            modifier = Modifier.size(20.dp)
                        )
                        Spacer(Modifier.width(10.dp))
                        Text(
                            text = "Ulanmoqda...",
                            fontSize = 15.sp,
                            fontWeight = FontWeight.SemiBold
                        )
                    } else {
                        Surface(
                            shape = CircleShape,
                            color = Color.White,
                            modifier = Modifier.size(28.dp)
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                GoogleLogoBadge(size = 16.dp)
                            }
                        }
                        Spacer(Modifier.width(10.dp))
                        Text(
                            text = "Google orqali kirish",
                            fontSize = 15.sp,
                            fontWeight = FontWeight.SemiBold
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun LoggedInProfileView(
    uiState: ProfileUiState,
    palette: ProfilePalette,
    onPickAvatar: () -> Unit,
    onFullNameChanged: (String) -> Unit,
    onUsernameChanged: (String) -> Unit,
    onBioChanged: (String) -> Unit,
    onSaveProfile: () -> Unit,
    onRequestSignOut: () -> Unit
) {
    val scrollState = rememberScrollState()

    BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
        val isWide = maxWidth >= 680.dp

        Column(
            modifier = Modifier
                .fillMaxSize()
                .verticalScroll(scrollState)
                .padding(horizontal = 18.dp, vertical = 12.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            if (isWide) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .widthIn(max = 980.dp),
                    horizontalArrangement = Arrangement.spacedBy(16.dp),
                    verticalAlignment = Alignment.Top
                ) {
                    ProfileEditorCard(
                        uiState = uiState,
                        palette = palette,
                        onPickAvatar = onPickAvatar,
                        onFullNameChanged = onFullNameChanged,
                        onUsernameChanged = onUsernameChanged,
                        onBioChanged = onBioChanged,
                        onSaveProfile = onSaveProfile,
                        onRequestSignOut = onRequestSignOut,
                        modifier = Modifier.weight(1.2f)
                    )
                    PublicProfilePreviewCard(
                        profile = uiState.publicPreviewProfile,
                        isDemoMode = uiState.isDemoMode,
                        realtimeConnected = uiState.realtimeConnected,
                        pulseMillis = uiState.lastRealtimePulseMillis,
                        palette = palette,
                        modifier = Modifier.weight(0.95f)
                    )
                }
            } else {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .widthIn(max = 560.dp),
                    verticalArrangement = Arrangement.spacedBy(14.dp)
                ) {
                    ProfileEditorCard(
                        uiState = uiState,
                        palette = palette,
                        onPickAvatar = onPickAvatar,
                        onFullNameChanged = onFullNameChanged,
                        onUsernameChanged = onUsernameChanged,
                        onBioChanged = onBioChanged,
                        onSaveProfile = onSaveProfile,
                        onRequestSignOut = onRequestSignOut
                    )
                    PublicProfilePreviewCard(
                        profile = uiState.publicPreviewProfile,
                        isDemoMode = uiState.isDemoMode,
                        realtimeConnected = uiState.realtimeConnected,
                        pulseMillis = uiState.lastRealtimePulseMillis,
                        palette = palette
                    )
                }
            }

            Spacer(Modifier.height(28.dp))
        }
    }
}

@Composable
private fun ProfileEditorCard(
    uiState: ProfileUiState,
    palette: ProfilePalette,
    onPickAvatar: () -> Unit,
    onFullNameChanged: (String) -> Unit,
    onUsernameChanged: (String) -> Unit,
    onBioChanged: (String) -> Unit,
    onSaveProfile: () -> Unit,
    onRequestSignOut: () -> Unit,
    modifier: Modifier = Modifier
) {
    val fieldColors = OutlinedTextFieldDefaults.colors(
        focusedBorderColor = palette.accent,
        unfocusedBorderColor = palette.border,
        errorBorderColor = palette.danger,
        focusedTextColor = palette.textPrimary,
        unfocusedTextColor = palette.textPrimary,
        focusedContainerColor = palette.cardMuted,
        unfocusedContainerColor = palette.cardMuted,
        errorContainerColor = palette.dangerSoft.copy(alpha = 0.5f),
        focusedLabelColor = palette.accent,
        unfocusedLabelColor = palette.textSecondary,
        cursorColor = palette.accent
    )

    val avatarStatusText = when (val st = uiState.avatarState) {
        AvatarUploadState.Idle -> ""
        AvatarUploadState.Compressing -> "Rasm siqilmoqda..."
        AvatarUploadState.Uploading -> "Yuklanmoqda..."
        is AvatarUploadState.Uploaded -> "Yuklandi (~${st.sizeKb} KB)"
        is AvatarUploadState.Error -> st.message
    }
    val avatarStatusColor = when (uiState.avatarState) {
        is AvatarUploadState.Uploaded -> palette.success
        is AvatarUploadState.Error -> palette.danger
        AvatarUploadState.Compressing, AvatarUploadState.Uploading -> palette.accent
        AvatarUploadState.Idle -> palette.textTertiary
    }

    ProfileBentoCard(palette = palette, modifier = modifier.fillMaxWidth()) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(18.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            // Avatar Row with Camera Overlay
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(16.dp)
            ) {
                Box(
                    modifier = Modifier
                        .size(92.dp)
                        .clickable(onClick = onPickAvatar)
                        .testTag("profile_avatar_picker")
                ) {
                    ProfileAvatarImage(
                        avatarUrl = uiState.draftAvatarUrl,
                        localPath = uiState.draftAvatarLocalPath,
                        displayName = uiState.draftFullName.ifBlank { "E.me" },
                        palette = palette,
                        size = 88.dp,
                        cacheKeySeed = when (val st = uiState.avatarState) {
                            is AvatarUploadState.Uploaded -> st.updatedAtMillis
                            else -> uiState.lastRealtimePulseMillis
                        }
                    )
                    Surface(
                        shape = CircleShape,
                        color = palette.accent,
                        border = BorderStroke(2.5.dp, palette.card),
                        modifier = Modifier
                            .size(34.dp)
                            .align(Alignment.BottomEnd)
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            if (uiState.avatarState == AvatarUploadState.Compressing ||
                                uiState.avatarState == AvatarUploadState.Uploading
                            ) {
                                CircularProgressIndicator(
                                    color = Color.White,
                                    strokeWidth = 2.dp,
                                    modifier = Modifier.size(16.dp)
                                )
                            } else {
                                EmeAnimatedIcon(
                                    kind = EmeIconKind.PHOTO,
                                    tint = Color.White,
                                    size = 16.dp
                                )
                            }
                        }
                    }
                }

                Column(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    Text(
                        text = "Profil rasmi",
                        color = palette.textPrimary,
                        fontSize = 15.5.sp,
                        fontWeight = FontWeight.Bold
                    )
                    if (avatarStatusText.isNotBlank()) {
                        Text(
                            text = avatarStatusText,
                            color = avatarStatusColor,
                            fontSize = 12.5.sp,
                            fontWeight = FontWeight.Medium,
                            maxLines = 2
                        )
                    }
                    if (uiState.savedProfile.email.isNotBlank()) {
                        Text(
                            text = uiState.savedProfile.email,
                            color = palette.textTertiary,
                            fontSize = 11.5.sp,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            }

            HorizontalDivider(color = palette.border, thickness = 1.dp)

            // Full Name
            OutlinedTextField(
                value = uiState.draftFullName,
                onValueChange = onFullNameChanged,
                label = { Text("Ism va familiya") },
                placeholder = { Text("Masalan: Azizbek Karimov", color = palette.textTertiary) },
                singleLine = true,
                isError = uiState.fullNameError != null,
                supportingText = uiState.fullNameError?.let { err ->
                    { Text(err, color = palette.danger, fontSize = 12.sp) }
                },
                keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Words),
                shape = RoundedCornerShape(14.dp),
                colors = fieldColors,
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("profile_full_name_input")
            )

            // Username (@ prefixed + live validation)
            OutlinedTextField(
                value = uiState.draftUsername,
                onValueChange = onUsernameChanged,
                label = { Text("Username") },
                placeholder = { Text("azizbek_dev", color = palette.textTertiary) },
                prefix = {
                    Text(
                        text = "@",
                        color = palette.accent,
                        fontWeight = FontWeight.Bold
                    )
                },
                trailingIcon = {
                    when (uiState.usernameCheckState) {
                        UsernameCheckState.CHECKING -> CircularProgressIndicator(
                            color = palette.accent,
                            strokeWidth = 2.dp,
                            modifier = Modifier.size(18.dp)
                        )
                        UsernameCheckState.AVAILABLE -> EmeAnimatedIcon(
                            kind = EmeIconKind.CHECK_CIRCLE,
                            tint = palette.success,
                            size = 18.dp
                        )
                        UsernameCheckState.TAKEN, UsernameCheckState.INVALID -> EmeAnimatedIcon(
                            kind = EmeIconKind.ERROR,
                            tint = palette.danger,
                            size = 18.dp
                        )
                        UsernameCheckState.IDLE -> Unit
                    }
                },
                singleLine = true,
                isError = uiState.usernameError != null,
                supportingText = {
                    val text = when {
                        uiState.usernameError != null -> uiState.usernameError
                        uiState.usernameCheckState == UsernameCheckState.CHECKING -> "Tekshirilmoqda..."
                        uiState.usernameCheckState == UsernameCheckState.AVAILABLE -> "Bo'sh ✓"
                        else -> "Kamida 6 ta belgi"
                    }
                    val color = when {
                        uiState.usernameError != null -> palette.danger
                        uiState.usernameCheckState == UsernameCheckState.AVAILABLE -> palette.success
                        else -> palette.textTertiary
                    }
                    Text(text = text, color = color, fontSize = 12.sp, fontWeight = FontWeight.Medium)
                },
                keyboardOptions = KeyboardOptions(
                    keyboardType = KeyboardType.Ascii,
                    capitalization = KeyboardCapitalization.None
                ),
                shape = RoundedCornerShape(14.dp),
                colors = fieldColors,
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("profile_username_input")
            )

            // Bio (150-char counter)
            OutlinedTextField(
                value = uiState.draftBio,
                onValueChange = onBioChanged,
                label = { Text("Bio") },
                placeholder = { Text("O'zingiz va o'qish maqsadlaringiz haqida...", color = palette.textTertiary) },
                minLines = 3,
                maxLines = 4,
                supportingText = {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.End
                    ) {
                        Text(
                            text = "${uiState.draftBio.length} / ${ProfileValidator.MAX_BIO_LENGTH}",
                            color = if (uiState.draftBio.length >= ProfileValidator.MAX_BIO_LENGTH) {
                                palette.warning
                            } else {
                                palette.textTertiary
                            },
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Medium
                        )
                    }
                },
                shape = RoundedCornerShape(14.dp),
                colors = fieldColors,
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("profile_bio_input")
            )

            // Save Button (disabled until username is valid and available)
            val isUsernameReady = uiState.usernameError == null &&
                uiState.usernameCheckState == UsernameCheckState.AVAILABLE
            Button(
                onClick = onSaveProfile,
                enabled = !uiState.isSaving && !uiState.isLoadingProfile && isUsernameReady,
                shape = RoundedCornerShape(14.dp),
                colors = ButtonDefaults.buttonColors(
                    containerColor = palette.accent,
                    contentColor = Color.White,
                    disabledContainerColor = palette.accent.copy(alpha = 0.42f),
                    disabledContentColor = Color.White.copy(alpha = 0.85f)
                ),
                modifier = Modifier
                    .fillMaxWidth()
                    .height(50.dp)
                    .testTag("profile_save_button")
            ) {
                if (uiState.isSaving) {
                    CircularProgressIndicator(
                        color = Color.White,
                        strokeWidth = 2.dp,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(Modifier.width(10.dp))
                    Text(
                        text = "Saqlanmoqda...",
                        fontSize = 15.sp,
                        fontWeight = FontWeight.SemiBold
                    )
                } else {
                    EmeAnimatedIcon(
                        kind = EmeIconKind.CHECK,
                        tint = Color.White,
                        size = 18.dp
                    )
                    Spacer(Modifier.width(8.dp))
                    Text(
                        text = "O'zgarishlarni saqlash",
                        fontSize = 15.sp,
                        fontWeight = FontWeight.Bold
                    )
                }
            }

            // Sign Out Button
            OutlinedButton(
                onClick = onRequestSignOut,
                shape = RoundedCornerShape(14.dp),
                border = BorderStroke(1.dp, palette.danger.copy(alpha = 0.45f)),
                colors = ButtonDefaults.outlinedButtonColors(contentColor = palette.danger),
                modifier = Modifier
                    .fillMaxWidth()
                    .height(48.dp)
                    .testTag("profile_sign_out_button")
            ) {
                Text(
                    text = "Chiqish",
                    fontSize = 14.5.sp,
                    fontWeight = FontWeight.SemiBold
                )
            }
        }
    }
}
