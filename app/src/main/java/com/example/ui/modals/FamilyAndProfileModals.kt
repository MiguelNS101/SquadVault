package com.example.ui.modals

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.GroupAdd
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.automirrored.rounded.Send
import androidx.compose.material.icons.rounded.Shield
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Tab
import androidx.compose.material3.TabRow
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.data.model.DiscordConfig
import com.example.data.model.DiscordTrigger
import com.example.data.model.Family
import com.example.data.model.MemberRole
import com.example.data.model.UserProfile
import com.example.data.repository.SquadVaultCoreRepository
import com.example.domain.BadgesEngine
import com.example.ui.SquadVaultUiState
import com.example.ui.components.PlayerAvatar
import com.example.ui.components.StatusPill
import com.example.ui.theme.AppThemePreset
import com.example.ui.theme.LocalSquadColors
import com.example.ui.theme.MonoCodeStyle
import com.example.ui.theme.parseHexColor

@Composable
fun FamilySwitcherDialog(
    families: List<Family>,
    activeFamilyId: String?,
    onSelectFamily: (String) -> Unit,
    onCreateFamily: () -> Unit,
    onJoinFamily: () -> Unit,
    onManageFamily: () -> Unit,
    onDismiss: () -> Unit
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Suas Famílias / Squads", style = MaterialTheme.typography.titleLarge) },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(max = 380.dp)
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                if (families.isEmpty()) {
                    Text(
                        text = "Você ainda não participa de nenhuma família. Crie uma agora ou entre com um código de convite.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                } else {
                    families.forEach { fam ->
                        val isActive = fam.id == activeFamilyId
                        val accent = parseHexColor(fam.accentColorHex, MaterialTheme.colorScheme.primary)
                        Surface(
                            shape = RoundedCornerShape(12.dp),
                            color = if (isActive) accent.copy(alpha = 0.16f) else MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f),
                            border = BorderStroke(1.dp, if (isActive) accent else LocalSquadColors.current.cardBorder),
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(12.dp))
                                .clickable {
                                    onSelectFamily(fam.id)
                                    onDismiss()
                                }
                        ) {
                            Row(
                                modifier = Modifier.padding(12.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
                                    Text(fam.emoji, style = MaterialTheme.typography.titleLarge)
                                    Spacer(Modifier.width(10.dp))
                                    Column {
                                        Text(
                                            text = fam.name,
                                            style = MaterialTheme.typography.titleSmall,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                        Text(
                                            text = "${fam.memberUids.size} membro(s) · ${fam.inviteCode}",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                }
                                if (isActive) {
                                    Icon(
                                        imageVector = Icons.Rounded.Check,
                                        contentDescription = "Ativa",
                                        tint = accent
                                    )
                                }
                            }
                        }
                    }
                }
                Spacer(Modifier.height(4.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Button(
                        onClick = {
                            onDismiss()
                            onCreateFamily()
                        },
                        modifier = Modifier.weight(1f).testTag("switcher_create_family_btn")
                    ) {
                        Icon(Icons.Rounded.Add, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("Criar")
                    }
                    OutlinedButton(
                        onClick = {
                            onDismiss()
                            onJoinFamily()
                        },
                        modifier = Modifier.weight(1f).testTag("switcher_join_family_btn")
                    ) {
                        Icon(Icons.Rounded.GroupAdd, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("Convite")
                    }
                }
                if (activeFamilyId != null) {
                    OutlinedButton(
                        onClick = {
                            onDismiss()
                            onManageFamily()
                        },
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Icon(Icons.Rounded.Shield, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("Gerenciar Família Ativa")
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) { Text("Fechar") }
        }
    )
}

@Composable
fun CreateFamilyDialog(
    onConfirm: (name: String, emoji: String, accentHex: String) -> Unit,
    onDismiss: () -> Unit
) {
    var name by remember { mutableStateOf("") }
    val emojis = listOf("🎮", "🛡️", "⚔️", "👾", "🚀", "🔥", "🏆", "🦊")
    var selectedEmoji by remember { mutableStateOf(emojis.first()) }
    val colors = SquadVaultCoreRepository.AVATAR_COLORS
    var selectedColor by remember { mutableStateOf(colors.first()) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Criar Nova Família", style = MaterialTheme.typography.titleLarge) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it.take(60) },
                    label = { Text("Nome do Squad / Família") },
                    placeholder = { Text("Ex: Clã da Madrugada") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth().testTag("create_family_name_input")
                )
                Text("Emoji da Família", style = MaterialTheme.typography.labelLarge)
                Row(
                    modifier = Modifier.horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    emojis.forEach { em ->
                        val active = em == selectedEmoji
                        Surface(
                            shape = RoundedCornerShape(10.dp),
                            color = if (active) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surfaceVariant,
                            border = BorderStroke(1.dp, if (active) MaterialTheme.colorScheme.primary else Color.Transparent),
                            modifier = Modifier.clip(RoundedCornerShape(10.dp)).clickable { selectedEmoji = em }
                        ) {
                            Text(em, modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp))
                        }
                    }
                }
                Text("Cor de destaque", style = MaterialTheme.typography.labelLarge)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    colors.forEach { hex ->
                        val c = parseHexColor(hex)
                        val active = hex == selectedColor
                        Box(
                            modifier = Modifier
                                .size(30.dp)
                                .clip(CircleShape)
                                .background(c)
                                .border(if (active) 2.5.dp else 0.dp, MaterialTheme.colorScheme.onBackground, CircleShape)
                                .clickable { selectedColor = hex }
                        )
                    }
                }
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    if (name.isNotBlank()) {
                        onConfirm(name.trim(), selectedEmoji, selectedColor)
                        onDismiss()
                    }
                },
                enabled = name.isNotBlank(),
                modifier = Modifier.testTag("create_family_confirm_btn")
            ) {
                Text("Criar Família")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancelar") }
        }
    )
}

@Composable
fun JoinFamilyDialog(
    onConfirm: (code: String) -> Unit,
    onDismiss: () -> Unit
) {
    var code by remember { mutableStateOf("") }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Entrar por Convite", style = MaterialTheme.typography.titleLarge) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(
                    text = "Digite o código de 8 caracteres compartilhado pelo administrador da família.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                OutlinedTextField(
                    value = code,
                    onValueChange = { code = it.uppercase().take(16) },
                    label = { Text("Código de Convite") },
                    placeholder = { Text("Ex: ABCD2345") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth().testTag("join_family_code_input")
                )
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    if (code.trim().length >= 4) {
                        onConfirm(code.trim())
                        onDismiss()
                    }
                },
                enabled = code.trim().length >= 4,
                modifier = Modifier.testTag("join_family_confirm_btn")
            ) {
                Text("Entrar")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancelar") }
        }
    )
}

@Composable
fun FamilyAdminDialog(
    family: Family,
    currentUserId: String,
    onSave: (name: String, emoji: String, accentHex: String, discord: DiscordConfig) -> Unit,
    onRegenerateCode: () -> Unit,
    onToggleAdmin: (String) -> Unit,
    onDismiss: () -> Unit
) {
    val isAdmin = family.roleFor(currentUserId) == MemberRole.ADMIN
    val clipboard = LocalClipboardManager.current
    var name by remember(family.id) { mutableStateOf(family.name) }
    var emoji by remember(family.id) { mutableStateOf(family.emoji) }
    var copied by remember { mutableStateOf(false) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Gerenciar ${family.emoji} ${family.name}", style = MaterialTheme.typography.titleLarge) },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(max = 420.dp)
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.45f),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier.padding(10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Column {
                            Text("Código de Convite", style = MaterialTheme.typography.labelMedium)
                            Text(
                                text = family.inviteCode,
                                style = MonoCodeStyle,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.primary
                            )
                        }
                        Row {
                            IconButton(onClick = {
                                clipboard.setText(AnnotatedString(family.inviteCode))
                                copied = true
                            }) {
                                Icon(
                                    imageVector = if (copied) Icons.Rounded.Check else Icons.Rounded.ContentCopy,
                                    contentDescription = "Copiar código"
                                )
                            }
                            if (isAdmin) {
                                IconButton(onClick = onRegenerateCode) {
                                    Icon(Icons.Rounded.Refresh, contentDescription = "Regenerar código")
                                }
                            }
                        }
                    }
                }

                if (isAdmin) {
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedTextField(
                            value = emoji,
                            onValueChange = { emoji = it.take(6) },
                            label = { Text("Emoji") },
                            singleLine = true,
                            modifier = Modifier.width(78.dp)
                        )
                        OutlinedTextField(
                            value = name,
                            onValueChange = { name = it.take(60) },
                            label = { Text("Nome") },
                            singleLine = true,
                            modifier = Modifier.weight(1f)
                        )
                    }
                }

                HorizontalDivider()
                Text("Membros (${family.memberUids.size})", style = MaterialTheme.typography.titleSmall)

                family.allMembers().forEach { member ->
                    val role = family.roleFor(member.uid)
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
                            PlayerAvatar(member.name, member.avatarColorHex, size = 30.dp)
                            Spacer(Modifier.width(8.dp))
                            Column {
                                Text(member.name, style = MaterialTheme.typography.titleSmall)
                                Text(member.handle, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                        }
                        if (isAdmin && member.uid != currentUserId) {
                            OutlinedButton(onClick = { onToggleAdmin(member.uid) }) {
                                Text(if (role == MemberRole.ADMIN) "Admin" else "Membro", style = MaterialTheme.typography.labelMedium)
                            }
                        } else {
                            StatusPill(
                                text = if (role == MemberRole.ADMIN) "ADMIN" else "MEMBRO",
                                color = if (role == MemberRole.ADMIN) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }
            }
        },
        confirmButton = {
            if (isAdmin) {
                Button(onClick = {
                    onSave(name, emoji, family.accentColorHex, family.parsedDiscordConfig())
                    onDismiss()
                }) {
                    Text("Salvar")
                }
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Fechar") }
        }
    )
}

@Composable
fun ProfileEditDialog(
    profile: UserProfile?,
    onSave: (name: String, handle: String, colorHex: String, pixKey: String, pixCity: String, steamId: String) -> Unit,
    onDismiss: () -> Unit
) {
    var name by remember(profile) { mutableStateOf(profile?.name.orEmpty()) }
    var handle by remember(profile) { mutableStateOf(profile?.handle.orEmpty()) }
    var colorHex by remember(profile) { mutableStateOf(profile?.avatarColorHex ?: "#CBA6F7") }
    var pixKey by remember(profile) { mutableStateOf(profile?.pixKey.orEmpty()) }
    var pixCity by remember(profile) { mutableStateOf(profile?.pixCity?.ifBlank { "SAO PAULO" } ?: "SAO PAULO") }
    var steamId by remember(profile) { mutableStateOf(profile?.steamId.orEmpty()) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Editar Perfil, Pix & Steam", style = MaterialTheme.typography.titleLarge) },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(max = 440.dp)
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it.take(60) },
                    label = { Text("Nome de exibição") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth().testTag("profile_name_input")
                )
                OutlinedTextField(
                    value = handle,
                    onValueChange = { handle = it.take(40) },
                    label = { Text("@Handle") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                Text("Cor do Avatar", style = MaterialTheme.typography.labelLarge)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    SquadVaultCoreRepository.AVATAR_COLORS.forEach { hex ->
                        val active = hex == colorHex
                        Box(
                            modifier = Modifier
                                .size(28.dp)
                                .clip(CircleShape)
                                .background(parseHexColor(hex))
                                .border(if (active) 2.5.dp else 0.dp, MaterialTheme.colorScheme.onBackground, CircleShape)
                                .clickable { colorHex = hex }
                        )
                    }
                }
                OutlinedTextField(
                    value = pixKey,
                    onValueChange = { pixKey = it.take(140) },
                    label = { Text("Chave Pix (CPF, e-mail, celular ou aleatória)") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth().testTag("profile_pix_input")
                )
                OutlinedTextField(
                    value = pixCity,
                    onValueChange = { pixCity = it.take(40) },
                    label = { Text("Cidade Pix") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = steamId,
                    onValueChange = { steamId = it.take(64) },
                    label = { Text("SteamID64 (para sync de horas)") },
                    placeholder = { Text("Ex: 76561198000000000") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth().testTag("profile_steam_input")
                )
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    onSave(name, handle, colorHex, pixKey, pixCity, steamId)
                    onDismiss()
                },
                modifier = Modifier.testTag("profile_save_button")
            ) {
                Text("Salvar")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancelar") }
        }
    )
}

@Composable
fun ProfileBadgesAndWrappedDialog(
    state: SquadVaultUiState,
    initialTab: Int = 0,
    onEditProfile: () -> Unit,
    onDismiss: () -> Unit
) {
    var selectedTab by remember { mutableIntStateOf(initialTab) }
    val badges = remember(state.live, state.globalGameProgress, state.currentUserId) {
        BadgesEngine.evaluateBadges(
            userId = state.currentUserId,
            playLogs = state.live.playLogs,
            gameProgress = state.globalGameProgress,
            accounts = state.live.accounts,
            crowdfunds = state.live.crowdfundGoals,
            events = state.live.scheduledEvents,
            payments = state.live.settlementPayments
        )
    }
    val wrapped = remember(badges, state.activeFamily, state.live, state.globalGameProgress) {
        BadgesEngine.computeWrapped(
            userId = state.currentUserId,
            family = state.activeFamily,
            playLogs = state.live.playLogs,
            gameProgress = state.globalGameProgress,
            events = state.live.scheduledEvents,
            badges = badges
        )
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Row(verticalAlignment = Alignment.CenterVertically) {
                PlayerAvatar(
                    name = state.userProfile?.name ?: "J",
                    colorHex = state.userProfile?.avatarColorHex ?: "#CBA6F7",
                    size = 36.dp,
                    showOnlineDot = true
                )
                Spacer(Modifier.width(10.dp))
                Column {
                    Text(state.userProfile?.name ?: "Jogador", style = MaterialTheme.typography.titleMedium)
                    Text(state.userProfile?.handle ?: "@jogador", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
        },
        text = {
            Column(modifier = Modifier.fillMaxWidth()) {
                TabRow(selectedTabIndex = selectedTab) {
                    Tab(selected = selectedTab == 0, onClick = { selectedTab = 0 }, text = { Text("8 Badges") })
                    Tab(selected = selectedTab == 1, onClick = { selectedTab = 1 }, text = { Text("Wrapped ${wrapped.year}") })
                }
                Spacer(Modifier.height(10.dp))
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(max = 360.dp)
                        .verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    if (selectedTab == 0) {
                        badges.forEach { item ->
                            Surface(
                                shape = RoundedCornerShape(12.dp),
                                color = if (item.unlocked) MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.45f)
                                else MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f),
                                border = BorderStroke(
                                    1.dp,
                                    if (item.unlocked) MaterialTheme.colorScheme.primary.copy(alpha = 0.55f)
                                    else LocalSquadColors.current.cardBorder
                                ),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Row(
                                    modifier = Modifier.padding(10.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text(item.badge.emoji, style = MaterialTheme.typography.titleLarge)
                                    Spacer(Modifier.width(10.dp))
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(item.badge.title, style = MaterialTheme.typography.titleSmall)
                                        Text(item.badge.description, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                        Text(item.progressLabel, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.primary)
                                    }
                                    StatusPill(
                                        text = if (item.unlocked) "Desbloqueada" else "Bloqueada",
                                        color = if (item.unlocked) LocalSquadColors.current.statusAvailable else MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }
                        }
                    } else {
                        Surface(
                            shape = RoundedCornerShape(16.dp),
                            color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.45f),
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.4f)),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(
                                modifier = Modifier.padding(16.dp),
                                verticalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Icon(Icons.Rounded.AutoAwesome, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                                    Spacer(Modifier.width(8.dp))
                                    Text("SquadVault Wrapped ${wrapped.year}", style = MaterialTheme.typography.titleMedium)
                                }
                                WrappedStatLine("Tempo total jogado", "${wrapped.totalMinutes / 60}h ${wrapped.totalMinutes % 60}min")
                                WrappedStatLine("Jogo mais jogado", wrapped.topGameTitle)
                                WrappedStatLine("Zerados / Platinas", "${wrapped.gamesBeaten} zerado(s) · ${wrapped.gamesPlatinated} platina(s)")
                                WrappedStatLine("Pontualidade nos slots", "${wrapped.punctualityPct}%")
                                WrappedStatLine("Jogatinas Co-op", "${wrapped.coopEventsJoined} confirmada(s)")
                                WrappedStatLine("Dupla favorita", wrapped.favoritePartnerName)
                                WrappedStatLine("Badges conquistadas", "${wrapped.unlockedBadgesCount} / 8")
                            }
                        }
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = {
                onDismiss()
                onEditProfile()
            }) { Text("Editar Perfil & Pix") }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Fechar") }
        }
    )
}

@Composable
private fun WrappedStatLine(label: String, value: String) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(label, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Text(value, style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.onSurface)
    }
}

@Composable
fun SettingsDialog(
    state: SquadVaultUiState,
    onSelectTheme: (AppThemePreset) -> Unit,
    onOpenEditProfile: () -> Unit,
    onOpenManageFamily: () -> Unit,
    onSaveDiscordConfig: (DiscordConfig) -> Unit,
    onTestDiscordWebhook: (String) -> Unit,
    onSaveSteamProxyUrl: (String) -> Unit,
    onDismiss: () -> Unit
) {
    var tabIdx by remember { mutableIntStateOf(0) }
    val activeFamily = state.activeFamily
    var discordCfg by remember(activeFamily?.id, activeFamily?.discordConfig) {
        mutableStateOf(activeFamily?.parsedDiscordConfig() ?: DiscordConfig())
    }
    var steamProxyDraft by remember(state.steamProxyUrl) {
        mutableStateOf(state.steamProxyUrl)
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Configurações", style = MaterialTheme.typography.titleLarge) },
        text = {
            Column(modifier = Modifier.fillMaxWidth()) {
                TabRow(selectedTabIndex = tabIdx) {
                    Tab(selected = tabIdx == 0, onClick = { tabIdx = 0 }, text = { Text("6 Temas") })
                    Tab(selected = tabIdx == 1, onClick = { tabIdx = 1 }, text = { Text("Discord") })
                    Tab(selected = tabIdx == 2, onClick = { tabIdx = 2 }, text = { Text("Conta") })
                }
                Spacer(Modifier.height(10.dp))
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(max = 390.dp)
                        .verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    when (tabIdx) {
                        0 -> {
                            AppThemePreset.entries.forEach { preset ->
                                val selected = preset == state.themePreset
                                Surface(
                                    shape = RoundedCornerShape(12.dp),
                                    color = if (selected) MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.5f)
                                    else MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f),
                                    border = BorderStroke(
                                        1.5.dp,
                                        if (selected) MaterialTheme.colorScheme.primary else LocalSquadColors.current.cardBorder
                                    ),
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clip(RoundedCornerShape(12.dp))
                                        .clickable { onSelectTheme(preset) }
                                        .testTag("theme_preset_${preset.id}")
                                ) {
                                    Row(
                                        modifier = Modifier.padding(10.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.SpaceBetween
                                    ) {
                                        Row(verticalAlignment = Alignment.CenterVertically) {
                                            Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                                                Box(Modifier.size(18.dp).clip(CircleShape).background(Color(preset.bgHex)).border(1.dp, Color.Gray.copy(alpha = 0.4f), CircleShape))
                                                Box(Modifier.size(18.dp).clip(CircleShape).background(Color(preset.surfaceHex)).border(1.dp, Color.Gray.copy(alpha = 0.4f), CircleShape))
                                                Box(Modifier.size(18.dp).clip(CircleShape).background(Color(preset.accentHex)))
                                            }
                                            Spacer(Modifier.width(10.dp))
                                            Column {
                                                Text(preset.displayName, style = MaterialTheme.typography.titleSmall)
                                                Text(preset.subtitle, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                            }
                                        }
                                        if (selected) {
                                            Icon(Icons.Rounded.Check, contentDescription = "Selecionado", tint = MaterialTheme.colorScheme.primary)
                                        }
                                    }
                                }
                            }
                        }
                        1 -> {
                            if (activeFamily == null) {
                                Text("Selecione ou crie uma família para configurar o Webhook do Discord.")
                            } else {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.SpaceBetween
                                ) {
                                    Text("Ativar Webhook (${activeFamily.name})", style = MaterialTheme.typography.titleSmall)
                                    Switch(
                                        checked = discordCfg.enabled,
                                        onCheckedChange = { discordCfg = discordCfg.copy(enabled = it) }
                                    )
                                }
                                OutlinedTextField(
                                    value = discordCfg.webhookUrl,
                                    onValueChange = { discordCfg = discordCfg.copy(webhookUrl = it.trim()) },
                                    label = { Text("URL do Webhook do Discord") },
                                    placeholder = { Text("https://discord.com/api/webhooks/...") },
                                    singleLine = true,
                                    modifier = Modifier.fillMaxWidth().testTag("discord_webhook_url_input")
                                )
                                Text("7 Gatilhos de Notificação", style = MaterialTheme.typography.labelLarge)
                                DiscordTrigger.entries.forEach { trigger ->
                                    val checked = when (trigger) {
                                        DiscordTrigger.CHECK_IN_OUT -> discordCfg.checkInOut
                                        DiscordTrigger.QUEUE_OFFER -> discordCfg.queueOffer
                                        DiscordTrigger.NEW_EVENT -> discordCfg.newEvent
                                        DiscordTrigger.NEW_CROWDFUND -> discordCfg.newCrowdfund
                                        DiscordTrigger.CROWDFUND_DONE -> discordCfg.crowdfundDone
                                        DiscordTrigger.TWO_FA_REQUEST -> discordCfg.twoFaRequest
                                        DiscordTrigger.NEW_GAME -> discordCfg.newGame
                                    }
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.SpaceBetween
                                    ) {
                                        Text(trigger.label, style = MaterialTheme.typography.bodySmall, modifier = Modifier.weight(1f))
                                        Switch(
                                            checked = checked,
                                            onCheckedChange = { v ->
                                                discordCfg = when (trigger) {
                                                    DiscordTrigger.CHECK_IN_OUT -> discordCfg.copy(checkInOut = v)
                                                    DiscordTrigger.QUEUE_OFFER -> discordCfg.copy(queueOffer = v)
                                                    DiscordTrigger.NEW_EVENT -> discordCfg.copy(newEvent = v)
                                                    DiscordTrigger.NEW_CROWDFUND -> discordCfg.copy(newCrowdfund = v)
                                                    DiscordTrigger.CROWDFUND_DONE -> discordCfg.copy(crowdfundDone = v)
                                                    DiscordTrigger.TWO_FA_REQUEST -> discordCfg.copy(twoFaRequest = v)
                                                    DiscordTrigger.NEW_GAME -> discordCfg.copy(newGame = v)
                                                }
                                            }
                                        )
                                    }
                                }
                                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                                    OutlinedButton(
                                        onClick = { onTestDiscordWebhook(discordCfg.webhookUrl) },
                                        enabled = discordCfg.webhookUrl.isNotBlank(),
                                        modifier = Modifier.weight(1f)
                                    ) {
                                        Icon(Icons.AutoMirrored.Rounded.Send, contentDescription = null, modifier = Modifier.size(16.dp))
                                        Spacer(Modifier.width(4.dp))
                                        Text("Testar")
                                    }
                                    Button(
                                        onClick = { onSaveDiscordConfig(discordCfg) },
                                        modifier = Modifier.weight(1f).testTag("save_discord_config_btn")
                                    ) {
                                        Text("Salvar")
                                    }
                                }
                            }
                        }
                        2 -> {
                            Button(
                                onClick = {
                                    onDismiss()
                                    onOpenEditProfile()
                                },
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Text("Editar Perfil, Chave Pix & SteamID")
                            }
                            if (activeFamily != null) {
                                OutlinedButton(
                                    onClick = {
                                        onDismiss()
                                        onOpenManageFamily()
                                    },
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Text("Gerenciar Família & Convites")
                                }
                            }
                            HorizontalDivider(modifier = Modifier.padding(vertical = 4.dp))
                            Text(
                                text = "Sync Steam (Cloudflare Worker)",
                                style = MaterialTheme.typography.titleSmall
                            )
                            Text(
                                text = "A chave da Steam fica protegida no seu Cloudflare Worker. Cole aqui a URL pública do Worker:",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            OutlinedTextField(
                                value = steamProxyDraft,
                                onValueChange = { steamProxyDraft = it.trim() },
                                label = { Text("URL do Worker (https://...)") },
                                placeholder = { Text("https://squadvault-steam-proxy.seu-nome.workers.dev") },
                                singleLine = true,
                                modifier = Modifier.fillMaxWidth().testTag("steam_proxy_url_input")
                            )
                            Button(
                                onClick = { onSaveSteamProxyUrl(steamProxyDraft) },
                                modifier = Modifier.fillMaxWidth().testTag("save_steam_proxy_url_btn")
                            ) {
                                Text("Salvar URL do Steam Proxy")
                            }
                        }
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) { Text("Concluir") }
        }
    )
}
