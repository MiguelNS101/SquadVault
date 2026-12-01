package com.example.notifications

import com.example.data.repository.SquadVaultCoreRepository
import com.example.ui.SquadTab
import com.google.firebase.Firebase
import com.google.firebase.auth.auth
import com.google.firebase.messaging.FirebaseMessagingService
import com.google.firebase.messaging.RemoteMessage
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch

class SquadFirebaseMessagingService : FirebaseMessagingService() {

    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    override fun onNewToken(token: String) {
        super.onNewToken(token)
        if (token.isBlank()) return
        if (Firebase.auth.currentUser == null) return

        serviceScope.launch {
            runCatching {
                SquadVaultCoreRepository(applicationContext).registerFcmToken(token)
            }
        }
    }

    override fun onMessageReceived(message: RemoteMessage) {
        super.onMessageReceived(message)
        val data = message.data
        val title = data["title"]?.takeIf { it.isNotBlank() }
            ?: message.notification?.title?.takeIf { it.isNotBlank() }
            ?: "SquadVault"
        val body = data["body"]?.takeIf { it.isNotBlank() }
            ?: message.notification?.body?.takeIf { it.isNotBlank() }
            ?: return

        val typeRaw = data["type"].orEmpty().uppercase()
        val channelId = when (data["channel_id"]) {
            SquadNotificationHelper.CHANNEL_URGENT -> SquadNotificationHelper.CHANNEL_URGENT
            SquadNotificationHelper.CHANNEL_PROMOS -> SquadNotificationHelper.CHANNEL_PROMOS
            SquadNotificationHelper.CHANNEL_CHAT -> SquadNotificationHelper.CHANNEL_CHAT
            else -> if (typeRaw == "NUDGE" || typeRaw == "TWO_FA_REQUEST" || typeRaw == "TWO_FA_REPLY") {
                SquadNotificationHelper.CHANNEL_URGENT
            } else {
                SquadNotificationHelper.CHANNEL_CHAT
            }
        }

        val openTab = data["open_tab"]?.takeIf { raw ->
            SquadTab.entries.any { it.name.equals(raw, ignoreCase = true) }
        } ?: if (channelId == SquadNotificationHelper.CHANNEL_CHAT) {
            SquadTab.CHAT.name
        } else {
            SquadTab.ACCOUNTS.name
        }

        val notifId = ((data["family_id"].orEmpty() + typeRaw + title).hashCode() and 0x7FFFFFFF)
            .coerceAtLeast(1000)

        serviceScope.launch {
            val prefs = runCatching {
                com.example.data.repository.ThemePreferencesStore(applicationContext)
                    .getNotificationPreferences()
            }.getOrDefault(com.example.data.repository.NotificationPreferences())

            val allowed = when (channelId) {
                SquadNotificationHelper.CHANNEL_URGENT -> prefs.urgentEnabled
                SquadNotificationHelper.CHANNEL_PROMOS -> prefs.promosEnabled
                else -> prefs.chatEnabled
            }
            if (!allowed) return@launch

            SquadNotificationHelper.showNotification(
                context = applicationContext,
                channelId = channelId,
                title = title,
                body = body,
                openTabName = openTab,
                notificationId = notifId,
                highPriority = channelId == SquadNotificationHelper.CHANNEL_URGENT
            )
        }
    }

    override fun onDestroy() {
        super.onDestroy()
        serviceScope.cancel()
    }
}
