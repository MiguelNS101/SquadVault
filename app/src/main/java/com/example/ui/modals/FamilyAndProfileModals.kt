package com.example.ui.modals

import android.Manifest
import android.content.Intent
import android.os.Build
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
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
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material.icons.automirrored.rounded.Logout
import androidx.compose.material.icons.automirrored.rounded.Send
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.DeleteForever
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.GroupAdd
import androidx.compose.material.icons.rounded.Groups
import androidx.compose.material.icons.rounded.Key
import androidx.compose.material.icons.rounded.NotificationsActive
import androidx.compose.material.icons.rounded.NotificationsOff
import androidx.compose.material.icons.rounded.Palette
import androidx.compose.material.icons.rounded.Person
import androidx.compose.material.icons.rounded.PersonRemove
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.Shield
import androidx.compose.material.icons.rounded.SportsEsports
import androidx.compose.material.icons.rounded.Warning
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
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
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.model.CatalogGame
import com.example.data.model.DiscordConfig
import com.example.data.model.DiscordTrigger
import com.example.data.model.Family
import com.example.data.model.MemberRole
import com.example.data.model.SharedAccount
import com.example.data.model.UserProfile
import com.example.data.repository.SquadVaultCoreRepository
import com.example.data.repository.SquadVaultOperationsRepository
import com.example.domain.BadgesEngine
import com.example.notifications.SquadNotificationHelper
import com.example.ui.SquadVaultUiState
import com.example.ui.components.PlayerAvatar
import com.example.ui.components.SquadBottomSheet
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
    SquadBottomSheet(
        onDismiss = onDismiss,
        title = "Suas Famílias / Squads",
        subtitle = "Alterne entre grupos ou gerencie convites",
        icon = Icons.Rounded.Groups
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
                    shape = RoundedCornerShape(14.dp),
                    color = if (isActive) accent.copy(alpha = 0.16f) else MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f),
                    border = BorderStroke(1.dp, if (isActive) accent else LocalSquadColors.current.cardBorder),
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(14.dp))
                        .clickable {
                            onSelectFamily(fam.id)
                            onDismiss()
                        }
                ) {
                    Row(
                        modifier = Modifier.padding(14.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
                            Text(fam.emoji, style = MaterialTheme.typography.titleLarge)
                            Spacer(Modifier.width(12.dp))
                            Column {
                                Text(
                                    text = fam.name,
                                    style = MaterialTheme.typography.titleSmall,
                                    fontWeight = FontWeight.Bold,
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
                shape = RoundedCornerShape(12.dp),
                modifier = Modifier
                    .weight(1f)
                    .height(48.dp)
                    .testTag("switcher_create_family_btn")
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
                shape = RoundedCornerShape(12.dp),
                modifier = Modifier
                    .weight(1f)
                    .height(48.dp)
                    .testTag("switcher_join_family_btn")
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
                shape = RoundedCornerShape(12.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .height(48.dp)
            ) {
                Icon(Icons.Rounded.Shield, contentDescription = null, modifier = Modifier.size(16.dp))
                Spacer(Modifier.width(6.dp))
                Text("Gerenciar Família Ativa")
            }
        }
    }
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

    SquadBottomSheet(
        onDismiss = onDismiss,
        title = "Criar Nova Família",
        subtitle = "Monte seu squad e compartilhe contas e jogos",
        icon = Icons.Rounded.Groups,
        footer = {
            TextButton(onClick = onDismiss) { Text("Cancelar") }
            Button(
                onClick = {
                    if (name.isNotBlank()) {
                        onConfirm(name.trim(), selectedEmoji, selectedColor)
                        onDismiss()
                    }
                },
                enabled = name.isNotBlank(),
                shape = RoundedCornerShape(12.dp),
                modifier = Modifier.testTag("create_family_confirm_btn")
            ) {
                Text("Criar Família")
            }
        }
    ) {
        OutlinedTextField(
            value = name,
            onValueChange = { name = it.take(60) },
            label = { Text("Nome do Squad / Família") },
            placeholder = { Text("Ex: Clã da Madrugada") },
            singleLine = true,
            shape = RoundedCornerShape(12.dp),
            modifier = Modifier
                .fillMaxWidth()
                .testTag("create_family_name_input")
        )
        Text("Emoji da Família", style = MaterialTheme.typography.labelLarge)
        Row(
            modifier = Modifier.horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            emojis.forEach { em ->
                val active = em == selectedEmoji
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = if (active) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surfaceVariant,
                    border = BorderStroke(1.dp, if (active) MaterialTheme.colorScheme.primary else Color.Transparent),
                    modifier = Modifier
                        .clip(RoundedCornerShape(12.dp))
                        .clickable { selectedEmoji = em }
                ) {
                    Text(em, modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp))
                }
            }
        }
        Text("Cor de destaque", style = MaterialTheme.typography.labelLarge)
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            colors.forEach { hex ->
                val c = parseHexColor(hex)
                val active = hex == selectedColor
                Box(
                    modifier = Modifier
                        .size(34.dp)
                        .clip(CircleShape)
                        .background(c)
                        .border(if (active) 2.5.dp else 0.dp, MaterialTheme.colorScheme.onBackground, CircleShape)
                        .clickable { selectedColor = hex }
                )
            }
        }
    }
}

@Composable
fun JoinFamilyDialog(
    onConfirm: (code: String) -> Unit,
    onDismiss: () -> Unit
) {
    var code by remember { mutableStateOf("") }
    SquadBottomSheet(
        onDismiss = onDismiss,
        title = "Entrar por Convite",
        subtitle = "Digite o código compartilhado pelo admin do squad",
        icon = Icons.Rounded.GroupAdd,
        footer = {
            TextButton(onClick = onDismiss) { Text("Cancelar") }
            Button(
                onClick = {
                    if (code.trim().length >= 4) {
                        onConfirm(code.trim())
                        onDismiss()
                    }
                },
                enabled = code.trim().length >= 4,
                shape = RoundedCornerShape(12.dp),
                modifier = Modifier.testTag("join_family_confirm_btn")
            ) {
                Text("Entrar no Squad")
            }
        }
    ) {
        OutlinedTextField(
            value = code,
            onValueChange = { code = it.uppercase().take(16) },
            label = { Text("Código de Convite") },
            placeholder = { Text("Ex: ABCD2345") },
            singleLine = true,
            shape = RoundedCornerShape(12.dp),
            modifier = Modifier
                .fillMaxWidth()
                .testTag("join_family_code_input")
        )
    }
}

private enum class DangerZoneTab { PLATFORM, PLAYER, FAMILY }

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun FamilyAdminDialog(
    family: Family,
    currentUserId: String,
    accounts: List<SharedAccount> = emptyList(),
    games: List<CatalogGame> = emptyList(),
    onSave: (name: String, emoji: String, accentHex: String, discord: DiscordConfig) -> Unit,
    onRegenerateCode: () -> Unit,
    onToggleAdmin: (String) -> Unit,
    onResetCatalogByPlatform: (String) -> Unit = {},
    onResetCatalogByPlayer: (String) -> Unit = {},
    onDeleteFamily: () -> Unit = {},
    onLeaveFamily: () -> Unit = {},
    onDismiss: () -> Unit
) {
    val isAdmin = family.roleFor(currentUserId) == MemberRole.ADMIN
    val clipboard = LocalClipboardManager.current
    var name by remember(family.id) { mutableStateOf(family.name) }
    var emoji by remember(family.id) { mutableStateOf(family.emoji) }
    var copied by remember { mutableStateOf(false) }

    var dangerTab by remember(family.id, isAdmin) {
        mutableStateOf(if (isAdmin) DangerZoneTab.PLATFORM else DangerZoneTab.PLAYER)
    }
    var selectedPlatform by remember(family.id) { mutableStateOf("Steam") }
    var selectedPlayerUid by remember(family.id, currentUserId) { mutableStateOf(currentUserId) }
    var pendingPlatformReset by remember { mutableStateOf<Triple<String, Int, Int>?>(null) }
    var pendingPlayerReset by remember { mutableStateOf<Triple<String, Int, Int>?>(null) }
    var showDeleteFamilyConfirm by remember { mutableStateOf(false) }
    var showLeaveFamilyConfirm by remember { mutableStateOf(false) }

    val platformOptions = remember(accounts, games) {
        val base = listOf("Steam", "PlayStation", "Xbox", "Nintendo Switch", "Streaming")
        val seen = base.map { SquadVaultOperationsRepository.normalizePlatformBucket(it) }.toMutableSet()
        val extras = mutableListOf<String>()
        accounts.forEach { acc ->
            val clean = acc.platform.trim()
            val bucket = SquadVaultOperationsRepository.normalizePlatformBucket(clean)
            if (clean.isNotEmpty() && bucket.isNotEmpty() && seen.add(bucket)) {
                extras.add(clean)
            }
        }
        games.forEach { g ->
            g.parsedCopies().forEach { c ->
                val clean = c.platform.trim()
                val bucket = SquadVaultOperationsRepository.normalizePlatformBucket(clean)
                if (clean.isNotEmpty() && bucket.isNotEmpty() && seen.add(bucket)) {
                    extras.add(clean)
                }
            }
        }
        base + extras + listOf("ALL")
    }

    fun computePlatformImpact(filter: String): Pair<Int, Int> {
        if (filter == "ALL") return games.size to 0
        val isSteam = SquadVaultOperationsRepository.normalizePlatformBucket(filter) == "steam"
        val accIds = accounts.filter { SquadVaultOperationsRepository.accountMatchesPlatform(it, filter) }
            .map { it.id }.toSet()
        var deleteCount = 0
        var unlinkCount = 0
        games.forEach { g ->
            val copies = g.parsedCopies()
            val matched = copies.filter {
                SquadVaultOperationsRepository.matchesCatalogPlatform(it.platform, filter) || it.accountId in accIds
            }
            val remaining = copies.filterNot {
                SquadVaultOperationsRepository.matchesCatalogPlatform(it.platform, filter) || it.accountId in accIds
            }
            val legacySteam = isSteam && (
                (g.genres.size == 1 && g.genres.first().equals("Steam", ignoreCase = true)) ||
                    (g.coverUrl?.contains("steamstatic.com", ignoreCase = true) == true)
                )
            val legacyGenre = g.genres.size == 1 &&
                SquadVaultOperationsRepository.matchesCatalogPlatform(g.genres.first(), filter)
            when {
                remaining.isNotEmpty() && matched.isNotEmpty() -> unlinkCount++
                remaining.isEmpty() && (matched.isNotEmpty() || (copies.isEmpty() && (legacySteam || legacyGenre))) -> deleteCount++
            }
        }
        return deleteCount to unlinkCount
    }

    fun computePlayerImpact(targetUid: String): Triple<Int, Int, Int> {
        val accIds = accounts.filter { it.ownerId == targetUid }.map { it.id }.toSet()
        var deleteCount = 0
        var unlinkCount = 0
        games.forEach { g ->
            val copies = g.parsedCopies()
            val playerCopies = copies.filter { it.accountId in accIds }
            val otherCopies = copies.filterNot { it.accountId in accIds }
            when {
                otherCopies.isNotEmpty() && playerCopies.isNotEmpty() -> unlinkCount++
                otherCopies.isEmpty() && (playerCopies.isNotEmpty() || (copies.isEmpty() && g.createdByUid == targetUid)) -> deleteCount++
            }
        }
        return Triple(deleteCount, unlinkCount, accIds.size)
    }

    val allMembers = family.allMembers()
    val selectableMembers = remember(allMembers, isAdmin, currentUserId) {
        if (isAdmin) allMembers else allMembers.filter { it.uid == currentUserId }
    }
    val activePlayerUid = if (selectableMembers.any { it.uid == selectedPlayerUid }) {
        selectedPlayerUid
    } else {
        selectableMembers.firstOrNull()?.uid ?: currentUserId
    }

    SquadBottomSheet(
        onDismiss = onDismiss,
        title = "${family.emoji} ${family.name}",
        subtitle = "Código de convite e gerenciamento de membros",
        icon = Icons.Rounded.Shield,
        footer = {
            TextButton(onClick = onDismiss) { Text("Fechar") }
            if (isAdmin) {
                Button(
                    onClick = {
                        onSave(name, emoji, family.accentColorHex, family.parsedDiscordConfig())
                        onDismiss()
                    },
                    shape = RoundedCornerShape(12.dp)
                ) {
                    Text("Salvar")
                }
            }
        }
    ) {
        Surface(
            shape = RoundedCornerShape(14.dp),
            color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.45f),
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.35f)),
            modifier = Modifier.fillMaxWidth()
        ) {
            Row(
                modifier = Modifier.padding(12.dp),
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
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.width(78.dp)
                )
                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it.take(60) },
                    label = { Text("Nome") },
                    singleLine = true,
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.weight(1f)
                )
            }
        }

        HorizontalDivider(color = LocalSquadColors.current.cardBorder.copy(alpha = 0.6f))
        Text("Membros (${family.memberUids.size})", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)

        allMembers.forEach { member ->
            val role = family.roleFor(member.uid)
            Surface(
                shape = RoundedCornerShape(12.dp),
                color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.35f),
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
                        PlayerAvatar(member.name, member.avatarColorHex, size = 32.dp)
                        Spacer(Modifier.width(10.dp))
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

        HorizontalDivider(color = LocalSquadColors.current.cardBorder.copy(alpha = 0.6f))

        // Zona de Perigo unificada com abas: Plataforma | Jogador | Família
        Surface(
            shape = RoundedCornerShape(14.dp),
            color = MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.16f),
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.error.copy(alpha = 0.45f)),
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(
                modifier = Modifier.padding(12.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Warning,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.error,
                        modifier = Modifier.size(18.dp)
                    )
                    Text(
                        text = "Zona de Perigo",
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.error
                    )
                }

                val tabs = buildList {
                    if (isAdmin) add(Triple(DangerZoneTab.PLATFORM, "Plataforma", Icons.Rounded.SportsEsports))
                    add(Triple(DangerZoneTab.PLAYER, "Jogador", Icons.Rounded.PersonRemove))
                    add(Triple(DangerZoneTab.FAMILY, "Família", Icons.Rounded.DeleteForever))
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    tabs.forEach { (tab, label, icon) ->
                        val active = dangerTab == tab
                        Surface(
                            shape = RoundedCornerShape(10.dp),
                            color = if (active) {
                                MaterialTheme.colorScheme.error.copy(alpha = 0.22f)
                            } else {
                                MaterialTheme.colorScheme.surface.copy(alpha = 0.6f)
                            },
                            border = BorderStroke(
                                1.dp,
                                if (active) MaterialTheme.colorScheme.error else LocalSquadColors.current.cardBorder
                            ),
                            modifier = Modifier
                                .weight(1f)
                                .heightIn(min = 40.dp)
                                .clip(RoundedCornerShape(10.dp))
                                .clickable { dangerTab = tab }
                                .testTag("danger_tab_${tab.name.lowercase()}")
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 6.dp, vertical = 8.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.Center
                            ) {
                                Icon(
                                    imageVector = icon,
                                    contentDescription = null,
                                    tint = if (active) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.size(15.dp)
                                )
                                Spacer(Modifier.width(4.dp))
                                Text(
                                    text = label,
                                    style = MaterialTheme.typography.labelSmall,
                                    fontWeight = if (active) FontWeight.Bold else FontWeight.SemiBold,
                                    color = if (active) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurfaceVariant,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }
                    }
                }

                when (dangerTab) {
                    DangerZoneTab.PLATFORM -> if (isAdmin) {
                        Text(
                            text = "Remove apenas jogos e cópias da plataforma selecionada. Jogos de outras plataformas são mantidos intactos.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            platformOptions.forEach { plat ->
                                val (delCount, unlCount) = computePlatformImpact(plat)
                                val total = delCount + unlCount
                                val active = selectedPlatform == plat
                                val label = if (plat == "ALL") "Todas" else plat
                                Surface(
                                    shape = RoundedCornerShape(10.dp),
                                    color = if (active) {
                                        MaterialTheme.colorScheme.error.copy(alpha = 0.22f)
                                    } else {
                                        MaterialTheme.colorScheme.surface
                                    },
                                    border = BorderStroke(
                                        1.dp,
                                        if (active) MaterialTheme.colorScheme.error else LocalSquadColors.current.cardBorder
                                    ),
                                    modifier = Modifier
                                        .clip(RoundedCornerShape(10.dp))
                                        .clickable { selectedPlatform = plat }
                                ) {
                                    Text(
                                        text = "$label ($total)",
                                        style = MaterialTheme.typography.labelMedium,
                                        fontWeight = if (active) FontWeight.Bold else FontWeight.Medium,
                                        color = if (active) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurface,
                                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 7.dp)
                                    )
                                }
                            }
                        }
                        val (delCount, unlCount) = computePlatformImpact(selectedPlatform)
                        val total = delCount + unlCount
                        OutlinedButton(
                            enabled = total > 0,
                            onClick = { pendingPlatformReset = Triple(selectedPlatform, delCount, unlCount) },
                            shape = RoundedCornerShape(12.dp),
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.error.copy(alpha = if (total > 0) 0.8f else 0.3f)),
                            colors = ButtonDefaults.outlinedButtonColors(contentColor = MaterialTheme.colorScheme.error),
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(min = 48.dp)
                                .testTag("reset_platform_games_btn")
                        ) {
                            Icon(Icons.Rounded.Refresh, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(8.dp))
                            val targetLabel = if (selectedPlatform == "ALL") "todo o catálogo" else selectedPlatform
                            Text("Resetar $targetLabel ($total)", fontWeight = FontWeight.Bold)
                        }
                    }

                    DangerZoneTab.PLAYER -> {
                        Text(
                            text = "Remove apenas as cópias das contas do jogador escolhido. Jogos com cópias de outros amigos continuam no catálogo.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        selectableMembers.forEach { member ->
                            val (delCount, unlCount, accCount) = computePlayerImpact(member.uid)
                            val total = delCount + unlCount
                            val active = activePlayerUid == member.uid
                            Surface(
                                shape = RoundedCornerShape(10.dp),
                                color = if (active) {
                                    MaterialTheme.colorScheme.error.copy(alpha = 0.16f)
                                } else {
                                    MaterialTheme.colorScheme.surface
                                },
                                border = BorderStroke(
                                    1.dp,
                                    if (active) MaterialTheme.colorScheme.error else LocalSquadColors.current.cardBorder
                                ),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(10.dp))
                                    .clickable { selectedPlayerUid = member.uid }
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.SpaceBetween
                                ) {
                                    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
                                        PlayerAvatar(member.name, member.avatarColorHex, size = 28.dp)
                                        Spacer(Modifier.width(8.dp))
                                        Column {
                                            Text(
                                                text = if (member.uid == currentUserId) "${member.name} (Você)" else member.name,
                                                style = MaterialTheme.typography.labelLarge,
                                                fontWeight = FontWeight.SemiBold,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                            Text(
                                                text = "$accCount conta(s) · $total jogo(s) afetado(s)",
                                                style = MaterialTheme.typography.labelSmall,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant
                                            )
                                        }
                                    }
                                    StatusPill(
                                        text = "$total",
                                        color = if (active) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }
                        }
                        val chosenMember = selectableMembers.firstOrNull { it.uid == activePlayerUid }
                        if (chosenMember != null) {
                            val (delCount, unlCount, _) = computePlayerImpact(chosenMember.uid)
                            val total = delCount + unlCount
                            OutlinedButton(
                                enabled = total > 0,
                                onClick = { pendingPlayerReset = Triple(chosenMember.uid, delCount, unlCount) },
                                shape = RoundedCornerShape(12.dp),
                                border = BorderStroke(1.dp, MaterialTheme.colorScheme.error.copy(alpha = if (total > 0) 0.8f else 0.3f)),
                                colors = ButtonDefaults.outlinedButtonColors(contentColor = MaterialTheme.colorScheme.error),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .heightIn(min = 48.dp)
                                    .testTag("reset_player_games_btn")
                            ) {
                                Icon(Icons.Rounded.PersonRemove, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(Modifier.width(8.dp))
                                Text("Resetar jogos de ${chosenMember.name} ($total)", fontWeight = FontWeight.Bold)
                            }
                        }
                    }

                    DangerZoneTab.FAMILY -> {
                        if (family.memberUids.size > 1) {
                            OutlinedButton(
                                onClick = { showLeaveFamilyConfirm = true },
                                shape = RoundedCornerShape(12.dp),
                                border = BorderStroke(1.dp, MaterialTheme.colorScheme.error.copy(alpha = 0.6f)),
                                colors = ButtonDefaults.outlinedButtonColors(contentColor = MaterialTheme.colorScheme.error),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .heightIn(min = 48.dp)
                                    .testTag("leave_family_btn")
                            ) {
                                Icon(Icons.AutoMirrored.Rounded.Logout, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(Modifier.width(8.dp))
                                Text("Sair da Família", fontWeight = FontWeight.SemiBold)
                            }
                        }
                        if (isAdmin) {
                            OutlinedButton(
                                onClick = { showDeleteFamilyConfirm = true },
                                shape = RoundedCornerShape(12.dp),
                                border = BorderStroke(1.dp, MaterialTheme.colorScheme.error),
                                colors = ButtonDefaults.outlinedButtonColors(
                                    containerColor = MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.28f),
                                    contentColor = MaterialTheme.colorScheme.error
                                ),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .heightIn(min = 48.dp)
                                    .testTag("delete_family_btn")
                            ) {
                                Icon(Icons.Rounded.DeleteForever, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(Modifier.width(8.dp))
                                Text("Excluir Família", fontWeight = FontWeight.Bold)
                            }
                        }
                        if (!isAdmin && family.memberUids.size <= 1) {
                            Text(
                                text = "Apenas administradores podem excluir a família.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }
            }
        }
    }

    pendingPlatformReset?.let { (plat, delCount, unlCount) ->
        val label = if (plat == "ALL") "todas as plataformas" else plat
        AlertDialog(
            onDismissRequest = { pendingPlatformReset = null },
            icon = {
                Icon(
                    imageVector = Icons.Rounded.Refresh,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.error
                )
            },
            title = { Text("Resetar jogos de $label?") },
            text = {
                Text(
                    if (plat == "ALL") {
                        "Todos os $delCount jogo(s) do catálogo de \"${family.name}\" serão removidos para reimportação limpa."
                    } else {
                        "$delCount jogo(s) exclusivo(s) de $label serão removidos e $unlCount cópia(s) serão desvinculadas em \"${family.name}\". Demais plataformas serão mantidas intactas."
                    }
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        pendingPlatformReset = null
                        onResetCatalogByPlatform(plat)
                    },
                    colors = ButtonDefaults.buttonColors(
                        containerColor = MaterialTheme.colorScheme.error,
                        contentColor = MaterialTheme.colorScheme.onError
                    ),
                    modifier = Modifier.testTag("confirm_reset_platform_games_btn")
                ) {
                    Text("Confirmar reset")
                }
            },
            dismissButton = {
                TextButton(onClick = { pendingPlatformReset = null }) {
                    Text("Cancelar")
                }
            }
        )
    }

    pendingPlayerReset?.let { (targetUid, delCount, unlCount) ->
        val playerName = family.memberSnapshot(targetUid).name
        AlertDialog(
            onDismissRequest = { pendingPlayerReset = null },
            icon = {
                Icon(
                    imageVector = Icons.Rounded.PersonRemove,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.error
                )
            },
            title = { Text("Resetar jogos de $playerName?") },
            text = {
                Text(
                    "$delCount jogo(s) exclusivo(s) de $playerName serão removidos e $unlCount cópia(s) serão desvinculadas em \"${family.name}\". Jogos com cópias de outros amigos serão mantidos."
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        pendingPlayerReset = null
                        onResetCatalogByPlayer(targetUid)
                    },
                    colors = ButtonDefaults.buttonColors(
                        containerColor = MaterialTheme.colorScheme.error,
                        contentColor = MaterialTheme.colorScheme.onError
                    ),
                    modifier = Modifier.testTag("confirm_reset_player_games_btn")
                ) {
                    Text("Confirmar reset")
                }
            },
            dismissButton = {
                TextButton(onClick = { pendingPlayerReset = null }) {
                    Text("Cancelar")
                }
            }
        )
    }

    if (showDeleteFamilyConfirm) {
        AlertDialog(
            onDismissRequest = { showDeleteFamilyConfirm = false },
            icon = {
                Icon(
                    imageVector = Icons.Rounded.DeleteForever,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.error
                )
            },
            title = { Text("Excluir \"${family.name}\"?") },
            text = {
                Text(
                    "Esta ação é permanente e não pode ser desfeita. O código de convite, contas compartilhadas, catálogo, agenda, wishlists, rateios e mensagens do chat desta família serão removidos para todos os membros."
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        showDeleteFamilyConfirm = false
                        onDeleteFamily()
                    },
                    colors = ButtonDefaults.buttonColors(
                        containerColor = MaterialTheme.colorScheme.error,
                        contentColor = MaterialTheme.colorScheme.onError
                    ),
                    modifier = Modifier.testTag("confirm_delete_family_btn")
                ) {
                    Text("Excluir definitivamente")
                }
            },
            dismissButton = {
                TextButton(onClick = { showDeleteFamilyConfirm = false }) {
                    Text("Cancelar")
                }
            }
        )
    }

    if (showLeaveFamilyConfirm) {
        AlertDialog(
            onDismissRequest = { showLeaveFamilyConfirm = false },
            icon = {
                Icon(
                    imageVector = Icons.AutoMirrored.Rounded.Logout,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.error
                )
            },
            title = { Text("Sair de \"${family.name}\"?") },
            text = {
                Text(
                    "Você perderá acesso às contas compartilhadas, catálogo e chat desta família até entrar novamente por convite."
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        showLeaveFamilyConfirm = false
                        onLeaveFamily()
                    },
                    colors = ButtonDefaults.buttonColors(
                        containerColor = MaterialTheme.colorScheme.error,
                        contentColor = MaterialTheme.colorScheme.onError
                    ),
                    modifier = Modifier.testTag("confirm_leave_family_btn")
                ) {
                    Text("Sair da família")
                }
            },
            dismissButton = {
                TextButton(onClick = { showLeaveFamilyConfirm = false }) {
                    Text("Cancelar")
                }
            }
        )
    }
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

    SquadBottomSheet(
        onDismiss = onDismiss,
        title = "Editar Perfil, Pix & Steam",
        subtitle = "Seus dados de jogador, recebimento Pix e SteamID64",
        icon = Icons.Rounded.Edit,
        footer = {
            TextButton(onClick = onDismiss) { Text("Cancelar") }
            Button(
                onClick = {
                    onSave(name, handle, colorHex, pixKey, pixCity, steamId)
                    onDismiss()
                },
                shape = RoundedCornerShape(12.dp),
                modifier = Modifier.testTag("profile_save_button")
            ) {
                Text("Salvar")
            }
        }
    ) {
        OutlinedTextField(
            value = name,
            onValueChange = { name = it.take(60) },
            label = { Text("Nome de exibição") },
            singleLine = true,
            shape = RoundedCornerShape(12.dp),
            modifier = Modifier
                .fillMaxWidth()
                .testTag("profile_name_input")
        )
        OutlinedTextField(
            value = handle,
            onValueChange = { handle = it.take(40) },
            label = { Text("@Handle") },
            singleLine = true,
            shape = RoundedCornerShape(12.dp),
            modifier = Modifier.fillMaxWidth()
        )
        Text("Cor do Avatar", style = MaterialTheme.typography.labelLarge)
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            SquadVaultCoreRepository.AVATAR_COLORS.forEach { hex ->
                val active = hex == colorHex
                Box(
                    modifier = Modifier
                        .size(32.dp)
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
            shape = RoundedCornerShape(12.dp),
            modifier = Modifier
                .fillMaxWidth()
                .testTag("profile_pix_input")
        )
        OutlinedTextField(
            value = pixCity,
            onValueChange = { pixCity = it.take(40) },
            label = { Text("Cidade Pix") },
            singleLine = true,
            shape = RoundedCornerShape(12.dp),
            modifier = Modifier.fillMaxWidth()
        )
        OutlinedTextField(
            value = steamId,
            onValueChange = { steamId = it.take(64) },
            label = { Text("SteamID64 (para sync de horas)") },
            placeholder = { Text("Ex: 76561198000000000") },
            singleLine = true,
            shape = RoundedCornerShape(12.dp),
            modifier = Modifier
                .fillMaxWidth()
                .testTag("profile_steam_input")
        )
    }
}

@Composable
fun ProfileBadgesAndWrappedDialog(
    state: SquadVaultUiState,
    initialTab: Int = 0,
    onEditProfile: () -> Unit,
    onDismiss: () -> Unit
) {
    var openWrappedStory by remember(initialTab) { mutableStateOf(initialTab == 1) }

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

    if (openWrappedStory) {
        WrappedStoryOverlay(
            state = state,
            wrapped = wrapped,
            onDismiss = {
                if (initialTab == 1) {
                    onDismiss()
                } else {
                    openWrappedStory = false
                }
            }
        )
        return
    }

    SquadBottomSheet(
        onDismiss = onDismiss,
        title = state.userProfile?.name ?: "Jogador",
        headerContent = {
            PlayerAvatar(
                name = state.userProfile?.name ?: "J",
                colorHex = state.userProfile?.avatarColorHex ?: "#CBA6F7",
                size = 42.dp,
                showOnlineDot = true
            )
            Spacer(Modifier.width(12.dp))
            Column {
                Text(
                    text = state.userProfile?.name ?: "Jogador",
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.Bold
                )
                Text(
                    text = "${state.userProfile?.handle ?: "@jogador"} · ${wrapped.unlockedBadgesCount}/8 badges",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        },
        footer = {
            OutlinedButton(
                onClick = {
                    onDismiss()
                    onEditProfile()
                },
                shape = RoundedCornerShape(12.dp)
            ) {
                Icon(Icons.Rounded.Edit, contentDescription = null, modifier = Modifier.size(16.dp))
                Spacer(Modifier.width(6.dp))
                Text("Editar Perfil & Pix")
            }
        }
    ) {
        // Highlight banner to launch the full-screen Wrapped Story viewer
        Surface(
            shape = RoundedCornerShape(16.dp),
            color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.55f),
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.5f)),
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(16.dp))
                .clickable { openWrappedStory = true }
                .testTag("open_wrapped_story_btn")
        ) {
            Row(
                modifier = Modifier.padding(14.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    modifier = Modifier.weight(1f)
                ) {
                    Icon(Icons.Rounded.AutoAwesome, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                    Column {
                        Text(
                            text = "SquadVault Wrapped ${wrapped.year}",
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.Bold
                        )
                        Text(
                            text = "Ver retrospectiva animada em 5 slides",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
                Icon(
                    imageVector = Icons.AutoMirrored.Rounded.KeyboardArrowRight,
                    contentDescription = "Abrir Wrapped",
                    tint = MaterialTheme.colorScheme.primary
                )
            }
        }

        Spacer(Modifier.height(4.dp))
        Text(
            text = "CONQUISTAS (8 BADGES)",
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            letterSpacing = 0.8.sp
        )

        badges.forEach { item ->
            Surface(
                shape = RoundedCornerShape(14.dp),
                color = if (item.unlocked) MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.35f)
                else MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f),
                border = BorderStroke(
                    1.dp,
                    if (item.unlocked) MaterialTheme.colorScheme.primary.copy(alpha = 0.5f)
                    else LocalSquadColors.current.cardBorder
                ),
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier.padding(12.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(item.badge.emoji, style = MaterialTheme.typography.titleLarge)
                    Spacer(Modifier.width(12.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(item.badge.title, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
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
    }
}

@Composable
fun SettingsDialog(
    state: SquadVaultUiState,
    onSelectTheme: (AppThemePreset) -> Unit,
    onOpenProfileBadges: () -> Unit = {},
    onSaveProfile: (name: String, handle: String, colorHex: String, pixKey: String, pixCity: String, steamId: String) -> Unit = { _, _, _, _, _, _ -> },
    onToggleChatNotifications: (Boolean) -> Unit = {},
    onToggleUrgentNotifications: (Boolean) -> Unit = {},
    onTogglePromoNotifications: (Boolean) -> Unit = {},
    onOpenManageFamily: () -> Unit,
    onSignOut: () -> Unit = {},
    onDeleteAccount: () -> Unit = {},
    onSaveDiscordConfig: (DiscordConfig) -> Unit,
    onTestDiscordWebhook: (String) -> Unit,
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    var tabIdx by remember { mutableIntStateOf(0) }
    var showDeleteAccountConfirm by remember { mutableStateOf(false) }
    val activeFamily = state.activeFamily
    var discordCfg by remember(activeFamily?.id, activeFamily?.discordConfig) {
        mutableStateOf(activeFamily?.parsedDiscordConfig() ?: DiscordConfig())
    }
    val ext = LocalSquadColors.current

    // Inline profile form state (eliminates redundant Perfil / Editar Perfil / Chave Pix buttons)
    val profile = state.userProfile
    var name by remember(profile?.id, profile?.name) { mutableStateOf(profile?.name.orEmpty()) }
    var handle by remember(profile?.id, profile?.handle) { mutableStateOf(profile?.handle.orEmpty()) }
    var colorHex by remember(profile?.id, profile?.avatarColorHex) { mutableStateOf(profile?.avatarColorHex ?: "#CBA6F7") }
    var pixKey by remember(profile?.id, profile?.pixKey) { mutableStateOf(profile?.pixKey.orEmpty()) }
    var pixCity by remember(profile?.id, profile?.pixCity) { mutableStateOf(profile?.pixCity?.ifBlank { "SAO PAULO" } ?: "SAO PAULO") }
    var steamId by remember(profile?.id, profile?.steamId) { mutableStateOf(profile?.steamId.orEmpty()) }

    var hasSystemNotifPermission by remember {
        mutableStateOf(SquadNotificationHelper.hasPostNotificationsPermission(context))
    }
    val notifPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        hasSystemNotifPermission = granted || SquadNotificationHelper.hasPostNotificationsPermission(context)
    }

    if (showDeleteAccountConfirm) {
        AlertDialog(
            onDismissRequest = { showDeleteAccountConfirm = false },
            icon = {
                Icon(
                    imageVector = Icons.Rounded.DeleteForever,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.error
                )
            },
            title = { Text("Excluir sua conta do SquadVault?") },
            text = {
                Text(
                    "Seu perfil, progresso global de jogos, wishlists pessoais e participação nos grupos serão removidos permanentemente. Essa ação não pode ser desfeita."
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        showDeleteAccountConfirm = false
                        onDismiss()
                        onDeleteAccount()
                    },
                    colors = ButtonDefaults.buttonColors(
                        containerColor = MaterialTheme.colorScheme.error,
                        contentColor = MaterialTheme.colorScheme.onError
                    ),
                    modifier = Modifier.testTag("confirm_delete_user_account_btn")
                ) {
                    Text("Excluir definitivamente")
                }
            },
            dismissButton = {
                TextButton(onClick = { showDeleteAccountConfirm = false }) {
                    Text("Cancelar")
                }
            }
        )
    }

    SquadBottomSheet(
        onDismiss = onDismiss,
        title = "Configurações",
        subtitle = "Perfil, temas, notificações e integrações",
        icon = Icons.Rounded.Settings
    ) {
        // 3-pill switcher (Geral | Alertas | Discord)
        Surface(
            shape = RoundedCornerShape(14.dp),
            color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f),
            border = BorderStroke(1.dp, ext.cardBorder),
            modifier = Modifier.fillMaxWidth()
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(4.dp),
                horizontalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                listOf("Geral", "Alertas", "Discord").forEachIndexed { idx, label ->
                    val selected = tabIdx == idx
                    Surface(
                        shape = RoundedCornerShape(10.dp),
                        color = if (selected) MaterialTheme.colorScheme.primaryContainer else Color.Transparent,
                        border = if (selected) BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.55f)) else null,
                        modifier = Modifier
                            .weight(1f)
                            .clip(RoundedCornerShape(10.dp))
                            .clickable { tabIdx = idx }
                            .testTag("settings_tab_$idx")
                    ) {
                        Box(
                            modifier = Modifier.padding(vertical = 9.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                text = label,
                                style = MaterialTheme.typography.labelLarge,
                                fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                                color = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1
                            )
                        }
                    }
                }
            }
        }

        AnimatedContent(
            targetState = tabIdx,
            transitionSpec = { fadeIn(tween(180)) togetherWith fadeOut(tween(140)) },
            label = "settings_tab_transition"
        ) { currentTab ->
            Column(
                modifier = Modifier.fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                when (currentTab) {
                    0 -> {
                        // Inline Profile, Pix & Steam editor directly inside Settings
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.Person,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.primary,
                                    modifier = Modifier.size(16.dp)
                                )
                                Text(
                                    text = "PERFIL, PIX & STEAM",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    letterSpacing = 0.8.sp
                                )
                            }
                            TextButton(
                                onClick = {
                                    onDismiss()
                                    onOpenProfileBadges()
                                },
                                modifier = Modifier.testTag("settings_open_badges_btn")
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.AutoAwesome,
                                    contentDescription = null,
                                    modifier = Modifier.size(15.dp)
                                )
                                Spacer(Modifier.width(4.dp))
                                Text("Badges & Wrapped", style = MaterialTheme.typography.labelMedium)
                            }
                        }

                        Surface(
                            shape = RoundedCornerShape(16.dp),
                            color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.36f),
                            border = BorderStroke(1.dp, ext.cardBorder),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(
                                modifier = Modifier.padding(14.dp),
                                verticalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                                ) {
                                    PlayerAvatar(
                                        name = name.ifBlank { "J" },
                                        colorHex = colorHex,
                                        size = 44.dp,
                                        showOnlineDot = true
                                    )
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = name.ifBlank { "Jogador" },
                                            style = MaterialTheme.typography.titleSmall,
                                            fontWeight = FontWeight.Bold,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                        Text(
                                            text = handle.ifBlank { "@jogador" },
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                }

                                Row(
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                    modifier = Modifier.horizontalScroll(rememberScrollState())
                                ) {
                                    SquadVaultCoreRepository.AVATAR_COLORS.forEach { hex ->
                                        val active = hex == colorHex
                                        Box(
                                            modifier = Modifier
                                                .size(30.dp)
                                                .clip(CircleShape)
                                                .background(parseHexColor(hex))
                                                .border(
                                                    if (active) 2.5.dp else 0.dp,
                                                    MaterialTheme.colorScheme.onBackground,
                                                    CircleShape
                                                )
                                                .clickable { colorHex = hex }
                                        )
                                    }
                                }

                                OutlinedTextField(
                                    value = name,
                                    onValueChange = { name = it.take(60) },
                                    label = { Text("Nome de exibição") },
                                    singleLine = true,
                                    shape = RoundedCornerShape(12.dp),
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .testTag("profile_name_input")
                                )
                                OutlinedTextField(
                                    value = handle,
                                    onValueChange = { handle = it.take(40) },
                                    label = { Text("@Handle") },
                                    singleLine = true,
                                    shape = RoundedCornerShape(12.dp),
                                    modifier = Modifier.fillMaxWidth()
                                )
                                OutlinedTextField(
                                    value = pixKey,
                                    onValueChange = { pixKey = it.take(140) },
                                    label = { Text("Chave Pix (CPF, e-mail, celular ou aleatória)") },
                                    singleLine = true,
                                    shape = RoundedCornerShape(12.dp),
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .testTag("profile_pix_input")
                                )
                                OutlinedTextField(
                                    value = pixCity,
                                    onValueChange = { pixCity = it.take(40) },
                                    label = { Text("Cidade Pix") },
                                    singleLine = true,
                                    shape = RoundedCornerShape(12.dp),
                                    modifier = Modifier.fillMaxWidth()
                                )
                                OutlinedTextField(
                                    value = steamId,
                                    onValueChange = { steamId = it.take(64) },
                                    label = { Text("SteamID64 (importar biblioteca e horas)") },
                                    placeholder = { Text("Ex: 76561198000000000") },
                                    singleLine = true,
                                    shape = RoundedCornerShape(12.dp),
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .testTag("profile_steam_input")
                                )

                                Button(
                                    onClick = {
                                        onSaveProfile(name, handle, colorHex, pixKey, pixCity, steamId)
                                    },
                                    shape = RoundedCornerShape(12.dp),
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .height(48.dp)
                                        .testTag("profile_save_button")
                                ) {
                                    Text("Salvar Perfil, Pix & Steam", fontWeight = FontWeight.Bold)
                                }
                            }
                        }

                        // 2-Column Theme Grid
                        Spacer(Modifier.height(2.dp))
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Palette,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(16.dp)
                            )
                            Text(
                                text = "TEMA E APARÊNCIA",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                letterSpacing = 0.8.sp
                            )
                        }

                        AppThemePreset.entries.chunked(2).forEach { rowPresets ->
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                rowPresets.forEach { preset ->
                                    val selected = preset == state.themePreset
                                    ThemeVisualTile(
                                        preset = preset,
                                        selected = selected,
                                        onClick = { onSelectTheme(preset) },
                                        modifier = Modifier.weight(1f)
                                    )
                                }
                                if (rowPresets.size == 1) {
                                    Spacer(Modifier.weight(1f))
                                }
                            }
                        }

                        if (activeFamily != null) {
                            Spacer(Modifier.height(2.dp))
                            Text(
                                text = "FAMÍLIA ATIVA (${activeFamily.name.uppercase()})",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                letterSpacing = 0.8.sp
                            )
                            SettingsActionRow(
                                icon = Icons.Rounded.Groups,
                                title = "Gerenciar Família & Convites",
                                subtitle = "Código ${activeFamily.inviteCode} · ${activeFamily.memberUids.size} membros",
                                onClick = {
                                    onDismiss()
                                    onOpenManageFamily()
                                }
                            )
                        }

                        Spacer(Modifier.height(2.dp))
                        AppUpdateSettingsCard()

                        Spacer(Modifier.height(2.dp))
                        SettingsActionRow(
                            icon = Icons.AutoMirrored.Rounded.Logout,
                            title = "Sair da Conta",
                            subtitle = "Encerrar sessão ou trocar de conta",
                            iconTint = MaterialTheme.colorScheme.error,
                            titleColor = MaterialTheme.colorScheme.error,
                            onClick = {
                                onDismiss()
                                onSignOut()
                            }
                        )

                        SettingsActionRow(
                            icon = Icons.Rounded.DeleteForever,
                            title = "Excluir Minha Conta",
                            subtitle = "Apagar permanentemente perfil, wishlists e acesso",
                            iconTint = MaterialTheme.colorScheme.error,
                            titleColor = MaterialTheme.colorScheme.error,
                            onClick = { showDeleteAccountConfirm = true },
                            modifier = Modifier.testTag("settings_delete_account_btn")
                        )
                    }
                    1 -> {
                        // Notification Preferences Tab
                        val notifPrefs = state.notificationPreferences
                        Surface(
                            shape = RoundedCornerShape(16.dp),
                            color = if (hasSystemNotifPermission) {
                                ext.statusAvailable.copy(alpha = 0.12f)
                            } else {
                                MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.45f)
                            },
                            border = BorderStroke(
                                1.dp,
                                if (hasSystemNotifPermission) ext.statusAvailable.copy(alpha = 0.45f)
                                else MaterialTheme.colorScheme.error.copy(alpha = 0.45f)
                            ),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Row(
                                modifier = Modifier.padding(14.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(12.dp)
                            ) {
                                Icon(
                                    imageVector = if (hasSystemNotifPermission) {
                                        Icons.Rounded.NotificationsActive
                                    } else {
                                        Icons.Rounded.NotificationsOff
                                    },
                                    contentDescription = null,
                                    tint = if (hasSystemNotifPermission) ext.statusAvailable else MaterialTheme.colorScheme.error,
                                    modifier = Modifier.size(24.dp)
                                )
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = if (hasSystemNotifPermission) {
                                            "Notificações ativas no celular"
                                        } else {
                                            "Notificações bloqueadas no Android"
                                        },
                                        style = MaterialTheme.typography.titleSmall,
                                        fontWeight = FontWeight.Bold
                                    )
                                    Text(
                                        text = if (hasSystemNotifPermission) {
                                            "Escolha abaixo quais alertas você quer receber."
                                        } else {
                                            "Ative a permissão para receber avisos de chat, 2FA, cutucão e promoções."
                                        },
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }
                        }

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            if (!hasSystemNotifPermission && Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                                Button(
                                    onClick = {
                                        notifPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                                    },
                                    shape = RoundedCornerShape(12.dp),
                                    modifier = Modifier
                                        .weight(1f)
                                        .height(46.dp)
                                        .testTag("request_notif_permission_btn")
                                ) {
                                    Text("Permitir agora", fontWeight = FontWeight.SemiBold)
                                }
                            }
                            OutlinedButton(
                                onClick = {
                                    val intent = Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS).apply {
                                        putExtra(Settings.EXTRA_APP_PACKAGE, context.packageName)
                                    }
                                    runCatching { context.startActivity(intent) }
                                },
                                shape = RoundedCornerShape(12.dp),
                                modifier = Modifier
                                    .weight(1f)
                                    .height(46.dp)
                                    .testTag("open_system_notif_settings_btn")
                            ) {
                                Text("Ajustes do Android", fontWeight = FontWeight.SemiBold)
                            }
                        }

                        Text(
                            text = "TIPOS DE NOTIFICAÇÃO",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            letterSpacing = 0.8.sp
                        )

                        Surface(
                            shape = RoundedCornerShape(16.dp),
                            color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.36f),
                            border = BorderStroke(1.dp, ext.cardBorder),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(
                                modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
                                verticalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                NotificationToggleRow(
                                    title = "Chat da família",
                                    subtitle = "Mensagens novas e menções com @ no chat do grupo",
                                    checked = notifPrefs.chatEnabled,
                                    onCheckedChange = onToggleChatNotifications,
                                    testTag = "notif_toggle_chat"
                                )
                                HorizontalDivider(color = ext.cardBorder)
                                NotificationToggleRow(
                                    title = "Alertas urgentes (2FA e Cutucão)",
                                    subtitle = "Pedidos/respostas de código 2FA e cutucões em contas em uso",
                                    checked = notifPrefs.urgentEnabled,
                                    onCheckedChange = onToggleUrgentNotifications,
                                    testTag = "notif_toggle_urgent"
                                )
                                HorizontalDivider(color = ext.cardBorder)
                                NotificationToggleRow(
                                    title = "Radar de promoções da Wishlist",
                                    subtitle = "Verifica ofertas na Steam a cada 6h e avisa quando baixar o preço",
                                    checked = notifPrefs.promosEnabled,
                                    onCheckedChange = onTogglePromoNotifications,
                                    testTag = "notif_toggle_promos"
                                )
                            }
                        }

                        Text(
                            text = "Dica: tocar em qualquer notificação abre o SquadVault direto na aba certa (Chat, Contas ou Wishlists).",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    else -> {
                        if (activeFamily == null) {
                            Text(
                                text = "Selecione ou crie uma família para configurar o Webhook do Discord.",
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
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
                                shape = RoundedCornerShape(12.dp),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("discord_webhook_url_input")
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
                                    shape = RoundedCornerShape(12.dp),
                                    modifier = Modifier
                                        .weight(1f)
                                        .height(48.dp)
                                ) {
                                    Icon(Icons.AutoMirrored.Rounded.Send, contentDescription = null, modifier = Modifier.size(16.dp))
                                    Spacer(Modifier.width(4.dp))
                                    Text("Testar")
                                }
                                Button(
                                    onClick = { onSaveDiscordConfig(discordCfg) },
                                    shape = RoundedCornerShape(12.dp),
                                    modifier = Modifier
                                        .weight(1f)
                                        .height(48.dp)
                                        .testTag("save_discord_config_btn")
                                ) {
                                    Text("Salvar")
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun ThemeVisualTile(
    preset: AppThemePreset,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val ext = LocalSquadColors.current
    Surface(
        shape = RoundedCornerShape(16.dp),
        color = if (selected) MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.42f)
        else MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.4f),
        border = BorderStroke(
            if (selected) 1.5.dp else 1.dp,
            if (selected) MaterialTheme.colorScheme.primary else ext.cardBorder
        ),
        modifier = modifier
            .clip(RoundedCornerShape(16.dp))
            .clickable(onClick = onClick)
            .testTag("theme_preset_${preset.id}")
    ) {
        Column(
            modifier = Modifier.padding(10.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            // Miniature UI preview pill matching screenshot
            Surface(
                shape = RoundedCornerShape(10.dp),
                color = Color(preset.bgHex),
                border = BorderStroke(1.dp, Color.Gray.copy(alpha = 0.25f)),
                modifier = Modifier
                    .fillMaxWidth()
                    .height(34.dp)
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .height(14.dp)
                            .clip(RoundedCornerShape(4.dp))
                            .background(Color(preset.surfaceHex))
                    )
                    Spacer(Modifier.width(8.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                        Box(
                            modifier = Modifier
                                .size(13.dp)
                                .clip(CircleShape)
                                .background(Color(preset.accentHex).copy(alpha = 0.55f))
                        )
                        Box(
                            modifier = Modifier
                                .size(13.dp)
                                .clip(CircleShape)
                                .background(Color(preset.accentHex))
                        )
                    }
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = preset.displayName,
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = preset.subtitle,
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                if (selected) {
                    Box(
                        modifier = Modifier
                            .size(22.dp)
                            .clip(CircleShape)
                            .background(MaterialTheme.colorScheme.primary),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Check,
                            contentDescription = "Selecionado",
                            tint = MaterialTheme.colorScheme.onPrimary,
                            modifier = Modifier.size(14.dp)
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun SettingsActionRow(
    icon: ImageVector,
    title: String,
    subtitle: String,
    iconTint: Color = MaterialTheme.colorScheme.primary,
    titleColor: Color = MaterialTheme.colorScheme.onSurface,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val ext = LocalSquadColors.current
    Surface(
        shape = RoundedCornerShape(14.dp),
        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.42f),
        border = BorderStroke(1.dp, ext.cardBorder),
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(14.dp))
            .clickable(onClick = onClick)
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = iconTint,
                modifier = Modifier.size(20.dp)
            )
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.SemiBold,
                    color = titleColor,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            Icon(
                imageVector = Icons.AutoMirrored.Rounded.KeyboardArrowRight,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.size(20.dp)
            )
        }
    }
}

@Composable
private fun NotificationToggleRow(
    title: String,
    subtitle: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    testTag: String
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = title,
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.SemiBold,
                color = MaterialTheme.colorScheme.onSurface
            )
            Text(
                text = subtitle,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
        Switch(
            checked = checked,
            onCheckedChange = onCheckedChange,
            modifier = Modifier.testTag(testTag)
        )
    }
}
