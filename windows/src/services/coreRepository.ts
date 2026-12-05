import {
  Timestamp,
  arrayRemove,
  collection,
  deleteDoc,
  deleteField,
  doc,
  getDoc,
  getDocs,
  onSnapshot,
  query,
  runTransaction,
  serverTimestamp,
  setDoc,
  updateDoc,
  where,
  writeBatch,
  type Unsubscribe,
} from 'firebase/firestore';
import { deleteUser } from 'firebase/auth';
import { getFirebaseClients } from '../config/firebase';
import {
  AVATAR_COLORS,
  DEFAULT_DISCORD_CONFIG,
  type DiscordConfig,
  type Family,
  type GameProgress,
  type GameStatus,
  type PersonalWishlistFolder,
  type PersonalWishlistItem,
  type UserProfile,
  getMemberRole,
  javaStringHashCode,
  normalizeGameKey,
} from '../types/models';

const INVITE_ALPHABET = 'ABCDEFGHJKLMNPQRSTUVWXYZ23456789';

const SYNC_SUBCOLLECTIONS = [
  'accounts',
  'games',
  'active_sessions',
  'queue_entries',
  'scheduled_events',
  'subscriptions',
  'settlement_payments',
  'wishlist_folders',
  'wishlist_items',
  'crowdfund_goals',
  'play_logs',
  'chat_messages',
  'social_posts',
  'member_game_progress',
] as const;

const NO_UPDATED_AT_SUBCOLLECTIONS = new Set<string>(['settlement_payments', 'play_logs']);

function generateInviteCode(): string {
  const bytes = new Uint8Array(8);
  crypto.getRandomValues(bytes);
  let out = '';
  for (let i = 0; i < 8; i++) {
    out += INVITE_ALPHABET[bytes[i] % INVITE_ALPHABET.length];
  }
  return out;
}

function requireClients() {
  const clients = getFirebaseClients();
  if (!clients) throw new Error('Firebase não configurado.');
  const uid = clients.auth.currentUser?.uid;
  if (!uid) throw new Error('Usuário precisa estar autenticado com Google.');
  return { ...clients, uid };
}

function profileSnapshotMap(profile: UserProfile | null, fallbackName: string) {
  return {
    name: (profile?.name?.trim() || fallbackName || 'Jogador').slice(0, 60),
    handle: (profile?.handle?.trim() || '@player').slice(0, 40),
    avatarColorHex: (profile?.avatarColorHex?.trim() || '#CBA6F7').slice(0, 16),
    pixKey: (profile?.pixKey?.trim() || '').slice(0, 140),
    pixCity: (profile?.pixCity?.trim() || 'SAO PAULO').slice(0, 40),
    steamId: (profile?.steamId?.trim() || '').slice(0, 64),
  };
}

export const coreRepository = {
  observeUserProfile(
    onData: (profile: UserProfile | null) => void,
    onError: (err: Error) => void,
  ): Unsubscribe {
    const { db, uid } = requireClients();
    return onSnapshot(
      doc(db, 'users', uid),
      (snap) => {
        if (!snap.exists()) {
          onData(null);
          return;
        }
        const d = snap.data({ serverTimestamps: 'estimate' });
        onData({
          id: snap.id,
          name: String(d.name ?? ''),
          handle: String(d.handle ?? ''),
          avatarColorHex: String(d.avatarColorHex ?? '#CBA6F7'),
          pixKey: String(d.pixKey ?? ''),
          pixCity: String(d.pixCity ?? 'SAO PAULO'),
          steamId: String(d.steamId ?? ''),
          familyIds: Array.isArray(d.familyIds) ? d.familyIds.map(String) : [],
          fcmTokens: Array.isArray(d.fcmTokens) ? d.fcmTokens.map(String) : [],
          createdAt: d.createdAt ?? null,
          updatedAt: d.updatedAt ?? null,
        });
      },
      (err) => onError(err),
    );
  },

  observeFamilies(
    onData: (families: Family[]) => void,
    onError: (err: Error) => void,
  ): Unsubscribe {
    const { db, uid } = requireClients();
    const q = query(collection(db, 'families'), where('memberUids', 'array-contains', uid));
    return onSnapshot(
      q,
      (snap) => {
        const list: Family[] = snap.docs.map((docSnap) => {
          const d = docSnap.data({ serverTimestamps: 'estimate' });
          return {
            id: docSnap.id,
            name: String(d.name ?? ''),
            emoji: String(d.emoji ?? '🎮'),
            accentColorHex: String(d.accentColorHex ?? '#CBA6F7'),
            inviteCode: String(d.inviteCode ?? ''),
            memberUids: Array.isArray(d.memberUids) ? d.memberUids.map(String) : [],
            memberRoles: (d.memberRoles as Record<string, string>) ?? {},
            memberProfiles: (d.memberProfiles as Family['memberProfiles']) ?? {},
            discordConfig: (d.discordConfig as Partial<DiscordConfig>) ?? {},
            createdByUid: String(d.createdByUid ?? ''),
            createdAt: d.createdAt ?? null,
            updatedAt: d.updatedAt ?? null,
          };
        });
        onData(list);
      },
      (err) => onError(err),
    );
  },

  observeGlobalGameProgress(
    onData: (progress: GameProgress[]) => void,
    onError: (err: Error) => void,
  ): Unsubscribe {
    const { db, uid } = requireClients();
    return onSnapshot(
      collection(db, 'users', uid, 'game_progress'),
      (snap) => {
        const list: GameProgress[] = snap.docs.map((docSnap) => {
          const d = docSnap.data({ serverTimestamps: 'estimate' });
          return {
            id: docSnap.id,
            gameKey: String(d.gameKey ?? docSnap.id),
            title: String(d.title ?? ''),
            status: String(d.status ?? 'BACKLOG'),
            rating: Number(d.rating ?? 0),
            review: typeof d.review === 'string' ? d.review : null,
            wantCoop: Boolean(d.wantCoop),
            beatenAt: d.beatenAt ?? null,
            createdAt: d.createdAt ?? null,
            updatedAt: d.updatedAt ?? null,
          };
        });
        onData(list);
      },
      (err) => onError(err),
    );
  },

  observePersonalWishlists(
    onData: (folders: PersonalWishlistFolder[]) => void,
    onError: (err: Error) => void,
  ): Unsubscribe {
    const { db, uid } = requireClients();
    return onSnapshot(
      collection(db, 'users', uid, 'personal_wishlists'),
      (snap) => {
        const list: PersonalWishlistFolder[] = snap.docs.map((docSnap) => {
          const d = docSnap.data({ serverTimestamps: 'estimate' });
          const rawItems = Array.isArray(d.items) ? d.items : [];
          const items: PersonalWishlistItem[] = rawItems.map((it: Record<string, unknown>) => ({
            id: String(it.id ?? ''),
            title: String(it.title ?? ''),
            platform: String(it.platform ?? 'Steam'),
            estimatedPriceCents: Number(it.estimatedPriceCents ?? 0),
            targetPriceCents: Number(it.targetPriceCents ?? 0),
            lowestHistoryCents: Number(it.lowestHistoryCents ?? 0),
            coverUrl: typeof it.coverUrl === 'string' ? it.coverUrl : null,
          }));
          return {
            id: docSnap.id,
            name: String(d.name ?? ''),
            emoji: String(d.emoji ?? '⭐'),
            items,
            createdAt: d.createdAt ?? null,
            updatedAt: d.updatedAt ?? null,
          };
        });
        onData(list);
      },
      (err) => onError(err),
    );
  },

  async ensureUserProfileExists(): Promise<UserProfile> {
    const { db, auth, uid } = requireClients();
    const docRef = doc(db, 'users', uid);
    const snap = await getDoc(docRef);
    if (snap.exists()) {
      const d = snap.data({ serverTimestamps: 'estimate' });
      return {
        id: snap.id,
        name: String(d.name ?? 'Jogador'),
        handle: String(d.handle ?? '@player'),
        avatarColorHex: String(d.avatarColorHex ?? '#CBA6F7'),
        pixKey: String(d.pixKey ?? ''),
        pixCity: String(d.pixCity ?? 'SAO PAULO'),
        steamId: String(d.steamId ?? ''),
        familyIds: Array.isArray(d.familyIds) ? d.familyIds.map(String) : [],
        fcmTokens: Array.isArray(d.fcmTokens) ? d.fcmTokens.map(String) : [],
      };
    }

    const fbUser = auth.currentUser;
    const rawName = fbUser?.displayName?.trim() || 'Jogador';
    const handleBase =
      rawName
        .toLowerCase()
        .replace(/[^a-z0-9]/g, '')
        .slice(0, 16) || 'player';
    const defaultColor = AVATAR_COLORS[Math.abs(javaStringHashCode(uid)) % AVATAR_COLORS.length];

    const payload = {
      name: rawName.slice(0, 60),
      handle: `@${handleBase}`,
      avatarColorHex: defaultColor,
      pixKey: '',
      pixCity: 'SAO PAULO',
      steamId: '',
      familyIds: [] as string[],
      createdAt: serverTimestamp(),
      updatedAt: serverTimestamp(),
    };
    await setDoc(docRef, payload);
    return {
      id: uid,
      name: payload.name,
      handle: payload.handle,
      avatarColorHex: payload.avatarColorHex,
      pixKey: payload.pixKey,
      pixCity: payload.pixCity,
      steamId: payload.steamId,
      familyIds: payload.familyIds,
      fcmTokens: [],
      createdAt: null,
      updatedAt: null,
    };
  },

  async updateUserProfile(
    name: string,
    handle: string,
    avatarColorHex: string,
    pixKey: string,
    pixCity: string,
    steamId: string,
    currentFamilyIds: string[],
  ): Promise<void> {
    const { db, uid } = requireClients();
    const cleanName = (name.trim() || 'Jogador').slice(0, 60);
    const trimmedHandle = handle.trim();
    const cleanHandle = (
      trimmedHandle
        ? trimmedHandle.startsWith('@')
          ? trimmedHandle
          : `@${trimmedHandle}`
        : '@player'
    ).slice(0, 40);
    const cleanColor = (avatarColorHex.trim() || '#CBA6F7').slice(0, 16);
    const cleanPix = pixKey.trim().slice(0, 140);
    const cleanCity = (pixCity.trim() || 'SAO PAULO').slice(0, 40);
    const cleanSteam = steamId.trim().slice(0, 64);

    await updateDoc(doc(db, 'users', uid), {
      name: cleanName,
      handle: cleanHandle,
      avatarColorHex: cleanColor,
      pixKey: cleanPix,
      pixCity: cleanCity,
      steamId: cleanSteam,
      updatedAt: serverTimestamp(),
    });

    const snapMap = {
      name: cleanName,
      handle: cleanHandle,
      avatarColorHex: cleanColor,
      pixKey: cleanPix,
      pixCity: cleanCity,
      steamId: cleanSteam,
    };

    await Promise.allSettled(
      currentFamilyIds.map((famId) =>
        updateDoc(doc(db, 'families', famId), {
          [`memberProfiles.${uid}`]: snapMap,
          updatedAt: serverTimestamp(),
        }),
      ),
    );
  },

  async createFamily(
    name: string,
    emoji: string,
    accentColorHex: string,
    userProfile: UserProfile | null,
  ): Promise<string> {
    const { db, auth, uid } = requireClients();
    const cleanName = (name.trim() || 'Meu Squad').slice(0, 60);
    const cleanEmoji = (emoji.trim() || '🎮').slice(0, 12);
    const cleanAccent = (accentColorHex.trim() || '#CBA6F7').slice(0, 16);
    const inviteCode = generateInviteCode();

    const familyRef = doc(collection(db, 'families'));
    const inviteRef = doc(db, 'invite_codes', inviteCode);
    const userRef = doc(db, 'users', uid);
    const snapMap = profileSnapshotMap(userProfile, auth.currentUser?.displayName || 'Jogador');

    await runTransaction(db, async (tx) => {
      const userSnap = await tx.get(userRef);
      tx.set(inviteRef, {
        familyId: familyRef.id,
        familyName: cleanName,
        familyEmoji: cleanEmoji,
        active: true,
        createdByUid: uid,
        createdAt: serverTimestamp(),
        updatedAt: serverTimestamp(),
      });
      tx.set(familyRef, {
        name: cleanName,
        emoji: cleanEmoji,
        accentColorHex: cleanAccent,
        inviteCode,
        memberUids: [uid],
        memberRoles: { [uid]: 'ADMIN' },
        memberProfiles: { [uid]: snapMap },
        discordConfig: { ...DEFAULT_DISCORD_CONFIG },
        createdByUid: uid,
        createdAt: serverTimestamp(),
        updatedAt: serverTimestamp(),
      });
      if (userSnap.exists()) {
        const existingIds = Array.isArray(userSnap.data()?.familyIds)
          ? (userSnap.data()?.familyIds as string[])
          : [];
        const updatedIds = Array.from(new Set([...existingIds, familyRef.id]));
        tx.update(userRef, {
          familyIds: updatedIds,
          updatedAt: serverTimestamp(),
        });
      }
    });

    return familyRef.id;
  },

  async joinFamilyByInviteCode(rawCode: string, userProfile: UserProfile | null): Promise<string> {
    const { db, auth, uid } = requireClients();
    const code = rawCode
      .trim()
      .toUpperCase()
      .replace(/[^A-Z0-9_-]/g, '');
    if (code.length < 4) {
      throw new Error('Código de convite inválido (mínimo 4 caracteres).');
    }

    const inviteRef = doc(db, 'invite_codes', code);
    const userRef = doc(db, 'users', uid);
    const snapMap = profileSnapshotMap(userProfile, auth.currentUser?.displayName || 'Jogador');

    return runTransaction(db, async (tx) => {
      const inviteSnap = await tx.get(inviteRef);
      if (!inviteSnap.exists() || inviteSnap.data()?.active !== true) {
        throw new Error('Código de convite não encontrado ou expirado.');
      }
      const familyId = String(inviteSnap.data()?.familyId ?? '');
      if (!familyId) throw new Error('Convite inválido.');

      const familyRef = doc(db, 'families', familyId);
      const [famSnap, userSnap] = await Promise.all([tx.get(familyRef), tx.get(userRef)]);
      if (!famSnap.exists()) {
        throw new Error('Família não encontrada.');
      }

      const famData = famSnap.data();
      const existingMembers: string[] = Array.isArray(famData.memberUids)
        ? famData.memberUids.map(String)
        : [];
      if (existingMembers.includes(uid)) {
        return familyId;
      }

      const existingRoles = (famData.memberRoles as Record<string, string>) ?? {};
      const existingProfiles = (famData.memberProfiles as Record<string, unknown>) ?? {};

      tx.update(familyRef, {
        memberUids: [...existingMembers, uid],
        memberRoles: { ...existingRoles, [uid]: 'MEMBER' },
        memberProfiles: { ...existingProfiles, [uid]: snapMap },
        updatedAt: serverTimestamp(),
      });

      if (userSnap.exists()) {
        const existingIds: string[] = Array.isArray(userSnap.data()?.familyIds)
          ? (userSnap.data()?.familyIds as string[])
          : [];
        tx.update(userRef, {
          familyIds: Array.from(new Set([...existingIds, familyId])),
          updatedAt: serverTimestamp(),
        });
      }

      return familyId;
    });
  },

  async updateFamilySettings(
    family: Family,
    name: string,
    emoji: string,
    accentColorHex: string,
    discordConfig: DiscordConfig,
  ): Promise<void> {
    const { db } = requireClients();
    const cleanName = (name.trim() || family.name || 'Squad').slice(0, 60);
    const cleanEmoji = (emoji.trim() || family.emoji || '🎮').slice(0, 12);
    const cleanAccent = (accentColorHex.trim() || family.accentColorHex || '#CBA6F7').slice(0, 16);

    await updateDoc(doc(db, 'families', family.id), {
      name: cleanName,
      emoji: cleanEmoji,
      accentColorHex: cleanAccent,
      discordConfig,
      updatedAt: serverTimestamp(),
    });

    if (family.inviteCode?.trim()) {
      try {
        await updateDoc(doc(db, 'invite_codes', family.inviteCode.trim()), {
          familyName: cleanName,
          familyEmoji: cleanEmoji,
          updatedAt: serverTimestamp(),
        });
      } catch {
        // Best-effort invite metadata sync
      }
    }
  },

  async regenerateInviteCode(family: Family): Promise<string> {
    const { db, uid } = requireClients();
    const newCode = generateInviteCode();
    const familyRef = doc(db, 'families', family.id);
    const newInviteRef = doc(db, 'invite_codes', newCode);
    const oldCode = family.inviteCode?.trim();

    await runTransaction(db, async (tx) => {
      if (oldCode) {
        const oldRef = doc(db, 'invite_codes', oldCode);
        const oldSnap = await tx.get(oldRef);
        if (oldSnap.exists()) {
          tx.update(oldRef, { active: false, updatedAt: serverTimestamp() });
        }
      }
      tx.set(newInviteRef, {
        familyId: family.id,
        familyName: family.name,
        familyEmoji: family.emoji,
        active: true,
        createdByUid: uid,
        createdAt: serverTimestamp(),
        updatedAt: serverTimestamp(),
      });
      tx.update(familyRef, {
        inviteCode: newCode,
        updatedAt: serverTimestamp(),
      });
    });

    return newCode;
  },

  async toggleMemberAdminRole(family: Family, targetUid: string): Promise<void> {
    const { db } = requireClients();
    const currentRole = getMemberRole(family, targetUid);
    const nextRole = currentRole === 'ADMIN' ? 'MEMBER' : 'ADMIN';
    await updateDoc(doc(db, 'families', family.id), {
      memberRoles: { ...family.memberRoles, [targetUid]: nextRole },
      updatedAt: serverTimestamp(),
    });
  },

  async syncSubcollectionMemberUids(family: Family): Promise<void> {
    if (family.memberUids.length <= 1) return;
    const { db, uid } = requireClients();
    const targetSet = new Set(family.memberUids);
    const staleRefs: Array<{ ref: ReturnType<typeof doc>; noUpdatedAt: boolean }> = [];

    for (const sub of SYNC_SUBCOLLECTIONS) {
      try {
        const q = query(
          collection(db, 'families', family.id, sub),
          where('memberUids', 'array-contains', uid),
        );
        const snap = await getDocs(q);
        for (const d of snap.docs) {
          const docUids: string[] = Array.isArray(d.data().memberUids)
            ? d.data().memberUids.map(String)
            : [];
          if (docUids.length !== targetSet.size || docUids.some((x) => !targetSet.has(x))) {
            staleRefs.push({ ref: d.ref, noUpdatedAt: NO_UPDATED_AT_SUBCOLLECTIONS.has(sub) });
          }
          if (staleRefs.length >= 400) break;
        }
        if (staleRefs.length >= 400) break;
      } catch {
        // Skip subcollection if read fails transiently
      }
    }

    if (staleRefs.length === 0) return;

    const batch = writeBatch(db);
    for (const item of staleRefs) {
      if (item.noUpdatedAt) {
        batch.update(item.ref, { memberUids: family.memberUids });
      } else {
        batch.update(item.ref, { memberUids: family.memberUids, updatedAt: serverTimestamp() });
      }
    }
    await batch.commit();
  },

  async upsertGlobalGameProgress(
    title: string,
    status: GameStatus,
    rating: number,
    review: string | null,
    wantCoop: boolean,
    existing: GameProgress | null,
  ): Promise<void> {
    const { db, uid } = requireClients();
    const gameKey = existing?.gameKey || normalizeGameKey(title);
    const docRef = doc(db, 'users', uid, 'game_progress', gameKey);
    const cleanTitle = title.trim().slice(0, 120);
    const clampedRating = Math.min(5, Math.max(0, Math.round(rating)));
    const cleanReview = review?.trim().slice(0, 600) || '';
    const beatenAt =
      status === 'ZERADO' || status === 'PLATINADO'
        ? (existing?.beatenAt ?? Timestamp.now())
        : (existing?.beatenAt ?? null);

    if (!existing) {
      const payload: Record<string, unknown> = {
        gameKey,
        title: cleanTitle,
        status,
        rating: clampedRating,
        wantCoop,
        createdAt: serverTimestamp(),
        updatedAt: serverTimestamp(),
      };
      if (cleanReview) payload.review = cleanReview;
      if (beatenAt) payload.beatenAt = beatenAt;
      await setDoc(docRef, payload);
    } else {
      const payload: Record<string, unknown> = {
        title: cleanTitle,
        status,
        rating: clampedRating,
        review: cleanReview,
        wantCoop,
        updatedAt: serverTimestamp(),
      };
      if (beatenAt) payload.beatenAt = beatenAt;
      await updateDoc(docRef, payload);
    }
  },

  async createPersonalWishlistFolder(name: string, emoji: string): Promise<void> {
    const { db, uid } = requireClients();
    const ref = doc(collection(db, 'users', uid, 'personal_wishlists'));
    await setDoc(ref, {
      name: (name.trim() || 'Meus Desejos').slice(0, 60),
      emoji: (emoji.trim() || '⭐').slice(0, 12),
      items: [],
      createdAt: serverTimestamp(),
      updatedAt: serverTimestamp(),
    });
  },

  async addItemToPersonalWishlist(
    folder: PersonalWishlistFolder,
    item: PersonalWishlistItem,
  ): Promise<void> {
    const { db, uid } = requireClients();
    const mapItem = (it: PersonalWishlistItem) => {
      const out: Record<string, unknown> = {
        id: it.id,
        title: it.title.trim().slice(0, 120),
        platform: (it.platform.trim() || 'Steam').slice(0, 40),
        estimatedPriceCents: Math.max(0, Math.round(it.estimatedPriceCents)),
        targetPriceCents: Math.max(0, Math.round(it.targetPriceCents)),
        lowestHistoryCents: Math.max(0, Math.round(it.lowestHistoryCents)),
      };
      if (it.coverUrl?.trim()) out.coverUrl = it.coverUrl.trim().slice(0, 500);
      return out;
    };
    const nextItems = [...folder.items, item].slice(0, 100).map(mapItem);
    await updateDoc(doc(db, 'users', uid, 'personal_wishlists', folder.id), {
      items: nextItems,
      updatedAt: serverTimestamp(),
    });
  },

  async deleteFamily(family: Family): Promise<void> {
    const { db, uid } = requireClients();
    if (getMemberRole(family, uid) !== 'ADMIN') {
      throw new Error('Apenas administradores podem excluir a família.');
    }

    const subcollections = [
      'accounts',
      'games',
      'active_sessions',
      'queue_entries',
      'scheduled_events',
      'subscriptions',
      'settlement_payments',
      'wishlist_folders',
      'wishlist_items',
      'crowdfund_goals',
      'play_logs',
      'chat_messages',
      'social_posts',
      'member_game_progress',
    ] as const;

    for (const sub of subcollections) {
      try {
        const snap = await getDocs(
          query(
            collection(db, 'families', family.id, sub),
            where('memberUids', 'array-contains', uid),
          ),
        );
        for (let i = 0; i < snap.docs.length; i += 200) {
          const batch = writeBatch(db);
          for (const d of snap.docs.slice(i, i + 200)) {
            batch.delete(d.ref);
          }
          await batch.commit();
        }
      } catch {
        // Best-effort subcollection cleanup before deleting root doc
      }
    }

    await deleteDoc(doc(db, 'families', family.id, 'read_states', uid)).catch(() => {});

    if (family.inviteCode?.trim()) {
      await deleteDoc(doc(db, 'invite_codes', family.inviteCode.trim())).catch(() => {});
    }

    await deleteDoc(doc(db, 'families', family.id));

    await updateDoc(doc(db, 'users', uid), {
      familyIds: arrayRemove(family.id),
      updatedAt: serverTimestamp(),
    }).catch(() => {});
  },

  async leaveFamily(family: Family): Promise<void> {
    const { db, uid } = requireClients();
    if (!family.memberUids.includes(uid)) return;
    if (family.memberUids.length <= 1) {
      throw new Error('Você é o único membro desta família. Use a opção Excluir Família.');
    }

    await updateDoc(doc(db, 'families', family.id), {
      memberUids: arrayRemove(uid),
      [`memberRoles.${uid}`]: deleteField(),
      [`memberProfiles.${uid}`]: deleteField(),
      updatedAt: serverTimestamp(),
    });

    await updateDoc(doc(db, 'users', uid), {
      familyIds: arrayRemove(family.id),
      updatedAt: serverTimestamp(),
    }).catch(() => {});
  },

  async removeItemFromPersonalWishlist(
    folder: PersonalWishlistFolder,
    itemId: string,
  ): Promise<void> {
    const { db, uid } = requireClients();
    const mapItem = (it: PersonalWishlistItem) => {
      const out: Record<string, unknown> = {
        id: it.id,
        title: it.title.trim().slice(0, 120),
        platform: (it.platform.trim() || 'Steam').slice(0, 40),
        estimatedPriceCents: Math.max(0, Math.round(it.estimatedPriceCents)),
        targetPriceCents: Math.max(0, Math.round(it.targetPriceCents)),
        lowestHistoryCents: Math.max(0, Math.round(it.lowestHistoryCents)),
      };
      if (it.coverUrl?.trim()) out.coverUrl = it.coverUrl.trim().slice(0, 500);
      return out;
    };
    const nextItems = folder.items.filter((it) => it.id !== itemId).map(mapItem);
    await updateDoc(doc(db, 'users', uid, 'personal_wishlists', folder.id), {
      items: nextItems,
      updatedAt: serverTimestamp(),
    });
  },

  async deletePersonalWishlistFolder(folderId: string): Promise<void> {
    const { db, uid } = requireClients();
    await deleteDoc(doc(db, 'users', uid, 'personal_wishlists', folderId));
  },

  async deleteCurrentUserAccount(families: Family[]): Promise<void> {
    const { db, auth, uid } = requireClients();
    const fbUser = auth.currentUser;
    if (!fbUser) throw new Error('Usuário não autenticado.');

    const tokenRes = await fbUser.getIdTokenResult();
    const authTimeSec = Number(tokenRes.claims.auth_time ?? 0);
    const nowSec = Math.floor(Date.now() / 1000);
    if (authTimeSec > 0 && nowSec - authTimeSec > 270) {
      throw new Error('Por segurança, saia e entre novamente com o Google antes de excluir sua conta.');
    }

    for (const fam of families) {
      const role = getMemberRole(fam, uid);
      if (fam.memberUids.length <= 1 && role === 'ADMIN') {
        if (fam.inviteCode?.trim()) {
          await deleteDoc(doc(db, 'invite_codes', fam.inviteCode.trim())).catch(() => {});
        }
        await deleteDoc(doc(db, 'families', fam.id)).catch(() => {});
      } else if (fam.memberUids.includes(uid)) {
        await updateDoc(doc(db, 'families', fam.id), {
          memberUids: arrayRemove(uid),
          [`memberRoles.${uid}`]: deleteField(),
          [`memberProfiles.${uid}`]: deleteField(),
          updatedAt: serverTimestamp(),
        }).catch(() => {});
      }
    }

    for (const sub of ['game_progress', 'personal_wishlists'] as const) {
      const snap = await getDocs(collection(db, 'users', uid, sub));
      for (let i = 0; i < snap.docs.length; i += 200) {
        const batch = writeBatch(db);
        for (const d of snap.docs.slice(i, i + 200)) {
          batch.delete(d.ref);
        }
        await batch.commit();
      }
    }

    await deleteDoc(doc(db, 'users', uid));
    await deleteUser(fbUser);
  },
};
