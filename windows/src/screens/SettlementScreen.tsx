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
  Receipt,
  Repeat,
  Sparkles,
  Trash2,
  UserMinus,
  UserPlus,
  Users,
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
  getMemberRole,
  getMemberSnapshot,
  parseBillingCycle,
  parseCrowdfundStatus,
  parseWishlistItemStatus,
  subscriptionHasCustomShares,
} from '../types/models';
import {
  ConfirmDialog,
  DesktopKpiCard,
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
  const [confirmDeleteGoal, setConfirmDeleteGoal] = useState<CrowdfundGoal | null>(null);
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
      <div className="p-6">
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
  const monthPayments = useMemo(
    () => state.live.settlementPayments.filter((p) => p.monthKey === monthKey),
    [state.live.settlementPayments, monthKey],
  );
  const members = useMemo(() => getAllFamilyMembers(family), [family]);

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
  const isAdmin = getMemberRole(family, uid) === 'ADMIN';

  const handlePlusClick = () => {
    if (subTab === 1) setShowCreateSplit(true);
    else if (subTab === 2) setShowAddSub(true);
    else setShowChooser(true);
  };

  return (
    <div className="flex flex-col gap-4 p-6 pb-10">
      {/* Top Month Stepper + Action Buttons */}
      <div className="flex flex-wrap items-center justify-between gap-3">
        <div
          className="inline-flex items-center gap-1 rounded-[12px] px-1.5 py-1"
          style={{ backgroundColor: 'var(--sv-surface)', border: '1px solid var(--sv-card-border)' }}
        >
          <button
            type="button"
            onClick={() => setMonthKey((k) => SettlementEngine.shiftMonthKey(k, -1))}
            className="flex h-8 w-8 items-center justify-center rounded-lg hover:bg-white/10"
            title="Mês anterior"
          >
            <ChevronLeft className="h-4 w-4" />
          </button>
          <span className="font-display min-w-[140px] text-center text-[14px] font-bold">{monthLabel}</span>
          <button
            type="button"
            onClick={() => setMonthKey((k) => SettlementEngine.shiftMonthKey(k, 1))}
            className="flex h-8 w-8 items-center justify-center rounded-lg hover:bg-white/10"
            title="Próximo mês"
          >
            <ChevronRight className="h-4 w-4" />
          </button>
        </div>

        <div className="flex items-center gap-2">
          <button
            type="button"
            onClick={onOpenEditProfile}
            className="inline-flex h-9 items-center gap-1.5 rounded-[11px] px-3.5 text-[12px] font-semibold transition-colors hover:brightness-110"
            style={{
              backgroundColor: 'var(--sv-surface)',
              border: '1px solid var(--sv-card-border)',
              color: 'var(--sv-primary)',
            }}
          >
            <Key className="h-3.5 w-3.5" />
            Minha Chave Pix
          </button>
          <button
            type="button"
            onClick={handlePlusClick}
            className="inline-flex h-9 items-center gap-1.5 rounded-[11px] px-4 text-[12.5px] font-bold transition-opacity hover:opacity-90"
            style={{ backgroundColor: 'var(--sv-primary)', color: 'var(--sv-on-primary)' }}
          >
            <Plus className="h-4 w-4" />
            {subTab === 1 ? 'Nova Vaquinha' : subTab === 2 ? 'Nova Assinatura' : 'Novo Lançamento'}
          </button>
        </div>
      </div>

      {/* 4-Column Desktop KPI Strip */}
      <div className="grid grid-cols-1 gap-3.5 sm:grid-cols-2 xl:grid-cols-4">
        <DesktopKpiCard
          icon={Wallet}
          label="Seu Saldo no Mês"
          value={myBalance > 1 ? `+${formatBrlCents(myBalance)}` : formatBrlCents(myBalance)}
          subtitle={myBalance > 1 ? 'A receber do squad' : myBalance < -1 ? 'Você deve acertar' : 'Tudo quitado'}
          accentColor={myBalance < -1 ? '#FB7185' : '#34D399'}
        />
        <DesktopKpiCard
          icon={Repeat}
          label="Assinaturas / Mês"
          value={formatBrlCents(summary.totalMonthlyCents)}
          subtitle={`${state.live.subscriptions.length} serviço(s) ativo(s)`}
          accentColor="#60A5FA"
        />
        <DesktopKpiCard
          icon={PiggyBank}
          label="Vaquinhas Abertas"
          value={formatBrlCents(summary.totalGamesSplitCents)}
          subtitle={`${openGoals.length} rateio(s) em andamento`}
          accentColor="#CBA6F7"
        />
        <DesktopKpiCard
          icon={Sparkles}
          label="Acertos Pendentes"
          value={`${summary.pendingTransfers.length} Pix`}
          subtitle={
            naiveTransfersCount > summary.pendingTransfers.length && summary.pendingTransfers.length > 0
              ? `Reduzido de ${naiveTransfersCount} cobranças`
              : `${monthPayments.length} pago(s) em ${monthLabel}`
          }
          accentColor="#FBBF24"
        />
      </div>

      {/* 3-Segment Switcher */}
      <div className="flex flex-wrap items-center justify-between gap-2">
        <SquadSegmentedBar
          items={[
            `Acerto Simplificado (${summary.pendingTransfers.length})`,
            `Jogos & Vaquinhas (${openGoals.length})`,
            `Assinaturas (${state.live.subscriptions.length})`,
          ]}
          selectedIndex={subTab}
          onSelect={setSubTab}
        />
      </div>

      {/* SUB-TAB 0: ACERTO SIMPLIFICADO (2-Column Desktop Dashboard) */}
      {subTab === 0 && (
        <div className="grid grid-cols-1 items-start gap-4 lg:grid-cols-12">
          {/* Left: Simplified Transfers */}
          <SquadCard className="flex flex-col gap-3 lg:col-span-7">
            <div className="flex items-center justify-between gap-2">
              <div className="flex items-center gap-2.5">
                <div
                  className="flex h-10 w-10 shrink-0 items-center justify-center rounded-[12px]"
                  style={{ backgroundColor: 'var(--sv-primary-container)', color: 'var(--sv-primary)' }}
                >
                  <Sparkles className="h-5 w-5" />
                </div>
                <div>
                  <div className="font-display text-[15.5px] font-bold">Acerto Simplificado do Mês</div>
                  <div className="text-[11.5px]" style={{ color: 'var(--sv-on-surface-variant)' }}>
                    Compensação automática de saldos cruzados · {monthLabel}
                  </div>
                </div>
              </div>
              {naiveTransfersCount > summary.pendingTransfers.length && summary.pendingTransfers.length > 0 && (
                <StatusPill
                  text={`De ${naiveTransfersCount} → ${summary.pendingTransfers.length} Pix`}
                  color="#34D399"
                />
              )}
            </div>

            {summary.pendingTransfers.length === 0 ? (
              <div
                className="flex flex-col items-center gap-1.5 rounded-[14px] p-8 text-center"
                style={{
                  backgroundColor: 'var(--sv-success-container)',
                  border: '1px solid rgba(52,211,153,0.35)',
                  color: 'var(--sv-status-available)',
                }}
              >
                <CheckCircle2 className="h-8 w-8" />
                <div className="font-display text-[15px] font-bold">Tudo quitado em {monthLabel}!</div>
                <div className="text-[12px] opacity-85">Nenhuma transferência Pix pendente no squad.</div>
              </div>
            ) : (
              <div className="flex flex-col gap-2.5">
                {summary.pendingTransfers.map((tr) => {
                  const from = getMemberSnapshot(family, tr.fromUserId);
                  const to = getMemberSnapshot(family, tr.toUserId);
                  const iPay = tr.fromUserId === uid;
                  const iReceive = tr.toUserId === uid;

                  return (
                    <div
                      key={`${tr.fromUserId}_${tr.toUserId}`}
                      className="flex flex-col gap-3 rounded-[14px] p-3.5 sm:flex-row sm:items-center sm:justify-between"
                      style={{
                        backgroundColor: 'var(--sv-bg)',
                        border: `1px solid ${
                          iPay ? '#E6C873' : iReceive ? 'rgba(52,211,153,0.6)' : 'var(--sv-card-border)'
                        }`,
                      }}
                    >
                      <div className="flex min-w-0 flex-col gap-1.5">
                        <div className="flex items-center gap-2">
                          <PlayerAvatar name={from.name} colorHex={from.avatarColorHex} size={30} />
                          <span className="truncate text-[13px] font-semibold">{firstName(from.name)}</span>
                          <ArrowRight className="h-4 w-4 shrink-0" style={{ color: 'var(--sv-primary)' }} />
                          <PlayerAvatar name={to.name} colorHex={to.avatarColorHex} size={30} />
                          <span className="truncate text-[13px] font-semibold">{firstName(to.name)}</span>
                        </div>
                        <div className="flex items-center gap-2">
                          <span className="font-display text-[17px] font-extrabold">
                            {formatBrlCents(tr.amountCents)}
                          </span>
                          {(iPay || iReceive) && (
                            <StatusPill
                              text={iPay ? 'VOCÊ PAGA' : 'VOCÊ RECEBE'}
                              color={iPay ? '#FBBF24' : '#34D399'}
                            />
                          )}
                        </div>
                      </div>

                      <div className="flex shrink-0 items-center gap-2">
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
                          className="flex h-9 items-center justify-center gap-1.5 rounded-[10px] px-3.5 text-[12px] font-bold transition-opacity hover:opacity-90"
                          style={{ backgroundColor: 'var(--sv-primary)', color: 'var(--sv-on-primary)' }}
                        >
                          <QrCode className="h-3.5 w-3.5" />
                          Pix
                        </button>
                        <button
                          type="button"
                          onClick={() =>
                            actions.confirmSettlementPayment(monthKey, tr.fromUserId, tr.toUserId, tr.amountCents)
                          }
                          className="flex h-9 items-center justify-center gap-1.5 rounded-[10px] px-3 text-[12px] font-semibold transition-colors hover:bg-white/5"
                          style={{
                            border: '1px solid rgba(52,211,153,0.55)',
                            color: 'var(--sv-status-available)',
                          }}
                        >
                          <CheckCircle2 className="h-3.5 w-3.5" />
                          Confirmar
                        </button>
                      </div>
                    </div>
                  );
                })}
              </div>
            )}
          </SquadCard>

          {/* Right: Squad Net Balances + Confirmed Payments History */}
          <div className="flex flex-col gap-4 lg:col-span-5">
            <SquadCard className="flex flex-col gap-2.5">
              <div className="flex items-center gap-2">
                <Users className="h-4 w-4" style={{ color: 'var(--sv-primary)' }} />
                <span className="font-display text-[14.5px] font-bold">Saldos do Squad ({monthLabel})</span>
              </div>
              <div className="flex flex-col gap-1.5">
                {members.map((m) => {
                  const bal = summary.netBalancesByUid[m.uid] ?? 0;
                  const col = bal > 1 ? '#34D399' : bal < -1 ? '#FB7185' : 'var(--sv-on-surface-variant)';
                  return (
                    <div
                      key={m.uid}
                      className="flex items-center justify-between gap-2 rounded-[11px] px-3 py-2"
                      style={{
                        backgroundColor: 'var(--sv-bg)',
                        border: `1px solid ${m.uid === uid ? 'color-mix(in srgb, var(--sv-primary) 50%, transparent)' : 'var(--sv-card-border)'}`,
                      }}
                    >
                      <div className="flex min-w-0 items-center gap-2">
                        <PlayerAvatar name={m.name} colorHex={m.avatarColorHex} size={28} />
                        <div className="min-w-0">
                          <div className="truncate text-[12.5px] font-semibold">
                            {firstName(m.name)} {m.uid === uid ? '(Você)' : ''}
                          </div>
                          <div className="font-mono-code truncate text-[10px]" style={{ color: 'var(--sv-on-surface-variant)' }}>
                            {m.pixKey ? 'Chave Pix cadastrada' : 'Sem chave Pix'}
                          </div>
                        </div>
                      </div>
                      <span className="font-mono-code shrink-0 text-[12.5px] font-bold" style={{ color: col }}>
                        {bal > 1 ? `+${formatBrlCents(bal)}` : formatBrlCents(bal)}
                      </span>
                    </div>
                  );
                })}
              </div>
            </SquadCard>

            <SquadCard className="flex flex-col gap-2.5">
              <div className="flex items-center justify-between">
                <div className="flex items-center gap-2">
                  <Receipt className="h-4 w-4" style={{ color: 'var(--sv-status-available)' }} />
                  <span className="font-display text-[14.5px] font-bold">Pagamentos Confirmados</span>
                </div>
                <StatusPill text={`${monthPayments.length}`} color="#34D399" />
              </div>
              {monthPayments.length === 0 ? (
                <div className="rounded-[11px] p-3 text-[12px]" style={{ backgroundColor: 'var(--sv-bg)', color: 'var(--sv-on-surface-variant)' }}>
                  Nenhum acerto confirmado em {monthLabel} ainda.
                </div>
              ) : (
                <div className="flex flex-col gap-1.5">
                  {monthPayments.map((p) => {
                    const from = getMemberSnapshot(family, p.fromUserId);
                    const to = getMemberSnapshot(family, p.toUserId);
                    return (
                      <div
                        key={p.id}
                        className="flex items-center justify-between gap-2 rounded-[10px] px-3 py-2 text-[12px]"
                        style={{ backgroundColor: 'var(--sv-bg)', border: '1px solid var(--sv-card-border)' }}
                      >
                        <span className="truncate">
                          <strong>{firstName(from.name)}</strong> → <strong>{firstName(to.name)}</strong>
                        </span>
                        <span className="font-mono-code shrink-0 font-bold" style={{ color: 'var(--sv-status-available)' }}>
                          ✓ {formatBrlCents(p.amountCents)}
                        </span>
                      </div>
                    );
                  })}
                </div>
              )}
            </SquadCard>
          </div>
        </div>
      )}

      {/* SUB-TAB 1: JOGOS & VAQUINHAS (2-Column Responsive Grid) */}
      {subTab === 1 && (
        <div className="flex flex-col gap-4">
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
              {openGoals.length > 0 && (
                <div className="grid grid-cols-1 gap-4 lg:grid-cols-2">
                  {openGoals.map((goal) => (
                    <GameSplitGoalCard
                      key={goal.id}
                      goal={goal}
                      canDelete={isAdmin || goal.createdByUid === uid}
                      onRequestDelete={() => setConfirmDeleteGoal(goal)}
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
                </div>
              )}

              {completedGoals.length > 0 && (
                <div className="flex flex-col gap-3">
                  <div className="font-mono-code text-[11px] font-bold tracking-wider" style={{ color: 'var(--sv-on-surface-variant)' }}>
                    CONCLUÍDOS ({completedGoals.length})
                  </div>
                  <div className="grid grid-cols-1 gap-4 lg:grid-cols-2">
                    {completedGoals.map((goal) => (
                      <GameSplitGoalCard
                        key={goal.id}
                        goal={goal}
                        canDelete={isAdmin || goal.createdByUid === uid}
                        onRequestDelete={() => setConfirmDeleteGoal(goal)}
                      />
                    ))}
                  </div>
                </div>
              )}
            </>
          )}
        </div>
      )}

      {/* SUB-TAB 2: ASSINATURAS (2/3-Column Responsive Grid) */}
      {subTab === 2 && (
        <div>
          {state.live.subscriptions.length === 0 ? (
            <EmptyModuleState
              icon={Repeat}
              title="Nenhuma assinatura cadastrada"
              subtitle="Adicione Game Pass, PS Plus, Switch Online ou streaming para dividir mensalmente no Acerto."
              ctaLabel="Adicionar Assinatura"
              onCta={() => setShowAddSub(true)}
            />
          ) : (
            <div className="grid grid-cols-1 gap-4 md:grid-cols-2 xl:grid-cols-3">
              {state.live.subscriptions.map((sub) => {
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
                  <SquadCard key={sub.id} className="flex h-full flex-col justify-between gap-3">
                    <div className="flex flex-col gap-2.5">
                      <div className="flex items-start justify-between gap-2">
                        <div className="min-w-0">
                          <div className="font-display truncate text-[15px] font-bold">{sub.name}</div>
                          <div className="text-[11.5px]" style={{ color: 'var(--sv-on-surface-variant)' }}>
                            {BILLING_CYCLE_LABELS[parseBillingCycle(sub.billingCycle)]} · Pago por{' '}
                            {firstName(payer.name)} · {sub.participants.length} pessoas
                          </div>
                        </div>
                        <StatusPill text={healthMeta.label} color={healthMeta.color} />
                      </div>

                      <div className="rounded-[12px] p-2.5" style={{ backgroundColor: 'var(--sv-bg)', border: '1px solid var(--sv-card-border)' }}>
                        <div className="font-display text-[16px] font-bold" style={{ color: 'var(--sv-primary)' }}>
                          {formatBrlCents(usage.monthlyEquivalentCents)}/mês
                          {!custom && (
                            <span className="text-[12px] font-normal" style={{ color: 'var(--sv-on-surface-variant)' }}>
                              {' '}
                              ({formatBrlCents(usage.perParticipantCents)}/pessoa)
                            </span>
                          )}
                        </div>
                        <div className="font-mono-code mt-0.5 text-[10.5px]" style={{ color: 'var(--sv-on-surface-variant)' }}>
                          {usage.daysSinceLastUse === null
                            ? 'Sem uso registrado'
                            : usage.daysSinceLastUse === 0
                              ? 'Usada hoje'
                              : `Último uso há ${usage.daysSinceLastUse} dia(s)`}
                        </div>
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
                    </div>

                    <button
                      type="button"
                      onClick={() => actions.markSubscriptionUsedToday(sub.id)}
                      className="inline-flex h-9 w-full items-center justify-center gap-1.5 rounded-[10px] text-[12px] font-semibold transition-colors hover:bg-white/5"
                      style={{ border: '1px solid var(--sv-outline)', color: 'var(--sv-on-surface)' }}
                    >
                      <Flame className="h-3.5 w-3.5" style={{ color: '#FBBF24' }} />
                      Marcar que Usei Hoje
                    </button>
                  </SquadCard>
                );
              })}
            </div>
          )}
        </div>
      )}

      {/* Chooser Dialog */}
      {showChooser && (
        <SquadBottomSheet
          size="sm"
          title="Novo lançamento"
          subtitle="O que você deseja dividir com o squad?"
          icon={Plus}
          onDismiss={() => setShowChooser(false)}
        >
          <div className="flex flex-col gap-2.5">
            <button
              type="button"
              onClick={() => {
                setShowChooser(false);
                setShowCreateSplit(true);
              }}
              className="flex items-center gap-3.5 rounded-[14px] p-4 text-left transition-colors hover:brightness-110"
              style={{ backgroundColor: 'var(--sv-bg)', border: '1px solid var(--sv-card-border)' }}
            >
              <PiggyBank className="h-6 w-6 shrink-0" style={{ color: 'var(--sv-primary)' }} />
              <div>
                <div className="text-[14px] font-bold">Rateio de Jogo / Vaquinha</div>
                <div className="text-[11.5px]" style={{ color: 'var(--sv-on-surface-variant)' }}>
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
              className="flex items-center gap-3.5 rounded-[14px] p-4 text-left transition-colors hover:brightness-110"
              style={{ backgroundColor: 'var(--sv-bg)', border: '1px solid var(--sv-card-border)' }}
            >
              <Repeat className="h-6 w-6 shrink-0" style={{ color: 'var(--sv-secondary)' }} />
              <div>
                <div className="text-[14px] font-bold">Assinatura Compartilhada</div>
                <div className="text-[11.5px]" style={{ color: 'var(--sv-on-surface-variant)' }}>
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
      {confirmDeleteGoal && (
        <ConfirmDialog
          title="Excluir vaquinha?"
          message={
            parseCrowdfundStatus(confirmDeleteGoal.status) === 'OPEN' &&
            confirmDeleteGoal.wishlistItemId &&
            !confirmDeleteGoal.wishlistItemId.startsWith('direct_')
              ? `Tem certeza que deseja excluir a vaquinha de "${confirmDeleteGoal.gameTitle}"? O jogo voltará para o status aberto na Wishlist e as cotas pendentes sairão do Acerto.`
              : `Tem certeza que deseja excluir a vaquinha de "${confirmDeleteGoal.gameTitle}"?`
          }
          confirmLabel="Excluir Vaquinha"
          onConfirm={() => actions.deleteCrowdfund(confirmDeleteGoal)}
          onDismiss={() => setConfirmDeleteGoal(null)}
        />
      )}
    </div>
  );
};

const GameSplitGoalCard: React.FC<{
  goal: CrowdfundGoal;
  canDelete: boolean;
  onRequestDelete: () => void;
  onOpenPix?: (buyer: ReturnType<typeof getMemberSnapshot>, shareCents: number) => void;
}> = ({ goal, canDelete, onRequestDelete, onOpenPix }) => {
  const { state, actions } = useSquadVault();
  const family = state.activeFamily!;
  const uid = state.currentUserId;
  const buyer = getMemberSnapshot(family, goal.buyerId);
  const acc = state.live.accounts.find((a) => a.id === goal.targetAccountId);
  const prog = WishlistEngine.evaluateCrowdfund(goal);
  const isOpen = parseCrowdfundStatus(goal.status) === 'OPEN';
  const myShare = goal.participants.find((p) => p.userId === uid);
  const isParticipant = Boolean(myShare);
  const canLeave = isOpen && isParticipant && goal.participants.length > 1;
  const hasCustomPct = goal.participants.some((p) => (p.sharePercent ?? 0) > 0);

  return (
    <SquadCard
      highlightBorder={isOpen ? 'color-mix(in srgb, var(--sv-primary) 50%, transparent)' : null}
      className="flex h-full flex-col justify-between gap-3"
    >
      <div className="flex flex-col gap-3">
        <div className="flex gap-3">
          <GameCoverArtwork title={goal.gameTitle} coverUrl={goal.coverUrl} className="h-[62px] w-[98px] shrink-0 rounded-[11px]" />
          <div className="min-w-0 flex-1">
            <div className="flex items-start justify-between gap-2">
              <div className="font-display truncate text-[15px] font-bold">{goal.gameTitle}</div>
              {canDelete && (
                <button
                  type="button"
                  title="Excluir vaquinha"
                  onClick={onRequestDelete}
                  className="flex h-7 w-7 shrink-0 items-center justify-center rounded-lg transition-colors hover:bg-white/10"
                  style={{ color: 'var(--sv-status-urgent)' }}
                >
                  <Trash2 className="h-3.5 w-3.5" />
                </button>
              )}
            </div>
            <div className="truncate text-[11.5px]" style={{ color: 'var(--sv-on-surface-variant)' }}>
              Comprador: {firstName(buyer.name)} · {acc?.name ?? 'Conta'}
            </div>
            <div className="mt-1.5 flex flex-wrap gap-1">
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
          <div className="mt-1.5 flex justify-between font-mono-code text-[11px]" style={{ color: 'var(--sv-on-surface-variant)' }}>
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

        <div className="flex flex-wrap gap-1.5">
          {goal.participants.map((p) => {
            const m = getMemberSnapshot(family, p.userId);
            const canToggle = isOpen && (uid === goal.buyerId || uid === p.userId);
            return (
              <button
                key={p.userId}
                type="button"
                disabled={!canToggle}
                onClick={() => actions.toggleCrowdfundSharePaid(goal, p.userId)}
                className="rounded-[9px] px-2.5 py-1 text-[11px] font-semibold transition-all hover:brightness-110 disabled:cursor-default"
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
      </div>

      {isOpen && (
        <div className="flex flex-col gap-2">
          {(!isParticipant || (myShare && !myShare.paid && uid !== goal.buyerId && onOpenPix) || canLeave) && (
            <div className="flex flex-wrap gap-2">
              {!isParticipant ? (
                <button
                  type="button"
                  onClick={() => actions.joinCrowdfund(goal)}
                  className="flex h-9 flex-1 items-center justify-center gap-1.5 rounded-[10px] px-3 text-[12px] font-bold transition-all hover:brightness-110"
                  style={{
                    backgroundColor: 'var(--sv-success-container)',
                    border: '1px solid rgba(52,211,153,0.5)',
                    color: 'var(--sv-status-available)',
                  }}
                >
                  <UserPlus className="h-3.5 w-3.5" />
                  Quero participar
                </button>
              ) : (
                <>
                  {myShare && !myShare.paid && uid !== goal.buyerId && onOpenPix && (
                    <button
                      type="button"
                      onClick={() => onOpenPix(buyer, myShare.shareCents)}
                      className="flex h-9 flex-1 items-center justify-center gap-1.5 rounded-[10px] px-3 text-[12px] font-semibold transition-colors hover:bg-white/5"
                      style={{ border: '1px solid var(--sv-outline)', color: 'var(--sv-on-surface)' }}
                    >
                      <QrCode className="h-3.5 w-3.5" />
                      Pix {formatBrlCents(myShare.shareCents)}
                    </button>
                  )}
                  {canLeave && (
                    <button
                      type="button"
                      onClick={() => actions.leaveCrowdfund(goal)}
                      className="flex h-9 flex-1 items-center justify-center gap-1.5 rounded-[10px] px-3 text-[12px] font-semibold transition-colors hover:bg-white/5"
                      style={{
                        border: '1px solid rgba(251,113,133,0.45)',
                        color: 'var(--sv-status-urgent)',
                      }}
                    >
                      <UserMinus className="h-3.5 w-3.5" />
                      Sair da vaquinha
                    </button>
                  )}
                </>
              )}
            </div>
          )}

          <button
            type="button"
            onClick={() => actions.completeCrowdfundAndMigrate(goal)}
            className="flex h-9 w-full items-center justify-center gap-1.5 rounded-[10px] text-[12px] font-bold transition-opacity hover:opacity-90"
            style={{ backgroundColor: 'var(--sv-primary)', color: 'var(--sv-on-primary)' }}
          >
            <CheckCircle2 className="h-3.5 w-3.5" />
            Concluir & Enviar ao Catálogo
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
      size="lg"
      title="Novo Rateio de Jogo"
      subtitle="Divida igualmente ou por porcentagem entre os participantes"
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
      <div className="grid grid-cols-1 gap-5 md:grid-cols-2">
        <div className="flex flex-col gap-3">
          {openWish.length > 0 && (
            <div>
              <div className="mb-1.5 text-[11.5px] font-semibold" style={{ color: 'var(--sv-on-surface-variant)' }}>
                Puxar da Wishlist (opcional):
              </div>
              <div className="flex flex-wrap gap-1.5">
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

          <div className="grid grid-cols-3 gap-2">
            <FormInput
              label="Nome do jogo"
              value={title}
              onChange={(v) => {
                setTitle(v);
                setPickedWish(null);
              }}
              maxLength={120}
              className="col-span-2"
            />
            <FormInput label="Valor total (R$)" value={totalBrl} onChange={setTotalBrl} placeholder="249,90" />
          </div>

          <div>
            <div className="mb-1.5 text-[11.5px] font-semibold" style={{ color: 'var(--sv-on-surface-variant)' }}>
              Conta de destino:
            </div>
            <div className="flex flex-wrap gap-1.5">
              {state.live.accounts.map((a) => (
                <FilterChip key={a.id} label={a.name} selected={targetAccountId === a.id} onClick={() => setTargetAccountId(a.id)} />
              ))}
            </div>
          </div>

          <div>
            <div className="mb-1.5 text-[11.5px] font-semibold" style={{ color: 'var(--sv-on-surface-variant)' }}>
              Quem vai comprar:
            </div>
            <div className="flex flex-wrap gap-1.5">
              {members.map((m) => (
                <FilterChip key={m.uid} label={firstName(m.name)} selected={buyerId === m.uid} onClick={() => setBuyerId(m.uid)} />
              ))}
            </div>
          </div>
        </div>

        <div>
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
      size="lg"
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
            Salvar Assinatura
          </button>
        </>
      }
    >
      <div className="grid grid-cols-1 gap-5 md:grid-cols-2">
        <div className="flex flex-col gap-3.5">
          <FormInput label="Nome do serviço" value={name} onChange={setName} placeholder="Ex: Xbox Game Pass Ultimate" maxLength={80} />

          <div>
            <div className="mb-1.5 text-[11.5px] font-semibold" style={{ color: 'var(--sv-on-surface-variant)' }}>
              Ciclo de cobrança:
            </div>
            <div className="flex gap-2">
              <FilterChip label="Mensal" selected={cycle === 'MONTHLY'} onClick={() => setCycle('MONTHLY')} />
              <FilterChip label="Anual (÷12)" selected={cycle === 'ANNUAL'} onClick={() => setCycle('ANNUAL')} />
            </div>
          </div>

          <FormInput
            label={cycle === 'ANNUAL' ? 'Valor anual (R$)' : 'Valor mensal (R$)'}
            value={costBrl}
            onChange={setCostBrl}
            placeholder="59,90"
          />

          <div>
            <div className="mb-1.5 text-[11.5px] font-semibold" style={{ color: 'var(--sv-on-surface-variant)' }}>
              Quem paga a fatura:
            </div>
            <div className="flex flex-wrap gap-1.5">
              {members.map((m) => (
                <FilterChip key={m.uid} label={firstName(m.name)} selected={payerId === m.uid} onClick={() => setPayerId(m.uid)} />
              ))}
            </div>
          </div>
        </div>

        <div>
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
      </div>
    </SquadBottomSheet>
  );
};
