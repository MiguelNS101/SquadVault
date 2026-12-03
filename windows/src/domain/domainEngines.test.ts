import { describe, expect, it } from 'vitest';
import { ConcurrencyEngine } from './concurrencyEngine';
import { PixEngine } from './pixEngine';
import { SchedulingEngine } from './schedulingEngine';
import { SettlementEngine, formatBrlCents, parseBrlToCents } from './settlementEngine';
import { WishlistEngine } from './wishlistEngine';
import { BadgesEngine, RankingEngine } from './rankingAndBadgesEngine';
import { normalizeGameKey, type Family, type SharedAccount, type Subscription } from '../types/models';
import { parsePastedFirebaseConfig } from '../config/firebase';

describe('SquadVault Domain Parity Tests', () => {
  it('normalizes game keys identically to Android Models.kt', () => {
    expect(normalizeGameKey('  The Legend of Zelda: Tears of the Kingdom  ')).toBe(
      'the_legend_of_zelda_tears_of_the_kingdom',
    );
    expect(normalizeGameKey('Ação & Aventura: São Paulo')).toBe('acao_aventura_sao_paulo');
    expect(normalizeGameKey('!!!')).toMatch(/^game_\d+$/);
  });

  it('generates valid EMV Pix BRCode with CRC16-CCITT', () => {
    const code = PixEngine.generateBrCode('miguel@squad.dev', 'Miguel Silva', 'São Paulo', 14990);
    expect(code).toContain('br.gov.bcb.pix');
    expect(code).toContain('miguel@squad.dev');
    expect(code).toContain('5406149.90');
    expect(code).toContain('5912MIGUEL SILVA');
    expect(code).toContain('6009SAO PAULO');
    const bodyWithoutCrc = code.slice(0, -4);
    const crc = code.slice(-4);
    expect(crc).toBe(PixEngine.crc16Ccitt(bodyWithoutCrc));
  });

  it('allocates cents with Hamilton largest-remainder method and simplifies transfers', () => {
    const equal = SettlementEngine.allocateCentsByPercentage(1000, ['u1', 'u2', 'u3']);
    expect(equal.u1 + equal.u2 + equal.u3).toBe(1000);
    expect(equal).toEqual({ u1: 334, u2: 333, u3: 333 });

    const custom = SettlementEngine.allocateCentsByPercentage(10000, ['u1', 'u2'], { u1: 70, u2: 30 });
    expect(custom).toEqual({ u1: 7000, u2: 3000 });

    const subs: Subscription[] = [
      {
        id: 's1',
        memberUids: ['u1', 'u2', 'u3'],
        name: 'Game Pass',
        billingCycle: 'MONTHLY',
        costCents: 6000,
        payerId: 'u1',
        participants: ['u1', 'u2', 'u3'],
        participantShares: {},
      },
      {
        id: 's2',
        memberUids: ['u1', 'u2', 'u3'],
        name: 'PS Plus',
        billingCycle: 'MONTHLY',
        costCents: 6000,
        payerId: 'u2',
        participants: ['u1', 'u2', 'u3'],
        participantShares: {},
      },
    ];
    const summary = SettlementEngine.calculateMonthlySettlement(subs, [], '2026-12');
    // u1 net +2000, u2 net +2000, u3 net -4000 -> 2 minimized transfers
    expect(summary.pendingTransfers).toHaveLength(2);
    expect(summary.pendingTransfers.reduce((s, t) => s + t.amountCents, 0)).toBe(4000);
  });

  it('formats and parses BRL currency cleanly', () => {
    expect(formatBrlCents(1446)).toBe('R$ 14,46');
    expect(formatBrlCents(-1446)).toBe('-R$ 14,46');
    expect(parseBrlToCents('199,90')).toBe(19990);
  });

  it('evaluates ConcurrencyEngine rules for Steam Family offline bypass and PSN primary', () => {
    const steamAcc: SharedAccount = {
      id: 'acc1',
      memberUids: ['u1', 'u2'],
      name: 'Steam do Miguel',
      platform: 'Steam',
      ruleProfile: 'STEAM_FAMILY',
      ownerId: 'u1',
      maxOnlineSlots: 1,
      allowOfflineBypass: true,
      ownershipType: 'SHARED',
    };
    const now = Date.now();
    const res = ConcurrencyEngine.evaluateAccount(
      steamAcc,
      [
        {
          id: 'sess1',
          memberUids: ['u1', 'u2'],
          accountId: 'acc1',
          userId: 'u1',
          offlineMode: false,
          status: 'ACTIVE',
        },
      ],
      [],
      'u2',
      now,
    );
    expect(res.canCheckInOnline).toBe(false);
    expect(res.canCheckInOffline).toBe(true);
    expect(res.statusLabel).toBe('Ocupado (0 na fila)');
  });

  it('detects overlapping slot reservations in SchedulingEngine', () => {
    const start = Date.now() + 3600_000;
    const fakeTs = { toMillis: () => start } as never;
    const overlaps = SchedulingEngine.findOverlappingReservations(
      [
        {
          id: 'ev1',
          memberUids: ['u1'],
          type: 'SLOT_RESERVATION',
          title: 'Reserva PSN',
          accountId: 'acc1',
          startAt: fakeTs,
          durationMinutes: 120,
          rsvps: {},
          createdByUid: 'u1',
        },
      ],
      'acc1',
      start + 30 * 60_000,
      60,
    );
    expect(overlaps).toHaveLength(1);
  });

  it('computes WishlistEngine hype and Crowdfund equal participants', () => {
    const parts = WishlistEngine.buildParticipants(['u1', 'u2', 'u3'], 30000, 'u1');
    expect(parts.find((p) => p.userId === 'u1')?.paid).toBe(true);
    expect(parts.find((p) => p.userId === 'u2')?.paid).toBe(false);
    expect(parts.reduce((s, p) => s + p.shareCents, 0)).toBe(30000);
  });

  it('recomputes Crowdfund participants cleanly on join and leave (equal & custom %)', () => {
    const initial = WishlistEngine.buildParticipants(['u1', 'u2'], 20000, 'u1');
    const paidInitial = initial.map((p) => (p.userId === 'u2' ? { ...p, paid: true } : p));

    // Equal split join
    const afterJoin = WishlistEngine.recomputeParticipantsForJoin(paidInitial, 20000, 'u1', 'u3');
    expect(afterJoin).toHaveLength(3);
    expect(afterJoin.reduce((s, p) => s + p.shareCents, 0)).toBe(20000);
    expect(afterJoin.find((p) => p.userId === 'u2')?.paid).toBe(true);
    expect(afterJoin.find((p) => p.userId === 'u3')?.paid).toBe(false);

    // Equal split leave
    const afterLeave = WishlistEngine.recomputeParticipantsForLeave(afterJoin, 20000, 'u1', 'u3');
    expect(afterLeave).toHaveLength(2);
    expect(afterLeave.reduce((s, p) => s + p.shareCents, 0)).toBe(20000);
    expect(afterLeave.find((p) => p.userId === 'u1')?.shareCents).toBe(10000);

    // Custom % join and leave preserves proportions and sums to totalCents
    const customInit = WishlistEngine.buildParticipants(['u1', 'u2'], 30000, 'u1', { u1: 60, u2: 40 });
    const customJoin = WishlistEngine.recomputeParticipantsForJoin(customInit, 30000, 'u1', 'u3');
    expect(customJoin).toHaveLength(3);
    expect(customJoin.reduce((s, p) => s + p.shareCents, 0)).toBe(30000);
    expect(customJoin.find((p) => p.userId === 'u3')?.shareCents).toBe(10000);

    const customLeave = WishlistEngine.recomputeParticipantsForLeave(customJoin, 30000, 'u1', 'u3');
    expect(customLeave.find((p) => p.userId === 'u1')?.shareCents).toBe(18000);
    expect(customLeave.find((p) => p.userId === 'u2')?.shareCents).toBe(12000);

    // Leaving as last participant returns empty (prevented by caller/rules)
    const solo = WishlistEngine.buildParticipants(['u1'], 10000, 'u1');
    expect(WishlistEngine.recomputeParticipantsForLeave(solo, 10000, 'u1', 'u1')).toHaveLength(0);
  });

  it('computes RankingEngine and BadgesEngine accurately', () => {
    const fam: Family = {
      id: 'f1',
      name: 'Squad',
      emoji: '🎮',
      accentColorHex: '#CBA6F7',
      inviteCode: 'ABCD2345',
      memberUids: ['u1', 'u2'],
      memberRoles: { u1: 'ADMIN', u2: 'MEMBER' },
      memberProfiles: {
        u1: { name: 'Miguel', handle: '@miguel', avatarColorHex: '#CBA6F7' },
        u2: { name: 'Lucas', handle: '@lucas', avatarColorHex: '#5EEAD4' },
      },
      discordConfig: {},
      createdByUid: 'u1',
    };
    const board = RankingEngine.computeLeaderboard(fam, 'MECENAS', 'MONTHLY', [], [], [], [], 'u1');
    expect(board).toHaveLength(2);
    const badges = BadgesEngine.evaluateBadges('u1', [], [], [], [], [], []);
    expect(badges).toHaveLength(8);
  });

  it('parses both Firebase Web JSON and Android google-services.json', () => {
    const webParsed = parsePastedFirebaseConfig(
      `const firebaseConfig = { apiKey: "AIzaTestKey", authDomain: "demo.firebaseapp.com", projectId: "demo-123" };`,
    );
    expect(webParsed?.apiKey).toBe('AIzaTestKey');
    expect(webParsed?.projectId).toBe('demo-123');

    const androidParsed = parsePastedFirebaseConfig(
      JSON.stringify({
        project_info: { project_id: 'gen-lang-client-0139889209', project_number: '123456' },
        client: [{ api_key: [{ current_key: 'AIzaAndroidKey' }] }],
      }),
    );
    expect(androidParsed?.apiKey).toBe('AIzaAndroidKey');
    expect(androidParsed?.projectId).toBe('gen-lang-client-0139889209');
  });
});
