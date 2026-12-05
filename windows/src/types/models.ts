import type { Timestamp } from 'firebase/firestore';

export type MemberRole = 'ADMIN' | 'MEMBER';

export type AccountRuleProfile =
  | 'STEAM_FAMILY'
  | 'PSN_PRIMARY_SECONDARY'
  | 'XBOX_HOME_DIRECT'
  | 'SWITCH_VIRTUAL_CARD'
  | 'SWITCH_CLASSIC'
  | 'STREAMING_POOL';

export interface AccountRuleProfileMeta {
  id: AccountRuleProfile;
  displayName: string;
  shortLabel: string;
  description: string;
  defaultMaxOnline: number;
  defaultOfflineBypass: boolean;
  defaultPlatform: string;
  accentColor: string;
}

export const ACCOUNT_RULE_PROFILES: Record<AccountRuleProfile, AccountRuleProfileMeta> = {
  STEAM_FAMILY: {
    id: 'STEAM_FAMILY',
    displayName: 'Steam Family',
    shortLabel: 'Steam',
    description: 'Por cópia do jogo + bypass offline',
    defaultMaxOnline: 1,
    defaultOfflineBypass: true,
    defaultPlatform: 'Steam',
    accentColor: '#66C0F4',
  },
  PSN_PRIMARY_SECONDARY: {
    id: 'PSN_PRIMARY_SECONDARY',
    displayName: 'PSN Primária/Secundária',
    shortLabel: 'PSN',
    description: 'Console principal livre + 1 slot secundário',
    defaultMaxOnline: 1,
    defaultOfflineBypass: false,
    defaultPlatform: 'PlayStation',
    accentColor: '#4F8EF7',
  },
  XBOX_HOME_DIRECT: {
    id: 'XBOX_HOME_DIRECT',
    displayName: 'Xbox Home + Direto',
    shortLabel: 'Xbox',
    description: 'Xbox Principal livre + 1 login direto',
    defaultMaxOnline: 1,
    defaultOfflineBypass: false,
    defaultPlatform: 'Xbox',
    accentColor: '#52C41A',
  },
  SWITCH_VIRTUAL_CARD: {
    id: 'SWITCH_VIRTUAL_CARD',
    displayName: 'Switch Cartão Virtual',
    shortLabel: 'Switch 14d',
    description: 'Empréstimo de 14 dias por console',
    defaultMaxOnline: 1,
    defaultOfflineBypass: false,
    defaultPlatform: 'Nintendo Switch',
    accentColor: '#FF5C77',
  },
  SWITCH_CLASSIC: {
    id: 'SWITCH_CLASSIC',
    displayName: 'Switch Clássico',
    shortLabel: 'Switch',
    description: '1 slot online + modo avião',
    defaultMaxOnline: 1,
    defaultOfflineBypass: true,
    defaultPlatform: 'Nintendo Switch',
    accentColor: '#FF5C77',
  },
  STREAMING_POOL: {
    id: 'STREAMING_POOL',
    displayName: 'Pool de Streaming',
    shortLabel: 'Streaming',
    description: 'Pool simultâneo de N telas',
    defaultMaxOnline: 2,
    defaultOfflineBypass: false,
    defaultPlatform: 'Streaming',
    accentColor: '#F9B24E',
  },
};

export const ACCOUNT_RULE_PROFILE_LIST: AccountRuleProfile[] = [
  'STEAM_FAMILY',
  'PSN_PRIMARY_SECONDARY',
  'XBOX_HOME_DIRECT',
  'SWITCH_VIRTUAL_CARD',
  'SWITCH_CLASSIC',
  'STREAMING_POOL',
];

export type GameStatus = 'JOGANDO' | 'ZERADO' | 'PLATINADO' | 'BACKLOG' | 'DROPADO';

export const GAME_STATUS_LABELS: Record<GameStatus, string> = {
  JOGANDO: 'Jogando',
  ZERADO: 'Zerado',
  PLATINADO: 'Platinado',
  BACKLOG: 'Backlog',
  DROPADO: 'Dropado',
};

export type QueueStatus = 'WAITING' | 'OFFERED' | 'ACCEPTED' | 'CANCELLED' | 'EXPIRED';

export const QUEUE_STATUS_LABELS: Record<QueueStatus, string> = {
  WAITING: 'Na fila',
  OFFERED: 'Oferta ativa',
  ACCEPTED: 'Aceita',
  CANCELLED: 'Cancelada',
  EXPIRED: 'Expirada',
};

export type TwoFactorStatus = 'PENDING' | 'SENT' | 'EXPIRED' | 'CANCELLED';

export const TWO_FACTOR_STATUS_LABELS: Record<TwoFactorStatus, string> = {
  PENDING: 'Aguardando dono',
  SENT: 'Código enviado',
  EXPIRED: 'Expirado',
  CANCELLED: 'Cancelado',
};

export type EventType = 'COOP_SESSION' | 'SLOT_RESERVATION';

export const EVENT_TYPE_LABELS: Record<EventType, string> = {
  COOP_SESSION: 'Jogatina Co-op',
  SLOT_RESERVATION: 'Reserva de Slot',
};

export type RsvpStatus = 'GOING' | 'MAYBE' | 'DECLINED';

export const RSVP_LABELS: Record<RsvpStatus, string> = {
  GOING: 'Vou',
  MAYBE: 'Talvez',
  DECLINED: 'Não vou',
};

export type BillingCycle = 'MONTHLY' | 'ANNUAL';

export const BILLING_CYCLE_LABELS: Record<BillingCycle, string> = {
  MONTHLY: 'Mensal',
  ANNUAL: 'Anual (÷12)',
};

export type WishlistScope = 'FAMILY' | 'SHARED';

export type WishlistVote = 'FIRE' | 'UP' | 'EYES';

export const WISHLIST_VOTE_META: Record<WishlistVote, { emoji: string; weight: number; label: string }> = {
  FIRE: { emoji: '🔥', weight: 3, label: 'Quero muito' },
  UP: { emoji: '👍', weight: 2, label: 'Topo rachar' },
  EYES: { emoji: '👀', weight: 1, label: 'Curiosidade' },
};

export type WishlistItemStatus = 'OPEN' | 'CROWDFUNDING' | 'BOUGHT';
export type CrowdfundStatus = 'OPEN' | 'COMPLETED' | 'CANCELLED';
export type PlayLogSource = 'session_timer' | 'steam_sync' | 'manual';

export const PLAY_LOG_SOURCE_LABELS: Record<PlayLogSource, string> = {
  session_timer: 'Sessão',
  steam_sync: 'Steam',
  manual: 'Manual',
};

export type ChatCategory = 'MESSAGE' | 'SESSION' | 'EVENT' | 'CROWDFUND' | 'TWO_FACTOR' | 'SYSTEM';

export const CHAT_CATEGORY_LABELS: Record<ChatCategory, string> = {
  MESSAGE: 'Mensagens',
  SESSION: 'Sessões/Fila',
  EVENT: 'Eventos',
  CROWDFUND: 'Vaquinhas',
  TWO_FACTOR: '2FA',
  SYSTEM: 'Sistema',
};

export type ChatCardType = 'NONE' | '2fa_request' | 'event_card' | 'crowdfund_card' | 'queue_offer';

export type DiscordTrigger =
  | 'CHECK_IN_OUT'
  | 'QUEUE_OFFER'
  | 'NEW_EVENT'
  | 'NEW_CROWDFUND'
  | 'CROWDFUND_DONE'
  | 'TWO_FA_REQUEST'
  | 'NEW_GAME';

export interface DiscordTriggerMeta {
  id: DiscordTrigger;
  key: keyof Omit<DiscordConfig, 'webhookUrl' | 'enabled'>;
  label: string;
}

export const DISCORD_TRIGGERS: DiscordTriggerMeta[] = [
  { id: 'CHECK_IN_OUT', key: 'checkInOut', label: 'Check-in / Check-out de contas' },
  { id: 'QUEUE_OFFER', key: 'queueOffer', label: 'Oferta de vaga na fila FIFO' },
  { id: 'NEW_EVENT', key: 'newEvent', label: 'Nova jogatina ou reserva na agenda' },
  { id: 'NEW_CROWDFUND', key: 'newCrowdfund', label: 'Nova vaquinha aberta' },
  { id: 'CROWDFUND_DONE', key: 'crowdfundDone', label: 'Vaquinha concluída & migrada' },
  { id: 'TWO_FA_REQUEST', key: 'twoFaRequest', label: 'Pedido de 2FA (sem expor código)' },
  { id: 'NEW_GAME', key: 'newGame', label: 'Novo jogo adicionado ao catálogo' },
];

export type SquadTab =
  | 'ACCOUNTS'
  | 'FEED'
  | 'AGENDA'
  | 'CATALOG'
  | 'WISHLISTS'
  | 'SETTLEMENT'
  | 'RANKING'
  | 'CHAT';

export const SQUAD_TABS: { id: SquadTab; title: string }[] = [
  { id: 'ACCOUNTS', title: 'Contas' },
  { id: 'FEED', title: 'Feed' },
  { id: 'AGENDA', title: 'Agenda' },
  { id: 'CATALOG', title: 'Catálogo' },
  { id: 'WISHLISTS', title: 'Wishlists' },
  { id: 'SETTLEMENT', title: 'Vaquinha' },
  { id: 'RANKING', title: 'Ranking' },
  { id: 'CHAT', title: 'Chat' },
];

export const AVATAR_COLORS = [
  '#CBA6F7',
  '#5EEAD4',
  '#7DD3FC',
  '#FDA4AF',
  '#FBBF24',
  '#34D399',
];

export const FAMILY_EMOJIS = ['🎮', '🛡️', '⚔️', '👾', '🚀', '🔥', '🏆', '🦊'];

export interface UserProfile {
  id: string;
  name: string;
  handle: string;
  avatarColorHex: string;
  pixKey: string;
  pixCity: string;
  steamId: string;
  familyIds: string[];
  fcmTokens: string[];
  createdAt?: Timestamp | null;
  updatedAt?: Timestamp | null;
}

export interface MemberProfileSnapshot {
  uid: string;
  name: string;
  handle: string;
  avatarColorHex: string;
  pixKey: string;
  pixCity: string;
  steamId: string;
}

export interface DiscordConfig {
  webhookUrl: string;
  enabled: boolean;
  checkInOut: boolean;
  queueOffer: boolean;
  newEvent: boolean;
  newCrowdfund: boolean;
  crowdfundDone: boolean;
  twoFaRequest: boolean;
  newGame: boolean;
}

export const DEFAULT_DISCORD_CONFIG: DiscordConfig = {
  webhookUrl: '',
  enabled: false,
  checkInOut: true,
  queueOffer: true,
  newEvent: true,
  newCrowdfund: true,
  crowdfundDone: true,
  twoFaRequest: true,
  newGame: true,
};

export interface Family {
  id: string;
  name: string;
  emoji: string;
  accentColorHex: string;
  inviteCode: string;
  memberUids: string[];
  memberRoles: Record<string, string>;
  memberProfiles: Record<string, Partial<MemberProfileSnapshot>>;
  discordConfig: Partial<DiscordConfig>;
  createdByUid: string;
  createdAt?: Timestamp | null;
  updatedAt?: Timestamp | null;
}

export interface SharedAccount {
  id: string;
  memberUids: string[];
  name: string;
  platform: string;
  ruleProfile: string;
  ownerId: string;
  maxOnlineSlots: number;
  allowOfflineBypass: boolean;
  primaryConsoleHolderId?: string | null;
  ownershipType: string;
  rulesNote?: string | null;
  createdAt?: Timestamp | null;
  updatedAt?: Timestamp | null;
}

export interface GameCopy {
  accountId: string;
  platform: string;
  seats: number;
}

export interface CatalogGame {
  id: string;
  memberUids: string[];
  gameKey: string;
  title: string;
  genres: string[];
  releaseYear: number;
  coop: boolean;
  maxCoopPlayers: number;
  estimatedHours: number;
  copies: GameCopy[];
  coverUrl?: string | null;
  createdByUid: string;
  createdAt?: Timestamp | null;
  updatedAt?: Timestamp | null;
}

export interface GameProgress {
  id: string;
  gameKey: string;
  title: string;
  status: string;
  rating: number;
  review?: string | null;
  wantCoop: boolean;
  beatenAt?: Timestamp | null;
  createdAt?: Timestamp | null;
  updatedAt?: Timestamp | null;
}

export interface ActiveSession {
  id: string;
  memberUids: string[];
  accountId: string;
  gameId?: string | null;
  gameTitle?: string | null;
  userId: string;
  startedAt?: Timestamp | null;
  estimatedEndAt?: Timestamp | null;
  offlineMode: boolean;
  loanExpiresAt?: Timestamp | null;
  status: string;
  nudgedByUserId?: string | null;
  graceDeadlineAt?: Timestamp | null;
  createdAt?: Timestamp | null;
  updatedAt?: Timestamp | null;
}

export interface QueueEntry {
  id: string;
  memberUids: string[];
  accountId: string;
  gameId?: string | null;
  userId: string;
  status: string;
  offerExpiresAt?: Timestamp | null;
  createdAt?: Timestamp | null;
  updatedAt?: Timestamp | null;
}

export interface TwoFactorRequest {
  id: string;
  memberUids: string[];
  accountId: string;
  requesterId: string;
  ownerId: string;
  status: string;
  code?: string | null;
  expiresAt?: Timestamp | null;
  createdAt?: Timestamp | null;
  updatedAt?: Timestamp | null;
}

export interface ScheduledEvent {
  id: string;
  memberUids: string[];
  type: string;
  title: string;
  accountId?: string | null;
  gameId?: string | null;
  startAt?: Timestamp | null;
  durationMinutes: number;
  voiceChannel?: string | null;
  rsvps: Record<string, string>;
  createdByUid: string;
  createdAt?: Timestamp | null;
  updatedAt?: Timestamp | null;
}

export interface Subscription {
  id: string;
  memberUids: string[];
  name: string;
  billingCycle: string;
  costCents: number;
  payerId: string;
  participants: string[];
  participantShares: Record<string, number>;
  manualLastUsedAt?: Timestamp | null;
  createdAt?: Timestamp | null;
  updatedAt?: Timestamp | null;
}

export interface SettlementPayment {
  id: string;
  memberUids: string[];
  monthKey: string;
  fromUserId: string;
  toUserId: string;
  amountCents: number;
  createdByUid: string;
  createdAt?: Timestamp | null;
}

export interface PersonalWishlistItem {
  id: string;
  title: string;
  platform: string;
  estimatedPriceCents: number;
  targetPriceCents: number;
  lowestHistoryCents: number;
  coverUrl?: string | null;
}

export interface PersonalWishlistFolder {
  id: string;
  name: string;
  emoji: string;
  items: PersonalWishlistItem[];
  createdAt?: Timestamp | null;
  updatedAt?: Timestamp | null;
}

export interface WishlistFolder {
  id: string;
  memberUids: string[];
  name: string;
  emoji: string;
  scope: string;
  participantUids: string[];
  createdByUid: string;
  createdAt?: Timestamp | null;
  updatedAt?: Timestamp | null;
}

export interface WishlistItem {
  id: string;
  memberUids: string[];
  folderId: string;
  title: string;
  platform: string;
  estimatedPriceCents: number;
  targetPriceCents: number;
  lowestHistoryCents: number;
  votes: Record<string, string>;
  status: string;
  coverUrl?: string | null;
  addedByUid: string;
  createdAt?: Timestamp | null;
  updatedAt?: Timestamp | null;
}

export interface CrowdfundParticipant {
  userId: string;
  shareCents: number;
  paid: boolean;
  sharePercent?: number | null;
}

export interface CrowdfundGoal {
  id: string;
  memberUids: string[];
  wishlistItemId: string;
  gameTitle: string;
  targetAccountId: string;
  buyerId: string;
  totalCents: number;
  participants: CrowdfundParticipant[];
  status: string;
  coverUrl?: string | null;
  createdByUid: string;
  createdAt?: Timestamp | null;
  updatedAt?: Timestamp | null;
}

export interface PlayLog {
  id: string;
  memberUids: string[];
  userId: string;
  gameKey: string;
  gameTitle: string;
  accountId?: string | null;
  source: string;
  durationMinutes: number;
  wasOnTime: boolean;
  playedAt?: Timestamp | null;
  createdAt?: Timestamp | null;
}

export interface ChatMessage {
  id: string;
  memberUids: string[];
  senderId: string;
  category: string;
  cardType: string;
  text: string;
  metadata: Record<string, string>;
  reactions: Record<string, string[]>;
  createdAt?: Timestamp | null;
  updatedAt?: Timestamp | null;
}

export interface ReadState {
  id: string;
  memberUids: string[];
  userId: string;
  lastReadChatAt?: Timestamp | null;
  updatedAt?: Timestamp | null;
}

export type SocialPostType = 'TEXT' | 'REVIEW';

export interface SocialPostComment {
  id: string;
  authorId: string;
  text: string;
  createdAtMillis: number;
}

export interface SocialPost {
  id: string;
  memberUids: string[];
  authorId: string;
  type: SocialPostType | string;
  text: string;
  gameKey?: string | null;
  gameTitle?: string | null;
  gameCoverUrl?: string | null;
  rating?: number | null;
  gameStatus?: string | null;
  wantCoop: boolean;
  reactions: Record<string, string[]>;
  comments: SocialPostComment[];
  createdAt?: Timestamp | null;
  updatedAt?: Timestamp | null;
}

export function socialReviewPostId(uid: string, gameKey: string): string {
  const safeUid = uid.replace(/[^a-zA-Z0-9_-]/g, '_');
  const safeKey = gameKey.replace(/[^a-zA-Z0-9_-]/g, '_') || 'game';
  return `review_${safeUid}_${safeKey}`.slice(0, 128);
}

export function parseSocialPostType(raw?: string | null): SocialPostType {
  return (raw ?? '').trim().toUpperCase() === 'REVIEW' ? 'REVIEW' : 'TEXT';
}

export interface MemberGameProgress {
  id: string;
  memberUids: string[];
  userId: string;
  gameKey: string;
  title: string;
  status: string;
  rating: number;
  wantCoop: boolean;
  createdAt?: Timestamp | null;
  updatedAt?: Timestamp | null;
}

export function memberProgressDocId(uid: string, gameKey: string): string {
  const safeUid = uid.replace(/[^a-zA-Z0-9_-]/g, '_');
  const safeKey = gameKey.replace(/[^a-zA-Z0-9_-]/g, '_') || 'game';
  return `prog_${safeUid}_${safeKey}`.slice(0, 128);
}

export interface FamilyLiveBundle {
  accounts: SharedAccount[];
  games: CatalogGame[];
  activeSessions: ActiveSession[];
  queueEntries: QueueEntry[];
  twoFactorRequests: TwoFactorRequest[];
  scheduledEvents: ScheduledEvent[];
  subscriptions: Subscription[];
  settlementPayments: SettlementPayment[];
  wishlistFolders: WishlistFolder[];
  wishlistItems: WishlistItem[];
  crowdfundGoals: CrowdfundGoal[];
  playLogs: PlayLog[];
  chatMessages: ChatMessage[];
  readState: ReadState | null;
  socialPosts: SocialPost[];
  memberGameProgress: MemberGameProgress[];
}

export const EMPTY_FAMILY_LIVE_BUNDLE: FamilyLiveBundle = {
  accounts: [],
  games: [],
  activeSessions: [],
  queueEntries: [],
  twoFactorRequests: [],
  scheduledEvents: [],
  subscriptions: [],
  settlementPayments: [],
  wishlistFolders: [],
  wishlistItems: [],
  crowdfundGoals: [],
  playLogs: [],
  chatMessages: [],
  readState: null,
  socialPosts: [],
  memberGameProgress: [],
};

export interface NotificationPreferences {
  chatEnabled: boolean;
  urgentEnabled: boolean;
  promosEnabled: boolean;
}

export const DEFAULT_NOTIFICATION_PREFERENCES: NotificationPreferences = {
  chatEnabled: true,
  urgentEnabled: true,
  promosEnabled: true,
};

// ===== Exact helper functions matching Android Models.kt =====

export function javaStringHashCode(str: string): number {
  let h = 0;
  for (let i = 0; i < str.length; i++) {
    h = (Math.imul(31, h) + str.charCodeAt(i)) | 0;
  }
  return h;
}

export function normalizeGameKey(title: string): string {
  const nfd = title.trim().toLowerCase().normalize('NFD');
  const ascii = nfd
    .replace(/[\u0300-\u036f]/g, '')
    .replace(/[^a-z0-9]+/g, '_')
    .replace(/^_+|_+$/g, '');
  if (!ascii) {
    return `game_${javaStringHashCode(title) >>> 0}`;
  }
  return ascii.slice(0, 120);
}

/**
 * Canonical cross-platform merge key used to unify duplicate catalog entries
 * regardless of spacing, hyphens, trademark symbols, or platform.
 */
export function canonicalCatalogMergeKey(raw: string): string {
  const stripped = raw.replace(/[™®©]/g, '').trim();
  const base = normalizeGameKey(stripped);
  const compact = base.replace(/_/g, '');
  return compact || base;
}

export function mergeUniqueGameCopies(copies: GameCopy[]): GameCopy[] {
  const byAccount = new Map<string, GameCopy>();
  for (const copy of copies) {
    const accId = (copy.accountId ?? '').trim();
    if (!accId) continue;
    const cleanPlatform = (copy.platform ?? '').trim() || 'Steam';
    const cleanSeats = Math.max(1, Math.round(copy.seats || 1));
    const existing = byAccount.get(accId);
    if (!existing) {
      byAccount.set(accId, { accountId: accId, platform: cleanPlatform, seats: cleanSeats });
    } else {
      byAccount.set(accId, {
        accountId: accId,
        platform: existing.platform || cleanPlatform,
        seats: Math.max(existing.seats, cleanSeats),
      });
    }
    if (byAccount.size >= 20) break;
  }
  return Array.from(byAccount.values());
}

export function mergeCatalogGenres(genreLists: string[][]): string[] {
  const seen = new Set<string>();
  const all: string[] = [];
  for (const list of genreLists) {
    for (const raw of list) {
      const clean = raw.trim();
      const lower = clean.toLowerCase();
      if (clean && !seen.has(lower)) {
        seen.add(lower);
        all.push(clean);
      }
    }
  }
  const nonGeneric = all.filter((g) => g.toLowerCase() !== 'steam');
  return (nonGeneric.length > 0 ? nonGeneric : all).slice(0, 10);
}

export function pickPrimaryCatalogDoc(
  group: CatalogGame[],
  preferNonSelfForUid: string | null = null,
): CatalogGame {
  const sorted = [...group].sort((a, b) => {
    if (preferNonSelfForUid) {
      const aNonSelf = a.createdByUid !== preferNonSelfForUid ? 1 : 0;
      const bNonSelf = b.createdByUid !== preferNonSelfForUid ? 1 : 0;
      if (aNonSelf !== bNonSelf) return bNonSelf - aNonSelf;
    }
    const aDet = a.id === normalizeGameKey(a.title || a.gameKey) ? 1 : 0;
    const bDet = b.id === normalizeGameKey(b.title || b.gameKey) ? 1 : 0;
    if (aDet !== bDet) return bDet - aDet;

    const aCopies = mergeUniqueGameCopies(a.copies).length;
    const bCopies = mergeUniqueGameCopies(b.copies).length;
    if (aCopies !== bCopies) return bCopies - aCopies;

    const aCover = a.coverUrl?.trim() ? 1 : 0;
    const bCover = b.coverUrl?.trim() ? 1 : 0;
    if (aCover !== bCover) return bCover - aCover;

    const aTs = tsToMillis(a.createdAt) ?? Number.MAX_SAFE_INTEGER;
    const bTs = tsToMillis(b.createdAt) ?? Number.MAX_SAFE_INTEGER;
    if (aTs !== bTs) return aTs - bTs;

    return a.id.localeCompare(b.id);
  });
  return sorted[0];
}

export function consolidateCatalogGames(games: CatalogGame[]): CatalogGame[] {
  if (games.length === 0) return [];
  const groups = new Map<string, CatalogGame[]>();
  for (const g of games) {
    const key = canonicalCatalogMergeKey(g.title || g.gameKey);
    const list = groups.get(key) ?? [];
    list.push(g);
    groups.set(key, list);
  }
  const result: CatalogGame[] = [];
  for (const group of groups.values()) {
    const primary = pickPrimaryCatalogDoc(group);
    const mergedCopies = mergeUniqueGameCopies(group.flatMap((g) => g.copies));
    if (group.length === 1 && mergedCopies.length === primary.copies.length) {
      result.push(primary);
      continue;
    }
    const bestCover =
      primary.coverUrl?.trim() ||
      group.find((g) => g.coverUrl?.trim())?.coverUrl?.trim() ||
      null;
    const mergedGenres = mergeCatalogGenres(group.map((g) => g.genres));
    const mergedCoop = group.some((g) => g.coop);
    const mergedMaxCoop = Math.max(1, ...group.map((g) => g.maxCoopPlayers || 1));
    const mergedHours = Math.max(0, ...group.map((g) => g.estimatedHours || 0));
    const bestYear =
      group.find(
        (g) =>
          g.releaseYear >= 1970 &&
          g.releaseYear <= 2100 &&
          g.genres.some((gen) => gen.toLowerCase() !== 'steam'),
      )?.releaseYear ?? primary.releaseYear;
    const bestTitle =
      primary.title.trim() || group.find((g) => g.title.trim())?.title.trim() || primary.gameKey;
    result.push({
      ...primary,
      title: bestTitle,
      gameKey: primary.gameKey.trim() || normalizeGameKey(bestTitle),
      genres: mergedGenres,
      releaseYear: bestYear,
      coop: mergedCoop,
      maxCoopPlayers: mergedMaxCoop,
      estimatedHours: mergedHours,
      copies: mergedCopies,
      coverUrl: bestCover,
    });
  }
  return result;
}

export function countCatalogDuplicates(games: CatalogGame[]): number {
  if (games.length === 0) return 0;
  const uniqueGroups = new Set(games.map((g) => canonicalCatalogMergeKey(g.title || g.gameKey))).size;
  const dupDocs = Math.max(0, games.length - uniqueGroups);
  if (dupDocs > 0) return dupDocs;
  return games.filter((g) => g.copies.length !== mergeUniqueGameCopies(g.copies).length).length;
}

export function catalogPlatformAccentColor(platform: string): string {
  const lower = platform.trim().toLowerCase();
  if (lower.includes('steam')) return '#66C0F4';
  if (lower.includes('playstation') || lower === 'psn' || lower.includes('ps4') || lower.includes('ps5')) {
    return '#4F8EF7';
  }
  if (lower.includes('xbox')) return '#52C41A';
  if (lower.includes('switch') || lower.includes('nintendo')) return '#FF5C77';
  if (lower.includes('streaming')) return '#F9B24E';
  return '#CBA6F7';
}

export function tsToMillis(ts?: Timestamp | null): number | null {
  if (!ts) return null;
  if (typeof (ts as Timestamp).toMillis === 'function') {
    return (ts as Timestamp).toMillis();
  }
  if (typeof (ts as unknown as { seconds?: number }).seconds === 'number') {
    const raw = ts as unknown as { seconds: number; nanoseconds?: number };
    return raw.seconds * 1000 + Math.floor((raw.nanoseconds ?? 0) / 1_000_000);
  }
  return null;
}

export function parseAccountRuleProfile(raw?: string | null): AccountRuleProfile {
  const up = (raw ?? '').trim().toUpperCase() as AccountRuleProfile;
  return up in ACCOUNT_RULE_PROFILES ? up : 'STEAM_FAMILY';
}

export function parseGameStatus(raw?: string | null): GameStatus {
  const up = (raw ?? '').trim().toUpperCase() as GameStatus;
  return up in GAME_STATUS_LABELS ? up : 'BACKLOG';
}

export function parseQueueStatus(raw?: string | null): QueueStatus {
  const up = (raw ?? '').trim().toUpperCase() as QueueStatus;
  return up in QUEUE_STATUS_LABELS ? up : 'WAITING';
}

export function parseTwoFactorStatus(raw?: string | null): TwoFactorStatus {
  const up = (raw ?? '').trim().toUpperCase() as TwoFactorStatus;
  return up in TWO_FACTOR_STATUS_LABELS ? up : 'PENDING';
}

export function parseEventType(raw?: string | null): EventType {
  return (raw ?? '').trim().toUpperCase() === 'SLOT_RESERVATION' ? 'SLOT_RESERVATION' : 'COOP_SESSION';
}

export function parseRsvpStatus(raw?: string | null): RsvpStatus | null {
  const up = (raw ?? '').trim().toUpperCase();
  if (up === 'GOING' || up === 'MAYBE' || up === 'DECLINED') return up;
  return null;
}

export function parseBillingCycle(raw?: string | null): BillingCycle {
  return (raw ?? '').trim().toUpperCase() === 'ANNUAL' ? 'ANNUAL' : 'MONTHLY';
}

export function parseWishlistScope(raw?: string | null): WishlistScope {
  return (raw ?? '').trim().toUpperCase() === 'SHARED' ? 'SHARED' : 'FAMILY';
}

export function parseWishlistItemStatus(raw?: string | null): WishlistItemStatus {
  const up = (raw ?? '').trim().toUpperCase();
  if (up === 'CROWDFUNDING' || up === 'BOUGHT') return up;
  return 'OPEN';
}

export function parseCrowdfundStatus(raw?: string | null): CrowdfundStatus {
  const up = (raw ?? '').trim().toUpperCase();
  if (up === 'COMPLETED' || up === 'CANCELLED') return up;
  return 'OPEN';
}

export function parseChatCategory(raw?: string | null): ChatCategory {
  const up = (raw ?? '').trim().toUpperCase() as ChatCategory;
  return up in CHAT_CATEGORY_LABELS ? up : 'MESSAGE';
}

export function parseChatCardType(raw?: string | null): ChatCardType {
  const low = (raw ?? '').trim().toLowerCase();
  if (low === '2fa_request') return '2fa_request';
  if (low === 'event_card') return 'event_card';
  if (low === 'crowdfund_card') return 'crowdfund_card';
  if (low === 'queue_offer') return 'queue_offer';
  return 'NONE';
}

export function getMemberSnapshot(family: Family | null | undefined, uid: string): MemberProfileSnapshot {
  const raw = family?.memberProfiles?.[uid];
  return {
    uid,
    name: raw?.name?.trim() || 'Jogador',
    handle: raw?.handle?.trim() || '@jogador',
    avatarColorHex: raw?.avatarColorHex?.trim() || '#CBA6F7',
    pixKey: raw?.pixKey?.trim() || '',
    pixCity: raw?.pixCity?.trim() || 'SAO PAULO',
    steamId: raw?.steamId?.trim() || '',
  };
}

export function getAllFamilyMembers(family: Family | null | undefined): MemberProfileSnapshot[] {
  if (!family) return [];
  return family.memberUids.map((uid) => getMemberSnapshot(family, uid));
}

export function getMemberRole(family: Family | null | undefined, uid: string): MemberRole {
  return (family?.memberRoles?.[uid] ?? '').toUpperCase() === 'ADMIN' ? 'ADMIN' : 'MEMBER';
}

export function parseDiscordConfig(raw?: Partial<DiscordConfig> | null): DiscordConfig {
  return {
    webhookUrl: raw?.webhookUrl ?? '',
    enabled: Boolean(raw?.enabled),
    checkInOut: raw?.checkInOut ?? true,
    queueOffer: raw?.queueOffer ?? true,
    newEvent: raw?.newEvent ?? true,
    newCrowdfund: raw?.newCrowdfund ?? true,
    crowdfundDone: raw?.crowdfundDone ?? true,
    twoFaRequest: raw?.twoFaRequest ?? true,
    newGame: raw?.newGame ?? true,
  };
}

export function isDiscordTriggerEnabled(cfg: DiscordConfig, trigger: DiscordTrigger): boolean {
  if (!cfg.enabled || !cfg.webhookUrl.trim()) return false;
  const meta = DISCORD_TRIGGERS.find((t) => t.id === trigger);
  return meta ? Boolean(cfg[meta.key]) : false;
}

export function subscriptionHasCustomShares(sub: Subscription): boolean {
  return Object.values(sub.participantShares ?? {}).some((v) => typeof v === 'number' && v > 0);
}

export function firstName(fullName: string): string {
  const clean = fullName.trim();
  return clean ? clean.split(/\s+/)[0] : 'Jogador';
}
