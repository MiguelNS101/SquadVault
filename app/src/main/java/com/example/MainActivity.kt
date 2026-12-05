package com.example

import android.Manifest
import android.content.Intent
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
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
import com.example.data.remote.GitHubReleaseUpdate
import com.example.data.remote.GitHubUpdateChecker
import com.example.data.remote.UpdateCheckResult
import com.example.data.repository.AuthHelper
import com.example.data.repository.ThemePreferencesStore
import com.example.ui.OnboardingScreen
import com.example.notifications.SquadNotificationHelper
import com.example.notifications.WishlistPromoMonitorStore
import com.example.notifications.WishlistPromoWorker
import com.example.ui.SquadTab
import com.example.ui.SquadVaultViewModel
import com.example.widget.SquadWidgetUpdater
import com.google.firebase.messaging.messaging
import kotlinx.coroutines.launch
import kotlinx.coroutines.tasks.await
import com.example.ui.modals.CreateFamilyDialog
import com.example.ui.modals.FamilyAdminDialog
import com.example.ui.modals.FamilySwitcherDialog
import com.example.ui.modals.ProfileBadgesAndWrappedDialog
import com.example.ui.modals.ProfileEditDialog
import com.example.ui.modals.SettingsDialog
import com.example.ui.modals.JoinFamilyDialog
import com.example.ui.modals.UpdateAvailableDialog
import com.example.ui.screens.AccountsScreen
import com.example.ui.screens.AgendaScreen
import com.example.ui.screens.CatalogScreen
import com.example.ui.screens.ChatScreen
import com.example.ui.screens.FeedScreen
import com.example.ui.screens.QuickChatBottomSheet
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
    private val deepLinkTabState = mutableStateOf<SquadTab?>(null)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        SquadNotificationHelper.ensureChannels(this)
        deepLinkTabState.value = parseTabFromIntent(intent)
        setContent {
            SquadVaultRoot(
                pendingDeepLinkTab = deepLinkTabState.value,
                onDeepLinkConsumed = { deepLinkTabState.value = null }
            )
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        parseTabFromIntent(intent)?.let { deepLinkTabState.value = it }
    }

    private fun parseTabFromIntent(intent: Intent?): SquadTab? {
        val raw = intent?.getStringExtra(EXTRA_OPEN_TAB)
            ?: intent?.getStringExtra("open_tab")
            ?: return null
        return SquadTab.entries.firstOrNull { it.name.equals(raw, ignoreCase = true) }
    }

    companion object {
        const val EXTRA_OPEN_TAB = "extra_open_tab"
    }
}

@Composable
private fun SquadVaultRoot(
    pendingDeepLinkTab: SquadTab?,
    onDeepLinkConsumed: () -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val prefsStore = remember(context) { ThemePreferencesStore(context.applicationContext) }
    val savedTheme by prefsStore.themePresetFlow.collectAsStateWithLifecycle(initialValue = AppThemePreset.VAULT_DARK)
    val onboardingCompleted by prefsStore.onboardingCompletedFlow.collectAsStateWithLifecycle(initialValue = null)

    var currentUser by remember { mutableStateOf<FirebaseUser?>(Firebase.auth.currentUser) }
    var availableUpdate by remember { mutableStateOf<GitHubReleaseUpdate?>(null) }

    LaunchedEffect(Unit) {
        val result = GitHubUpdateChecker.checkForUpdate()
        if (result is UpdateCheckResult.UpdateAvailable) {
            availableUpdate = result.update
        }
    }

    DisposableEffect(Unit) {
        val listener = FirebaseAuth.AuthStateListener { auth ->
            currentUser = auth.currentUser
        }
        Firebase.auth.addAuthStateListener(listener)
        onDispose { Firebase.auth.removeAuthStateListener(listener) }
    }

    val uid = currentUser?.uid
    LaunchedEffect(uid) {
        if (uid == null) {
            SquadWidgetUpdater.clearAndRefresh(context)
        }
    }
    val rootRouteKey = when {
        uid != null -> "auth:$uid"
        onboardingCompleted == null -> "loading"
        else -> "welcome"
    }

    AnimatedContent(
        targetState = rootRouteKey,
        transitionSpec = {
            (fadeIn(animationSpec = tween(260, easing = FastOutSlowInEasing)) +
                scaleIn(initialScale = 0.97f, animationSpec = tween(260, easing = FastOutSlowInEasing)))
                .togetherWith(fadeOut(animationSpec = tween(180)))
        },
        label = "root_screen_transition"
    ) { route ->
        when {
            route.startsWith("auth:") -> {
                val activeUid = route.removePrefix("auth:")
                key(activeUid) {
                    AuthenticatedSquadVaultHost(
                        userId = activeUid,
                        pendingDeepLinkTab = pendingDeepLinkTab,
                        onDeepLinkConsumed = onDeepLinkConsumed,
                        onSignedOut = { currentUser = null }
                    )
                }
            }
            else -> {
                SquadVaultTheme(preset = savedTheme) {
                    when (route) {
                        "loading" -> Box(modifier = Modifier.fillMaxSize())
                        else -> {
                            val startOnLogin = remember { onboardingCompleted == true }
                            OnboardingScreen(
                                startOnLoginPage = startOnLogin,
                                onOnboardingCompleted = {
                                    scope.launch { prefsStore.setOnboardingCompleted(true) }
                                },
                                onAuthSuccess = {
                                    currentUser = Firebase.auth.currentUser
                                }
                            )
                        }
                    }
                }
            }
        }
    }

    availableUpdate?.let { update ->
        SquadVaultTheme(preset = savedTheme) {
            UpdateAvailableDialog(
                update = update,
                onDismiss = { availableUpdate = null }
            )
        }
    }
}

@Composable
private fun AuthenticatedSquadVaultHost(
    userId: String,
    pendingDeepLinkTab: SquadTab?,
    onDeepLinkConsumed: () -> Unit,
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

    LaunchedEffect(pendingDeepLinkTab) {
        pendingDeepLinkTab?.let { tab ->
            vm.selectTab(tab)
            onDeepLinkConsumed()
        }
    }

    val notificationPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { _ ->
        // Permission outcome is handled gracefully by SquadNotificationHelper checks
    }

    LaunchedEffect(userId) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
            !SquadNotificationHelper.hasPostNotificationsPermission(context)
        ) {
            notificationPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
        }
        runCatching {
            val token = Firebase.messaging.token.await()
            if (token.isNotBlank()) {
                vm.registerFcmToken(token)
            }
        }
        val notifPrefs = runCatching {
            ThemePreferencesStore(context.applicationContext).getNotificationPreferences()
        }.getOrNull()
        if (notifPrefs == null || notifPrefs.promosEnabled) {
            WishlistPromoWorker.schedule(context)
        } else {
            WishlistPromoWorker.cancel(context)
        }
    }

    LaunchedEffect(state) {
        if (!state.isLoading) {
            SquadWidgetUpdater.syncAndRefresh(context, state)
            WishlistPromoMonitorStore.syncTrackedGames(
                context = context,
                familyWishlistItems = state.live.wishlistItems,
                personalFolders = state.personalWishlists
            )
        }
    }

    var showFamilySwitcher by remember { mutableStateOf(false) }
    var showCreateFamily by remember { mutableStateOf(false) }
    var showJoinFamily by remember { mutableStateOf(false) }
    var showManageFamily by remember { mutableStateOf(false) }
    var showEditProfile by remember { mutableStateOf(false) }
    var showProfileBadges by remember { mutableStateOf(false) }
    var profileBadgesInitialTab by remember { mutableIntStateOf(0) }
    var showSettings by remember { mutableStateOf(false) }
    var showQuickChat by remember { mutableStateOf(false) }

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
            onOpenQuickChat = { showQuickChat = true },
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
                AnimatedContent(
                    targetState = state.activeTab,
                    transitionSpec = {
                        val direction = targetState.ordinal.compareTo(initialState.ordinal)
                        val slideIn = slideInHorizontally(
                            animationSpec = tween(240, easing = FastOutSlowInEasing),
                            initialOffsetX = { fullWidth ->
                                if (direction >= 0) fullWidth / 7 else -fullWidth / 7
                            }
                        ) + fadeIn(animationSpec = tween(220, easing = FastOutSlowInEasing))
                        val slideOut = slideOutHorizontally(
                            animationSpec = tween(180, easing = FastOutSlowInEasing),
                            targetOffsetX = { fullWidth ->
                                if (direction >= 0) -fullWidth / 10 else fullWidth / 10
                            }
                        ) + fadeOut(animationSpec = tween(140))
                        slideIn.togetherWith(slideOut)
                    },
                    modifier = Modifier.fillMaxSize(),
                    label = "main_tab_transition"
                ) { activeTab ->
                    when (activeTab) {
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
                            onReply2FA = vm::sendTwoFactorCode,
                            onDeleteAccount = vm::deleteSharedAccount
                        )
                        SquadTab.FEED -> FeedScreen(
                            state = state,
                            onCreateFamily = { showCreateFamily = true },
                            onCreateTextPost = vm::createSocialTextPost,
                            onCreateReviewPost = vm::createSocialReviewPost,
                            onPublishExistingReviews = vm::publishExistingReviewsToFeed,
                            onToggleReaction = vm::toggleSocialPostReaction,
                            onAddComment = vm::addSocialPostComment,
                            onDeleteComment = vm::deleteSocialPostComment,
                            onDeletePost = vm::deleteSocialPost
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
                            onDeleteGame = vm::deleteCatalogGame,
                            onSaveProgress = vm::saveGameProgress,
                            onCheckIn = vm::checkInAccount,
                            onJoinQueue = { acc -> vm.joinQueue(acc) },
                            onCancelQueue = vm::cancelQueue,
                            onSyncSteam = vm::syncSteamPlaytime,
                            onFetchSteamOwnedGames = vm::fetchSteamOwnedGames,
                            onImportSteamGames = vm::importSteamGamesToCatalog,
                            onLinkAccountCopy = vm::linkMyAccountCopyToGame,
                            onDeduplicateCatalog = vm::deduplicateCatalogGames
                        )
                        SquadTab.WISHLISTS -> WishlistsScreen(
                            state = state,
                            onCreateFamily = { showCreateFamily = true },
                            onCreatePersonalFolder = vm::createPersonalWishlistFolder,
                            onDeletePersonalFolder = vm::deletePersonalWishlistFolder,
                            onAddPersonalItem = vm::addPersonalWishlistItem,
                            onRemovePersonalItem = vm::removePersonalWishlistItem,
                            onCreateFamilyFolder = vm::createFamilyWishlistFolder,
                            onDeleteFamilyFolder = vm::deleteFamilyWishlistFolder,
                            onAddWishlistItem = vm::addWishlistItem,
                            onDeleteWishlistItem = vm::deleteWishlistItem,
                            onToggleVote = vm::toggleWishlistVote,
                            onStartCrowdfund = vm::startCrowdfund,
                            onOpenSettlementTab = { vm.selectTab(SquadTab.SETTLEMENT) }
                        )
                        SquadTab.SETTLEMENT -> SettlementScreen(
                            state = state,
                            onCreateFamily = { showCreateFamily = true },
                            onAddSubscription = vm::addSubscription,
                            onMarkUsedToday = vm::markSubscriptionUsedToday,
                            onConfirmSettlementPayment = vm::confirmSettlementPayment,
                            onStartCrowdfundFromWishlist = vm::startCrowdfund,
                            onStartDirectGameSplit = vm::startDirectGameSplit,
                            onToggleCrowdfundPaid = vm::toggleCrowdfundSharePaid,
                            onJoinCrowdfund = vm::joinCrowdfund,
                            onLeaveCrowdfund = vm::leaveCrowdfund,
                            onDeleteCrowdfund = vm::deleteCrowdfund,
                            onCompleteCrowdfund = vm::completeCrowdfundAndMigrate,
                            onOpenEditProfile = { showEditProfile = true }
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
                            onCancelQueueEntry = vm::cancelQueue,
                            onOpenDiscordSettings = { showSettings = true }
                        )
                    }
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
                accounts = state.live.accounts,
                games = state.live.games,
                onSave = vm::updateFamilySettings,
                onRegenerateCode = vm::regenerateInviteCode,
                onToggleAdmin = vm::toggleMemberAdminRole,
                onResetCatalogByPlatform = { platform -> vm.resetCatalogGamesByPlatform(platform) },
                onResetCatalogByPlayer = { uid -> vm.resetCatalogGamesByPlayer(uid) },
                onDeleteFamily = { vm.deleteActiveFamily { showManageFamily = false } },
                onLeaveFamily = { vm.leaveActiveFamily { showManageFamily = false } },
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
                onOpenProfileBadges = {
                    profileBadgesInitialTab = 0
                    showProfileBadges = true
                },
                onSaveProfile = vm::updateProfile,
                onToggleChatNotifications = vm::setChatNotificationsEnabled,
                onToggleUrgentNotifications = vm::setUrgentNotificationsEnabled,
                onTogglePromoNotifications = { enabled ->
                    vm.setPromoNotificationsEnabled(enabled)
                    if (enabled) WishlistPromoWorker.schedule(context)
                    else WishlistPromoWorker.cancel(context)
                },
                onOpenManageFamily = { showManageFamily = true },
                onSignOut = {
                    AuthHelper.signOut(
                        credentialManager = credentialManager,
                        scope = scope,
                        onSignOutComplete = onSignedOut
                    )
                },
                onDeleteAccount = {
                    vm.deleteMyAccount {
                        SquadWidgetUpdater.clearAndRefresh(context)
                        AuthHelper.signOut(
                            credentialManager = credentialManager,
                            scope = scope,
                            onSignOutComplete = onSignedOut
                        )
                    }
                },
                onSaveDiscordConfig = { cfg ->
                    state.activeFamily?.let { fam ->
                        vm.updateFamilySettings(fam.name, fam.emoji, fam.accentColorHex, cfg)
                    }
                },
                onTestDiscordWebhook = vm::testDiscordWebhook,
                onDismiss = { showSettings = false }
            )
        }

        if (showQuickChat) {
            QuickChatBottomSheet(
                state = state,
                onCreateFamily = {
                    showQuickChat = false
                    showCreateFamily = true
                },
                onSendMessage = vm::sendChatMessage,
                onToggleReaction = vm::toggleChatReaction,
                onMarkChatRead = vm::markChatReadNow,
                onReplyTwoFactor = vm::sendTwoFactorCode,
                onSetEventRsvp = vm::setEventRsvp,
                onToggleCrowdfundPaid = vm::toggleCrowdfundSharePaid,
                onCompleteCrowdfund = vm::completeCrowdfundAndMigrate,
                onAcceptQueueOffer = { acc -> vm.checkInAccount(acc, null, null, 90, false) },
                onCancelQueueEntry = vm::cancelQueue,
                onOpenDiscordSettings = {
                    showQuickChat = false
                    showSettings = true
                },
                onExpandToFullChat = { vm.selectTab(SquadTab.CHAT) },
                onDismiss = { showQuickChat = false }
            )
        }
    }
}
