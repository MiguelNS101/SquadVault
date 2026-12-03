import React, { useEffect, useMemo, useState } from 'react';
import {
  Flame,
  FolderPlus,
  Gift,
  Plus,
  RefreshCw,
  Trash2,
  TrendingDown,
  Wallet,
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
  EmptyModuleState,
  FilterChip,
  FormInput,
  GameCoverArtwork,
  PlayerAvatar,
  SquadBottomSheet,
  SquadCard,
  StatusPill,
} from '../components/Common';
import { GameDatabaseSearchSection } from '../components/GameDatabaseSearchSection';
import { WishlistInsightsBottomSheet } from '../components/GameInsightsSection';
import {
  SplitDistributionSection,
  equalizePercentsHamilton,
  parsePercentMap,
} from '../components/SplitDistributionSection';

export const WishlistsScreen: React.FC<{ onCreateFamily: () => void }> = ({ onCreateFamily }) => {
  const { state, actions } = useSquadVault();
  const [selectedFolderKey, setSelectedFolderKey] = useState<string>('AUTO');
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
  const [confirmDeletePersonalFolder, setConfirmDeletePersonalFolder] = useState<PersonalWishlistFolder | null>(null);
  const [confirmDeletePersonalItem, setConfirmDeletePersonalItem] = useState<{
    folder: PersonalWishlistFolder;
    itemId: string;
    title: string;
  } | null>(null);
  const [confirmDeleteFamilyFolder, setConfirmDeleteFamilyFolder] = useState<WishlistFolder | null>(null);
  const [confirmDeleteFamilyItem, setConfirmDeleteFamilyItem] = useState<WishlistItem | null>(null);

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
  const displayedItems = onlyDeals
    ? folderItems.filter((it) => {
        const q = steamQuotes[it.id];
        const radar = WishlistEngine.evaluatePriceRadar(it);
        return Boolean(q?.isOnSale || radar.isAtOrBelowTarget || radar.isHistoricLow);
      })
    : folderItems;

  const totalPersonalCount = state.personalWishlists.reduce((s, f) => s + f.items.length, 0);

  return (
    <div className="flex flex-col gap-4 p-6 pb-10">
      {/* Desktop Top Folder & Actions Bar */}
      <div className="flex flex-wrap items-center justify-between gap-3">
        <div className="flex flex-wrap items-center gap-1.5">
          {visibleFamilyFolders.map((folder) => {
            const count = state.live.wishlistItems.filter((i) => i.folderId === folder.id).length;
            const sel = activeFolderKey === folder.id;
            return (
              <button
                key={folder.id}
                type="button"
                onClick={() => setSelectedFolderKey(folder.id)}
                className="inline-flex shrink-0 items-center gap-1.5 rounded-[11px] px-3.5 py-2 text-[12.5px] font-semibold transition-all hover:brightness-110"
                style={{
                  backgroundColor: sel ? 'var(--sv-primary-container)' : 'var(--sv-surface)',
                  border: `1px solid ${sel ? 'var(--sv-primary)' : 'var(--sv-card-border)'}`,
                  color: sel ? 'var(--sv-primary)' : 'var(--sv-on-surface-variant)',
                }}
              >
                <span>{folder.emoji}</span>
                <span>{folder.name}</span>
                <span className="font-mono-code text-[11px] opacity-80">({count})</span>
              </button>
            );
          })}

          <button
            type="button"
            onClick={() => setSelectedFolderKey('PERSONAL')}
            className="inline-flex shrink-0 items-center gap-1.5 rounded-[11px] px-3.5 py-2 text-[12.5px] font-semibold transition-all hover:brightness-110"
            style={{
              backgroundColor: activeFolderKey === 'PERSONAL' ? 'var(--sv-primary-container)' : 'var(--sv-surface)',
              border: `1px solid ${activeFolderKey === 'PERSONAL' ? 'var(--sv-primary)' : 'var(--sv-card-border)'}`,
              color: activeFolderKey === 'PERSONAL' ? 'var(--sv-primary)' : 'var(--sv-on-surface-variant)',
            }}
          >
            <span>⭐ Pessoal</span>
            <span className="font-mono-code text-[11px] opacity-80">({totalPersonalCount})</span>
          </button>

          <button
            type="button"
            onClick={() => setShowCreateFolder(activeFolderKey === 'PERSONAL' || !family ? 'PERSONAL' : 'FAMILY')}
            className="inline-flex shrink-0 items-center gap-1.5 rounded-[11px] px-3 py-2 text-[12px] font-semibold transition-all hover:brightness-110"
            style={{
              backgroundColor: 'var(--sv-surface)',
              border: '1px dashed var(--sv-outline)',
              color: 'var(--sv-primary)',
            }}
          >
            <FolderPlus className="h-3.5 w-3.5" />
            Nova Pasta
          </button>
        </div>

        {/* Contextual Actions when viewing a Family Folder */}
        {activeFolderKey !== 'PERSONAL' && family && activeFamilyFolder && (
          <div className="flex flex-wrap items-center gap-2">
            <div className="mr-1 flex -space-x-1.5">
              {activeFamilyFolder.participantUids.slice(0, 5).map((pUid) => {
                const m = getMemberSnapshot(family, pUid);
                return <PlayerAvatar key={pUid} name={m.name} colorHex={m.avatarColorHex} size={28} />;
              })}
            </div>
            <FilterChip
              label="Radar Steam"
              selected={false}
              icon={<RefreshCw className={`h-3.5 w-3.5 ${checkingRadar ? 'animate-spin' : ''}`} />}
              onClick={() => runSteamRadar(true)}
            />
            <FilterChip
              label={onlyDeals ? 'Só Promos' : 'Todos'}
              selected={onlyDeals}
              accentColor="#34D399"
              onClick={() => setOnlyDeals((v) => !v)}
            />
            <button
              type="button"
              onClick={() => setShowAddItemFolderId(activeFamilyFolder.id)}
              className="inline-flex h-9 items-center gap-1.5 rounded-[11px] px-4 text-[12.5px] font-bold transition-opacity hover:opacity-90"
              style={{ backgroundColor: 'var(--sv-primary)', color: 'var(--sv-on-primary)' }}
            >
              <Plus className="h-4 w-4" />
              Adicionar Jogo
            </button>
            {(isAdmin || activeFamilyFolder.createdByUid === uid) && (
              <button
                type="button"
                title="Excluir esta lista"
                onClick={() => setConfirmDeleteFamilyFolder(activeFamilyFolder)}
                className="inline-flex h-9 w-9 items-center justify-center rounded-[11px] transition-colors hover:bg-white/10"
                style={{
                  backgroundColor: 'var(--sv-surface)',
                  border: '1px solid rgba(251,113,133,0.4)',
                  color: 'var(--sv-status-urgent)',
                }}
              >
                <Trash2 className="h-4 w-4" />
              </button>
            )}
          </div>
        )}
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
              <SquadCard key={folder.id} className="flex flex-col gap-3">
                <div className="flex items-center justify-between gap-2">
                  <div className="flex min-w-0 items-center gap-2.5">
                    <div
                      className="flex h-10 w-10 shrink-0 items-center justify-center rounded-[12px] text-[20px]"
                      style={{ backgroundColor: 'var(--sv-bg)', border: '1px solid var(--sv-card-border)' }}
                    >
                      {folder.emoji}
                    </div>
                    <div className="min-w-0">
                      <div className="font-display truncate text-[15px] font-bold">{folder.name}</div>
                      <div className="text-[11px]" style={{ color: 'var(--sv-on-surface-variant)' }}>
                        {folder.items.length} descoberta(s) pessoal(is)
                      </div>
                    </div>
                  </div>
                  <div className="flex items-center gap-1.5">
                    <button
                      type="button"
                      onClick={() => setShowAddPersonalFolder(folder)}
                      className="inline-flex items-center gap-1 rounded-[10px] px-3 py-1.5 text-[12px] font-bold transition-opacity hover:opacity-90"
                      style={{ backgroundColor: 'var(--sv-primary-container)', color: 'var(--sv-primary)' }}
                    >
                      <Plus className="h-3.5 w-3.5" />
                      Jogo
                    </button>
                    <button
                      type="button"
                      title="Excluir pasta pessoal"
                      onClick={() => setConfirmDeletePersonalFolder(folder)}
                      className="flex h-8 w-8 items-center justify-center rounded-[9px] transition-colors hover:bg-white/10"
                      style={{
                        border: '1px solid rgba(251,113,133,0.35)',
                        color: 'var(--sv-status-urgent)',
                      }}
                    >
                      <Trash2 className="h-3.5 w-3.5" />
                    </button>
                  </div>
                </div>

                {folder.items.length === 0 ? (
                  <div
                    className="rounded-[12px] p-4 text-center text-[12px]"
                    style={{ backgroundColor: 'var(--sv-bg)', color: 'var(--sv-on-surface-variant)' }}
                  >
                    Nenhum jogo salvo nesta pasta ainda.
                  </div>
                ) : (
                  <div className="flex flex-col gap-1.5">
                    {folder.items.map((it) => (
                      <div
                        key={it.id}
                        onClick={() =>
                          setInsightsTarget({ title: it.title, platform: it.platform, coverUrl: it.coverUrl })
                        }
                        className="group/row flex cursor-pointer items-center gap-3 rounded-[11px] p-2 text-left transition-colors hover:bg-white/5"
                        style={{ backgroundColor: 'var(--sv-bg)', border: '1px solid var(--sv-card-border)' }}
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
                        <button
                          type="button"
                          title="Remover jogo da pasta"
                          onClick={(e) => {
                            e.stopPropagation();
                            setConfirmDeletePersonalItem({ folder, itemId: it.id, title: it.title });
                          }}
                          className="flex h-7 w-7 shrink-0 items-center justify-center rounded-lg opacity-65 transition-opacity hover:bg-white/10 hover:opacity-100"
                          style={{ color: 'var(--sv-status-urgent)' }}
                        >
                          <Trash2 className="h-3.5 w-3.5" />
                        </button>
                      </div>
                    ))}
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
              className="flex w-full items-center justify-between rounded-[14px] px-4 py-3 text-left transition-all hover:brightness-105"
              style={{
                backgroundColor: 'var(--sv-success-container)',
                border: '1px solid rgba(52,211,153,0.45)',
                color: 'var(--sv-status-available)',
              }}
            >
              <span className="text-[13px] font-bold">
                🔥 {liveOnSaleCount} jogo(s) desta lista em promoção na Steam agora!
              </span>
              <span className="font-mono-code text-[11.5px] font-semibold underline">
                {onlyDeals ? 'Mostrar todos os jogos' : 'Filtrar só promoções'}
              </span>
            </button>
          )}

          {displayedItems.length === 0 ? (
            <EmptyModuleState
              icon={Gift}
              title={onlyDeals ? 'Nenhuma promoção ativa nesta lista' : 'Lista vazia'}
              subtitle={
                onlyDeals
                  ? 'Desative o filtro Promos para ver todos os jogos monitorados.'
                  : 'Adicione jogos para o squad votar no hype e monitorar o menor preço histórico.'
              }
              ctaLabel={onlyDeals ? 'Mostrar Todos' : 'Descobrir e Adicionar Jogo'}
              onCta={() =>
                onlyDeals ? setOnlyDeals(false) : setShowAddItemFolderId(activeFamilyFolder.id)
              }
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

                const votersLine = Object.entries(item.votes ?? {})
                  .map(([vUid, rawV]) => {
                    const meta = WISHLIST_VOTE_META[rawV as WishlistVote];
                    if (!meta) return null;
                    return `${meta.emoji} ${firstName(getMemberSnapshot(family, vUid).name)}`;
                  })
                  .filter(Boolean)
                  .join('  ·  ');

                return (
                  <SquadCard
                    key={item.id}
                    highlightBorder={isDeal ? 'rgba(52,211,153,0.55)' : null}
                    className="group flex h-full flex-col justify-between gap-3 overflow-hidden p-0!"
                  >
                    <div className="flex flex-col gap-3">
                      {/* Visual Cover Banner clickable -> Insights */}
                      <div
                        onClick={() =>
                          setInsightsTarget({ title: item.title, platform: item.platform, coverUrl: item.coverUrl })
                        }
                        className="cursor-pointer"
                      >
                        <GameCoverArtwork
                          title={item.title}
                          coverUrl={quote?.coverUrl || item.coverUrl}
                          showBottomScrim
                          className="h-[136px] w-full"
                        >
                          <div className="flex h-full flex-col justify-between p-3">
                            <div className="flex flex-wrap items-center justify-between gap-1.5">
                              <div className="flex flex-wrap items-center gap-1">
                                <StatusPill text={item.platform} color="#66C0F4" />
                                {quote?.isOnSale && <StatusPill text={`-${quote.discountPercent}% Steam`} color="#34D399" />}
                                {status === 'BOUGHT' && <StatusPill text="Comprado" color="#34D399" />}
                                {status === 'CROWDFUNDING' && <StatusPill text="Em Vaquinha" color="#CBA6F7" />}
                              </div>
                              <div className="flex items-center gap-1">
                                <span
                                  className="font-mono-code rounded-[8px] px-2 py-0.5 text-[10.5px] font-bold text-white"
                                  style={{ backgroundColor: 'rgba(14,16,24,0.72)' }}
                                >
                                  Hype {WishlistEngine.hypeScore(item)}
                                </span>
                                {(isAdmin || item.addedByUid === uid) && (
                                  <button
                                    type="button"
                                    title="Excluir da wishlist"
                                    onClick={(e) => {
                                      e.stopPropagation();
                                      setConfirmDeleteFamilyItem(item);
                                    }}
                                    className="flex h-6 w-6 items-center justify-center rounded-[7px] transition-colors hover:brightness-125"
                                    style={{
                                      backgroundColor: 'rgba(14,16,24,0.78)',
                                      color: '#FB7185',
                                    }}
                                  >
                                    <Trash2 className="h-3.5 w-3.5" />
                                  </button>
                                )}
                              </div>
                            </div>

                            <div>
                              <div className="font-display line-clamp-1 text-[15px] font-bold text-white drop-shadow">
                                {item.title}
                              </div>
                              <div className="text-[11px] text-white/75">
                                Indicado por {firstName(adder.name)}
                              </div>
                            </div>
                          </div>
                        </GameCoverArtwork>
                      </div>

                      <div className="flex flex-col gap-2.5 px-3.5">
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
                              <span className="font-display text-[16px] font-bold" style={{ color: 'var(--sv-status-available)' }}>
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
                            <div className="text-[12px] font-bold">
                              {radar.isAtOrBelowTarget
                                ? `Abaixo do preço alvo! (${formatBrlCents(item.estimatedPriceCents)})`
                                : `Menor histórico registrado (${formatBrlCents(item.estimatedPriceCents)})`}
                            </div>
                            {item.lowestHistoryCents > 0 && (
                              <div className="font-mono-code text-[10.5px] opacity-80">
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
                              <span className="font-display text-[15.5px] font-bold">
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
                            className="rounded-[12px] px-2.5 py-2 text-[11.5px]"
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
                                className="flex flex-col items-center rounded-[11px] py-1.5 transition-all hover:brightness-110"
                                style={{
                                  backgroundColor: active ? `${col}24` : 'var(--sv-bg)',
                                  border: `1px solid ${active ? col : 'var(--sv-card-border)'}`,
                                }}
                              >
                                <span className="text-[12.5px] font-bold" style={{ color: active ? col : 'var(--sv-on-surface)' }}>
                                  {meta.emoji} {counts[v]}
                                </span>
                                <span className="text-[9.5px]" style={{ color: 'var(--sv-on-surface-variant)' }}>
                                  {meta.label}
                                </span>
                              </button>
                            );
                          })}
                        </div>

                        {votersLine && (
                          <div className="line-clamp-1 text-[11px]" style={{ color: 'var(--sv-on-surface-variant)' }}>
                            {votersLine}
                          </div>
                        )}
                      </div>
                    </div>

                    {/* Footer Actions */}
                    <div className="px-3.5 pb-3.5">
                      {status === 'OPEN' ? (
                        <div className="flex gap-1.5">
                          <button
                            type="button"
                            onClick={() =>
                              setInsightsTarget({ title: item.title, platform: item.platform, coverUrl: item.coverUrl })
                            }
                            className="flex h-9 items-center justify-center gap-1 rounded-[10px] px-2.5 text-[11.5px] font-semibold transition-colors hover:bg-white/5"
                            style={{ border: '1px solid var(--sv-outline)', color: 'var(--sv-on-surface)' }}
                          >
                            <TrendingDown className="h-3.5 w-3.5" />
                            Preços & Tempo
                          </button>
                          <button
                            type="button"
                            onClick={() => setCrowdfundItem(item)}
                            className="flex h-9 flex-1 items-center justify-center gap-1.5 rounded-[10px] text-[12px] font-bold transition-opacity hover:opacity-90"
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
                          className="flex h-9 w-full items-center justify-center rounded-[10px] text-[12px] font-bold transition-opacity hover:opacity-90"
                          style={{ backgroundColor: 'var(--sv-primary-container)', color: 'var(--sv-primary)' }}
                        >
                          Em vaquinha ativa no Financeiro →
                        </button>
                      ) : (
                        <button
                          type="button"
                          onClick={() =>
                            setInsightsTarget({ title: item.title, platform: item.platform, coverUrl: item.coverUrl })
                          }
                          className="h-9 w-full rounded-[10px] text-[12px] font-semibold transition-colors hover:bg-white/5"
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

      {/* Dialogs */}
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

      {confirmDeletePersonalFolder && (
        <ConfirmDialog
          title="Excluir pasta pessoal?"
          message={`A pasta "${confirmDeletePersonalFolder.emoji} ${confirmDeletePersonalFolder.name}" e todos os ${confirmDeletePersonalFolder.items.length} item(ns) salvos nela serão removidos permanentemente.`}
          confirmLabel="Excluir Pasta"
          onConfirm={() => actions.deletePersonalWishlistFolder(confirmDeletePersonalFolder)}
          onDismiss={() => setConfirmDeletePersonalFolder(null)}
        />
      )}

      {confirmDeletePersonalItem && (
        <ConfirmDialog
          title="Remover jogo da lista?"
          message={`Deseja remover "${confirmDeletePersonalItem.title}" da pasta "${confirmDeletePersonalItem.folder.name}"?`}
          confirmLabel="Remover"
          onConfirm={() =>
            actions.removePersonalWishlistItem(
              confirmDeletePersonalItem.folder,
              confirmDeletePersonalItem.itemId,
              confirmDeletePersonalItem.title,
            )
          }
          onDismiss={() => setConfirmDeletePersonalItem(null)}
        />
      )}

      {confirmDeleteFamilyFolder && (
        <ConfirmDialog
          title="Excluir lista da família?"
          message={`Tem certeza que deseja excluir a lista "${confirmDeleteFamilyFolder.emoji} ${confirmDeleteFamilyFolder.name}"? Os itens que você pode gerenciar dentro dela também serão removidos.`}
          confirmLabel="Excluir Lista"
          onConfirm={async () => {
            await actions.deleteFamilyWishlistFolder(confirmDeleteFamilyFolder);
            setSelectedFolderKey('AUTO');
          }}
          onDismiss={() => setConfirmDeleteFamilyFolder(null)}
        />
      )}

      {confirmDeleteFamilyItem && (
        <ConfirmDialog
          title="Excluir jogo da wishlist?"
          message={`Deseja remover "${confirmDeleteFamilyItem.title}" da wishlist da família?`}
          confirmLabel="Excluir Item"
          onConfirm={() => actions.deleteWishlistItem(confirmDeleteFamilyItem)}
          onDismiss={() => setConfirmDeleteFamilyItem(null)}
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
      size="sm"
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
      <div className="flex flex-col gap-3.5">
        <div className="grid grid-cols-4 gap-2.5">
          <FormInput label="Emoji" value={emoji} onChange={setEmoji} maxLength={4} />
          <FormInput label="Nome da lista" value={name} onChange={setName} placeholder="Ex: Lançamentos 2026" maxLength={50} className="col-span-3" />
        </div>

        {mode === 'FAMILY' && (
          <>
            <div className="flex gap-2">
              <FilterChip label="Família Inteira" selected={scope === 'FAMILY'} onClick={() => setScope('FAMILY')} />
              <FilterChip label="Subgrupo" selected={scope === 'SHARED'} onClick={() => setScope('SHARED')} />
            </div>
            {scope === 'SHARED' && (
              <div className="grid grid-cols-2 gap-2">
                {members.map((m) => (
                  <label
                    key={m.uid}
                    className="flex cursor-pointer items-center gap-2 rounded-[10px] px-2.5 py-2 text-[12px]"
                    style={{ backgroundColor: 'var(--sv-bg)', border: '1px solid var(--sv-card-border)' }}
                  >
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
                    <span className="truncate">{m.name}</span>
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
      subtitle="Busque o jogo para preencher preço, menor histórico e capa automaticamente"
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
            Adicionar à Lista
          </button>
        </>
      }
    >
      <div className="grid grid-cols-1 gap-5 md:grid-cols-2">
        <div>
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
        </div>

        <div className="flex flex-col gap-3">
          <FormInput label="Título do jogo" value={title} onChange={setTitle} placeholder="Ex: Hades II" maxLength={120} />
          <FormInput label="Plataforma" value={platform} onChange={setPlatform} placeholder="Steam, PlayStation, Switch..." maxLength={40} />
          <div className="grid grid-cols-3 gap-2">
            <FormInput label="Atual (R$)" value={estBrl} onChange={setEstBrl} placeholder="149,90" />
            <FormInput label="Alvo (R$)" value={targetBrl} onChange={setTargetBrl} placeholder="99,90" />
            <FormInput label="Histórico (R$)" value={lowBrl} onChange={setLowBrl} placeholder="79,90" />
          </div>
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
      <div className="grid grid-cols-1 gap-5 md:grid-cols-2">
        <div className="flex flex-col gap-3.5">
          <div className="flex items-center gap-3 rounded-[13px] p-2.5" style={{ backgroundColor: 'var(--sv-bg)', border: '1px solid var(--sv-card-border)' }}>
            <GameCoverArtwork title={item.title} coverUrl={item.coverUrl} className="h-12 w-20 shrink-0 rounded-[8px]" />
            <div className="min-w-0">
              <div className="font-display truncate text-[14px] font-bold">{item.title}</div>
              <div className="text-[11px]" style={{ color: 'var(--sv-on-surface-variant)' }}>
                {item.platform}
              </div>
            </div>
          </div>

          <FormInput label="Valor total (R$)" value={totalBrl} onChange={setTotalBrl} placeholder="199,90" />

          <div>
            <div className="mb-1.5 text-[11.5px] font-semibold" style={{ color: 'var(--sv-on-surface-variant)' }}>
              Conta de destino:
            </div>
            {state.live.accounts.length === 0 ? (
              <div className="text-[12px]" style={{ color: 'var(--sv-error)' }}>
                Cadastre ao menos uma conta compartilhada primeiro.
              </div>
            ) : (
              <div className="flex flex-wrap gap-1.5">
                {state.live.accounts.map((a) => (
                  <FilterChip key={a.id} label={a.name} selected={targetAccountId === a.id} onClick={() => setTargetAccountId(a.id)} />
                ))}
              </div>
            )}
          </div>

          <div>
            <div className="mb-1.5 text-[11.5px] font-semibold" style={{ color: 'var(--sv-on-surface-variant)' }}>
              Quem vai comprar (recebe no Acerto):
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
