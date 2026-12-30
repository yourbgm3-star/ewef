package com.example.chat

import com.example.profile.ProfileValidator
import com.example.profile.SupabaseConfig
import com.example.profile.UserProfile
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
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.TimeZone
import java.util.concurrent.TimeUnit

/**
 * Supabase REST & Realtime client for e.me 1-on-1 Direct Chat and Public/Private Groups.
 * Queries the exact schema: profiles, conversations, conversation_members, messages.
 */
class SupabaseChatClient(
    private val supabaseUrl: String = SupabaseConfig.SUPABASE_URL,
    private val anonKey: String = SupabaseConfig.SUPABASE_ANON_KEY
) {
    private val client = OkHttpClient.Builder()
        .connectTimeout(15, TimeUnit.SECONDS)
        .readTimeout(25, TimeUnit.SECONDS)
        .writeTimeout(25, TimeUnit.SECONDS)
        .build()

    private val jsonMediaType = "application/json; charset=utf-8".toMediaType()
    private var realtimeSocket: WebSocket? = null
    private var heartbeatJob: Job? = null

    fun isConfigured(): Boolean = SupabaseConfig.isConfigured()

    suspend fun searchUsersAndPublicGroups(
        query: String,
        currentUserId: String,
        accessToken: String
    ): Result<ChatSearchResults> = withContext(Dispatchers.IO) {
        runCatching {
            val clean = query.removePrefix("@").trim().lowercase()
            if (clean.isEmpty()) return@runCatching ChatSearchResults()

            val usersBase = "$supabaseUrl/rest/v1/profiles".toHttpUrlOrNull()
                ?: error("Noto'g'ri URL")
            val usersUrl = usersBase.newBuilder()
                .addQueryParameter("or", "(username.ilike.*$clean*,full_name.ilike.*$clean*)")
                .addQueryParameter("id", "neq.$currentUserId")
                .addQueryParameter("select", "id,full_name,username,bio,avatar_url,updated_at")
                .addQueryParameter("limit", "15")
                .build()

            val users = getArray(usersUrl.toString(), accessToken).map { parseProfile(it) }

            val groupsBase = "$supabaseUrl/rest/v1/conversations".toHttpUrlOrNull()
                ?: error("Noto'g'ri URL")
            val groupsUrl = groupsBase.newBuilder()
                .addQueryParameter("type", "eq.public_group")
                .addQueryParameter("or", "(username.ilike.*$clean*,title.ilike.*$clean*)")
                .addQueryParameter(
                    "select",
                    "id,type,title,description,username,avatar_url,owner_id,invite_code,created_at,updated_at"
                )
                .addQueryParameter("limit", "15")
                .build()

            val groups = getArray(groupsUrl.toString(), accessToken).map { obj ->
                parseConversation(obj, currentUserId = currentUserId, isJoined = false)
            }

            ChatSearchResults(users = users, publicGroups = groups)
        }
    }

    suspend fun fetchMyConversations(
        currentUserId: String,
        accessToken: String
    ): Result<List<ChatConversation>> = withContext(Dispatchers.IO) {
        runCatching {
            // 1. Direct conversations where user is user1_id or user2_id
            val directBase = "$supabaseUrl/rest/v1/conversations".toHttpUrlOrNull()
                ?: error("Noto'g'ri URL")
            val directUrl = directBase.newBuilder()
                .addQueryParameter("type", "eq.direct")
                .addQueryParameter("or", "(user1_id.eq.$currentUserId,user2_id.eq.$currentUserId)")
                .addQueryParameter(
                    "select",
                    "id,user1_id,user2_id,type,title,description,username,avatar_url,owner_id,invite_code,created_at,updated_at"
                )
                .addQueryParameter("order", "updated_at.desc")
                .build()
            val directs = getArray(directUrl.toString(), accessToken).map { obj ->
                parseConversation(obj, currentUserId = currentUserId, isJoined = true)
            }

            // 2. Group memberships
            val memberBase = "$supabaseUrl/rest/v1/conversation_members".toHttpUrlOrNull()
                ?: error("Noto'g'ri URL")
            val memberUrl = memberBase.newBuilder()
                .addQueryParameter("user_id", "eq.$currentUserId")
                .addQueryParameter("select", "conversation_id,role")
                .build()
            val memberArr = getArray(memberUrl.toString(), accessToken)
            val roleMap = mutableMapOf<String, MemberRole>()
            for (obj in memberArr) {
                roleMap[obj.optString("conversation_id")] = MemberRole.fromRaw(obj.optString("role"))
            }

            val groupList = if (roleMap.isNotEmpty()) {
                val idsCsv = roleMap.keys.joinToString(",")
                val grpBase = "$supabaseUrl/rest/v1/conversations".toHttpUrlOrNull()
                    ?: error("Noto'g'ri URL")
                val grpUrl = grpBase.newBuilder()
                    .addQueryParameter("id", "in.($idsCsv)")
                    .addQueryParameter(
                        "select",
                        "id,type,title,description,username,avatar_url,owner_id,invite_code,created_at,updated_at"
                    )
                    .addQueryParameter("order", "updated_at.desc")
                    .build()
                getArray(grpUrl.toString(), accessToken).map { obj ->
                    val cid = obj.optString("id")
                    parseConversation(
                        obj = obj,
                        currentUserId = currentUserId,
                        isJoined = true,
                        myRole = roleMap[cid] ?: MemberRole.MEMBER
                    )
                }
            } else {
                emptyList()
            }

            // Hydrate direct peer names/avatars
            val peerIds = directs.mapNotNull { it.peerUserId.takeIf(String::isNotBlank) }.distinct()
            val peerProfiles = if (peerIds.isNotEmpty()) {
                fetchProfilesByIds(peerIds, accessToken).associateBy { it.id }
            } else {
                emptyMap()
            }

            val hydratedDirects = directs.map { conv ->
                val peer = peerProfiles[conv.peerUserId]
                if (peer != null) {
                    conv.copy(
                        title = peer.fullName.ifBlank { "@${peer.username}" },
                        username = peer.username,
                        avatarUrl = peer.avatarUrl,
                        peerProfile = peer
                    )
                } else {
                    conv
                }
            }

            (hydratedDirects + groupList).sortedByDescending { it.updatedAtMillis }
        }
    }

    suspend fun getOrCreateDirectConversation(
        currentUserId: String,
        peer: UserProfile,
        accessToken: String
    ): Result<ChatConversation> = withContext(Dispatchers.IO) {
        runCatching {
            val (u1, u2) = if (currentUserId < peer.id) currentUserId to peer.id else peer.id to currentUserId
            val base = "$supabaseUrl/rest/v1/conversations".toHttpUrlOrNull()
                ?: error("Noto'g'ri URL")
            val findUrl = base.newBuilder()
                .addQueryParameter("type", "eq.direct")
                .addQueryParameter("user1_id", "eq.$u1")
                .addQueryParameter("user2_id", "eq.$u2")
                .addQueryParameter("select", "id,user1_id,user2_id,type,title,description,username,avatar_url,owner_id,invite_code,created_at,updated_at")
                .addQueryParameter("limit", "1")
                .build()

            val existing = getArray(findUrl.toString(), accessToken).firstOrNull()
            val convObj = existing ?: run {
                val payload = JSONObject().apply {
                    put("type", ConversationType.DIRECT.raw)
                    put("user1_id", u1)
                    put("user2_id", u2)
                    put("title", peer.fullName)
                    put("updated_at", formatIsoUtc(System.currentTimeMillis()))
                }
                postJson("$supabaseUrl/rest/v1/conversations", payload, accessToken).getJSONObject(0)
            }
            parseConversation(convObj, currentUserId, isJoined = true).copy(
                title = peer.fullName.ifBlank { "@${peer.username}" },
                username = peer.username,
                avatarUrl = peer.avatarUrl,
                peerProfile = peer
            )
        }
    }

    suspend fun createGroup(
        currentUserId: String,
        title: String,
        description: String,
        isPublic: Boolean,
        username: String,
        accessToken: String
    ): Result<ChatConversation> = withContext(Dispatchers.IO) {
        runCatching {
            val type = if (isPublic) ConversationType.PUBLIC_GROUP else ConversationType.PRIVATE_GROUP
            val inviteCode = if (isPublic) "" else ChatRules.generateInviteCode()
            val payload = JSONObject().apply {
                put("type", type.raw)
                put("title", title.trim())
                put("description", description.trim())
                if (isPublic) put("username", ProfileValidator.normalizeUsernameInput(username))
                put("owner_id", currentUserId)
                if (!isPublic) put("invite_code", inviteCode)
                put("updated_at", formatIsoUtc(System.currentTimeMillis()))
            }

            val created = postJson("$supabaseUrl/rest/v1/conversations", payload, accessToken)
                .getJSONObject(0)
            val convId = created.optString("id")

            val memberPayload = JSONObject().apply {
                put("conversation_id", convId)
                put("user_id", currentUserId)
                put("role", MemberRole.OWNER.raw)
            }
            postJson("$supabaseUrl/rest/v1/conversation_members", memberPayload, accessToken)

            parseConversation(created, currentUserId, isJoined = true, myRole = MemberRole.OWNER)
        }
    }

    suspend fun joinGroup(conversationId: String, userId: String, accessToken: String): Result<Unit> =
        withContext(Dispatchers.IO) {
            runCatching {
                val payload = JSONObject().apply {
                    put("conversation_id", conversationId)
                    put("user_id", userId)
                    put("role", MemberRole.MEMBER.raw)
                }
                postJson("$supabaseUrl/rest/v1/conversation_members", payload, accessToken)
                Unit
            }
        }

    suspend fun addMemberByUsername(
        conversationId: String,
        username: String,
        accessToken: String
    ): Result<ChatMember> = withContext(Dispatchers.IO) {
        runCatching {
            val clean = ProfileValidator.normalizeUsernameInput(username)
            val base = "$supabaseUrl/rest/v1/profiles".toHttpUrlOrNull() ?: error("Noto'g'ri URL")
            val url = base.newBuilder()
                .addQueryParameter("username", "eq.$clean")
                .addQueryParameter("select", "id,full_name,username,bio,avatar_url,updated_at")
                .addQueryParameter("limit", "1")
                .build()
            val profileObj = getArray(url.toString(), accessToken).firstOrNull()
                ?: error("Foydalanuvchi topilmadi")
            val profile = parseProfile(profileObj)

            val payload = JSONObject().apply {
                put("conversation_id", conversationId)
                put("user_id", profile.id)
                put("role", MemberRole.MEMBER.raw)
            }
            val inserted = postJson("$supabaseUrl/rest/v1/conversation_members", payload, accessToken)
                .getJSONObject(0)
            ChatMember(
                id = inserted.optString("id"),
                conversationId = conversationId,
                userId = profile.id,
                role = MemberRole.MEMBER,
                profile = profile,
                joinedAtMillis = System.currentTimeMillis()
            )
        }
    }

    suspend fun fetchMembers(conversationId: String, accessToken: String): Result<List<ChatMember>> =
        withContext(Dispatchers.IO) {
            runCatching {
                val base = "$supabaseUrl/rest/v1/conversation_members".toHttpUrlOrNull()
                    ?: error("Noto'g'ri URL")
                val url = base.newBuilder()
                    .addQueryParameter("conversation_id", "eq.$conversationId")
                    .addQueryParameter("select", "id,conversation_id,user_id,role,joined_at")
                    .build()
                val arr = getArray(url.toString(), accessToken)
                val userIds = arr.map { it.optString("user_id") }.distinct()
                val profiles = if (userIds.isNotEmpty()) {
                    fetchProfilesByIds(userIds, accessToken).associateBy { it.id }
                } else {
                    emptyMap()
                }
                arr.map { obj ->
                    val uid = obj.optString("user_id")
                    ChatMember(
                        id = obj.optString("id"),
                        conversationId = obj.optString("conversation_id"),
                        userId = uid,
                        role = MemberRole.fromRaw(obj.optString("role")),
                        profile = profiles[uid] ?: UserProfile(id = uid, fullName = "Foydalanuvchi"),
                        joinedAtMillis = parseIsoUtc(obj.optString("joined_at"))
                    )
                }.sortedBy {
                    when (it.role) {
                        MemberRole.OWNER -> 0
                        MemberRole.ADMIN -> 1
                        MemberRole.MEMBER -> 2
                    }
                }
            }
        }

    suspend fun updateMemberRole(memberId: String, newRole: MemberRole, accessToken: String): Result<Unit> =
        withContext(Dispatchers.IO) {
            runCatching {
                val payload = JSONObject().apply { put("role", newRole.raw) }
                patchJson(
                    "$supabaseUrl/rest/v1/conversation_members?id=eq.${enc(memberId)}",
                    payload,
                    accessToken
                )
            }
        }

    suspend fun removeMember(conversationId: String, userId: String, accessToken: String): Result<Unit> =
        withContext(Dispatchers.IO) {
            runCatching {
                deleteRequest(
                    "$supabaseUrl/rest/v1/conversation_members?conversation_id=eq.${enc(conversationId)}&user_id=eq.${enc(userId)}",
                    accessToken
                )
            }
        }

    suspend fun updateGroupInfo(
        conversationId: String,
        title: String,
        description: String,
        accessToken: String
    ): Result<Unit> = withContext(Dispatchers.IO) {
        runCatching {
            val payload = JSONObject().apply {
                put("title", title.trim())
                put("description", description.trim())
                put("updated_at", formatIsoUtc(System.currentTimeMillis()))
            }
            patchJson("$supabaseUrl/rest/v1/conversations?id=eq.${enc(conversationId)}", payload, accessToken)
        }
    }

    suspend fun deleteGroup(conversationId: String, accessToken: String): Result<Unit> =
        withContext(Dispatchers.IO) {
            runCatching {
                deleteRequest("$supabaseUrl/rest/v1/conversations?id=eq.${enc(conversationId)}", accessToken)
            }
        }

    suspend fun fetchMessages(conversationId: String, accessToken: String): Result<List<ChatMessage>> =
        withContext(Dispatchers.IO) {
            runCatching {
                val base = "$supabaseUrl/rest/v1/messages".toHttpUrlOrNull() ?: error("Noto'g'ri URL")
                val url = base.newBuilder()
                    .addQueryParameter("conversation_id", "eq.$conversationId")
                    .addQueryParameter("select", "id,conversation_id,sender_id,content,message_type,metadata,is_read,created_at")
                    .addQueryParameter("order", "created_at.asc")
                    .addQueryParameter("limit", "150")
                    .build()
                val arr = getArray(url.toString(), accessToken)
                arr.map { parseMessage(it) }
            }
        }

    suspend fun fetchRecentMessagesForConversations(
        conversationIds: List<String>,
        accessToken: String,
        limit: Int = 200
    ): Result<List<ChatMessage>> = withContext(Dispatchers.IO) {
        runCatching {
            val cleanIds = conversationIds.filter { it.isNotBlank() }.distinct()
            if (cleanIds.isEmpty()) return@runCatching emptyList()
            val base = "$supabaseUrl/rest/v1/messages".toHttpUrlOrNull() ?: error("Noto'g'ri URL")
            val url = base.newBuilder()
                .addQueryParameter("conversation_id", "in.(${cleanIds.joinToString(",")})")
                .addQueryParameter("select", "id,conversation_id,sender_id,content,message_type,metadata,is_read,created_at")
                .addQueryParameter("order", "created_at.desc")
                .addQueryParameter("limit", limit.toString())
                .build()
            getArray(url.toString(), accessToken).map { parseMessage(it) }
        }
    }

    suspend fun markConversationMessagesRead(
        conversationId: String,
        currentUserId: String,
        accessToken: String
    ): Result<Unit> = withContext(Dispatchers.IO) {
        runCatching {
            val payload = JSONObject().apply { put("is_read", true) }
            val url = "$supabaseUrl/rest/v1/messages?conversation_id=eq.${enc(conversationId)}&sender_id=neq.${enc(currentUserId)}&is_read=eq.false"
            patchJson(url, payload, accessToken)
        }
    }

    suspend fun sendMessage(
        conversationId: String,
        senderId: String,
        content: String,
        type: ChatMessageType,
        metadata: Map<String, String>,
        accessToken: String
    ): Result<ChatMessage> = withContext(Dispatchers.IO) {
        runCatching {
            val metaObj = JSONObject()
            metadata.forEach { (k, v) -> metaObj.put(k, v) }
            val payload = JSONObject().apply {
                put("conversation_id", conversationId)
                put("sender_id", senderId)
                put("content", content.trim())
                put("message_type", type.raw)
                put("metadata", metaObj)
                put("is_read", false)
            }
            val inserted = postJson("$supabaseUrl/rest/v1/messages", payload, accessToken)
                .getJSONObject(0)
            parseMessage(inserted)
        }
    }

    fun subscribeMessagesRealtime(
        scope: CoroutineScope,
        conversationId: String,
        accessToken: String,
        onNewMessage: (ChatMessage) -> Unit,
        onConnectionChanged: (Boolean) -> Unit
    ) {
        disconnectRealtime()
        if (!isConfigured() || conversationId.isBlank() || accessToken.isBlank()) {
            onConnectionChanged(false)
            return
        }
        val parsed = supabaseUrl.toHttpUrlOrNull() ?: run {
            onConnectionChanged(false)
            return
        }
        val wsUrl = "wss://${parsed.host}${if (parsed.port != 443) ":${parsed.port}" else ""}" +
            "/realtime/v1/websocket?apikey=${enc(anonKey)}&vsn=1.0.0"
        val topic = "realtime:public:messages:$conversationId"

        realtimeSocket = client.newWebSocket(
            Request.Builder().url(wsUrl).build(),
            object : WebSocketListener() {
                override fun onOpen(webSocket: WebSocket, response: Response) {
                    val join = JSONObject().apply {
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
                                        put(
                                            "postgres_changes",
                                            JSONArray().put(
                                                JSONObject().apply {
                                                    put("event", "INSERT")
                                                    put("schema", "public")
                                                    put("table", "messages")
                                                    put("filter", "conversation_id=eq.$conversationId")
                                                }
                                            )
                                        )
                                    }
                                )
                            }
                        )
                    }.toString()
                    webSocket.send(join)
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
                        when (msg.optString("event")) {
                            "phx_reply" -> if (msg.optString("ref") == "1") {
                                onConnectionChanged(msg.optJSONObject("payload")?.optString("status") == "ok")
                            }
                            "postgres_changes" -> {
                                val record = msg.optJSONObject("payload")
                                    ?.optJSONObject("data")
                                    ?.optJSONObject("record") ?: return
                                onNewMessage(parseMessage(record))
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
            }
        )
    }

    fun disconnectRealtime() {
        heartbeatJob?.cancel()
        heartbeatJob = null
        realtimeSocket?.close(1000, "closed")
        realtimeSocket = null
    }

    private fun fetchProfilesByIds(ids: List<String>, accessToken: String): List<UserProfile> {
        val base = "$supabaseUrl/rest/v1/profiles".toHttpUrlOrNull() ?: return emptyList()
        val url = base.newBuilder()
            .addQueryParameter("id", "in.(${ids.joinToString(",")})")
            .addQueryParameter("select", "id,full_name,username,bio,avatar_url,updated_at")
            .build()
        return getArray(url.toString(), accessToken).map { parseProfile(it) }
    }

    private fun getArray(url: String, accessToken: String): List<JSONObject> {
        val req = Request.Builder()
            .url(url)
            .header("apikey", anonKey)
            .header("Authorization", "Bearer $accessToken")
            .get()
            .build()
        return client.newCall(req).execute().use { resp ->
            val body = resp.body?.string().orEmpty()
            if (!resp.isSuccessful) error(friendlyError(resp.code, body))
            val arr = JSONArray(body)
            List(arr.length()) { arr.getJSONObject(it) }
        }
    }

    private fun postJson(url: String, payload: JSONObject, accessToken: String): JSONArray {
        val req = Request.Builder()
            .url(url)
            .header("apikey", anonKey)
            .header("Authorization", "Bearer $accessToken")
            .header("Content-Type", "application/json")
            .header("Prefer", "return=representation")
            .post(payload.toString().toRequestBody(jsonMediaType))
            .build()
        return client.newCall(req).execute().use { resp ->
            val body = resp.body?.string().orEmpty()
            if (!resp.isSuccessful) error(friendlyError(resp.code, body))
            if (body.isBlank()) JSONArray() else JSONArray(body)
        }
    }

    private fun patchJson(url: String, payload: JSONObject, accessToken: String) {
        val req = Request.Builder()
            .url(url)
            .header("apikey", anonKey)
            .header("Authorization", "Bearer $accessToken")
            .header("Content-Type", "application/json")
            .patch(payload.toString().toRequestBody(jsonMediaType))
            .build()
        client.newCall(req).execute().use { resp ->
            val body = resp.body?.string().orEmpty()
            if (!resp.isSuccessful) error(friendlyError(resp.code, body))
        }
    }

    private fun deleteRequest(url: String, accessToken: String) {
        val req = Request.Builder()
            .url(url)
            .header("apikey", anonKey)
            .header("Authorization", "Bearer $accessToken")
            .delete()
            .build()
        client.newCall(req).execute().use { resp ->
            val body = resp.body?.string().orEmpty()
            if (!resp.isSuccessful) error(friendlyError(resp.code, body))
        }
    }

    private fun friendlyError(code: Int, body: String): String {
        val raw = runCatching {
            val j = JSONObject(body)
            j.optString("message").ifBlank { j.optString("error_description") }.ifBlank { body }
        }.getOrDefault(body)
        return when {
            raw.contains("PGRST205", true) || raw.contains("42703", true) ||
                raw.contains("does not exist", true) ->
                "Supabase chat jadvallari yangilanmagan (SQL migratsiya kerak)"
            code == 401 -> "Sessiya tugagan"
            code == 403 || raw.contains("row-level security", true) -> "Ruxsat yo'q"
            code == 409 || raw.contains("duplicate", true) -> "Bu nom band"
            else -> raw.take(120).ifBlank { "Xatolik ($code)" }
        }
    }

    private fun parseProfile(obj: JSONObject): UserProfile {
        val rawAvatar = obj.optString("avatar_url").takeIf { it != "null" }.orEmpty()
        return UserProfile(
            id = obj.optString("id"),
            fullName = obj.optString("full_name").takeIf { it != "null" }.orEmpty(),
            username = obj.optString("username").takeIf { it != "null" }.orEmpty(),
            bio = obj.optString("bio").takeIf { it != "null" }.orEmpty(),
            avatarUrl = if (ProfileValidator.isValidHttpsUrl(rawAvatar)) rawAvatar else "",
            updatedAt = parseIsoUtc(obj.optString("updated_at"))
        )
    }

    private fun parseConversation(
        obj: JSONObject,
        currentUserId: String,
        isJoined: Boolean,
        myRole: MemberRole = MemberRole.MEMBER
    ): ChatConversation {
        val type = ConversationType.fromRaw(obj.optString("type"))
        val u1 = obj.optString("user1_id").takeIf { it != "null" }.orEmpty()
        val u2 = obj.optString("user2_id").takeIf { it != "null" }.orEmpty()
        val peerId = if (type == ConversationType.DIRECT) {
            if (u1 == currentUserId) u2 else u1
        } else {
            ""
        }
        val rawAvatar = obj.optString("avatar_url").takeIf { it != "null" }.orEmpty()
        return ChatConversation(
            id = obj.optString("id"),
            type = type,
            title = obj.optString("title").takeIf { it != "null" }.orEmpty().ifBlank { "Suhbat" },
            description = obj.optString("description").takeIf { it != "null" }.orEmpty(),
            username = obj.optString("username").takeIf { it != "null" }.orEmpty(),
            avatarUrl = if (ProfileValidator.isValidHttpsUrl(rawAvatar)) rawAvatar else "",
            ownerId = obj.optString("owner_id").takeIf { it != "null" }.orEmpty(),
            inviteCode = obj.optString("invite_code").takeIf { it != "null" }.orEmpty(),
            peerUserId = peerId,
            isJoined = isJoined,
            myRole = myRole,
            updatedAtMillis = parseIsoUtc(obj.optString("updated_at"))
        )
    }

    private fun parseMessage(obj: JSONObject): ChatMessage {
        val metaObj = obj.optJSONObject("metadata")
        val meta = mutableMapOf<String, String>()
        if (metaObj != null) {
            val keys = metaObj.keys()
            while (keys.hasNext()) {
                val k = keys.next()
                meta[k] = metaObj.optString(k)
            }
        }
        return ChatMessage(
            id = obj.optString("id"),
            conversationId = obj.optString("conversation_id"),
            senderId = obj.optString("sender_id"),
            content = obj.optString("content"),
            type = ChatMessageType.fromRaw(obj.optString("message_type")),
            metadata = meta,
            isRead = obj.optBoolean("is_read", false),
            createdAtMillis = parseIsoUtc(obj.optString("created_at"))
        )
    }

    private fun enc(value: String): String = URLEncoder.encode(value, "UTF-8")

    private fun formatIsoUtc(millis: Long): String {
        val sdf = SimpleDateFormat("yyyy-MM-dd'T'HH:mm:ss.SSS'Z'", Locale.US)
        sdf.timeZone = TimeZone.getTimeZone("UTC")
        return sdf.format(Date(millis))
    }

    private fun parseIsoUtc(raw: String): Long {
        if (raw.isBlank() || raw == "null") return System.currentTimeMillis()
        for (pattern in listOf(
            "yyyy-MM-dd'T'HH:mm:ss.SSSXXX",
            "yyyy-MM-dd'T'HH:mm:ssXXX",
            "yyyy-MM-dd'T'HH:mm:ss.SSS'Z'",
            "yyyy-MM-dd'T'HH:mm:ss'Z'"
        )) {
            runCatching {
                val sdf = SimpleDateFormat(pattern, Locale.US)
                sdf.timeZone = TimeZone.getTimeZone("UTC")
                return sdf.parse(raw)?.time ?: System.currentTimeMillis()
            }
        }
        return System.currentTimeMillis()
    }
}
