package com.example.data.repository

import com.example.data.model.AccountRuleProfile
import com.example.data.model.ActiveSession
import com.example.data.model.BillingCycle
import com.example.data.model.CatalogGame
import com.example.data.model.ChatCardType
import com.example.data.model.ChatCategory
import com.example.data.model.ChatMessage
import com.example.data.model.CrowdfundGoal
import com.example.data.model.CrowdfundStatus
import com.example.data.model.EventType
import com.example.data.model.Family
import com.example.data.model.GameCopy
import com.example.data.model.MemberRole
import com.example.data.model.PlayLog
import com.example.data.model.PlayLogSource
import com.example.data.model.QueueEntry
import com.example.data.model.QueueStatus
import com.example.data.model.ReadState
import com.example.data.model.RsvpStatus
import com.example.data.model.ScheduledEvent
import com.example.data.model.SettlementPayment
import com.example.data.model.SharedAccount
import com.example.data.model.Subscription
import com.example.data.model.TwoFactorRequest
import com.example.data.model.TwoFactorStatus
import com.example.data.model.WishlistFolder
import com.example.data.model.WishlistItem
import com.example.data.model.WishlistItemStatus
import com.example.data.model.WishlistScope
import com.example.data.model.WishlistVote
import com.example.data.model.normalizeGameKey
import com.example.data.remote.OperationType
import com.example.data.remote.SteamOwnedGameDto
import com.example.data.remote.handleFirestoreError
import com.example.domain.ConcurrencyEngine
import com.example.domain.WishlistEngine
import com.google.firebase.Timestamp
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.snapshots
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.tasks.await
import java.util.Date
import java.util.concurrent.TimeUnit

class SquadVaultOperationsRepository(private val core: SquadVaultCoreRepository) {

    private val db get() = core.db

    // --- Real-time Family Subcollection Observers (activeFamilyId only) ---

    fun observeAccounts(familyId: String): Flow<List<SharedAccount>> =
        core.observeFamilySubcollection(familyId, "accounts", SharedAccount::class.java)

    fun observeGames(familyId: String): Flow<List<CatalogGame>> =
        core.observeFamilySubcollection(familyId, "games", CatalogGame::class.java)

    fun observeActiveSessions(familyId: String): Flow<List<ActiveSession>> =
        core.observeFamilySubcollection(familyId, "active_sessions", ActiveSession::class.java)

    fun observeQueueEntries(familyId: String): Flow<List<QueueEntry>> =
        core.observeFamilySubcollection(familyId, "queue_entries", QueueEntry::class.java)

    /**
     * Strictly merges two privacy-aligned queries (requesterId == uid) and (ownerId == uid)
     * so third-party members never violate two_factor_requests rules.
     */
    fun observeMyTwoFactorRequests(familyId: String): Flow<List<TwoFactorRequest>> = flow {
        val uid = core.requireUserId()
        val col = db.collection("families").document(familyId).collection("two_factor_requests")
        val asRequester = core.observeQuery(
            col.whereEqualTo("requesterId", uid),
            "families/$familyId/two_factor_requests",
            TwoFactorRequest::class.java
        )
        val asOwner = core.observeQuery(
            col.whereEqualTo("ownerId", uid),
            "families/$familyId/two_factor_requests",
            TwoFactorRequest::class.java
        )
        emitAll(
            combine(asRequester, asOwner) { reqList, ownList ->
                (reqList + ownList).associateBy { it.id }.values
                    .sortedByDescending { it.createdAt?.toDate()?.time ?: 0L }
            }
        )
    }

    fun observeScheduledEvents(familyId: String): Flow<List<ScheduledEvent>> =
        core.observeFamilySubcollection(familyId, "scheduled_events", ScheduledEvent::class.java)

    fun observeSubscriptions(familyId: String): Flow<List<Subscription>> =
        core.observeFamilySubcollection(familyId, "subscriptions", Subscription::class.java)

    fun observeSettlementPayments(familyId: String): Flow<List<SettlementPayment>> =
        core.observeFamilySubcollection(familyId, "settlement_payments", SettlementPayment::class.java)

    fun observeWishlistFolders(familyId: String): Flow<List<WishlistFolder>> =
        core.observeFamilySubcollection(familyId, "wishlist_folders", WishlistFolder::class.java)

    fun observeWishlistItems(familyId: String): Flow<List<WishlistItem>> =
        core.observeFamilySubcollection(familyId, "wishlist_items", WishlistItem::class.java)

    fun observeCrowdfundGoals(familyId: String): Flow<List<CrowdfundGoal>> =
        core.observeFamilySubcollection(familyId, "crowdfund_goals", CrowdfundGoal::class.java)

    fun observePlayLogs(familyId: String): Flow<List<PlayLog>> =
        core.observeFamilySubcollection(familyId, "play_logs", PlayLog::class.java)

    fun observeChatMessages(familyId: String): Flow<List<ChatMessage>> =
        core.observeFamilySubcollection(familyId, "chat_messages", ChatMessage::class.java)
            .map { list -> list.sortedBy { it.createdAt?.toDate()?.time ?: Long.MAX_VALUE } }

    fun observeMyReadState(familyId: String): Flow<ReadState?> = flow {
        val uid = core.requireUserId()
        emitAll(
            db.collection("families").document(familyId)
                .collection("read_states").document(uid)
                .snapshots()
                .map { snap ->
                    if (snap.exists()) {
                        snap.toObject(ReadState::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                    } else null
                }
        )
    }

    // --- 1. Accounts & Atomic Concurrency Transactions ---

    suspend fun createSharedAccount(
        family: Family,
        name: String,
        platform: String,
        profile: AccountRuleProfile,
        ownerId: String,
        maxOnlineSlots: Int,
        allowOfflineBypass: Boolean,
        primaryConsoleHolderId: String?,
        ownershipType: String,
        rulesNote: String?
    ): Result<String> {
        val docRef = db.collection("families").document(family.id).collection("accounts").document()
        return try {
            core.requireUserId()
            val payload = mutableMapOf<String, Any?>(
                "memberUids" to family.memberUids,
                "name" to name.trim().take(80),
                "platform" to platform.trim().take(40),
                "ruleProfile" to profile.name,
                "ownerId" to ownerId,
                "maxOnlineSlots" to maxOnlineSlots.coerceIn(1, 20),
                "allowOfflineBypass" to allowOfflineBypass,
                "primaryConsoleHolderId" to primaryConsoleHolderId?.ifBlank { null },
                "ownershipType" to ownershipType.trim().take(40).ifBlank { "SHARED" },
                "rulesNote" to rulesNote?.trim()?.take(300)?.ifBlank { null },
                "createdAt" to FieldValue.serverTimestamp(),
                "updatedAt" to FieldValue.serverTimestamp()
            ).filterValues { it != null }
            docRef.set(payload).await()
            Result.success(docRef.id)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, docRef.path)
            Result.failure(e)
        }
    }

    suspend fun deleteSharedAccount(family: Family, account: SharedAccount): Result<Unit> {
        val docRef = db.collection("families").document(family.id)
            .collection("accounts").document(account.id)
        return try {
            core.requireUserId()
            docRef.delete().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, docRef.path)
            Result.failure(e)
        }
    }

    suspend fun checkInAtomic(
        family: Family,
        account: SharedAccount,
        gameId: String?,
        gameTitle: String?,
        durationMinutes: Int?,
        offlineMode: Boolean,
        currentActiveSessions: List<ActiveSession>,
        currentQueueEntries: List<QueueEntry>
    ): Result<String> {
        val uid = try { core.requireUserId() } catch (e: Exception) { return Result.failure(e) }
        val famRef = db.collection("families").document(family.id)
        val sessionRef = famRef.collection("active_sessions").document()
        val chatRef = famRef.collection("chat_messages").document()
        val nowMs = System.currentTimeMillis()
        val myOfferedEntry = currentQueueEntries.firstOrNull {
            it.accountId == account.id && it.userId == uid && it.parsedStatus() == QueueStatus.OFFERED
        }

        return try {
            val status = ConcurrencyEngine.evaluateAccount(
                account = account,
                sessions = currentActiveSessions,
                queueEntries = currentQueueEntries,
                currentUserId = uid,
                nowMillis = nowMs
            )
            if (!offlineMode && !status.canCheckInOnline) {
                return Result.failure(IllegalStateException("Sem slots livres no momento. Entre na fila FIFO!"))
            }
            if (offlineMode && !status.canCheckInOffline) {
                return Result.failure(IllegalStateException("Esta conta não permite bypass offline."))
            }

            db.runTransaction { tx ->
                val accSnap = tx.get(famRef.collection("accounts").document(account.id))
                if (!accSnap.exists()) throw IllegalStateException("Conta não encontrada.")

                val estimatedEnd = durationMinutes?.let {
                    Timestamp(Date(nowMs + it * 60_000L))
                }
                val loanExpiry = ConcurrencyEngine.computeLoanExpiryMillis(account.parsedProfile(), nowMs)
                    ?.let { Timestamp(Date(it)) }

                val sessionPayload = mutableMapOf<String, Any?>(
                    "memberUids" to family.memberUids,
                    "accountId" to account.id,
                    "gameId" to gameId?.ifBlank { null },
                    "gameTitle" to gameTitle?.trim()?.take(120)?.ifBlank { null },
                    "userId" to uid,
                    "startedAt" to Timestamp(Date(nowMs)),
                    "estimatedEndAt" to estimatedEnd,
                    "offlineMode" to offlineMode,
                    "loanExpiresAt" to loanExpiry,
                    "status" to "ACTIVE",
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                ).filterValues { it != null }

                tx.set(sessionRef, sessionPayload)

                if (myOfferedEntry != null) {
                    val qRef = famRef.collection("queue_entries").document(myOfferedEntry.id)
                    tx.update(
                        qRef,
                        mapOf("status" to QueueStatus.ACCEPTED.name, "updatedAt" to FieldValue.serverTimestamp())
                    )
                }

                val memberName = family.memberSnapshot(uid).name
                val modeTag = if (offlineMode) " (Modo Offline)" else ""
                val gamePart = if (!gameTitle.isNullOrBlank()) " jogando $gameTitle" else ""
                tx.set(
                    chatRef,
                    mapOf(
                        "memberUids" to family.memberUids,
                        "senderId" to uid,
                        "category" to ChatCategory.SESSION.name,
                        "cardType" to ChatCardType.NONE.raw,
                        "text" to "$memberName fez check-in em ${account.name}$gamePart$modeTag.",
                        "metadata" to mapOf("accountId" to account.id, "sessionId" to sessionRef.id),
                        "reactions" to emptyMap<String, List<String>>(),
                        "createdAt" to FieldValue.serverTimestamp(),
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                )
            }.await()
            Result.success(sessionRef.id)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, sessionRef.path)
            Result.failure(e)
        }
    }

    /**
     * Atomically ends an active session, creates a PlayLog (with wasOnTime),
     * promotes the next WAITING FIFO queue entry to OFFERED (10 min TTL),
     * and posts a live `queue_offer` card to Chat if promoted.
     */
    suspend fun checkOutAndPromoteQueueAtomic(
        family: Family,
        account: SharedAccount,
        session: ActiveSession,
        allQueueEntries: List<QueueEntry>
    ): Result<QueueEntry?> {
        val uid = try { core.requireUserId() } catch (e: Exception) { return Result.failure(e) }
        val famRef = db.collection("families").document(family.id)
        val sessionRef = famRef.collection("active_sessions").document(session.id)
        val playLogRef = famRef.collection("play_logs").document()
        val chatRef = famRef.collection("chat_messages").document()
        val nowMs = System.currentTimeMillis()
        val nextInQueue = if (!session.offlineMode) {
            ConcurrencyEngine.nextFifoWaitingEntry(allQueueEntries, account.id)
        } else null

        return try {
            db.runTransaction { tx ->
                val sessSnap = tx.get(sessionRef)
                if (!sessSnap.exists() || sessSnap.getString("status") != "ACTIVE") {
                    throw IllegalStateException("Sessão já encerrada.")
                }

                tx.update(
                    sessionRef,
                    mapOf(
                        "status" to "ENDED",
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                )

                // Record PlayLog only when the session owner checks out (rules enforce userId == auth.uid)
                if (session.userId == uid) {
                    val mins = ConcurrencyEngine.computeDurationMinutes(session, nowMs)
                    val onTime = ConcurrencyEngine.computeSessionWasOnTime(session, nowMs)
                    val title = session.gameTitle?.ifBlank { account.name } ?: account.name
                    tx.set(
                        playLogRef,
                        mapOf(
                            "memberUids" to family.memberUids,
                            "userId" to uid,
                            "gameKey" to normalizeGameKey(title),
                            "gameTitle" to title.take(120),
                            "accountId" to account.id,
                            "source" to PlayLogSource.SESSION_TIMER.raw,
                            "durationMinutes" to mins,
                            "wasOnTime" to onTime,
                            "playedAt" to Timestamp(Date(nowMs)),
                            "createdAt" to FieldValue.serverTimestamp()
                        )
                    )
                }

                if (nextInQueue != null) {
                    val offerExpiry = Timestamp(
                        Date(nowMs + TimeUnit.MINUTES.toMillis(ConcurrencyEngine.QUEUE_OFFER_MINUTES))
                    )
                    val qRef = famRef.collection("queue_entries").document(nextInQueue.id)
                    tx.update(
                        qRef,
                        mapOf(
                            "status" to QueueStatus.OFFERED.name,
                            "offerExpiresAt" to offerExpiry,
                            "updatedAt" to FieldValue.serverTimestamp()
                        )
                    )
                    val nextMember = family.memberSnapshot(nextInQueue.userId)
                    tx.set(
                        chatRef,
                        mapOf(
                            "memberUids" to family.memberUids,
                            "senderId" to uid,
                            "category" to ChatCategory.SESSION.name,
                            "cardType" to ChatCardType.QUEUE_OFFER.raw,
                            "text" to "Slot liberado em ${account.name}! ${nextMember.handle} tem 10 min para assumir.",
                            "metadata" to mapOf(
                                "queueEntryId" to nextInQueue.id,
                                "accountId" to account.id
                            ),
                            "reactions" to emptyMap<String, List<String>>(),
                            "createdAt" to FieldValue.serverTimestamp(),
                            "updatedAt" to FieldValue.serverTimestamp()
                        )
                    )
                } else {
                    val memberName = family.memberSnapshot(session.userId).name
                    tx.set(
                        chatRef,
                        mapOf(
                            "memberUids" to family.memberUids,
                            "senderId" to uid,
                            "category" to ChatCategory.SESSION.name,
                            "cardType" to ChatCardType.NONE.raw,
                            "text" to "$memberName liberou ${account.name}.",
                            "metadata" to mapOf("accountId" to account.id),
                            "reactions" to emptyMap<String, List<String>>(),
                            "createdAt" to FieldValue.serverTimestamp(),
                            "updatedAt" to FieldValue.serverTimestamp()
                        )
                    )
                }
            }.await()
            Result.success(nextInQueue)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, sessionRef.path)
            Result.failure(e)
        }
    }

    suspend fun joinQueue(family: Family, accountId: String, gameId: String?): Result<Unit> {
        val uid = try { core.requireUserId() } catch (e: Exception) { return Result.failure(e) }
        val docRef = db.collection("families").document(family.id).collection("queue_entries").document()
        return try {
            val payload = mutableMapOf<String, Any?>(
                "memberUids" to family.memberUids,
                "accountId" to accountId,
                "gameId" to gameId?.ifBlank { null },
                "userId" to uid,
                "status" to QueueStatus.WAITING.name,
                "createdAt" to FieldValue.serverTimestamp(),
                "updatedAt" to FieldValue.serverTimestamp()
            ).filterValues { it != null }
            docRef.set(payload).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, docRef.path)
            Result.failure(e)
        }
    }

    suspend fun cancelQueueEntry(familyId: String, entryId: String): Result<Unit> {
        val docRef = db.collection("families").document(familyId).collection("queue_entries").document(entryId)
        return try {
            core.requireUserId()
            docRef.update(
                mapOf("status" to QueueStatus.CANCELLED.name, "updatedAt" to FieldValue.serverTimestamp())
            ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, docRef.path)
            Result.failure(e)
        }
    }

    suspend fun nudgeSession(family: Family, session: ActiveSession): Result<Unit> {
        val uid = try { core.requireUserId() } catch (e: Exception) { return Result.failure(e) }
        val docRef = db.collection("families").document(family.id).collection("active_sessions").document(session.id)
        return try {
            val deadline = Timestamp(
                Date(System.currentTimeMillis() + TimeUnit.MINUTES.toMillis(ConcurrencyEngine.GRACE_NUDGE_MINUTES))
            )
            docRef.update(
                mapOf(
                    "nudgedByUserId" to uid,
                    "graceDeadlineAt" to deadline,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, docRef.path)
            Result.failure(e)
        }
    }

    suspend fun confirmStillPlaying(familyId: String, session: ActiveSession): Result<Unit> {
        val docRef = db.collection("families").document(familyId).collection("active_sessions").document(session.id)
        return try {
            core.requireUserId()
            docRef.update(
                mapOf(
                    "nudgedByUserId" to null,
                    "graceDeadlineAt" to null,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, docRef.path)
            Result.failure(e)
        }
    }

    // --- Private 2FA Requests ---

    suspend fun requestTwoFactorCode(family: Family, account: SharedAccount): Result<String> {
        val uid = try { core.requireUserId() } catch (e: Exception) { return Result.failure(e) }
        val famRef = db.collection("families").document(family.id)
        val reqRef = famRef.collection("two_factor_requests").document()
        val chatRef = famRef.collection("chat_messages").document()
        val expiresAt = Timestamp(
            Date(System.currentTimeMillis() + TimeUnit.MINUTES.toMillis(ConcurrencyEngine.TWO_FACTOR_TTL_MINUTES))
        )
        return try {
            val batch = db.batch()
            batch.set(
                reqRef,
                mapOf(
                    "memberUids" to family.memberUids,
                    "accountId" to account.id,
                    "requesterId" to uid,
                    "ownerId" to account.ownerId,
                    "status" to TwoFactorStatus.PENDING.name,
                    "expiresAt" to expiresAt,
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            )
            val requester = family.memberSnapshot(uid)
            val owner = family.memberSnapshot(account.ownerId)
            batch.set(
                chatRef,
                mapOf(
                    "memberUids" to family.memberUids,
                    "senderId" to uid,
                    "category" to ChatCategory.TWO_FACTOR.name,
                    "cardType" to ChatCardType.TWO_FA_REQUEST.raw,
                    "text" to "${requester.name} solicitou código 2FA para ${account.name} (${owner.handle}).",
                    "metadata" to mapOf(
                        "twoFactorRequestId" to reqRef.id,
                        "accountId" to account.id,
                        "requesterId" to uid,
                        "ownerId" to account.ownerId
                    ),
                    "reactions" to emptyMap<String, List<String>>(),
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            )
            batch.commit().await()
            Result.success(reqRef.id)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, reqRef.path)
            Result.failure(e)
        }
    }

    suspend fun replyTwoFactorCode(familyId: String, reqId: String, code: String): Result<Unit> {
        val docRef = db.collection("families").document(familyId).collection("two_factor_requests").document(reqId)
        return try {
            core.requireUserId()
            val cleanCode = code.trim().take(16)
            if (cleanCode.isBlank()) return Result.failure(IllegalArgumentException("Informe o código 2FA."))
            val newExpiry = Timestamp(
                Date(System.currentTimeMillis() + TimeUnit.MINUTES.toMillis(ConcurrencyEngine.TWO_FACTOR_TTL_MINUTES))
            )
            docRef.update(
                mapOf(
                    "status" to TwoFactorStatus.SENT.name,
                    "code" to cleanCode,
                    "expiresAt" to newExpiry,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, docRef.path)
            Result.failure(e)
        }
    }

    // --- 2. Unified Catalog ---

    suspend fun addCatalogGame(
        family: Family,
        title: String,
        genres: List<String>,
        releaseYear: Int,
        coop: Boolean,
        maxCoopPlayers: Int,
        estimatedHours: Int,
        copies: List<GameCopy>,
        coverUrl: String? = null
    ): Result<String> {
        val uid = try { core.requireUserId() } catch (e: Exception) { return Result.failure(e) }
        val gamesCol = db.collection("families").document(family.id).collection("games")
        val docRef = gamesCol.document()
        return try {
            val cleanTitle = title.trim().take(120)
            val key = normalizeGameKey(cleanTitle)

            // If the game already exists in the catalog, merge any new copies onto it instead of creating a duplicate
            val existingSnap = runCatching {
                gamesCol
                    .whereArrayContains("memberUids", uid)
                    .whereEqualTo("gameKey", key)
                    .limit(1)
                    .get()
                    .await()
            }.getOrNull()
            val existingDoc = existingSnap?.documents?.firstOrNull()
            if (existingDoc != null) {
                val existingGame = existingDoc.toObject(CatalogGame::class.java)
                val currentCopies = existingGame?.parsedCopies().orEmpty()
                val newCopies = copies.filter { copy ->
                    copy.accountId.isNotBlank() && currentCopies.none { it.accountId == copy.accountId }
                }
                if (newCopies.isNotEmpty() && currentCopies.size + newCopies.size <= 20) {
                    val copyMaps = newCopies.map { it.toMap() }.toTypedArray()
                    val updates = mutableMapOf<String, Any>(
                        "copies" to FieldValue.arrayUnion(*copyMaps),
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                    if (existingGame?.coverUrl.isNullOrBlank() && !coverUrl.isNullOrBlank()) {
                        updates["coverUrl"] = coverUrl.trim().take(500)
                    }
                    existingDoc.reference.update(updates).await()
                }
                return Result.success(existingDoc.id)
            }

            val payload = mutableMapOf<String, Any?>(
                "memberUids" to family.memberUids,
                "gameKey" to key,
                "title" to cleanTitle,
                "genres" to genres.map { it.trim() }.filter { it.isNotBlank() }.take(10),
                "releaseYear" to releaseYear.coerceIn(1970, 2100),
                "coop" to coop,
                "maxCoopPlayers" to maxCoopPlayers.coerceIn(1, 64),
                "estimatedHours" to estimatedHours.coerceIn(0, 5000),
                "copies" to copies.take(20).map { it.toMap() },
                "coverUrl" to coverUrl?.trim()?.take(500)?.ifBlank { null },
                "createdByUid" to uid,
                "createdAt" to FieldValue.serverTimestamp(),
                "updatedAt" to FieldValue.serverTimestamp()
            ).filterValues { it != null }
            docRef.set(payload).await()
            Result.success(docRef.id)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, docRef.path)
            Result.failure(e)
        }
    }

    suspend fun linkAccountCopyToGame(
        family: Family,
        game: CatalogGame,
        account: SharedAccount
    ): Result<Unit> {
        val uid = try { core.requireUserId() } catch (e: Exception) { return Result.failure(e) }
        if (account.ownerId != uid) {
            return Result.failure(IllegalArgumentException("Você só pode vincular suas próprias contas."))
        }
        val docRef = db.collection("families").document(family.id)
            .collection("games").document(game.id)
        return try {
            val currentCopies = game.parsedCopies()
            if (currentCopies.any { it.accountId == account.id }) {
                return Result.success(Unit)
            }
            if (currentCopies.size >= 20) {
                return Result.failure(IllegalStateException("Limite de 20 cópias atingido para este jogo."))
            }
            val newCopyMap = GameCopy(
                accountId = account.id,
                platform = account.platform.trim().ifBlank { "Steam" },
                seats = 1
            ).toMap()
            docRef.update(
                mapOf(
                    "copies" to FieldValue.arrayUnion(newCopyMap),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, docRef.path)
            Result.failure(e)
        }
    }

    suspend fun deleteCatalogGame(familyId: String, gameId: String): Result<Unit> {
        val docRef = db.collection("families").document(familyId).collection("games").document(gameId)
        return try {
            core.requireUserId()
            docRef.delete().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, docRef.path)
            Result.failure(e)
        }
    }

    data class SteamImportSummary(
        val createdCount: Int,
        val linkedCopiesCount: Int
    ) {
        val totalProcessed: Int get() = createdCount + linkedCopiesCount
    }

    suspend fun importSteamGamesBatch(
        family: Family,
        gamesToImport: List<SteamOwnedGameDto>,
        existingGames: List<CatalogGame>,
        linkedAccountId: String?
    ): Result<SteamImportSummary> {
        val uid = try { core.requireUserId() } catch (e: Exception) { return Result.failure(e) }
        val gamesCol = db.collection("families").document(family.id).collection("games")
        return try {
            val cleanAccountId = linkedAccountId?.trim()?.ifBlank { null }

            // Query fresh catalog documents from Firestore to avoid stale local snapshots
            val liveGames = runCatching {
                gamesCol.whereArrayContains("memberUids", uid).get().await()
                    .documents.mapNotNull { it.toObject(CatalogGame::class.java) }
            }.getOrNull()?.takeIf { it.isNotEmpty() || existingGames.isEmpty() } ?: existingGames

            val existingByKey = mutableMapOf<String, MutableList<CatalogGame>>()
            liveGames.forEach { g ->
                val storedKey = g.gameKey.trim()
                val titleKey = normalizeGameKey(g.title)
                if (storedKey.isNotBlank()) {
                    existingByKey.getOrPut(storedKey) { mutableListOf() }.add(g)
                }
                if (titleKey.isNotBlank() && titleKey != storedKey) {
                    existingByKey.getOrPut(titleKey) { mutableListOf() }.add(g)
                }
            }

            val seenKeys = mutableSetOf<String>()
            val toCreate = mutableListOf<SteamOwnedGameDto>()
            val toLinkCopy = mutableListOf<Pair<CatalogGame, SteamOwnedGameDto>>()

            gamesToImport.forEach { game ->
                val cleanTitle = game.name.trim().take(120)
                val key = normalizeGameKey(cleanTitle)
                if (cleanTitle.isBlank() || key.isBlank() || !seenKeys.add(key)) return@forEach

                val matches = existingByKey[key].orEmpty().distinctBy { it.id }
                if (matches.isEmpty()) {
                    toCreate.add(game)
                } else if (cleanAccountId != null) {
                    matches.forEach { existing ->
                        val existingCopies = existing.parsedCopies()
                        if (existingCopies.none { it.accountId == cleanAccountId } && existingCopies.size < 20) {
                            toLinkCopy.add(existing to game)
                        }
                    }
                }
            }

            if (toCreate.isEmpty() && toLinkCopy.isEmpty()) {
                return Result.success(SteamImportSummary(createdCount = 0, linkedCopiesCount = 0))
            }

            val newCopyMap = if (cleanAccountId != null) {
                GameCopy(accountId = cleanAccountId, platform = "Steam", seats = 1).toMap()
            } else {
                null
            }
            val defaultCopiesList = if (newCopyMap != null) listOf(newCopyMap) else emptyList()

            var createdCount = 0
            toCreate.chunked(150).forEach { chunk ->
                val batch = db.batch()
                chunk.forEach { game ->
                    val cleanTitle = game.name.trim().take(120)
                    val docRef = gamesCol.document()
                    val payload = mutableMapOf<String, Any?>(
                        "memberUids" to family.memberUids,
                        "gameKey" to normalizeGameKey(cleanTitle),
                        "title" to cleanTitle,
                        "genres" to listOf("Steam"),
                        "releaseYear" to 2024,
                        "coop" to false,
                        "maxCoopPlayers" to 1,
                        "estimatedHours" to (game.playtimeForeverMinutes / 60).coerceIn(0, 5000),
                        "copies" to defaultCopiesList,
                        "coverUrl" to game.resolvedCoverUrl().trim().take(500),
                        "createdByUid" to uid,
                        "createdAt" to FieldValue.serverTimestamp(),
                        "updatedAt" to FieldValue.serverTimestamp()
                    ).filterValues { it != null }
                    batch.set(docRef, payload)
                }
                batch.commit().await()
                createdCount += chunk.size
            }

            var linkedCount = 0
            if (newCopyMap != null && toLinkCopy.isNotEmpty()) {
                toLinkCopy.chunked(150).forEach { chunk ->
                    val updatePairs = chunk.map { (existingGame, steamGame) ->
                        val updateFields = mutableMapOf<String, Any>(
                            "copies" to FieldValue.arrayUnion(newCopyMap),
                            "updatedAt" to FieldValue.serverTimestamp()
                        )
                        if (existingGame.coverUrl.isNullOrBlank()) {
                            val cover = steamGame.resolvedCoverUrl().trim().take(500)
                            if (cover.isNotBlank()) {
                                updateFields["coverUrl"] = cover
                            }
                        }
                        gamesCol.document(existingGame.id) to updateFields
                    }

                    val batchResult = runCatching {
                        val batch = db.batch()
                        updatePairs.forEach { (ref, fields) -> batch.update(ref, fields) }
                        batch.commit().await()
                    }
                    if (batchResult.isSuccess) {
                        linkedCount += updatePairs.size
                    } else {
                        // Fallback: apply updates individually so a single legacy doc never blocks the other games
                        updatePairs.forEach { (ref, fields) ->
                            val single = runCatching { ref.update(fields).await() }
                            if (single.isSuccess) linkedCount++
                        }
                    }
                }
            }

            Result.success(SteamImportSummary(createdCount = createdCount, linkedCopiesCount = linkedCount))
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, gamesCol.path)
            Result.failure(e)
        }
    }

    data class CatalogResetSummary(
        val deletedGamesCount: Int,
        val unlinkedGamesCount: Int
    ) {
        val totalAffected: Int get() = deletedGamesCount + unlinkedGamesCount
    }

    companion object {
        fun normalizePlatformBucket(raw: String): String {
            val lower = raw.trim().lowercase()
            if (lower.isEmpty()) return ""
            return when {
                lower.contains("steam") -> "steam"
                lower.contains("playstation") || lower == "psn" || lower.contains("ps4") || lower.contains("ps5") -> "playstation"
                lower.contains("xbox") -> "xbox"
                lower.contains("switch") || lower.contains("nintendo") -> "nintendo switch"
                lower.contains("streaming") -> "streaming"
                else -> lower
            }
        }

        fun matchesCatalogPlatform(rawPlatform: String, filter: String): Boolean {
            if (filter == "ALL") return true
            val normFilter = normalizePlatformBucket(filter)
            val normRaw = normalizePlatformBucket(rawPlatform)
            if (normFilter.isEmpty() || normRaw.isEmpty()) return false
            return normRaw == normFilter || normRaw.contains(normFilter) || normFilter.contains(normRaw)
        }

        fun accountMatchesPlatform(account: SharedAccount, filter: String): Boolean {
            if (filter == "ALL") return true
            if (matchesCatalogPlatform(account.platform, filter)) return true
            val normFilter = normalizePlatformBucket(filter)
            val profile = account.parsedProfile()
            return when (normFilter) {
                "steam" -> profile == AccountRuleProfile.STEAM_FAMILY
                "playstation" -> profile == AccountRuleProfile.PSN_PRIMARY_SECONDARY
                "xbox" -> profile == AccountRuleProfile.XBOX_HOME_DIRECT
                "nintendo switch" -> profile == AccountRuleProfile.SWITCH_VIRTUAL_CARD || profile == AccountRuleProfile.SWITCH_CLASSIC
                "streaming" -> profile == AccountRuleProfile.STREAMING_POOL
                else -> false
            }
        }
    }

    suspend fun resetSteamCatalogGames(
        family: Family,
        accounts: List<SharedAccount>
    ): Result<CatalogResetSummary> = resetCatalogGamesByPlatform(family, accounts, "Steam")

    /**
     * Admin-only reset of catalog games for a specific platform (or "ALL"):
     * - Games with ONLY copies of that platform are deleted.
     * - Multi-platform games are kept intact with only that platform's copies unlinked.
     * - Other platforms are never touched.
     */
    suspend fun resetCatalogGamesByPlatform(
        family: Family,
        accounts: List<SharedAccount>,
        platformFilter: String
    ): Result<CatalogResetSummary> {
        val uid = try { core.requireUserId() } catch (e: Exception) { return Result.failure(e) }
        if (family.roleFor(uid) != com.example.data.model.MemberRole.ADMIN) {
            return Result.failure(IllegalStateException("Apenas administradores podem resetar jogos por plataforma."))
        }
        val cleanFilter = platformFilter.trim()
        if (cleanFilter.isEmpty()) {
            return Result.failure(IllegalArgumentException("Selecione uma plataforma para resetar."))
        }
        val isAll = cleanFilter == "ALL"
        val isSteamFilter = !isAll && normalizePlatformBucket(cleanFilter) == "steam"
        val gamesCol = db.collection("families").document(family.id).collection("games")
        return try {
            val matchingAccountIds = accounts
                .filter { accountMatchesPlatform(it, cleanFilter) }
                .map { it.id }
                .toSet()

            fun isMatchingCopy(copy: GameCopy): Boolean =
                isAll || matchesCatalogPlatform(copy.platform, cleanFilter) || copy.accountId in matchingAccountIds

            val snap = gamesCol.whereArrayContains("memberUids", uid).get().await()
            val toDeleteIds = mutableListOf<String>()
            val toUnlink = mutableListOf<Pair<String, List<Map<String, Any>>>>()

            snap.documents.forEach { doc ->
                if (isAll) {
                    toDeleteIds.add(doc.id)
                    return@forEach
                }
                val game = doc.toObject(CatalogGame::class.java) ?: return@forEach
                val copies = game.parsedCopies()
                val matchedCopies = copies.filter(::isMatchingCopy)
                val remainingCopies = copies.filterNot(::isMatchingCopy)
                val legacySteam = isSteamFilter && (
                    (game.genres.size == 1 && game.genres.first().equals("Steam", ignoreCase = true)) ||
                        (game.coverUrl?.contains("steamstatic.com", ignoreCase = true) == true)
                    )
                val legacyPlatformGenre =
                    game.genres.size == 1 && matchesCatalogPlatform(game.genres.first(), cleanFilter)

                when {
                    remainingCopies.isNotEmpty() && matchedCopies.isNotEmpty() -> {
                        toUnlink.add(doc.id to remainingCopies.map { it.toMap() })
                    }
                    remainingCopies.isEmpty() && (
                        matchedCopies.isNotEmpty() || (copies.isEmpty() && (legacySteam || legacyPlatformGenre))
                        ) -> {
                        toDeleteIds.add(doc.id)
                    }
                }
            }

            commitCatalogResetOps(gamesCol, toDeleteIds, toUnlink)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, gamesCol.path)
            Result.failure(e)
        }
    }

    /**
     * Resets catalog games/copies linked to a specific player's shared accounts.
     * Admins can reset any player; non-admins can reset only their own copies.
     * Games that still have copies from other players are preserved with only the target player's copies removed.
     */
    suspend fun resetCatalogGamesByPlayer(
        family: Family,
        accounts: List<SharedAccount>,
        targetUid: String
    ): Result<CatalogResetSummary> {
        val uid = try { core.requireUserId() } catch (e: Exception) { return Result.failure(e) }
        val isAdmin = family.roleFor(uid) == com.example.data.model.MemberRole.ADMIN
        if (!isAdmin && targetUid != uid) {
            return Result.failure(IllegalStateException("Apenas administradores podem resetar jogos de outro jogador."))
        }
        val gamesCol = db.collection("families").document(family.id).collection("games")
        return try {
            val playerAccountIds = accounts
                .filter { it.ownerId == targetUid }
                .map { it.id }
                .toSet()

            val snap = gamesCol.whereArrayContains("memberUids", uid).get().await()
            val toDeleteIds = mutableListOf<String>()
            val toUnlink = mutableListOf<Pair<String, List<Map<String, Any>>>>()

            snap.documents.forEach { doc ->
                val game = doc.toObject(CatalogGame::class.java) ?: return@forEach
                val copies = game.parsedCopies()
                val playerCopies = copies.filter { it.accountId in playerAccountIds }
                val otherCopies = copies.filterNot { it.accountId in playerAccountIds }

                when {
                    otherCopies.isNotEmpty() && playerCopies.isNotEmpty() -> {
                        toUnlink.add(doc.id to otherCopies.map { it.toMap() })
                    }
                    otherCopies.isEmpty() && (
                        playerCopies.isNotEmpty() || (copies.isEmpty() && game.createdByUid == targetUid)
                        ) -> {
                        if (isAdmin || game.createdByUid == uid) {
                            toDeleteIds.add(doc.id)
                        } else {
                            toUnlink.add(doc.id to emptyList())
                        }
                    }
                }
            }

            commitCatalogResetOps(gamesCol, toDeleteIds, toUnlink)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, gamesCol.path)
            Result.failure(e)
        }
    }

    private suspend fun commitCatalogResetOps(
        gamesCol: com.google.firebase.firestore.CollectionReference,
        toDeleteIds: List<String>,
        toUnlink: List<Pair<String, List<Map<String, Any>>>>
    ): Result<CatalogResetSummary> {
        var deletedCount = 0
        toDeleteIds.chunked(150).forEach { chunk ->
            val batchRes = runCatching {
                val batch = db.batch()
                chunk.forEach { id -> batch.delete(gamesCol.document(id)) }
                batch.commit().await()
            }
            if (batchRes.isSuccess) {
                deletedCount += chunk.size
            } else {
                chunk.forEach { id ->
                    if (runCatching { gamesCol.document(id).delete().await() }.isSuccess) {
                        deletedCount++
                    }
                }
            }
        }

        var unlinkedCount = 0
        toUnlink.chunked(150).forEach { chunk ->
            val batchRes = runCatching {
                val batch = db.batch()
                chunk.forEach { (id, remainingCopies) ->
                    batch.update(
                        gamesCol.document(id),
                        mapOf(
                            "copies" to remainingCopies,
                            "updatedAt" to FieldValue.serverTimestamp()
                        )
                    )
                }
                batch.commit().await()
            }
            if (batchRes.isSuccess) {
                unlinkedCount += chunk.size
            } else {
                chunk.forEach { (id, remainingCopies) ->
                    val ok = runCatching {
                        gamesCol.document(id).update(
                            mapOf(
                                "copies" to remainingCopies,
                                "updatedAt" to FieldValue.serverTimestamp()
                            )
                        ).await()
                    }.isSuccess
                    if (ok) unlinkedCount++
                }
            }
        }

        return Result.success(
            CatalogResetSummary(
                deletedGamesCount = deletedCount,
                unlinkedGamesCount = unlinkedCount
            )
        )
    }

    // --- 3. Agenda (Co-op & Slot Reservations) ---

    suspend fun createScheduledEvent(
        family: Family,
        type: EventType,
        title: String,
        accountId: String?,
        gameId: String?,
        startAtMillis: Long,
        durationMinutes: Int,
        voiceChannel: String?
    ): Result<String> {
        val uid = try { core.requireUserId() } catch (e: Exception) { return Result.failure(e) }
        val famRef = db.collection("families").document(family.id)
        val eventRef = famRef.collection("scheduled_events").document()
        val chatRef = famRef.collection("chat_messages").document()
        return try {
            val cleanTitle = title.trim().take(100)
            val eventPayload = mutableMapOf<String, Any?>(
                "memberUids" to family.memberUids,
                "type" to type.name,
                "title" to cleanTitle,
                "accountId" to accountId?.ifBlank { null },
                "gameId" to gameId?.ifBlank { null },
                "startAt" to Timestamp(Date(startAtMillis)),
                "durationMinutes" to durationMinutes.coerceIn(15, 1440),
                "voiceChannel" to voiceChannel?.trim()?.take(80)?.ifBlank { null },
                "rsvps" to mapOf(uid to RsvpStatus.GOING.name),
                "createdByUid" to uid,
                "createdAt" to FieldValue.serverTimestamp(),
                "updatedAt" to FieldValue.serverTimestamp()
            ).filterValues { it != null }

            val batch = db.batch()
            batch.set(eventRef, eventPayload)
            batch.set(
                chatRef,
                mapOf(
                    "memberUids" to family.memberUids,
                    "senderId" to uid,
                    "category" to ChatCategory.EVENT.name,
                    "cardType" to ChatCardType.EVENT_CARD.raw,
                    "text" to "Novo agendamento: $cleanTitle",
                    "metadata" to mapOf("eventId" to eventRef.id),
                    "reactions" to emptyMap<String, List<String>>(),
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            )
            batch.commit().await()
            Result.success(eventRef.id)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, eventRef.path)
            Result.failure(e)
        }
    }

    suspend fun setEventRsvp(familyId: String, event: ScheduledEvent, rsvp: RsvpStatus): Result<Unit> {
        val uid = try { core.requireUserId() } catch (e: Exception) { return Result.failure(e) }
        val docRef = db.collection("families").document(familyId).collection("scheduled_events").document(event.id)
        return try {
            val updated = event.rsvps.toMutableMap()
            updated[uid] = rsvp.name
            docRef.update(
                mapOf("rsvps" to updated, "updatedAt" to FieldValue.serverTimestamp())
            ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, docRef.path)
            Result.failure(e)
        }
    }

    // --- 4. Wishlists & Atomic Crowdfunding ---

    suspend fun createWishlistFolder(
        family: Family,
        name: String,
        emoji: String,
        scope: WishlistScope,
        participantUids: List<String>
    ): Result<Unit> {
        val uid = try { core.requireUserId() } catch (e: Exception) { return Result.failure(e) }
        val docRef = db.collection("families").document(family.id).collection("wishlist_folders").document()
        return try {
            docRef.set(
                mapOf(
                    "memberUids" to family.memberUids,
                    "name" to name.trim().take(60),
                    "emoji" to emoji.trim().take(12).ifBlank { "🎯" },
                    "scope" to scope.name,
                    "participantUids" to if (scope == WishlistScope.FAMILY) family.memberUids else participantUids.ifEmpty { listOf(uid) },
                    "createdByUid" to uid,
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, docRef.path)
            Result.failure(e)
        }
    }

    suspend fun addWishlistItem(
        family: Family,
        folderId: String,
        title: String,
        platform: String,
        estimatedPriceCents: Int,
        targetPriceCents: Int,
        lowestHistoryCents: Int,
        coverUrl: String? = null
    ): Result<Unit> {
        val uid = try { core.requireUserId() } catch (e: Exception) { return Result.failure(e) }
        val docRef = db.collection("families").document(family.id).collection("wishlist_items").document()
        return try {
            val payload = mutableMapOf<String, Any?>(
                "memberUids" to family.memberUids,
                "folderId" to folderId,
                "title" to title.trim().take(120),
                "platform" to platform.trim().take(40).ifBlank { "Steam" },
                "estimatedPriceCents" to estimatedPriceCents.coerceIn(0, 10_000_000),
                "targetPriceCents" to targetPriceCents.coerceIn(0, 10_000_000),
                "lowestHistoryCents" to lowestHistoryCents.coerceIn(0, 10_000_000),
                "votes" to mapOf(uid to WishlistVote.FIRE.name),
                "status" to WishlistItemStatus.OPEN.name,
                "coverUrl" to coverUrl?.trim()?.take(500)?.ifBlank { null },
                "addedByUid" to uid,
                "createdAt" to FieldValue.serverTimestamp(),
                "updatedAt" to FieldValue.serverTimestamp()
            ).filterValues { it != null }
            docRef.set(payload).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, docRef.path)
            Result.failure(e)
        }
    }

    suspend fun toggleWishlistVote(familyId: String, item: WishlistItem, vote: WishlistVote): Result<Unit> {
        val uid = try { core.requireUserId() } catch (e: Exception) { return Result.failure(e) }
        val docRef = db.collection("families").document(familyId).collection("wishlist_items").document(item.id)
        return try {
            val updated = item.votes.toMutableMap()
            if (updated[uid] == vote.name) updated.remove(uid) else updated[uid] = vote.name
            docRef.update(mapOf("votes" to updated, "updatedAt" to FieldValue.serverTimestamp())).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, docRef.path)
            Result.failure(e)
        }
    }

    suspend fun deleteWishlistItem(familyId: String, itemId: String): Result<Unit> {
        val docRef = db.collection("families").document(familyId).collection("wishlist_items").document(itemId)
        return try {
            core.requireUserId()
            docRef.delete().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, docRef.path)
            Result.failure(e)
        }
    }

    suspend fun deleteWishlistFolder(
        family: Family,
        folderId: String,
        folderItems: List<WishlistItem>
    ): Result<Unit> {
        val uid = try { core.requireUserId() } catch (e: Exception) { return Result.failure(e) }
        val famRef = db.collection("families").document(family.id)
        val folderRef = famRef.collection("wishlist_folders").document(folderId)
        return try {
            val isAdmin = family.roleFor(uid) == MemberRole.ADMIN
            val deletable = folderItems.filter { it.folderId == folderId && (isAdmin || it.addedByUid == uid) }
            deletable.chunked(200).forEach { chunk ->
                val batch = db.batch()
                chunk.forEach { it -> batch.delete(famRef.collection("wishlist_items").document(it.id)) }
                batch.commit().await()
            }
            folderRef.delete().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, folderRef.path)
            Result.failure(e)
        }
    }

    suspend fun startCrowdfundGoal(
        family: Family,
        wishlistItem: WishlistItem,
        targetAccountId: String,
        buyerId: String,
        totalCents: Int,
        participantUids: List<String>,
        participantSharesPct: Map<String, Double>? = null
    ): Result<String> {
        val uid = try { core.requireUserId() } catch (e: Exception) { return Result.failure(e) }
        val famRef = db.collection("families").document(family.id)
        val goalRef = famRef.collection("crowdfund_goals").document()
        val itemRef = famRef.collection("wishlist_items").document(wishlistItem.id)
        val chatRef = famRef.collection("chat_messages").document()
        val participants = WishlistEngine.buildParticipants(
            participantUids = participantUids.distinct().ifEmpty { listOf(uid) },
            totalCents = totalCents.coerceAtLeast(1),
            buyerId = buyerId,
            percentagesByUid = participantSharesPct
        )

        return try {
            val batch = db.batch()
            val goalPayload = mutableMapOf<String, Any?>(
                "memberUids" to family.memberUids,
                "wishlistItemId" to wishlistItem.id,
                "gameTitle" to wishlistItem.title.take(120),
                "targetAccountId" to targetAccountId,
                "buyerId" to buyerId,
                "totalCents" to totalCents.coerceIn(1, 10_000_000),
                "participants" to participants.map { it.toMap() },
                "status" to CrowdfundStatus.OPEN.name,
                "coverUrl" to wishlistItem.coverUrl?.trim()?.take(500)?.ifBlank { null },
                "createdByUid" to uid,
                "createdAt" to FieldValue.serverTimestamp(),
                "updatedAt" to FieldValue.serverTimestamp()
            ).filterValues { it != null }
            batch.set(goalRef, goalPayload)
            batch.update(
                itemRef,
                mapOf("status" to WishlistItemStatus.CROWDFUNDING.name, "updatedAt" to FieldValue.serverTimestamp())
            )
            batch.set(
                chatRef,
                mapOf(
                    "memberUids" to family.memberUids,
                    "senderId" to uid,
                    "category" to ChatCategory.CROWDFUND.name,
                    "cardType" to ChatCardType.CROWDFUND_CARD.raw,
                    "text" to "Rateio de jogo aberto para ${wishlistItem.title}!",
                    "metadata" to mapOf("crowdfundId" to goalRef.id),
                    "reactions" to emptyMap<String, List<String>>(),
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            )
            batch.commit().await()
            Result.success(goalRef.id)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, goalRef.path)
            Result.failure(e)
        }
    }

    suspend fun startDirectGameSplit(
        family: Family,
        gameTitle: String,
        coverUrl: String?,
        targetAccountId: String,
        buyerId: String,
        totalCents: Int,
        participantUids: List<String>,
        participantSharesPct: Map<String, Double>? = null
    ): Result<String> {
        val uid = try { core.requireUserId() } catch (e: Exception) { return Result.failure(e) }
        val famRef = db.collection("families").document(family.id)
        val goalRef = famRef.collection("crowdfund_goals").document()
        val chatRef = famRef.collection("chat_messages").document()
        val cleanTitle = gameTitle.trim().take(120)
        val participants = WishlistEngine.buildParticipants(
            participantUids = participantUids.distinct().ifEmpty { listOf(uid) },
            totalCents = totalCents.coerceAtLeast(1),
            buyerId = buyerId,
            percentagesByUid = participantSharesPct
        )

        return try {
            val batch = db.batch()
            val goalPayload = mutableMapOf<String, Any?>(
                "memberUids" to family.memberUids,
                "wishlistItemId" to "direct_${goalRef.id}",
                "gameTitle" to cleanTitle,
                "targetAccountId" to targetAccountId,
                "buyerId" to buyerId,
                "totalCents" to totalCents.coerceIn(1, 10_000_000),
                "participants" to participants.map { it.toMap() },
                "status" to CrowdfundStatus.OPEN.name,
                "coverUrl" to coverUrl?.trim()?.take(500)?.ifBlank { null },
                "createdByUid" to uid,
                "createdAt" to FieldValue.serverTimestamp(),
                "updatedAt" to FieldValue.serverTimestamp()
            ).filterValues { it != null }
            batch.set(goalRef, goalPayload)
            batch.set(
                chatRef,
                mapOf(
                    "memberUids" to family.memberUids,
                    "senderId" to uid,
                    "category" to ChatCategory.CROWDFUND.name,
                    "cardType" to ChatCardType.CROWDFUND_CARD.raw,
                    "text" to "Novo rateio de jogo aberto para $cleanTitle!",
                    "metadata" to mapOf("crowdfundId" to goalRef.id),
                    "reactions" to emptyMap<String, List<String>>(),
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            )
            batch.commit().await()
            Result.success(goalRef.id)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, goalRef.path)
            Result.failure(e)
        }
    }

    suspend fun toggleCrowdfundSharePaid(familyId: String, goal: CrowdfundGoal, participantUid: String): Result<Unit> {
        val docRef = db.collection("families").document(familyId).collection("crowdfund_goals").document(goal.id)
        return try {
            core.requireUserId()
            val updated = goal.parsedParticipants().map { p ->
                if (p.userId == participantUid) p.copy(paid = !p.paid) else p
            }
            docRef.update(
                mapOf(
                    "participants" to updated.map { it.toMap() },
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, docRef.path)
            Result.failure(e)
        }
    }

    suspend fun joinCrowdfundGoal(familyId: String, goalId: String): Result<Unit> {
        val uid = try { core.requireUserId() } catch (e: Exception) { return Result.failure(e) }
        val goalRef = db.collection("families").document(familyId).collection("crowdfund_goals").document(goalId)
        return try {
            db.runTransaction { tx ->
                val snap = tx.get(goalRef)
                val fresh = snap.toObject(CrowdfundGoal::class.java)
                    ?: throw IllegalStateException("Vaquinha não encontrada.")
                if (fresh.parsedStatus() != CrowdfundStatus.OPEN) {
                    throw IllegalStateException("Esta vaquinha já foi encerrada.")
                }
                val existing = fresh.parsedParticipants()
                if (existing.any { it.userId == uid }) return@runTransaction Unit
                val next = WishlistEngine.recomputeParticipantsForJoin(
                    existing = existing,
                    totalCents = fresh.totalCents.coerceAtLeast(1),
                    buyerId = fresh.buyerId,
                    joiningUid = uid
                )
                tx.update(
                    goalRef,
                    mapOf(
                        "participants" to next.map { it.toMap() },
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                )
                Unit
            }.await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, goalRef.path)
            Result.failure(e)
        }
    }

    suspend fun leaveCrowdfundGoal(familyId: String, goalId: String): Result<Unit> {
        val uid = try { core.requireUserId() } catch (e: Exception) { return Result.failure(e) }
        val goalRef = db.collection("families").document(familyId).collection("crowdfund_goals").document(goalId)
        return try {
            db.runTransaction { tx ->
                val snap = tx.get(goalRef)
                val fresh = snap.toObject(CrowdfundGoal::class.java)
                    ?: throw IllegalStateException("Vaquinha não encontrada.")
                if (fresh.parsedStatus() != CrowdfundStatus.OPEN) {
                    throw IllegalStateException("Esta vaquinha já foi encerrada.")
                }
                val existing = fresh.parsedParticipants()
                if (existing.none { it.userId == uid }) return@runTransaction Unit
                if (existing.size <= 1) {
                    throw IllegalStateException("Você é o único participante. Exclua a vaquinha se quiser cancelar.")
                }
                val next = WishlistEngine.recomputeParticipantsForLeave(
                    existing = existing,
                    totalCents = fresh.totalCents.coerceAtLeast(1),
                    buyerId = fresh.buyerId,
                    leavingUid = uid
                )
                if (next.isEmpty()) {
                    throw IllegalStateException("Você é o único participante. Exclua a vaquinha se quiser cancelar.")
                }
                tx.update(
                    goalRef,
                    mapOf(
                        "participants" to next.map { it.toMap() },
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                )
                Unit
            }.await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, goalRef.path)
            Result.failure(e)
        }
    }

    suspend fun deleteCrowdfundGoal(familyId: String, goal: CrowdfundGoal): Result<Unit> {
        val famRef = db.collection("families").document(familyId)
        val goalRef = famRef.collection("crowdfund_goals").document(goal.id)
        val hasRealWishlistItem = goal.wishlistItemId.isNotBlank() && !goal.wishlistItemId.startsWith("direct_")
        val itemRef = if (hasRealWishlistItem) famRef.collection("wishlist_items").document(goal.wishlistItemId) else null
        return try {
            core.requireUserId()
            db.runTransaction { tx ->
                val gSnap = tx.get(goalRef)
                if (!gSnap.exists()) return@runTransaction Unit
                val isOpen = gSnap.getString("status") == CrowdfundStatus.OPEN.name
                val itemSnap = if (isOpen && itemRef != null) tx.get(itemRef) else null

                if (itemRef != null && itemSnap != null && itemSnap.exists() &&
                    itemSnap.getString("status") == WishlistItemStatus.CROWDFUNDING.name
                ) {
                    tx.update(
                        itemRef,
                        mapOf(
                            "status" to WishlistItemStatus.OPEN.name,
                            "updatedAt" to FieldValue.serverTimestamp()
                        )
                    )
                }
                tx.delete(goalRef)
                Unit
            }.await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, goalRef.path)
            Result.failure(e)
        }
    }

    /**
     * Atomically completes the crowdfund goal, marks wishlist item BOUGHT,
     * and migrates the purchased game + copy into /families/{fid}/games.
     */
    suspend fun completeCrowdfundAndMigrateAtomic(
        family: Family,
        goal: CrowdfundGoal,
        targetPlatform: String
    ): Result<String> {
        val uid = try { core.requireUserId() } catch (e: Exception) { return Result.failure(e) }
        val famRef = db.collection("families").document(family.id)
        val goalRef = famRef.collection("crowdfund_goals").document(goal.id)
        val itemRef = famRef.collection("wishlist_items").document(goal.wishlistItemId)
        val gameRef = famRef.collection("games").document()
        val chatRef = famRef.collection("chat_messages").document()

        return try {
            db.runTransaction { tx ->
                val gSnap = tx.get(goalRef)
                if (!gSnap.exists() || gSnap.getString("status") != CrowdfundStatus.OPEN.name) {
                    throw IllegalStateException("Vaquinha não está mais aberta.")
                }
                val itemSnap = tx.get(itemRef)

                val allPaidParticipants = goal.parsedParticipants().map { it.copy(paid = true).toMap() }
                tx.update(
                    goalRef,
                    mapOf(
                        "participants" to allPaidParticipants,
                        "status" to CrowdfundStatus.COMPLETED.name,
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                )
                if (itemSnap.exists()) {
                    tx.update(
                        itemRef,
                        mapOf(
                            "status" to WishlistItemStatus.BOUGHT.name,
                            "updatedAt" to FieldValue.serverTimestamp()
                        )
                    )
                }
                val gamePayload = mutableMapOf<String, Any?>(
                    "memberUids" to family.memberUids,
                    "gameKey" to normalizeGameKey(goal.gameTitle),
                    "title" to goal.gameTitle.take(120),
                    "genres" to emptyList<String>(),
                    "releaseYear" to java.util.Calendar.getInstance().get(java.util.Calendar.YEAR),
                    "coop" to false,
                    "maxCoopPlayers" to 1,
                    "estimatedHours" to 0,
                    "copies" to listOf(
                        GameCopy(
                            accountId = goal.targetAccountId,
                            platform = targetPlatform.ifBlank { "Steam" },
                            seats = 1
                        ).toMap()
                    ),
                    "coverUrl" to goal.coverUrl?.trim()?.take(500)?.ifBlank { null },
                    "createdByUid" to uid,
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                ).filterValues { it != null }
                tx.set(gameRef, gamePayload)
                tx.set(
                    chatRef,
                    mapOf(
                        "memberUids" to family.memberUids,
                        "senderId" to uid,
                        "category" to ChatCategory.CROWDFUND.name,
                        "cardType" to ChatCardType.NONE.raw,
                        "text" to "Vaquinha de ${goal.gameTitle} concluída! Jogo adicionado ao Catálogo da Família.",
                        "metadata" to mapOf("crowdfundId" to goal.id, "gameId" to gameRef.id),
                        "reactions" to emptyMap<String, List<String>>(),
                        "createdAt" to FieldValue.serverTimestamp(),
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                )
            }.await()
            Result.success(gameRef.id)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, goalRef.path)
            Result.failure(e)
        }
    }

    // --- 5. Subscriptions & Monthly Settlement ---

    suspend fun addSubscription(
        family: Family,
        name: String,
        billingCycle: BillingCycle,
        costCents: Int,
        payerId: String,
        participants: List<String>,
        participantShares: Map<String, Double> = emptyMap()
    ): Result<Unit> {
        val docRef = db.collection("families").document(family.id).collection("subscriptions").document()
        return try {
            core.requireUserId()
            val cleanParticipants = participants.distinct().ifEmpty { listOf(payerId) }
            val cleanShares = participantShares
                .filterKeys { it in cleanParticipants }
                .filterValues { it.isFinite() && it > 0.0 }
            val payload = mutableMapOf<String, Any>(
                "memberUids" to family.memberUids,
                "name" to name.trim().take(80),
                "billingCycle" to billingCycle.name,
                "costCents" to costCents.coerceIn(1, 10_000_000),
                "payerId" to payerId,
                "participants" to cleanParticipants,
                "manualLastUsedAt" to Timestamp(Date()),
                "createdAt" to FieldValue.serverTimestamp(),
                "updatedAt" to FieldValue.serverTimestamp()
            )
            if (cleanShares.isNotEmpty()) {
                payload["participantShares"] = cleanShares
            }
            docRef.set(payload).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, docRef.path)
            Result.failure(e)
        }
    }

    suspend fun markSubscriptionUsedToday(familyId: String, subId: String): Result<Unit> {
        val docRef = db.collection("families").document(familyId).collection("subscriptions").document(subId)
        return try {
            core.requireUserId()
            docRef.update(
                mapOf(
                    "manualLastUsedAt" to Timestamp(Date()),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, docRef.path)
            Result.failure(e)
        }
    }

    suspend fun recordSettlementPayment(
        family: Family,
        monthKey: String,
        fromUserId: String,
        toUserId: String,
        amountCents: Int
    ): Result<Unit> {
        val uid = try { core.requireUserId() } catch (e: Exception) { return Result.failure(e) }
        val docRef = db.collection("families").document(family.id).collection("settlement_payments").document()
        return try {
            docRef.set(
                mapOf(
                    "memberUids" to family.memberUids,
                    "monthKey" to monthKey,
                    "fromUserId" to fromUserId,
                    "toUserId" to toUserId,
                    "amountCents" to amountCents.coerceIn(1, 10_000_000),
                    "createdByUid" to uid,
                    "createdAt" to FieldValue.serverTimestamp()
                )
            ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, docRef.path)
            Result.failure(e)
        }
    }

    // --- 6. Play Logs (Manual & Steam Sync) ---

    suspend fun addPlayLog(
        family: Family,
        gameTitle: String,
        durationMinutes: Int,
        source: PlayLogSource,
        accountId: String? = null
    ): Result<Unit> {
        val uid = try { core.requireUserId() } catch (e: Exception) { return Result.failure(e) }
        val docRef = db.collection("families").document(family.id).collection("play_logs").document()
        return try {
            val cleanTitle = gameTitle.trim().take(120)
            val payload = mutableMapOf<String, Any?>(
                "memberUids" to family.memberUids,
                "userId" to uid,
                "gameKey" to normalizeGameKey(cleanTitle),
                "gameTitle" to cleanTitle,
                "accountId" to accountId?.ifBlank { null },
                "source" to source.raw,
                "durationMinutes" to durationMinutes.coerceIn(1, 50_000),
                "wasOnTime" to true,
                "playedAt" to Timestamp(Date()),
                "createdAt" to FieldValue.serverTimestamp()
            ).filterValues { it != null }
            docRef.set(payload).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, docRef.path)
            Result.failure(e)
        }
    }

    // --- 7. Hybrid Chat & Read States ---

    suspend fun sendChatMessage(family: Family, text: String): Result<Unit> {
        val uid = try { core.requireUserId() } catch (e: Exception) { return Result.failure(e) }
        val clean = text.trim().take(1000)
        if (clean.isBlank()) return Result.success(Unit)
        val docRef = db.collection("families").document(family.id).collection("chat_messages").document()
        return try {
            docRef.set(
                mapOf(
                    "memberUids" to family.memberUids,
                    "senderId" to uid,
                    "category" to ChatCategory.MESSAGE.name,
                    "cardType" to ChatCardType.NONE.raw,
                    "text" to clean,
                    "metadata" to emptyMap<String, String>(),
                    "reactions" to emptyMap<String, List<String>>(),
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, docRef.path)
            Result.failure(e)
        }
    }

    suspend fun toggleMessageReaction(familyId: String, message: ChatMessage, emoji: String): Result<Unit> {
        val uid = try { core.requireUserId() } catch (e: Exception) { return Result.failure(e) }
        val docRef = db.collection("families").document(familyId).collection("chat_messages").document(message.id)
        return try {
            val updated = message.reactions.mapValues { it.value.toMutableList() }.toMutableMap()
            val list = updated.getOrPut(emoji) { mutableListOf() }
            if (uid in list) list.remove(uid) else list.add(uid)
            if (list.isEmpty()) updated.remove(emoji)
            docRef.update(
                mapOf("reactions" to updated, "updatedAt" to FieldValue.serverTimestamp())
            ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, docRef.path)
            Result.failure(e)
        }
    }

    suspend fun markChatRead(family: Family): Result<Unit> {
        val uid = try { core.requireUserId() } catch (e: Exception) { return Result.failure(e) }
        val docRef = db.collection("families").document(family.id).collection("read_states").document(uid)
        return try {
            docRef.set(
                mapOf(
                    "memberUids" to family.memberUids,
                    "userId" to uid,
                    "lastReadChatAt" to Timestamp(Date()),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, docRef.path)
            Result.failure(e)
        }
    }
}
