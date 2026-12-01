package com.example.widget

import android.appwidget.AppWidgetManager
import android.content.ComponentName
import android.content.Context
import android.os.Build
import com.example.data.model.CrowdfundStatus
import com.example.data.model.QueueStatus
import com.example.data.model.RsvpStatus
import com.example.domain.ConcurrencyEngine
import com.example.domain.SettlementEngine
import com.example.domain.formatBrlCents
import com.example.ui.SquadVaultUiState
import com.google.firebase.Firebase
import com.google.firebase.auth.auth
import org.json.JSONArray
import org.json.JSONObject
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

data class WidgetRowItem(
    val title: String,
    val subtitle: String,
    val pillText: String,
    val pillTone: String = "purple" // "green" | "amber" | "purple"
)

data class SquadWidgetSnapshot(
    val familyLabel: String = "SquadVault",
    val freeAccountsCount: Int = 0,
    val activeSessionsCount: Int = 0,
    val queueCount: Int = 0,
    val pendingTwoFaCount: Int = 0,
    val unreadChatCount: Int = 0,
    val monthlyPendingLabel: String = "R$ 0,00",
    val monthlyPendingSub: String = "Tudo quitado no mês",
    val activeCrowdfundLabel: String = "Nenhuma vaquinha ativa",
    val accountRows: List<WidgetRowItem> = emptyList(),
    val agendaRows: List<WidgetRowItem> = emptyList(),
    val financeRows: List<WidgetRowItem> = emptyList(),
    val squadRows: List<WidgetRowItem> = emptyList(),
    val updatedAtMillis: Long = System.currentTimeMillis()
)

object WidgetSnapshotStore {
    private const val PREFS_NAME = "squadvault_widget_store"
    private const val KEY_SNAPSHOT_JSON = "snapshot_json"
    private const val KEY_HUB_TAB_PREFIX = "hub_tab_"

    const val HUB_TAB_ACCOUNTS = 0
    const val HUB_TAB_AGENDA = 1
    const val HUB_TAB_FINANCE = 2
    const val HUB_TAB_SQUAD = 3

    fun saveSnapshot(context: Context, snapshot: SquadWidgetSnapshot) {
        val json = JSONObject().apply {
            put("familyLabel", snapshot.familyLabel)
            put("freeAccountsCount", snapshot.freeAccountsCount)
            put("activeSessionsCount", snapshot.activeSessionsCount)
            put("queueCount", snapshot.queueCount)
            put("pendingTwoFaCount", snapshot.pendingTwoFaCount)
            put("unreadChatCount", snapshot.unreadChatCount)
            put("monthlyPendingLabel", snapshot.monthlyPendingLabel)
            put("monthlyPendingSub", snapshot.monthlyPendingSub)
            put("activeCrowdfundLabel", snapshot.activeCrowdfundLabel)
            put("accountRows", encodeRows(snapshot.accountRows))
            put("agendaRows", encodeRows(snapshot.agendaRows))
            put("financeRows", encodeRows(snapshot.financeRows))
            put("squadRows", encodeRows(snapshot.squadRows))
            put("updatedAtMillis", snapshot.updatedAtMillis)
        }
        context.applicationContext
            .getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit()
            .putString(KEY_SNAPSHOT_JSON, json.toString())
            .apply()
    }

    fun clearSnapshot(context: Context) {
        context.applicationContext
            .getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit()
            .remove(KEY_SNAPSHOT_JSON)
            .apply()
    }

    fun loadSnapshot(context: Context): SquadWidgetSnapshot {
        val isSignedIn = runCatching { Firebase.auth.currentUser != null }.getOrDefault(false)
        if (!isSignedIn) {
            return signedOutSnapshot()
        }

        val raw = context.applicationContext
            .getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .getString(KEY_SNAPSHOT_JSON, null)
            ?: return defaultPlaceholderSnapshot()

        return runCatching {
            val obj = JSONObject(raw)
            SquadWidgetSnapshot(
                familyLabel = obj.optString("familyLabel", "SquadVault"),
                freeAccountsCount = obj.optInt("freeAccountsCount", 0),
                activeSessionsCount = obj.optInt("activeSessionsCount", 0),
                queueCount = obj.optInt("queueCount", 0),
                pendingTwoFaCount = obj.optInt("pendingTwoFaCount", 0),
                unreadChatCount = obj.optInt("unreadChatCount", 0),
                monthlyPendingLabel = obj.optString("monthlyPendingLabel", "R$ 0,00"),
                monthlyPendingSub = obj.optString("monthlyPendingSub", "Sem pendências"),
                activeCrowdfundLabel = obj.optString("activeCrowdfundLabel", "Sem vaquinha ativa"),
                accountRows = decodeRows(obj.optJSONArray("accountRows")),
                agendaRows = decodeRows(obj.optJSONArray("agendaRows")),
                financeRows = decodeRows(obj.optJSONArray("financeRows")),
                squadRows = decodeRows(obj.optJSONArray("squadRows")),
                updatedAtMillis = obj.optLong("updatedAtMillis", System.currentTimeMillis())
            )
        }.getOrElse { defaultPlaceholderSnapshot() }
    }

    fun getHubTab(context: Context, appWidgetId: Int): Int {
        return context.applicationContext
            .getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .getInt("$KEY_HUB_TAB_PREFIX$appWidgetId", HUB_TAB_ACCOUNTS)
            .coerceIn(HUB_TAB_ACCOUNTS, HUB_TAB_SQUAD)
    }

    fun setHubTab(context: Context, appWidgetId: Int, tabIndex: Int) {
        context.applicationContext
            .getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit()
            .putInt("$KEY_HUB_TAB_PREFIX$appWidgetId", tabIndex.coerceIn(HUB_TAB_ACCOUNTS, HUB_TAB_SQUAD))
            .apply()
    }

    fun buildSnapshotFromUiState(state: SquadVaultUiState): SquadWidgetSnapshot {
        val family = state.activeFamily
        val familyLabel = if (family != null) "${family.emoji} ${family.name}" else "SquadVault"
        val now = System.currentTimeMillis()
        val live = state.live

        var freeCount = 0
        val accountRows = live.accounts.take(4).map { acc ->
            val status = ConcurrencyEngine.evaluateAccount(
                account = acc,
                sessions = live.activeSessions,
                queueEntries = live.queueEntries,
                currentUserId = state.currentUserId,
                nowMillis = now
            )
            val isFree = status.canCheckInOnline
            if (isFree) freeCount++
            val activeSession = status.activeOnlineSessions.firstOrNull()
            val playerName = activeSession?.let { family?.memberSnapshot(it.userId)?.name ?: "Jogador" }
            val sub = when {
                activeSession != null -> {
                    val gamePart = activeSession.gameTitle?.takeIf { it.isNotBlank() }?.let { " · $it" }.orEmpty()
                    "${acc.parsedProfile().shortLabel} · $playerName$gamePart"
                }
                status.waitingQueue.isNotEmpty() -> "${acc.parsedProfile().shortLabel} · ${status.waitingQueue.size} na fila"
                else -> "${acc.parsedProfile().shortLabel} · ${status.statusLabel}"
            }
            val pill = when {
                status.offeredEntry?.userId == state.currentUserId -> "Sua vez"
                isFree -> "Livre"
                else -> "Em uso"
            }
            val tone = when {
                status.offeredEntry?.userId == state.currentUserId -> "purple"
                isFree -> "green"
                else -> "amber"
            }
            WidgetRowItem(title = acc.name, subtitle = sub, pillText = pill, pillTone = tone)
        }

        // Count all free accounts beyond the first 4
        if (live.accounts.size > 4) {
            live.accounts.drop(4).forEach { acc ->
                val status = ConcurrencyEngine.evaluateAccount(
                    account = acc,
                    sessions = live.activeSessions,
                    queueEntries = live.queueEntries,
                    currentUserId = state.currentUserId,
                    nowMillis = now
                )
                if (status.canCheckInOnline) freeCount++
            }
        }

        val activeSessionsCount = live.activeSessions.count { it.status == "ACTIVE" }
        val queueCount = live.queueEntries.count {
            it.parsedStatus() == QueueStatus.WAITING || it.parsedStatus() == QueueStatus.OFFERED
        }

        // Agenda rows
        val dateFmt = SimpleDateFormat("dd/MM HH:mm", Locale("pt", "BR"))
        val upcomingEvents = live.scheduledEvents
            .sortedBy { it.startAt?.toDate()?.time ?: Long.MAX_VALUE }
            .filter { (it.startAt?.toDate()?.time ?: Long.MAX_VALUE) >= now - 3_600_000L }
            .ifEmpty { live.scheduledEvents.sortedByDescending { it.startAt?.toDate()?.time ?: 0L } }

        val agendaRows = upcomingEvents.take(4).map { ev ->
            val whenStr = ev.startAt?.toDate()?.let { dateFmt.format(it) } ?: "Sem data"
            val goingCount = ev.rsvps.values.count { it.equals(RsvpStatus.GOING.name, ignoreCase = true) }
            val myRsvp = ev.rsvpFor(state.currentUserId)
            val voicePart = ev.voiceChannel?.takeIf { it.isNotBlank() }?.let { " · $it" }.orEmpty()
            WidgetRowItem(
                title = ev.title,
                subtitle = "$whenStr · $goingCount vou$voicePart",
                pillText = myRsvp?.label ?: "RSVP",
                pillTone = if (myRsvp == RsvpStatus.GOING) "green" else "purple"
            )
        }

        // Finance & Crowdfund rows
        val settlement = SettlementEngine.calculateMonthlySettlement(
            subscriptions = live.subscriptions,
            payments = live.settlementPayments,
            crowdfundGoals = live.crowdfundGoals
        )
        val totalPendingCents = settlement.pendingTransfers.sumOf { it.amountCents }
        val myBalanceCents = settlement.netBalancesByUid[state.currentUserId] ?: 0
        val monthlyPendingLabel = when {
            myBalanceCents < -1 -> formatBrlCents(-myBalanceCents)
            totalPendingCents > 0 -> formatBrlCents(totalPendingCents)
            else -> "R$ 0,00"
        }
        val monthlyPendingSub = when {
            myBalanceCents < -1 -> "Você deve na vaquinha"
            myBalanceCents > 1 -> "A receber: ${formatBrlCents(myBalanceCents)}"
            settlement.pendingTransfers.isNotEmpty() -> "${settlement.pendingTransfers.size} pendência(s) no mês"
            else -> "Vaquinha quitada ✓"
        }

        val openCrowdfunds = live.crowdfundGoals.filter { it.parsedStatus() == CrowdfundStatus.OPEN }
        val firstCrowdfund = openCrowdfunds.firstOrNull()
        val activeCrowdfundLabel = if (firstCrowdfund != null) {
            val parts = firstCrowdfund.parsedParticipants()
            val paid = parts.count { it.paid }
            "Vaquinha: ${firstCrowdfund.gameTitle} ($paid/${parts.size})"
        } else {
            "Assinaturas: ${live.subscriptions.size} ativa(s)"
        }

        val financeRows = buildList {
            settlement.pendingTransfers.take(2).forEach { tr ->
                val fromName = family?.memberSnapshot(tr.fromUserId)?.name ?: "Membro"
                val toName = family?.memberSnapshot(tr.toUserId)?.name ?: "Recebedor"
                add(
                    WidgetRowItem(
                        title = "$fromName → $toName",
                        subtitle = "Pix mensal pendente (${settlement.monthKey})",
                        pillText = formatBrlCents(tr.amountCents),
                        pillTone = "amber"
                    )
                )
            }
            openCrowdfunds.take(2).forEach { cf ->
                val parts = cf.parsedParticipants()
                val paid = parts.count { it.paid }
                add(
                    WidgetRowItem(
                        title = "Vaquinha · ${cf.gameTitle}",
                        subtitle = "${formatBrlCents(cf.totalCents)} total · $paid/${parts.size} pagos",
                        pillText = "$paid/${parts.size}",
                        pillTone = if (paid == parts.size && parts.isNotEmpty()) "green" else "purple"
                    )
                )
            }
            if (isEmpty()) {
                live.subscriptions.take(4).forEach { sub ->
                    val monthly = SettlementEngine.monthlyEquivalentCents(sub)
                    add(
                        WidgetRowItem(
                            title = sub.name,
                            subtitle = "${sub.participants.size} participante(s) · ${sub.parsedCycle().label}",
                            pillText = formatBrlCents(monthly),
                            pillTone = "green"
                        )
                    )
                }
            }
        }.take(4)

        // Squad / Chat / Ranking rows
        val squadRows = buildList {
            if (state.pendingTwoFactorCount > 0) {
                add(
                    WidgetRowItem(
                        title = "Código 2FA pendente!",
                        subtitle = "${state.pendingTwoFactorCount} pedido(s) aguardando sua resposta",
                        pillText = "2FA",
                        pillTone = "amber"
                    )
                )
            }
            live.chatMessages.sortedByDescending { it.createdAt?.toDate()?.time ?: 0L }.take(2).forEach { msg ->
                val sender = family?.memberSnapshot(msg.senderId)?.name ?: "Squad"
                add(
                    WidgetRowItem(
                        title = sender,
                        subtitle = msg.text.ifBlank { "Card interativo no chat" },
                        pillText = "Chat",
                        pillTone = "purple"
                    )
                )
            }
            val topPlayers = live.playLogs.groupBy { it.userId }
                .mapValues { (_, logs) -> logs.sumOf { it.durationMinutes } }
                .entries.sortedByDescending { it.value }
            topPlayers.firstOrNull()?.let { (uid, mins) ->
                val leaderName = family?.memberSnapshot(uid)?.name ?: "Líder"
                add(
                    WidgetRowItem(
                        title = "Líder do Ranking · $leaderName",
                        subtitle = "${mins / 60}h ${mins % 60}min registrados no Squad",
                        pillText = "🏆 #1",
                        pillTone = "green"
                    )
                )
            }
            if (size < 4 && live.games.isNotEmpty()) {
                add(
                    WidgetRowItem(
                        title = "Catálogo do Squad",
                        subtitle = "${live.games.size} jogo(s) compartilhados na família",
                        pillText = "${live.games.size} jogos",
                        pillTone = "purple"
                    )
                )
            }
        }.take(4)

        return SquadWidgetSnapshot(
            familyLabel = familyLabel,
            freeAccountsCount = freeCount,
            activeSessionsCount = activeSessionsCount,
            queueCount = queueCount,
            pendingTwoFaCount = state.pendingTwoFactorCount,
            unreadChatCount = state.unreadChatCount,
            monthlyPendingLabel = monthlyPendingLabel,
            monthlyPendingSub = monthlyPendingSub,
            activeCrowdfundLabel = activeCrowdfundLabel,
            accountRows = accountRows,
            agendaRows = agendaRows,
            financeRows = financeRows,
            squadRows = squadRows,
            updatedAtMillis = now
        )
    }

    private fun signedOutSnapshot(): SquadWidgetSnapshot {
        val loginRow = WidgetRowItem(
            title = "Faça login no SquadVault",
            subtitle = "Toque para entrar com Google e sincronizar seu grupo",
            pillText = "Entrar",
            pillTone = "purple"
        )
        return SquadWidgetSnapshot(
            familyLabel = "SquadVault",
            freeAccountsCount = 0,
            activeSessionsCount = 0,
            queueCount = 0,
            pendingTwoFaCount = 0,
            unreadChatCount = 0,
            monthlyPendingLabel = "—",
            monthlyPendingSub = "Faça login para ver",
            activeCrowdfundLabel = "Entre com Google no app",
            accountRows = listOf(loginRow),
            agendaRows = listOf(loginRow),
            financeRows = listOf(loginRow),
            squadRows = listOf(loginRow)
        )
    }

    private fun defaultPlaceholderSnapshot(): SquadWidgetSnapshot = SquadWidgetSnapshot(
        familyLabel = "SquadVault",
        freeAccountsCount = 0,
        activeSessionsCount = 0,
        queueCount = 0,
        pendingTwoFaCount = 0,
        unreadChatCount = 0,
        monthlyPendingLabel = "—",
        monthlyPendingSub = "Abra o app para sincronizar",
        activeCrowdfundLabel = "Sem vaquinhas sincronizadas",
        accountRows = emptyList(),
        agendaRows = emptyList(),
        financeRows = emptyList(),
        squadRows = emptyList()
    )

    private fun encodeRows(rows: List<WidgetRowItem>): JSONArray {
        val arr = JSONArray()
        rows.forEach { item ->
            arr.put(
                JSONObject().apply {
                    put("t", item.title)
                    put("s", item.subtitle)
                    put("p", item.pillText)
                    put("c", item.pillTone)
                }
            )
        }
        return arr
    }

    private fun decodeRows(arr: JSONArray?): List<WidgetRowItem> {
        if (arr == null) return emptyList()
        return List(arr.length()) { idx ->
            val obj = arr.optJSONObject(idx) ?: JSONObject()
            WidgetRowItem(
                title = obj.optString("t", ""),
                subtitle = obj.optString("s", ""),
                pillText = obj.optString("p", ""),
                pillTone = obj.optString("c", "purple")
            )
        }
    }
}

object SquadWidgetUpdater {
    fun syncAndRefresh(context: Context, state: SquadVaultUiState) {
        if (state.isLoading) return
        val snapshot = WidgetSnapshotStore.buildSnapshotFromUiState(state)
        WidgetSnapshotStore.saveSnapshot(context, snapshot)
        updateAll(context)
    }

    fun clearAndRefresh(context: Context) {
        WidgetSnapshotStore.clearSnapshot(context)
        updateAll(context)
    }

    fun updateAll(context: Context) {
        val appCtx = context.applicationContext
        val manager = AppWidgetManager.getInstance(appCtx)
        SquadStatusSmallWidget.updateAllWidgets(appCtx, manager)
        SquadAccountsMediumWidget.updateAllWidgets(appCtx, manager)
        SquadAgendaFinanceWidget.updateAllWidgets(appCtx, manager)
        SquadHubLargeWidget.updateAllWidgets(appCtx, manager)
    }

    fun requestPinWidget(context: Context, providerClass: Class<*>): Boolean {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) return false
        val manager = AppWidgetManager.getInstance(context)
        if (!manager.isRequestPinAppWidgetSupported) return false
        val provider = ComponentName(context, providerClass)
        return runCatching {
            manager.requestPinAppWidget(provider, null, null)
        }.getOrDefault(false)
    }
}
