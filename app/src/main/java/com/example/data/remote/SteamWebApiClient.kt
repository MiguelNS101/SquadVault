package com.example.data.remote

import com.example.BuildConfig
import com.google.firebase.Firebase
import com.google.firebase.auth.auth
import com.squareup.moshi.Json
import com.squareup.moshi.JsonClass
import com.squareup.moshi.Moshi
import com.squareup.moshi.kotlin.reflect.KotlinJsonAdapterFactory
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withContext
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull
import okhttp3.OkHttpClient
import okhttp3.Request
import java.util.concurrent.TimeUnit

@JsonClass(generateAdapter = true)
data class SteamRecentGameDto(
    @Json(name = "appid") val appId: Long = 0L,
    @Json(name = "name") val name: String = "",
    @Json(name = "playtime_2weeks") val playtimeTwoWeeksMinutes: Int = 0,
    @Json(name = "playtime_forever") val playtimeForeverMinutes: Int = 0
)

@JsonClass(generateAdapter = true)
data class SteamRecentResponseInner(
    @Json(name = "total_count") val totalCount: Int = 0,
    @Json(name = "games") val games: List<SteamRecentGameDto>? = null
)

@JsonClass(generateAdapter = true)
data class SteamRecentResponse(
    @Json(name = "response") val response: SteamRecentResponseInner? = null,
    @Json(name = "error") val error: String? = null
)

class SteamWebApiClient {

    private val okHttp: OkHttpClient by lazy {
        OkHttpClient.Builder()
            .connectTimeout(12, TimeUnit.SECONDS)
            .readTimeout(15, TimeUnit.SECONDS)
            .build()
    }

    private val adapter by lazy {
        val moshi = Moshi.Builder()
            .addLast(KotlinJsonAdapterFactory())
            .build()
        moshi.adapter(SteamRecentResponse::class.java)
    }

    fun resolveProxyBaseUrl(overrideUrl: String? = null): String {
        val buildDefault = BuildConfig.STEAM_PROXY_URL.trim()
            .takeUnless { it.equals("UNCONFIGURED", ignoreCase = true) }
            .orEmpty()
        val candidate = overrideUrl?.trim().orEmpty().ifBlank { buildDefault }
        return candidate.trimEnd('/')
    }

    suspend fun fetchRecentlyPlayed(
        steamId: String,
        proxyBaseUrlOverride: String? = null
    ): Result<List<SteamRecentGameDto>> = withContext(Dispatchers.IO) {
        val cleanSteamId = steamId.trim()
        if (!Regex("^\\d{17}$").matches(cleanSteamId)) {
            return@withContext Result.failure(
                IllegalArgumentException("Informe seu SteamID64 (17 dígitos) em Editar Perfil & Pix antes de sincronizar.")
            )
        }

        val baseUrl = resolveProxyBaseUrl(proxyBaseUrlOverride)
        if (baseUrl.isBlank()) {
            return@withContext Result.failure(
                IllegalStateException("Configure a URL do Cloudflare Worker em Configurações → Conta (ou STEAM_PROXY_URL).")
            )
        }
        if (!baseUrl.startsWith("https://")) {
            return@withContext Result.failure(
                IllegalArgumentException("A URL do Cloudflare Worker precisa começar com https://")
            )
        }

        val parsedBase = baseUrl.toHttpUrlOrNull()
            ?: return@withContext Result.failure(IllegalArgumentException("URL do Cloudflare Worker inválida."))

        val endpointUrl = parsedBase.newBuilder()
            .addPathSegments("steam/recent")
            .addQueryParameter("steamId", cleanSteamId)
            .addQueryParameter("count", "10")
            .build()

        val idToken = try {
            Firebase.auth.currentUser?.getIdToken(false)?.await()?.token
        } catch (_: Exception) {
            null
        }

        val requestBuilder = Request.Builder()
            .url(endpointUrl)
            .get()
            .header("Accept", "application/json")

        if (!idToken.isNullOrBlank()) {
            requestBuilder.header("Authorization", "Bearer $idToken")
        }

        try {
            okHttp.newCall(requestBuilder.build()).execute().use { response ->
                val rawBody = response.body?.string().orEmpty()
                val parsed = if (rawBody.isNotBlank()) runCatching { adapter.fromJson(rawBody) }.getOrNull() else null

                if (!response.isSuccessful) {
                    val serverErr = parsed?.error?.takeIf { it.isNotBlank() }
                        ?: "Erro HTTP ${response.code} ao consultar o proxy da Steam."
                    return@withContext Result.failure(IllegalStateException(serverErr))
                }

                val bodyError = parsed?.error
                if (!bodyError.isNullOrBlank()) {
                    return@withContext Result.failure(IllegalStateException(bodyError))
                }

                val games = parsed?.response?.games.orEmpty()
                    .filter { it.name.isNotBlank() && it.playtimeTwoWeeksMinutes > 0 }
                Result.success(games)
            }
        } catch (e: Exception) {
            Result.failure(e)
        }
    }
}
