package com.example.profile

import android.util.Base64
import com.example.BuildConfig
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import okhttp3.Response
import okhttp3.WebSocket
import okhttp3.WebSocketListener
import org.json.JSONArray
import org.json.JSONObject
import java.net.URLEncoder
import java.security.MessageDigest
import java.security.SecureRandom
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.TimeZone
import java.util.concurrent.TimeUnit

/**
 * Supabase REST, Auth (Google OAuth + PKCE), Storage (avatars), and Realtime client
 * built cleanly on OkHttp without extra SDK dependencies.
 *
 * Configuration: Set SUPABASE_URL and SUPABASE_ANON_KEY in AI Studio Secrets panel or `.env`.
 */
object SupabaseConfig {
    val SUPABASE_URL: String = BuildConfig.SUPABASE_URL.trim().trimEnd('/')
    val SUPABASE_ANON_KEY: String = BuildConfig.SUPABASE_ANON_KEY.trim()
    const val REDIRECT_URI: String = "eme://auth-callback"
    const val AVATARS_BUCKET: String = "avatars"
    const val PROFILES_TABLE: String = "profiles"

    fun isPrivilegedKey(): Boolean {
        return ProfileValidator.isPrivilegedSupabaseKey(SUPABASE_ANON_KEY)
    }

    fun isConfigured(): Boolean {
        return !ProfileValidator.isPlaceholderValue(SUPABASE_URL) &&
            !ProfileValidator.isPlaceholderValue(SUPABASE_ANON_KEY) &&
            !isPrivilegedKey() &&
            ProfileValidator.isValidHttpsUrl(SUPABASE_URL)
    }
}

object PkceHelper {
    private val secureRandom = SecureRandom()

    fun generateVerifier(): String {
        val bytes = ByteArray(32)
        secureRandom.nextBytes(bytes)
        return base64UrlNoPadding(bytes)
    }

    fun generateState(): String {
        val bytes = ByteArray(18)
        secureRandom.nextBytes(bytes)
        return base64UrlNoPadding(bytes)
    }

    fun computeCodeChallengeS256(verifier: String): String {
        val digest = MessageDigest.getInstance("SHA-256")
            .digest(verifier.toByteArray(Charsets.US_ASCII))
        return base64UrlNoPadding(digest)
    }

    private fun base64UrlNoPadding(bytes: ByteArray): String {
        return Base64.encodeToString(bytes, Base64.URL_SAFE or Base64.NO_WRAP or Base64.NO_PADDING)
    }
}

data class PkceAuthRequest(
    val authorizationUrl: String,
    val codeVerifier: String,
    val state: String
)

class SupabaseProfileClient(
    private val supabaseUrl: String = SupabaseConfig.SUPABASE_URL,
    private val anonKey: String = SupabaseConfig.SUPABASE_ANON_KEY
) {
    private val client: OkHttpClient = OkHttpClient.Builder()
        .connectTimeout(15, TimeUnit.SECONDS)
        .readTimeout(25, TimeUnit.SECONDS)
        .writeTimeout(25, TimeUnit.SECONDS)
        .build()

    private val jsonMediaType = "application/json; charset=utf-8".toMediaType()
    private val webpMediaType = "image/webp".toMediaType()

    private var realtimeSocket: WebSocket? = null
    private var heartbeatJob: Job? = null

    fun isConfigured(): Boolean {
        return !ProfileValidator.isPlaceholderValue(supabaseUrl) &&
            !ProfileValidator.isPlaceholderValue(anonKey) &&
            !ProfileValidator.isPrivilegedSupabaseKey(anonKey) &&
            ProfileValidator.isValidHttpsUrl(supabaseUrl)
    }

    fun buildGoogleOAuthRequest(): Result<PkceAuthRequest> = runCatching {
        require(isConfigured()) { "Supabase kalitlari sozlanmagan" }
        val verifier = PkceHelper.generateVerifier()
        val challenge = PkceHelper.computeCodeChallengeS256(verifier)
        val state = PkceHelper.generateState()
        val redirectWithState = "${SupabaseConfig.REDIRECT_URI}?state=${URLEncoder.encode(state, "UTF-8")}"

        val base = "$supabaseUrl/auth/v1/authorize".toHttpUrlOrNull()
            ?: error("Noto'g'ri Supabase manzili")

        val authUrl = base.newBuilder()
            .addQueryParameter("provider", "google")
            .addQueryParameter("redirect_to", redirectWithState)
            .addQueryParameter("code_challenge", challenge)
            .addQueryParameter("code_challenge_method", "S256")
            .build()
            .toString()

        PkceAuthRequest(
            authorizationUrl = authUrl,
            codeVerifier = verifier,
            state = state
        )
    }

    suspend fun exchangePkceCode(code: String, codeVerifier: String): Result<AuthSession> =
        withContext(Dispatchers.IO) {
            runCatching {
                require(isConfigured()) { "Supabase kalitlari sozlanmagan" }
                val payload = JSONObject().apply {
                    put("auth_code", code)
                    put("code_verifier", codeVerifier)
                }.toString()

                val request = Request.Builder()
                    .url("$supabaseUrl/auth/v1/token?grant_type=pkce")
                    .header("apikey", anonKey)
                    .header("Content-Type", "application/json")
                    .post(payload.toRequestBody(jsonMediaType))
                    .build()

                client.newCall(request).execute().use { response ->
                    val body = response.body?.string().orEmpty()
                    if (!response.isSuccessful) {
                        error(parseErrorMessage(body, "Google orqali kirishda xatolik (${response.code})"))
                    }
                    parseSessionJson(body)
                }
            }
        }

    suspend fun refreshSession(refreshToken: String): Result<AuthSession> =
        withContext(Dispatchers.IO) {
            runCatching {
                require(isConfigured()) { "Supabase kalitlari sozlanmagan" }
                val payload = JSONObject().apply {
                    put("refresh_token", refreshToken)
                }.toString()

                val request = Request.Builder()
                    .url("$supabaseUrl/auth/v1/token?grant_type=refresh_token")
                    .header("apikey", anonKey)
                    .header("Content-Type", "application/json")
                    .post(payload.toRequestBody(jsonMediaType))
                    .build()

                client.newCall(request).execute().use { response ->
                    val body = response.body?.string().orEmpty()
                    if (!response.isSuccessful) {
                        error(parseErrorMessage(body, "Sessiyani yangilab bo'lmadi"))
                    }
                    parseSessionJson(body)
                }
            }
        }

    suspend fun signOut(accessToken: String): Result<Unit> = withContext(Dispatchers.IO) {
        runCatching {
            if (!isConfigured()) return@runCatching
            val request = Request.Builder()
                .url("$supabaseUrl/auth/v1/logout")
                .header("apikey", anonKey)
                .header("Authorization", "Bearer $accessToken")
                .post("".toRequestBody(jsonMediaType))
                .build()
            client.newCall(request).execute().use { /* ignore logout body */ }
        }
    }

    suspend fun fetchProfile(userId: String, accessToken: String): Result<UserProfile?> =
        withContext(Dispatchers.IO) {
            runCatching {
                val base = "$supabaseUrl/rest/v1/${SupabaseConfig.PROFILES_TABLE}".toHttpUrlOrNull()
                    ?: error("Noto'g'ri Supabase manzili")

                val url = base.newBuilder()
                    .addQueryParameter("id", "eq.$userId")
                    .addQueryParameter("select", "id,full_name,username,bio,avatar_url,updated_at")
                    .addQueryParameter("limit", "1")
                    .build()

                val request = Request.Builder()
                    .url(url)
                    .header("apikey", anonKey)
                    .header("Authorization", "Bearer $accessToken")
                    .get()
                    .build()

                client.newCall(request).execute().use { response ->
                    val body = response.body?.string().orEmpty()
                    if (!response.isSuccessful) {
                        error(parseErrorMessage(body, "Profilni yuklab bo'lmadi (${response.code})"))
                    }
                    val arr = JSONArray(body)
                    if (arr.length() == 0) null else parseProfileObject(arr.getJSONObject(0))
                }
            }
        }

    suspend fun isUsernameAvailable(
        username: String,
        currentUserId: String,
        accessToken: String
    ): Result<Boolean> = withContext(Dispatchers.IO) {
        runCatching {
            val normalized = ProfileValidator.normalizeUsernameInput(username)
            val base = "$supabaseUrl/rest/v1/${SupabaseConfig.PROFILES_TABLE}".toHttpUrlOrNull()
                ?: error("Noto'g'ri Supabase manzili")

            val url = base.newBuilder()
                .addQueryParameter("username", "eq.$normalized")
                .addQueryParameter("id", "neq.$currentUserId")
                .addQueryParameter("select", "id")
                .addQueryParameter("limit", "1")
                .build()

            val request = Request.Builder()
                .url(url)
                .header("apikey", anonKey)
                .header("Authorization", "Bearer $accessToken")
                .get()
                .build()

            client.newCall(request).execute().use { response ->
                val body = response.body?.string().orEmpty()
                if (!response.isSuccessful) {
                    error(parseErrorMessage(body, "Username tekshirib bo'lmadi"))
                }
                JSONArray(body).length() == 0
            }
        }
    }

    suspend fun upsertProfile(profile: UserProfile, accessToken: String): Result<UserProfile> =
        withContext(Dispatchers.IO) {
            runCatching {
                val isoNow = formatIsoUtc(System.currentTimeMillis())
                val payload = JSONObject().apply {
                    put("id", profile.id)
                    put("full_name", profile.fullName.trim())
                    put("username", ProfileValidator.normalizeUsernameInput(profile.username))
                    put("bio", ProfileValidator.sanitizeBio(profile.bio))
                    put("avatar_url", profile.avatarUrl)
                    put("updated_at", isoNow)
                }.toString()

                val request = Request.Builder()
                    .url("$supabaseUrl/rest/v1/${SupabaseConfig.PROFILES_TABLE}?on_conflict=id")
                    .header("apikey", anonKey)
                    .header("Authorization", "Bearer $accessToken")
                    .header("Content-Type", "application/json")
                    .header("Prefer", "resolution=merge-duplicates,return=representation")
                    .post(payload.toRequestBody(jsonMediaType))
                    .build()

                client.newCall(request).execute().use { response ->
                    val body = response.body?.string().orEmpty()
                    if (!response.isSuccessful) {
                        val raw = parseErrorMessage(body, "Profilni saqlab bo'lmadi (${response.code})")
                        val friendly = when {
                            response.code == 409 || raw.contains("duplicate", ignoreCase = true) ->
                                "Bu username allaqachon band qilingan"
                            response.code == 401 ->
                                "Sessiya muddati tugagan. Qayta kiring"
                            response.code == 403 || raw.contains("row-level security", ignoreCase = true) ->
                                "Ruxsat yo'q (profiles jadvali RLS siyosatini tekshiring)"
                            response.code == 404 || raw.contains("PGRST205", ignoreCase = true) ||
                                raw.contains("does not exist", ignoreCase = true) ->
                                "Supabase'da 'profiles' jadvali topilmadi"
                            else -> raw
                        }
                        error(friendly)
                    }
                    val arr = JSONArray(body)
                    if (arr.length() > 0) {
                        parseProfileObject(arr.getJSONObject(0)).copy(email = profile.email)
                    } else {
                        profile.copy(updatedAt = System.currentTimeMillis())
                    }
                }
            }
        }

    suspend fun uploadAvatar(
        userId: String,
        imageBytes: ByteArray,
        accessToken: String,
        mimeType: String = "image/webp",
        extension: String = "webp"
    ): Result<String> = withContext(Dispatchers.IO) {
        runCatching {
            require(imageBytes.isNotEmpty() && imageBytes.size <= ProfileValidator.MAX_AVATAR_BYTES) {
                "Rasm hajmi noto'g'ri"
            }
            val safeUserId = userId.replace(Regex("[^a-zA-Z0-9_-]"), "")
            require(safeUserId.isNotBlank()) { "Foydalanuvchi ID noto'g'ri" }

            val safeExt = if (extension == "jpg") "jpg" else "webp"
            val resolvedMediaType = if (mimeType == "image/jpeg") {
                "image/jpeg".toMediaType()
            } else {
                webpMediaType
            }
            val objectPath = "$safeUserId/avatar.$safeExt"
            val uploadUrl = "$supabaseUrl/storage/v1/object/${SupabaseConfig.AVATARS_BUCKET}/$objectPath"

            val request = Request.Builder()
                .url(uploadUrl)
                .header("apikey", anonKey)
                .header("Authorization", "Bearer $accessToken")
                .header("x-upsert", "true")
                .header("cache-control", "3600")
                .post(imageBytes.toRequestBody(resolvedMediaType))
                .build()

            client.newCall(request).execute().use { response ->
                val body = response.body?.string().orEmpty()
                if (!response.isSuccessful) {
                    val raw = parseErrorMessage(body, "Rasmni yuklab bo'lmadi (${response.code})")
                    val friendly = when {
                        raw.contains("Bucket not found", ignoreCase = true) ->
                            "Supabase Storage'da 'avatars' bucketi topilmadi"
                        response.code == 401 ->
                            "Sessiya muddati tugagan. Qayta kiring"
                        response.code == 403 || raw.contains("row-level security", ignoreCase = true) ->
                            "Rasm yuklashga ruxsat yo'q (Storage RLS siyosatini tekshiring)"
                        else -> raw
                    }
                    error(friendly)
                }
            }

            val publicUrl = "$supabaseUrl/storage/v1/object/public/${SupabaseConfig.AVATARS_BUCKET}/$objectPath"
            ProfileValidator.appendCacheBuster(publicUrl, System.currentTimeMillis())
        }
    }

    /**
     * Subscribes to Supabase Realtime postgres_changes (UPDATE) on public.profiles
     * filtered to the current user's id so changes appear live in the preview card.
     */
    fun subscribeProfileRealtime(
        scope: CoroutineScope,
        userId: String,
        accessToken: String,
        onProfileUpdated: (UserProfile) -> Unit,
        onConnectionChanged: (Boolean) -> Unit
    ) {
        disconnectRealtime()
        if (!isConfigured() || userId.isBlank() || accessToken.isBlank()) {
            onConnectionChanged(false)
            return
        }

        val parsed = supabaseUrl.toHttpUrlOrNull() ?: run {
            onConnectionChanged(false)
            return
        }

        val wsUrl = "wss://${parsed.host}${if (parsed.port != 443) ":${parsed.port}" else ""}" +
            "/realtime/v1/websocket?apikey=${URLEncoder.encode(anonKey, "UTF-8")}&vsn=1.0.0"

        val topic = "realtime:public:${SupabaseConfig.PROFILES_TABLE}:$userId"
        val request = Request.Builder().url(wsUrl).build()

        realtimeSocket = client.newWebSocket(request, object : WebSocketListener() {
            override fun onOpen(webSocket: WebSocket, response: Response) {
                val joinPayload = JSONObject().apply {
                    put("topic", topic)
                    put("event", "phx_join")
                    put("ref", "1")
                    put(
                        "payload",
                        JSONObject().apply {
                            put("access_token", accessToken)
                            put(
                                "config",
                                JSONObject().apply {
                                    put("broadcast", JSONObject().apply { put("self", false) })
                                    put("presence", JSONObject().apply { put("key", "") })
                                    put(
                                        "postgres_changes",
                                        JSONArray().put(
                                            JSONObject().apply {
                                                put("event", "*")
                                                put("schema", "public")
                                                put("table", SupabaseConfig.PROFILES_TABLE)
                                                put("filter", "id=eq.$userId")
                                            }
                                        )
                                    )
                                }
                            )
                        }
                    )
                }.toString()
                webSocket.send(joinPayload)

                heartbeatJob?.cancel()
                heartbeatJob = scope.launch(Dispatchers.IO) {
                    var ref = 2
                    while (isActive) {
                        delay(25_000L)
                        val hb = JSONObject().apply {
                            put("topic", "phoenix")
                            put("event", "heartbeat")
                            put("payload", JSONObject())
                            put("ref", (ref++).toString())
                        }.toString()
                        webSocket.send(hb)
                    }
                }
            }

            override fun onMessage(webSocket: WebSocket, text: String) {
                runCatching {
                    val msg = JSONObject(text)
                    val event = msg.optString("event")
                    if (event == "phx_reply" && msg.optString("ref") == "1") {
                        val status = msg.optJSONObject("payload")?.optString("status")
                        onConnectionChanged(status == "ok")
                    } else if (event == "postgres_changes") {
                        val payload = msg.optJSONObject("payload") ?: return
                        val data = payload.optJSONObject("data") ?: return
                        val changeType = data.optString("type").uppercase(Locale.US)
                        if (changeType == "DELETE") return
                        val record = data.optJSONObject("record") ?: return
                        val updated = parseProfileObject(record)
                        if (updated.id == userId) {
                            onProfileUpdated(updated)
                        }
                    }
                }
            }

            override fun onFailure(webSocket: WebSocket, t: Throwable, response: Response?) {
                heartbeatJob?.cancel()
                onConnectionChanged(false)
            }

            override fun onClosed(webSocket: WebSocket, code: Int, reason: String) {
                heartbeatJob?.cancel()
                onConnectionChanged(false)
            }
        })
    }

    fun disconnectRealtime() {
        heartbeatJob?.cancel()
        heartbeatJob = null
        realtimeSocket?.close(1000, "closed")
        realtimeSocket = null
    }

    private fun parseSessionJson(body: String): AuthSession {
        val json = JSONObject(body)
        val accessToken = json.optString("access_token")
        val refreshToken = json.optString("refresh_token")
        val expiresInSec = json.optLong("expires_in", 3600L)
        val userObj = json.optJSONObject("user")
        val userId = userObj?.optString("id").orEmpty()
        val email = userObj?.optString("email").orEmpty()
        require(accessToken.isNotBlank() && userId.isNotBlank()) {
            "Sessiya ma'lumotlari to'liq emas"
        }
        return AuthSession(
            accessToken = accessToken,
            refreshToken = refreshToken,
            userId = userId,
            email = email,
            expiresAtMillis = System.currentTimeMillis() + expiresInSec * 1000L
        )
    }

    private fun parseProfileObject(obj: JSONObject): UserProfile {
        val rawAvatar = obj.optString("avatar_url").takeIf { it != "null" }.orEmpty()
        val safeAvatar = if (ProfileValidator.isValidHttpsUrl(rawAvatar)) rawAvatar else ""
        return UserProfile(
            id = obj.optString("id"),
            fullName = obj.optString("full_name").takeIf { it != "null" }.orEmpty(),
            username = obj.optString("username").takeIf { it != "null" }.orEmpty(),
            bio = obj.optString("bio").takeIf { it != "null" }.orEmpty(),
            avatarUrl = safeAvatar,
            updatedAt = parseIsoUtc(obj.optString("updated_at"))
        )
    }

    private fun parseErrorMessage(body: String, fallback: String): String {
        return runCatching {
            val json = JSONObject(body)
            json.optString("error_description")
                .ifBlank { json.optString("message") }
                .ifBlank { json.optString("msg") }
                .ifBlank { fallback }
        }.getOrDefault(fallback)
    }

    private fun formatIsoUtc(millis: Long): String {
        val sdf = SimpleDateFormat("yyyy-MM-dd'T'HH:mm:ss.SSS'Z'", Locale.US)
        sdf.timeZone = TimeZone.getTimeZone("UTC")
        return sdf.format(Date(millis))
    }

    private fun parseIsoUtc(raw: String): Long {
        if (raw.isBlank() || raw == "null") return System.currentTimeMillis()
        val candidates = listOf(
            "yyyy-MM-dd'T'HH:mm:ss.SSSXXX",
            "yyyy-MM-dd'T'HH:mm:ssXXX",
            "yyyy-MM-dd'T'HH:mm:ss.SSS'Z'",
            "yyyy-MM-dd'T'HH:mm:ss'Z'"
        )
        for (pattern in candidates) {
            runCatching {
                val sdf = SimpleDateFormat(pattern, Locale.US)
                sdf.timeZone = TimeZone.getTimeZone("UTC")
                return sdf.parse(raw)?.time ?: System.currentTimeMillis()
            }
        }
        return System.currentTimeMillis()
    }
}
