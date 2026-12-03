import React, { useEffect, useMemo, useState } from 'react';
import {
  AlertTriangle,
  Bookmark,
  CheckCircle2,
  Clock,
  CloudDownload,
  Dices,
  Gamepad2,
  ListPlus,
  Loader2,
  MinusCircle,
  Plane,
  Play,
  Plus,
  RefreshCw,
  Star,
  Trash2,
  Trophy,
  Users,
} from 'lucide-react';
import { ConcurrencyEngine } from '../domain/concurrencyEngine';
import { gameInsightsClient, type SteamOwnedGameDto } from '../services/remoteClients';
import { useSquadVault } from '../store/useSquadVault';
import {
  ACCOUNT_RULE_PROFILES,
  GAME_STATUS_LABELS,
  type CatalogGame,
  type GameProgress,
  type GameStatus,
  firstName,
  getMemberRole,
  getMemberSnapshot,
  normalizeGameKey,
  parseAccountRuleProfile,
  parseGameStatus,
} from '../types/models';
import {
  ConfirmDialog,
  EmptyModuleState,
  FilterChip,
  FormInput,
  GameCoverArtwork,
  PlatformIcon,
  PlayerAvatar,
  SquadBottomSheet,
  SquadSearchBar,
  StatusPill,
  SwitchControl,
} from '../components/Common';
import { GameDatabaseSearchSection } from '../components/GameDatabaseSearchSection';
import { GameInsightsSection } from '../components/GameInsightsSection';
import { pickCoverPalette } from '../theme/themes';

export const CatalogScreen: React.FC<{ onCreateFamily: () => void }> = ({ onCreateFamily }) => {
  const { state, actions } = useSquadVault();
  const [search, setSearch] = useState('');
  const [onlyFree, setOnlyFree] = useState(false);
  const [onlyCoop, setOnlyCoop] = useState(false);
  const [statusFilter, setStatusFilter] = useState<'ALL' | GameStatus>('ALL');

  const [selectedGame, setSelectedGame] = useState<CatalogGame | null>(null);
  const [confirmDeleteGame, setConfirmDeleteGame] = useState<CatalogGame | null>(null);
  const [showAddGame, setShowAddGame] = useState(false);
  const [showRoulette, setShowRoulette] = useState(false);
  const [showSteamImport, setShowSteamImport] = useState(false);

  const family = state.activeFamily;
  const uid = state.currentUserId;

  if (!family) {
    return (
      <div className="p-6">
        <EmptyModuleState
          icon={Gamepad2}
          title="Nenhuma família ativa"
          subtitle="Crie ou entre em uma família para montar o catálogo unificado de jogos."
          ctaLabel="Criar Família"
          onCta={onCreateFamily}
        />
      </div>
    );
  }

  const progressByKey = useMemo(
    () => new Map(state.globalGameProgress.map((p) => [p.gameKey, p])),
    [state.globalGameProgress],
  );

  const filteredGames = useMemo(() => {
    return state.live.games
      .filter((g) => {
        if (onlyCoop && !g.coop) return false;
        if (statusFilter !== 'ALL') {
          const st = parseGameStatus(progressByKey.get(g.gameKey)?.status);
          if (st !== statusFilter) return false;
        }
        if (onlyFree) {
          const [free] = ConcurrencyEngine.evaluateGameCopyAvailability(
            g,
            state.live.accounts,
            state.live.activeSessions,
          );
          if (free <= 0) return false;
        }
        if (search.trim()) {
          const q = search.trim().toLowerCase();
          if (
            !g.title.toLowerCase().includes(q) &&
            !g.genres.some((gen) => gen.toLowerCase().includes(q))
          ) {
            return false;
          }
        }
        return true;
      })
      .sort((a, b) => {
        const aPlaying = parseGameStatus(progressByKey.get(a.gameKey)?.status) === 'JOGANDO' ? 0 : 1;
        const bPlaying = parseGameStatus(progressByKey.get(b.gameKey)?.status) === 'JOGANDO' ? 0 : 1;
        if (aPlaying !== bPlaying) return aPlaying - bPlaying;
        return a.title.localeCompare(b.title);
      });
  }, [state.live.games, state.live.accounts, state.live.activeSessions, onlyCoop, onlyFree, statusFilter, progressByKey, search]);

  const isAdmin = getMemberRole(family, uid) === 'ADMIN';

  return (
    <div className="flex flex-col gap-4 p-6 pb-10">
      {/* Desktop Unified Toolbar */}
      <div className="flex flex-wrap items-center justify-between gap-3">
        <div className="flex min-w-0 flex-1 flex-wrap items-center gap-2">
          <SquadSearchBar
            value={search}
            onChange={setSearch}
            placeholder={`Buscar entre ${state.live.games.length} jogos...`}
            className="w-full sm:w-[290px]"
          />
          <FilterChip
            label="Livres agora"
            selected={onlyFree}
            accentColor="#34D399"
            icon={<CheckCircle2 className="h-3.5 w-3.5" />}
            onClick={() => setOnlyFree((v) => !v)}
          />
          <FilterChip
            label="Co-op"
            selected={onlyCoop}
            icon={<Users className="h-3.5 w-3.5" />}
            onClick={() => setOnlyCoop((v) => !v)}
          />
        </div>

        <div className="flex flex-wrap items-center gap-2">
          <button
            type="button"
            disabled={state.live.games.length === 0}
            onClick={() => setShowRoulette(true)}
            className="inline-flex h-10 items-center gap-1.5 rounded-[12px] px-3.5 text-[12px] font-semibold transition-colors hover:brightness-110 disabled:opacity-45"
            style={{
              backgroundColor: 'var(--sv-surface)',
              border: '1px solid var(--sv-card-border)',
              color: 'var(--sv-on-surface)',
            }}
          >
            <Dices className="h-4 w-4" style={{ color: 'var(--sv-primary)' }} />
            Roleta
          </button>

          <button
            type="button"
            onClick={() => setShowSteamImport(true)}
            className="inline-flex h-10 items-center gap-1.5 rounded-[12px] px-3.5 text-[12px] font-bold transition-colors hover:brightness-110"
            style={{
              backgroundColor: 'rgba(102, 192, 244, 0.16)',
              border: '1px solid rgba(102, 192, 244, 0.5)',
              color: '#66C0F4',
            }}
          >
            {state.isSyncingSteam ? (
              <Loader2 className="h-4 w-4 animate-spin" />
            ) : (
              <CloudDownload className="h-4 w-4" />
            )}
            Importar Steam
          </button>

          <button
            type="button"
            onClick={() => setShowAddGame(true)}
            className="inline-flex h-10 items-center gap-1.5 rounded-[12px] px-4 text-[12.5px] font-bold transition-opacity hover:opacity-90"
            style={{ backgroundColor: 'var(--sv-primary)', color: 'var(--sv-on-primary)' }}
          >
            <Plus className="h-4 w-4" />
            Adicionar Jogo
          </button>
        </div>
      </div>

      {/* Personal Status Filter Bar */}
      <div className="flex flex-wrap items-center justify-between gap-2">
        <div className="flex flex-wrap items-center gap-1.5">
          {(
            [
              ['ALL', 'Todos os Status'],
              ['JOGANDO', 'Jogando'],
              ['ZERADO', 'Zerados'],
              ['PLATINADO', 'Platinados'],
              ['BACKLOG', 'Backlog'],
            ] as const
          ).map(([st, label]) => (
            <FilterChip
              key={st}
              label={label}
              selected={statusFilter === st}
              onClick={() => setStatusFilter(st)}
            />
          ))}
        </div>
        <span className="font-mono-code text-[11px]" style={{ color: 'var(--sv-on-surface-variant)' }}>
          Exibindo {filteredGames.length} de {state.live.games.length} jogo(s)
        </span>
      </div>

      {/* Responsive Desktop Game Cover Grid (2 -> 3 -> 4 columns) */}
      {filteredGames.length === 0 ? (
        <EmptyModuleState
          icon={Gamepad2}
          title={state.live.games.length === 0 ? 'Catálogo vazio' : 'Nenhum jogo encontrado'}
          subtitle={
            state.live.games.length === 0
              ? 'Adicione jogos manualmente ou importe sua biblioteca inteira da Steam em 1 clique.'
              : 'Ajuste a busca ou os filtros acima.'
          }
          ctaLabel="Adicionar Jogo"
          onCta={() => setShowAddGame(true)}
          extra={
            state.live.games.length === 0 ? (
              <button
                type="button"
                onClick={() => setShowSteamImport(true)}
                className="flex h-10 w-full items-center justify-center gap-2 rounded-[12px] text-[12.5px] font-semibold"
                style={{
                  border: '1px solid rgba(102, 192, 244, 0.55)',
                  color: '#66C0F4',
                }}
              >
                <CloudDownload className="h-4 w-4" />
                Importar Biblioteca da Steam
              </button>
            ) : undefined
          }
        />
      ) : (
        <div className="grid grid-cols-2 gap-3.5 lg:grid-cols-3 2xl:grid-cols-4">
          {filteredGames.map((game) => {
            const [freeSeats, totalSeats] = ConcurrencyEngine.evaluateGameCopyAvailability(
              game,
              state.live.accounts,
              state.live.activeSessions,
            );
            const linkedAccounts = game.copies
              .map((c) => state.live.accounts.find((a) => a.id === c.accountId))
              .filter((a): a is NonNullable<typeof a> => Boolean(a));
            const hasOfflineBypass = linkedAccounts.some((a) => a.allowOfflineBypass);
            const prog = progressByKey.get(game.gameKey);
            const status = prog ? parseGameStatus(prog.status) : 'BACKLOG';
            const palette = pickCoverPalette(game.title);

            const availLabel =
              totalSeats === 0
                ? 'Sem cópia'
                : freeSeats > 0
                  ? 'Livre agora'
                  : hasOfflineBypass
                    ? 'Fila · Offline OK'
                    : 'Com fila';
            const availColor =
              totalSeats === 0 ? '#94A3B8' : freeSeats > 0 ? '#34D399' : hasOfflineBypass ? '#38BDF8' : '#FBBF24';

            const statusColor =
              status === 'PLATINADO'
                ? '#F2C94C'
                : status === 'ZERADO'
                  ? '#34D399'
                  : status === 'JOGANDO'
                    ? '#CBA6F7'
                    : '#94A3B8';

            const ownerUids = Array.from(new Set(linkedAccounts.map((a) => a.ownerId))).slice(0, 3);
            const canDelete = isAdmin || game.createdByUid === uid;
            const isPlaying = status === 'JOGANDO';

            return (
              <div
                key={game.id}
                onClick={() => setSelectedGame(game)}
                className="group flex cursor-pointer flex-col overflow-hidden rounded-[18px] transition-all hover:-translate-y-0.5 hover:shadow-xl"
                style={{
                  backgroundColor: 'var(--sv-surface)',
                  border: `1px solid ${
                    isPlaying
                      ? 'color-mix(in srgb, var(--sv-primary) 58%, transparent)'
                      : 'var(--sv-card-border)'
                  }`,
                }}
              >
                {/* 144px Cover Artwork */}
                <GameCoverArtwork
                  title={game.title}
                  coverUrl={game.coverUrl}
                  showBottomScrim
                  watermarkSize={60}
                  className="h-[144px] w-full shrink-0"
                >
                  <div className="flex h-full flex-col justify-between p-3">
                    <div className="flex items-start justify-between gap-1.5">
                      <span
                        className="inline-flex items-center gap-1 rounded-[8px] px-2 py-0.5 text-[10px] font-semibold backdrop-blur-sm"
                        style={{ backgroundColor: 'rgba(0,0,0,0.62)', color: availColor }}
                      >
                        ● {availLabel}
                      </span>
                      <div className="flex items-center gap-1">
                        {status !== 'BACKLOG' && (
                          <span
                            className="inline-flex items-center gap-1 rounded-[8px] px-2 py-0.5 text-[10px] font-semibold backdrop-blur-sm"
                            style={{
                              backgroundColor: 'rgba(0,0,0,0.62)',
                              border: `1px solid ${statusColor}66`,
                              color: statusColor,
                            }}
                          >
                            {GAME_STATUS_LABELS[status]}
                          </span>
                        )}
                        {canDelete && (
                          <button
                            type="button"
                            title="Excluir jogo do catálogo"
                            onClick={(e) => {
                              e.stopPropagation();
                              setConfirmDeleteGame(game);
                            }}
                            className="flex h-6 w-6 items-center justify-center rounded-[7px] opacity-0 backdrop-blur-sm transition-opacity group-hover:opacity-100 hover:brightness-125"
                            style={{
                              backgroundColor: 'rgba(0,0,0,0.68)',
                              color: '#FB7185',
                            }}
                          >
                            <Trash2 className="h-3.5 w-3.5" />
                          </button>
                        )}
                      </div>
                    </div>

                    <div>
                      <div className="font-display line-clamp-1 text-[15.5px] font-bold text-white">
                        {game.title}
                      </div>
                      <div className="truncate text-[10.5px] font-medium" style={{ color: palette.accent }}>
                        {[...game.genres.slice(0, 2), String(game.releaseYear)].join(' · ')}
                      </div>
                    </div>
                  </div>
                </GameCoverArtwork>

                {/* Lower Details */}
                <div className="flex flex-1 flex-col justify-between gap-2 p-3">
                  <div className="flex flex-col gap-1.5">
                    {game.coop && (
                      <div className="text-[11px]" style={{ color: 'var(--sv-on-surface-variant)' }}>
                        Co-op até {game.maxCoopPlayers}p
                        {prog?.wantCoop && (
                          <span className="font-semibold" style={{ color: 'var(--sv-primary)' }}>
                            {' '}
                            · Quer jogar
                          </span>
                        )}
                      </div>
                    )}

                    {linkedAccounts.length > 0 && (
                      <div className="flex flex-wrap gap-1">
                        {linkedAccounts.slice(0, 2).map((acc) => {
                          const avail = ConcurrencyEngine.evaluateAccount(
                            acc,
                            state.live.activeSessions,
                            state.live.queueEntries,
                            uid,
                          );
                          const pMeta = ACCOUNT_RULE_PROFILES[parseAccountRuleProfile(acc.ruleProfile)];
                          return (
                            <span
                              key={acc.id}
                              className="inline-flex max-w-full items-center gap-1 rounded-[7px] px-2 py-0.5 text-[10.5px] font-semibold"
                              style={{
                                backgroundColor: 'var(--sv-subtle-surface)',
                                color: 'var(--sv-on-surface)',
                              }}
                            >
                              <PlatformIcon profile={acc.ruleProfile} size={11} color={pMeta.accentColor} />
                              <span className="truncate">{acc.name}</span>
                              <span
                                className="h-1.5 w-1.5 shrink-0 rounded-full"
                                style={{ backgroundColor: avail.canCheckInOnline ? '#34D399' : '#FBBF24' }}
                              />
                            </span>
                          );
                        })}
                        {linkedAccounts.length > 2 && (
                          <span className="font-mono-code text-[10px] self-center" style={{ color: 'var(--sv-on-surface-variant)' }}>
                            +{linkedAccounts.length - 2}
                          </span>
                        )}
                      </div>
                    )}
                  </div>

                  <div className="flex items-center justify-between pt-1">
                    <div className="flex items-center gap-2 font-mono-code text-[11px]" style={{ color: 'var(--sv-on-surface-variant)' }}>
                      {prog && prog.rating > 0 && (
                        <span className="font-bold" style={{ color: '#F2C94C' }}>
                          ★ {prog.rating}.0
                        </span>
                      )}
                      {game.estimatedHours > 0 && (
                        <span className="inline-flex items-center gap-1">
                          <Clock className="h-3 w-3" />~{game.estimatedHours}h
                        </span>
                      )}
                    </div>
                    <div className="flex -space-x-1">
                      {ownerUids.map((oUid) => {
                        const m = getMemberSnapshot(family, oUid);
                        return <PlayerAvatar key={oUid} name={m.name} colorHex={m.avatarColorHex} size={22} />;
                      })}
                    </div>
                  </div>
                </div>
              </div>
            );
          })}
        </div>
      )}

      {selectedGame && (
        <GameDetailBottomSheet
          game={selectedGame}
          existingProgress={progressByKey.get(selectedGame.gameKey) ?? null}
          canDelete={isAdmin || selectedGame.createdByUid === uid}
          onRequestDelete={() => {
            const target = selectedGame;
            setSelectedGame(null);
            setConfirmDeleteGame(target);
          }}
          onDismiss={() => setSelectedGame(null)}
        />
      )}
      {confirmDeleteGame && (
        <ConfirmDialog
          title="Excluir jogo do catálogo?"
          message={`Tem certeza que deseja remover "${confirmDeleteGame.title}" do catálogo da família? Seu progresso pessoal salvo na conta continuará preservado.`}
          confirmLabel="Excluir Jogo"
          onConfirm={() => actions.deleteCatalogGame(confirmDeleteGame)}
          onDismiss={() => setConfirmDeleteGame(null)}
        />
      )}
      {showAddGame && <AddCatalogGameSheet onDismiss={() => setShowAddGame(false)} />}
      {showRoulette && <BacklogRouletteSheet onDismiss={() => setShowRoulette(false)} />}
      {showSteamImport && <SteamLibraryImportSheet onDismiss={() => setShowSteamImport(false)} />}
    </div>
  );
};

const GameDetailBottomSheet: React.FC<{
  game: CatalogGame;
  existingProgress: GameProgress | null;
  canDelete: boolean;
  onRequestDelete: () => void;
  onDismiss: () => void;
}> = ({ game, existingProgress, canDelete, onRequestDelete, onDismiss }) => {
  const { state, actions } = useSquadVault();
  const [status, setStatus] = useState<GameStatus>(parseGameStatus(existingProgress?.status));
  const [rating, setRating] = useState<number>(existingProgress?.rating ?? 0);
  const [wantCoop, setWantCoop] = useState<boolean>(existingProgress?.wantCoop ?? false);
  const [review, setReview] = useState<string>(existingProgress?.review ?? '');
  const [saving, setSaving] = useState(false);

  const family = state.activeFamily!;
  const uid = state.currentUserId;
  const me = getMemberSnapshot(family, uid);
  const linked = game.copies
    .map((copy) => ({ copy, acc: state.live.accounts.find((a) => a.id === copy.accountId) }))
    .filter((x): x is { copy: CatalogGame['copies'][number]; acc: NonNullable<typeof x.acc> } => Boolean(x.acc));

  const primaryPlatform = linked[0]?.copy.platform ?? game.copies[0]?.platform ?? null;

  const handleSaveProgress = async () => {
    setSaving(true);
    try {
      await actions.saveGameProgress(game.title, status, rating, review.trim() || null, wantCoop, existingProgress);
      onDismiss();
    } finally {
      setSaving(false);
    }
  };

  return (
    <SquadBottomSheet
      title={game.title}
      subtitle={[...game.genres.slice(0, 3), String(game.releaseYear)].join(' · ')}
      size="xl"
      onDismiss={onDismiss}
    >
      {/* Wide 2-Column Desktop Game Detail Layout */}
      <div className="grid grid-cols-1 gap-5 lg:grid-cols-12">
        {/* Left Column: Cover + Where to Play + Game Insights */}
        <div className="flex flex-col gap-4 lg:col-span-7">
          <GameCoverArtwork title={game.title} coverUrl={game.coverUrl} showBottomScrim className="h-[180px] w-full rounded-[16px]">
            <div className="flex h-full flex-col justify-between p-4">
              <div className="flex justify-between">
                {game.coop && <StatusPill text={`Co-op até ${game.maxCoopPlayers}p`} color="#CBA6F7" />}
              </div>
              <div>
                <div className="font-display text-[20px] font-bold text-white">{game.title}</div>
                <div className="text-[12px] text-white/80">
                  {game.genres.join(' · ')} {game.estimatedHours > 0 ? `· ~${game.estimatedHours}h` : ''}
                </div>
              </div>
            </div>
          </GameCoverArtwork>

          {linked.length > 0 && (
            <div className="flex flex-col gap-2">
              <div className="font-mono-code text-[10.5px] font-bold tracking-wider" style={{ color: 'var(--sv-on-surface-variant)' }}>
                ONDE JOGAR AGORA
              </div>
              <div className="grid grid-cols-1 gap-2.5 sm:grid-cols-2">
                {linked.map(({ copy, acc }) => {
                  const avail = ConcurrencyEngine.evaluateAccount(
                    acc,
                    state.live.activeSessions,
                    state.live.queueEntries,
                    uid,
                  );
                  const owner = getMemberSnapshot(family, acc.ownerId);
                  const myQueueIdx = avail.waitingQueue.findIndex((q) => q.userId === uid);
                  const myQueueEntry = myQueueIdx >= 0 ? avail.waitingQueue[myQueueIdx] : null;
                  const activeNames = avail.activeOnlineSessions
                    .map((s) => firstName(getMemberSnapshot(family, s.userId).name))
                    .join(', ');

                  return (
                    <div
                      key={`${acc.id}_${copy.platform}`}
                      className="flex flex-col justify-between gap-2.5 rounded-[14px] p-3"
                      style={{ backgroundColor: 'var(--sv-bg)', border: '1px solid var(--sv-card-border)' }}
                    >
                      <div className="flex items-center justify-between gap-2">
                        <div className="flex min-w-0 items-center gap-2">
                          <PlayerAvatar name={owner.name} colorHex={owner.avatarColorHex} size={30} />
                          <div className="min-w-0">
                            <div className="truncate text-[12.5px] font-bold">{acc.name}</div>
                            <div className="text-[10.5px]" style={{ color: 'var(--sv-on-surface-variant)' }}>
                              {copy.seats} cópia(s) · {copy.platform}
                            </div>
                          </div>
                        </div>
                        <StatusPill
                          text={avail.canCheckInOnline ? '● Livre' : '● Ocupado'}
                          color={avail.canCheckInOnline ? '#34D399' : '#FBBF24'}
                        />
                      </div>

                      {activeNames && (
                        <div className="text-[11px]" style={{ color: 'var(--sv-on-surface-variant)' }}>
                          Em uso por: <strong style={{ color: 'var(--sv-on-surface)' }}>{activeNames}</strong>
                        </div>
                      )}

                      {avail.canCheckInOnline ? (
                        <button
                          type="button"
                          onClick={() => actions.checkInAccount(acc, game.id, game.title, 60, false)}
                          className="flex h-9 w-full items-center justify-center gap-1.5 rounded-[10px] text-[12px] font-bold"
                          style={{ backgroundColor: 'var(--sv-primary)', color: 'var(--sv-on-primary)' }}
                        >
                          <Play className="h-3.5 w-3.5 fill-current" />
                          Usar Agora (1h)
                        </button>
                      ) : myQueueEntry ? (
                        <div className="flex items-center justify-between text-[11.5px]">
                          <span style={{ color: 'var(--sv-status-in-use)' }}>
                            #{myQueueIdx + 1} na fila
                          </span>
                          <button
                            type="button"
                            onClick={() => actions.cancelQueue(myQueueEntry.id)}
                            className="font-semibold"
                            style={{ color: 'var(--sv-status-urgent)' }}
                          >
                            Sair da Fila
                          </button>
                        </div>
                      ) : (
                        <div className="flex gap-1.5">
                          <button
                            type="button"
                            onClick={() => actions.joinQueue(acc, game.id)}
                            className="flex h-9 flex-1 items-center justify-center gap-1 rounded-[10px] text-[11.5px] font-bold"
                            style={{
                              backgroundColor: 'var(--sv-warning-banner)',
                              border: '1px solid color-mix(in srgb, var(--sv-status-in-use) 50%, transparent)',
                              color: 'var(--sv-status-in-use)',
                            }}
                          >
                            <ListPlus className="h-3.5 w-3.5" />
                            Fila ({avail.waitingQueue.length})
                          </button>
                          {avail.canCheckInOffline && (
                            <button
                              type="button"
                              onClick={() => actions.checkInAccount(acc, game.id, game.title, 60, true)}
                              className="flex h-9 items-center justify-center gap-1 rounded-[10px] px-2.5 text-[11.5px] font-semibold"
                              style={{ border: '1px solid var(--sv-outline)' }}
                            >
                              <Plane className="h-3.5 w-3.5" />
                              Offline
                            </button>
                          )}
                        </div>
                      )}
                    </div>
                  );
                })}
              </div>
            </div>
          )}

          <GameInsightsSection title={game.title} platform={primaryPlatform} />
        </div>

        {/* Right Column: My Global Progress & Review */}
        <div
          className="flex h-fit flex-col gap-3 rounded-[16px] p-4 lg:col-span-5"
          style={{ backgroundColor: 'var(--sv-bg)', border: '1px solid var(--sv-card-border)' }}
        >
          <div className="flex items-center justify-between">
            <div className="flex items-center gap-2">
              <PlayerAvatar name={me.name} colorHex={me.avatarColorHex} size={24} />
              <span className="font-mono-code text-[10.5px] font-bold tracking-wider" style={{ color: 'var(--sv-on-surface-variant)' }}>
                MEU PROGRESSO ({firstName(me.name).toUpperCase()})
              </span>
            </div>
            <button
              type="button"
              onClick={() => {
                setStatus('BACKLOG');
                setRating(0);
                setWantCoop(false);
                setReview('');
              }}
              className="text-[11px] font-semibold hover:underline"
              style={{ color: 'var(--sv-on-surface-variant)' }}
            >
              Limpar
            </button>
          </div>

          <div className="flex flex-wrap gap-1.5">
            {(
              [
                ['JOGANDO', 'Jogando', '#CBA6F7', Play],
                ['ZERADO', 'Zerado', '#34D399', CheckCircle2],
                ['PLATINADO', 'Platinado', '#F2C94C', Trophy],
                ['BACKLOG', 'Backlog', '#94A3B8', Bookmark],
                ['DROPADO', 'Dropado', '#FB7185', MinusCircle],
              ] as const
            ).map(([st, label, col, Icon]) => (
              <FilterChip
                key={st}
                label={label}
                selected={status === st}
                accentColor={col}
                icon={<Icon className="h-3.5 w-3.5" />}
                onClick={() => setStatus(st)}
              />
            ))}
          </div>

          <div
            className="flex items-center justify-between rounded-[12px] px-3 py-2.5"
            style={{ backgroundColor: 'var(--sv-surface)', border: '1px solid var(--sv-card-border)' }}
          >
            <span className="text-[12.5px] font-semibold">Sua nota: {rating}/5</span>
            <div className="flex gap-1">
              {[1, 2, 3, 4, 5].map((star) => (
                <button
                  key={star}
                  type="button"
                  onClick={() => setRating((r) => (r === star ? 0 : star))}
                  className="p-0.5 transition-transform hover:scale-110"
                >
                  <Star
                    className="h-5 w-5"
                    style={{
                      color: star <= rating ? '#F2C94C' : 'var(--sv-outline)',
                      fill: star <= rating ? '#F2C94C' : 'transparent',
                    }}
                  />
                </button>
              ))}
            </div>
          </div>

          {game.coop && (
            <div
              className="flex items-center justify-between rounded-[12px] px-3 py-2.5"
              style={{ backgroundColor: 'var(--sv-surface)', border: '1px solid var(--sv-card-border)' }}
            >
              <span className="text-[12.5px] font-semibold">Quero jogar em Co-op</span>
              <SwitchControl checked={wantCoop} onChange={setWantCoop} />
            </div>
          )}

          <FormInput
            label={`Mini-review para a Família (${review.length}/240)`}
            value={review}
            onChange={setReview}
            placeholder="Curtiu o jogo? Deixe sua dica pro squad..."
            multiline
            rows={4}
            maxLength={240}
          />

          <button
            type="button"
            disabled={saving}
            onClick={handleSaveProgress}
            className="h-11 w-full rounded-[12px] text-[13px] font-bold transition-opacity hover:opacity-90 disabled:opacity-50"
            style={{ backgroundColor: 'var(--sv-primary)', color: 'var(--sv-on-primary)' }}
          >
            Salvar Progresso Global
          </button>

          {canDelete && (
            <button
              type="button"
              onClick={onRequestDelete}
              className="flex h-10 w-full items-center justify-center gap-1.5 rounded-[12px] text-[12px] font-semibold transition-colors hover:bg-white/5"
              style={{
                border: '1px solid rgba(251,113,133,0.45)',
                color: 'var(--sv-status-urgent)',
              }}
            >
              <Trash2 className="h-3.5 w-3.5" />
              Excluir do Catálogo
            </button>
          )}
        </div>
      </div>
    </SquadBottomSheet>
  );
};

const AddCatalogGameSheet: React.FC<{ onDismiss: () => void }> = ({ onDismiss }) => {
  const { state, actions } = useSquadVault();
  const [title, setTitle] = useState('');
  const [genresText, setGenresText] = useState('');
  const [hoursText, setHoursText] = useState('');
  const [year, setYear] = useState(new Date().getFullYear());
  const [coop, setCoop] = useState(false);
  const [coverUrl, setCoverUrl] = useState<string | null>(null);
  const [selectedAccountId, setSelectedAccountId] = useState<string | null>(state.live.accounts[0]?.id ?? null);
  const [saving, setSaving] = useState(false);

  const handleSave = async () => {
    if (!title.trim()) return;
    setSaving(true);
    try {
      const genres = genresText
        .split(',')
        .map((g) => g.trim())
        .filter(Boolean);
      const acc = state.live.accounts.find((a) => a.id === selectedAccountId);
      const copies = acc ? [{ accountId: acc.id, platform: acc.platform, seats: 1 }] : [];
      await actions.addCatalogGame(
        title.trim(),
        genres,
        year,
        coop,
        coop ? 4 : 1,
        Number.parseInt(hoursText, 10) || 0,
        copies,
        coverUrl,
      );
      onDismiss();
    } finally {
      setSaving(false);
    }
  };

  return (
    <SquadBottomSheet
      title="Adicionar ao Catálogo"
      subtitle="Busque na RAWG/Steam ou preencha manualmente"
      icon={Gamepad2}
      size="lg"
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
            disabled={!title.trim() || saving}
            onClick={handleSave}
            className="rounded-[12px] px-5 py-2 text-[12.5px] font-bold disabled:opacity-50"
            style={{ backgroundColor: 'var(--sv-primary)', color: 'var(--sv-on-primary)' }}
          >
            Salvar no Catálogo
          </button>
        </>
      }
    >
      <div className="flex flex-col gap-3.5">
        <GameDatabaseSearchSection
          selectedCoverUrl={coverUrl}
          onClearCover={() => setCoverUrl(null)}
          onSelectResult={(res, details) => {
            setTitle(res.title);
            setCoverUrl(details?.coverUrl || res.coverUrl || null);
            const gList = details?.genres?.length ? details.genres : res.prefilledGenres;
            if (gList.length > 0) setGenresText(gList.slice(0, 2).join(', '));
            if (details?.releaseYear || res.prefilledYear) setYear(details?.releaseYear ?? res.prefilledYear ?? year);
            if (details?.coop || res.prefilledCoop) setCoop(true);
            if (res.prefilledHours && !hoursText) setHoursText(String(res.prefilledHours));
            if (!res.prefilledHours) {
              gameInsightsClient
                .fetchInsights(res.title, res.sourcePlatform, /^\d+$/.test(res.appId) ? res.appId : null)
                .then((ins) => {
                  const h = ins.timeToBeat?.normallyHours ?? ins.timeToBeat?.hastilyHours;
                  if (h) setHoursText((curr) => curr || String(Math.round(h)));
                })
                .catch(() => {});
            }
          }}
        />

        <div className="grid grid-cols-1 gap-3 sm:grid-cols-3">
          <FormInput label="Título do jogo" value={title} onChange={setTitle} placeholder="Ex: Elden Ring" maxLength={120} className="sm:col-span-2" />
          <FormInput label="Horas (opc.)" value={hoursText} onChange={(v) => setHoursText(v.replace(/\D/g, ''))} placeholder="40" />
        </div>

        <FormInput label="Gênero (opc.)" value={genresText} onChange={setGenresText} placeholder="RPG, Ação" />

        <label className="flex cursor-pointer items-center gap-2 text-[12.5px]">
          <input type="checkbox" checked={coop} onChange={(e) => setCoop(e.target.checked)} className="h-4 w-4 accent-[var(--sv-primary)]" />
          <span>Suporta Co-op (até 4 jogadores)</span>
        </label>

        {state.live.accounts.length > 0 && (
          <div>
            <div className="mb-1.5 text-[11.5px] font-semibold" style={{ color: 'var(--sv-on-surface-variant)' }}>
              Conta onde está a cópia:
            </div>
            <div className="flex flex-wrap gap-1.5">
              <FilterChip label="Sem vínculo" selected={selectedAccountId === null} onClick={() => setSelectedAccountId(null)} />
              {state.live.accounts.map((a) => (
                <FilterChip key={a.id} label={a.name} selected={selectedAccountId === a.id} onClick={() => setSelectedAccountId(a.id)} />
              ))}
            </div>
          </div>
        )}
      </div>
    </SquadBottomSheet>
  );
};

const BacklogRouletteSheet: React.FC<{ onDismiss: () => void }> = ({ onDismiss }) => {
  const { state } = useSquadVault();
  const [onlyBacklog, setOnlyBacklog] = useState(true);
  const [onlyCoop, setOnlyCoop] = useState(false);
  const [maxHours, setMaxHours] = useState(60);
  const [picked, setPicked] = useState<CatalogGame | null>(null);

  const progressByKey = useMemo(
    () => new Map(state.globalGameProgress.map((p) => [p.gameKey, p])),
    [state.globalGameProgress],
  );

  const eligible = useMemo(() => {
    return state.live.games.filter((g) => {
      if (onlyCoop && !g.coop) return false;
      if (maxHours < 200 && g.estimatedHours > 0 && g.estimatedHours > maxHours) return false;
      if (onlyBacklog) {
        const st = parseGameStatus(progressByKey.get(g.gameKey)?.status);
        if (st !== 'BACKLOG') return false;
      }
      return true;
    });
  }, [state.live.games, onlyCoop, maxHours, onlyBacklog, progressByKey]);

  const spin = () => {
    if (eligible.length === 0) return;
    setPicked(eligible[Math.floor(Math.random() * eligible.length)]);
  };

  return (
    <SquadBottomSheet
      title="Roleta do Backlog"
      subtitle="Deixe a sorte escolher o próximo jogo do squad"
      icon={Dices}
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
            Fechar
          </button>
          <button
            type="button"
            disabled={eligible.length === 0}
            onClick={spin}
            className="rounded-[12px] px-5 py-2 text-[12.5px] font-bold disabled:opacity-50"
            style={{ backgroundColor: 'var(--sv-primary)', color: 'var(--sv-on-primary)' }}
          >
            Girar Roleta!
          </button>
        </>
      }
    >
      <div className="flex flex-col gap-3.5">
        <div className="flex gap-2">
          <FilterChip label="Só Backlog" selected={onlyBacklog} onClick={() => setOnlyBacklog((v) => !v)} />
          <FilterChip label="Só Co-op" selected={onlyCoop} onClick={() => setOnlyCoop((v) => !v)} />
        </div>

        <div>
          <div className="mb-1.5 text-[11.5px] font-semibold" style={{ color: 'var(--sv-on-surface-variant)' }}>
            Duração máxima: {maxHours >= 200 ? 'Qualquer' : `até ${maxHours}h`}
          </div>
          <div className="flex gap-1.5">
            {[15, 30, 60, 200].map((h) => (
              <FilterChip
                key={h}
                label={h >= 200 ? 'Qualquer' : `${h}h`}
                selected={maxHours === h}
                onClick={() => setMaxHours(h)}
              />
            ))}
          </div>
        </div>

        <div className="font-mono-code text-[11.5px]" style={{ color: 'var(--sv-on-surface-variant)' }}>
          {eligible.length} jogo(s) elegível(is)
        </div>

        {picked && (
          <div
            className="flex items-center gap-3.5 rounded-[16px] p-3.5"
            style={{
              backgroundColor: 'var(--sv-primary-container)',
              border: '1px solid color-mix(in srgb, var(--sv-primary) 50%, transparent)',
            }}
          >
            <GameCoverArtwork title={picked.title} coverUrl={picked.coverUrl} className="h-[64px] w-[108px] shrink-0 rounded-[10px]" />
            <div className="min-w-0">
              <div className="font-mono-code text-[10px] font-bold" style={{ color: 'var(--sv-primary)' }}>
                SORTEADO!
              </div>
              <div className="font-display truncate text-[17px] font-bold">{picked.title}</div>
              <div className="truncate text-[11.5px]" style={{ color: 'var(--sv-on-surface-variant)' }}>
                {picked.estimatedHours > 0 ? `~${picked.estimatedHours}h · ` : ''}
                {picked.genres.join(', ') || String(picked.releaseYear)}
              </div>
            </div>
          </div>
        )}
      </div>
    </SquadBottomSheet>
  );
};

const SteamLibraryImportSheet: React.FC<{ onDismiss: () => void }> = ({ onDismiss }) => {
  const { state, actions } = useSquadVault();
  const [steamId, setSteamId] = useState(state.userProfile?.steamId ?? '');
  const [loading, setLoading] = useState(false);
  const [error, setError] = useState<string | null>(null);
  const [owned, setOwned] = useState<SteamOwnedGameDto[]>([]);
  const [filterText, setFilterText] = useState('');
  const [selectedAppIds, setSelectedAppIds] = useState<Set<number>>(new Set());
  const [importing, setImporting] = useState(false);

  // Strictly restrict account linking to ONLY accounts owned by the current user (matches Android v0.1.3+)
  const mySteamAccounts = useMemo(() => {
    const mine = state.live.accounts.filter((a) => a.ownerId === state.currentUserId);
    const steam = mine.filter(
      (a) =>
        parseAccountRuleProfile(a.ruleProfile) === 'STEAM_FAMILY' ||
        a.platform.toLowerCase().includes('steam') ||
        a.platform.toLowerCase().includes('pc'),
    );
    return steam.length > 0 ? steam : mine;
  }, [state.live.accounts, state.currentUserId]);

  const [linkedAccountId, setLinkedAccountId] = useState<string | null>(
    () => mySteamAccounts[0]?.id ?? null,
  );

  const existingByKey = useMemo(() => {
    const map = new Map<string, CatalogGame[]>();
    for (const g of state.live.games) {
      const storedKey = g.gameKey.trim();
      const titleKey = normalizeGameKey(g.title);
      if (storedKey) {
        const arr = map.get(storedKey) ?? [];
        arr.push(g);
        map.set(storedKey, arr);
      }
      if (titleKey && titleKey !== storedKey) {
        const arr = map.get(titleKey) ?? [];
        arr.push(g);
        map.set(titleKey, arr);
      }
    }
    return map;
  }, [state.live.games]);

  const needsLinkOnly = (g: SteamOwnedGameDto) => {
    const matches = existingByKey.get(normalizeGameKey(g.name)) ?? [];
    if (matches.length === 0 || !linkedAccountId) return false;
    return matches.some((m) => !m.copies.some((c) => c.accountId === linkedAccountId));
  };

  const isAlreadyCovered = (g: SteamOwnedGameDto) => {
    const matches = existingByKey.get(normalizeGameKey(g.name)) ?? [];
    if (matches.length === 0) return false;
    if (!linkedAccountId) return true;
    return matches.every((m) => m.copies.some((c) => c.accountId === linkedAccountId));
  };

  const fetchLibrary = async (id: string) => {
    const clean = id.trim();
    if (!/^\d{17}$/.test(clean)) {
      setError('Informe um SteamID64 válido com 17 dígitos.');
      return;
    }
    setLoading(true);
    setError(null);
    try {
      const list = await actions.fetchSteamOwnedGames(clean);
      setOwned(list);
      if (list.length === 0) {
        setError(
          'Nenhum jogo encontrado. Verifique na Steam se Privacidade → Detalhes dos jogos está como Público.',
        );
      }
    } catch (e) {
      setError(e instanceof Error ? e.message : 'Erro ao buscar biblioteca Steam.');
    } finally {
      setLoading(false);
    }
  };

  useEffect(() => {
    if (/^\d{17}$/.test(steamId.trim())) {
      fetchLibrary(steamId);
    }
  }, []);

  // Re-select ALL actionable games whenever the fetched library or target account changes
  useEffect(() => {
    if (owned.length === 0) {
      setSelectedAppIds(new Set());
      return;
    }
    const actionableIds = owned
      .filter((g) => !isAlreadyCovered(g))
      .map((g) => g.appid);
    setSelectedAppIds(new Set(actionableIds));
  }, [owned, linkedAccountId, existingByKey]);

  const visibleOwned = useMemo(() => {
    const q = filterText.trim().toLowerCase();
    const base = !q ? owned : owned.filter((g) => g.name.toLowerCase().includes(q));
    return [...base].sort((a, b) => Number(isAlreadyCovered(a)) - Number(isAlreadyCovered(b)));
  }, [owned, filterText, linkedAccountId, existingByKey]);

  const newGamesCount = useMemo(
    () => owned.filter((g) => (existingByKey.get(normalizeGameKey(g.name)) ?? []).length === 0).length,
    [owned, existingByKey],
  );
  const linkableGamesCount = useMemo(
    () => owned.filter((g) => needsLinkOnly(g)).length,
    [owned, existingByKey, linkedAccountId],
  );
  const actionableOwned = useMemo(
    () => owned.filter((g) => !isAlreadyCovered(g)),
    [owned, existingByKey, linkedAccountId],
  );
  const selectedCount = useMemo(
    () => actionableOwned.filter((g) => selectedAppIds.has(g.appid)).length,
    [actionableOwned, selectedAppIds],
  );
  const suspectedPrivatePlaytime = useMemo(
    () => owned.length >= 5 && owned.every((g) => (g.playtime_forever || 0) <= 0),
    [owned],
  );

  const handleImport = async () => {
    const chosen = actionableOwned.filter((g) => selectedAppIds.has(g.appid));
    if (chosen.length === 0) return;
    setImporting(true);
    try {
      await actions.importSteamGamesToCatalog(chosen, linkedAccountId);
      onDismiss();
    } finally {
      setImporting(false);
    }
  };

  return (
    <SquadBottomSheet
      title="Importar Biblioteca Steam"
      subtitle="Sincronize jogos e cópias diretamente para o catálogo da família"
      icon={CloudDownload}
      iconTint="#66C0F4"
      size="lg"
      fullHeight
      onDismiss={onDismiss}
      footer={
        <>
          <button
            type="button"
            onClick={onDismiss}
            className="rounded-[12px] px-3.5 py-2 text-[12.5px] font-semibold"
            style={{ color: 'var(--sv-on-surface-variant)' }}
          >
            Fechar
          </button>
          <button
            type="button"
            disabled={selectedCount === 0 || importing}
            onClick={handleImport}
            className="rounded-[12px] px-5 py-2 text-[12.5px] font-bold disabled:opacity-50"
            style={{ backgroundColor: 'var(--sv-primary)', color: 'var(--sv-on-primary)' }}
          >
            {importing ? 'Importando...' : `Importar (${selectedCount})`}
          </button>
        </>
      }
    >
      <div className="flex flex-col gap-3">
        <div className="flex flex-wrap items-end gap-2">
          <FormInput
            label="SteamID64 (17 dígitos)"
            value={steamId}
            onChange={(v) => setSteamId(v.replace(/\D/g, '').slice(0, 17))}
            placeholder="76561198000000000"
            className="min-w-[220px] flex-1"
          />
          <button
            type="button"
            disabled={loading}
            onClick={() => fetchLibrary(steamId)}
            className="h-10 shrink-0 rounded-[12px] px-4 text-[12.5px] font-bold"
            style={{ backgroundColor: '#66C0F4', color: '#0B1416' }}
          >
            {loading ? <Loader2 className="h-4 w-4 animate-spin" /> : 'Buscar Biblioteca'}
          </button>
          <button
            type="button"
            onClick={() => actions.syncSteamPlaytime()}
            className="inline-flex h-10 shrink-0 items-center gap-1.5 rounded-[12px] px-3.5 text-[12px] font-semibold"
            style={{ border: '1px solid var(--sv-outline)', color: 'var(--sv-on-surface)' }}
          >
            <RefreshCw className={`h-3.5 w-3.5 ${state.isSyncingSteam ? 'animate-spin' : ''}`} />
            Sync Horas (Ranking)
          </button>
        </div>

        <div>
          <div className="mb-1 text-[11px] font-semibold" style={{ color: 'var(--sv-on-surface-variant)' }}>
            Vincular cópias à sua conta:
          </div>
          {mySteamAccounts.length > 0 ? (
            <div className="flex flex-wrap gap-1.5">
              {mySteamAccounts.map((a) => (
                <FilterChip key={a.id} label={a.name} selected={linkedAccountId === a.id} onClick={() => setLinkedAccountId(a.id)} />
              ))}
              <FilterChip label="Sem vínculo" selected={linkedAccountId === null} onClick={() => setLinkedAccountId(null)} />
            </div>
          ) : (
            <div
              className="rounded-[10px] p-2.5 text-[11.5px]"
              style={{
                backgroundColor: 'var(--sv-bg)',
                border: '1px solid var(--sv-card-border)',
                color: 'var(--sv-on-surface-variant)',
              }}
            >
              Você ainda não cadastrou sua conta Steam na aba Contas. Cadastre a sua conta primeiro para vincular suas cópias automaticamente (ou importe sem vínculo).
            </div>
          )}
        </div>

        {error && (
          <div
            className="rounded-[10px] p-2.5 text-[12px]"
            style={{ backgroundColor: 'var(--sv-error-container)', color: 'var(--sv-on-error-container)' }}
          >
            {error}
          </div>
        )}

        {suspectedPrivatePlaytime && (
          <div
            className="flex items-start gap-2.5 rounded-[12px] p-3 text-[12px]"
            style={{
              backgroundColor: 'color-mix(in srgb, #F59E0B 14%, var(--sv-bg))',
              border: '1px solid color-mix(in srgb, #F59E0B 45%, transparent)',
              color: 'var(--sv-on-surface)',
            }}
          >
            <AlertTriangle className="mt-0.5 h-4 w-4 shrink-0 text-[#F59E0B]" />
            <div>
              <div className="font-bold text-[#F59E0B]">Horas de jogo ocultas pela Steam (0h em todos os jogos)</div>
              <div className="mt-0.5 leading-snug" style={{ color: 'var(--sv-on-surface-variant)' }}>
                Na Steam, abra <strong>Editar Perfil → Configurações de Privacidade → Detalhes dos jogos</strong> e{' '}
                <strong>desmarque</strong> a caixa <em>&quot;Manter sempre privado o meu tempo de jogo total&quot;</em>{' '}
                para que suas horas apareçam no catálogo e no Ranking.
              </div>
            </div>
          </div>
        )}

        {owned.length > 0 && (
          <>
            <div className="flex flex-wrap items-center justify-between gap-2">
              <SquadSearchBar
                value={filterText}
                onChange={setFilterText}
                placeholder={`Filtrar ${owned.length} jogos da Steam...`}
                className="flex-1"
              />
              <div className="flex items-center gap-3 text-[12px]">
                <span className="font-mono-code text-[11px]" style={{ color: 'var(--sv-on-surface-variant)' }}>
                  {newGamesCount} novos
                  {linkableGamesCount > 0 ? ` · ${linkableGamesCount} +cópia` : ''}
                  {` · ${owned.length - actionableOwned.length} no catálogo`}
                </span>
                <button
                  type="button"
                  onClick={() =>
                    setSelectedAppIds(
                      new Set(visibleOwned.filter((g) => !isAlreadyCovered(g)).map((g) => g.appid)),
                    )
                  }
                  className="font-semibold hover:underline"
                  style={{ color: 'var(--sv-primary)' }}
                >
                  Selecionar todos ({visibleOwned.filter((g) => !isAlreadyCovered(g)).length})
                </button>
                <button
                  type="button"
                  onClick={() => setSelectedAppIds(new Set())}
                  className="font-semibold hover:underline"
                  style={{ color: 'var(--sv-on-surface-variant)' }}
                >
                  Limpar
                </button>
              </div>
            </div>

            <div className="grid grid-cols-1 gap-2 sm:grid-cols-2">
              {visibleOwned.map((g) => {
                const alreadyCovered = isAlreadyCovered(g);
                const linkOnly = needsLinkOnly(g);
                const checked = selectedAppIds.has(g.appid);
                const hrs = Math.floor((g.playtime_forever || 0) / 60);

                return (
                  <div
                    key={g.appid}
                    onClick={() => {
                      if (alreadyCovered) return;
                      setSelectedAppIds((prev) => {
                        const next = new Set(prev);
                        if (next.has(g.appid)) next.delete(g.appid);
                        else next.add(g.appid);
                        return next;
                      });
                    }}
                    className={`flex items-center gap-2.5 rounded-[12px] p-2 transition-colors ${alreadyCovered ? 'opacity-55' : 'cursor-pointer hover:brightness-110'}`}
                    style={{
                      backgroundColor: 'var(--sv-bg)',
                      border: `1px solid ${checked && !alreadyCovered ? 'var(--sv-primary)' : 'var(--sv-card-border)'}`,
                    }}
                  >
                    <img
                      src={g.cover_url || `https://shared.fastly.steamstatic.com/store_item_assets/steam/apps/${g.appid}/header.jpg`}
                      alt={g.name}
                      className="h-9 w-[72px] shrink-0 rounded-[7px] object-cover"
                    />
                    <div className="min-w-0 flex-1">
                      <div className="truncate text-[12px] font-semibold">{g.name}</div>
                      <div className="truncate text-[10.5px]" style={{ color: linkOnly ? 'var(--sv-primary)' : 'var(--sv-on-surface-variant)' }}>
                        {linkOnly
                          ? 'Já no catálogo · +cópia desta conta'
                          : hrs > 0
                            ? `${hrs}h na Steam`
                            : 'Não jogado'}
                      </div>
                    </div>
                    {alreadyCovered ? (
                      <StatusPill text={linkedAccountId ? 'Vinculado' : 'No catálogo'} color="#34D399" />
                    ) : (
                      <div className="flex items-center gap-1.5">
                        {linkOnly && <StatusPill text="+ Cópia" color="#CBA6F7" />}
                        <input type="checkbox" checked={checked} readOnly className="h-4 w-4 accent-[var(--sv-primary)]" />
                      </div>
                    )}
                  </div>
                );
              })}
            </div>
          </>
        )}
      </div>
    </SquadBottomSheet>
  );
};
