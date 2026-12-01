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
    val progressLabel: String,
    val progressFraction: Float = if (unlocked) 1f else 0f
)

data class MemberProfileStats(
    val totalMinutes: Int,
    val beatenCount: Int,
    val platinatedCount: Int,
    val lentMinutes: Int,
    val punctualityPct: Int,
    val onTimeSessions: Int,
    val totalTimedSessions: Int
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

    fun computeMemberProfileStats(
        userId: String,
        isCurrentUser: Boolean,
        playLogs: List<PlayLog>,
        gameProgress: List<GameProgress>,
        accounts: List<SharedAccount>
    ): MemberProfileStats {
        val userLogs = playLogs.filter { it.userId == userId }
        val totalMinutes = userLogs.sumOf { it.durationMinutes }

        val ownedAccountIds = accounts.filter { it.ownerId == userId }.map { it.id }.toSet()
        val lentMinutes = playLogs
            .filter { it.userId != userId && it.accountId != null && it.accountId in ownedAccountIds }
            .sumOf { it.durationMinutes }

        val sessionLogs = userLogs.filter { it.source == "session_timer" }
        val onTimeCount = sessionLogs.count { it.wasOnTime }
        val punctualityPct = if (sessionLogs.isEmpty()) 100 else (onTimeCount * 100) / sessionLogs.size

        val beatenCount = if (isCurrentUser) {
            gameProgress.count {
                val st = it.parsedStatus()
                st == GameStatus.ZERADO || st == GameStatus.PLATINADO
            }
        } else {
            userLogs.groupBy { it.gameKey }.count { (_, logs) -> logs.sumOf { it.durationMinutes } >= 180 }
        }

        val platinatedCount = if (isCurrentUser) {
            gameProgress.count { it.parsedStatus() == GameStatus.PLATINADO }
        } else {
            userLogs.groupBy { it.gameKey }.count { (_, logs) -> logs.sumOf { it.durationMinutes } >= 600 }
        }

        return MemberProfileStats(
            totalMinutes = totalMinutes,
            beatenCount = beatenCount,
            platinatedCount = platinatedCount,
            lentMinutes = lentMinutes,
            punctualityPct = punctualityPct,
            onTimeSessions = onTimeCount,
            totalTimedSessions = sessionLogs.size
        )
    }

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

        val ownedAccountIds = accounts.filter { it.ownerId == userId }.map { it.id }.toSet()
        val lentMinutes = playLogs
            .filter { it.userId != userId && it.accountId != null && it.accountId in ownedAccountIds }
            .sumOf { it.durationMinutes }
        val lentHours = lentMinutes / 60
        val ownsAccountOrFunded = ownedAccountIds.isNotEmpty() ||
            crowdfunds.any { goal -> goal.parsedParticipants().any { it.userId == userId && it.paid } }
        val mecenasUnlocked = ownsAccountOrFunded || lentHours >= 5
        val mecenasLabel = when {
            lentHours > 0 -> "${lentHours}h / 5h emprestadas"
            ownsAccountOrFunded -> "Patrocinador ativo"
            else -> "0h / 5h emprestadas"
        }
        val mecenasFraction = when {
            mecenasUnlocked -> 1f
            else -> (lentMinutes / 300f).coerceIn(0f, 1f)
        }

        val sessionLogs = myLogs.filter { it.source == "session_timer" }
        val onTimePct = if (sessionLogs.isEmpty()) 0 else (sessionLogs.count { it.wasOnTime } * 100) / sessionLogs.size
        val swissUnlocked = sessionLogs.isNotEmpty() && onTimePct >= 90

        val platinums = gameProgress.count { it.parsedStatus() == GameStatus.PLATINADO }
        val reviews = gameProgress.count { it.rating > 0 && !it.review.isNullOrBlank() }
        val coopJoined = events.count { it.rsvpFor(userId) == RsvpStatus.GOING }
        val settled = payments.count { it.fromUserId == userId || it.toUserId == userId }

        return listOf(
            BadgeStatus(
                badge = SquadBadge.CORUJA,
                unlocked = nightLogs >= 1,
                progressLabel = "$nightLogs sessão(ões) na madrugada",
                progressFraction = if (nightLogs >= 1) 1f else 0f
            ),
            BadgeStatus(
                badge = SquadBadge.MECENAS,
                unlocked = mecenasUnlocked,
                progressLabel = mecenasLabel,
                progressFraction = mecenasFraction
            ),
            BadgeStatus(
                badge = SquadBadge.RELOGIO_SUICO,
                unlocked = swissUnlocked,
                progressLabel = if (sessionLogs.isEmpty()) "0 sessões medidas" else "$onTimePct% em ${sessionLogs.size} sessões",
                progressFraction = if (sessionLogs.isEmpty()) 0f else (onTimePct / 90f).coerceIn(0f, 1f)
            ),
            BadgeStatus(
                badge = SquadBadge.PLATINADOR,
                unlocked = platinums >= 1,
                progressLabel = "$platinums platina(s) conquistada(s)",
                progressFraction = if (platinums >= 1) 1f else 0f
            ),
            BadgeStatus(
                badge = SquadBadge.CRITICO,
                unlocked = reviews >= 2,
                progressLabel = "$reviews/2 reviews publicadas",
                progressFraction = (reviews / 2f).coerceIn(0f, 1f)
            ),
            BadgeStatus(
                badge = SquadBadge.MARATONISTA,
                unlocked = totalMinutes >= 1200,
                progressLabel = "${totalMinutes / 60}h / 20h registradas",
                progressFraction = (totalMinutes / 1200f).coerceIn(0f, 1f)
            ),
            BadgeStatus(
                badge = SquadBadge.ESPIRITO_COOP,
                unlocked = coopJoined >= 2,
                progressLabel = "$coopJoined/2 jogatinas Co-op",
                progressFraction = (coopJoined / 2f).coerceIn(0f, 1f)
            ),
            BadgeStatus(
                badge = SquadBadge.PARCEIRO_RATEIO,
                unlocked = settled >= 1,
                progressLabel = "$settled acerto(s) confirmado(s)",
                progressFraction = if (settled >= 1) 1f else 0f
            )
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
