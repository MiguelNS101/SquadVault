package com.example.notifications

import android.content.Context
import com.example.data.model.PersonalWishlistFolder
import com.example.data.model.WishlistItem
import com.example.data.model.WishlistItemStatus
import com.example.data.remote.SteamPromoQuote
import org.json.JSONArray
import org.json.JSONObject

data class MonitoredWishlistGame(
    val id: String,
    val title: String,
    val platform: String,
    val targetPriceCents: Int,
    val estimatedPriceCents: Int
)

data class PromoAlertDecision(
    val game: MonitoredWishlistGame,
    val quote: SteamPromoQuote,
    val hitTargetPrice: Boolean
)

/**
 * Local snapshot store for Option A (WorkManager Wishlist Promo Radar).
 * Persists tracked PC/Steam wishlist items and deduplicates deal alerts by last alerted price.
 */
object WishlistPromoMonitorStore {

    private const val PREFS_NAME = "squadvault_wishlist_promo_monitor"
    private const val KEY_TRACKED_JSON = "tracked_games_json"
    private const val KEY_LAST_ALERTED_JSON = "last_alerted_prices_json"
    private const val MAX_TRACKED_ITEMS = 24

    fun isTrackableSteamPlatform(platform: String): Boolean {
        val p = platform.trim().lowercase()
        if (p.isBlank() || p.contains("steam") || p.contains("pc") || p.contains("multi")) {
            return true
        }
        val consoleOnly = p.contains("switch") || p.contains("nintendo") ||
            p.contains("playstation") || p.contains("psn") || p.contains("ps4") ||
            p.contains("ps5") || p.contains("xbox")
        return !consoleOnly
    }

    fun syncTrackedGames(
        context: Context,
        familyWishlistItems: List<WishlistItem>,
        personalFolders: List<PersonalWishlistFolder>
    ) {
        val merged = LinkedHashMap<String, MonitoredWishlistGame>()

        familyWishlistItems
            .filter { it.parsedStatus() == WishlistItemStatus.OPEN && isTrackableSteamPlatform(it.platform) }
            .forEach { item ->
                val cleanTitle = item.title.trim()
                if (cleanTitle.length >= 2 && merged.size < MAX_TRACKED_ITEMS) {
                    val key = "fam:${item.id.ifBlank { cleanTitle.lowercase() }}"
                    merged[key] = MonitoredWishlistGame(
                        id = key,
                        title = cleanTitle,
                        platform = item.platform,
                        targetPriceCents = item.targetPriceCents,
                        estimatedPriceCents = item.estimatedPriceCents
                    )
                }
            }

        personalFolders.forEach { folder ->
            folder.parsedItems()
                .filter { isTrackableSteamPlatform(it.platform) }
                .forEach { item ->
                    val cleanTitle = item.title.trim()
                    if (cleanTitle.length >= 2 && merged.size < MAX_TRACKED_ITEMS) {
                        val key = "per:${folder.id}:${item.id.ifBlank { cleanTitle.lowercase() }}"
                        merged[key] = MonitoredWishlistGame(
                            id = key,
                            title = cleanTitle,
                            platform = item.platform,
                            targetPriceCents = item.targetPriceCents,
                            estimatedPriceCents = item.estimatedPriceCents
                        )
                    }
                }
        }

        val arr = JSONArray()
        merged.values.forEach { game ->
            arr.put(
                JSONObject().apply {
                    put("id", game.id)
                    put("title", game.title)
                    put("platform", game.platform)
                    put("targetPriceCents", game.targetPriceCents)
                    put("estimatedPriceCents", game.estimatedPriceCents)
                }
            )
        }

        context.applicationContext
            .getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit()
            .putString(KEY_TRACKED_JSON, arr.toString())
            .apply()
    }

    fun loadTrackedGames(context: Context): List<MonitoredWishlistGame> {
        val raw = context.applicationContext
            .getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .getString(KEY_TRACKED_JSON, null)
            ?: return emptyList()

        return runCatching {
            val arr = JSONArray(raw)
            buildList {
                for (i in 0 until arr.length()) {
                    val obj = arr.optJSONObject(i) ?: continue
                    val id = obj.optString("id", "").trim()
                    val title = obj.optString("title", "").trim()
                    if (id.isNotBlank() && title.length >= 2) {
                        add(
                            MonitoredWishlistGame(
                                id = id,
                                title = title,
                                platform = obj.optString("platform", "Steam"),
                                targetPriceCents = obj.optInt("targetPriceCents", 0),
                                estimatedPriceCents = obj.optInt("estimatedPriceCents", 0)
                            )
                        )
                    }
                }
            }
        }.getOrDefault(emptyList())
    }

    fun loadLastAlertedPrices(context: Context): MutableMap<String, Int> {
        val raw = context.applicationContext
            .getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .getString(KEY_LAST_ALERTED_JSON, null)
            ?: return mutableMapOf()

        return runCatching {
            val obj = JSONObject(raw)
            val result = mutableMapOf<String, Int>()
            val keys = obj.keys()
            while (keys.hasNext()) {
                val k = keys.next()
                val v = obj.optInt(k, -1)
                if (v > 0) result[k] = v
            }
            result
        }.getOrDefault(mutableMapOf())
    }

    fun saveLastAlertedPrices(context: Context, prices: Map<String, Int>) {
        val obj = JSONObject()
        prices.forEach { (id, cents) ->
            if (cents > 0) obj.put(id, cents)
        }
        context.applicationContext
            .getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit()
            .putString(KEY_LAST_ALERTED_JSON, obj.toString())
            .apply()
    }

    /**
     * Pure deduplication rule:
     * Alerts when a game is on sale OR reached/beat its target price, AND either hasn't been
     * alerted yet or dropped to an even lower price than the previous alert.
     */
    fun shouldAlertPromo(
        game: MonitoredWishlistGame,
        quote: SteamPromoQuote,
        lastAlertedPriceCents: Int?
    ): PromoAlertDecision? {
        if (quote.finalPriceCents <= 0) return null
        val hitTarget = game.targetPriceCents > 0 && quote.finalPriceCents <= game.targetPriceCents
        val qualifies = quote.isOnSale || hitTarget
        if (!qualifies) return null

        if (lastAlertedPriceCents != null && quote.finalPriceCents >= lastAlertedPriceCents) {
            return null
        }

        return PromoAlertDecision(
            game = game,
            quote = quote,
            hitTargetPrice = hitTarget
        )
    }
}
