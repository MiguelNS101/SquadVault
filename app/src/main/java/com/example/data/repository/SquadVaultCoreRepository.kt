package com.example.data.repository

import android.content.Context
import com.example.R
import com.example.data.model.DiscordConfig
import com.example.data.model.Family
import com.example.data.model.GameProgress
import com.example.data.model.GameStatus
import com.example.data.model.MemberRole
import com.example.data.model.PersonalWishlistFolder
import com.example.data.model.PersonalWishlistItem
import com.example.data.model.UserProfile
import com.example.data.model.normalizeGameKey
import com.example.data.remote.OperationType
import com.example.data.remote.handleFirestoreError
import com.google.firebase.Firebase
import com.google.firebase.Timestamp
import com.google.firebase.auth.auth
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.FirebaseFirestoreException
import com.google.firebase.firestore.Query
import com.google.firebase.firestore.snapshots
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.tasks.await
import java.security.SecureRandom
import java.util.Date

class SquadVaultCoreRepository(val db: FirebaseFirestore) {

    constructor(context: Context) : this(
        FirebaseFirestore.getInstance(
            context.applicationContext.getString(R.string.firestore_database_id)
        )
    )

    val auth = Firebase.auth

    fun requireUserId(): String {
        val uid = auth.currentUser?.uid
        if (uid.isNullOrBlank()) {
            throw IllegalStateException("Usuário precisa estar autenticado com Google.")
        }
        return uid
    }

    internal fun <T : Any> observeQuery(
        query: Query,
        path: String,
        clazz: Class<T>
    ): Flow<List<T>> = flow {
        val uid = requireUserId()
        emitAll(
            query.snapshots()
                .map { snap ->
                    snap.toObjects(clazz, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                }
                .catch { error ->
                    val fsError = generateSequence(error) { it.cause }
                        .filterIsInstance<FirebaseFirestoreException>()
                        .firstOrNull()
                    if (fsError == null && error is CancellationException) throw error
                    val toLog = fsError ?: (error as? Exception)
                    if (toLog != null && auth.currentUser?.uid == uid) {
                        handleFirestoreError(toLog, OperationType.LIST, path)
                    }
                    throw error
                }
        )
    }

    internal fun <T : Any> observeFamilySubcollection(
        familyId: String,
        subcollection: String,
        clazz: Class<T>
    ): Flow<List<T>> = flow {
        val uid = requireUserId()
        val path = "families/$familyId/$subcollection"
        val query = db.collection("families").document(familyId)
            .collection(subcollection)
            .whereArrayContains("memberUids", uid)
        emitAll(observeQuery(query, path, clazz))
    }

    fun observeUserProfile(): Flow<UserProfile?> = flow {
        val uid = requireUserId()
        val path = "users/$uid"
        emitAll(
            db.collection("users").document(uid)
                .snapshots()
                .map { snap ->
                    if (snap.exists()) {
                        snap.toObject(UserProfile::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                    } else null
                }
                .catch { error ->
                    val fsError = generateSequence(error) { it.cause }
                        .filterIsInstance<FirebaseFirestoreException>()
                        .firstOrNull()
                    if (fsError == null && error is CancellationException) throw error
                    val toLog = fsError ?: (error as? Exception)
                    if (toLog != null && auth.currentUser?.uid == uid) {
                        handleFirestoreError(toLog, OperationType.GET, path)
                    }
                    throw error
                }
        )
    }

    fun observeFamilies(): Flow<List<Family>> = flow {
        val uid = requireUserId()
        val query = db.collection("families").whereArrayContains("memberUids", uid)
        emitAll(observeQuery(query, "families", Family::class.java))
    }

    fun observeGlobalGameProgress(): Flow<List<GameProgress>> = flow {
        val uid = requireUserId()
        val path = "users/$uid/game_progress"
        val query = db.collection("users").document(uid).collection("game_progress")
        emitAll(observeQuery(query, path, GameProgress::class.java))
    }

    fun observePersonalWishlists(): Flow<List<PersonalWishlistFolder>> = flow {
        val uid = requireUserId()
        val path = "users/$uid/personal_wishlists"
        val query = db.collection("users").document(uid).collection("personal_wishlists")
        emitAll(observeQuery(query, path, PersonalWishlistFolder::class.java))
    }

    suspend fun ensureUserProfileExists(): Result<UserProfile> {
        val uid = try { requireUserId() } catch (e: Exception) { return Result.failure(e) }
        val path = "users/$uid"
        return try {
            val docRef = db.collection("users").document(uid)
            val snap = docRef.get().await()
            if (snap.exists()) {
                val existing = snap.toObject(UserProfile::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                if (existing != null) return Result.success(existing)
            }
            val fbUser = auth.currentUser
            val rawName = fbUser?.displayName?.trim().takeUnless { it.isNullOrBlank() } ?: "Jogador"
            val handleBase = rawName.lowercase()
                .replace(Regex("[^a-z0-9]"), "")
                .take(16)
                .ifBlank { "player" }
            val defaultColor = AVATAR_COLORS[kotlin.math.abs(uid.hashCode()) % AVATAR_COLORS.size]
            val payload = mapOf(
                "name" to rawName.take(60),
                "handle" to "@$handleBase",
                "avatarColorHex" to defaultColor,
                "pixKey" to "",
                "pixCity" to "SAO PAULO",
                "steamId" to "",
                "familyIds" to emptyList<String>(),
                "createdAt" to FieldValue.serverTimestamp(),
                "updatedAt" to FieldValue.serverTimestamp()
            )
            docRef.set(payload).await()
            Result.success(
                UserProfile(
                    id = uid,
                    name = rawName.take(60),
                    handle = "@$handleBase",
                    avatarColorHex = defaultColor,
                    pixCity = "SAO PAULO"
                )
            )
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, path)
            Result.failure(e)
        }
    }

    suspend fun registerFcmToken(rawToken: String): Result<Unit> {
        val cleanToken = rawToken.trim()
        if (cleanToken.length < 20 || cleanToken.length > 512) {
            return Result.success(Unit)
        }
        val uid = try { requireUserId() } catch (e: Exception) { return Result.failure(e) }
        val path = "users/$uid"
        return try {
            val docRef = db.collection("users").document(uid)
            val snap = docRef.get().await()
            if (!snap.exists()) {
                ensureUserProfileExists()
            }
            val refreshedSnap = if (snap.exists()) snap else docRef.get().await()
            if (!refreshedSnap.exists()) return Result.success(Unit)

            val existing = (refreshedSnap.get("fcmTokens") as? List<*>)
                ?.mapNotNull { it as? String }
                ?.map { it.trim() }
                ?.filter { it.length in 20..512 }
                .orEmpty()

            if (existing.lastOrNull() == cleanToken && existing.size <= 5) {
                return Result.success(Unit)
            }

            val updatedTokens = (existing.filterNot { it == cleanToken } + cleanToken).takeLast(5)
            docRef.update(
                mapOf(
                    "fcmTokens" to updatedTokens,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    suspend fun updateUserProfile(
        name: String,
        handle: String,
        avatarColorHex: String,
        pixKey: String,
        pixCity: String,
        steamId: String,
        currentFamilyIds: List<String>
    ): Result<Unit> {
        val uid = try { requireUserId() } catch (e: Exception) { return Result.failure(e) }
        val path = "users/$uid"
        return try {
            val cleanName = name.trim().take(60).ifBlank { "Jogador" }
            val cleanHandle = handle.trim().let { if (it.startsWith("@")) it else "@$it" }.take(40)
            val cleanColor = avatarColorHex.trim().ifBlank { "#CBA6F7" }.take(16)
            val cleanPix = pixKey.trim().take(140)
            val cleanCity = pixCity.trim().take(40).ifBlank { "SAO PAULO" }
            val cleanSteam = steamId.trim().take(64)

            db.collection("users").document(uid).update(
                mapOf(
                    "name" to cleanName,
                    "handle" to cleanHandle,
                    "avatarColorHex" to cleanColor,
                    "pixKey" to cleanPix,
                    "pixCity" to cleanCity,
                    "steamId" to cleanSteam,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()

            val snapshotMap = mapOf(
                "name" to cleanName,
                "handle" to cleanHandle,
                "avatarColorHex" to cleanColor,
                "pixKey" to cleanPix,
                "pixCity" to cleanCity,
                "steamId" to cleanSteam
            )

            // Propagate profile snapshot to all joined families
            currentFamilyIds.forEach { famId ->
                try {
                    db.collection("families").document(famId).update(
                        mapOf(
                            "memberProfiles.$uid" to snapshotMap,
                            "updatedAt" to FieldValue.serverTimestamp()
                        )
                    ).await()
                } catch (_: Exception) {
                    // Skip if user left family concurrently
                }
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    suspend fun createFamily(
        name: String,
        emoji: String,
        accentColorHex: String,
        userProfile: UserProfile
    ): Result<String> {
        val uid = try { requireUserId() } catch (e: Exception) { return Result.failure(e) }
        val cleanName = name.trim().take(60)
        if (cleanName.isBlank()) return Result.failure(IllegalArgumentException("Nome da família é obrigatório."))
        val cleanEmoji = emoji.trim().take(12).ifBlank { "🎮" }
        val cleanAccent = accentColorHex.trim().take(16).ifBlank { "#CBA6F7" }
        val inviteCode = generateInviteCode()
        val familyRef = db.collection("families").document()
        val inviteRef = db.collection("invite_codes").document(inviteCode)
        val userRef = db.collection("users").document(uid)

        return try {
            db.runTransaction { tx ->
                val userSnap = tx.get(userRef)
                val currentFamilyIds = (userSnap.get("familyIds") as? List<*>)
                    ?.filterIsInstance<String>()
                    .orEmpty()
                val updatedFamilyIds = (currentFamilyIds + familyRef.id).distinct()

                val profileSnap = mapOf(
                    "name" to userProfile.name.ifBlank { "Jogador" },
                    "handle" to userProfile.handle.ifBlank { "@jogador" },
                    "avatarColorHex" to userProfile.avatarColorHex.ifBlank { "#CBA6F7" },
                    "pixKey" to userProfile.pixKey,
                    "pixCity" to userProfile.pixCity.ifBlank { "SAO PAULO" },
                    "steamId" to userProfile.steamId
                )

                val familyPayload = mapOf(
                    "name" to cleanName,
                    "emoji" to cleanEmoji,
                    "accentColorHex" to cleanAccent,
                    "inviteCode" to inviteCode,
                    "memberUids" to listOf(uid),
                    "memberRoles" to mapOf(uid to MemberRole.ADMIN.name),
                    "memberProfiles" to mapOf(uid to profileSnap),
                    "discordConfig" to DiscordConfig().toMap(),
                    "createdByUid" to uid,
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
                val invitePayload = mapOf(
                    "familyId" to familyRef.id,
                    "familyName" to cleanName,
                    "familyEmoji" to cleanEmoji,
                    "active" to true,
                    "createdByUid" to uid,
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                )

                tx.set(inviteRef, invitePayload)
                tx.set(familyRef, familyPayload)
                if (userSnap.exists()) {
                    tx.update(
                        userRef,
                        mapOf(
                            "familyIds" to updatedFamilyIds,
                            "updatedAt" to FieldValue.serverTimestamp()
                        )
                    )
                }
            }.await()
            Result.success(familyRef.id)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, familyRef.path)
            Result.failure(e)
        }
    }

    suspend fun joinFamilyByInviteCode(
        rawCode: String,
        userProfile: UserProfile
    ): Result<String> {
        val uid = try { requireUserId() } catch (e: Exception) { return Result.failure(e) }
        val code = rawCode.trim().uppercase().replace(Regex("[^A-Z0-9_-]"), "")
        if (code.length < 4) return Result.failure(IllegalArgumentException("Código de convite inválido."))

        val inviteRef = db.collection("invite_codes").document(code)
        val userRef = db.collection("users").document(uid)

        return try {
            val joinedFamilyId = db.runTransaction { tx ->
                val inviteSnap = tx.get(inviteRef)
                if (!inviteSnap.exists() || inviteSnap.getBoolean("active") != true) {
                    throw IllegalStateException("Código de convite não encontrado ou inativo.")
                }
                val familyId = inviteSnap.getString("familyId")
                    ?: throw IllegalStateException("Convite sem família associada.")

                val familyRef = db.collection("families").document(familyId)
                val familySnap = tx.get(familyRef)
                if (!familySnap.exists()) {
                    throw IllegalStateException("Família não encontrada.")
                }

                val existingMembers = (familySnap.get("memberUids") as? List<*>)
                    ?.filterIsInstance<String>()
                    .orEmpty()
                if (uid in existingMembers) {
                    return@runTransaction familyId
                }

                val existingRoles = (familySnap.get("memberRoles") as? Map<*, *>)
                    ?.entries
                    ?.associate { it.key.toString() to it.value.toString() }
                    ?.toMutableMap()
                    ?: mutableMapOf()
                existingRoles[uid] = MemberRole.MEMBER.name

                @Suppress("UNCHECKED_CAST")
                val existingProfiles = (familySnap.get("memberProfiles") as? Map<String, Any?>)
                    ?.toMutableMap()
                    ?: mutableMapOf()
                existingProfiles[uid] = mapOf(
                    "name" to userProfile.name.ifBlank { "Jogador" },
                    "handle" to userProfile.handle.ifBlank { "@jogador" },
                    "avatarColorHex" to userProfile.avatarColorHex.ifBlank { "#CBA6F7" },
                    "pixKey" to userProfile.pixKey,
                    "pixCity" to userProfile.pixCity.ifBlank { "SAO PAULO" },
                    "steamId" to userProfile.steamId
                )

                val userSnap = tx.get(userRef)
                val currentFamilyIds = (userSnap.get("familyIds") as? List<*>)
                    ?.filterIsInstance<String>()
                    .orEmpty()

                tx.update(
                    familyRef,
                    mapOf(
                        "memberUids" to (existingMembers + uid),
                        "memberRoles" to existingRoles,
                        "memberProfiles" to existingProfiles,
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                )
                if (userSnap.exists()) {
                    tx.update(
                        userRef,
                        mapOf(
                            "familyIds" to (currentFamilyIds + familyId).distinct(),
                            "updatedAt" to FieldValue.serverTimestamp()
                        )
                    )
                }
                familyId
            }.await()
            Result.success(joinedFamilyId)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, "invite_codes/$code")
            Result.failure(e)
        }
    }

    suspend fun updateFamilySettings(
        family: Family,
        name: String,
        emoji: String,
        accentColorHex: String,
        discordConfig: DiscordConfig
    ): Result<Unit> {
        val path = "families/${family.id}"
        return try {
            requireUserId()
            val cleanName = name.trim().take(60).ifBlank { family.name }
            val cleanEmoji = emoji.trim().take(12).ifBlank { family.emoji }
            val cleanAccent = accentColorHex.trim().take(16).ifBlank { family.accentColorHex }
            db.collection("families").document(family.id).update(
                mapOf(
                    "name" to cleanName,
                    "emoji" to cleanEmoji,
                    "accentColorHex" to cleanAccent,
                    "discordConfig" to discordConfig.toMap(),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
            if (family.inviteCode.isNotBlank()) {
                try {
                    db.collection("invite_codes").document(family.inviteCode).update(
                        mapOf(
                            "familyName" to cleanName,
                            "familyEmoji" to cleanEmoji,
                            "updatedAt" to FieldValue.serverTimestamp()
                        )
                    ).await()
                } catch (_: Exception) {}
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    suspend fun regenerateInviteCode(family: Family): Result<String> {
        val uid = try { requireUserId() } catch (e: Exception) { return Result.failure(e) }
        val newCode = generateInviteCode()
        val path = "families/${family.id}"
        return try {
            db.runTransaction { tx ->
                if (family.inviteCode.isNotBlank()) {
                    val oldRef = db.collection("invite_codes").document(family.inviteCode)
                    val oldSnap = tx.get(oldRef)
                    if (oldSnap.exists()) {
                        tx.update(oldRef, mapOf("active" to false, "updatedAt" to FieldValue.serverTimestamp()))
                    }
                }
                val newRef = db.collection("invite_codes").document(newCode)
                tx.set(
                    newRef,
                    mapOf(
                        "familyId" to family.id,
                        "familyName" to family.name,
                        "familyEmoji" to family.emoji,
                        "active" to true,
                        "createdByUid" to uid,
                        "createdAt" to FieldValue.serverTimestamp(),
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                )
                tx.update(
                    db.collection("families").document(family.id),
                    mapOf("inviteCode" to newCode, "updatedAt" to FieldValue.serverTimestamp())
                )
            }.await()
            Result.success(newCode)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    suspend fun toggleMemberAdminRole(family: Family, targetUid: String): Result<Unit> {
        val path = "families/${family.id}"
        return try {
            requireUserId()
            val updatedRoles = family.memberRoles.toMutableMap()
            val current = family.roleFor(targetUid)
            updatedRoles[targetUid] = if (current == MemberRole.ADMIN) MemberRole.MEMBER.name else MemberRole.ADMIN.name
            db.collection("families").document(family.id).update(
                mapOf("memberRoles" to updatedRoles, "updatedAt" to FieldValue.serverTimestamp())
            ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    suspend fun syncSubcollectionMemberUids(family: Family) {
        val uid = auth.currentUser?.uid ?: return
        if (uid !in family.memberUids) return
        val expectedSet = family.memberUids.toSet()
        val subcollections = listOf(
            "accounts", "games", "active_sessions", "queue_entries",
            "scheduled_events", "subscriptions", "settlement_payments",
            "wishlist_folders", "wishlist_items", "crowdfund_goals",
            "play_logs", "chat_messages", "social_posts", "member_game_progress"
        )
        for (sub in subcollections) {
            try {
                val snap = db.collection("families").document(family.id)
                    .collection(sub)
                    .whereArrayContains("memberUids", uid)
                    .get()
                    .await()
                val stale = snap.documents.filter { doc ->
                    val docMembers = (doc.get("memberUids") as? List<*>)?.filterIsInstance<String>()?.toSet().orEmpty()
                    docMembers != expectedSet
                }
                if (stale.isNotEmpty()) {
                    val batch = db.batch()
                    stale.take(400).forEach { doc ->
                        val payload = if (sub == "settlement_payments" || sub == "play_logs") {
                            mapOf("memberUids" to family.memberUids)
                        } else {
                            mapOf("memberUids" to family.memberUids, "updatedAt" to FieldValue.serverTimestamp())
                        }
                        batch.update(doc.reference, payload)
                    }
                    batch.commit().await()
                }
            } catch (_: Exception) {
                // Best-effort background sync
            }
        }
    }

    suspend fun upsertGlobalGameProgress(
        title: String,
        status: GameStatus,
        rating: Int,
        review: String?,
        wantCoop: Boolean,
        existing: GameProgress?
    ): Result<Unit> {
        val uid = try { requireUserId() } catch (e: Exception) { return Result.failure(e) }
        val gameKey = existing?.gameKey?.ifBlank { normalizeGameKey(title) } ?: normalizeGameKey(title)
        val docRef = db.collection("users").document(uid).collection("game_progress").document(gameKey)
        return try {
            val beatenTs = when {
                status == GameStatus.ZERADO || status == GameStatus.PLATINADO ->
                    existing?.beatenAt ?: Timestamp(Date())
                else -> existing?.beatenAt
            }
            if (existing == null) {
                val payload = mutableMapOf<String, Any?>(
                    "gameKey" to gameKey,
                    "title" to title.trim().take(120),
                    "status" to status.name,
                    "rating" to rating.coerceIn(0, 5),
                    "review" to review?.trim()?.take(600)?.ifBlank { null },
                    "wantCoop" to wantCoop,
                    "beatenAt" to beatenTs,
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                ).filterValues { it != null }
                docRef.set(payload).await()
            } else {
                val payload = mutableMapOf<String, Any?>(
                    "title" to title.trim().take(120),
                    "status" to status.name,
                    "rating" to rating.coerceIn(0, 5),
                    "review" to (review?.trim()?.take(600) ?: ""),
                    "wantCoop" to wantCoop,
                    "beatenAt" to beatenTs,
                    "updatedAt" to FieldValue.serverTimestamp()
                ).filterValues { it != null }
                docRef.update(payload).await()
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, docRef.path)
            Result.failure(e)
        }
    }

    suspend fun createPersonalWishlistFolder(name: String, emoji: String): Result<Unit> {
        val uid = try { requireUserId() } catch (e: Exception) { return Result.failure(e) }
        val docRef = db.collection("users").document(uid).collection("personal_wishlists").document()
        return try {
            docRef.set(
                mapOf(
                    "name" to name.trim().take(60).ifBlank { "Meus Desejos" },
                    "emoji" to emoji.trim().take(12).ifBlank { "⭐" },
                    "items" to emptyList<Map<String, Any>>(),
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

    suspend fun addItemToPersonalWishlist(
        folder: PersonalWishlistFolder,
        item: PersonalWishlistItem
    ): Result<Unit> {
        val uid = try { requireUserId() } catch (e: Exception) { return Result.failure(e) }
        val docRef = db.collection("users").document(uid).collection("personal_wishlists").document(folder.id)
        return try {
            val newList = folder.parsedItems().map { it.toMap() } + item.toMap()
            docRef.update(
                mapOf(
                    "items" to newList.take(100),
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

    suspend fun deleteFamily(family: Family): Result<Unit> {
        val uid = try { requireUserId() } catch (e: Exception) { return Result.failure(e) }
        if (family.roleFor(uid) != MemberRole.ADMIN) {
            return Result.failure(IllegalStateException("Apenas administradores podem excluir a família."))
        }
        val famRef = db.collection("families").document(family.id)
        return try {
            // 1. Best-effort cleanup of family subcollections while family doc still exists for admin rules check
            val subcollections = listOf(
                "accounts", "games", "active_sessions", "queue_entries",
                "scheduled_events", "subscriptions", "settlement_payments",
                "wishlist_folders", "wishlist_items", "crowdfund_goals",
                "play_logs", "chat_messages", "social_posts", "member_game_progress"
            )
            subcollections.forEach { sub ->
                runCatching {
                    val docs = famRef.collection(sub)
                        .whereArrayContains("memberUids", uid)
                        .get()
                        .await()
                        .documents
                    docs.chunked(200).forEach { chunk ->
                        val batch = db.batch()
                        chunk.forEach { batch.delete(it.reference) }
                        batch.commit().await()
                    }
                }
            }
            runCatching {
                famRef.collection("read_states").document(uid).delete().await()
            }

            // 2. Delete active invite code while admin role can still be verified
            if (family.inviteCode.isNotBlank()) {
                runCatching {
                    db.collection("invite_codes").document(family.inviteCode).delete().await()
                }
            }

            // 3. Delete root family document
            famRef.delete().await()

            // 4. Remove familyId from current user's profile list
            runCatching {
                db.collection("users").document(uid).update(
                    mapOf(
                        "familyIds" to FieldValue.arrayRemove(family.id),
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
            }

            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, famRef.path)
            Result.failure(e)
        }
    }

    suspend fun leaveFamily(family: Family): Result<Unit> {
        val uid = try { requireUserId() } catch (e: Exception) { return Result.failure(e) }
        if (uid !in family.memberUids) {
            return Result.success(Unit)
        }
        if (family.memberUids.size <= 1) {
            return Result.failure(
                IllegalStateException("Você é o único membro desta família. Use a opção Excluir Família.")
            )
        }
        val famRef = db.collection("families").document(family.id)
        return try {
            famRef.update(
                mapOf(
                    "memberUids" to FieldValue.arrayRemove(uid),
                    "memberRoles.$uid" to FieldValue.delete(),
                    "memberProfiles.$uid" to FieldValue.delete(),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
            runCatching {
                db.collection("users").document(uid).update(
                    mapOf(
                        "familyIds" to FieldValue.arrayRemove(family.id),
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, famRef.path)
            Result.failure(e)
        }
    }

    suspend fun removeItemFromPersonalWishlist(
        folder: PersonalWishlistFolder,
        itemId: String
    ): Result<Unit> {
        val uid = try { requireUserId() } catch (e: Exception) { return Result.failure(e) }
        val docRef = db.collection("users").document(uid).collection("personal_wishlists").document(folder.id)
        return try {
            val newList = folder.parsedItems().filterNot { it.id == itemId }.map { it.toMap() }
            docRef.update(
                mapOf(
                    "items" to newList,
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

    suspend fun deletePersonalWishlistFolder(folderId: String): Result<Unit> {
        val uid = try { requireUserId() } catch (e: Exception) { return Result.failure(e) }
        val docRef = db.collection("users").document(uid).collection("personal_wishlists").document(folderId)
        return try {
            docRef.delete().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, docRef.path)
            Result.failure(e)
        }
    }

    suspend fun deleteCurrentUserAccount(families: List<Family>): Result<Unit> {
        val fbUser = auth.currentUser
            ?: return Result.failure(IllegalStateException("Usuário não autenticado."))
        val uid = fbUser.uid

        return try {
            // Verify recent auth before deleting Firestore records so we never leave partial state
            val tokenResult = fbUser.getIdToken(false).await()
            val authAgeSec = (System.currentTimeMillis() / 1000L) - tokenResult.authTimestamp
            if (authAgeSec > 270L) {
                return Result.failure(
                    IllegalStateException(
                        "Por segurança do Google, saia da conta e entre novamente agora para confirmar a exclusão definitiva."
                    )
                )
            }

            // 1. Leave shared families or delete solo families
            families.forEach { family ->
                try {
                    val famRef = db.collection("families").document(family.id)
                    if (family.memberUids.size <= 1 && family.roleFor(uid) == MemberRole.ADMIN) {
                        if (family.inviteCode.isNotBlank()) {
                            runCatching {
                                db.collection("invite_codes").document(family.inviteCode).delete().await()
                            }
                        }
                        famRef.delete().await()
                    } else if (uid in family.memberUids) {
                        famRef.update(
                            mapOf(
                                "memberUids" to FieldValue.arrayRemove(uid),
                                "memberRoles.$uid" to FieldValue.delete(),
                                "memberProfiles.$uid" to FieldValue.delete(),
                                "updatedAt" to FieldValue.serverTimestamp()
                            )
                        ).await()
                    }
                } catch (_: Exception) {
                    // Continue cleaning remaining user data
                }
            }

            // 2. Delete personal subcollections
            val userRef = db.collection("users").document(uid)
            listOf("game_progress", "personal_wishlists").forEach { sub ->
                runCatching {
                    val docs = userRef.collection(sub).get().await().documents
                    docs.chunked(200).forEach { chunk ->
                        val batch = db.batch()
                        chunk.forEach { batch.delete(it.reference) }
                        batch.commit().await()
                    }
                }
            }

            // 3. Delete root user profile document
            runCatching { userRef.delete().await() }

            // 4. Delete Firebase Auth account
            fbUser.delete().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            val msg = if (e.javaClass.simpleName.contains("RecentLogin", ignoreCase = true)) {
                "Por segurança do Google, saia da conta e entre novamente agora para confirmar a exclusão definitiva."
            } else {
                e.localizedMessage ?: "Não foi possível excluir sua conta."
            }
            Result.failure(IllegalStateException(msg, e))
        }
    }

    companion object {
        private const val INVITE_ALPHABET = "ABCDEFGHJKLMNPQRSTUVWXYZ23456789"
        private val secureRandom = SecureRandom()
        val AVATAR_COLORS = listOf("#CBA6F7", "#5EEAD4", "#7DD3FC", "#FDA4AF", "#FBBF24", "#34D399")

        fun generateInviteCode(): String {
            return buildString(8) {
                repeat(8) {
                    append(INVITE_ALPHABET[secureRandom.nextInt(INVITE_ALPHABET.length)])
                }
            }
        }
    }
}
