package com.example

import com.example.data.model.AccountRuleProfile
import com.example.data.model.ActiveSession
import com.example.data.model.BillingCycle
import com.example.data.model.CrowdfundGoal
import com.example.data.model.DiscordTrigger
import com.example.data.model.EventType
import com.example.data.model.Family
import com.example.data.model.GameProgress
import com.example.data.model.GameStatus
import com.example.data.model.PlayLog
import com.example.data.model.QueueEntry
import com.example.data.model.QueueStatus
import com.example.data.model.RsvpStatus
import com.example.data.model.ScheduledEvent
import com.example.data.model.SettlementPayment
import com.example.data.model.SharedAccount
import com.example.data.model.Subscription
import com.example.data.model.WishlistItem
import com.example.data.model.WishlistVote
import com.example.domain.BadgesEngine
import com.example.domain.ConcurrencyEngine
import com.example.domain.DiscordWebhookEngine
import com.example.domain.PixEngine
import com.example.domain.QrCodeEncoder
import com.example.domain.RankingCategory
import com.example.domain.RankingEngine
import com.example.domain.RankingPeriod
import com.example.domain.SchedulingEngine
import com.example.domain.SettlementEngine
import com.example.domain.UsageHealth
import com.example.domain.UsageMeterEngine
import com.example.domain.WishlistEngine
import com.example.domain.formatBrlCents
import com.google.firebase.Timestamp
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.Date

class SquadVaultDomainEnginesTest {

    @Test
    fun concurrencyEngine_computesSlotsAndOfflineBypass() {
        val steamAcc = SharedAccount(
            id = "acc1",
            name = "Steam Principal",
            ruleProfile = AccountRuleProfile.STEAM_FAMILY.name,
            maxOnlineSlots = 1,
            allowOfflineBypass = true
        )
        val active = listOf(
            ActiveSession(id = "s1", accountId = "acc1", userId = "u1", offlineMode = false, status = "ACTIVE"),
            ActiveSession(id = "s2", accountId = "acc1", userId = "u2", offlineMode = true, status = "ACTIVE")
        )
        val availability = ConcurrencyEngine.evaluateAccount(steamAcc, active, emptyList(), currentUserId = "u3")
        assertEquals(1, availability.usedOnlineSlots)
        assertEquals(1, availability.offlineBypassCount)
        assertTrue(availability.canCheckInOffline)
        assertFalse(availability.canCheckInOnline)
    }

    @Test
    fun concurrencyEngine_promotesOldestFifoWaitingEntry() {
        val q1 = QueueEntry(id = "q1", accountId = "a1", userId = "u1", status = QueueStatus.WAITING.name, createdAt = Timestamp(Date(1000)))
        val q2 = QueueEntry(id = "q2", accountId = "a1", userId = "u2", status = QueueStatus.WAITING.name, createdAt = Timestamp(Date(2000)))
        val next = ConcurrencyEngine.nextFifoWaitingEntry(listOf(q2, q1), "a1")
        assertEquals("q1", next?.id)
    }

    @Test
    fun schedulingEngine_detectsOverlappingSlotReservations() {
        val start = 1_700_000_000_000L
        val existing = listOf(
            ScheduledEvent(
                id = "e1",
                type = EventType.SLOT_RESERVATION.name,
                title = "Reserva PSN",
                accountId = "acc1",
                startAt = Timestamp(Date(start)),
                durationMinutes = 60,
                rsvps = mapOf("u1" to RsvpStatus.GOING.name)
            )
        )
        val conflicts = SchedulingEngine.findOverlappingReservations(
            existingEvents = existing,
            accountId = "acc1",
            newStartMillis = start + 30 * 60_000L,
            newDurationMinutes = 60
        )
        assertEquals(1, conflicts.size)
        assertEquals("e1", conflicts.first().id)
    }

    @Test
    fun wishlistEngine_evaluatesRadarVotesAndCrowdfundSplit() {
        val item = WishlistItem(
            id = "w1",
            title = "Hades II",
            estimatedPriceCents = 8900,
            targetPriceCents = 9000,
            lowestHistoryCents = 8900,
            votes = mapOf("u1" to WishlistVote.FIRE.name, "u2" to WishlistVote.UP.name)
        )
        val radar = WishlistEngine.evaluatePriceRadar(item)
        assertTrue(radar.isAtOrBelowTarget)
        assertTrue(radar.isHistoricLow)
        assertEquals(5, WishlistEngine.hypeScore(item))

        val participants = WishlistEngine.buildEqualParticipants(listOf("u1", "u2", "u3"), 10000, buyerId = "u1")
        assertEquals(10000, participants.sumOf { it.shareCents })
        assertTrue(participants.first { it.userId == "u1" }.paid)
        assertFalse(participants.first { it.userId == "u2" }.paid)

        val goal = CrowdfundGoal(id = "cf1", totalCents = 10000, participants = participants.map { it.toMap() })
        val progress = WishlistEngine.evaluateCrowdfund(goal)
        assertEquals(1, progress.paidCount)
        assertFalse(progress.allPaid)
    }

    @Test
    fun wishlistEngine_recomputesParticipantsOnJoinAndLeave() {
        val initial = WishlistEngine.buildEqualParticipants(listOf("u1", "u2"), 20000, buyerId = "u1")
            .map { if (it.userId == "u2") it.copy(paid = true) else it }

        val afterJoin = WishlistEngine.recomputeParticipantsForJoin(initial, 20000, buyerId = "u1", joiningUid = "u3")
        assertEquals(3, afterJoin.size)
        assertEquals(20000, afterJoin.sumOf { it.shareCents })
        assertTrue(afterJoin.first { it.userId == "u2" }.paid)
        assertFalse(afterJoin.first { it.userId == "u3" }.paid)

        val afterLeave = WishlistEngine.recomputeParticipantsForLeave(afterJoin, 20000, buyerId = "u1", leavingUid = "u3")
        assertEquals(2, afterLeave.size)
        assertEquals(20000, afterLeave.sumOf { it.shareCents })
        assertEquals(10000, afterLeave.first { it.userId == "u1" }.shareCents)

        val customInit = WishlistEngine.buildParticipants(listOf("u1", "u2"), 30000, "u1", mapOf("u1" to 60.0, "u2" to 40.0))
        val customJoin = WishlistEngine.recomputeParticipantsForJoin(customInit, 30000, "u1", "u3")
        assertEquals(3, customJoin.size)
        assertEquals(30000, customJoin.sumOf { it.shareCents })
        assertEquals(10000, customJoin.first { it.userId == "u3" }.shareCents)

        val customLeave = WishlistEngine.recomputeParticipantsForLeave(customJoin, 30000, "u1", "u3")
        assertEquals(18000, customLeave.first { it.userId == "u1" }.shareCents)
        assertEquals(12000, customLeave.first { it.userId == "u2" }.shareCents)

        val solo = WishlistEngine.buildEqualParticipants(listOf("u1"), 10000, buyerId = "u1")
        assertTrue(WishlistEngine.recomputeParticipantsForLeave(solo, 10000, buyerId = "u1", leavingUid = "u1").isEmpty())
    }

    @Test
    fun settlementEngine_minimizesTransfersAndHandlesAnnualDiv12() {
        val subs = listOf(
            Subscription(
                id = "sub1",
                name = "PS Plus Anual",
                billingCycle = BillingCycle.ANNUAL.name,
                costCents = 36000, // 3000/month -> 1000 each
                payerId = "u1",
                participants = listOf("u1", "u2", "u3")
            )
        )
        val summary = SettlementEngine.calculateMonthlySettlement(subs, emptyList(), "2026-11")
        assertEquals(3000, summary.totalMonthlyCents)
        assertEquals(2, summary.pendingTransfers.size)
        assertEquals(2000, summary.pendingTransfers.sumOf { it.amountCents })

        // After u2 pays u1 1000 cents, only u3 owes u1
        val paid = listOf(
            SettlementPayment(id = "p1", monthKey = "2026-11", fromUserId = "u2", toUserId = "u1", amountCents = 1000)
        )
        val afterPayment = SettlementEngine.calculateMonthlySettlement(subs, paid, "2026-11")
        assertEquals(1, afterPayment.pendingTransfers.size)
        assertEquals("u3", afterPayment.pendingTransfers.first().fromUserId)
        assertEquals("R$ 10,00", formatBrlCents(1000))

        val usage = UsageMeterEngine.evaluateSubscriptionUsage(subs.first(), emptyList())
        assertEquals(UsageHealth.DORMANT, usage.health)
    }

    @Test
    fun settlementEngine_includesOpenGameSplitsAndExcludesPaidOrCompleted() {
        val participants = WishlistEngine.buildEqualParticipants(
            participantUids = listOf("u1", "u2", "u3"),
            totalCents = 15000,
            buyerId = "u1"
        )
        val openGoal = CrowdfundGoal(
            id = "cf_open",
            gameTitle = "Split Fiction",
            totalCents = 15000,
            buyerId = "u1",
            status = "OPEN",
            participants = participants.map { it.toMap() }
        )
        val completedGoal = CrowdfundGoal(
            id = "cf_done",
            gameTitle = "Hades II",
            totalCents = 9000,
            buyerId = "u2",
            status = "COMPLETED",
            participants = WishlistEngine.buildEqualParticipants(listOf("u1", "u2"), 9000, buyerId = "u2").map { it.toMap() }
        )

        val summary = SettlementEngine.calculateMonthlySettlement(
            subscriptions = emptyList(),
            payments = emptyList(),
            monthKey = "2026-11",
            crowdfundGoals = listOf(openGoal, completedGoal)
        )
        assertEquals(15000, summary.totalGamesSplitCents)
        assertEquals(10000, summary.netBalancesByUid["u1"])
        assertEquals(-5000, summary.netBalancesByUid["u2"])
        assertEquals(-5000, summary.netBalancesByUid["u3"])
        assertEquals(2, summary.pendingTransfers.size)

        // Mark u2 as paid on the game split -> only u3 still owes u1 5000 cents
        val updatedParticipants = participants.map {
            if (it.userId == "u2") it.copy(paid = true) else it
        }
        val partiallyPaidGoal = openGoal.copy(participants = updatedParticipants.map { it.toMap() })
        val afterMarkPaid = SettlementEngine.calculateMonthlySettlement(
            subscriptions = emptyList(),
            payments = emptyList(),
            monthKey = "2026-11",
            crowdfundGoals = listOf(partiallyPaidGoal)
        )
        assertEquals(15000, afterMarkPaid.totalGamesSplitCents)
        assertEquals(1, afterMarkPaid.pendingTransfers.size)
        assertEquals("u3", afterMarkPaid.pendingTransfers.first().fromUserId)
        assertEquals("u1", afterMarkPaid.pendingTransfers.first().toUserId)
        assertEquals(5000, afterMarkPaid.pendingTransfers.first().amountCents)
    }

    @Test
    fun settlementEngine_supportsPercentageSplitOnSubscriptionsAndGameSplitsWithoutLosingCents() {
        // 1) Percentage split on Subscription (60% / 25% / 15% of R$ 100,01 -> exact cent sum)
        val sub = Subscription(
            id = "sub_pct",
            name = "Game Pass Ultimate",
            billingCycle = BillingCycle.MONTHLY.name,
            costCents = 10001,
            payerId = "u1",
            participants = listOf("u1", "u2", "u3"),
            participantShares = mapOf("u1" to 60.0, "u2" to 25.0, "u3" to 15.0)
        )
        val shares = SettlementEngine.subscriptionSharesByUid(sub)
        assertEquals(10001, shares.values.sum())
        assertEquals(6001, shares["u1"])
        assertEquals(2500, shares["u2"])
        assertEquals(1500, shares["u3"])

        val summary = SettlementEngine.calculateMonthlySettlement(listOf(sub), emptyList(), "2026-11")
        assertEquals(4000, summary.netBalancesByUid["u1"])
        assertEquals(-2500, summary.netBalancesByUid["u2"])
        assertEquals(-1500, summary.netBalancesByUid["u3"])

        // 2) Percentage split on Game Split / Crowdfund (70% buyer, 30% friend of R$ 200,00)
        val pctParticipants = WishlistEngine.buildParticipants(
            participantUids = listOf("u1", "u2"),
            totalCents = 20000,
            buyerId = "u1",
            percentagesByUid = mapOf("u1" to 70.0, "u2" to 30.0)
        )
        assertEquals(20000, pctParticipants.sumOf { it.shareCents })
        val p1 = pctParticipants.first { it.userId == "u1" }
        val p2 = pctParticipants.first { it.userId == "u2" }
        assertEquals(14000, p1.shareCents)
        assertEquals(70.0, p1.sharePercent ?: 0.0, 0.01)
        assertTrue(p1.paid)
        assertEquals(6000, p2.shareCents)
        assertEquals(30.0, p2.sharePercent ?: 0.0, 0.01)
        assertFalse(p2.paid)

        val goal = CrowdfundGoal(
            id = "cf_pct",
            gameTitle = "Elden Ring",
            totalCents = 20000,
            buyerId = "u1",
            status = "OPEN",
            participants = pctParticipants.map { it.toMap() }
        )
        val gameSummary = SettlementEngine.calculateMonthlySettlement(
            subscriptions = emptyList(),
            payments = emptyList(),
            monthKey = "2026-11",
            crowdfundGoals = listOf(goal)
        )
        assertEquals(1, gameSummary.pendingTransfers.size)
        assertEquals("u2", gameSummary.pendingTransfers.first().fromUserId)
        assertEquals("u1", gameSummary.pendingTransfers.first().toUserId)
        assertEquals(6000, gameSummary.pendingTransfers.first().amountCents)
    }

    @Test
    fun pixEngine_generatesValidEmvPayloadWithCrc16AndQrMatrix() {
        val brCode = PixEngine.generateBrCode(
            pixKey = "squad@example.com",
            merchantName = "João Silva",
            merchantCity = "São Paulo",
            amountCents = 2550
        )
        assertTrue(brCode.startsWith("000201"))
        assertTrue(brCode.contains("br.gov.bcb.pix"))
        assertTrue(brCode.contains("540525.50"))
        assertTrue(brCode.contains("6304"))
        val payloadWithoutCrc = brCode.dropLast(4)
        val expectedCrc = PixEngine.crc16Ccitt(payloadWithoutCrc)
        assertEquals(expectedCrc, brCode.takeLast(4))

        val qr = QrCodeEncoder.encode(brCode)
        assertNotNull(qr)
        assertTrue(qr.size >= 21)
    }

    @Test
    fun rankingAndBadgesEngine_computesLeaderboardBadgesAndDiscordPayload() {
        val now = System.currentTimeMillis()
        val fam = Family(
            id = "f1",
            name = "Clã",
            memberUids = listOf("u1", "u2"),
            memberProfiles = mapOf(
                "u1" to mapOf("name" to "Alice", "handle" to "@alice"),
                "u2" to mapOf("name" to "Bob", "handle" to "@bob")
            )
        )
        val logs = listOf(
            PlayLog(id = "l1", userId = "u1", gameKey = "elden", gameTitle = "Elden Ring", durationMinutes = 1300, source = "session_timer", wasOnTime = true, playedAt = Timestamp(Date(now - 60_000L))),
            PlayLog(id = "l2", userId = "u2", gameKey = "hades", gameTitle = "Hades", durationMinutes = 120, source = "manual", playedAt = Timestamp(Date(now - 60_000L)))
        )
        val board = RankingEngine.computeLeaderboard(
            family = fam,
            category = RankingCategory.MARATONISTA,
            period = RankingPeriod.MONTHLY,
            playLogs = logs,
            accounts = emptyList(),
            crowdfunds = emptyList(),
            currentUserProgress = listOf(GameProgress(id = "elden", gameKey = "elden", status = GameStatus.PLATINADO.name)),
            currentUserId = "u1",
            nowMillis = now
        )
        assertEquals("u1", board.first().userId)
        assertEquals(1, board.first().rank)

        val badges = BadgesEngine.evaluateBadges("u1", logs, listOf(GameProgress(status = GameStatus.PLATINADO.name)), emptyList(), emptyList(), emptyList(), emptyList())
        assertEquals(8, badges.size)
        assertTrue(badges.first { it.badge.id == "maratonista" }.unlocked)
        assertTrue(badges.first { it.badge.id == "platinador" }.unlocked)

        val payload = DiscordWebhookEngine.buildPayloadJson("Clã", "🎮", DiscordTrigger.NEW_GAME, "Novo jogo", "Hades II")
        assertTrue(payload.contains("SquadVault"))
        assertTrue(payload.contains("Hades II"))
    }
}
