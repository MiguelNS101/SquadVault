package com.example

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.SnackbarHostState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.credentials.CredentialManager
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.example.data.repository.AuthHelper
import com.example.data.repository.ThemePreferencesStore
import com.example.ui.AuthScreen
import com.example.ui.SquadTab
import com.example.ui.SquadVaultViewModel
import com.example.ui.modals.CreateFamilyDialog
import com.example.ui.modals.FamilyAdminDialog
import com.example.ui.modals.FamilySwitcherDialog
import com.example.ui.modals.ProfileBadgesAndWrappedDialog
import com.example.ui.modals.ProfileEditDialog
import com.example.ui.modals.SettingsDialog
import com.example.ui.modals.JoinFamilyDialog
import com.example.ui.screens.AccountsScreen
import com.example.ui.screens.AgendaScreen
import com.example.ui.screens.CatalogScreen
import com.example.ui.screens.ChatScreen
import com.example.ui.screens.RankingScreen
import com.example.ui.screens.SettlementScreen
import com.example.ui.screens.WishlistsScreen
import com.example.ui.shell.AppShell
import com.example.ui.theme.AppThemePreset
import com.example.ui.theme.SquadVaultTheme
import com.google.firebase.Firebase
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.FirebaseUser
import com.google.firebase.auth.auth

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            SquadVaultRoot()
        }
    }
}

@Composable
private fun SquadVaultRoot() {
    val context = LocalContext.current
    val prefsStore = remember(context) { ThemePreferencesStore(context.applicationContext) }
    val savedTheme by prefsStore.themePresetFlow.collectAsStateWithLifecycle(initialValue = AppThemePreset.VAULT_DARK)

    var currentUser by remember { mutableStateOf<FirebaseUser?>(Firebase.auth.currentUser) }

    DisposableEffect(Unit) {
        val listener = FirebaseAuth.AuthStateListener { auth ->
            currentUser = auth.currentUser
        }
        Firebase.auth.addAuthStateListener(listener)
        onDispose { Firebase.auth.removeAuthStateListener(listener) }
    }

    val uid = currentUser?.uid
    if (uid == null) {
        SquadVaultTheme(preset = savedTheme) {
            AuthScreen(
                onAuthSuccess = {
                    currentUser = Firebase.auth.currentUser
                }
            )
        }
    } else {
        key(uid) {
            AuthenticatedSquadVaultHost(
                userId = uid,
                onSignedOut = { currentUser = null }
            )
        }
    }
}

@Composable
private fun AuthenticatedSquadVaultHost(
    userId: String,
    onSignedOut: () -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val credentialManager = remember(context) { CredentialManager.create(context) }

    val vm: SquadVaultViewModel = viewModel(
        key = userId,
        factory = SquadVaultViewModel.factory(context, userId)
    )
    val state by vm.uiState.collectAsStateWithLifecycle()
    val snackbarMessage by vm.snackbarMessage.collectAsStateWithLifecycle()
    val snackbarHostState = remember { SnackbarHostState() }

    var showFamilySwitcher by remember { mutableStateOf(false) }
    var showCreateFamily by remember { mutableStateOf(false) }
    var showJoinFamily by remember { mutableStateOf(false) }
    var showManageFamily by remember { mutableStateOf(false) }
    var showEditProfile by remember { mutableStateOf(false) }
    var showProfileBadges by remember { mutableStateOf(false) }
    var profileBadgesInitialTab by remember { mutableIntStateOf(0) }
    var showSettings by remember { mutableStateOf(false) }

    LaunchedEffect(snackbarMessage) {
        snackbarMessage?.let { msg ->
            snackbarHostState.showSnackbar(msg)
            vm.clearSnackbar()
        }
    }

    LaunchedEffect(state.errorMessage) {
        state.errorMessage?.let { err ->
            snackbarHostState.showSnackbar(err)
            vm.clearError()
        }
    }

    BackHandler(enabled = state.activeTab != SquadTab.ACCOUNTS) {
        vm.selectTab(SquadTab.ACCOUNTS)
    }

    SquadVaultTheme(preset = state.themePreset) {
        AppShell(
            state = state,
            snackbarHostState = snackbarHostState,
            onSelectTab = vm::selectTab,
            onOpenFamilySwitcher = { showFamilySwitcher = true },
            onOpenCreateFamily = { showCreateFamily = true },
            onOpenJoinFamily = { showJoinFamily = true },
            onOpenManageFamily = { showManageFamily = true },
            onOpenProfileBadges = {
                profileBadgesInitialTab = 0
                showProfileBadges = true
            },
            onOpenEditProfile = { showEditProfile = true },
            onOpenSettings = { showSettings = true },
            onSignOut = {
                AuthHelper.signOut(
                    credentialManager = credentialManager,
                    scope = scope,
                    onSignOutComplete = onSignedOut
                )
            }
        ) {
            if (state.isLoading) {
                Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    CircularProgressIndicator()
                }
            } else {
                when (state.activeTab) {
                    SquadTab.ACCOUNTS -> AccountsScreen(
                        state = state,
                        onCreateFamily = { showCreateFamily = true },
                        onAddAccount = vm::addSharedAccount,
                        onCheckIn = vm::checkInAccount,
                        onCheckOut = vm::checkOutSession,
                        onJoinQueue = { acc -> vm.joinQueue(acc) },
                        onCancelQueue = vm::cancelQueue,
                        onNudge = vm::nudgeSession,
                        onConfirmPlaying = vm::confirmStillPlaying,
                        onRequest2FA = vm::requestTwoFactor,
                        onReply2FA = vm::sendTwoFactorCode
                    )
                    SquadTab.AGENDA -> AgendaScreen(
                        state = state,
                        onCreateFamily = { showCreateFamily = true },
                        onCreateEvent = vm::createScheduledEvent,
                        onSetRsvp = vm::setEventRsvp
                    )
                    SquadTab.CATALOG -> CatalogScreen(
                        state = state,
                        onCreateFamily = { showCreateFamily = true },
                        onAddGame = vm::addCatalogGame,
                        onSaveProgress = vm::saveGameProgress
                    )
                    SquadTab.WISHLISTS -> WishlistsScreen(
                        state = state,
                        onCreateFamily = { showCreateFamily = true },
                        onCreatePersonalFolder = vm::createPersonalWishlistFolder,
                        onAddPersonalItem = vm::addPersonalWishlistItem,
                        onCreateFamilyFolder = vm::createFamilyWishlistFolder,
                        onAddWishlistItem = vm::addWishlistItem,
                        onToggleVote = vm::toggleWishlistVote,
                        onStartCrowdfund = vm::startCrowdfund,
                        onToggleSharePaid = vm::toggleCrowdfundSharePaid,
                        onCompleteCrowdfund = vm::completeCrowdfundAndMigrate
                    )
                    SquadTab.SETTLEMENT -> SettlementScreen(
                        state = state,
                        onCreateFamily = { showCreateFamily = true },
                        onAddSubscription = vm::addSubscription,
                        onMarkUsedToday = vm::markSubscriptionUsedToday,
                        onConfirmSettlementPayment = vm::confirmSettlementPayment
                    )
                    SquadTab.RANKING -> RankingScreen(
                        state = state,
                        onCreateFamily = { showCreateFamily = true },
                        onAddManualPlayLog = vm::addManualPlayLog,
                        onSyncSteam = vm::syncSteamPlaytime,
                        onOpenWrappedAndBadges = {
                            profileBadgesInitialTab = 1
                            showProfileBadges = true
                        }
                    )
                    SquadTab.CHAT -> ChatScreen(
                        state = state,
                        onCreateFamily = { showCreateFamily = true },
                        onSendMessage = vm::sendChatMessage,
                        onToggleReaction = vm::toggleChatReaction,
                        onMarkChatRead = vm::markChatReadNow,
                        onReplyTwoFactor = vm::sendTwoFactorCode,
                        onSetEventRsvp = vm::setEventRsvp,
                        onToggleCrowdfundPaid = vm::toggleCrowdfundSharePaid,
                        onCompleteCrowdfund = vm::completeCrowdfundAndMigrate,
                        onAcceptQueueOffer = { acc -> vm.checkInAccount(acc, null, null, 90, false) },
                        onCancelQueueEntry = vm::cancelQueue
                    )
                }
            }
        }

        if (showFamilySwitcher) {
            FamilySwitcherDialog(
                families = state.families,
                activeFamilyId = state.activeFamilyId,
                onSelectFamily = vm::selectFamily,
                onCreateFamily = { showCreateFamily = true },
                onJoinFamily = { showJoinFamily = true },
                onManageFamily = { showManageFamily = true },
                onDismiss = { showFamilySwitcher = false }
            )
        }

        if (showCreateFamily) {
            CreateFamilyDialog(
                onConfirm = vm::createFamily,
                onDismiss = { showCreateFamily = false }
            )
        }

        if (showJoinFamily) {
            JoinFamilyDialog(
                onConfirm = vm::joinFamily,
                onDismiss = { showJoinFamily = false }
            )
        }

        if (showManageFamily && state.activeFamily != null) {
            FamilyAdminDialog(
                family = state.activeFamily!!,
                currentUserId = state.currentUserId,
                onSave = vm::updateFamilySettings,
                onRegenerateCode = vm::regenerateInviteCode,
                onToggleAdmin = vm::toggleMemberAdminRole,
                onDismiss = { showManageFamily = false }
            )
        }

        if (showEditProfile) {
            ProfileEditDialog(
                profile = state.userProfile,
                onSave = vm::updateProfile,
                onDismiss = { showEditProfile = false }
            )
        }

        if (showProfileBadges) {
            ProfileBadgesAndWrappedDialog(
                state = state,
                initialTab = profileBadgesInitialTab,
                onEditProfile = { showEditProfile = true },
                onDismiss = { showProfileBadges = false }
            )
        }

        if (showSettings) {
            SettingsDialog(
                state = state,
                onSelectTheme = vm::selectTheme,
                onOpenEditProfile = { showEditProfile = true },
                onOpenManageFamily = { showManageFamily = true },
                onSaveDiscordConfig = { cfg ->
                    state.activeFamily?.let { fam ->
                        vm.updateFamilySettings(fam.name, fam.emoji, fam.accentColorHex, cfg)
                    }
                },
                onTestDiscordWebhook = vm::testDiscordWebhook,
                onSaveSteamProxyUrl = vm::updateSteamProxyUrl,
                onDismiss = { showSettings = false }
            )
        }
    }
}
