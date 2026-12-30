package com.example.profile

import android.content.Context
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.util.Base64
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.first
import java.security.KeyStore
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec

private val Context.profileDataStore: DataStore<Preferences> by preferencesDataStore(name = "eme_profile_store")

/**
 * Local DataStore for Demo/Preview profile state and encrypted Supabase OAuth session tokens.
 * Tokens are encrypted with an Android Keystore AES/GCM key and never logged.
 */
class ProfileSessionStore(private val context: Context) {

    private object Keys {
        val IS_DEMO_MODE = booleanPreferencesKey("is_demo_mode")
        val DEMO_FULL_NAME = stringPreferencesKey("demo_full_name")
        val DEMO_USERNAME = stringPreferencesKey("demo_username")
        val DEMO_BIO = stringPreferencesKey("demo_bio")
        val DEMO_AVATAR_PATH = stringPreferencesKey("demo_avatar_path")
        val DEMO_UPDATED_AT = longPreferencesKey("demo_updated_at")

        val ENC_ACCESS_TOKEN = stringPreferencesKey("enc_access_token")
        val ENC_REFRESH_TOKEN = stringPreferencesKey("enc_refresh_token")
        val SESSION_USER_ID = stringPreferencesKey("session_user_id")
        val SESSION_EMAIL = stringPreferencesKey("session_email")
        val SESSION_EXPIRES_AT = longPreferencesKey("session_expires_at")

        val PKCE_VERIFIER = stringPreferencesKey("pkce_verifier")
        val PKCE_STATE = stringPreferencesKey("pkce_state")
    }

    suspend fun isDemoMode(): Boolean {
        return context.profileDataStore.data.first()[Keys.IS_DEMO_MODE] ?: false
    }

    suspend fun setDemoMode(enabled: Boolean) {
        context.profileDataStore.edit { it[Keys.IS_DEMO_MODE] = enabled }
    }

    suspend fun loadDemoProfile(): UserProfile {
        val prefs = context.profileDataStore.data.first()
        val now = System.currentTimeMillis()
        return UserProfile(
            id = "demo-user-eme",
            fullName = prefs[Keys.DEMO_FULL_NAME] ?: "Azizbek Karimov",
            username = prefs[Keys.DEMO_USERNAME] ?: "azizbek_dev",
            bio = prefs[Keys.DEMO_BIO] ?: "Talaba · Har kuni e.me bilan maqsadli o'qish va rivojlanish.",
            avatarUrl = prefs[Keys.DEMO_AVATAR_PATH] ?: "",
            updatedAt = prefs[Keys.DEMO_UPDATED_AT] ?: now,
            email = "demo@e.me"
        )
    }

    suspend fun saveDemoProfile(profile: UserProfile, localAvatarPath: String) {
        context.profileDataStore.edit { prefs ->
            prefs[Keys.DEMO_FULL_NAME] = profile.fullName
            prefs[Keys.DEMO_USERNAME] = profile.username
            prefs[Keys.DEMO_BIO] = profile.bio
            prefs[Keys.DEMO_AVATAR_PATH] = localAvatarPath
            prefs[Keys.DEMO_UPDATED_AT] = profile.updatedAt
        }
    }

    suspend fun saveSession(session: AuthSession) {
        val encAccess = TokenCipher.encrypt(session.accessToken)
        val encRefresh = TokenCipher.encrypt(session.refreshToken)
        if (encAccess == null || encRefresh == null) return
        context.profileDataStore.edit { prefs ->
            prefs[Keys.ENC_ACCESS_TOKEN] = encAccess
            prefs[Keys.ENC_REFRESH_TOKEN] = encRefresh
            prefs[Keys.SESSION_USER_ID] = session.userId
            prefs[Keys.SESSION_EMAIL] = session.email
            prefs[Keys.SESSION_EXPIRES_AT] = session.expiresAtMillis
        }
    }

    suspend fun loadSession(): AuthSession? {
        val prefs = context.profileDataStore.data.first()
        val encAccess = prefs[Keys.ENC_ACCESS_TOKEN] ?: return null
        val encRefresh = prefs[Keys.ENC_REFRESH_TOKEN] ?: return null
        val userId = prefs[Keys.SESSION_USER_ID] ?: return null
        val email = prefs[Keys.SESSION_EMAIL] ?: ""
        val expiresAt = prefs[Keys.SESSION_EXPIRES_AT] ?: 0L
        val access = TokenCipher.decrypt(encAccess) ?: return null
        val refresh = TokenCipher.decrypt(encRefresh) ?: return null
        return AuthSession(
            accessToken = access,
            refreshToken = refresh,
            userId = userId,
            email = email,
            expiresAtMillis = expiresAt
        )
    }

    suspend fun clearSession() {
        context.profileDataStore.edit { prefs ->
            prefs.remove(Keys.ENC_ACCESS_TOKEN)
            prefs.remove(Keys.ENC_REFRESH_TOKEN)
            prefs.remove(Keys.SESSION_USER_ID)
            prefs.remove(Keys.SESSION_EMAIL)
            prefs.remove(Keys.SESSION_EXPIRES_AT)
            prefs.remove(Keys.PKCE_VERIFIER)
            prefs.remove(Keys.PKCE_STATE)
        }
    }

    suspend fun savePkceContext(verifier: String, state: String) {
        val encVerifier = TokenCipher.encrypt(verifier) ?: return
        context.profileDataStore.edit { prefs ->
            prefs[Keys.PKCE_VERIFIER] = encVerifier
            prefs[Keys.PKCE_STATE] = state
        }
    }

    suspend fun consumePkceContext(): Pair<String, String>? {
        val prefs = context.profileDataStore.data.first()
        val encVerifier = prefs[Keys.PKCE_VERIFIER] ?: return null
        val state = prefs[Keys.PKCE_STATE] ?: return null
        context.profileDataStore.edit { edit ->
            edit.remove(Keys.PKCE_VERIFIER)
            edit.remove(Keys.PKCE_STATE)
        }
        val verifier = TokenCipher.decrypt(encVerifier) ?: return null
        return verifier to state
    }
}

private object TokenCipher {
    private const val ANDROID_KEYSTORE = "AndroidKeyStore"
    private const val KEY_ALIAS = "eme_supabase_token_key_v1"
    private const val TRANSFORMATION = "AES/GCM/NoPadding"
    private const val IV_LENGTH_BYTES = 12
    private const val TAG_LENGTH_BITS = 128

    private fun getOrCreateKey(): SecretKey? = runCatching {
        val keyStore = KeyStore.getInstance(ANDROID_KEYSTORE).apply { load(null) }
        val existing = keyStore.getKey(KEY_ALIAS, null)
        if (existing is SecretKey) return@runCatching existing

        val generator = KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, ANDROID_KEYSTORE)
        val spec = KeyGenParameterSpec.Builder(
            KEY_ALIAS,
            KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT
        )
            .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
            .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
            .setKeySize(256)
            .build()
        generator.init(spec)
        generator.generateKey()
    }.getOrNull()

    fun encrypt(plainText: String): String? = runCatching {
        val key = getOrCreateKey() ?: return null
        val cipher = Cipher.getInstance(TRANSFORMATION)
        cipher.init(Cipher.ENCRYPT_MODE, key)
        val iv = cipher.iv
        val encrypted = cipher.doFinal(plainText.toByteArray(Charsets.UTF_8))
        val combined = ByteArray(iv.size + encrypted.size)
        System.arraycopy(iv, 0, combined, 0, iv.size)
        System.arraycopy(encrypted, 0, combined, iv.size, encrypted.size)
        Base64.encodeToString(combined, Base64.NO_WRAP)
    }.getOrNull()

    fun decrypt(encoded: String): String? = runCatching {
        val key = getOrCreateKey() ?: return null
        val combined = Base64.decode(encoded, Base64.NO_WRAP)
        if (combined.size <= IV_LENGTH_BYTES) return null
        val iv = combined.copyOfRange(0, IV_LENGTH_BYTES)
        val cipherText = combined.copyOfRange(IV_LENGTH_BYTES, combined.size)
        val cipher = Cipher.getInstance(TRANSFORMATION)
        cipher.init(Cipher.DECRYPT_MODE, key, GCMParameterSpec(TAG_LENGTH_BITS, iv))
        String(cipher.doFinal(cipherText), Charsets.UTF_8)
    }.getOrNull()
}
