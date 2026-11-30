package com.example.domain

import com.example.data.model.CrowdfundGoal
import com.example.data.model.CrowdfundStatus
import com.example.data.model.Family
import com.example.data.model.GameProgress
import com.example.data.model.GameStatus
import com.example.data.model.PlayLog
import com.example.data.model.RsvpStatus
import com.example.data.model.ScheduledEvent
import com.example.data.model.SettlementPayment
import com.example.data.model.SharedAccount
import java.util.Calendar
import java.util.concurrent.TimeUnit

enum class RankingPeriod(val label: String) {
    WEEKLY("Semanal"),
    MONTHLY("Mensal"),
    ANNUAL("Anual")
}

enum class RankingCategory(val label: String, val unitLabel: String) {
    MARATONISTA("Maratonista", "h"),
    CACADOR_CREDITOS("Caçador de Créditos", "zerados"),
    PLATINADOR("Platinador", "platinas"),
    MECENAS("Mecenas do Grupo", "vaquinhas/contas"),
    PONTUALIDADE("Pontualidade", "% no prazo")
}

data class LeaderboardEntry(
    val userId: String,
    val displayName: String,
    val handle: String,
    val avatarColorHex: String,
    val score: Double,
    val formattedValue: String,
    val rank: Int
)

enum class SquadBadge(
    val id: String,
    val title: String,
    val emoji: String,
    val description: String
) {
    CORUJA("coruja", "Coruja", "🦉", "Jogou na madrugada (00h–05h)"),
    MECENAS("mecenas", "Mecenas", "💎", "Compartilha conta ou patrocinou vaquinha"),
    RELOGIO_SUICO("relogio_suico", "Relógio Suíço", "⏱️", "90%+ de check-outs no prazo"),
    PLATINADOR("platinador", "Platinador", "🏆", "Platinou pelo menos 1 jogo"),
    CRITICO("critico", "Crítico da Família", "✍️", "Publicou 2+ reviews com nota"),
    MARATONISTA("maratonista", "Maratonista", "🔥", "Acumulou 20h+ registradas"),
    ESPIRITO_COOP("espirito_coop", "Espírito Co-op", "🤝", "Confirmou 2+ jogatinas Co-op"),
    PARCEIRO_RATEIO("parceiro_rateio", "Parceiro de Rateio", "💸", "Acertou rateio em dia no mês")
}

data class BadgeStatus(
    val badge: SquadBadge,
    val unlocked: Boolean,
    val progressLabel: String
)

data class SquadWrappedData(
    val year: Int,
    val totalMinutes: Int,
    val topGameTitle: String,
    val topGameMinutes: Int,
    val gamesBeaten: Int,
    val gamesPlatinated: Int,
    val punctualityPct: Int,
    val coopEventsJoined: Int,
    val unlockedBadgesCount: Int,
    val favoritePartnerName: String
)

object RankingEngine {

    private fun cutoffMillis(period: RankingPeriod, nowMillis: Long): Long {
        val days = when (period) {
            RankingPeriod.WEEKLY -> 7L
            RankingPeriod.MONTHLY -> 30L
            RankingPeriod.ANNUAL -> 365L
        }
        return nowMillis - TimeUnit.DAYS.toMillis(days)
    }

    fun computeLeaderboard(
        family: Family,
        category: RankingCategory,
        period: RankingPeriod,
        playLogs: List<PlayLog>,
        accounts: List<SharedAccount>,
        crowdfunds: List<CrowdfundGoal>,
        currentUserProgress: List<GameProgress>,
        currentUserId: String,
        nowMillis: Long = System.currentTimeMillis()
    ): List<LeaderboardEntry> {
        val cutoff = cutoffMillis(period, nowMillis)
        val filteredLogs = playLogs.filter { (it.playedAt?.toDate()?.time ?: 0L) >= cutoff }

        val rawEntries = family.allMembers().map { member ->
            val uid = member.uid
            val userLogs = filteredLogs.filter { it.userId == uid }

            val (score, formatted) = when (category) {
                RankingCategory.MARATONISTA -> {
                    val mins = userLogs.sumOf { it.durationMinutes }
                    val hrs = mins / 60.0
                    hrs to String.format("%.1fh", hrs)
                }
                RankingCategory.CACADOR_CREDITOS -> {
                    val count = if (uid == currentUserId) {
                        currentUserProgress.count {
                            val st = it.parsedStatus()
                            (st == GameStatus.ZERADO || st == GameStatus.PLATINADO) &&
                                ((it.beatenAt?.toDate()?.time ?: it.updatedAt?.toDate()?.time ?: nowMillis) >= cutoff)
                        }
                    } else {
                        // Count distinct games logged > 180 min as proxy for squad mates
                        userLogs.groupBy { it.gameKey }.count { (_, logs) -> logs.sumOf { it.durationMinutes } >= 180 }
                    }
                    count.toDouble() to "$count jogos"
                }
                RankingCategory.PLATINADOR -> {
                    val count = if (uid == currentUserId) {
                        currentUserProgress.count { it.parsedStatus() == GameStatus.PLATINADO }
                    } else {
                        userLogs.groupBy { it.gameKey }.count { (_, logs) -> logs.sumOf { it.durationMinutes } >= 600 }
                    }
                    count.toDouble() to "$count platinas"
                }
                RankingCategory.MECENAS -> {
                    val ownedAccounts = accounts.count { it.ownerId == uid }
                    val paidCrowdfunds = crowdfunds.count { goal ->
                        goal.parsedStatus() != CrowdfundStatus.CANCELLED &&
                            goal.parsedParticipants().any { it.userId == uid && it.paid }
                    }
                    val total = ownedAccounts * 2 + paidCrowdfunds
                    total.toDouble() to "$total pts"
                }
                RankingCategory.PONTUALIDADE -> {
                    val sessionLogs = userLogs.filter { it.source == "session_timer" }
                    val pct = if (sessionLogs.isEmpty()) 100.0
                    else (sessionLogs.count { it.wasOnTime }.toDouble() / sessionLogs.size) * 100.0
                    pct to "${pct.toInt()}%"
                }
            }

            LeaderboardEntry(
                userId = uid,
                displayName = member.name,
                handle = member.handle,
                avatarColorHex = member.avatarColorHex,
                score = score,
                formattedValue = formatted,
                rank = 1
            )
        }

        return rawEntries
            .sortedByDescending { it.score }
            .mapIndexed { index, entry -> entry.copy(rank = index + 1) }
    }
}

object BadgesEngine {

    fun evaluateBadges(
        userId: String,
        playLogs: List<PlayLog>,
        gameProgress: List<GameProgress>,
        accounts: List<SharedAccount>,
        crowdfunds: List<CrowdfundGoal>,
        events: List<ScheduledEvent>,
        payments: List<SettlementPayment>
    ): List<BadgeStatus> {
        val myLogs = playLogs.filter { it.userId == userId }
        val totalMinutes = myLogs.sumOf { it.durationMinutes }

        val nightLogs = myLogs.count { log ->
            val cal = Calendar.getInstance().apply {
                timeInMillis = log.playedAt?.toDate()?.time ?: return@count false
            }
            cal.get(Calendar.HOUR_OF_DAY) in 0..5
        }

        val ownsAccountOrFunded = accounts.any { it.ownerId == userId } ||
            crowdfunds.any { goal -> goal.parsedParticipants().any { it.userId == userId && it.paid } }

        val sessionLogs = myLogs.filter { it.source == "session_timer" }
        val onTimePct = if (sessionLogs.isEmpty()) 0 else (sessionLogs.count { it.wasOnTime } * 100) / sessionLogs.size
        val swissUnlocked = sessionLogs.isNotEmpty() && onTimePct >= 90

        val platinums = gameProgress.count { it.parsedStatus() == GameStatus.PLATINADO }
        val reviews = gameProgress.count { it.rating > 0 && !it.review.isNullOrBlank() }
        val coopJoined = events.count { it.rsvpFor(userId) == RsvpStatus.GOING }
        val settled = payments.count { it.fromUserId == userId || it.toUserId == userId }

        return listOf(
            BadgeStatus(SquadBadge.CORUJA, nightLogs >= 1, "$nightLogs sessões na madrugada"),
            BadgeStatus(SquadBadge.MECENAS, ownsAccountOrFunded, if (ownsAccountOrFunded) "Patrocinador ativo" else "Compartilhe 1 conta ou vaquinha"),
            BadgeStatus(SquadBadge.RELOGIO_SUICO, swissUnlocked, if (sessionLogs.isEmpty()) "0 sessões medidas" else "$onTimePct% no prazo"),
            BadgeStatus(SquadBadge.PLATINADOR, platinums >= 1, "$platinums platina(s)"),
            BadgeStatus(SquadBadge.CRITICO, reviews >= 2, "$reviews/2 reviews"),
            BadgeStatus(SquadBadge.MARATONISTA, totalMinutes >= 1200, "${totalMinutes / 60}h / 20h"),
            BadgeStatus(SquadBadge.ESPIRITO_COOP, coopJoined >= 2, "$coopJoined/2 jogatinas"),
            BadgeStatus(SquadBadge.PARCEIRO_RATEIO, settled >= 1, "$settled acerto(s)")
        )
    }

    fun computeWrapped(
        userId: String,
        family: Family?,
        playLogs: List<PlayLog>,
        gameProgress: List<GameProgress>,
        events: List<ScheduledEvent>,
        badges: List<BadgeStatus>,
        year: Int = Calendar.getInstance().get(Calendar.YEAR)
    ): SquadWrappedData {
        val myLogs = playLogs.filter { it.userId == userId }
        val totalMinutes = myLogs.sumOf { it.durationMinutes }
        val byGame = myLogs.groupBy { it.gameTitle }.mapValues { (_, list) -> list.sumOf { it.durationMinutes } }
        val topGame = byGame.maxByOrNull { it.value }
        val sessionLogs = myLogs.filter { it.source == "session_timer" }
        val punctuality = if (sessionLogs.isEmpty()) 100 else (sessionLogs.count { it.wasOnTime } * 100) / sessionLogs.size
        val beaten = gameProgress.count {
            it.parsedStatus() == GameStatus.ZERADO || it.parsedStatus() == GameStatus.PLATINADO
        }
        val platinated = gameProgress.count { it.parsedStatus() == GameStatus.PLATINADO }
        val coopCount = events.count { it.rsvpFor(userId) == RsvpStatus.GOING }

        val partnerUid = events
            .filter { it.rsvpFor(userId) == RsvpStatus.GOING }
            .flatMap { ev -> ev.rsvps.filter { it.key != userId && it.value == RsvpStatus.GOING.name }.keys }
            .groupingBy { it }
            .eachCount()
            .maxByOrNull { it.value }
            ?.key

        val partnerName = if (partnerUid != null && family != null) {
            family.memberSnapshot(partnerUid).name
        } else {
            family?.allMembers()?.firstOrNull { it.uid != userId }?.name ?: "Seu Squad"
        }

        return SquadWrappedData(
            year = year,
            totalMinutes = totalMinutes,
            topGameTitle = topGame?.key ?: "Nenhum jogo registrado ainda",
            topGameMinutes = topGame?.value ?: 0,
            gamesBeaten = beaten,
            gamesPlatinated = platinated,
            punctualityPct = punctuality,
            coopEventsJoined = coopCount,
            unlockedBadgesCount = badges.count { it.unlocked },
            favoritePartnerName = partnerName
        )
    }
}
