package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AirplanemodeActive
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Schedule
import androidx.compose.material.icons.rounded.SportsEsports
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.data.model.AccountRuleProfile
import com.example.data.model.CatalogGame
import com.example.data.model.Family
import com.example.data.model.SharedAccount
import com.example.ui.components.PlayerAvatar
import com.example.ui.components.SquadBottomSheet
import com.example.ui.components.platformAccentColor
import com.example.ui.components.platformIcon
import com.example.ui.theme.LocalSquadColors
import com.example.ui.theme.MonoCodeStyle

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun CheckInBottomSheet(
    account: SharedAccount,
    family: Family,
    currentUserId: String,
    games: List<CatalogGame>,
    initialOfflineMode: Boolean = false,
    onConfirm: (gameId: String?, gameTitle: String?, durationMinutes: Int?, offlineMode: Boolean) -> Unit,
    onDismiss: () -> Unit
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val ext = LocalSquadColors.current
    val profile = account.parsedProfile()
    val platColor = platformAccentColor(profile)
    val currentUser = family.memberSnapshot(currentUserId)

    val presets = listOf(30 to "30 min", 60 to "1 hora", 120 to "2 horas", null to "Sem hora")
    var selectedDuration by remember { mutableStateOf<Int?>(60) }
    var customGameTitle by remember { mutableStateOf("") }
    var selectedGameId by remember { mutableStateOf<String?>(null) }
    var offlineMode by remember { mutableStateOf(initialOfflineMode && account.allowOfflineBypass) }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = MaterialTheme.colorScheme.surface
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .padding(horizontal = 20.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            // Header: Platform icon + Iniciar Sessão + User Avatar
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
                    Icon(
                        imageVector = platformIcon(profile),
                        contentDescription = null,
                        tint = platColor,
                        modifier = Modifier.size(26.dp)
                    )
                    Spacer(Modifier.width(12.dp))
                    Column {
                        Text(
                            text = "Iniciar Sessão",
                            style = MaterialTheme.typography.titleLarge,
                            fontWeight = FontWeight.Bold
                        )
                        Text(
                            text = account.name,
                            style = MaterialTheme.typography.labelLarge,
                            color = platColor
                        )
                    }
                }
                PlayerAvatar(currentUser.name, currentUser.avatarColorHex, size = 36.dp)
            }

            // Duration Presets (30 min | 1 hora | 2 horas | Sem hora)
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(
                        imageVector = Icons.Rounded.Schedule,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(16.dp)
                    )
                    Spacer(Modifier.width(6.dp))
                    Text("Tempo estimado", style = MaterialTheme.typography.labelLarge)
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    presets.forEach { (mins, label) ->
                        val selected = selectedDuration == mins
                        Surface(
                            shape = RoundedCornerShape(12.dp),
                            color = if (selected) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f),
                            border = BorderStroke(
                                1.dp,
                                if (selected) MaterialTheme.colorScheme.primary else ext.cardBorder
                            ),
                            modifier = Modifier
                                .weight(1f)
                                .clip(RoundedCornerShape(12.dp))
                                .clickable { selectedDuration = mins }
                        ) {
                            Box(
                                modifier = Modifier.padding(vertical = 10.dp),
                                contentAlignment = Alignment.Center
                            ) {
                                Text(
                                    text = label,
                                    style = MaterialTheme.typography.labelMedium,
                                    fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                                    color = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                                    maxLines = 1
                                )
                            }
                        }
                    }
                }
            }

            // Optional linked game chips
            if (games.isNotEmpty()) {
                Row(
                    modifier = Modifier.horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    games.forEach { g ->
                        FilterChip(
                            selected = selectedGameId == g.id,
                            onClick = {
                                selectedGameId = if (selectedGameId == g.id) null else g.id
                                customGameTitle = if (selectedGameId != null) g.title else ""
                            },
                            label = { Text(g.title) }
                        )
                    }
                }
            }

            OutlinedTextField(
                value = customGameTitle,
                onValueChange = {
                    customGameTitle = it.take(120)
                    selectedGameId = null
                },
                label = { Text("Jogo que vai jogar (opcional)") },
                singleLine = true,
                shape = RoundedCornerShape(12.dp),
                modifier = Modifier.fillMaxWidth()
            )

            // Offline / Airplane Bypass Toggle Card
            if (account.allowOfflineBypass) {
                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f),
                    border = BorderStroke(1.dp, if (offlineMode) MaterialTheme.colorScheme.primary.copy(alpha = 0.6f) else ext.cardBorder),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.AirplanemodeActive,
                            contentDescription = null,
                            tint = if (offlineMode) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(22.dp)
                        )
                        Spacer(Modifier.width(12.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "Entrar em Modo Offline / Avião",
                                style = MaterialTheme.typography.titleSmall
                            )
                            Text(
                                text = "Não bloqueia o slot online para o resto do grupo",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        Spacer(Modifier.width(8.dp))
                        Switch(checked = offlineMode, onCheckedChange = { offlineMode = it })
                    }
                }
            }

            // Green Rule Validation Banner
            Surface(
                shape = RoundedCornerShape(12.dp),
                color = ext.statusAvailable.copy(alpha = 0.12f),
                border = BorderStroke(1.dp, ext.statusAvailable.copy(alpha = 0.4f)),
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(
                        imageVector = Icons.Rounded.CheckCircle,
                        contentDescription = null,
                        tint = ext.statusAvailable,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(Modifier.width(8.dp))
                    Text(
                        text = if (offlineMode) {
                            "Modo offline ativo — slot online segue livre para o squad."
                        } else {
                            "Tudo certo! Vaga validada pelas regras da plataforma."
                        },
                        style = MaterialTheme.typography.bodySmall,
                        color = ext.statusAvailable
                    )
                }
            }

            // Primary Confirm Button
            Button(
                onClick = {
                    onConfirm(selectedGameId, customGameTitle.ifBlank { null }, selectedDuration, offlineMode)
                },
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .height(50.dp)
                    .testTag("confirm_checkin_sheet_btn")
            ) {
                Icon(Icons.Rounded.PlayArrow, contentDescription = null, modifier = Modifier.size(20.dp))
                Spacer(Modifier.width(6.dp))
                Text("Confirmar Check-in", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
            }

            Spacer(Modifier.height(6.dp))
        }
    }
}

@Composable
fun AddAccountDialog(
    family: Family,
    currentUserId: String,
    onConfirm: (String, String, AccountRuleProfile, String, Int, Boolean, String?, String, String?) -> Unit,
    onDismiss: () -> Unit
) {
    var name by remember { mutableStateOf("") }
    var platform by remember { mutableStateOf("Steam") }
    var profile by remember { mutableStateOf(AccountRuleProfile.STEAM_FAMILY) }
    var maxSlots by remember { mutableIntStateOf(1) }
    var allowOffline by remember { mutableStateOf(true) }
    var rulesNote by remember { mutableStateOf("") }

    SquadBottomSheet(
        onDismiss = onDismiss,
        title = "Nova Conta Compartilhada",
        subtitle = "Configure slots online, bypass offline e regras da plataforma",
        icon = Icons.Rounded.SportsEsports,
        footer = {
            TextButton(onClick = onDismiss) { Text("Cancelar") }
            Button(
                onClick = {
                    val primaryHolder = if (profile == AccountRuleProfile.PSN_PRIMARY_SECONDARY || profile == AccountRuleProfile.XBOX_HOME_DIRECT) {
                        currentUserId
                    } else null
                    onConfirm(name.trim(), platform.trim(), profile, currentUserId, maxSlots, allowOffline, primaryHolder, "SHARED", rulesNote.ifBlank { null })
                },
                enabled = name.isNotBlank(),
                shape = RoundedCornerShape(12.dp),
                modifier = Modifier.testTag("confirm_add_account_btn")
            ) { Text("Adicionar Conta") }
        }
    ) {
        OutlinedTextField(
            value = name,
            onValueChange = { name = it.take(80) },
            label = { Text("Nome da conta") },
            placeholder = { Text("Ex: Steam Family Principal") },
            singleLine = true,
            shape = RoundedCornerShape(12.dp),
            modifier = Modifier.fillMaxWidth().testTag("new_account_name_input")
        )
        OutlinedTextField(
            value = platform,
            onValueChange = { platform = it.take(40) },
            label = { Text("Plataforma") },
            singleLine = true,
            shape = RoundedCornerShape(12.dp),
            modifier = Modifier.fillMaxWidth()
        )
        Text("Perfil de Concorrência (6 modos)", style = MaterialTheme.typography.labelLarge)
        Row(
            modifier = Modifier.horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            AccountRuleProfile.entries.forEach { p ->
                FilterChip(
                    selected = profile == p,
                    onClick = {
                        profile = p
                        maxSlots = p.defaultMaxOnline
                        allowOffline = p.defaultOfflineBypass
                        platform = p.shortLabel
                    },
                    label = { Text(p.shortLabel) }
                )
            }
        }
        Text(profile.description, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.primary)
        if (profile == AccountRuleProfile.STREAMING_POOL || profile == AccountRuleProfile.STEAM_FAMILY) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("Slots online simultâneos:", style = MaterialTheme.typography.bodySmall)
                OutlinedButton(onClick = { if (maxSlots > 1) maxSlots-- }) { Text("-") }
                Text("$maxSlots", style = MonoCodeStyle)
                OutlinedButton(onClick = { if (maxSlots < 10) maxSlots++ }) { Text("+") }
            }
        }
        OutlinedTextField(
            value = rulesNote,
            onValueChange = { rulesNote = it.take(300) },
            label = { Text("Regra / aviso da conta (opcional)") },
            singleLine = true,
            shape = RoundedCornerShape(12.dp),
            modifier = Modifier.fillMaxWidth()
        )
    }
}
