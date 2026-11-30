package com.example.data.remote

import com.example.data.model.DiscordConfig
import com.example.data.model.DiscordTrigger
import com.example.domain.DiscordWebhookEngine
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import java.util.concurrent.TimeUnit

class DiscordWebhookClient(
    private val httpClient: OkHttpClient = OkHttpClient.Builder()
        .connectTimeout(10, TimeUnit.SECONDS)
        .readTimeout(10, TimeUnit.SECONDS)
        .build()
) {
    private val jsonMediaType = "application/json; charset=utf-8".toMediaType()

    suspend fun dispatchIfEnabled(
        config: DiscordConfig,
        familyName: String,
        familyEmoji: String,
        trigger: DiscordTrigger,
        title: String,
        description: String,
        fields: List<Pair<String, String>> = emptyList()
    ): Result<Unit> {
        if (!config.isTriggerEnabled(trigger)) return Result.success(Unit)
        return sendRaw(config.webhookUrl, familyName, familyEmoji, trigger, title, description, fields)
    }

    suspend fun sendTestWebhook(
        webhookUrl: String,
        familyName: String,
        familyEmoji: String
    ): Result<Unit> {
        return sendRaw(
            webhookUrl = webhookUrl,
            familyName = familyName,
            familyEmoji = familyEmoji,
            trigger = DiscordTrigger.CHECK_IN_OUT,
            title = "Conexão Discord ativa!",
            description = "O SquadVault está integrado ao canal desta família.",
            fields = listOf("Status" to "Pronto", "Gatilhos" to "7 configuráveis")
        )
    }

    private suspend fun sendRaw(
        webhookUrl: String,
        familyName: String,
        familyEmoji: String,
        trigger: DiscordTrigger,
        title: String,
        description: String,
        fields: List<Pair<String, String>>
    ): Result<Unit> = withContext(Dispatchers.IO) {
        val url = webhookUrl.trim()
        if (!url.startsWith("https://discord.com/api/webhooks/") &&
            !url.startsWith("https://discordapp.com/api/webhooks/")
        ) {
            return@withContext Result.failure(IllegalArgumentException("URL de Webhook do Discord inválida."))
        }
        try {
            val payload = DiscordWebhookEngine.buildPayloadJson(
                familyName = familyName,
                familyEmoji = familyEmoji,
                trigger = trigger,
                title = title,
                description = description,
                fields = fields
            )
            val request = Request.Builder()
                .url(url)
                .post(payload.toRequestBody(jsonMediaType))
                .build()

            httpClient.newCall(request).execute().use { response ->
                if (response.isSuccessful) {
                    Result.success(Unit)
                } else {
                    Result.failure(IllegalStateException("Discord retornou HTTP ${response.code}"))
                }
            }
        } catch (e: Exception) {
            Result.failure(e)
        }
    }
}
