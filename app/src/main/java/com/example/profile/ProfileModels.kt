package com.example.profile

import java.io.File
import java.net.URI

data class UserProfile(
    val id: String = "",
    val fullName: String = "",
    val username: String = "",
    val bio: String = "",
    val avatarUrl: String = "",
    val updatedAt: Long = 0L,
    val email: String = ""
)

data class AuthSession(
    val accessToken: String,
    val refreshToken: String,
    val userId: String,
    val email: String,
    val expiresAtMillis: Long
)

data class CompressedAvatar(
    val bytes: ByteArray,
    val sizeKb: Int,
    val localFile: File?,
    val mimeType: String = "image/webp",
    val extension: String = "webp"
) {
    override fun equals(other: Any?): Boolean {
        if (this === other) return true
        if (other !is CompressedAvatar) return false
        return bytes.contentEquals(other.bytes) &&
            sizeKb == other.sizeKb &&
            localFile == other.localFile &&
            mimeType == other.mimeType &&
            extension == other.extension
    }

    override fun hashCode(): Int {
        var result = bytes.contentHashCode()
        result = 31 * result + sizeKb
        result = 31 * result + (localFile?.hashCode() ?: 0)
        result = 31 * result + mimeType.hashCode()
        result = 31 * result + extension.hashCode()
        return result
    }
}

sealed interface AvatarUploadState {
    data object Idle : AvatarUploadState
    data object Compressing : AvatarUploadState
    data object Uploading : AvatarUploadState
    data class Uploaded(
        val sizeKb: Int,
        val previewUrl: String,
        val updatedAtMillis: Long = System.currentTimeMillis()
    ) : AvatarUploadState
    data class Error(val message: String) : AvatarUploadState
}

enum class UsernameCheckState {
    IDLE,
    CHECKING,
    AVAILABLE,
    TAKEN,
    INVALID
}

data class ProfileUiState(
    val isSupabaseConfigured: Boolean = false,
    val isPrivilegedKeyDetected: Boolean = false,
    val isLoggedIn: Boolean = false,
    val isDemoMode: Boolean = false,
    val isAuthenticating: Boolean = false,
    val isLoadingProfile: Boolean = false,
    val isSaving: Boolean = false,
    val savedProfile: UserProfile = UserProfile(),
    val publicPreviewProfile: UserProfile = UserProfile(),
    val draftFullName: String = "",
    val draftUsername: String = "",
    val draftBio: String = "",
    val draftAvatarUrl: String = "",
    val draftAvatarLocalPath: String = "",
    val fullNameError: String? = null,
    val usernameError: String? = null,
    val usernameCheckState: UsernameCheckState = UsernameCheckState.IDLE,
    val avatarState: AvatarUploadState = AvatarUploadState.Idle,
    val realtimeConnected: Boolean = false,
    val lastRealtimePulseMillis: Long = 0L,
    val showSignOutDialog: Boolean = false,
    val feedbackMessage: String? = null,
    val isFeedbackError: Boolean = false
)

object ProfileValidator {
    const val MAX_FULL_NAME_LENGTH = 60
    const val MAX_BIO_LENGTH = 150
    const val MIN_USERNAME_LENGTH = 6
    const val MAX_USERNAME_LENGTH = 24
    const val MAX_AVATAR_BYTES = 512 * 1024
    const val APP_OWNER_EMAIL = "yourbgm3@gmail.com"
    const val OWNER_SPECIAL_USERNAME = "me"

    val USERNAME_REGEX = Regex("^[a-z0-9_]{6,24}$")
    private val RESERVED_USERNAMES = setOf("me", "admin", "support", "root", "eme", "owner")

    fun normalizeUsernameInput(raw: String): String {
        return raw.removePrefix("@").trim().lowercase()
    }

    fun isAppOwnerEmail(email: String): Boolean {
        return email.trim().lowercase() == APP_OWNER_EMAIL
    }

    /**
     * Validates a normalized username with concise Uzbek error text.
     * Regular users: strictly 6..24 chars matching `^[a-z0-9_]{6,24}$`.
     * App owner (`yourbgm3@gmail.com`) alone may additionally claim `me`.
     */
    fun validateUsername(raw: String, userEmail: String = ""): String? {
        val value = normalizeUsernameInput(raw)
        val isOwner = isAppOwnerEmail(userEmail)
        return when {
            value == OWNER_SPECIAL_USERNAME && isOwner -> null
            value in RESERVED_USERNAMES -> "Bu nom band"
            value.isEmpty() -> "Kamida 6 ta belgi"
            value.length < MIN_USERNAME_LENGTH -> "Kamida 6 ta belgi"
            value.length > MAX_USERNAME_LENGTH -> "Kamida 6 ta belgi"
            !USERNAME_REGEX.matches(value) -> "Kamida 6 ta belgi"
            else -> null
        }
    }

    fun validateFullName(raw: String): String? {
        val value = raw.trim()
        return when {
            value.isEmpty() -> "Ism kiriting"
            value.length < 2 -> "Kamida 2 ta belgi"
            value.length > MAX_FULL_NAME_LENGTH -> "Juda uzun"
            else -> null
        }
    }

    fun sanitizeBio(raw: String): String {
        return raw.take(MAX_BIO_LENGTH)
    }

    fun isPlaceholderValue(value: String): Boolean {
        val trimmed = value.trim()
        return trimmed.isEmpty() ||
            trimmed.equals("YOUR_SUPABASE_URL", ignoreCase = true) ||
            trimmed.equals("YOUR_SUPABASE_ANON_KEY", ignoreCase = true) ||
            trimmed.startsWith("YOUR_", ignoreCase = true)
    }

    /**
     * Detects privileged server-only Supabase keys that must NEVER be bundled inside a client APK.
     */
    fun isPrivilegedSupabaseKey(key: String): Boolean {
        val trimmed = key.trim()
        return trimmed.startsWith("sb_secret_", ignoreCase = true) ||
            trimmed.startsWith("sbp_", ignoreCase = true) ||
            trimmed.contains("service_role", ignoreCase = true)
    }

    fun isValidHttpsUrl(rawUrl: String): Boolean {
        val trimmed = rawUrl.trim()
        if (trimmed.isEmpty()) return false
        return runCatching {
            val uri = URI(trimmed)
            val scheme = uri.scheme?.lowercase()
            scheme == "https" && !uri.host.isNullOrBlank()
        }.getOrDefault(false)
    }

    fun appendCacheBuster(url: String, timestampMillis: Long): String {
        val trimmed = url.trim()
        if (trimmed.isEmpty()) return ""
        val withoutExistingT = trimmed
            .replace(Regex("([?&])t=\\d+(&?)")) { match ->
                val prefix = match.groupValues[1]
                val suffix = match.groupValues[2]
                if (prefix == "?" && suffix == "&") "?" else if (suffix == "&") "&" else ""
            }
            .trimEnd('?', '&')
        val separator = if (withoutExistingT.contains("?")) "&" else "?"
        return "${withoutExistingT}${separator}t=$timestampMillis"
    }

    fun formatSizeKb(byteCount: Int): Int {
        if (byteCount <= 0) return 0
        return ((byteCount + 512) / 1024).coerceAtLeast(1)
    }
}
