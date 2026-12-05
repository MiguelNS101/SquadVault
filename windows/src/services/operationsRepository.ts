import {
  Timestamp,
  collection,
  deleteDoc,
  doc,
  getDoc,
  getDocs,
  onSnapshot,
  query,
  runTransaction,
  serverTimestamp,
  setDoc,
  updateDoc,
  where,
  writeBatch,
  type Unsubscribe,
} from 'firebase/firestore';
import { getFirebaseClients } from '../config/firebase';
import {
  ConcurrencyEngine,
  GRACE_NUDGE_MINUTES,
  QUEUE_OFFER_MINUTES,
  TWO_FACTOR_TTL_MINUTES,
} from '../domain/concurrencyEngine';
import { WishlistEngine } from '../domain/wishlistEngine';
import {
  type AccountRuleProfile,
  type ActiveSession,
  type BillingCycle,
  type CatalogGame,
  type ChatMessage,
  type CrowdfundGoal,
  type EventType,
  type Family,
  type GameCopy,
  type PlayLog,
  type PlayLogSource,
  type QueueEntry,
  type ReadState,
  type RsvpStatus,
  type ScheduledEvent,
  type SettlementPayment,
  type SharedAccount,
  type Subscription,
  type TwoFactorRequest,
  type WishlistFolder,
  type WishlistItem,
  type WishlistScope,
  type WishlistVote,
  canonicalCatalogMergeKey,
  getMemberRole,
  getMemberSnapshot,
  mergeCatalogGenres,
  mergeUniqueGameCopies,
  normalizeGameKey,
  parseAccountRuleProfile,
  parseQueueStatus,
  pickPrimaryCatalogDoc,
  tsToMillis,
} from '../types/models';
import type { SteamOwnedGameDto } from './remoteClients';

function requireClients() {
  const clients = getFirebaseClients();
  if (!clients) throw new Error('Firebase não configurado.');
  const uid = clients.auth.currentUser?.uid;
  if (!uid) throw new Error('Usuário precisa estar autenticado com Google.');
  return { ...clients, uid };
}

function observeFamilySubcollection<T>(
  familyId: string,
  subcollection: string,
  mapper: (id: string, data: Record<string, unknown>) => T,
  onData: (items: T[]) => void,
  onError: (err: Error) => void,
): Unsubscribe {
  const { db, uid } = requireClients();
  const q = query(
    collection(db, 'families', familyId, subcollection),
    where('memberUids', 'array-contains', uid),
  );
  return onSnapshot(
    q,
    (snap) => {
      const list = snap.docs.map((d) => mapper(d.id, d.data({ serverTimestamps: 'estimate' })));
      onData(list);
    },
    (err) => onError(err),
  );
}

export interface CatalogResetSummary {
  deletedGamesCount: number;
  unlinkedGamesCount: number;
}

export interface CatalogDeduplicateSummary {
  mergedGroupsCount: number;
  deletedDuplicatesCount: number;
  skippedPermissionCount: number;
}

function mapRawCatalogGame(id: string, data: Record<string, unknown>): CatalogGame {
  const rawCopies = Array.isArray(data.copies)
    ? data.copies.map((c: Record<string, unknown>) => ({
        accountId: String(c.accountId ?? ''),
        platform: String(c.platform ?? 'Steam'),
        seats: Math.max(1, Number(c.seats ?? 1)),
      }))
    : [];
  return {
    id,
    memberUids: Array.isArray(data.memberUids) ? data.memberUids.map(String) : [],
    gameKey: String(data.gameKey ?? ''),
    title: String(data.title ?? ''),
    genres: Array.isArray(data.genres) ? data.genres.map(String) : [],
    releaseYear: Number(data.releaseYear ?? 2024),
    coop: Boolean(data.coop),
    maxCoopPlayers: Math.max(1, Number(data.maxCoopPlayers ?? 1)),
    estimatedHours: Math.max(0, Number(data.estimatedHours ?? 0)),
    copies: rawCopies,
    coverUrl: typeof data.coverUrl === 'string' ? data.coverUrl : null,
    createdByUid: String(data.createdByUid ?? ''),
    createdAt: (data.createdAt as Timestamp | null) ?? null,
    updatedAt: (data.updatedAt as Timestamp | null) ?? null,
  };
}

export function normalizePlatformBucket(raw: string): string {
  const lower = raw.trim().toLowerCase();
  if (!lower) return '';
  if (lower.includes('steam')) return 'steam';
  if (lower.includes('playstation') || lower === 'psn' || lower.includes('ps4') || lower.includes('ps5')) {
    return 'playstation';
  }
  if (lower.includes('xbox')) return 'xbox';
  if (lower.includes('switch') || lower.includes('nintendo')) return 'nintendo switch';
  if (lower.includes('streaming')) return 'streaming';
  return lower;
}

export function matchesCatalogPlatform(rawPlatform: string, filter: string): boolean {
  if (filter === 'ALL') return true;
  const normFilter = normalizePlatformBucket(filter);
  const normRaw = normalizePlatformBucket(rawPlatform);
  if (!normFilter || !normRaw) return false;
  return normRaw === normFilter || normRaw.includes(normFilter) || normFilter.includes(normRaw);
}

export function accountMatchesPlatform(account: SharedAccount, filter: string): boolean {
  if (filter === 'ALL') return true;
  if (matchesCatalogPlatform(account.platform, filter)) return true;
  const normFilter = normalizePlatformBucket(filter);
  const profile = parseAccountRuleProfile(account.ruleProfile);
  if (normFilter === 'steam' && profile === 'STEAM_FAMILY') return true;
  if (normFilter === 'playstation' && profile === 'PSN_PRIMARY_SECONDARY') return true;
  if (normFilter === 'xbox' && profile === 'XBOX_HOME_DIRECT') return true;
  if (
    normFilter === 'nintendo switch' &&
    (profile === 'SWITCH_VIRTUAL_CARD' || profile === 'SWITCH_CLASSIC')
  ) {
    return true;
  }
  if (normFilter === 'streaming' && profile === 'STREAMING_POOL') return true;
  return false;
}

export const operationsRepository = {
  observeAccounts(fid: string, onData: (v: SharedAccount[]) => void, onError: (e: Error) => void) {
    return observeFamilySubcollection(
      fid,
      'accounts',
      (id, d) => ({
        id,
        memberUids: Array.isArray(d.memberUids) ? d.memberUids.map(String) : [],
        name: String(d.name ?? ''),
        platform: String(d.platform ?? 'Steam'),
        ruleProfile: String(d.ruleProfile ?? 'STEAM_FAMILY'),
        ownerId: String(d.ownerId ?? ''),
        maxOnlineSlots: Number(d.maxOnlineSlots ?? 1),
        allowOfflineBypass: Boolean(d.allowOfflineBypass ?? true),
        primaryConsoleHolderId: typeof d.primaryConsoleHolderId === 'string' ? d.primaryConsoleHolderId : null,
        ownershipType: String(d.ownershipType ?? 'SHARED'),
        rulesNote: typeof d.rulesNote === 'string' ? d.rulesNote : null,
        createdAt: (d.createdAt as Timestamp | null) ?? null,
        updatedAt: (d.updatedAt as Timestamp | null) ?? null,
      }),
      onData,
      onError,
    );
  },

  observeGames(fid: string, onData: (v: CatalogGame[]) => void, onError: (e: Error) => void) {
    return observeFamilySubcollection(
      fid,
      'games',
      (id, d) => ({
        id,
        memberUids: Array.isArray(d.memberUids) ? d.memberUids.map(String) : [],
        gameKey: String(d.gameKey ?? ''),
        title: String(d.title ?? ''),
        genres: Array.isArray(d.genres) ? d.genres.map(String) : [],
        releaseYear: Number(d.releaseYear ?? 2025),
        coop: Boolean(d.coop),
        maxCoopPlayers: Number(d.maxCoopPlayers ?? 1),
        estimatedHours: Number(d.estimatedHours ?? 0),
        copies: Array.isArray(d.copies)
          ? d.copies.map((c: Record<string, unknown>) => ({
              accountId: String(c.accountId ?? ''),
              platform: String(c.platform ?? 'Steam'),
              seats: Math.max(1, Number(c.seats ?? 1)),
            }))
          : [],
        coverUrl: typeof d.coverUrl === 'string' ? d.coverUrl : null,
        createdByUid: String(d.createdByUid ?? ''),
        createdAt: (d.createdAt as Timestamp | null) ?? null,
        updatedAt: (d.updatedAt as Timestamp | null) ?? null,
      }),
      onData,
      onError,
    );
  },

  observeActiveSessions(fid: string, onData: (v: ActiveSession[]) => void, onError: (e: Error) => void) {
    return observeFamilySubcollection(
      fid,
      'active_sessions',
      (id, d) => ({
        id,
        memberUids: Array.isArray(d.memberUids) ? d.memberUids.map(String) : [],
        accountId: String(d.accountId ?? ''),
        gameId: typeof d.gameId === 'string' ? d.gameId : null,
        gameTitle: typeof d.gameTitle === 'string' ? d.gameTitle : null,
        userId: String(d.userId ?? ''),
        startedAt: (d.startedAt as Timestamp | null) ?? null,
        estimatedEndAt: (d.estimatedEndAt as Timestamp | null) ?? null,
        offlineMode: Boolean(d.offlineMode),
        loanExpiresAt: (d.loanExpiresAt as Timestamp | null) ?? null,
        status: String(d.status ?? 'ACTIVE'),
        nudgedByUserId: typeof d.nudgedByUserId === 'string' ? d.nudgedByUserId : null,
        graceDeadlineAt: (d.graceDeadlineAt as Timestamp | null) ?? null,
        createdAt: (d.createdAt as Timestamp | null) ?? null,
        updatedAt: (d.updatedAt as Timestamp | null) ?? null,
      }),
      onData,
      onError,
    );
  },

  observeQueueEntries(fid: string, onData: (v: QueueEntry[]) => void, onError: (e: Error) => void) {
    return observeFamilySubcollection(
      fid,
      'queue_entries',
      (id, d) => ({
        id,
        memberUids: Array.isArray(d.memberUids) ? d.memberUids.map(String) : [],
        accountId: String(d.accountId ?? ''),
        gameId: typeof d.gameId === 'string' ? d.gameId : null,
        userId: String(d.userId ?? ''),
        status: String(d.status ?? 'WAITING'),
        offerExpiresAt: (d.offerExpiresAt as Timestamp | null) ?? null,
        createdAt: (d.createdAt as Timestamp | null) ?? null,
        updatedAt: (d.updatedAt as Timestamp | null) ?? null,
      }),
      onData,
      onError,
    );
  },

  // Strictly privacy-aligned: merges requesterId == uid and ownerId == uid queries
  observeMyTwoFactorRequests(
    fid: string,
    onData: (v: TwoFactorRequest[]) => void,
    onError: (e: Error) => void,
  ): Unsubscribe {
    const { db, uid } = requireClients();
    const colRef = collection(db, 'families', fid, 'two_factor_requests');
    let asRequester: TwoFactorRequest[] = [];
    let asOwner: TwoFactorRequest[] = [];

    const mapDoc = (id: string, d: Record<string, unknown>): TwoFactorRequest => ({
      id,
      memberUids: Array.isArray(d.memberUids) ? d.memberUids.map(String) : [],
      accountId: String(d.accountId ?? ''),
      requesterId: String(d.requesterId ?? ''),
      ownerId: String(d.ownerId ?? ''),
      status: String(d.status ?? 'PENDING'),
      code: typeof d.code === 'string' ? d.code : null,
      expiresAt: (d.expiresAt as Timestamp | null) ?? null,
      createdAt: (d.createdAt as Timestamp | null) ?? null,
      updatedAt: (d.updatedAt as Timestamp | null) ?? null,
    });

    const emitMerged = () => {
      const byId = new Map<string, TwoFactorRequest>();
      for (const r of asRequester) byId.set(r.id, r);
      for (const r of asOwner) byId.set(r.id, r);
      const sorted = [...byId.values()].sort(
        (a, b) => (tsToMillis(b.createdAt) ?? 0) - (tsToMillis(a.createdAt) ?? 0),
      );
      onData(sorted);
    };

    const unsubA = onSnapshot(
      query(colRef, where('requesterId', '==', uid)),
      (snap) => {
        asRequester = snap.docs.map((d) => mapDoc(d.id, d.data({ serverTimestamps: 'estimate' })));
        emitMerged();
      },
      onError,
    );
    const unsubB = onSnapshot(
      query(colRef, where('ownerId', '==', uid)),
      (snap) => {
        asOwner = snap.docs.map((d) => mapDoc(d.id, d.data({ serverTimestamps: 'estimate' })));
        emitMerged();
      },
      onError,
    );

    return () => {
      unsubA();
      unsubB();
    };
  },

  observeScheduledEvents(fid: string, onData: (v: ScheduledEvent[]) => void, onError: (e: Error) => void) {
    return observeFamilySubcollection(
      fid,
      'scheduled_events',
      (id, d) => ({
        id,
        memberUids: Array.isArray(d.memberUids) ? d.memberUids.map(String) : [],
        type: String(d.type ?? 'COOP_SESSION'),
        title: String(d.title ?? ''),
        accountId: typeof d.accountId === 'string' ? d.accountId : null,
        gameId: typeof d.gameId === 'string' ? d.gameId : null,
        startAt: (d.startAt as Timestamp | null) ?? null,
        durationMinutes: Number(d.durationMinutes ?? 90),
        voiceChannel: typeof d.voiceChannel === 'string' ? d.voiceChannel : null,
        rsvps: (d.rsvps as Record<string, string>) ?? {},
        createdByUid: String(d.createdByUid ?? ''),
        createdAt: (d.createdAt as Timestamp | null) ?? null,
        updatedAt: (d.updatedAt as Timestamp | null) ?? null,
      }),
      onData,
      onError,
    );
  },

  observeSubscriptions(fid: string, onData: (v: Subscription[]) => void, onError: (e: Error) => void) {
    return observeFamilySubcollection(
      fid,
      'subscriptions',
      (id, d) => ({
        id,
        memberUids: Array.isArray(d.memberUids) ? d.memberUids.map(String) : [],
        name: String(d.name ?? ''),
        billingCycle: String(d.billingCycle ?? 'MONTHLY'),
        costCents: Number(d.costCents ?? 0),
        payerId: String(d.payerId ?? ''),
        participants: Array.isArray(d.participants) ? d.participants.map(String) : [],
        participantShares: (d.participantShares as Record<string, number>) ?? {},
        manualLastUsedAt: (d.manualLastUsedAt as Timestamp | null) ?? null,
        createdAt: (d.createdAt as Timestamp | null) ?? null,
        updatedAt: (d.updatedAt as Timestamp | null) ?? null,
      }),
      onData,
      onError,
    );
  },

  observeSettlementPayments(fid: string, onData: (v: SettlementPayment[]) => void, onError: (e: Error) => void) {
    return observeFamilySubcollection(
      fid,
      'settlement_payments',
      (id, d) => ({
        id,
        memberUids: Array.isArray(d.memberUids) ? d.memberUids.map(String) : [],
        monthKey: String(d.monthKey ?? ''),
        fromUserId: String(d.fromUserId ?? ''),
        toUserId: String(d.toUserId ?? ''),
        amountCents: Number(d.amountCents ?? 0),
        createdByUid: String(d.createdByUid ?? ''),
        createdAt: (d.createdAt as Timestamp | null) ?? null,
      }),
      onData,
      onError,
    );
  },

  observeWishlistFolders(fid: string, onData: (v: WishlistFolder[]) => void, onError: (e: Error) => void) {
    return observeFamilySubcollection(
      fid,
      'wishlist_folders',
      (id, d) => ({
        id,
        memberUids: Array.isArray(d.memberUids) ? d.memberUids.map(String) : [],
        name: String(d.name ?? ''),
        emoji: String(d.emoji ?? '🎯'),
        scope: String(d.scope ?? 'FAMILY'),
        participantUids: Array.isArray(d.participantUids) ? d.participantUids.map(String) : [],
        createdByUid: String(d.createdByUid ?? ''),
        createdAt: (d.createdAt as Timestamp | null) ?? null,
        updatedAt: (d.updatedAt as Timestamp | null) ?? null,
      }),
      onData,
      onError,
    );
  },

  observeWishlistItems(fid: string, onData: (v: WishlistItem[]) => void, onError: (e: Error) => void) {
    return observeFamilySubcollection(
      fid,
      'wishlist_items',
      (id, d) => ({
        id,
        memberUids: Array.isArray(d.memberUids) ? d.memberUids.map(String) : [],
        folderId: String(d.folderId ?? ''),
        title: String(d.title ?? ''),
        platform: String(d.platform ?? 'Steam'),
        estimatedPriceCents: Number(d.estimatedPriceCents ?? 0),
        targetPriceCents: Number(d.targetPriceCents ?? 0),
        lowestHistoryCents: Number(d.lowestHistoryCents ?? 0),
        votes: (d.votes as Record<string, string>) ?? {},
        status: String(d.status ?? 'OPEN'),
        coverUrl: typeof d.coverUrl === 'string' ? d.coverUrl : null,
        addedByUid: String(d.addedByUid ?? ''),
        createdAt: (d.createdAt as Timestamp | null) ?? null,
        updatedAt: (d.updatedAt as Timestamp | null) ?? null,
      }),
      onData,
      onError,
    );
  },

  observeCrowdfundGoals(fid: string, onData: (v: CrowdfundGoal[]) => void, onError: (e: Error) => void) {
    return observeFamilySubcollection(
      fid,
      'crowdfund_goals',
      (id, d) => ({
        id,
        memberUids: Array.isArray(d.memberUids) ? d.memberUids.map(String) : [],
        wishlistItemId: String(d.wishlistItemId ?? ''),
        gameTitle: String(d.gameTitle ?? ''),
        targetAccountId: String(d.targetAccountId ?? ''),
        buyerId: String(d.buyerId ?? ''),
        totalCents: Number(d.totalCents ?? 0),
        participants: Array.isArray(d.participants)
          ? d.participants.map((p: Record<string, unknown>) => ({
              userId: String(p.userId ?? ''),
              shareCents: Number(p.shareCents ?? 0),
              paid: Boolean(p.paid),
              sharePercent: typeof p.sharePercent === 'number' ? p.sharePercent : null,
            }))
          : [],
        status: String(d.status ?? 'OPEN'),
        coverUrl: typeof d.coverUrl === 'string' ? d.coverUrl : null,
        createdByUid: String(d.createdByUid ?? ''),
        createdAt: (d.createdAt as Timestamp | null) ?? null,
        updatedAt: (d.updatedAt as Timestamp | null) ?? null,
      }),
      onData,
      onError,
    );
  },

  observePlayLogs(fid: string, onData: (v: PlayLog[]) => void, onError: (e: Error) => void) {
    return observeFamilySubcollection(
      fid,
      'play_logs',
      (id, d) => ({
        id,
        memberUids: Array.isArray(d.memberUids) ? d.memberUids.map(String) : [],
        userId: String(d.userId ?? ''),
        gameKey: String(d.gameKey ?? ''),
        gameTitle: String(d.gameTitle ?? ''),
        accountId: typeof d.accountId === 'string' ? d.accountId : null,
        source: String(d.source ?? 'manual'),
        durationMinutes: Number(d.durationMinutes ?? 0),
        wasOnTime: Boolean(d.wasOnTime ?? true),
        playedAt: (d.playedAt as Timestamp | null) ?? null,
        createdAt: (d.createdAt as Timestamp | null) ?? null,
      }),
      onData,
      onError,
    );
  },

  observeChatMessages(fid: string, onData: (v: ChatMessage[]) => void, onError: (e: Error) => void) {
    return observeFamilySubcollection(
      fid,
      'chat_messages',
      (id, d) => ({
        id,
        memberUids: Array.isArray(d.memberUids) ? d.memberUids.map(String) : [],
        senderId: String(d.senderId ?? ''),
        category: String(d.category ?? 'MESSAGE'),
        cardType: String(d.cardType ?? 'NONE'),
        text: String(d.text ?? ''),
        metadata: (d.metadata as Record<string, string>) ?? {},
        reactions: (d.reactions as Record<string, string[]>) ?? {},
        createdAt: (d.createdAt as Timestamp | null) ?? null,
        updatedAt: (d.updatedAt as Timestamp | null) ?? null,
      }),
      (list) => {
        const sorted = [...list].sort(
          (a, b) =>
            (tsToMillis(a.createdAt) ?? Number.MAX_SAFE_INTEGER) -
            (tsToMillis(b.createdAt) ?? Number.MAX_SAFE_INTEGER),
        );
        onData(sorted);
      },
      onError,
    );
  },

  observeMyReadState(
    fid: string,
    onData: (v: ReadState | null) => void,
    onError: (e: Error) => void,
  ): Unsubscribe {
    const { db, uid } = requireClients();
    return onSnapshot(
      doc(db, 'families', fid, 'read_states', uid),
      (snap) => {
        if (!snap.exists()) {
          onData(null);
          return;
        }
        const d = snap.data({ serverTimestamps: 'estimate' });
        onData({
          id: snap.id,
          memberUids: Array.isArray(d.memberUids) ? d.memberUids.map(String) : [],
          userId: String(d.userId ?? uid),
          lastReadChatAt: (d.lastReadChatAt as Timestamp | null) ?? null,
          updatedAt: (d.updatedAt as Timestamp | null) ?? null,
        });
      },
      onError,
    );
  },

  // ===== MUTATIONS =====

  async createSharedAccount(
    family: Family,
    name: string,
    platform: string,
    profile: AccountRuleProfile,
    maxOnlineSlots: number,
    allowOfflineBypass: boolean,
    primaryConsoleHolderId: string | null,
    rulesNote: string | null,
  ): Promise<void> {
    const { db, uid } = requireClients();
    const ref = doc(collection(db, 'families', family.id, 'accounts'));
    const payload: Record<string, unknown> = {
      memberUids: family.memberUids,
      name: name.trim().slice(0, 80),
      platform: (platform.trim() || 'Steam').slice(0, 40),
      ruleProfile: profile,
      ownerId: uid,
      maxOnlineSlots: Math.min(20, Math.max(1, maxOnlineSlots)),
      allowOfflineBypass,
      ownershipType: 'SHARED',
      createdAt: serverTimestamp(),
      updatedAt: serverTimestamp(),
    };
    if (primaryConsoleHolderId?.trim()) {
      payload.primaryConsoleHolderId = primaryConsoleHolderId.trim();
    }
    if (rulesNote?.trim()) {
      payload.rulesNote = rulesNote.trim().slice(0, 300);
    }
    await setDoc(ref, payload);
  },

  async deleteSharedAccount(familyId: string, accountId: string): Promise<void> {
    const { db } = requireClients();
    await deleteDoc(doc(db, 'families', familyId, 'accounts', accountId));
  },

  async checkInAtomic(
    family: Family,
    account: SharedAccount,
    currentSessions: ActiveSession[],
    currentQueue: QueueEntry[],
    gameId: string | null,
    gameTitle: string | null,
    durationMinutes: number | null,
    offlineMode: boolean,
  ): Promise<void> {
    const { db, uid } = requireClients();
    const nowMs = Date.now();
    const evalRes = ConcurrencyEngine.evaluateAccount(
      account,
      currentSessions,
      currentQueue,
      uid,
      nowMs,
    );
    if (offlineMode && !evalRes.canCheckInOffline) {
      throw new Error('Esta conta não permite modo offline.');
    }
    if (!offlineMode && !evalRes.canCheckInOnline) {
      throw new Error('Sem slot online disponível no momento. Entre na fila!');
    }

    const myOffer = currentQueue.find(
      (q) =>
        q.accountId === account.id &&
        q.userId === uid &&
        parseQueueStatus(q.status) === 'OFFERED',
    );
    const profile = parseAccountRuleProfile(account.ruleProfile);
    const loanExpMs = ConcurrencyEngine.computeLoanExpiryMillis(profile, nowMs);
    const memberName = getMemberSnapshot(family, uid).name;

    const accRef = doc(db, 'families', family.id, 'accounts', account.id);
    const sessionRef = doc(collection(db, 'families', family.id, 'active_sessions'));
    const chatRef = doc(collection(db, 'families', family.id, 'chat_messages'));

    await runTransaction(db, async (tx) => {
      const accSnap = await tx.get(accRef);
      if (!accSnap.exists()) throw new Error('Conta não encontrada.');

      const sessionPayload: Record<string, unknown> = {
        memberUids: family.memberUids,
        accountId: account.id,
        userId: uid,
        startedAt: Timestamp.fromMillis(nowMs),
        offlineMode,
        status: 'ACTIVE',
        createdAt: serverTimestamp(),
        updatedAt: serverTimestamp(),
      };
      if (gameId?.trim()) sessionPayload.gameId = gameId.trim();
      if (gameTitle?.trim()) sessionPayload.gameTitle = gameTitle.trim().slice(0, 120);
      if (durationMinutes && durationMinutes > 0) {
        sessionPayload.estimatedEndAt = Timestamp.fromMillis(nowMs + durationMinutes * 60_000);
      }
      if (loanExpMs !== null) {
        sessionPayload.loanExpiresAt = Timestamp.fromMillis(loanExpMs);
      }
      tx.set(sessionRef, sessionPayload);

      if (myOffer) {
        tx.update(doc(db, 'families', family.id, 'queue_entries', myOffer.id), {
          status: 'ACCEPTED',
          updatedAt: serverTimestamp(),
        });
      }

      const gamePart = gameTitle?.trim() ? ` jogando ${gameTitle.trim()}` : '';
      const modeTag = offlineMode ? ' (Modo Offline)' : '';
      tx.set(chatRef, {
        memberUids: family.memberUids,
        senderId: uid,
        category: 'SESSION',
        cardType: 'NONE',
        text: `${memberName} fez check-in em ${account.name}${gamePart}${modeTag}.`,
        metadata: { accountId: account.id, sessionId: sessionRef.id },
        reactions: {},
        createdAt: serverTimestamp(),
        updatedAt: serverTimestamp(),
      });
    });
  },

  async checkOutAndPromoteQueueAtomic(
    family: Family,
    account: SharedAccount,
    session: ActiveSession,
    allQueueEntries: QueueEntry[],
  ): Promise<QueueEntry | null> {
    const { db, uid } = requireClients();
    const nowMs = Date.now();
    const nextInQueue = !session.offlineMode
      ? ConcurrencyEngine.nextFifoWaitingEntry(allQueueEntries, account.id)
      : null;

    const sessionRef = doc(db, 'families', family.id, 'active_sessions', session.id);
    const playLogRef = doc(collection(db, 'families', family.id, 'play_logs'));
    const chatRef = doc(collection(db, 'families', family.id, 'chat_messages'));
    const memberName = getMemberSnapshot(family, uid).name;

    await runTransaction(db, async (tx) => {
      const sSnap = await tx.get(sessionRef);
      if (!sSnap.exists() || sSnap.data()?.status !== 'ACTIVE') {
        throw new Error('Sessão já encerrada.');
      }

      tx.update(sessionRef, { status: 'ENDED', updatedAt: serverTimestamp() });

      if (session.userId === uid) {
        const title = (session.gameTitle?.trim() || account.name).slice(0, 120);
        tx.set(playLogRef, {
          memberUids: family.memberUids,
          userId: uid,
          gameKey: normalizeGameKey(title),
          gameTitle: title,
          accountId: account.id,
          source: 'session_timer',
          durationMinutes: ConcurrencyEngine.computeDurationMinutes(session, nowMs),
          wasOnTime: ConcurrencyEngine.computeSessionWasOnTime(session, nowMs),
          playedAt: Timestamp.fromMillis(nowMs),
          createdAt: serverTimestamp(),
        });
      }

      if (nextInQueue) {
        const nextMember = getMemberSnapshot(family, nextInQueue.userId);
        tx.update(doc(db, 'families', family.id, 'queue_entries', nextInQueue.id), {
          status: 'OFFERED',
          offerExpiresAt: Timestamp.fromMillis(nowMs + QUEUE_OFFER_MINUTES * 60_000),
          updatedAt: serverTimestamp(),
        });
        tx.set(chatRef, {
          memberUids: family.memberUids,
          senderId: uid,
          category: 'SESSION',
          cardType: 'queue_offer',
          text: `Slot liberado em ${account.name}! ${nextMember.handle} tem 10 min para assumir.`,
          metadata: { queueEntryId: nextInQueue.id, accountId: account.id },
          reactions: {},
          createdAt: serverTimestamp(),
          updatedAt: serverTimestamp(),
        });
      } else {
        tx.set(chatRef, {
          memberUids: family.memberUids,
          senderId: uid,
          category: 'SESSION',
          cardType: 'NONE',
          text: `${memberName} liberou ${account.name}.`,
          metadata: { accountId: account.id },
          reactions: {},
          createdAt: serverTimestamp(),
          updatedAt: serverTimestamp(),
        });
      }
    });

    return nextInQueue;
  },

  async joinQueue(family: Family, account: SharedAccount, gameId: string | null = null): Promise<void> {
    const { db, uid } = requireClients();
    const ref = doc(collection(db, 'families', family.id, 'queue_entries'));
    const payload: Record<string, unknown> = {
      memberUids: family.memberUids,
      accountId: account.id,
      userId: uid,
      status: 'WAITING',
      createdAt: serverTimestamp(),
      updatedAt: serverTimestamp(),
    };
    if (gameId?.trim()) payload.gameId = gameId.trim();
    await setDoc(ref, payload);
  },

  async cancelQueueEntry(familyId: string, entryId: string): Promise<void> {
    const { db } = requireClients();
    await updateDoc(doc(db, 'families', familyId, 'queue_entries', entryId), {
      status: 'CANCELLED',
      updatedAt: serverTimestamp(),
    });
  },

  async nudgeSession(familyId: string, sessionId: string): Promise<void> {
    const { db, uid } = requireClients();
    await updateDoc(doc(db, 'families', familyId, 'active_sessions', sessionId), {
      nudgedByUserId: uid,
      graceDeadlineAt: Timestamp.fromMillis(Date.now() + GRACE_NUDGE_MINUTES * 60_000),
      updatedAt: serverTimestamp(),
    });
  },

  async confirmStillPlaying(familyId: string, sessionId: string): Promise<void> {
    const { db } = requireClients();
    await updateDoc(doc(db, 'families', familyId, 'active_sessions', sessionId), {
      nudgedByUserId: null,
      graceDeadlineAt: null,
      updatedAt: serverTimestamp(),
    });
  },

  async requestTwoFactorCode(family: Family, account: SharedAccount): Promise<string> {
    const { db, uid } = requireClients();
    const reqRef = doc(collection(db, 'families', family.id, 'two_factor_requests'));
    const chatRef = doc(collection(db, 'families', family.id, 'chat_messages'));
    const expiresAt = Timestamp.fromMillis(Date.now() + TWO_FACTOR_TTL_MINUTES * 60_000);
    const requester = getMemberSnapshot(family, uid);
    const owner = getMemberSnapshot(family, account.ownerId);

    const batch = writeBatch(db);
    batch.set(reqRef, {
      memberUids: family.memberUids,
      accountId: account.id,
      requesterId: uid,
      ownerId: account.ownerId,
      status: 'PENDING',
      expiresAt,
      createdAt: serverTimestamp(),
      updatedAt: serverTimestamp(),
    });
    batch.set(chatRef, {
      memberUids: family.memberUids,
      senderId: uid,
      category: 'TWO_FACTOR',
      cardType: '2fa_request',
      text: `${requester.name} solicitou código 2FA para ${account.name} (${owner.handle}).`,
      metadata: {
        twoFactorRequestId: reqRef.id,
        accountId: account.id,
        requesterId: uid,
        ownerId: account.ownerId,
      },
      reactions: {},
      createdAt: serverTimestamp(),
      updatedAt: serverTimestamp(),
    });
    await batch.commit();
    return reqRef.id;
  },

  async replyTwoFactorCode(familyId: string, reqId: string, rawCode: string): Promise<void> {
    const { db } = requireClients();
    const clean = rawCode.trim().slice(0, 16);
    if (!clean) throw new Error('Informe o código 2FA.');
    await updateDoc(doc(db, 'families', familyId, 'two_factor_requests', reqId), {
      status: 'SENT',
      code: clean,
      expiresAt: Timestamp.fromMillis(Date.now() + TWO_FACTOR_TTL_MINUTES * 60_000),
      updatedAt: serverTimestamp(),
    });
  },

  async addCatalogGame(
    family: Family,
    title: string,
    genres: string[],
    releaseYear: number,
    coop: boolean,
    maxCoopPlayers: number,
    estimatedHours: number,
    copies: GameCopy[],
    coverUrl: string | null,
  ): Promise<void> {
    const { db, uid } = requireClients();
    const cleanTitle = title.trim().slice(0, 120);
    if (!cleanTitle) throw new Error('Informe o título do jogo.');

    const gamesCol = collection(db, 'families', family.id, 'games');
    const key = normalizeGameKey(cleanTitle);
    const mergeKey = canonicalCatalogMergeKey(cleanTitle);
    const cleanIncomingCopies = mergeUniqueGameCopies(copies);
    const cleanGenres = genres.map((g) => g.trim()).filter(Boolean).slice(0, 10);
    const cleanCover = coverUrl?.trim().slice(0, 500) || null;

    // Fresh query to unify across all platforms and title spacing variants
    const snap = await getDocs(query(gamesCol, where('memberUids', 'array-contains', uid)));
    const liveGames = snap.docs.map((d) => mapRawCatalogGame(d.id, d.data()));
    const matches = liveGames.filter(
      (g) => canonicalCatalogMergeKey(g.title || g.gameKey) === mergeKey,
    );

    if (matches.length > 0) {
      const primary = pickPrimaryCatalogDoc(matches);
      const mergedCopies = mergeUniqueGameCopies([...primary.copies, ...cleanIncomingCopies]);
      const mergedGenres = mergeCatalogGenres([primary.genres, cleanGenres]);
      const updates: Record<string, unknown> = {
        copies: mergedCopies,
        updatedAt: serverTimestamp(),
      };
      if (!primary.coverUrl?.trim() && cleanCover) updates.coverUrl = cleanCover;
      if (mergedGenres.length > 0) updates.genres = mergedGenres;
      if (coop && !primary.coop) {
        updates.coop = true;
        updates.maxCoopPlayers = Math.min(64, Math.max(primary.maxCoopPlayers, maxCoopPlayers || 1));
      }
      if (primary.estimatedHours === 0 && estimatedHours > 0) {
        updates.estimatedHours = Math.min(5000, Math.max(0, Math.round(estimatedHours)));
      }
      await updateDoc(doc(gamesCol, primary.id), updates);
      return;
    }

    const deterministicRef = doc(gamesCol, key);
    const payload: Record<string, unknown> = {
      memberUids: family.memberUids,
      gameKey: key,
      title: cleanTitle,
      genres: cleanGenres,
      releaseYear: Math.min(2100, Math.max(1970, Math.round(releaseYear || new Date().getFullYear()))),
      coop,
      maxCoopPlayers: Math.min(64, Math.max(1, Math.round(maxCoopPlayers || 1))),
      estimatedHours: Math.min(5000, Math.max(0, Math.round(estimatedHours || 0))),
      copies: cleanIncomingCopies,
      createdByUid: uid,
      createdAt: serverTimestamp(),
      updatedAt: serverTimestamp(),
    };
    if (cleanCover) payload.coverUrl = cleanCover;

    try {
      await setDoc(deterministicRef, payload);
    } catch (raceErr) {
      // If another member created the deterministic doc simultaneously, merge copies into it
      const existingSnap = await getDoc(deterministicRef).catch(() => null);
      if (existingSnap?.exists()) {
        const existingGame = mapRawCatalogGame(existingSnap.id, existingSnap.data());
        const mergedCopies = mergeUniqueGameCopies([...existingGame.copies, ...cleanIncomingCopies]);
        const updates: Record<string, unknown> = {
          copies: mergedCopies,
          updatedAt: serverTimestamp(),
        };
        if (!existingGame.coverUrl?.trim() && cleanCover) updates.coverUrl = cleanCover;
        await updateDoc(deterministicRef, updates);
      } else {
        throw raceErr;
      }
    }
  },

  async deleteCatalogGame(familyId: string, gameId: string): Promise<void> {
    const { db } = requireClients();
    await deleteDoc(doc(db, 'families', familyId, 'games', gameId));
  },

  async linkAccountCopyToGame(
    family: Family,
    game: CatalogGame,
    account: SharedAccount,
  ): Promise<void> {
    const { db, uid } = requireClients();
    if (account.ownerId !== uid) {
      throw new Error('Você só pode vincular suas próprias contas.');
    }
    const gameRef = doc(db, 'families', family.id, 'games', game.id);
    const snap = await getDoc(gameRef).catch(() => null);
    const current = snap?.exists()
      ? mapRawCatalogGame(snap.id, snap.data())
      : game;
    const uniqueCurrent = mergeUniqueGameCopies(current.copies);
    if (uniqueCurrent.some((c) => c.accountId === account.id)) return;
    if (uniqueCurrent.length >= 20) {
      throw new Error('Limite de 20 cópias atingido para este jogo.');
    }
    const nextCopies = mergeUniqueGameCopies([
      ...uniqueCurrent,
      { accountId: account.id, platform: account.platform.trim() || 'Steam', seats: 1 },
    ]);
    await updateDoc(gameRef, {
      copies: nextCopies,
      updatedAt: serverTimestamp(),
    });
  },

  async deduplicateCatalogGames(family: Family): Promise<CatalogDeduplicateSummary> {
    const { db, uid } = requireClients();
    const isAdmin = getMemberRole(family, uid) === 'ADMIN';
    const gamesCol = collection(db, 'families', family.id, 'games');
    const snap = await getDocs(query(gamesCol, where('memberUids', 'array-contains', uid)));
    const allGames = snap.docs.map((d) => mapRawCatalogGame(d.id, d.data()));

    const groups = new Map<string, CatalogGame[]>();
    for (const g of allGames) {
      const mKey = canonicalCatalogMergeKey(g.title || g.gameKey);
      const list = groups.get(mKey) ?? [];
      list.push(g);
      groups.set(mKey, list);
    }

    let mergedGroupsCount = 0;
    let deletedDuplicatesCount = 0;
    let skippedPermissionCount = 0;

    const updatesToApply: Array<{ id: string; fields: Record<string, unknown> }> = [];
    const deletesToApply: string[] = [];

    for (const group of groups.values()) {
      const rawCopiesCount = group.reduce((acc, g) => acc + g.copies.length, 0);
      const mergedCopies = mergeUniqueGameCopies(group.flatMap((g) => g.copies));
      if (group.length <= 1 && mergedCopies.length === rawCopiesCount) continue;

      const primary = pickPrimaryCatalogDoc(group, isAdmin ? null : uid);
      const secondaries = group.filter((g) => g.id !== primary.id);

      const bestCover =
        primary.coverUrl?.trim() ||
        group.find((g) => g.coverUrl?.trim())?.coverUrl?.trim() ||
        null;
      const mergedGenres = mergeCatalogGenres(group.map((g) => g.genres));
      const mergedCoop = group.some((g) => g.coop);
      const mergedMaxCoop = Math.min(64, Math.max(1, ...group.map((g) => g.maxCoopPlayers || 1)));
      const mergedHours = Math.min(5000, Math.max(0, ...group.map((g) => g.estimatedHours || 0)));
      const bestYear =
        group.find(
          (g) =>
            g.releaseYear >= 1970 &&
            g.releaseYear <= 2100 &&
            g.genres.some((gen) => gen.toLowerCase() !== 'steam'),
        )?.releaseYear ?? Math.min(2100, Math.max(1970, primary.releaseYear || 2024));

      const fields: Record<string, unknown> = {
        copies: mergedCopies,
        genres: mergedGenres,
        releaseYear: bestYear,
        coop: mergedCoop,
        maxCoopPlayers: mergedMaxCoop,
        estimatedHours: mergedHours,
        updatedAt: serverTimestamp(),
      };
      if (bestCover) fields.coverUrl = bestCover.slice(0, 500);

      updatesToApply.push({ id: primary.id, fields });
      mergedGroupsCount++;

      for (const dup of secondaries) {
        if (isAdmin || dup.createdByUid === uid) {
          deletesToApply.push(dup.id);
        } else {
          skippedPermissionCount++;
        }
      }
    }

    for (let i = 0; i < updatesToApply.length; i += 150) {
      const chunk = updatesToApply.slice(i, i + 150);
      try {
        const batch = writeBatch(db);
        for (const item of chunk) batch.update(doc(gamesCol, item.id), item.fields);
        await batch.commit();
      } catch {
        for (const item of chunk) {
          try {
            await updateDoc(doc(gamesCol, item.id), item.fields);
          } catch {
            // continue
          }
        }
      }
    }

    for (let i = 0; i < deletesToApply.length; i += 150) {
      const chunk = deletesToApply.slice(i, i + 150);
      try {
        const batch = writeBatch(db);
        for (const id of chunk) batch.delete(doc(gamesCol, id));
        await batch.commit();
        deletedDuplicatesCount += chunk.length;
      } catch {
        for (const id of chunk) {
          try {
            await deleteDoc(doc(gamesCol, id));
            deletedDuplicatesCount++;
          } catch {
            skippedPermissionCount++;
          }
        }
      }
    }

    return { mergedGroupsCount, deletedDuplicatesCount, skippedPermissionCount };
  },

  async importSteamGamesBatch(
    family: Family,
    gamesToImport: SteamOwnedGameDto[],
    existingGames: CatalogGame[],
    linkedAccountId: string | null,
  ): Promise<{ added: number; linked: number }> {
    const { db, uid } = requireClients();
    const cleanAccountId = linkedAccountId?.trim() || null;
    const gamesCol = collection(db, 'families', family.id, 'games');

    // Query fresh catalog documents from Firestore to avoid stale local snapshots
    let liveGames = existingGames;
    try {
      const snap = await getDocs(query(gamesCol, where('memberUids', 'array-contains', uid)));
      const fresh = snap.docs.map((d) => mapRawCatalogGame(d.id, d.data()));
      if (fresh.length > 0 || existingGames.length === 0) liveGames = fresh;
    } catch {
      // fallback to existingGames
    }

    const existingByMergeKey = new Map<string, CatalogGame[]>();
    for (const g of liveGames) {
      const mKey = canonicalCatalogMergeKey(g.title || g.gameKey);
      const list = existingByMergeKey.get(mKey) ?? [];
      list.push(g);
      existingByMergeKey.set(mKey, list);
    }

    const seenMergeKeys = new Set<string>();
    const toCreate: Array<{
      key: string;
      cover: string;
      payload: Record<string, unknown>;
    }> = [];
    const toLink: Array<{
      id: string;
      fields: Record<string, unknown>;
    }> = [];

    const newCopy: GameCopy | null = cleanAccountId
      ? { accountId: cleanAccountId, platform: 'Steam', seats: 1 }
      : null;

    for (const g of gamesToImport) {
      const cleanTitle = g.name.trim().slice(0, 120);
      if (!cleanTitle) continue;
      const key = normalizeGameKey(cleanTitle);
      const mergeKey = canonicalCatalogMergeKey(cleanTitle);
      if (seenMergeKeys.has(mergeKey)) continue;
      seenMergeKeys.add(mergeKey);

      const cover = (
        g.cover_url?.trim() ||
        `https://shared.fastly.steamstatic.com/store_item_assets/steam/apps/${g.appid}/header.jpg`
      ).slice(0, 500);

      const matches = existingByMergeKey.get(mergeKey) ?? [];
      if (matches.length > 0) {
        if (newCopy) {
          const alreadyHasAccount = matches.some((m) =>
            m.copies.some((c) => c.accountId === newCopy.accountId),
          );
          const primary = pickPrimaryCatalogDoc(matches);
          const uniquePrimaryCopies = mergeUniqueGameCopies(primary.copies);
          if (!alreadyHasAccount && uniquePrimaryCopies.length < 20) {
            const nextCopies = mergeUniqueGameCopies([...uniquePrimaryCopies, newCopy]);
            const fields: Record<string, unknown> = {
              copies: nextCopies,
              updatedAt: serverTimestamp(),
            };
            if (!primary.coverUrl?.trim() && cover) fields.coverUrl = cover;
            toLink.push({ id: primary.id, fields });
          }
        }
      } else {
        const payload: Record<string, unknown> = {
          memberUids: family.memberUids,
          gameKey: key,
          title: cleanTitle,
          genres: ['Steam'],
          releaseYear: 2024,
          coop: false,
          maxCoopPlayers: 1,
          estimatedHours: Math.min(5000, Math.max(0, Math.floor((g.playtime_forever || 0) / 60))),
          copies: newCopy ? [newCopy] : [],
          coverUrl: cover,
          createdByUid: uid,
          createdAt: serverTimestamp(),
          updatedAt: serverTimestamp(),
        };
        toCreate.push({ key, cover, payload });
      }
    }

    let added = 0;
    let linked = 0;

    for (let i = 0; i < toCreate.length; i += 150) {
      const chunk = toCreate.slice(i, i + 150);
      try {
        const batch = writeBatch(db);
        for (const item of chunk) batch.set(doc(gamesCol, item.key), item.payload);
        await batch.commit();
        added += chunk.length;
      } catch {
        for (const item of chunk) {
          const ref = doc(gamesCol, item.key);
          try {
            await setDoc(ref, item.payload);
            added++;
          } catch {
            if (newCopy) {
              const exSnap = await getDoc(ref).catch(() => null);
              if (exSnap?.exists()) {
                const exGame = mapRawCatalogGame(exSnap.id, exSnap.data());
                const merged = mergeUniqueGameCopies([...exGame.copies, newCopy]);
                const upd: Record<string, unknown> = {
                  copies: merged,
                  updatedAt: serverTimestamp(),
                };
                if (!exGame.coverUrl?.trim() && item.cover) upd.coverUrl = item.cover;
                try {
                  await updateDoc(ref, upd);
                  linked++;
                } catch {
                  // continue
                }
              }
            }
          }
        }
      }
    }

    for (let i = 0; i < toLink.length; i += 150) {
      const chunk = toLink.slice(i, i + 150);
      try {
        const batch = writeBatch(db);
        for (const item of chunk) batch.update(doc(gamesCol, item.id), item.fields);
        await batch.commit();
        linked += chunk.length;
      } catch {
        for (const item of chunk) {
          try {
            await updateDoc(doc(gamesCol, item.id), item.fields);
            linked++;
          } catch {
            // continue
          }
        }
      }
    }

    return { added, linked };
  },

  async resetCatalogGamesByPlatform(
    family: Family,
    accounts: SharedAccount[],
    platformFilter: string,
  ): Promise<CatalogResetSummary> {
    const { db, uid } = requireClients();
    if (getMemberRole(family, uid) !== 'ADMIN') {
      throw new Error('Apenas administradores podem resetar jogos por plataforma.');
    }

    const cleanFilter = platformFilter.trim();
    if (!cleanFilter) throw new Error('Selecione uma plataforma para resetar.');
    const isAll = cleanFilter === 'ALL';
    const isSteamFilter = !isAll && normalizePlatformBucket(cleanFilter) === 'steam';

    const matchingAccountIds = new Set(
      accounts.filter((a) => accountMatchesPlatform(a, cleanFilter)).map((a) => a.id),
    );

    const isMatchingCopy = (c: GameCopy) =>
      isAll || matchesCatalogPlatform(c.platform, cleanFilter) || matchingAccountIds.has(c.accountId);

    const gamesCol = collection(db, 'families', family.id, 'games');
    const snap = await getDocs(query(gamesCol, where('memberUids', 'array-contains', uid)));

    const toDeleteIds: string[] = [];
    const toUnlink: Array<{ id: string; copies: GameCopy[] }> = [];

    for (const d of snap.docs) {
      const data = d.data();
      if (isAll) {
        toDeleteIds.push(d.id);
        continue;
      }
      const copies: GameCopy[] = Array.isArray(data.copies)
        ? data.copies.map((c: Record<string, unknown>) => ({
            accountId: String(c.accountId ?? ''),
            platform: String(c.platform ?? 'Steam'),
            seats: Math.max(1, Number(c.seats ?? 1)),
          }))
        : [];
      const genres = Array.isArray(data.genres) ? data.genres.map(String) : [];
      const coverUrl = typeof data.coverUrl === 'string' ? data.coverUrl : '';

      const matchedCopies = copies.filter(isMatchingCopy);
      const remainingCopies = copies.filter((c) => !isMatchingCopy(c));

      const legacySteam =
        isSteamFilter &&
        ((genres.length === 1 && genres[0].toLowerCase() === 'steam') ||
          coverUrl.toLowerCase().includes('steamstatic.com'));
      const legacyPlatformGenre =
        genres.length === 1 && matchesCatalogPlatform(genres[0], cleanFilter);

      if (remainingCopies.length > 0 && matchedCopies.length > 0) {
        toUnlink.push({ id: d.id, copies: remainingCopies });
      } else if (
        remainingCopies.length === 0 &&
        (matchedCopies.length > 0 || (copies.length === 0 && (legacySteam || legacyPlatformGenre)))
      ) {
        toDeleteIds.push(d.id);
      }
    }

    let deletedGamesCount = 0;
    for (let i = 0; i < toDeleteIds.length; i += 150) {
      const chunk = toDeleteIds.slice(i, i + 150);
      try {
        const batch = writeBatch(db);
        for (const id of chunk) batch.delete(doc(gamesCol, id));
        await batch.commit();
        deletedGamesCount += chunk.length;
      } catch {
        for (const id of chunk) {
          try {
            await deleteDoc(doc(gamesCol, id));
            deletedGamesCount++;
          } catch {
            // continue with remaining docs
          }
        }
      }
    }

    let unlinkedGamesCount = 0;
    for (let i = 0; i < toUnlink.length; i += 150) {
      const chunk = toUnlink.slice(i, i + 150);
      try {
        const batch = writeBatch(db);
        for (const item of chunk) {
          batch.update(doc(gamesCol, item.id), {
            copies: item.copies.map((c) => ({
              accountId: c.accountId,
              platform: c.platform || 'Steam',
              seats: Math.max(1, c.seats || 1),
            })),
            updatedAt: serverTimestamp(),
          });
        }
        await batch.commit();
        unlinkedGamesCount += chunk.length;
      } catch {
        for (const item of chunk) {
          try {
            await updateDoc(doc(gamesCol, item.id), {
              copies: item.copies.map((c) => ({
                accountId: c.accountId,
                platform: c.platform || 'Steam',
                seats: Math.max(1, c.seats || 1),
              })),
              updatedAt: serverTimestamp(),
            });
            unlinkedGamesCount++;
          } catch {
            // continue with remaining docs
          }
        }
      }
    }

    return { deletedGamesCount, unlinkedGamesCount };
  },

  async resetCatalogGamesByPlayer(
    family: Family,
    accounts: SharedAccount[],
    targetUid: string,
  ): Promise<CatalogResetSummary> {
    const { db, uid } = requireClients();
    const isAdmin = getMemberRole(family, uid) === 'ADMIN';
    if (!isAdmin && targetUid !== uid) {
      throw new Error('Apenas administradores podem resetar jogos de outro jogador.');
    }

    const playerAccountIds = new Set(
      accounts.filter((a) => a.ownerId === targetUid).map((a) => a.id),
    );

    const gamesCol = collection(db, 'families', family.id, 'games');
    const snap = await getDocs(query(gamesCol, where('memberUids', 'array-contains', uid)));

    const toDeleteIds: string[] = [];
    const toUnlink: Array<{ id: string; copies: GameCopy[] }> = [];

    for (const d of snap.docs) {
      const data = d.data();
      const createdByUid = String(data.createdByUid ?? '');
      const copies: GameCopy[] = Array.isArray(data.copies)
        ? data.copies.map((c: Record<string, unknown>) => ({
            accountId: String(c.accountId ?? ''),
            platform: String(c.platform ?? 'Steam'),
            seats: Math.max(1, Number(c.seats ?? 1)),
          }))
        : [];

      const playerCopies = copies.filter((c) => playerAccountIds.has(c.accountId));
      const otherCopies = copies.filter((c) => !playerAccountIds.has(c.accountId));

      if (otherCopies.length > 0 && playerCopies.length > 0) {
        toUnlink.push({ id: d.id, copies: otherCopies });
      } else if (
        otherCopies.length === 0 &&
        (playerCopies.length > 0 || (copies.length === 0 && createdByUid === targetUid))
      ) {
        if (isAdmin || createdByUid === uid) {
          toDeleteIds.push(d.id);
        } else {
          toUnlink.push({ id: d.id, copies: [] });
        }
      }
    }

    let deletedGamesCount = 0;
    for (let i = 0; i < toDeleteIds.length; i += 150) {
      const chunk = toDeleteIds.slice(i, i + 150);
      try {
        const batch = writeBatch(db);
        for (const id of chunk) batch.delete(doc(gamesCol, id));
        await batch.commit();
        deletedGamesCount += chunk.length;
      } catch {
        for (const id of chunk) {
          try {
            await deleteDoc(doc(gamesCol, id));
            deletedGamesCount++;
          } catch {
            // continue
          }
        }
      }
    }

    let unlinkedGamesCount = 0;
    for (let i = 0; i < toUnlink.length; i += 150) {
      const chunk = toUnlink.slice(i, i + 150);
      try {
        const batch = writeBatch(db);
        for (const item of chunk) {
          batch.update(doc(gamesCol, item.id), {
            copies: item.copies.map((c) => ({
              accountId: c.accountId,
              platform: c.platform || 'Steam',
              seats: Math.max(1, c.seats || 1),
            })),
            updatedAt: serverTimestamp(),
          });
        }
        await batch.commit();
        unlinkedGamesCount += chunk.length;
      } catch {
        for (const item of chunk) {
          try {
            await updateDoc(doc(gamesCol, item.id), {
              copies: item.copies.map((c) => ({
                accountId: c.accountId,
                platform: c.platform || 'Steam',
                seats: Math.max(1, c.seats || 1),
              })),
              updatedAt: serverTimestamp(),
            });
            unlinkedGamesCount++;
          } catch {
            // continue
          }
        }
      }
    }

    return { deletedGamesCount, unlinkedGamesCount };
  },

  async createScheduledEvent(
    family: Family,
    type: EventType,
    title: string,
    accountId: string | null,
    gameId: string | null,
    startAtMillis: number,
    durationMinutes: number,
    voiceChannel: string | null,
  ): Promise<void> {
    const { db, uid } = requireClients();
    const cleanTitle = title.trim().slice(0, 100);
    if (!cleanTitle) throw new Error('Informe o título do agendamento.');

    const evRef = doc(collection(db, 'families', family.id, 'scheduled_events'));
    const chatRef = doc(collection(db, 'families', family.id, 'chat_messages'));

    const evPayload: Record<string, unknown> = {
      memberUids: family.memberUids,
      type,
      title: cleanTitle,
      startAt: Timestamp.fromMillis(startAtMillis),
      durationMinutes: Math.min(1440, Math.max(15, Math.round(durationMinutes))),
      rsvps: { [uid]: 'GOING' },
      createdByUid: uid,
      createdAt: serverTimestamp(),
      updatedAt: serverTimestamp(),
    };
    if (accountId?.trim()) evPayload.accountId = accountId.trim();
    if (gameId?.trim()) evPayload.gameId = gameId.trim();
    if (voiceChannel?.trim()) evPayload.voiceChannel = voiceChannel.trim().slice(0, 80);

    const batch = writeBatch(db);
    batch.set(evRef, evPayload);
    batch.set(chatRef, {
      memberUids: family.memberUids,
      senderId: uid,
      category: 'EVENT',
      cardType: 'event_card',
      text: `Novo agendamento: ${cleanTitle}`,
      metadata: { eventId: evRef.id },
      reactions: {},
      createdAt: serverTimestamp(),
      updatedAt: serverTimestamp(),
    });
    await batch.commit();
  },

  async setEventRsvp(familyId: string, event: ScheduledEvent, rsvp: RsvpStatus): Promise<void> {
    const { db, uid } = requireClients();
    await updateDoc(doc(db, 'families', familyId, 'scheduled_events', event.id), {
      rsvps: { ...event.rsvps, [uid]: rsvp },
      updatedAt: serverTimestamp(),
    });
  },

  async createWishlistFolder(
    family: Family,
    name: string,
    emoji: string,
    scope: WishlistScope,
    participantUids: string[],
  ): Promise<void> {
    const { db, uid } = requireClients();
    const ref = doc(collection(db, 'families', family.id, 'wishlist_folders'));
    await setDoc(ref, {
      memberUids: family.memberUids,
      name: (name.trim() || 'Nova Lista').slice(0, 60),
      emoji: (emoji.trim() || '🎯').slice(0, 12),
      scope,
      participantUids:
        scope === 'FAMILY'
          ? family.memberUids
          : participantUids.length > 0
            ? Array.from(new Set(participantUids))
            : [uid],
      createdByUid: uid,
      createdAt: serverTimestamp(),
      updatedAt: serverTimestamp(),
    });
  },

  async addWishlistItem(
    family: Family,
    folderId: string,
    title: string,
    platform: string,
    estimatedPriceCents: number,
    targetPriceCents: number,
    lowestHistoryCents: number,
    coverUrl: string | null,
  ): Promise<void> {
    const { db, uid } = requireClients();
    const cleanTitle = title.trim().slice(0, 120);
    if (!cleanTitle) throw new Error('Informe o título do jogo.');
    const ref = doc(collection(db, 'families', family.id, 'wishlist_items'));
    const clampCents = (c: number) => Math.min(10_000_000, Math.max(0, Math.round(c || 0)));
    const payload: Record<string, unknown> = {
      memberUids: family.memberUids,
      folderId,
      title: cleanTitle,
      platform: (platform.trim() || 'Steam').slice(0, 40),
      estimatedPriceCents: clampCents(estimatedPriceCents),
      targetPriceCents: clampCents(targetPriceCents),
      lowestHistoryCents: clampCents(lowestHistoryCents),
      votes: { [uid]: 'FIRE' },
      status: 'OPEN',
      addedByUid: uid,
      createdAt: serverTimestamp(),
      updatedAt: serverTimestamp(),
    };
    if (coverUrl?.trim()) payload.coverUrl = coverUrl.trim().slice(0, 500);
    await setDoc(ref, payload);
  },

  async toggleWishlistVote(familyId: string, item: WishlistItem, vote: WishlistVote): Promise<void> {
    const { db, uid } = requireClients();
    const updated = { ...(item.votes ?? {}) };
    if (updated[uid] === vote) delete updated[uid];
    else updated[uid] = vote;
    await updateDoc(doc(db, 'families', familyId, 'wishlist_items', item.id), {
      votes: updated,
      updatedAt: serverTimestamp(),
    });
  },

  async deleteWishlistItem(familyId: string, itemId: string): Promise<void> {
    const { db } = requireClients();
    await deleteDoc(doc(db, 'families', familyId, 'wishlist_items', itemId));
  },

  async deleteWishlistFolder(
    family: Family,
    folderId: string,
    folderItems: WishlistItem[],
  ): Promise<void> {
    const { db, uid } = requireClients();
    const isAdmin = getMemberRole(family, uid) === 'ADMIN';
    const deletable = folderItems.filter(
      (it) => it.folderId === folderId && (isAdmin || it.addedByUid === uid),
    );
    for (let i = 0; i < deletable.length; i += 200) {
      const chunk = deletable.slice(i, i + 200);
      const batch = writeBatch(db);
      for (const it of chunk) {
        batch.delete(doc(db, 'families', family.id, 'wishlist_items', it.id));
      }
      await batch.commit();
    }
    await deleteDoc(doc(db, 'families', family.id, 'wishlist_folders', folderId));
  },

  async startCrowdfundGoal(
    family: Family,
    item: WishlistItem,
    targetAccountId: string,
    buyerId: string,
    totalCents: number,
    participantUids: string[],
    percentagesByUid?: Record<string, number> | null,
  ): Promise<void> {
    const { db, uid } = requireClients();
    const clamped = Math.min(10_000_000, Math.max(1, Math.round(totalCents)));
    const participants = WishlistEngine.buildParticipants(
      participantUids,
      clamped,
      buyerId,
      percentagesByUid,
    ).map((p) => {
      const m: Record<string, unknown> = {
        userId: p.userId,
        shareCents: p.shareCents,
        paid: p.paid,
      };
      if (p.sharePercent != null && p.sharePercent > 0) m.sharePercent = p.sharePercent;
      return m;
    });

    const goalRef = doc(collection(db, 'families', family.id, 'crowdfund_goals'));
    const chatRef = doc(collection(db, 'families', family.id, 'chat_messages'));

    const payload: Record<string, unknown> = {
      memberUids: family.memberUids,
      wishlistItemId: item.id,
      gameTitle: item.title.slice(0, 120),
      targetAccountId,
      buyerId,
      totalCents: clamped,
      participants,
      status: 'OPEN',
      createdByUid: uid,
      createdAt: serverTimestamp(),
      updatedAt: serverTimestamp(),
    };
    if (item.coverUrl?.trim()) payload.coverUrl = item.coverUrl.trim().slice(0, 500);

    const batch = writeBatch(db);
    batch.set(goalRef, payload);
    batch.update(doc(db, 'families', family.id, 'wishlist_items', item.id), {
      status: 'CROWDFUNDING',
      updatedAt: serverTimestamp(),
    });
    batch.set(chatRef, {
      memberUids: family.memberUids,
      senderId: uid,
      category: 'CROWDFUND',
      cardType: 'crowdfund_card',
      text: `Rateio de jogo aberto para ${item.title}!`,
      metadata: { crowdfundId: goalRef.id },
      reactions: {},
      createdAt: serverTimestamp(),
      updatedAt: serverTimestamp(),
    });
    await batch.commit();
  },

  async startDirectGameSplit(
    family: Family,
    gameTitle: string,
    coverUrl: string | null,
    targetAccountId: string,
    buyerId: string,
    totalCents: number,
    participantUids: string[],
    percentagesByUid?: Record<string, number> | null,
  ): Promise<void> {
    const { db, uid } = requireClients();
    const cleanTitle = gameTitle.trim().slice(0, 120);
    if (!cleanTitle) throw new Error('Informe o nome do jogo.');
    const clamped = Math.min(10_000_000, Math.max(1, Math.round(totalCents)));
    const participants = WishlistEngine.buildParticipants(
      participantUids,
      clamped,
      buyerId,
      percentagesByUid,
    ).map((p) => {
      const m: Record<string, unknown> = {
        userId: p.userId,
        shareCents: p.shareCents,
        paid: p.paid,
      };
      if (p.sharePercent != null && p.sharePercent > 0) m.sharePercent = p.sharePercent;
      return m;
    });

    const goalRef = doc(collection(db, 'families', family.id, 'crowdfund_goals'));
    const chatRef = doc(collection(db, 'families', family.id, 'chat_messages'));

    const payload: Record<string, unknown> = {
      memberUids: family.memberUids,
      wishlistItemId: `direct_${goalRef.id}`,
      gameTitle: cleanTitle,
      targetAccountId,
      buyerId,
      totalCents: clamped,
      participants,
      status: 'OPEN',
      createdByUid: uid,
      createdAt: serverTimestamp(),
      updatedAt: serverTimestamp(),
    };
    if (coverUrl?.trim()) payload.coverUrl = coverUrl.trim().slice(0, 500);

    const batch = writeBatch(db);
    batch.set(goalRef, payload);
    batch.set(chatRef, {
      memberUids: family.memberUids,
      senderId: uid,
      category: 'CROWDFUND',
      cardType: 'crowdfund_card',
      text: `Novo rateio de jogo aberto para ${cleanTitle}!`,
      metadata: { crowdfundId: goalRef.id },
      reactions: {},
      createdAt: serverTimestamp(),
      updatedAt: serverTimestamp(),
    });
    await batch.commit();
  },

  async toggleCrowdfundSharePaid(
    familyId: string,
    goal: CrowdfundGoal,
    participantUid: string,
  ): Promise<void> {
    const { db } = requireClients();
    const updated = goal.participants.map((p) => {
      const nextPaid = p.userId === participantUid ? !p.paid : p.paid;
      const m: Record<string, unknown> = {
        userId: p.userId,
        shareCents: p.shareCents,
        paid: nextPaid,
      };
      if (p.sharePercent != null && p.sharePercent > 0) m.sharePercent = p.sharePercent;
      return m;
    });
    await updateDoc(doc(db, 'families', familyId, 'crowdfund_goals', goal.id), {
      participants: updated,
      updatedAt: serverTimestamp(),
    });
  },

  async joinCrowdfundGoal(familyId: string, goalId: string): Promise<void> {
    const { db, uid } = requireClients();
    const goalRef = doc(db, 'families', familyId, 'crowdfund_goals', goalId);
    await runTransaction(db, async (tx) => {
      const snap = await tx.get(goalRef);
      if (!snap.exists()) throw new Error('Vaquinha não encontrada.');
      const d = snap.data() as Record<string, unknown>;
      if (String(d.status ?? 'OPEN') !== 'OPEN') {
        throw new Error('Esta vaquinha já foi encerrada.');
      }
      const existing = Array.isArray(d.participants)
        ? d.participants.map((p: Record<string, unknown>) => ({
            userId: String(p.userId ?? ''),
            shareCents: Number(p.shareCents ?? 0),
            paid: Boolean(p.paid),
            sharePercent: typeof p.sharePercent === 'number' ? p.sharePercent : null,
          }))
        : [];
      if (existing.some((p) => p.userId === uid)) return;
      const next = WishlistEngine.recomputeParticipantsForJoin(
        existing,
        Math.max(1, Number(d.totalCents ?? 1)),
        String(d.buyerId ?? ''),
        uid,
      ).map((p) => {
        const m: Record<string, unknown> = {
          userId: p.userId,
          shareCents: p.shareCents,
          paid: p.paid,
        };
        if (p.sharePercent != null && p.sharePercent > 0) m.sharePercent = p.sharePercent;
        return m;
      });
      tx.update(goalRef, {
        participants: next,
        updatedAt: serverTimestamp(),
      });
    });
  },

  async leaveCrowdfundGoal(familyId: string, goalId: string): Promise<void> {
    const { db, uid } = requireClients();
    const goalRef = doc(db, 'families', familyId, 'crowdfund_goals', goalId);
    await runTransaction(db, async (tx) => {
      const snap = await tx.get(goalRef);
      if (!snap.exists()) throw new Error('Vaquinha não encontrada.');
      const d = snap.data() as Record<string, unknown>;
      if (String(d.status ?? 'OPEN') !== 'OPEN') {
        throw new Error('Esta vaquinha já foi encerrada.');
      }
      const existing = Array.isArray(d.participants)
        ? d.participants.map((p: Record<string, unknown>) => ({
            userId: String(p.userId ?? ''),
            shareCents: Number(p.shareCents ?? 0),
            paid: Boolean(p.paid),
            sharePercent: typeof p.sharePercent === 'number' ? p.sharePercent : null,
          }))
        : [];
      if (!existing.some((p) => p.userId === uid)) return;
      if (existing.length <= 1) {
        throw new Error('Você é o único participante. Exclua a vaquinha se quiser cancelar.');
      }
      const next = WishlistEngine.recomputeParticipantsForLeave(
        existing,
        Math.max(1, Number(d.totalCents ?? 1)),
        String(d.buyerId ?? ''),
        uid,
      );
      if (next.length === 0) {
        throw new Error('Você é o único participante. Exclua a vaquinha se quiser cancelar.');
      }
      const serialized = next.map((p) => {
        const m: Record<string, unknown> = {
          userId: p.userId,
          shareCents: p.shareCents,
          paid: p.paid,
        };
        if (p.sharePercent != null && p.sharePercent > 0) m.sharePercent = p.sharePercent;
        return m;
      });
      tx.update(goalRef, {
        participants: serialized,
        updatedAt: serverTimestamp(),
      });
    });
  },

  async deleteCrowdfundGoal(familyId: string, goal: CrowdfundGoal): Promise<void> {
    const { db } = requireClients();
    const goalRef = doc(db, 'families', familyId, 'crowdfund_goals', goal.id);
    const hasRealWishlistItem =
      Boolean(goal.wishlistItemId?.trim()) && !goal.wishlistItemId.startsWith('direct_');
    const itemRef = hasRealWishlistItem
      ? doc(db, 'families', familyId, 'wishlist_items', goal.wishlistItemId)
      : null;
    await runTransaction(db, async (tx) => {
      const gSnap = await tx.get(goalRef);
      if (!gSnap.exists()) return;
      const isOpen = String(gSnap.data().status ?? '') === 'OPEN';
      const itemSnap = isOpen && itemRef ? await tx.get(itemRef) : null;
      if (
        itemRef &&
        itemSnap?.exists() &&
        String(itemSnap.data().status ?? '') === 'CROWDFUNDING'
      ) {
        tx.update(itemRef, {
          status: 'OPEN',
          updatedAt: serverTimestamp(),
        });
      }
      tx.delete(goalRef);
    });
  },

  async completeCrowdfundAndMigrateAtomic(
    family: Family,
    goal: CrowdfundGoal,
    targetPlatform: string,
  ): Promise<void> {
    const { db, uid } = requireClients();
    const goalRef = doc(db, 'families', family.id, 'crowdfund_goals', goal.id);
    const itemRef = goal.wishlistItemId
      ? doc(db, 'families', family.id, 'wishlist_items', goal.wishlistItemId)
      : null;
    const gamesCol = collection(db, 'families', family.id, 'games');
    const gameKey = normalizeGameKey(goal.gameTitle);
    const mergeKey = canonicalCatalogMergeKey(goal.gameTitle);
    let existingMatch: CatalogGame | null = null;
    try {
      const snap = await getDocs(query(gamesCol, where('memberUids', 'array-contains', uid)));
      const matches = snap.docs
        .map((d) => mapRawCatalogGame(d.id, d.data()))
        .filter((g) => canonicalCatalogMergeKey(g.title || g.gameKey) === mergeKey);
      if (matches.length > 0) existingMatch = pickPrimaryCatalogDoc(matches);
    } catch {
      existingMatch = null;
    }

    const gameRef = doc(gamesCol, existingMatch?.id ?? gameKey);
    const chatRef = doc(collection(db, 'families', family.id, 'chat_messages'));
    const newCopy: GameCopy = {
      accountId: goal.targetAccountId,
      platform: targetPlatform || 'Steam',
      seats: 1,
    };

    await runTransaction(db, async (tx) => {
      const goalSnap = await tx.get(goalRef);
      if (!goalSnap.exists() || goalSnap.data()?.status !== 'OPEN') {
        throw new Error('Vaquinha já finalizada ou cancelada.');
      }
      const itemSnap = itemRef ? await tx.get(itemRef) : null;
      const existingGameSnap = await tx.get(gameRef);

      const allPaid = goal.participants.map((p) => {
        const m: Record<string, unknown> = {
          userId: p.userId,
          shareCents: p.shareCents,
          paid: true,
        };
        if (p.sharePercent != null && p.sharePercent > 0) m.sharePercent = p.sharePercent;
        return m;
      });

      tx.update(goalRef, {
        participants: allPaid,
        status: 'COMPLETED',
        updatedAt: serverTimestamp(),
      });

      if (itemRef && itemSnap?.exists()) {
        tx.update(itemRef, { status: 'BOUGHT', updatedAt: serverTimestamp() });
      }

      if (existingGameSnap.exists()) {
        const existingGame = mapRawCatalogGame(existingGameSnap.id, existingGameSnap.data());
        const mergedCopies = mergeUniqueGameCopies([...existingGame.copies, newCopy]);
        const upd: Record<string, unknown> = {
          copies: mergedCopies,
          updatedAt: serverTimestamp(),
        };
        if (!existingGame.coverUrl?.trim() && goal.coverUrl?.trim()) {
          upd.coverUrl = goal.coverUrl.trim().slice(0, 500);
        }
        tx.update(gameRef, upd);
      } else {
        const gamePayload: Record<string, unknown> = {
          memberUids: family.memberUids,
          gameKey,
          title: goal.gameTitle.slice(0, 120),
          genres: [],
          releaseYear: new Date().getFullYear(),
          coop: false,
          maxCoopPlayers: 1,
          estimatedHours: 0,
          copies: [newCopy],
          createdByUid: uid,
          createdAt: serverTimestamp(),
          updatedAt: serverTimestamp(),
        };
        if (goal.coverUrl?.trim()) gamePayload.coverUrl = goal.coverUrl.trim().slice(0, 500);
        tx.set(gameRef, gamePayload);
      }

      tx.set(chatRef, {
        memberUids: family.memberUids,
        senderId: uid,
        category: 'CROWDFUND',
        cardType: 'NONE',
        text: `Vaquinha de ${goal.gameTitle} concluída! Jogo adicionado ao Catálogo da Família.`,
        metadata: { crowdfundId: goal.id, gameId: gameRef.id },
        reactions: {},
        createdAt: serverTimestamp(),
        updatedAt: serverTimestamp(),
      });
    });
  },

  async addSubscription(
    family: Family,
    name: string,
    billingCycle: BillingCycle,
    costCents: number,
    payerId: string,
    participants: string[],
    participantShares?: Record<string, number> | null,
  ): Promise<void> {
    const { db } = requireClients();
    const cleanParticipants = Array.from(new Set(participants.filter(Boolean)));
    const finalParticipants = cleanParticipants.length > 0 ? cleanParticipants : [payerId];
    const cleanShares: Record<string, number> = {};
    if (participantShares) {
      for (const [k, v] of Object.entries(participantShares)) {
        if (finalParticipants.includes(k) && typeof v === 'number' && Number.isFinite(v) && v > 0) {
          cleanShares[k] = v;
        }
      }
    }

    const ref = doc(collection(db, 'families', family.id, 'subscriptions'));
    const payload: Record<string, unknown> = {
      memberUids: family.memberUids,
      name: name.trim().slice(0, 80),
      billingCycle,
      costCents: Math.min(10_000_000, Math.max(1, Math.round(costCents))),
      payerId,
      participants: finalParticipants,
      manualLastUsedAt: Timestamp.now(),
      createdAt: serverTimestamp(),
      updatedAt: serverTimestamp(),
    };
    if (Object.keys(cleanShares).length > 0) {
      payload.participantShares = cleanShares;
    }
    await setDoc(ref, payload);
  },

  async markSubscriptionUsedToday(familyId: string, subId: string): Promise<void> {
    const { db } = requireClients();
    await updateDoc(doc(db, 'families', familyId, 'subscriptions', subId), {
      manualLastUsedAt: Timestamp.now(),
      updatedAt: serverTimestamp(),
    });
  },

  async recordSettlementPayment(
    family: Family,
    monthKey: string,
    fromUserId: string,
    toUserId: string,
    amountCents: number,
  ): Promise<void> {
    const { db, uid } = requireClients();
    const ref = doc(collection(db, 'families', family.id, 'settlement_payments'));
    await setDoc(ref, {
      memberUids: family.memberUids,
      monthKey,
      fromUserId,
      toUserId,
      amountCents: Math.min(10_000_000, Math.max(1, Math.round(amountCents))),
      createdByUid: uid,
      createdAt: serverTimestamp(),
    });
  },

  async addPlayLog(
    family: Family,
    gameTitle: string,
    durationMinutes: number,
    source: PlayLogSource,
    accountId: string | null = null,
  ): Promise<void> {
    const { db, uid } = requireClients();
    const cleanTitle = gameTitle.trim().slice(0, 120);
    if (!cleanTitle) throw new Error('Informe o nome do jogo.');
    const ref = doc(collection(db, 'families', family.id, 'play_logs'));
    const payload: Record<string, unknown> = {
      memberUids: family.memberUids,
      userId: uid,
      gameKey: normalizeGameKey(cleanTitle),
      gameTitle: cleanTitle,
      source,
      durationMinutes: Math.min(50_000, Math.max(1, Math.round(durationMinutes))),
      wasOnTime: true,
      playedAt: Timestamp.now(),
      createdAt: serverTimestamp(),
    };
    if (accountId?.trim()) payload.accountId = accountId.trim();
    await setDoc(ref, payload);
  },

  async sendChatMessage(family: Family, rawText: string): Promise<void> {
    const { db, uid } = requireClients();
    const clean = rawText.trim().slice(0, 1000);
    if (!clean) return;
    const ref = doc(collection(db, 'families', family.id, 'chat_messages'));
    await setDoc(ref, {
      memberUids: family.memberUids,
      senderId: uid,
      category: 'MESSAGE',
      cardType: 'NONE',
      text: clean,
      metadata: {},
      reactions: {},
      createdAt: serverTimestamp(),
      updatedAt: serverTimestamp(),
    });
  },

  async toggleMessageReaction(familyId: string, msg: ChatMessage, emoji: string): Promise<void> {
    const { db, uid } = requireClients();
    const updated: Record<string, string[]> = {};
    for (const [k, list] of Object.entries(msg.reactions ?? {})) {
      updated[k] = [...list];
    }
    const existing = updated[emoji] ?? [];
    if (existing.includes(uid)) {
      const next = existing.filter((u) => u !== uid);
      if (next.length === 0) delete updated[emoji];
      else updated[emoji] = next;
    } else {
      updated[emoji] = [...existing, uid];
    }
    await updateDoc(doc(db, 'families', familyId, 'chat_messages', msg.id), {
      reactions: updated,
      updatedAt: serverTimestamp(),
    });
  },

  async markChatRead(family: Family): Promise<void> {
    const { db, uid } = requireClients();
    await setDoc(doc(db, 'families', family.id, 'read_states', uid), {
      memberUids: family.memberUids,
      userId: uid,
      lastReadChatAt: Timestamp.now(),
      updatedAt: serverTimestamp(),
    });
  },
};
