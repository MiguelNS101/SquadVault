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
    ): List<CrowdfundParticipant> {
        if (participantUids.isEmpty()) return emptyList()
        val count = participantUids.size
        val baseShare = totalCents / count
        var remainder = totalCents % count
        return participantUids.map { uid ->
            val extra = if (remainder > 0) {
                remainder--
                1
            } else 0
            CrowdfundParticipant(
                userId = uid,
                shareCents = (baseShare + extra).coerceAtLeast(1),
                paid = uid == buyerId
            )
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
