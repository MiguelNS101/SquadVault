package com.example.ui.shell

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Chat
import androidx.compose.material.icons.automirrored.rounded.Logout
import androidx.compose.material.icons.rounded.AccountBalanceWallet
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Badge
import androidx.compose.material.icons.rounded.CalendarMonth
import androidx.compose.material.icons.rounded.CardGiftcard
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.EmojiEvents
import androidx.compose.material.icons.rounded.GroupAdd
import androidx.compose.material.icons.rounded.Key
import androidx.compose.material.icons.rounded.KeyboardArrowDown
import androidx.compose.material.icons.rounded.Menu
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.SportsEsports
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material3.DrawerValue
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalDrawerSheet
import androidx.compose.material3.ModalNavigationDrawer
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.rememberDrawerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.ui.SquadTab
import com.example.ui.SquadVaultUiState
import com.example.ui.components.PlayerAvatar
import com.example.ui.theme.LocalSquadColors
import com.example.ui.theme.parseHexColor
import kotlinx.coroutines.launch

@Composable
fun AppShell(
    state: SquadVaultUiState,
    snackbarHostState: SnackbarHostState,
    onSelectTab: (SquadTab) -> Unit,
    onOpenFamilySwitcher: () -> Unit,
    onOpenCreateFamily: () -> Unit,
    onOpenJoinFamily: () -> Unit,
    onOpenManageFamily: () -> Unit,
    onOpenProfileBadges: () -> Unit,
    onOpenEditProfile: () -> Unit,
    onOpenSettings: () -> Unit,
    onSignOut: () -> Unit,
    content: @Composable () -> Unit
) {
    val scope = rememberCoroutineScope()
    val drawerState = rememberDrawerState(DrawerValue.Closed)

    BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
        val isWide = maxWidth >= 680.dp

        LaunchedEffect(isWide) {
            if (isWide && drawerState.isOpen) drawerState.close()
        }

        if (isWide) {
            Row(modifier = Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background)) {
                Surface(
                    color = MaterialTheme.colorScheme.surface,
                    border = androidx.compose.foundation.BorderStroke(1.dp, LocalSquadColors.current.cardBorder),
                    modifier = Modifier.width(236.dp).fillMaxHeight()
                ) {
                    SquadDrawerContent(
                        state = state,
                        onSelectTab = onSelectTab,
                        onOpenFamilySwitcher = onOpenFamilySwitcher,
                        onOpenCreateFamily = onOpenCreateFamily,
                        onOpenJoinFamily = onOpenJoinFamily,
                        onOpenManageFamily = onOpenManageFamily,
                        onOpenSettings = onOpenSettings
                    )
                }
                MainScaffoldArea(
                    state = state,
                    isWide = true,
                    snackbarHostState = snackbarHostState,
                    onOpenDrawer = {},
                    onOpenFamilySwitcher = onOpenFamilySwitcher,
                    onOpenProfileBadges = onOpenProfileBadges,
                    onOpenEditProfile = onOpenEditProfile,
                    onSignOut = onSignOut,
                    content = content
                )
            }
        } else {
            ModalNavigationDrawer(
                drawerState = drawerState,
                drawerContent = {
                    ModalDrawerSheet(
                        drawerContainerColor = MaterialTheme.colorScheme.surface,
                        modifier = Modifier.width(284.dp)
                    ) {
                        SquadDrawerContent(
                            state = state,
                            onSelectTab = { tab ->
                                onSelectTab(tab)
                                scope.launch { drawerState.close() }
                            },
                            onOpenFamilySwitcher = {
                                scope.launch { drawerState.close() }
                                onOpenFamilySwitcher()
                            },
                            onOpenCreateFamily = {
                                scope.launch { drawerState.close() }
                                onOpenCreateFamily()
                            },
                            onOpenJoinFamily = {
                                scope.launch { drawerState.close() }
                                onOpenJoinFamily()
                            },
                            onOpenManageFamily = {
                                scope.launch { drawerState.close() }
                                onOpenManageFamily()
                            },
                            onOpenSettings = {
                                scope.launch { drawerState.close() }
                                onOpenSettings()
                            }
                        )
                    }
                }
            ) {
                MainScaffoldArea(
                    state = state,
                    isWide = false,
                    snackbarHostState = snackbarHostState,
                    onOpenDrawer = { scope.launch { drawerState.open() } },
                    onOpenFamilySwitcher = onOpenFamilySwitcher,
                    onOpenProfileBadges = onOpenProfileBadges,
                    onOpenEditProfile = onOpenEditProfile,
                    onSignOut = onSignOut,
                    content = content
                )
            }
        }
    }
}

@Composable
private fun MainScaffoldArea(
    state: SquadVaultUiState,
    isWide: Boolean,
    snackbarHostState: SnackbarHostState,
    onOpenDrawer: () -> Unit,
    onOpenFamilySwitcher: () -> Unit,
    onOpenProfileBadges: () -> Unit,
    onOpenEditProfile: () -> Unit,
    onSignOut: () -> Unit,
    content: @Composable () -> Unit
) {
    var profileMenuExpanded by remember { mutableStateOf(false) }
    val activeFamily = state.activeFamily
    val profile = state.userProfile

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        contentWindowInsets = WindowInsets.safeDrawing,
        snackbarHost = { SnackbarHost(snackbarHostState) },
        topBar = {
            Surface(
                color = MaterialTheme.colorScheme.background,
                modifier = Modifier.fillMaxWidth().statusBarsPadding()
            ) {
                Column {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 10.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        // Element 1 (Left): Menu button (mobile) + Full Tab Title
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            if (!isWide) {
                                IconButton(
                                    onClick = onOpenDrawer,
                                    modifier = Modifier.testTag("drawer_menu_button")
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.Menu,
                                        contentDescription = "Abrir menu lateral",
                                        tint = MaterialTheme.colorScheme.onBackground
                                    )
                                }
                            } else {
                                Spacer(Modifier.width(8.dp))
                            }
                            Text(
                                text = state.activeTab.title,
                                style = MaterialTheme.typography.titleLarge,
                                color = MaterialTheme.colorScheme.onBackground,
                                maxLines = 1,
                                softWrap = false
                            )
                        }

                        // Element 2 (Center/Compact): Active Family Pill
                        val pillAccent = parseHexColor(activeFamily?.accentColorHex, MaterialTheme.colorScheme.primary)
                        Surface(
                            shape = RoundedCornerShape(20.dp),
                            color = MaterialTheme.colorScheme.surface,
                            border = BorderStroke(1.dp, pillAccent.copy(alpha = 0.45f)),
                            modifier = Modifier
                                .padding(horizontal = 8.dp)
                                .clip(RoundedCornerShape(20.dp))
                                .clickable(onClick = onOpenFamilySwitcher)
                                .testTag("family_switcher_pill")
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(5.dp)
                            ) {
                                Text(
                                    text = activeFamily?.emoji ?: "🛡️",
                                    style = MaterialTheme.typography.bodyMedium
                                )
                                Text(
                                    text = activeFamily?.name ?: "Sem Família",
                                    style = MaterialTheme.typography.labelLarge,
                                    color = MaterialTheme.colorScheme.onSurface,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.width(if (isWide) 130.dp else 94.dp)
                                )
                                if (state.otherFamiliesAlertCount > 0) {
                                    Box(
                                        modifier = Modifier
                                            .clip(CircleShape)
                                            .background(MaterialTheme.colorScheme.primaryContainer)
                                            .padding(horizontal = 5.dp, vertical = 1.dp)
                                    ) {
                                        Text(
                                            text = "+${state.otherFamiliesAlertCount}",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.primary
                                        )
                                    }
                                }
                                Icon(
                                    imageVector = Icons.Rounded.KeyboardArrowDown,
                                    contentDescription = "Trocar família",
                                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.size(16.dp)
                                )
                            }
                        }

                        // Element 3 (Right): User Avatar + Profile Menu
                        Box {
                            IconButton(
                                onClick = { profileMenuExpanded = true },
                                modifier = Modifier.testTag("profile_avatar_button")
                            ) {
                                PlayerAvatar(
                                    name = profile?.name ?: "J",
                                    colorHex = profile?.avatarColorHex ?: "#CBA6F7",
                                    size = 34.dp,
                                    showOnlineDot = true
                                )
                            }
                            DropdownMenu(
                                expanded = profileMenuExpanded,
                                onDismissRequest = { profileMenuExpanded = false }
                            ) {
                                DropdownMenuItem(
                                    text = { Text("Meu Perfil & Badges") },
                                    leadingIcon = { Icon(Icons.Rounded.Badge, contentDescription = null) },
                                    onClick = {
                                        profileMenuExpanded = false
                                        onOpenProfileBadges()
                                    }
                                )
                                DropdownMenuItem(
                                    text = { Text("Editar Perfil & Pix") },
                                    leadingIcon = { Icon(Icons.Rounded.Edit, contentDescription = null) },
                                    onClick = {
                                        profileMenuExpanded = false
                                        onOpenEditProfile()
                                    }
                                )
                                HorizontalDivider()
                                DropdownMenuItem(
                                    text = {
                                        Text(
                                            "Sair da Conta",
                                            color = MaterialTheme.colorScheme.error
                                        )
                                    },
                                    leadingIcon = {
                                        Icon(
                                            Icons.AutoMirrored.Rounded.Logout,
                                            contentDescription = null,
                                            tint = MaterialTheme.colorScheme.error
                                        )
                                    },
                                    onClick = {
                                        profileMenuExpanded = false
                                        onSignOut()
                                    }
                                )
                            }
                        }
                    }
                    HorizontalDivider(color = LocalSquadColors.current.cardBorder.copy(alpha = 0.6f))
                }
            }
        }
    ) { innerPadding ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
        ) {
            content()
        }
    }
}

@Composable
private fun SquadDrawerContent(
    state: SquadVaultUiState,
    onSelectTab: (SquadTab) -> Unit,
    onOpenFamilySwitcher: () -> Unit,
    onOpenCreateFamily: () -> Unit,
    onOpenJoinFamily: () -> Unit,
    onOpenManageFamily: () -> Unit,
    onOpenSettings: () -> Unit
) {
    val activeFamily = state.activeFamily
    val ext = LocalSquadColors.current

    Column(
        modifier = Modifier
            .fillMaxSize()
            .statusBarsPadding()
            .navigationBarsPadding()
            .padding(12.dp)
    ) {
        // Brand & Quick Family Card
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier.padding(horizontal = 4.dp, vertical = 4.dp)
        ) {
            Icon(
                imageVector = Icons.Rounded.SportsEsports,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.primary,
                modifier = Modifier.size(22.dp)
            )
            Spacer(Modifier.width(8.dp))
            Text(
                text = "SquadVault",
                style = MaterialTheme.typography.titleLarge,
                color = MaterialTheme.colorScheme.onSurface
            )
        }

        Spacer(Modifier.height(8.dp))

        Surface(
            shape = RoundedCornerShape(12.dp),
            color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.7f),
            border = BorderStroke(1.dp, ext.cardBorder),
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(12.dp))
                .clickable(onClick = onOpenFamilySwitcher)
        ) {
            Row(
                modifier = Modifier.padding(10.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
                    Text(activeFamily?.emoji ?: "🛡️", style = MaterialTheme.typography.titleMedium)
                    Spacer(Modifier.width(8.dp))
                    Column {
                        Text(
                            text = activeFamily?.name ?: "Criar ou entrar",
                            style = MaterialTheme.typography.titleSmall,
                            color = MaterialTheme.colorScheme.onSurface,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = if (activeFamily != null) "${activeFamily.memberUids.size} membro(s)" else "Nenhuma família ativa",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
                Icon(
                    imageVector = Icons.Rounded.KeyboardArrowDown,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.size(18.dp)
                )
            }
        }

        Spacer(Modifier.height(6.dp))

        // Quick actions: Criar / Convite / Gerenciar
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            DrawerQuickChip("Criar", Icons.Rounded.Add, Modifier.weight(1f), onOpenCreateFamily)
            DrawerQuickChip("Convite", Icons.Rounded.GroupAdd, Modifier.weight(1f), onOpenJoinFamily)
            if (activeFamily != null) {
                DrawerQuickChip("Gerir", Icons.Rounded.Tune, Modifier.weight(1f), onOpenManageFamily)
            }
        }

        Spacer(Modifier.height(10.dp))
        HorizontalDivider(color = ext.cardBorder.copy(alpha = 0.7f))
        Spacer(Modifier.height(8.dp))

        // 7 Navigation Tabs
        Column(
            modifier = Modifier
                .weight(1f)
                .verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            SquadTab.entries.forEach { tab ->
                val selected = state.activeTab == tab
                val badgeCount = when (tab) {
                    SquadTab.ACCOUNTS -> state.pendingTwoFactorCount + state.myActiveOffersCount
                    SquadTab.CHAT -> state.unreadChatCount
                    else -> 0
                }
                DrawerNavItem(
                    tab = tab,
                    icon = tabIcon(tab),
                    selected = selected,
                    badgeCount = badgeCount,
                    onClick = { onSelectTab(tab) }
                )
            }
        }

        HorizontalDivider(color = ext.cardBorder.copy(alpha = 0.7f))
        Spacer(Modifier.height(8.dp))

        // Fixed Footer: Configurações
        Surface(
            shape = RoundedCornerShape(12.dp),
            color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f),
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(12.dp))
                .clickable(onClick = onOpenSettings)
                .testTag("drawer_settings_button")
        ) {
            Row(
                modifier = Modifier.padding(horizontal = 12.dp, vertical = 11.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Icon(
                    imageVector = Icons.Rounded.Settings,
                    contentDescription = "Configurações",
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(20.dp)
                )
                Spacer(Modifier.width(12.dp))
                Column {
                    Text(
                        text = "Configurações",
                        style = MaterialTheme.typography.titleSmall,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Text(
                        text = "6 Temas · Pix · Discord",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        }
    }
}

@Composable
private fun DrawerQuickChip(
    label: String,
    icon: ImageVector,
    modifier: Modifier = Modifier,
    onClick: () -> Unit
) {
    Surface(
        modifier = modifier
            .clip(RoundedCornerShape(10.dp))
            .clickable(onClick = onClick),
        shape = RoundedCornerShape(10.dp),
        color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.65f)
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 6.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.Center
        ) {
            Icon(
                imageVector = icon,
                contentDescription = label,
                tint = MaterialTheme.colorScheme.primary,
                modifier = Modifier.size(14.dp)
            )
            Spacer(Modifier.width(3.dp))
            Text(
                text = label,
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.primary,
                maxLines = 1
            )
        }
    }
}

@Composable
private fun DrawerNavItem(
    tab: SquadTab,
    icon: ImageVector,
    selected: Boolean,
    badgeCount: Int,
    onClick: () -> Unit
) {
    val bg = if (selected) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surface
    val fg = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant

    Surface(
        shape = RoundedCornerShape(12.dp),
        color = bg,
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .clickable(onClick = onClick)
            .testTag("nav_tab_${tab.name.lowercase()}")
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 11.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(
                    imageVector = icon,
                    contentDescription = tab.title,
                    tint = fg,
                    modifier = Modifier.size(20.dp)
                )
                Spacer(Modifier.width(12.dp))
                Text(
                    text = tab.title,
                    style = MaterialTheme.typography.titleSmall,
                    color = if (selected) MaterialTheme.colorScheme.onSurface else fg,
                    fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium
                )
            }
            if (badgeCount > 0) {
                Box(
                    modifier = Modifier
                        .clip(CircleShape)
                        .background(MaterialTheme.colorScheme.primary)
                        .padding(horizontal = 7.dp, vertical = 2.dp)
                ) {
                    Text(
                        text = if (badgeCount > 99) "99+" else badgeCount.toString(),
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onPrimary,
                        fontWeight = FontWeight.Bold
                    )
                }
            }
        }
    }
}

private fun tabIcon(tab: SquadTab): ImageVector = when (tab) {
    SquadTab.ACCOUNTS -> Icons.Rounded.Key
    SquadTab.AGENDA -> Icons.Rounded.CalendarMonth
    SquadTab.CATALOG -> Icons.Rounded.SportsEsports
    SquadTab.WISHLISTS -> Icons.Rounded.CardGiftcard
    SquadTab.SETTLEMENT -> Icons.Rounded.AccountBalanceWallet
    SquadTab.RANKING -> Icons.Rounded.EmojiEvents
    SquadTab.CHAT -> Icons.AutoMirrored.Rounded.Chat
}
