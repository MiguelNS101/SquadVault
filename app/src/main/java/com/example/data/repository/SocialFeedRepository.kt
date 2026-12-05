package com.example.data.repository

import com.example.data.model.CatalogGame
import com.example.data.model.Family
import com.example.data.model.GameProgress
import com.example.data.model.GameStatus
import com.example.data.model.MemberGameProgress
import com.example.data.model.SocialPost
import com.example.data.model.SocialPostComment
import com.example.data.model.SocialPostType
import com.example.data.model.memberProgressDocId
import com.example.data.model.normalizeGameKey
import com.example.data.model.socialReviewPostId
import com.example.data.remote.OperationType
import com.example.data.remote.handleFirestoreError
import com.google.firebase.firestore.FieldValue
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.tasks.await
import java.util.UUID

class SocialFeedRepository(private val core: SquadVaultCoreRepository) {

    private val db get() = core.db

    fun observeSocialPosts(familyId: String): Flow<List<SocialPost>> =
        core.observeFamilySubcollection(familyId, "social_posts", SocialPost::class.java)
            .map { list ->
                list.sortedByDescending { it.createdAt?.toDate()?.time ?: Long.MAX_VALUE }
            }

    suspend fun createTextPost(
        family: Family,
        text: String,
        gameTitle: String? = null,
        gameCoverUrl: String? = null,
        wantCoop: Boolean = false
    ): Result<Unit> {
        val uid = try { core.requireUserId() } catch (e: Exception) { return Result.failure(e) }
        val cleanText = text.trim().take(1000)
        if (cleanText.isBlank()) {
            return Result.failure(IllegalArgumentException("Escreva algo antes de publicar."))
        }
        val docRef = db.collection("families").document(family.id).collection("social_posts").document()
        val cleanGameTitle = gameTitle?.trim()?.take(120)?.takeIf { it.isNotBlank() }
        val cleanCover = gameCoverUrl?.trim()?.take(500)?.takeIf { it.isNotBlank() }
        val payload = mutableMapOf<String, Any?>(
            "memberUids" to family.memberUids,
            "authorId" to uid,
            "type" to SocialPostType.TEXT.name,
            "text" to cleanText,
            "wantCoop" to wantCoop,
            "reactions" to emptyMap<String, List<String>>(),
            "comments" to emptyList<Map<String, Any?>>(),
            "createdAt" to FieldValue.serverTimestamp(),
            "updatedAt" to FieldValue.serverTimestamp()
        )
        if (cleanGameTitle != null) {
            payload["gameKey"] = normalizeGameKey(cleanGameTitle).take(128)
            payload["gameTitle"] = cleanGameTitle
        }
        if (cleanCover != null) {
            payload["gameCoverUrl"] = cleanCover
        }
        return try {
            docRef.set(payload).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, docRef.path)
            Result.failure(e)
        }
    }

    suspend fun upsertReviewPost(
        family: Family,
        gameTitle: String,
        status: GameStatus,
        rating: Int,
        review: String?,
        wantCoop: Boolean,
        gameKeyOverride: String? = null,
        coverUrl: String? = null
    ): Result<Unit> {
        val uid = try { core.requireUserId() } catch (e: Exception) { return Result.failure(e) }
        val cleanTitle = gameTitle.trim().take(120)
        if (cleanTitle.isBlank()) {
            return Result.failure(IllegalArgumentException("Informe o nome do jogo."))
        }
        val clampedRating = rating.coerceIn(0, 5)
        val cleanReview = review?.trim()?.take(1000).orEmpty()
        if (cleanReview.isBlank() && clampedRating < 1) {
            return Result.failure(IllegalArgumentException("Adicione uma nota (1 a 5 estrelas) ou texto de review."))
        }
        val gameKey = gameKeyOverride?.trim()?.takeIf { it.isNotBlank() }?.take(128)
            ?: normalizeGameKey(cleanTitle).take(128)
        val postId = socialReviewPostId(uid, gameKey)
        val docRef = db.collection("families").document(family.id).collection("social_posts").document(postId)
        val cleanCover = coverUrl?.trim()?.take(500)?.takeIf { it.isNotBlank() }

        return try {
            val existingSnap = docRef.get().await()
            if (existingSnap.exists()) {
                val updates = mutableMapOf<String, Any?>(
                    "text" to cleanReview,
                    "gameKey" to gameKey,
                    "gameTitle" to cleanTitle,
                    "rating" to clampedRating,
                    "gameStatus" to status.name,
                    "wantCoop" to wantCoop,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
                if (cleanCover != null) {
                    updates["gameCoverUrl"] = cleanCover
                }
                docRef.update(updates).await()
            } else {
                val payload = mutableMapOf<String, Any?>(
                    "memberUids" to family.memberUids,
                    "authorId" to uid,
                    "type" to SocialPostType.REVIEW.name,
                    "text" to cleanReview,
                    "gameKey" to gameKey,
                    "gameTitle" to cleanTitle,
                    "rating" to clampedRating,
                    "gameStatus" to status.name,
                    "wantCoop" to wantCoop,
                    "reactions" to emptyMap<String, List<String>>(),
                    "comments" to emptyList<Map<String, Any?>>(),
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
                if (cleanCover != null) {
                    payload["gameCoverUrl"] = cleanCover
                }
                docRef.set(payload).await()
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, docRef.path)
            Result.failure(e)
        }
    }

    suspend fun publishExistingReviews(
        family: Family,
        progresses: List<GameProgress>,
        existingPosts: List<SocialPost>,
        catalogGames: List<CatalogGame>
    ): Result<Int> {
        val uid = try { core.requireUserId() } catch (e: Exception) { return Result.failure(e) }
        val publishedIds = existingPosts.map { it.id }.toSet()
        val coverByKey = catalogGames.associate { normalizeGameKey(it.title) to it.coverUrl }

        val unpublished = progresses.filter { gp ->
            val hasContent = gp.rating > 0 || !gp.review.isNullOrBlank()
            val key = gp.gameKey.ifBlank { normalizeGameKey(gp.title) }
            val expectedId = socialReviewPostId(uid, key)
            hasContent && expectedId !in publishedIds
        }
        var count = 0
        for (gp in unpublished) {
            val key = gp.gameKey.ifBlank { normalizeGameKey(gp.title) }
            val cover = coverByKey[key] ?: coverByKey[normalizeGameKey(gp.title)]
            val res = upsertReviewPost(
                family = family,
                gameTitle = gp.title,
                status = gp.parsedStatus(),
                rating = gp.rating,
                review = gp.review,
                wantCoop = gp.wantCoop,
                gameKeyOverride = key,
                coverUrl = cover
            )
            if (res.isSuccess) count++
        }
        return Result.success(count)
    }

    suspend fun toggleReaction(familyId: String, post: SocialPost, emoji: String): Result<Unit> {
        val uid = try { core.requireUserId() } catch (e: Exception) { return Result.failure(e) }
        val docRef = db.collection("families").document(familyId).collection("social_posts").document(post.id)
        return try {
            val updated = post.reactions.mapValues { it.value.toMutableList() }.toMutableMap()
            val list = updated.getOrPut(emoji) { mutableListOf() }
            if (uid in list) list.remove(uid) else list.add(uid)
            if (list.isEmpty()) updated.remove(emoji)
            docRef.update(
                mapOf(
                    "reactions" to updated,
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

    suspend fun addComment(familyId: String, post: SocialPost, text: String): Result<Unit> {
        val uid = try { core.requireUserId() } catch (e: Exception) { return Result.failure(e) }
        val clean = text.trim().take(400)
        if (clean.isBlank()) return Result.success(Unit)
        val current = post.parsedComments()
        if (current.size >= 50) {
            return Result.failure(IllegalStateException("Limite de 50 comentários por post atingido."))
        }
        val docRef = db.collection("families").document(familyId).collection("social_posts").document(post.id)
        val newComment = SocialPostComment(
            id = UUID.randomUUID().toString().take(10),
            authorId = uid,
            text = clean,
            createdAtMillis = System.currentTimeMillis()
        )
        val updatedList = (current + newComment).map { it.toMap() }
        return try {
            docRef.update(
                mapOf(
                    "comments" to updatedList,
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

    suspend fun deleteComment(familyId: String, post: SocialPost, commentId: String, isAdmin: Boolean): Result<Unit> {
        val uid = try { core.requireUserId() } catch (e: Exception) { return Result.failure(e) }
        val current = post.parsedComments()
        val target = current.firstOrNull { it.id == commentId } ?: return Result.success(Unit)
        if (target.authorId != uid && post.authorId != uid && !isAdmin) {
            return Result.failure(IllegalStateException("Sem permissão para excluir este comentário."))
        }
        val docRef = db.collection("families").document(familyId).collection("social_posts").document(post.id)
        val updatedList = current.filterNot { it.id == commentId }.map { it.toMap() }
        return try {
            docRef.update(
                mapOf(
                    "comments" to updatedList,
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

    suspend fun deletePost(familyId: String, postId: String): Result<Unit> {
        val docRef = db.collection("families").document(familyId).collection("social_posts").document(postId)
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

    // --- Family-Shared Member Game Progress (Jogando / Zerado / Platinado) ---

    fun observeMemberGameProgress(familyId: String): Flow<List<MemberGameProgress>> =
        core.observeFamilySubcollection(familyId, "member_game_progress", MemberGameProgress::class.java)

    suspend fun upsertMemberGameProgress(
        family: Family,
        gameKey: String,
        title: String,
        status: GameStatus,
        rating: Int,
        wantCoop: Boolean
    ): Result<Unit> {
        val uid = try { core.requireUserId() } catch (e: Exception) { return Result.failure(e) }
        val cleanTitle = title.trim().take(120)
        if (cleanTitle.isBlank()) return Result.success(Unit)
        val safeKey = gameKey.trim().ifBlank { normalizeGameKey(cleanTitle) }.take(128)
        val docId = memberProgressDocId(uid, safeKey)
        val docRef = db.collection("families").document(family.id)
            .collection("member_game_progress").document(docId)
        val clampedRating = rating.coerceIn(0, 5)
        return try {
            val snap = docRef.get().await()
            if (snap.exists()) {
                docRef.update(
                    mapOf(
                        "title" to cleanTitle,
                        "status" to status.name,
                        "rating" to clampedRating,
                        "wantCoop" to wantCoop,
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
            } else {
                docRef.set(
                    mapOf(
                        "memberUids" to family.memberUids,
                        "userId" to uid,
                        "gameKey" to safeKey,
                        "title" to cleanTitle,
                        "status" to status.name,
                        "rating" to clampedRating,
                        "wantCoop" to wantCoop,
                        "createdAt" to FieldValue.serverTimestamp(),
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, docRef.path)
            Result.failure(e)
        }
    }

    suspend fun syncMyProgressToFamily(
        family: Family,
        myGlobalProgress: List<GameProgress>,
        existingFamilyProgress: List<MemberGameProgress>
    ) {
        val uid = try { core.requireUserId() } catch (_: Exception) { return }
        if (uid !in family.memberUids) return
        val existingByKey = existingFamilyProgress
            .filter { it.userId == uid }
            .associateBy { it.gameKey }
        val toSync = myGlobalProgress.filter { gp ->
            val key = gp.gameKey.ifBlank { normalizeGameKey(gp.title) }
            val existing = existingByKey[key]
            val meaningful = gp.parsedStatus() != GameStatus.BACKLOG || gp.rating > 0 || gp.wantCoop
            meaningful && (existing == null || existing.status != gp.status || existing.rating != gp.rating || existing.wantCoop != gp.wantCoop)
        }.take(40)
        for (gp in toSync) {
            val key = gp.gameKey.ifBlank { normalizeGameKey(gp.title) }
            runCatching {
                upsertMemberGameProgress(
                    family = family,
                    gameKey = key,
                    title = gp.title,
                    status = gp.parsedStatus(),
                    rating = gp.rating,
                    wantCoop = gp.wantCoop
                )
            }
        }
    }
}
