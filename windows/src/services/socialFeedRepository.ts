import {
  collection,
  deleteDoc,
  doc,
  getDoc,
  onSnapshot,
  query,
  serverTimestamp,
  setDoc,
  updateDoc,
  where,
  type Unsubscribe,
} from 'firebase/firestore';
import { getFirebaseClients } from '../config/firebase';
import {
  type CatalogGame,
  type Family,
  type GameProgress,
  type GameStatus,
  type MemberGameProgress,
  type SocialPost,
  type SocialPostComment,
  getMemberRole,
  memberProgressDocId,
  normalizeGameKey,
  parseGameStatus,
  socialReviewPostId,
  tsToMillis,
} from '../types/models';

function requireClients() {
  const clients = getFirebaseClients();
  if (!clients) throw new Error('Firebase não configurado.');
  const uid = clients.auth.currentUser?.uid;
  if (!uid) throw new Error('Usuário precisa estar autenticado com Google.');
  return { ...clients, uid };
}

function normalizeComments(raw: unknown): SocialPostComment[] {
  if (!Array.isArray(raw)) return [];
  return raw
    .map((entry) => {
      const m = (entry ?? {}) as Record<string, unknown>;
      return {
        id: typeof m.id === 'string' ? m.id : '',
        authorId: typeof m.authorId === 'string' ? m.authorId : '',
        text: typeof m.text === 'string' ? m.text : '',
        createdAtMillis: typeof m.createdAtMillis === 'number' ? m.createdAtMillis : 0,
      };
    })
    .filter((c) => c.text.trim().length > 0);
}

export const socialFeedRepository = {
  observeSocialPosts(
    familyId: string,
    onData: (posts: SocialPost[]) => void,
    onError: (err: Error) => void,
  ): Unsubscribe {
    const clients = getFirebaseClients();
    const uid = clients?.auth.currentUser?.uid;
    if (!clients || !uid) {
      onData([]);
      return () => {};
    }
    const q = query(
      collection(clients.db, 'families', familyId, 'social_posts'),
      where('memberUids', 'array-contains', uid),
    );
    return onSnapshot(
      q,
      (snap) => {
        const list = snap.docs
          .map((d) => {
            const raw = d.data() as Record<string, unknown>;
            return {
              id: d.id,
              memberUids: Array.isArray(raw.memberUids) ? (raw.memberUids as string[]) : [],
              authorId: typeof raw.authorId === 'string' ? raw.authorId : '',
              type: typeof raw.type === 'string' ? raw.type : 'TEXT',
              text: typeof raw.text === 'string' ? raw.text : '',
              gameKey: typeof raw.gameKey === 'string' ? raw.gameKey : null,
              gameTitle: typeof raw.gameTitle === 'string' ? raw.gameTitle : null,
              gameCoverUrl: typeof raw.gameCoverUrl === 'string' ? raw.gameCoverUrl : null,
              rating: typeof raw.rating === 'number' ? raw.rating : null,
              gameStatus: typeof raw.gameStatus === 'string' ? raw.gameStatus : null,
              wantCoop: Boolean(raw.wantCoop),
              reactions: (raw.reactions && typeof raw.reactions === 'object'
                ? raw.reactions
                : {}) as Record<string, string[]>,
              comments: normalizeComments(raw.comments),
              createdAt: (raw.createdAt as SocialPost['createdAt']) ?? null,
              updatedAt: (raw.updatedAt as SocialPost['updatedAt']) ?? null,
            } satisfies SocialPost;
          })
          .sort((a, b) => (tsToMillis(b.createdAt) ?? Number.MAX_SAFE_INTEGER) - (tsToMillis(a.createdAt) ?? Number.MAX_SAFE_INTEGER));
        onData(list);
      },
      (err) => onError(err),
    );
  },

  async createTextPost(
    family: Family,
    text: string,
    gameTitle: string | null = null,
    gameCoverUrl: string | null = null,
    wantCoop = false,
  ): Promise<void> {
    const { db, uid } = requireClients();
    const cleanText = text.trim().slice(0, 1000);
    if (!cleanText) throw new Error('Escreva algo antes de publicar.');
    const ref = doc(collection(db, 'families', family.id, 'social_posts'));
    const cleanTitle = gameTitle?.trim().slice(0, 120) || null;
    const cleanCover = gameCoverUrl?.trim().slice(0, 500) || null;

    const payload: Record<string, unknown> = {
      memberUids: family.memberUids,
      authorId: uid,
      type: 'TEXT',
      text: cleanText,
      wantCoop: Boolean(wantCoop),
      reactions: {},
      comments: [],
      createdAt: serverTimestamp(),
      updatedAt: serverTimestamp(),
    };
    if (cleanTitle) {
      payload.gameKey = normalizeGameKey(cleanTitle).slice(0, 128);
      payload.gameTitle = cleanTitle;
    }
    if (cleanCover) {
      payload.gameCoverUrl = cleanCover;
    }
    await setDoc(ref, payload);
  },

  async upsertReviewPost(
    family: Family,
    gameTitle: string,
    status: GameStatus,
    rating: number,
    review: string | null,
    wantCoop: boolean,
    gameKeyOverride?: string | null,
    coverUrl?: string | null,
  ): Promise<void> {
    const { db, uid } = requireClients();
    const cleanTitle = gameTitle.trim().slice(0, 120);
    if (!cleanTitle) throw new Error('Informe o nome do jogo.');
    const clampedRating = Math.max(0, Math.min(5, Math.round(rating)));
    const cleanReview = (review ?? '').trim().slice(0, 1000);
    if (!cleanReview && clampedRating < 1) {
      throw new Error('Adicione uma nota (1 a 5 estrelas) ou texto de review.');
    }
    const gameKey = (gameKeyOverride?.trim() || normalizeGameKey(cleanTitle)).slice(0, 128);
    const postId = socialReviewPostId(uid, gameKey);
    const ref = doc(db, 'families', family.id, 'social_posts', postId);
    const cleanCover = coverUrl?.trim().slice(0, 500) || null;

    const snap = await getDoc(ref);
    if (snap.exists()) {
      const updates: Record<string, unknown> = {
        text: cleanReview,
        gameKey,
        gameTitle: cleanTitle,
        rating: clampedRating,
        gameStatus: status,
        wantCoop: Boolean(wantCoop),
        updatedAt: serverTimestamp(),
      };
      if (cleanCover) updates.gameCoverUrl = cleanCover;
      await updateDoc(ref, updates);
    } else {
      const payload: Record<string, unknown> = {
        memberUids: family.memberUids,
        authorId: uid,
        type: 'REVIEW',
        text: cleanReview,
        gameKey,
        gameTitle: cleanTitle,
        rating: clampedRating,
        gameStatus: status,
        wantCoop: Boolean(wantCoop),
        reactions: {},
        comments: [],
        createdAt: serverTimestamp(),
        updatedAt: serverTimestamp(),
      };
      if (cleanCover) payload.gameCoverUrl = cleanCover;
      await setDoc(ref, payload);
    }
  },

  async publishExistingReviews(
    family: Family,
    progresses: GameProgress[],
    existingPosts: SocialPost[],
    catalogGames: CatalogGame[],
  ): Promise<number> {
    const { uid } = requireClients();
    const publishedIds = new Set(existingPosts.map((p) => p.id));
    const coverByKey = new Map<string, string | null>();
    for (const g of catalogGames) {
      coverByKey.set(normalizeGameKey(g.title), g.coverUrl ?? null);
    }

    const unpublished = progresses.filter((gp) => {
      const hasContent = gp.rating > 0 || Boolean(gp.review?.trim());
      const key = gp.gameKey?.trim() || normalizeGameKey(gp.title);
      return hasContent && !publishedIds.has(socialReviewPostId(uid, key));
    });

    let publishedCount = 0;
    for (const gp of unpublished) {
      const key = gp.gameKey?.trim() || normalizeGameKey(gp.title);
      const cover = coverByKey.get(key) ?? coverByKey.get(normalizeGameKey(gp.title)) ?? null;
      await socialFeedRepository.upsertReviewPost(
        family,
        gp.title,
        parseGameStatus(gp.status),
        gp.rating,
        gp.review ?? '',
        gp.wantCoop,
        key,
        cover,
      );
      publishedCount++;
    }
    return publishedCount;
  },

  async toggleReaction(familyId: string, post: SocialPost, emoji: string): Promise<void> {
    const { db, uid } = requireClients();
    const updated: Record<string, string[]> = {};
    for (const [k, list] of Object.entries(post.reactions ?? {})) {
      updated[k] = [...list];
    }
    const existing = updated[emoji] ?? [];
    if (existing.includes(uid)) {
      const next = existing.filter((u) => u !== uid);
      if (next.length === 0) delete updated[emoji];
      else updated[emoji] = next;
    } else {
      updated[emoji] = [...existing, uid];
    }
    await updateDoc(doc(db, 'families', familyId, 'social_posts', post.id), {
      reactions: updated,
      updatedAt: serverTimestamp(),
    });
  },

  async addComment(familyId: string, post: SocialPost, text: string): Promise<void> {
    const { db, uid } = requireClients();
    const clean = text.trim().slice(0, 400);
    if (!clean) return;
    const current = post.comments ?? [];
    if (current.length >= 50) {
      throw new Error('Limite de 50 comentários por post atingido.');
    }
    const newComment: SocialPostComment = {
      id: crypto.randomUUID().slice(0, 10),
      authorId: uid,
      text: clean,
      createdAtMillis: Date.now(),
    };
    await updateDoc(doc(db, 'families', familyId, 'social_posts', post.id), {
      comments: [...current, newComment],
      updatedAt: serverTimestamp(),
    });
  },

  async deleteComment(family: Family, post: SocialPost, commentId: string): Promise<void> {
    const { db, uid } = requireClients();
    const current = post.comments ?? [];
    const target = current.find((c) => c.id === commentId);
    if (!target) return;
    const isAdmin = getMemberRole(family, uid) === 'ADMIN';
    if (target.authorId !== uid && post.authorId !== uid && !isAdmin) {
      throw new Error('Sem permissão para excluir este comentário.');
    }
    await updateDoc(doc(db, 'families', family.id, 'social_posts', post.id), {
      comments: current.filter((c) => c.id !== commentId),
      updatedAt: serverTimestamp(),
    });
  },

  async deletePost(familyId: string, postId: string): Promise<void> {
    const { db } = requireClients();
    await deleteDoc(doc(db, 'families', familyId, 'social_posts', postId));
  },

  // --- Family-Shared Member Game Progress (Jogando / Zerado / Platinado) ---

  observeMemberGameProgress(
    familyId: string,
    onData: (list: MemberGameProgress[]) => void,
    onError: (err: Error) => void,
  ): Unsubscribe {
    const clients = getFirebaseClients();
    const uid = clients?.auth.currentUser?.uid;
    if (!clients || !uid) {
      onData([]);
      return () => {};
    }
    const q = query(
      collection(clients.db, 'families', familyId, 'member_game_progress'),
      where('memberUids', 'array-contains', uid),
    );
    return onSnapshot(
      q,
      (snap) => {
        const list = snap.docs.map((d) => {
          const raw = d.data() as Record<string, unknown>;
          return {
            id: d.id,
            memberUids: Array.isArray(raw.memberUids) ? (raw.memberUids as string[]) : [],
            userId: typeof raw.userId === 'string' ? raw.userId : '',
            gameKey: typeof raw.gameKey === 'string' ? raw.gameKey : '',
            title: typeof raw.title === 'string' ? raw.title : '',
            status: typeof raw.status === 'string' ? raw.status : 'BACKLOG',
            rating: typeof raw.rating === 'number' ? raw.rating : 0,
            wantCoop: Boolean(raw.wantCoop),
            createdAt: (raw.createdAt as MemberGameProgress['createdAt']) ?? null,
            updatedAt: (raw.updatedAt as MemberGameProgress['updatedAt']) ?? null,
          } satisfies MemberGameProgress;
        });
        onData(list);
      },
      (err) => onError(err),
    );
  },

  async upsertMemberGameProgress(
    family: Family,
    gameKey: string,
    title: string,
    status: GameStatus,
    rating: number,
    wantCoop: boolean,
  ): Promise<void> {
    const { db, uid } = requireClients();
    const cleanTitle = title.trim().slice(0, 120);
    if (!cleanTitle) return;
    const safeKey = (gameKey.trim() || normalizeGameKey(cleanTitle)).slice(0, 128);
    const docId = memberProgressDocId(uid, safeKey);
    const ref = doc(db, 'families', family.id, 'member_game_progress', docId);
    const clampedRating = Math.max(0, Math.min(5, Math.round(rating)));

    const snap = await getDoc(ref);
    if (snap.exists()) {
      await updateDoc(ref, {
        title: cleanTitle,
        status,
        rating: clampedRating,
        wantCoop: Boolean(wantCoop),
        updatedAt: serverTimestamp(),
      });
    } else {
      await setDoc(ref, {
        memberUids: family.memberUids,
        userId: uid,
        gameKey: safeKey,
        title: cleanTitle,
        status,
        rating: clampedRating,
        wantCoop: Boolean(wantCoop),
        createdAt: serverTimestamp(),
        updatedAt: serverTimestamp(),
      });
    }
  },

  async syncMyProgressToFamily(
    family: Family,
    myGlobalProgress: GameProgress[],
    existingFamilyProgress: MemberGameProgress[],
  ): Promise<void> {
    const clients = getFirebaseClients();
    const uid = clients?.auth.currentUser?.uid;
    if (!clients || !uid || !family.memberUids.includes(uid)) return;
    const existingByKey = new Map<string, MemberGameProgress>();
    for (const p of existingFamilyProgress) {
      if (p.userId === uid) existingByKey.set(p.gameKey, p);
    }
    const toSync = myGlobalProgress
      .filter((gp) => {
        const key = gp.gameKey?.trim() || normalizeGameKey(gp.title);
        const existing = existingByKey.get(key);
        const st = parseGameStatus(gp.status);
        const meaningful = st !== 'BACKLOG' || gp.rating > 0 || gp.wantCoop;
        return (
          meaningful &&
          (!existing ||
            existing.status !== st ||
            existing.rating !== gp.rating ||
            existing.wantCoop !== gp.wantCoop)
        );
      })
      .slice(0, 40);

    for (const gp of toSync) {
      const key = gp.gameKey?.trim() || normalizeGameKey(gp.title);
      await socialFeedRepository
        .upsertMemberGameProgress(family, key, gp.title, parseGameStatus(gp.status), gp.rating, gp.wantCoop)
        .catch(() => {});
    }
  },
};
