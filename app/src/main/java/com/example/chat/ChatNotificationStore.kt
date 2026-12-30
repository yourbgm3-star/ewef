package com.example.chat

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.core.stringSetPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import org.json.JSONObject

private val Context.chatNotifDataStore: DataStore<Preferences> by preferencesDataStore(name = "eme_chat_notif_store")

data class ChatNotifSnapshot(
    val unreadByConversation: Map<String, Int> = emptyMap(),
    val lastReadAtByConversation: Map<String, Long> = emptyMap(),
    val mutedConversationIds: Set<String> = emptySet(),
    val notifiedMessageIds: Set<String> = emptySet()
) {
    val totalUnreadCount: Int
        get() = unreadByConversation.values.sum().coerceAtLeast(0)
}

/**
 * Durable DataStore persistence for incoming message unread counts, read watermarks,
 * muted conversations, and already-notified message IDs. Survives app kill and phone reboot.
 */
class ChatNotificationStore(private val context: Context) {

    private object Keys {
        val UNREAD_JSON = stringPreferencesKey("unread_by_conv_json")
        val LAST_READ_JSON = stringPreferencesKey("last_read_by_conv_json")
        val MUTED_IDS = stringSetPreferencesKey("muted_conv_ids")
        val NOTIFIED_MSG_IDS = stringSetPreferencesKey("notified_msg_ids")
    }

    val snapshotFlow: Flow<ChatNotifSnapshot> = context.chatNotifDataStore.data.map { prefs ->
        ChatNotifSnapshot(
            unreadByConversation = decodeIntMap(prefs[Keys.UNREAD_JSON]),
            lastReadAtByConversation = decodeLongMap(prefs[Keys.LAST_READ_JSON]),
            mutedConversationIds = prefs[Keys.MUTED_IDS].orEmpty(),
            notifiedMessageIds = prefs[Keys.NOTIFIED_MSG_IDS].orEmpty()
        )
    }

    suspend fun getSnapshot(): ChatNotifSnapshot = snapshotFlow.first()

    suspend fun markConversationRead(conversationId: String, readAtMillis: Long) {
        if (conversationId.isBlank()) return
        context.chatNotifDataStore.edit { prefs ->
            val unread = decodeIntMap(prefs[Keys.UNREAD_JSON]).toMutableMap()
            unread[conversationId] = 0
            prefs[Keys.UNREAD_JSON] = encodeIntMap(unread)

            val lastRead = decodeLongMap(prefs[Keys.LAST_READ_JSON]).toMutableMap()
            val current = lastRead[conversationId] ?: 0L
            lastRead[conversationId] = maxOf(current, readAtMillis)
            prefs[Keys.LAST_READ_JSON] = encodeLongMap(lastRead)
        }
    }

    suspend fun updateUnreadCounts(
        unreadCounts: Map<String, Int>,
        newlyNotifiedIds: Collection<String> = emptyList()
    ) {
        context.chatNotifDataStore.edit { prefs ->
            prefs[Keys.UNREAD_JSON] = encodeIntMap(unreadCounts)
            if (newlyNotifiedIds.isNotEmpty()) {
                val combined = (prefs[Keys.NOTIFIED_MSG_IDS].orEmpty().toList() + newlyNotifiedIds)
                    .distinct()
                    .takeLast(MAX_NOTIFIED_IDS)
                    .toSet()
                prefs[Keys.NOTIFIED_MSG_IDS] = combined
            }
        }
    }

    suspend fun addNotifiedMessageIds(ids: Collection<String>) {
        if (ids.isEmpty()) return
        context.chatNotifDataStore.edit { prefs ->
            val combined = (prefs[Keys.NOTIFIED_MSG_IDS].orEmpty().toList() + ids)
                .distinct()
                .takeLast(MAX_NOTIFIED_IDS)
                .toSet()
            prefs[Keys.NOTIFIED_MSG_IDS] = combined
        }
    }

    suspend fun setMuted(conversationId: String, muted: Boolean) {
        if (conversationId.isBlank()) return
        context.chatNotifDataStore.edit { prefs ->
            val current = prefs[Keys.MUTED_IDS].orEmpty().toMutableSet()
            if (muted) current.add(conversationId) else current.remove(conversationId)
            prefs[Keys.MUTED_IDS] = current
        }
    }

    suspend fun clearAll() {
        context.chatNotifDataStore.edit { prefs ->
            prefs.remove(Keys.UNREAD_JSON)
            prefs.remove(Keys.LAST_READ_JSON)
            prefs.remove(Keys.MUTED_IDS)
            prefs.remove(Keys.NOTIFIED_MSG_IDS)
        }
    }

    private fun decodeIntMap(raw: String?): Map<String, Int> {
        if (raw.isNullOrBlank()) return emptyMap()
        return runCatching {
            val obj = JSONObject(raw)
            val result = mutableMapOf<String, Int>()
            val keys = obj.keys()
            while (keys.hasNext()) {
                val k = keys.next()
                result[k] = obj.optInt(k, 0).coerceAtLeast(0)
            }
            result
        }.getOrDefault(emptyMap())
    }

    private fun encodeIntMap(map: Map<String, Int>): String {
        val obj = JSONObject()
        map.forEach { (k, v) -> if (v > 0) obj.put(k, v) }
        return obj.toString()
    }

    private fun decodeLongMap(raw: String?): Map<String, Long> {
        if (raw.isNullOrBlank()) return emptyMap()
        return runCatching {
            val obj = JSONObject(raw)
            val result = mutableMapOf<String, Long>()
            val keys = obj.keys()
            while (keys.hasNext()) {
                val k = keys.next()
                result[k] = obj.optLong(k, 0L).coerceAtLeast(0L)
            }
            result
        }.getOrDefault(emptyMap())
    }

    private fun encodeLongMap(map: Map<String, Long>): String {
        val obj = JSONObject()
        map.forEach { (k, v) -> obj.put(k, v) }
        return obj.toString()
    }

    companion object {
        private const val MAX_NOTIFIED_IDS = 250
    }
}
