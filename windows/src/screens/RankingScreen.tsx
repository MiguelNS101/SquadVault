import React, { useMemo, useState } from 'react';
import {
  Check,
  ChevronRight,
  Lock,
  Plus,
  RefreshCw,
  Sparkles,
  Trophy,
  Users,
} from 'lucide-react';
import {
  BadgesEngine,
  RANKING_CATEGORY_META,
  RANKING_PERIOD_LABELS,
  RankingEngine,
  type RankingCategory,
  type RankingPeriod,
  formatMinutesHm,
} from '../domain/rankingAndBadgesEngine';
import { useSquadVault } from '../store/useSquadVault';
import {
  firstName,
  getAllFamilyMembers,
  getMemberSnapshot,
} from '../types/models';
import {
  EmptyModuleState,
  FilterChip,
  FormInput,
  PlayerAvatar,
  SquadBottomSheet,
  SquadCard,
  SquadSegmentedBar,
  StatusPill,
} from '../components/Common';
import { hexToRgba } from '../theme/themes';

export const RankingScreen: React.FC<{
  onCreateFamily: () => void;
  onOpenWrapped: () => void;
}> = ({ onCreateFamily, onOpenWrapped }) => {
  const { state, actions } = useSquadVault();
  const [subTab, setSubTab] = useState(0);
  const [period, setPeriod] = useState<RankingPeriod>('MONTHLY');
  const [category, setCategory] = useState<RankingCategory>('MARATONISTA');
  const [peekUid, setPeekUid] = useState<string>(state.currentUserId);
  const [showAddLog, setShowAddLog] = useState(false);

  const family = state.activeFamily;
  const uid = state.currentUserId;

  if (!family) {
    return (
      <div className="p-6">
        <EmptyModuleState
          icon={Trophy}
          title="Nenhuma família ativa"
          subtitle="Crie ou entre em uma família para competir no ranking, conquistar badges e ver o Wrapped."
          ctaLabel="Criar Família"
          onCta={onCreateFamily}
        />
      </div>
    );
  }

  const leaderboard = useMemo(
    () =>
      RankingEngine.computeLeaderboard(
        family,
        category,
        period,
        state.live.playLogs,
        state.live.accounts,
        state.live.crowdfundGoals,
        state.globalGameProgress,
        uid,
      ),
    [
      family,
      category,
      period,
      state.live.playLogs,
      state.live.accounts,
      state.live.crowdfundGoals,
      state.globalGameProgress,
      uid,
    ],
  );

  const topScore = Math.max(1, leaderboard[0]?.score ?? 1);
  const members = getAllFamilyMembers(family);
  const orderedMembers = [
    ...members.filter((m) => m.uid === uid),
    ...members.filter((m) => m.uid !== uid),
  ];

  const effectivePeekUid = family.memberUids.includes(peekUid) ? peekUid : uid;
  const peekMember = getMemberSnapshot(family, effectivePeekUid);
  const isMe = effectivePeekUid === uid;
  const peekProgress = isMe ? state.globalGameProgress : [];

  const profileStats = useMemo(
    () =>
      BadgesEngine.computeMemberProfileStats(
        effectivePeekUid,
        isMe,
        state.live.playLogs,
        peekProgress,
        state.live.accounts,
      ),
    [effectivePeekUid, isMe, state.live.playLogs, peekProgress, state.live.accounts],
  );

  const badges = useMemo(
    () =>
      BadgesEngine.evaluateBadges(
        effectivePeekUid,
        state.live.playLogs,
        peekProgress,
        state.live.accounts,
        state.live.crowdfundGoals,
        state.live.scheduledEvents,
        state.live.settlementPayments,
      ),
    [
      effectivePeekUid,
      state.live.playLogs,
      peekProgress,
      state.live.accounts,
      state.live.crowdfundGoals,
      state.live.scheduledEvents,
      state.live.settlementPayments,
    ],
  );
  const unlockedCount = badges.filter((b) => b.unlocked).length;

  const openMemberProfile = (memberUid: string) => {
    setPeekUid(memberUid);
    setSubTab(1);
  };

  return (
    <div className="flex flex-col gap-4 p-6 pb-10">
      {/* Desktop Top Action Bar */}
      <div className="flex flex-wrap items-center justify-between gap-3">
        <SquadSegmentedBar
          items={['Placar do Squad', 'Perfil & Badges']}
          selectedIndex={subTab}
          onSelect={setSubTab}
        />

        <div className="flex flex-wrap items-center gap-2">
          <FilterChip
            label="Sync Steam"
            selected={false}
            accentColor="#66C0F4"
            icon={<RefreshCw className={`h-3.5 w-3.5 ${state.isSyncingSteam ? 'animate-spin' : ''}`} />}
            onClick={() => actions.syncSteamPlaytime()}
          />
          <button
            type="button"
            onClick={() => setShowAddLog(true)}
            className="inline-flex h-9 shrink-0 items-center gap-1.5 rounded-[11px] px-3.5 text-[12px] font-bold transition-opacity hover:opacity-90"
            style={{ backgroundColor: 'var(--sv-primary)', color: 'var(--sv-on-primary)' }}
          >
            <Plus className="h-4 w-4" />
            Registrar Sessão
          </button>
          <button
            type="button"
            onClick={onOpenWrapped}
            className="inline-flex h-9 shrink-0 items-center gap-1.5 rounded-[11px] px-3.5 text-[12px] font-bold text-white transition-all hover:brightness-110"
            style={{
              background: 'linear-gradient(135deg, #6D28D9, #9333EA)',
              border: '1px solid rgba(203,166,247,0.45)',
            }}
          >
            <Sparkles className="h-3.5 w-3.5" />
            Ver Wrapped
          </button>
        </div>
      </div>

      {subTab === 0 ? (
        <>
          {/* Unified Filter Strip: Period + Category */}
          <div className="flex flex-wrap items-center gap-2">
            <div className="flex items-center gap-1.5">
              {(['WEEKLY', 'MONTHLY', 'ANNUAL'] as RankingPeriod[]).map((p) => (
                <FilterChip
                  key={p}
                  label={RANKING_PERIOD_LABELS[p]}
                  selected={period === p}
                  onClick={() => setPeriod(p)}
                />
              ))}
            </div>

            <div className="hidden h-5 w-px sm:block" style={{ backgroundColor: 'var(--sv-card-border)' }} />

            <div className="flex flex-wrap items-center gap-1.5">
              {(Object.keys(RANKING_CATEGORY_META) as RankingCategory[]).map((cat) => (
                <FilterChip
                  key={cat}
                  label={RANKING_CATEGORY_META[cat].label}
                  selected={category === cat}
                  accentColor="#F2C94C"
                  onClick={() => setCategory(cat)}
                />
              ))}
            </div>
          </div>

          {/* 2-Column Desktop Split: Sticky Podium (left) + Ranked Members List (right) */}
          <div className="grid grid-cols-1 items-start gap-4 lg:grid-cols-12">
            {/* Visual Top-3 Podium */}
            {leaderboard.length > 0 && (
              <SquadCard className="flex flex-col gap-4 lg:sticky lg:top-4 lg:col-span-5">
                <div className="flex items-center justify-between gap-2">
                  <div>
                    <div className="font-display text-[15.5px] font-bold">
                      {RANKING_CATEGORY_META[category].label}
                    </div>
                    <div className="font-mono-code text-[11px]" style={{ color: 'var(--sv-on-surface-variant)' }}>
                      Pódio · {RANKING_PERIOD_LABELS[period]}
                    </div>
                  </div>
                  <Trophy className="h-5 w-5" style={{ color: '#F2C94C' }} />
                </div>

                <div className="grid grid-cols-3 items-end gap-2.5 pt-3">
                  {[leaderboard[1], leaderboard[0], leaderboard[2]].map((entry, colIdx) => {
                    const isFirst = colIdx === 1;
                    const medal = colIdx === 1 ? '1º' : colIdx === 0 ? '2º' : '3º';
                    const medalColor = colIdx === 1 ? '#F2C94C' : colIdx === 0 ? '#CBD5E1' : '#D98A54';
                    const heightPx = colIdx === 1 ? 108 : colIdx === 0 ? 84 : 72;
                    if (!entry) return <div key={colIdx} />;

                    return (
                      <button
                        key={entry.userId}
                        type="button"
                        onClick={() => openMemberProfile(entry.userId)}
                        className="group flex flex-col items-center gap-1.5 text-center transition-transform hover:-translate-y-0.5"
                      >
                        {isFirst && <Trophy className="h-5 w-5" style={{ color: '#F2C94C' }} />}
                        <div className="relative">
                          <PlayerAvatar
                            name={entry.displayName}
                            colorHex={entry.avatarColorHex}
                            size={isFirst ? 54 : 44}
                          />
                          <span
                            className="font-mono-code absolute -right-1 -bottom-1 rounded-full px-1.5 py-0.5 text-[9.5px] font-bold"
                            style={{ backgroundColor: medalColor, color: '#111827' }}
                          >
                            {medal}
                          </span>
                        </div>
                        <span className="max-w-full truncate text-[12.5px] font-bold">
                          {firstName(entry.displayName)}
                          {isFirst ? ' ★' : ''}
                        </span>
                        <div
                          className="flex w-full flex-col items-center justify-center rounded-[14px] px-2"
                          style={{
                            height: heightPx,
                            background: `linear-gradient(180deg, ${hexToRgba(medalColor, 0.24)}, var(--sv-bg))`,
                            border: `1px solid ${hexToRgba(medalColor, 0.45)}`,
                          }}
                        >
                          <div className="font-display text-[14.5px] font-bold" style={{ color: medalColor }}>
                            {entry.formattedValue}
                          </div>
                          <div className="text-[10px] opacity-80" style={{ color: 'var(--sv-on-surface-variant)' }}>
                            Ver perfil
                          </div>
                        </div>
                      </button>
                    );
                  })}
                </div>
              </SquadCard>
            )}

            {/* Ranked Member Rows */}
            <div className="flex flex-col gap-2.5 lg:col-span-7">
              {leaderboard.map((entry) => {
                const pct = Math.min(100, Math.max(4, Math.round((entry.score / topScore) * 100)));
                const isCurrent = entry.userId === uid;
                return (
                  <SquadCard
                    key={entry.userId}
                    onClick={() => openMemberProfile(entry.userId)}
                    highlightBorder={isCurrent ? 'color-mix(in srgb, var(--sv-primary) 65%, transparent)' : null}
                    className="flex flex-col gap-2.5"
                  >
                    <div className="flex items-center justify-between gap-2">
                      <div className="flex min-w-0 items-center gap-2.5">
                        <span
                          className="font-mono-code rounded-[8px] px-2 py-0.5 text-[11.5px] font-bold"
                          style={{
                            backgroundColor: entry.rank === 1 ? 'rgba(242,201,76,0.2)' : 'var(--sv-bg)',
                            color: entry.rank === 1 ? '#F2C94C' : 'var(--sv-on-surface-variant)',
                          }}
                        >
                          #{entry.rank}
                        </span>
                        <PlayerAvatar name={entry.displayName} colorHex={entry.avatarColorHex} size={36} />
                        <div className="min-w-0">
                          <div className="flex items-center gap-1.5">
                            <span className="truncate text-[14px] font-bold">{firstName(entry.displayName)}</span>
                            {isCurrent && <StatusPill text="Você" color="#CBA6F7" />}
                          </div>
                          <div className="text-[11px]" style={{ color: 'var(--sv-on-surface-variant)' }}>
                            {entry.sessionsCount} sessões no período
                          </div>
                        </div>
                      </div>
                      <div className="flex shrink-0 items-center gap-1.5">
                        <span className="font-display text-[16px] font-bold">{entry.formattedValue}</span>
                        <ChevronRight className="h-4 w-4" style={{ color: 'var(--sv-on-surface-variant)' }} />
                      </div>
                    </div>

                    <div className="h-2 w-full overflow-hidden rounded-full" style={{ backgroundColor: 'var(--sv-bg)' }}>
                      <div
                        className="h-full rounded-full transition-all"
                        style={{ width: `${pct}%`, backgroundColor: entry.avatarColorHex }}
                      />
                    </div>

                    {(entry.timerMinutes > 0 || entry.steamMinutes > 0 || entry.manualMinutes > 0) && (
                      <div className="flex flex-wrap gap-1.5 font-mono-code text-[10.5px]">
                        {entry.timerMinutes > 0 && (
                          <span className="rounded-md px-2 py-0.5" style={{ backgroundColor: 'var(--sv-bg)', color: 'var(--sv-on-surface-variant)' }}>
                            Timer {formatMinutesHm(entry.timerMinutes)}
                          </span>
                        )}
                        {entry.steamMinutes > 0 && (
                          <span className="rounded-md px-2 py-0.5" style={{ backgroundColor: 'var(--sv-bg)', color: '#66C0F4' }}>
                            Steam {formatMinutesHm(entry.steamMinutes)}
                          </span>
                        )}
                        {entry.manualMinutes > 0 && (
                          <span className="rounded-md px-2 py-0.5" style={{ backgroundColor: 'var(--sv-bg)', color: 'var(--sv-on-surface-variant)' }}>
                            Manual {formatMinutesHm(entry.manualMinutes)}
                          </span>
                        )}
                      </div>
                    )}
                  </SquadCard>
                );
              })}
            </div>
          </div>
        </>
      ) : (
        /* SUB-TAB 1: PERFIL & 8 BADGES (2-Column Desktop Split) */
        <div className="grid grid-cols-1 items-start gap-4 lg:grid-cols-12">
          {/* Left Column: Hero Profile + Member Switcher */}
          <div className="flex flex-col gap-4 lg:col-span-4">
            <SquadCard className="flex flex-col gap-3.5 rounded-[18px]">
              <div className="flex items-center gap-3">
                <PlayerAvatar name={peekMember.name} colorHex={peekMember.avatarColorHex} size={56} showOnlineDot={isMe} />
                <div className="min-w-0">
                  <div className="flex items-center gap-1.5">
                    <span className="font-display truncate text-[18px] font-bold">{firstName(peekMember.name)}</span>
                    <StatusPill text={isMe ? 'Você' : 'Squad'} color="#CBA6F7" />
                  </div>
                  <div className="font-mono-code text-[11.5px]" style={{ color: 'var(--sv-on-surface-variant)' }}>
                    {peekMember.handle} · {unlockedCount}/8 badges
                  </div>
                </div>
              </div>

              <div className="grid grid-cols-2 gap-2">
                <div className="rounded-[12px] p-3" style={{ backgroundColor: 'var(--sv-bg)' }}>
                  <div className="text-[10.5px]" style={{ color: 'var(--sv-on-surface-variant)' }}>
                    Horas no Ano
                  </div>
                  <div className="font-display mt-0.5 text-[17px] font-bold" style={{ color: 'var(--sv-primary)' }}>
                    {formatMinutesHm(profileStats.totalMinutes)}
                  </div>
                </div>
                <div className="rounded-[12px] p-3" style={{ backgroundColor: 'var(--sv-bg)' }}>
                  <div className="text-[10.5px]" style={{ color: 'var(--sv-on-surface-variant)' }}>
                    Zerados / Platinas
                  </div>
                  <div className="font-display mt-0.5 text-[17px] font-bold" style={{ color: '#F2C94C' }}>
                    {profileStats.beatenCount} · {profileStats.platinatedCount} 🏆
                  </div>
                </div>
                <div className="rounded-[12px] p-3" style={{ backgroundColor: 'var(--sv-bg)' }}>
                  <div className="text-[10.5px]" style={{ color: 'var(--sv-on-surface-variant)' }}>
                    Horas Emprestadas
                  </div>
                  <div className="font-display mt-0.5 text-[17px] font-bold" style={{ color: '#34D399' }}>
                    {formatMinutesHm(profileStats.lentMinutes)}
                  </div>
                </div>
                <div className="rounded-[12px] p-3" style={{ backgroundColor: 'var(--sv-bg)' }}>
                  <div className="text-[10.5px]" style={{ color: 'var(--sv-on-surface-variant)' }}>
                    Pontualidade
                  </div>
                  <div className="font-display mt-0.5 text-[17px] font-bold" style={{ color: '#60A5FA' }}>
                    {profileStats.punctualityPct}%{' '}
                    <span className="font-mono-code text-[10px] font-normal">
                      ({profileStats.onTimeSessions}/{profileStats.totalTimedSessions})
                    </span>
                  </div>
                </div>
              </div>
            </SquadCard>

            <SquadCard className="flex flex-col gap-2">
              <div className="flex items-center gap-2 text-[12px] font-bold" style={{ color: 'var(--sv-on-surface-variant)' }}>
                <Users className="h-3.5 w-3.5" />
                ESPIAR PERFIL DO SQUAD
              </div>
              <div className="flex flex-col gap-1.5">
                {orderedMembers.map((m) => {
                  const sel = effectivePeekUid === m.uid;
                  return (
                    <button
                      key={m.uid}
                      type="button"
                      onClick={() => setPeekUid(m.uid)}
                      className="flex items-center justify-between gap-2 rounded-[11px] px-2.5 py-2 text-left transition-all hover:brightness-110"
                      style={{
                        backgroundColor: sel ? hexToRgba(m.avatarColorHex || '#CBA6F7', 0.16) : 'var(--sv-bg)',
                        border: `1px solid ${sel ? m.avatarColorHex || 'var(--sv-primary)' : 'var(--sv-card-border)'}`,
                      }}
                    >
                      <div className="flex min-w-0 items-center gap-2">
                        <PlayerAvatar name={m.name} colorHex={m.avatarColorHex} size={28} />
                        <div className="min-w-0">
                          <div className="truncate text-[12.5px] font-semibold">
                            {m.uid === uid ? `${firstName(m.name)} (Você)` : firstName(m.name)}
                          </div>
                          <div className="font-mono-code truncate text-[10px]" style={{ color: 'var(--sv-on-surface-variant)' }}>
                            {m.handle}
                          </div>
                        </div>
                      </div>
                      {sel && <Check className="h-4 w-4 shrink-0" style={{ color: m.avatarColorHex || 'var(--sv-primary)' }} />}
                    </button>
                  );
                })}
              </div>
            </SquadCard>
          </div>

          {/* Right Column: 8 Badges Responsive Grid */}
          <div className="flex flex-col gap-3 lg:col-span-8">
            <div className="flex items-center justify-between">
              <div>
                <h3 className="font-display text-[16px] font-bold">Conquistas & Badges Automáticas</h3>
                <p className="text-[12px]" style={{ color: 'var(--sv-on-surface-variant)' }}>
                  Desbloqueadas automaticamente conforme sessões, jogos zerados, vaquinhas e pontualidade
                </p>
              </div>
              <StatusPill text={`${unlockedCount}/8 conquistadas`} color="#CBA6F7" />
            </div>

            <div className="grid grid-cols-1 gap-3 sm:grid-cols-2 xl:grid-cols-4">
              {badges.map((bs) => {
                const col = bs.badge.accentColor;
                return (
                  <div
                    key={bs.badge.id}
                    className="flex flex-col justify-between gap-3 rounded-[16px] p-3.5 transition-transform hover:-translate-y-[1px]"
                    style={{
                      background: bs.unlocked
                        ? `linear-gradient(180deg, ${hexToRgba(col, 0.22)}, var(--sv-surface))`
                        : 'var(--sv-surface)',
                      border: `1px solid ${bs.unlocked ? hexToRgba(col, 0.5) : 'var(--sv-card-border)'}`,
                    }}
                  >
                    <div className="flex items-start justify-between">
                      <div
                        className="flex h-10 w-10 items-center justify-center rounded-full text-[20px]"
                        style={{ backgroundColor: hexToRgba(col, 0.2) }}
                      >
                        {bs.badge.emoji}
                      </div>
                      <div
                        className="flex h-5 w-5 items-center justify-center rounded-full"
                        style={{
                          backgroundColor: bs.unlocked ? col : 'var(--sv-bg)',
                          color: bs.unlocked ? '#111827' : 'var(--sv-on-surface-variant)',
                        }}
                      >
                        {bs.unlocked ? <Check className="h-3 w-3" /> : <Lock className="h-3 w-3" />}
                      </div>
                    </div>

                    <div>
                      <div className="text-[13px] font-bold">{bs.badge.title}</div>
                      <div className="mt-1 line-clamp-2 text-[11px] leading-snug" style={{ color: 'var(--sv-on-surface-variant)' }}>
                        {bs.badge.description}
                      </div>
                    </div>

                    <div>
                      <div className="h-1.5 w-full overflow-hidden rounded-full" style={{ backgroundColor: 'var(--sv-bg)' }}>
                        <div
                          className="h-full rounded-full"
                          style={{ width: `${Math.round(bs.progressFraction * 100)}%`, backgroundColor: col }}
                        />
                      </div>
                      <div className="font-mono-code mt-1.5 truncate text-[10px]" style={{ color: 'var(--sv-on-surface-variant)' }}>
                        {bs.progressLabel}
                      </div>
                    </div>
                  </div>
                );
              })}
            </div>
          </div>
        </div>
      )}

      {showAddLog && <AddManualPlayLogSheet onDismiss={() => setShowAddLog(false)} />}
    </div>
  );
};

const AddManualPlayLogSheet: React.FC<{ onDismiss: () => void }> = ({ onDismiss }) => {
  const { state, actions } = useSquadVault();
  const [gameTitle, setGameTitle] = useState('');
  const [minutes, setMinutes] = useState('60');
  const [saving, setSaving] = useState(false);

  return (
    <SquadBottomSheet
      size="sm"
      title="Registrar Horas Jogadas"
      subtitle="Soma diretamente no Ranking e no Wrapped"
      icon={Trophy}
      onDismiss={onDismiss}
      footer={
        <>
          <button type="button" onClick={onDismiss} className="px-3 py-2 text-[12.5px]" style={{ color: 'var(--sv-on-surface-variant)' }}>
            Cancelar
          </button>
          <button
            type="button"
            disabled={!gameTitle.trim() || Number(minutes) <= 0 || saving}
            onClick={async () => {
              setSaving(true);
              try {
                await actions.addManualPlayLog(gameTitle.trim(), Number(minutes));
                onDismiss();
              } finally {
                setSaving(false);
              }
            }}
            className="rounded-[12px] px-4 py-2 text-[12.5px] font-bold disabled:opacity-50"
            style={{ backgroundColor: 'var(--sv-primary)', color: 'var(--sv-on-primary)' }}
          >
            Salvar Sessão
          </button>
        </>
      }
    >
      <div className="flex flex-col gap-3">
        <FormInput label="Jogo" value={gameTitle} onChange={setGameTitle} placeholder="Ex: Hollow Knight" maxLength={120} />
        {state.live.games.length > 0 && (
          <div className="flex flex-wrap gap-1.5">
            {state.live.games.slice(0, 6).map((g) => (
              <FilterChip key={g.id} label={g.title} selected={gameTitle === g.title} onClick={() => setGameTitle(g.title)} />
            ))}
          </div>
        )}
        <FormInput
          label="Duração (minutos)"
          value={minutes}
          onChange={(v) => setMinutes(v.replace(/\D/g, '').slice(0, 4))}
          placeholder="60"
        />
      </div>
    </SquadBottomSheet>
  );
};
