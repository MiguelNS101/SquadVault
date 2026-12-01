package com.example.domain

import com.example.data.model.BillingCycle
import com.example.data.model.CrowdfundGoal
import com.example.data.model.CrowdfundStatus
import com.example.data.model.PlayLog
import com.example.data.model.SettlementPayment
import com.example.data.model.Subscription
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.concurrent.TimeUnit
import kotlin.math.min

data class SettlementTransfer(
    val fromUserId: String,
    val toUserId: String,
    val amountCents: Int
)

data class MonthlySettlementSummary(
    val monthKey: String,
    val totalMonthlyCents: Int,
    val totalGamesSplitCents: Int = 0,
    val netBalancesByUid: Map<String, Int>,
    val pendingTransfers: List<SettlementTransfer>,
    val paidPayments: List<SettlementPayment>
)

enum class UsageHealth(val label: String) {
    ACTIVE("Uso saudável"),
    LOW("Baixo uso"),
    DORMANT("Parada há 30+ dias")
}

data class SubscriptionUsageStatus(
    val subscriptionId: String,
    val monthlyEquivalentCents: Int,
    val perParticipantCents: Int,
    val daysSinceLastUse: Int?,
    val health: UsageHealth
)

object SettlementEngine {

    fun currentMonthKey(nowMillis: Long = System.currentTimeMillis()): String {
        val fmt = SimpleDateFormat("yyyy-MM", Locale.US)
        return fmt.format(Date(nowMillis))
    }

    fun monthlyEquivalentCents(subscription: Subscription): Int {
        return when (subscription.parsedCycle()) {
            BillingCycle.MONTHLY -> subscription.costCents
            BillingCycle.ANNUAL -> (subscription.costCents + 6) / 12 // rounded integer cents
        }
    }

    /**
     * Allocates [totalCents] across [participantUids] either equally (when [percentagesByUid] is null/empty)
     * or proportionally to positive percentages using the Largest Remainder (Hamilton) method so that
     * allocated centavos always sum exactly to [totalCents].
     */
    fun allocateCentsByPercentage(
        totalCents: Int,
        participantUids: List<String>,
        percentagesByUid: Map<String, Double>? = null
    ): Map<String, Int> {
        val unique = participantUids.distinct()
        if (unique.isEmpty() || totalCents <= 0) return emptyMap()

        val validWeights = percentagesByUid
            ?.filterKeys { it in unique }
            ?.filterValues { it.isFinite() && it > 0.0 }
            .orEmpty()
        val weightSum = validWeights.values.sum()

        if (validWeights.isEmpty() || weightSum <= 0.0) {
            val base = totalCents / unique.size
            var rem = totalCents % unique.size
            return unique.associateWith {
                base + if (rem > 0) {
                    rem--
                    1
                } else 0
            }
        }

        val activeUids = unique.filter { (validWeights[it] ?: 0.0) > 0.0 }
        val exactPairs = activeUids.mapIndexed { index, uid ->
            val exact = totalCents.toDouble() * ((validWeights[uid] ?: 0.0) / weightSum)
            val floored = kotlin.math.floor(exact).toInt()
            Triple(uid, floored, exact - floored) to index
        }
        val allocated = LinkedHashMap<String, Int>(unique.size)
        unique.forEach { allocated[it] = 0 }
        exactPairs.forEach { (triple, _) -> allocated[triple.first] = triple.second }

        var remainingCents = totalCents - exactPairs.sumOf { it.first.second }
        val sortedByRemainder = exactPairs.sortedWith(
            compareByDescending<Pair<Triple<String, Int, Double>, Int>> { it.first.third }
                .thenBy { it.second }
        )
        var idx = 0
        while (remainingCents > 0 && sortedByRemainder.isNotEmpty()) {
            val uid = sortedByRemainder[idx % sortedByRemainder.size].first.first
            allocated[uid] = (allocated[uid] ?: 0) + 1
            remainingCents--
            idx++
        }
        return allocated
    }

    fun subscriptionSharesByUid(subscription: Subscription): Map<String, Int> {
        val participants = subscription.participants.distinct()
        if (participants.isEmpty()) return emptyMap()
        val monthlyCost = monthlyEquivalentCents(subscription)
        val custom = subscription.participantShares.takeIf { subscription.hasCustomShares() }
        return allocateCentsByPercentage(monthlyCost, participants, custom)
    }

    fun calculateMonthlySettlement(
        subscriptions: List<Subscription>,
        payments: List<SettlementPayment>,
        monthKey: String = currentMonthKey(),
        crowdfundGoals: List<CrowdfundGoal> = emptyList()
    ): MonthlySettlementSummary {
        val monthPayments = payments.filter { it.monthKey == monthKey }
        val balances = mutableMapOf<String, Int>()
        var totalMonthly = 0
        var totalGamesSplit = 0

        subscriptions.forEach { sub ->
            val participants = sub.participants.distinct()
            if (participants.isEmpty()) return@forEach
            val monthlyCost = monthlyEquivalentCents(sub)
            totalMonthly += monthlyCost

            // Payer is credited the full monthly cost
            balances[sub.payerId] = (balances[sub.payerId] ?: 0) + monthlyCost

            // Each participant is debited their equal or percentage share
            val shares = subscriptionSharesByUid(sub)
            shares.forEach { (uid, share) ->
                if (share > 0) {
                    balances[uid] = (balances[uid] ?: 0) - share
                }
            }
        }

        // Reflect unpaid shares from open Game Splits / Vaquinhas directly in net balances
        crowdfundGoals
            .filter { it.parsedStatus() == CrowdfundStatus.OPEN }
            .forEach { goal ->
                totalGamesSplit += goal.totalCents
                val buyerUid = goal.buyerId
                if (buyerUid.isBlank()) return@forEach
                goal.parsedParticipants().forEach { participant ->
                    if (!participant.paid && participant.userId != buyerUid && participant.shareCents > 0) {
                        balances[buyerUid] = (balances[buyerUid] ?: 0) + participant.shareCents
                        balances[participant.userId] = (balances[participant.userId] ?: 0) - participant.shareCents
                    }
                }
            }

        // Apply recorded settlement payments for this month
        monthPayments.forEach { pay ->
            balances[pay.fromUserId] = (balances[pay.fromUserId] ?: 0) + pay.amountCents
            balances[pay.toUserId] = (balances[pay.toUserId] ?: 0) - pay.amountCents
        }

        val transfers = computeMinimumTransfers(balances)
        return MonthlySettlementSummary(
            monthKey = monthKey,
            totalMonthlyCents = totalMonthly,
            totalGamesSplitCents = totalGamesSplit,
            netBalancesByUid = balances,
            pendingTransfers = transfers,
            paidPayments = monthPayments
        )
    }

    fun computeMinimumTransfers(netBalances: Map<String, Int>): List<SettlementTransfer> {
        val debtors = netBalances.entries
            .filter { it.value < -1 }
            .map { it.key to (-it.value) }
            .sortedByDescending { it.second }
            .toMutableList()

        val creditors = netBalances.entries
            .filter { it.value > 1 }
            .map { it.key to it.value }
            .sortedByDescending { it.second }
            .toMutableList()

        val result = mutableListOf<SettlementTransfer>()
        var dIdx = 0
        var cIdx = 0

        while (dIdx < debtors.size && cIdx < creditors.size) {
            val (debtorUid, debt) = debtors[dIdx]
            val (creditorUid, credit) = creditors[cIdx]
            val settled = min(debt, credit)
            if (settled > 0) {
                result.add(SettlementTransfer(debtorUid, creditorUid, settled))
            }
            val newDebt = debt - settled
            val newCredit = credit - settled
            debtors[dIdx] = debtorUid to newDebt
            creditors[cIdx] = creditorUid to newCredit
            if (newDebt == 0) dIdx++
            if (newCredit == 0) cIdx++
        }
        return result
    }
}

object UsageMeterEngine {

    fun evaluateSubscriptionUsage(
        subscription: Subscription,
        playLogs: List<PlayLog>,
        nowMillis: Long = System.currentTimeMillis()
    ): SubscriptionUsageStatus {
        val monthly = SettlementEngine.monthlyEquivalentCents(subscription)
        val count = subscription.participants.size.coerceAtLeast(1)
        val perPerson = monthly / count

        val manualTs = subscription.manualLastUsedAt?.toDate()?.time
        val matchingLogTs = playLogs
            .filter { it.userId in subscription.participants }
            .mapNotNull { it.playedAt?.toDate()?.time }
            .maxOrNull()

        val lastUseTs = listOfNotNull(manualTs, matchingLogTs).maxOrNull()
        val daysSince = lastUseTs?.let {
            TimeUnit.MILLISECONDS.toDays((nowMillis - it).coerceAtLeast(0L)).toInt()
        }

        val health = when {
            daysSince == null || daysSince >= 30 -> UsageHealth.DORMANT
            daysSince >= 14 -> UsageHealth.LOW
            else -> UsageHealth.ACTIVE
        }

        return SubscriptionUsageStatus(
            subscriptionId = subscription.id,
            monthlyEquivalentCents = monthly,
            perParticipantCents = perPerson,
            daysSinceLastUse = daysSince,
            health = health
        )
    }
}

fun formatBrlCents(cents: Int): String {
    val abs = kotlin.math.abs(cents)
    val reais = abs / 100
    val centavos = abs % 100
    val prefix = if (cents < 0) "-R$ " else "R$ "
    return "$prefix$reais,${centavos.toString().padStart(2, '0')}"
}
