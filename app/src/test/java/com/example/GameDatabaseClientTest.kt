package com.example

import com.example.data.remote.GameDatabaseClient
import com.example.data.remote.GameSearchResult
import com.example.data.remote.GameSearchSource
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
class GameDatabaseClientTest {

    @Test
    fun parseStoreSearchJson_extractsTitleCoverUrlAndBrlPrices() {
        val sampleJson = """
            {
              "total": 2,
              "items": [
                {
                  "id": 1245620,
                  "name": "ELDEN RING",
                  "tiny_image": "https://shared.fastly.steamstatic.com/store_item_assets/steam/apps/1245620/capsule_231x87.jpg",
                  "price": {
                    "currency": "BRL",
                    "initial": 22990,
                    "final": 16093
                  },
                  "platforms": {
                    "windows": true,
                    "mac": false,
                    "linux": false
                  }
                },
                {
                  "id": 1145350,
                  "name": "Hades II",
                  "tiny_image": "",
                  "price": {
                    "currency": "USD",
                    "initial": 2999,
                    "final": 2999
                  },
                  "platforms": {
                    "windows": true,
                    "mac": true,
                    "linux": false
                  }
                }
              ]
            }
        """.trimIndent()

        val results = GameDatabaseClient.parseStoreSearchJson(sampleJson)
        assertEquals(2, results.size)

        val elden = results[0]
        assertEquals("1245620", elden.appId)
        assertEquals("ELDEN RING", elden.title)
        assertEquals(
            "https://shared.fastly.steamstatic.com/store_item_assets/steam/apps/1245620/header.jpg",
            elden.coverUrl
        )
        assertEquals(16093, elden.priceCentsBrl)
        assertEquals(22990, elden.originalPriceCentsBrl)
        assertEquals(listOf("PC"), elden.platforms)

        val hades = results[1]
        assertEquals("1145350", hades.appId)
        assertEquals(hades.coverUrl, hades.thumbnailUrl)
        assertNull(hades.priceCentsBrl) // Non-BRL currency ignored safely
        assertEquals(listOf("PC", "Mac"), hades.platforms)
    }

    @Test
    fun parseAppDetailsJson_extractsYearGenresCoopAndHeaderImage() {
        val sampleDetails = """
            {
              "2001120": {
                "success": true,
                "data": {
                  "name": "Split Fiction",
                  "header_image": "https://shared.fastly.steamstatic.com/store_item_assets/steam/apps/2001120/header.jpg",
                  "genres": [
                    { "id": "1", "description": "Ação" },
                    { "id": "25", "description": "Aventura" }
                  ],
                  "categories": [
                    { "id": 38, "description": "Cooperativo on-line" },
                    { "id": 39, "description": "Cooperativo em tela dividida/compartilhada" }
                  ],
                  "release_date": {
                    "coming_soon": false,
                    "date": "6/mar./2025"
                  }
                }
              }
            }
        """.trimIndent()

        val metadata = GameDatabaseClient.parseAppDetailsJson("2001120", sampleDetails)
        assertNotNull(metadata)
        assertEquals(2025, metadata!!.releaseYear)
        assertEquals(listOf("Ação", "Aventura"), metadata.genres)
        assertTrue(metadata.coop)
        assertEquals(
            "https://shared.fastly.steamstatic.com/store_item_assets/steam/apps/2001120/header.jpg",
            metadata.coverUrl
        )
    }

    @Test
    fun parseAppDetailsJson_handlesSinglePlayerAndFailureGracefully() {
        val singlePlayerJson = """
            {
              "1145350": {
                "success": true,
                "data": {
                  "genres": [{ "description": "Indie" }],
                  "categories": [{ "id": 2, "description": "Um jogador" }],
                  "release_date": { "date": "2025" }
                }
              }
            }
        """.trimIndent()

        val meta = GameDatabaseClient.parseAppDetailsJson("1145350", singlePlayerJson)
        assertNotNull(meta)
        assertFalse(meta!!.coop)
        assertEquals(2025, meta.releaseYear)
        assertEquals(listOf("Indie"), meta.genres)

        assertNull(GameDatabaseClient.parseAppDetailsJson("99999", """{"99999":{"success":false}}"""))
    }

    @Test
    fun parseNintendoSearchJson_extractsCoverGenresYearAndCoop() {
        val nintendoJson = """
            {
              "response": {
                "docs": [
                  {
                    "fs_id": "2001789",
                    "title": "Mario Kart 8 Deluxe",
                    "image_url_h2x1_s": "//fs-prod-cdn.nintendo-europe.com/media/images/mk8d.jpg",
                    "game_categories_txt": ["racing", "party"],
                    "pretty_date_s": "28/04/2017",
                    "players_to": 4
                  }
                ]
              }
            }
        """.trimIndent()

        val results = GameDatabaseClient.parseNintendoSearchJson(nintendoJson)
        assertEquals(1, results.size)
        val mk8 = results[0]
        assertEquals("nin_2001789", mk8.appId)
        assertEquals("Mario Kart 8 Deluxe", mk8.title)
        assertEquals("Nintendo Switch", mk8.sourcePlatform)
        assertEquals("https://fs-prod-cdn.nintendo-europe.com/media/images/mk8d.jpg", mk8.coverUrl)
        assertEquals(listOf("Racing", "Party"), mk8.prefilledGenres)
        assertEquals(2017, mk8.prefilledYear)
        assertTrue(mk8.prefilledCoop)
    }

    @Test
    fun parseXboxSearchJson_extractsHeroCoverBrlDiscountAndYear() {
        val xboxJson = """
            {
              "Products": [
                {
                  "ProductId": "9NBLGGH537BL",
                  "LocalizedProperties": [
                    {
                      "ProductTitle": "Forza Horizon 5",
                      "Images": [
                        { "ImagePurpose": "SuperHeroArt", "Uri": "//store-images.s-microsoft.com/fh5.jpg" }
                      ]
                    }
                  ],
                  "Properties": { "Category": "Corrida" },
                  "MarketProperties": [
                    { "OriginalReleaseDate": "2021-11-09T00:00:00Z" }
                  ],
                  "DisplaySkuAvailabilities": [
                    {
                      "Availabilities": [
                        {
                          "OrderManagementData": {
                            "Price": { "ListPrice": 124.5, "MSRP": 249.0 }
                          }
                        }
                      ]
                    }
                  ]
                }
              ]
            }
        """.trimIndent()

        val results = GameDatabaseClient.parseXboxSearchJson(xboxJson)
        assertEquals(1, results.size)
        val fh5 = results[0]
        assertEquals("xbox_9NBLGGH537BL", fh5.appId)
        assertEquals("Xbox", fh5.sourcePlatform)
        assertEquals("https://store-images.s-microsoft.com/fh5.jpg", fh5.coverUrl)
        assertEquals(12450, fh5.priceCentsBrl)
        assertEquals(24900, fh5.originalPriceCentsBrl)
        assertEquals(50, fh5.discountPercent)
        assertEquals(2021, fh5.prefilledYear)
        assertEquals(listOf("Corrida"), fh5.prefilledGenres)
    }

    @Test
    fun parsePlayStationSearchJson_extractsCoverDiscountAndYear() {
        val psnJson = """
            {
              "links": [
                {
                  "id": "CUSA001",
                  "name": "God of War Ragnarök",
                  "release_date": "2022-11-09T00:00:00Z",
                  "images": [{ "url": "https://image.api.playstation.com/gowr.png" }],
                  "default_sku": {
                    "price": 34990,
                    "rewards": [{ "price": 19990 }]
                  }
                }
              ]
            }
        """.trimIndent()

        val results = GameDatabaseClient.parsePlayStationSearchJson(psnJson)
        assertEquals(1, results.size)
        val gow = results[0]
        assertEquals("psn_CUSA001", gow.appId)
        assertEquals("PlayStation", gow.sourcePlatform)
        assertEquals(19990, gow.priceCentsBrl)
        assertEquals(34990, gow.originalPriceCentsBrl)
        assertEquals(43, gow.discountPercent)
        assertEquals(2022, gow.prefilledYear)
    }

    @Test
    fun interleaveAndDeduplicate_mixesStoresAndAvoidsSameStoreDuplicates() {
        val steam1 = GameSearchResult("1", "Hades II", "c1", "t1", 8899, 8899, listOf("PC"), "Steam")
        val steamDup = GameSearchResult("2", "Hades II", "c1", "t1", 8899, 8899, listOf("PC"), "Steam")
        val switch1 = GameSearchResult("nin_1", "Hades II", "c2", "t2", null, null, listOf("Nintendo Switch"), "Nintendo Switch")
        val psn1 = GameSearchResult("psn_1", "Elden Ring", "c3", "t3", 24990, 24990, listOf("PlayStation"), "PlayStation")

        val mixed = GameDatabaseClient.interleaveAndDeduplicate(
            buckets = listOf(listOf(steam1, steamDup), listOf(switch1), listOf(psn1)),
            limit = 10
        )
        assertEquals(3, mixed.size)
        assertEquals("Steam", mixed[0].sourcePlatform)
        assertEquals("Nintendo Switch", mixed[1].sourcePlatform)
        assertEquals("PlayStation", mixed[2].sourcePlatform)
    }

    @Test
    fun matchBestSteamPromo_detectsActiveDiscountAndNormalizesTitle() {
        val candidates = listOf(
            GameSearchResult(
                appId = "1245620",
                title = "ELDEN RING",
                coverUrl = "https://example.com/er.jpg",
                thumbnailUrl = "https://example.com/er.jpg",
                priceCentsBrl = 16093,
                originalPriceCentsBrl = 22990,
                platforms = listOf("PC"),
                sourcePlatform = "Steam",
                discountPercent = 30
            )
        )

        val quote = GameDatabaseClient.matchBestSteamPromo("Elden Ring", candidates)
        assertNotNull(quote)
        assertTrue(quote!!.isOnSale)
        assertEquals(30, quote.discountPercent)
        assertEquals(16093, quote.finalPriceCents)
        assertEquals(22990, quote.originalPriceCents)
    }

    @Test
    fun parseIgdbWorkerSearchJson_extractsHdCoverThumbnailPlatformsGenresYearAndCoop() {
        val workerJson = """
            {
              "results": [
                {
                  "id": 112875,
                  "name": "God of War Ragnarök",
                  "cover_url": "https://images.igdb.com/igdb/image/upload/t_720p/ar1234.jpg",
                  "thumbnail_url": "https://images.igdb.com/igdb/image/upload/t_screenshot_med/ar1234.jpg",
                  "released": "2022-11-09",
                  "genres": ["Action", "Adventure"],
                  "parent_platforms": ["playstation", "pc"],
                  "coop": false,
                  "max_coop_players": null
                },
                {
                  "id": 318001,
                  "name": "Split Fiction",
                  "cover_url": "https://images.igdb.com/igdb/image/upload/t_cover_big_2x/co5678.jpg",
                  "thumbnail_url": "https://images.igdb.com/igdb/image/upload/t_cover_big/co5678.jpg",
                  "released": "2025-03-06",
                  "genres": ["Action"],
                  "parent_platforms": ["pc", "playstation", "xbox", "nintendo"],
                  "coop": true,
                  "max_coop_players": 2
                }
              ]
            }
        """.trimIndent()

        val allResults = GameDatabaseClient.parseIgdbWorkerSearchJson(workerJson, GameSearchSource.ALL)
        assertEquals(2, allResults.size)

        val gow = allResults[0]
        assertEquals("igdb_112875", gow.appId)
        assertEquals("God of War Ragnarök", gow.title)
        assertEquals("https://images.igdb.com/igdb/image/upload/t_720p/ar1234.jpg", gow.coverUrl)
        assertEquals("https://images.igdb.com/igdb/image/upload/t_screenshot_med/ar1234.jpg", gow.thumbnailUrl)
        assertEquals("PlayStation", gow.sourcePlatform)
        assertEquals(listOf("PlayStation", "Steam"), gow.platforms)
        assertEquals(listOf("Action", "Adventure"), gow.prefilledGenres)
        assertEquals(2022, gow.prefilledYear)
        assertFalse(gow.prefilledCoop)
        assertNull(gow.prefilledMaxCoopPlayers)

        val split = allResults[1]
        assertEquals("igdb_318001", split.appId)
        assertTrue(split.prefilledCoop)
        assertEquals(2, split.prefilledMaxCoopPlayers)
        assertEquals(2025, split.prefilledYear)

        val switchFiltered = GameDatabaseClient.parseIgdbWorkerSearchJson(workerJson, GameSearchSource.NINTENDO)
        assertEquals("Nintendo Switch", switchFiltered[0].sourcePlatform)
    }

    @Test
    fun enrichWithSteamPrices_mergesBrlPriceDiscountAndSteamAppIdIntoIgdbResults() {
        val igdb = listOf(
            GameSearchResult(
                appId = "igdb_119133",
                title = "Elden Ring",
                coverUrl = "https://images.igdb.com/igdb/image/upload/t_720p/er.jpg",
                thumbnailUrl = "https://images.igdb.com/igdb/image/upload/t_screenshot_med/er.jpg",
                priceCentsBrl = null,
                originalPriceCentsBrl = null,
                platforms = listOf("Steam", "PlayStation", "Xbox"),
                sourcePlatform = "Steam"
            )
        )
        val steam = listOf(
            GameSearchResult(
                appId = "1245620",
                title = "ELDEN RING",
                coverUrl = "https://steam/er.jpg",
                thumbnailUrl = "https://steam/er.jpg",
                priceCentsBrl = 16093,
                originalPriceCentsBrl = 22990,
                platforms = listOf("PC"),
                sourcePlatform = "Steam",
                discountPercent = 30
            )
        )

        val enriched = GameDatabaseClient.enrichWithSteamPrices(igdb, steam)
        assertEquals(1, enriched.size)
        assertEquals("igdb_119133", enriched[0].appId)
        assertEquals("1245620", enriched[0].steamAppId)
        assertEquals(16093, enriched[0].priceCentsBrl)
        assertEquals(22990, enriched[0].originalPriceCentsBrl)
        assertEquals(30, enriched[0].discountPercent)
        assertEquals("https://images.igdb.com/igdb/image/upload/t_720p/er.jpg", enriched[0].coverUrl)
    }

    @Test
    fun enrichWithSteamPrices_doesNotAttachSteamPriceToConsoleExclusive() {
        val igdbSwitch = listOf(
            GameSearchResult(
                appId = "igdb_119388",
                title = "The Legend of Zelda: Tears of the Kingdom",
                coverUrl = "https://images.igdb.com/igdb/image/upload/t_720p/totk.jpg",
                thumbnailUrl = "https://images.igdb.com/igdb/image/upload/t_screenshot_med/totk.jpg",
                priceCentsBrl = null,
                originalPriceCentsBrl = null,
                platforms = listOf("Nintendo Switch"),
                sourcePlatform = "Nintendo Switch"
            )
        )
        val steam = listOf(
            GameSearchResult(
                appId = "999999",
                title = "The Legend of Zelda: Tears of the Kingdom",
                coverUrl = "https://steam/fake.jpg",
                thumbnailUrl = "https://steam/fake.jpg",
                priceCentsBrl = 19990,
                originalPriceCentsBrl = 29990,
                platforms = listOf("PC"),
                sourcePlatform = "Steam",
                discountPercent = 33
            )
        )

        val enriched = GameDatabaseClient.enrichWithSteamPrices(igdbSwitch, steam)
        assertEquals(1, enriched.size)
        assertNull(enriched[0].steamAppId)
        assertNull(enriched[0].priceCentsBrl)
        assertNull(enriched[0].originalPriceCentsBrl)
        assertEquals(0, enriched[0].discountPercent)
    }

    @Test
    fun matchBestSteamPromo_rejectsPartialOrUnrelatedSteamMatches() {
        val candidates = listOf(
            GameSearchResult(
                appId = "55555",
                title = "Tears of the Kingdom Soundtrack",
                coverUrl = "https://steam/ost.jpg",
                thumbnailUrl = "https://steam/ost.jpg",
                priceCentsBrl = 1990,
                originalPriceCentsBrl = 3990,
                platforms = listOf("PC"),
                sourcePlatform = "Steam",
                discountPercent = 50
            ),
            GameSearchResult(
                appId = "55556",
                title = "Elden Ring Shadow of the Erdtree",
                coverUrl = "https://steam/dlc.jpg",
                thumbnailUrl = "https://steam/dlc.jpg",
                priceCentsBrl = 19990,
                originalPriceCentsBrl = 19990,
                platforms = listOf("PC"),
                sourcePlatform = "Steam",
                discountPercent = 0
            )
        )

        assertNull(GameDatabaseClient.matchBestSteamPromo("The Legend of Zelda: Tears of the Kingdom", candidates))
        assertNull(GameDatabaseClient.matchBestSteamPromo("Elden Ring", candidates))
    }
}
