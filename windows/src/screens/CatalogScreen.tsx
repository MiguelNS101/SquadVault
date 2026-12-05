import React, { useEffect, useMemo, useState } from 'react';
import {
  Bookmark,
  CheckCircle2,
  Clock,
  CloudDownload,
  Dices,
  Gamepad2,
  GitMerge,
  ListPlus,
  Loader2,
  MinusCircle,
  Plane,
  Play,
  Plus,
  RefreshCw,
  Star,
  Tag,
  Trash2,
  Trophy,
  Users,
  X,
} from 'lucide-react';
import { ConcurrencyEngine } from '../domain/concurrencyEngine';
import { gameInsightsClient, type SteamOwnedGameDto } from '../services/remoteClients';
import { useSquadVault } from '../store/useSquadVault';
import {
  GAME_STATUS_LABELS,
  type CatalogGame,
  type GameProgress,
  type GameStatus,
  type MemberGameProgress,
  canonicalCatalogMergeKey,
  catalogPlatformAccentColor,
  consolidateCatalogGames,
  countCatalogDuplicates,
  firstName,
  getMemberRole,
  getMemberSnapshot,
  parseAccountRuleProfile,
  parseGameStatus,
} from '../types/models';
import {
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
import {
  MemberStatusPill,
  PLAYER_SCOPE_ALL,
  PlayerColorBadge,
  PlayerFilterBar,
  type PlayerScopeFilter,
} from '../components/PlayerColorComponents';
import { GameDatabaseSearchSection } from '../components/GameDatabaseSearchSection';
import { GameInsightsSection } from '../components/GameInsightsSection';
import { hexToRgba, pickCoverPalette } from '../theme/themes';

export const CatalogScreen: React.FC<{ onCreateFamily: () => void }> = ({ onCreateFamily }) => {
  const { state, actions } = useSquadVault();
  const [search, setSearch] = useState('');
  const [playerScope, setPlayerScope] = useState<PlayerScopeFilter>(PLAYER_SCOPE_ALL);
  const [statusFilter, setStatusFilter] = useState<GameStatus | null>(null);
  const [selectedTag, setSelectedTag] = useState<string | null>(null);
  const [onlyFree, setOnlyFree] = useState(false);
  const [onlyCoop, setOnlyCoop] = useState(false);

  const [selectedGameMergeKey, setSelectedGameMergeKey] = useState<string | null>(null);
  const [showAddGame, setShowAddGame] = useState(false);
  const [showRoulette, setShowRoulette] = useState(false);
  const [showSteamImport, setShowSteamImport] = useState(false);

  const family = state.activeFamily;
  const uid = state.currentUserId;

  const progressByKey = useMemo(
    () => new Map(state.globalGameProgress.map((p) => [p.gameKey, p])),
    [state.globalGameProgress],
  );

  const accountById = useMemo(
    () => new Map(state.live.accounts.map((a) => [a.id, a])),
    [state.live.accounts],
  );

  const familyProgressByMergeKey = useMemo(() => {
    const grouped = new Map<string, Map<string, MemberGameProgress>>();
    for (const mp of state.live.memberGameProgress) {
      const mk = canonicalCatalogMergeKey(mp.title || mp.gameKey);
      if (!mk) continue;
      let perUser = grouped.get(mk);
      if (!perUser) {
        perUser = new Map<string, MemberGameProgress>();
        grouped.set(mk, perUser);
      }
      perUser.set(mp.userId, mp);
    }
    for (const gp of state.globalGameProgress) {
      const mk = canonicalCatalogMergeKey(gp.title || gp.gameKey);
      if (!mk) continue;
      let perUser = grouped.get(mk);
      if (!perUser) {
        perUser = new Map<string, MemberGameProgress>();
        grouped.set(mk, perUser);
      }
      if (!perUser.has(uid)) {
        perUser.set(uid, {
          id: `${uid}_${gp.gameKey}`,
          memberUids: family?.memberUids ?? [],
          userId: uid,
          gameKey: gp.gameKey,
          title: gp.title,
          status: gp.status,
          rating: gp.rating,
          wantCoop: gp.wantCoop,
          updatedAt: gp.updatedAt,
        });
      }
    }
    const out = new Map<string, MemberGameProgress[]>();
    for (const [k, perUser] of grouped.entries()) {
      out.set(k, Array.from(perUser.values()));
    }
    return out;
  }, [state.live.memberGameProgress, state.globalGameProgress, uid, family]);

  const consolidatedGames = useMemo(
    () => consolidateCatalogGames(state.live.games),
    [state.live.games],
  );

  const duplicateCount = useMemo(
    () => countCatalogDuplicates(state.live.games),
    [state.live.games],
  );

  const availableTags = useMemo(() => {
    const counts = new Map<string, number>();
    for (const game of consolidatedGames) {
      for (const raw of game.genres) {
        const clean = raw.trim();
        if (clean) counts.set(clean, (counts.get(clean) ?? 0) + 1);
      }
      for (const copy of game.copies) {
        const plat = (accountById.get(copy.accountId)?.platform?.trim() || copy.platform?.trim() || '');
        if (plat) counts.set(plat, (counts.get(plat) ?? 0) + 1);
      }
    }
    return Array.from(counts.entries())
      .sort((a, b) => b[1] - a[1])
      .map(([tag]) => tag)
      .slice(0, 18);
  }, [consolidatedGames, accountById]);

  const hasActiveFilters =
    search.trim().length > 0 ||
    playerScope.kind !== 'all' ||
    statusFilter !== null ||
    selectedTag !== null ||
    onlyFree ||
    onlyCoop;

  const clearAllFilters = () => {
    setSearch('');
    setPlayerScope(PLAYER_SCOPE_ALL);
    setStatusFilter(null);
    setSelectedTag(null);
    setOnlyFree(false);
    setOnlyCoop(false);
  };

  const filteredGames = useMemo(() => {
    const q = search.trim().toLowerCase();
    const tagLower = selectedTag?.trim().toLowerCase() ?? '';
    return consolidatedGames
      .filter((g) => {
        if (onlyCoop && !g.coop) return false;
        if (onlyFree) {
          const [free] = ConcurrencyEngine.evaluateGameCopyAvailability(
            g,
            state.live.accounts,
            state.live.activeSessions,
          );
          if (free <= 0) return false;
        }

        const mergeKey = canonicalCatalogMergeKey(g.title || g.gameKey);
        const linkedAccounts = g.copies
          .map((c) => accountById.get(c.accountId))
          .filter((a): a is NonNullable<typeof a> => Boolean(a));
        const ownerIds = new Set(linkedAccounts.map((a) => a.ownerId));
        const memberStatuses = familyProgressByMergeKey.get(mergeKey) ?? [];
        const activeStatuses = memberStatuses.filter((mp) => {
          const st = parseGameStatus(mp.status);
          return st === 'JOGANDO' || st === 'ZERADO' || st === 'PLATINADO';
        });

        if (tagLower) {
          const matchesGenre = g.genres.some((gen) => gen.trim().toLowerCase() === tagLower);
          const matchesPlatform = g.copies.some((c) => {
            const plat = (accountById.get(c.accountId)?.platform?.trim() || c.platform?.trim() || '').toLowerCase();
            return plat === tagLower;
          });
          if (!matchesGenre && !matchesPlatform) return false;
        }

        if (statusFilter) {
          const matchingByStatus = memberStatuses.filter(
            (mp) => parseGameStatus(mp.status) === statusFilter,
          );
          if (playerScope.kind === 'all' && matchingByStatus.length === 0) return false;
          if (playerScope.kind === 'mine' && !matchingByStatus.some((mp) => mp.userId === uid)) return false;
          if (playerScope.kind === 'friends' && !matchingByStatus.some((mp) => mp.userId !== uid)) return false;
          if (
            playerScope.kind === 'specific' &&
            !matchingByStatus.some((mp) => mp.userId === playerScope.uid)
          ) {
            return false;
          }
        } else {
          if (
            playerScope.kind === 'mine' &&
            !ownerIds.has(uid) &&
            !activeStatuses.some((mp) => mp.userId === uid)
          ) {
            return false;
          }
          if (
            playerScope.kind === 'friends' &&
            !Array.from(ownerIds).some((o) => o !== uid) &&
            !activeStatuses.some((mp) => mp.userId !== uid)
          ) {
            return false;
          }
          if (
            playerScope.kind === 'specific' &&
            !ownerIds.has(playerScope.uid) &&
            !activeStatuses.some((mp) => mp.userId === playerScope.uid)
          ) {
            return false;
          }
        }

        if (q) {
          const memberIdsInGame = new Set<string>([
            ...ownerIds,
            ...activeStatuses.map((mp) => mp.userId),
          ]);
          const matchesMemberName =
            family !== null &&
            Array.from(memberIdsInGame).some((mUid) =>
              getMemberSnapshot(family, mUid).name.toLowerCase().includes(q),
            );
          const matchesPlatform = g.copies.some((c) => c.platform.toLowerCase().includes(q));
          const matchesAccount = linkedAccounts.some(
            (a) => a.name.toLowerCase().includes(q) || a.platform.toLowerCase().includes(q),
          );
          if (
            !g.title.toLowerCase().includes(q) &&
            !g.genres.some((gen) => gen.toLowerCase().includes(q)) &&
            !matchesPlatform &&
            !matchesAccount &&
            !matchesMemberName
          ) {
            return false;
          }
        }
        return true;
      })
      .sort((a, b) => a.title.localeCompare(b.title));
  }, [
    consolidatedGames,
    accountById,
    state.live.accounts,
    state.live.activeSessions,
    familyProgressByMergeKey,
    family,
    uid,
    onlyCoop,
    onlyFree,
    search,
    selectedTag,
    statusFilter,
    playerScope,
  ]);

  if (!family) {
    return (
      <div className="p-3">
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

  const selectedGame = selectedGameMergeKey
    ? consolidatedGames.find((g) => canonicalCatalogMergeKey(g.title || g.gameKey) === selectedGameMergeKey) ?? null
    : null;

  const highlightUid =
    playerScope.kind === 'specific'
      ? playerScope.uid
      : playerScope.kind === 'mine'
        ? uid
        : null;

  return (
    <div className="flex flex-col gap-2.5 p-3 pb-6">
      {/* Search + Add Game */}
      <div className="flex items-center gap-2">
        <SquadSearchBar
          value={search}
          onChange={setSearch}
          placeholder={`Buscar jogo, gênero, tag ou amigo (${consolidatedGames.length})...`}
          className="flex-1"
        />
        <button
          type="button"
          onClick={() => setShowAddGame(true)}
          title="Adicionar jogo"
          className="flex h-[42px] w-[42px] shrink-0 items-center justify-center rounded-[14px] transition-opacity hover:opacity-90"
          style={{ backgroundColor: 'var(--sv-primary)', color: 'var(--sv-on-primary)' }}
        >
          <Plus className="h-5 w-5" />
        </button>
      </div>

      {/* Player & Friend Color Filter Bar */}
      <PlayerFilterBar
        family={family}
        currentUserId={uid}
        selected={playerScope}
        onSelect={setPlayerScope}
      />

      {/* Status & Action Filter Chips */}
      <div className="no-scrollbar flex items-center gap-1.5 overflow-x-auto pb-0.5">
        <FilterChip
          label="Jogando"
          selected={statusFilter === 'JOGANDO'}
          accentColor="#CBA6F7"
          icon={<Play className="h-3.5 w-3.5" />}
          onClick={() => setStatusFilter((s) => (s === 'JOGANDO' ? null : 'JOGANDO'))}
        />
        <FilterChip
          label="Zerados"
          selected={statusFilter === 'ZERADO'}
          accentColor="#34D399"
          icon={<CheckCircle2 className="h-3.5 w-3.5" />}
          onClick={() => setStatusFilter((s) => (s === 'ZERADO' ? null : 'ZERADO'))}
        />
        <FilterChip
          label="Platinados"
          selected={statusFilter === 'PLATINADO'}
          accentColor="#F2C94C"
          icon={<Trophy className="h-3.5 w-3.5" />}
          onClick={() => setStatusFilter((s) => (s === 'PLATINADO' ? null : 'PLATINADO'))}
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
        <FilterChip
          label="Steam"
          selected={true}
          accentColor="#66C0F4"
          icon={
            state.isSyncingSteam ? (
              <Loader2 className="h-3.5 w-3.5 animate-spin" />
            ) : (
              <CloudDownload className="h-3.5 w-3.5" />
            )
          }
          onClick={() => setShowSteamImport(true)}
        />
        <FilterChip
          label="Roleta"
          selected={false}
          disabled={consolidatedGames.length === 0}
          icon={<Dices className="h-3.5 w-3.5" />}
          onClick={() => setShowRoulette(true)}
        />
      </div>

      {/* Genre & Platform Tag Chips */}
      {availableTags.length > 0 && (
        <div className="no-scrollbar flex items-center gap-1.5 overflow-x-auto pb-0.5">
          <Tag className="h-3.5 w-3.5 shrink-0" style={{ color: 'var(--sv-on-surface-variant)' }} />
          {availableTags.map((tag) => {
            const isSelected = selectedTag?.toLowerCase() === tag.toLowerCase();
            const tagColor = catalogPlatformAccentColor(tag);
            return (
              <button
                key={tag}
                type="button"
                onClick={() => setSelectedTag(isSelected ? null : tag)}
                className="shrink-0 rounded-full px-2.5 py-1 text-[10.5px] font-semibold transition-colors"
                style={{
                  backgroundColor: isSelected ? hexToRgba(tagColor, 0.22) : 'var(--sv-surface)',
                  border: `1px solid ${isSelected ? hexToRgba(tagColor, 0.78) : 'var(--sv-card-border)'}`,
                  color: isSelected ? tagColor : 'var(--sv-on-surface-variant)',
                }}
              >
                {tag}
              </button>
            );
          })}
        </div>
      )}

      {/* Active Filter Summary */}
      {hasActiveFilters && (
        <div className="flex items-center justify-between text-[11px]" style={{ color: 'var(--sv-on-surface-variant)' }}>
          <span>
            {filteredGames.length} de {consolidatedGames.length} jogo(s)
          </span>
          <button
            type="button"
            onClick={clearAllFilters}
            className="inline-flex items-center gap-1 rounded-full px-2.5 py-0.5 text-[10.5px] font-semibold"
            style={{ backgroundColor: 'var(--sv-surface-variant)', color: 'var(--sv-on-surface)' }}
          >
            <X className="h-3 w-3" />
            Limpar filtros
          </button>
        </div>
      )}

      {/* Duplicate Cleanup Banner */}
      {duplicateCount > 0 && (
        <div
          className="flex items-center gap-2.5 rounded-[14px] px-3 py-2.5"
          style={{
            backgroundColor: 'var(--sv-primary-container)',
            border: '1px solid color-mix(in srgb, var(--sv-primary) 45%, transparent)',
          }}
        >
          <GitMerge className="h-4 w-4 shrink-0" style={{ color: 'var(--sv-primary)' }} />
          <div className="min-w-0 flex-1">
            <div className="text-[12px] font-bold" style={{ color: 'var(--sv-on-surface)' }}>
              {duplicateCount} duplicado(s) no banco
            </div>
            <div className="text-[10.5px]" style={{ color: 'var(--sv-on-surface-variant)' }}>
              Já unificamos na tela. Clique para limpar permanentemente no banco.
            </div>
          </div>
          <button
            type="button"
            disabled={state.isSyncingSteam}
            onClick={() => actions.deduplicateCatalogGames()}
            className="shrink-0 rounded-[10px] px-3 py-1.5 text-[11.5px] font-bold disabled:opacity-50"
            style={{ backgroundColor: 'var(--sv-primary)', color: 'var(--sv-on-primary)' }}
          >
            {state.isSyncingSteam ? '...' : 'Unificar'}
          </button>
        </div>
      )}

      {/* Game Cards */}
      {filteredGames.length === 0 ? (
        <EmptyModuleState
          icon={Gamepad2}
          title={hasActiveFilters ? 'Nenhum jogo encontrado' : 'Catálogo vazio'}
          subtitle={
            hasActiveFilters
              ? 'Nenhum jogo corresponde aos filtros selecionados. Tente ajustar jogador, status ou tag.'
              : 'Adicione jogos manualmente ou importe sua biblioteca inteira da Steam em 1 clique.'
          }
          ctaLabel={hasActiveFilters ? 'Limpar Filtros' : 'Adicionar Jogo'}
          onCta={hasActiveFilters ? clearAllFilters : () => setShowAddGame(true)}
          extra={
            !hasActiveFilters ? (
              <button
                type="button"
                onClick={() => setShowSteamImport(true)}
                className="flex h-10 w-full items-center justify-center gap-2 rounded-[12px] text-[12px] font-semibold"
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
        filteredGames.map((game) => {
          const [freeSeats, totalSeats] = ConcurrencyEngine.evaluateGameCopyAvailability(
            game,
            state.live.accounts,
            state.live.activeSessions,
          );
          const resolvedCopies = game.copies.map((c) => ({
            copy: c,
            acc: accountById.get(c.accountId) ?? null,
          }));
          const linkedAccounts = resolvedCopies
            .map((x) => x.acc)
            .filter((a): a is NonNullable<typeof a> => Boolean(a));
          const hasOfflineBypass = linkedAccounts.some((a) => a.allowOfflineBypass);
          const prog = progressByKey.get(game.gameKey);
          const status = prog ? parseGameStatus(prog.status) : 'BACKLOG';
          const palette = pickCoverPalette(game.title);

          const availLabel =
            totalSeats === 0
              ? 'Sem cópia'
              : totalSeats === 1 && freeSeats > 0
                ? 'Livre agora · 1 cópia'
                : totalSeats > 1 && freeSeats === totalSeats
                  ? `Livre agora · ${totalSeats} cópias`
                  : totalSeats > 1 && freeSeats > 0
                    ? `${freeSeats}/${totalSeats} cópias livres`
                    : hasOfflineBypass
                      ? totalSeats > 1
                        ? `Com fila (${totalSeats} cópias) · Offline OK`
                        : 'Com fila · Offline OK'
                      : totalSeats > 1
                        ? `Com fila · ${totalSeats} cópias`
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

          const ownerUids = Array.from(new Set(linkedAccounts.map((a) => a.ownerId))).slice(0, 5);
          const mergeKey = canonicalCatalogMergeKey(game.title || game.gameKey);
          const activeMemberStatuses = (familyProgressByMergeKey.get(mergeKey) ?? [])
            .filter((mp) => {
              const st = parseGameStatus(mp.status);
              return st === 'JOGANDO' || st === 'ZERADO' || st === 'PLATINADO';
            })
            .sort((a, b) => {
              const rank = (s: GameStatus) => (s === 'PLATINADO' ? 3 : s === 'JOGANDO' ? 2 : 1);
              return rank(parseGameStatus(b.status)) - rank(parseGameStatus(a.status));
            });

          const accentUid = highlightUid ?? (ownerUids.length === 1 ? ownerUids[0] : null);
          const accentHex = accentUid ? getMemberSnapshot(family, accentUid).avatarColorHex : null;

          return (
            <div
              key={mergeKey}
              onClick={() => setSelectedGameMergeKey(mergeKey)}
              className="cursor-pointer overflow-hidden rounded-[18px] transition-transform active:scale-[0.99]"
              style={{
                backgroundColor: 'var(--sv-surface)',
                border: accentHex
                  ? `${highlightUid ? '1.5px' : '1px'} solid ${hexToRgba(accentHex, highlightUid ? 0.72 : 0.45)}`
                  : '1px solid var(--sv-card-border)',
              }}
            >
              {/* 132px Cover Header */}
              <GameCoverArtwork
                title={game.title}
                coverUrl={game.coverUrl}
                showBottomScrim
                watermarkSize={64}
                className="h-[132px] w-full"
              >
                <div className="flex h-full flex-col justify-between p-3">
                  <div className="flex items-start justify-between gap-2">
                    <span
                      className="inline-flex items-center gap-1 rounded-[8px] px-2 py-0.5 text-[10.5px] font-semibold backdrop-blur-sm"
                      style={{ backgroundColor: 'rgba(0,0,0,0.58)', color: availColor }}
                    >
                      ● {availLabel}
                    </span>
                    {status !== 'BACKLOG' && (
                      <span
                        className="inline-flex items-center gap-1 rounded-[8px] px-2 py-0.5 text-[10.5px] font-semibold backdrop-blur-sm"
                        style={{
                          backgroundColor: 'rgba(0,0,0,0.58)',
                          border: `1px solid ${statusColor}66`,
                          color: statusColor,
                        }}
                      >
                        {GAME_STATUS_LABELS[status]}
                      </span>
                    )}
                  </div>

                  <div>
                    <div className="font-display truncate text-[16px] font-bold text-white">
                      {game.title}
                    </div>
                    <div className="truncate text-[11px] font-medium" style={{ color: palette.accent }}>
                      {[...game.genres.slice(0, 2), String(game.releaseYear)].join(' · ')}
                    </div>
                  </div>
                </div>
              </GameCoverArtwork>

              {/* Lower Details */}
              <div className="flex flex-col gap-2 p-3">
                {game.coop && (
                  <div className="text-[11px]" style={{ color: 'var(--sv-on-surface-variant)' }}>
                    Co-op até {game.maxCoopPlayers}p
                    {prog?.wantCoop && (
                      <span className="font-semibold" style={{ color: 'var(--sv-primary)' }}>
                        {' '}
                        · Você quer jogar em squad
                      </span>
                    )}
                  </div>
                )}

                {resolvedCopies.length > 0 && (
                  <div className="flex flex-wrap gap-1.5">
                    {resolvedCopies.map(({ copy, acc }) => {
                      const platformLabel = acc?.platform?.trim() || copy.platform?.trim() || 'Steam';
                      const accent = catalogPlatformAccentColor(platformLabel);
                      const avail = acc
                        ? ConcurrencyEngine.evaluateAccount(
                            acc,
                            state.live.activeSessions,
                            state.live.queueEntries,
                            uid,
                          )
                        : null;
                      const chipLabel = acc
                        ? acc.name.toLowerCase().includes(platformLabel.toLowerCase())
                          ? acc.name
                          : `${platformLabel} · ${acc.name}`
                        : platformLabel;
                      return (
                        <span
                          key={`${copy.accountId}_${platformLabel}`}
                          className="inline-flex items-center gap-1 rounded-[8px] px-2 py-0.5 text-[10.5px] font-semibold"
                          style={{
                            backgroundColor: `${accent}1E`,
                            border: `1px solid ${accent}55`,
                            color: 'var(--sv-on-surface)',
                          }}
                        >
                          {acc ? (
                            <PlatformIcon profile={acc.ruleProfile} size={12} color={accent} />
                          ) : (
                            <Gamepad2 className="h-3 w-3" style={{ color: accent }} />
                          )}
                          {chipLabel}
                          <span
                            className="h-1.5 w-1.5 rounded-full"
                            style={{
                              backgroundColor: avail
                                ? avail.canCheckInOnline
                                  ? '#34D399'
                                  : '#FBBF24'
                                : '#94A3B8',
                            }}
                          />
                        </span>
                      );
                    })}
                  </div>
                )}

                {/* Member Status Pills in each player's family color */}
                {activeMemberStatuses.length > 0 && (
                  <div className="flex flex-wrap gap-1.5">
                    {activeMemberStatuses.map((mp) => {
                      const m = getMemberSnapshot(family, mp.userId);
                      return (
                        <MemberStatusPill
                          key={mp.id}
                          memberName={m.name}
                          colorHex={m.avatarColorHex}
                          status={parseGameStatus(mp.status)}
                          rating={mp.rating}
                          isMe={mp.userId === uid}
                        />
                      );
                    })}
                  </div>
                )}

                <div className="flex items-center justify-between gap-2 pt-0.5">
                  <div className="flex items-center gap-2 font-mono-code text-[11px]" style={{ color: 'var(--sv-on-surface-variant)' }}>
                    {prog && prog.rating > 0 && (
                      <span className="inline-flex items-center gap-0.5 font-bold" style={{ color: '#F2C94C' }}>
                        ★ {prog.rating}.0
                      </span>
                    )}
                    {game.estimatedHours > 0 && (
                      <span className="inline-flex items-center gap-1">
                        <Clock className="h-3 w-3" />~{game.estimatedHours}h
                      </span>
                    )}
                  </div>
                  <div className="flex flex-wrap justify-end gap-1">
                    {ownerUids.map((oUid) => {
                      const m = getMemberSnapshot(family, oUid);
                      return (
                        <PlayerColorBadge
                          key={oUid}
                          name={oUid === uid ? 'Você' : m.name}
                          colorHex={m.avatarColorHex}
                          compact
                        />
                      );
                    })}
                  </div>
                </div>
              </div>
            </div>
          );
        })
      )}

      {selectedGame && (
        <GameDetailBottomSheet
          game={selectedGame}
          existingProgress={progressByKey.get(selectedGame.gameKey) ?? null}
          onDismiss={() => setSelectedGameMergeKey(null)}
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
  onDismiss: () => void;
}> = ({ game, existingProgress, onDismiss }) => {
  const { state, actions } = useSquadVault();
  const [status, setStatus] = useState<GameStatus>(parseGameStatus(existingProgress?.status));
  const [rating, setRating] = useState<number>(existingProgress?.rating ?? 0);
  const [wantCoop, setWantCoop] = useState<boolean>(existingProgress?.wantCoop ?? false);
  const [review, setReview] = useState<string>(existingProgress?.review ?? '');
  const [saving, setSaving] = useState(false);
  const [confirmDelete, setConfirmDelete] = useState(false);

  const family = state.activeFamily!;
  const uid = state.currentUserId;
  const me = getMemberSnapshot(family, uid);
  const canDelete = getMemberRole(family, uid) === 'ADMIN' || game.createdByUid === uid;
  const linked = game.copies
    .map((copy) => ({ copy, acc: state.live.accounts.find((a) => a.id === copy.accountId) }))
    .filter((x): x is { copy: CatalogGame['copies'][number]; acc: NonNullable<typeof x.acc> } => Boolean(x.acc));

  const [, totalSeats] = ConcurrencyEngine.evaluateGameCopyAvailability(
    game,
    state.live.accounts,
    state.live.activeSessions,
  );

  const platformCounts = useMemo(() => {
    const map = new Map<string, number>();
    for (const copy of game.copies) {
      const acc = state.live.accounts.find((a) => a.id === copy.accountId);
      const label = acc?.platform?.trim() || copy.platform?.trim() || 'Steam';
      map.set(label, (map.get(label) ?? 0) + Math.max(1, copy.seats || 1));
    }
    return Array.from(map.entries());
  }, [game.copies, state.live.accounts]);

  const myUnlinkedAccounts = useMemo(() => {
    const linkedIds = new Set(game.copies.map((c) => c.accountId));
    return state.live.accounts.filter((a) => a.ownerId === uid && !linkedIds.has(a.id));
  }, [state.live.accounts, game.copies, uid]);

  const primaryPlatform = linked[0]?.acc.platform ?? game.copies[0]?.platform ?? null;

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
    <SquadBottomSheet title={game.title} subtitle={[...game.genres.slice(0, 2), String(game.releaseYear)].join(' · ')} onDismiss={onDismiss} fullHeight>
      <div className="flex flex-col gap-3.5 pb-2">
        <GameCoverArtwork title={game.title} coverUrl={game.coverUrl} showBottomScrim className="h-[144px] w-full rounded-[16px]">
          <div className="flex h-full flex-col justify-between p-3">
            <div className="flex items-center justify-between gap-2">
              {totalSeats > 0 && (
                <StatusPill
                  text={totalSeats === 1 ? '1 cópia na família' : `${totalSeats} cópias na família`}
                  color="#34D399"
                />
              )}
              {game.coop && <StatusPill text={`Co-op ${game.maxCoopPlayers}p`} color="#CBA6F7" />}
            </div>
            <div>
              <div className="font-display text-[17px] font-bold text-white">{game.title}</div>
              <div className="text-[11px] text-white/80">
                {game.genres.join(' · ')} {game.estimatedHours > 0 ? `· ~${game.estimatedHours}h` : ''}
              </div>
            </div>
          </div>
        </GameCoverArtwork>

        <GameInsightsSection title={game.title} platform={primaryPlatform} />

        {/* CÓPIAS NA FAMÍLIA · ONDE JOGAR */}
        <div className="flex flex-col gap-2">
          <div className="font-mono-code text-[10.5px] font-bold tracking-wider" style={{ color: 'var(--sv-on-surface-variant)' }}>
            {totalSeats > 0 ? `CÓPIAS NA FAMÍLIA (${totalSeats}) · ONDE JOGAR` : 'ONDE JOGAR AGORA'}
          </div>
          {platformCounts.length > 0 && (
            <div className="flex flex-wrap gap-1.5">
              {platformCounts.map(([platformLabel, count]) => {
                const accent = catalogPlatformAccentColor(platformLabel);
                return (
                  <span
                    key={platformLabel}
                    className="inline-flex items-center rounded-full px-2.5 py-0.5 text-[10.5px] font-semibold"
                    style={{
                      backgroundColor: `${accent}22`,
                      border: `1px solid ${accent}66`,
                      color: accent,
                    }}
                  >
                    {count}× {platformLabel}
                  </span>
                );
              })}
            </div>
          )}
          {linked.length === 0 ? (
            <div
              className="rounded-[12px] p-3 text-[11.5px]"
              style={{
                backgroundColor: 'var(--sv-bg)',
                border: '1px solid var(--sv-card-border)',
                color: 'var(--sv-on-surface-variant)',
              }}
            >
              Nenhuma conta vinculada a este jogo ainda.
            </div>
          ) : (
            linked.map(({ copy, acc }) => {
              const avail = ConcurrencyEngine.evaluateAccount(
                acc,
                state.live.activeSessions,
                state.live.queueEntries,
                uid,
              );
              const owner = getMemberSnapshot(family, acc.ownerId);
              const copyPlatform = acc.platform.trim() || copy.platform.trim() || 'Steam';
              const platformAccent = catalogPlatformAccentColor(copyPlatform);
              const myQueueIdx = avail.waitingQueue.findIndex((q) => q.userId === uid);
              const myQueueEntry = myQueueIdx >= 0 ? avail.waitingQueue[myQueueIdx] : null;
              const activeNames = avail.activeOnlineSessions
                .map((s) => firstName(getMemberSnapshot(family, s.userId).name))
                .join(', ');

              return (
                <div
                  key={`${acc.id}_${copyPlatform}`}
                  className="flex flex-col gap-2 rounded-[14px] p-3"
                  style={{ backgroundColor: 'var(--sv-bg)', border: '1px solid var(--sv-card-border)' }}
                >
                  <div className="flex items-center justify-between gap-2">
                    <div className="flex items-center gap-2 min-w-0">
                      <PlayerAvatar name={owner.name} colorHex={owner.avatarColorHex} size={32} />
                      <div className="min-w-0">
                        <div className="truncate text-[13px] font-bold">{acc.name}</div>
                        <div className="mt-0.5 flex flex-wrap items-center gap-1.5 text-[10.5px]" style={{ color: 'var(--sv-on-surface-variant)' }}>
                          <span
                            className="inline-flex items-center gap-1 rounded-[6px] px-1.5 py-0.5 text-[10px] font-semibold"
                            style={{
                              backgroundColor: `${platformAccent}22`,
                              border: `1px solid ${platformAccent}66`,
                              color: platformAccent,
                            }}
                          >
                            <PlatformIcon profile={acc.ruleProfile} size={11} color={platformAccent} />
                            {copyPlatform}
                          </span>
                          <span>
                            {firstName(owner.name)} · {copy.seats} cópia(s)
                          </span>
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
                        Você é o #{myQueueIdx + 1} na fila desta conta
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
                        Entrar na Fila ({avail.waitingQueue.length})
                      </button>
                      {avail.canCheckInOffline && (
                        <button
                          type="button"
                          onClick={() => actions.checkInAccount(acc, game.id, game.title, 60, true)}
                          className="flex h-9 items-center justify-center gap-1 rounded-[10px] px-3 text-[11.5px] font-semibold"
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
            })
          )}
          {myUnlinkedAccounts.length > 0 && (
            <div className="flex flex-col gap-1.5 pt-1">
              {myUnlinkedAccounts.map((myAcc) => (
                <button
                  key={myAcc.id}
                  type="button"
                  onClick={() => actions.linkAccountCopyToGame(game, myAcc)}
                  className="flex h-9 w-full items-center justify-center gap-1.5 rounded-[10px] px-3 text-[11.5px] font-semibold"
                  style={{ border: '1px solid var(--sv-outline)', color: 'var(--sv-on-surface)' }}
                >
                  <Plus className="h-3.5 w-3.5 shrink-0" />
                  <span className="truncate">
                    Tenho este jogo · Vincular {myAcc.name} ({myAcc.platform})
                  </span>
                </button>
              ))}
            </div>
          )}
        </div>

        {/* STATUS NA FAMÍLIA */}
        {(() => {
          const mk = canonicalCatalogMergeKey(game.title || game.gameKey);
          const famStatuses = state.live.memberGameProgress.filter((mp) => {
            const st = parseGameStatus(mp.status);
            return (
              canonicalCatalogMergeKey(mp.title || mp.gameKey) === mk &&
              (st === 'JOGANDO' || st === 'ZERADO' || st === 'PLATINADO')
            );
          });
          if (famStatuses.length === 0) return null;
          return (
            <div className="flex flex-col gap-1.5">
              <div
                className="font-mono-code text-[10.5px] font-bold tracking-wider"
                style={{ color: 'var(--sv-on-surface-variant)' }}
              >
                STATUS NA FAMÍLIA ({famStatuses.length})
              </div>
              <div className="flex flex-wrap gap-1.5">
                {famStatuses.map((mp) => {
                  const m = getMemberSnapshot(family, mp.userId);
                  return (
                    <MemberStatusPill
                      key={mp.id}
                      memberName={m.name}
                      colorHex={m.avatarColorHex}
                      status={parseGameStatus(mp.status)}
                      rating={mp.rating}
                      isMe={mp.userId === uid}
                    />
                  );
                })}
              </div>
            </div>
          );
        })()}

        {/* MEU PROGRESSO GLOBAL */}
        <div className="flex flex-col gap-2.5">
          <div className="flex items-center justify-between">
            <div className="flex items-center gap-2">
              <PlayerAvatar name={me.name} colorHex={me.avatarColorHex} size={22} />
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
              className="text-[11px] font-semibold"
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
                icon={<Icon className="h-3 w-3" />}
                onClick={() => setStatus(st)}
              />
            ))}
          </div>

          <div
            className="flex items-center justify-between rounded-[12px] px-3 py-2"
            style={{ backgroundColor: 'var(--sv-bg)', border: '1px solid var(--sv-card-border)' }}
          >
            <span className="text-[12px] font-semibold">Sua nota: {rating}/5</span>
            <div className="flex gap-1">
              {[1, 2, 3, 4, 5].map((star) => (
                <button
                  key={star}
                  type="button"
                  onClick={() => setRating((r) => (r === star ? 0 : star))}
                  className="p-0.5"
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
              className="flex items-center justify-between rounded-[12px] px-3 py-2"
              style={{ backgroundColor: 'var(--sv-bg)', border: '1px solid var(--sv-card-border)' }}
            >
              <span className="text-[12px] font-semibold">Quero jogar em Co-op</span>
              <SwitchControl checked={wantCoop} onChange={setWantCoop} />
            </div>
          )}

          <FormInput
            label={`Mini-review para a Família (${review.length}/240)`}
            value={review}
            onChange={setReview}
            placeholder="Curtiu o jogo? Deixe sua dica pro squad..."
            multiline
            rows={2}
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
            confirmDelete ? (
              <div
                className="flex flex-col gap-2 rounded-[12px] p-3"
                style={{
                  backgroundColor: 'rgba(251, 113, 133, 0.10)',
                  border: '1px solid rgba(251, 113, 133, 0.45)',
                }}
              >
                <div className="text-[12px] font-semibold" style={{ color: 'var(--sv-on-surface)' }}>
                  Tem certeza que deseja excluir "{game.title}" do catálogo da família? Seu progresso pessoal continuará preservado.
                </div>
                <div className="flex gap-2">
                  <button
                    type="button"
                    disabled={saving}
                    onClick={() => setConfirmDelete(false)}
                    className="h-9 flex-1 rounded-[10px] text-[12px] font-semibold"
                    style={{
                      backgroundColor: 'var(--sv-surface)',
                      border: '1px solid var(--sv-card-border)',
                      color: 'var(--sv-on-surface)',
                    }}
                  >
                    Cancelar
                  </button>
                  <button
                    type="button"
                    disabled={saving}
                    onClick={async () => {
                      setSaving(true);
                      try {
                        await actions.deleteCatalogGame(game);
                        onDismiss();
                      } finally {
                        setSaving(false);
                      }
                    }}
                    className="h-9 flex-1 rounded-[10px] text-[12px] font-bold"
                    style={{ backgroundColor: 'var(--sv-status-urgent)', color: '#fff' }}
                  >
                    Confirmar Exclusão
                  </button>
                </div>
              </div>
            ) : (
              <button
                type="button"
                disabled={saving}
                onClick={() => setConfirmDelete(true)}
                className="inline-flex h-10 w-full items-center justify-center gap-1.5 rounded-[12px] text-[12.5px] font-semibold transition-opacity hover:opacity-90 disabled:opacity-50"
                style={{
                  backgroundColor: 'transparent',
                  border: '1px solid rgba(251, 113, 133, 0.55)',
                  color: 'var(--sv-status-urgent)',
                }}
              >
                <Trash2 className="h-4 w-4" />
                Excluir do Catálogo
              </button>
            )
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
  const myAccounts = useMemo(
    () => state.live.accounts.filter((a) => a.ownerId === state.currentUserId),
    [state.live.accounts, state.currentUserId],
  );
  const [selectedAccountId, setSelectedAccountId] = useState<string | null>(myAccounts[0]?.id ?? null);
  const [saving, setSaving] = useState(false);

  const handleSave = async () => {
    if (!title.trim()) return;
    setSaving(true);
    try {
      const genres = genresText
        .split(',')
        .map((g) => g.trim())
        .filter(Boolean);
      const acc = myAccounts.find((a) => a.id === selectedAccountId);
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
      subtitle="Busque ou preencha manualmente"
      icon={Gamepad2}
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
            className="rounded-[12px] px-4 py-2 text-[12.5px] font-bold disabled:opacity-50"
            style={{ backgroundColor: 'var(--sv-primary)', color: 'var(--sv-on-primary)' }}
          >
            Salvar no Catálogo
          </button>
        </>
      }
    >
      <div className="flex flex-col gap-3">
        <GameDatabaseSearchSection
          selectedCoverUrl={coverUrl}
          onClearCover={() => setCoverUrl(null)}
          onSelectResult={(res, details) => {
            setTitle(res.title);
            setCoverUrl(details?.coverUrl || res.coverUrl || null);
            const gList = details?.genres?.length ? details.genres : res.prefilledGenres;
            if (gList.length > 0) setGenresText(gList.slice(0, 2).join(', '));
            if (details?.releaseYear || res.prefilledYear) setYear(details?.releaseYear ?? res.prefilledYear ?? year);
            setCoop(Boolean(details?.coop ?? res.prefilledCoop));
            if (res.prefilledHours && !hoursText) setHoursText(String(res.prefilledHours));
            if (!res.prefilledHours) {
              const resolvedSteamId = res.steamAppId || (/^\d+$/.test(res.appId) ? res.appId : null);
              gameInsightsClient
                .fetchInsights(res.title, res.sourcePlatform, resolvedSteamId)
                .then((ins) => {
                  const h = ins.timeToBeat?.normallyHours ?? ins.timeToBeat?.hastilyHours;
                  if (h) setHoursText((curr) => curr || String(Math.round(h)));
                })
                .catch(() => {});
            }
          }}
        />

        <FormInput label="Título do jogo" value={title} onChange={setTitle} placeholder="Ex: Elden Ring" maxLength={120} />

        <div className="grid grid-cols-2 gap-2">
          <FormInput label="Gênero (opc.)" value={genresText} onChange={setGenresText} placeholder="RPG, Ação" />
          <FormInput label="Horas (opc.)" value={hoursText} onChange={(v) => setHoursText(v.replace(/\D/g, ''))} placeholder="40" />
        </div>

        <label className="flex cursor-pointer items-center gap-2 text-[12px]">
          <input type="checkbox" checked={coop} onChange={(e) => setCoop(e.target.checked)} className="h-4 w-4 accent-[var(--sv-primary)]" />
          <span>Suporta Co-op (até 4 jogadores)</span>
        </label>

        {myAccounts.length > 0 && (
          <div>
            <div className="mb-1 text-[11px] font-semibold" style={{ color: 'var(--sv-on-surface-variant)' }}>
              Sua conta onde está a cópia:
            </div>
            <div className="no-scrollbar flex gap-1.5 overflow-x-auto">
              <FilterChip label="Sem vínculo" selected={selectedAccountId === null} onClick={() => setSelectedAccountId(null)} />
              {myAccounts.map((a) => (
                <FilterChip
                  key={a.id}
                  label={`${a.name} (${a.platform})`}
                  selected={selectedAccountId === a.id}
                  onClick={() => setSelectedAccountId(a.id)}
                />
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

  const consolidatedGames = useMemo(
    () => consolidateCatalogGames(state.live.games),
    [state.live.games],
  );

  const eligible = useMemo(() => {
    return consolidatedGames.filter((g) => {
      if (onlyCoop && !g.coop) return false;
      if (maxHours < 200 && g.estimatedHours > 0 && g.estimatedHours > maxHours) return false;
      if (onlyBacklog) {
        const st = parseGameStatus(progressByKey.get(g.gameKey)?.status);
        if (st !== 'BACKLOG') return false;
      }
      return true;
    });
  }, [consolidatedGames, onlyCoop, maxHours, onlyBacklog, progressByKey]);

  const spin = () => {
    if (eligible.length === 0) return;
    const idx = Math.floor(Math.random() * eligible.length);
    setPicked(eligible[idx]);
  };

  return (
    <SquadBottomSheet
      title="Roleta do Backlog"
      subtitle="Deixe a sorte escolher o próximo jogo"
      icon={Dices}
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
            className="rounded-[12px] px-4 py-2 text-[12.5px] font-bold disabled:opacity-50"
            style={{ backgroundColor: 'var(--sv-primary)', color: 'var(--sv-on-primary)' }}
          >
            Girar Roleta!
          </button>
        </>
      }
    >
      <div className="flex flex-col gap-3">
        <div className="flex gap-2">
          <FilterChip label="Só Backlog" selected={onlyBacklog} onClick={() => setOnlyBacklog((v) => !v)} />
          <FilterChip label="Só Co-op" selected={onlyCoop} onClick={() => setOnlyCoop((v) => !v)} />
        </div>

        <div>
          <div className="mb-1 text-[11px] font-semibold" style={{ color: 'var(--sv-on-surface-variant)' }}>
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

        <div className="font-mono-code text-[11px]" style={{ color: 'var(--sv-on-surface-variant)' }}>
          {eligible.length} jogo(s) elegível(is)
        </div>

        {picked && (
          <div
            className="flex items-center gap-3 rounded-[16px] p-3"
            style={{
              backgroundColor: 'var(--sv-primary-container)',
              border: '1px solid color-mix(in srgb, var(--sv-primary) 50%, transparent)',
            }}
          >
            <GameCoverArtwork title={picked.title} coverUrl={picked.coverUrl} className="h-[54px] w-[86px] shrink-0 rounded-[10px]" />
            <div className="min-w-0">
              <div className="font-mono-code text-[10px] font-bold" style={{ color: 'var(--sv-primary)' }}>
                SORTEADO!
              </div>
              <div className="font-display truncate text-[15px] font-bold">{picked.title}</div>
              <div className="truncate text-[11px]" style={{ color: 'var(--sv-on-surface-variant)' }}>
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

  const mySteamAccounts = useMemo(() => {
    const owned = state.live.accounts.filter((a) => a.ownerId === state.currentUserId);
    const steamOwned = owned.filter(
      (a) =>
        parseAccountRuleProfile(a.ruleProfile) === 'STEAM_FAMILY' ||
        a.platform.toLowerCase().includes('steam') ||
        a.platform.toLowerCase().includes('pc'),
    );
    return steamOwned.length > 0 ? steamOwned : owned;
  }, [state.live.accounts, state.currentUserId]);

  const [linkedAccountId, setLinkedAccountId] = useState<string | null>(mySteamAccounts[0]?.id ?? null);

  const existingByMergeKey = useMemo(() => {
    const map = new Map<string, CatalogGame[]>();
    for (const g of state.live.games) {
      const mKey = canonicalCatalogMergeKey(g.title || g.gameKey);
      const list = map.get(mKey) ?? [];
      list.push(g);
      map.set(mKey, list);
    }
    return map;
  }, [state.live.games]);

  const isAlreadyCovered = (g: SteamOwnedGameDto) => {
    const matches = existingByMergeKey.get(canonicalCatalogMergeKey(g.name)) ?? [];
    if (matches.length === 0) return false;
    if (!linkedAccountId) return true;
    return matches.some((m) => m.copies.some((c) => c.accountId === linkedAccountId));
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
      const actionable = list
        .filter((g) => !isAlreadyCovered(g))
        .map((g) => g.appid);
      setSelectedAppIds(new Set(actionable));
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

  useEffect(() => {
    if (owned.length > 0) {
      const actionable = owned.filter((g) => !isAlreadyCovered(g)).map((g) => g.appid);
      setSelectedAppIds(new Set(actionable));
    }
  }, [linkedAccountId]);

  const visibleOwned = owned
    .filter((g) =>
      !filterText.trim() ? true : g.name.toLowerCase().includes(filterText.trim().toLowerCase()),
    )
    .sort((a, b) => (isAlreadyCovered(a) ? 1 : 0) - (isAlreadyCovered(b) ? 1 : 0));

  const handleImport = async () => {
    const chosen = owned.filter((g) => selectedAppIds.has(g.appid));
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
      subtitle="Sincronize jogos e cópias para o catálogo"
      icon={CloudDownload}
      iconTint="#66C0F4"
      onDismiss={onDismiss}
      fullHeight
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
            disabled={selectedAppIds.size === 0 || importing}
            onClick={handleImport}
            className="rounded-[12px] px-4 py-2 text-[12.5px] font-bold disabled:opacity-50"
            style={{ backgroundColor: 'var(--sv-primary)', color: 'var(--sv-on-primary)' }}
          >
            {importing ? 'Importando...' : `Importar (${selectedAppIds.size})`}
          </button>
        </>
      }
    >
      <div className="flex flex-col gap-2.5">
        <div className="flex items-end gap-2">
          <FormInput
            label="SteamID64 (17 dígitos)"
            value={steamId}
            onChange={(v) => setSteamId(v.replace(/\D/g, '').slice(0, 17))}
            placeholder="76561198000000000"
            className="flex-1"
          />
          <button
            type="button"
            disabled={loading}
            onClick={() => fetchLibrary(steamId)}
            className="h-10 shrink-0 rounded-[12px] px-3.5 text-[12px] font-bold"
            style={{ backgroundColor: '#66C0F4', color: '#0B1416' }}
          >
            {loading ? <Loader2 className="h-4 w-4 animate-spin" /> : 'Buscar'}
          </button>
        </div>

        <div>
          <div className="mb-1 text-[11px] font-semibold" style={{ color: 'var(--sv-on-surface-variant)' }}>
            Vincular cópias à sua conta:
          </div>
          {mySteamAccounts.length > 0 ? (
            <div className="no-scrollbar flex gap-1.5 overflow-x-auto">
              {mySteamAccounts.map((a) => (
                <FilterChip key={a.id} label={a.name} selected={linkedAccountId === a.id} onClick={() => setLinkedAccountId(a.id)} />
              ))}
              <FilterChip label="Sem vínculo" selected={linkedAccountId === null} onClick={() => setLinkedAccountId(null)} />
            </div>
          ) : (
            <div
              className="rounded-[10px] p-2.5 text-[11px]"
              style={{ backgroundColor: 'var(--sv-bg)', border: '1px solid var(--sv-card-border)', color: 'var(--sv-on-surface-variant)' }}
            >
              Cadastre sua conta Steam na aba Contas para vincular suas cópias automaticamente (ou importe sem vínculo).
            </div>
          )}
        </div>

        <button
          type="button"
          onClick={() => actions.syncSteamPlaytime()}
          className="flex h-9 w-full items-center justify-center gap-1.5 rounded-[10px] text-[11.5px] font-semibold"
          style={{ border: '1px solid var(--sv-outline)', color: 'var(--sv-on-surface)' }}
        >
          <RefreshCw className={`h-3.5 w-3.5 ${state.isSyncingSteam ? 'animate-spin' : ''}`} />
          Sincronizar também horas jogadas recentes (Ranking)
        </button>

        {error && (
          <div
            className="rounded-[10px] p-2.5 text-[11.5px]"
            style={{ backgroundColor: 'var(--sv-error-container)', color: 'var(--sv-on-error-container)' }}
          >
            {error}
          </div>
        )}

        {owned.length > 0 && (
          <>
            <SquadSearchBar
              value={filterText}
              onChange={setFilterText}
              placeholder={`Filtrar ${owned.length} jogos da Steam...`}
            />
            <div className="flex items-center justify-between text-[11px]">
              <span style={{ color: 'var(--sv-on-surface-variant)' }}>{visibleOwned.length} listado(s)</span>
              <div className="flex gap-2">
                <button
                  type="button"
                  onClick={() =>
                    setSelectedAppIds(new Set(visibleOwned.filter((g) => !isAlreadyCovered(g)).map((g) => g.appid)))
                  }
                  className="font-semibold"
                  style={{ color: 'var(--sv-primary)' }}
                >
                  Todos ({visibleOwned.filter((g) => !isAlreadyCovered(g)).length})
                </button>
                <button
                  type="button"
                  onClick={() => setSelectedAppIds(new Set())}
                  className="font-semibold"
                  style={{ color: 'var(--sv-on-surface-variant)' }}
                >
                  Limpar
                </button>
              </div>
            </div>

            <div className="flex flex-col gap-1.5">
              {visibleOwned.map((g) => {
                const matches = existingByMergeKey.get(canonicalCatalogMergeKey(g.name)) ?? [];
                const alreadyLinked = isAlreadyCovered(g);
                const linkOnly = matches.length > 0 && !alreadyLinked;
                const checked = selectedAppIds.has(g.appid);
                const hrs = Math.floor((g.playtime_forever || 0) / 60);

                return (
                  <div
                    key={g.appid}
                    onClick={() => {
                      if (alreadyLinked) return;
                      setSelectedAppIds((prev) => {
                        const next = new Set(prev);
                        if (next.has(g.appid)) next.delete(g.appid);
                        else next.add(g.appid);
                        return next;
                      });
                    }}
                    className={`flex items-center gap-2 rounded-[11px] p-2 ${alreadyLinked ? 'opacity-55' : 'cursor-pointer'}`}
                    style={{ backgroundColor: 'var(--sv-bg)', border: '1px solid var(--sv-card-border)' }}
                  >
                    <img
                      src={g.cover_url || `https://shared.fastly.steamstatic.com/store_item_assets/steam/apps/${g.appid}/header.jpg`}
                      alt={g.name}
                      className="h-8 w-16 shrink-0 rounded-[6px] object-cover"
                    />
                    <div className="min-w-0 flex-1">
                      <div className="truncate text-[12px] font-semibold">{g.name}</div>
                      <div className="truncate text-[10px]" style={{ color: linkOnly ? 'var(--sv-primary)' : 'var(--sv-on-surface-variant)' }}>
                        {linkOnly
                          ? 'Já no catálogo · adicionar cópia desta conta'
                          : hrs > 0
                            ? `${hrs}h jogadas na Steam`
                            : 'Ainda não jogado'}
                      </div>
                    </div>
                    {alreadyLinked ? (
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
