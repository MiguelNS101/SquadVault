package com.example.notifications

import com.example.data.remote.SteamWebApiClient
import com.example.ui.SquadTab
import com.google.firebase.Firebase
import com.google.firebase.auth.auth
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withContext
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONObject
import java.util.concurrent.TimeUnit

enum class PushNotifyType(
    val wireValue: String,
    val defaultChannel: String,
    val defaultTab: SquadTab
) {
    CHAT("CHAT", SquadNotificationHelper.CHANNEL_CHAT, SquadTab.CHAT),
    NUDGE("NUDGE", SquadNotificationHelper.CHANNEL_URGENT, SquadTab.ACCOUNTS),
    TWO_FA_REQUEST("TWO_FA_REQUEST", SquadNotificationHelper.CHANNEL_URGENT, SquadTab.ACCOUNTS),
    TWO_FA_REPLY("TWO_FA_REPLY", SquadNotificationHelper.CHANNEL_URGENT, SquadTab.ACCOUNTS)
}

/**
 * Authenticated zero-trust client that asks the SquadVault Cloudflare Worker (`POST /notify`)
 * to verify family membership server-side and dispatch FCM HTTP v1 push notifications.
 */
class PushNotifyClient {

    private val client: OkHttpClient by lazy {
        OkHttpClient.Builder()
            .connectTimeout(8, TimeUnit.SECONDS)
            .readTimeout(10, TimeUnit.SECONDS)
            .build()
    }

    internal fun buildPayloadJson(
        type: PushNotifyType,
        familyId: String,
        title: String,
        body: String,
        targetUid: String? = null,
        openTab: SquadTab = type.defaultTab
    ): JSONObject {
        val cleanTitle = title.replace(Regex("[\\u0000-\\u001F]"), " ").trim().take(100)
        val cleanBody = body.replace(Regex("[\\u0000-\\u001F]"), " ").trim().take(240)
        return JSONObject().apply {
            put("type", type.wireValue)
            put("familyId", familyId.trim())
            if (!targetUid.isNullOrBlank()) {
                put("targetUid", targetUid.trim())
            }
            put("title", cleanTitle)
            put("body", cleanBody)
            put("openTab", openTab.name)
        }
    }

    /**
     * Fire-and-forget safe push trigger. Silently returns false if push is not yet configured
     * on the Worker or if the network is unavailable.
     */
    suspend fun sendNotification(
        type: PushNotifyType,
        familyId: String,
        title: String,
        body: String,
        targetUid: String? = null,
        openTab: SquadTab = type.defaultTab
    ): Boolean = withContext(Dispatchers.IO) {
        if (familyId.isBlank() || title.isBlank() || body.isBlank()) return@withContext false

        val parsedBase = SteamWebApiClient.resolveProxyBaseUrl().toHttpUrlOrNull()
            ?: return@withContext false

        val idToken = runCatching {
            Firebase.auth.currentUser?.getIdToken(false)?.await()?.token
        }.getOrNull()
        if (idToken.isNullOrBlank()) return@withContext false

        val payload = buildPayloadJson(
            type = type,
            familyId = familyId,
            title = title,
            body = body,
            targetUid = targetUid,
            openTab = openTab
        )

        val endpoint = parsedBase.newBuilder()
            .addPathSegment("notify")
            .build()

        val request = Request.Builder()
            .url(endpoint)
            .header("Authorization", "Bearer $idToken")
            .header("Accept", "application/json")
            .post(payload.toString().toRequestBody(JSON_MEDIA_TYPE))
            .build()

        runCatching {
            client.newCall(request).execute().use { response ->
                response.isSuccessful
            }
        }.getOrDefault(false)
    }

    companion object {
        private val JSON_MEDIA_TYPE = "application/json; charset=utf-8".toMediaType()
    }
}
