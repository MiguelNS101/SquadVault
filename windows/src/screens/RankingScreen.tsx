import React, { useMemo, useState } from 'react';
import {
  Check,
  ChevronRight,
  Lock,
  Plus,
  RefreshCw,
  Sparkles,
  Trophy,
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
      <div className="p-3">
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
    <div className="flex flex-col gap-2.5 p-3 pb-6">
      {/* Top Action Bar */}
      <div className="flex items-center gap-1.5">
        <SquadSegmentedBar items={['Placar', 'Perfil']} selectedIndex={subTab} onSelect={setSubTab} className="flex-1" />
        <button
          type="button"
          onClick={() => setShowAddLog(true)}
          className="inline-flex h-[38px] shrink-0 items-center gap-1 rounded-[12px] px-2.5 text-[11.5px] font-bold"
          style={{ backgroundColor: 'var(--sv-primary)', color: 'var(--sv-on-primary)' }}
        >
          <Plus className="h-3.5 w-3.5" />
          Sessão
        </button>
        <button
          type="button"
          onClick={onOpenWrapped}
          className="inline-flex h-[38px] shrink-0 items-center gap-1 rounded-[12px] px-2.5 text-[11.5px] font-bold text-white"
          style={{
            background: 'linear-gradient(135deg, #6D28D9, #9333EA)',
            border: '1px solid rgba(203,166,247,0.45)',
          }}
        >
          <Sparkles className="h-3.5 w-3.5" />
          Wrapped
        </button>
      </div>

      {subTab === 0 ? (
        <>
          {/* Period + Category + Sync Steam Chips */}
          <div className="no-scrollbar flex items-center gap-1.5 overflow-x-auto pb-0.5">
            {(['WEEKLY', 'MONTHLY', 'ANNUAL'] as RankingPeriod[]).map((p) => (
              <FilterChip
                key={p}
                label={RANKING_PERIOD_LABELS[p]}
                selected={period === p}
                onClick={() => setPeriod(p)}
              />
            ))}
            <FilterChip
              label="Sync Steam"
              selected={false}
              accentColor="#66C0F4"
              icon={<RefreshCw className={`h-3 w-3 ${state.isSyncingSteam ? 'animate-spin' : ''}`} />}
              onClick={() => actions.syncSteamPlaytime()}
            />
          </div>

          <div className="no-scrollbar flex items-center gap-1.5 overflow-x-auto pb-0.5">
            {(Object.keys(RANKING_CATEGORY_META) as RankingCategory[]).map((cat) => (
              <FilterChip
                key={cat}
                label={RANKING_CATEGORY_META[cat].label}
                selected={category === cat}
                onClick={() => setCategory(cat)}
              />
            ))}
          </div>

          {/* Visual Top-3 Podium */}
          {leaderboard.length > 0 && (
            <SquadCard className="flex flex-col gap-3">
              <div className="font-mono-code text-[10.5px]" style={{ color: 'var(--sv-on-surface-variant)' }}>
                {RANKING_CATEGORY_META[category].label} · {RANKING_PERIOD_LABELS[period]}
              </div>
              <div className="grid grid-cols-3 items-end gap-2 pt-1">
                {[leaderboard[1], leaderboard[0], leaderboard[2]].map((entry, colIdx) => {
                  const isFirst = colIdx === 1;
                  const medal = colIdx === 1 ? '1º' : colIdx === 0 ? '2º' : '3º';
                  const medalColor = colIdx === 1 ? '#F2C94C' : colIdx === 0 ? '#CBD5E1' : '#D98A54';
                  const heightPx = colIdx === 1 ? 80 : colIdx === 0 ? 64 : 56;
                  if (!entry) return <div key={colIdx} />;

                  return (
                    <button
                      key={entry.userId}
                      type="button"
                      onClick={() => openMemberProfile(entry.userId)}
                      className="flex flex-col items-center gap-1 text-center"
                    >
                      {isFirst && <Trophy className="h-4 w-4" style={{ color: '#F2C94C' }} />}
                      <div className="relative">
                        <PlayerAvatar
                          name={entry.displayName}
                          colorHex={entry.avatarColorHex}
                          size={isFirst ? 46 : 38}
                        />
                        <span
                          className="font-mono-code absolute -right-1 -bottom-1 rounded-full px-1.5 py-0.5 text-[9px] font-bold"
                          style={{ backgroundColor: medalColor, color: '#111827' }}
                        >
                          {medal}
                        </span>
                      </div>
                      <span className="max-w-full truncate text-[11.5px] font-bold">
                        {firstName(entry.displayName)}
                        {isFirst ? ' ★' : ''}
                      </span>
                      <div
                        className="flex w-full flex-col items-center justify-center rounded-[12px] px-1.5"
                        style={{
                          height: heightPx,
                          background: `linear-gradient(180deg, ${hexToRgba(medalColor, 0.22)}, var(--sv-bg))`,
                          border: `1px solid ${hexToRgba(medalColor, 0.45)}`,
                        }}
                      >
                        <div className="font-display text-[13px] font-bold" style={{ color: medalColor }}>
                          {entry.formattedValue}
                        </div>
                        <div className="text-[9.5px]" style={{ color: 'var(--sv-on-surface-variant)' }}>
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
          {leaderboard.map((entry) => {
            const pct = Math.min(100, Math.max(4, Math.round((entry.score / topScore) * 100)));
            const isCurrent = entry.userId === uid;
            return (
              <SquadCard
                key={entry.userId}
                onClick={() => openMemberProfile(entry.userId)}
                highlightBorder={isCurrent ? 'color-mix(in srgb, var(--sv-primary) 65%, transparent)' : null}
                className="flex flex-col gap-2"
              >
                <div className="flex items-center justify-between gap-2">
                  <div className="flex min-w-0 items-center gap-2">
                    <span
                      className="font-mono-code rounded-md px-1.5 py-0.5 text-[11px] font-bold"
                      style={{
                        backgroundColor: entry.rank === 1 ? 'rgba(242,201,76,0.2)' : 'var(--sv-bg)',
                        color: entry.rank === 1 ? '#F2C94C' : 'var(--sv-on-surface-variant)',
                      }}
                    >
                      #{entry.rank}
                    </span>
                    <PlayerAvatar name={entry.displayName} colorHex={entry.avatarColorHex} size={32} />
                    <div className="min-w-0">
                      <div className="flex items-center gap-1.5">
                        <span className="truncate text-[13px] font-bold">{firstName(entry.displayName)}</span>
                        {isCurrent && <StatusPill text="Você" color="#CBA6F7" />}
                      </div>
                      <div className="text-[10.5px]" style={{ color: 'var(--sv-on-surface-variant)' }}>
                        {entry.sessionsCount} sessões no período
                      </div>
                    </div>
                  </div>
                  <div className="flex items-center gap-1 shrink-0">
                    <span className="font-display text-[14px] font-bold">{entry.formattedValue}</span>
                    <ChevronRight className="h-4 w-4" style={{ color: 'var(--sv-on-surface-variant)' }} />
                  </div>
                </div>

                <div className="h-1.5 w-full overflow-hidden rounded-full" style={{ backgroundColor: 'var(--sv-bg)' }}>
                  <div
                    className="h-full rounded-full"
                    style={{ width: `${pct}%`, backgroundColor: entry.avatarColorHex }}
                  />
                </div>

                {(entry.timerMinutes > 0 || entry.steamMinutes > 0 || entry.manualMinutes > 0) && (
                  <div className="flex flex-wrap gap-1 font-mono-code text-[10px]">
                    {entry.timerMinutes > 0 && (
                      <span className="rounded px-1.5 py-0.5" style={{ backgroundColor: 'var(--sv-bg)', color: 'var(--sv-on-surface-variant)' }}>
                        Timer {formatMinutesHm(entry.timerMinutes)}
                      </span>
                    )}
                    {entry.steamMinutes > 0 && (
                      <span className="rounded px-1.5 py-0.5" style={{ backgroundColor: 'var(--sv-bg)', color: '#66C0F4' }}>
                        Steam {formatMinutesHm(entry.steamMinutes)}
                      </span>
                    )}
                    {entry.manualMinutes > 0 && (
                      <span className="rounded px-1.5 py-0.5" style={{ backgroundColor: 'var(--sv-bg)', color: 'var(--sv-on-surface-variant)' }}>
                        Manual {formatMinutesHm(entry.manualMinutes)}
                      </span>
                    )}
                  </div>
                )}
              </SquadCard>
            );
          })}
        </>
      ) : (
        /* SUB-TAB 1: PERFIL & 8 BADGES */
        <>
          <div>
            <div className="mb-1.5 text-[11px] font-semibold" style={{ color: 'var(--sv-on-surface-variant)' }}>
              Seu Perfil · Espiar outro amigo:
            </div>
            <div className="no-scrollbar flex gap-1.5 overflow-x-auto pb-0.5">
              {orderedMembers.map((m) => (
                <FilterChip
                  key={m.uid}
                  label={m.uid === uid ? `${firstName(m.name)} (Você)` : firstName(m.name)}
                  selected={effectivePeekUid === m.uid}
                  accentColor={m.avatarColorHex}
                  onClick={() => setPeekUid(m.uid)}
                />
              ))}
            </div>
          </div>

          {/* Hero Profile Card */}
          <SquadCard className="flex flex-col gap-3 rounded-[20px]">
            <div className="flex items-center gap-3">
              <PlayerAvatar name={peekMember.name} colorHex={peekMember.avatarColorHex} size={52} showOnlineDot={isMe} />
              <div className="min-w-0">
                <div className="flex items-center gap-1.5">
                  <span className="font-display truncate text-[17px] font-bold">{firstName(peekMember.name)}</span>
                  <StatusPill text={isMe ? 'Seu Perfil' : 'Squad'} color="#CBA6F7" />
                </div>
                <div className="font-mono-code text-[11px]" style={{ color: 'var(--sv-on-surface-variant)' }}>
                  {peekMember.handle} · {unlockedCount}/8 badges conquistadas
                </div>
              </div>
            </div>

            <div className="grid grid-cols-2 gap-2">
              <div className="rounded-[12px] p-2.5" style={{ backgroundColor: 'var(--sv-bg)' }}>
                <div className="text-[10px]" style={{ color: 'var(--sv-on-surface-variant)' }}>
                  Horas no Ano
                </div>
                <div className="font-display mt-0.5 text-[16px] font-bold" style={{ color: 'var(--sv-primary)' }}>
                  {formatMinutesHm(profileStats.totalMinutes)}
                </div>
              </div>
              <div className="rounded-[12px] p-2.5" style={{ backgroundColor: 'var(--sv-bg)' }}>
                <div className="text-[10px]" style={{ color: 'var(--sv-on-surface-variant)' }}>
                  Zerados / Platinas
                </div>
                <div className="font-display mt-0.5 text-[16px] font-bold" style={{ color: '#F2C94C' }}>
                  {profileStats.beatenCount} · {profileStats.platinatedCount} 🏆
                </div>
              </div>
              <div className="rounded-[12px] p-2.5" style={{ backgroundColor: 'var(--sv-bg)' }}>
                <div className="text-[10px]" style={{ color: 'var(--sv-on-surface-variant)' }}>
                  Horas Emprestadas
                </div>
                <div className="font-display mt-0.5 text-[16px] font-bold" style={{ color: '#34D399' }}>
                  {formatMinutesHm(profileStats.lentMinutes)}
                </div>
              </div>
              <div className="rounded-[12px] p-2.5" style={{ backgroundColor: 'var(--sv-bg)' }}>
                <div className="text-[10px]" style={{ color: 'var(--sv-on-surface-variant)' }}>
                  Pontualidade
                </div>
                <div className="font-display mt-0.5 text-[16px] font-bold" style={{ color: '#60A5FA' }}>
                  {profileStats.punctualityPct}%{' '}
                  <span className="font-mono-code text-[10px] font-normal">
                    ({profileStats.onTimeSessions}/{profileStats.totalTimedSessions})
                  </span>
                </div>
              </div>
            </div>
          </SquadCard>

          {/* 8 Badges 2-Column Grid */}
          <div className="flex items-center justify-between px-1">
            <span className="font-display text-[13.5px] font-bold">Conquistas & Badges Automáticas</span>
            <StatusPill text={`${unlockedCount}/8`} color="#CBA6F7" />
          </div>

          <div className="grid grid-cols-2 gap-2">
            {badges.map((bs) => {
              const col = bs.badge.accentColor;
              return (
                <div
                  key={bs.badge.id}
                  className="flex flex-col justify-between gap-2 rounded-[16px] p-3"
                  style={{
                    background: bs.unlocked
                      ? `linear-gradient(180deg, ${hexToRgba(col, 0.22)}, var(--sv-surface))`
                      : 'var(--sv-surface)',
                    border: `1px solid ${bs.unlocked ? hexToRgba(col, 0.5) : 'var(--sv-card-border)'}`,
                  }}
                >
                  <div className="flex items-start justify-between">
                    <div
                      className="flex h-9 w-9 items-center justify-center rounded-full text-[18px]"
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
                    <div className="text-[12.5px] font-bold">{bs.badge.title}</div>
                    <div className="mt-0.5 line-clamp-2 text-[10.5px] leading-snug" style={{ color: 'var(--sv-on-surface-variant)' }}>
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
                    <div className="font-mono-code mt-1 truncate text-[9.5px]" style={{ color: 'var(--sv-on-surface-variant)' }}>
                      {bs.progressLabel}
                    </div>
                  </div>
                </div>
              );
            })}
          </div>
        </>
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
          <div className="no-scrollbar flex gap-1.5 overflow-x-auto">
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
