import {
  type AccountRuleProfile,
  type ActiveSession,
  type CatalogGame,
  type QueueEntry,
  type SharedAccount,
  parseAccountRuleProfile,
  parseQueueStatus,
  tsToMillis,
} from '../types/models';

export const QUEUE_OFFER_MINUTES = 10;
export const GRACE_NUDGE_MINUTES = 10;
export const TWO_FACTOR_TTL_MINUTES = 5;
export const SWITCH_VIRTUAL_LOAN_DAYS = 14;

export interface AccountAvailability {
  accountId: string;
  totalOnlineSlots: number;
  occupiedOnlineSlots: number;
  freeOnlineSlots: number;
  canCheckInOnline: boolean;
  canCheckInOffline: boolean;
  isPrimaryHolderBypass: boolean;
  activeOnlineSessions: ActiveSession[];
  activeOfflineSessions: ActiveSession[];
  activeOffer: QueueEntry | null;
  waitingQueue: QueueEntry[];
  statusLabel: string;
}

export const ConcurrencyEngine = {
  evaluateAccount(
    account: SharedAccount,
    sessions: ActiveSession[],
    queueEntries: QueueEntry[],
    currentUserId: string,
    nowMillis: number = Date.now(),
  ): AccountAvailability {
    const profile = parseAccountRuleProfile(account.ruleProfile);
    const liveSessions = sessions.filter((s) => s.accountId === account.id && s.status === 'ACTIVE');
    const activeOffline = liveSessions.filter((s) => s.offlineMode);
    const activeOnline = liveSessions.filter((s) => !s.offlineMode);

    const validQueue = queueEntries
      .filter((q) => q.accountId === account.id)
      .sort((a, b) => (tsToMillis(a.createdAt) ?? Number.MAX_SAFE_INTEGER) - (tsToMillis(b.createdAt) ?? Number.MAX_SAFE_INTEGER));

    const offered =
      validQueue.find((q) => {
        if (parseQueueStatus(q.status) !== 'OFFERED') return false;
        const exp = tsToMillis(q.offerExpiresAt) ?? Number.MAX_SAFE_INTEGER;
        return exp > nowMillis;
      }) ?? null;

    const waiting = validQueue.filter((q) => parseQueueStatus(q.status) === 'WAITING');

    const isPrimaryHolder =
      Boolean(account.primaryConsoleHolderId) &&
      account.primaryConsoleHolderId === currentUserId &&
      (profile === 'PSN_PRIMARY_SECONDARY' || profile === 'XBOX_HOME_DIRECT');

    const onlineOccupiedByNonPrimary = activeOnline.filter((s) => {
      if (profile === 'PSN_PRIMARY_SECONDARY' || profile === 'XBOX_HOME_DIRECT') {
        return s.userId !== account.primaryConsoleHolderId;
      }
      return true;
    }).length;

    const totalSlots =
      profile === 'STREAMING_POOL' || profile === 'STEAM_FAMILY'
        ? Math.max(1, account.maxOnlineSlots || 1)
        : 1;

    const blockedByOffer = offered !== null && offered.userId !== currentUserId;
    const canCheckInOnline = isPrimaryHolder || (!blockedByOffer && onlineOccupiedByNonPrimary < totalSlots);
    const canCheckInOffline =
      profile === 'STEAM_FAMILY' || profile === 'SWITCH_CLASSIC'
        ? Boolean(account.allowOfflineBypass)
        : false;

    const freeSlots = Math.max(0, totalSlots - onlineOccupiedByNonPrimary);

    let statusLabel: string;
    if (offered && offered.userId === currentUserId) {
      statusLabel = 'Sua vez! Oferta ativa';
    } else if (offered !== null) {
      statusLabel = 'Oferta pendente na fila';
    } else if (isPrimaryHolder) {
      statusLabel = 'Livre (Console Principal)';
    } else if (onlineOccupiedByNonPrimary < totalSlots) {
      statusLabel = totalSlots > 1 ? `${freeSlots}/${totalSlots} telas livres` : 'Disponível';
    } else if (profile === 'SWITCH_VIRTUAL_CARD') {
      statusLabel = 'Cartão emprestado (14d)';
    } else {
      statusLabel = `Ocupado (${waiting.length} na fila)`;
    }

    return {
      accountId: account.id,
      totalOnlineSlots: totalSlots,
      occupiedOnlineSlots: onlineOccupiedByNonPrimary,
      freeOnlineSlots: freeSlots,
      canCheckInOnline,
      canCheckInOffline,
      isPrimaryHolderBypass: isPrimaryHolder,
      activeOnlineSessions: activeOnline,
      activeOfflineSessions: activeOffline,
      activeOffer: offered,
      waitingQueue: waiting,
      statusLabel,
    };
  },

  evaluateGameCopyAvailability(
    game: CatalogGame,
    _accounts: SharedAccount[],
    sessions: ActiveSession[],
  ): [number, number] {
    if (!game.copies || game.copies.length === 0) return [0, 0];
    const totalSeats = game.copies.reduce((acc, c) => acc + Math.max(1, c.seats || 1), 0);
    const lowerTitle = game.title.toLowerCase();
    const activeForGame = sessions.filter(
      (s) =>
        s.status === 'ACTIVE' &&
        !s.offlineMode &&
        (s.gameId === game.id || (s.gameTitle ?? '').toLowerCase() === lowerTitle),
    );
    const usedSeats = Math.min(activeForGame.length, totalSeats);
    const freeSeats = Math.max(0, totalSeats - usedSeats);
    return [freeSeats, totalSeats];
  },

  computeSessionWasOnTime(session: ActiveSession, endedAtMillis: number = Date.now()): boolean {
    const estEnd = tsToMillis(session.estimatedEndAt);
    if (estEnd === null) return true;
    return endedAtMillis <= estEnd + 5 * 60_000;
  },

  computeDurationMinutes(session: ActiveSession, endedAtMillis: number = Date.now()): number {
    const started = tsToMillis(session.startedAt);
    if (started === null) return 15;
    const mins = Math.trunc((endedAtMillis - started) / 60_000);
    return Math.min(50_000, Math.max(1, mins));
  },

  isGraceExpired(session: ActiveSession, nowMillis: number = Date.now()): boolean {
    const deadline = tsToMillis(session.graceDeadlineAt);
    return deadline !== null && nowMillis >= deadline;
  },

  computeLoanExpiryMillis(profile: AccountRuleProfile, nowMillis: number = Date.now()): number | null {
    if (profile === 'SWITCH_VIRTUAL_CARD') {
      return nowMillis + SWITCH_VIRTUAL_LOAN_DAYS * 86_400_000;
    }
    return null;
  },

  nextFifoWaitingEntry(
    queueEntries: QueueEntry[],
    accountId: string,
    excludingEntryId?: string,
  ): QueueEntry | null {
    const candidates = queueEntries
      .filter(
        (q) =>
          q.accountId === accountId &&
          q.id !== excludingEntryId &&
          parseQueueStatus(q.status) === 'WAITING',
      )
      .sort((a, b) => (tsToMillis(a.createdAt) ?? Number.MAX_SAFE_INTEGER) - (tsToMillis(b.createdAt) ?? Number.MAX_SAFE_INTEGER));
    return candidates[0] ?? null;
  },
};
