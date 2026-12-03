package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.CloudDownload
import androidx.compose.material.icons.rounded.ErrorOutline
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Sync
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import com.example.data.model.AccountRuleProfile
import com.example.data.model.normalizeGameKey
import com.example.data.remote.SteamOwnedGameDto
import com.example.ui.SquadVaultUiState
import com.example.ui.components.SquadBottomSheet
import com.example.ui.components.StatusPill
import com.example.ui.theme.LocalSquadColors
import kotlinx.coroutines.launch

@Composable
fun SteamLibraryImportSheet(
    state: SquadVaultUiState,
    onFetchOwnedGames: suspend (String?) -> Result<List<SteamOwnedGameDto>>,
    onImportGames: (List<SteamOwnedGameDto>, String?, () -> Unit) -> Unit,
    onSyncRecentHours: () -> Unit,
    onDismiss: () -> Unit
) {
    val ext = LocalSquadColors.current
    val scope = rememberCoroutineScope()

    val savedSteamId = state.userProfile?.steamId.orEmpty()
    var steamIdInput by remember(savedSteamId) { mutableStateOf(savedSteamId) }
    var searchQuery by remember { mutableStateOf("") }
    var isLoading by remember { mutableStateOf(false) }
    var errorMessage by remember { mutableStateOf<String?>(null) }
    var fetchedGames by remember { mutableStateOf<List<SteamOwnedGameDto>>(emptyList()) }
    var hasLoadedOnce by remember { mutableStateOf(false) }

    // Strictly restrict account linking to ONLY accounts owned by the current user
    val mySteamAccounts = remember(state.live.accounts, state.currentUserId) {
        val owned = state.live.accounts.filter { it.ownerId == state.currentUserId }
        val steamOwned = owned.filter {
            it.parsedProfile() == AccountRuleProfile.STEAM_FAMILY ||
                it.platform.contains("steam", ignoreCase = true) ||
                it.platform.contains("pc", ignoreCase = true)
        }
        steamOwned.ifEmpty { owned }
    }
    var selectedAccountId by remember(mySteamAccounts) {
        mutableStateOf(mySteamAccounts.firstOrNull()?.id)
    }

    val existingByKey = remember(state.live.games) {
        val map = mutableMapOf<String, MutableList<com.example.data.model.CatalogGame>>()
        state.live.games.forEach { g ->
            val storedKey = g.gameKey.trim()
            val titleKey = normalizeGameKey(g.title)
            if (storedKey.isNotBlank()) map.getOrPut(storedKey) { mutableListOf() }.add(g)
            if (titleKey.isNotBlank() && titleKey != storedKey) map.getOrPut(titleKey) { mutableListOf() }.add(g)
        }
        map
    }
    val selectedAppIds = remember { mutableStateMapOf<Long, Boolean>() }

    fun needsLinkOnly(game: SteamOwnedGameDto): Boolean {
        val matches = existingByKey[normalizeGameKey(game.name)].orEmpty()
        if (matches.isEmpty()) return false
        val accId = selectedAccountId ?: return false
        return matches.any { g -> g.parsedCopies().none { it.accountId == accId } }
    }

    fun isAlreadyCovered(game: SteamOwnedGameDto): Boolean {
        val matches = existingByKey[normalizeGameKey(game.name)].orEmpty()
        if (matches.isEmpty()) return false
        val accId = selectedAccountId ?: return true
        return matches.all { g -> g.parsedCopies().any { it.accountId == accId } }
    }

    fun loadLibrary(idToFetch: String) {
        val clean = idToFetch.trim()
        if (!Regex("^\\d{17}$").matches(clean)) {
            errorMessage = "Informe um SteamID64 válido (17 dígitos). Você encontra nas Configurações ou no seu perfil Steam."
            return
        }
        scope.launch {
            isLoading = true
            errorMessage = null
            onFetchOwnedGames(clean)
                .onSuccess { list ->
                    fetchedGames = list
                    hasLoadedOnce = true
                    selectedAppIds.clear()
                    // Pre-select ALL actionable games (new + missing copy for user's own account)
                    list.filterNot { isAlreadyCovered(it) }
                        .forEach { selectedAppIds[it.appId] = true }
                    if (list.isEmpty()) {
                        errorMessage = "Nenhum jogo encontrado. Verifique na Steam se Privacidade → Detalhes dos jogos está como Público."
                    }
                }
                .onFailure { err ->
                    hasLoadedOnce = true
                    errorMessage = err.localizedMessage ?: "Não foi possível carregar sua biblioteca Steam."
                }
            isLoading = false
        }
    }

    LaunchedEffect(savedSteamId) {
        if (Regex("^\\d{17}$").matches(savedSteamId.trim()) && !hasLoadedOnce) {
            loadLibrary(savedSteamId)
        }
    }

    // Re-evaluate pre-selected actionable games if user switches between their own accounts
    LaunchedEffect(selectedAccountId, fetchedGames) {
        if (fetchedGames.isNotEmpty()) {
            selectedAppIds.clear()
            fetchedGames.filterNot { isAlreadyCovered(it) }
                .forEach { selectedAppIds[it.appId] = true }
        }
    }

    val filteredGames = remember(fetchedGames, searchQuery, existingByKey, selectedAccountId) {
        val q = searchQuery.trim().lowercase()
        val base = if (q.isEmpty()) fetchedGames
        else fetchedGames.filter { it.name.lowercase().contains(q) }
        // Show actionable games (new or + Cópia) first so shared games to link are immediately visible
        base.sortedBy { if (isAlreadyCovered(it)) 1 else 0 }
    }

    val newGamesCount = remember(fetchedGames, existingByKey) {
        fetchedGames.count { normalizeGameKey(it.name) !in existingByKey }
    }
    val linkableGamesCount = remember(fetchedGames, existingByKey, selectedAccountId) {
        fetchedGames.count { needsLinkOnly(it) }
    }
    val actionableGames = remember(fetchedGames, existingByKey, selectedAccountId) {
        fetchedGames.filterNot { isAlreadyCovered(it) }
    }
    val selectedGames = remember(fetchedGames, selectedAppIds.toMap(), existingByKey, selectedAccountId) {
        fetchedGames.filter {
            selectedAppIds[it.appId] == true && !isAlreadyCovered(it)
        }
    }

    SquadBottomSheet(
        onDismiss = onDismiss,
        title = "Importar Biblioteca Steam",
        subtitle = "Puxe seus jogos e vincule cópias à sua conta no catálogo",
        icon = Icons.Rounded.CloudDownload,
        footer = {
            TextButton(onClick = onDismiss) { Text("Fechar") }
            Button(
                onClick = {
                    onImportGames(selectedGames, selectedAccountId) { onDismiss() }
                },
                enabled = selectedGames.isNotEmpty() && !state.isSyncingSteam && !isLoading,
                shape = RoundedCornerShape(12.dp),
                modifier = Modifier.testTag("steam_import_confirm_btn")
            ) {
                if (state.isSyncingSteam) {
                    CircularProgressIndicator(
                        modifier = Modifier.size(16.dp),
                        strokeWidth = 2.dp,
                        color = MaterialTheme.colorScheme.onPrimary
                    )
                    Spacer(Modifier.width(8.dp))
                    Text("Importando...")
                } else {
                    Text("Importar (${selectedGames.size})", fontWeight = FontWeight.Bold)
                }
            }
        }
    ) {
        // SteamID64 input + Fetch trigger
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            OutlinedTextField(
                value = steamIdInput,
                onValueChange = { steamIdInput = it.filter { ch -> ch.isDigit() }.take(17) },
                label = { Text("SteamID64 (17 dígitos)") },
                placeholder = { Text("76561198000000000") },
                singleLine = true,
                shape = RoundedCornerShape(12.dp),
                modifier = Modifier
                    .weight(1f)
                    .testTag("steam_import_id_input")
            )
            Button(
                onClick = { loadLibrary(steamIdInput) },
                enabled = !isLoading && steamIdInput.length == 17,
                shape = RoundedCornerShape(12.dp),
                contentPadding = PaddingValues(horizontal = 14.dp, vertical = 14.dp),
                modifier = Modifier.testTag("steam_import_fetch_btn")
            ) {
                Text("Buscar")
            }
        }

        // Link to current user's own Steam account only
        Spacer(Modifier.height(10.dp))
        if (mySteamAccounts.isNotEmpty()) {
            Text(
                text = "Vincular cópias à sua conta:",
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Spacer(Modifier.height(4.dp))
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                mySteamAccounts.forEach { acc ->
                    FilterChip(
                        selected = selectedAccountId == acc.id,
                        onClick = { selectedAccountId = acc.id },
                        label = { Text(acc.name, maxLines = 1, overflow = TextOverflow.Ellipsis) }
                    )
                }
                FilterChip(
                    selected = selectedAccountId == null,
                    onClick = { selectedAccountId = null },
                    label = { Text("Sem vínculo") }
                )
            }
        } else {
            Surface(
                shape = RoundedCornerShape(12.dp),
                color = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.45f),
                border = BorderStroke(1.dp, ext.cardBorder),
                modifier = Modifier.fillMaxWidth()
            ) {
                Text(
                    text = "Você ainda não cadastrou sua conta Steam na aba Contas. Cadastre a sua conta primeiro para vincular suas cópias automaticamente (ou importe sem vínculo).",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurface,
                    modifier = Modifier.padding(10.dp)
                )
            }
        }

        // Secondary action for recent playtime hours sync
        Spacer(Modifier.height(8.dp))
        OutlinedButton(
            onClick = onSyncRecentHours,
            enabled = !state.isSyncingSteam,
            shape = RoundedCornerShape(12.dp),
            modifier = Modifier.fillMaxWidth()
        ) {
            Icon(Icons.Rounded.Sync, contentDescription = null, modifier = Modifier.size(16.dp), tint = Color(0xFF66C0F4))
            Spacer(Modifier.width(6.dp))
            Text("Sincronizar também horas jogadas recentes (Ranking)")
        }

        Spacer(Modifier.height(10.dp))

        when {
            isLoading -> {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = 32.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        CircularProgressIndicator()
                        Spacer(Modifier.height(10.dp))
                        Text(
                            text = "Buscando jogos da sua biblioteca Steam...",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }

            errorMessage != null -> {
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.45f),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.error.copy(alpha = 0.5f)),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier.padding(12.dp),
                        verticalAlignment = Alignment.Top,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.ErrorOutline,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.error,
                            modifier = Modifier.size(20.dp)
                        )
                        Text(
                            text = errorMessage!!,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onErrorContainer
                        )
                    }
                }
            }

            fetchedGames.isNotEmpty() -> {
                val suspectedPrivatePlaytime = remember(fetchedGames) {
                    fetchedGames.size >= 5 && fetchedGames.all { it.playtimeForeverMinutes <= 0 }
                }
                if (suspectedPrivatePlaytime) {
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = Color(0xFFF59E0B).copy(alpha = 0.14f),
                        border = BorderStroke(1.dp, Color(0xFFF59E0B).copy(alpha = 0.45f)),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            modifier = Modifier.padding(10.dp),
                            verticalAlignment = Alignment.Top,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.ErrorOutline,
                                contentDescription = null,
                                tint = Color(0xFFF59E0B),
                                modifier = Modifier.size(18.dp)
                            )
                            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                Text(
                                    text = "Horas de jogo ocultas pela Steam (0h em todos os jogos)",
                                    style = MaterialTheme.typography.labelMedium,
                                    fontWeight = FontWeight.Bold,
                                    color = Color(0xFFF59E0B)
                                )
                                Text(
                                    text = "Na Steam, abra Editar Perfil → Privacidade → Detalhes dos jogos e desmarque \"Manter sempre privado o meu tempo de jogo total\".",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurface
                                )
                            }
                        }
                    }
                    Spacer(Modifier.height(8.dp))
                }

                OutlinedTextField(
                    value = searchQuery,
                    onValueChange = { searchQuery = it },
                    leadingIcon = { Icon(Icons.Rounded.Search, contentDescription = null, modifier = Modifier.size(18.dp)) },
                    placeholder = { Text("Filtrar ${fetchedGames.size} jogos da Steam...") },
                    singleLine = true,
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.fillMaxWidth()
                )

                Spacer(Modifier.height(8.dp))

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    val alreadyLinkedCount = fetchedGames.size - actionableGames.size
                    val summaryLabel = buildString {
                        append("$newGamesCount novos")
                        if (linkableGamesCount > 0) append(" · $linkableGamesCount +cópia")
                        append(" · $alreadyLinkedCount já no catálogo")
                    }
                    Text(
                        text = summaryLabel,
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.weight(1f),
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(2.dp)) {
                        TextButton(
                            onClick = {
                                actionableGames.forEach { selectedAppIds[it.appId] = true }
                            },
                            contentPadding = PaddingValues(horizontal = 8.dp, vertical = 2.dp)
                        ) {
                            Text("Todos (${actionableGames.size})", style = MaterialTheme.typography.labelSmall)
                        }
                        TextButton(
                            onClick = { selectedAppIds.clear() },
                            contentPadding = PaddingValues(horizontal = 8.dp, vertical = 2.dp)
                        ) {
                            Text("Limpar", style = MaterialTheme.typography.labelSmall)
                        }
                    }
                }

                LazyColumn(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(max = 310.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    items(filteredGames, key = { it.appId }) { game ->
                        val covered = isAlreadyCovered(game)
                        val linkOnly = needsLinkOnly(game)
                        val checked = selectedAppIds[game.appId] == true
                        val hours = game.playtimeForeverMinutes / 60

                        Surface(
                            shape = RoundedCornerShape(12.dp),
                            color = if (checked && !covered) {
                                MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.35f)
                            } else {
                                MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.35f)
                            },
                            border = BorderStroke(
                                1.dp,
                                if (checked && !covered) MaterialTheme.colorScheme.primary.copy(alpha = 0.55f)
                                else ext.cardBorder
                            ),
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(12.dp))
                                .clickable(enabled = !covered) {
                                    selectedAppIds[game.appId] = !checked
                                }
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                AsyncImage(
                                    model = game.resolvedCoverUrl(),
                                    contentDescription = game.name,
                                    contentScale = ContentScale.Crop,
                                    modifier = Modifier
                                        .width(64.dp)
                                        .height(32.dp)
                                        .clip(RoundedCornerShape(6.dp))
                                )
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = game.name,
                                        style = MaterialTheme.typography.bodyMedium,
                                        fontWeight = FontWeight.SemiBold,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    Text(
                                        text = when {
                                            linkOnly -> "Já no catálogo · adicionar cópia desta conta"
                                            hours > 0 -> "${hours}h jogadas na Steam"
                                            else -> "Ainda não jogado"
                                        },
                                        style = MaterialTheme.typography.labelSmall,
                                        color = if (linkOnly) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                                if (covered) {
                                    StatusPill(
                                        text = if (selectedAccountId != null) "Vinculado" else "No catálogo",
                                        color = ext.statusAvailable
                                    )
                                } else {
                                    if (linkOnly) {
                                        StatusPill(
                                            text = "+ Cópia",
                                            color = MaterialTheme.colorScheme.primary
                                        )
                                    }
                                    Checkbox(
                                        checked = checked,
                                        onCheckedChange = { selectedAppIds[game.appId] = it }
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}
