package com.example.notifications

import android.content.Context
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.NetworkType
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import com.example.data.remote.GameDatabaseClient
import com.example.domain.formatBrlCents
import com.example.ui.SquadTab
import java.util.concurrent.TimeUnit

/**
 * Option A: Periodic Android WorkManager radar (every 6h on connected network)
 * that checks live Steam BR prices for the user's tracked wishlist games and fires
 * a local Android notification when a game goes on sale or reaches its target price.
 */
class WishlistPromoWorker(
    appContext: Context,
    params: WorkerParameters
) : CoroutineWorker(appContext, params) {

    override suspend fun doWork(): Result {
        val notifPrefs = runCatching {
            com.example.data.repository.ThemePreferencesStore(applicationContext)
                .getNotificationPreferences()
        }.getOrDefault(com.example.data.repository.NotificationPreferences())
        if (!notifPrefs.promosEnabled) return Result.success()

        val tracked = WishlistPromoMonitorStore.loadTrackedGames(applicationContext)
        if (tracked.isEmpty()) return Result.success()

        val lastAlerted = WishlistPromoMonitorStore.loadLastAlertedPrices(applicationContext)
        val triggered = mutableListOf<PromoAlertDecision>()
        val activeIds = tracked.map { it.id }.toSet()

        // Prune stale entries for games removed from wishlist
        lastAlerted.keys.retainAll(activeIds)

        // Query in batches of 12 (respecting GameDatabaseClient batch cap)
        tracked.chunked(12).forEach { chunk ->
            val titlesById = chunk.associate { it.id to it.title }
            val quotes = runCatching {
                GameDatabaseClient.checkSteamPromosBatch(titlesById, forceRefresh = true)
            }.getOrDefault(emptyMap())

            chunk.forEach { game ->
                val quote = quotes[game.id] ?: return@forEach
                val hitTarget = game.targetPriceCents > 0 && quote.finalPriceCents <= game.targetPriceCents
                if (!quote.isOnSale && !hitTarget) {
                    // Promo ended — clear memory so future promotions trigger a fresh alert
                    lastAlerted.remove(game.id)
                } else {
                    val decision = WishlistPromoMonitorStore.shouldAlertPromo(
                        game = game,
                        quote = quote,
                        lastAlertedPriceCents = lastAlerted[game.id]
                    )
                    if (decision != null) {
                        triggered.add(decision)
                        lastAlerted[game.id] = quote.finalPriceCents
                    }
                }
            }
        }

        WishlistPromoMonitorStore.saveLastAlertedPrices(applicationContext, lastAlerted)

        if (triggered.isNotEmpty()) {
            dispatchPromoNotification(applicationContext, triggered)
        }

        return Result.success()
    }

    private fun dispatchPromoNotification(
        context: Context,
        alerts: List<PromoAlertDecision>
    ) {
        if (alerts.size == 1) {
            val alert = alerts.first()
            val priceStr = formatBrlCents(alert.quote.finalPriceCents)
            val discountBadge = if (alert.quote.discountPercent > 0) " (-${alert.quote.discountPercent}%)" else ""
            val title = if (alert.hitTargetPrice) {
                "Preço-alvo atingido: ${alert.game.title}"
            } else {
                "Promoção na Wishlist: ${alert.game.title}"
            }
            val body = if (alert.hitTargetPrice) {
                "Saiu por $priceStr$discountBadge na Steam — abaixo do seu alvo de ${formatBrlCents(alert.game.targetPriceCents)}!"
            } else {
                "Agora por $priceStr$discountBadge na Steam. Toque para conferir ou abrir rateio!"
            }
            SquadNotificationHelper.showNotification(
                context = context,
                channelId = SquadNotificationHelper.CHANNEL_PROMOS,
                title = title,
                body = body,
                openTabName = SquadTab.WISHLISTS.name,
                notificationId = PROMO_SINGLE_BASE_ID + (alert.game.id.hashCode() and 0x7FFF),
                highPriority = false
            )
        } else {
            val highlights = alerts.take(3).joinToString(" • ") { a ->
                val disc = if (a.quote.discountPercent > 0) " -${a.quote.discountPercent}%" else ""
                "${a.game.title} (${formatBrlCents(a.quote.finalPriceCents)}$disc)"
            }
            val extra = if (alerts.size > 3) " e +${alerts.size - 3} jogo(s)" else ""
            SquadNotificationHelper.showNotification(
                context = context,
                channelId = SquadNotificationHelper.CHANNEL_PROMOS,
                title = "${alerts.size} jogos da sua Wishlist em oferta!",
                body = "$highlights$extra",
                openTabName = SquadTab.WISHLISTS.name,
                notificationId = PROMO_SUMMARY_ID,
                highPriority = false
            )
        }
    }

    companion object {
        private const val UNIQUE_WORK_NAME = "squadvault_wishlist_promo_radar"
        private const val PROMO_SUMMARY_ID = 44001
        private const val PROMO_SINGLE_BASE_ID = 44100

        fun schedule(context: Context) {
            val constraints = Constraints.Builder()
                .setRequiredNetworkType(NetworkType.CONNECTED)
                .build()

            val workRequest = PeriodicWorkRequestBuilder<WishlistPromoWorker>(
                6, TimeUnit.HOURS,
                30, TimeUnit.MINUTES
            )
                .setConstraints(constraints)
                .build()

            WorkManager.getInstance(context.applicationContext)
                .enqueueUniquePeriodicWork(
                    UNIQUE_WORK_NAME,
                    ExistingPeriodicWorkPolicy.KEEP,
                    workRequest
                )
        }

        fun cancel(context: Context) {
            WorkManager.getInstance(context.applicationContext)
                .cancelUniqueWork(UNIQUE_WORK_NAME)
        }
    }
}
