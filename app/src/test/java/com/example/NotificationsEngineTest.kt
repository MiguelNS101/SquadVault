package com.example

import com.example.data.remote.SteamPromoQuote
import com.example.notifications.MonitoredWishlistGame
import com.example.notifications.PushNotifyClient
import com.example.notifications.PushNotifyType
import com.example.notifications.WishlistPromoMonitorStore
import com.example.ui.SquadTab
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class NotificationsEngineTest {

    @Test
    fun shouldAlertPromo_alertsOnFreshSaleAndDeduplicatesSamePrice() {
        val game = MonitoredWishlistGame(
            id = "fam:1",
            title = "Hades II",
            platform = "Steam",
            targetPriceCents = 6000,
            estimatedPriceCents = 8899
        )
        val saleQuote = SteamPromoQuote(
            appId = "1145350",
            matchedTitle = "Hades II",
            finalPriceCents = 7119,
            originalPriceCents = 8899,
            discountPercent = 20,
            coverUrl = "https://example.com/hades2.jpg"
        )

        val firstDecision = WishlistPromoMonitorStore.shouldAlertPromo(game, saleQuote, null)
        assertNotNull(firstDecision)
        assertFalse(firstDecision!!.hitTargetPrice)

        // Same price again -> must NOT spam
        val repeatedDecision = WishlistPromoMonitorStore.shouldAlertPromo(game, saleQuote, 7119)
        assertNull(repeatedDecision)

        // Deeper discount hitting target price -> MUST alert again
        val deeperQuote = saleQuote.copy(finalPriceCents = 5339, discountPercent = 40)
        val deeperDecision = WishlistPromoMonitorStore.shouldAlertPromo(game, deeperQuote, 7119)
        assertNotNull(deeperDecision)
        assertTrue(deeperDecision!!.hitTargetPrice)
    }

    @Test
    fun shouldAlertPromo_ignoresFullPriceAboveTarget() {
        val game = MonitoredWishlistGame(
            id = "fam:2",
            title = "Elden Ring",
            platform = "Steam",
            targetPriceCents = 15000,
            estimatedPriceCents = 22990
        )
        val regularQuote = SteamPromoQuote(
            appId = "1245620",
            matchedTitle = "Elden Ring",
            finalPriceCents = 22990,
            originalPriceCents = 22990,
            discountPercent = 0,
            coverUrl = ""
        )
        assertNull(WishlistPromoMonitorStore.shouldAlertPromo(game, regularQuote, null))
    }

    @Test
    fun isTrackableSteamPlatform_filtersConsoleExclusives() {
        assertTrue(WishlistPromoMonitorStore.isTrackableSteamPlatform("Steam"))
        assertTrue(WishlistPromoMonitorStore.isTrackableSteamPlatform("PC"))
        assertTrue(WishlistPromoMonitorStore.isTrackableSteamPlatform("Multiplataforma"))
        assertFalse(WishlistPromoMonitorStore.isTrackableSteamPlatform("Nintendo Switch"))
        assertFalse(WishlistPromoMonitorStore.isTrackableSteamPlatform("PlayStation"))
        assertFalse(WishlistPromoMonitorStore.isTrackableSteamPlatform("Xbox"))
    }

    @Test
    fun pushNotifyClient_buildsSanitizedPayloadJson() {
        val client = PushNotifyClient()
        val payload = client.buildPayloadJson(
            type = PushNotifyType.TWO_FA_REQUEST,
            familyId = "fam_123",
            title = "Pedido 2FA\nSteam",
            body = "Alice pediu código\t2FA",
            targetUid = "owner_uid_99",
            openTab = SquadTab.ACCOUNTS
        )

        assertEquals("TWO_FA_REQUEST", payload.getString("type"))
        assertEquals("fam_123", payload.getString("familyId"))
        assertEquals("owner_uid_99", payload.getString("targetUid"))
        assertEquals("Pedido 2FA Steam", payload.getString("title"))
        assertEquals("Alice pediu código 2FA", payload.getString("body"))
        assertEquals("ACCOUNTS", payload.getString("openTab"))
    }
}
