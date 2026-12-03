import {
  type CrowdfundGoal,
  type CrowdfundParticipant,
  type WishlistItem,
  type WishlistVote,
  WISHLIST_VOTE_META,
} from '../types/models';
import { SettlementEngine } from './settlementEngine';

export interface PriceRadarStatus {
  isAtOrBelowTarget: boolean;
  isHistoricLow: boolean;
  discountFromEstimatedPct: number;
  badgeText: string;
}

export interface CrowdfundProgress {
  paidCents: number;
  totalCents: number;
  paidCount: number;
  totalParticipants: number;
  progressFraction: number;
  allPaid: boolean;
}

export const WishlistEngine = {
  evaluatePriceRadar(item: WishlistItem): PriceRadarStatus {
    const est = item.estimatedPriceCents;
    const target = item.targetPriceCents;
    const low = item.lowestHistoryCents;
    const atTarget = target > 0 && est >= 1 && est <= target;
    const historicLow = low > 0 && est >= 1 && est <= low;
    const pct =
      est > 0 && target >= 1 && target < est
        ? Math.trunc(((est - target) / est) * 100)
        : 0;

    let badge = 'Monitorando';
    if (historicLow) badge = 'Menor histórico!';
    else if (atTarget) badge = 'No preço alvo!';
    else if (target > 0) badge = `Meta: -${pct}%`;

    return {
      isAtOrBelowTarget: atTarget,
      isHistoricLow: historicLow,
      discountFromEstimatedPct: pct,
      badgeText: badge,
    };
  },

  hypeScore(item: WishlistItem): number {
    return Object.values(item.votes ?? {}).reduce((sum, raw) => {
      const meta = WISHLIST_VOTE_META[raw as WishlistVote];
      return sum + (meta?.weight ?? 0);
    }, 0);
  },

  voteCounts(item: WishlistItem): Record<WishlistVote, number> {
    const counts: Record<WishlistVote, number> = { FIRE: 0, UP: 0, EYES: 0 };
    for (const raw of Object.values(item.votes ?? {})) {
      if (raw === 'FIRE' || raw === 'UP' || raw === 'EYES') {
        counts[raw]++;
      }
    }
    return counts;
  },

  buildParticipants(
    participantUids: string[],
    totalCents: number,
    buyerId: string,
    percentagesByUid?: Record<string, number> | null,
  ): CrowdfundParticipant[] {
    const distinct: string[] = [];
    for (const u of participantUids) {
      if (u && !distinct.includes(u)) distinct.push(u);
    }
    if (distinct.length === 0) return [];

    const hasCustom =
      Boolean(percentagesByUid) &&
      Object.values(percentagesByUid ?? {}).some((v) => typeof v === 'number' && v > 0);

    const allocated = SettlementEngine.allocateCentsByPercentage(
      Math.max(1, totalCents),
      distinct,
      hasCustom ? percentagesByUid : null,
    );

    const totalPct = hasCustom
      ? distinct.reduce((s, u) => s + Math.max(0, percentagesByUid?.[u] ?? 0), 0)
      : 0;

    const out: CrowdfundParticipant[] = [];
    for (const uid of distinct) {
      const share = allocated[uid] ?? 0;
      if (hasCustom && share <= 0) continue;
      const pct =
        hasCustom && totalPct > 0
          ? Math.round((((percentagesByUid?.[uid] ?? 0) / totalPct) * 100) * 10) / 10
          : null;
      out.push({
        userId: uid,
        shareCents: Math.max(1, share),
        paid: uid === buyerId,
        sharePercent: pct,
      });
    }
    return out;
  },

  recomputeParticipantsForJoin(
    existing: CrowdfundParticipant[],
    totalCents: number,
    buyerId: string,
    joiningUid: string,
  ): CrowdfundParticipant[] {
    const cleanUid = joiningUid.trim();
    if (!cleanUid) return existing;
    if (existing.some((p) => p.userId === cleanUid)) return existing;

    const paidByUid = new Map<string, boolean>(existing.map((p) => [p.userId, p.paid]));
    const nextUids = [...existing.map((p) => p.userId), cleanUid];
    const hasCustomPct = existing.some((p) => p.sharePercent != null && p.sharePercent > 0);

    let weights: Record<string, number> | null = null;
    if (hasCustomPct && existing.length > 0) {
      const existingWeights: Record<string, number> = {};
      let sum = 0;
      for (const p of existing) {
        const w =
          p.shareCents > 0
            ? p.shareCents
            : p.sharePercent && p.sharePercent > 0
              ? p.sharePercent
              : 100 / existing.length;
        existingWeights[p.userId] = w;
        sum += w;
      }
      existingWeights[cleanUid] = sum / existing.length;
      weights = existingWeights;
    }

    return WishlistEngine.buildParticipants(nextUids, totalCents, buyerId, weights).map((p) => ({
      ...p,
      paid: paidByUid.has(p.userId) ? Boolean(paidByUid.get(p.userId)) : p.userId === buyerId,
    }));
  },

  recomputeParticipantsForLeave(
    existing: CrowdfundParticipant[],
    totalCents: number,
    buyerId: string,
    leavingUid: string,
  ): CrowdfundParticipant[] {
    const remaining = existing.filter((p) => p.userId !== leavingUid);
    if (remaining.length === 0) return [];

    const paidByUid = new Map<string, boolean>(remaining.map((p) => [p.userId, p.paid]));
    const remainingUids = remaining.map((p) => p.userId);
    const hasCustomPct = remaining.some((p) => p.sharePercent != null && p.sharePercent > 0);

    let weights: Record<string, number> | null = null;
    if (hasCustomPct) {
      weights = {};
      for (const p of remaining) {
        weights[p.userId] =
          p.shareCents > 0
            ? p.shareCents
            : p.sharePercent && p.sharePercent > 0
              ? p.sharePercent
              : 100 / remaining.length;
      }
    }

    return WishlistEngine.buildParticipants(remainingUids, totalCents, buyerId, weights).map((p) => ({
      ...p,
      paid: paidByUid.has(p.userId) ? Boolean(paidByUid.get(p.userId)) : p.userId === buyerId,
    }));
  },

  evaluateCrowdfund(goal: CrowdfundGoal): CrowdfundProgress {
    const list = goal.participants ?? [];
    const paidCents = list.filter((p) => p.paid).reduce((s, p) => s + p.shareCents, 0);
    const total = Math.max(1, goal.totalCents);
    const paidCount = list.filter((p) => p.paid).length;
    const progressFraction = Math.min(1, Math.max(0, paidCents / total));
    return {
      paidCents,
      totalCents: total,
      paidCount,
      totalParticipants: list.length,
      progressFraction,
      allPaid: list.length > 0 && paidCount === list.length,
    };
  },
};
