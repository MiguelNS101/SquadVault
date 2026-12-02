import {
  type CrowdfundGoal,
  type Family,
  type GameProgress,
  type PlayLog,
  type ScheduledEvent,
  type SettlementPayment,
  type SharedAccount,
  getAllFamilyMembers,
  getMemberSnapshot,
  parseCrowdfundStatus,
  parseGameStatus,
  parseRsvpStatus,
  tsToMillis,
} from '../types/models';

export type RankingPeriod = 'WEEKLY' | 'MONTHLY' | 'ANNUAL';

export const RANKING_PERIOD_LABELS: Record<RankingPeriod, string> = {
  WEEKLY: 'Semanal',
  MONTHLY: 'Mensal',
  ANNUAL: 'Anual',
};

export type RankingCategory =
  | 'MARATONISTA'
  | 'CACADOR_CREDITOS'
  | 'PLATINADOR'
  | 'MECENAS'
  | 'PONTUALIDADE';

export const RANKING_CATEGORY_META: Record<RankingCategory, { label: string; unitLabel: string }> = {
  MARATONISTA: { label: 'Maratonista', unitLabel: 'h' },
  CACADOR_CREDITOS: { label: 'Caçador de Créditos', unitLabel: 'zerados' },
  PLATINADOR: { label: 'Platinador', unitLabel: 'platinas' },
  MECENAS: { label: 'Mecenas do Grupo', unitLabel: 'vaquinhas/contas' },
  PONTUALIDADE: { label: 'Pontualidade', unitLabel: '% no prazo' },
};

export interface LeaderboardEntry {
  userId: string;
  displayName: string;
  handle: string;
  avatarColorHex: string;
  score: number;
  formattedValue: string;
  rank: number;
  sessionsCount: number;
  timerMinutes: number;
  steamMinutes: number;
  manualMinutes: number;
}

export interface SquadBadgeDef {
  id:
    | 'coruja'
    | 'mecenas'
    | 'relogio_suico'
    | 'platinador'
    | 'critico'
    | 'maratonista'
    | 'espirito_coop'
    | 'parceiro_rateio';
  title: string;
  emoji: string;
  description: string;
  accentColor: string;
}

export const SQUAD_BADGES: SquadBadgeDef[] = [
  { id: 'coruja', title: 'Coruja', emoji: '🦉', description: 'Jogou na madrugada (00h–05h)', accentColor: '#A855F7' },
  { id: 'mecenas', title: 'Mecenas', emoji: '💎', description: 'Compartilha conta ou patrocinou vaquinha', accentColor: '#10B981' },
  { id: 'relogio_suico', title: 'Relógio Suíço', emoji: '⏱️', description: '90%+ de check-outs no prazo', accentColor: '#38BDF8' },
  { id: 'platinador', title: 'Platinador', emoji: '🏆', description: 'Platinou pelo menos 1 jogo', accentColor: '#F59E0B' },
  { id: 'critico', title: 'Crítico da Família', emoji: '✍️', description: 'Publicou 2+ reviews com nota', accentColor: '#F472B6' },
  { id: 'maratonista', title: 'Maratonista', emoji: '🔥', description: 'Acumulou 20h+ registradas', accentColor: '#FB923C' },
  { id: 'espirito_coop', title: 'Espírito Co-op', emoji: '🤝', description: 'Confirmou 2+ jogatinas Co-op', accentColor: '#818CF8' },
  { id: 'parceiro_rateio', title: 'Parceiro de Rateio', emoji: '💸', description: 'Acertou rateio em dia no mês', accentColor: '#2DD4BF' },
];

export interface BadgeStatus {
  badge: SquadBadgeDef;
  unlocked: boolean;
  progressLabel: string;
  progressFraction: number;
}

export interface MemberProfileStats {
  totalMinutes: number;
  beatenCount: number;
  platinatedCount: number;
  lentMinutes: number;
  punctualityPct: number;
  onTimeSessions: number;
  totalTimedSessions: number;
}

export interface SquadWrappedData {
  year: number;
  totalMinutes: number;
  topGameTitle: string;
  topGameMinutes: number;
  gamesBeaten: number;
  gamesPlatinated: number;
  punctualityPct: number;
  coopEventsJoined: number;
  unlockedBadgesCount: number;
  favoritePartnerName: string;
}

export function formatMinutesHm(minutes: number): string {
  const safe = Math.max(0, Math.round(minutes));
  const h = Math.trunc(safe / 60);
  const m = safe % 60;
  if (h === 0) return `${m}m`;
  if (m === 0) return `${h}h`;
  return `${h}h ${m}m`;
}

export const RankingEngine = {
  computeLeaderboard(
    family: Family,
    category: RankingCategory,
    period: RankingPeriod,
    playLogs: PlayLog[],
    accounts: SharedAccount[],
    crowdfunds: CrowdfundGoal[],
    currentUserProgress: GameProgress[],
    currentUserId: string,
    nowMillis: number = Date.now(),
  ): LeaderboardEntry[] {
    const days = period === 'WEEKLY' ? 7 : period === 'MONTHLY' ? 30 : 365;
    const cutoff = nowMillis - days * 86_400_000;
    const filteredLogs = playLogs.filter((l) => (tsToMillis(l.playedAt) ?? 0) >= cutoff);

    const raw = getAllFamilyMembers(family).map((member) => {
      const uid = member.uid;
      const userLogs = filteredLogs.filter((l) => l.userId === uid);
      const timerMinutes = userLogs.filter((l) => l.source === 'session_timer').reduce((s, l) => s + l.durationMinutes, 0);
      const steamMinutes = userLogs.filter((l) => l.source === 'steam_sync').reduce((s, l) => s + l.durationMinutes, 0);
      const manualMinutes = userLogs.filter((l) => l.source === 'manual').reduce((s, l) => s + l.durationMinutes, 0);

      let score = 0;
      let formattedValue = '0';

      if (category === 'MARATONISTA') {
        const mins = userLogs.reduce((s, l) => s + l.durationMinutes, 0);
        score = mins / 60;
        formattedValue = formatMinutesHm(mins);
      } else if (category === 'CACADOR_CREDITOS') {
        let count: number;
        if (uid === currentUserId) {
          count = currentUserProgress.filter((p) => {
            const st = parseGameStatus(p.status);
            const ts = tsToMillis(p.beatenAt) ?? tsToMillis(p.updatedAt) ?? nowMillis;
            return (st === 'ZERADO' || st === 'PLATINADO') && ts >= cutoff;
          }).length;
        } else {
          const byGame = new Map<string, number>();
          for (const l of userLogs) {
            byGame.set(l.gameKey, (byGame.get(l.gameKey) ?? 0) + l.durationMinutes);
          }
          count = [...byGame.values()].filter((m) => m >= 180).length;
        }
        score = count;
        formattedValue = `${count} jogos`;
      } else if (category === 'PLATINADOR') {
        let count: number;
        if (uid === currentUserId) {
          count = currentUserProgress.filter((p) => parseGameStatus(p.status) === 'PLATINADO').length;
        } else {
          const byGame = new Map<string, number>();
          for (const l of userLogs) {
            byGame.set(l.gameKey, (byGame.get(l.gameKey) ?? 0) + l.durationMinutes);
          }
          count = [...byGame.values()].filter((m) => m >= 600).length;
        }
        score = count;
        formattedValue = `${count} platinas`;
      } else if (category === 'MECENAS') {
        const ownedAccounts = accounts.filter((a) => a.ownerId === uid).length;
        const paidCrowdfunds = crowdfunds.filter(
          (g) =>
            parseCrowdfundStatus(g.status) !== 'CANCELLED' &&
            (g.participants ?? []).some((p) => p.userId === uid && p.paid),
        ).length;
        const total = ownedAccounts * 2 + paidCrowdfunds;
        score = total;
        formattedValue = `${total} pts`;
      } else {
        const sessionLogs = userLogs.filter((l) => l.source === 'session_timer');
        const pct =
          sessionLogs.length === 0
            ? 100
            : (sessionLogs.filter((l) => l.wasOnTime).length / sessionLogs.length) * 100;
        score = pct;
        formattedValue = `${Math.trunc(pct)}%`;
      }

      return {
        userId: uid,
        displayName: member.name,
        handle: member.handle,
        avatarColorHex: member.avatarColorHex,
        score,
        formattedValue,
        rank: 1,
        sessionsCount: userLogs.length,
        timerMinutes,
        steamMinutes,
        manualMinutes,
      };
    });

    return raw
      .sort((a, b) => b.score - a.score)
      .map((entry, idx) => ({ ...entry, rank: idx + 1 }));
  },
};

export const BadgesEngine = {
  computeMemberProfileStats(
    userId: string,
    isCurrentUser: boolean,
    playLogs: PlayLog[],
    gameProgress: GameProgress[],
    accounts: SharedAccount[],
  ): MemberProfileStats {
    const userLogs = playLogs.filter((l) => l.userId === userId);
    const totalMinutes = userLogs.reduce((s, l) => s + l.durationMinutes, 0);

    const ownedAccountIds = new Set(accounts.filter((a) => a.ownerId === userId).map((a) => a.id));
    const lentMinutes = playLogs
      .filter((l) => l.userId !== userId && l.accountId && ownedAccountIds.has(l.accountId))
      .reduce((s, l) => s + l.durationMinutes, 0);

    const sessionLogs = userLogs.filter((l) => l.source === 'session_timer');
    const onTimeSessions = sessionLogs.filter((l) => l.wasOnTime).length;
    const punctualityPct =
      sessionLogs.length === 0 ? 100 : Math.trunc((onTimeSessions * 100) / sessionLogs.length);

    let beatenCount: number;
    let platinatedCount: number;
    if (isCurrentUser) {
      beatenCount = gameProgress.filter((p) => {
        const st = parseGameStatus(p.status);
        return st === 'ZERADO' || st === 'PLATINADO';
      }).length;
      platinatedCount = gameProgress.filter((p) => parseGameStatus(p.status) === 'PLATINADO').length;
    } else {
      const byGame = new Map<string, number>();
      for (const l of userLogs) {
        byGame.set(l.gameKey, (byGame.get(l.gameKey) ?? 0) + l.durationMinutes);
      }
      const vals = [...byGame.values()];
      beatenCount = vals.filter((m) => m >= 180).length;
      platinatedCount = vals.filter((m) => m >= 600).length;
    }

    return {
      totalMinutes,
      beatenCount,
      platinatedCount,
      lentMinutes,
      punctualityPct,
      onTimeSessions,
      totalTimedSessions: sessionLogs.length,
    };
  },

  evaluateBadges(
    userId: string,
    playLogs: PlayLog[],
    gameProgress: GameProgress[],
    accounts: SharedAccount[],
    crowdfunds: CrowdfundGoal[],
    events: ScheduledEvent[],
    payments: SettlementPayment[],
  ): BadgeStatus[] {
    const myLogs = playLogs.filter((l) => l.userId === userId);
    const totalMinutes = myLogs.reduce((s, l) => s + l.durationMinutes, 0);

    const nightLogs = myLogs.filter((l) => {
      const ms = tsToMillis(l.playedAt);
      if (ms === null) return false;
      const hour = new Date(ms).getHours();
      return hour >= 0 && hour <= 5;
    }).length;

    const ownedAccountIds = new Set(accounts.filter((a) => a.ownerId === userId).map((a) => a.id));
    const lentMinutes = playLogs
      .filter((l) => l.userId !== userId && l.accountId && ownedAccountIds.has(l.accountId))
      .reduce((s, l) => s + l.durationMinutes, 0);
    const lentHours = Math.trunc(lentMinutes / 60);
    const ownsAccountOrFunded =
      ownedAccountIds.size > 0 ||
      crowdfunds.some((g) => (g.participants ?? []).some((p) => p.userId === userId && p.paid));
    const mecenasUnlocked = ownsAccountOrFunded || lentHours >= 5;
    const mecenasLabel =
      lentHours > 0
        ? `${lentHours}h / 5h emprestadas`
        : ownsAccountOrFunded
          ? 'Patrocinador ativo'
          : '0h / 5h emprestadas';
    const mecenasFraction = mecenasUnlocked ? 1 : Math.min(1, Math.max(0, lentMinutes / 300));

    const sessionLogs = myLogs.filter((l) => l.source === 'session_timer');
    const onTimePct =
      sessionLogs.length === 0
        ? 0
        : Math.trunc((sessionLogs.filter((l) => l.wasOnTime).length * 100) / sessionLogs.length);
    const swissUnlocked = sessionLogs.length > 0 && onTimePct >= 90;

    const platinums = gameProgress.filter((p) => parseGameStatus(p.status) === 'PLATINADO').length;
    const reviews = gameProgress.filter((p) => p.rating > 0 && Boolean(p.review?.trim())).length;
    const coopJoined = events.filter((e) => parseRsvpStatus(e.rsvps?.[userId]) === 'GOING').length;
    const settled = payments.filter((p) => p.fromUserId === userId || p.toUserId === userId).length;

    const byId = Object.fromEntries(SQUAD_BADGES.map((b) => [b.id, b])) as Record<
      SquadBadgeDef['id'],
      SquadBadgeDef
    >;

    return [
      {
        badge: byId.coruja,
        unlocked: nightLogs >= 1,
        progressLabel: `${nightLogs} sessão(ões) na madrugada`,
        progressFraction: nightLogs >= 1 ? 1 : 0,
      },
      {
        badge: byId.mecenas,
        unlocked: mecenasUnlocked,
        progressLabel: mecenasLabel,
        progressFraction: mecenasFraction,
      },
      {
        badge: byId.relogio_suico,
        unlocked: swissUnlocked,
        progressLabel:
          sessionLogs.length === 0 ? '0 sessões medidas' : `${onTimePct}% em ${sessionLogs.length} sessões`,
        progressFraction: sessionLogs.length === 0 ? 0 : Math.min(1, Math.max(0, onTimePct / 90)),
      },
      {
        badge: byId.platinador,
        unlocked: platinums >= 1,
        progressLabel: `${platinums} platina(s) conquistada(s)`,
        progressFraction: platinums >= 1 ? 1 : 0,
      },
      {
        badge: byId.critico,
        unlocked: reviews >= 2,
        progressLabel: `${reviews}/2 reviews publicadas`,
        progressFraction: Math.min(1, Math.max(0, reviews / 2)),
      },
      {
        badge: byId.maratonista,
        unlocked: totalMinutes >= 1200,
        progressLabel: `${Math.trunc(totalMinutes / 60)}h / 20h registradas`,
        progressFraction: Math.min(1, Math.max(0, totalMinutes / 1200)),
      },
      {
        badge: byId.espirito_coop,
        unlocked: coopJoined >= 2,
        progressLabel: `${coopJoined}/2 jogatinas Co-op`,
        progressFraction: Math.min(1, Math.max(0, coopJoined / 2)),
      },
      {
        badge: byId.parceiro_rateio,
        unlocked: settled >= 1,
        progressLabel: `${settled} acerto(s) confirmado(s)`,
        progressFraction: settled >= 1 ? 1 : 0,
      },
    ];
  },

  computeWrapped(
    userId: string,
    family: Family | null,
    playLogs: PlayLog[],
    gameProgress: GameProgress[],
    events: ScheduledEvent[],
    badges: BadgeStatus[],
    year: number = new Date().getFullYear(),
  ): SquadWrappedData {
    const myLogs = playLogs.filter((l) => l.userId === userId);
    const totalMinutes = myLogs.reduce((s, l) => s + l.durationMinutes, 0);

    const byGame = new Map<string, number>();
    for (const l of myLogs) {
      byGame.set(l.gameTitle, (byGame.get(l.gameTitle) ?? 0) + l.durationMinutes);
    }
    let topGameTitle = 'Nenhum jogo registrado ainda';
    let topGameMinutes = 0;
    for (const [title, mins] of byGame.entries()) {
      if (mins > topGameMinutes) {
        topGameTitle = title;
        topGameMinutes = mins;
      }
    }

    const sessionLogs = myLogs.filter((l) => l.source === 'session_timer');
    const punctualityPct =
      sessionLogs.length === 0
        ? 100
        : Math.trunc((sessionLogs.filter((l) => l.wasOnTime).length * 100) / sessionLogs.length);
    const gamesBeaten = gameProgress.filter((p) => {
      const st = parseGameStatus(p.status);
      return st === 'ZERADO' || st === 'PLATINADO';
    }).length;
    const gamesPlatinated = gameProgress.filter((p) => parseGameStatus(p.status) === 'PLATINADO').length;
    const coopEventsJoined = events.filter((e) => parseRsvpStatus(e.rsvps?.[userId]) === 'GOING').length;

    const partnerCounts = new Map<string, number>();
    for (const ev of events) {
      if (parseRsvpStatus(ev.rsvps?.[userId]) !== 'GOING') continue;
      for (const [otherUid, status] of Object.entries(ev.rsvps ?? {})) {
        if (otherUid !== userId && String(status).toUpperCase() === 'GOING') {
          partnerCounts.set(otherUid, (partnerCounts.get(otherUid) ?? 0) + 1);
        }
      }
    }
    let bestPartnerUid: string | null = null;
    let bestCount = 0;
    for (const [pUid, cnt] of partnerCounts.entries()) {
      if (cnt > bestCount) {
        bestPartnerUid = pUid;
        bestCount = cnt;
      }
    }

    const favoritePartnerName =
      bestPartnerUid && family
        ? getMemberSnapshot(family, bestPartnerUid).name
        : (getAllFamilyMembers(family).find((m) => m.uid !== userId)?.name ?? 'Seu Squad');

    return {
      year,
      totalMinutes,
      topGameTitle,
      topGameMinutes,
      gamesBeaten,
      gamesPlatinated,
      punctualityPct,
      coopEventsJoined,
      unlockedBadgesCount: badges.filter((b) => b.unlocked).length,
      favoritePartnerName,
    };
  },
};
