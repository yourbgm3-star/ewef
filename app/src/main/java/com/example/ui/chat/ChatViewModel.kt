package com.example.ui.chat

import android.app.Application
import android.net.Uri
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.EmeApplication
import com.example.chat.ChatConversation
import com.example.chat.ChatForegroundTracker
import com.example.chat.ChatMember
import com.example.chat.ChatMessage
import com.example.chat.ChatMessageNotificationHelper
import com.example.chat.ChatMessageType
import com.example.chat.ChatNotifSnapshot
import com.example.chat.ChatNotificationStore
import com.example.chat.ChatRules
import com.example.chat.ChatSearchResults
import com.example.chat.ChatSyncScheduler
import com.example.chat.ChatUiState
import com.example.chat.ConversationType
import com.example.chat.MemberRole
import com.example.chat.SupabaseChatClient
import com.example.data.LectureEntity
import com.example.data.LibraryCategoryEntity
import com.example.data.ReminderEntity
import com.example.data.ReminderPriority
import com.example.data.ReminderType
import com.example.data.RepeatMode
import com.example.profile.AuthSession
import com.example.profile.AvatarImageProcessor
import com.example.profile.ProfileValidator
import com.example.profile.UserProfile
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.util.UUID

class ChatViewModel(application: Application) : AndroidViewModel(application) {

    private val app = application as EmeApplication
    private val reminderRepo = app.reminderRepository
    private val libraryDao = app.database.libraryDao()
    private val lectureDao = app.database.lectureDao()
    private val client = SupabaseChatClient()
    private val notifStore = ChatNotificationStore(app)

    private val _uiState = MutableStateFlow(ChatUiState())
    val uiState: StateFlow<ChatUiState> = _uiState.asStateFlow()

    private var currentSession: AuthSession? = null
    private var searchJob: Job? = null
    private var pollingJob: Job? = null
    private var latestNotifSnapshot: ChatNotifSnapshot = ChatNotifSnapshot()

    // In-memory store for Demo / Preview mode so every chat/group action feels 100% real
    private val demoUsers = mutableListOf(
        UserProfile(id = "u_dilnoza", fullName = "Dilnoza Rahimova", username = "dilnoza_ui", bio = "Dizayn va frontend"),
        UserProfile(id = "u_sardor", fullName = "Sardor Aliyev", username = "sardor_dev", bio = "Kotlin & Android"),
        UserProfile(id = "u_madina", fullName = "Madina Yusupova", username = "madina_bio", bio = "Biokimyo 3-kurs")
    )
    private val demoMessagesMap = mutableMapOf<String, MutableList<ChatMessage>>()
    private val demoMembersMap = mutableMapOf<String, MutableList<ChatMember>>()
    private val demoAllConversations = mutableListOf<ChatConversation>()

    init {
        viewModelScope.launch {
            notifStore.snapshotFlow.collect { snap ->
                latestNotifSnapshot = snap
                _uiState.update { st ->
                    if (st.conversations.isEmpty()) return@update st
                    st.copy(
                        conversations = st.conversations.map { conv ->
                            val unread = if (ChatForegroundTracker.isViewingConversation(conv.id)) {
                                0
                            } else {
                                snap.unreadByConversation[conv.id] ?: conv.unreadCount
                            }
                            conv.copy(
                                unreadCount = unread,
                                isMuted = conv.id in snap.mutedConversationIds
                            )
                        }
                    )
                }
            }
        }
    }

    fun setChatScreenVisible(visible: Boolean) {
        ChatForegroundTracker.isChatScreenOpen = visible
        if (visible && currentSession != null) {
            refreshConversations(silent = true)
            _uiState.value.activeConversation?.let { active ->
                markConversationRead(active.id, _uiState.value.activeMessages.maxOfOrNull { it.createdAtMillis } ?: System.currentTimeMillis())
            }
        }
    }

    fun openConversationById(conversationId: String) {
        if (conversationId.isBlank()) return
        val existing = _uiState.value.conversations.firstOrNull { it.id == conversationId }
        if (existing != null) {
            openConversation(existing)
            return
        }
        val session = currentSession ?: return
        viewModelScope.launch {
            client.fetchMyConversations(session.userId, session.accessToken)
                .onSuccess { list ->
                    val hydrated = hydrateWithSnapshot(list, latestNotifSnapshot)
                    _uiState.update { it.copy(conversations = hydrated) }
                    hydrated.firstOrNull { it.id == conversationId }?.let { target ->
                        openConversation(target)
                    }
                }
        }
    }

    fun syncAuthContext(
        session: AuthSession?,
        isDemoMode: Boolean,
        currentProfile: UserProfile
    ) {
        val wasSessionId = currentSession?.userId
        currentSession = session

        if (session == null) {
            pollingJob?.cancel()
            pollingJob = null
            client.disconnectRealtime()
            ChatForegroundTracker.activeConversationId = null
            ChatSyncScheduler.cancel(app)
            if (wasSessionId != null) {
                viewModelScope.launch { notifStore.clearAll() }
            }
            _uiState.update {
                ChatUiState(isAuthenticated = false, isDemoMode = false)
            }
            return
        }

        val uid = session.userId
        val uName = currentProfile.fullName.ifBlank {
            session.email.substringBefore("@")
        }
        val uEmail = currentProfile.email.ifBlank { session.email }

        _uiState.update {
            it.copy(
                isAuthenticated = true,
                isDemoMode = false,
                currentUserId = uid,
                currentUserName = uName,
                currentUserEmail = uEmail
            )
        }

        if (wasSessionId != session.userId) {
            ChatSyncScheduler.scheduleNext(app, delayMillis = 60_000L)
            refreshConversations()
            startForegroundPolling()
            _uiState.update { it.copy(memberPickerUsers = emptyList()) }
        }
    }

    private fun startForegroundPolling() {
        pollingJob?.cancel()
        pollingJob = viewModelScope.launch {
            while (true) {
                delay(7_000L)
                if (currentSession != null) {
                    refreshConversations(silent = true)
                }
            }
        }
    }

    private fun hydrateWithSnapshot(
        list: List<ChatConversation>,
        snap: ChatNotifSnapshot,
        latestByConv: Map<String, ChatMessage> = emptyMap(),
        unreadByConv: Map<String, Int>? = null
    ): List<ChatConversation> {
        return list.map { conv ->
            val latest = latestByConv[conv.id]
            val unread = if (ChatForegroundTracker.isViewingConversation(conv.id)) {
                0
            } else {
                unreadByConv?.get(conv.id) ?: (snap.unreadByConversation[conv.id] ?: conv.unreadCount)
            }
            conv.copy(
                lastMessagePreview = latest?.let { ChatRules.messagePreviewText(it) } ?: conv.lastMessagePreview,
                updatedAtMillis = maxOf(conv.updatedAtMillis, latest?.createdAtMillis ?: 0L),
                unreadCount = unread,
                isMuted = conv.id in snap.mutedConversationIds
            )
        }.sortedByDescending { it.updatedAtMillis }
    }

    private fun markConversationRead(conversationId: String, readAtMillis: Long) {
        if (conversationId.isBlank()) return
        ChatMessageNotificationHelper.cancelConversationNotification(app, conversationId)
        val session = currentSession
        viewModelScope.launch(Dispatchers.IO) {
            notifStore.markConversationRead(conversationId, readAtMillis)
            if (session != null) {
                client.markConversationMessagesRead(conversationId, session.userId, session.accessToken)
            }
        }
        _uiState.update { st ->
            st.copy(
                conversations = st.conversations.map { conv ->
                    if (conv.id == conversationId) conv.copy(unreadCount = 0) else conv
                }
            )
        }
    }

    fun searchUsersForMemberPicker(query: String) {
        val state = _uiState.value
        val clean = query.removePrefix("@").trim().lowercase()
        if (state.isDemoMode || currentSession == null) {
            val filtered = if (clean.isEmpty()) {
                demoUsers.toList()
            } else {
                demoUsers.filter {
                    it.username.lowercase().contains(clean) || it.fullName.lowercase().contains(clean)
                }
            }
            _uiState.update { it.copy(memberPickerUsers = filtered) }
            return
        }
        val session = currentSession ?: return
        if (clean.length < 2) {
            _uiState.update { it.copy(memberPickerUsers = emptyList()) }
            return
        }
        viewModelScope.launch {
            client.searchUsersAndPublicGroups(clean, session.userId, session.accessToken)
                .onSuccess { res ->
                    _uiState.update { it.copy(memberPickerUsers = res.users) }
                }
        }
    }

    fun processGroupPhoto(uri: Uri, groupKey: String, onReady: (String) -> Unit) {
        viewModelScope.launch {
            AvatarImageProcessor.processGroupAvatar(app, uri, groupKey)
                .onSuccess { compressed ->
                    val path = compressed.localFile?.absolutePath
                    if (!path.isNullOrBlank()) {
                        onReady(path)
                    }
                }
                .onFailure { err ->
                    _uiState.update {
                        it.copy(
                            feedbackMessage = err.message ?: "Rasmni qayta ishlab bo'lmadi",
                            isFeedbackError = true
                        )
                    }
                }
        }
    }

    fun refreshConversations(silent: Boolean = false) {
        val state = _uiState.value
        if (state.isDemoMode || currentSession == null) {
            if (!silent) loadDemoConversations()
            return
        }
        val session = currentSession ?: return
        viewModelScope.launch {
            if (!silent) _uiState.update { it.copy(isLoading = true, schemaWarning = null) }
            client.fetchMyConversations(session.userId, session.accessToken)
                .onSuccess { list ->
                    val snap = notifStore.getSnapshot()
                    val recent = if (list.isNotEmpty()) {
                        client.fetchRecentMessagesForConversations(
                            conversationIds = list.map { it.id },
                            accessToken = session.accessToken
                        ).getOrDefault(emptyList())
                    } else {
                        emptyList()
                    }
                    val byConv = recent.groupBy { it.conversationId }
                    val latestByConv = byConv.mapNotNull { (k, msgs) ->
                        msgs.maxByOrNull { it.createdAtMillis }?.let { k to it }
                    }.toMap()
                    val unreadMap = mutableMapOf<String, Int>()
                    for (conv in list) {
                        val lastRead = snap.lastReadAtByConversation[conv.id] ?: 0L
                        val unread = if (ChatForegroundTracker.isViewingConversation(conv.id)) {
                            0
                        } else {
                            ChatRules.computeUnreadCount(
                                messages = byConv[conv.id].orEmpty(),
                                currentUserId = session.userId,
                                lastReadAtMillis = lastRead
                            )
                        }
                        if (unread > 0) unreadMap[conv.id] = unread
                    }

                    val activeVisibleId = if (ChatForegroundTracker.isAppForeground && ChatForegroundTracker.isChatScreenOpen) {
                        ChatForegroundTracker.activeConversationId
                    } else {
                        null
                    }
                    val toNotify = ChatRules.extractNewMessagesToNotify(
                        messages = recent,
                        currentUserId = session.userId,
                        lastReadAtByConversation = snap.lastReadAtByConversation,
                        notifiedMessageIds = snap.notifiedMessageIds,
                        mutedConversationIds = snap.mutedConversationIds,
                        activeConversationId = activeVisibleId
                    )

                    val newlyNotifiedIds = mutableListOf<String>()
                    val convById = list.associateBy { it.id }
                    var playedSoundInBatch = false
                    for ((convId, msgs) in toNotify.groupBy { it.conversationId }) {
                        val conv = convById[convId] ?: continue
                        val latest = msgs.maxByOrNull { it.createdAtMillis } ?: continue
                        val preview = ChatRules.messagePreviewText(latest)
                        val totalUnread = unreadMap[convId] ?: msgs.size
                        val posted = ChatMessageNotificationHelper.showIncomingMessageNotification(
                            context = app,
                            conversationId = convId,
                            title = conv.title,
                            body = preview,
                            unreadCount = totalUnread,
                            timestampMillis = latest.createdAtMillis
                        )
                        if (!playedSoundInBatch && ChatForegroundTracker.isAppForeground) {
                            ChatMessageNotificationHelper.playMessageSound(app)
                            playedSoundInBatch = true
                        }
                        if (posted || ChatForegroundTracker.isAppForeground) {
                            newlyNotifiedIds.addAll(msgs.map { it.id })
                        }
                    }

                    notifStore.updateUnreadCounts(unreadMap, newlyNotifiedIds)
                    val hydrated = hydrateWithSnapshot(list, snap, latestByConv, unreadMap)
                    _uiState.update { it.copy(isLoading = false, conversations = hydrated) }
                }
                .onFailure { err ->
                    if (!silent) {
                        val msg = err.message.orEmpty()
                        val isSchema = msg.contains("SQL migratsiya", true)
                        _uiState.update {
                            it.copy(
                                isLoading = false,
                                schemaWarning = if (isSchema) msg else null,
                                feedbackMessage = msg,
                                isFeedbackError = true
                            )
                        }
                    }
                }
        }
    }

    fun onSearchQueryChanged(query: String) {
        _uiState.update { it.copy(searchQuery = query) }
        searchJob?.cancel()
        val clean = query.removePrefix("@").trim().lowercase()
        if (clean.isEmpty()) {
            _uiState.update { it.copy(isSearching = false, searchResults = ChatSearchResults()) }
            return
        }

        searchJob = viewModelScope.launch {
            delay(280L)
            val state = _uiState.value
            if (state.isDemoMode || currentSession == null) {
                val users = demoUsers.filter {
                    it.username.contains(clean) || it.fullName.lowercase().contains(clean)
                }
                val groups = demoAllConversations.filter {
                    it.type == ConversationType.PUBLIC_GROUP &&
                        (it.username.contains(clean) || it.title.lowercase().contains(clean))
                }.map { grp ->
                    val joined = state.conversations.any { it.id == grp.id && it.isJoined }
                    grp.copy(isJoined = joined)
                }
                _uiState.update {
                    it.copy(
                        isSearching = false,
                        searchResults = ChatSearchResults(users = users, publicGroups = groups)
                    )
                }
                return@launch
            }

            val session = currentSession ?: return@launch
            _uiState.update { it.copy(isSearching = true) }
            client.searchUsersAndPublicGroups(clean, session.userId, session.accessToken)
                .onSuccess { res ->
                    val joinedIds = _uiState.value.conversations.filter { it.isJoined }.map { it.id }.toSet()
                    val hydratedGroups = res.publicGroups.map { g -> g.copy(isJoined = g.id in joinedIds) }
                    _uiState.update {
                        it.copy(
                            isSearching = false,
                            searchResults = res.copy(publicGroups = hydratedGroups)
                        )
                    }
                }
                .onFailure { err ->
                    _uiState.update {
                        it.copy(
                            isSearching = false,
                            feedbackMessage = err.message ?: "Qidirishda xatolik",
                            isFeedbackError = true
                        )
                    }
                }
        }
    }

    fun openDirectWithUser(peer: UserProfile) {
        val state = _uiState.value
        _uiState.update { it.copy(searchQuery = "", searchResults = ChatSearchResults()) }
        if (state.isDemoMode || currentSession == null) {
            val existing = demoAllConversations.firstOrNull {
                it.type == ConversationType.DIRECT && it.peerUserId == peer.id
            }
            val conv = existing ?: ChatConversation(
                id = "direct_${peer.id}",
                type = ConversationType.DIRECT,
                title = peer.fullName.ifBlank { "@${peer.username}" },
                username = peer.username,
                avatarUrl = peer.avatarUrl,
                peerUserId = peer.id,
                peerProfile = peer,
                isJoined = true,
                updatedAtMillis = System.currentTimeMillis()
            ).also { demoAllConversations.add(0, it) }
            openConversation(conv)
            loadDemoConversations()
            return
        }

        val session = currentSession ?: return
        viewModelScope.launch {
            client.getOrCreateDirectConversation(session.userId, peer, session.accessToken)
                .onSuccess { conv ->
                    openConversation(conv)
                    refreshConversations()
                }
                .onFailure { err ->
                    _uiState.update { it.copy(feedbackMessage = err.message, isFeedbackError = true) }
                }
        }
    }

    fun openConversation(conversation: ChatConversation) {
        client.disconnectRealtime()
        ChatForegroundTracker.activeConversationId = conversation.id
        markConversationRead(conversation.id, maxOf(System.currentTimeMillis(), conversation.updatedAtMillis))
        val state = _uiState.value
        _uiState.update {
            it.copy(
                activeConversation = conversation.copy(unreadCount = 0),
                conversations = it.conversations.map { c ->
                    if (c.id == conversation.id) c.copy(unreadCount = 0) else c
                },
                isGroupDrawerOpen = false,
                isGroupEditOpen = false,
                isAttachmentSheetOpen = false,
                composerText = ""
            )
        }

        if (state.isDemoMode || currentSession == null) {
            val msgs = demoMessagesMap[conversation.id].orEmpty().toList()
            val members = demoMembersMap[conversation.id].orEmpty().toList()
            _uiState.update {
                it.copy(
                    activeMessages = msgs,
                    activeMembers = members,
                    realtimeConnected = true
                )
            }
            return
        }

        val session = currentSession ?: return
        viewModelScope.launch {
            val msgs = client.fetchMessages(conversation.id, session.accessToken).getOrDefault(emptyList())
            val members = if (conversation.type != ConversationType.DIRECT) {
                client.fetchMembers(conversation.id, session.accessToken).getOrDefault(emptyList())
            } else {
                emptyList()
            }
            val myMember = members.firstOrNull { it.userId == session.userId }
            val resolvedConv = conversation.copy(
                isJoined = conversation.type == ConversationType.DIRECT || myMember != null,
                myRole = myMember?.role ?: MemberRole.MEMBER,
                memberCount = members.size
            )
            val nameById = members.associate { it.userId to it.profile.fullName.ifBlank { "@${it.profile.username}" } }
            val hydratedMsgs = msgs.map { m -> m.copy(senderName = nameById[m.senderId].orEmpty()) }
            _uiState.update {
                it.copy(
                    activeConversation = resolvedConv,
                    activeMembers = members,
                    activeMessages = hydratedMsgs
                )
            }

            val latestMsgTime = hydratedMsgs.maxOfOrNull { it.createdAtMillis } ?: System.currentTimeMillis()
            markConversationRead(conversation.id, maxOf(System.currentTimeMillis(), latestMsgTime))

            client.subscribeMessagesRealtime(
                scope = viewModelScope,
                conversationId = conversation.id,
                accessToken = session.accessToken,
                onNewMessage = { incoming ->
                    val isViewing = ChatForegroundTracker.isViewingConversation(incoming.conversationId)
                    if (incoming.senderId != session.userId) {
                        if (isViewing) {
                            markConversationRead(incoming.conversationId, maxOf(System.currentTimeMillis(), incoming.createdAtMillis))
                            viewModelScope.launch { notifStore.addNotifiedMessageIds(listOf(incoming.id)) }
                        } else if (incoming.conversationId !in latestNotifSnapshot.mutedConversationIds) {
                            val currentUnread = (_uiState.value.conversations.firstOrNull { it.id == incoming.conversationId }?.unreadCount ?: 0) + 1
                            ChatMessageNotificationHelper.showIncomingMessageNotification(
                                context = app,
                                conversationId = incoming.conversationId,
                                title = resolvedConv.title,
                                body = ChatRules.messagePreviewText(incoming),
                                unreadCount = currentUnread,
                                timestampMillis = incoming.createdAtMillis
                            )
                            if (ChatForegroundTracker.isAppForeground) {
                                ChatMessageNotificationHelper.playMessageSound(app)
                            }
                            viewModelScope.launch {
                                notifStore.addNotifiedMessageIds(listOf(incoming.id))
                            }
                        }
                    }
                    _uiState.update { st ->
                        if (st.activeConversation?.id != incoming.conversationId) return@update st
                        if (st.activeMessages.any { it.id == incoming.id }) return@update st
                        val senderName = st.activeMembers
                            .firstOrNull { m -> m.userId == incoming.senderId }
                            ?.profile?.fullName.orEmpty()
                        st.copy(
                            activeMessages = st.activeMessages + incoming.copy(senderName = senderName),
                            conversations = st.conversations.map { c ->
                                if (c.id == incoming.conversationId) {
                                    c.copy(
                                        lastMessagePreview = ChatRules.messagePreviewText(incoming),
                                        updatedAtMillis = maxOf(c.updatedAtMillis, incoming.createdAtMillis),
                                        unreadCount = if (isViewing || incoming.senderId == session.userId) 0 else c.unreadCount + 1
                                    )
                                } else c
                            }
                        )
                    }
                },
                onConnectionChanged = { connected ->
                    _uiState.update { it.copy(realtimeConnected = connected) }
                }
            )
        }
    }

    fun closeActiveConversation() {
        client.disconnectRealtime()
        ChatForegroundTracker.activeConversationId = null
        _uiState.update {
            it.copy(
                activeConversation = null,
                isGroupDrawerOpen = false,
                isAttachmentSheetOpen = false,
                realtimeConnected = false
            )
        }
    }

    fun onComposerTextChanged(text: String) {
        _uiState.update { it.copy(composerText = text) }
    }

    fun setAttachmentSheetOpen(open: Boolean) {
        _uiState.update { it.copy(isAttachmentSheetOpen = open) }
    }

    fun setCreateGroupOpen(open: Boolean) {
        _uiState.update { it.copy(isCreateGroupOpen = open) }
    }

    fun setGroupDrawerOpen(open: Boolean) {
        _uiState.update {
            it.copy(
                isGroupDrawerOpen = open,
                isGroupEditOpen = if (!open) false else it.isGroupEditOpen
            )
        }
    }

    fun setGroupEditOpen(open: Boolean) {
        _uiState.update { it.copy(isGroupEditOpen = open) }
    }

    fun toggleMuteActiveGroup() {
        val state = _uiState.value
        val conv = state.activeConversation ?: return
        val nextMuted = !conv.isMuted
        val updated = conv.copy(isMuted = nextMuted)
        val idx = demoAllConversations.indexOfFirst { it.id == conv.id }
        if (idx >= 0) demoAllConversations[idx] = updated
        viewModelScope.launch {
            notifStore.setMuted(conv.id, nextMuted)
        }
        _uiState.update {
            it.copy(
                activeConversation = updated,
                conversations = it.conversations.map { c -> if (c.id == conv.id) c.copy(isMuted = nextMuted) else c },
                feedbackMessage = if (nextMuted) "Bildirishnomalar o'chirildi" else "Bildirishnomalar yoqildi",
                isFeedbackError = false
            )
        }
        if (state.isDemoMode || currentSession == null) {
            loadDemoConversations()
        }
    }

    fun sendTextMessage() {
        val text = _uiState.value.composerText.trim()
        if (text.isEmpty()) return
        sendMessageInternal(
            content = text,
            type = ChatMessageType.TEXT,
            metadata = emptyMap()
        )
    }

    fun sendModuleCard(
        type: ChatMessageType,
        title: String,
        subtitle: String,
        extraMeta: Map<String, String> = emptyMap()
    ) {
        val meta = buildMap {
            put("title", title.trim())
            put("subtitle", subtitle.trim())
            putAll(extraMeta)
        }
        _uiState.update { it.copy(isAttachmentSheetOpen = false) }
        sendMessageInternal(
            content = title.trim(),
            type = type,
            metadata = meta
        )
    }

    private fun sendMessageInternal(
        content: String,
        type: ChatMessageType,
        metadata: Map<String, String>
    ) {
        val state = _uiState.value
        val conv = state.activeConversation ?: return
        if (!conv.isJoined) return

        val now = System.currentTimeMillis()
        if (state.isDemoMode || currentSession == null) {
            val msg = ChatMessage(
                id = "msg_${UUID.randomUUID()}",
                conversationId = conv.id,
                senderId = state.currentUserId,
                senderName = state.currentUserName,
                content = content,
                type = type,
                metadata = metadata,
                createdAtMillis = now
            )
            demoMessagesMap.getOrPut(conv.id) { mutableListOf() }.add(msg)
            updateDemoConvPreview(conv.id, if (type == ChatMessageType.TEXT) content else type.labelUz, now)
            _uiState.update {
                it.copy(
                    composerText = if (type == ChatMessageType.TEXT) "" else it.composerText,
                    activeMessages = demoMessagesMap[conv.id].orEmpty().toList()
                )
            }
            return
        }

        val session = currentSession ?: return
        viewModelScope.launch {
            _uiState.update { it.copy(isSending = true) }
            client.sendMessage(
                conversationId = conv.id,
                senderId = session.userId,
                content = content,
                type = type,
                metadata = metadata,
                accessToken = session.accessToken
            ).onSuccess { sent ->
                _uiState.update { st ->
                    val nextList = if (st.activeMessages.any { it.id == sent.id }) {
                        st.activeMessages
                    } else {
                        st.activeMessages + sent.copy(senderName = st.currentUserName)
                    }
                    st.copy(
                        isSending = false,
                        composerText = if (type == ChatMessageType.TEXT) "" else st.composerText,
                        activeMessages = nextList
                    )
                }
            }.onFailure { err ->
                _uiState.update {
                    it.copy(
                        isSending = false,
                        feedbackMessage = err.message ?: "Xabar yuborilmadi",
                        isFeedbackError = true
                    )
                }
            }
        }
    }

    /**
     * 1-click action on interactive module cards inside chat bubbles.
     * Persists directly into E.me's real local Room database.
     */
    fun handleModuleCardAction(
        message: ChatMessage,
        onStartFocus: (String) -> Unit
    ) {
        val title = message.metadata["title"].orEmpty().ifBlank { message.content }
        val subtitle = message.metadata["subtitle"].orEmpty()

        if (message.type == ChatMessageType.FOCUS_INVITE) {
            _uiState.update {
                it.copy(
                    savedMessageIds = it.savedMessageIds + message.id,
                    feedbackMessage = "Focus boshlandi",
                    isFeedbackError = false
                )
            }
            onStartFocus(title)
            return
        }

        viewModelScope.launch(Dispatchers.IO) {
            when (message.type) {
                ChatMessageType.NOTE -> {
                    reminderRepo.save(
                        ReminderEntity(
                            id = 0L,
                            title = title,
                            note = subtitle,
                            triggerTimeMillis = System.currentTimeMillis() + 3_600_000L,
                            type = ReminderType.REVIEW.name,
                            priority = ReminderPriority.NORMAL.name,
                            repeatMode = RepeatMode.ONCE.name
                        )
                    )
                }
                ChatMessageType.SCHEDULE -> {
                    reminderRepo.save(
                        ReminderEntity(
                            id = 0L,
                            title = title,
                            note = subtitle,
                            triggerTimeMillis = System.currentTimeMillis() + 7_200_000L,
                            type = ReminderType.LESSON.name,
                            priority = ReminderPriority.IMPORTANT.name,
                            repeatMode = RepeatMode.ONCE.name
                        )
                    )
                }
                ChatMessageType.LECTURE -> {
                    val start = System.currentTimeMillis() + 3_600_000L
                    lectureDao.insert(
                        LectureEntity(
                            title = title,
                            note = subtitle,
                            startTimeMillis = start,
                            endTimeMillis = start + 5_400_000L,
                            durationSeconds = 0,
                            status = "SCHEDULED"
                        )
                    )
                }
                ChatMessageType.LIBRARY -> {
                    val folder = "chat_${System.currentTimeMillis()}"
                    libraryDao.insertCategory(
                        LibraryCategoryEntity(
                            name = title.take(40),
                            folderName = folder
                        )
                    )
                }
                else -> Unit
            }

            _uiState.update {
                it.copy(
                    savedMessageIds = it.savedMessageIds + message.id,
                    feedbackMessage = "Saqlangan ✓",
                    isFeedbackError = false
                )
            }
        }
    }

    fun toggleReaction(message: ChatMessage, emoji: String) {
        val state = _uiState.value
        val conv = state.activeConversation ?: return
        if (conv.type != ConversationType.DIRECT && !conv.reactionsAll) {
            _uiState.update {
                it.copy(
                    feedbackMessage = "Reaksiyalar o'chirilgan",
                    isFeedbackError = true
                )
            }
            return
        }
        val uid = state.currentUserId
        if (uid.isBlank()) return

        val updateMsg: (ChatMessage) -> ChatMessage = { msg ->
            if (msg.id != message.id) {
                msg
            } else {
                val mutable = msg.reactions.toMutableMap()
                val existing = mutable[emoji].orEmpty().toMutableSet()
                if (uid in existing) {
                    existing.remove(uid)
                } else {
                    existing.add(uid)
                }
                if (existing.isEmpty()) {
                    mutable.remove(emoji)
                } else {
                    mutable[emoji] = existing
                }
                msg.copy(reactions = mutable)
            }
        }

        demoMessagesMap[conv.id]?.let { list ->
            val idx = list.indexOfFirst { it.id == message.id }
            if (idx >= 0) list[idx] = updateMsg(list[idx])
        }
        _uiState.update { st ->
            st.copy(activeMessages = st.activeMessages.map(updateMsg))
        }
    }

    /**
     * Converts any text chat message into a real E.me Note/Reminder.
     */
    fun bookmarkMessageToNote(message: ChatMessage) {
        if (message.content.isBlank()) return
        viewModelScope.launch(Dispatchers.IO) {
            reminderRepo.save(
                ReminderEntity(
                    id = 0L,
                    title = message.content.take(80),
                    note = message.senderName.takeIf { it.isNotBlank() }?.let { "Aloqa · $it" }.orEmpty(),
                    triggerTimeMillis = System.currentTimeMillis() + 3_600_000L,
                    type = ReminderType.REVIEW.name,
                    priority = ReminderPriority.NORMAL.name,
                    repeatMode = RepeatMode.ONCE.name
                )
            )
            _uiState.update {
                it.copy(
                    bookmarkedMessageIds = it.bookmarkedMessageIds + message.id,
                    feedbackMessage = "Eslatmaga qo'shildi",
                    isFeedbackError = false
                )
            }
        }
    }

    fun createGroup(
        title: String,
        description: String,
        isPublic: Boolean,
        username: String,
        avatarLocalPath: String = "",
        emojiBadge: String = "",
        chatHistoryVisible: Boolean = false,
        topicsEnabled: Boolean = false,
        reactionsAll: Boolean = true,
        welcomeEnabled: Boolean = false,
        disabledPermissions: Set<String> = ChatRules.DEFAULT_DISABLED_PERMISSIONS,
        initialMemberUsernames: List<String> = emptyList()
    ) {
        val cleanTitle = title.trim()
        if (cleanTitle.length < 2) {
            _uiState.update { it.copy(feedbackMessage = "Guruh nomini kiriting", isFeedbackError = true) }
            return
        }
        val state = _uiState.value
        val cleanUsername = ProfileValidator.normalizeUsernameInput(username)
        if (isPublic) {
            val err = ProfileValidator.validateUsername(cleanUsername, state.currentUserEmail)
            if (err != null) {
                _uiState.update { it.copy(feedbackMessage = err, isFeedbackError = true) }
                return
            }
        }

        val cleanInitialMembers = initialMemberUsernames
            .map { ProfileValidator.normalizeUsernameInput(it) }
            .filter { it.isNotBlank() }
            .distinct()

        if (state.isDemoMode || currentSession == null) {
            val id = "grp_${UUID.randomUUID()}"
            val members = mutableListOf(
                ChatMember(
                    id = "mem_${UUID.randomUUID()}",
                    conversationId = id,
                    userId = state.currentUserId,
                    role = MemberRole.OWNER,
                    profile = UserProfile(id = state.currentUserId, fullName = state.currentUserName)
                )
            )
            cleanInitialMembers.forEach { uname ->
                val found = demoUsers.firstOrNull { it.username == uname }
                if (found != null && members.none { it.userId == found.id }) {
                    members.add(
                        ChatMember(
                            id = "mem_${UUID.randomUUID()}",
                            conversationId = id,
                            userId = found.id,
                            role = MemberRole.MEMBER,
                            profile = found
                        )
                    )
                }
            }
            val conv = ChatConversation(
                id = id,
                type = if (isPublic) ConversationType.PUBLIC_GROUP else ConversationType.PRIVATE_GROUP,
                title = cleanTitle,
                description = description.trim(),
                username = if (isPublic) cleanUsername else "",
                avatarLocalPath = avatarLocalPath,
                emojiBadge = emojiBadge,
                ownerId = state.currentUserId,
                inviteCode = if (isPublic) "" else ChatRules.generateInviteCode(),
                isJoined = true,
                myRole = MemberRole.OWNER,
                updatedAtMillis = System.currentTimeMillis(),
                memberCount = members.size,
                chatHistoryVisible = chatHistoryVisible,
                topicsEnabled = topicsEnabled,
                reactionsAll = reactionsAll,
                welcomeEnabled = welcomeEnabled,
                disabledPermissions = disabledPermissions
            )
            demoAllConversations.add(0, conv)
            demoMembersMap[id] = members
            demoMessagesMap[id] = mutableListOf()
            if (welcomeEnabled) {
                demoMessagesMap[id]?.add(
                    ChatMessage(
                        id = "welcome_${UUID.randomUUID()}",
                        conversationId = id,
                        senderId = state.currentUserId,
                        senderName = state.currentUserName,
                        content = "Xush kelibsiz, $cleanTitle!",
                        type = ChatMessageType.TEXT,
                        createdAtMillis = System.currentTimeMillis()
                    )
                )
            }
            _uiState.update {
                it.copy(
                    isCreateGroupOpen = false,
                    feedbackMessage = "Guruh yaratildi",
                    isFeedbackError = false
                )
            }
            loadDemoConversations()
            openConversation(conv)
            return
        }

        val session = currentSession ?: return
        viewModelScope.launch {
            client.createGroup(
                currentUserId = session.userId,
                title = cleanTitle,
                description = description,
                isPublic = isPublic,
                username = cleanUsername,
                accessToken = session.accessToken
            ).onSuccess { created ->
                cleanInitialMembers.forEach { uname ->
                    client.addMemberByUsername(created.id, uname, session.accessToken)
                }
                val hydrated = created.copy(
                    avatarLocalPath = avatarLocalPath,
                    emojiBadge = emojiBadge,
                    chatHistoryVisible = chatHistoryVisible,
                    topicsEnabled = topicsEnabled,
                    reactionsAll = reactionsAll,
                    welcomeEnabled = welcomeEnabled,
                    disabledPermissions = disabledPermissions,
                    memberCount = (1 + cleanInitialMembers.size)
                )
                _uiState.update {
                    it.copy(
                        isCreateGroupOpen = false,
                        feedbackMessage = "Guruh yaratildi",
                        isFeedbackError = false
                    )
                }
                refreshConversations()
                openConversation(hydrated)
            }.onFailure { err ->
                _uiState.update { it.copy(feedbackMessage = err.message, isFeedbackError = true) }
            }
        }
    }

    fun joinActivePublicGroup() {
        val state = _uiState.value
        val conv = state.activeConversation ?: return
        if (state.isDemoMode || currentSession == null) {
            val joined = conv.copy(isJoined = true, myRole = MemberRole.MEMBER, memberCount = conv.memberCount + 1)
            val idx = demoAllConversations.indexOfFirst { it.id == conv.id }
            if (idx >= 0) demoAllConversations[idx] = joined
            demoMembersMap.getOrPut(conv.id) { mutableListOf() }.add(
                ChatMember(
                    id = "mem_${UUID.randomUUID()}",
                    conversationId = conv.id,
                    userId = state.currentUserId,
                    role = MemberRole.MEMBER,
                    profile = UserProfile(id = state.currentUserId, fullName = state.currentUserName)
                )
            )
            loadDemoConversations()
            openConversation(joined)
            return
        }

        val session = currentSession ?: return
        viewModelScope.launch {
            client.joinGroup(conv.id, session.userId, session.accessToken)
                .onSuccess {
                    refreshConversations()
                    openConversation(conv.copy(isJoined = true, myRole = MemberRole.MEMBER))
                }
                .onFailure { err ->
                    _uiState.update { it.copy(feedbackMessage = err.message, isFeedbackError = true) }
                }
        }
    }

    fun updateActiveGroup(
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
    ) {
        val state = _uiState.value
        val conv = state.activeConversation ?: return
        if (!ChatRules.canEditGroup(conv.myRole)) return

        val cleanTitle = title.trim()
        if (cleanTitle.length < 2) {
            _uiState.update { it.copy(feedbackMessage = "Guruh nomini kiriting", isFeedbackError = true) }
            return
        }
        val cleanUsername = ProfileValidator.normalizeUsernameInput(username)
        if (isPublic) {
            val err = ProfileValidator.validateUsername(cleanUsername, state.currentUserEmail)
            if (err != null) {
                _uiState.update { it.copy(feedbackMessage = err, isFeedbackError = true) }
                return
            }
        }

        val updatedType = if (isPublic) ConversationType.PUBLIC_GROUP else ConversationType.PRIVATE_GROUP
        val updatedInviteCode = if (isPublic) {
            ""
        } else {
            conv.inviteCode.ifBlank { ChatRules.generateInviteCode() }
        }
        val updatedConv = conv.copy(
            title = cleanTitle,
            description = description.trim(),
            type = updatedType,
            username = if (isPublic) cleanUsername else "",
            inviteCode = updatedInviteCode,
            avatarLocalPath = avatarLocalPath,
            emojiBadge = emojiBadge,
            chatHistoryVisible = chatHistoryVisible,
            topicsEnabled = topicsEnabled,
            reactionsAll = reactionsAll,
            welcomeEnabled = welcomeEnabled,
            disabledPermissions = disabledPermissions
        )

        if (state.isDemoMode || currentSession == null) {
            val idx = demoAllConversations.indexOfFirst { it.id == conv.id }
            if (idx >= 0) demoAllConversations[idx] = updatedConv
            _uiState.update {
                it.copy(
                    activeConversation = updatedConv,
                    isGroupEditOpen = false,
                    feedbackMessage = "Yangilandi",
                    isFeedbackError = false
                )
            }
            loadDemoConversations()
            return
        }

        val session = currentSession ?: return
        viewModelScope.launch {
            client.updateGroupInfo(conv.id, cleanTitle, description.trim(), session.accessToken)
                .onSuccess {
                    _uiState.update {
                        it.copy(
                            activeConversation = updatedConv,
                            isGroupEditOpen = false,
                            feedbackMessage = "Yangilandi",
                            isFeedbackError = false
                        )
                    }
                    refreshConversations()
                }
                .onFailure { err ->
                    _uiState.update { it.copy(feedbackMessage = err.message, isFeedbackError = true) }
                }
        }
    }

    fun regenerateActiveInviteCode() {
        val state = _uiState.value
        val conv = state.activeConversation ?: return
        if (conv.myRole != MemberRole.OWNER) return
        val newCode = ChatRules.generateInviteCode()
        val updated = conv.copy(inviteCode = newCode)
        val idx = demoAllConversations.indexOfFirst { it.id == conv.id }
        if (idx >= 0) demoAllConversations[idx] = updated
        _uiState.update {
            it.copy(
                activeConversation = updated,
                feedbackMessage = "Havola yangilandi",
                isFeedbackError = false
            )
        }
        if (state.isDemoMode || currentSession == null) {
            loadDemoConversations()
        }
    }

    fun addMemberByUsername(username: String) {
        val state = _uiState.value
        val conv = state.activeConversation ?: return
        if (!ChatRules.canAddMember(conv.myRole, conv.type)) {
            val msg = if (conv.type == ConversationType.PRIVATE_GROUP) {
                "Yopiq guruhga faqat egasi qo'sha oladi"
            } else {
                "A'zo qo'shish uchun ruxsat yo'q"
            }
            _uiState.update { it.copy(feedbackMessage = msg, isFeedbackError = true) }
            return
        }
        val clean = ProfileValidator.normalizeUsernameInput(username)
        if (clean.isEmpty()) return

        if (state.isDemoMode || currentSession == null) {
            val found = demoUsers.firstOrNull { it.username == clean } ?: run {
                _uiState.update { it.copy(feedbackMessage = "Topilmadi", isFeedbackError = true) }
                return
            }
            val members = demoMembersMap.getOrPut(conv.id) { mutableListOf() }
            if (members.any { it.userId == found.id }) {
                _uiState.update { it.copy(feedbackMessage = "Allaqachon a'zo", isFeedbackError = true) }
                return
            }
            members.add(
                ChatMember("mem_${UUID.randomUUID()}", conv.id, found.id, MemberRole.MEMBER, found)
            )
            val updatedConv = conv.copy(memberCount = members.size)
            val idx = demoAllConversations.indexOfFirst { it.id == conv.id }
            if (idx >= 0) demoAllConversations[idx] = updatedConv
            _uiState.update {
                it.copy(
                    activeConversation = updatedConv,
                    activeMembers = members.toList(),
                    feedbackMessage = "Qo'shildi",
                    isFeedbackError = false
                )
            }
            loadDemoConversations()
            return
        }

        val session = currentSession ?: return
        viewModelScope.launch {
            client.addMemberByUsername(conv.id, clean, session.accessToken)
                .onSuccess { member ->
                    _uiState.update { st ->
                        val nextMembers = st.activeMembers + member
                        st.copy(
                            activeConversation = st.activeConversation?.copy(memberCount = nextMembers.size),
                            activeMembers = nextMembers,
                            feedbackMessage = "Qo'shildi",
                            isFeedbackError = false
                        )
                    }
                }
                .onFailure { err ->
                    _uiState.update { it.copy(feedbackMessage = err.message, isFeedbackError = true) }
                }
        }
    }

    fun kickMember(target: ChatMember) {
        val state = _uiState.value
        val conv = state.activeConversation ?: return
        if (!ChatRules.canKickMember(conv.myRole, target.role)) return

        if (state.isDemoMode || currentSession == null) {
            val remaining = demoMembersMap[conv.id]?.also { list ->
                list.removeAll { it.userId == target.userId }
            }.orEmpty().toList()
            val updatedConv = conv.copy(memberCount = remaining.size)
            val idx = demoAllConversations.indexOfFirst { it.id == conv.id }
            if (idx >= 0) demoAllConversations[idx] = updatedConv
            _uiState.update {
                it.copy(
                    activeConversation = updatedConv,
                    activeMembers = remaining,
                    feedbackMessage = "Chiqarildi",
                    isFeedbackError = false
                )
            }
            loadDemoConversations()
            return
        }

        val session = currentSession ?: return
        viewModelScope.launch {
            client.removeMember(conv.id, target.userId, session.accessToken)
                .onSuccess {
                    _uiState.update { st ->
                        val nextMembers = st.activeMembers.filterNot { m -> m.userId == target.userId }
                        st.copy(
                            activeConversation = st.activeConversation?.copy(memberCount = nextMembers.size),
                            activeMembers = nextMembers,
                            feedbackMessage = "Chiqarildi",
                            isFeedbackError = false
                        )
                    }
                }
                .onFailure { err ->
                    _uiState.update { it.copy(feedbackMessage = err.message, isFeedbackError = true) }
                }
        }
    }

    fun toggleMemberAdmin(target: ChatMember) {
        val state = _uiState.value
        val conv = state.activeConversation ?: return
        if (!ChatRules.canToggleAdmin(conv.myRole, target.role)) return
        val nextRole = if (target.role == MemberRole.ADMIN) MemberRole.MEMBER else MemberRole.ADMIN

        if (state.isDemoMode || currentSession == null) {
            val list = demoMembersMap[conv.id] ?: return
            val idx = list.indexOfFirst { it.id == target.id }
            if (idx >= 0) list[idx] = list[idx].copy(role = nextRole)
            _uiState.update {
                it.copy(
                    activeMembers = list.toList(),
                    feedbackMessage = if (nextRole == MemberRole.ADMIN) "Admin qilindi" else "A'zo qilindi",
                    isFeedbackError = false
                )
            }
            return
        }

        val session = currentSession ?: return
        viewModelScope.launch {
            client.updateMemberRole(target.id, nextRole, session.accessToken)
                .onSuccess {
                    _uiState.update { st ->
                        st.copy(
                            activeMembers = st.activeMembers.map { m ->
                                if (m.id == target.id) m.copy(role = nextRole) else m
                            },
                            feedbackMessage = if (nextRole == MemberRole.ADMIN) "Admin qilindi" else "A'zo qilindi",
                            isFeedbackError = false
                        )
                    }
                }
                .onFailure { err ->
                    _uiState.update { it.copy(feedbackMessage = err.message, isFeedbackError = true) }
                }
        }
    }

    fun leaveActiveGroup() {
        val state = _uiState.value
        val conv = state.activeConversation ?: return
        if (!ChatRules.canLeaveGroup(conv.myRole)) return

        if (state.isDemoMode || currentSession == null) {
            demoMembersMap[conv.id]?.removeAll { it.userId == state.currentUserId }
            val idx = demoAllConversations.indexOfFirst { it.id == conv.id }
            if (idx >= 0) demoAllConversations[idx] = demoAllConversations[idx].copy(isJoined = false)
            closeActiveConversation()
            loadDemoConversations()
            _uiState.update { it.copy(feedbackMessage = "Guruhdan chiqildi", isFeedbackError = false) }
            return
        }

        val session = currentSession ?: return
        viewModelScope.launch {
            client.removeMember(conv.id, session.userId, session.accessToken)
                .onSuccess {
                    closeActiveConversation()
                    refreshConversations()
                    _uiState.update { it.copy(feedbackMessage = "Guruhdan chiqildi", isFeedbackError = false) }
                }
                .onFailure { err ->
                    _uiState.update { it.copy(feedbackMessage = err.message, isFeedbackError = true) }
                }
        }
    }

    fun deleteActiveGroup() {
        val state = _uiState.value
        val conv = state.activeConversation ?: return
        if (!ChatRules.canDeleteGroup(conv.myRole)) return

        if (state.isDemoMode || currentSession == null) {
            demoAllConversations.removeAll { it.id == conv.id }
            demoMessagesMap.remove(conv.id)
            demoMembersMap.remove(conv.id)
            closeActiveConversation()
            loadDemoConversations()
            _uiState.update { it.copy(feedbackMessage = "Guruh o'chirildi", isFeedbackError = false) }
            return
        }

        val session = currentSession ?: return
        viewModelScope.launch {
            client.deleteGroup(conv.id, session.accessToken)
                .onSuccess {
                    closeActiveConversation()
                    refreshConversations()
                    _uiState.update { it.copy(feedbackMessage = "Guruh o'chirildi", isFeedbackError = false) }
                }
                .onFailure { err ->
                    _uiState.update { it.copy(feedbackMessage = err.message, isFeedbackError = true) }
                }
        }
    }

    fun consumeFeedback() {
        _uiState.update { it.copy(feedbackMessage = null, isFeedbackError = false) }
    }

    private fun seedDemoData() {
        val now = System.currentTimeMillis()
        val pubGroup = ChatConversation(
            id = "grp_dasturlash",
            type = ConversationType.PUBLIC_GROUP,
            title = "Dasturlash UZ",
            description = "Talabalar uchun Kotlin va web muhokama",
            username = "dasturlash_uz",
            ownerId = "u_sardor",
            isJoined = true,
            myRole = MemberRole.ADMIN,
            lastMessagePreview = "Focus · 50 daq",
            updatedAtMillis = now - 300_000L,
            memberCount = 3
        )
        val openGroup = ChatConversation(
            id = "grp_english_club",
            type = ConversationType.PUBLIC_GROUP,
            title = "IELTS Club",
            description = "Har kuni speaking va reading",
            username = "ielts_club_uz",
            ownerId = "u_madina",
            isJoined = false,
            myRole = MemberRole.MEMBER,
            lastMessagePreview = "Ommaviy guruh",
            updatedAtMillis = now - 1_200_000L,
            memberCount = 24
        )
        val dm = ChatConversation(
            id = "direct_u_dilnoza",
            type = ConversationType.DIRECT,
            title = "Dilnoza Rahimova",
            username = "dilnoza_ui",
            peerUserId = "u_dilnoza",
            peerProfile = demoUsers[0],
            isJoined = true,
            lastMessagePreview = "Ertaga 09:00 da dars",
            updatedAtMillis = now - 60_000L
        )
        demoAllConversations.addAll(listOf(dm, pubGroup, openGroup))

        demoMembersMap[pubGroup.id] = mutableListOf(
            ChatMember("m1", pubGroup.id, "u_sardor", MemberRole.OWNER, demoUsers[1]),
            ChatMember("m2", pubGroup.id, "demo-user-eme", MemberRole.ADMIN, UserProfile(id = "demo-user-eme", fullName = "Siz", username = "azizbek_dev")),
            ChatMember("m3", pubGroup.id, "u_madina", MemberRole.MEMBER, demoUsers[2])
        )
        demoMessagesMap[dm.id] = mutableListOf(
            ChatMessage(
                id = "dm1",
                conversationId = dm.id,
                senderId = "u_dilnoza",
                senderName = "Dilnoza",
                content = "Ertaga 09:00 da dars",
                type = ChatMessageType.TEXT,
                createdAtMillis = now - 180_000L
            ),
            ChatMessage(
                id = "dm2",
                conversationId = dm.id,
                senderId = "u_dilnoza",
                senderName = "Dilnoza",
                content = "Biokimyo 2-bob",
                type = ChatMessageType.NOTE,
                metadata = mapOf("title" to "Biokimyo 2-bob", "subtitle" to "14:00 · Imtihonga tayyorgarlik"),
                createdAtMillis = now - 60_000L
            )
        )
        demoMessagesMap[pubGroup.id] = mutableListOf(
            ChatMessage(
                id = "g1",
                conversationId = pubGroup.id,
                senderId = "u_sardor",
                senderName = "Sardor",
                content = "Birga 50 daqiqa fokus",
                type = ChatMessageType.FOCUS_INVITE,
                metadata = mapOf("title" to "Kotlin amaliyot", "subtitle" to "50 daq · Pomodoro"),
                createdAtMillis = now - 300_000L
            ),
            ChatMessage(
                id = "g2",
                conversationId = pubGroup.id,
                senderId = "u_madina",
                senderName = "Madina",
                content = "Algoritmlar 3-ma'ruza",
                type = ChatMessageType.LECTURE,
                metadata = mapOf("title" to "Algoritmlar 3-ma'ruza", "subtitle" to "09:30 · 204-xona"),
                createdAtMillis = now - 120_000L
            )
        )
    }

    private fun loadDemoConversations() {
        val list = demoAllConversations.filter { it.isJoined || it.type == ConversationType.DIRECT }
            .sortedByDescending { it.updatedAtMillis }
        _uiState.update { it.copy(conversations = list) }
    }

    private fun updateDemoConvPreview(convId: String, preview: String, now: Long) {
        val idx = demoAllConversations.indexOfFirst { it.id == convId }
        if (idx >= 0) {
            demoAllConversations[idx] = demoAllConversations[idx].copy(
                lastMessagePreview = preview.take(40),
                updatedAtMillis = now
            )
            loadDemoConversations()
        }
    }

    override fun onCleared() {
        searchJob?.cancel()
        client.disconnectRealtime()
        super.onCleared()
    }
}
