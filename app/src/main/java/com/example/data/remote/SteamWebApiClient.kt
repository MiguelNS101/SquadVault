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

@JsonClass(generateAdapter = true)
data class SteamOwnedGameDto(
    @Json(name = "appid") val appId: Long = 0L,
    @Json(name = "name") val name: String = "",
    @Json(name = "playtime_forever") val playtimeForeverMinutes: Int = 0,
    @Json(name = "cover_url") val coverUrl: String? = null
) {
    fun resolvedCoverUrl(): String =
        coverUrl?.takeIf { it.isNotBlank() }
            ?: "https://shared.fastly.steamstatic.com/store_item_assets/steam/apps/$appId/header.jpg"
}

@JsonClass(generateAdapter = true)
data class SteamOwnedResponse(
    @Json(name = "total_count") val totalCount: Int = 0,
    @Json(name = "games") val games: List<SteamOwnedGameDto>? = null,
    @Json(name = "error") val error: String? = null
)

class SteamWebApiClient {

    companion object {
        private const val DEFAULT_STEAM_PROXY_URL = "https://squadvault-steam-proxy.ntdarkzz.workers.dev"

        fun resolveProxyBaseUrl(): String {
            val fromBuild = BuildConfig.STEAM_PROXY_URL.trim()
                .takeUnless { it.isBlank() || it.equals("UNCONFIGURED", ignoreCase = true) }
            return (fromBuild ?: DEFAULT_STEAM_PROXY_URL).trimEnd('/')
        }
    }

    private val okHttp: OkHttpClient by lazy {
        OkHttpClient.Builder()
            .connectTimeout(12, TimeUnit.SECONDS)
            .readTimeout(20, TimeUnit.SECONDS)
            .build()
    }

    private val moshi: Moshi by lazy {
        Moshi.Builder()
            .addLast(KotlinJsonAdapterFactory())
            .build()
    }

    private val adapter by lazy { moshi.adapter(SteamRecentResponse::class.java) }
    private val ownedAdapter by lazy { moshi.adapter(SteamOwnedResponse::class.java) }

    private fun resolveProxyBaseUrl(): String = SteamWebApiClient.resolveProxyBaseUrl()

    suspend fun fetchRecentlyPlayed(steamId: String): Result<List<SteamRecentGameDto>> = withContext(Dispatchers.IO) {
        val cleanSteamId = steamId.trim()
        if (!Regex("^\\d{17}$").matches(cleanSteamId)) {
            return@withContext Result.failure(
                IllegalArgumentException("Informe seu SteamID64 (17 dígitos) em Configurações antes de sincronizar.")
            )
        }

        val parsedBase = resolveProxyBaseUrl().toHttpUrlOrNull()
            ?: return@withContext Result.failure(IllegalStateException("Serviço de sincronização Steam indisponível."))

        val endpointUrl = parsedBase.newBuilder()
            .addPathSegments("steam/recent")
            .addQueryParameter("steamId", cleanSteamId)
            .addQueryParameter("count", "25")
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
                        ?: "Erro HTTP ${response.code} ao sincronizar com a Steam."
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

    suspend fun fetchOwnedGames(steamId: String): Result<List<SteamOwnedGameDto>> = withContext(Dispatchers.IO) {
        val cleanSteamId = steamId.trim()
        if (!Regex("^\\d{17}$").matches(cleanSteamId)) {
            return@withContext Result.failure(
                IllegalArgumentException("Informe um SteamID64 válido (17 dígitos) para importar sua biblioteca.")
            )
        }

        val parsedBase = resolveProxyBaseUrl().toHttpUrlOrNull()
            ?: return@withContext Result.failure(IllegalStateException("Serviço Steam indisponível."))

        val endpointUrl = parsedBase.newBuilder()
            .addPathSegments("steam/owned")
            .addQueryParameter("steamId", cleanSteamId)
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
                val parsed = if (rawBody.isNotBlank()) runCatching { ownedAdapter.fromJson(rawBody) }.getOrNull() else null

                if (!response.isSuccessful) {
                    val serverErr = when (response.code) {
                        404 -> "Rota /steam/owned ainda não publicada no Cloudflare Worker. Atualize o worker.js na Cloudflare."
                        else -> parsed?.error?.takeIf { it.isNotBlank() }
                            ?: "Erro HTTP ${response.code} ao buscar biblioteca Steam."
                    }
                    return@withContext Result.failure(IllegalStateException(serverErr))
                }

                val bodyError = parsed?.error
                if (!bodyError.isNullOrBlank()) {
                    return@withContext Result.failure(IllegalStateException(bodyError))
                }

                val games = parsed?.games.orEmpty().filter { it.appId > 0L && it.name.isNotBlank() }
                Result.success(games)
            }
        } catch (e: Exception) {
            Result.failure(e)
        }
    }
}
