package com.example.ui

import android.content.Context
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.example.data.model.AccountRuleProfile
import com.example.data.model.ActiveSession
import com.example.data.model.BillingCycle
import com.example.data.model.CatalogGame
import com.example.data.model.ChatMessage
import com.example.data.model.CrowdfundGoal
import com.example.data.model.DiscordConfig
import com.example.data.model.DiscordTrigger
import com.example.data.model.EventType
import com.example.data.model.Family
import com.example.data.model.GameCopy
import com.example.data.model.GameProgress
import com.example.data.model.GameStatus
import com.example.data.model.MemberGameProgress
import com.example.data.model.MemberRole
import com.example.data.model.PersonalWishlistFolder
import com.example.data.model.PersonalWishlistItem
import com.example.data.model.PlayLog
import com.example.data.model.PlayLogSource
import com.example.data.model.QueueEntry
import com.example.data.model.QueueStatus
import com.example.data.model.ReadState
import com.example.data.model.RsvpStatus
import com.example.data.model.ScheduledEvent
import com.example.data.model.SettlementPayment
import com.example.data.model.SharedAccount
import com.example.data.model.SocialPost
import com.example.data.model.Subscription
import com.example.data.model.TwoFactorRequest
import com.example.data.model.TwoFactorStatus
import com.example.data.model.UserProfile
import com.example.data.model.WishlistFolder
import com.example.data.model.WishlistItem
import com.example.data.model.WishlistScope
import com.example.data.model.WishlistVote
import com.example.data.model.canonicalCatalogMergeKey
import com.example.data.model.normalizeGameKey
import com.example.data.remote.DiscordWebhookClient
import com.example.data.remote.SteamOwnedGameDto
import com.example.data.remote.SteamWebApiClient
import com.example.data.repository.NotificationPreferences
import com.example.data.repository.SocialFeedRepository
import com.example.data.repository.SquadVaultCoreRepository
import com.example.data.repository.SquadVaultOperationsRepository
import com.example.data.repository.ThemePreferencesStore
import com.example.domain.SchedulingEngine
import com.example.domain.SettlementEngine
import com.example.domain.formatBrlCents
import com.example.notifications.PushNotifyClient
import com.example.notifications.PushNotifyType
import com.example.ui.theme.AppThemePreset
import com.google.firebase.firestore.FirebaseFirestoreException
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import java.util.UUID

enum class SquadTab(val title: String) {
    ACCOUNTS("Contas"),
    FEED("Feed"),
    AGENDA("Agenda"),
    CATALOG("Catálogo"),
    WISHLISTS("Wishlists"),
    SETTLEMENT("Vaquinha"),
    RANKING("Ranking"),
    CHAT("Chat")
}

data class FamilyLiveBundle(
    val accounts: List<SharedAccount> = emptyList(),
    val games: List<CatalogGame> = emptyList(),
    val activeSessions: List<ActiveSession> = emptyList(),
    val queueEntries: List<QueueEntry> = emptyList(),
    val twoFactorRequests: List<TwoFactorRequest> = emptyList(),
    val scheduledEvents: List<ScheduledEvent> = emptyList(),
    val subscriptions: List<Subscription> = emptyList(),
    val settlementPayments: List<SettlementPayment> = emptyList(),
    val wishlistFolders: List<com.example.data.model.WishlistFolder> = emptyList(),
    val wishlistItems: List<WishlistItem> = emptyList(),
    val crowdfundGoals: List<CrowdfundGoal> = emptyList(),
    val playLogs: List<PlayLog> = emptyList(),
    val chatMessages: List<ChatMessage> = emptyList(),
    val readState: ReadState? = null,
    val socialPosts: List<SocialPost> = emptyList(),
    val memberGameProgress: List<MemberGameProgress> = emptyList()
)

data class SquadVaultUiState(
    val currentUserId: String = "",
    val isLoading: Boolean = true,
    val errorMessage: String? = null,
    val themePreset: AppThemePreset = AppThemePreset.VAULT_DARK,
    val activeTab: SquadTab = SquadTab.ACCOUNTS,
    val userProfile: UserProfile? = null,
    val families: List<Family> = emptyList(),
    val activeFamilyId: String? = null,
    val globalGameProgress: List<GameProgress> = emptyList(),
    val personalWishlists: List<PersonalWishlistFolder> = emptyList(),
    val live: FamilyLiveBundle = FamilyLiveBundle(),
    val isSyncingSteam: Boolean = false,
    val notificationPreferences: NotificationPreferences = NotificationPreferences()
) {
    val activeFamily: Family?
        get() = families.firstOrNull { it.id == activeFamilyId } ?: families.firstOrNull()

    val unreadChatCount: Int
        get() {
            val lastRead = live.readState?.lastReadChatAt?.toDate()?.time ?: 0L
            return live.chatMessages.count { msg ->
                msg.senderId != currentUserId && (msg.createdAt?.toDate()?.time ?: 0L) > lastRead
            }
        }

    val pendingTwoFactorCount: Int
        get() {
            val now = System.currentTimeMillis()
            return live.twoFactorRequests.count {
                it.parsedStatus() == TwoFactorStatus.PENDING &&
                    it.ownerId == currentUserId &&
                    (it.expiresAt?.toDate()?.time ?: 0L) > now
            }
        }

    val myActiveOffersCount: Int
        get() {
            val now = System.currentTimeMillis()
            return live.queueEntries.count {
                it.userId == currentUserId &&
                    it.parsedStatus() == QueueStatus.OFFERED &&
                    (it.offerExpiresAt?.toDate()?.time ?: 0L) > now
            }
        }

    val otherFamiliesAlertCount: Int
        get() = (families.size - 1).coerceAtLeast(0)
}

@OptIn(ExperimentalCoroutinesApi::class)
class SquadVaultViewModel(
    val currentUserId: String,
    private val coreRepo: SquadVaultCoreRepository,
    private val opsRepo: SquadVaultOperationsRepository,
    private val prefsStore: ThemePreferencesStore,
    private val discordClient: DiscordWebhookClient,
    private val steamClient: SteamWebApiClient,
    private val pushNotifyClient: PushNotifyClient = PushNotifyClient(),
    private val feedRepo: SocialFeedRepository = SocialFeedRepository(coreRepo)
) : ViewModel() {

    private val _activeTab = MutableStateFlow(SquadTab.ACCOUNTS)
    private val _selectedFamilyId = MutableStateFlow<String?>(null)
    private val _errorBanner = MutableStateFlow<String?>(null)
    private val _snackbarMessage = MutableStateFlow<String?>(null)
    val snackbarMessage: StateFlow<String?> = _snackbarMessage.asStateFlow()
    private val _isSyncingSteam = MutableStateFlow(false)

    private fun <T> Flow<T>.safeUnwrap(fallback: T): Flow<T> = catch { error ->
        val fsError = generateSequence(error) { it.cause }
            .filterIsInstance<FirebaseFirestoreException>()
            .firstOrNull()
        if (fsError == null && error is CancellationException) throw error
        val root = fsError ?: error
        _errorBanner.value = root.localizedMessage ?: "Erro ao sincronizar dados com o Firestore."
        emit(fallback)
    }

    private val userProfileFlow: Flow<UserProfile?> = coreRepo.observeUserProfile().safeUnwrap(null)
    private val familiesFlow: Flow<List<Family>> = coreRepo.observeFamilies().safeUnwrap(emptyList())
    private val progressFlow: Flow<List<GameProgress>> = coreRepo.observeGlobalGameProgress().safeUnwrap(emptyList())
    private val personalWishlistsFlow: Flow<List<PersonalWishlistFolder>> = coreRepo.observePersonalWishlists().safeUnwrap(emptyList())

    private val resolvedFamilyIdFlow: Flow<String?> = combine(
        familiesFlow,
        _selectedFamilyId,
        prefsStore.lastActiveFamilyIdFlow
    ) { families, selected, saved ->
        when {
            selected != null && families.any { it.id == selected } -> selected
            saved != null && families.any { it.id == saved } -> saved
            else -> families.firstOrNull()?.id
        }
    }

    // Economic observation: snapshot listeners ONLY run for the activeFamilyId!
    private val familyLiveFlow: Flow<FamilyLiveBundle> = resolvedFamilyIdFlow.flatMapLatest { fid ->
        if (fid.isNullOrBlank()) {
            flowOf(FamilyLiveBundle())
        } else {
            val partA = combine(
                opsRepo.observeAccounts(fid).safeUnwrap(emptyList()),
                opsRepo.observeGames(fid).safeUnwrap(emptyList()),
                opsRepo.observeActiveSessions(fid).safeUnwrap(emptyList()),
                opsRepo.observeQueueEntries(fid).safeUnwrap(emptyList()),
                opsRepo.observeMyTwoFactorRequests(fid).safeUnwrap(emptyList())
            ) { accounts, games, sessions, queue, twoFa ->
                Tuple5(accounts, games, sessions, queue, twoFa)
            }
            val partB = combine(
                opsRepo.observeScheduledEvents(fid).safeUnwrap(emptyList()),
                opsRepo.observeSubscriptions(fid).safeUnwrap(emptyList()),
                opsRepo.observeSettlementPayments(fid).safeUnwrap(emptyList()),
                opsRepo.observeWishlistFolders(fid).safeUnwrap(emptyList()),
                opsRepo.observeWishlistItems(fid).safeUnwrap(emptyList())
            ) { events, subs, pays, wFolders, wItems ->
                Tuple5(events, subs, pays, wFolders, wItems)
            }
            val partC = combine(
                opsRepo.observeCrowdfundGoals(fid).safeUnwrap(emptyList()),
                opsRepo.observePlayLogs(fid).safeUnwrap(emptyList()),
                opsRepo.observeChatMessages(fid).safeUnwrap(emptyList()),
                opsRepo.observeMyReadState(fid).safeUnwrap(null),
                feedRepo.observeSocialPosts(fid).safeUnwrap(emptyList())
            ) { crowdfunds, logs, chat, readState, socialPosts ->
                Tuple5(crowdfunds, logs, chat, readState, socialPosts)
            }
            val memberProgFlow = feedRepo.observeMemberGameProgress(fid).safeUnwrap(emptyList())

            combine(partA, partB, partC, memberProgFlow) { a, b, c, memberProg ->
                FamilyLiveBundle(
                    accounts = a.a,
                    games = a.b,
                    activeSessions = a.c,
                    queueEntries = a.d,
                    twoFactorRequests = a.e,
                    scheduledEvents = b.a,
                    subscriptions = b.b,
                    settlementPayments = b.c,
                    wishlistFolders = b.d,
                    wishlistItems = b.e,
                    crowdfundGoals = c.a,
                    playLogs = c.b,
                    chatMessages = c.c,
                    readState = c.d,
                    socialPosts = c.e,
                    memberGameProgress = memberProg
                )
            }
        }
    }

    private val globalBundleFlow = combine(
        userProfileFlow,
        familiesFlow,
        resolvedFamilyIdFlow,
        progressFlow,
        personalWishlistsFlow
    ) { profile, families, activeId, progress, pWishlists ->
        Tuple5(profile, families, activeId, progress, pWishlists)
    }

    private val uiMetaFlow = combine(
        prefsStore.themePresetFlow,
        _activeTab,
        _errorBanner,
        _isSyncingSteam,
        prefsStore.notificationPreferencesFlow
    ) { theme, tab, err, syncing, notifPrefs ->
        Tuple5(theme, tab, err, syncing, notifPrefs)
    }

    val uiState: StateFlow<SquadVaultUiState> = combine(
        globalBundleFlow,
        familyLiveFlow,
        uiMetaFlow
    ) { global, live, meta ->
        SquadVaultUiState(
            currentUserId = currentUserId,
            isLoading = false,
            errorMessage = meta.c,
            themePreset = meta.a,
            activeTab = meta.b,
            userProfile = global.a,
            families = global.b,
            activeFamilyId = global.c,
            globalGameProgress = global.d,
            personalWishlists = global.e,
            live = live,
            isSyncingSteam = meta.d,
            notificationPreferences = meta.e
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5000L),
        initialValue = SquadVaultUiState(currentUserId = currentUserId, isLoading = true)
    )

    init {
        viewModelScope.launch {
            coreRepo.ensureUserProfileExists()
        }
        viewModelScope.launch {
            familiesFlow.collect { families ->
                val currentActive = _selectedFamilyId.value ?: families.firstOrNull()?.id
                val fam = families.firstOrNull { it.id == currentActive }
                if (fam != null && fam.memberUids.size > 1) {
                    coreRepo.syncSubcollectionMemberUids(fam)
                }
            }
        }
        viewModelScope.launch {
            var lastProgressSyncKey = ""
            combine(familiesFlow, resolvedFamilyIdFlow, progressFlow) { families, fid, myProg ->
                Triple(families.firstOrNull { it.id == fid }, fid, myProg)
            }.collect { (fam, fid, myProg) ->
                if (fam != null && !fid.isNullOrBlank() && myProg.isNotEmpty()) {
                    val key = "$fid:${myProg.size}"
                    if (key != lastProgressSyncKey) {
                        lastProgressSyncKey = key
                        feedRepo.syncMyProgressToFamily(fam, myProg, uiState.value.live.memberGameProgress)
                    }
                }
            }
        }
    }

    fun clearSnackbar() {
        _snackbarMessage.value = null
    }

    fun clearError() {
        _errorBanner.value = null
    }

    private fun toast(message: String) {
        _snackbarMessage.value = message
    }

    fun selectTab(tab: SquadTab) {
        _activeTab.value = tab
        if (tab == SquadTab.CHAT) {
            uiState.value.activeFamily?.let { fam ->
                viewModelScope.launch { opsRepo.markChatRead(fam) }
            }
        }
    }

    fun selectFamily(familyId: String) {
        _selectedFamilyId.value = familyId
        viewModelScope.launch {
            prefsStore.setLastActiveFamilyId(familyId)
        }
    }

    fun selectTheme(preset: AppThemePreset) {
        viewModelScope.launch {
            prefsStore.setThemePreset(preset)
            toast("Tema ${preset.displayName} aplicado")
        }
    }

    fun setChatNotificationsEnabled(enabled: Boolean) {
        viewModelScope.launch {
            prefsStore.setChatNotificationsEnabled(enabled)
        }
    }

    fun setUrgentNotificationsEnabled(enabled: Boolean) {
        viewModelScope.launch {
            prefsStore.setUrgentNotificationsEnabled(enabled)
        }
    }

    fun setPromoNotificationsEnabled(enabled: Boolean) {
        viewModelScope.launch {
            prefsStore.setPromoNotificationsEnabled(enabled)
        }
    }

    fun registerFcmToken(token: String) {
        if (token.isBlank()) return
        viewModelScope.launch {
            coreRepo.registerFcmToken(token)
        }
    }

    private fun firePushNotify(
        type: PushNotifyType,
        familyId: String,
        title: String,
        body: String,
        targetUid: String? = null,
        openTab: SquadTab = type.defaultTab
    ) {
        viewModelScope.launch {
            pushNotifyClient.sendNotification(
                type = type,
                familyId = familyId,
                title = title,
                body = body,
                targetUid = targetUid,
                openTab = openTab
            )
        }
    }

    // --- Profile & Family Actions ---

    fun updateProfile(
        name: String,
        handle: String,
        avatarColorHex: String,
        pixKey: String,
        pixCity: String,
        steamId: String
    ) {
        viewModelScope.launch {
            val famIds = uiState.value.families.map { it.id }
            coreRepo.updateUserProfile(name, handle, avatarColorHex, pixKey, pixCity, steamId, famIds)
                .onSuccess { toast("Perfil e Pix atualizados!") }
                .onFailure { toast(it.localizedMessage ?: "Falha ao atualizar perfil.") }
        }
    }

    fun createFamily(name: String, emoji: String, accentColorHex: String) {
        val profile = uiState.value.userProfile ?: UserProfile(id = currentUserId, name = "Jogador", handle = "@jogador")
        viewModelScope.launch {
            coreRepo.createFamily(name, emoji, accentColorHex, profile)
                .onSuccess { newId ->
                    selectFamily(newId)
                    toast("Família \"$name\" criada!")
                }
                .onFailure { toast(it.localizedMessage ?: "Erro ao criar família.") }
        }
    }

    fun joinFamily(code: String) {
        val profile = uiState.value.userProfile ?: UserProfile(id = currentUserId, name = "Jogador", handle = "@jogador")
        viewModelScope.launch {
            coreRepo.joinFamilyByInviteCode(code, profile)
                .onSuccess { famId ->
                    selectFamily(famId)
                    toast("Você entrou na família com sucesso!")
                }
                .onFailure { toast(it.localizedMessage ?: "Código de convite inválido.") }
        }
    }

    fun updateFamilySettings(name: String, emoji: String, accentColorHex: String, discordConfig: DiscordConfig) {
        val fam = uiState.value.activeFamily ?: return
        viewModelScope.launch {
            coreRepo.updateFamilySettings(fam, name, emoji, accentColorHex, discordConfig)
                .onSuccess { toast("Configurações da família salvas!") }
                .onFailure { toast(it.localizedMessage ?: "Erro ao salvar família.") }
        }
    }

    fun regenerateInviteCode() {
        val fam = uiState.value.activeFamily ?: return
        viewModelScope.launch {
            coreRepo.regenerateInviteCode(fam)
                .onSuccess { code -> toast("Novo código gerado: $code") }
                .onFailure { toast(it.localizedMessage ?: "Erro ao gerar código.") }
        }
    }

    fun toggleMemberAdminRole(targetUid: String) {
        val fam = uiState.value.activeFamily ?: return
        viewModelScope.launch {
            coreRepo.toggleMemberAdminRole(fam, targetUid)
                .onSuccess { toast("Cargo do membro atualizado.") }
                .onFailure { toast(it.localizedMessage ?: "Erro ao atualizar cargo.") }
        }
    }

    fun deleteActiveFamily(onDone: () -> Unit = {}) {
        val fam = uiState.value.activeFamily ?: return
        viewModelScope.launch {
            coreRepo.deleteFamily(fam)
                .onSuccess {
                    _selectedFamilyId.value = null
                    toast("Família \"${fam.name}\" excluída permanentemente.")
                    onDone()
                }
                .onFailure { toast(it.localizedMessage ?: "Erro ao excluir família.") }
        }
    }

    fun leaveActiveFamily(onDone: () -> Unit = {}) {
        val fam = uiState.value.activeFamily ?: return
        viewModelScope.launch {
            coreRepo.leaveFamily(fam)
                .onSuccess {
                    _selectedFamilyId.value = null
                    toast("Você saiu da família \"${fam.name}\".")
                    onDone()
                }
                .onFailure { toast(it.localizedMessage ?: "Erro ao sair da família.") }
        }
    }

    fun resetSteamCatalogGames(onDone: () -> Unit = {}) =
        resetCatalogGamesByPlatform("Steam", onDone)

    fun resetCatalogGamesByPlatform(platformFilter: String, onDone: () -> Unit = {}) {
        val fam = uiState.value.activeFamily ?: return
        val accounts = uiState.value.live.accounts
        val label = if (platformFilter == "ALL") "todas as plataformas" else platformFilter
        viewModelScope.launch {
            _isSyncingSteam.value = true
            opsRepo.resetCatalogGamesByPlatform(fam, accounts, platformFilter)
                .onSuccess { summary ->
                    val msg = when {
                        summary.deletedGamesCount > 0 && summary.unlinkedGamesCount > 0 ->
                            "Reset ($label): ${summary.deletedGamesCount} jogo(s) removido(s) e ${summary.unlinkedGamesCount} cópia(s) desvinculada(s)!"
                        summary.deletedGamesCount > 0 ->
                            "${summary.deletedGamesCount} jogo(s) de $label removido(s) do catálogo!"
                        summary.unlinkedGamesCount > 0 ->
                            "${summary.unlinkedGamesCount} cópia(s) de $label desvinculada(s) (demais plataformas mantidas)!"
                        else ->
                            "Nenhum jogo encontrado em $label para resetar."
                    }
                    toast(msg)
                    onDone()
                }
                .onFailure { toast(it.localizedMessage ?: "Erro ao resetar jogos de $label.") }
            _isSyncingSteam.value = false
        }
    }

    fun resetCatalogGamesByPlayer(targetUid: String, onDone: () -> Unit = {}) {
        val fam = uiState.value.activeFamily ?: return
        val accounts = uiState.value.live.accounts
        val playerName = fam.memberSnapshot(targetUid).name
        viewModelScope.launch {
            _isSyncingSteam.value = true
            opsRepo.resetCatalogGamesByPlayer(fam, accounts, targetUid)
                .onSuccess { summary ->
                    val msg = when {
                        summary.deletedGamesCount > 0 && summary.unlinkedGamesCount > 0 ->
                            "Reset ($playerName): ${summary.deletedGamesCount} jogo(s) removido(s) e ${summary.unlinkedGamesCount} cópia(s) desvinculada(s)!"
                        summary.deletedGamesCount > 0 ->
                            "${summary.deletedGamesCount} jogo(s) de $playerName removido(s) do catálogo!"
                        summary.unlinkedGamesCount > 0 ->
                            "${summary.unlinkedGamesCount} cópia(s) de $playerName desvinculada(s) (cópias dos amigos mantidas)!"
                        else ->
                            "Nenhum jogo ou cópia de $playerName encontrado no catálogo."
                    }
                    toast(msg)
                    onDone()
                }
                .onFailure { toast(it.localizedMessage ?: "Erro ao resetar jogos de $playerName.") }
            _isSyncingSteam.value = false
        }
    }

    fun testDiscordWebhook(url: String) {
        val fam = uiState.value.activeFamily ?: return
        viewModelScope.launch {
            discordClient.sendTestWebhook(url, fam.name, fam.emoji)
                .onSuccess { toast("Mensagem de teste enviada ao Discord!") }
                .onFailure { toast(it.localizedMessage ?: "Falha ao enviar para o Discord.") }
        }
    }

    private fun fireDiscordTrigger(
        family: Family,
        trigger: DiscordTrigger,
        title: String,
        description: String,
        fields: List<Pair<String, String>> = emptyList()
    ) {
        val cfg = family.parsedDiscordConfig()
        if (!cfg.isTriggerEnabled(trigger)) return
        viewModelScope.launch {
            discordClient.dispatchIfEnabled(cfg, family.name, family.emoji, trigger, title, description, fields)
        }
    }

    // --- 1. Accounts & Concurrency ---

    fun addSharedAccount(
        name: String,
        platform: String,
        profile: AccountRuleProfile,
        ownerId: String,
        maxOnlineSlots: Int,
        allowOfflineBypass: Boolean,
        primaryConsoleHolderId: String?,
        ownershipType: String,
        rulesNote: String?
    ) {
        val fam = uiState.value.activeFamily ?: return
        viewModelScope.launch {
            opsRepo.createSharedAccount(
                fam, name, platform, profile, ownerId, maxOnlineSlots, allowOfflineBypass,
                primaryConsoleHolderId, ownershipType, rulesNote
            )
                .onSuccess { toast("Conta \"$name\" adicionada!") }
                .onFailure { toast(it.localizedMessage ?: "Erro ao adicionar conta.") }
        }
    }

    fun deleteSharedAccount(account: SharedAccount) {
        val fam = uiState.value.activeFamily ?: return
        viewModelScope.launch {
            opsRepo.deleteSharedAccount(fam, account)
                .onSuccess { toast("Conta \"${account.name}\" excluída.") }
                .onFailure { toast(it.localizedMessage ?: "Erro ao excluir conta.") }
        }
    }

    fun deleteMyAccount(onDeleted: () -> Unit) {
        val currentFamilies = uiState.value.families
        viewModelScope.launch {
            coreRepo.deleteCurrentUserAccount(currentFamilies)
                .onSuccess {
                    toast("Sua conta foi excluída com sucesso.")
                    onDeleted()
                }
                .onFailure {
                    toast(it.localizedMessage ?: "Erro ao excluir sua conta.")
                }
        }
    }

    fun checkInAccount(
        account: SharedAccount,
        gameId: String?,
        gameTitle: String?,
        durationMinutes: Int?,
        offlineMode: Boolean
    ) {
        val fam = uiState.value.activeFamily ?: return
        val live = uiState.value.live
        viewModelScope.launch {
            opsRepo.checkInAtomic(
                family = fam,
                account = account,
                gameId = gameId,
                gameTitle = gameTitle,
                durationMinutes = durationMinutes,
                offlineMode = offlineMode,
                currentActiveSessions = live.activeSessions,
                currentQueueEntries = live.queueEntries
            )
                .onSuccess {
                    val user = fam.memberSnapshot(currentUserId).name
                    toast("Check-in confirmado em ${account.name}!")
                    fireDiscordTrigger(
                        fam, DiscordTrigger.CHECK_IN_OUT,
                        "Check-in em ${account.name}",
                        "$user assumiu a conta${if (!gameTitle.isNullOrBlank()) " para jogar **$gameTitle**" else ""}.",
                        listOf("Modo" to if (offlineMode) "Offline" else "Online")
                    )
                }
                .onFailure { toast(it.localizedMessage ?: "Não foi possível fazer check-in.") }
        }
    }

    fun checkOutSession(account: SharedAccount, session: ActiveSession) {
        val fam = uiState.value.activeFamily ?: return
        val queue = uiState.value.live.queueEntries
        viewModelScope.launch {
            opsRepo.checkOutAndPromoteQueueAtomic(fam, account, session, queue)
                .onSuccess { promoted ->
                    val user = fam.memberSnapshot(session.userId).name
                    if (promoted != null) {
                        val nextName = fam.memberSnapshot(promoted.userId).name
                        toast("Sessão encerrada! Vaga ofertada para $nextName (10 min).")
                        fireDiscordTrigger(
                            fam, DiscordTrigger.QUEUE_OFFER,
                            "Vaga ofertada na fila!",
                            "${account.name} foi liberada por $user. **$nextName** tem 10 minutos para assumir."
                        )
                    } else {
                        toast("Sessão encerrada e horas registradas!")
                        fireDiscordTrigger(
                            fam, DiscordTrigger.CHECK_IN_OUT,
                            "Check-out em ${account.name}",
                            "$user liberou a conta."
                        )
                    }
                }
                .onFailure { toast(it.localizedMessage ?: "Erro ao encerrar sessão.") }
        }
    }

    fun joinQueue(account: SharedAccount, gameId: String? = null) {
        val fam = uiState.value.activeFamily ?: return
        viewModelScope.launch {
            opsRepo.joinQueue(fam, account.id, gameId)
                .onSuccess { toast("Você entrou na fila FIFO de ${account.name}!") }
                .onFailure { toast(it.localizedMessage ?: "Erro ao entrar na fila.") }
        }
    }

    fun cancelQueue(entryId: String) {
        val fam = uiState.value.activeFamily ?: return
        viewModelScope.launch {
            opsRepo.cancelQueueEntry(fam.id, entryId)
                .onSuccess { toast("Entrada removida da fila.") }
                .onFailure { toast(it.localizedMessage ?: "Erro ao sair da fila.") }
        }
    }

    fun nudgeSession(session: ActiveSession) {
        val fam = uiState.value.activeFamily ?: return
        val accountName = uiState.value.live.accounts
            .firstOrNull { it.id == session.accountId }?.name ?: "conta compartilhada"
        viewModelScope.launch {
            opsRepo.nudgeSession(fam, session)
                .onSuccess {
                    toast("Cutucada enviada! Prazo de graça: 10 min.")
                    if (session.userId != currentUserId) {
                        val senderName = fam.memberSnapshot(currentUserId).name
                        firePushNotify(
                            type = PushNotifyType.NUDGE,
                            familyId = fam.id,
                            title = "Cutucão em $accountName",
                            body = "$senderName perguntou se você ainda está jogando. Confirme em até 10 min!",
                            targetUid = session.userId,
                            openTab = SquadTab.ACCOUNTS
                        )
                    }
                }
                .onFailure { toast(it.localizedMessage ?: "Erro ao cutucar sessão.") }
        }
    }

    fun confirmStillPlaying(session: ActiveSession) {
        val fam = uiState.value.activeFamily ?: return
        viewModelScope.launch {
            opsRepo.confirmStillPlaying(fam.id, session)
                .onSuccess { toast("Presença confirmada! Cutucada limpa.") }
                .onFailure { toast(it.localizedMessage ?: "Erro ao confirmar presença.") }
        }
    }

    fun requestTwoFactor(account: SharedAccount) {
        val fam = uiState.value.activeFamily ?: return
        viewModelScope.launch {
            opsRepo.requestTwoFactorCode(fam, account)
                .onSuccess {
                    val senderName = fam.memberSnapshot(currentUserId).name
                    toast("Pedido 2FA enviado privadamente para ${fam.memberSnapshot(account.ownerId).name}!")
                    if (account.ownerId != currentUserId) {
                        firePushNotify(
                            type = PushNotifyType.TWO_FA_REQUEST,
                            familyId = fam.id,
                            title = "Pedido de código 2FA • ${account.name}",
                            body = "$senderName pediu o código 2FA para acessar a conta. Responda no SquadVault.",
                            targetUid = account.ownerId,
                            openTab = SquadTab.ACCOUNTS
                        )
                    }
                    fireDiscordTrigger(
                        fam, DiscordTrigger.TWO_FA_REQUEST,
                        "Pedido de código 2FA",
                        "$senderName solicitou um código 2FA para **${account.name}**. Responda diretamente no SquadVault (código privado)."
                    )
                }
                .onFailure { toast(it.localizedMessage ?: "Erro ao solicitar 2FA.") }
        }
    }

    fun sendTwoFactorCode(reqId: String, code: String) {
        val fam = uiState.value.activeFamily ?: return
        val req = uiState.value.live.twoFactorRequests.firstOrNull { it.id == reqId }
        val accountName = req?.let { r ->
            uiState.value.live.accounts.firstOrNull { it.id == r.accountId }?.name
        } ?: "conta compartilhada"
        viewModelScope.launch {
            opsRepo.replyTwoFactorCode(fam.id, reqId, code)
                .onSuccess {
                    toast("Código 2FA enviado com expiração de 5 min!")
                    // Never send the raw 2FA digits inside push payloads (lock-screen privacy)
                    val requesterId = req?.requesterId
                    if (!requesterId.isNullOrBlank() && requesterId != currentUserId) {
                        val ownerName = fam.memberSnapshot(currentUserId).name
                        firePushNotify(
                            type = PushNotifyType.TWO_FA_REPLY,
                            familyId = fam.id,
                            title = "Código 2FA liberado • $accountName",
                            body = "$ownerName enviou seu código 2FA! Abra o app para visualizar (expira em 5 min).",
                            targetUid = requesterId,
                            openTab = SquadTab.ACCOUNTS
                        )
                    }
                }
                .onFailure { toast(it.localizedMessage ?: "Erro ao enviar código 2FA.") }
        }
    }

    // --- 2. Catalog & Global Progress ---

    fun addCatalogGame(
        title: String,
        genres: List<String>,
        releaseYear: Int,
        coop: Boolean,
        maxCoopPlayers: Int,
        estimatedHours: Int,
        copies: List<GameCopy>,
        coverUrl: String? = null
    ) {
        val fam = uiState.value.activeFamily ?: return
        viewModelScope.launch {
            opsRepo.addCatalogGame(fam, title, genres, releaseYear, coop, maxCoopPlayers, estimatedHours, copies, coverUrl)
                .onSuccess {
                    toast("\"$title\" adicionado ao Catálogo!")
                    fireDiscordTrigger(
                        fam, DiscordTrigger.NEW_GAME,
                        "Novo jogo no catálogo: $title",
                        "Adicionado por ${fam.memberSnapshot(currentUserId).name}.",
                        listOf("Cópias" to "${copies.size}", "Co-op" to if (coop) "Até $maxCoopPlayers" else "Solo")
                    )
                }
                .onFailure { toast(it.localizedMessage ?: "Erro ao adicionar jogo.") }
        }
    }

    fun deleteCatalogGame(game: CatalogGame) {
        val fam = uiState.value.activeFamily ?: return
        val mergeKey = canonicalCatalogMergeKey(game.title.ifBlank { game.gameKey })
        val isAdmin = fam.roleFor(currentUserId) == MemberRole.ADMIN
        val matchingDocs = uiState.value.live.games
            .filter {
                it.id == game.id || canonicalCatalogMergeKey(it.title.ifBlank { it.gameKey }) == mergeKey
            }
            .filter { isAdmin || it.createdByUid == currentUserId }
            .ifEmpty { listOf(game) }
        viewModelScope.launch {
            var deletedAny = false
            var lastError: Throwable? = null
            matchingDocs.forEach { doc ->
                opsRepo.deleteCatalogGame(fam.id, doc.id)
                    .onSuccess { deletedAny = true }
                    .onFailure { lastError = it }
            }
            if (deletedAny) {
                toast("\"${game.title}\" removido do Catálogo!")
            } else {
                toast(lastError?.localizedMessage ?: "Sem permissão para excluir este jogo.")
            }
        }
    }

    fun linkMyAccountCopyToGame(game: CatalogGame, account: SharedAccount) {
        val fam = uiState.value.activeFamily ?: return
        if (account.ownerId != currentUserId) {
            toast("Você só pode vincular suas próprias contas.")
            return
        }
        viewModelScope.launch {
            opsRepo.linkAccountCopyToGame(fam, game, account)
                .onSuccess {
                    toast("Conta \"${account.name}\" vinculada a ${game.title}!")
                }
                .onFailure {
                    toast(it.localizedMessage ?: "Erro ao vincular conta ao jogo.")
                }
        }
    }

    fun deduplicateCatalogGames() {
        val fam = uiState.value.activeFamily ?: return
        viewModelScope.launch {
            _isSyncingSteam.value = true
            opsRepo.deduplicateCatalogGames(fam)
                .onSuccess { summary ->
                    val msg = when {
                        summary.deletedDuplicatesCount > 0 && summary.skippedPermissionCount > 0 ->
                            "${summary.mergedGroupsCount} jogo(s) unificado(s) e ${summary.deletedDuplicatesCount} duplicado(s) removido(s) (${summary.skippedPermissionCount} restante(s) exigem admin)."
                        summary.deletedDuplicatesCount > 0 ->
                            "Catálogo limpo! ${summary.mergedGroupsCount} jogo(s) unificado(s) e ${summary.deletedDuplicatesCount} duplicado(s) removido(s)."
                        summary.mergedGroupsCount > 0 && summary.skippedPermissionCount > 0 ->
                            "Cópias mescladas! Peça a um admin para remover ${summary.skippedPermissionCount} registro(s) duplicado(s) antigo(s)."
                        summary.mergedGroupsCount > 0 ->
                            "${summary.mergedGroupsCount} jogo(s) normalizado(s) com sucesso!"
                        else ->
                            "Nenhum jogo duplicado encontrado no catálogo."
                    }
                    toast(msg)
                }
                .onFailure {
                    toast(it.localizedMessage ?: "Erro ao unificar duplicados no catálogo.")
                }
            _isSyncingSteam.value = false
        }
    }

    fun saveGameProgress(
        title: String,
        status: GameStatus,
        rating: Int,
        review: String?,
        wantCoop: Boolean,
        existing: GameProgress?
    ) {
        val activeFam = uiState.value.activeFamily
        val catalogGames = uiState.value.live.games
        viewModelScope.launch {
            coreRepo.upsertGlobalGameProgress(title, status, rating, review, wantCoop, existing)
                .onSuccess {
                    val key = existing?.gameKey?.ifBlank { normalizeGameKey(title) } ?: normalizeGameKey(title)
                    if (activeFam != null) {
                        feedRepo.upsertMemberGameProgress(activeFam, key, title, status, rating, wantCoop)
                    }
                    val shouldShare = activeFam != null && (rating > 0 || !review.isNullOrBlank())
                    if (shouldShare && activeFam != null) {
                        val coverUrl = catalogGames.firstOrNull { normalizeGameKey(it.title) == key }?.coverUrl
                        feedRepo.upsertReviewPost(
                            family = activeFam,
                            gameTitle = title,
                            status = status,
                            rating = rating,
                            review = review,
                            wantCoop = wantCoop,
                            gameKeyOverride = key,
                            coverUrl = coverUrl
                        )
                        toast("Progresso salvo e review publicada no Feed!")
                    } else {
                        toast("Progresso salvo globalmente!")
                    }
                }
                .onFailure { toast(it.localizedMessage ?: "Erro ao salvar progresso.") }
        }
    }

    // --- 3. Agenda ---

    fun createScheduledEvent(
        type: EventType,
        title: String,
        accountId: String?,
        gameId: String?,
        startAtMillis: Long,
        durationMinutes: Int,
        voiceChannel: String?
    ) {
        val fam = uiState.value.activeFamily ?: return
        if (type == EventType.SLOT_RESERVATION) {
            val conflicts = SchedulingEngine.findOverlappingReservations(
                existingEvents = uiState.value.live.scheduledEvents,
                accountId = accountId,
                newStartMillis = startAtMillis,
                newDurationMinutes = durationMinutes
            )
            if (conflicts.isNotEmpty()) {
                toast("Conflito de horário com reserva \"${conflicts.first().title}\"!")
                return
            }
        }
        viewModelScope.launch {
            opsRepo.createScheduledEvent(fam, type, title, accountId, gameId, startAtMillis, durationMinutes, voiceChannel)
                .onSuccess {
                    toast("Evento \"$title\" agendado!")
                    fireDiscordTrigger(
                        fam, DiscordTrigger.NEW_EVENT,
                        "Novo agendamento: $title",
                        "${type.label} criado por ${fam.memberSnapshot(currentUserId).name}.",
                        listOf("Duração" to "${durationMinutes} min", "Voz" to (voiceChannel?.ifBlank { "A definir" } ?: "A definir"))
                    )
                }
                .onFailure { toast(it.localizedMessage ?: "Erro ao agendar evento.") }
        }
    }

    fun setEventRsvp(event: ScheduledEvent, rsvp: RsvpStatus) {
        val fam = uiState.value.activeFamily ?: return
        viewModelScope.launch {
            opsRepo.setEventRsvp(fam.id, event, rsvp)
                .onSuccess { toast("RSVP atualizado: ${rsvp.label}") }
                .onFailure { toast(it.localizedMessage ?: "Erro ao atualizar RSVP.") }
        }
    }

    // --- 4. Wishlists & Crowdfunding ---

    fun createPersonalWishlistFolder(name: String, emoji: String) {
        viewModelScope.launch {
            coreRepo.createPersonalWishlistFolder(name, emoji)
                .onSuccess { toast("Pasta pessoal \"$name\" criada!") }
                .onFailure { toast(it.localizedMessage ?: "Erro ao criar pasta pessoal.") }
        }
    }

    fun deletePersonalWishlistFolder(folder: PersonalWishlistFolder) {
        viewModelScope.launch {
            coreRepo.deletePersonalWishlistFolder(folder.id)
                .onSuccess { toast("Pasta pessoal \"${folder.name}\" excluída!") }
                .onFailure { toast(it.localizedMessage ?: "Erro ao excluir pasta pessoal.") }
        }
    }

    fun addPersonalWishlistItem(
        folder: PersonalWishlistFolder,
        title: String,
        platform: String,
        estimatedCents: Int,
        targetCents: Int,
        lowestCents: Int,
        coverUrl: String? = null
    ) {
        viewModelScope.launch {
            val item = PersonalWishlistItem(
                id = UUID.randomUUID().toString().take(8),
                title = title.trim(),
                platform = platform.trim().ifBlank { "Steam" },
                estimatedPriceCents = estimatedCents,
                targetPriceCents = targetCents,
                lowestHistoryCents = lowestCents,
                coverUrl = coverUrl?.trim()?.ifBlank { null }
            )
            coreRepo.addItemToPersonalWishlist(folder, item)
                .onSuccess { toast("\"$title\" salvo na sua pasta pessoal!") }
                .onFailure { toast(it.localizedMessage ?: "Erro ao adicionar desejo pessoal.") }
        }
    }

    fun removePersonalWishlistItem(folder: PersonalWishlistFolder, itemId: String, itemTitle: String) {
        viewModelScope.launch {
            coreRepo.removeItemFromPersonalWishlist(folder, itemId)
                .onSuccess { toast("\"$itemTitle\" removido da pasta pessoal.") }
                .onFailure { toast(it.localizedMessage ?: "Erro ao remover item pessoal.") }
        }
    }

    fun createFamilyWishlistFolder(name: String, emoji: String, scope: WishlistScope, participants: List<String>) {
        val fam = uiState.value.activeFamily ?: return
        viewModelScope.launch {
            opsRepo.createWishlistFolder(fam, name, emoji, scope, participants)
                .onSuccess { toast("Pasta \"$name\" criada!") }
                .onFailure { toast(it.localizedMessage ?: "Erro ao criar pasta.") }
        }
    }

    fun deleteFamilyWishlistFolder(folder: WishlistFolder) {
        val fam = uiState.value.activeFamily ?: return
        val items = uiState.value.live.wishlistItems
        viewModelScope.launch {
            opsRepo.deleteWishlistFolder(fam, folder.id, items)
                .onSuccess { toast("Pasta \"${folder.name}\" excluída!") }
                .onFailure { toast(it.localizedMessage ?: "Erro ao excluir pasta.") }
        }
    }

    fun addWishlistItem(
        folderId: String,
        title: String,
        platform: String,
        estimatedCents: Int,
        targetCents: Int,
        lowestCents: Int,
        coverUrl: String? = null
    ) {
        val fam = uiState.value.activeFamily ?: return
        viewModelScope.launch {
            opsRepo.addWishlistItem(fam, folderId, title, platform, estimatedCents, targetCents, lowestCents, coverUrl)
                .onSuccess { toast("\"$title\" adicionado à wishlist!") }
                .onFailure { toast(it.localizedMessage ?: "Erro ao adicionar item.") }
        }
    }

    fun deleteWishlistItem(item: WishlistItem) {
        val fam = uiState.value.activeFamily ?: return
        viewModelScope.launch {
            opsRepo.deleteWishlistItem(fam.id, item.id)
                .onSuccess { toast("\"${item.title}\" removido da wishlist!") }
                .onFailure { toast(it.localizedMessage ?: "Erro ao remover item da wishlist.") }
        }
    }

    fun toggleWishlistVote(item: WishlistItem, vote: WishlistVote) {
        val fam = uiState.value.activeFamily ?: return
        viewModelScope.launch {
            opsRepo.toggleWishlistVote(fam.id, item, vote)
                .onFailure { toast(it.localizedMessage ?: "Erro ao votar.") }
        }
    }

    fun startCrowdfund(
        item: WishlistItem,
        targetAccountId: String,
        buyerId: String,
        totalCents: Int,
        participantUids: List<String>,
        participantSharesPct: Map<String, Double>? = null
    ) {
        val fam = uiState.value.activeFamily ?: return
        viewModelScope.launch {
            opsRepo.startCrowdfundGoal(fam, item, targetAccountId, buyerId, totalCents, participantUids, participantSharesPct)
                .onSuccess {
                    toast("Vaquinha aberta para ${item.title}! Veja na aba Vaquinha → Jogos.")
                    fireDiscordTrigger(
                        fam, DiscordTrigger.NEW_CROWDFUND,
                        "Novo Rateio de Jogo: ${item.title}",
                        "Meta de ${formatBrlCents(totalCents)} entre ${participantUids.size} membros.",
                        listOf("Comprador" to fam.memberSnapshot(buyerId).name)
                    )
                }
                .onFailure { toast(it.localizedMessage ?: "Erro ao abrir rateio.") }
        }
    }

    fun startDirectGameSplit(
        gameTitle: String,
        coverUrl: String?,
        targetAccountId: String,
        buyerId: String,
        totalCents: Int,
        participantUids: List<String>,
        participantSharesPct: Map<String, Double>? = null
    ) {
        val fam = uiState.value.activeFamily ?: return
        viewModelScope.launch {
            opsRepo.startDirectGameSplit(fam, gameTitle, coverUrl, targetAccountId, buyerId, totalCents, participantUids, participantSharesPct)
                .onSuccess {
                    toast("Rateio de \"$gameTitle\" criado e refletido no Acerto!")
                    fireDiscordTrigger(
                        fam, DiscordTrigger.NEW_CROWDFUND,
                        "Novo Rateio de Jogo: $gameTitle",
                        "Meta de ${formatBrlCents(totalCents)} entre ${participantUids.size} membros.",
                        listOf("Comprador" to fam.memberSnapshot(buyerId).name)
                    )
                }
                .onFailure { toast(it.localizedMessage ?: "Erro ao criar rateio de jogo.") }
        }
    }

    fun toggleCrowdfundSharePaid(goal: CrowdfundGoal, participantUid: String) {
        val fam = uiState.value.activeFamily ?: return
        viewModelScope.launch {
            opsRepo.toggleCrowdfundSharePaid(fam.id, goal, participantUid)
                .onSuccess { toast("Status da cota atualizado!") }
                .onFailure { toast(it.localizedMessage ?: "Erro ao atualizar cota.") }
        }
    }

    fun joinCrowdfund(goal: CrowdfundGoal) {
        val fam = uiState.value.activeFamily ?: return
        viewModelScope.launch {
            opsRepo.joinCrowdfundGoal(fam.id, goal.id)
                .onSuccess { toast("Você entrou na vaquinha de \"${goal.gameTitle}\"!") }
                .onFailure { toast(it.localizedMessage ?: "Erro ao entrar na vaquinha.") }
        }
    }

    fun leaveCrowdfund(goal: CrowdfundGoal) {
        val fam = uiState.value.activeFamily ?: return
        viewModelScope.launch {
            opsRepo.leaveCrowdfundGoal(fam.id, goal.id)
                .onSuccess { toast("Você saiu da vaquinha de \"${goal.gameTitle}\".") }
                .onFailure { toast(it.localizedMessage ?: "Erro ao sair da vaquinha.") }
        }
    }

    fun deleteCrowdfund(goal: CrowdfundGoal) {
        val fam = uiState.value.activeFamily ?: return
        viewModelScope.launch {
            opsRepo.deleteCrowdfundGoal(fam.id, goal)
                .onSuccess { toast("Vaquinha de \"${goal.gameTitle}\" excluída!") }
                .onFailure { toast(it.localizedMessage ?: "Erro ao excluir vaquinha.") }
        }
    }

    fun completeCrowdfundAndMigrate(goal: CrowdfundGoal) {
        val fam = uiState.value.activeFamily ?: return
        val acc = uiState.value.live.accounts.firstOrNull { it.id == goal.targetAccountId }
        viewModelScope.launch {
            opsRepo.completeCrowdfundAndMigrateAtomic(fam, goal, acc?.platform ?: "Steam")
                .onSuccess {
                    toast("Vaquinha concluída! ${goal.gameTitle} migrado para o Catálogo!")
                    fireDiscordTrigger(
                        fam, DiscordTrigger.CROWDFUND_DONE,
                        "Vaquinha concluída: ${goal.gameTitle}",
                        "O jogo foi migrado automaticamente para o Catálogo da Família!"
                    )
                }
                .onFailure { toast(it.localizedMessage ?: "Erro ao concluir vaquinha.") }
        }
    }

    // --- 5. Subscriptions & Settlement ---

    fun addSubscription(
        name: String,
        cycle: BillingCycle,
        costCents: Int,
        payerId: String,
        participants: List<String>,
        participantShares: Map<String, Double> = emptyMap()
    ) {
        val fam = uiState.value.activeFamily ?: return
        viewModelScope.launch {
            opsRepo.addSubscription(fam, name, cycle, costCents, payerId, participants, participantShares)
                .onSuccess { toast("Assinatura \"$name\" cadastrada!") }
                .onFailure { toast(it.localizedMessage ?: "Erro ao cadastrar assinatura.") }
        }
    }

    fun markSubscriptionUsedToday(subId: String) {
        val fam = uiState.value.activeFamily ?: return
        viewModelScope.launch {
            opsRepo.markSubscriptionUsedToday(fam.id, subId)
                .onSuccess { toast("Uso registrado hoje no termômetro!") }
                .onFailure { toast(it.localizedMessage ?: "Erro ao registrar uso.") }
        }
    }

    fun confirmSettlementPayment(fromUserId: String, toUserId: String, amountCents: Int, monthKey: String = SettlementEngine.currentMonthKey()) {
        val fam = uiState.value.activeFamily ?: return
        viewModelScope.launch {
            opsRepo.recordSettlementPayment(fam, monthKey, fromUserId, toUserId, amountCents)
                .onSuccess { toast("Pagamento de ${formatBrlCents(amountCents)} registrado!") }
                .onFailure { toast(it.localizedMessage ?: "Erro ao registrar pagamento.") }
        }
    }

    // --- 6. Play Logs & Steam Web API Sync ---

    fun addManualPlayLog(gameTitle: String, durationMinutes: Int) {
        val fam = uiState.value.activeFamily ?: return
        viewModelScope.launch {
            opsRepo.addPlayLog(fam, gameTitle, durationMinutes, PlayLogSource.MANUAL)
                .onSuccess { toast("${durationMinutes} min registrados para $gameTitle!") }
                .onFailure { toast(it.localizedMessage ?: "Erro ao registrar horas.") }
        }
    }

    fun syncSteamPlaytime() {
        val fam = uiState.value.activeFamily ?: return
        val steamId = uiState.value.userProfile?.steamId.orEmpty()
        viewModelScope.launch {
            _isSyncingSteam.value = true
            steamClient.fetchRecentlyPlayed(steamId)
                .onSuccess { games ->
                    if (games.isEmpty()) {
                        toast("Nenhum jogo recente encontrado no perfil Steam público.")
                    } else {
                        var imported = 0
                        games.take(5).forEach { g ->
                            val res = opsRepo.addPlayLog(fam, g.name, g.playtimeTwoWeeksMinutes, PlayLogSource.STEAM_SYNC)
                            if (res.isSuccess) imported++
                        }
                        toast("Steam sincronizada: $imported jogo(s) importado(s)!")
                    }
                }
                .onFailure { toast(it.localizedMessage ?: "Falha na sincronização Steam.") }
            _isSyncingSteam.value = false
        }
    }

    suspend fun fetchSteamOwnedGames(steamIdOverride: String? = null): Result<List<SteamOwnedGameDto>> {
        val steamId = steamIdOverride?.trim()?.takeIf { it.isNotBlank() }
            ?: uiState.value.userProfile?.steamId.orEmpty()
        return steamClient.fetchOwnedGames(steamId)
    }

    fun importSteamGamesToCatalog(
        games: List<SteamOwnedGameDto>,
        linkedAccountId: String?,
        onComplete: () -> Unit = {}
    ) {
        val fam = uiState.value.activeFamily ?: return
        val validatedAccountId = linkedAccountId?.trim()?.takeIf { id ->
            id.isNotBlank() && uiState.value.live.accounts.any { it.id == id && it.ownerId == currentUserId }
        }
        val existingGames = uiState.value.live.games
        viewModelScope.launch {
            _isSyncingSteam.value = true
            opsRepo.importSteamGamesBatch(
                family = fam,
                gamesToImport = games,
                existingGames = existingGames,
                linkedAccountId = validatedAccountId
            )
                .onSuccess { summary ->
                    val message = when {
                        summary.createdCount > 0 && summary.linkedCopiesCount > 0 ->
                            "${summary.createdCount} jogo(s) novo(s) e ${summary.linkedCopiesCount} cópia(s) vinculada(s) à conta!"
                        summary.createdCount > 0 ->
                            "${summary.createdCount} jogo(s) importado(s) da Steam para o catálogo!"
                        summary.linkedCopiesCount > 0 ->
                            "${summary.linkedCopiesCount} cópia(s) vinculada(s) aos jogos já existentes no catálogo!"
                        else ->
                            "Todos os jogos selecionados já estão vinculados a esta conta."
                    }
                    toast(message)
                    onComplete()
                }
                .onFailure {
                    toast(it.localizedMessage ?: "Erro ao importar jogos da Steam.")
                }
            _isSyncingSteam.value = false
        }
    }

    // --- 7. Chat ---

    fun sendChatMessage(text: String) {
        val fam = uiState.value.activeFamily ?: return
        val cleanText = text.trim()
        if (cleanText.isBlank()) return
        viewModelScope.launch {
            opsRepo.sendChatMessage(fam, cleanText)
                .onSuccess {
                    opsRepo.markChatRead(fam)
                    val senderName = fam.memberSnapshot(currentUserId).name
                    val hasMention = cleanText.contains("@")
                    val notifTitle = if (hasMention) {
                        "Menção no chat • ${fam.name}"
                    } else {
                        "${fam.emoji} ${fam.name} • $senderName"
                    }
                    val notifBody = if (hasMention) "$senderName: $cleanText" else cleanText
                    firePushNotify(
                        type = PushNotifyType.CHAT,
                        familyId = fam.id,
                        title = notifTitle,
                        body = notifBody,
                        openTab = SquadTab.CHAT
                    )
                }
                .onFailure { toast(it.localizedMessage ?: "Erro ao enviar mensagem.") }
        }
    }

    fun toggleChatReaction(message: ChatMessage, emoji: String) {
        val fam = uiState.value.activeFamily ?: return
        viewModelScope.launch {
            opsRepo.toggleMessageReaction(fam.id, message, emoji)
        }
    }

    fun markChatReadNow() {
        val fam = uiState.value.activeFamily ?: return
        viewModelScope.launch { opsRepo.markChatRead(fam) }
    }

    // --- 8. Social Feed (Mural + Reviews) ---

    fun createSocialTextPost(
        text: String,
        gameTitle: String? = null,
        gameCoverUrl: String? = null,
        wantCoop: Boolean = false
    ) {
        val fam = uiState.value.activeFamily ?: return
        viewModelScope.launch {
            feedRepo.createTextPost(fam, text, gameTitle, gameCoverUrl, wantCoop)
                .onSuccess { toast("Post publicado no Feed!") }
                .onFailure { toast(it.localizedMessage ?: "Erro ao publicar post.") }
        }
    }

    fun createSocialReviewPost(
        gameTitle: String,
        status: GameStatus,
        rating: Int,
        review: String,
        wantCoop: Boolean,
        coverUrl: String? = null
    ) {
        val fam = uiState.value.activeFamily ?: return
        val key = normalizeGameKey(gameTitle)
        val existingProgress = uiState.value.globalGameProgress.firstOrNull {
            it.gameKey == key || normalizeGameKey(it.title) == key
        }
        val resolvedCover = coverUrl?.takeIf { it.isNotBlank() }
            ?: uiState.value.live.games.firstOrNull { normalizeGameKey(it.title) == key }?.coverUrl
        viewModelScope.launch {
            val progressRes = coreRepo.upsertGlobalGameProgress(
                title = gameTitle,
                status = status,
                rating = rating,
                review = review.trim().takeIf { it.isNotBlank() },
                wantCoop = wantCoop,
                existing = existingProgress
            )
            if (progressRes.isFailure) {
                toast(progressRes.exceptionOrNull()?.localizedMessage ?: "Erro ao salvar progresso.")
                return@launch
            }
            feedRepo.upsertMemberGameProgress(fam, key, gameTitle, status, rating, wantCoop)
            feedRepo.upsertReviewPost(
                family = fam,
                gameTitle = gameTitle,
                status = status,
                rating = rating,
                review = review,
                wantCoop = wantCoop,
                gameKeyOverride = key,
                coverUrl = resolvedCover
            ).onSuccess {
                toast("Review de \"$gameTitle\" publicada no Feed!")
            }.onFailure {
                toast(it.localizedMessage ?: "Erro ao publicar review no Feed.")
            }
        }
    }

    fun publishExistingReviewsToFeed() {
        val fam = uiState.value.activeFamily ?: return
        val progresses = uiState.value.globalGameProgress
        val existingPosts = uiState.value.live.socialPosts
        val catalogGames = uiState.value.live.games
        viewModelScope.launch {
            feedRepo.publishExistingReviews(fam, progresses, existingPosts, catalogGames)
                .onSuccess { count ->
                    if (count > 0) {
                        toast("$count review(s) publicada(s) no Feed da família!")
                    } else {
                        toast("Todas as suas reviews já estão no Feed.")
                    }
                }
                .onFailure { toast(it.localizedMessage ?: "Erro ao publicar reviews.") }
        }
    }

    fun toggleSocialPostReaction(post: SocialPost, emoji: String) {
        val fam = uiState.value.activeFamily ?: return
        viewModelScope.launch {
            feedRepo.toggleReaction(fam.id, post, emoji)
                .onFailure { toast(it.localizedMessage ?: "Erro ao reagir ao post.") }
        }
    }

    fun addSocialPostComment(post: SocialPost, text: String) {
        val fam = uiState.value.activeFamily ?: return
        viewModelScope.launch {
            feedRepo.addComment(fam.id, post, text)
                .onFailure { toast(it.localizedMessage ?: "Erro ao comentar.") }
        }
    }

    fun deleteSocialPostComment(post: SocialPost, commentId: String) {
        val fam = uiState.value.activeFamily ?: return
        val isAdmin = fam.roleFor(currentUserId) == com.example.data.model.MemberRole.ADMIN
        viewModelScope.launch {
            feedRepo.deleteComment(fam.id, post, commentId, isAdmin)
                .onFailure { toast(it.localizedMessage ?: "Erro ao excluir comentário.") }
        }
    }

    fun deleteSocialPost(postId: String) {
        val fam = uiState.value.activeFamily ?: return
        viewModelScope.launch {
            feedRepo.deletePost(fam.id, postId)
                .onSuccess { toast("Post removido do Feed.") }
                .onFailure { toast(it.localizedMessage ?: "Erro ao excluir post.") }
        }
    }

    private data class Tuple4<A, B, C, D>(val a: A, val b: B, val c: C, val d: D)
    private data class Tuple5<A, B, C, D, E>(val a: A, val b: B, val c: C, val d: D, val e: E)

    companion object {
        fun factory(context: Context, userId: String): ViewModelProvider.Factory =
            object : ViewModelProvider.Factory {
                @Suppress("UNCHECKED_CAST")
                override fun <T : ViewModel> create(modelClass: Class<T>): T {
                    val appCtx = context.applicationContext
                    val core = SquadVaultCoreRepository(appCtx)
                    val ops = SquadVaultOperationsRepository(core)
                    val prefs = ThemePreferencesStore(appCtx)
                    return SquadVaultViewModel(
                        currentUserId = userId,
                        coreRepo = core,
                        opsRepo = ops,
                        prefsStore = prefs,
                        discordClient = DiscordWebhookClient(),
                        steamClient = SteamWebApiClient(),
                        pushNotifyClient = PushNotifyClient()
                    ) as T
                }
            }
    }
}
