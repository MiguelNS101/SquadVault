package com.example.data.remote

import com.google.firebase.Firebase
import com.google.firebase.auth.auth
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withContext
import okhttp3.HttpUrl.Companion.toHttpUrl
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONObject
import java.text.Normalizer
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.TimeUnit

data class SteamLivePlayers(
    val appId: String,
    val matchedTitle: String,
    val playerCount: Int
)

data class ItadPriceSnapshot(
    val priceCents: Int,
    val regularCents: Int,
    val discountPercent: Int,
    val shop: String,
    val timestamp: String? = null,
    val url: String? = null
)

data class ItadPriceHistoryPoint(
    val timestamp: String,
    val priceCents: Int,
    val shop: String,
    val discountPercent: Int
)

data class ItadPriceInsights(
    val gameId: String,
    val currency: String,
    val current: ItadPriceSnapshot?,
    val lowest: ItadPriceSnapshot?,
    val history: List<ItadPriceHistoryPoint>,
    val gameUrl: String? = null
) {
    val isAtHistoricLow: Boolean
        get() = current != null && lowest != null && current.priceCents <= lowest.priceCents
}

data class TimeToBeatInsights(
    val igdbGameId: Long,
    val matchedTitle: String,
    val hastilyHours: Double?,
    val normallyHours: Double?,
    val completelyHours: Double?,
    val count: Int
) {
    val hasAnyTime: Boolean
        get() = hastilyHours != null || normallyHours != null || completelyHours != null
}

data class GameInsights(
    val steamPlayers: SteamLivePlayers? = null,
    val itad: ItadPriceInsights? = null,
    val timeToBeat: TimeToBeatInsights? = null,
    val itadConfigured: Boolean = true,
    val igdbConfigured: Boolean = true
) {
    val hasAnyData: Boolean
        get() = steamPlayers != null || itad != null || (timeToBeat?.hasAnyTime == true)
}

/**
 * Fetches unified real-time game intelligence through the SquadVault Cloudflare Worker:
 *  - Steam Live Players (Valve ISteamUserStats/GetNumberOfCurrentPlayers)
 *  - IsThereAnyDeal API v2 (BRL current best deal, historical low, and 12-month price history)
 *  - IGDB API v4 (game_time_to_beats: story, normal + extras, completionist)
 *
 * Falls back gracefully to direct Valve public live player count if the Worker has not yet
 * been updated with /game/insights, never inventing mock values.
 */
object GameInsightsClient {

    private const val CACHE_TTL_MS = 15 * 60 * 1000L

    private data class CachedEntry(val data: GameInsights, val cachedAtMs: Long)

    private val client: OkHttpClient = OkHttpClient.Builder()
        .connectTimeout(8, TimeUnit.SECONDS)
        .readTimeout(12, TimeUnit.SECONDS)
        .build()

    private val cache = ConcurrentHashMap<String, CachedEntry>()

    suspend fun fetchInsights(
        title: String,
        platform: String? = null,
        steamAppId: String? = null,
        forceRefresh: Boolean = false
    ): Result<GameInsights> = withContext(Dispatchers.IO) {
        val cleanTitle = title.trim()
        if (cleanTitle.length < 2) return@withContext Result.success(GameInsights())

        val platformKey = platform.orEmpty().trim().lowercase()
        val cacheKey = "${normalizeTitle(cleanTitle)}|$platformKey|${steamAppId.orEmpty()}"
        val now = System.currentTimeMillis()
        if (!forceRefresh) {
            cache[cacheKey]?.let { entry ->
                if (now - entry.cachedAtMs < CACHE_TTL_MS) {
                    return@withContext Result.success(entry.data)
                }
            }
        }

        val workerBase = SteamWebApiClient.resolveProxyBaseUrl().toHttpUrlOrNull()
        if (workerBase != null) {
            val workerResult = runCatching {
                fetchFromWorker(workerBase, cleanTitle, platform, steamAppId)
            }.getOrNull()

            if (workerResult != null) {
                storeInCache(cacheKey, workerResult, now)
                return@withContext Result.success(workerResult)
            }
        }

        // Graceful fallback: live Steam player count is a public Valve endpoint (no API key required)
        if (!isConsoleExclusiveHint(platform)) {
            val livePlayers = runCatching {
                fetchDirectSteamLivePlayers(cleanTitle, steamAppId)
            }.getOrNull()
            if (livePlayers != null) {
                val fallback = GameInsights(
                    steamPlayers = livePlayers,
                    itadConfigured = false,
                    igdbConfigured = false
                )
                storeInCache(cacheKey, fallback, now)
                return@withContext Result.success(fallback)
            }
        }

        Result.success(GameInsights(itadConfigured = false, igdbConfigured = false))
    }

    private suspend fun fetchFromWorker(
        workerBase: okhttp3.HttpUrl,
        title: String,
        platform: String?,
        steamAppId: String?
    ): GameInsights? {
        val builder = workerBase.newBuilder()
            .addPathSegments("game/insights")
            .addQueryParameter("title", title)
        if (!platform.isNullOrBlank()) {
            builder.addQueryParameter("platform", platform)
        }
        val cleanAppId = steamAppId?.trim().orEmpty()
        if (cleanAppId.isNotEmpty() && cleanAppId.all(Char::isDigit)) {
            builder.addQueryParameter("appid", cleanAppId)
        }

        val idToken = runCatching {
            Firebase.auth.currentUser?.getIdToken(false)?.await()?.token
        }.getOrNull()

        val reqBuilder = Request.Builder()
            .url(builder.build())
            .header("Accept", "application/json")
            .header("User-Agent", "SquadVaultAndroid/1.0")
            .get()
        if (!idToken.isNullOrBlank()) {
            reqBuilder.header("Authorization", "Bearer $idToken")
        }

        client.newCall(reqBuilder.build()).execute().use { response ->
            if (!response.isSuccessful) return null
            val body = response.body?.string().orEmpty()
            return parseInsightsJson(body)
        }
    }

    private fun fetchDirectSteamLivePlayers(title: String, steamAppId: String?): SteamLivePlayers? {
        var resolvedId = steamAppId?.trim()?.takeIf { it.isNotEmpty() && it.all(Char::isDigit) }
        var matchedTitle = title

        if (resolvedId == null) {
            val searchUrl = "https://store.steampowered.com/api/storesearch/".toHttpUrl().newBuilder()
                .addQueryParameter("term", title)
                .addQueryParameter("l", "brazilian")
                .addQueryParameter("cc", "BR")
                .build()
            val searchReq = Request.Builder()
                .url(searchUrl)
                .header("Accept", "application/json")
                .header("User-Agent", "SquadVaultAndroid/1.0")
                .get()
                .build()
            client.newCall(searchReq).execute().use { res ->
                if (!res.isSuccessful) return null
                val body = res.body?.string().orEmpty()
                val items = JSONObject(body).optJSONArray("items") ?: return null
                val targetNorm = normalizeTitle(title)
                for (i in 0 until items.length()) {
                    val obj = items.optJSONObject(i) ?: continue
                    val name = obj.optString("name", "").trim()
                    val id = obj.optInt("id", -1)
                    if (id > 0 && normalizeTitle(name) == targetNorm) {
                        resolvedId = id.toString()
                        matchedTitle = name
                        break
                    }
                }
            }
        }

        val finalAppId = resolvedId ?: return null
        val url = "https://api.steampowered.com/ISteamUserStats/GetNumberOfCurrentPlayers/v1/".toHttpUrl()
            .newBuilder()
            .addQueryParameter("appid", finalAppId)
            .build()
        val req = Request.Builder()
            .url(url)
            .header("Accept", "application/json")
            .header("User-Agent", "SquadVaultAndroid/1.0")
            .get()
            .build()
        client.newCall(req).execute().use { res ->
            if (!res.isSuccessful) return null
            val body = res.body?.string().orEmpty()
            val respObj = JSONObject(body).optJSONObject("response") ?: return null
            if (respObj.optInt("result", 0) != 1) return null
            val count = respObj.optInt("player_count", -1)
            if (count < 0) return null
            return SteamLivePlayers(
                appId = finalAppId,
                matchedTitle = matchedTitle,
                playerCount = count
            )
        }
    }

    internal fun parseInsightsJson(body: String): GameInsights {
        if (body.isBlank()) return GameInsights()
        val root = JSONObject(body)

        val steamPlayers = root.optJSONObject("steamPlayers")?.let { sp ->
            val appId = sp.optString("appId", "").trim()
            val count = sp.optInt("playerCount", -1)
            if (appId.isNotBlank() && count >= 0) {
                SteamLivePlayers(
                    appId = appId,
                    matchedTitle = sp.optString("matchedTitle", "").trim(),
                    playerCount = count
                )
            } else null
        }

        val itad = root.optJSONObject("itad")?.let { itObj ->
            val gameId = itObj.optString("gameId", "").trim()
            val currency = itObj.optString("currency", "BRL").ifBlank { "BRL" }
            val current = itObj.optJSONObject("current")?.let(::parseItadSnapshot)
            val lowest = itObj.optJSONObject("lowest")?.let(::parseItadSnapshot)
            val histArr = itObj.optJSONArray("history")
            val history = buildList {
                if (histArr != null) {
                    for (i in 0 until histArr.length()) {
                        val pt = histArr.optJSONObject(i) ?: continue
                        val ts = pt.optString("timestamp", "").trim()
                        val cents = pt.optInt("priceCents", -1)
                        if (ts.isNotBlank() && cents >= 0) {
                            add(
                                ItadPriceHistoryPoint(
                                    timestamp = ts,
                                    priceCents = cents,
                                    shop = pt.optString("shop", "Loja PC").ifBlank { "Loja PC" },
                                    discountPercent = pt.optInt("discountPercent", 0).coerceAtLeast(0)
                                )
                            )
                        }
                    }
                }
            }
            val gameUrl = itObj.optString("gameUrl", "").trim().ifBlank { null }
            if (current != null || lowest != null || history.isNotEmpty()) {
                ItadPriceInsights(
                    gameId = gameId,
                    currency = currency,
                    current = current,
                    lowest = lowest,
                    history = history,
                    gameUrl = gameUrl
                )
            } else null
        }

        val timeToBeat = root.optJSONObject("timeToBeat")?.let { ttb ->
            val igdbId = ttb.optLong("igdbGameId", -1L)
            val hastily = ttb.optDoubleOrNull("hastilyHours")
            val normally = ttb.optDoubleOrNull("normallyHours")
            val completely = ttb.optDoubleOrNull("completelyHours")
            if (igdbId > 0L && (hastily != null || normally != null || completely != null)) {
                TimeToBeatInsights(
                    igdbGameId = igdbId,
                    matchedTitle = ttb.optString("matchedTitle", "").trim(),
                    hastilyHours = hastily,
                    normallyHours = normally,
                    completelyHours = completely,
                    count = ttb.optInt("count", 0).coerceAtLeast(0)
                )
            } else null
        }

        val availObj = root.optJSONObject("availability")
        val itadConfigured = availObj?.optBoolean("itadConfigured", true) ?: true
        val igdbConfigured = availObj?.optBoolean("igdbConfigured", true) ?: true

        return GameInsights(
            steamPlayers = steamPlayers,
            itad = itad,
            timeToBeat = timeToBeat,
            itadConfigured = itadConfigured,
            igdbConfigured = igdbConfigured
        )
    }

    private fun parseItadSnapshot(obj: JSONObject): ItadPriceSnapshot? {
        val priceCents = obj.optInt("priceCents", -1)
        if (priceCents < 0) return null
        val regularCents = obj.optInt("regularCents", priceCents).coerceAtLeast(priceCents)
        return ItadPriceSnapshot(
            priceCents = priceCents,
            regularCents = regularCents,
            discountPercent = obj.optInt("discountPercent", 0).coerceIn(0, 99),
            shop = obj.optString("shop", "Loja PC").ifBlank { "Loja PC" },
            timestamp = obj.optString("timestamp", "").trim().ifBlank { null },
            url = obj.optString("url", "").trim().ifBlank { null }
        )
    }

    private fun JSONObject.optDoubleOrNull(key: String): Double? {
        if (!has(key) || isNull(key)) return null
        val v = optDouble(key, Double.NaN)
        return if (v.isFinite() && v > 0.0) v else null
    }

    private fun storeInCache(key: String, data: GameInsights, now: Long) {
        if (cache.size >= 80) cache.clear()
        cache[key] = CachedEntry(data, now)
    }

    internal fun isConsoleExclusiveHint(platform: String?): Boolean {
        val p = platform.orEmpty().trim().lowercase()
        if (p.isBlank() || p == "all" || p == "multiplataforma") return false
        if (p.contains("steam") || p.contains("pc") || p.contains("windows")) return false
        return p.contains("switch") || p.contains("nintendo") ||
            p.contains("playstation") || p.contains("psn") ||
            p.contains("ps4") || p.contains("ps5") || p.contains("xbox")
    }

    private fun normalizeTitle(raw: String): String {
        val nfd = Normalizer.normalize(raw.lowercase().trim(), Normalizer.Form.NFD)
        return nfd.replace(Regex("[^a-z0-9]"), "")
    }
}
