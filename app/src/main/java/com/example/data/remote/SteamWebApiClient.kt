package com.example.data.remote

import com.example.BuildConfig
import com.squareup.moshi.Json
import com.squareup.moshi.JsonClass
import com.squareup.moshi.Moshi
import com.squareup.moshi.kotlin.reflect.KotlinJsonAdapterFactory
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import retrofit2.Retrofit
import retrofit2.converter.moshi.MoshiConverterFactory
import retrofit2.http.GET
import retrofit2.http.Query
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
    @Json(name = "response") val response: SteamRecentResponseInner? = null
)

interface SteamWebApiService {
    @GET("IPlayerService/GetRecentlyPlayedGames/v1/")
    suspend fun getRecentlyPlayedGames(
        @Query("key") apiKey: String,
        @Query("steamid") steamId: String,
        @Query("count") count: Int = 10
    ): SteamRecentResponse
}

class SteamWebApiClient {
    private val service: SteamWebApiService by lazy {
        val moshi = Moshi.Builder()
            .addLast(KotlinJsonAdapterFactory())
            .build()
        val okHttp = OkHttpClient.Builder()
            .connectTimeout(12, TimeUnit.SECONDS)
            .readTimeout(12, TimeUnit.SECONDS)
            .build()
        Retrofit.Builder()
            .baseUrl("https://api.steampowered.com/")
            .client(okHttp)
            .addConverterFactory(MoshiConverterFactory.create(moshi))
            .build()
            .create(SteamWebApiService::class.java)
    }

    fun isApiKeyConfigured(): Boolean {
        val key = BuildConfig.STEAM_API_KEY
        return key.isNotBlank() && key != "MY_STEAM_API_KEY"
    }

    suspend fun fetchRecentlyPlayed(steamId: String): Result<List<SteamRecentGameDto>> = withContext(Dispatchers.IO) {
        val cleanSteamId = steamId.trim()
        if (cleanSteamId.isBlank()) {
            return@withContext Result.failure(
                IllegalArgumentException("Configure seu SteamID64 em Editar Perfil & Pix antes de sincronizar.")
            )
        }
        val apiKey = BuildConfig.STEAM_API_KEY
        if (!isApiKeyConfigured()) {
            return@withContext Result.failure(
                IllegalStateException("Configure STEAM_API_KEY no painel Secrets do AI Studio para ativar o sync automático da Steam.")
            )
        }
        try {
            val res = service.getRecentlyPlayedGames(apiKey = apiKey, steamId = cleanSteamId)
            val games = res.response?.games.orEmpty().filter { it.name.isNotBlank() && it.playtimeTwoWeeksMinutes > 0 }
            Result.success(games)
        } catch (e: Exception) {
            Result.failure(e)
        }
    }
}
