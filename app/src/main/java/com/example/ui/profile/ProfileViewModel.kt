package com.example.ui.profile

import android.app.Application
import android.net.Uri
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.profile.AuthSession
import com.example.profile.AvatarImageProcessor
import com.example.profile.AvatarUploadState
import com.example.profile.ProfileSessionStore
import com.example.profile.ProfileUiState
import com.example.profile.ProfileValidator
import com.example.profile.SupabaseConfig
import com.example.profile.SupabaseProfileClient
import com.example.profile.UserProfile
import com.example.profile.UsernameCheckState
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

class ProfileViewModel(application: Application) : AndroidViewModel(application) {

    private val appContext = application.applicationContext
    private val sessionStore = ProfileSessionStore(appContext)
    private val supabase = SupabaseProfileClient()

    private val _uiState = MutableStateFlow(
        ProfileUiState(
            isSupabaseConfigured = SupabaseConfig.isConfigured(),
            isPrivilegedKeyDetected = SupabaseConfig.isPrivilegedKey()
        )
    )
    val uiState: StateFlow<ProfileUiState> = _uiState.asStateFlow()

    private val _activeSession = MutableStateFlow<AuthSession?>(null)
    val activeSession: StateFlow<AuthSession?> = _activeSession.asStateFlow()

    private var currentSession: AuthSession? = null
        set(value) {
            field = value
            _activeSession.value = value
        }
    private var usernameCheckJob: Job? = null

    init {
        restoreState()
    }

    private fun restoreState() {
        viewModelScope.launch {
            // Ensure legacy demo mode flag is cleared so users always authenticate with Google.
            if (sessionStore.isDemoMode()) {
                sessionStore.setDemoMode(false)
            }
            val savedSession = sessionStore.loadSession()
            if (savedSession != null && supabase.isConfigured()) {
                val activeSession = if (savedSession.expiresAtMillis <= System.currentTimeMillis() + 60_000L &&
                    savedSession.refreshToken.isNotBlank()
                ) {
                    supabase.refreshSession(savedSession.refreshToken).getOrNull()?.also {
                        sessionStore.saveSession(it)
                    }
                } else {
                    savedSession
                }

                if (activeSession != null) {
                    activateLiveSession(activeSession)
                } else {
                    sessionStore.clearSession()
                }
            }
        }
    }

    fun setDemoMode(enabled: Boolean) {
        viewModelScope.launch {
            if (enabled) {
                enterDemoModeInternal(persistFlag = true)
            } else {
                supabase.disconnectRealtime()
                currentSession = null
                sessionStore.setDemoMode(false)
                _uiState.update {
                    ProfileUiState(
                        isSupabaseConfigured = SupabaseConfig.isConfigured(),
                        isPrivilegedKeyDetected = SupabaseConfig.isPrivilegedKey(),
                        feedbackMessage = "Demo rejimidan chiqildi"
                    )
                }
            }
        }
    }

    private suspend fun enterDemoModeInternal(persistFlag: Boolean) {
        supabase.disconnectRealtime()
        currentSession = null
        if (persistFlag) {
            sessionStore.setDemoMode(true)
        }
        val demo = sessionStore.loadDemoProfile()
        val hasLocalFile = demo.avatarUrl.isNotBlank() && java.io.File(demo.avatarUrl).exists()
        val safePath = if (hasLocalFile) demo.avatarUrl else ""
        val cleanProfile = demo.copy(avatarUrl = safePath)
        _uiState.update {
            ProfileUiState(
                isSupabaseConfigured = SupabaseConfig.isConfigured(),
                isPrivilegedKeyDetected = SupabaseConfig.isPrivilegedKey(),
                isLoggedIn = true,
                isDemoMode = true,
                savedProfile = cleanProfile,
                publicPreviewProfile = cleanProfile,
                draftFullName = cleanProfile.fullName,
                draftUsername = cleanProfile.username,
                draftBio = cleanProfile.bio,
                draftAvatarUrl = "",
                draftAvatarLocalPath = safePath,
                usernameCheckState = UsernameCheckState.AVAILABLE,
                realtimeConnected = true,
                lastRealtimePulseMillis = cleanProfile.updatedAt
            )
        }
    }

    /**
     * Builds the Google OAuth PKCE authorization URL and persists verifier/state securely.
     * Caller launches the returned URL in the system browser / Custom Tab.
     */
    fun startGoogleSignIn(onLaunchUrl: (String) -> Unit) {
        if (SupabaseConfig.isPrivilegedKey()) {
            _uiState.update {
                it.copy(
                    isPrivilegedKeyDetected = true,
                    feedbackMessage = "Xato kalit: sb_secret_ emas, public (anon / sb_publishable_) kalitini kiriting",
                    isFeedbackError = true
                )
            }
            return
        }
        if (!supabase.isConfigured()) {
            _uiState.update {
                it.copy(
                    feedbackMessage = "Avval Supabase kalitlarini kiriting",
                    isFeedbackError = true
                )
            }
            return
        }
        viewModelScope.launch {
            _uiState.update { it.copy(isAuthenticating = true) }
            supabase.buildGoogleOAuthRequest()
                .onSuccess { req ->
                    sessionStore.savePkceContext(req.codeVerifier, req.state)
                    onLaunchUrl(req.authorizationUrl)
                    _uiState.update { it.copy(isAuthenticating = false) }
                }
                .onFailure { err ->
                    _uiState.update {
                        it.copy(
                            isAuthenticating = false,
                            feedbackMessage = err.message ?: "Google orqali kirishni boshlab bo'lmadi",
                            isFeedbackError = true
                        )
                    }
                }
        }
    }

    /**
     * Handles the `eme://auth-callback?...` redirect URI from Google OAuth via Supabase.
     */
    fun handleAuthCallback(uri: Uri) {
        if (uri.scheme != "eme" || uri.host != "auth-callback") return
        val errorDesc = uri.getQueryParameter("error_description") ?: uri.getQueryParameter("error")
        if (!errorDesc.isNullOrBlank()) {
            _uiState.update {
                it.copy(
                    isAuthenticating = false,
                    feedbackMessage = "Kirish bekor qilindi yoki xatolik yuz berdi",
                    isFeedbackError = true
                )
            }
            return
        }

        val code = uri.getQueryParameter("code")
        val returnedState = uri.getQueryParameter("state")
        if (code.isNullOrBlank()) {
            _uiState.update {
                it.copy(
                    isAuthenticating = false,
                    feedbackMessage = "Tasdiqlash kodi topilmadi",
                    isFeedbackError = true
                )
            }
            return
        }

        viewModelScope.launch {
            _uiState.update { it.copy(isAuthenticating = true) }
            val pkce = sessionStore.consumePkceContext()
            if (pkce == null || returnedState.isNullOrBlank() || returnedState != pkce.second) {
                _uiState.update {
                    it.copy(
                        isAuthenticating = false,
                        feedbackMessage = "Xavfsizlik tekshiruvi amalga oshmadi. Qayta urinib ko'ring",
                        isFeedbackError = true
                    )
                }
                return@launch
            }

            supabase.exchangePkceCode(code = code, codeVerifier = pkce.first)
                .onSuccess { session ->
                    sessionStore.setDemoMode(false)
                    sessionStore.saveSession(session)
                    activateLiveSession(session)
                }
                .onFailure { err ->
                    _uiState.update {
                        it.copy(
                            isAuthenticating = false,
                            feedbackMessage = err.message ?: "Google orqali kirishda xatolik",
                            isFeedbackError = true
                        )
                    }
                }
        }
    }

    private suspend fun activateLiveSession(session: AuthSession) {
        currentSession = session
        _uiState.update {
            it.copy(
                isAuthenticating = false,
                isLoadingProfile = true,
                isLoggedIn = true,
                isDemoMode = false
            )
        }

        val fetched = supabase.fetchProfile(session.userId, session.accessToken).getOrNull()
        val initialProfile = fetched?.copy(email = session.email) ?: UserProfile(
            id = session.userId,
            fullName = session.email.substringBefore("@").replaceFirstChar { ch -> ch.uppercase() },
            username = "",
            bio = "",
            avatarUrl = "",
            updatedAt = System.currentTimeMillis(),
            email = session.email
        )

        _uiState.update {
            it.copy(
                isLoadingProfile = false,
                savedProfile = initialProfile,
                publicPreviewProfile = initialProfile,
                draftFullName = initialProfile.fullName,
                draftUsername = initialProfile.username,
                draftBio = initialProfile.bio,
                draftAvatarUrl = initialProfile.avatarUrl,
                draftAvatarLocalPath = "",
                usernameError = null,
                usernameCheckState = if (initialProfile.username.isNotBlank()) {
                    UsernameCheckState.AVAILABLE
                } else {
                    UsernameCheckState.IDLE
                }
            )
        }

        // Subscribe to Supabase Realtime postgres_changes (UPDATE) for live public preview card.
        supabase.subscribeProfileRealtime(
            scope = viewModelScope,
            userId = session.userId,
            accessToken = session.accessToken,
            onProfileUpdated = { updated ->
                val withCacheBust = if (updated.avatarUrl.isNotBlank()) {
                    updated.copy(
                        avatarUrl = ProfileValidator.appendCacheBuster(
                            updated.avatarUrl,
                            System.currentTimeMillis()
                        ),
                        email = session.email
                    )
                } else {
                    updated.copy(email = session.email)
                }
                _uiState.update {
                    it.copy(
                        publicPreviewProfile = withCacheBust,
                        lastRealtimePulseMillis = System.currentTimeMillis()
                    )
                }
            },
            onConnectionChanged = { connected ->
                _uiState.update { it.copy(realtimeConnected = connected) }
            }
        )
    }

    fun onFullNameChanged(value: String) {
        val clipped = value.take(ProfileValidator.MAX_FULL_NAME_LENGTH)
        _uiState.update {
            it.copy(
                draftFullName = clipped,
                fullNameError = if (it.fullNameError != null) ProfileValidator.validateFullName(clipped) else null
            )
        }
    }

    fun onUsernameChanged(value: String) {
        val normalized = ProfileValidator.normalizeUsernameInput(value)
        val userEmail = _uiState.value.savedProfile.email
        val validationError = ProfileValidator.validateUsername(normalized, userEmail)
        usernameCheckJob?.cancel()

        if (validationError != null) {
            _uiState.update {
                it.copy(
                    draftUsername = normalized,
                    usernameError = validationError,
                    usernameCheckState = UsernameCheckState.INVALID
                )
            }
            return
        }

        val state = _uiState.value
        if (normalized == state.savedProfile.username) {
            _uiState.update {
                it.copy(
                    draftUsername = normalized,
                    usernameError = null,
                    usernameCheckState = UsernameCheckState.AVAILABLE
                )
            }
            return
        }

        _uiState.update {
            it.copy(
                draftUsername = normalized,
                usernameError = null,
                usernameCheckState = UsernameCheckState.CHECKING
            )
        }

        usernameCheckJob = viewModelScope.launch {
            delay(380L)
            val latest = _uiState.value
            if (latest.isDemoMode) {
                val reservedDemoTaken = setOf("admin", "eme", "support", "root", "testuser")
                val taken = normalized in reservedDemoTaken
                _uiState.update {
                    it.copy(
                        usernameError = if (taken) "Band" else null,
                        usernameCheckState = if (taken) UsernameCheckState.TAKEN else UsernameCheckState.AVAILABLE
                    )
                }
            } else {
                val session = ensureFreshSession() ?: return@launch
                supabase.isUsernameAvailable(normalized, session.userId, session.accessToken)
                    .onSuccess { available ->
                        _uiState.update {
                            it.copy(
                                usernameError = if (available) null else "Band",
                                usernameCheckState = if (available) {
                                    UsernameCheckState.AVAILABLE
                                } else {
                                    UsernameCheckState.TAKEN
                                }
                            )
                        }
                    }
                    .onFailure {
                        _uiState.update { it.copy(usernameCheckState = UsernameCheckState.IDLE) }
                    }
            }
        }
    }

    fun onBioChanged(value: String) {
        _uiState.update { it.copy(draftBio = ProfileValidator.sanitizeBio(value)) }
    }

    fun onAvatarPicked(uri: Uri) {
        viewModelScope.launch {
            _uiState.update { it.copy(avatarState = AvatarUploadState.Compressing) }
            val result = AvatarImageProcessor.processAvatar(appContext, uri)
            result.onFailure { err ->
                _uiState.update {
                    it.copy(
                        avatarState = AvatarUploadState.Error(
                            err.message ?: "Rasmni qayta ishlab bo'lmadi"
                        ),
                        feedbackMessage = err.message ?: "Rasmni qayta ishlab bo'lmadi",
                        isFeedbackError = true
                    )
                }
                return@launch
            }

            val compressed = result.getOrThrow()
            val localPath = compressed.localFile?.absolutePath.orEmpty()
            val current = _uiState.value

            if (current.isDemoMode) {
                val now = System.currentTimeMillis()
                _uiState.update {
                    it.copy(
                        draftAvatarLocalPath = localPath,
                        avatarState = AvatarUploadState.Uploaded(
                            sizeKb = compressed.sizeKb,
                            previewUrl = localPath,
                            updatedAtMillis = now
                        ),
                        feedbackMessage = "Yuklandi (~${compressed.sizeKb} KB)",
                        isFeedbackError = false
                    )
                }
                return@launch
            }

            val session = ensureFreshSession() ?: run {
                _uiState.update {
                    it.copy(
                        avatarState = AvatarUploadState.Error("Avval tizimga kiring"),
                        feedbackMessage = "Avval tizimga kiring",
                        isFeedbackError = true
                    )
                }
                return@launch
            }

            _uiState.update {
                it.copy(
                    draftAvatarLocalPath = localPath,
                    avatarState = AvatarUploadState.Uploading
                )
            }

            supabase.uploadAvatar(
                userId = session.userId,
                imageBytes = compressed.bytes,
                accessToken = session.accessToken,
                mimeType = compressed.mimeType,
                extension = compressed.extension
            ).onSuccess { publicUrlWithBuster ->
                _uiState.update {
                    it.copy(
                        draftAvatarUrl = publicUrlWithBuster,
                        avatarState = AvatarUploadState.Uploaded(
                            sizeKb = compressed.sizeKb,
                            previewUrl = publicUrlWithBuster,
                            updatedAtMillis = System.currentTimeMillis()
                        ),
                        feedbackMessage = "Yuklandi (~${compressed.sizeKb} KB)",
                        isFeedbackError = false
                    )
                }
            }.onFailure { err ->
                _uiState.update {
                    it.copy(
                        avatarState = AvatarUploadState.Error(
                            err.message ?: "Rasmni yuklab bo'lmadi"
                        ),
                        feedbackMessage = err.message ?: "Rasmni yuklab bo'lmadi",
                        isFeedbackError = true
                    )
                }
            }
        }
    }

    fun saveProfile() {
        val state = _uiState.value
        if (state.isSaving) return

        val fullNameError = ProfileValidator.validateFullName(state.draftFullName)
        val usernameNormalized = ProfileValidator.normalizeUsernameInput(state.draftUsername)
        val usernameError = ProfileValidator.validateUsername(usernameNormalized, state.savedProfile.email)
            ?: if (state.usernameCheckState == UsernameCheckState.TAKEN) {
                "Band"
            } else {
                null
            }

        if (fullNameError != null || usernameError != null) {
            _uiState.update {
                it.copy(
                    fullNameError = fullNameError,
                    usernameError = usernameError,
                    usernameCheckState = if (usernameError != null) {
                        UsernameCheckState.INVALID
                    } else {
                        it.usernameCheckState
                    }
                )
            }
            return
        }

        viewModelScope.launch {
            _uiState.update { it.copy(isSaving = true) }
            val now = System.currentTimeMillis()
            val sanitizedBio = ProfileValidator.sanitizeBio(state.draftBio.trim())

            if (state.isDemoMode) {
                delay(450L)
                val updated = state.savedProfile.copy(
                    fullName = state.draftFullName.trim(),
                    username = usernameNormalized,
                    bio = sanitizedBio,
                    avatarUrl = state.draftAvatarLocalPath,
                    updatedAt = now
                )
                sessionStore.saveDemoProfile(updated, state.draftAvatarLocalPath)
                _uiState.update {
                    it.copy(
                        isSaving = false,
                        savedProfile = updated,
                        publicPreviewProfile = updated,
                        draftUsername = usernameNormalized,
                        draftBio = sanitizedBio,
                        usernameCheckState = UsernameCheckState.AVAILABLE,
                        lastRealtimePulseMillis = now,
                        feedbackMessage = "Profil muvaffaqiyatli yangilandi!",
                        isFeedbackError = false
                    )
                }
                return@launch
            }

            val session = ensureFreshSession() ?: run {
                _uiState.update {
                    it.copy(
                        isSaving = false,
                        feedbackMessage = "Sessiya tugagan. Qayta kiring",
                        isFeedbackError = true
                    )
                }
                return@launch
            }

            val toSave = state.savedProfile.copy(
                id = session.userId,
                fullName = state.draftFullName.trim(),
                username = usernameNormalized,
                bio = sanitizedBio,
                avatarUrl = state.draftAvatarUrl,
                updatedAt = now,
                email = session.email
            )

            supabase.upsertProfile(toSave, session.accessToken)
                .onSuccess { saved ->
                    val withCacheBust = if (saved.avatarUrl.isNotBlank()) {
                        saved.copy(
                            avatarUrl = ProfileValidator.appendCacheBuster(saved.avatarUrl, now)
                        )
                    } else {
                        saved
                    }
                    _uiState.update {
                        it.copy(
                            isSaving = false,
                            savedProfile = withCacheBust,
                            publicPreviewProfile = withCacheBust,
                            draftUsername = withCacheBust.username,
                            draftBio = withCacheBust.bio,
                            draftAvatarUrl = withCacheBust.avatarUrl,
                            usernameError = null,
                            usernameCheckState = UsernameCheckState.AVAILABLE,
                            lastRealtimePulseMillis = now,
                            feedbackMessage = "Profil muvaffaqiyatli yangilandi!",
                            isFeedbackError = false
                        )
                    }
                }
                .onFailure { err ->
                    val msg = err.message ?: "Profilni saqlab bo'lmadi"
                    _uiState.update {
                        it.copy(
                            isSaving = false,
                            usernameError = if (msg.contains("band", ignoreCase = true)) msg else it.usernameError,
                            usernameCheckState = if (msg.contains("band", ignoreCase = true)) {
                                UsernameCheckState.TAKEN
                            } else {
                                it.usernameCheckState
                            },
                            feedbackMessage = msg,
                            isFeedbackError = true
                        )
                    }
                }
        }
    }

    fun requestSignOut() {
        _uiState.update { it.copy(showSignOutDialog = true) }
    }

    fun dismissSignOutDialog() {
        _uiState.update { it.copy(showSignOutDialog = false) }
    }

    fun confirmSignOut() {
        viewModelScope.launch {
            val session = currentSession
            supabase.disconnectRealtime()
            if (session != null && !_uiState.value.isDemoMode) {
                supabase.signOut(session.accessToken)
            }
            sessionStore.clearSession()
            sessionStore.setDemoMode(false)
            currentSession = null
            _uiState.update {
                ProfileUiState(
                    isSupabaseConfigured = SupabaseConfig.isConfigured(),
                    isPrivilegedKeyDetected = SupabaseConfig.isPrivilegedKey(),
                    feedbackMessage = "Hisobdan chiqildi"
                )
            }
        }
    }

    private suspend fun ensureFreshSession(): AuthSession? {
        val session = currentSession ?: return null
        if (session.expiresAtMillis > System.currentTimeMillis() + 60_000L) {
            return session
        }
        if (session.refreshToken.isBlank()) return session
        val refreshed = supabase.refreshSession(session.refreshToken).getOrNull() ?: return null
        currentSession = refreshed
        sessionStore.saveSession(refreshed)
        return refreshed
    }

    fun consumeFeedback() {
        _uiState.update { it.copy(feedbackMessage = null, isFeedbackError = false) }
    }

    override fun onCleared() {
        usernameCheckJob?.cancel()
        supabase.disconnectRealtime()
        super.onCleared()
    }
}
