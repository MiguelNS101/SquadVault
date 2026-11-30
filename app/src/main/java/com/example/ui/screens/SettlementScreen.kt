package com.example.ui.screens

import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AccountBalanceWallet
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.LocalFireDepartment
import androidx.compose.material.icons.rounded.QrCode2
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.example.data.model.BillingCycle
import com.example.data.model.Family
import com.example.domain.SettlementEngine
import com.example.domain.SettlementTransfer
import com.example.domain.UsageHealth
import com.example.domain.UsageMeterEngine
import com.example.domain.formatBrlCents
import com.example.ui.SquadVaultUiState
import com.example.ui.components.EmptyModuleState
import com.example.ui.components.PixQrDialog
import com.example.ui.components.PlayerAvatar
import com.example.ui.components.SquadCard
import com.example.ui.components.StatusPill
import com.example.ui.theme.LocalSquadColors

@Composable
fun SettlementScreen(
    state: SquadVaultUiState,
    onCreateFamily: () -> Unit,
    onAddSubscription: (name: String, cycle: BillingCycle, costCents: Int, payerId: String, participants: List<String>) -> Unit,
    onMarkUsedToday: (subId: String) -> Unit,
    onConfirmSettlementPayment: (fromUserId: String, toUserId: String, amountCents: Int, monthKey: String) -> Unit
) {
    val activeFamily = state.activeFamily
    val ext = LocalSquadColors.current
    var showAddSubDialog by remember { mutableStateOf(false) }
    var pixTransfer by remember { mutableStateOf<SettlementTransfer?>(null) }

    if (activeFamily == null) {
        Column(Modifier.fillMaxSize().padding(16.dp)) {
            EmptyModuleState(
                icon = Icons.Rounded.AccountBalanceWallet,
                title = "Sem família para rateio",
                subtitle = "Crie ou entre em uma família para dividir Game Pass, PS Plus, Switch Online e acertar no Pix.",
                actionLabel = "Criar Família",
                onAction = onCreateFamily,
                testTag = "empty_settlement_no_family_cta"
            )
        }
        return
    }

    val monthKey = remember { SettlementEngine.currentMonthKey() }
    val summary = remember(state.live.subscriptions, state.live.settlementPayments, monthKey) {
        SettlementEngine.calculateMonthlySettlement(
            subscriptions = state.live.subscriptions,
            payments = state.live.settlementPayments,
            monthKey = monthKey
        )
    }

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = 12.dp),
        contentPadding = PaddingValues(top = 8.dp, bottom = 28.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        // Compact top strip: Month total + Add Subscription
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Column {
                    Text(
                        text = "Fechamento $monthKey · ${formatBrlCents(summary.totalMonthlyCents)}/mês",
                        style = MaterialTheme.typography.titleSmall,
                        color = MaterialTheme.colorScheme.onBackground
                    )
                    Text(
                        text = "${summary.pendingTransfers.size} acerto(s) mínimo(s) pendente(s)",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                Button(
                    onClick = { showAddSubDialog = true },
                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                    modifier = Modifier.testTag("add_subscription_btn")
                ) {
                    Icon(Icons.Rounded.Add, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(4.dp))
                    Text("Assinatura")
                }
            }
        }

        if (state.live.subscriptions.isEmpty()) {
            item {
                EmptyModuleState(
                    icon = Icons.Rounded.AccountBalanceWallet,
                    title = "Nenhuma assinatura cadastrada",
                    subtitle = "Adicione Game Pass, PS Plus, Nintendo Switch Online ou streaming para calcular o rateio com transferências mínimas.",
                    actionLabel = "Cadastrar Assinatura",
                    onAction = { showAddSubDialog = true },
                    testTag = "empty_subscriptions_cta"
                )
            }
        } else {
            // Section 1: Minimum Transfers (Pix Settlement) — immediately visible above fold!
            if (summary.pendingTransfers.isNotEmpty()) {
                items(summary.pendingTransfers, key = { "tr_${it.fromUserId}_${it.toUserId}" }) { transfer ->
                    val from = activeFamily.memberSnapshot(transfer.fromUserId)
                    val to = activeFamily.memberSnapshot(transfer.toUserId)
                    val involvesMe = transfer.fromUserId == state.currentUserId || transfer.toUserId == state.currentUserId

                    SquadCard(
                        highlightBorder = if (involvesMe) MaterialTheme.colorScheme.primary.copy(alpha = 0.5f) else null,
                        modifier = Modifier.testTag("transfer_card_${transfer.fromUserId}_${transfer.toUserId}")
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
                                PlayerAvatar(from.name, from.avatarColorHex, size = 32.dp)
                                Spacer(Modifier.width(8.dp))
                                Column {
                                    Text(
                                        text = "${from.name.substringBefore(" ")} → ${to.name.substringBefore(" ")}",
                                        style = MaterialTheme.typography.titleSmall
                                    )
                                    Text(
                                        text = formatBrlCents(transfer.amountCents),
                                        style = MaterialTheme.typography.titleMedium,
                                        color = MaterialTheme.colorScheme.primary,
                                        fontWeight = FontWeight.Bold
                                    )
                                }
                            }
                            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                Button(
                                    onClick = { pixTransfer = transfer },
                                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp),
                                    modifier = Modifier.testTag("open_pix_transfer_${transfer.fromUserId}")
                                ) {
                                    Icon(Icons.Rounded.QrCode2, contentDescription = null, modifier = Modifier.size(16.dp))
                                    Spacer(Modifier.width(4.dp))
                                    Text("Pix")
                                }
                            }
                        }
                    }
                }
            } else {
                item {
                    SquadCard(highlightBorder = ext.statusAvailable.copy(alpha = 0.45f)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(Icons.Rounded.CheckCircle, contentDescription = null, tint = ext.statusAvailable)
                            Spacer(Modifier.width(8.dp))
                            Text(
                                text = "Tudo quitado neste mês ($monthKey)!",
                                style = MaterialTheme.typography.titleSmall,
                                color = ext.statusAvailable
                            )
                        }
                    }
                }
            }

            // Section 2: Active Subscriptions + Usage Thermometer
            item {
                Text(
                    text = "Assinaturas & Termômetro de Uso (${state.live.subscriptions.size})",
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(top = 4.dp)
                )
            }

            items(state.live.subscriptions, key = { "sub_${it.id}" }) { sub ->
                val usage = remember(sub, state.live.playLogs) {
                    UsageMeterEngine.evaluateSubscriptionUsage(sub, state.live.playLogs)
                }
                val payer = activeFamily.memberSnapshot(sub.payerId)
                val healthColor = when (usage.health) {
                    UsageHealth.ACTIVE -> ext.statusAvailable
                    UsageHealth.LOW -> ext.statusInUse
                    UsageHealth.DORMANT -> ext.statusUrgent
                }

                SquadCard(modifier = Modifier.testTag("subscription_card_${sub.id}")) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(sub.name, style = MaterialTheme.typography.titleMedium)
                            Text(
                                text = "${sub.parsedCycle().label} · Pago por ${payer.name.substringBefore(" ")} · ${sub.participants.size} pessoas",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        StatusPill(text = usage.health.label, color = healthColor)
                    }

                    Spacer(Modifier.height(8.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column {
                            Text(
                                text = "${formatBrlCents(usage.monthlyEquivalentCents)}/mês (${formatBrlCents(usage.perParticipantCents)}/pessoa)",
                                style = MaterialTheme.typography.bodySmall,
                                fontWeight = FontWeight.SemiBold
                            )
                            Text(
                                text = usage.daysSinceLastUse?.let { "Último uso há $it dia(s)" } ?: "Sem uso registrado",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        OutlinedButton(
                            onClick = { onMarkUsedToday(sub.id) },
                            contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp),
                            modifier = Modifier.testTag("sub_used_today_${sub.id}")
                        ) {
                            Icon(Icons.Rounded.LocalFireDepartment, contentDescription = null, modifier = Modifier.size(15.dp))
                            Spacer(Modifier.width(4.dp))
                            Text("Usei Hoje")
                        }
                    }
                }
            }
        }
    }

    if (showAddSubDialog) {
        AddSubscriptionDialog(
            family = activeFamily,
            currentUserId = state.currentUserId,
            onConfirm = onAddSubscription,
            onDismiss = { showAddSubDialog = false }
        )
    }

    pixTransfer?.let { tr ->
        val recipient = activeFamily.memberSnapshot(tr.toUserId)
        PixQrDialog(
            recipientName = recipient.name,
            pixKey = recipient.pixKey,
            pixCity = recipient.pixCity,
            amountCents = tr.amountCents,
            description = "Rateio $monthKey",
            onConfirmPaid = {
                onConfirmSettlementPayment(tr.fromUserId, tr.toUserId, tr.amountCents, monthKey)
            },
            onDismiss = { pixTransfer = null }
        )
    }
}

@Composable
private fun AddSubscriptionDialog(
    family: Family,
    currentUserId: String,
    onConfirm: (name: String, cycle: BillingCycle, costCents: Int, payerId: String, participants: List<String>) -> Unit,
    onDismiss: () -> Unit
) {
    var name by remember { mutableStateOf("") }
    var cycle by remember { mutableStateOf(BillingCycle.MONTHLY) }
    var costReais by remember { mutableStateOf("59.99") }
    var payerId by remember { mutableStateOf(currentUserId) }
    var selectedParticipants by remember { mutableStateOf(family.memberUids.toSet()) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Nova Assinatura Compartilhada") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it.take(60) },
                    label = { Text("Serviço") },
                    placeholder = { Text("Ex: Xbox Game Pass Ultimate") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth().testTag("sub_name_input")
                )
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    BillingCycle.entries.forEach { bc ->
                        FilterChip(
                            selected = cycle == bc,
                            onClick = { cycle = bc },
                            label = { Text(bc.label) }
                        )
                    }
                }
                OutlinedTextField(
                    value = costReais,
                    onValueChange = { costReais = it },
                    label = { Text(if (cycle == BillingCycle.MONTHLY) "Valor mensal (R$)" else "Valor anual total (R$)") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth().testTag("sub_cost_input")
                )
                Text("Quem paga na fatura", style = MaterialTheme.typography.labelMedium)
                Row(
                    modifier = Modifier.horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    family.allMembers().forEach { m ->
                        FilterChip(
                            selected = payerId == m.uid,
                            onClick = { payerId = m.uid },
                            label = { Text(m.name.substringBefore(" ")) }
                        )
                    }
                }
                Text("Quem divide esta assinatura", style = MaterialTheme.typography.labelMedium)
                family.allMembers().forEach { m ->
                    val checked = m.uid in selectedParticipants
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.fillMaxWidth().clickable {
                            selectedParticipants = if (checked) selectedParticipants - m.uid else selectedParticipants + m.uid
                        }
                    ) {
                        Checkbox(checked = checked, onCheckedChange = {
                            selectedParticipants = if (it) selectedParticipants + m.uid else selectedParticipants - m.uid
                        })
                        Text(m.name, style = MaterialTheme.typography.bodyMedium)
                    }
                }
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    val cents = parseReaisToCents(costReais).coerceAtLeast(100)
                    onConfirm(name.trim(), cycle, cents, payerId, selectedParticipants.toList())
                    onDismiss()
                },
                enabled = name.isNotBlank() && selectedParticipants.isNotEmpty()
            ) { Text("Cadastrar") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancelar") } }
    )
}
