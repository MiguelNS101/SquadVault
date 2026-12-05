import React, { useEffect, useMemo, useState } from 'react';
import {
  Flame,
  FolderOpen,
  FolderPlus,
  Gift,
  Plus,
  RefreshCw,
  Star,
  Trash2,
  TrendingDown,
  Wallet,
  X,
} from 'lucide-react';
import { formatBrlCents, parseBrlToCents } from '../domain/settlementEngine';
import { WishlistEngine } from '../domain/wishlistEngine';
import {
  gameDatabaseClient,
  gameInsightsClient,
  type SteamPromoQuote,
} from '../services/remoteClients';
import { useSquadVault } from '../store/useSquadVault';
import {
  WISHLIST_VOTE_META,
  type PersonalWishlistFolder,
  type WishlistFolder,
  type WishlistItem,
  type WishlistScope,
  type WishlistVote,
  firstName,
  getAllFamilyMembers,
  getMemberRole,
  getMemberSnapshot,
  parseWishlistItemStatus,
  parseWishlistScope,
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
  SquadSearchBar,
  StatusPill,
} from '../components/Common';
import {
  DesktopSelectDropdown,
  PLAYER_SCOPE_ALL,
  PlayerColorBadge,
  PlayerScopeDropdown,
  type DesktopDropdownOption,
  type PlayerScopeFilter,
} from '../components/PlayerColorComponents';
import { GameDatabaseSearchSection } from '../components/GameDatabaseSearchSection';
import { WishlistInsightsBottomSheet } from '../components/GameInsightsSection';
import {
  SplitDistributionSection,
  equalizePercentsHamilton,
  parsePercentMap,
} from '../components/SplitDistributionSection';
import { hexToRgba } from '../theme/themes';

export const WishlistsScreen: React.FC<{ onCreateFamily: () => void }> = ({ onCreateFamily }) => {
  const { state, actions } = useSquadVault();
  const [selectedFolderKey, setSelectedFolderKey] = useState<string>('AUTO');
  const [searchQuery, setSearchQuery] = useState('');
  const [playerScope, setPlayerScope] = useState<PlayerScopeFilter>(PLAYER_SCOPE_ALL);
  const [onlyDeals, setOnlyDeals] = useState(false);
  const [steamQuotes, setSteamQuotes] = useState<Record<string, SteamPromoQuote>>({});
  const [checkingRadar, setCheckingRadar] = useState(false);

  const [showCreateFolder, setShowCreateFolder] = useState<'FAMILY' | 'PERSONAL' | null>(null);
  const [showAddItemFolderId, setShowAddItemFolderId] = useState<string | null>(null);
  const [showAddPersonalFolder, setShowAddPersonalFolder] = useState<PersonalWishlistFolder | null>(null);
  const [crowdfundItem, setCrowdfundItem] = useState<WishlistItem | null>(null);
  const [insightsTarget, setInsightsTarget] = useState<{
    title: string;
    platform: string;
    coverUrl?: string | null;
  } | null>(null);
  const [pendingDelete, setPendingDelete] = useState<
    | { kind: 'personal_folder'; folder: PersonalWishlistFolder }
    | { kind: 'personal_item'; folder: PersonalWishlistFolder; itemId: string; title: string }
    | { kind: 'family_folder'; folder: WishlistFolder }
    | { kind: 'family_item'; item: WishlistItem }
    | null
  >(null);

  const family = state.activeFamily;
  const uid = state.currentUserId;
  const isAdmin = family ? getMemberRole(family, uid) === 'ADMIN' : false;

  const visibleFamilyFolders = useMemo(() => {
    return state.live.wishlistFolders.filter((f) => {
      if (parseWishlistScope(f.scope) === 'FAMILY') return true;
      return f.createdByUid === uid || f.participantUids.includes(uid);
    });
  }, [state.live.wishlistFolders, uid]);

  const activeFolderKey = useMemo(() => {
    if (selectedFolderKey === 'PERSONAL') return 'PERSONAL';
    if (selectedFolderKey !== 'AUTO' && visibleFamilyFolders.some((f) => f.id === selectedFolderKey)) {
      return selectedFolderKey;
    }
    return visibleFamilyFolders[0]?.id ?? (family ? 'NO_FOLDER' : 'PERSONAL');
  }, [selectedFolderKey, visibleFamilyFolders, family]);

  const activeFamilyFolder = visibleFamilyFolders.find((f) => f.id === activeFolderKey) ?? null;

  const folderItems = useMemo(() => {
    if (!activeFamilyFolder) return [];
    return state.live.wishlistItems
      .filter((it) => it.folderId === activeFamilyFolder.id)
      .sort((a, b) => WishlistEngine.hypeScore(b) - WishlistEngine.hypeScore(a));
  }, [state.live.wishlistItems, activeFamilyFolder]);

  const runSteamRadar = async (force = false) => {
    const byId: Record<string, string> = {};
    for (const it of folderItems) {
      const p = it.platform.toLowerCase();
      if (p.includes('steam') || p.includes('pc') || p.includes('multi')) {
        byId[it.id] = it.title;
      }
    }
    if (Object.keys(byId).length === 0) return;
    setCheckingRadar(true);
    try {
      const quotes = await gameDatabaseClient.checkSteamPromosBatch(byId, force);
      setSteamQuotes((prev) => ({ ...prev, ...quotes }));
    } finally {
      setCheckingRadar(false);
    }
  };

  useEffect(() => {
    if (folderItems.length > 0) {
      runSteamRadar(false);
    }
  }, [activeFolderKey, folderItems.length]);

  const liveOnSaleCount = folderItems.filter((it) => steamQuotes[it.id]?.isOnSale).length;
  const hasWishlistFilter =
    searchQuery.trim().length > 0 || playerScope.kind !== 'all' || onlyDeals;

  const displayedItems = useMemo(() => {
    const q = searchQuery.trim().toLowerCase();
    return folderItems.filter((it) => {
      const relatedUids = new Set<string>([
        ...(it.addedByUid ? [it.addedByUid] : []),
        ...Object.keys(it.votes ?? {}),
      ]);
      if (playerScope.kind === 'mine' && !relatedUids.has(uid)) return false;
      if (playerScope.kind === 'friends' && !Array.from(relatedUids).some((u) => u !== uid)) return false;
      if (playerScope.kind === 'specific' && !relatedUids.has(playerScope.uid)) return false;

      if (q) {
        const matchesMember =
          family !== null &&
          Array.from(relatedUids).some((u) =>
            getMemberSnapshot(family, u).name.toLowerCase().includes(q),
          );
        if (
          !it.title.toLowerCase().includes(q) &&
          !it.platform.toLowerCase().includes(q) &&
          !matchesMember
        ) {
          return false;
        }
      }

      if (onlyDeals) {
        const quote = steamQuotes[it.id];
        const radar = WishlistEngine.evaluatePriceRadar(it);
        if (!quote?.isOnSale && !radar.isAtOrBelowTarget && !radar.isHistoricLow) return false;
      }
      return true;
    });
  }, [folderItems, searchQuery, playerScope, onlyDeals, steamQuotes, family, uid]);

  const totalPersonalCount = state.personalWishlists.reduce((s, f) => s + f.items.length, 0);
  const dealItemsCount = useMemo(
    () =>
      folderItems.filter((it) => {
        const quote = steamQuotes[it.id];
        const radar = WishlistEngine.evaluatePriceRadar(it);
        return Boolean(quote?.isOnSale || radar.isAtOrBelowTarget || radar.isHistoricLow);
      }).length,
    [folderItems, steamQuotes],
  );
  const crowdfundingCount = useMemo(
    () => folderItems.filter((it) => parseWishlistItemStatus(it.status) === 'CROWDFUNDING').length,
    [folderItems],
  );

  const folderDropdownOptions = useMemo<DesktopDropdownOption[]>(() => {
    const opts: DesktopDropdownOption[] = visibleFamilyFolders.map((folder) => {
      const count = state.live.wishlistItems.filter((i) => i.folderId === folder.id).length;
      return {
        value: folder.id,
        label: `${folder.emoji} ${folder.name}`,
        badge: String(count),
      };
    });
    opts.push({
      value: 'PERSONAL',
      label: '⭐ Wishlist Pessoal',
      dotColor: '#F2C94C',
      badge: String(totalPersonalCount),
    });
    return opts;
  }, [visibleFamilyFolders, state.live.wishlistItems, totalPersonalCount]);

  return (
    <div className="flex flex-col gap-5 p-6 pb-10">
      {/* Desktop KPI Strip */}
      <div className="grid grid-cols-2 gap-3 lg:grid-cols-4">
        <DesktopKpiCard
          icon={Gift}
          label={activeFolderKey === 'PERSONAL' ? 'Descobertas Pessoais' : 'Jogos na Lista'}
          value={String(activeFolderKey === 'PERSONAL' ? totalPersonalCount : folderItems.length)}
          subtitle={
            activeFolderKey === 'PERSONAL'
              ? `${state.personalWishlists.length} pasta(s) privada(s)`
              : activeFamilyFolder
                ? `${activeFamilyFolder.emoji} ${activeFamilyFolder.name}`
                : 'Crie sua primeira lista'
          }
        />
        <DesktopKpiCard
          icon={Flame}
          label="Em Promo / Alvo"
          value={String(dealItemsCount)}
          subtitle={liveOnSaleCount > 0 ? `${liveOnSaleCount} ao vivo na Steam` : 'Radar Steam monitorando'}
          accentColor="#34D399"
        />
        <DesktopKpiCard
          icon={Wallet}
          label="Em Vaquinha"
          value={String(crowdfundingCount)}
          subtitle="Rateios ativos desta lista"
          accentColor="#CBA6F7"
        />
        <DesktopKpiCard
          icon={Star}
          label="Listas Pessoais"
          value={String(totalPersonalCount)}
          subtitle={`${state.personalWishlists.length} pasta(s) na sua conta`}
          accentColor="#F2C94C"
        />
      </div>

      {/* Unified Desktop Toolbar */}
      <div className="flex flex-wrap items-center justify-between gap-3">
        <div className="flex flex-wrap items-center gap-2">
          <DesktopSelectDropdown
            value={activeFolderKey === 'NO_FOLDER' ? '' : activeFolderKey}
            options={folderDropdownOptions}
            placeholder="Selecionar lista"
            icon={<FolderOpen className="h-3.5 w-3.5" />}
            onChange={(val) => setSelectedFolderKey(val)}
          />

          {activeFolderKey !== 'PERSONAL' && family && activeFamilyFolder && (
            <>
              <SquadSearchBar
                value={searchQuery}
                onChange={setSearchQuery}
                placeholder="Buscar jogo, plataforma ou amigo..."
                className="w-full sm:w-[250px]"
              />
              <PlayerScopeDropdown
                family={family}
                currentUserId={uid}
                selected={playerScope}
                onSelect={setPlayerScope}
              />
              <FilterChip
                label={onlyDeals ? 'Promos & Alvo' : 'Promos'}
                selected={onlyDeals}
                accentColor="#34D399"
                icon={<Flame className="h-3.5 w-3.5" />}
                onClick={() => setOnlyDeals((v) => !v)}
              />
              <FilterChip
                label="Radar Steam"
                selected={false}
                icon={<RefreshCw className={`h-3.5 w-3.5 ${checkingRadar ? 'animate-spin' : ''}`} />}
                onClick={() => runSteamRadar(true)}
              />
              {hasWishlistFilter && (
                <button
                  type="button"
                  onClick={() => {
                    setSearchQuery('');
                    setPlayerScope(PLAYER_SCOPE_ALL);
                    setOnlyDeals(false);
                  }}
                  className="inline-flex h-10 items-center gap-1 rounded-[12px] px-2.5 text-[11.5px] font-semibold transition-colors hover:bg-white/10"
                  style={{ color: 'var(--sv-on-surface-variant)' }}
                >
                  <X className="h-3.5 w-3.5" />
                  Limpar
                </button>
              )}
            </>
          )}
        </div>

        <div className="flex flex-wrap items-center gap-2">
          {activeFolderKey !== 'PERSONAL' && family && activeFamilyFolder && (
            <div className="mr-1 hidden -space-x-1.5 md:flex">
              {activeFamilyFolder.participantUids.slice(0, 5).map((pUid) => {
                const m = getMemberSnapshot(family, pUid);
                return <PlayerAvatar key={pUid} name={m.name} colorHex={m.avatarColorHex} size={28} />;
              })}
            </div>
          )}

          <button
            type="button"
            onClick={() => setShowCreateFolder(activeFolderKey === 'PERSONAL' || !family ? 'PERSONAL' : 'FAMILY')}
            className="inline-flex h-10 items-center gap-1.5 rounded-[12px] px-3.5 text-[12px] font-semibold transition-colors hover:brightness-110"
            style={{
              backgroundColor: 'var(--sv-surface)',
              border: '1px solid var(--sv-card-border)',
              color: 'var(--sv-on-surface)',
            }}
          >
            <FolderPlus className="h-4 w-4" style={{ color: 'var(--sv-primary)' }} />
            Nova Pasta
          </button>

          {activeFolderKey !== 'PERSONAL' && family && activeFamilyFolder && (
            <>
              {(isAdmin || activeFamilyFolder.createdByUid === uid) && (
                <button
                  type="button"
                  title="Excluir pasta da família"
                  onClick={() => setPendingDelete({ kind: 'family_folder', folder: activeFamilyFolder })}
                  className="inline-flex h-10 w-10 items-center justify-center rounded-[12px] transition-colors hover:bg-black/15"
                  style={{
                    backgroundColor: 'var(--sv-surface)',
                    border: '1px solid rgba(251, 113, 133, 0.42)',
                    color: 'var(--sv-status-urgent)',
                  }}
                >
                  <Trash2 className="h-4 w-4" />
                </button>
              )}
              <button
                type="button"
                onClick={() => setShowAddItemFolderId(activeFamilyFolder.id)}
                className="inline-flex h-10 items-center gap-1.5 rounded-[12px] px-4 text-[12.5px] font-bold transition-opacity hover:opacity-90"
                style={{ backgroundColor: 'var(--sv-primary)', color: 'var(--sv-on-primary)' }}
              >
                <Plus className="h-4 w-4" />
                Adicionar Jogo
              </button>
            </>
          )}
        </div>
      </div>

      {/* PERSONAL MODE */}
      {activeFolderKey === 'PERSONAL' ? (
        state.personalWishlists.length === 0 ? (
          <EmptyModuleState
            icon={Gift}
            title="Sua Wishlist Pessoal está vazia"
            subtitle="Crie listas privadas sincronizadas na sua conta em todas as famílias."
            ctaLabel="Criar Pasta Pessoal"
            onCta={() => setShowCreateFolder('PERSONAL')}
          />
        ) : (
          <div className="grid grid-cols-1 gap-4 lg:grid-cols-2">
            {state.personalWishlists.map((folder) => (
              <SquadCard key={folder.id} className="flex flex-col gap-2.5">
                <div className="flex items-center justify-between gap-2">
                  <div className="flex min-w-0 items-center gap-2.5">
                    <span className="text-[20px]">{folder.emoji}</span>
                    <div className="min-w-0">
                      <div className="truncate text-[14.5px] font-bold">{folder.name}</div>
                      <div className="text-[11px]" style={{ color: 'var(--sv-on-surface-variant)' }}>
                        {folder.items.length} descoberta(s) pessoal(is)
                      </div>
                    </div>
                  </div>
                  <div className="flex items-center gap-1.5">
                    <button
                      type="button"
                      onClick={() => setShowAddPersonalFolder(folder)}
                      className="rounded-[10px] px-3 py-1.5 text-[11.5px] font-bold"
                      style={{ backgroundColor: 'var(--sv-primary-container)', color: 'var(--sv-primary)' }}
                    >
                      + Jogo
                    </button>
                    <button
                      type="button"
                      title="Excluir pasta pessoal"
                      onClick={() => setPendingDelete({ kind: 'personal_folder', folder })}
                      className="rounded-lg p-1.5 transition-colors hover:bg-black/15"
                      style={{ color: 'var(--sv-status-urgent)' }}
                    >
                      <Trash2 className="h-4 w-4" />
                    </button>
                  </div>
                </div>

                {folder.items.length > 0 ? (
                  <div className="flex flex-col divide-y" style={{ borderColor: 'var(--sv-card-border)' }}>
                    {folder.items.map((it) => (
                      <div
                        key={it.id}
                        className="flex items-center gap-2 py-2.5"
                        style={{ borderColor: 'var(--sv-card-border)' }}
                      >
                        <button
                          type="button"
                          onClick={() =>
                            setInsightsTarget({ title: it.title, platform: it.platform, coverUrl: it.coverUrl })
                          }
                          className="flex min-w-0 flex-1 items-center gap-2.5 text-left hover:opacity-90"
                        >
                          <GameCoverArtwork
                            title={it.title}
                            coverUrl={it.coverUrl}
                            className="h-10 w-[68px] shrink-0 rounded-[8px]"
                          />
                          <div className="min-w-0 flex-1">
                            <div className="truncate text-[13px] font-semibold">{it.title}</div>
                            <div className="text-[11px]" style={{ color: 'var(--sv-on-surface-variant)' }}>
                              {it.platform}
                            </div>
                          </div>
                          <span className="font-mono-code shrink-0 text-[12px] font-bold" style={{ color: 'var(--sv-status-available)' }}>
                            {it.estimatedPriceCents > 0 ? formatBrlCents(it.estimatedPriceCents) : 'Sem preço'}
                          </span>
                        </button>
                        <button
                          type="button"
                          title="Remover item pessoal"
                          onClick={() =>
                            setPendingDelete({
                              kind: 'personal_item',
                              folder,
                              itemId: it.id,
                              title: it.title,
                            })
                          }
                          className="shrink-0 rounded-lg p-1.5 transition-colors hover:bg-black/15"
                          style={{ color: 'var(--sv-status-urgent)' }}
                        >
                          <Trash2 className="h-3.5 w-3.5" />
                        </button>
                      </div>
                    ))}
                  </div>
                ) : (
                  <div
                    className="rounded-[12px] px-3 py-4 text-center text-[12px]"
                    style={{ backgroundColor: 'var(--sv-bg)', color: 'var(--sv-on-surface-variant)' }}
                  >
                    Pasta vazia — clique em <strong>+ Jogo</strong> para salvar jogos nesta lista privada.
                  </div>
                )}
              </SquadCard>
            ))}
          </div>
        )
      ) : !family ? (
        <EmptyModuleState
          icon={Gift}
          title="Nenhuma família ativa"
          subtitle="Crie uma família para montar wishlists compartilhadas com votação de hype."
          ctaLabel="Criar Família"
          onCta={onCreateFamily}
        />
      ) : !activeFamilyFolder ? (
        <EmptyModuleState
          icon={Gift}
          title="Nenhuma lista da família ainda"
          subtitle="Crie uma lista compartilhada para o grupo votar nos próximos jogos e abrir vaquinha."
          ctaLabel="Nova Lista da Família"
          onCta={() => setShowCreateFolder('FAMILY')}
        />
      ) : (
        <>
          {/* Live Steam Promo Banner */}
          {liveOnSaleCount > 0 && (
            <button
              type="button"
              onClick={() => setOnlyDeals((v) => !v)}
              className="flex w-full items-center justify-between rounded-[14px] px-4 py-3 text-left transition-colors hover:brightness-110"
              style={{
                backgroundColor: 'var(--sv-success-container)',
                border: '1px solid rgba(52,211,153,0.45)',
                color: 'var(--sv-status-available)',
              }}
            >
              <span className="text-[12.5px] font-bold">
                🔥 {liveOnSaleCount} jogo(s) em promoção ao vivo na Steam agora!
              </span>
              <span className="font-mono-code text-[11px] font-bold underline">
                {onlyDeals ? 'Mostrar todos' : 'Filtrar promoções'}
              </span>
            </button>
          )}

          {displayedItems.length === 0 ? (
            <EmptyModuleState
              icon={Gift}
              title={hasWishlistFilter ? 'Nenhum item encontrado' : 'Lista vazia'}
              subtitle={
                hasWishlistFilter
                  ? 'Nenhum jogo corresponde aos filtros selecionados.'
                  : 'Adicione jogos para o squad votar no hype e monitorar o menor preço histórico.'
              }
              ctaLabel={hasWishlistFilter ? 'Limpar Filtros' : 'Descobrir e Adicionar Jogo'}
              onCta={() => {
                if (hasWishlistFilter) {
                  setSearchQuery('');
                  setPlayerScope(PLAYER_SCOPE_ALL);
                  setOnlyDeals(false);
                } else {
                  setShowAddItemFolderId(activeFamilyFolder.id);
                }
              }}
            />
          ) : (
            <div className="grid grid-cols-1 gap-4 md:grid-cols-2 xl:grid-cols-3">
              {displayedItems.map((item) => {
              const quote = steamQuotes[item.id];
              const radar = WishlistEngine.evaluatePriceRadar(item);
              const counts = WishlistEngine.voteCounts(item);
              const myVote = (item.votes?.[uid] ?? null) as WishlistVote | null;
              const status = parseWishlistItemStatus(item.status);
              const adder = getMemberSnapshot(family, item.addedByUid);
              const isDeal = Boolean(quote?.isOnSale || radar.isAtOrBelowTarget || radar.isHistoricLow);
              const voterEntries = Object.entries(item.votes ?? {}).filter(
                ([, rawV]) => Boolean(WISHLIST_VOTE_META[rawV as WishlistVote]),
              );

              return (
                <SquadCard
                  key={item.id}
                  highlightBorder={
                    isDeal ? 'rgba(52,211,153,0.6)' : hexToRgba(adder.avatarColorHex || '#CBA6F7', 0.45)
                  }
                  className="flex flex-col gap-2.5"
                >
                  {/* Header clickable -> Insights */}
                  <div className="flex items-start gap-2.5">
                    <div
                      onClick={() =>
                        setInsightsTarget({ title: item.title, platform: item.platform, coverUrl: item.coverUrl })
                      }
                      className="flex min-w-0 flex-1 cursor-pointer gap-2.5"
                    >
                      <GameCoverArtwork
                        title={item.title}
                        coverUrl={quote?.coverUrl || item.coverUrl}
                        className="h-16 w-24 shrink-0 rounded-[12px]"
                      />
                      <div className="min-w-0 flex-1">
                        <div className="font-display line-clamp-2 text-[14px] font-bold leading-snug">
                          {item.title}
                        </div>
                        <div className="mt-1 flex flex-wrap items-center gap-1">
                          <StatusPill text={item.platform} color="#66C0F4" />
                          {quote?.isOnSale && <StatusPill text={`-${quote.discountPercent}% Steam`} color="#34D399" />}
                          {status === 'BOUGHT' && <StatusPill text="Comprado" color="#34D399" />}
                        </div>
                        <div className="mt-1.5">
                          <PlayerColorBadge
                            name={item.addedByUid === uid ? 'Você' : adder.name}
                            colorHex={adder.avatarColorHex}
                            prefix="Por"
                            compact
                          />
                        </div>
                      </div>
                    </div>
                    {(isAdmin || item.addedByUid === uid) && (
                      <button
                        type="button"
                        title="Remover da wishlist"
                        onClick={() => setPendingDelete({ kind: 'family_item', item })}
                        className="shrink-0 rounded-lg p-1.5 transition-colors hover:bg-black/15"
                        style={{ color: 'var(--sv-status-urgent)' }}
                      >
                        <Trash2 className="h-3.5 w-3.5" />
                      </button>
                    )}
                  </div>

                  {/* 4-State Price Radar Box */}
                  {quote?.isOnSale ? (
                    <div
                      className="rounded-[12px] p-2.5"
                      style={{
                        backgroundColor: 'var(--sv-success-container)',
                        border: '1px solid rgba(52,211,153,0.45)',
                      }}
                    >
                      <div className="text-[11px] font-bold" style={{ color: 'var(--sv-status-available)' }}>
                        🔥 Promo ao vivo na Steam: -{quote.discountPercent}% OFF
                      </div>
                      <div className="mt-0.5 flex flex-wrap items-baseline gap-2">
                        <span className="font-display text-[15px] font-bold" style={{ color: 'var(--sv-status-available)' }}>
                          {formatBrlCents(quote.finalPriceCents)}
                        </span>
                        <span className="font-mono-code text-[11px] line-through opacity-70">
                          {formatBrlCents(quote.originalPriceCents)}
                        </span>
                        {item.targetPriceCents > 0 && quote.finalPriceCents <= item.targetPriceCents && (
                          <span className="text-[10.5px] font-bold" style={{ color: 'var(--sv-status-available)' }}>
                            · Abaixo do alvo!
                          </span>
                        )}
                      </div>
                    </div>
                  ) : radar.isAtOrBelowTarget || radar.isHistoricLow ? (
                    <div
                      className="rounded-[12px] p-2.5"
                      style={{
                        backgroundColor: 'var(--sv-success-container)',
                        border: '1px solid rgba(52,211,153,0.4)',
                        color: 'var(--sv-status-available)',
                      }}
                    >
                      <div className="text-[11.5px] font-bold">
                        {radar.isAtOrBelowTarget
                          ? `Abaixo do preço alvo! (${formatBrlCents(item.estimatedPriceCents)})`
                          : `Menor histórico registrado (${formatBrlCents(item.estimatedPriceCents)})`}
                      </div>
                      {item.lowestHistoryCents > 0 && (
                        <div className="font-mono-code text-[10px] opacity-80">
                          Menor histórico: {formatBrlCents(item.lowestHistoryCents)}
                        </div>
                      )}
                    </div>
                  ) : (quote && quote.finalPriceCents > 0) || item.estimatedPriceCents > 0 ? (
                    <div
                      className="rounded-[12px] p-2.5"
                      style={{ backgroundColor: 'var(--sv-bg)', border: '1px solid var(--sv-card-border)' }}
                    >
                      <div className="font-mono-code text-[9.5px]" style={{ color: 'var(--sv-on-surface-variant)' }}>
                        {quote && quote.finalPriceCents > 0 ? 'PREÇO STEAM BR (AO VIVO)' : 'PREÇO INFORMADO'}
                      </div>
                      <div className="mt-0.5 flex flex-wrap items-baseline gap-2">
                        <span className="font-display text-[14.5px] font-bold">
                          {formatBrlCents(
                            quote && quote.finalPriceCents > 0 ? quote.finalPriceCents : item.estimatedPriceCents,
                          )}
                        </span>
                        {item.targetPriceCents > 0 && (
                          <span className="font-mono-code text-[10.5px]" style={{ color: 'var(--sv-on-surface-variant)' }}>
                            · Alvo: {formatBrlCents(item.targetPriceCents)}
                          </span>
                        )}
                      </div>
                    </div>
                  ) : (
                    <div
                      className="rounded-[12px] px-2.5 py-2 text-[11px]"
                      style={{ backgroundColor: 'var(--sv-bg)', color: 'var(--sv-on-surface-variant)' }}
                    >
                      Preço automático indisponível ({item.platform})
                      {item.targetPriceCents > 0 ? ` · Alvo: ${formatBrlCents(item.targetPriceCents)}` : ''}
                    </div>
                  )}

                  {/* 3 Interactive Hype Vote Tiles */}
                  <div className="grid grid-cols-3 gap-1.5">
                    {(['FIRE', 'UP', 'EYES'] as WishlistVote[]).map((v) => {
                      const meta = WISHLIST_VOTE_META[v];
                      const active = myVote === v;
                      const col = v === 'FIRE' ? '#F2C94C' : v === 'UP' ? '#CBA6F7' : '#94A3B8';
                      return (
                        <button
                          key={v}
                          type="button"
                          onClick={() => actions.toggleWishlistVote(item, v)}
                          className="flex flex-col items-center rounded-[11px] py-1.5 transition-colors"
                          style={{
                            backgroundColor: active ? `${col}24` : 'var(--sv-bg)',
                            border: `1px solid ${active ? col : 'var(--sv-card-border)'}`,
                          }}
                        >
                          <span className="text-[12px] font-bold" style={{ color: active ? col : 'var(--sv-on-surface)' }}>
                            {meta.emoji} {counts[v]}
                          </span>
                          <span className="text-[9.5px]" style={{ color: 'var(--sv-on-surface-variant)' }}>
                            {meta.label}
                          </span>
                        </button>
                      );
                    })}
                  </div>

                  {voterEntries.length > 0 && (
                    <div className="flex flex-wrap gap-1.5">
                      {voterEntries.map(([vUid, rawV]) => {
                        const meta = WISHLIST_VOTE_META[rawV as WishlistVote];
                        const voter = getMemberSnapshot(family, vUid);
                        return (
                          <PlayerColorBadge
                            key={vUid}
                            name={vUid === uid ? 'Você' : voter.name}
                            colorHex={voter.avatarColorHex}
                            prefix={meta.emoji}
                            compact
                          />
                        );
                      })}
                    </div>
                  )}

                  {/* Footer Actions */}
                  <div className="mt-auto pt-1">
                    {status === 'OPEN' ? (
                      <div className="flex gap-1.5">
                        <button
                          type="button"
                          onClick={() =>
                            setInsightsTarget({ title: item.title, platform: item.platform, coverUrl: item.coverUrl })
                          }
                          className="flex h-9 items-center justify-center gap-1 rounded-[10px] px-2.5 text-[11px] font-semibold transition-colors hover:bg-white/5"
                          style={{ border: '1px solid var(--sv-outline)', color: 'var(--sv-on-surface)' }}
                        >
                          <TrendingDown className="h-3.5 w-3.5" />
                          Preços & Tempo
                        </button>
                        <button
                          type="button"
                          onClick={() => setCrowdfundItem(item)}
                          className="flex h-9 flex-1 items-center justify-center gap-1.5 rounded-[10px] text-[11.5px] font-bold transition-colors hover:brightness-110"
                          style={{
                            backgroundColor: 'var(--sv-primary-container)',
                            border: '1px solid color-mix(in srgb, var(--sv-primary) 50%, transparent)',
                            color: 'var(--sv-primary)',
                          }}
                        >
                          <Wallet className="h-3.5 w-3.5" />
                          Abrir Vaquinha
                        </button>
                      </div>
                    ) : status === 'CROWDFUNDING' ? (
                      <button
                        type="button"
                        onClick={() => actions.selectTab('SETTLEMENT')}
                        className="flex h-9 w-full items-center justify-center rounded-[10px] text-[11.5px] font-bold"
                        style={{ backgroundColor: 'var(--sv-primary-container)', color: 'var(--sv-primary)' }}
                      >
                        Em vaquinha ativa na aba Vaquinha →
                      </button>
                    ) : (
                      <button
                        type="button"
                        onClick={() =>
                          setInsightsTarget({ title: item.title, platform: item.platform, coverUrl: item.coverUrl })
                        }
                        className="h-9 w-full rounded-[10px] text-[11.5px] font-semibold"
                        style={{ border: '1px solid var(--sv-outline)' }}
                      >
                        Ver Jogadores & Tempo
                      </button>
                    )}
                  </div>
                </SquadCard>
              );
            })}
            </div>
          )}
        </>
      )}

      {/* Sheets */}
      {showCreateFolder && (
        <CreateWishlistFolderSheet
          mode={showCreateFolder}
          onDismiss={() => setShowCreateFolder(null)}
        />
      )}

      {showAddItemFolderId && (
        <AddWishlistItemSheet
          onSave={async (title, platform, est, target, low, cover) => {
            await actions.addWishlistItem(showAddItemFolderId, title, platform, est, target, low, cover);
            setShowAddItemFolderId(null);
          }}
          onDismiss={() => setShowAddItemFolderId(null)}
        />
      )}

      {showAddPersonalFolder && (
        <AddWishlistItemSheet
          onSave={async (title, platform, est, target, low, cover) => {
            await actions.addPersonalWishlistItem(showAddPersonalFolder, {
              title,
              platform,
              estimatedPriceCents: est,
              targetPriceCents: target,
              lowestHistoryCents: low,
              coverUrl: cover,
            });
            setShowAddPersonalFolder(null);
          }}
          onDismiss={() => setShowAddPersonalFolder(null)}
        />
      )}

      {crowdfundItem && (
        <StartCrowdfundSheet item={crowdfundItem} onDismiss={() => setCrowdfundItem(null)} />
      )}

      {insightsTarget && (
        <WishlistInsightsBottomSheet
          title={insightsTarget.title}
          platform={insightsTarget.platform}
          coverUrl={insightsTarget.coverUrl}
          onDismiss={() => setInsightsTarget(null)}
        />
      )}

      {pendingDelete && (
        <ConfirmDialog
          title={
            pendingDelete.kind === 'personal_folder'
              ? 'Excluir pasta pessoal?'
              : pendingDelete.kind === 'personal_item'
                ? 'Remover item pessoal?'
                : pendingDelete.kind === 'family_folder'
                  ? 'Excluir lista da família?'
                  : 'Remover da wishlist?'
          }
          message={
            pendingDelete.kind === 'personal_folder'
              ? `Tem certeza que deseja excluir a pasta "${pendingDelete.folder.name}" e todos os seus itens pessoais?`
              : pendingDelete.kind === 'personal_item'
                ? `Remover "${pendingDelete.title}" da pasta "${pendingDelete.folder.name}"?`
                : pendingDelete.kind === 'family_folder'
                  ? `Tem certeza que deseja excluir a lista "${pendingDelete.folder.name}" da família e os jogos vinculados?`
                  : `Tem certeza que deseja remover "${pendingDelete.item.title}" da lista da família?`
          }
          confirmLabel="Excluir"
          onConfirm={async () => {
            const target = pendingDelete;
            if (target.kind === 'personal_folder') {
              await actions.deletePersonalWishlistFolder(target.folder);
            } else if (target.kind === 'personal_item') {
              await actions.removePersonalWishlistItem(target.folder, target.itemId, target.title);
            } else if (target.kind === 'family_folder') {
              await actions.deleteFamilyWishlistFolder(target.folder);
              setSelectedFolderKey('AUTO');
            } else {
              await actions.deleteWishlistItem(target.item);
            }
          }}
          onDismiss={() => setPendingDelete(null)}
        />
      )}
    </div>
  );
};

const CreateWishlistFolderSheet: React.FC<{
  mode: 'FAMILY' | 'PERSONAL';
  onDismiss: () => void;
}> = ({ mode, onDismiss }) => {
  const { state, actions } = useSquadVault();
  const [emoji, setEmoji] = useState(mode === 'PERSONAL' ? '⭐' : '🎯');
  const [name, setName] = useState('');
  const [scope, setScope] = useState<WishlistScope>('FAMILY');
  const members = getAllFamilyMembers(state.activeFamily);
  const [participants, setParticipants] = useState<string[]>(members.map((m) => m.uid));
  const [saving, setSaving] = useState(false);

  const handleSave = async () => {
    if (!name.trim()) return;
    setSaving(true);
    try {
      if (mode === 'PERSONAL') {
        await actions.createPersonalWishlistFolder(name, emoji);
      } else {
        await actions.createFamilyWishlistFolder(name, emoji, scope, participants);
      }
      onDismiss();
    } finally {
      setSaving(false);
    }
  };

  return (
    <SquadBottomSheet
      title={mode === 'PERSONAL' ? 'Nova Pasta Pessoal' : 'Nova Lista da Família'}
      subtitle="Organize jogos desejados por tema ou subgrupo"
      icon={FolderPlus}
      onDismiss={onDismiss}
      footer={
        <>
          <button type="button" onClick={onDismiss} className="px-3 py-2 text-[12.5px]" style={{ color: 'var(--sv-on-surface-variant)' }}>
            Cancelar
          </button>
          <button
            type="button"
            disabled={!name.trim() || saving}
            onClick={handleSave}
            className="rounded-[12px] px-4 py-2 text-[12.5px] font-bold disabled:opacity-50"
            style={{ backgroundColor: 'var(--sv-primary)', color: 'var(--sv-on-primary)' }}
          >
            Criar Pasta
          </button>
        </>
      }
    >
      <div className="flex flex-col gap-3">
        <div className="grid grid-cols-4 gap-2">
          <FormInput label="Emoji" value={emoji} onChange={setEmoji} maxLength={4} />
          <FormInput label="Nome da lista" value={name} onChange={setName} placeholder="Ex: Lançamentos 2026" maxLength={50} className="col-span-3" />
        </div>

        {mode === 'FAMILY' && (
          <>
            <div className="flex gap-2">
              <FilterChip label="Família" selected={scope === 'FAMILY'} onClick={() => setScope('FAMILY')} />
              <FilterChip label="Subgrupo" selected={scope === 'SHARED'} onClick={() => setScope('SHARED')} />
            </div>
            {scope === 'SHARED' && (
              <div className="flex flex-col gap-1.5">
                {members.map((m) => (
                  <label key={m.uid} className="flex cursor-pointer items-center gap-2 text-[12px]">
                    <input
                      type="checkbox"
                      checked={participants.includes(m.uid)}
                      onChange={() =>
                        setParticipants((prev) =>
                          prev.includes(m.uid) ? prev.filter((x) => x !== m.uid) : [...prev, m.uid],
                        )
                      }
                      className="h-4 w-4 accent-[var(--sv-primary)]"
                    />
                    <span>{m.name}</span>
                  </label>
                ))}
              </div>
            )}
          </>
        )}
      </div>
    </SquadBottomSheet>
  );
};

const AddWishlistItemSheet: React.FC<{
  onSave: (
    title: string,
    platform: string,
    estimatedCents: number,
    targetCents: number,
    lowestCents: number,
    coverUrl: string | null,
  ) => Promise<void>;
  onDismiss: () => void;
}> = ({ onSave, onDismiss }) => {
  const [title, setTitle] = useState('');
  const [platform, setPlatform] = useState('Steam');
  const [estBrl, setEstBrl] = useState('');
  const [targetBrl, setTargetBrl] = useState('');
  const [lowBrl, setLowBrl] = useState('');
  const [coverUrl, setCoverUrl] = useState<string | null>(null);
  const [saving, setSaving] = useState(false);

  const centsToInput = (c: number) => (c / 100).toFixed(2).replace('.', ',');

  return (
    <SquadBottomSheet
      size="lg"
      title="Adicionar à Wishlist"
      subtitle="Busque o jogo para preencher preço e capa"
      icon={Flame}
      onDismiss={onDismiss}
      footer={
        <>
          <button type="button" onClick={onDismiss} className="px-3 py-2 text-[12.5px]" style={{ color: 'var(--sv-on-surface-variant)' }}>
            Cancelar
          </button>
          <button
            type="button"
            disabled={!title.trim() || saving}
            onClick={async () => {
              setSaving(true);
              try {
                await onSave(
                  title.trim(),
                  platform.trim() || 'Steam',
                  parseBrlToCents(estBrl),
                  parseBrlToCents(targetBrl),
                  parseBrlToCents(lowBrl),
                  coverUrl,
                );
              } finally {
                setSaving(false);
              }
            }}
            className="rounded-[12px] px-4 py-2 text-[12.5px] font-bold disabled:opacity-50"
            style={{ backgroundColor: 'var(--sv-primary)', color: 'var(--sv-on-primary)' }}
          >
            Adicionar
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
            setPlatform(res.sourcePlatform);
            setCoverUrl(details?.coverUrl || res.coverUrl || null);
            if (res.priceCentsBrl !== null && res.priceCentsBrl > 0) {
              setEstBrl(centsToInput(res.priceCentsBrl));
            }
            gameInsightsClient
              .fetchInsights(res.title, res.sourcePlatform, /^\d+$/.test(res.appId) ? res.appId : null)
              .then((ins) => {
                if (ins.itad?.current?.priceCents) {
                  setEstBrl((c) => c || centsToInput(ins.itad!.current!.priceCents));
                }
                if (ins.itad?.lowest?.priceCents) {
                  setLowBrl(centsToInput(ins.itad.lowest.priceCents));
                }
              })
              .catch(() => {});
          }}
        />
        <FormInput label="Título do jogo" value={title} onChange={setTitle} placeholder="Ex: Hades II" maxLength={120} />
        <FormInput label="Plataforma" value={platform} onChange={setPlatform} placeholder="Steam, PlayStation, Switch..." maxLength={40} />
        <div className="grid grid-cols-3 gap-2">
          <FormInput label="Atual (R$)" value={estBrl} onChange={setEstBrl} placeholder="149,90" />
          <FormInput label="Alvo (R$)" value={targetBrl} onChange={setTargetBrl} placeholder="99,90" />
          <FormInput label="Histórico (R$)" value={lowBrl} onChange={setLowBrl} placeholder="79,90" />
        </div>
      </div>
    </SquadBottomSheet>
  );
};

const StartCrowdfundSheet: React.FC<{ item: WishlistItem; onDismiss: () => void }> = ({ item, onDismiss }) => {
  const { state, actions } = useSquadVault();
  const members = getAllFamilyMembers(state.activeFamily);
  const [totalBrl, setTotalBrl] = useState(
    item.estimatedPriceCents > 0 ? (item.estimatedPriceCents / 100).toFixed(2).replace('.', ',') : '',
  );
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
    totalCents > 0 &&
    Boolean(targetAccountId) &&
    selectedUids.length > 0 &&
    (!useCustomPct || pctCheck.isValid);

  const handleCreate = async () => {
    if (!canSubmit) return;
    setSaving(true);
    try {
      await actions.startCrowdfund(
        item,
        targetAccountId,
        buyerId,
        totalCents,
        selectedUids,
        useCustomPct ? pctCheck.map : null,
      );
      onDismiss();
    } finally {
      setSaving(false);
    }
  };

  return (
    <SquadBottomSheet
      size="lg"
      title="Levar para Vaquinha"
      subtitle={item.title}
      icon={Wallet}
      onDismiss={onDismiss}
      footer={
        <>
          <button type="button" onClick={onDismiss} className="px-3 py-2 text-[12.5px]" style={{ color: 'var(--sv-on-surface-variant)' }}>
            Cancelar
          </button>
          <button
            type="button"
            disabled={!canSubmit || saving}
            onClick={handleCreate}
            className="rounded-[12px] px-4 py-2 text-[12.5px] font-bold disabled:opacity-50"
            style={{ backgroundColor: 'var(--sv-primary)', color: 'var(--sv-on-primary)' }}
          >
            Criar Vaquinha
          </button>
        </>
      }
    >
      <div className="flex flex-col gap-3">
        <FormInput label="Valor total (R$)" value={totalBrl} onChange={setTotalBrl} placeholder="199,90" />

        <div>
          <div className="mb-1 text-[11px] font-semibold" style={{ color: 'var(--sv-on-surface-variant)' }}>
            Conta de destino:
          </div>
          {state.live.accounts.length === 0 ? (
            <div className="text-[11.5px]" style={{ color: 'var(--sv-error)' }}>
              Cadastre ao menos uma conta compartilhada primeiro.
            </div>
          ) : (
            <div className="no-scrollbar flex gap-1.5 overflow-x-auto">
              {state.live.accounts.map((a) => (
                <FilterChip key={a.id} label={a.name} selected={targetAccountId === a.id} onClick={() => setTargetAccountId(a.id)} />
              ))}
            </div>
          )}
        </div>

        <div>
          <div className="mb-1 text-[11px] font-semibold" style={{ color: 'var(--sv-on-surface-variant)' }}>
            Quem vai comprar (recebe no Acerto):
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
