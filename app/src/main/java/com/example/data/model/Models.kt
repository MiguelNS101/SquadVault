package com.example.data.model

import androidx.annotation.Keep
import com.google.firebase.Timestamp
import com.google.firebase.firestore.DocumentId
import com.google.firebase.firestore.IgnoreExtraProperties
import com.google.firebase.firestore.ServerTimestamp
import java.text.Normalizer

fun normalizeGameKey(title: String): String {
    val normalized = Normalizer.normalize(title.trim().lowercase(), Normalizer.Form.NFD)
        .replace(Regex("\\p{InCombiningDiacriticalMarks}+"), "")
        .replace(Regex("[^a-z0-9]+"), "_")
        .trim('_')
    return normalized.ifBlank { "game_${title.hashCode().toUInt()}" }.take(120)
}

/**
 * Canonical cross-platform merge key used to unify duplicate catalog entries
 * regardless of spacing, hyphens, trademark symbols, or platform.
 * Example: "Stardew Valley", "StardewValley", and "Stardew-Valley™" -> "stardewvalley".
 * Keeps numbered sequels distinct: "Overwatch" -> "overwatch", "Overwatch 2" -> "overwatch2".
 */
fun canonicalCatalogMergeKey(raw: String): String {
    val stripped = raw
        .replace(Regex("[™®©]"), "")
        .trim()
    val base = normalizeGameKey(stripped)
    val compact = base.replace("_", "")
    return compact.ifBlank { base }
}

inline fun <reified T : Enum<T>> safeEnum(raw: String?, default: T): T {
    if (raw.isNullOrBlank()) return default
    return enumValues<T>().firstOrNull { it.name.equals(raw, ignoreCase = true) } ?: default
}

enum class MemberRole { ADMIN, MEMBER }

enum class AccountRuleProfile(
    val displayName: String,
    val shortLabel: String,
    val description: String,
    val defaultMaxOnline: Int,
    val defaultOfflineBypass: Boolean
) {
    STEAM_FAMILY(
        displayName = "Steam Family",
        shortLabel = "Steam",
        description = "Por cópia do jogo + bypass offline",
        defaultMaxOnline = 1,
        defaultOfflineBypass = true
    ),
    PSN_PRIMARY_SECONDARY(
        displayName = "PSN Primária/Secundária",
        shortLabel = "PSN",
        description = "Console principal livre + 1 slot secundário",
        defaultMaxOnline = 1,
        defaultOfflineBypass = false
    ),
    XBOX_HOME_DIRECT(
        displayName = "Xbox Home + Direto",
        shortLabel = "Xbox",
        description = "Xbox Principal livre + 1 login direto",
        defaultMaxOnline = 1,
        defaultOfflineBypass = false
    ),
    SWITCH_VIRTUAL_CARD(
        displayName = "Switch Cartão Virtual",
        shortLabel = "Switch 14d",
        description = "Empréstimo de 14 dias por console",
        defaultMaxOnline = 1,
        defaultOfflineBypass = false
    ),
    SWITCH_CLASSIC(
        displayName = "Switch Clássico",
        shortLabel = "Switch",
        description = "1 slot online + modo avião",
        defaultMaxOnline = 1,
        defaultOfflineBypass = true
    ),
    STREAMING_POOL(
        displayName = "Pool de Streaming",
        shortLabel = "Streaming",
        description = "Pool simultâneo de N telas",
        defaultMaxOnline = 2,
        defaultOfflineBypass = false
    )
}

enum class GameStatus(val label: String) {
    JOGANDO("Jogando"),
    ZERADO("Zerado"),
    PLATINADO("Platinado"),
    BACKLOG("Backlog"),
    DROPADO("Dropado")
}

enum class QueueStatus(val label: String) {
    WAITING("Na fila"),
    OFFERED("Oferta ativa"),
    ACCEPTED("Aceita"),
    CANCELLED("Cancelada"),
    EXPIRED("Expirada")
}

enum class TwoFactorStatus(val label: String) {
    PENDING("Aguardando dono"),
    SENT("Código enviado"),
    EXPIRED("Expirado"),
    CANCELLED("Cancelado")
}

enum class EventType(val label: String) {
    COOP_SESSION("Jogatina Co-op"),
    SLOT_RESERVATION("Reserva de Slot")
}

enum class RsvpStatus(val label: String) {
    GOING("Vou"),
    MAYBE("Talvez"),
    DECLINED("Não vou")
}

enum class BillingCycle(val label: String) {
    MONTHLY("Mensal"),
    ANNUAL("Anual (÷12)")
}

enum class WishlistScope(val label: String) {
    FAMILY("Família"),
    SHARED("Subgrupo")
}

enum class WishlistVote(val emoji: String, val weight: Int) {
    FIRE("🔥", 3),
    UP("👍", 2),
    EYES("👀", 1)
}

enum class WishlistItemStatus(val label: String) {
    OPEN("Aberta"),
    CROWDFUNDING("Em Vaquinha"),
    BOUGHT("Comprado")
}

enum class CrowdfundStatus(val label: String) {
    OPEN("Aberta"),
    COMPLETED("Concluída"),
    CANCELLED("Cancelada")
}

enum class PlayLogSource(val raw: String, val label: String) {
    SESSION_TIMER("session_timer", "Sessão"),
    STEAM_SYNC("steam_sync", "Steam"),
    MANUAL("manual", "Manual")
}

enum class ChatCategory(val label: String) {
    MESSAGE("Mensagens"),
    SESSION("Sessões/Fila"),
    EVENT("Eventos"),
    CROWDFUND("Vaquinhas"),
    TWO_FACTOR("2FA"),
    SYSTEM("Sistema")
}

enum class ChatCardType(val raw: String) {
    NONE("NONE"),
    TWO_FA_REQUEST("2fa_request"),
    EVENT_CARD("event_card"),
    CROWDFUND_CARD("crowdfund_card"),
    QUEUE_OFFER("queue_offer");

    companion object {
        fun fromRaw(raw: String?): ChatCardType =
            entries.firstOrNull { it.raw == raw } ?: NONE
    }
}

enum class DiscordTrigger(val key: String, val label: String) {
    CHECK_IN_OUT("checkInOut", "Check-in / Check-out de contas"),
    QUEUE_OFFER("queueOffer", "Oferta de vaga na fila FIFO"),
    NEW_EVENT("newEvent", "Nova jogatina ou reserva na agenda"),
    NEW_CROWDFUND("newCrowdfund", "Nova vaquinha aberta"),
    CROWDFUND_DONE("crowdfundDone", "Vaquinha concluída & migrada"),
    TWO_FA_REQUEST("twoFaRequest", "Pedido de 2FA (sem expor código)"),
    NEW_GAME("newGame", "Novo jogo adicionado ao catálogo")
}

@Keep
@IgnoreExtraProperties
data class UserProfile(
    @DocumentId val id: String = "",
    val name: String = "",
    val handle: String = "",
    val avatarColorHex: String = "#CBA6F7",
    val pixKey: String = "",
    val pixCity: String = "SAO PAULO",
    val steamId: String = "",
    val familyIds: List<String> = emptyList(),
    val fcmTokens: List<String> = emptyList(),
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class MemberProfileSnapshot(
    val uid: String = "",
    val name: String = "",
    val handle: String = "",
    val avatarColorHex: String = "#CBA6F7",
    val pixKey: String = "",
    val pixCity: String = "SAO PAULO",
    val steamId: String = ""
)

@Keep
@IgnoreExtraProperties
data class DiscordConfig(
    val webhookUrl: String = "",
    val enabled: Boolean = false,
    val checkInOut: Boolean = true,
    val queueOffer: Boolean = true,
    val newEvent: Boolean = true,
    val newCrowdfund: Boolean = true,
    val crowdfundDone: Boolean = true,
    val twoFaRequest: Boolean = true,
    val newGame: Boolean = true
) {
    fun isTriggerEnabled(trigger: DiscordTrigger): Boolean {
        if (!enabled || webhookUrl.isBlank()) return false
        return when (trigger) {
            DiscordTrigger.CHECK_IN_OUT -> checkInOut
            DiscordTrigger.QUEUE_OFFER -> queueOffer
            DiscordTrigger.NEW_EVENT -> newEvent
            DiscordTrigger.NEW_CROWDFUND -> newCrowdfund
            DiscordTrigger.CROWDFUND_DONE -> crowdfundDone
            DiscordTrigger.TWO_FA_REQUEST -> twoFaRequest
            DiscordTrigger.NEW_GAME -> newGame
        }
    }

    fun toMap(): Map<String, Any> = mapOf(
        "webhookUrl" to webhookUrl,
        "enabled" to enabled,
        "checkInOut" to checkInOut,
        "queueOffer" to queueOffer,
        "newEvent" to newEvent,
        "newCrowdfund" to newCrowdfund,
        "crowdfundDone" to crowdfundDone,
        "twoFaRequest" to twoFaRequest,
        "newGame" to newGame
    )

    companion object {
        fun fromMap(map: Map<String, Any?>?): DiscordConfig {
            if (map == null) return DiscordConfig()
            return DiscordConfig(
                webhookUrl = map["webhookUrl"] as? String ?: "",
                enabled = map["enabled"] as? Boolean ?: false,
                checkInOut = map["checkInOut"] as? Boolean ?: true,
                queueOffer = map["queueOffer"] as? Boolean ?: true,
                newEvent = map["newEvent"] as? Boolean ?: true,
                newCrowdfund = map["newCrowdfund"] as? Boolean ?: true,
                crowdfundDone = map["crowdfundDone"] as? Boolean ?: true,
                twoFaRequest = map["twoFaRequest"] as? Boolean ?: true,
                newGame = map["newGame"] as? Boolean ?: true
            )
        }
    }
}

@Keep
@IgnoreExtraProperties
data class Family(
    @DocumentId val id: String = "",
    val name: String = "",
    val emoji: String = "🎮",
    val accentColorHex: String = "#CBA6F7",
    val inviteCode: String = "",
    val memberUids: List<String> = emptyList(),
    val memberRoles: Map<String, String> = emptyMap(),
    val memberProfiles: Map<String, Map<String, Any?>> = emptyMap(),
    val discordConfig: Map<String, Any?> = emptyMap(),
    val createdByUid: String = "",
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
) {
    fun parsedDiscordConfig(): DiscordConfig = DiscordConfig.fromMap(discordConfig)

    fun roleFor(uid: String): MemberRole = safeEnum(memberRoles[uid], MemberRole.MEMBER)

    fun memberSnapshot(uid: String): MemberProfileSnapshot {
        val raw = memberProfiles[uid]
        return MemberProfileSnapshot(
            uid = uid,
            name = (raw?.get("name") as? String)?.ifBlank { "Jogador" } ?: "Jogador",
            handle = (raw?.get("handle") as? String)?.ifBlank { "@jogador" } ?: "@jogador",
            avatarColorHex = (raw?.get("avatarColorHex") as? String)?.ifBlank { "#CBA6F7" } ?: "#CBA6F7",
            pixKey = raw?.get("pixKey") as? String ?: "",
            pixCity = (raw?.get("pixCity") as? String)?.ifBlank { "SAO PAULO" } ?: "SAO PAULO",
            steamId = raw?.get("steamId") as? String ?: ""
        )
    }

    fun allMembers(): List<MemberProfileSnapshot> = memberUids.map { memberSnapshot(it) }
}

@Keep
@IgnoreExtraProperties
data class SharedAccount(
    @DocumentId val id: String = "",
    val memberUids: List<String> = emptyList(),
    val name: String = "",
    val platform: String = "Steam",
    val ruleProfile: String = AccountRuleProfile.STEAM_FAMILY.name,
    val ownerId: String = "",
    val maxOnlineSlots: Int = 1,
    val allowOfflineBypass: Boolean = true,
    val primaryConsoleHolderId: String? = null,
    val ownershipType: String = "SHARED",
    val rulesNote: String? = null,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
) {
    fun parsedProfile(): AccountRuleProfile = safeEnum(ruleProfile, AccountRuleProfile.STEAM_FAMILY)
}

@Keep
@IgnoreExtraProperties
data class GameCopy(
    val accountId: String = "",
    val platform: String = "Steam",
    val seats: Int = 1
) {
    fun toMap(): Map<String, Any> = mapOf(
        "accountId" to accountId,
        "platform" to platform,
        "seats" to seats
    )

    companion object {
        fun fromMap(map: Map<String, Any?>): GameCopy = GameCopy(
            accountId = map["accountId"] as? String ?: "",
            platform = map["platform"] as? String ?: "Steam",
            seats = (map["seats"] as? Number)?.toInt()?.coerceAtLeast(1) ?: 1
        )
    }
}

@Keep
@IgnoreExtraProperties
data class CatalogGame(
    @DocumentId val id: String = "",
    val memberUids: List<String> = emptyList(),
    val gameKey: String = "",
    val title: String = "",
    val genres: List<String> = emptyList(),
    val releaseYear: Int = 2025,
    val coop: Boolean = false,
    val maxCoopPlayers: Int = 1,
    val estimatedHours: Int = 0,
    val copies: List<Map<String, Any?>> = emptyList(),
    val coverUrl: String? = null,
    val createdByUid: String = "",
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
) {
    fun parsedCopies(): List<GameCopy> = copies.map { GameCopy.fromMap(it) }
}

fun mergeUniqueGameCopies(copies: List<GameCopy>): List<GameCopy> {
    val byAccount = LinkedHashMap<String, GameCopy>()
    for (copy in copies) {
        val accId = copy.accountId.trim()
        if (accId.isEmpty()) continue
        val cleanPlatform = copy.platform.trim().ifBlank { "Steam" }
        val cleanSeats = copy.seats.coerceAtLeast(1)
        val existing = byAccount[accId]
        if (existing == null) {
            byAccount[accId] = GameCopy(accountId = accId, platform = cleanPlatform, seats = cleanSeats)
        } else {
            byAccount[accId] = existing.copy(
                platform = existing.platform.ifBlank { cleanPlatform },
                seats = maxOf(existing.seats, cleanSeats)
            )
        }
        if (byAccount.size >= 20) break
    }
    return byAccount.values.toList()
}

fun mergeCatalogGenres(genreLists: List<List<String>>): List<String> {
    val seen = LinkedHashSet<String>()
    val all = mutableListOf<String>()
    for (list in genreLists) {
        for (raw in list) {
            val clean = raw.trim()
            if (clean.isNotEmpty() && seen.add(clean.lowercase())) {
                all.add(clean)
            }
        }
    }
    val nonGeneric = all.filterNot { it.equals("Steam", ignoreCase = true) }
    return (if (nonGeneric.isNotEmpty()) nonGeneric else all).take(10)
}

/**
 * Consolidates duplicate CatalogGame documents (including copies across different platforms)
 * into a single unified entry per game with all unique copies preserved.
 */
fun consolidateCatalogGames(games: List<CatalogGame>): List<CatalogGame> {
    if (games.isEmpty()) return emptyList()
    val groups = LinkedHashMap<String, MutableList<CatalogGame>>()
    for (game in games) {
        val key = canonicalCatalogMergeKey(game.title.ifBlank { game.gameKey })
        groups.getOrPut(key) { mutableListOf() }.add(game)
    }
    return groups.values.map { group ->
        val primary = group.minWith(
            compareByDescending<CatalogGame> { it.id == normalizeGameKey(it.title.ifBlank { it.gameKey }) }
                .thenByDescending { mergeUniqueGameCopies(it.parsedCopies()).size }
                .thenByDescending { !it.coverUrl.isNullOrBlank() }
                .thenBy { it.createdAt?.toDate()?.time ?: Long.MAX_VALUE }
                .thenBy { it.id }
        )
        val mergedCopies = mergeUniqueGameCopies(group.flatMap { it.parsedCopies() })
        if (group.size == 1 && mergedCopies.size == primary.parsedCopies().size) {
            primary
        } else {
            val bestCover = primary.coverUrl?.takeIf { it.isNotBlank() }
                ?: group.firstNotNullOfOrNull { it.coverUrl?.takeIf { url -> url.isNotBlank() } }
            val mergedGenres = mergeCatalogGenres(group.map { it.genres })
            val mergedCoop = group.any { it.coop }
            val mergedMaxCoop = group.maxOf { it.maxCoopPlayers }.coerceAtLeast(1)
            val mergedHours = group.maxOf { it.estimatedHours }.coerceAtLeast(0)
            val bestYear = group
                .firstOrNull { g -> g.releaseYear in 1970..2100 && g.genres.any { !it.equals("Steam", ignoreCase = true) } }
                ?.releaseYear
                ?: primary.releaseYear
            primary.copy(
                title = primary.title.ifBlank { group.firstNotNullOfOrNull { it.title.takeIf(String::isNotBlank) } ?: primary.gameKey },
                gameKey = primary.gameKey.ifBlank { normalizeGameKey(primary.title) },
                genres = mergedGenres,
                releaseYear = bestYear,
                coop = mergedCoop,
                maxCoopPlayers = mergedMaxCoop,
                estimatedHours = mergedHours,
                copies = mergedCopies.map { it.toMap() },
                coverUrl = bestCover
            )
        }
    }
}

fun countCatalogDuplicates(games: List<CatalogGame>): Int {
    if (games.isEmpty()) return 0
    val uniqueGroups = games.map { canonicalCatalogMergeKey(it.title.ifBlank { it.gameKey }) }.toSet().size
    val duplicateDocs = (games.size - uniqueGroups).coerceAtLeast(0)
    if (duplicateDocs > 0) return duplicateDocs
    return games.count { g ->
        val raw = g.parsedCopies()
        raw.size != mergeUniqueGameCopies(raw).size
    }
}

@Keep
@IgnoreExtraProperties
data class GameProgress(
    @DocumentId val id: String = "",
    val gameKey: String = "",
    val title: String = "",
    val status: String = GameStatus.BACKLOG.name,
    val rating: Int = 0,
    val review: String? = null,
    val wantCoop: Boolean = false,
    val beatenAt: Timestamp? = null,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
) {
    fun parsedStatus(): GameStatus = safeEnum(status, GameStatus.BACKLOG)
}

@Keep
@IgnoreExtraProperties
data class ActiveSession(
    @DocumentId val id: String = "",
    val memberUids: List<String> = emptyList(),
    val accountId: String = "",
    val gameId: String? = null,
    val gameTitle: String? = null,
    val userId: String = "",
    val startedAt: Timestamp? = null,
    val estimatedEndAt: Timestamp? = null,
    val offlineMode: Boolean = false,
    val loanExpiresAt: Timestamp? = null,
    val status: String = "ACTIVE",
    val nudgedByUserId: String? = null,
    val graceDeadlineAt: Timestamp? = null,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class QueueEntry(
    @DocumentId val id: String = "",
    val memberUids: List<String> = emptyList(),
    val accountId: String = "",
    val gameId: String? = null,
    val userId: String = "",
    val status: String = QueueStatus.WAITING.name,
    val offerExpiresAt: Timestamp? = null,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
) {
    fun parsedStatus(): QueueStatus = safeEnum(status, QueueStatus.WAITING)
}

@Keep
@IgnoreExtraProperties
data class TwoFactorRequest(
    @DocumentId val id: String = "",
    val memberUids: List<String> = emptyList(),
    val accountId: String = "",
    val requesterId: String = "",
    val ownerId: String = "",
    val status: String = TwoFactorStatus.PENDING.name,
    val code: String? = null,
    val expiresAt: Timestamp? = null,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
) {
    fun parsedStatus(): TwoFactorStatus = safeEnum(status, TwoFactorStatus.PENDING)
}

@Keep
@IgnoreExtraProperties
data class ScheduledEvent(
    @DocumentId val id: String = "",
    val memberUids: List<String> = emptyList(),
    val type: String = EventType.COOP_SESSION.name,
    val title: String = "",
    val accountId: String? = null,
    val gameId: String? = null,
    val startAt: Timestamp? = null,
    val durationMinutes: Int = 90,
    val voiceChannel: String? = null,
    val rsvps: Map<String, String> = emptyMap(),
    val createdByUid: String = "",
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
) {
    fun parsedType(): EventType = safeEnum(type, EventType.COOP_SESSION)
    fun rsvpFor(uid: String): RsvpStatus? = rsvps[uid]?.let { safeEnum(it, RsvpStatus.MAYBE) }
}

@Keep
@IgnoreExtraProperties
data class Subscription(
    @DocumentId val id: String = "",
    val memberUids: List<String> = emptyList(),
    val name: String = "",
    val billingCycle: String = BillingCycle.MONTHLY.name,
    val costCents: Int = 0,
    val payerId: String = "",
    val participants: List<String> = emptyList(),
    val participantShares: Map<String, Double> = emptyMap(),
    val manualLastUsedAt: Timestamp? = null,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
) {
    fun parsedCycle(): BillingCycle = safeEnum(billingCycle, BillingCycle.MONTHLY)
    fun hasCustomShares(): Boolean = participantShares.values.any { it > 0.0 }
}

@Keep
@IgnoreExtraProperties
data class SettlementPayment(
    @DocumentId val id: String = "",
    val memberUids: List<String> = emptyList(),
    val monthKey: String = "",
    val fromUserId: String = "",
    val toUserId: String = "",
    val amountCents: Int = 0,
    val createdByUid: String = "",
    @ServerTimestamp val createdAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class PersonalWishlistItem(
    val id: String = "",
    val title: String = "",
    val platform: String = "Steam",
    val estimatedPriceCents: Int = 0,
    val targetPriceCents: Int = 0,
    val lowestHistoryCents: Int = 0,
    val coverUrl: String? = null
) {
    fun toMap(): Map<String, Any> = buildMap {
        put("id", id)
        put("title", title)
        put("platform", platform)
        put("estimatedPriceCents", estimatedPriceCents)
        put("targetPriceCents", targetPriceCents)
        put("lowestHistoryCents", lowestHistoryCents)
        if (!coverUrl.isNullOrBlank()) put("coverUrl", coverUrl)
    }

    companion object {
        fun fromMap(map: Map<String, Any?>): PersonalWishlistItem = PersonalWishlistItem(
            id = map["id"] as? String ?: "",
            title = map["title"] as? String ?: "",
            platform = map["platform"] as? String ?: "Steam",
            estimatedPriceCents = (map["estimatedPriceCents"] as? Number)?.toInt() ?: 0,
            targetPriceCents = (map["targetPriceCents"] as? Number)?.toInt() ?: 0,
            lowestHistoryCents = (map["lowestHistoryCents"] as? Number)?.toInt() ?: 0,
            coverUrl = map["coverUrl"] as? String
        )
    }
}

@Keep
@IgnoreExtraProperties
data class PersonalWishlistFolder(
    @DocumentId val id: String = "",
    val name: String = "",
    val emoji: String = "⭐",
    val items: List<Map<String, Any?>> = emptyList(),
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
) {
    fun parsedItems(): List<PersonalWishlistItem> = items.map { PersonalWishlistItem.fromMap(it) }
}

@Keep
@IgnoreExtraProperties
data class WishlistFolder(
    @DocumentId val id: String = "",
    val memberUids: List<String> = emptyList(),
    val name: String = "",
    val emoji: String = "🎯",
    val scope: String = WishlistScope.FAMILY.name,
    val participantUids: List<String> = emptyList(),
    val createdByUid: String = "",
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
) {
    fun parsedScope(): WishlistScope = safeEnum(scope, WishlistScope.FAMILY)
}

@Keep
@IgnoreExtraProperties
data class WishlistItem(
    @DocumentId val id: String = "",
    val memberUids: List<String> = emptyList(),
    val folderId: String = "",
    val title: String = "",
    val platform: String = "Steam",
    val estimatedPriceCents: Int = 0,
    val targetPriceCents: Int = 0,
    val lowestHistoryCents: Int = 0,
    val votes: Map<String, String> = emptyMap(),
    val status: String = WishlistItemStatus.OPEN.name,
    val coverUrl: String? = null,
    val addedByUid: String = "",
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
) {
    fun parsedStatus(): WishlistItemStatus = safeEnum(status, WishlistItemStatus.OPEN)
}

@Keep
@IgnoreExtraProperties
data class CrowdfundParticipant(
    val userId: String = "",
    val shareCents: Int = 0,
    val paid: Boolean = false,
    val sharePercent: Double? = null
) {
    fun toMap(): Map<String, Any> = buildMap {
        put("userId", userId)
        put("shareCents", shareCents)
        put("paid", paid)
        if (sharePercent != null && sharePercent > 0.0) {
            put("sharePercent", sharePercent)
        }
    }

    companion object {
        fun fromMap(map: Map<String, Any?>): CrowdfundParticipant = CrowdfundParticipant(
            userId = map["userId"] as? String ?: "",
            shareCents = (map["shareCents"] as? Number)?.toInt() ?: 0,
            paid = map["paid"] as? Boolean ?: false,
            sharePercent = (map["sharePercent"] as? Number)?.toDouble()
        )
    }
}

@Keep
@IgnoreExtraProperties
data class CrowdfundGoal(
    @DocumentId val id: String = "",
    val memberUids: List<String> = emptyList(),
    val wishlistItemId: String = "",
    val gameTitle: String = "",
    val targetAccountId: String = "",
    val buyerId: String = "",
    val totalCents: Int = 0,
    val participants: List<Map<String, Any?>> = emptyList(),
    val status: String = CrowdfundStatus.OPEN.name,
    val coverUrl: String? = null,
    val createdByUid: String = "",
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
) {
    fun parsedParticipants(): List<CrowdfundParticipant> = participants.map { CrowdfundParticipant.fromMap(it) }
    fun parsedStatus(): CrowdfundStatus = safeEnum(status, CrowdfundStatus.OPEN)
}

@Keep
@IgnoreExtraProperties
data class PlayLog(
    @DocumentId val id: String = "",
    val memberUids: List<String> = emptyList(),
    val userId: String = "",
    val gameKey: String = "",
    val gameTitle: String = "",
    val accountId: String? = null,
    val source: String = PlayLogSource.MANUAL.raw,
    val durationMinutes: Int = 0,
    val wasOnTime: Boolean = true,
    val playedAt: Timestamp? = null,
    @ServerTimestamp val createdAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class ChatMessage(
    @DocumentId val id: String = "",
    val memberUids: List<String> = emptyList(),
    val senderId: String = "",
    val category: String = ChatCategory.MESSAGE.name,
    val cardType: String = ChatCardType.NONE.raw,
    val text: String = "",
    val metadata: Map<String, String> = emptyMap(),
    val reactions: Map<String, List<String>> = emptyMap(),
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
) {
    fun parsedCategory(): ChatCategory = safeEnum(category, ChatCategory.MESSAGE)
    fun parsedCardType(): ChatCardType = ChatCardType.fromRaw(cardType)
}

@Keep
@IgnoreExtraProperties
data class ReadState(
    @DocumentId val id: String = "",
    val memberUids: List<String> = emptyList(),
    val userId: String = "",
    val lastReadChatAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

enum class SocialPostType(val label: String) {
    TEXT("Post"),
    REVIEW("Review")
}

data class SocialPostComment(
    val id: String = "",
    val authorId: String = "",
    val text: String = "",
    val createdAtMillis: Long = 0L
) {
    fun toMap(): Map<String, Any?> = mapOf(
        "id" to id,
        "authorId" to authorId,
        "text" to text,
        "createdAtMillis" to createdAtMillis
    )

    companion object {
        fun fromMap(map: Map<String, Any?>): SocialPostComment = SocialPostComment(
            id = map["id"] as? String ?: "",
            authorId = map["authorId"] as? String ?: "",
            text = map["text"] as? String ?: "",
            createdAtMillis = (map["createdAtMillis"] as? Number)?.toLong() ?: 0L
        )
    }
}

fun socialReviewPostId(uid: String, gameKey: String): String {
    val safeUid = uid.replace(Regex("[^a-zA-Z0-9_\\-]"), "_")
    val safeKey = gameKey.replace(Regex("[^a-zA-Z0-9_\\-]"), "_").ifBlank { "game" }
    return "review_${safeUid}_${safeKey}".take(128)
}

@Keep
@IgnoreExtraProperties
data class SocialPost(
    @DocumentId val id: String = "",
    val memberUids: List<String> = emptyList(),
    val authorId: String = "",
    val type: String = SocialPostType.TEXT.name,
    val text: String = "",
    val gameKey: String? = null,
    val gameTitle: String? = null,
    val gameCoverUrl: String? = null,
    val rating: Int? = null,
    val gameStatus: String? = null,
    val wantCoop: Boolean = false,
    val reactions: Map<String, List<String>> = emptyMap(),
    val comments: List<Map<String, Any?>> = emptyList(),
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
) {
    fun parsedType(): SocialPostType = safeEnum(type, SocialPostType.TEXT)
    fun parsedGameStatus(): GameStatus? = gameStatus?.let { raw ->
        runCatching { GameStatus.valueOf(raw) }.getOrNull()
    }
    fun parsedComments(): List<SocialPostComment> = comments
        .map { SocialPostComment.fromMap(it) }
        .filter { it.text.isNotBlank() }
}

fun memberProgressDocId(uid: String, gameKey: String): String {
    val safeUid = uid.replace(Regex("[^a-zA-Z0-9_\\-]"), "_")
    val safeKey = gameKey.replace(Regex("[^a-zA-Z0-9_\\-]"), "_").ifBlank { "game" }
    return "prog_${safeUid}_${safeKey}".take(128)
}

@Keep
@IgnoreExtraProperties
data class MemberGameProgress(
    @DocumentId val id: String = "",
    val memberUids: List<String> = emptyList(),
    val userId: String = "",
    val gameKey: String = "",
    val title: String = "",
    val status: String = GameStatus.BACKLOG.name,
    val rating: Int = 0,
    val wantCoop: Boolean = false,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
) {
    fun parsedStatus(): GameStatus = safeEnum(status, GameStatus.BACKLOG)
}


