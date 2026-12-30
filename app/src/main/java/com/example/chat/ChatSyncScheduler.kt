package com.example.chat

import android.app.AlarmManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.os.Build
import android.os.UserManager
import android.util.Log
import com.example.alarm.NotificationHelper
import com.example.profile.ProfileSessionStore
import com.example.profile.SupabaseConfig
import com.example.profile.SupabaseProfileClient
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch

/**
 * Self-rescheduling background chat sync driven by AlarmManager so incoming messages
 * still deliver high-priority notifications (with R.raw.message_sound) and persist
 * unread badge counts even after the app is killed or the phone is restarted.
 */
object ChatSyncScheduler {

    private const val TAG = "EmeChatSyncScheduler"
    private const val REQUEST_CODE_CHAT_SYNC = 79_412
    const val ACTION_CHAT_SYNC = "com.example.action.CHAT_SYNC"
    private const val INTERVAL_MILLIS = 60_000L

    fun scheduleNext(context: Context, delayMillis: Long = INTERVAL_MILLIS) {
        val alarmManager = context.getSystemService(Context.ALARM_SERVICE) as AlarmManager
        val triggerAt = System.currentTimeMillis() + delayMillis.coerceAtLeast(15_000L)
        val pi = buildPendingIntent(context)
        runCatching {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
                alarmManager.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, triggerAt, pi)
            } else {
                alarmManager.set(AlarmManager.RTC_WAKEUP, triggerAt, pi)
            }
        }.onFailure {
            Log.w(TAG, "Failed to schedule chat sync: ${it.message}")
        }
    }

    fun cancel(context: Context) {
        val alarmManager = context.getSystemService(Context.ALARM_SERVICE) as AlarmManager
        runCatching {
            alarmManager.cancel(buildPendingIntent(context))
        }
    }

    private fun buildPendingIntent(context: Context): PendingIntent {
        val intent = Intent(context, ChatSyncReceiver::class.java).apply {
            action = ACTION_CHAT_SYNC
        }
        return PendingIntent.getBroadcast(
            context,
            REQUEST_CODE_CHAT_SYNC,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
    }

    suspend fun ensureScheduledAndSync(context: Context, reason: String) {
        // Direct Boot guard: never read credential-encrypted DataStore while locked
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.N) {
            val um = context.getSystemService(Context.USER_SERVICE) as? UserManager
            if (um != null && !um.isUserUnlocked) {
                Log.i(TAG, "Skipping chat sync ($reason): device still locked")
                return
            }
        }
        NotificationHelper.createChannels(context)
        val sessionStore = ProfileSessionStore(context.applicationContext)
        val session = sessionStore.loadSession()
        if (session == null || !SupabaseConfig.isConfigured()) {
            cancel(context)
            return
        }
        // Always re-register next wake-up first so reboot/process-death never breaks monitoring
        scheduleNext(context, INTERVAL_MILLIS)
        syncNow(context, reason)
    }

    suspend fun syncNow(context: Context, reason: String) {
        val appContext = context.applicationContext
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.N) {
            val um = appContext.getSystemService(Context.USER_SERVICE) as? UserManager
            if (um != null && !um.isUserUnlocked) return
        }

        val sessionStore = ProfileSessionStore(appContext)
        var session = sessionStore.loadSession() ?: run {
            cancel(appContext)
            return
        }
        if (!SupabaseConfig.isConfigured()) return

        // Proactively refresh expired access token so background notifications keep working post-reboot
        if (session.expiresAtMillis <= System.currentTimeMillis() + 60_000L) {
            val refreshed = SupabaseProfileClient().refreshSession(session.refreshToken).getOrNull()
            if (refreshed != null) {
                sessionStore.saveSession(refreshed)
                session = refreshed
            }
        }

        val chatClient = SupabaseChatClient()
        val notifStore = ChatNotificationStore(appContext)
        val snapshot = notifStore.getSnapshot()

        val conversations = chatClient.fetchMyConversations(session.userId, session.accessToken)
            .getOrElse { err ->
                Log.w(TAG, "Chat sync ($reason) failed fetching conversations: ${err.message}")
                return
            }
        if (conversations.isEmpty()) return

        val convIds = conversations.map { it.id }
        val recentMessages = chatClient.fetchRecentMessagesForConversations(convIds, session.accessToken)
            .getOrElse { err ->
                Log.w(TAG, "Chat sync ($reason) failed fetching messages: ${err.message}")
                return
            }

        val byConv = recentMessages.groupBy { it.conversationId }
        val convById = conversations.associateBy { it.id }
        val unreadCounts = mutableMapOf<String, Int>()
        val newlyNotifiedIds = mutableListOf<String>()

        for (conv in conversations) {
            val convMsgs = byConv[conv.id].orEmpty()
            val lastRead = snapshot.lastReadAtByConversation[conv.id] ?: 0L
            val unread = if (ChatForegroundTracker.isViewingConversation(conv.id)) {
                0
            } else {
                ChatRules.computeUnreadCount(
                    messages = convMsgs,
                    currentUserId = session.userId,
                    lastReadAtMillis = lastRead
                )
            }
            if (unread > 0) unreadCounts[conv.id] = unread
        }

        val activeId = if (ChatForegroundTracker.isAppForeground && ChatForegroundTracker.isChatScreenOpen) {
            ChatForegroundTracker.activeConversationId
        } else {
            null
        }
        val toNotify = ChatRules.extractNewMessagesToNotify(
            messages = recentMessages,
            currentUserId = session.userId,
            lastReadAtByConversation = snapshot.lastReadAtByConversation,
            notifiedMessageIds = snapshot.notifiedMessageIds,
            mutedConversationIds = snapshot.mutedConversationIds,
            activeConversationId = activeId
        )

        // Group unseen messages per conversation so bursts produce 1 rich heads-up notification per chat
        val notifyByConv = toNotify.groupBy { it.conversationId }
        for ((convId, msgs) in notifyByConv) {
            val conv = convById[convId] ?: continue
            val latest = msgs.maxByOrNull { it.createdAtMillis } ?: continue
            val preview = ChatRules.messagePreviewText(latest)
            val totalUnread = unreadCounts[convId] ?: msgs.size
            val title = if (conv.type == ConversationType.DIRECT) {
                conv.title
            } else {
                conv.title
            }
            val posted = ChatMessageNotificationHelper.showIncomingMessageNotification(
                context = appContext,
                conversationId = convId,
                title = title,
                body = preview,
                unreadCount = totalUnread,
                timestampMillis = latest.createdAtMillis
            )
            if (posted) {
                newlyNotifiedIds.addAll(msgs.map { it.id })
            }
        }

        notifStore.updateUnreadCounts(unreadCounts, newlyNotifiedIds)
    }
}

class ChatSyncReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action != ChatSyncScheduler.ACTION_CHAT_SYNC) return
        val pendingResult = goAsync()
        CoroutineScope(Dispatchers.IO).launch {
            try {
                ChatSyncScheduler.ensureScheduledAndSync(context, "ALARM_SYNC")
            } finally {
                pendingResult.finish()
            }
        }
    }
}
