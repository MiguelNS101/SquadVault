import React, { useMemo, useState } from 'react';
import {
  MessageCircle,
  Newspaper,
  PenSquare,
  Play,
  CheckCircle2,
  Search,
  Send,
  Sparkles,
  Star,
  Trash2,
  Trophy,
  Users,
  X,
} from 'lucide-react';
import {
  EmptyModuleState,
  FilterChip,
  FormInput,
  GameCoverArtwork,
  PlayerAvatar,
  RichChatText,
  SquadBottomSheet,
  SquadCard,
  SquadSearchBar,
  StatusPill,
} from '../components/Common';
import {
  PLAYER_SCOPE_ALL,
  PlayerColorBadge,
  PlayerFilterBar,
  type PlayerScopeFilter,
} from '../components/PlayerColorComponents';
import { GameDatabaseSearchSection } from '../components/GameDatabaseSearchSection';
import { useSquadVault } from '../store/useSquadVault';
import { hexToRgba } from '../theme/themes';
import {
  GAME_STATUS_LABELS,
  type GameStatus,
  type SocialPost,
  type SocialPostType,
  getMemberRole,
  getMemberSnapshot,
  normalizeGameKey,
  parseGameStatus,
  parseSocialPostType,
  socialReviewPostId,
  tsToMillis,
} from '../types/models';

type FeedFilter = 'ALL' | 'REVIEWS' | 'TEXT' | 'MINE';

const FEED_REACTION_EMOJIS = ['❤️', '🔥', '😂', '👏', '🎮'];
const ALL_GAME_STATUSES: GameStatus[] = ['JOGANDO', 'ZERADO', 'PLATINADO', 'BACKLOG', 'DROPADO'];

function formatRelativeTime(millis: number | null): string {
  if (!millis || millis <= 0) return 'agora';
  const diffSec = Math.max(0, Math.floor((Date.now() - millis) / 1000));
  if (diffSec < 60) return 'agora';
  if (diffSec < 3600) return `${Math.floor(diffSec / 60)}min`;
  if (diffSec < 86400) return `${Math.floor(diffSec / 3600)}h`;
  if (diffSec < 86400 * 7) return `${Math.floor(diffSec / 86400)}d`;
  return new Date(millis).toLocaleDateString('pt-BR', { day: '2-digit', month: '2-digit', year: '2-digit' });
}

function gameStatusColor(status: GameStatus): string {
  switch (status) {
    case 'PLATINADO':
      return '#F9B24E';
    case 'ZERADO':
      return '#52C41A';
    case 'JOGANDO':
      return '#CBA6F7';
    case 'DROPADO':
      return '#FF5C77';
    default:
      return '#94A3B8';
  }
}

export const FeedScreen: React.FC<{ onCreateFamily: () => void }> = ({ onCreateFamily }) => {
  const { state, actions } = useSquadVault();
  const family = state.activeFamily;

  const [filter, setFilter] = useState<FeedFilter>('ALL');
  const [searchQuery, setSearchQuery] = useState('');
  const [playerScope, setPlayerScope] = useState<PlayerScopeFilter>(PLAYER_SCOPE_ALL);
  const [statusFilter, setStatusFilter] = useState<GameStatus | null>(null);
  const [composerMode, setComposerMode] = useState<SocialPostType | null>(null);
  const [postToDelete, setPostToDelete] = useState<SocialPost | null>(null);

  const posts = state.live.socialPosts;
  const isAdmin = family ? getMemberRole(family, state.currentUserId) === 'ADMIN' : false;

  const unpublishedReviewsCount = useMemo(() => {
    const publishedIds = new Set(posts.map((p) => p.id));
    return state.globalGameProgress.filter((gp) => {
      const hasContent = gp.rating > 0 || Boolean(gp.review?.trim());
      const key = gp.gameKey?.trim() || normalizeGameKey(gp.title);
      return hasContent && !publishedIds.has(socialReviewPostId(state.currentUserId, key));
    }).length;
  }, [posts, state.currentUserId, state.globalGameProgress]);

  const coverByGameKey = useMemo(() => {
    const map = new Map<string, string>();
    for (const g of state.live.games) {
      if (g.coverUrl?.trim()) {
        map.set(normalizeGameKey(g.title), g.coverUrl.trim());
      }
    }
    return map;
  }, [state.live.games]);

  const hasFeedFilter =
    searchQuery.trim().length > 0 ||
    playerScope.kind !== 'all' ||
    statusFilter !== null ||
    filter !== 'ALL';

  const filteredPosts = useMemo(() => {
    const q = searchQuery.trim().toLowerCase();
    return posts.filter((p) => {
      if (filter === 'REVIEWS' && parseSocialPostType(p.type) !== 'REVIEW') return false;
      if (filter === 'TEXT' && parseSocialPostType(p.type) !== 'TEXT') return false;
      if (filter === 'MINE' && p.authorId !== state.currentUserId) return false;

      if (playerScope.kind === 'mine' && p.authorId !== state.currentUserId) return false;
      if (playerScope.kind === 'friends' && p.authorId === state.currentUserId) return false;
      if (playerScope.kind === 'specific' && p.authorId !== playerScope.uid) return false;

      if (statusFilter) {
        if (!p.gameStatus || parseGameStatus(p.gameStatus) !== statusFilter) return false;
      }

      if (q) {
        const authorName = family ? getMemberSnapshot(family, p.authorId).name.toLowerCase() : '';
        const matchesComment = (p.comments ?? []).some((c) => c.text.toLowerCase().includes(q));
        if (
          !p.text.toLowerCase().includes(q) &&
          !(p.gameTitle ?? '').toLowerCase().includes(q) &&
          !authorName.includes(q) &&
          !matchesComment
        ) {
          return false;
        }
      }
      return true;
    });
  }, [filter, posts, state.currentUserId, searchQuery, playerScope, statusFilter, family]);

  if (!family) {
    return (
      <div className="flex h-full items-center justify-center p-4">
        <EmptyModuleState
          icon={Newspaper}
          title="Mural social da sua família"
          subtitle="Crie ou entre em uma família para postar novidades, compartilhar reviews e interagir com os amigos."
          ctaLabel="Criar Família"
          onCta={onCreateFamily}
        />
      </div>
    );
  }

  const myProfile = getMemberSnapshot(family, state.currentUserId);
  const reviewCount = posts.filter((p) => parseSocialPostType(p.type) === 'REVIEW').length;
  const textCount = posts.filter((p) => parseSocialPostType(p.type) === 'TEXT').length;

  return (
    <div className="h-full overflow-y-auto px-3 py-3">
      <div className="mx-auto flex w-full max-w-[680px] flex-col gap-3 pb-6">
        {/* Quick composer card */}
        <SquadCard>
          <div className="flex items-center gap-2.5">
            <PlayerAvatar name={myProfile.name} colorHex={myProfile.avatarColorHex} size={38} />
            <button
              type="button"
              onClick={() => setComposerMode('TEXT')}
              className="flex-1 truncate rounded-full px-3.5 py-2.5 text-left text-[12.5px] transition-colors hover:brightness-110"
              style={{
                backgroundColor: 'var(--sv-bg)',
                border: '1px solid var(--sv-card-border)',
                color: 'var(--sv-on-surface-variant)',
              }}
            >
              O que você tá jogando ou pensando?
            </button>
          </div>
          <div className="mt-2.5 grid grid-cols-2 gap-2">
            <button
              type="button"
              onClick={() => setComposerMode('TEXT')}
              className="flex items-center justify-center gap-1.5 rounded-[11px] px-3 py-2 text-[12px] font-semibold transition-opacity hover:opacity-90"
              style={{
                backgroundColor: 'var(--sv-primary-container)',
                border: '1px solid color-mix(in srgb, var(--sv-primary) 35%, transparent)',
                color: 'var(--sv-primary)',
              }}
            >
              <PenSquare className="h-4 w-4" />
              <span>Post de Texto</span>
            </button>
            <button
              type="button"
              onClick={() => setComposerMode('REVIEW')}
              className="flex items-center justify-center gap-1.5 rounded-[11px] px-3 py-2 text-[12px] font-semibold transition-opacity hover:opacity-90"
              style={{
                backgroundColor: hexToRgba('#F9B24E', 0.14),
                border: `1px solid ${hexToRgba('#F9B24E', 0.42)}`,
                color: '#F9B24E',
              }}
            >
              <Star className="h-4 w-4" />
              <span>Postar Review</span>
            </button>
          </div>
        </SquadCard>

        {/* Unpublished existing reviews banner */}
        {unpublishedReviewsCount > 0 && (
          <div
            className="flex items-center gap-2.5 rounded-[14px] p-3"
            style={{
              backgroundColor: 'color-mix(in srgb, var(--sv-primary-container) 65%, transparent)',
              border: '1px solid color-mix(in srgb, var(--sv-primary) 45%, transparent)',
            }}
          >
            <div
              className="flex h-9 w-9 shrink-0 items-center justify-center rounded-[10px]"
              style={{ backgroundColor: 'var(--sv-primary-container)', color: 'var(--sv-primary)' }}
            >
              <Sparkles className="h-4 w-4" />
            </div>
            <div className="min-w-0 flex-1">
              <div className="text-[12.5px] font-bold" style={{ color: 'var(--sv-on-surface)' }}>
                {unpublishedReviewsCount === 1
                  ? '1 review salva no seu catálogo'
                  : `${unpublishedReviewsCount} reviews salvas no seu catálogo`}
              </div>
              <div className="text-[11px]" style={{ color: 'var(--sv-on-surface-variant)' }}>
                Traga suas notas e análises já escritas para o Feed dos amigos.
              </div>
            </div>
            <button
              type="button"
              onClick={() => actions.publishExistingReviewsToFeed()}
              className="shrink-0 rounded-[10px] px-3 py-1.5 text-[11.5px] font-semibold transition-opacity hover:opacity-90"
              style={{ backgroundColor: 'var(--sv-primary)', color: 'var(--sv-on-primary)' }}
            >
              Publicar
            </button>
          </div>
        )}

        {/* Search & Player Color Filter Bar */}
        <SquadSearchBar
          value={searchQuery}
          onChange={setSearchQuery}
          placeholder="Buscar posts, reviews, jogos, #tags ou amigo..."
        />
        <PlayerFilterBar
          family={family}
          currentUserId={state.currentUserId}
          selected={playerScope}
          onSelect={setPlayerScope}
        />

        {/* Type & Game Status Filter chips */}
        <div className="no-scrollbar flex items-center gap-1.5 overflow-x-auto pb-0.5">
          <FilterChip label={`Tudo (${posts.length})`} selected={filter === 'ALL'} onClick={() => setFilter('ALL')} />
          <FilterChip
            label={`Reviews (${reviewCount})`}
            selected={filter === 'REVIEWS'}
            onClick={() => setFilter('REVIEWS')}
            accentColor="#F9B24E"
          />
          <FilterChip label={`Posts (${textCount})`} selected={filter === 'TEXT'} onClick={() => setFilter('TEXT')} />
          <FilterChip
            label="Jogando"
            selected={statusFilter === 'JOGANDO'}
            accentColor="#CBA6F7"
            icon={<Play className="h-3 w-3" />}
            onClick={() => setStatusFilter((s) => (s === 'JOGANDO' ? null : 'JOGANDO'))}
          />
          <FilterChip
            label="Zerados"
            selected={statusFilter === 'ZERADO'}
            accentColor="#34D399"
            icon={<CheckCircle2 className="h-3 w-3" />}
            onClick={() => setStatusFilter((s) => (s === 'ZERADO' ? null : 'ZERADO'))}
          />
          <FilterChip
            label="Platinados"
            selected={statusFilter === 'PLATINADO'}
            accentColor="#F2C94C"
            icon={<Trophy className="h-3 w-3" />}
            onClick={() => setStatusFilter((s) => (s === 'PLATINADO' ? null : 'PLATINADO'))}
          />
        </div>

        {/* Feed list or empty state */}
        {filteredPosts.length === 0 ? (
          <EmptyModuleState
            icon={filter === 'REVIEWS' ? Star : Newspaper}
            title={posts.length === 0 ? 'O Feed está tranquilo por aqui' : 'Nenhum post encontrado'}
            subtitle={
              posts.length === 0
                ? 'Publique o primeiro texto da galera ou compartilhe sua review de um jogo que você zerou!'
                : 'Ajuste os filtros de jogador, status ou busca acima.'
            }
            ctaLabel={hasFeedFilter ? 'Limpar Filtros' : filter === 'REVIEWS' ? 'Escrever Review' : 'Criar Post'}
            onCta={() => {
              if (hasFeedFilter) {
                setSearchQuery('');
                setPlayerScope(PLAYER_SCOPE_ALL);
                setStatusFilter(null);
                setFilter('ALL');
              } else {
                setComposerMode(filter === 'REVIEWS' ? 'REVIEW' : 'TEXT');
              }
            }}
          />
        ) : (
          filteredPosts.map((post) => {
            const resolvedCover =
              post.gameCoverUrl?.trim() ||
              (post.gameKey ? coverByGameKey.get(post.gameKey) : undefined) ||
              (post.gameTitle ? coverByGameKey.get(normalizeGameKey(post.gameTitle)) : undefined) ||
              null;
            return (
              <SocialPostCard
                key={post.id}
                post={post}
                resolvedCoverUrl={resolvedCover}
                isAdmin={isAdmin}
                onRequestDelete={() => setPostToDelete(post)}
              />
            );
          })
        )}
      </div>

      {/* Composer bottom sheet */}
      {composerMode && (
        <FeedComposerModal
          initialMode={composerMode}
          onDismiss={() => setComposerMode(null)}
        />
      )}

      {/* Delete confirmation sheet */}
      {postToDelete && (
        <SquadBottomSheet
          title="Excluir publicação?"
          icon={Trash2}
          iconTint="#FF5C77"
          onDismiss={() => setPostToDelete(null)}
          footer={
            <>
              <button
                type="button"
                onClick={() => setPostToDelete(null)}
                className="rounded-[10px] px-3.5 py-2 text-[12px] font-semibold"
                style={{
                  border: '1px solid var(--sv-card-border)',
                  color: 'var(--sv-on-surface)',
                }}
              >
                Cancelar
              </button>
              <button
                type="button"
                onClick={async () => {
                  await actions.deleteSocialPost(postToDelete.id);
                  setPostToDelete(null);
                }}
                className="rounded-[10px] px-4 py-2 text-[12px] font-semibold text-white"
                style={{ backgroundColor: '#FF5C77' }}
              >
                Excluir
              </button>
            </>
          }
        >
          <p className="text-[12.5px] leading-relaxed" style={{ color: 'var(--sv-on-surface-variant)' }}>
            {parseSocialPostType(postToDelete.type) === 'REVIEW'
              ? 'A review será removida do Feed da família, mas seu progresso pessoal no catálogo continua salvo.'
              : 'Esta publicação e seus comentários serão removidos permanentemente.'}
          </p>
        </SquadBottomSheet>
      )}
    </div>
  );
};

const SocialPostCard: React.FC<{
  post: SocialPost;
  resolvedCoverUrl: string | null;
  isAdmin: boolean;
  onRequestDelete: () => void;
}> = ({ post, resolvedCoverUrl, isAdmin, onRequestDelete }) => {
  const { state, actions } = useSquadVault();
  const family = state.activeFamily!;
  const author = getMemberSnapshot(family, post.authorId);
  const postType = parseSocialPostType(post.type);
  const comments = post.comments ?? [];
  const canDeletePost = post.authorId === state.currentUserId || isAdmin;

  const [showComments, setShowComments] = useState(false);
  const [commentDraft, setCommentDraft] = useState('');

  const handleSendComment = async () => {
    const clean = commentDraft.trim();
    if (!clean) return;
    setCommentDraft('');
    await actions.addSocialPostComment(post, clean);
  };

  const authorColor = author.avatarColorHex || '#CBA6F7';

  return (
    <SquadCard highlightBorder={hexToRgba(authorColor, 0.5)}>
      {/* Author header */}
      <div className="flex items-center gap-2.5">
        <PlayerAvatar name={author.name} colorHex={author.avatarColorHex} size={36} />
        <div className="min-w-0 flex-1">
          <div className="flex flex-wrap items-center gap-1.5">
            <PlayerColorBadge
              name={post.authorId === state.currentUserId ? 'Você' : author.name}
              colorHex={authorColor}
              compact
            />
            <StatusPill
              text={postType === 'REVIEW' ? 'Review' : 'Post'}
              color={postType === 'REVIEW' ? '#F9B24E' : authorColor}
            />
          </div>
          <div className="mt-0.5 text-[11px]" style={{ color: 'var(--sv-on-surface-variant)' }}>
            {author.handle} • {formatRelativeTime(tsToMillis(post.createdAt))}
          </div>
        </div>
        {canDeletePost && (
          <button
            type="button"
            onClick={onRequestDelete}
            title="Excluir publicação"
            className="flex h-8 w-8 items-center justify-center rounded-lg transition-colors hover:bg-white/10"
            style={{ color: 'var(--sv-on-surface-variant)' }}
          >
            <Trash2 className="h-4 w-4" />
          </button>
        )}
      </div>

      {/* Review hero banner OR tagged game pill */}
      {postType === 'REVIEW' && post.gameTitle ? (
        <div
          className="mt-2.5 flex items-center gap-3 rounded-[12px] p-2.5"
          style={{
            backgroundColor: 'var(--sv-bg)',
            border: '1px solid var(--sv-card-border)',
          }}
        >
          <GameCoverArtwork
            title={post.gameTitle}
            coverUrl={resolvedCoverUrl}
            watermarkSize={24}
            className="h-[84px] w-[64px] shrink-0 rounded-[9px]"
          />
          <div className="min-w-0 flex-1">
            <div className="line-clamp-2 text-[14px] font-bold" style={{ color: 'var(--sv-on-surface)' }}>
              {post.gameTitle}
            </div>
            {(post.rating ?? 0) > 0 && (
              <div className="mt-1 flex items-center gap-0.5">
                {[1, 2, 3, 4, 5].map((star) => (
                  <Star
                    key={star}
                    className="h-4 w-4"
                    fill={star <= (post.rating ?? 0) ? '#F9B24E' : 'transparent'}
                    style={{
                      color: star <= (post.rating ?? 0) ? '#F9B24E' : 'var(--sv-on-surface-variant)',
                    }}
                  />
                ))}
                <span className="ml-1.5 text-[11.5px] font-bold" style={{ color: '#F9B24E' }}>
                  {post.rating}/5
                </span>
              </div>
            )}
            <div className="mt-1.5 flex flex-wrap items-center gap-1.5">
              {post.gameStatus && (
                <StatusPill
                  text={GAME_STATUS_LABELS[parseGameStatus(post.gameStatus)]}
                  color={gameStatusColor(parseGameStatus(post.gameStatus))}
                />
              )}
              {post.wantCoop && <StatusPill text="Topo Co-op" color="#52C41A" />}
            </div>
          </div>
        </div>
      ) : (post.gameTitle || post.wantCoop) ? (
        <div className="mt-2 flex flex-wrap items-center gap-1.5">
          {post.gameTitle && (
            <div
              className="inline-flex items-center gap-1.5 rounded-[9px] px-2 py-1"
              style={{
                backgroundColor: 'var(--sv-bg)',
                border: '1px solid var(--sv-card-border)',
              }}
            >
              <GameCoverArtwork
                title={post.gameTitle}
                coverUrl={resolvedCoverUrl}
                watermarkSize={12}
                className="h-4 w-4 rounded-[4px]"
              />
              <span className="text-[11px] font-semibold" style={{ color: 'var(--sv-on-surface)' }}>
                {post.gameTitle}
              </span>
            </div>
          )}
          {post.wantCoop && <StatusPill text="Chamando pra Co-op" color="#52C41A" />}
        </div>
      ) : null}

      {/* Body text */}
      {post.text.trim().length > 0 && (
        <div className="mt-2.5" style={{ color: 'var(--sv-on-surface)' }}>
          <RichChatText text={post.text} />
        </div>
      )}

      {/* Divider */}
      <div
        className="my-2.5 h-px w-full"
        style={{ backgroundColor: 'color-mix(in srgb, var(--sv-card-border) 60%, transparent)' }}
      />

      {/* Reactions + comments toggle */}
      <div className="flex items-center justify-between gap-2">
        <div className="flex items-center gap-1.5 overflow-x-auto">
          {FEED_REACTION_EMOJIS.map((emoji) => {
            const uids = post.reactions?.[emoji] ?? [];
            const active = uids.includes(state.currentUserId);
            return (
              <button
                key={emoji}
                type="button"
                onClick={() => actions.toggleSocialPostReaction(post, emoji)}
                className="inline-flex items-center gap-1 rounded-full px-2 py-1 text-[11.5px] transition-colors"
                style={{
                  backgroundColor: active ? 'var(--sv-primary-container)' : 'var(--sv-bg)',
                  border: `1px solid ${active ? 'var(--sv-primary)' : 'var(--sv-card-border)'}`,
                  color: active ? 'var(--sv-primary)' : 'var(--sv-on-surface)',
                }}
              >
                <span>{emoji}</span>
                {uids.length > 0 && <span className="text-[10.5px] font-bold">{uids.length}</span>}
              </button>
            );
          })}
        </div>

        <button
          type="button"
          onClick={() => setShowComments((v) => !v)}
          className="inline-flex shrink-0 items-center gap-1.5 rounded-full px-2.5 py-1 text-[11.5px] font-semibold transition-colors"
          style={{
            backgroundColor: showComments ? 'var(--sv-primary-container)' : 'var(--sv-bg)',
            border: `1px solid ${showComments ? 'var(--sv-primary)' : 'var(--sv-card-border)'}`,
            color: showComments ? 'var(--sv-primary)' : 'var(--sv-on-surface)',
          }}
        >
          <MessageCircle className="h-3.5 w-3.5" />
          <span>{comments.length}</span>
        </button>
      </div>

      {/* Inline expandable comments */}
      {showComments && (
        <div className="mt-2.5 flex flex-col gap-2">
          {comments.length === 0 ? (
            <p className="text-[11.5px]" style={{ color: 'var(--sv-on-surface-variant)' }}>
              Seja o primeiro a comentar!
            </p>
          ) : (
            comments.map((c) => {
              const cAuthor = getMemberSnapshot(family, c.authorId);
              const cColor = cAuthor.avatarColorHex || '#CBA6F7';
              const canDel = c.authorId === state.currentUserId || post.authorId === state.currentUserId || isAdmin;
              return (
                <div
                  key={c.id}
                  className="flex items-start gap-2 rounded-[10px] px-2.5 py-2"
                  style={{
                    backgroundColor: 'var(--sv-bg)',
                    borderLeft: `3px solid ${cColor}`,
                  }}
                >
                  <PlayerAvatar name={cAuthor.name} colorHex={cColor} size={24} />
                  <div className="min-w-0 flex-1">
                    <div className="flex items-center gap-1.5">
                      <span className="text-[11.5px] font-bold" style={{ color: cColor }}>
                        {cAuthor.name}
                      </span>
                      <span className="text-[10px]" style={{ color: 'var(--sv-on-surface-variant)' }}>
                        {formatRelativeTime(c.createdAtMillis)}
                      </span>
                    </div>
                    <div className="mt-0.5" style={{ color: 'var(--sv-on-surface)' }}>
                      <RichChatText text={c.text} />
                    </div>
                  </div>
                  {canDel && (
                    <button
                      type="button"
                      onClick={() => actions.deleteSocialPostComment(post, c.id)}
                      title="Excluir comentário"
                      className="flex h-6 w-6 shrink-0 items-center justify-center rounded hover:bg-white/10"
                      style={{ color: 'var(--sv-on-surface-variant)' }}
                    >
                      <Trash2 className="h-3.5 w-3.5" />
                    </button>
                  )}
                </div>
              );
            })
          )}

          <div className="flex items-center gap-2">
            <input
              type="text"
              value={commentDraft}
              maxLength={400}
              placeholder="Escreva um comentário..."
              onChange={(e) => setCommentDraft(e.target.value)}
              onKeyDown={(e) => {
                if (e.key === 'Enter' && !e.shiftKey) {
                  e.preventDefault();
                  handleSendComment();
                }
              }}
              className="h-9 flex-1 rounded-[10px] px-3 text-[12px] outline-none"
              style={{
                backgroundColor: 'var(--sv-bg)',
                border: '1px solid var(--sv-outline)',
                color: 'var(--sv-on-surface)',
              }}
            />
            <button
              type="button"
              disabled={!commentDraft.trim()}
              onClick={handleSendComment}
              className="flex h-9 w-9 shrink-0 items-center justify-center rounded-full transition-opacity disabled:opacity-40"
              style={{
                backgroundColor: 'var(--sv-primary)',
                color: 'var(--sv-on-primary)',
              }}
              aria-label="Enviar comentário"
            >
              <Send className="h-4 w-4" />
            </button>
          </div>
        </div>
      )}
    </SquadCard>
  );
};

const FeedComposerModal: React.FC<{
  initialMode: SocialPostType;
  onDismiss: () => void;
}> = ({ initialMode, onDismiss }) => {
  const { state, actions } = useSquadVault();
  const [mode, setMode] = useState<SocialPostType>(initialMode);
  const [postText, setPostText] = useState('');
  const [selectedGameTitle, setSelectedGameTitle] = useState('');
  const [selectedCoverUrl, setSelectedCoverUrl] = useState<string | null>(null);
  const [showExternalSearch, setShowExternalSearch] = useState(false);
  const [status, setStatus] = useState<GameStatus>('ZERADO');
  const [rating, setRating] = useState(5);
  const [wantCoop, setWantCoop] = useState(false);
  const [submitting, setSubmitting] = useState(false);

  const progressByKey = useMemo(() => {
    const map = new Map<string, (typeof state.globalGameProgress)[number]>();
    for (const gp of state.globalGameProgress) {
      map.set(gp.gameKey || normalizeGameKey(gp.title), gp);
    }
    return map;
  }, [state.globalGameProgress]);

  const applyGameSelection = (title: string, coverUrl?: string | null) => {
    setSelectedGameTitle(title);
    setSelectedCoverUrl(coverUrl ?? null);
    if (mode === 'REVIEW') {
      const existing = progressByKey.get(normalizeGameKey(title));
      if (existing) {
        setStatus(parseGameStatus(existing.status));
        if (existing.rating > 0) setRating(existing.rating);
        if (existing.review?.trim() && !postText.trim()) setPostText(existing.review);
        setWantCoop(existing.wantCoop);
      }
    }
  };

  const canSubmit =
    mode === 'TEXT'
      ? postText.trim().length > 0
      : selectedGameTitle.trim().length > 0 && (rating >= 1 || postText.trim().length > 0);

  const handleSubmit = async () => {
    if (!canSubmit || submitting) return;
    setSubmitting(true);
    try {
      if (mode === 'TEXT') {
        await actions.createSocialTextPost(
          postText.trim(),
          selectedGameTitle.trim() || null,
          selectedCoverUrl,
          wantCoop,
        );
      } else {
        await actions.createSocialReviewPost(
          selectedGameTitle.trim(),
          status,
          rating,
          postText.trim(),
          wantCoop,
          selectedCoverUrl,
        );
      }
      onDismiss();
    } finally {
      setSubmitting(false);
    }
  };

  return (
    <SquadBottomSheet
      title={mode === 'REVIEW' ? 'Publicar Review' : 'Novo Post no Feed'}
      subtitle={
        mode === 'REVIEW'
          ? 'Salva no seu progresso e compartilha com toda a família.'
          : 'Dicas, conquistas, convites ou qualquer papo com os amigos.'
      }
      icon={mode === 'REVIEW' ? Star : Newspaper}
      iconTint={mode === 'REVIEW' ? '#F9B24E' : undefined}
      onDismiss={onDismiss}
      footer={
        <>
          <button
            type="button"
            onClick={onDismiss}
            className="rounded-[10px] px-3.5 py-2 text-[12px] font-semibold"
            style={{
              border: '1px solid var(--sv-card-border)',
              color: 'var(--sv-on-surface)',
            }}
          >
            Cancelar
          </button>
          <button
            type="button"
            disabled={!canSubmit || submitting}
            onClick={handleSubmit}
            className="rounded-[10px] px-4 py-2 text-[12px] font-semibold transition-opacity disabled:opacity-45"
            style={{ backgroundColor: 'var(--sv-primary)', color: 'var(--sv-on-primary)' }}
          >
            {mode === 'REVIEW' ? 'Publicar Review' : 'Publicar'}
          </button>
        </>
      }
    >
      <div className="flex flex-col gap-3">
        {/* Mode switcher */}
        <div className="grid grid-cols-2 gap-2">
          <FilterChip
            label="Post de Texto"
            selected={mode === 'TEXT'}
            onClick={() => setMode('TEXT')}
            icon={<PenSquare className="h-3.5 w-3.5" />}
          />
          <FilterChip
            label="Review de Jogo"
            selected={mode === 'REVIEW'}
            onClick={() => setMode('REVIEW')}
            accentColor="#F9B24E"
            icon={<Star className="h-3.5 w-3.5" />}
          />
        </div>

        {/* Game picker header */}
        <div className="flex items-center justify-between gap-2">
          <span className="text-[11.5px] font-semibold" style={{ color: 'var(--sv-on-surface)' }}>
            {mode === 'REVIEW' ? 'Jogo da review *' : 'Marcar um jogo (opcional)'}
          </span>
          <FilterChip
            label="Buscar capa"
            selected={showExternalSearch}
            onClick={() => setShowExternalSearch((v) => !v)}
            icon={<Search className="h-3 w-3" />}
          />
        </div>

        {/* Quick pick from family catalog */}
        {state.live.games.length > 0 && (
          <div className="flex items-center gap-1.5 overflow-x-auto pb-1">
            {state.live.games.slice(0, 15).map((g) => {
              const selected = selectedGameTitle.toLowerCase() === g.title.toLowerCase();
              return (
                <button
                  key={g.id}
                  type="button"
                  onClick={() => {
                    if (selected && mode === 'TEXT') {
                      setSelectedGameTitle('');
                      setSelectedCoverUrl(null);
                    } else {
                      applyGameSelection(g.title, g.coverUrl);
                    }
                  }}
                  className="inline-flex shrink-0 items-center gap-1.5 rounded-[10px] px-2 py-1 text-[11px] font-semibold transition-colors"
                  style={{
                    backgroundColor: selected ? 'var(--sv-primary-container)' : 'var(--sv-bg)',
                    border: `1px solid ${selected ? 'var(--sv-primary)' : 'var(--sv-card-border)'}`,
                    color: selected ? 'var(--sv-primary)' : 'var(--sv-on-surface)',
                  }}
                >
                  <GameCoverArtwork
                    title={g.title}
                    coverUrl={g.coverUrl}
                    watermarkSize={12}
                    className="h-5 w-5 rounded-[4px]"
                  />
                  <span className="max-w-[140px] truncate">{g.title}</span>
                </button>
              );
            })}
          </div>
        )}

        {showExternalSearch && (
          <GameDatabaseSearchSection
            selectedCoverUrl={selectedCoverUrl}
            onClearCover={() => setSelectedCoverUrl(null)}
            onSelectResult={(res) => {
              applyGameSelection(res.title, res.coverUrl);
              setShowExternalSearch(false);
            }}
          />
        )}

        <div className="relative">
          <FormInput
            label={mode === 'REVIEW' ? 'Nome do jogo' : 'Jogo marcado (opcional)'}
            value={selectedGameTitle}
            onChange={(val) => setSelectedGameTitle(val.slice(0, 120))}
            placeholder="Ex: Elden Ring, Hollow Knight..."
            maxLength={120}
          />
          {selectedGameTitle && (
            <button
              type="button"
              onClick={() => {
                setSelectedGameTitle('');
                setSelectedCoverUrl(null);
              }}
              aria-label="Limpar jogo"
              className="absolute right-2 bottom-2 flex h-6 w-6 items-center justify-center rounded-full hover:bg-white/10"
              style={{ color: 'var(--sv-on-surface-variant)' }}
            >
              <X className="h-3.5 w-3.5" />
            </button>
          )}
        </div>

        {mode === 'REVIEW' && (
          <>
            {/* Star rating selector */}
            <div
              className="rounded-[12px] p-2.5"
              style={{
                backgroundColor: 'var(--sv-bg)',
                border: '1px solid var(--sv-card-border)',
              }}
            >
              <div className="flex items-center justify-between text-[11.5px]">
                <span className="font-semibold" style={{ color: 'var(--sv-on-surface)' }}>
                  Sua Nota
                </span>
                <span className="font-bold" style={{ color: '#F9B24E' }}>
                  {rating}/5 estrelas
                </span>
              </div>
              <div className="mt-1.5 flex items-center justify-evenly">
                {[1, 2, 3, 4, 5].map((star) => (
                  <button
                    key={star}
                    type="button"
                    onClick={() => setRating(star)}
                    aria-label={`${star} estrelas`}
                    className="flex h-10 w-10 items-center justify-center rounded-lg transition-transform hover:scale-110"
                  >
                    <Star
                      className="h-6 w-6"
                      fill={star <= rating ? '#F9B24E' : 'transparent'}
                      style={{
                        color: star <= rating ? '#F9B24E' : 'var(--sv-on-surface-variant)',
                      }}
                    />
                  </button>
                ))}
              </div>
            </div>

            {/* Game status chips */}
            <div>
              <div className="mb-1.5 text-[11px] font-semibold" style={{ color: 'var(--sv-on-surface-variant)' }}>
                Status no jogo
              </div>
              <div className="flex flex-wrap gap-1.5">
                {ALL_GAME_STATUSES.map((st) => (
                  <FilterChip
                    key={st}
                    label={GAME_STATUS_LABELS[st]}
                    selected={status === st}
                    onClick={() => setStatus(st)}
                    accentColor={gameStatusColor(st)}
                  />
                ))}
              </div>
            </div>
          </>
        )}

        <FormInput
          label={mode === 'REVIEW' ? 'O que você achou do jogo?' : 'O que tá rolando?'}
          value={postText}
          onChange={(val) => setPostText(val.slice(0, 1000))}
          placeholder={
            mode === 'REVIEW'
              ? 'Conte sua experiência, pontos fortes... Use ||texto|| para esconder spoilers.'
              : 'Compartilhe uma jogada, ideia ou chame a galera... Use ||spoiler|| se precisar!'
          }
          multiline
          rows={4}
          maxLength={1000}
        />
        <div className="-mt-2 text-[10.5px]" style={{ color: 'var(--sv-on-surface-variant)' }}>
          {postText.length}/1000 • Suporta @menções e ||spoiler||
        </div>

        <div className="flex items-center justify-between gap-2">
          <FilterChip
            label={mode === 'REVIEW' ? 'Topo jogar Co-op' : 'Chamando pra Co-op'}
            selected={wantCoop}
            onClick={() => setWantCoop((v) => !v)}
            accentColor="#52C41A"
            icon={<Users className="h-3.5 w-3.5" />}
          />
          {mode === 'REVIEW' && (
            <span className="inline-flex items-center gap-1 text-[10.5px]" style={{ color: 'var(--sv-on-surface-variant)' }}>
              <Sparkles className="h-3 w-3" style={{ color: 'var(--sv-primary)' }} />
              Sincroniza com seu catálogo
            </span>
          )}
        </div>
      </div>
    </SquadBottomSheet>
  );
};
