package com.example

import com.example.data.remote.GameInsightsClient
import com.example.ui.components.formatDurationHours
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
class GameInsightsClientTest {

    @Test
    fun parseInsightsJson_parsesSteamPlayersItadAndTimeToBeat() {
        val json = """
            {
              "title": "Elden Ring",
              "steamPlayers": {
                "appId": "1245620",
                "matchedTitle": "ELDEN RING",
                "playerCount": 48210
              },
              "itad": {
                "gameId": "018d937f-12e9-71ca-a5d5-f31985870694",
                "currency": "BRL",
                "current": {
                  "priceCents": 13794,
                  "regularCents": 22990,
                  "discountPercent": 40,
                  "shop": "Nuuvem",
                  "timestamp": "2026-11-28T12:00:00Z",
                  "url": "https://isthereanydeal.com/link/abc"
                },
                "lowest": {
                  "priceCents": 13794,
                  "regularCents": 22990,
                  "discountPercent": 40,
                  "shop": "Nuuvem",
                  "timestamp": "2025-11-26T00:00:00Z"
                },
                "history": [
                  { "timestamp": "2026-01-15T00:00:00Z", "priceCents": 22990, "shop": "Steam", "discountPercent": 0 },
                  { "timestamp": "2026-06-25T00:00:00Z", "priceCents": 16093, "shop": "Steam", "discountPercent": 30 },
                  { "timestamp": "2026-11-28T00:00:00Z", "priceCents": 13794, "shop": "Nuuvem", "discountPercent": 40 }
                ],
                "gameUrl": "https://isthereanydeal.com/game/elden-ring/info/"
              },
              "timeToBeat": {
                "igdbGameId": 119133,
                "matchedTitle": "Elden Ring",
                "hastilyHours": 59.5,
                "normallyHours": 101.0,
                "completelyHours": 134.5,
                "count": 412
              },
              "availability": {
                "itadConfigured": true,
                "igdbConfigured": true
              }
            }
        """.trimIndent()

        val parsed = GameInsightsClient.parseInsightsJson(json)
        assertTrue(parsed.hasAnyData)

        assertNotNull(parsed.steamPlayers)
        assertEquals("1245620", parsed.steamPlayers?.appId)
        assertEquals(48210, parsed.steamPlayers?.playerCount)

        assertNotNull(parsed.itad)
        assertEquals("BRL", parsed.itad?.currency)
        assertEquals(13794, parsed.itad?.current?.priceCents)
        assertEquals("Nuuvem", parsed.itad?.current?.shop)
        assertEquals(40, parsed.itad?.current?.discountPercent)
        assertEquals(13794, parsed.itad?.lowest?.priceCents)
        assertTrue(parsed.itad?.isAtHistoricLow == true)
        assertEquals(3, parsed.itad?.history?.size)

        assertNotNull(parsed.timeToBeat)
        assertEquals(119133L, parsed.timeToBeat?.igdbGameId)
        assertEquals(59.5, parsed.timeToBeat?.hastilyHours ?: 0.0, 0.01)
        assertEquals(101.0, parsed.timeToBeat?.normallyHours ?: 0.0, 0.01)
        assertEquals(134.5, parsed.timeToBeat?.completelyHours ?: 0.0, 0.01)
        assertEquals(412, parsed.timeToBeat?.count)
    }

    @Test
    fun parseInsightsJson_consoleExclusiveKeepsNullSteamAndItadWithoutInventingValues() {
        val json = """
            {
              "title": "The Legend of Zelda: Tears of the Kingdom",
              "steamPlayers": null,
              "itad": null,
              "timeToBeat": {
                "igdbGameId": 119388,
                "matchedTitle": "The Legend of Zelda: Tears of the Kingdom",
                "hastilyHours": 58.0,
                "normallyHours": 110.0,
                "completelyHours": 235.0,
                "count": 280
              },
              "availability": {
                "itadConfigured": true,
                "igdbConfigured": true
              }
            }
        """.trimIndent()

        val parsed = GameInsightsClient.parseInsightsJson(json)
        assertTrue(parsed.hasAnyData)
        assertNull(parsed.steamPlayers)
        assertNull(parsed.itad)
        assertNotNull(parsed.timeToBeat)
        assertEquals(110.0, parsed.timeToBeat?.normallyHours ?: 0.0, 0.01)
    }

    @Test
    fun isConsoleExclusiveHint_distinguishesConsolesFromPc() {
        assertTrue(GameInsightsClient.isConsoleExclusiveHint("Nintendo Switch"))
        assertTrue(GameInsightsClient.isConsoleExclusiveHint("PlayStation"))
        assertTrue(GameInsightsClient.isConsoleExclusiveHint("Xbox"))
        assertFalse(GameInsightsClient.isConsoleExclusiveHint("Steam"))
        assertFalse(GameInsightsClient.isConsoleExclusiveHint("PC"))
        assertFalse(GameInsightsClient.isConsoleExclusiveHint("Multiplataforma"))
        assertFalse(GameInsightsClient.isConsoleExclusiveHint(null))
    }

    @Test
    fun formatDurationHours_formatsReadableStrings() {
        assertEquals("60h", formatDurationHours(59.6))
        assertEquals("8h", formatDurationHours(8.0))
        assertEquals("4,5h", formatDurationHours(4.5))
    }
}
