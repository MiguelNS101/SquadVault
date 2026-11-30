package com.example.domain

import com.example.data.model.AccountRuleProfile
import com.example.data.model.ActiveSession
import com.example.data.model.CatalogGame
import com.example.data.model.QueueEntry
import com.example.data.model.QueueStatus
import com.example.data.model.SharedAccount
import java.util.concurrent.TimeUnit

data class AccountSlotStatus(
    val accountId: String,
    val totalOnlineSlots: Int,
    val usedOnlineSlots: Int,
    val offlineBypassCount: Int,
    val activeOnlineSessions: List<ActiveSession>,
    val activeOfflineSessions: List<ActiveSession>,
    val waitingQueue: List<QueueEntry>,
    val offeredEntry: QueueEntry?,
    val canCheckInOnline: Boolean,
    val canCheckInOffline: Boolean,
    val isPrimaryHolderFree: Boolean,
    val statusLabel: String
)

object ConcurrencyEngine {

    const val QUEUE_OFFER_MINUTES = 10L
    const val GRACE_NUDGE_MINUTES = 10L
    const val TWO_FACTOR_TTL_MINUTES = 5L
    const val SWITCH_VIRTUAL_LOAN_DAYS = 14L

    fun evaluateAccount(
        account: SharedAccount,
        sessions: List<ActiveSession>,
        queueEntries: List<QueueEntry>,
        currentUserId: String,
        nowMillis: Long = System.currentTimeMillis()
    ): AccountSlotStatus {
        val profile = account.parsedProfile()
        val liveSessions = sessions.filter { it.accountId == account.id && it.status == "ACTIVE" }
        val activeOffline = liveSessions.filter { it.offlineMode }
        val activeOnline = liveSessions.filter { !it.offlineMode }

        val validQueue = queueEntries
            .filter { it.accountId == account.id }
            .sortedBy { it.createdAt?.toDate()?.time ?: Long.MAX_VALUE }

        val offered = validQueue.firstOrNull {
            it.parsedStatus() == QueueStatus.OFFERED &&
                (it.offerExpiresAt?.toDate()?.time ?: Long.MAX_VALUE) > nowMillis
        }
        val waiting = validQueue.filter { it.parsedStatus() == QueueStatus.WAITING }

        val isPrimaryHolder = !account.primaryConsoleHolderId.isNullOrBlank() &&
            account.primaryConsoleHolderId == currentUserId &&
            (profile == AccountRuleProfile.PSN_PRIMARY_SECONDARY || profile == AccountRuleProfile.XBOX_HOME_DIRECT)

        val onlineOccupiedByNonPrimary = activeOnline.count { session ->
            val sessionIsPrimary = !account.primaryConsoleHolderId.isNullOrBlank() &&
                session.userId == account.primaryConsoleHolderId &&
                (profile == AccountRuleProfile.PSN_PRIMARY_SECONDARY || profile == AccountRuleProfile.XBOX_HOME_DIRECT)
            !sessionIsPrimary
        }

        val totalSlots = when (profile) {
            AccountRuleProfile.STREAMING_POOL -> account.maxOnlineSlots.coerceAtLeast(1)
            AccountRuleProfile.STEAM_FAMILY -> account.maxOnlineSlots.coerceAtLeast(1)
            AccountRuleProfile.PSN_PRIMARY_SECONDARY,
            AccountRuleProfile.XBOX_HOME_DIRECT,
            AccountRuleProfile.SWITCH_VIRTUAL_CARD,
            AccountRuleProfile.SWITCH_CLASSIC -> 1
        }

        val blockedByOffer = offered != null && offered.userId != currentUserId
        val hasFreeOnlineSlot = isPrimaryHolder || (!blockedByOffer && onlineOccupiedByNonPrimary < totalSlots)

        val canOffline = when (profile) {
            AccountRuleProfile.STEAM_FAMILY,
            AccountRuleProfile.SWITCH_CLASSIC -> account.allowOfflineBypass
            else -> false
        }

        val statusLabel = when {
            offered != null && offered.userId == currentUserId -> "Sua vez! Oferta ativa"
            offered != null -> "Oferta pendente na fila"
            isPrimaryHolder -> "Livre (Console Principal)"
            onlineOccupiedByNonPrimary < totalSlots -> {
                val free = totalSlots - onlineOccupiedByNonPrimary
                if (totalSlots > 1) "$free/$totalSlots telas livres" else "Disponível"
            }
            profile == AccountRuleProfile.SWITCH_VIRTUAL_CARD -> "Cartão emprestado (14d)"
            else -> "Ocupado (${waiting.size} na fila)"
        }

        return AccountSlotStatus(
            accountId = account.id,
            totalOnlineSlots = totalSlots,
            usedOnlineSlots = onlineOccupiedByNonPrimary,
            offlineBypassCount = activeOffline.size,
            activeOnlineSessions = activeOnline,
            activeOfflineSessions = activeOffline,
            waitingQueue = waiting,
            offeredEntry = offered,
            canCheckInOnline = hasFreeOnlineSlot,
            canCheckInOffline = canOffline,
            isPrimaryHolderFree = isPrimaryHolder,
            statusLabel = statusLabel
        )
    }

    fun evaluateGameCopyAvailability(
        game: CatalogGame,
        accounts: List<SharedAccount>,
        sessions: List<ActiveSession>
    ): Pair<Int, Int> {
        val copies = game.parsedCopies()
        if (copies.isEmpty()) return 0 to 0
        val totalSeats = copies.sumOf { it.seats.coerceAtLeast(1) }
        val activeSessionsForGame = sessions.filter {
            it.status == "ACTIVE" && !it.offlineMode &&
                (it.gameId == game.id || it.gameTitle.equals(game.title, ignoreCase = true))
        }
        val usedSeats = activeSessionsForGame.size.coerceAtMost(totalSeats)
        val freeSeats = (totalSeats - usedSeats).coerceAtLeast(0)
        return freeSeats to totalSeats
    }

    fun computeSessionWasOnTime(session: ActiveSession, endedAtMillis: Long): Boolean {
        val estimatedEnd = session.estimatedEndAt?.toDate()?.time ?: return true
        // 5-minute tolerance buffer
        return endedAtMillis <= estimatedEnd + TimeUnit.MINUTES.toMillis(5)
    }

    fun computeDurationMinutes(session: ActiveSession, endedAtMillis: Long): Int {
        val started = session.startedAt?.toDate()?.time ?: return 15
        val diff = ((endedAtMillis - started) / 60_000L).toInt()
        return diff.coerceIn(1, 50_000)
    }

    fun isGraceExpired(session: ActiveSession, nowMillis: Long = System.currentTimeMillis()): Boolean {
        val grace = session.graceDeadlineAt?.toDate()?.time ?: return false
        return nowMillis >= grace
    }

    fun computeLoanExpiryMillis(profile: AccountRuleProfile, nowMillis: Long = System.currentTimeMillis()): Long? {
        return if (profile == AccountRuleProfile.SWITCH_VIRTUAL_CARD) {
            nowMillis + TimeUnit.DAYS.toMillis(SWITCH_VIRTUAL_LOAN_DAYS)
        } else {
            null
        }
    }

    fun nextFifoWaitingEntry(
        queueEntries: List<QueueEntry>,
        accountId: String,
        excludingEntryId: String? = null
    ): QueueEntry? {
        return queueEntries
            .filter {
                it.accountId == accountId &&
                    it.parsedStatus() == QueueStatus.WAITING &&
                    it.id != excludingEntryId
            }
            .minByOrNull { it.createdAt?.toDate()?.time ?: Long.MAX_VALUE }
    }
}
