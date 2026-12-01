package com.example.ui.modals

import android.widget.Toast
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AddToHomeScreen
import androidx.compose.material.icons.rounded.Widgets
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.ui.SquadVaultUiState
import com.example.ui.components.StatusPill
import com.example.ui.theme.LocalSquadColors
import com.example.widget.SquadAccountsMediumWidget
import com.example.widget.SquadAgendaFinanceWidget
import com.example.widget.SquadHubLargeWidget
import com.example.widget.SquadStatusSmallWidget
import com.example.widget.SquadWidgetUpdater
import com.example.widget.WidgetRowItem
import com.example.widget.WidgetSnapshotStore

@Composable
fun WidgetsSettingsTab(state: SquadVaultUiState) {
    val context = LocalContext.current
    val ext = LocalSquadColors.current
    val snapshot = remember(state) { WidgetSnapshotStore.buildSnapshotFromUiState(state) }
    var previewHubTab by remember { mutableIntStateOf(WidgetSnapshotStore.HUB_TAB_ACCOUNTS) }

    fun pinWidget(label: String, providerClass: Class<*>) {
        SquadWidgetUpdater.syncAndRefresh(context, state)
        val requested = SquadWidgetUpdater.requestPinWidget(context, providerClass)
        val msg = if (requested) {
            "Confirme para fixar \"$label\" na tela inicial."
        } else {
            "Segure o dedo na tela inicial → Widgets → SquadVault para adicionar \"$label\"."
        }
        Toast.makeText(context, msg, Toast.LENGTH_LONG).show()
    }

    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Icon(
                imageVector = Icons.Rounded.Widgets,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.primary,
                modifier = Modifier.size(18.dp)
            )
            Spacer(Modifier.width(6.dp))
            Text(
                text = "4 tamanhos de Widgets (2×2 até Hub 4×4)",
                style = MaterialTheme.typography.titleSmall
            )
        }
        Text(
            text = "Fixe diretamente abaixo ou adicione pela tela inicial do Android. Todos os widgets atualizam automaticamente com sua família ativa.",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )

        // 1. Small 2x2
        WidgetPreviewCard(
            title = "Status Rápido",
            sizeBadge = "2×2 Pequeno",
            subtitle = "Slots livres, sessões ativas e contador 2FA/Chat.",
            testTag = "pin_widget_small_btn",
            onPin = { pinWidget("Status Rápido 2×2", SquadStatusSmallWidget::class.java) }
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                MiniMetricBox(
                    value = snapshot.freeAccountsCount.toString(),
                    label = "Livres",
                    highlight = ext.statusAvailable,
                    modifier = Modifier.weight(1f)
                )
                MiniMetricBox(
                    value = snapshot.activeSessionsCount.toString(),
                    label = "Jogando",
                    highlight = ext.statusInUse,
                    modifier = Modifier.weight(1f)
                )
                MiniMetricBox(
                    value = "${snapshot.pendingTwoFaCount}/${snapshot.unreadChatCount}",
                    label = "2FA · Chat",
                    highlight = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.weight(1f)
                )
            }
        }

        // 2. Medium Accounts 4x2
        WidgetPreviewCard(
            title = "Contas & Slots",
            sizeBadge = "4×2 Médio",
            subtitle = "Lista ao vivo de até 3 contas com status e jogador atual.",
            testTag = "pin_widget_accounts_btn",
            onPin = { pinWidget("Contas & Slots 4×2", SquadAccountsMediumWidget::class.java) }
        ) {
            snapshot.accountRows.take(2).forEach { row ->
                MiniWidgetRow(row)
            }
        }

        // 3. Medium Split Agenda & Pix 4x2
        WidgetPreviewCard(
            title = "Agenda & Rateio Pix",
            sizeBadge = "4×2 Duplo",
            subtitle = "Painel dividido: próximas jogatinas à esquerda e Pix/Vaquinha à direita.",
            testTag = "pin_widget_agenda_finance_btn",
            onPin = { pinWidget("Agenda & Pix 4×2", SquadAgendaFinanceWidget::class.java) }
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Surface(
                    shape = RoundedCornerShape(10.dp),
                    color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f),
                    modifier = Modifier.weight(1f)
                ) {
                    Column(modifier = Modifier.padding(8.dp)) {
                        Text("📅 Agenda", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.primary)
                        Text(
                            text = snapshot.agendaRows.firstOrNull()?.title ?: "Sem eventos",
                            style = MaterialTheme.typography.bodySmall,
                            fontWeight = FontWeight.SemiBold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
                Surface(
                    shape = RoundedCornerShape(10.dp),
                    color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f),
                    modifier = Modifier.weight(1f)
                ) {
                    Column(modifier = Modifier.padding(8.dp)) {
                        Text("💸 Rateio Pix", style = MaterialTheme.typography.labelSmall, color = ext.statusAvailable)
                        Text(
                            text = snapshot.monthlyPendingLabel,
                            style = MaterialTheme.typography.bodySmall,
                            fontWeight = FontWeight.Bold,
                            maxLines = 1
                        )
                    }
                }
            }
        }

        // 4. Large Interactive Multi-Tab Hub 4x4
        WidgetPreviewCard(
            title = "Hub Multitelas Interativo",
            sizeBadge = "4×4 Grande",
            subtitle = "Troque entre 4 abas (Contas, Agenda, Pix e Squad) direto na tela inicial!",
            testTag = "pin_widget_hub_large_btn",
            onPin = { pinWidget("Hub Multitelas 4×4", SquadHubLargeWidget::class.java) }
        ) {
            val hubTabs = listOf("Contas", "Agenda", "Pix", "Squad")
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                hubTabs.forEachIndexed { idx, label ->
                    val selected = idx == previewHubTab
                    Surface(
                        shape = RoundedCornerShape(8.dp),
                        color = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.surfaceVariant,
                        modifier = Modifier
                            .weight(1f)
                            .clip(RoundedCornerShape(8.dp))
                            .clickable { previewHubTab = idx }
                            .testTag("widget_hub_preview_tab_$idx")
                    ) {
                        Text(
                            text = label,
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.Bold,
                            color = if (selected) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(vertical = 5.dp, horizontal = 4.dp),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            }
            Spacer(Modifier.height(6.dp))
            val previewRows = when (previewHubTab) {
                1 -> snapshot.agendaRows
                2 -> snapshot.financeRows
                3 -> snapshot.squadRows
                else -> snapshot.accountRows
            }
            previewRows.take(2).forEach { row ->
                MiniWidgetRow(row)
            }
            if (previewRows.isEmpty()) {
                Text(
                    text = "Sem itens nesta aba ainda.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
    }
}

@Composable
private fun WidgetPreviewCard(
    title: String,
    sizeBadge: String,
    subtitle: String,
    testTag: String,
    onPin: () -> Unit,
    previewContent: @Composable () -> Unit
) {
    val ext = LocalSquadColors.current
    Surface(
        shape = RoundedCornerShape(14.dp),
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, ext.cardBorder),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier.padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(title, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                StatusPill(text = sizeBadge, color = MaterialTheme.colorScheme.primary)
            }
            Text(
                text = subtitle,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            previewContent()
            Button(
                onClick = onPin,
                shape = RoundedCornerShape(10.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag(testTag)
            ) {
                Icon(Icons.Rounded.AddToHomeScreen, contentDescription = null, modifier = Modifier.size(16.dp))
                Spacer(Modifier.width(6.dp))
                Text("Fixar na Tela Inicial")
            }
        }
    }
}

@Composable
private fun MiniMetricBox(
    value: String,
    label: String,
    highlight: androidx.compose.ui.graphics.Color,
    modifier: Modifier = Modifier
) {
    Surface(
        shape = RoundedCornerShape(10.dp),
        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f),
        modifier = modifier
    ) {
        Column(
            modifier = Modifier.padding(vertical = 8.dp, horizontal = 6.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Text(value, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold, color = highlight)
            Text(label, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1)
        }
    }
}

@Composable
private fun MiniWidgetRow(row: WidgetRowItem) {
    val ext = LocalSquadColors.current
    val toneColor = when (row.pillTone) {
        "green" -> ext.statusAvailable
        "amber" -> ext.statusInUse
        else -> MaterialTheme.colorScheme.primary
    }
    Surface(
        shape = RoundedCornerShape(9.dp),
        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f),
        modifier = Modifier.fillMaxWidth()
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(row.title, style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Text(row.subtitle, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
            Spacer(Modifier.width(6.dp))
            StatusPill(text = row.pillText, color = toneColor)
        }
    }
}
