import React, { createContext, useCallback, useContext, useEffect, useMemo, useRef, useState } from 'react';
import {
  type AccountRuleProfile,
  type ActiveSession,
  type BillingCycle,
  type CatalogGame,
  type ChatMessage,
  type CrowdfundGoal,
  type DiscordConfig,
  type EventType,
  EMPTY_FAMILY_LIVE_BUNDLE,
  type Family,
  type FamilyLiveBundle,
  type GameCopy,
  type GameProgress,
  type GameStatus,
  type NotificationPreferences,
  type PersonalWishlistFolder,
  type PersonalWishlistItem,
  type QueueEntry,
  type RsvpStatus,
  type ScheduledEvent,
  type SharedAccount,
  type SocialPost,
  type SquadTab,
  type UserProfile,
  type WishlistFolder,
  type WishlistItem,
  type WishlistScope,
  type WishlistVote,
  canonicalCatalogMergeKey,
  getMemberRole,
  getMemberSnapshot,
  normalizeGameKey,
  parseDiscordConfig,
  parseQueueStatus,
  parseTwoFactorStatus,
  tsToMillis,
} from '../types/models';
import { formatBrlCents } from '../domain/settlementEngine';
import { SchedulingEngine } from '../domain/schedulingEngine';
import { coreRepository } from '../services/coreRepository';
import { operationsRepository } from '../services/operationsRepository';
import { socialFeedRepository } from '../services/socialFeedRepository';
import { preferencesStore } from '../services/preferencesStore';
import {
  discordWebhookClient,
  gameDatabaseClient,
  pushNotifyClient,
  steamWebApiClient,
  type SteamOwnedGameDto,
} from '../services/remoteClients';
import { tauriBridge } from '../services/tauriBridge';
import { type AppThemePresetId } from '../theme/themes';

export interface SquadVaultState {
  currentUserId: string;
  isLoading: boolean;
  themePresetId: AppThemePresetId;
  activeTab: SquadTab;
  userProfile: UserProfile | null;
  families: Family[];
  activeFamilyId: string | null;
  activeFamily: Family | null;
  globalGameProgress: GameProgress[];
  personalWishlists: PersonalWishlistFolder[];
  live: FamilyLiveBundle;
  isSyncingSteam: boolean;
  notificationPreferences: NotificationPreferences;
  unreadChatCount: number;
  pendingTwoFactorCount: number;
  myActiveOffersCount: number;
  otherFamiliesAlertCount: number;
  snackbar: string | null;
}

export interface SquadVaultActions {
  selectTab: (tab: SquadTab) => void;
  selectFamily: (familyId: string) => void;
  selectTheme: (presetId: AppThemePresetId) => void;
  showToast: (msg: string) => void;
  clearToast: () => void;
  setNotificationPref: (patch: Partial<NotificationPreferences>) => void;
  createFamily: (name: string, emoji: string, accentColorHex: string) => Promise<void>;
  joinFamily: (code: string) => Promise<void>;
  updateFamilySettings: (name: string, emoji: string, accentColorHex: string, discordConfig: DiscordConfig) => Promise<void>;
  regenerateInviteCode: () => Promise<void>;
  toggleMemberAdminRole: (targetUid: string) => Promise<void>;
  deleteActiveFamily: () => Promise<void>;
  leaveActiveFamily: () => Promise<void>;
  resetCatalogGamesByPlatform: (platformFilter: string) => Promise<void>;
  resetCatalogGamesByPlayer: (targetUid: string) => Promise<void>;
  updateProfile: (
    name: string,
    handle: string,
    avatarColorHex: string,
    pixKey: string,
    pixCity: string,
    steamId: string,
  ) => Promise<void>;
  deleteMyAccount: () => Promise<boolean>;
  addSharedAccount: (
    name: string,
    platform: string,
    profile: AccountRuleProfile,
    maxOnlineSlots: number,
    allowOfflineBypass: boolean,
    rulesNote: string | null,
  ) => Promise<void>;
  deleteSharedAccount: (accountId: string) => Promise<void>;
  checkInAccount: (
    account: SharedAccount,
    gameId: string | null,
    gameTitle: string | null,
    durationMinutes: number | null,
    offlineMode: boolean,
  ) => Promise<void>;
  checkOutSession: (account: SharedAccount, session: ActiveSession) => Promise<void>;
  joinQueue: (account: SharedAccount, gameId?: string | null) => Promise<void>;
  cancelQueue: (entryId: string) => Promise<void>;
  nudgeSession: (session: ActiveSession) => Promise<void>;
  confirmStillPlaying: (sessionId: string) => Promise<void>;
  requestTwoFactor: (account: SharedAccount) => Promise<void>;
  sendTwoFactorCode: (reqId: string, code: string) => Promise<void>;
  addCatalogGame: (
    title: string,
    genres: string[],
    releaseYear: number,
    coop: boolean,
    maxCoopPlayers: number,
    estimatedHours: number,
    copies: GameCopy[],
    coverUrl: string | null,
  ) => Promise<void>;
  deleteCatalogGame: (game: CatalogGame) => Promise<void>;
  linkAccountCopyToGame: (game: CatalogGame, account: SharedAccount) => Promise<void>;
  deduplicateCatalogGames: () => Promise<void>;
  saveGameProgress: (
    title: string,
    status: GameStatus,
    rating: number,
    review: string | null,
    wantCoop: boolean,
    existing: GameProgress | null,
  ) => Promise<void>;
  syncSteamPlaytime: () => Promise<void>;
  fetchSteamOwnedGames: (steamId: string) => Promise<SteamOwnedGameDto[]>;
  importSteamGamesToCatalog: (games: SteamOwnedGameDto[], linkedAccountId: string | null) => Promise<void>;
  createScheduledEvent: (
    type: EventType,
    title: string,
    accountId: string | null,
    gameId: string | null,
    startAtMillis: number,
    durationMinutes: number,
    voiceChannel: string | null,
  ) => Promise<void>;
  setEventRsvp: (event: ScheduledEvent, rsvp: RsvpStatus) => Promise<void>;
  createPersonalWishlistFolder: (name: string, emoji: string) => Promise<void>;
  deletePersonalWishlistFolder: (folder: PersonalWishlistFolder) => Promise<void>;
  addPersonalWishlistItem: (folder: PersonalWishlistFolder, item: Omit<PersonalWishlistItem, 'id'>) => Promise<void>;
  removePersonalWishlistItem: (folder: PersonalWishlistFolder, itemId: string, itemTitle: string) => Promise<void>;
  createFamilyWishlistFolder: (name: string, emoji: string, scope: WishlistScope, participantUids: string[]) => Promise<void>;
  deleteFamilyWishlistFolder: (folder: WishlistFolder) => Promise<void>;
  addWishlistItem: (
    folderId: string,
    title: string,
    platform: string,
    estimatedPriceCents: number,
    targetPriceCents: number,
    lowestHistoryCents: number,
    coverUrl: string | null,
  ) => Promise<void>;
  deleteWishlistItem: (item: WishlistItem) => Promise<void>;
  toggleWishlistVote: (item: WishlistItem, vote: WishlistVote) => Promise<void>;
  startCrowdfund: (
    item: WishlistItem,
    targetAccountId: string,
    buyerId: string,
    totalCents: number,
    participantUids: string[],
    percentagesByUid?: Record<string, number> | null,
  ) => Promise<void>;
  startDirectGameSplit: (
    gameTitle: string,
    coverUrl: string | null,
    targetAccountId: string,
    buyerId: string,
    totalCents: number,
    participantUids: string[],
    percentagesByUid?: Record<string, number> | null,
  ) => Promise<void>;
  toggleCrowdfundSharePaid: (goal: CrowdfundGoal, participantUid: string) => Promise<void>;
  joinCrowdfund: (goal: CrowdfundGoal) => Promise<void>;
  leaveCrowdfund: (goal: CrowdfundGoal) => Promise<void>;
  deleteCrowdfund: (goal: CrowdfundGoal) => Promise<void>;
  completeCrowdfundAndMigrate: (goal: CrowdfundGoal) => Promise<void>;
  addSubscription: (
    name: string,
    billingCycle: BillingCycle,
    costCents: number,
    payerId: string,
    participants: string[],
    participantShares?: Record<string, number> | null,
  ) => Promise<void>;
  markSubscriptionUsedToday: (subId: string) => Promise<void>;
  confirmSettlementPayment: (monthKey: string, fromUserId: string, toUserId: string, amountCents: number) => Promise<void>;
  addManualPlayLog: (gameTitle: string, durationMinutes: number) => Promise<void>;
  sendChatMessage: (text: string) => Promise<void>;
  toggleChatReaction: (msg: ChatMessage, emoji: string) => Promise<void>;
  markChatReadNow: () => Promise<void>;
  createSocialTextPost: (
    text: string,
    gameTitle?: string | null,
    gameCoverUrl?: string | null,
    wantCoop?: boolean,
  ) => Promise<void>;
  createSocialReviewPost: (
    gameTitle: string,
    status: GameStatus,
    rating: number,
    review: string,
    wantCoop: boolean,
    coverUrl?: string | null,
  ) => Promise<void>;
  publishExistingReviewsToFeed: () => Promise<void>;
  toggleSocialPostReaction: (post: SocialPost, emoji: string) => Promise<void>;
  addSocialPostComment: (post: SocialPost, text: string) => Promise<void>;
  deleteSocialPostComment: (post: SocialPost, commentId: string) => Promise<void>;
  deleteSocialPost: (postId: string) => Promise<void>;
  testDiscordWebhook: (url: string) => Promise<void>;
}

const SquadVaultContext = createContext<{ state: SquadVaultState; actions: SquadVaultActions } | null>(null);

export const SquadVaultProvider: React.FC<{
  userId: string;
  themePresetId: AppThemePresetId;
  onThemeChange: (id: AppThemePresetId) => void;
  children: React.ReactNode;
}> = ({ userId, themePresetId, onThemeChange, children }) => {
  const [isLoading, setIsLoading] = useState(true);
  const [activeTab, setActiveTab] = useState<SquadTab>('ACCOUNTS');
  const [userProfile, setUserProfile] = useState<UserProfile | null>(null);
  const [families, setFamilies] = useState<Family[]>([]);
  const [selectedFamilyId, setSelectedFamilyId] = useState<string | null>(() =>
    preferencesStore.getLastActiveFamilyId(),
  );
  const [globalGameProgress, setGlobalGameProgress] = useState<GameProgress[]>([]);
  const [personalWishlists, setPersonalWishlists] = useState<PersonalWishlistFolder[]>([]);
  const [live, setLive] = useState<FamilyLiveBundle>(EMPTY_FAMILY_LIVE_BUNDLE);
  const [isSyncingSteam, setIsSyncingSteam] = useState(false);
  const [notificationPreferences, setNotificationPreferences] = useState<NotificationPreferences>(() =>
    preferencesStore.getNotificationPreferences(),
  );
  const [snackbar, setSnackbar] = useState<string | null>(null);

  const toastTimerRef = useRef<number | null>(null);
  const showToast = useCallback((msg: string) => {
    setSnackbar(msg);
    if (toastTimerRef.current) window.clearTimeout(toastTimerRef.current);
    toastTimerRef.current = window.setTimeout(() => setSnackbar(null), 4000);
  }, []);

  const clearToast = useCallback(() => setSnackbar(null), []);

  // Ensure profile exists on login
  useEffect(() => {
    coreRepository.ensureUserProfileExists().catch((e) => {
      showToast(e?.message || 'Erro ao carregar perfil.');
    });
  }, [userId, showToast]);

  // Global Firestore streams
  useEffect(() => {
    setIsLoading(true);
    let loadedFamilies = false;
    let loadedProfile = false;
    const checkLoaded = () => {
      if (loadedFamilies && loadedProfile) setIsLoading(false);
    };
    const onErr = (err: Error) => {
      showToast(err.message || 'Erro ao sincronizar com o Firestore.');
      setIsLoading(false);
    };

    const unsubs = [
      coreRepository.observeUserProfile((p) => {
        setUserProfile(p);
        loadedProfile = true;
        checkLoaded();
      }, onErr),
      coreRepository.observeFamilies((fams) => {
        setFamilies(fams);
        loadedFamilies = true;
        checkLoaded();
      }, onErr),
      coreRepository.observeGlobalGameProgress(setGlobalGameProgress, onErr),
      coreRepository.observePersonalWishlists(setPersonalWishlists, onErr),
    ];

    const fallbackTimer = window.setTimeout(() => setIsLoading(false), 3500);
    return () => {
      window.clearTimeout(fallbackTimer);
      unsubs.forEach((u) => u());
    };
  }, [userId, showToast]);

  const activeFamily = useMemo(() => {
    if (families.length === 0) return null;
    if (selectedFamilyId) {
      const match = families.find((f) => f.id === selectedFamilyId);
      if (match) return match;
    }
    return families[0];
  }, [families, selectedFamilyId]);

  const activeFamilyId = activeFamily?.id ?? null;

  // Keep memberUids synced across subcollections whenever active family members change
  const lastSyncKeyRef = useRef<string>('');
  useEffect(() => {
    if (!activeFamily || activeFamily.memberUids.length <= 1) return;
    const key = `${activeFamily.id}:${[...activeFamily.memberUids].sort().join(',')}`;
    if (lastSyncKeyRef.current === key) return;
    lastSyncKeyRef.current = key;
    coreRepository.syncSubcollectionMemberUids(activeFamily).catch(() => {});
  }, [activeFamily]);

  // Sync user's existing game progress statuses into the active family's shared member_game_progress
  const lastProgSyncKeyRef = useRef<string>('');
  useEffect(() => {
    if (!activeFamily || globalGameProgress.length === 0) return;
    const key = `${activeFamily.id}:${globalGameProgress.length}`;
    if (lastProgSyncKeyRef.current === key) return;
    lastProgSyncKeyRef.current = key;
    socialFeedRepository
      .syncMyProgressToFamily(activeFamily, globalGameProgress, live.memberGameProgress)
      .catch(() => {});
  }, [activeFamily, globalGameProgress, live.memberGameProgress]);

  // Refs for native desktop notification diffing (prevents spamming on initial snapshot!)
  const seenChatIdsRef = useRef<Set<string> | null>(null);
  const seenTwoFaStateRef = useRef<Map<string, string> | null>(null);
  const seenNudgedSessionRef = useRef<Set<string> | null>(null);
  const seenOfferIdsRef = useRef<Set<string> | null>(null);
  const notifPrefsRef = useRef(notificationPreferences);
  notifPrefsRef.current = notificationPreferences;
  const activeFamilyRef = useRef(activeFamily);
  activeFamilyRef.current = activeFamily;

  // Economic per-family Firestore streams (ONLY active family)
  useEffect(() => {
    seenChatIdsRef.current = null;
    seenTwoFaStateRef.current = null;
    seenNudgedSessionRef.current = null;
    seenOfferIdsRef.current = null;

    if (!activeFamilyId) {
      setLive(EMPTY_FAMILY_LIVE_BUNDLE);
      return;
    }

    const onErr = (err: Error) => showToast(err.message || 'Erro de sincronização.');

    const unsubs = [
      operationsRepository.observeAccounts(
        activeFamilyId,
        (accounts) => setLive((prev) => ({ ...prev, accounts })),
        onErr,
      ),
      operationsRepository.observeGames(
        activeFamilyId,
        (games) => setLive((prev) => ({ ...prev, games })),
        onErr,
      ),
      operationsRepository.observeActiveSessions(
        activeFamilyId,
        (activeSessions) => {
          setLive((prev) => ({ ...prev, activeSessions }));
          // Native Windows notification if someone nudged MY active session
          const myNudged = activeSessions.filter(
            (s) => s.status === 'ACTIVE' && s.userId === userId && s.nudgedByUserId && s.nudgedByUserId !== userId,
          );
          if (seenNudgedSessionRef.current === null) {
            seenNudgedSessionRef.current = new Set(myNudged.map((s) => `${s.id}:${s.nudgedByUserId}`));
          } else if (notifPrefsRef.current.urgentEnabled) {
            for (const s of myNudged) {
              const key = `${s.id}:${s.nudgedByUserId}`;
              if (!seenNudgedSessionRef.current.has(key)) {
                seenNudgedSessionRef.current.add(key);
                const nudger = getMemberSnapshot(activeFamilyRef.current, s.nudgedByUserId!).name;
                tauriBridge.notifyDesktop(
                  'Cutucão na conta compartilhada!',
                  `${nudger} perguntou se você ainda está jogando. Confirme em até 10 min!`,
                );
              }
            }
          }
        },
        onErr,
      ),
      operationsRepository.observeQueueEntries(
        activeFamilyId,
        (queueEntries) => {
          setLive((prev) => ({ ...prev, queueEntries }));
          const now = Date.now();
          const myOffers = queueEntries.filter(
            (q) =>
              q.userId === userId &&
              parseQueueStatus(q.status) === 'OFFERED' &&
              (tsToMillis(q.offerExpiresAt) ?? Number.MAX_SAFE_INTEGER) > now,
          );
          if (seenOfferIdsRef.current === null) {
            seenOfferIdsRef.current = new Set(myOffers.map((q) => q.id));
          } else if (notifPrefsRef.current.urgentEnabled) {
            for (const q of myOffers) {
              if (!seenOfferIdsRef.current.has(q.id)) {
                seenOfferIdsRef.current.add(q.id);
                tauriBridge.notifyDesktop(
                  'Sua vez na fila!',
                  'Uma vaga de conta compartilhada foi liberada para você (10 min para assumir).',
                );
              }
            }
          }
        },
        onErr,
      ),
      operationsRepository.observeMyTwoFactorRequests(
        activeFamilyId,
        (twoFactorRequests) => {
          setLive((prev) => ({ ...prev, twoFactorRequests }));
          const now = Date.now();
          if (seenTwoFaStateRef.current === null) {
            seenTwoFaStateRef.current = new Map(twoFactorRequests.map((r) => [r.id, r.status]));
          } else if (notifPrefsRef.current.urgentEnabled) {
            for (const req of twoFactorRequests) {
              const prevSt = seenTwoFaStateRef.current.get(req.id);
              seenTwoFaStateRef.current.set(req.id, req.status);
              const exp = tsToMillis(req.expiresAt) ?? 0;
              if (exp <= now) continue;
              if (!prevSt && req.status === 'PENDING' && req.ownerId === userId) {
                const requester = getMemberSnapshot(activeFamilyRef.current, req.requesterId).name;
                tauriBridge.notifyDesktop(
                  'Pedido de código 2FA',
                  `${requester} pediu um código 2FA para acessar sua conta.`,
                );
              } else if (prevSt !== 'SENT' && req.status === 'SENT' && req.requesterId === userId) {
                const owner = getMemberSnapshot(activeFamilyRef.current, req.ownerId).name;
                tauriBridge.notifyDesktop(
                  'Código 2FA recebido!',
                  `${owner} enviou o código 2FA. Abra o SquadVault para copiar (expira em 5 min).`,
                );
              }
            }
          }
        },
        onErr,
      ),
      operationsRepository.observeScheduledEvents(
        activeFamilyId,
        (scheduledEvents) => setLive((prev) => ({ ...prev, scheduledEvents })),
        onErr,
      ),
      operationsRepository.observeSubscriptions(
        activeFamilyId,
        (subscriptions) => setLive((prev) => ({ ...prev, subscriptions })),
        onErr,
      ),
      operationsRepository.observeSettlementPayments(
        activeFamilyId,
        (settlementPayments) => setLive((prev) => ({ ...prev, settlementPayments })),
        onErr,
      ),
      operationsRepository.observeWishlistFolders(
        activeFamilyId,
        (wishlistFolders) => setLive((prev) => ({ ...prev, wishlistFolders })),
        onErr,
      ),
      operationsRepository.observeWishlistItems(
        activeFamilyId,
        (wishlistItems) => setLive((prev) => ({ ...prev, wishlistItems })),
        onErr,
      ),
      operationsRepository.observeCrowdfundGoals(
        activeFamilyId,
        (crowdfundGoals) => setLive((prev) => ({ ...prev, crowdfundGoals })),
        onErr,
      ),
      operationsRepository.observePlayLogs(
        activeFamilyId,
        (playLogs) => setLive((prev) => ({ ...prev, playLogs })),
        onErr,
      ),
      operationsRepository.observeChatMessages(
        activeFamilyId,
        (chatMessages) => {
          setLive((prev) => ({ ...prev, chatMessages }));
          if (seenChatIdsRef.current === null) {
            seenChatIdsRef.current = new Set(chatMessages.map((m) => m.id));
          } else if (notifPrefsRef.current.chatEnabled) {
            for (const m of chatMessages) {
              if (!seenChatIdsRef.current.has(m.id)) {
                seenChatIdsRef.current.add(m.id);
                if (m.senderId !== userId && m.category === 'MESSAGE') {
                  const sender = getMemberSnapshot(activeFamilyRef.current, m.senderId).name;
                  const fam = activeFamilyRef.current;
                  tauriBridge.notifyDesktop(
                    `${fam?.emoji ?? '💬'} ${fam?.name ?? 'SquadVault'} · ${sender}`,
                    m.text.slice(0, 180),
                  );
                }
              }
            }
          }
        },
        onErr,
      ),
      operationsRepository.observeMyReadState(
        activeFamilyId,
        (readState) => setLive((prev) => ({ ...prev, readState })),
        onErr,
      ),
      socialFeedRepository.observeSocialPosts(
        activeFamilyId,
        (socialPosts) => setLive((prev) => ({ ...prev, socialPosts })),
        onErr,
      ),
      socialFeedRepository.observeMemberGameProgress(
        activeFamilyId,
        (memberGameProgress) => setLive((prev) => ({ ...prev, memberGameProgress })),
        onErr,
      ),
    ];

    return () => unsubs.forEach((u) => u());
  }, [activeFamilyId, userId, showToast]);

  // Background Steam Wishlist Promo Radar (every 6 hours, zero Firestore/Worker reads!)
  const wishlistItemsRef = useRef(live.wishlistItems);
  wishlistItemsRef.current = live.wishlistItems;
  const personalWishlistsRef = useRef(personalWishlists);
  personalWishlistsRef.current = personalWishlists;

  useEffect(() => {
    if (!notificationPreferences.promosEnabled) return;
    const runPromoSweep = async () => {
      const tracked: Array<{ id: string; title: string; targetCents: number }> = [];
      for (const it of wishlistItemsRef.current) {
        const p = it.platform.toLowerCase();
        if (it.status === 'OPEN' && (p.includes('steam') || p.includes('pc') || p.includes('multi'))) {
          tracked.push({ id: it.id, title: it.title, targetCents: it.targetPriceCents });
        }
      }
      for (const folder of personalWishlistsRef.current) {
        for (const it of folder.items) {
          const p = it.platform.toLowerCase();
          if (p.includes('steam') || p.includes('pc') || p.includes('multi')) {
            tracked.push({ id: `p_${it.id}`, title: it.title, targetCents: it.targetPriceCents });
          }
        }
      }
      if (tracked.length === 0) return;

      const byId: Record<string, string> = {};
      for (const t of tracked.slice(0, 10)) byId[t.id] = t.title;
      const quotes = await gameDatabaseClient.checkSteamPromosBatch(byId, false);
      const notified = preferencesStore.getPromoNotifiedCache();
      const now = Date.now();
      let changed = false;

      for (const t of tracked) {
        const q = quotes[t.id];
        if (!q || !q.isOnSale) continue;
        const meetsTarget = t.targetCents > 0 && q.finalPriceCents <= t.targetCents;
        if (q.discountPercent < 20 && !meetsTarget) continue;
        const prev = notified[t.id];
        if (prev && prev.priceCents <= q.finalPriceCents && now - prev.notifiedAt < 24 * 3600_000) {
          continue;
        }
        notified[t.id] = { priceCents: q.finalPriceCents, notifiedAt: now };
        changed = true;
        tauriBridge.notifyDesktop(
          `🔥 Promo Steam: ${t.title} (-${q.discountPercent}%)`,
          `Agora por ${formatBrlCents(q.finalPriceCents)} (antes ${formatBrlCents(q.originalPriceCents)})!`,
        );
      }
      if (changed) preferencesStore.setPromoNotifiedCache(notified);
    };

    const initialTimer = window.setTimeout(runPromoSweep, 45_000);
    const interval = window.setInterval(runPromoSweep, 6 * 3600_000);
    return () => {
      window.clearTimeout(initialTimer);
      window.clearInterval(interval);
    };
  }, [notificationPreferences.promosEnabled]);

  // Derived badge counters matching SquadVaultViewModel.kt
  const unreadChatCount = useMemo(() => {
    const lastRead = tsToMillis(live.readState?.lastReadChatAt) ?? 0;
    return live.chatMessages.filter(
      (m) => m.senderId !== userId && (tsToMillis(m.createdAt) ?? 0) > lastRead,
    ).length;
  }, [live.chatMessages, live.readState, userId]);

  const pendingTwoFactorCount = useMemo(() => {
    const now = Date.now();
    return live.twoFactorRequests.filter(
      (r) =>
        parseTwoFactorStatus(r.status) === 'PENDING' &&
        r.ownerId === userId &&
        (tsToMillis(r.expiresAt) ?? 0) > now,
    ).length;
  }, [live.twoFactorRequests, userId]);

  const myActiveOffersCount = useMemo(() => {
    const now = Date.now();
    return live.queueEntries.filter(
      (q) =>
        q.userId === userId &&
        parseQueueStatus(q.status) === 'OFFERED' &&
        (tsToMillis(q.offerExpiresAt) ?? 0) > now,
    ).length;
  }, [live.queueEntries, userId]);

  const otherFamiliesAlertCount = Math.max(0, families.length - 1);

  const runAction = useCallback(
    async (fn: () => Promise<void>, successToast?: string) => {
      try {
        await fn();
        if (successToast) showToast(successToast);
      } catch (e) {
        const msg = e instanceof Error ? e.message : 'Ocorreu um erro inesperado.';
        showToast(msg);
        throw e;
      }
    },
    [showToast],
  );

  const actions: SquadVaultActions = useMemo(
    () => ({
      selectTab: (tab) => {
        setActiveTab(tab);
        if (tab === 'CHAT' && activeFamily) {
          operationsRepository.markChatRead(activeFamily).catch(() => {});
        }
      },
      selectFamily: (fid) => {
        setSelectedFamilyId(fid);
        preferencesStore.setLastActiveFamilyId(fid);
      },
      selectTheme: (presetId) => {
        onThemeChange(presetId);
      },
      showToast,
      clearToast,
      setNotificationPref: (patch) => {
        setNotificationPreferences((prev) => {
          const next = { ...prev, ...patch };
          preferencesStore.setNotificationPreferences(next);
          return next;
        });
      },

      createFamily: (name, emoji, accentColorHex) =>
        runAction(async () => {
          const newId = await coreRepository.createFamily(name, emoji, accentColorHex, userProfile);
          setSelectedFamilyId(newId);
          preferencesStore.setLastActiveFamilyId(newId);
        }, 'Família criada com sucesso!'),

      joinFamily: (code) =>
        runAction(async () => {
          const famId = await coreRepository.joinFamilyByInviteCode(code, userProfile);
          setSelectedFamilyId(famId);
          preferencesStore.setLastActiveFamilyId(famId);
        }, 'Você entrou na família!'),

      updateFamilySettings: (name, emoji, accentColorHex, discordConfig) =>
        runAction(async () => {
          if (!activeFamily) return;
          await coreRepository.updateFamilySettings(activeFamily, name, emoji, accentColorHex, discordConfig);
        }, 'Configurações da família salvas!'),

      regenerateInviteCode: () =>
        runAction(async () => {
          if (!activeFamily) return;
          const code = await coreRepository.regenerateInviteCode(activeFamily);
          showToast(`Novo código gerado: ${code}`);
        }),

      toggleMemberAdminRole: (targetUid) =>
        runAction(async () => {
          if (!activeFamily) return;
          await coreRepository.toggleMemberAdminRole(activeFamily, targetUid);
        }, 'Papel do membro atualizado!'),

      deleteActiveFamily: () =>
        runAction(async () => {
          if (!activeFamily) return;
          const famName = activeFamily.name;
          await coreRepository.deleteFamily(activeFamily);
          setSelectedFamilyId(null);
          preferencesStore.setLastActiveFamilyId('');
          showToast(`Família "${famName}" excluída permanentemente.`);
        }),

      leaveActiveFamily: () =>
        runAction(async () => {
          if (!activeFamily) return;
          const famName = activeFamily.name;
          await coreRepository.leaveFamily(activeFamily);
          setSelectedFamilyId(null);
          preferencesStore.setLastActiveFamilyId('');
          showToast(`Você saiu da família "${famName}".`);
        }),

      resetCatalogGamesByPlatform: (platformFilter) =>
        runAction(async () => {
          if (!activeFamily) return;
          setIsSyncingSteam(true);
          try {
            const label = platformFilter === 'ALL' ? 'todas as plataformas' : platformFilter;
            const summary = await operationsRepository.resetCatalogGamesByPlatform(
              activeFamily,
              live.accounts,
              platformFilter,
            );
            if (summary.deletedGamesCount > 0 && summary.unlinkedGamesCount > 0) {
              showToast(
                `Reset (${label}): ${summary.deletedGamesCount} jogo(s) removido(s) e ${summary.unlinkedGamesCount} cópia(s) desvinculada(s)!`,
              );
            } else if (summary.deletedGamesCount > 0) {
              showToast(`${summary.deletedGamesCount} jogo(s) de ${label} removido(s) do catálogo!`);
            } else if (summary.unlinkedGamesCount > 0) {
              showToast(
                `${summary.unlinkedGamesCount} cópia(s) de ${label} desvinculada(s) (demais plataformas mantidas)!`,
              );
            } else {
              showToast(`Nenhum jogo encontrado em ${label} para resetar.`);
            }
          } finally {
            setIsSyncingSteam(false);
          }
        }),

      resetCatalogGamesByPlayer: (targetUid) =>
        runAction(async () => {
          if (!activeFamily) return;
          setIsSyncingSteam(true);
          try {
            const playerName = getMemberSnapshot(activeFamily, targetUid).name;
            const summary = await operationsRepository.resetCatalogGamesByPlayer(
              activeFamily,
              live.accounts,
              targetUid,
            );
            if (summary.deletedGamesCount > 0 && summary.unlinkedGamesCount > 0) {
              showToast(
                `Reset (${playerName}): ${summary.deletedGamesCount} jogo(s) removido(s) e ${summary.unlinkedGamesCount} cópia(s) desvinculada(s)!`,
              );
            } else if (summary.deletedGamesCount > 0) {
              showToast(`${summary.deletedGamesCount} jogo(s) de ${playerName} removido(s) do catálogo!`);
            } else if (summary.unlinkedGamesCount > 0) {
              showToast(
                `${summary.unlinkedGamesCount} cópia(s) de ${playerName} desvinculada(s) (cópias dos amigos mantidas)!`,
              );
            } else {
              showToast(`Nenhum jogo ou cópia de ${playerName} encontrado no catálogo.`);
            }
          } finally {
            setIsSyncingSteam(false);
          }
        }),

      updateProfile: (name, handle, avatarColorHex, pixKey, pixCity, steamId) =>
        runAction(async () => {
          await coreRepository.updateUserProfile(
            name,
            handle,
            avatarColorHex,
            pixKey,
            pixCity,
            steamId,
            families.map((f) => f.id),
          );
        }, 'Perfil, Pix e Steam atualizados!'),

      deleteMyAccount: async () => {
        try {
          await coreRepository.deleteCurrentUserAccount(families);
          return true;
        } catch (e) {
          showToast(e instanceof Error ? e.message : 'Erro ao excluir conta.');
          return false;
        }
      },

      addSharedAccount: (name, platform, profile, maxOnlineSlots, allowOfflineBypass, rulesNote) =>
        runAction(async () => {
          if (!activeFamily) return;
          const primaryHolder =
            profile === 'PSN_PRIMARY_SECONDARY' || profile === 'XBOX_HOME_DIRECT' ? userId : null;
          await operationsRepository.createSharedAccount(
            activeFamily,
            name,
            platform,
            profile,
            maxOnlineSlots,
            allowOfflineBypass,
            primaryHolder,
            rulesNote,
          );
        }, 'Conta compartilhada adicionada!'),

      deleteSharedAccount: (accountId) =>
        runAction(async () => {
          if (!activeFamily) return;
          await operationsRepository.deleteSharedAccount(activeFamily.id, accountId);
        }, 'Conta removida.'),

      checkInAccount: (account, gameId, gameTitle, durationMinutes, offlineMode) =>
        runAction(async () => {
          if (!activeFamily) return;
          await operationsRepository.checkInAtomic(
            activeFamily,
            account,
            live.activeSessions,
            live.queueEntries,
            gameId,
            gameTitle,
            durationMinutes,
            offlineMode,
          );
          const memberName = getMemberSnapshot(activeFamily, userId).name;
          discordWebhookClient.dispatchIfEnabled(
            parseDiscordConfig(activeFamily.discordConfig),
            activeFamily.name,
            activeFamily.emoji,
            'CHECK_IN_OUT',
            `Check-in em ${account.name}`,
            `${memberName} assumiu a conta${gameTitle?.trim() ? ` para jogar **${gameTitle.trim()}**` : ''}.`,
            [['Modo', offlineMode ? 'Offline' : 'Online']],
          );
        }, `Check-in confirmado em ${account.name}!`),

      checkOutSession: (account, session) =>
        runAction(async () => {
          if (!activeFamily) return;
          const promoted = await operationsRepository.checkOutAndPromoteQueueAtomic(
            activeFamily,
            account,
            session,
            live.queueEntries,
          );
          const memberName = getMemberSnapshot(activeFamily, userId).name;
          const cfg = parseDiscordConfig(activeFamily.discordConfig);
          if (promoted) {
            const nextName = getMemberSnapshot(activeFamily, promoted.userId).name;
            discordWebhookClient.dispatchIfEnabled(
              cfg,
              activeFamily.name,
              activeFamily.emoji,
              'QUEUE_OFFER',
              'Vaga ofertada na fila!',
              `${account.name} foi liberada por ${memberName}. **${nextName}** tem 10 minutos para assumir.`,
            );
          } else {
            discordWebhookClient.dispatchIfEnabled(
              cfg,
              activeFamily.name,
              activeFamily.emoji,
              'CHECK_IN_OUT',
              `Check-out em ${account.name}`,
              `${memberName} liberou a conta.`,
            );
          }
        }, 'Sessão encerrada e tempo registrado!'),

      joinQueue: (account, gameId = null) =>
        runAction(async () => {
          if (!activeFamily) return;
          await operationsRepository.joinQueue(activeFamily, account, gameId);
        }, `Você entrou na fila de ${account.name}!`),

      cancelQueue: (entryId) =>
        runAction(async () => {
          if (!activeFamily) return;
          await operationsRepository.cancelQueueEntry(activeFamily.id, entryId);
        }, 'Você saiu da fila.'),

      nudgeSession: (session) =>
        runAction(async () => {
          if (!activeFamily) return;
          await operationsRepository.nudgeSession(activeFamily.id, session.id);
          if (session.userId !== userId) {
            const sender = getMemberSnapshot(activeFamily, userId).name;
            const accName =
              live.accounts.find((a) => a.id === session.accountId)?.name ?? 'conta compartilhada';
            pushNotifyClient.sendNotification({
              type: 'NUDGE',
              familyId: activeFamily.id,
              targetUid: session.userId,
              title: `Cutucão em ${accName}`,
              body: `${sender} perguntou se você ainda está jogando. Confirme em até 10 min!`,
              openTab: 'ACCOUNTS',
            });
          }
        }, 'Cutucada enviada! Prazo de graça: 10 min.'),

      confirmStillPlaying: (sessionId) =>
        runAction(async () => {
          if (!activeFamily) return;
          await operationsRepository.confirmStillPlaying(activeFamily.id, sessionId);
        }, 'Confirmado que você continua jogando!'),

      requestTwoFactor: (account) =>
        runAction(async () => {
          if (!activeFamily) return;
          await operationsRepository.requestTwoFactorCode(activeFamily, account);
          const sender = getMemberSnapshot(activeFamily, userId).name;
          if (account.ownerId !== userId) {
            pushNotifyClient.sendNotification({
              type: 'TWO_FA_REQUEST',
              familyId: activeFamily.id,
              targetUid: account.ownerId,
              title: `Pedido de código 2FA • ${account.name}`,
              body: `${sender} pediu o código 2FA para acessar a conta. Responda no SquadVault.`,
              openTab: 'ACCOUNTS',
            });
          }
          discordWebhookClient.dispatchIfEnabled(
            parseDiscordConfig(activeFamily.discordConfig),
            activeFamily.name,
            activeFamily.emoji,
            'TWO_FA_REQUEST',
            'Pedido de código 2FA',
            `${sender} solicitou um código 2FA para **${account.name}**. Responda diretamente no SquadVault (código privado).`,
          );
        }, 'Pedido de código 2FA enviado ao dono da conta!'),

      sendTwoFactorCode: (reqId, code) =>
        runAction(async () => {
          if (!activeFamily) return;
          await operationsRepository.replyTwoFactorCode(activeFamily.id, reqId, code);
          const req = live.twoFactorRequests.find((r) => r.id === reqId);
          if (req && req.requesterId && req.requesterId !== userId) {
            const ownerName = getMemberSnapshot(activeFamily, userId).name;
            const accName =
              live.accounts.find((a) => a.id === req.accountId)?.name ?? 'conta compartilhada';
            pushNotifyClient.sendNotification({
              type: 'TWO_FA_REPLY',
              familyId: activeFamily.id,
              targetUid: req.requesterId,
              title: `Código 2FA liberado • ${accName}`,
              body: `${ownerName} enviou seu código 2FA! Abra o app para visualizar (expira em 5 min).`,
              openTab: 'ACCOUNTS',
            });
          }
        }, 'Código 2FA enviado de forma privada (expira em 5 min).'),

      addCatalogGame: (title, genres, releaseYear, coop, maxCoopPlayers, estimatedHours, copies, coverUrl) =>
        runAction(async () => {
          if (!activeFamily) return;
          await operationsRepository.addCatalogGame(
            activeFamily,
            title,
            genres,
            releaseYear,
            coop,
            maxCoopPlayers,
            estimatedHours,
            copies,
            coverUrl,
          );
          const memberName = getMemberSnapshot(activeFamily, userId).name;
          discordWebhookClient.dispatchIfEnabled(
            parseDiscordConfig(activeFamily.discordConfig),
            activeFamily.name,
            activeFamily.emoji,
            'NEW_GAME',
            `Novo jogo no catálogo: ${title}`,
            `Adicionado por ${memberName}.`,
            [
              ['Cópias', String(copies.length)],
              ['Co-op', coop ? `Até ${maxCoopPlayers}` : 'Solo'],
            ],
          );
        }, `${title} adicionado ao catálogo!`),

      deleteCatalogGame: (game) =>
        runAction(async () => {
          if (!activeFamily) return;
          const mergeKey = canonicalCatalogMergeKey(game.title || game.gameKey);
          const isAdmin = getMemberRole(activeFamily, userId) === 'ADMIN';
          const matchingDocs = live.games
            .filter(
              (g) =>
                g.id === game.id ||
                canonicalCatalogMergeKey(g.title || g.gameKey) === mergeKey,
            )
            .filter((g) => isAdmin || g.createdByUid === userId);
          const targets = matchingDocs.length > 0 ? matchingDocs : [game];
          let deletedAny = false;
          let lastError: unknown = null;
          for (const docItem of targets) {
            try {
              await operationsRepository.deleteCatalogGame(activeFamily.id, docItem.id);
              deletedAny = true;
            } catch (err) {
              lastError = err;
            }
          }
          if (!deletedAny) {
            throw lastError instanceof Error
              ? lastError
              : new Error('Sem permissão para excluir este jogo.');
          }
        }, `"${game.title}" removido do Catálogo!`),

      linkAccountCopyToGame: (game, account) =>
        runAction(async () => {
          if (!activeFamily) return;
          if (account.ownerId !== userId) {
            throw new Error('Você só pode vincular suas próprias contas.');
          }
          await operationsRepository.linkAccountCopyToGame(activeFamily, game, account);
        }, `Conta "${account.name}" vinculada a ${game.title}!`),

      deduplicateCatalogGames: async () => {
        if (!activeFamily) return;
        setIsSyncingSteam(true);
        try {
          const summary = await operationsRepository.deduplicateCatalogGames(activeFamily);
          if (summary.deletedDuplicatesCount > 0 && summary.skippedPermissionCount > 0) {
            showToast(
              `${summary.mergedGroupsCount} jogo(s) unificado(s) e ${summary.deletedDuplicatesCount} duplicado(s) removido(s) (${summary.skippedPermissionCount} restante(s) exigem admin).`,
            );
          } else if (summary.deletedDuplicatesCount > 0) {
            showToast(
              `Catálogo limpo! ${summary.mergedGroupsCount} jogo(s) unificado(s) e ${summary.deletedDuplicatesCount} duplicado(s) removido(s).`,
            );
          } else if (summary.mergedGroupsCount > 0 && summary.skippedPermissionCount > 0) {
            showToast(
              `Cópias mescladas! Peça a um admin para remover ${summary.skippedPermissionCount} registro(s) duplicado(s) antigo(s).`,
            );
          } else if (summary.mergedGroupsCount > 0) {
            showToast(`${summary.mergedGroupsCount} jogo(s) normalizado(s) com sucesso!`);
          } else {
            showToast('Nenhum jogo duplicado encontrado no catálogo.');
          }
        } catch (err) {
          showToast(err instanceof Error ? err.message : 'Erro ao unificar duplicados no catálogo.');
        } finally {
          setIsSyncingSteam(false);
        }
      },

      saveGameProgress: (title, status, rating, review, wantCoop, existing) =>
        runAction(async () => {
          await coreRepository.upsertGlobalGameProgress(title, status, rating, review, wantCoop, existing);
          const key = existing?.gameKey?.trim() || normalizeGameKey(title);
          if (activeFamily) {
            await socialFeedRepository
              .upsertMemberGameProgress(activeFamily, key, title, status, rating, wantCoop)
              .catch(() => {});
          }
          if (activeFamily && (rating > 0 || Boolean(review?.trim()))) {
            const cover = live.games.find((g) => normalizeGameKey(g.title) === key)?.coverUrl ?? null;
            await socialFeedRepository.upsertReviewPost(
              activeFamily,
              title,
              status,
              rating,
              review,
              wantCoop,
              key,
              cover,
            );
            showToast('Progresso salvo e review publicada no Feed!');
          } else {
            showToast('Progresso global salvo!');
          }
        }),

      syncSteamPlaytime: async () => {
        if (!activeFamily) return;
        const steamId = userProfile?.steamId?.trim() || '';
        setIsSyncingSteam(true);
        try {
          const games = await steamWebApiClient.fetchRecentlyPlayed(steamId);
          const top = games.slice(0, 5);
          for (const g of top) {
            await operationsRepository.addPlayLog(activeFamily, g.name, g.playtime_2weeks, 'steam_sync');
          }
          showToast(
            top.length > 0
              ? `Steam sincronizada! ${top.length} jogo(s) recente(s) importado(s).`
              : 'Nenhum jogo jogado nas últimas 2 semanas na Steam.',
          );
        } catch (e) {
          showToast(e instanceof Error ? e.message : 'Erro ao sincronizar Steam.');
        } finally {
          setIsSyncingSteam(false);
        }
      },

      fetchSteamOwnedGames: (steamId) => steamWebApiClient.fetchOwnedGames(steamId),

      importSteamGamesToCatalog: (games, linkedAccountId) =>
        runAction(async () => {
          if (!activeFamily) return;
          const res = await operationsRepository.importSteamGamesBatch(
            activeFamily,
            games,
            live.games,
            linkedAccountId,
          );
          showToast(`Importação Steam concluída: ${res.added} novo(s), ${res.linked} cópia(s) vinculada(s)!`);
        }),

      createScheduledEvent: (type, title, accountId, gameId, startAtMillis, durationMinutes, voiceChannel) =>
        runAction(async () => {
          if (!activeFamily) return;
          if (type === 'SLOT_RESERVATION') {
            const conflicts = SchedulingEngine.findOverlappingReservations(
              live.scheduledEvents,
              accountId,
              startAtMillis,
              durationMinutes,
            );
            if (conflicts.length > 0) {
              throw new Error('Conflito: já existe uma reserva para esta conta nesse horário!');
            }
          }
          await operationsRepository.createScheduledEvent(
            activeFamily,
            type,
            title,
            accountId,
            gameId,
            startAtMillis,
            durationMinutes,
            voiceChannel,
          );
          const memberName = getMemberSnapshot(activeFamily, userId).name;
          discordWebhookClient.dispatchIfEnabled(
            parseDiscordConfig(activeFamily.discordConfig),
            activeFamily.name,
            activeFamily.emoji,
            'NEW_EVENT',
            `Novo agendamento: ${title}`,
            `${type === 'COOP_SESSION' ? 'Jogatina Co-op' : 'Reserva de Slot'} criado por ${memberName}.`,
            [
              ['Duração', `${durationMinutes} min`],
              ['Voz', voiceChannel?.trim() || 'A definir'],
            ],
          );
        }, 'Agendamento criado e enviado ao chat!'),

      setEventRsvp: (event, rsvp) =>
        runAction(async () => {
          if (!activeFamily) return;
          await operationsRepository.setEventRsvp(activeFamily.id, event, rsvp);
        }),

      createPersonalWishlistFolder: (name, emoji) =>
        runAction(async () => {
          await coreRepository.createPersonalWishlistFolder(name, emoji);
        }, 'Pasta pessoal criada!'),

      deletePersonalWishlistFolder: (folder) =>
        runAction(async () => {
          await coreRepository.deletePersonalWishlistFolder(folder.id);
        }, `Pasta pessoal "${folder.name}" excluída!`),

      addPersonalWishlistItem: (folder, item) =>
        runAction(async () => {
          const id = crypto.randomUUID().slice(0, 8);
          await coreRepository.addItemToPersonalWishlist(folder, { ...item, id });
        }, 'Jogo salvo na wishlist pessoal!'),

      removePersonalWishlistItem: (folder, itemId, itemTitle) =>
        runAction(async () => {
          await coreRepository.removeItemFromPersonalWishlist(folder, itemId);
        }, `"${itemTitle}" removido da pasta pessoal.`),

      createFamilyWishlistFolder: (name, emoji, scope, participantUids) =>
        runAction(async () => {
          if (!activeFamily) return;
          await operationsRepository.createWishlistFolder(activeFamily, name, emoji, scope, participantUids);
        }, 'Lista de desejos criada!'),

      deleteFamilyWishlistFolder: (folder) =>
        runAction(async () => {
          if (!activeFamily) return;
          await operationsRepository.deleteWishlistFolder(activeFamily, folder.id, live.wishlistItems);
        }, `Pasta "${folder.name}" excluída!`),

      addWishlistItem: (folderId, title, platform, estimatedPriceCents, targetPriceCents, lowestHistoryCents, coverUrl) =>
        runAction(async () => {
          if (!activeFamily) return;
          await operationsRepository.addWishlistItem(
            activeFamily,
            folderId,
            title,
            platform,
            estimatedPriceCents,
            targetPriceCents,
            lowestHistoryCents,
            coverUrl,
          );
        }, `${title} adicionado à wishlist!`),

      deleteWishlistItem: (item) =>
        runAction(async () => {
          if (!activeFamily) return;
          await operationsRepository.deleteWishlistItem(activeFamily.id, item.id);
        }, `"${item.title}" removido da wishlist!`),

      toggleWishlistVote: (item, vote) =>
        runAction(async () => {
          if (!activeFamily) return;
          await operationsRepository.toggleWishlistVote(activeFamily.id, item, vote);
        }),

      startCrowdfund: (item, targetAccountId, buyerId, totalCents, participantUids, percentagesByUid) =>
        runAction(async () => {
          if (!activeFamily) return;
          await operationsRepository.startCrowdfundGoal(
            activeFamily,
            item,
            targetAccountId,
            buyerId,
            totalCents,
            participantUids,
            percentagesByUid,
          );
          const buyerName = getMemberSnapshot(activeFamily, buyerId).name;
          discordWebhookClient.dispatchIfEnabled(
            parseDiscordConfig(activeFamily.discordConfig),
            activeFamily.name,
            activeFamily.emoji,
            'NEW_CROWDFUND',
            `Novo Rateio de Jogo: ${item.title}`,
            `Meta de ${formatBrlCents(totalCents)} entre ${participantUids.length} membros.`,
            [['Comprador', buyerName]],
          );
          setActiveTab('SETTLEMENT');
        }, 'Vaquinha aberta na aba Vaquinha!'),

      startDirectGameSplit: (gameTitle, coverUrl, targetAccountId, buyerId, totalCents, participantUids, percentagesByUid) =>
        runAction(async () => {
          if (!activeFamily) return;
          await operationsRepository.startDirectGameSplit(
            activeFamily,
            gameTitle,
            coverUrl,
            targetAccountId,
            buyerId,
            totalCents,
            participantUids,
            percentagesByUid,
          );
          const buyerName = getMemberSnapshot(activeFamily, buyerId).name;
          discordWebhookClient.dispatchIfEnabled(
            parseDiscordConfig(activeFamily.discordConfig),
            activeFamily.name,
            activeFamily.emoji,
            'NEW_CROWDFUND',
            `Novo Rateio de Jogo: ${gameTitle}`,
            `Meta de ${formatBrlCents(totalCents)} entre ${participantUids.length} membros.`,
            [['Comprador', buyerName]],
          );
        }, 'Rateio de jogo criado!'),

      toggleCrowdfundSharePaid: (goal, participantUid) =>
        runAction(async () => {
          if (!activeFamily) return;
          await operationsRepository.toggleCrowdfundSharePaid(activeFamily.id, goal, participantUid);
        }),

      joinCrowdfund: (goal) =>
        runAction(async () => {
          if (!activeFamily) return;
          await operationsRepository.joinCrowdfundGoal(activeFamily.id, goal.id);
        }, `Você entrou na vaquinha de "${goal.gameTitle}"!`),

      leaveCrowdfund: (goal) =>
        runAction(async () => {
          if (!activeFamily) return;
          await operationsRepository.leaveCrowdfundGoal(activeFamily.id, goal.id);
        }, `Você saiu da vaquinha de "${goal.gameTitle}".`),

      deleteCrowdfund: (goal) =>
        runAction(async () => {
          if (!activeFamily) return;
          await operationsRepository.deleteCrowdfundGoal(activeFamily.id, goal);
        }, `Vaquinha de "${goal.gameTitle}" excluída!`),

      completeCrowdfundAndMigrate: (goal) =>
        runAction(async () => {
          if (!activeFamily) return;
          const acc = live.accounts.find((a) => a.id === goal.targetAccountId);
          await operationsRepository.completeCrowdfundAndMigrateAtomic(
            activeFamily,
            goal,
            acc?.platform ?? 'Steam',
          );
          discordWebhookClient.dispatchIfEnabled(
            parseDiscordConfig(activeFamily.discordConfig),
            activeFamily.name,
            activeFamily.emoji,
            'CROWDFUND_DONE',
            `Vaquinha concluída: ${goal.gameTitle}`,
            'O jogo foi migrado automaticamente para o Catálogo da Família!',
          );
        }, `${goal.gameTitle} migrado para o Catálogo!`),

      addSubscription: (name, billingCycle, costCents, payerId, participants, participantShares) =>
        runAction(async () => {
          if (!activeFamily) return;
          await operationsRepository.addSubscription(
            activeFamily,
            name,
            billingCycle,
            costCents,
            payerId,
            participants,
            participantShares,
          );
        }, 'Assinatura compartilhada salva!'),

      markSubscriptionUsedToday: (subId) =>
        runAction(async () => {
          if (!activeFamily) return;
          await operationsRepository.markSubscriptionUsedToday(activeFamily.id, subId);
        }, 'Uso registrado hoje!'),

      confirmSettlementPayment: (monthKey, fromUserId, toUserId, amountCents) =>
        runAction(async () => {
          if (!activeFamily) return;
          await operationsRepository.recordSettlementPayment(
            activeFamily,
            monthKey,
            fromUserId,
            toUserId,
            amountCents,
          );
        }, 'Acerto confirmado!'),

      addManualPlayLog: (gameTitle, durationMinutes) =>
        runAction(async () => {
          if (!activeFamily) return;
          await operationsRepository.addPlayLog(activeFamily, gameTitle, durationMinutes, 'manual');
        }, 'Sessão registrada no ranking!'),

      sendChatMessage: (text) =>
        runAction(async () => {
          if (!activeFamily || !text.trim()) return;
          const clean = text.trim();
          await operationsRepository.sendChatMessage(activeFamily, clean);
          operationsRepository.markChatRead(activeFamily).catch(() => {});
          const senderName = getMemberSnapshot(activeFamily, userId).name;
          const hasMention = clean.includes('@');
          pushNotifyClient.sendNotification({
            type: 'CHAT',
            familyId: activeFamily.id,
            title: hasMention
              ? `Menção no chat • ${activeFamily.name}`
              : `${activeFamily.emoji} ${activeFamily.name} • ${senderName}`,
            body: hasMention ? `${senderName}: ${clean}` : clean,
            openTab: 'CHAT',
          });
        }),

      toggleChatReaction: (msg, emoji) =>
        runAction(async () => {
          if (!activeFamily) return;
          await operationsRepository.toggleMessageReaction(activeFamily.id, msg, emoji);
        }),

      markChatReadNow: async () => {
        if (!activeFamily) return;
        await operationsRepository.markChatRead(activeFamily).catch(() => {});
      },

      createSocialTextPost: (text, gameTitle = null, gameCoverUrl = null, wantCoop = false) =>
        runAction(async () => {
          if (!activeFamily) return;
          await socialFeedRepository.createTextPost(activeFamily, text, gameTitle, gameCoverUrl, wantCoop);
        }, 'Post publicado no Feed!'),

      createSocialReviewPost: (gameTitle, status, rating, review, wantCoop, coverUrl = null) =>
        runAction(async () => {
          if (!activeFamily) return;
          const key = normalizeGameKey(gameTitle);
          const existing =
            globalGameProgress.find((gp) => gp.gameKey === key || normalizeGameKey(gp.title) === key) ?? null;
          const resolvedCover =
            coverUrl?.trim() || live.games.find((g) => normalizeGameKey(g.title) === key)?.coverUrl || null;
          await coreRepository.upsertGlobalGameProgress(
            gameTitle,
            status,
            rating,
            review.trim() || null,
            wantCoop,
            existing,
          );
          await socialFeedRepository
            .upsertMemberGameProgress(activeFamily, key, gameTitle, status, rating, wantCoop)
            .catch(() => {});
          await socialFeedRepository.upsertReviewPost(
            activeFamily,
            gameTitle,
            status,
            rating,
            review,
            wantCoop,
            key,
            resolvedCover,
          );
        }, `Review de "${gameTitle}" publicada no Feed!`),

      publishExistingReviewsToFeed: () =>
        runAction(async () => {
          if (!activeFamily) return;
          const count = await socialFeedRepository.publishExistingReviews(
            activeFamily,
            globalGameProgress,
            live.socialPosts,
            live.games,
          );
          if (count > 0) {
            showToast(`${count} review(s) publicada(s) no Feed da família!`);
          } else {
            showToast('Todas as suas reviews já estão no Feed.');
          }
        }),

      toggleSocialPostReaction: (post, emoji) =>
        runAction(async () => {
          if (!activeFamily) return;
          await socialFeedRepository.toggleReaction(activeFamily.id, post, emoji);
        }),

      addSocialPostComment: (post, text) =>
        runAction(async () => {
          if (!activeFamily) return;
          await socialFeedRepository.addComment(activeFamily.id, post, text);
        }),

      deleteSocialPostComment: (post, commentId) =>
        runAction(async () => {
          if (!activeFamily) return;
          await socialFeedRepository.deleteComment(activeFamily, post, commentId);
        }),

      deleteSocialPost: (postId) =>
        runAction(async () => {
          if (!activeFamily) return;
          await socialFeedRepository.deletePost(activeFamily.id, postId);
        }, 'Post removido do Feed.'),

      testDiscordWebhook: (url) =>
        runAction(async () => {
          if (!activeFamily) return;
          await discordWebhookClient.sendTestWebhook(url, activeFamily.name, activeFamily.emoji);
        }, 'Mensagem de teste enviada ao Discord!'),
    }),
    [
      activeFamily,
      families,
      globalGameProgress,
      live,
      onThemeChange,
      runAction,
      showToast,
      clearToast,
      userId,
      userProfile,
    ],
  );

  const state: SquadVaultState = useMemo(
    () => ({
      currentUserId: userId,
      isLoading,
      themePresetId,
      activeTab,
      userProfile,
      families,
      activeFamilyId,
      activeFamily,
      globalGameProgress,
      personalWishlists,
      live,
      isSyncingSteam,
      notificationPreferences,
      unreadChatCount,
      pendingTwoFactorCount,
      myActiveOffersCount,
      otherFamiliesAlertCount,
      snackbar,
    }),
    [
      userId,
      isLoading,
      themePresetId,
      activeTab,
      userProfile,
      families,
      activeFamilyId,
      activeFamily,
      globalGameProgress,
      personalWishlists,
      live,
      isSyncingSteam,
      notificationPreferences,
      unreadChatCount,
      pendingTwoFactorCount,
      myActiveOffersCount,
      otherFamiliesAlertCount,
      snackbar,
    ],
  );

  return <SquadVaultContext.Provider value={{ state, actions }}>{children}</SquadVaultContext.Provider>;
};

export function useSquadVault() {
  const ctx = useContext(SquadVaultContext);
  if (!ctx) throw new Error('useSquadVault must be used within SquadVaultProvider');
  return ctx;
}
