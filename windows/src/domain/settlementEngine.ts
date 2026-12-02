import {
  type CrowdfundGoal,
  type PlayLog,
  type SettlementPayment,
  type Subscription,
  parseBillingCycle,
  parseCrowdfundStatus,
  subscriptionHasCustomShares,
  tsToMillis,
} from '../types/models';

export interface SettlementTransfer {
  fromUserId: string;
  toUserId: string;
  amountCents: number;
}

export interface MonthlySettlementSummary {
  monthKey: string;
  totalMonthlyCents: number;
  totalGamesSplitCents: number;
  netBalancesByUid: Record<string, number>;
  pendingTransfers: SettlementTransfer[];
  paidPayments: SettlementPayment[];
}

export type UsageHealth = 'ACTIVE' | 'LOW' | 'DORMANT';

export interface SubscriptionUsageStatus {
  subscriptionId: string;
  monthlyEquivalentCents: number;
  perParticipantCents: number;
  daysSinceLastUse: number | null;
  health: UsageHealth;
}

export const SettlementEngine = {
  currentMonthKey(nowMillis: number = Date.now()): string {
    const d = new Date(nowMillis);
    return `${d.getFullYear()}-${String(d.getMonth() + 1).padStart(2, '0')}`;
  },

  shiftMonthKey(monthKey: string, deltaMonths: number): string {
    const [yStr, mStr] = monthKey.split('-');
    const y = Number(yStr) || new Date().getFullYear();
    const m = Number(mStr) || new Date().getMonth() + 1;
    const d = new Date(y, m - 1 + deltaMonths, 1);
    return `${d.getFullYear()}-${String(d.getMonth() + 1).padStart(2, '0')}`;
  },

  formatMonthLabel(monthKey: string): string {
    const [yStr, mStr] = monthKey.split('-');
    const y = Number(yStr) || new Date().getFullYear();
    const m = (Number(mStr) || 1) - 1;
    const months = [
      'Janeiro',
      'Fevereiro',
      'Março',
      'Abril',
      'Maio',
      'Junho',
      'Julho',
      'Agosto',
      'Setembro',
      'Outubro',
      'Novembro',
      'Dezembro',
    ];
    return `${months[Math.max(0, Math.min(11, m))]} ${y}`;
  },

  monthlyEquivalentCents(sub: Subscription): number {
    return parseBillingCycle(sub.billingCycle) === 'MONTHLY'
      ? sub.costCents
      : Math.trunc((sub.costCents + 6) / 12);
  },

  allocateCentsByPercentage(
    totalCents: number,
    participantUids: string[],
    percentagesByUid?: Record<string, number> | null,
  ): Record<string, number> {
    const unique: string[] = [];
    for (const u of participantUids) {
      if (u && !unique.includes(u)) unique.push(u);
    }
    if (unique.length === 0 || totalCents <= 0) return {};

    const validWeights: Record<string, number> = {};
    let weightSum = 0;
    if (percentagesByUid) {
      for (const uid of unique) {
        const w = percentagesByUid[uid];
        if (typeof w === 'number' && Number.isFinite(w) && w > 0) {
          validWeights[uid] = w;
          weightSum += w;
        }
      }
    }

    if (weightSum <= 0) {
      const base = Math.trunc(totalCents / unique.length);
      const rem = totalCents % unique.length;
      const out: Record<string, number> = {};
      unique.forEach((uid, idx) => {
        out[uid] = base + (idx < rem ? 1 : 0);
      });
      return out;
    }

    const result: Record<string, number> = {};
    for (const uid of unique) result[uid] = 0;

    const active = unique
      .map((uid, index) => {
        const w = validWeights[uid] ?? 0;
        if (w <= 0) return null;
        const exact = totalCents * (w / weightSum);
        const floored = Math.floor(exact);
        return { uid, index, floored, remainder: exact - floored };
      })
      .filter((x): x is NonNullable<typeof x> => x !== null);

    let assigned = 0;
    for (const entry of active) {
      result[entry.uid] = entry.floored;
      assigned += entry.floored;
    }

    let remaining = totalCents - assigned;
    const byRemainder = [...active].sort((a, b) => {
      if (b.remainder !== a.remainder) return b.remainder - a.remainder;
      return a.index - b.index;
    });

    let i = 0;
    while (remaining > 0 && byRemainder.length > 0) {
      const target = byRemainder[i % byRemainder.length];
      result[target.uid] = (result[target.uid] ?? 0) + 1;
      remaining--;
      i++;
    }

    return result;
  },

  subscriptionSharesByUid(sub: Subscription): Record<string, number> {
    const monthly = SettlementEngine.monthlyEquivalentCents(sub);
    return SettlementEngine.allocateCentsByPercentage(
      monthly,
      sub.participants,
      subscriptionHasCustomShares(sub) ? sub.participantShares : null,
    );
  },

  calculateMonthlySettlement(
    subscriptions: Subscription[],
    payments: SettlementPayment[],
    monthKey: string,
    crowdfundGoals: CrowdfundGoal[] = [],
  ): MonthlySettlementSummary {
    const monthPayments = payments.filter((p) => p.monthKey === monthKey);
    const balances: Record<string, number> = {};
    let totalMonthly = 0;
    let totalGamesSplit = 0;

    const addBal = (uid: string, delta: number) => {
      if (!uid) return;
      balances[uid] = (balances[uid] ?? 0) + delta;
    };

    for (const sub of subscriptions) {
      if (!sub.participants || sub.participants.length === 0) continue;
      const monthlyCost = SettlementEngine.monthlyEquivalentCents(sub);
      totalMonthly += monthlyCost;
      addBal(sub.payerId, monthlyCost);
      const shares = SettlementEngine.subscriptionSharesByUid(sub);
      for (const [uid, share] of Object.entries(shares)) {
        if (share > 0) addBal(uid, -share);
      }
    }

    for (const goal of crowdfundGoals) {
      if (parseCrowdfundStatus(goal.status) !== 'OPEN') continue;
      totalGamesSplit += goal.totalCents;
      const buyerUid = goal.buyerId?.trim();
      if (!buyerUid) continue;
      for (const p of goal.participants ?? []) {
        if (!p.paid && p.userId !== buyerUid && p.shareCents > 0) {
          addBal(buyerUid, p.shareCents);
          addBal(p.userId, -p.shareCents);
        }
      }
    }

    for (const pay of monthPayments) {
      addBal(pay.fromUserId, pay.amountCents);
      addBal(pay.toUserId, -pay.amountCents);
    }

    const pendingTransfers = SettlementEngine.computeMinimumTransfers(balances);
    return {
      monthKey,
      totalMonthlyCents: totalMonthly,
      totalGamesSplitCents: totalGamesSplit,
      netBalancesByUid: balances,
      pendingTransfers,
      paidPayments: monthPayments,
    };
  },

  computeMinimumTransfers(netBalances: Record<string, number>): SettlementTransfer[] {
    const debtors = Object.entries(netBalances)
      .filter(([, val]) => val < -1)
      .map(([uid, val]) => ({ uid, amount: -val }))
      .sort((a, b) => b.amount - a.amount);

    const creditors = Object.entries(netBalances)
      .filter(([, val]) => val > 1)
      .map(([uid, val]) => ({ uid, amount: val }))
      .sort((a, b) => b.amount - a.amount);

    const result: SettlementTransfer[] = [];
    let dIdx = 0;
    let cIdx = 0;

    while (dIdx < debtors.length && cIdx < creditors.length) {
      const d = debtors[dIdx];
      const c = creditors[cIdx];
      const settled = Math.min(d.amount, c.amount);
      if (settled > 0) {
        result.push({ fromUserId: d.uid, toUserId: c.uid, amountCents: settled });
      }
      d.amount -= settled;
      c.amount -= settled;
      if (d.amount === 0) dIdx++;
      if (c.amount === 0) cIdx++;
    }

    return result;
  },
};

export const UsageMeterEngine = {
  evaluateSubscriptionUsage(
    subscription: Subscription,
    playLogs: PlayLog[],
    nowMillis: number = Date.now(),
  ): SubscriptionUsageStatus {
    const monthly = SettlementEngine.monthlyEquivalentCents(subscription);
    const count = Math.max(1, subscription.participants?.length || 1);
    const perPerson = Math.trunc(monthly / count);

    const manualTs = tsToMillis(subscription.manualLastUsedAt);
    let maxLogTs: number | null = null;
    for (const log of playLogs) {
      if (subscription.participants.includes(log.userId)) {
        const ts = tsToMillis(log.playedAt);
        if (ts !== null && (maxLogTs === null || ts > maxLogTs)) {
          maxLogTs = ts;
        }
      }
    }

    const lastUseTs =
      manualTs !== null && maxLogTs !== null
        ? Math.max(manualTs, maxLogTs)
        : (manualTs ?? maxLogTs);

    const daysSince =
      lastUseTs !== null ? Math.floor(Math.max(0, nowMillis - lastUseTs) / 86_400_000) : null;

    let health: UsageHealth = 'ACTIVE';
    if (daysSince === null || daysSince >= 30) health = 'DORMANT';
    else if (daysSince >= 14) health = 'LOW';

    return {
      subscriptionId: subscription.id,
      monthlyEquivalentCents: monthly,
      perParticipantCents: perPerson,
      daysSinceLastUse: daysSince,
      health,
    };
  },
};

export function formatBrlCents(cents: number): string {
  const abs = Math.abs(Math.round(cents));
  const reais = Math.trunc(abs / 100);
  const centavos = abs % 100;
  const prefix = cents < 0 ? '-R$ ' : 'R$ ';
  return `${prefix}${reais},${String(centavos).padStart(2, '0')}`;
}

export function parseBrlToCents(raw: string): number {
  const clean = raw.trim().replace(/[^\d.,]/g, '');
  if (!clean) return 0;
  const normalized = clean.includes(',')
    ? clean.replace(/\./g, '').replace(',', '.')
    : clean;
  const parsed = Number.parseFloat(normalized);
  if (!Number.isFinite(parsed) || parsed < 0) return 0;
  return Math.round(parsed * 100);
}
