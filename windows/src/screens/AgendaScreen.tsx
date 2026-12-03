import React, { useMemo, useState } from 'react';
import {
  AlertTriangle,
  Calendar,
  Check,
  Clock,
  Headphones,
  HelpCircle,
  Plus,
  X,
} from 'lucide-react';
import { SchedulingEngine } from '../domain/schedulingEngine';
import { useSquadVault } from '../store/useSquadVault';
import {
  EVENT_TYPE_LABELS,
  type EventType,
  type RsvpStatus,
  firstName,
  getMemberSnapshot,
  parseEventType,
  parseRsvpStatus,
  tsToMillis,
} from '../types/models';
import {
  EmptyModuleState,
  FilterChip,
  FormInput,
  GameCoverArtwork,
  PlayerAvatar,
  SquadBottomSheet,
  SquadCard,
  StatusPill,
} from '../components/Common';

type AgendaFilter = 'ALL' | 'COOP' | 'RESERVATION' | 'MINE';

function startOfDayMs(offsetDays: number): number {
  const d = new Date();
  d.setHours(0, 0, 0, 0);
  d.setDate(d.getDate() + offsetDays);
  return d.getTime();
}

function formatDayShort(offsetDays: number): { weekday: string; day: string; month: string } {
  const d = new Date(startOfDayMs(offsetDays));
  const weekdays = ['Dom', 'Seg', 'Ter', 'Qua', 'Qui', 'Sex', 'Sáb'];
  const months = ['jan', 'fev', 'mar', 'abr', 'mai', 'jun', 'jul', 'ago', 'set', 'out', 'nov', 'dez'];
  return {
    weekday: offsetDays === 0 ? 'Hoje' : weekdays[d.getDay()],
    day: String(d.getDate()).padStart(2, '0'),
    month: months[d.getMonth()],
  };
}

function formatTimeRange(startMs: number, durationMin: number): string {
  const s = new Date(startMs);
  const e = new Date(startMs + durationMin * 60_000);
  const fmt = (d: Date) => `${String(d.getHours()).padStart(2, '0')}:${String(d.getMinutes()).padStart(2, '0')}`;
  const hrs = durationMin >= 60 ? `${(durationMin / 60).toFixed(durationMin % 60 === 0 ? 0 : 1)}h` : `${durationMin}m`;
  return `${fmt(s)} - ${fmt(e)} (${hrs})`;
}

function formatCountdown(startMs: number, now: number): string {
  const diff = startMs - now;
  if (diff <= 0) return 'Em andamento / encerrado';
  const totalMin = Math.floor(diff / 60_000);
  const days = Math.floor(totalMin / 1440);
  const hours = Math.floor((totalMin % 1440) / 60);
  const mins = totalMin % 60;
  if (days > 0) return `Em ${days}d ${hours}h`;
  if (hours > 0) return `Começa em ${hours}h ${mins}m`;
  return `Começa em ${mins}m`;
}

export const AgendaScreen: React.FC<{ onCreateFamily: () => void }> = ({ onCreateFamily }) => {
  const { state, actions } = useSquadVault();
  const [filter, setFilter] = useState<AgendaFilter>('ALL');
  const [selectedDayOffset, setSelectedDayOffset] = useState<number | null>(null);
  const [showCreate, setShowCreate] = useState(false);

  const family = state.activeFamily;
  const uid = state.currentUserId;
  const now = Date.now();

  if (!family) {
    return (
      <div className="p-6">
        <EmptyModuleState
          icon={Calendar}
          title="Nenhuma família ativa"
          subtitle="Crie ou entre em uma família para agendar sessões Co-op e reservas de conta."
          ctaLabel="Criar Família"
          onCta={onCreateFamily}
        />
      </div>
    );
  }

  const days = [0, 1, 2, 3, 4, 5, 6].map((offset) => {
    const start = startOfDayMs(offset);
    const end = start + 86_400_000;
    const dayEvents = state.live.scheduledEvents.filter((ev) => {
      const ms = tsToMillis(ev.startAt);
      return ms !== null && ms >= start && ms < end;
    });
    return {
      offset,
      ...formatDayShort(offset),
      coopCount: dayEvents.filter((e) => parseEventType(e.type) === 'COOP_SESSION').length,
      resCount: dayEvents.filter((e) => parseEventType(e.type) === 'SLOT_RESERVATION').length,
    };
  });

  const filteredEvents = useMemo(() => {
    return state.live.scheduledEvents
      .filter((ev) => {
        const type = parseEventType(ev.type);
        if (filter === 'COOP' && type !== 'COOP_SESSION') return false;
        if (filter === 'RESERVATION' && type !== 'SLOT_RESERVATION') return false;
        if (filter === 'MINE' && ev.createdByUid !== uid && parseRsvpStatus(ev.rsvps?.[uid]) !== 'GOING') {
          return false;
        }
        if (selectedDayOffset !== null) {
          const start = startOfDayMs(selectedDayOffset);
          const end = start + 86_400_000;
          const ms = tsToMillis(ev.startAt) ?? 0;
          if (ms < start || ms >= end) return false;
        }
        return true;
      })
      .sort((a, b) => (tsToMillis(a.startAt) ?? 0) - (tsToMillis(b.startAt) ?? 0));
  }, [state.live.scheduledEvents, filter, selectedDayOffset, uid]);

  const groupedByDay = useMemo(() => {
    const groups = new Map<string, typeof filteredEvents>();
    for (const ev of filteredEvents) {
      const ms = tsToMillis(ev.startAt) ?? now;
      const d = new Date(ms);
      const today0 = startOfDayMs(0);
      const diffDays = Math.floor(
        (new Date(d.getFullYear(), d.getMonth(), d.getDate()).getTime() - today0) / 86_400_000,
      );
      const weekdays = ['Dom', 'Seg', 'Ter', 'Qua', 'Qui', 'Sex', 'Sáb'];
      const label = `${diffDays === 0 ? 'Hoje' : weekdays[d.getDay()]} · ${String(d.getDate()).padStart(2, '0')}/${String(d.getMonth() + 1).padStart(2, '0')}`;
      const list = groups.get(label) ?? [];
      list.push(ev);
      groups.set(label, list);
    }
    return [...groups.entries()];
  }, [filteredEvents, now]);

  return (
    <div className="flex flex-col gap-5 p-6 pb-10">
      {/* Top Toolbar */}
      <div className="flex flex-wrap items-center justify-between gap-3">
        <div className="flex flex-wrap items-center gap-1.5">
          {(
            [
              ['ALL', 'Todos'],
              ['COOP', 'Jogatinas Co-op'],
              ['RESERVATION', 'Reservas de Slot'],
              ['MINE', 'Meus Agendamentos'],
            ] as const
          ).map(([id, label]) => (
            <FilterChip key={id} label={label} selected={filter === id} onClick={() => setFilter(id)} />
          ))}
          {selectedDayOffset !== null && (
            <button
              type="button"
              onClick={() => setSelectedDayOffset(null)}
              className="px-2 text-[12px] font-semibold underline"
              style={{ color: 'var(--sv-primary)' }}
            >
              Ver semana toda
            </button>
          )}
        </div>
        <button
          type="button"
          onClick={() => setShowCreate(true)}
          className="inline-flex h-10 shrink-0 items-center gap-1.5 rounded-[12px] px-4 text-[12.5px] font-bold transition-opacity hover:opacity-90"
          style={{ backgroundColor: 'var(--sv-primary)', color: 'var(--sv-on-primary)' }}
        >
          <Plus className="h-4 w-4" />
          Novo Agendamento
        </button>
      </div>

      {/* Desktop 7-Day Interactive Strip */}
      <div className="grid grid-cols-7 gap-2.5">
        {days.map((d) => {
          const sel = selectedDayOffset === d.offset;
          return (
            <button
              key={d.offset}
              type="button"
              onClick={() => setSelectedDayOffset((curr) => (curr === d.offset ? null : d.offset))}
              className="flex flex-col items-center gap-1 rounded-[14px] px-2 py-3 transition-all hover:brightness-110"
              style={{
                backgroundColor: sel ? 'var(--sv-primary-container)' : 'var(--sv-surface)',
                border: `1px solid ${sel ? 'var(--sv-primary)' : 'var(--sv-card-border)'}`,
              }}
            >
              <span
                className="text-[11px] font-semibold"
                style={{ color: sel ? 'var(--sv-primary)' : 'var(--sv-on-surface-variant)' }}
              >
                {d.weekday}
              </span>
              <span className="font-display text-[18px] font-bold leading-none" style={{ color: 'var(--sv-on-surface)' }}>
                {d.day} <span className="text-[11px] font-normal opacity-60">{d.month}</span>
              </span>
              <div className="mt-1 flex min-h-[16px] items-center gap-1.5 font-mono-code text-[10px]">
                {d.coopCount > 0 && (
                  <span className="inline-flex items-center gap-1" style={{ color: 'var(--sv-primary)' }}>
                    <span className="h-1.5 w-1.5 rounded-full" style={{ backgroundColor: 'var(--sv-primary)' }} />
                    {d.coopCount}
                  </span>
                )}
                {d.resCount > 0 && (
                  <span className="inline-flex items-center gap-1" style={{ color: 'var(--sv-status-in-use)' }}>
                    <span className="h-1.5 w-1.5 rounded-full" style={{ backgroundColor: 'var(--sv-status-in-use)' }} />
                    {d.resCount}
                  </span>
                )}
              </div>
            </button>
          );
        })}
      </div>

      {/* Events in 2-Column Responsive Grid */}
      {groupedByDay.length === 0 ? (
        <EmptyModuleState
          icon={Calendar}
          title="Agenda livre neste período"
          subtitle="Marque uma jogatina Co-op com RSVP ou reserve um horário em uma conta disputada."
          ctaLabel="Agendar Agora"
          onCta={() => setShowCreate(true)}
        />
      ) : (
        groupedByDay.map(([dayLabel, evs]) => (
          <section key={dayLabel} className="flex flex-col gap-3">
            <div className="font-display px-1 text-[14px] font-bold" style={{ color: 'var(--sv-primary)' }}>
              {dayLabel}
            </div>
            <div className="grid grid-cols-1 gap-3.5 lg:grid-cols-2">
              {evs.map((ev) => {
                const type = parseEventType(ev.type);
                const isCoop = type === 'COOP_SESSION';
                const startMs = tsToMillis(ev.startAt) ?? now;
                const acc = state.live.accounts.find((a) => a.id === ev.accountId);
                const game = state.live.games.find((g) => g.id === ev.gameId);
                const summary = SchedulingEngine.summarizeRsvps(ev);
                const myRsvp = parseRsvpStatus(ev.rsvps?.[uid]);
                const creator = getMemberSnapshot(family, ev.createdByUid);
                const totalSeats = game
                  ? game.copies.reduce((s, c) => s + Math.max(1, c.seats), 0)
                  : acc
                    ? Math.max(1, acc.maxOnlineSlots)
                    : 0;
                const overbooked = isCoop && totalSeats > 0 && summary.goingCount > totalSeats;
                const goingUids = Object.entries(ev.rsvps ?? {})
                  .filter(([, v]) => String(v).toUpperCase() === 'GOING')
                  .map(([k]) => k);

                return (
                  <SquadCard
                    key={ev.id}
                    highlightBorder={
                      isCoop
                        ? 'color-mix(in srgb, var(--sv-primary) 35%, transparent)'
                        : 'color-mix(in srgb, var(--sv-status-in-use) 35%, transparent)'
                    }
                    className="flex flex-col justify-between gap-3"
                  >
                    <div className="flex flex-col gap-2.5">
                      <div className="flex items-center justify-between gap-2">
                        <StatusPill
                          text={EVENT_TYPE_LABELS[type]}
                          color={isCoop ? '#CBA6F7' : '#FBBF24'}
                        />
                        <span className="font-mono-code text-[10.5px]" style={{ color: 'var(--sv-on-surface-variant)' }}>
                          {formatCountdown(startMs, now)}
                        </span>
                      </div>

                      <div className="flex gap-3">
                        <GameCoverArtwork
                          title={game?.title ?? ev.title}
                          coverUrl={game?.coverUrl}
                          className="h-16 w-16 shrink-0 rounded-[12px]"
                          watermarkSize={30}
                        />
                        <div className="min-w-0 flex-1">
                          <div className="font-display text-[15px] font-bold leading-snug" style={{ color: 'var(--sv-on-surface)' }}>
                            {ev.title}
                          </div>
                          <div className="mt-0.5 flex items-center gap-1 font-mono-code text-[11px]" style={{ color: 'var(--sv-on-surface-variant)' }}>
                            <Clock className="h-3.5 w-3.5" />
                            {formatTimeRange(startMs, ev.durationMinutes)}
                          </div>
                          <div className="mt-1.5 flex flex-wrap gap-1.5">
                            {acc && (
                              <span
                                className="rounded px-2 py-0.5 text-[10.5px] font-semibold"
                                style={{ backgroundColor: 'var(--sv-secondary-container)', color: 'var(--sv-secondary)' }}
                              >
                                {acc.name}
                              </span>
                            )}
                            {game && (
                              <span
                                className="rounded px-2 py-0.5 text-[10.5px] font-semibold"
                                style={{ backgroundColor: 'var(--sv-primary-container)', color: 'var(--sv-primary)' }}
                              >
                                {game.title}
                              </span>
                            )}
                            {ev.voiceChannel && (
                              <span
                                className="inline-flex items-center gap-1 rounded px-2 py-0.5 text-[10.5px]"
                                style={{ backgroundColor: 'var(--sv-subtle-surface)', color: 'var(--sv-on-surface-variant)' }}
                              >
                                <Headphones className="h-3 w-3" />
                                {ev.voiceChannel}
                              </span>
                            )}
                          </div>
                        </div>
                      </div>

                      {overbooked && (
                        <div
                          className="flex items-center gap-2 rounded-[10px] px-3 py-2 text-[11.5px]"
                          style={{
                            backgroundColor: 'var(--sv-warning-banner)',
                            border: '1px solid color-mix(in srgb, var(--sv-status-in-use) 45%, transparent)',
                            color: 'var(--sv-status-in-use)',
                          }}
                        >
                          <AlertTriangle className="h-4 w-4 shrink-0" />
                          <span>
                            Atenção: {summary.goingCount} confirmados, mas a família tem {totalSeats} acesso(s)
                            simultâneo(s).
                          </span>
                        </div>
                      )}
                    </div>

                    {isCoop ? (
                      <div className="flex flex-col gap-2">
                        <div className="grid grid-cols-3 gap-2">
                          {(
                            [
                              ['GOING', 'Vou', '#34D399', Check],
                              ['MAYBE', 'Talvez', '#FBBF24', HelpCircle],
                              ['DECLINED', 'Não vou', '#FB7185', X],
                            ] as const
                          ).map(([rsvp, label, col, Icon]) => {
                            const active = myRsvp === rsvp;
                            return (
                              <button
                                key={rsvp}
                                type="button"
                                onClick={() => actions.setEventRsvp(ev, rsvp as RsvpStatus)}
                                className="flex items-center justify-center gap-1 rounded-[10px] py-2 text-[12px] font-semibold transition-colors hover:brightness-110"
                                style={{
                                  backgroundColor: active ? `${col}26` : 'var(--sv-bg)',
                                  border: `1px solid ${active ? col : 'var(--sv-card-border)'}`,
                                  color: active ? col : 'var(--sv-on-surface-variant)',
                                }}
                              >
                                <Icon className="h-3.5 w-3.5" />
                                {label}
                              </button>
                            );
                          })}
                        </div>

                        <div className="flex items-center justify-between gap-2">
                          <div className="flex min-w-0 items-center gap-1.5">
                            <span className="text-[11px]" style={{ color: 'var(--sv-on-surface-variant)' }}>
                              Vão:
                            </span>
                            <div className="flex -space-x-1">
                              {goingUids.slice(0, 5).map((gUid) => {
                                const m = getMemberSnapshot(family, gUid);
                                return <PlayerAvatar key={gUid} name={m.name} colorHex={m.avatarColorHex} size={22} />;
                              })}
                            </div>
                            <span className="truncate text-[11px]" style={{ color: 'var(--sv-on-surface-variant)' }}>
                              {goingUids.length > 0
                                ? goingUids.map((gUid) => firstName(getMemberSnapshot(family, gUid).name)).join(', ')
                                : 'Ninguém ainda'}
                            </span>
                          </div>
                          <StatusPill
                            text={`${summary.goingCount}/${game?.maxCoopPlayers || 4} vagas`}
                            color="#CBA6F7"
                          />
                        </div>
                      </div>
                    ) : (
                      <div
                        className="flex items-center gap-2 rounded-[10px] px-3 py-2"
                        style={{ backgroundColor: 'var(--sv-bg)' }}
                      >
                        <PlayerAvatar name={creator.name} colorHex={creator.avatarColorHex} size={24} />
                        <span className="text-[12px]" style={{ color: 'var(--sv-on-surface-variant)' }}>
                          Reservado por <strong style={{ color: 'var(--sv-on-surface)' }}>{firstName(creator.name)}</strong>
                        </span>
                      </div>
                    )}
                  </SquadCard>
                );
              })}
            </div>
          </section>
        ))
      )}

      {showCreate && <CreateEventSheet onDismiss={() => setShowCreate(false)} />}
    </div>
  );
};

const CreateEventSheet: React.FC<{ onDismiss: () => void }> = ({ onDismiss }) => {
  const { state, actions } = useSquadVault();
  const [type, setType] = useState<EventType>('COOP_SESSION');
  const [title, setTitle] = useState('');
  const [offsetHours, setOffsetHours] = useState(2);
  const [durationMin, setDurationMin] = useState(90);
  const [accountId, setAccountId] = useState<string | null>(null);
  const [gameId, setGameId] = useState<string | null>(null);
  const [voiceChannel, setVoiceChannel] = useState('');
  const [saving, setSaving] = useState(false);

  const startMillis = useMemo(() => Date.now() + offsetHours * 3600_000, [offsetHours]);
  const overlaps = useMemo(() => {
    if (type !== 'SLOT_RESERVATION') return [];
    return SchedulingEngine.findOverlappingReservations(
      state.live.scheduledEvents,
      accountId,
      startMillis,
      durationMin,
    );
  }, [type, state.live.scheduledEvents, accountId, startMillis, durationMin]);

  const handleSave = async () => {
    if (!title.trim() || overlaps.length > 0) return;
    setSaving(true);
    try {
      await actions.createScheduledEvent(
        type,
        title.trim(),
        accountId,
        gameId,
        startMillis,
        durationMin,
        voiceChannel.trim() || null,
      );
      onDismiss();
    } finally {
      setSaving(false);
    }
  };

  return (
    <SquadBottomSheet
      title="Novo Agendamento"
      subtitle="Convide o squad ou reserve uma conta"
      icon={Calendar}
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
            disabled={!title.trim() || overlaps.length > 0 || saving}
            onClick={handleSave}
            className="rounded-[12px] px-5 py-2 text-[12.5px] font-bold disabled:opacity-50"
            style={{ backgroundColor: 'var(--sv-primary)', color: 'var(--sv-on-primary)' }}
          >
            Agendar
          </button>
        </>
      }
    >
      <div className="flex flex-col gap-3.5">
        <div className="flex gap-2">
          <FilterChip
            label="Jogatina Co-op"
            selected={type === 'COOP_SESSION'}
            onClick={() => setType('COOP_SESSION')}
          />
          <FilterChip
            label="Reserva de Slot"
            selected={type === 'SLOT_RESERVATION'}
            onClick={() => setType('SLOT_RESERVATION')}
          />
        </div>

        <FormInput
          label="Título da sessão"
          value={title}
          onChange={setTitle}
          placeholder="Ex: Helldivers 2 — Operação Super Terra"
          maxLength={100}
        />

        <div className="grid grid-cols-1 gap-3 sm:grid-cols-2">
          <div>
            <div className="mb-1.5 text-[11.5px] font-semibold" style={{ color: 'var(--sv-on-surface-variant)' }}>
              Início em:
            </div>
            <div className="flex flex-wrap gap-1.5">
              {[
                { label: '+1h', h: 1 },
                { label: '+2h', h: 2 },
                { label: '+4h', h: 4 },
                { label: 'Amanhã', h: 24 },
                { label: '+2 dias', h: 48 },
              ].map((o) => (
                <FilterChip key={o.label} label={o.label} selected={offsetHours === o.h} onClick={() => setOffsetHours(o.h)} />
              ))}
            </div>
          </div>

          <div>
            <div className="mb-1.5 text-[11.5px] font-semibold" style={{ color: 'var(--sv-on-surface-variant)' }}>
              Duração:
            </div>
            <div className="flex flex-wrap gap-1.5">
              {[
                { label: '1h', m: 60 },
                { label: '1h30', m: 90 },
                { label: '2h', m: 120 },
                { label: '3h', m: 180 },
              ].map((d) => (
                <FilterChip key={d.label} label={d.label} selected={durationMin === d.m} onClick={() => setDurationMin(d.m)} />
              ))}
            </div>
          </div>
        </div>

        {state.live.accounts.length > 0 && (
          <div>
            <div className="mb-1.5 text-[11.5px] font-semibold" style={{ color: 'var(--sv-on-surface-variant)' }}>
              Conta vinculada (opcional):
            </div>
            <div className="flex flex-wrap gap-1.5">
              {state.live.accounts.map((acc) => (
                <FilterChip
                  key={acc.id}
                  label={acc.name}
                  selected={accountId === acc.id}
                  onClick={() => setAccountId((c) => (c === acc.id ? null : acc.id))}
                />
              ))}
            </div>
          </div>
        )}

        {state.live.games.length > 0 && (
          <div>
            <div className="mb-1.5 text-[11.5px] font-semibold" style={{ color: 'var(--sv-on-surface-variant)' }}>
              Jogo do catálogo (opcional):
            </div>
            <div className="flex flex-wrap gap-1.5">
              {state.live.games.slice(0, 12).map((g) => (
                <FilterChip
                  key={g.id}
                  label={g.title}
                  selected={gameId === g.id}
                  onClick={() => {
                    setGameId((c) => (c === g.id ? null : g.id));
                    if (!title.trim()) setTitle(`Jogatina de ${g.title}`);
                  }}
                />
              ))}
            </div>
          </div>
        )}

        <FormInput
          label="Canal de voz (opcional)"
          value={voiceChannel}
          onChange={setVoiceChannel}
          placeholder="Ex: Discord #jogatina"
          maxLength={80}
        />

        {overlaps.length > 0 && (
          <div
            className="rounded-[12px] p-2.5 text-[12px] font-semibold"
            style={{ backgroundColor: 'var(--sv-error-container)', color: 'var(--sv-on-error-container)' }}
          >
            Conflito: já existe reserva para esta conta nesse horário!
          </div>
        )}
      </div>
    </SquadBottomSheet>
  );
};
