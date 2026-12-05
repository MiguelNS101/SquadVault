package com.example.data.remote

import com.google.firebase.Firebase
import com.google.firebase.auth.auth
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withContext
import okhttp3.HttpUrl.Companion.toHttpUrl
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONObject
import java.net.URLEncoder
import java.text.Normalizer
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.TimeUnit
import kotlin.math.roundToInt

enum class GameSearchSource(val label: String, val platformName: String) {
    ALL("Todas", "Multiplataforma"),
    STEAM("Steam", "Steam"),
    NINTENDO("Switch", "Nintendo Switch"),
    XBOX("Xbox", "Xbox"),
    PLAYSTATION("PSN", "PlayStation")
}

data class GameSearchResult(
    val appId: String,
    val title: String,
    val coverUrl: String,
    val thumbnailUrl: String,
    val priceCentsBrl: Int?,
    val originalPriceCentsBrl: Int?,
    val platforms: List<String>,
    val sourcePlatform: String = "Steam",
    val discountPercent: Int = 0,
    val prefilledGenres: List<String> = emptyList(),
    val prefilledYear: Int? = null,
    val prefilledCoop: Boolean = false,
    val prefilledHours: Int? = null,
    val prefilledMaxCoopPlayers: Int? = null,
    val steamAppId: String? = null
)

data class GameDetailsMetadata(
    val releaseYear: Int?,
    val genres: List<String>,
    val coop: Boolean,
    val coverUrl: String?
)

data class SteamPromoQuote(
    val appId: String,
    val matchedTitle: String,
    val finalPriceCents: Int,
    val originalPriceCents: Int,
    val discountPercent: Int,
    val coverUrl: String
) {
    val isOnSale: Boolean get() = discountPercent > 0 && originalPriceCents > finalPriceCents
}

/**
 * Multi-platform zero-API-key game search & Steam BR promo radar.
 * Queries public endpoints in parallel across Steam Store BR, Nintendo eShop, Xbox DisplayCatalog,
 * and PlayStation Store with graceful per-store fallback so users can find PC & console games alike.
 */
object GameDatabaseClient {

    private val client: OkHttpClient = OkHttpClient.Builder()
        .connectTimeout(6, TimeUnit.SECONDS)
        .readTimeout(8, TimeUnit.SECONDS)
        .build()

    // In-memory cache for Steam promo checks during the app session
    private val promoCache = ConcurrentHashMap<String, SteamPromoQuote>()

    // In-memory search cache to avoid repeating identical Worker/IGDB calls during a session
    private val searchCache = ConcurrentHashMap<String, List<GameSearchResult>>()

    fun steamHeaderUrl(appId: String): String =
        "https://shared.fastly.steamstatic.com/store_item_assets/steam/apps/$appId/header.jpg"

    suspend fun searchGames(
        query: String,
        source: GameSearchSource = GameSearchSource.ALL
    ): Result<List<GameSearchResult>> = withContext(Dispatchers.IO) {
        val trimmed = query.trim()
        if (trimmed.length < 2) return@withContext Result.success(emptyList())

        val cacheKey = "${source.name}:${normalizeTitle(trimmed)}"
        searchCache[cacheKey]?.let { cached ->
            if (cached.isNotEmpty()) return@withContext Result.success(cached)
        }

        try {
            val combined = coroutineScope {
                val igdbDeferred = async { runCatching { searchIgdbViaWorker(trimmed, source) }.getOrDefault(emptyList()) }
                val steamDeferred = if (source == GameSearchSource.ALL || source == GameSearchSource.STEAM) {
                    async { runCatching { searchSteam(trimmed) }.getOrDefault(emptyList()) }
                } else null

                val igdbResults = igdbDeferred.await()
                val steamResults = steamDeferred?.await().orEmpty()

                if (igdbResults.isNotEmpty()) {
                    // IGDB via Cloudflare Worker succeeded — enrich matching PC/Steam items with live Steam BRL pricing & discounts
                    val enriched = enrichWithSteamPrices(igdbResults, steamResults)
                    if (source == GameSearchSource.STEAM && steamResults.isNotEmpty()) {
                        interleaveAndDeduplicate(listOf(enriched, steamResults), limit = 10)
                    } else {
                        enriched.take(10)
                    }
                } else {
                    // Graceful automatic fallback to direct public store endpoints if Worker/IGDB isn't reachable
                    val fallbackBuckets = when (source) {
                        GameSearchSource.ALL -> listOf(
                            async { steamResults },
                            async { runCatching { searchNintendoEshop(trimmed) }.getOrDefault(emptyList()) },
                            async { runCatching { searchXboxCatalog(trimmed) }.getOrDefault(emptyList()) },
                            async { runCatching { searchPlayStationStore(trimmed) }.getOrDefault(emptyList()) }
                        ).awaitAll()
                        GameSearchSource.STEAM -> listOf(steamResults)
                        GameSearchSource.NINTENDO -> listOf(runCatching { searchNintendoEshop(trimmed) }.getOrDefault(emptyList()))
                        GameSearchSource.XBOX -> listOf(runCatching { searchXboxCatalog(trimmed) }.getOrDefault(emptyList()))
                        GameSearchSource.PLAYSTATION -> listOf(runCatching { searchPlayStationStore(trimmed) }.getOrDefault(emptyList()))
                    }
                    interleaveAndDeduplicate(fallbackBuckets, limit = 10)
                }
            }

            if (combined.isNotEmpty()) {
                if (searchCache.size >= 120) searchCache.clear()
                searchCache[cacheKey] = combined
            }
            Result.success(combined)
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    suspend fun fetchGameDetails(appId: String): GameDetailsMetadata? = withContext(Dispatchers.IO) {
        val cleanId = appId.trim()
        // Only Steam numeric app IDs support Steam appdetails enrichment
        if (cleanId.isBlank() || cleanId.any { !it.isDigit() }) return@withContext null
        try {
            val url = "https://store.steampowered.com/api/appdetails".toHttpUrl().newBuilder()
                .addQueryParameter("appids", cleanId)
                .addQueryParameter("l", "brazilian")
                .addQueryParameter("cc", "BR")
                .build()

            val request = Request.Builder()
                .url(url)
                .header("Accept", "application/json")
                .header("User-Agent", "SquadVaultAndroid/1.0")
                .get()
                .build()

            client.newCall(request).execute().use { response ->
                if (!response.isSuccessful) return@withContext null
                val body = response.body?.string().orEmpty()
                parseAppDetailsJson(cleanId, body)
            }
        } catch (_: Exception) {
            null
        }
    }

    /**
     * Checks live Steam BR store pricing & active discount percentage for a wishlist game title.
     */
    suspend fun checkSteamPromoByTitle(
        title: String,
        forceRefresh: Boolean = false
    ): SteamPromoQuote? = withContext(Dispatchers.IO) {
        val normKey = normalizeTitle(title)
        if (normKey.length < 2) return@withContext null
        if (!forceRefresh) {
            promoCache[normKey]?.let { return@withContext it }
        }
        val results = runCatching { searchSteam(title.trim()) }.getOrDefault(emptyList())
        val matched = matchBestSteamPromo(title, results) ?: return@withContext null
        promoCache[normKey] = matched
        matched
    }

    suspend fun checkSteamPromosBatch(
        titlesById: Map<String, String>,
        forceRefresh: Boolean = false
    ): Map<String, SteamPromoQuote> = withContext(Dispatchers.IO) {
        if (titlesById.isEmpty()) return@withContext emptyMap()
        coroutineScope {
            titlesById.entries.take(12).map { (id, title) ->
                async {
                    val quote = checkSteamPromoByTitle(title, forceRefresh = forceRefresh)
                    if (quote != null) id to quote else null
                }
            }.awaitAll().filterNotNull().toMap()
        }
    }

    private suspend fun searchIgdbViaWorker(
        query: String,
        source: GameSearchSource
    ): List<GameSearchResult> {
        val baseUrl = SteamWebApiClient.resolveProxyBaseUrl().toHttpUrlOrNull() ?: return emptyList()
        val platformParam = when (source) {
            GameSearchSource.ALL -> "all"
            GameSearchSource.STEAM -> "pc"
            GameSearchSource.NINTENDO -> "switch"
            GameSearchSource.XBOX -> "xbox"
            GameSearchSource.PLAYSTATION -> "playstation"
        }
        val endpoint = baseUrl.newBuilder()
            .addPathSegments("igdb/search")
            .addQueryParameter("q", query)
            .addQueryParameter("platform", platformParam)
            .addQueryParameter("pageSize", "8")
            .build()

        val idToken = runCatching {
            Firebase.auth.currentUser?.getIdToken(false)?.await()?.token
        }.getOrNull()

        val reqBuilder = Request.Builder()
            .url(endpoint)
            .header("Accept", "application/json")
            .header("User-Agent", "SquadVaultAndroid/1.0")
            .get()
        if (!idToken.isNullOrBlank()) {
            reqBuilder.header("Authorization", "Bearer $idToken")
        }

        client.newCall(reqBuilder.build()).execute().use { response ->
            if (!response.isSuccessful) return emptyList()
            return parseIgdbWorkerSearchJson(response.body?.string().orEmpty(), source)
        }
    }

    internal fun enrichWithSteamPrices(
        igdbResults: List<GameSearchResult>,
        steamResults: List<GameSearchResult>
    ): List<GameSearchResult> {
        if (steamResults.isEmpty()) return igdbResults
        val steamByNorm = steamResults.associateBy { normalizeTitle(it.title) }
        return igdbResults.map { item ->
            val onSteam = item.platforms.any { it.equals("Steam", ignoreCase = true) || it.equals("PC", ignoreCase = true) }
            val match = if (onSteam) steamByNorm[normalizeTitle(item.title)] else null
            if (match != null) {
                val numericSteamId = match.appId.takeIf { it.isNotBlank() && it.all(Char::isDigit) }
                item.copy(
                    coverUrl = item.coverUrl.ifBlank { match.coverUrl },
                    thumbnailUrl = item.thumbnailUrl.ifBlank { match.thumbnailUrl },
                    priceCentsBrl = match.priceCentsBrl ?: item.priceCentsBrl,
                    originalPriceCentsBrl = match.originalPriceCentsBrl ?: item.originalPriceCentsBrl,
                    discountPercent = if (match.priceCentsBrl != null) match.discountPercent else item.discountPercent,
                    steamAppId = numericSteamId ?: item.steamAppId
                )
            } else {
                item
            }
        }
    }

    internal fun parseIgdbWorkerSearchJson(
        body: String,
        requestedSource: GameSearchSource = GameSearchSource.ALL
    ): List<GameSearchResult> {
        if (body.isBlank()) return emptyList()
        val root = JSONObject(body)
        val arr = root.optJSONArray("results") ?: return emptyList()
        val out = mutableListOf<GameSearchResult>()
        for (i in 0 until arr.length()) {
            val obj = arr.optJSONObject(i) ?: continue
            val id = obj.optInt("id", -1)
            val name = obj.optString("name", "").trim()
            if (id <= 0 || name.isBlank()) continue

            val cover = normalizeHttpsUrl(
                obj.optString("cover_url", "").ifBlank { obj.optString("background_image", "") }
            )
            val thumb = normalizeHttpsUrl(
                obj.optString("thumbnail_url", "").ifBlank { cover }
            )
            val released = obj.optString("released", "")
            val year = Regex("(19|20)\\d{2}").find(released)?.value?.toIntOrNull()
            val coop = obj.optBoolean("coop", false)
            val maxCoopPlayers = obj.optInt("max_coop_players", -1).takeIf { it > 1 }
            val playtime = obj.optInt("playtime", 0).takeIf { it > 0 }

            val genresArr = obj.optJSONArray("genres")
            val genres = buildList {
                if (genresArr != null) {
                    for (g in 0 until genresArr.length()) {
                        val raw = genresArr.optString(g, "").trim()
                        if (raw.isNotBlank()) add(raw)
                    }
                }
            }.take(4)

            val rawPlatforms = obj.optJSONArray("parent_platforms")
            val mappedPlatforms = buildList {
                if (rawPlatforms != null) {
                    for (p in 0 until rawPlatforms.length()) {
                        when (rawPlatforms.optString(p, "").lowercase()) {
                            "pc" -> add("Steam")
                            "playstation" -> add("PlayStation")
                            "xbox" -> add("Xbox")
                            "nintendo" -> add("Nintendo Switch")
                        }
                    }
                }
            }.distinct()

            val primaryPlatform = when (requestedSource) {
                GameSearchSource.STEAM -> "Steam"
                GameSearchSource.NINTENDO -> "Nintendo Switch"
                GameSearchSource.XBOX -> "Xbox"
                GameSearchSource.PLAYSTATION -> "PlayStation"
                GameSearchSource.ALL -> mappedPlatforms.firstOrNull() ?: "Multiplataforma"
            }

            out.add(
                GameSearchResult(
                    appId = "igdb_$id",
                    title = name,
                    coverUrl = cover,
                    thumbnailUrl = thumb,
                    priceCentsBrl = null,
                    originalPriceCentsBrl = null,
                    platforms = mappedPlatforms.ifEmpty { listOf(primaryPlatform) },
                    sourcePlatform = primaryPlatform,
                    discountPercent = 0,
                    prefilledGenres = genres,
                    prefilledYear = year,
                    prefilledCoop = coop,
                    prefilledHours = playtime,
                    prefilledMaxCoopPlayers = maxCoopPlayers
                )
            )
        }
        return out.take(10)
    }

    private fun searchSteam(query: String): List<GameSearchResult> {
        val url = "https://store.steampowered.com/api/storesearch/".toHttpUrl().newBuilder()
            .addQueryParameter("term", query)
            .addQueryParameter("l", "brazilian")
            .addQueryParameter("cc", "BR")
            .build()
        val request = Request.Builder()
            .url(url)
            .header("Accept", "application/json")
            .header("User-Agent", "SquadVaultAndroid/1.0")
            .get()
            .build()
        client.newCall(request).execute().use { response ->
            if (!response.isSuccessful) return emptyList()
            return parseStoreSearchJson(response.body?.string().orEmpty())
        }
    }

    private fun searchNintendoEshop(query: String): List<GameSearchResult> {
        val url = "https://search.nintendo-europe.com/pt/select".toHttpUrl().newBuilder()
            .addQueryParameter("q", query)
            .addQueryParameter("fq", "type:GAME")
            .addQueryParameter("rows", "6")
            .addQueryParameter("wt", "json")
            .build()
        val request = Request.Builder()
            .url(url)
            .header("Accept", "application/json")
            .header("User-Agent", "SquadVaultAndroid/1.0")
            .get()
            .build()
        client.newCall(request).execute().use { response ->
            if (!response.isSuccessful) return emptyList()
            return parseNintendoSearchJson(response.body?.string().orEmpty())
        }
    }

    private fun searchXboxCatalog(query: String): List<GameSearchResult> {
        val url = "https://displaycatalog.mp.microsoft.com/v7.0/products/query".toHttpUrl().newBuilder()
            .addQueryParameter("q", query)
            .addQueryParameter("market", "BR")
            .addQueryParameter("languages", "pt-BR")
            .addQueryParameter("productTypes", "Game")
            .build()
        val request = Request.Builder()
            .url(url)
            .header("Accept", "application/json")
            .header("User-Agent", "SquadVaultAndroid/1.0")
            .get()
            .build()
        client.newCall(request).execute().use { response ->
            if (!response.isSuccessful) return emptyList()
            return parseXboxSearchJson(response.body?.string().orEmpty())
        }
    }

    private fun searchPlayStationStore(query: String): List<GameSearchResult> {
        val encoded = URLEncoder.encode(query, "UTF-8").replace("+", "%20")
        val url = "https://store.playstation.com/store/api/chihiro/00_09_000/tumbler/br/pt/99/$encoded?suggested_size=6&mode=game"
        val request = Request.Builder()
            .url(url)
            .header("Accept", "application/json")
            .header("User-Agent", "SquadVaultAndroid/1.0")
            .get()
            .build()
        client.newCall(request).execute().use { response ->
            if (!response.isSuccessful) return emptyList()
            return parsePlayStationSearchJson(response.body?.string().orEmpty())
        }
    }

    internal fun interleaveAndDeduplicate(
        buckets: List<List<GameSearchResult>>,
        limit: Int
    ): List<GameSearchResult> {
        val out = mutableListOf<GameSearchResult>()
        val seenKeys = mutableSetOf<String>()
        val maxLen = buckets.maxOfOrNull { it.size } ?: 0
        for (idx in 0 until maxLen) {
            for (bucket in buckets) {
                if (idx >= bucket.size) continue
                val item = bucket[idx]
                val dedupKey = "${normalizeTitle(item.title)}|${item.sourcePlatform}"
                if (seenKeys.add(dedupKey)) {
                    out.add(item)
                    if (out.size >= limit) return out
                }
            }
        }
        return out
    }

    internal fun matchBestSteamPromo(
        requestedTitle: String,
        candidates: List<GameSearchResult>
    ): SteamPromoQuote? {
        if (candidates.isEmpty()) return null
        val targetNorm = normalizeTitle(requestedTitle)
        if (targetNorm.length < 2) return null
        // Strict exact normalized title match so console exclusives or DLCs never match unrelated Steam games
        val best = candidates.firstOrNull { normalizeTitle(it.title) == targetNorm } ?: return null

        val finalPrice = best.priceCentsBrl ?: return null
        val originalPrice = (best.originalPriceCentsBrl ?: finalPrice).coerceAtLeast(finalPrice)
        val discount = if (originalPrice > finalPrice && originalPrice > 0) {
            (((originalPrice - finalPrice) * 100.0) / originalPrice).roundToInt().coerceIn(1, 99)
        } else {
            best.discountPercent
        }
        return SteamPromoQuote(
            appId = best.appId,
            matchedTitle = best.title,
            finalPriceCents = finalPrice,
            originalPriceCents = originalPrice,
            discountPercent = discount,
            coverUrl = best.coverUrl
        )
    }

    internal fun parseStoreSearchJson(body: String): List<GameSearchResult> {
        if (body.isBlank()) return emptyList()
        val root = JSONObject(body)
        val items = root.optJSONArray("items") ?: return emptyList()
        val results = mutableListOf<GameSearchResult>()
        for (i in 0 until items.length()) {
            val obj = items.optJSONObject(i) ?: continue
            val id = obj.optInt("id", -1)
            val name = obj.optString("name", "").trim()
            if (id <= 0 || name.isBlank()) continue
            val idStr = id.toString()
            val tiny = obj.optString("tiny_image", "").trim()
            val header = steamHeaderUrl(idStr)

            val priceObj = obj.optJSONObject("price")
            val currency = priceObj?.optString("currency", "").orEmpty()
            val finalPrice = if (priceObj != null && currency.equals("BRL", ignoreCase = true)) {
                priceObj.optInt("final", -1).takeIf { it >= 0 }
            } else null
            val initialPrice = if (priceObj != null && currency.equals("BRL", ignoreCase = true)) {
                priceObj.optInt("initial", -1).takeIf { it >= 0 }
            } else null
            val discount = if (finalPrice != null && initialPrice != null && initialPrice > finalPrice && initialPrice > 0) {
                (((initialPrice - finalPrice) * 100.0) / initialPrice).roundToInt().coerceIn(1, 99)
            } else 0

            val platformsObj = obj.optJSONObject("platforms")
            val platforms = buildList {
                if (platformsObj?.optBoolean("windows", false) == true) add("PC")
                if (platformsObj?.optBoolean("mac", false) == true) add("Mac")
                if (platformsObj?.optBoolean("linux", false) == true) add("Linux")
            }.ifEmpty { listOf("PC") }

            results.add(
                GameSearchResult(
                    appId = idStr,
                    title = name,
                    coverUrl = header,
                    thumbnailUrl = tiny.ifBlank { header },
                    priceCentsBrl = finalPrice,
                    originalPriceCentsBrl = initialPrice,
                    platforms = platforms,
                    sourcePlatform = "Steam",
                    discountPercent = discount
                )
            )
        }
        return results.take(8)
    }

    internal fun parseNintendoSearchJson(body: String): List<GameSearchResult> {
        if (body.isBlank()) return emptyList()
        val root = JSONObject(body)
        val docs = root.optJSONObject("response")?.optJSONArray("docs") ?: return emptyList()
        val results = mutableListOf<GameSearchResult>()
        for (i in 0 until docs.length()) {
            val doc = docs.optJSONObject(i) ?: continue
            val title = doc.optString("title", "").trim()
            val fsId = doc.optString("fs_id", "").ifBlank { doc.optString("nsuid_txt", "nin_$i") }
            if (title.isBlank()) continue

            val rawImg = doc.optString("image_url_h2x1_s", "").trim()
                .ifBlank { doc.optString("image_url", "").trim() }
                .ifBlank { doc.optString("image_url_sq_s", "").trim() }
            val coverUrl = normalizeHttpsUrl(rawImg)

            val genresArray = doc.optJSONArray("game_categories_txt")
            val genres = buildList {
                if (genresArray != null) {
                    for (g in 0 until genresArray.length()) {
                        val raw = genresArray.optString(g, "").trim()
                        if (raw.isNotBlank()) add(formatGenreLabel(raw))
                    }
                }
            }.take(3)

            val dateStr = doc.optString("pretty_date_s", "")
                .ifBlank { doc.optJSONArray("dates_released_dts")?.optString(0).orEmpty() }
            val year = Regex("(19|20)\\d{2}").find(dateStr)?.value?.toIntOrNull()

            val playersTo = doc.optInt("players_to", 1)
            val coop = playersTo > 1 || doc.optBoolean("play_mode_tv_mode_b", false) && playersTo > 1

            results.add(
                GameSearchResult(
                    appId = "nin_$fsId",
                    title = title,
                    coverUrl = coverUrl,
                    thumbnailUrl = coverUrl,
                    priceCentsBrl = null,
                    originalPriceCentsBrl = null,
                    platforms = listOf("Nintendo Switch"),
                    sourcePlatform = "Nintendo Switch",
                    discountPercent = 0,
                    prefilledGenres = genres,
                    prefilledYear = year,
                    prefilledCoop = coop
                )
            )
        }
        return results.take(6)
    }

    internal fun parseXboxSearchJson(body: String): List<GameSearchResult> {
        if (body.isBlank()) return emptyList()
        val root = JSONObject(body)
        val products = root.optJSONArray("Products") ?: return emptyList()
        val results = mutableListOf<GameSearchResult>()
        for (i in 0 until products.length()) {
            val prod = products.optJSONObject(i) ?: continue
            val productId = prod.optString("ProductId", "xbox_$i")
            val loc = prod.optJSONArray("LocalizedProperties")?.optJSONObject(0) ?: continue
            val title = loc.optString("ProductTitle", "").trim()
            if (title.isBlank()) continue

            val images = loc.optJSONArray("Images")
            var heroUrl = ""
            var boxUrl = ""
            if (images != null) {
                for (j in 0 until images.length()) {
                    val img = images.optJSONObject(j) ?: continue
                    val purpose = img.optString("ImagePurpose", "")
                    val uri = normalizeHttpsUrl(img.optString("Uri", "").trim())
                    if (uri.isBlank()) continue
                    if (purpose.equals("SuperHeroArt", true) || purpose.equals("TitledHeroArt", true) || purpose.equals("FeaturePromotionalSquareArt", true)) {
                        if (heroUrl.isBlank()) heroUrl = uri
                    } else if (purpose.equals("BoxArt", true) || purpose.equals("Poster", true) || purpose.equals("BrandedKeyArt", true)) {
                        if (boxUrl.isBlank()) boxUrl = uri
                    }
                }
            }
            val cover = heroUrl.ifBlank { boxUrl }

            // Extract BRL price if present
            val skuAvail = prod.optJSONArray("DisplaySkuAvailabilities")
                ?.optJSONObject(0)
                ?.optJSONArray("Availabilities")
                ?.optJSONObject(0)
                ?.optJSONObject("OrderManagementData")
                ?.optJSONObject("Price")
            val listPrice = skuAvail?.optDouble("ListPrice", -1.0)?.takeIf { it >= 0.0 }
            val msrp = skuAvail?.optDouble("MSRP", -1.0)?.takeIf { it >= 0.0 }
            val priceCents = listPrice?.let { (it * 100.0).roundToInt() }
            val origCents = msrp?.let { (it * 100.0).roundToInt() }
            val discount = if (priceCents != null && origCents != null && origCents > priceCents && origCents > 0) {
                (((origCents - priceCents) * 100.0) / origCents).roundToInt().coerceIn(1, 99)
            } else 0

            val category = prod.optJSONObject("Properties")?.optString("Category", "")?.trim().orEmpty()
            val releaseDate = prod.optJSONArray("MarketProperties")?.optJSONObject(0)?.optString("OriginalReleaseDate", "").orEmpty()
            val year = Regex("(19|20)\\d{2}").find(releaseDate)?.value?.toIntOrNull()

            results.add(
                GameSearchResult(
                    appId = "xbox_$productId",
                    title = title,
                    coverUrl = cover,
                    thumbnailUrl = cover,
                    priceCentsBrl = priceCents,
                    originalPriceCentsBrl = origCents,
                    platforms = listOf("Xbox"),
                    sourcePlatform = "Xbox",
                    discountPercent = discount,
                    prefilledGenres = listOfNotNull(category.takeIf { it.isNotBlank() }),
                    prefilledYear = year,
                    prefilledCoop = false
                )
            )
        }
        return results.take(6)
    }

    internal fun parsePlayStationSearchJson(body: String): List<GameSearchResult> {
        if (body.isBlank()) return emptyList()
        val root = JSONObject(body)
        val links = root.optJSONArray("links") ?: return emptyList()
        val results = mutableListOf<GameSearchResult>()
        for (i in 0 until links.length()) {
            val item = links.optJSONObject(i) ?: continue
            val name = item.optString("name", "").trim()
            val id = item.optString("id", "psn_$i")
            if (name.isBlank()) continue

            val images = item.optJSONArray("images")
            var cover = ""
            if (images != null && images.length() > 0) {
                cover = normalizeHttpsUrl(images.optJSONObject(0)?.optString("url", "").orEmpty().trim())
            }
            val sku = item.optJSONObject("default_sku")
            val priceCents = sku?.optInt("price", -1)?.takeIf { it >= 0 }
            val rewardPrice = sku?.optJSONArray("rewards")?.optJSONObject(0)?.optInt("price", -1)?.takeIf { it >= 0 }
            val finalCents = rewardPrice ?: priceCents
            val origCents = priceCents
            val discount = if (finalCents != null && origCents != null && origCents > finalCents && origCents > 0) {
                (((origCents - finalCents) * 100.0) / origCents).roundToInt().coerceIn(1, 99)
            } else 0

            val releaseDate = item.optString("release_date", "")
            val year = Regex("(19|20)\\d{2}").find(releaseDate)?.value?.toIntOrNull()

            results.add(
                GameSearchResult(
                    appId = "psn_$id",
                    title = name,
                    coverUrl = cover,
                    thumbnailUrl = cover,
                    priceCentsBrl = finalCents,
                    originalPriceCentsBrl = origCents,
                    platforms = listOf("PlayStation"),
                    sourcePlatform = "PlayStation",
                    discountPercent = discount,
                    prefilledYear = year
                )
            )
        }
        return results.take(6)
    }

    internal fun parseAppDetailsJson(appId: String, body: String): GameDetailsMetadata? {
        if (body.isBlank()) return null
        val root = JSONObject(body)
        val entry = root.optJSONObject(appId) ?: return null
        if (!entry.optBoolean("success", false)) return null
        val data = entry.optJSONObject("data") ?: return null

        val genresArray = data.optJSONArray("genres")
        val genres = buildList {
            if (genresArray != null) {
                for (i in 0 until genresArray.length()) {
                    val desc = genresArray.optJSONObject(i)?.optString("description", "")?.trim().orEmpty()
                    if (desc.isNotBlank()) add(desc)
                }
            }
        }.take(4)

        val categoriesArray = data.optJSONArray("categories")
        var coop = false
        if (categoriesArray != null) {
            for (i in 0 until categoriesArray.length()) {
                val catObj = categoriesArray.optJSONObject(i) ?: continue
                val catId = catObj.optInt("id", -1)
                val desc = catObj.optString("description", "").lowercase()
                if (catId == 9 || catId == 38 || catId == 39 || desc.contains("co-op") || desc.contains("cooperativo")) {
                    coop = true
                    break
                }
            }
        }

        val releaseDateStr = data.optJSONObject("release_date")?.optString("date", "").orEmpty()
        val yearMatch = Regex("(19|20)\\d{2}").find(releaseDateStr)
        val releaseYear = yearMatch?.value?.toIntOrNull()

        val headerImage = data.optString("header_image", "").trim().ifBlank { null }

        return GameDetailsMetadata(
            releaseYear = releaseYear,
            genres = genres,
            coop = coop,
            coverUrl = headerImage
        )
    }

    private fun normalizeHttpsUrl(raw: String): String {
        val clean = raw.trim()
        return when {
            clean.isBlank() -> ""
            clean.startsWith("//") -> "https:$clean"
            clean.startsWith("http://") -> clean.replaceFirst("http://", "https://")
            else -> clean
        }
    }

    private fun normalizeTitle(raw: String): String {
        val nfd = Normalizer.normalize(raw.lowercase().trim(), Normalizer.Form.NFD)
        return nfd.replace(Regex("[^a-z0-9]"), "")
    }

    private fun formatGenreLabel(raw: String): String {
        val clean = raw.replace("_", " ").replace("-", " ").trim()
        return clean.replaceFirstChar { if (it.isLowerCase()) it.titlecase() else it.toString() }
    }
}
