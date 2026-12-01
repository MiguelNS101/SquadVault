package com.example.ui.screens

import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AccountBalanceWallet
import androidx.compose.material.icons.rounded.CreateNewFolder
import androidx.compose.material.icons.rounded.Explore
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.example.data.model.Family
import com.example.data.model.SharedAccount
import com.example.data.model.WishlistItem
import com.example.data.model.WishlistScope
import com.example.data.remote.GameInsightsClient
import com.example.ui.components.GameDatabaseSearchSection
import com.example.ui.components.SquadBottomSheet
import kotlinx.coroutines.launch
import java.util.Locale

@Composable
internal fun CreateWishlistFolderDialog(
    isPersonal: Boolean,
    defaultScope: WishlistScope,
    family: Family?,
    currentUserId: String,
    onConfirmPersonal: (String, String) -> Unit,
    onConfirmFamily: (String, String, WishlistScope, List<String>) -> Unit,
    onDismiss: () -> Unit
) {
    var name by remember { mutableStateOf("") }
    var emoji by remember { mutableStateOf(if (isPersonal) "⭐" else "🎯") }
    var scope by remember { mutableStateOf(defaultScope) }
    var selectedMembers by remember {
        mutableStateOf(family?.memberUids?.toSet() ?: setOf(currentUserId))
    }

    SquadBottomSheet(
        onDismiss = onDismiss,
        title = if (isPersonal) "Nova Pasta Pessoal" else "Nova Pasta de Wishlist",
        subtitle = "Organize descobertas por gênero, co-op ou promoção",
        icon = Icons.Rounded.CreateNewFolder,
        footer = {
            TextButton(onClick = onDismiss) { Text("Cancelar") }
            Button(
                onClick = {
                    if (name.isNotBlank()) {
                        if (isPersonal) {
                            onConfirmPersonal(name.trim(), emoji.ifBlank { "⭐" })
                        } else {
                            onConfirmFamily(name.trim(), emoji.ifBlank { "🎯" }, scope, selectedMembers.toList())
                        }
                        onDismiss()
                    }
                },
                enabled = name.isNotBlank(),
                shape = RoundedCornerShape(12.dp)
            ) { Text("Criar Pasta") }
        }
    ) {
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedTextField(
                value = emoji,
                onValueChange = { emoji = it.take(4) },
                label = { Text("Emoji") },
                singleLine = true,
                shape = RoundedCornerShape(12.dp),
                modifier = Modifier.width(74.dp)
            )
            OutlinedTextField(
                value = name,
                onValueChange = { name = it.take(50) },
                label = { Text("Nome da pasta") },
                placeholder = { Text("Ex: Promoção de Inverno") },
                singleLine = true,
                shape = RoundedCornerShape(12.dp),
                modifier = Modifier.weight(1f).testTag("wishlist_folder_name_input")
            )
        }
        if (!isPersonal && family != null) {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                WishlistScope.entries.forEach { sc ->
                    FilterChip(
                        selected = scope == sc,
                        onClick = { scope = sc },
                        label = { Text(sc.label) }
                    )
                }
            }
            if (scope == WishlistScope.SHARED) {
                Text("Participantes do Subgrupo", style = MaterialTheme.typography.labelMedium)
                family.allMembers().forEach { m ->
                    val checked = m.uid in selectedMembers
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable {
                                selectedMembers = if (checked) selectedMembers - m.uid else selectedMembers + m.uid
                            }
                    ) {
                        Checkbox(checked = checked, onCheckedChange = {
                            selectedMembers = if (it) selectedMembers + m.uid else selectedMembers - m.uid
                        })
                        Text(m.name, style = MaterialTheme.typography.bodyMedium)
                    }
                }
            }
        }
    }
}

@Composable
internal fun AddWishlistItemDialog(
    folderTitle: String,
    onConfirm: (title: String, platform: String, estCents: Int, targetCents: Int, lowCents: Int, coverUrl: String?) -> Unit,
    onDismiss: () -> Unit
) {
    val scope = rememberCoroutineScope()
    var title by remember { mutableStateOf("") }
    var platform by remember { mutableStateOf("Steam") }
    var estReais by remember { mutableStateOf("") }
    var targetReais by remember { mutableStateOf("") }
    var lowReais by remember { mutableStateOf("") }
    var coverUrl by remember { mutableStateOf<String?>(null) }
    var priceSourceNote by remember { mutableStateOf<String?>(null) }

    SquadBottomSheet(
        onDismiss = onDismiss,
        title = "Adicionar em $folderTitle",
        subtitle = "Busque em Steam, Switch, Xbox ou PSN para preencher capa e dados",
        icon = Icons.Rounded.Explore,
        footer = {
            TextButton(onClick = onDismiss) { Text("Cancelar") }
            Button(
                onClick = {
                    if (title.isNotBlank()) {
                        onConfirm(
                            title.trim(),
                            platform.trim().ifBlank { "Steam" },
                            parseReaisToCents(estReais),
                            parseReaisToCents(targetReais),
                            parseReaisToCents(lowReais),
                            coverUrl
                        )
                        onDismiss()
                    }
                },
                enabled = title.isNotBlank(),
                shape = RoundedCornerShape(12.dp)
            ) { Text("Salvar na Wishlist") }
        }
    ) {
        GameDatabaseSearchSection(
            selectedCoverUrl = coverUrl,
            selectedTitlePreview = title,
            onClearCover = { coverUrl = null },
            onSelectResult = { res, details ->
                val selectedTitle = res.title.take(80)
                title = selectedTitle
                platform = res.sourcePlatform
                coverUrl = details?.coverUrl ?: res.coverUrl.ifBlank { null }
                val livePrice = res.priceCentsBrl
                if (livePrice != null && livePrice > 0) {
                    estReais = String.format(Locale.US, "%.2f", livePrice / 100.0)
                    targetReais = ""
                    lowReais = ""
                    priceSourceNote = "Preço real obtido da loja (${res.sourcePlatform})."
                } else {
                    estReais = ""
                    targetReais = ""
                    lowReais = ""
                    priceSourceNote = "Preço automático indisponível para ${res.sourcePlatform}. Preencha manualmente se quiser ou deixe em branco."
                }
                if (!GameInsightsClient.isConsoleExclusiveHint(res.sourcePlatform)) {
                    scope.launch {
                        val insights = GameInsightsClient.fetchInsights(
                            title = res.title,
                            platform = res.sourcePlatform,
                            steamAppId = res.appId.takeIf { it.isNotBlank() && it.all(Char::isDigit) }
                        ).getOrNull()
                        val itad = insights?.itad
                        if (itad != null && itad.currency.equals("BRL", ignoreCase = true) && title == selectedTitle) {
                            val itadCur = itad.current?.priceCents
                            val itadLow = itad.lowest?.priceCents
                            if (estReais.isBlank() && itadCur != null && itadCur > 0) {
                                estReais = String.format(Locale.US, "%.2f", itadCur / 100.0)
                            }
                            if (lowReais.isBlank() && itadLow != null && itadLow > 0) {
                                lowReais = String.format(Locale.US, "%.2f", itadLow / 100.0)
                                priceSourceNote = "Menor histórico real carregado via IsThereAnyDeal (BR)."
                            }
                        }
                    }
                }
            }
        )
        OutlinedTextField(
            value = title,
            onValueChange = { title = it.take(80) },
            label = { Text("Título do jogo") },
            singleLine = true,
            shape = RoundedCornerShape(12.dp),
            modifier = Modifier.fillMaxWidth().testTag("wishlist_item_title_input")
        )
        OutlinedTextField(
            value = platform,
            onValueChange = { platform = it.take(30) },
            label = { Text("Plataforma") },
            singleLine = true,
            shape = RoundedCornerShape(12.dp),
            modifier = Modifier.fillMaxWidth()
        )
        if (!priceSourceNote.isNullOrBlank()) {
            Text(
                text = priceSourceNote.orEmpty(),
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedTextField(
                value = estReais,
                onValueChange = { estReais = it },
                label = { Text("Atual (R$ · opc.)") },
                placeholder = { Text("Sem preço") },
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                singleLine = true,
                shape = RoundedCornerShape(12.dp),
                modifier = Modifier.weight(1f)
            )
            OutlinedTextField(
                value = targetReais,
                onValueChange = { targetReais = it },
                label = { Text("Alvo (R$ · opc.)") },
                placeholder = { Text("Opcional") },
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                singleLine = true,
                shape = RoundedCornerShape(12.dp),
                modifier = Modifier.weight(1f)
            )
        }
        OutlinedTextField(
            value = lowReais,
            onValueChange = { lowReais = it },
            label = { Text("Menor histórico (R$ · opcional)") },
            placeholder = { Text("Deixe vazio se não souber") },
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
            singleLine = true,
            shape = RoundedCornerShape(12.dp),
            modifier = Modifier.fillMaxWidth()
        )
    }
}

@Composable
internal fun StartCrowdfundDialog(
    item: WishlistItem,
    family: Family,
    accounts: List<SharedAccount>,
    currentUserId: String,
    onConfirm: (accountId: String, buyerId: String, totalCents: Int, participants: List<String>, participantSharesPct: Map<String, Double>?) -> Unit,
    onDismiss: () -> Unit
) {
    var totalReais by remember {
        mutableStateOf(
            if (item.estimatedPriceCents > 0) String.format(Locale.US, "%.2f", item.estimatedPriceCents / 100.0)
            else ""
        )
    }
    var selectedAccountId by remember { mutableStateOf(accounts.firstOrNull()?.id ?: "") }
    var buyerId by remember { mutableStateOf(currentUserId) }
    var selectedParticipants by remember { mutableStateOf(family.memberUids.toSet()) }
    var useCustomPercent by remember { mutableStateOf(false) }
    var percentInputs by remember { mutableStateOf(buildEqualPercentageStrings(family.memberUids)) }

    SquadBottomSheet(
        onDismiss = onDismiss,
        title = "Levar para Vaquinha",
        subtitle = item.title,
        icon = Icons.Rounded.AccountBalanceWallet,
        footer = {
            val cents = parseReaisToCents(totalReais)
            val splitValid = isPercentageSplitValid(useCustomPercent, selectedParticipants, percentInputs)
            TextButton(onClick = onDismiss) { Text("Cancelar") }
            Button(
                onClick = {
                    if (cents > 0 && splitValid) {
                        val customMap = if (useCustomPercent) {
                            resolveCustomPercentages(selectedParticipants, percentInputs)
                        } else null
                        val parts = if (customMap != null) customMap.keys.toList() else selectedParticipants.toList()
                        onConfirm(selectedAccountId, buyerId, cents, parts, customMap)
                        onDismiss()
                    }
                },
                enabled = cents > 0 && splitValid,
                shape = RoundedCornerShape(12.dp)
            ) { Text("Criar Vaquinha") }
        }
    ) {
        OutlinedTextField(
            value = totalReais,
            onValueChange = { totalReais = it },
            label = { Text("Valor total (R$)") },
            placeholder = { Text("Ex: 299.90") },
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
            singleLine = true,
            shape = RoundedCornerShape(12.dp),
            modifier = Modifier.fillMaxWidth()
        )
        if (accounts.isNotEmpty()) {
            Text("Conta de destino", style = MaterialTheme.typography.labelMedium)
            Row(
                modifier = Modifier.horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                accounts.forEach { acc ->
                    FilterChip(
                        selected = selectedAccountId == acc.id,
                        onClick = { selectedAccountId = acc.id },
                        label = { Text(acc.name) }
                    )
                }
            }
        }
        Text("Quem vai comprar (recebe no Acerto)", style = MaterialTheme.typography.labelMedium)
        Row(
            modifier = Modifier.horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            family.allMembers().forEach { m ->
                FilterChip(
                    selected = buyerId == m.uid,
                    onClick = { buyerId = m.uid },
                    label = { Text(m.name.substringBefore(" ")) }
                )
            }
        }
        SplitDistributionSection(
            family = family,
            title = "Participantes do rateio",
            totalCentsPreview = parseReaisToCents(totalReais),
            selectedParticipants = selectedParticipants,
            useCustomPercent = useCustomPercent,
            percentInputs = percentInputs,
            onToggleCustomPercent = { useCustomPercent = it },
            onUpdateSelected = { selectedParticipants = it },
            onUpdatePercentInputs = { percentInputs = it }
        )
    }
}

internal fun parseReaisToCents(input: String): Int {
    val clean = input.trim().replace("R$", "").replace(" ", "").replace(",", ".")
    val value = clean.toDoubleOrNull() ?: 0.0
    return (value * 100.0).toInt().coerceAtLeast(0)
}
