import React, { useMemo, useState } from 'react';
import {
  BellRing,
  Check,
  CheckCircle2,
  ChevronDown,
  ChevronUp,
  Copy,
  Key,
  ListPlus,
  Plane,
  Play,
  Plus,
  Radio,
  Shield,
  Square,
  Trash2,
  Users,
} from 'lucide-react';
import { ConcurrencyEngine } from '../domain/concurrencyEngine';
import { useSquadVault } from '../store/useSquadVault';
import {
  ACCOUNT_RULE_PROFILES,
  ACCOUNT_RULE_PROFILE_LIST,
  type AccountRuleProfile,
  type SharedAccount,
  type TwoFactorRequest,
  firstName,
  getMemberRole,
  getMemberSnapshot,
  parseAccountRuleProfile,
  parseQueueStatus,
  parseTwoFactorStatus,
  tsToMillis,
} from '../types/models';
import {
  DesktopKpiCard,
  EmptyModuleState,
  FilterChip,
  FormInput,
  PlatformIcon,
  PlayerAvatar,
  SquadBottomSheet,
  SquadCard,
  SquadSearchBar,
  StatusPill,
  SwitchControl,
} from '../components/Common';

type QuickFilter = 'ALL' | 'FREE' | 'MINE';

export const AccountsScreen: React.FC<{ onCreateFamily: () => void }> = ({ onCreateFamily }) => {
  const { state, actions } = useSquadVault();
  const [search, setSearch] = useState('');
  const [quickFilter, setQuickFilter] = useState<QuickFilter>('ALL');
  const [platformFilter, setPlatformFilter] = useState<AccountRuleProfile | null>(null);
  const [collapsedGroups, setCollapsedGroups] = useState<Record<string, boolean>>({});
  const [copiedCodeId, setCopiedCodeId] = useState<string | null>(null);

  const [showAddAccount, setShowAddAccount] = useState(false);
  const [checkInTarget, setCheckInTarget] = useState<{ account: SharedAccount; initialOffline: boolean } | null>(null);
  const [reply2FaTarget, setReply2FaTarget] = useState<TwoFactorRequest | null>(null);
  const [deleteTarget, setDeleteTarget] = useState<SharedAccount | null>(null);

  const family = state.activeFamily;
  const uid = state.currentUserId;
  const now = Date.now();

  if (!family) {
    return (
      <div className="p-6">
        <EmptyModuleState
          icon={Key}
          title="Nenhuma família ativa"
          subtitle="Crie um squad ou entre por convite para gerenciar contas compartilhadas e filas."
          ctaLabel="Criar Família"
          onCta={onCreateFamily}
        />
      </div>
    );
  }

  const live2FaBanners = state.live.twoFactorRequests.filter((r) => {
    const st = parseTwoFactorStatus(r.status);
    const exp = tsToMillis(r.expiresAt) ?? 0;
    return (st === 'PENDING' || st === 'SENT') && exp > now;
  });

  const availByAccount = useMemo(() => {
    const map = new Map<string, ReturnType<typeof ConcurrencyEngine.evaluateAccount>>();
    for (const acc of state.live.accounts) {
      map.set(
        acc.id,
        ConcurrencyEngine.evaluateAccount(acc, state.live.activeSessions, state.live.queueEntries, uid, now),
      );
    }
    return map;
  }, [state.live.accounts, state.live.activeSessions, state.live.queueEntries, uid, now]);

  const freeAccountsCount = state.live.accounts.filter((a) => availByAccount.get(a.id)?.canCheckInOnline).length;
  const activeSessionsCount = state.live.activeSessions.filter((s) => s.status === 'ACTIVE').length;
  const waitingQueueCount = state.live.queueEntries.filter((q) => parseQueueStatus(q.status) === 'WAITING').length;

  const profileCounts = useMemo(() => {
    const counts: Partial<Record<AccountRuleProfile, number>> = {};
    for (const acc of state.live.accounts) {
      const p = parseAccountRuleProfile(acc.ruleProfile);
      counts[p] = (counts[p] ?? 0) + 1;
    }
    return counts;
  }, [state.live.accounts]);

  const filteredAccounts = state.live.accounts.filter((acc) => {
    const avail = availByAccount.get(acc.id);
    if (platformFilter && parseAccountRuleProfile(acc.ruleProfile) !== platformFilter) return false;
    if (quickFilter === 'FREE' && !avail?.canCheckInOnline) return false;
    if (quickFilter === 'MINE' && acc.ownerId !== uid) return false;
    if (search.trim()) {
      const q = search.trim().toLowerCase();
      const ownerName = getMemberSnapshot(family, acc.ownerId).name.toLowerCase();
      const linkedGames = state.live.games
        .filter((g) => g.copies.some((c) => c.accountId === acc.id))
        .map((g) => g.title.toLowerCase())
        .join(' ');
      if (
        !acc.name.toLowerCase().includes(q) &&
        !acc.platform.toLowerCase().includes(q) &&
        !ownerName.includes(q) &&
        !linkedGames.includes(q)
      ) {
        return false;
      }
    }
    return true;
  });

  const grouped = ACCOUNT_RULE_PROFILE_LIST.map((profile) => ({
    profile,
    meta: ACCOUNT_RULE_PROFILES[profile],
    accounts: filteredAccounts.filter((a) => parseAccountRuleProfile(a.ruleProfile) === profile),
  })).filter((g) => g.accounts.length > 0);

  const isAdmin = getMemberRole(family, uid) === 'ADMIN';

  return (
    <div className="flex flex-col gap-5 p-6 pb-10">
      {/* Live 2FA Alert Banners */}
      {live2FaBanners.length > 0 && (
        <div className="grid grid-cols-1 gap-3 lg:grid-cols-2">
          {live2FaBanners.map((req) => {
            const acc = state.live.accounts.find((a) => a.id === req.accountId);
            const requester = getMemberSnapshot(family, req.requesterId);
            const st = parseTwoFactorStatus(req.status);
            const isOwner = req.ownerId === uid;
            return (
              <div
                key={req.id}
                className="flex items-center justify-between gap-3 rounded-[16px] px-4 py-3"
                style={{
                  backgroundColor: 'var(--sv-primary-container)',
                  border: '1.2px solid color-mix(in srgb, var(--sv-primary) 60%, transparent)',
                }}
              >
                <div className="flex min-w-0 flex-1 items-center gap-3">
                  <Shield className="h-5 w-5 shrink-0" style={{ color: 'var(--sv-primary)' }} />
                  <div className="min-w-0">
                    <div className="font-mono-code text-[10px] font-bold uppercase tracking-wider" style={{ color: 'var(--sv-primary)' }}>
                      Pedido de código 2FA
                    </div>
                    {st === 'SENT' && req.code ? (
                      <div className="mt-0.5 flex items-center gap-2.5">
                        <span
                          className="font-mono-code selectable text-[16px] font-bold tracking-wider"
                          style={{ color: 'var(--sv-status-available)' }}
                        >
                          {req.code}
                        </span>
                        <button
                          type="button"
                          onClick={() => {
                            navigator.clipboard.writeText(req.code ?? '');
                            setCopiedCodeId(req.id);
                            setTimeout(() => setCopiedCodeId(null), 2000);
                          }}
                          className="inline-flex items-center gap-1 rounded-lg px-2.5 py-1 text-[11px] font-bold"
                          style={{
                            backgroundColor: 'var(--sv-success-container)',
                            color: 'var(--sv-status-available)',
                          }}
                        >
                          {copiedCodeId === req.id ? <Check className="h-3.5 w-3.5" /> : <Copy className="h-3.5 w-3.5" />}
                          {copiedCodeId === req.id ? 'Copiado' : 'Copiar'}
                        </button>
                      </div>
                    ) : isOwner ? (
                      <p className="text-[12.5px]" style={{ color: 'var(--sv-on-surface)' }}>
                        <strong>{firstName(requester.name)}</strong> precisa de um código 2FA para{' '}
                        <strong>{acc?.name ?? 'sua conta'}</strong>
                      </p>
                    ) : (
                      <p className="text-[12.5px]" style={{ color: 'var(--sv-on-surface-variant)' }}>
                        Aguardando código de {acc?.name ?? 'conta'}...
                      </p>
                    )}
                  </div>
                </div>
                {st === 'PENDING' && isOwner && (
                  <button
                    type="button"
                    onClick={() => setReply2FaTarget(req)}
                    className="shrink-0 rounded-[11px] px-3.5 py-2 text-[12px] font-bold"
                    style={{ backgroundColor: 'var(--sv-primary)', color: 'var(--sv-on-primary)' }}
                  >
                    Enviar Código
                  </button>
                )}
              </div>
            );
          })}
        </div>
      )}

      {/* Desktop 4-Column KPI Strip */}
      <div className="grid grid-cols-2 gap-3 lg:grid-cols-4">
        <DesktopKpiCard
          icon={Key}
          label="Contas Livres"
          value={`${freeAccountsCount}/${state.live.accounts.length}`}
          subtitle="Slots online disponíveis"
          accentColor="#34D399"
        />
        <DesktopKpiCard
          icon={Radio}
          label="Em Uso Agora"
          value={String(activeSessionsCount)}
          subtitle="Sessões online e offline"
          accentColor="#CBA6F7"
        />
        <DesktopKpiCard
          icon={Users}
          label="Na Fila FIFO"
          value={String(waitingQueueCount)}
          subtitle="Aguardando próxima vaga"
          accentColor="#FBBF24"
        />
        <DesktopKpiCard
          icon={Shield}
          label="2FA Pendentes"
          value={String(state.pendingTwoFactorCount)}
          subtitle="Pedidos privados ativos"
          accentColor="#38BDF8"
        />
      </div>

      {/* Unified Desktop Toolbar */}
      <div className="flex flex-wrap items-center justify-between gap-3">
        <div className="flex min-w-0 flex-1 flex-wrap items-center gap-2">
          <SquadSearchBar
            value={search}
            onChange={setSearch}
            placeholder="Buscar jogo, dono ou conta..."
            className="w-full sm:w-[270px]"
          />
          <div className="flex flex-wrap items-center gap-1.5">
            <FilterChip
              label="Todas"
              selected={quickFilter === 'ALL' && !platformFilter}
              onClick={() => {
                setQuickFilter('ALL');
                setPlatformFilter(null);
              }}
            />
            <FilterChip
              label="Livres"
              selected={quickFilter === 'FREE' && !platformFilter}
              accentColor="#34D399"
              onClick={() => {
                setQuickFilter('FREE');
                setPlatformFilter(null);
              }}
            />
            <FilterChip
              label="Minhas"
              selected={quickFilter === 'MINE' && !platformFilter}
              onClick={() => {
                setQuickFilter('MINE');
                setPlatformFilter(null);
              }}
            />
            {ACCOUNT_RULE_PROFILE_LIST.filter((p) => (profileCounts[p] ?? 0) > 0).map((profile) => {
              const meta = ACCOUNT_RULE_PROFILES[profile];
              return (
                <FilterChip
                  key={profile}
                  label={`${meta.shortLabel} (${profileCounts[profile]})`}
                  selected={platformFilter === profile}
                  accentColor={meta.accentColor}
                  icon={<PlatformIcon profile={profile} size={13} color={meta.accentColor} />}
                  onClick={() => {
                    setPlatformFilter((curr) => (curr === profile ? null : profile));
                    setQuickFilter('ALL');
                  }}
                />
              );
            })}
          </div>
        </div>

        <button
          type="button"
          onClick={() => setShowAddAccount(true)}
          className="inline-flex h-10 shrink-0 items-center gap-1.5 rounded-[12px] px-4 text-[12.5px] font-bold transition-opacity hover:opacity-90"
          style={{ backgroundColor: 'var(--sv-primary)', color: 'var(--sv-on-primary)' }}
        >
          <Plus className="h-4 w-4" />
          Nova Conta
        </button>
      </div>

      {/* Empty States or Platform Card Grids */}
      {state.live.accounts.length === 0 ? (
        <EmptyModuleState
          icon={Key}
          title="Nenhuma conta compartilhada ainda"
          subtitle="Cadastre contas Steam, PSN, Xbox, Switch ou Streaming do grupo para organizar os horários."
          ctaLabel="Adicionar Primeira Conta"
          onCta={() => setShowAddAccount(true)}
        />
      ) : grouped.length === 0 ? (
        <EmptyModuleState
          icon={Key}
          title="Nenhuma conta encontrada"
          subtitle="Tente limpar os filtros ou buscar por outro termo."
          ctaLabel="Limpar Filtros"
          onCta={() => {
            setSearch('');
            setQuickFilter('ALL');
            setPlatformFilter(null);
          }}
        />
      ) : (
        grouped.map(({ profile, meta, accounts }) => {
          const groupFree = accounts.filter((a) => availByAccount.get(a.id)?.canCheckInOnline).length;
          const collapsed = Boolean(collapsedGroups[profile]);

          return (
            <section key={profile} className="flex flex-col gap-3">
              <button
                type="button"
                onClick={() => setCollapsedGroups((c) => ({ ...c, [profile]: !c[profile] }))}
                className="flex items-center justify-between rounded-[10px] px-2 py-1 text-left transition-colors hover:bg-white/5"
              >
                <div className="flex items-center gap-2">
                  <PlatformIcon profile={profile} size={16} color={meta.accentColor} />
                  <span className="font-display text-[14px] font-bold" style={{ color: 'var(--sv-on-bg)' }}>
                    {meta.displayName}
                  </span>
                  <span
                    className="font-mono-code rounded-full px-2 py-0.5 text-[10.5px] font-semibold"
                    style={{
                      backgroundColor: 'var(--sv-surface)',
                      color: groupFree > 0 ? 'var(--sv-status-available)' : meta.accentColor,
                    }}
                  >
                    {groupFree}/{accounts.length} livres
                  </span>
                </div>
                {collapsed ? (
                  <ChevronDown className="h-4 w-4" style={{ color: 'var(--sv-on-surface-variant)' }} />
                ) : (
                  <ChevronUp className="h-4 w-4" style={{ color: 'var(--sv-on-surface-variant)' }} />
                )}
              </button>

              {!collapsed && (
                <div className="grid grid-cols-1 gap-3.5 md:grid-cols-2 xl:grid-cols-3">
                  {accounts.map((acc) => {
                    const avail = availByAccount.get(acc.id)!;
                    const owner = getMemberSnapshot(family, acc.ownerId);
                    const linkedGames = state.live.games
                      .filter((g) => g.copies.some((c) => c.accountId === acc.id))
                      .slice(0, 4);
                    const allLive = [...avail.activeOnlineSessions, ...avail.activeOfflineSessions];
                    const mySession = allLive.find((s) => s.userId === uid) ?? null;
                    const myQueueEntry =
                      avail.waitingQueue.find((q) => q.userId === uid) ??
                      (avail.activeOffer?.userId === uid ? avail.activeOffer : null);
                    const hasOfferForMe = avail.activeOffer?.userId === uid;

                    const pillColor = hasOfferForMe
                      ? '#38BDF8'
                      : avail.canCheckInOnline
                        ? '#34D399'
                        : '#FBBF24';

                    const statusPillText =
                      avail.canCheckInOnline && avail.activeOfflineSessions.length > 0
                        ? '● Slot Online Livre (Bypass ativo)'
                        : `● ${avail.statusLabel}`;

                    return (
                      <SquadCard
                        key={acc.id}
                        highlightBorder={
                          mySession || hasOfferForMe
                            ? 'color-mix(in srgb, var(--sv-primary) 65%, transparent)'
                            : null
                        }
                        className="flex flex-col justify-between gap-3"
                      >
                        <div className="flex flex-col gap-2.5">
                          {/* Header */}
                          <div className="flex items-start justify-between gap-2">
                            <div className="flex min-w-0 flex-1 items-center gap-2.5">
                              <PlayerAvatar
                                name={owner.name}
                                colorHex={owner.avatarColorHex}
                                size={38}
                                badgeColor={meta.accentColor}
                              />
                              <div className="min-w-0">
                                <div className="font-display truncate text-[14.5px] font-bold" style={{ color: 'var(--sv-on-surface)' }}>
                                  {acc.name}
                                </div>
                                <div className="truncate text-[11px]" style={{ color: 'var(--sv-on-surface-variant)' }}>
                                  Dono: {firstName(owner.name)} · {meta.shortLabel}
                                </div>
                              </div>
                            </div>
                            {(acc.ownerId === uid || isAdmin) && (
                              <button
                                type="button"
                                onClick={() => setDeleteTarget(acc)}
                                title="Excluir conta"
                                className="flex h-7 w-7 shrink-0 items-center justify-center rounded-lg hover:bg-rose-500/15"
                                style={{ color: 'var(--sv-error)' }}
                              >
                                <Trash2 className="h-3.5 w-3.5" />
                              </button>
                            )}
                          </div>

                          <div className="flex flex-wrap items-center gap-1.5">
                            <StatusPill text={statusPillText} color={pillColor} />
                            {acc.rulesNote && (
                              <span className="truncate text-[11px]" style={{ color: 'var(--sv-on-surface-variant)' }}>
                                {acc.rulesNote}
                              </span>
                            )}
                          </div>

                          {/* Linked Game Chips */}
                          {linkedGames.length > 0 && (
                            <div className="flex flex-wrap gap-1">
                              {linkedGames.map((g) => (
                                <span
                                  key={g.id}
                                  className="rounded-[7px] px-2 py-0.5 text-[10.5px] font-medium"
                                  style={{
                                    backgroundColor: 'var(--sv-subtle-surface)',
                                    color: 'var(--sv-on-surface)',
                                  }}
                                >
                                  <span style={{ color: meta.accentColor }}>●</span> {g.title}
                                </span>
                              ))}
                            </div>
                          )}

                          {/* Active Sessions */}
                          {allLive.length > 0 && (
                            <div className="flex flex-col gap-1.5">
                              {allLive.map((sess) => {
                                const player = getMemberSnapshot(family, sess.userId);
                                const started = tsToMillis(sess.startedAt) ?? now;
                                const elapsedMin = Math.max(1, Math.floor((now - started) / 60_000));
                                const estEnd = tsToMillis(sess.estimatedEndAt);
                                const leftMin = estEnd !== null ? Math.ceil((estEnd - now) / 60_000) : null;
                                const timeDesc =
                                  leftMin === null
                                    ? 'Sem hora'
                                    : leftMin > 0
                                      ? `restam ${leftMin}m`
                                      : 'tempo esgotado';

                                return (
                                  <div
                                    key={sess.id}
                                    className="flex items-center justify-between gap-2 rounded-[11px] px-2.5 py-2"
                                    style={{
                                      backgroundColor: 'color-mix(in srgb, var(--sv-bg) 75%, transparent)',
                                      border: '1px solid var(--sv-card-border)',
                                    }}
                                  >
                                    <div className="flex min-w-0 items-center gap-2">
                                      <PlayerAvatar
                                        name={player.name}
                                        colorHex={player.avatarColorHex}
                                        size={26}
                                      />
                                      <div className="min-w-0">
                                        <div className="truncate text-[11.5px] font-semibold" style={{ color: 'var(--sv-on-surface)' }}>
                                          {sess.userId === uid ? 'Você está jogando' : `Com ${firstName(player.name)}`}
                                        </div>
                                        <div className="font-mono-code truncate text-[10px]" style={{ color: 'var(--sv-on-surface-variant)' }}>
                                          Há {elapsedMin}m · {timeDesc}
                                          {sess.gameTitle ? ` · ${sess.gameTitle}` : ''}
                                        </div>
                                      </div>
                                    </div>

                                    {sess.offlineMode ? (
                                      <StatusPill text="✈ Offline" color={meta.accentColor} />
                                    ) : sess.userId !== uid && !sess.nudgedByUserId ? (
                                      <button
                                        type="button"
                                        onClick={() => actions.nudgeSession(sess)}
                                        className="inline-flex shrink-0 items-center gap-1 rounded-lg px-2 py-1 text-[11px] font-semibold hover:bg-white/10"
                                        style={{ color: 'var(--sv-status-in-use)' }}
                                      >
                                        <BellRing className="h-3.5 w-3.5" />
                                        Cutucar
                                      </button>
                                    ) : sess.userId === uid && sess.nudgedByUserId ? (
                                      <button
                                        type="button"
                                        onClick={() => actions.confirmStillPlaying(sess.id)}
                                        className="inline-flex shrink-0 items-center gap-1 rounded-lg px-2.5 py-1 text-[11px] font-bold"
                                        style={{ backgroundColor: 'var(--sv-primary)', color: 'var(--sv-on-primary)' }}
                                      >
                                        <CheckCircle2 className="h-3.5 w-3.5" />
                                        Tô jogando!
                                      </button>
                                    ) : sess.nudgedByUserId ? (
                                      <StatusPill text="Cutucado" color="#FBBF24" />
                                    ) : null}
                                  </div>
                                );
                              })}
                            </div>
                          )}
                        </div>

                        {/* Action Buttons Footer */}
                        <div className="flex items-center gap-1.5 pt-1">
                          {mySession ? (
                            <button
                              type="button"
                              onClick={() => actions.checkOutSession(acc, mySession)}
                              className="flex h-9 flex-1 items-center justify-center gap-1.5 rounded-[11px] text-[12px] font-bold"
                              style={{
                                backgroundColor: 'var(--sv-error-container)',
                                color: 'var(--sv-on-error-container)',
                                border: '1px solid color-mix(in srgb, var(--sv-error) 45%, transparent)',
                              }}
                            >
                              <Square className="h-3.5 w-3.5 fill-current" />
                              Encerrar Sessão
                            </button>
                          ) : avail.canCheckInOnline ? (
                            <button
                              type="button"
                              onClick={() => setCheckInTarget({ account: acc, initialOffline: false })}
                              className="flex h-9 flex-1 items-center justify-center gap-1.5 rounded-[11px] text-[12px] font-bold transition-opacity hover:opacity-90"
                              style={{ backgroundColor: 'var(--sv-primary)', color: 'var(--sv-on-primary)' }}
                            >
                              <Play className="h-3.5 w-3.5 fill-current" />
                              {hasOfferForMe
                                ? 'Aceitar Vaga Agora'
                                : profile === 'SWITCH_VIRTUAL_CARD'
                                  ? 'Pegar Cartão'
                                  : 'Usar Agora'}
                            </button>
                          ) : (
                            <>
                              {myQueueEntry ? (
                                <button
                                  type="button"
                                  onClick={() => actions.cancelQueue(myQueueEntry.id)}
                                  className="flex h-9 flex-1 items-center justify-center gap-1 rounded-[11px] text-[12px] font-semibold"
                                  style={{
                                    border: '1px solid var(--sv-outline)',
                                    color: 'var(--sv-status-urgent)',
                                  }}
                                >
                                  Sair da Fila
                                </button>
                              ) : (
                                <button
                                  type="button"
                                  onClick={() => actions.joinQueue(acc)}
                                  className="flex h-9 flex-1 items-center justify-center gap-1.5 rounded-[11px] text-[12px] font-bold"
                                  style={{
                                    backgroundColor: 'var(--sv-warning-banner)',
                                    border: '1px solid color-mix(in srgb, var(--sv-status-in-use) 50%, transparent)',
                                    color: 'var(--sv-status-in-use)',
                                  }}
                                >
                                  <ListPlus className="h-4 w-4" />
                                  Fila ({avail.waitingQueue.length})
                                </button>
                              )}
                              {avail.canCheckInOffline && (
                                <button
                                  type="button"
                                  onClick={() => setCheckInTarget({ account: acc, initialOffline: true })}
                                  className="flex h-9 items-center justify-center gap-1 rounded-[11px] px-2.5 text-[11.5px] font-semibold hover:bg-white/5"
                                  style={{
                                    border: '1px solid var(--sv-outline)',
                                    color: 'var(--sv-on-surface)',
                                  }}
                                >
                                  <Plane className="h-3.5 w-3.5" />
                                  Offline
                                </button>
                              )}
                            </>
                          )}

                          {acc.ownerId !== uid && (
                            <button
                              type="button"
                              onClick={() => actions.requestTwoFactor(acc)}
                              className="flex h-9 items-center justify-center gap-1 rounded-[11px] px-2.5 text-[11.5px] font-semibold hover:bg-white/5"
                              style={{
                                border: '1px solid var(--sv-outline)',
                                color: 'var(--sv-on-surface)',
                              }}
                            >
                              <Shield className="h-3.5 w-3.5" />
                              2FA
                            </button>
                          )}
                        </div>
                      </SquadCard>
                    );
                  })}
                </div>
              )}
            </section>
          );
        })
      )}

      {checkInTarget && (
        <CheckInBottomSheet
          account={checkInTarget.account}
          initialOffline={checkInTarget.initialOffline}
          onDismiss={() => setCheckInTarget(null)}
        />
      )}

      {showAddAccount && <AddAccountSheet onDismiss={() => setShowAddAccount(false)} />}

      {reply2FaTarget && (
        <ReplyTwoFactorSheet req={reply2FaTarget} onDismiss={() => setReply2FaTarget(null)} />
      )}

      {deleteTarget && (
        <SquadBottomSheet
          title="Excluir conta compartilhada?"
          subtitle={deleteTarget.name}
          icon={Trash2}
          iconTint="#F87171"
          size="sm"
          onDismiss={() => setDeleteTarget(null)}
          footer={
            <>
              <button
                type="button"
                onClick={() => setDeleteTarget(null)}
                className="rounded-[12px] px-3.5 py-2 text-[12.5px] font-semibold"
                style={{ color: 'var(--sv-on-surface-variant)' }}
              >
                Cancelar
              </button>
              <button
                type="button"
                onClick={async () => {
                  const id = deleteTarget.id;
                  setDeleteTarget(null);
                  await actions.deleteSharedAccount(id);
                }}
                className="rounded-[12px] px-4 py-2 text-[12.5px] font-bold"
                style={{ backgroundColor: 'var(--sv-error)', color: 'var(--sv-on-error)' }}
              >
                Excluir
              </button>
            </>
          }
        >
          <p className="text-[13px]" style={{ color: 'var(--sv-on-surface-variant)' }}>
            Esta conta será removida do painel da família. Jogos vinculados permanecem no catálogo.
          </p>
        </SquadBottomSheet>
      )}
    </div>
  );
};

const CheckInBottomSheet: React.FC<{
  account: SharedAccount;
  initialOffline: boolean;
  onDismiss: () => void;
}> = ({ account, initialOffline, onDismiss }) => {
  const { state, actions } = useSquadVault();
  const [duration, setDuration] = useState<number | null>(60);
  const [selectedGameId, setSelectedGameId] = useState<string | null>(null);
  const [gameTitle, setGameTitle] = useState('');
  const [offlineMode, setOfflineMode] = useState(initialOffline);
  const [submitting, setSubmitting] = useState(false);

  const profile = parseAccountRuleProfile(account.ruleProfile);
  const meta = ACCOUNT_RULE_PROFILES[profile];
  const linkedGames = state.live.games.filter((g) => g.copies.some((c) => c.accountId === account.id));
  const me = state.activeFamily ? getMemberSnapshot(state.activeFamily, state.currentUserId) : null;

  const presets: Array<{ label: string; minutes: number | null }> = [
    { label: '30 min', minutes: 30 },
    { label: '1 hora', minutes: 60 },
    { label: '2 horas', minutes: 120 },
    { label: 'Sem hora', minutes: null },
  ];

  const handleConfirm = async () => {
    setSubmitting(true);
    try {
      await actions.checkInAccount(account, selectedGameId, gameTitle.trim() || null, duration, offlineMode);
      onDismiss();
    } finally {
      setSubmitting(false);
    }
  };

  return (
    <SquadBottomSheet
      size="md"
      onDismiss={onDismiss}
      headerContent={
        <div className="flex items-center justify-between gap-2">
          <div className="flex min-w-0 items-center gap-2.5">
            <PlatformIcon profile={profile} size={22} color={meta.accentColor} />
            <div className="min-w-0">
              <div className="font-display text-[17px] font-bold" style={{ color: 'var(--sv-on-surface)' }}>
                Iniciar Sessão
              </div>
              <div className="truncate text-[12px] font-semibold" style={{ color: meta.accentColor }}>
                {account.name}
              </div>
            </div>
          </div>
          {me && <PlayerAvatar name={me.name} colorHex={me.avatarColorHex} size={34} />}
        </div>
      }
      footer={
        <>
          <button
            type="button"
            onClick={onDismiss}
            className="rounded-[12px] px-4 py-2 text-[12.5px] font-semibold"
            style={{ color: 'var(--sv-on-surface-variant)' }}
          >
            Cancelar
          </button>
          <button
            type="button"
            disabled={submitting}
            onClick={handleConfirm}
            className="inline-flex items-center gap-1.5 rounded-[12px] px-5 py-2 text-[12.5px] font-bold transition-opacity hover:opacity-90 disabled:opacity-60"
            style={{ backgroundColor: 'var(--sv-primary)', color: 'var(--sv-on-primary)' }}
          >
            <Play className="h-4 w-4 fill-current" />
            Confirmar Check-in
          </button>
        </>
      }
    >
      <div className="flex flex-col gap-3.5">
        <div>
          <div className="mb-1.5 text-[11.5px] font-semibold" style={{ color: 'var(--sv-on-surface-variant)' }}>
            Tempo estimado
          </div>
          <div className="grid grid-cols-4 gap-2">
            {presets.map((p) => {
              const sel = duration === p.minutes;
              return (
                <button
                  key={p.label}
                  type="button"
                  onClick={() => setDuration(p.minutes)}
                  className="rounded-[10px] py-2 text-[12px] font-semibold"
                  style={{
                    backgroundColor: sel ? 'var(--sv-primary-container)' : 'var(--sv-bg)',
                    border: `1px solid ${sel ? 'var(--sv-primary)' : 'var(--sv-card-border)'}`,
                    color: sel ? 'var(--sv-primary)' : 'var(--sv-on-surface-variant)',
                  }}
                >
                  {p.label}
                </button>
              );
            })}
          </div>
        </div>

        {linkedGames.length > 0 && (
          <div className="flex flex-wrap gap-1.5">
            {linkedGames.map((g) => (
              <FilterChip
                key={g.id}
                label={g.title}
                selected={selectedGameId === g.id}
                onClick={() => {
                  if (selectedGameId === g.id) {
                    setSelectedGameId(null);
                    setGameTitle('');
                  } else {
                    setSelectedGameId(g.id);
                    setGameTitle(g.title);
                  }
                }}
              />
            ))}
          </div>
        )}

        <FormInput
          label="Jogo que vai jogar (opcional)"
          value={gameTitle}
          onChange={(v) => {
            setGameTitle(v);
            setSelectedGameId(null);
          }}
          placeholder="Ex: Elden Ring, Hollow Knight..."
          maxLength={120}
        />

        {account.allowOfflineBypass && (profile === 'STEAM_FAMILY' || profile === 'SWITCH_CLASSIC') && (
          <div
            className="flex items-center justify-between gap-3 rounded-[14px] p-3"
            style={{ backgroundColor: 'var(--sv-bg)', border: '1px solid var(--sv-card-border)' }}
          >
            <div className="flex items-center gap-2.5">
              <Plane className="h-4 w-4 shrink-0" style={{ color: 'var(--sv-on-surface-variant)' }} />
              <div>
                <div className="text-[12.5px] font-semibold" style={{ color: 'var(--sv-on-surface)' }}>
                  Entrar em Modo Offline / Avião
                </div>
                <div className="text-[11px]" style={{ color: 'var(--sv-on-surface-variant)' }}>
                  Não bloqueia o slot online para o resto do grupo
                </div>
              </div>
            </div>
            <SwitchControl checked={offlineMode} onChange={setOfflineMode} />
          </div>
        )}

        <div
          className="flex items-center gap-2 rounded-[12px] px-3 py-2.5 text-[12px] font-medium"
          style={{
            backgroundColor: 'var(--sv-success-container)',
            border: '1px solid rgba(52,211,153,0.35)',
            color: 'var(--sv-status-available)',
          }}
        >
          <CheckCircle2 className="h-4 w-4 shrink-0" />
          <span>
            {offlineMode
              ? 'Modo offline ativo — slot online segue livre para o squad.'
              : 'Tudo certo! Vaga validada pelas regras da plataforma.'}
          </span>
        </div>
      </div>
    </SquadBottomSheet>
  );
};

const AddAccountSheet: React.FC<{ onDismiss: () => void }> = ({ onDismiss }) => {
  const { actions } = useSquadVault();
  const [name, setName] = useState('');
  const [platform, setPlatform] = useState('Steam');
  const [profile, setProfile] = useState<AccountRuleProfile>('STEAM_FAMILY');
  const [maxSlots, setMaxSlots] = useState(1);
  const [allowOffline, setAllowOffline] = useState(true);
  const [rulesNote, setRulesNote] = useState('');
  const [saving, setSaving] = useState(false);

  const meta = ACCOUNT_RULE_PROFILES[profile];

  const handleSelectProfile = (p: AccountRuleProfile) => {
    const m = ACCOUNT_RULE_PROFILES[p];
    setProfile(p);
    setPlatform(m.defaultPlatform);
    setMaxSlots(m.defaultMaxOnline);
    setAllowOffline(m.defaultOfflineBypass);
  };

  const handleSave = async () => {
    if (!name.trim()) return;
    setSaving(true);
    try {
      await actions.addSharedAccount(name, platform, profile, maxSlots, allowOffline, rulesNote.trim() || null);
      onDismiss();
    } finally {
      setSaving(false);
    }
  };

  return (
    <SquadBottomSheet
      title="Nova Conta Compartilhada"
      subtitle="Configure as regras de concorrência do grupo"
      icon={Key}
      size="md"
      onDismiss={onDismiss}
      footer={
        <>
          <button
            type="button"
            onClick={onDismiss}
            className="rounded-[12px] px-3.5 py-2 text-[12.5px] font-semibold"
            style={{ color: 'var(--sv-on-surface-variant)' }}
          >
            Cancelar
          </button>
          <button
            type="button"
            disabled={!name.trim() || saving}
            onClick={handleSave}
            className="rounded-[12px] px-4 py-2 text-[12.5px] font-bold disabled:opacity-50"
            style={{ backgroundColor: 'var(--sv-primary)', color: 'var(--sv-on-primary)' }}
          >
            Salvar Conta
          </button>
        </>
      }
    >
      <div className="flex flex-col gap-3.5">
        <div className="grid grid-cols-1 gap-3 sm:grid-cols-2">
          <FormInput
            label="Nome da conta"
            value={name}
            onChange={setName}
            placeholder="Ex: Steam do Miguel"
            maxLength={80}
          />
          <FormInput
            label="Plataforma"
            value={platform}
            onChange={setPlatform}
            placeholder="Steam, PlayStation, Xbox..."
            maxLength={40}
          />
        </div>

        <div>
          <div className="mb-1.5 text-[11.5px] font-semibold" style={{ color: 'var(--sv-on-surface-variant)' }}>
            Perfil de Concorrência (6 modos)
          </div>
          <div className="flex flex-wrap gap-1.5">
            {ACCOUNT_RULE_PROFILE_LIST.map((p) => {
              const m = ACCOUNT_RULE_PROFILES[p];
              return (
                <FilterChip
                  key={p}
                  label={m.shortLabel}
                  selected={profile === p}
                  accentColor={m.accentColor}
                  icon={<PlatformIcon profile={p} size={13} color={m.accentColor} />}
                  onClick={() => handleSelectProfile(p)}
                />
              );
            })}
          </div>
          <div className="mt-1.5 text-[11.5px] font-medium" style={{ color: 'var(--sv-primary)' }}>
            {meta.displayName}: {meta.description}
          </div>
        </div>

        {(profile === 'STREAMING_POOL' || profile === 'STEAM_FAMILY') && (
          <div
            className="flex items-center justify-between rounded-[12px] px-3.5 py-2.5"
            style={{ backgroundColor: 'var(--sv-bg)', border: '1px solid var(--sv-card-border)' }}
          >
            <span className="text-[12.5px] font-semibold">Slots online simultâneos</span>
            <div className="flex items-center gap-2">
              <button
                type="button"
                onClick={() => setMaxSlots((s) => Math.max(1, s - 1))}
                className="flex h-7 w-7 items-center justify-center rounded-lg font-bold"
                style={{ backgroundColor: 'var(--sv-surface-elevated)' }}
              >
                -
              </button>
              <span className="font-mono-code w-6 text-center text-[13px] font-bold">{maxSlots}</span>
              <button
                type="button"
                onClick={() => setMaxSlots((s) => Math.min(10, s + 1))}
                className="flex h-7 w-7 items-center justify-center rounded-lg font-bold"
                style={{ backgroundColor: 'var(--sv-surface-elevated)' }}
              >
                +
              </button>
            </div>
          </div>
        )}

        <FormInput
          label="Regra / aviso da conta (opcional)"
          value={rulesNote}
          onChange={setRulesNote}
          placeholder="Ex: Avisar antes de logar no modo online"
          maxLength={300}
        />
      </div>
    </SquadBottomSheet>
  );
};

const ReplyTwoFactorSheet: React.FC<{ req: TwoFactorRequest; onDismiss: () => void }> = ({
  req,
  onDismiss,
}) => {
  const { actions } = useSquadVault();
  const [code, setCode] = useState('');
  const [sending, setSending] = useState(false);

  const handleSend = async () => {
    if (!code.trim()) return;
    setSending(true);
    try {
      await actions.sendTwoFactorCode(req.id, code.trim().toUpperCase());
      onDismiss();
    } finally {
      setSending(false);
    }
  };

  return (
    <SquadBottomSheet
      title="Enviar Código 2FA Privado"
      subtitle="O código expira automaticamente em 5 minutos"
      icon={Shield}
      size="sm"
      onDismiss={onDismiss}
      footer={
        <>
          <button
            type="button"
            onClick={onDismiss}
            className="rounded-[12px] px-3.5 py-2 text-[12.5px] font-semibold"
            style={{ color: 'var(--sv-on-surface-variant)' }}
          >
            Cancelar
          </button>
          <button
            type="button"
            disabled={code.trim().length < 3 || sending}
            onClick={handleSend}
            className="rounded-[12px] px-4 py-2 text-[12.5px] font-bold disabled:opacity-50"
            style={{ backgroundColor: 'var(--sv-primary)', color: 'var(--sv-on-primary)' }}
          >
            Enviar Código
          </button>
        </>
      }
    >
      <FormInput
        label="Código Steam Guard / 2FA"
        value={code}
        onChange={(v) => setCode(v.toUpperCase())}
        placeholder="Ex: K7M2P"
        maxLength={16}
      />
    </SquadBottomSheet>
  );
};
