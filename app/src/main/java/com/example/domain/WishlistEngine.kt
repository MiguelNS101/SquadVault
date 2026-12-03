package com.example.domain

import com.example.data.model.CrowdfundGoal
import com.example.data.model.CrowdfundParticipant
import com.example.data.model.WishlistItem
import com.example.data.model.WishlistVote

data class PriceRadarStatus(
    val isAtOrBelowTarget: Boolean,
    val isHistoricLow: Boolean,
    val discountFromEstimatedPct: Int,
    val badgeText: String
)

data class CrowdfundProgress(
    val paidCents: Int,
    val totalCents: Int,
    val paidCount: Int,
    val totalParticipants: Int,
    val progressFraction: Float,
    val allPaid: Boolean
)

object WishlistEngine {

    fun evaluatePriceRadar(item: WishlistItem): PriceRadarStatus {
        val est = item.estimatedPriceCents
        val target = item.targetPriceCents
        val low = item.lowestHistoryCents
        val atTarget = target > 0 && est in 1..target
        val historicLow = low > 0 && est in 1..low
        val pct = if (est > 0 && target in 1 until est) {
            (((est - target).toDouble() / est) * 100.0).toInt()
        } else 0

        val badge = when {
            historicLow -> "Menor histórico!"
            atTarget -> "No preço alvo!"
            target > 0 -> "Meta: -${pct}%"
            else -> "Monitorando"
        }
        return PriceRadarStatus(atTarget, historicLow, pct, badge)
    }

    fun hypeScore(item: WishlistItem): Int {
        return item.votes.values.sumOf { raw ->
            WishlistVote.entries.firstOrNull { it.name == raw }?.weight ?: 0
        }
    }

    fun voteCounts(item: WishlistItem): Map<WishlistVote, Int> {
        val counts = mutableMapOf(
            WishlistVote.FIRE to 0,
            WishlistVote.UP to 0,
            WishlistVote.EYES to 0
        )
        item.votes.values.forEach { raw ->
            val v = WishlistVote.entries.firstOrNull { it.name == raw }
            if (v != null) counts[v] = (counts[v] ?: 0) + 1
        }
        return counts
    }

    fun buildEqualParticipants(
        participantUids: List<String>,
        totalCents: Int,
        buyerId: String
    ): List<CrowdfundParticipant> = buildParticipants(
        participantUids = participantUids,
        totalCents = totalCents,
        buyerId = buyerId,
        percentagesByUid = null
    )

    fun buildParticipants(
        participantUids: List<String>,
        totalCents: Int,
        buyerId: String,
        percentagesByUid: Map<String, Double>? = null
    ): List<CrowdfundParticipant> {
        val distinct = participantUids.distinct()
        if (distinct.isEmpty()) return emptyList()
        val hasCustom = !percentagesByUid.isNullOrEmpty() && percentagesByUid.values.any { it > 0.0 }
        val allocated = SettlementEngine.allocateCentsByPercentage(
            totalCents = totalCents.coerceAtLeast(1),
            participantUids = distinct,
            percentagesByUid = percentagesByUid.takeIf { hasCustom }
        )
        val totalPct = percentagesByUid?.filterKeys { it in distinct }?.values?.filter { it > 0.0 }?.sum() ?: 0.0
        return distinct.mapNotNull { uid ->
            val share = allocated[uid] ?: 0
            if (hasCustom && share <= 0) return@mapNotNull null
            val pct = if (hasCustom && totalPct > 0.0) {
                val raw = ((percentagesByUid?.get(uid) ?: 0.0) / totalPct) * 100.0
                kotlin.math.round(raw * 10.0) / 10.0
            } else null
            CrowdfundParticipant(
                userId = uid,
                shareCents = share.coerceAtLeast(1),
                paid = uid == buyerId,
                sharePercent = pct
            )
        }
    }

    fun recomputeParticipantsForJoin(
        existing: List<CrowdfundParticipant>,
        totalCents: Int,
        buyerId: String,
        joiningUid: String
    ): List<CrowdfundParticipant> {
        val cleanUid = joiningUid.trim()
        if (cleanUid.isBlank()) return existing
        if (existing.any { it.userId == cleanUid }) return existing

        val paidByUid = existing.associate { it.userId to it.paid }
        val nextUids = existing.map { it.userId } + cleanUid
        val hasCustomPct = existing.any { (it.sharePercent ?: 0.0) > 0.0 }

        val weights: Map<String, Double>? = if (hasCustomPct && existing.isNotEmpty()) {
            val map = linkedMapOf<String, Double>()
            var sum = 0.0
            existing.forEach { p ->
                val w = when {
                    p.shareCents > 0 -> p.shareCents.toDouble()
                    (p.sharePercent ?: 0.0) > 0.0 -> p.sharePercent!!
                    else -> 100.0 / existing.size.toDouble()
                }
                map[p.userId] = w
                sum += w
            }
            map[cleanUid] = sum / existing.size.toDouble()
            map
        } else null

        return buildParticipants(nextUids, totalCents, buyerId, weights).map { p ->
            p.copy(paid = paidByUid[p.userId] ?: (p.userId == buyerId))
        }
    }

    fun recomputeParticipantsForLeave(
        existing: List<CrowdfundParticipant>,
        totalCents: Int,
        buyerId: String,
        leavingUid: String
    ): List<CrowdfundParticipant> {
        val remaining = existing.filterNot { it.userId == leavingUid }
        if (remaining.isEmpty()) return emptyList()

        val paidByUid = remaining.associate { it.userId to it.paid }
        val remainingUids = remaining.map { it.userId }
        val hasCustomPct = remaining.any { (it.sharePercent ?: 0.0) > 0.0 }

        val weights: Map<String, Double>? = if (hasCustomPct) {
            remaining.associate { p ->
                val w = when {
                    p.shareCents > 0 -> p.shareCents.toDouble()
                    (p.sharePercent ?: 0.0) > 0.0 -> p.sharePercent!!
                    else -> 100.0 / remaining.size.toDouble()
                }
                p.userId to w
            }
        } else null

        return buildParticipants(remainingUids, totalCents, buyerId, weights).map { p ->
            p.copy(paid = paidByUid[p.userId] ?: (p.userId == buyerId))
        }
    }

    fun evaluateCrowdfund(goal: CrowdfundGoal): CrowdfundProgress {
        val list = goal.parsedParticipants()
        val paidCents = list.filter { it.paid }.sumOf { it.shareCents }
        val total = goal.totalCents.coerceAtLeast(1)
        val paidCount = list.count { it.paid }
        val fraction = (paidCents.toFloat() / total.toFloat()).coerceIn(0f, 1f)
        return CrowdfundProgress(
            paidCents = paidCents,
            totalCents = total,
            paidCount = paidCount,
            totalParticipants = list.size,
            progressFraction = fraction,
            allPaid = list.isNotEmpty() && paidCount == list.size
        )
    }
}
