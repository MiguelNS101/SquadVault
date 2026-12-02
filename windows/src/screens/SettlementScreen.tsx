import React, { useMemo, useState } from 'react';
import {
  ArrowRight,
  CheckCircle2,
  ChevronLeft,
  ChevronRight,
  Flame,
  Key,
  PiggyBank,
  Plus,
  QrCode,
  Repeat,
  Sparkles,
  Wallet,
} from 'lucide-react';
import {
  SettlementEngine,
  UsageMeterEngine,
  formatBrlCents,
  parseBrlToCents,
} from '../domain/settlementEngine';
import { WishlistEngine } from '../domain/wishlistEngine';
import { useSquadVault } from '../store/useSquadVault';
import {
  BILLING_CYCLE_LABELS,
  type BillingCycle,
  type CrowdfundGoal,
  type WishlistItem,
  firstName,
  getAllFamilyMembers,
  getMemberSnapshot,
  parseBillingCycle,
  parseCrowdfundStatus,
  parseWishlistItemStatus,
  subscriptionHasCustomShares,
} from '../types/models';
import {
  EmptyModuleState,
  FilterChip,
  FormInput,
  GameCoverArtwork,
  PlayerAvatar,
  SquadBottomSheet,
  SquadCard,
  SquadSegmentedBar,
  StatusPill,
} from '../components/Common';
import { PixQrModal } from '../components/PixQrModal';
import { GameDatabaseSearchSection } from '../components/GameDatabaseSearchSection';
import {
  SplitDistributionSection,
  equalizePercentsHamilton,
  parsePercentMap,
} from '../components/SplitDistributionSection';

export const SettlementScreen: React.FC<{
  onCreateFamily: () => void;
  onOpenEditProfile: () => void;
}> = ({ onCreateFamily, onOpenEditProfile }) => {
  const { state, actions } = useSquadVault();
  const [monthKey, setMonthKey] = useState(() => SettlementEngine.currentMonthKey());
  const [subTab, setSubTab] = useState(0);

  const [showChooser, setShowChooser] = useState(false);
  const [showCreateSplit, setShowCreateSplit] = useState(false);
  const [showAddSub, setShowAddSub] = useState(false);
  const [pixModal, setPixModal] = useState<{
    recipientName: string;
    pixKey: string;
    pixCity: string;
    amountCents: number;
    description: string;
    onConfirmPaid: () => void;
  } | null>(null);

  const family = state.activeFamily;
  const uid = state.currentUserId;

  if (!family) {
    return (
      <div className="p-3">
        <EmptyModuleState
          icon={Wallet}
          title="Nenhuma família ativa"
          subtitle="Crie ou entre em uma família para dividir assinaturas, vaquinhas e gerar Pix."
          ctaLabel="Criar Família"
          onCta={onCreateFamily}
        />
      </div>
    );
  }

  const summary = useMemo(
    () =>
      SettlementEngine.calculateMonthlySettlement(
        state.live.subscriptions,
        state.live.settlementPayments,
        monthKey,
        state.live.crowdfundGoals,
      ),
    [state.live.subscriptions, state.live.settlementPayments, monthKey, state.live.crowdfundGoals],
  );

  const myBalance = summary.netBalancesByUid[uid] ?? 0;
  const openGoals = state.live.crowdfundGoals.filter((g) => parseCrowdfundStatus(g.status) === 'OPEN');
  const completedGoals = state.live.crowdfundGoals.filter((g) => parseCrowdfundStatus(g.status) === 'COMPLETED');

  // Count naive direct edges before simplification
  const naiveTransfersCount = useMemo(() => {
    let edges = 0;
    for (const s of state.live.subscriptions) {
      edges += s.participants.filter((p) => p !== s.payerId).length;
    }
    for (const g of openGoals) {
      edges += g.participants.filter((p) => !p.paid && p.userId !== g.buyerId).length;
    }
    return edges;
  }, [state.live.subscriptions, openGoals]);

  const monthLabel = SettlementEngine.formatMonthLabel(monthKey);

  const handlePlusClick = () => {
    if (subTab === 1) setShowCreateSplit(true);
    else if (subTab === 2) setShowAddSub(true);
    else setShowChooser(true);
  };

  return (
    <div className="flex flex-col gap-2.5 p-3 pb-6">
      {/* Top Monthly Balance Card */}
      <SquadCard className="flex flex-col gap-2.5">
        <div className="flex items-center justify-between gap-2">
          <div className="flex items-center gap-1">
            <button
              type="button"
              onClick={() => setMonthKey((k) => SettlementEngine.shiftMonthKey(k, -1))}
              className="flex h-8 w-8 items-center justify-center rounded-lg hover:bg-white/10"
            >
              <ChevronLeft className="h-4 w-4" />
            </button>
            <span className="font-display text-[13.5px] font-bold">{monthLabel}</span>
            <button
              type="button"
              onClick={() => setMonthKey((k) => SettlementEngine.shiftMonthKey(k, 1))}
              className="flex h-8 w-8 items-center justify-center rounded-lg hover:bg-white/10"
            >
              <ChevronRight className="h-4 w-4" />
            </button>
          </div>
          <div className="flex items-center gap-1.5">
            <button
              type="button"
              onClick={onOpenEditProfile}
              title="Minha chave Pix"
              className="flex h-9 w-9 items-center justify-center rounded-[11px]"
              style={{ backgroundColor: 'var(--sv-subtle-surface)', color: 'var(--sv-primary)' }}
            >
              <Key className="h-4 w-4" />
            </button>
            <button
              type="button"
              onClick={handlePlusClick}
              title="Novo rateio ou assinatura"
              className="flex h-9 w-9 items-center justify-center rounded-[11px]"
              style={{ backgroundColor: 'var(--sv-primary)', color: 'var(--sv-on-primary)' }}
            >
              <Plus className="h-5 w-5" />
            </button>
          </div>
        </div>

        <div className="flex items-end justify-between gap-2">
          <div>
            <div className="font-mono-code text-[9.5px] tracking-wider" style={{ color: 'var(--sv-on-surface-variant)' }}>
              SEU SALDO TOTAL NO MÊS
            </div>
            <div
              className="font-display text-[22px] font-extrabold leading-tight"
              style={{
                color:
                  myBalance > 1
                    ? 'var(--sv-status-available)'
                    : myBalance < -1
                      ? 'var(--sv-status-urgent)'
                      : 'var(--sv-status-available)',
              }}
            >
              {myBalance > 1 ? `+${formatBrlCents(myBalance)}` : formatBrlCents(myBalance)}
            </div>
          </div>
          <StatusPill
            text={myBalance > 1 ? 'A receber' : myBalance < -1 ? 'Você deve' : 'Quitado'}
            color={myBalance < -1 ? '#FB7185' : '#34D399'}
          />
        </div>

        <div
          className="font-mono-code border-t pt-2 text-[10.5px]"
          style={{ borderColor: 'var(--sv-card-border)', color: 'var(--sv-on-surface-variant)' }}
        >
          Assinaturas: {formatBrlCents(summary.totalMonthlyCents)} · Jogos:{' '}
          {formatBrlCents(summary.totalGamesSplitCents)}
        </div>
      </SquadCard>

      {/* 3-Segment Switcher */}
      <SquadSegmentedBar
        items={['Acerto', `Jogos (${openGoals.length})`, `Assinaturas (${state.live.subscriptions.length})`]}
        selectedIndex={subTab}
        onSelect={setSubTab}
      />

      {/* SUB-TAB 0: ACERTO SIMPLIFICADO */}
      {subTab === 0 && (
        <SquadCard className="flex flex-col gap-2.5">
          <div className="flex items-center gap-2.5">
            <div
              className="flex h-9 w-9 shrink-0 items-center justify-center rounded-[11px]"
              style={{ backgroundColor: 'var(--sv-primary-container)', color: 'var(--sv-primary)' }}
            >
              <Sparkles className="h-4 w-4" />
            </div>
            <div>
              <div className="font-display text-[14.5px] font-bold">Acerto Simplificado do Mês</div>
              <div className="text-[11px]" style={{ color: 'var(--sv-on-surface-variant)' }}>
                Compensação automática de saldos cruzados · {monthLabel}
              </div>
            </div>
          </div>

          {naiveTransfersCount > summary.pendingTransfers.length && summary.pendingTransfers.length > 0 && (
            <div
              className="rounded-[10px] px-3 py-2 text-[11.5px] font-semibold"
              style={{
                backgroundColor: 'var(--sv-success-container)',
                border: '1px solid rgba(52,211,153,0.35)',
                color: 'var(--sv-status-available)',
              }}
            >
              ✨ De {naiveTransfersCount} cobranças para apenas {summary.pendingTransfers.length} Pix
            </div>
          )}

          {summary.pendingTransfers.length === 0 ? (
            <div
              className="rounded-[12px] p-4 text-center text-[12.5px] font-semibold"
              style={{
                backgroundColor: 'var(--sv-success-container)',
                color: 'var(--sv-status-available)',
              }}
            >
              Tudo quitado em {monthLabel}!
            </div>
          ) : (
            <div className="flex flex-col gap-2">
              {summary.pendingTransfers.map((tr) => {
                const from = getMemberSnapshot(family, tr.fromUserId);
                const to = getMemberSnapshot(family, tr.toUserId);
                const iPay = tr.fromUserId === uid;
                const iReceive = tr.toUserId === uid;

                return (
                  <div
                    key={`${tr.fromUserId}_${tr.toUserId}`}
                    className="flex flex-col gap-2 rounded-[13px] p-3"
                    style={{
                      backgroundColor: 'var(--sv-bg)',
                      border: `1px solid ${
                        iPay ? '#E6C873' : iReceive ? 'rgba(52,211,153,0.6)' : 'var(--sv-card-border)'
                      }`,
                    }}
                  >
                    <div className="flex items-center justify-between gap-2">
                      <div className="flex min-w-0 items-center gap-1.5">
                        <PlayerAvatar name={from.name} colorHex={from.avatarColorHex} size={26} />
                        <span className="truncate text-[12px] font-semibold">{firstName(from.name)}</span>
                        <ArrowRight className="h-3.5 w-3.5 shrink-0" style={{ color: 'var(--sv-primary)' }} />
                        <PlayerAvatar name={to.name} colorHex={to.avatarColorHex} size={26} />
                        <span className="truncate text-[12px] font-semibold">{firstName(to.name)}</span>
                      </div>
                      <span className="font-display shrink-0 text-[14px] font-bold">
                        {formatBrlCents(tr.amountCents)}
                      </span>
                    </div>

                    {(iPay || iReceive) && (
                      <div>
                        <StatusPill
                          text={iPay ? 'VOCÊ PAGA' : 'VOCÊ RECEBE'}
                          color={iPay ? '#FBBF24' : '#34D399'}
                        />
                      </div>
                    )}

                    <div className="grid grid-cols-2 gap-1.5">
                      <button
                        type="button"
                        onClick={() =>
                          setPixModal({
                            recipientName: to.name,
                            pixKey: to.pixKey,
                            pixCity: to.pixCity,
                            amountCents: tr.amountCents,
                            description: `Acerto ${monthLabel}`,
                            onConfirmPaid: () =>
                              actions.confirmSettlementPayment(monthKey, tr.fromUserId, tr.toUserId, tr.amountCents),
                          })
                        }
                        className="flex h-9 items-center justify-center gap-1.5 rounded-[10px] text-[11.5px] font-bold"
                        style={{ backgroundColor: 'var(--sv-primary)', color: 'var(--sv-on-primary)' }}
                      >
                        <QrCode className="h-3.5 w-3.5" />
                        Pagar via Pix
                      </button>
                      <button
                        type="button"
                        onClick={() =>
                          actions.confirmSettlementPayment(monthKey, tr.fromUserId, tr.toUserId, tr.amountCents)
                        }
                        className="flex h-9 items-center justify-center gap-1 rounded-[10px] text-[11.5px] font-semibold"
                        style={{
                          border: '1px solid rgba(52,211,153,0.55)',
                          color: 'var(--sv-status-available)',
                        }}
                      >
                        <CheckCircle2 className="h-3.5 w-3.5" />
                        Confirmar Acerto
                      </button>
                    </div>
                  </div>
                );
              })}
            </div>
          )}
        </SquadCard>
      )}

      {/* SUB-TAB 1: JOGOS & VAQUINHAS */}
      {subTab === 1 && (
        <div className="flex flex-col gap-2.5">
          <button
            type="button"
            onClick={() => setShowCreateSplit(true)}
            className="flex h-11 w-full items-center justify-center gap-2 rounded-[14px] text-[12.5px] font-bold"
            style={{ backgroundColor: 'var(--sv-primary)', color: 'var(--sv-on-primary)' }}
          >
            <PiggyBank className="h-4 w-4" />
            Novo Rateio de Jogo / Vaquinha
          </button>

          {openGoals.length === 0 && completedGoals.length === 0 ? (
            <EmptyModuleState
              icon={PiggyBank}
              title="Nenhuma vaquinha ativa"
              subtitle="Divida a compra de um jogo com o squad igualmente ou por % e migre direto para o catálogo."
              ctaLabel="Criar Primeira Vaquinha"
              onCta={() => setShowCreateSplit(true)}
            />
          ) : (
            <>
              {openGoals.map((goal) => (
                <GameSplitGoalCard
                  key={goal.id}
                  goal={goal}
                  onOpenPix={(to, cents) =>
                    setPixModal({
                      recipientName: to.name,
                      pixKey: to.pixKey,
                      pixCity: to.pixCity,
                      amountCents: cents,
                      description: `Vaquinha: ${goal.gameTitle}`,
                      onConfirmPaid: () => actions.toggleCrowdfundSharePaid(goal, uid),
                    })
                  }
                />
              ))}

              {completedGoals.length > 0 && (
                <>
                  <div className="px-1 pt-1 font-mono-code text-[10.5px] font-bold" style={{ color: 'var(--sv-on-surface-variant)' }}>
                    CONCLUÍDOS ({completedGoals.length})
                  </div>
                  {completedGoals.map((goal) => (
                    <GameSplitGoalCard key={goal.id} goal={goal} />
                  ))}
                </>
              )}
            </>
          )}
        </div>
      )}

      {/* SUB-TAB 2: ASSINATURAS */}
      {subTab === 2 && (
        <div className="flex flex-col gap-2.5">
          {state.live.subscriptions.length === 0 ? (
            <EmptyModuleState
              icon={Repeat}
              title="Nenhuma assinatura cadastrada"
              subtitle="Adicione Game Pass, PS Plus, Switch Online ou streaming para dividir mensalmente no Acerto."
              ctaLabel="Adicionar Assinatura"
              onCta={() => setShowAddSub(true)}
            />
          ) : (
            state.live.subscriptions.map((sub) => {
              const payer = getMemberSnapshot(family, sub.payerId);
              const usage = UsageMeterEngine.evaluateSubscriptionUsage(sub, state.live.playLogs);
              const custom = subscriptionHasCustomShares(sub);
              const shares = SettlementEngine.subscriptionSharesByUid(sub);
              const healthMeta =
                usage.health === 'ACTIVE'
                  ? { label: 'Uso saudável', color: '#34D399' }
                  : usage.health === 'LOW'
                    ? { label: 'Baixo uso', color: '#FBBF24' }
                    : { label: 'Parada há 30+ dias', color: '#FB7185' };

              return (
                <SquadCard key={sub.id} className="flex flex-col gap-2">
                  <div className="flex items-start justify-between gap-2">
                    <div className="min-w-0">
                      <div className="font-display truncate text-[14px] font-bold">{sub.name}</div>
                      <div className="text-[11px]" style={{ color: 'var(--sv-on-surface-variant)' }}>
                        {BILLING_CYCLE_LABELS[parseBillingCycle(sub.billingCycle)]} · Pago por{' '}
                        {firstName(payer.name)} · {sub.participants.length} pessoas
                      </div>
                    </div>
                    <StatusPill text={healthMeta.label} color={healthMeta.color} />
                  </div>

                  <div className="flex items-center justify-between gap-2">
                    <div>
                      <div className="font-display text-[13.5px] font-bold" style={{ color: 'var(--sv-primary)' }}>
                        {formatBrlCents(usage.monthlyEquivalentCents)}/mês
                        {!custom && (
                          <span className="font-normal text-[11.5px]" style={{ color: 'var(--sv-on-surface-variant)' }}>
                            {' '}
                            ({formatBrlCents(usage.perParticipantCents)}/pessoa)
                          </span>
                        )}
                      </div>
                      <div className="font-mono-code text-[10px]" style={{ color: 'var(--sv-on-surface-variant)' }}>
                        {usage.daysSinceLastUse === null
                          ? 'Sem uso registrado'
                          : usage.daysSinceLastUse === 0
                            ? 'Usada hoje'
                            : `Último uso há ${usage.daysSinceLastUse} dia(s)`}
                      </div>
                    </div>
                    <button
                      type="button"
                      onClick={() => actions.markSubscriptionUsedToday(sub.id)}
                      className="inline-flex items-center gap-1 rounded-[10px] px-2.5 py-1.5 text-[11px] font-semibold"
                      style={{ border: '1px solid var(--sv-outline)', color: 'var(--sv-on-surface)' }}
                    >
                      <Flame className="h-3.5 w-3.5" style={{ color: '#FBBF24' }} />
                      Usei Hoje
                    </button>
                  </div>

                  {custom && (
                    <div className="flex flex-wrap gap-1">
                      {sub.participants.map((pUid) => {
                        const m = getMemberSnapshot(family, pUid);
                        const pct = sub.participantShares[pUid] ?? 0;
                        return (
                          <span
                            key={pUid}
                            className="font-mono-code rounded-[7px] px-2 py-0.5 text-[10px]"
                            style={{ backgroundColor: 'var(--sv-bg)', color: 'var(--sv-on-surface-variant)' }}
                          >
                            {firstName(m.name)} · {pct}% ({formatBrlCents(shares[pUid] ?? 0)})
                          </span>
                        );
                      })}
                    </div>
                  )}
                </SquadCard>
              );
            })
          )}
        </div>
      )}

      {/* Chooser Sheet */}
      {showChooser && (
        <SquadBottomSheet title="Novo lançamento" subtitle="O que você deseja dividir?" icon={Plus} onDismiss={() => setShowChooser(false)}>
          <div className="flex flex-col gap-2.5">
            <button
              type="button"
              onClick={() => {
                setShowChooser(false);
                setShowCreateSplit(true);
              }}
              className="flex items-center gap-3 rounded-[14px] p-3.5 text-left"
              style={{ backgroundColor: 'var(--sv-bg)', border: '1px solid var(--sv-card-border)' }}
            >
              <PiggyBank className="h-6 w-6" style={{ color: 'var(--sv-primary)' }} />
              <div>
                <div className="text-[13.5px] font-bold">Rateio de Jogo / Vaquinha</div>
                <div className="text-[11px]" style={{ color: 'var(--sv-on-surface-variant)' }}>
                  Compra única de jogo com migração automática ao catálogo
                </div>
              </div>
            </button>
            <button
              type="button"
              onClick={() => {
                setShowChooser(false);
                setShowAddSub(true);
              }}
              className="flex items-center gap-3 rounded-[14px] p-3.5 text-left"
              style={{ backgroundColor: 'var(--sv-bg)', border: '1px solid var(--sv-card-border)' }}
            >
              <Repeat className="h-6 w-6" style={{ color: 'var(--sv-secondary)' }} />
              <div>
                <div className="text-[13.5px] font-bold">Assinatura Compartilhada</div>
                <div className="text-[11px]" style={{ color: 'var(--sv-on-surface-variant)' }}>
                  Game Pass, PS Plus, Nintendo Switch Online ou streaming mensal/anual
                </div>
              </div>
            </button>
          </div>
        </SquadBottomSheet>
      )}

      {showCreateSplit && <CreateGameSplitSheet onDismiss={() => setShowCreateSplit(false)} />}
      {showAddSub && <AddSubscriptionSheet onDismiss={() => setShowAddSub(false)} />}
      {pixModal && <PixQrModal {...pixModal} onDismiss={() => setPixModal(null)} />}
    </div>
  );
};

const GameSplitGoalCard: React.FC<{
  goal: CrowdfundGoal;
  onOpenPix?: (buyer: ReturnType<typeof getMemberSnapshot>, shareCents: number) => void;
}> = ({ goal, onOpenPix }) => {
  const { state, actions } = useSquadVault();
  const family = state.activeFamily!;
  const uid = state.currentUserId;
  const buyer = getMemberSnapshot(family, goal.buyerId);
  const acc = state.live.accounts.find((a) => a.id === goal.targetAccountId);
  const prog = WishlistEngine.evaluateCrowdfund(goal);
  const isOpen = parseCrowdfundStatus(goal.status) === 'OPEN';
  const myShare = goal.participants.find((p) => p.userId === uid);
  const hasCustomPct = goal.participants.some((p) => (p.sharePercent ?? 0) > 0);

  return (
    <SquadCard
      highlightBorder={isOpen ? 'color-mix(in srgb, var(--sv-primary) 50%, transparent)' : null}
      className="flex flex-col gap-2.5"
    >
      <div className="flex gap-2.5">
        <GameCoverArtwork title={goal.gameTitle} coverUrl={goal.coverUrl} className="h-[54px] w-[84px] shrink-0 rounded-[10px]" />
        <div className="min-w-0 flex-1">
          <div className="font-display truncate text-[14px] font-bold">{goal.gameTitle}</div>
          <div className="truncate text-[11px]" style={{ color: 'var(--sv-on-surface-variant)' }}>
            Comprador: {firstName(buyer.name)} · {acc?.name ?? 'Conta'}
          </div>
          <div className="mt-1 flex flex-wrap gap-1">
            <StatusPill
              text={isOpen ? `${prog.paidCount}/${prog.totalParticipants} pago` : 'Concluída'}
              color={isOpen ? '#CBA6F7' : '#34D399'}
            />
            {hasCustomPct && <StatusPill text="Por %" color="#5EEAD4" />}
          </div>
        </div>
      </div>

      <div>
        <div className="h-2 w-full overflow-hidden rounded-full" style={{ backgroundColor: 'var(--sv-bg)' }}>
          <div
            className="h-full rounded-full transition-all"
            style={{
              width: `${Math.round(prog.progressFraction * 100)}%`,
              backgroundColor: isOpen ? 'var(--sv-primary)' : 'var(--sv-status-available)',
            }}
          />
        </div>
        <div className="mt-1 flex justify-between font-mono-code text-[10.5px]" style={{ color: 'var(--sv-on-surface-variant)' }}>
          <span>
            {formatBrlCents(prog.paidCents)} de {formatBrlCents(prog.totalCents)}
          </span>
          {isOpen && prog.totalCents - prog.paidCents > 0 && (
            <span style={{ color: 'var(--sv-status-available)' }}>
              ✨ {formatBrlCents(prog.totalCents - prog.paidCents)} no Acerto
            </span>
          )}
        </div>
      </div>

      <div className="flex flex-wrap gap-1">
        {goal.participants.map((p) => {
          const m = getMemberSnapshot(family, p.userId);
          const canToggle = isOpen && (uid === goal.buyerId || uid === p.userId);
          return (
            <button
              key={p.userId}
              type="button"
              disabled={!canToggle}
              onClick={() => actions.toggleCrowdfundSharePaid(goal, p.userId)}
              className="rounded-[8px] px-2 py-1 text-[10.5px] font-semibold transition-colors disabled:cursor-default"
              style={{
                backgroundColor: p.paid ? 'var(--sv-success-container)' : 'var(--sv-bg)',
                border: `1px solid ${p.paid ? 'rgba(52,211,153,0.45)' : 'var(--sv-card-border)'}`,
                color: p.paid ? 'var(--sv-status-available)' : 'var(--sv-on-surface-variant)',
              }}
            >
              {p.paid ? '✓ ' : ''}
              {firstName(m.name)}
              {p.sharePercent ? ` · ${p.sharePercent}%` : ''} ({formatBrlCents(p.shareCents)})
            </button>
          );
        })}
      </div>

      {isOpen && (
        <div className="flex gap-1.5">
          {myShare && !myShare.paid && uid !== goal.buyerId && onOpenPix && (
            <button
              type="button"
              onClick={() => onOpenPix(buyer, myShare.shareCents)}
              className="flex h-9 items-center justify-center gap-1 rounded-[10px] px-3 text-[11.5px] font-semibold"
              style={{ border: '1px solid var(--sv-outline)', color: 'var(--sv-on-surface)' }}
            >
              <QrCode className="h-3.5 w-3.5" />
              Pix {formatBrlCents(myShare.shareCents)}
            </button>
          )}
          <button
            type="button"
            onClick={() => actions.completeCrowdfundAndMigrate(goal)}
            className="flex h-9 flex-1 items-center justify-center gap-1.5 rounded-[10px] text-[11.5px] font-bold"
            style={{ backgroundColor: 'var(--sv-primary)', color: 'var(--sv-on-primary)' }}
          >
            <CheckCircle2 className="h-3.5 w-3.5" />
            Concluir & Catálogo
          </button>
        </div>
      )}
    </SquadCard>
  );
};

const CreateGameSplitSheet: React.FC<{ onDismiss: () => void }> = ({ onDismiss }) => {
  const { state, actions } = useSquadVault();
  const members = getAllFamilyMembers(state.activeFamily);
  const openWish = state.live.wishlistItems.filter((i) => parseWishlistItemStatus(i.status) === 'OPEN').slice(0, 6);

  const [pickedWish, setPickedWish] = useState<WishlistItem | null>(null);
  const [title, setTitle] = useState('');
  const [coverUrl, setCoverUrl] = useState<string | null>(null);
  const [totalBrl, setTotalBrl] = useState('');
  const [targetAccountId, setTargetAccountId] = useState(state.live.accounts[0]?.id ?? '');
  const [buyerId, setBuyerId] = useState(state.currentUserId);
  const [selectedUids, setSelectedUids] = useState<string[]>(members.map((m) => m.uid));
  const [useCustomPct, setUseCustomPct] = useState(false);
  const [percentInputs, setPercentInputs] = useState<Record<string, string>>(() =>
    equalizePercentsHamilton(members.map((m) => m.uid)),
  );
  const [saving, setSaving] = useState(false);

  const totalCents = parseBrlToCents(totalBrl);
  const pctCheck = parsePercentMap(selectedUids, percentInputs);
  const canSubmit =
    title.trim().length > 0 &&
    totalCents > 0 &&
    Boolean(targetAccountId) &&
    selectedUids.length > 0 &&
    (!useCustomPct || pctCheck.isValid);

  return (
    <SquadBottomSheet
      title="Novo Rateio de Jogo"
      subtitle="Divida igualmente ou por porcentagem"
      icon={PiggyBank}
      onDismiss={onDismiss}
      footer={
        <>
          <button type="button" onClick={onDismiss} className="px-3 py-2 text-[12.5px]" style={{ color: 'var(--sv-on-surface-variant)' }}>
            Cancelar
          </button>
          <button
            type="button"
            disabled={!canSubmit || saving}
            onClick={async () => {
              setSaving(true);
              try {
                if (pickedWish) {
                  await actions.startCrowdfund(
                    pickedWish,
                    targetAccountId,
                    buyerId,
                    totalCents,
                    selectedUids,
                    useCustomPct ? pctCheck.map : null,
                  );
                } else {
                  await actions.startDirectGameSplit(
                    title.trim(),
                    coverUrl,
                    targetAccountId,
                    buyerId,
                    totalCents,
                    selectedUids,
                    useCustomPct ? pctCheck.map : null,
                  );
                }
                onDismiss();
              } finally {
                setSaving(false);
              }
            }}
            className="rounded-[12px] px-4 py-2 text-[12.5px] font-bold disabled:opacity-50"
            style={{ backgroundColor: 'var(--sv-primary)', color: 'var(--sv-on-primary)' }}
          >
            Abrir Vaquinha
          </button>
        </>
      }
    >
      <div className="flex flex-col gap-3">
        {openWish.length > 0 && (
          <div>
            <div className="mb-1 text-[11px] font-semibold" style={{ color: 'var(--sv-on-surface-variant)' }}>
              Puxar da Wishlist (opcional):
            </div>
            <div className="no-scrollbar flex gap-1.5 overflow-x-auto">
              {openWish.map((w) => (
                <FilterChip
                  key={w.id}
                  label={w.title}
                  selected={pickedWish?.id === w.id}
                  onClick={() => {
                    if (pickedWish?.id === w.id) {
                      setPickedWish(null);
                    } else {
                      setPickedWish(w);
                      setTitle(w.title);
                      setCoverUrl(w.coverUrl ?? null);
                      if (w.estimatedPriceCents > 0) {
                        setTotalBrl((w.estimatedPriceCents / 100).toFixed(2).replace('.', ','));
                      }
                    }
                  }}
                />
              ))}
            </div>
          </div>
        )}

        <GameDatabaseSearchSection
          selectedCoverUrl={coverUrl}
          onClearCover={() => setCoverUrl(null)}
          onSelectResult={(res, details) => {
            setPickedWish(null);
            setTitle(res.title);
            setCoverUrl(details?.coverUrl || res.coverUrl || null);
            if (res.priceCentsBrl && res.priceCentsBrl > 0) {
              setTotalBrl((res.priceCentsBrl / 100).toFixed(2).replace('.', ','));
            }
          }}
        />

        <FormInput label="Nome do jogo" value={title} onChange={(v) => { setTitle(v); setPickedWish(null); }} maxLength={120} />
        <FormInput label="Valor total (R$)" value={totalBrl} onChange={setTotalBrl} placeholder="249,90" />

        <div>
          <div className="mb-1 text-[11px] font-semibold" style={{ color: 'var(--sv-on-surface-variant)' }}>
            Conta de destino:
          </div>
          <div className="no-scrollbar flex gap-1.5 overflow-x-auto">
            {state.live.accounts.map((a) => (
              <FilterChip key={a.id} label={a.name} selected={targetAccountId === a.id} onClick={() => setTargetAccountId(a.id)} />
            ))}
          </div>
        </div>

        <div>
          <div className="mb-1 text-[11px] font-semibold" style={{ color: 'var(--sv-on-surface-variant)' }}>
            Quem vai comprar:
          </div>
          <div className="no-scrollbar flex gap-1.5 overflow-x-auto">
            {members.map((m) => (
              <FilterChip key={m.uid} label={firstName(m.name)} selected={buyerId === m.uid} onClick={() => setBuyerId(m.uid)} />
            ))}
          </div>
        </div>

        <SplitDistributionSection
          members={members}
          totalCents={totalCents}
          selectedUids={selectedUids}
          onToggleMember={(u) =>
            setSelectedUids((prev) => (prev.includes(u) ? prev.filter((x) => x !== u) : [...prev, u]))
          }
          useCustomPercent={useCustomPct}
          onToggleCustomPercent={setUseCustomPct}
          percentInputs={percentInputs}
          onChangePercent={(u, v) => setPercentInputs((p) => ({ ...p, [u]: v }))}
          onEqualizePercents={() => setPercentInputs(equalizePercentsHamilton(selectedUids))}
        />
      </div>
    </SquadBottomSheet>
  );
};

const AddSubscriptionSheet: React.FC<{ onDismiss: () => void }> = ({ onDismiss }) => {
  const { state, actions } = useSquadVault();
  const members = getAllFamilyMembers(state.activeFamily);
  const [name, setName] = useState('');
  const [cycle, setCycle] = useState<BillingCycle>('MONTHLY');
  const [costBrl, setCostBrl] = useState('');
  const [payerId, setPayerId] = useState(state.currentUserId);
  const [selectedUids, setSelectedUids] = useState<string[]>(members.map((m) => m.uid));
  const [useCustomPct, setUseCustomPct] = useState(false);
  const [percentInputs, setPercentInputs] = useState<Record<string, string>>(() =>
    equalizePercentsHamilton(members.map((m) => m.uid)),
  );
  const [saving, setSaving] = useState(false);

  const rawCents = parseBrlToCents(costBrl);
  const previewMonthlyCents = cycle === 'MONTHLY' ? rawCents : Math.trunc((rawCents + 6) / 12);
  const pctCheck = parsePercentMap(selectedUids, percentInputs);
  const canSubmit = name.trim().length > 0 && rawCents > 0 && selectedUids.length > 0 && (!useCustomPct || pctCheck.isValid);

  return (
    <SquadBottomSheet
      title="Nova Assinatura"
      subtitle="Game Pass, PS Plus, Switch Online, Streaming..."
      icon={Repeat}
      onDismiss={onDismiss}
      footer={
        <>
          <button type="button" onClick={onDismiss} className="px-3 py-2 text-[12.5px]" style={{ color: 'var(--sv-on-surface-variant)' }}>
            Cancelar
          </button>
          <button
            type="button"
            disabled={!canSubmit || saving}
            onClick={async () => {
              setSaving(true);
              try {
                await actions.addSubscription(
                  name.trim(),
                  cycle,
                  rawCents,
                  payerId,
                  selectedUids,
                  useCustomPct ? pctCheck.map : null,
                );
                onDismiss();
              } finally {
                setSaving(false);
              }
            }}
            className="rounded-[12px] px-4 py-2 text-[12.5px] font-bold disabled:opacity-50"
            style={{ backgroundColor: 'var(--sv-primary)', color: 'var(--sv-on-primary)' }}
          >
            Salvar
          </button>
        </>
      }
    >
      <div className="flex flex-col gap-3">
        <FormInput label="Nome do serviço" value={name} onChange={setName} placeholder="Ex: Xbox Game Pass Ultimate" maxLength={80} />
        <div className="flex gap-2">
          <FilterChip label="Mensal" selected={cycle === 'MONTHLY'} onClick={() => setCycle('MONTHLY')} />
          <FilterChip label="Anual (÷12)" selected={cycle === 'ANNUAL'} onClick={() => setCycle('ANNUAL')} />
        </div>
        <FormInput
          label={cycle === 'ANNUAL' ? 'Valor anual (R$)' : 'Valor mensal (R$)'}
          value={costBrl}
          onChange={setCostBrl}
          placeholder="59,90"
        />

        <div>
          <div className="mb-1 text-[11px] font-semibold" style={{ color: 'var(--sv-on-surface-variant)' }}>
            Quem paga a fatura:
          </div>
          <div className="no-scrollbar flex gap-1.5 overflow-x-auto">
            {members.map((m) => (
              <FilterChip key={m.uid} label={firstName(m.name)} selected={payerId === m.uid} onClick={() => setPayerId(m.uid)} />
            ))}
          </div>
        </div>

        <SplitDistributionSection
          members={members}
          totalCents={previewMonthlyCents}
          selectedUids={selectedUids}
          onToggleMember={(u) =>
            setSelectedUids((prev) => (prev.includes(u) ? prev.filter((x) => x !== u) : [...prev, u]))
          }
          useCustomPercent={useCustomPct}
          onToggleCustomPercent={setUseCustomPct}
          percentInputs={percentInputs}
          onChangePercent={(u, v) => setPercentInputs((p) => ({ ...p, [u]: v }))}
          onEqualizePercents={() => setPercentInputs(equalizePercentsHamilton(selectedUids))}
        />
      </div>
    </SquadBottomSheet>
  );
};
