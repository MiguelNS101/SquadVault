package com.example.widget

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.graphics.Color
import android.view.View
import android.widget.RemoteViews
import com.example.MainActivity
import com.example.R
import com.example.ui.SquadTab

internal object WidgetIntentFactory {
    fun openTabPendingIntent(context: Context, tab: SquadTab, requestCode: Int): PendingIntent {
        val intent = Intent(context, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP
            putExtra(MainActivity.EXTRA_OPEN_TAB, tab.name)
        }
        return PendingIntent.getActivity(
            context,
            requestCode,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
    }

    fun pillBackgroundRes(tone: String): Int = when (tone) {
        "green" -> R.drawable.widget_bg_pill_green
        "amber" -> R.drawable.widget_bg_pill_amber
        else -> R.drawable.widget_bg_pill_inactive
    }

    fun pillTextColor(tone: String): Int = when (tone) {
        "green" -> Color.parseColor("#A6E3A1")
        "amber" -> Color.parseColor("#F9E2AF")
        else -> Color.parseColor("#CBA6F7")
    }
}

/**
 * 1) Small Individual Widget (2x2):
 * Compact quick status with Free Slots, Active Sessions, and 2FA/Chat alerts pill.
 */
class SquadStatusSmallWidget : AppWidgetProvider() {
    override fun onUpdate(context: Context, appWidgetManager: AppWidgetManager, appWidgetIds: IntArray) {
        appWidgetIds.forEach { id -> updateWidget(context, appWidgetManager, id) }
    }

    companion object {
        fun updateAllWidgets(context: Context, manager: AppWidgetManager) {
            val ids = manager.getAppWidgetIds(ComponentName(context, SquadStatusSmallWidget::class.java))
            ids.forEach { id -> updateWidget(context, manager, id) }
        }

        fun updateWidget(context: Context, manager: AppWidgetManager, appWidgetId: Int) {
            val snap = WidgetSnapshotStore.loadSnapshot(context)
            val views = RemoteViews(context.packageName, R.layout.widget_squad_small)

            views.setTextViewText(R.id.widget_small_family, snap.familyLabel)
            views.setTextViewText(R.id.widget_small_free_count, snap.freeAccountsCount.toString())
            views.setTextViewText(R.id.widget_small_busy_count, snap.activeSessionsCount.toString())
            views.setTextViewText(
                R.id.widget_small_alerts,
                "2FA: ${snap.pendingTwoFaCount} · Chat: ${snap.unreadChatCount}"
            )

            views.setOnClickPendingIntent(
                R.id.widget_small_root,
                WidgetIntentFactory.openTabPendingIntent(context, SquadTab.ACCOUNTS, 1001 + appWidgetId)
            )
            views.setOnClickPendingIntent(
                R.id.widget_small_alerts,
                WidgetIntentFactory.openTabPendingIntent(context, SquadTab.CHAT, 1501 + appWidgetId)
            )

            manager.updateAppWidget(appWidgetId, views)
        }
    }
}

/**
 * 2) Medium Accounts & Slots Widget (4x2):
 * Live list of up to 3 shared accounts with platform status & active player info.
 */
class SquadAccountsMediumWidget : AppWidgetProvider() {
    override fun onUpdate(context: Context, appWidgetManager: AppWidgetManager, appWidgetIds: IntArray) {
        appWidgetIds.forEach { id -> updateWidget(context, appWidgetManager, id) }
    }

    companion object {
        fun updateAllWidgets(context: Context, manager: AppWidgetManager) {
            val ids = manager.getAppWidgetIds(ComponentName(context, SquadAccountsMediumWidget::class.java))
            ids.forEach { id -> updateWidget(context, manager, id) }
        }

        fun updateWidget(context: Context, manager: AppWidgetManager, appWidgetId: Int) {
            val snap = WidgetSnapshotStore.loadSnapshot(context)
            val views = RemoteViews(context.packageName, R.layout.widget_squad_accounts)

            views.setTextViewText(R.id.widget_accounts_title, "Contas · ${snap.familyLabel}")
            views.setTextViewText(R.id.widget_accounts_badge, "${snap.freeAccountsCount} livres")

            val rows = snap.accountRows.ifEmpty {
                listOf(WidgetRowItem("Nenhuma conta cadastrada", "Toque para adicionar no SquadVault", "Criar", "purple"))
            }

            bindRow(
                views, rows.getOrNull(0),
                R.id.widget_acc_row_1, R.id.widget_acc_1_title, R.id.widget_acc_1_sub, R.id.widget_acc_1_pill
            )
            bindRow(
                views, rows.getOrNull(1),
                R.id.widget_acc_row_2, R.id.widget_acc_2_title, R.id.widget_acc_2_sub, R.id.widget_acc_2_pill
            )
            bindRow(
                views, rows.getOrNull(2),
                R.id.widget_acc_row_3, R.id.widget_acc_3_title, R.id.widget_acc_3_sub, R.id.widget_acc_3_pill
            )

            views.setOnClickPendingIntent(
                R.id.widget_accounts_root,
                WidgetIntentFactory.openTabPendingIntent(context, SquadTab.ACCOUNTS, 2001 + appWidgetId)
            )
            manager.updateAppWidget(appWidgetId, views)
        }

        private fun bindRow(
            views: RemoteViews,
            item: WidgetRowItem?,
            rowId: Int,
            titleId: Int,
            subId: Int,
            pillId: Int
        ) {
            if (item == null) {
                views.setViewVisibility(rowId, View.GONE)
                return
            }
            views.setViewVisibility(rowId, View.VISIBLE)
            views.setTextViewText(titleId, item.title)
            views.setTextViewText(subId, item.subtitle)
            views.setTextViewText(pillId, item.pillText)
            views.setInt(pillId, "setBackgroundResource", WidgetIntentFactory.pillBackgroundRes(item.pillTone))
            views.setTextColor(pillId, WidgetIntentFactory.pillTextColor(item.pillTone))
        }
    }
}

/**
 * 3) Medium Split Widget: Agenda Co-op + Rateio & Pix (4x2):
 * Dual-pane dashboard with independent deep links on Left (Agenda) and Right (Rateio/Pix).
 */
class SquadAgendaFinanceWidget : AppWidgetProvider() {
    override fun onUpdate(context: Context, appWidgetManager: AppWidgetManager, appWidgetIds: IntArray) {
        appWidgetIds.forEach { id -> updateWidget(context, appWidgetManager, id) }
    }

    companion object {
        fun updateAllWidgets(context: Context, manager: AppWidgetManager) {
            val ids = manager.getAppWidgetIds(ComponentName(context, SquadAgendaFinanceWidget::class.java))
            ids.forEach { id -> updateWidget(context, manager, id) }
        }

        fun updateWidget(context: Context, manager: AppWidgetManager, appWidgetId: Int) {
            val snap = WidgetSnapshotStore.loadSnapshot(context)
            val views = RemoteViews(context.packageName, R.layout.widget_squad_agenda_finance)

            views.setTextViewText(R.id.widget_af_header, "Agenda & Pix · ${snap.familyLabel}")

            val ev1 = snap.agendaRows.getOrNull(0)
            val ev2 = snap.agendaRows.getOrNull(1)
            views.setTextViewText(R.id.widget_af_event_1_title, ev1?.title ?: "Sem jogatinas marcadas")
            views.setTextViewText(R.id.widget_af_event_1_meta, ev1?.subtitle ?: "Toque para agendar co-op")

            if (ev2 != null) {
                views.setViewVisibility(R.id.widget_af_event_2_title, View.VISIBLE)
                views.setViewVisibility(R.id.widget_af_event_2_meta, View.VISIBLE)
                views.setTextViewText(R.id.widget_af_event_2_title, ev2.title)
                views.setTextViewText(R.id.widget_af_event_2_meta, ev2.subtitle)
            } else {
                views.setViewVisibility(R.id.widget_af_event_2_title, View.GONE)
                views.setViewVisibility(R.id.widget_af_event_2_meta, View.GONE)
            }

            views.setTextViewText(R.id.widget_af_finance_amount, snap.monthlyPendingLabel)
            views.setTextViewText(R.id.widget_af_finance_label, snap.monthlyPendingSub)
            views.setTextViewText(R.id.widget_af_crowdfund_pill, snap.activeCrowdfundLabel)

            views.setOnClickPendingIntent(
                R.id.widget_af_left_agenda,
                WidgetIntentFactory.openTabPendingIntent(context, SquadTab.AGENDA, 3001 + appWidgetId)
            )
            views.setOnClickPendingIntent(
                R.id.widget_af_right_finance,
                WidgetIntentFactory.openTabPendingIntent(context, SquadTab.SETTLEMENT, 3501 + appWidgetId)
            )
            manager.updateAppWidget(appWidgetId, views)
        }
    }
}

/**
 * 4) Large Interactive Multi-Tab Hub Widget (4x4, Resizable):
 * Switch directly on the Home Screen between 4 screens: Contas, Agenda, Pix, and Squad!
 */
class SquadHubLargeWidget : AppWidgetProvider() {

    override fun onUpdate(context: Context, appWidgetManager: AppWidgetManager, appWidgetIds: IntArray) {
        appWidgetIds.forEach { id -> updateWidget(context, appWidgetManager, id) }
    }

    override fun onReceive(context: Context, intent: Intent) {
        super.onReceive(context, intent)
        val manager = AppWidgetManager.getInstance(context)
        when (intent.action) {
            ACTION_SELECT_TAB -> {
                val widgetId = intent.getIntExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, AppWidgetManager.INVALID_APPWIDGET_ID)
                val tabIndex = intent.getIntExtra(EXTRA_TAB_INDEX, WidgetSnapshotStore.HUB_TAB_ACCOUNTS)
                if (widgetId != AppWidgetManager.INVALID_APPWIDGET_ID) {
                    WidgetSnapshotStore.setHubTab(context, widgetId, tabIndex)
                    updateWidget(context, manager, widgetId)
                }
            }
            ACTION_REFRESH -> {
                updateAllWidgets(context, manager)
            }
        }
    }

    companion object {
        const val ACTION_SELECT_TAB = "com.example.widget.ACTION_HUB_SELECT_TAB"
        const val ACTION_REFRESH = "com.example.widget.ACTION_HUB_REFRESH"
        const val EXTRA_TAB_INDEX = "extra_hub_tab_index"

        fun updateAllWidgets(context: Context, manager: AppWidgetManager) {
            val ids = manager.getAppWidgetIds(ComponentName(context, SquadHubLargeWidget::class.java))
            ids.forEach { id -> updateWidget(context, manager, id) }
        }

        fun updateWidget(context: Context, manager: AppWidgetManager, appWidgetId: Int) {
            val snap = WidgetSnapshotStore.loadSnapshot(context)
            val activeTab = WidgetSnapshotStore.getHubTab(context, appWidgetId)
            val views = RemoteViews(context.packageName, R.layout.widget_squad_hub_large)

            views.setTextViewText(R.id.widget_hub_family, snap.familyLabel)
            views.setTextViewText(
                R.id.widget_hub_subtitle,
                "${snap.freeAccountsCount} livres · ${snap.activeSessionsCount} jogando · ${snap.queueCount} na fila"
            )
            views.setTextViewText(
                R.id.widget_hub_footer_info,
                "2FA: ${snap.pendingTwoFaCount} · Chat: ${snap.unreadChatCount} · Pix: ${snap.monthlyPendingLabel}"
            )

            // Style & wire the 4 interactive tab pills
            val tabs = listOf(
                R.id.widget_hub_tab_accounts to WidgetSnapshotStore.HUB_TAB_ACCOUNTS,
                R.id.widget_hub_tab_agenda to WidgetSnapshotStore.HUB_TAB_AGENDA,
                R.id.widget_hub_tab_finance to WidgetSnapshotStore.HUB_TAB_FINANCE,
                R.id.widget_hub_tab_squad to WidgetSnapshotStore.HUB_TAB_SQUAD
            )
            tabs.forEach { (viewId, tabIdx) ->
                val isSelected = tabIdx == activeTab
                views.setInt(
                    viewId,
                    "setBackgroundResource",
                    if (isSelected) R.drawable.widget_bg_pill_active else R.drawable.widget_bg_pill_inactive
                )
                views.setTextColor(
                    viewId,
                    if (isSelected) Color.parseColor("#11111B") else Color.parseColor("#CDD6F4")
                )
                views.setOnClickPendingIntent(
                    viewId,
                    createTabSwitchIntent(context, appWidgetId, tabIdx)
                )
            }

            // Refresh button
            val refreshIntent = Intent(context, SquadHubLargeWidget::class.java).apply {
                action = ACTION_REFRESH
            }
            val refreshPending = PendingIntent.getBroadcast(
                context,
                4900 + appWidgetId,
                refreshIntent,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )
            views.setOnClickPendingIntent(R.id.widget_hub_refresh, refreshPending)

            // Select rows & target deep-link tab based on active Hub screen
            val (rows, targetAppTab, emptyTitle) = when (activeTab) {
                WidgetSnapshotStore.HUB_TAB_AGENDA -> Triple(snap.agendaRows, SquadTab.AGENDA, "Nenhuma jogatina agendada")
                WidgetSnapshotStore.HUB_TAB_FINANCE -> Triple(snap.financeRows, SquadTab.SETTLEMENT, "Nenhuma assinatura ou pendência")
                WidgetSnapshotStore.HUB_TAB_SQUAD -> Triple(snap.squadRows, SquadTab.CHAT, "Sem alertas recentes no Squad")
                else -> Triple(snap.accountRows, SquadTab.ACCOUNTS, "Nenhuma conta cadastrada")
            }

            val displayRows = rows.ifEmpty {
                listOf(WidgetRowItem(emptyTitle, "Toque em Abrir para configurar no SquadVault", "Abrir", "purple"))
            }

            val openIntent = WidgetIntentFactory.openTabPendingIntent(
                context,
                targetAppTab,
                4000 + appWidgetId * 10 + activeTab
            )
            views.setOnClickPendingIntent(R.id.widget_hub_open_btn, openIntent)
            views.setOnClickPendingIntent(R.id.widget_hub_logo, openIntent)

            bindHubRow(
                views, displayRows.getOrNull(0), openIntent,
                R.id.widget_hub_row_1, R.id.widget_hub_r1_title, R.id.widget_hub_r1_sub, R.id.widget_hub_r1_pill
            )
            bindHubRow(
                views, displayRows.getOrNull(1), openIntent,
                R.id.widget_hub_row_2, R.id.widget_hub_r2_title, R.id.widget_hub_r2_sub, R.id.widget_hub_r2_pill
            )
            bindHubRow(
                views, displayRows.getOrNull(2), openIntent,
                R.id.widget_hub_row_3, R.id.widget_hub_r3_title, R.id.widget_hub_r3_sub, R.id.widget_hub_r3_pill
            )
            bindHubRow(
                views, displayRows.getOrNull(3), openIntent,
                R.id.widget_hub_row_4, R.id.widget_hub_r4_title, R.id.widget_hub_r4_sub, R.id.widget_hub_r4_pill
            )

            manager.updateAppWidget(appWidgetId, views)
        }

        private fun createTabSwitchIntent(context: Context, appWidgetId: Int, tabIndex: Int): PendingIntent {
            val intent = Intent(context, SquadHubLargeWidget::class.java).apply {
                action = ACTION_SELECT_TAB
                putExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, appWidgetId)
                putExtra(EXTRA_TAB_INDEX, tabIndex)
            }
            return PendingIntent.getBroadcast(
                context,
                5000 + appWidgetId * 10 + tabIndex,
                intent,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )
        }

        private fun bindHubRow(
            views: RemoteViews,
            item: WidgetRowItem?,
            clickIntent: PendingIntent,
            rowId: Int,
            titleId: Int,
            subId: Int,
            pillId: Int
        ) {
            if (item == null) {
                views.setViewVisibility(rowId, View.GONE)
                return
            }
            views.setViewVisibility(rowId, View.VISIBLE)
            views.setTextViewText(titleId, item.title)
            views.setTextViewText(subId, item.subtitle)
            views.setTextViewText(pillId, item.pillText)
            views.setInt(pillId, "setBackgroundResource", WidgetIntentFactory.pillBackgroundRes(item.pillTone))
            views.setTextColor(pillId, WidgetIntentFactory.pillTextColor(item.pillTone))
            views.setOnClickPendingIntent(rowId, clickIntent)
        }
    }
}
