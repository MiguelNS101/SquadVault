import { getFirebaseClients, resolveAppConfig } from '../config/firebase';
import { DiscordWebhookEngine } from '../domain/discordWebhookEngine';
import {
  type DiscordConfig,
  type DiscordTrigger,
  type SquadTab,
  isDiscordTriggerEnabled,
} from '../types/models';
import { tauriBridge } from './tauriBridge';

export type GameSearchSource = 'ALL' | 'STEAM' | 'NINTENDO' | 'XBOX' | 'PLAYSTATION';

export const GAME_SEARCH_SOURCES: Array<{ id: GameSearchSource; label: string; platformName: string }> = [
  { id: 'ALL', label: 'Todas', platformName: 'Multiplataforma' },
  { id: 'STEAM', label: 'Steam', platformName: 'Steam' },
  { id: 'NINTENDO', label: 'Switch', platformName: 'Nintendo Switch' },
  { id: 'XBOX', label: 'Xbox', platformName: 'Xbox' },
  { id: 'PLAYSTATION', label: 'PSN', platformName: 'PlayStation' },
];

export interface GameSearchResult {
  appId: string;
  title: string;
  coverUrl: string;
  thumbnailUrl: string;
  priceCentsBrl: number | null;
  originalPriceCentsBrl: number | null;
  platforms: string[];
  sourcePlatform: string;
  discountPercent: number;
  prefilledGenres: string[];
  prefilledYear: number | null;
  prefilledCoop: boolean;
  prefilledHours: number | null;
  prefilledMaxCoopPlayers?: number | null;
  steamAppId?: string | null;
}

export interface GameDetailsMetadata {
  releaseYear: number | null;
  genres: string[];
  coop: boolean;
  coverUrl: string | null;
}

export interface SteamPromoQuote {
  appId: string;
  matchedTitle: string;
  finalPriceCents: number;
  originalPriceCents: number;
  discountPercent: number;
  coverUrl: string;
  isOnSale: boolean;
}

export interface SteamRecentGameDto {
  appid: number;
  name: string;
  playtime_2weeks: number;
  playtime_forever: number;
}

export interface SteamOwnedGameDto {
  appid: number;
  name: string;
  playtime_forever: number;
  cover_url?: string | null;
}

export interface SteamLivePlayers {
  appId: string;
  matchedTitle: string;
  playerCount: number;
}

export interface ItadPriceSnapshot {
  priceCents: number;
  regularCents: number;
  discountPercent: number;
  shop: string;
  timestamp: string | null;
  url: string | null;
}

export interface ItadPriceHistoryPoint {
  timestamp: string;
  priceCents: number;
  shop: string;
  discountPercent: number;
}

export interface ItadPriceInsights {
  gameId: string;
  currency: string;
  current: ItadPriceSnapshot | null;
  lowest: ItadPriceSnapshot | null;
  history: ItadPriceHistoryPoint[];
  gameUrl: string | null;
  isAtHistoricLow: boolean;
}

export interface TimeToBeatInsights {
  igdbGameId: number;
  matchedTitle: string;
  hastilyHours: number | null;
  normallyHours: number | null;
  completelyHours: number | null;
  count: number;
  hasAnyTime: boolean;
}

export interface GameInsights {
  steamPlayers: SteamLivePlayers | null;
  itad: ItadPriceInsights | null;
  timeToBeat: TimeToBeatInsights | null;
  itadConfigured: boolean;
  igdbConfigured: boolean;
  hasAnyData: boolean;
}

export type PushNotifyType = 'CHAT' | 'NUDGE' | 'TWO_FA_REQUEST' | 'TWO_FA_REPLY';

function normalizeTitle(raw: string): string {
  return raw
    .toLowerCase()
    .trim()
    .normalize('NFD')
    .replace(/[\u0300-\u036f]/g, '')
    .replace(/[^a-z0-9]/g, '');
}

function isConsoleExclusiveHint(platform?: string | null): boolean {
  const p = (platform ?? '').trim().toLowerCase();
  if (!p || p === 'all' || p === 'multiplataforma') return false;
  if (p.includes('steam') || p.includes('pc') || p.includes('windows')) return false;
  return (
    p.includes('switch') ||
    p.includes('nintendo') ||
    p.includes('playstation') ||
    p.includes('psn') ||
    p.includes('ps4') ||
    p.includes('ps5') ||
    p.includes('xbox')
  );
}

async function getCurrentFirebaseIdToken(): Promise<string | null> {
  try {
    const clients = getFirebaseClients();
    const user = clients?.auth.currentUser;
    if (!user) return null;
    return await user.getIdToken(false);
  } catch {
    return null;
  }
}

export function steamHeaderUrl(appId: string | number): string {
  return `https://shared.fastly.steamstatic.com/store_item_assets/steam/apps/${appId}/header.jpg`;
}

// ===== 1. Steam Web API Client (via Cloudflare Worker) =====
export const steamWebApiClient = {
  async fetchRecentlyPlayed(steamId: string): Promise<SteamRecentGameDto[]> {
    const clean = steamId.trim();
    if (!/^\d{17}$/.test(clean)) {
      throw new Error('Informe seu SteamID64 (17 dígitos) em Configurações antes de sincronizar.');
    }
    const base = resolveAppConfig().steamProxyUrl;
    const token = await getCurrentFirebaseIdToken();
    const headers: Record<string, string> = { Accept: 'application/json' };
    if (token) headers.Authorization = `Bearer ${token}`;

    const resp = await tauriBridge.httpRequest({
      url: `${base}/steam/recent?steamId=${encodeURIComponent(clean)}&count=25`,
      method: 'GET',
      headers,
      timeoutMs: 18_000,
    });

    const parsed = resp.body ? JSON.parse(resp.body) : null;
    if (!resp.ok) {
      throw new Error(parsed?.error || `Erro HTTP ${resp.status} ao sincronizar com a Steam.`);
    }
    if (parsed?.error) throw new Error(parsed.error);

    const games: SteamRecentGameDto[] = Array.isArray(parsed?.response?.games)
      ? parsed.response.games
      : [];
    return games.filter((g) => g.name?.trim() && (g.playtime_2weeks ?? 0) > 0);
  },

  async fetchOwnedGames(steamId: string): Promise<SteamOwnedGameDto[]> {
    const clean = steamId.trim();
    if (!/^\d{17}$/.test(clean)) {
      throw new Error('Informe um SteamID64 válido (17 dígitos) para importar sua biblioteca.');
    }
    const base = resolveAppConfig().steamProxyUrl;
    const token = await getCurrentFirebaseIdToken();
    const headers: Record<string, string> = { Accept: 'application/json' };
    if (token) headers.Authorization = `Bearer ${token}`;

    const resp = await tauriBridge.httpRequest({
      url: `${base}/steam/owned?steamId=${encodeURIComponent(clean)}`,
      method: 'GET',
      headers,
      timeoutMs: 20_000,
    });

    const parsed = resp.body ? JSON.parse(resp.body) : null;
    if (!resp.ok) {
      if (resp.status === 404) {
        throw new Error('Rota /steam/owned ainda não publicada no Cloudflare Worker.');
      }
      throw new Error(parsed?.error || `Erro HTTP ${resp.status} ao buscar biblioteca Steam.`);
    }
    if (parsed?.error) throw new Error(parsed.error);

    const games: SteamOwnedGameDto[] = Array.isArray(parsed?.games) ? parsed.games : [];
    return games.filter((g) => g.appid > 0 && g.name?.trim());
  },
};

// ===== 2. Game Database Client (IGDB via Worker + Steam BR + Promo Radar) =====
const searchCache = new Map<string, GameSearchResult[]>();
const promoCache = new Map<string, SteamPromoQuote>();

function mapIgdbPlatform(slug: string): string | null {
  const s = slug.toLowerCase();
  if (s === 'pc') return 'Steam';
  if (s === 'playstation') return 'PlayStation';
  if (s === 'xbox') return 'Xbox';
  if (s === 'nintendo') return 'Nintendo Switch';
  return null;
}

async function searchIgdbViaWorker(queryStr: string, source: GameSearchSource): Promise<GameSearchResult[]> {
  const base = resolveAppConfig().steamProxyUrl;
  const platformParam =
    source === 'STEAM'
      ? 'pc'
      : source === 'NINTENDO'
        ? 'switch'
        : source === 'XBOX'
          ? 'xbox'
          : source === 'PLAYSTATION'
            ? 'playstation'
            : 'all';

  const token = await getCurrentFirebaseIdToken();
  const headers: Record<string, string> = { Accept: 'application/json' };
  if (token) headers.Authorization = `Bearer ${token}`;

  const url = `${base}/igdb/search?q=${encodeURIComponent(queryStr)}&platform=${platformParam}&pageSize=8`;
  const resp = await tauriBridge.httpRequest({ url, method: 'GET', headers, timeoutMs: 8_000 });
  if (!resp.ok || !resp.body) return [];

  const data = JSON.parse(resp.body);
  const rawList = Array.isArray(data?.results) ? data.results : [];
  return rawList
    .map((g: Record<string, unknown>): GameSearchResult | null => {
      const name = String(g.name ?? '').trim();
      if (!name) return null;
      const rawPlatforms = Array.isArray(g.parent_platforms)
        ? g.parent_platforms.map((p) => mapIgdbPlatform(String(p))).filter((x): x is string => Boolean(x))
        : [];
      const platforms = rawPlatforms.length > 0 ? Array.from(new Set(rawPlatforms)) : ['Multiplataforma'];
      const preferredSource =
        source === 'NINTENDO'
          ? 'Nintendo Switch'
          : source === 'XBOX'
            ? 'Xbox'
            : source === 'PLAYSTATION'
              ? 'PlayStation'
              : source === 'STEAM'
                ? 'Steam'
                : platforms[0];
      const released = String(g.released ?? '');
      const yearNum = /^\d{4}/.test(released) ? Number(released.slice(0, 4)) : null;
      const cover = String(g.cover_url ?? g.background_image ?? '').trim();
      const thumb = String(g.thumbnail_url ?? '').trim() || cover;
      const playtime = Number(g.playtime ?? 0);
      const maxCoopRaw = Number(g.max_coop_players ?? 0);
      return {
        appId: `igdb_${g.id}`,
        title: name,
        coverUrl: cover,
        thumbnailUrl: thumb,
        priceCentsBrl: null,
        originalPriceCentsBrl: null,
        platforms,
        sourcePlatform: preferredSource,
        discountPercent: 0,
        prefilledGenres: Array.isArray(g.genres) ? g.genres.map(String).filter(Boolean).slice(0, 3) : [],
        prefilledYear: yearNum,
        prefilledCoop: Boolean(g.coop),
        prefilledHours: playtime > 0 ? Math.round(playtime) : null,
        prefilledMaxCoopPlayers: maxCoopRaw > 1 ? maxCoopRaw : null,
        steamAppId: null,
      };
    })
    .filter((x: GameSearchResult | null): x is GameSearchResult => x !== null);
}

async function searchSteamStore(queryStr: string): Promise<GameSearchResult[]> {
  const url = `https://store.steampowered.com/api/storesearch/?term=${encodeURIComponent(queryStr)}&l=brazilian&cc=BR`;
  const resp = await tauriBridge.httpRequest({
    url,
    method: 'GET',
    headers: { Accept: 'application/json' },
    timeoutMs: 7_000,
  });
  if (!resp.ok || !resp.body) return [];
  const json = JSON.parse(resp.body);
  const items = Array.isArray(json?.items) ? json.items : [];
  return items.slice(0, 8).map((it: Record<string, unknown>): GameSearchResult => {
    const id = String(it.id ?? '');
    const price = it.price as { final?: number; initial?: number } | undefined;
    const finalCents = typeof price?.final === 'number' ? price.final : null;
    const initCents = typeof price?.initial === 'number' ? price.initial : finalCents;
    const disc =
      finalCents !== null && initCents !== null && initCents > finalCents && initCents > 0
        ? Math.round(((initCents - finalCents) / initCents) * 100)
        : 0;
    const cover = id ? steamHeaderUrl(id) : String(it.tiny_image ?? '');
    return {
      appId: id,
      title: String(it.name ?? '').trim(),
      coverUrl: cover,
      thumbnailUrl: String(it.tiny_image ?? cover),
      priceCentsBrl: finalCents,
      originalPriceCentsBrl: initCents,
      platforms: ['Steam'],
      sourcePlatform: 'Steam',
      discountPercent: disc,
      prefilledGenres: [],
      prefilledYear: null,
      prefilledCoop: false,
      prefilledHours: null,
      prefilledMaxCoopPlayers: null,
      steamAppId: /^\d+$/.test(id) ? id : null,
    };
  });
}

function enrichWithSteamPrices(
  igdbResults: GameSearchResult[],
  steamResults: GameSearchResult[],
): GameSearchResult[] {
  if (steamResults.length === 0) return igdbResults;
  const byNorm = new Map(steamResults.map((s) => [normalizeTitle(s.title), s]));
  return igdbResults.map((item) => {
    const onSteam = item.platforms.some((p) => p.toLowerCase() === 'steam' || p.toLowerCase() === 'pc');
    const match = onSteam ? byNorm.get(normalizeTitle(item.title)) : undefined;
    if (!match) return item;
    const numericSteamId = /^\d+$/.test(match.appId) ? match.appId : item.steamAppId ?? null;
    return {
      ...item,
      coverUrl: item.coverUrl || match.coverUrl,
      thumbnailUrl: item.thumbnailUrl || match.thumbnailUrl,
      priceCentsBrl: match.priceCentsBrl ?? item.priceCentsBrl,
      originalPriceCentsBrl: match.originalPriceCentsBrl ?? item.originalPriceCentsBrl,
      discountPercent: match.priceCentsBrl !== null ? match.discountPercent : item.discountPercent,
      steamAppId: numericSteamId,
    };
  });
}

export const gameDatabaseClient = {
  async searchGames(queryStr: string, source: GameSearchSource = 'ALL'): Promise<GameSearchResult[]> {
    const trimmed = queryStr.trim();
    if (trimmed.length < 2) return [];

    const cacheKey = `${source}:${normalizeTitle(trimmed)}`;
    const cached = searchCache.get(cacheKey);
    if (cached && cached.length > 0) return cached;

    const [igdbRes, steamRes] = await Promise.all([
      searchIgdbViaWorker(trimmed, source).catch(() => []),
      source === 'ALL' || source === 'STEAM' ? searchSteamStore(trimmed).catch(() => []) : Promise.resolve([]),
    ]);

    let combined: GameSearchResult[] = [];
    if (igdbRes.length > 0) {
      const enriched = enrichWithSteamPrices(igdbRes, steamRes);
      if (source === 'STEAM' && steamRes.length > 0) {
        const seen = new Set<string>();
        for (const item of [...enriched, ...steamRes]) {
          const k = normalizeTitle(item.title);
          if (!seen.has(k)) {
            seen.add(k);
            combined.push(item);
          }
          if (combined.length >= 10) break;
        }
      } else {
        combined = enriched.slice(0, 10);
      }
    } else {
      combined = steamRes.slice(0, 10);
    }

    if (combined.length > 0) {
      if (searchCache.size >= 120) searchCache.clear();
      searchCache.set(cacheKey, combined);
    }
    return combined;
  },

  async fetchGameDetails(appId: string): Promise<GameDetailsMetadata | null> {
    const clean = appId.trim();
    if (!clean || !/^\d+$/.test(clean)) return null;
    try {
      const url = `https://store.steampowered.com/api/appdetails?appids=${clean}&l=brazilian&cc=BR`;
      const resp = await tauriBridge.httpRequest({ url, method: 'GET', timeoutMs: 8_000 });
      if (!resp.ok || !resp.body) return null;
      const root = JSON.parse(resp.body);
      const entry = root?.[clean];
      if (!entry?.success || !entry?.data) return null;
      const d = entry.data;
      const genres: string[] = Array.isArray(d.genres)
        ? d.genres.map((g: { description?: string }) => String(g.description ?? '')).filter(Boolean).slice(0, 3)
        : [];
      const cats: Array<{ id?: number; description?: string }> = Array.isArray(d.categories) ? d.categories : [];
      const coop = cats.some(
        (c) =>
          c.id === 9 ||
          c.id === 38 ||
          c.id === 39 ||
          String(c.description ?? '').toLowerCase().includes('coop') ||
          String(c.description ?? '').toLowerCase().includes('co-op'),
      );
      const dateStr = String(d.release_date?.date ?? '');
      const yearMatch = dateStr.match(/\b(19\d{2}|20\d{2})\b/);
      return {
        releaseYear: yearMatch ? Number(yearMatch[1]) : null,
        genres,
        coop,
        coverUrl: typeof d.header_image === 'string' ? d.header_image : steamHeaderUrl(clean),
      };
    } catch {
      return null;
    }
  },

  async checkSteamPromoByTitle(title: string, forceRefresh = false): Promise<SteamPromoQuote | null> {
    const norm = normalizeTitle(title);
    if (norm.length < 2) return null;
    if (!forceRefresh && promoCache.has(norm)) {
      return promoCache.get(norm) ?? null;
    }
    const results = await searchSteamStore(title.trim()).catch(() => []);
    const exact =
      results.find((r) => normalizeTitle(r.title) === norm) ??
      results.find((r) => normalizeTitle(r.title).includes(norm) || norm.includes(normalizeTitle(r.title)));
    if (!exact || exact.priceCentsBrl === null) return null;
    const orig = exact.originalPriceCentsBrl ?? exact.priceCentsBrl;
    const quote: SteamPromoQuote = {
      appId: exact.appId,
      matchedTitle: exact.title,
      finalPriceCents: exact.priceCentsBrl,
      originalPriceCents: orig,
      discountPercent: exact.discountPercent,
      coverUrl: exact.coverUrl,
      isOnSale: exact.discountPercent > 0 && orig > exact.priceCentsBrl,
    };
    promoCache.set(norm, quote);
    return quote;
  },

  async checkSteamPromosBatch(
    titlesById: Record<string, string>,
    forceRefresh = false,
  ): Promise<Record<string, SteamPromoQuote>> {
    const entries = Object.entries(titlesById).slice(0, 12);
    if (entries.length === 0) return {};
    const settled = await Promise.all(
      entries.map(async ([id, title]) => {
        const quote = await gameDatabaseClient.checkSteamPromoByTitle(title, forceRefresh);
        return quote ? ([id, quote] as const) : null;
      }),
    );
    const out: Record<string, SteamPromoQuote> = {};
    for (const pair of settled) {
      if (pair) out[pair[0]] = pair[1];
    }
    return out;
  },
};

// ===== 3. Game Insights Client (Steam Live Players + ITAD + IGDB via Cloudflare Worker) =====
const INSIGHTS_TTL_MS = 15 * 60_000;
const insightsCache = new Map<string, { data: GameInsights; cachedAt: number }>();

function parseInsightsResponse(body: string): GameInsights {
  if (!body.trim()) {
    return { steamPlayers: null, itad: null, timeToBeat: null, itadConfigured: true, igdbConfigured: true, hasAnyData: false };
  }
  const root = JSON.parse(body);
  const sp = root?.steamPlayers;
  const steamPlayers: SteamLivePlayers | null =
    sp && sp.appId && typeof sp.playerCount === 'number'
      ? { appId: String(sp.appId), matchedTitle: String(sp.matchedTitle ?? ''), playerCount: sp.playerCount }
      : null;

  const it = root?.itad;
  const parseSnap = (obj: Record<string, unknown> | null | undefined): ItadPriceSnapshot | null => {
    if (!obj || typeof obj.priceCents !== 'number' || obj.priceCents < 0) return null;
    const regular = typeof obj.regularCents === 'number' ? Math.max(obj.priceCents, obj.regularCents) : obj.priceCents;
    return {
      priceCents: obj.priceCents,
      regularCents: regular,
      discountPercent: Math.min(99, Math.max(0, Number(obj.discountPercent ?? 0))),
      shop: String(obj.shop || 'Loja PC'),
      timestamp: typeof obj.timestamp === 'string' ? obj.timestamp : null,
      url: typeof obj.url === 'string' ? obj.url : null,
    };
  };

  let itad: ItadPriceInsights | null = null;
  if (it) {
    const current = parseSnap(it.current);
    const lowest = parseSnap(it.lowest);
    const history: ItadPriceHistoryPoint[] = Array.isArray(it.history)
      ? it.history
          .filter((pt: Record<string, unknown>) => pt?.timestamp && typeof pt?.priceCents === 'number')
          .map((pt: Record<string, unknown>) => ({
            timestamp: String(pt.timestamp),
            priceCents: Number(pt.priceCents),
            shop: String(pt.shop || 'Loja PC'),
            discountPercent: Math.max(0, Number(pt.discountPercent ?? 0)),
          }))
      : [];
    if (current || lowest || history.length > 0) {
      itad = {
        gameId: String(it.gameId ?? ''),
        currency: String(it.currency || 'BRL'),
        current,
        lowest,
        history,
        gameUrl: typeof it.gameUrl === 'string' ? it.gameUrl : null,
        isAtHistoricLow: Boolean(current && lowest && current.priceCents <= lowest.priceCents),
      };
    }
  }

  const ttb = root?.timeToBeat;
  const posNum = (v: unknown): number | null =>
    typeof v === 'number' && Number.isFinite(v) && v > 0 ? v : null;
  let timeToBeat: TimeToBeatInsights | null = null;
  if (ttb && Number(ttb.igdbGameId) > 0) {
    const hastilyHours = posNum(ttb.hastilyHours);
    const normallyHours = posNum(ttb.normallyHours);
    const completelyHours = posNum(ttb.completelyHours);
    const hasAnyTime = hastilyHours !== null || normallyHours !== null || completelyHours !== null;
    if (hasAnyTime) {
      timeToBeat = {
        igdbGameId: Number(ttb.igdbGameId),
        matchedTitle: String(ttb.matchedTitle ?? ''),
        hastilyHours,
        normallyHours,
        completelyHours,
        count: Math.max(0, Number(ttb.count ?? 0)),
        hasAnyTime,
      };
    }
  }

  const itadConfigured = root?.availability?.itadConfigured ?? true;
  const igdbConfigured = root?.availability?.igdbConfigured ?? true;

  return {
    steamPlayers,
    itad,
    timeToBeat,
    itadConfigured,
    igdbConfigured,
    hasAnyData: Boolean(steamPlayers || itad || timeToBeat?.hasAnyTime),
  };
}

export const gameInsightsClient = {
  async fetchInsights(
    title: string,
    platform?: string | null,
    steamAppId?: string | null,
    forceRefresh = false,
  ): Promise<GameInsights> {
    const cleanTitle = title.trim();
    if (cleanTitle.length < 2) {
      return { steamPlayers: null, itad: null, timeToBeat: null, itadConfigured: true, igdbConfigured: true, hasAnyData: false };
    }

    const cacheKey = `${normalizeTitle(cleanTitle)}|${(platform ?? '').trim().toLowerCase()}|${steamAppId ?? ''}`;
    const now = Date.now();
    if (!forceRefresh) {
      const hit = insightsCache.get(cacheKey);
      if (hit && now - hit.cachedAt < INSIGHTS_TTL_MS) return hit.data;
    }

    const base = resolveAppConfig().steamProxyUrl;
    const params = new URLSearchParams({ title: cleanTitle });
    if (platform?.trim()) params.set('platform', platform.trim());
    if (steamAppId && /^\d+$/.test(steamAppId.trim())) params.set('appid', steamAppId.trim());

    const token = await getCurrentFirebaseIdToken();
    const headers: Record<string, string> = { Accept: 'application/json' };
    if (token) headers.Authorization = `Bearer ${token}`;

    try {
      const resp = await tauriBridge.httpRequest({
        url: `${base}/game/insights?${params.toString()}`,
        method: 'GET',
        headers,
        timeoutMs: 12_000,
      });
      if (resp.ok && resp.body) {
        const parsed = parseInsightsResponse(resp.body);
        if (insightsCache.size >= 80) insightsCache.clear();
        insightsCache.set(cacheKey, { data: parsed, cachedAt: now });
        return parsed;
      }
    } catch {
      // Fallback below
    }

    // Fallback: direct public Valve live player count
    if (!isConsoleExclusiveHint(platform)) {
      try {
        let appId = steamAppId && /^\d+$/.test(steamAppId.trim()) ? steamAppId.trim() : null;
        let matchedTitle = cleanTitle;
        if (!appId) {
          const found = await searchSteamStore(cleanTitle);
          const exact = found.find((f) => normalizeTitle(f.title) === normalizeTitle(cleanTitle));
          if (exact) {
            appId = exact.appId;
            matchedTitle = exact.title;
          }
        }
        if (appId) {
          const pResp = await tauriBridge.httpRequest({
            url: `https://api.steampowered.com/ISteamUserStats/GetNumberOfCurrentPlayers/v1/?appid=${appId}`,
            method: 'GET',
            timeoutMs: 8_000,
          });
          if (pResp.ok && pResp.body) {
            const pJson = JSON.parse(pResp.body);
            if (pJson?.response?.result === 1 && typeof pJson.response.player_count === 'number') {
              const fb: GameInsights = {
                steamPlayers: { appId, matchedTitle, playerCount: pJson.response.player_count },
                itad: null,
                timeToBeat: null,
                itadConfigured: false,
                igdbConfigured: false,
                hasAnyData: true,
              };
              insightsCache.set(cacheKey, { data: fb, cachedAt: now });
              return fb;
            }
          }
        }
      } catch {
        // ignore fallback failure
      }
    }

    return { steamPlayers: null, itad: null, timeToBeat: null, itadConfigured: false, igdbConfigured: false, hasAnyData: false };
  },
};

// ===== 4. Push Notify Client (POST /notify on Cloudflare Worker -> delivers FCM to Android squadmates!) =====
export const pushNotifyClient = {
  async sendNotification(opts: {
    type: PushNotifyType;
    familyId: string;
    title: string;
    body: string;
    targetUid?: string | null;
    openTab?: SquadTab;
  }): Promise<boolean> {
    if (!opts.familyId.trim() || !opts.title.trim() || !opts.body.trim()) return false;
    const token = await getCurrentFirebaseIdToken();
    if (!token) return false;

    const cleanTitle = opts.title.replace(/[\u0000-\u001F]/g, ' ').trim().slice(0, 100);
    const cleanBody = opts.body.replace(/[\u0000-\u001F]/g, ' ').trim().slice(0, 240);
    const payload: Record<string, string> = {
      type: opts.type,
      familyId: opts.familyId.trim(),
      title: cleanTitle,
      body: cleanBody,
      openTab: opts.openTab ?? (opts.type === 'CHAT' ? 'CHAT' : 'ACCOUNTS'),
    };
    if (opts.targetUid?.trim()) payload.targetUid = opts.targetUid.trim();

    try {
      const resp = await tauriBridge.httpRequest({
        url: `${resolveAppConfig().steamProxyUrl}/notify`,
        method: 'POST',
        headers: {
          Authorization: `Bearer ${token}`,
          'Content-Type': 'application/json; charset=utf-8',
          Accept: 'application/json',
        },
        body: JSON.stringify(payload),
        timeoutMs: 10_000,
      });
      return resp.ok;
    } catch {
      return false;
    }
  },
};

// ===== 5. Discord Webhook Client =====
export const discordWebhookClient = {
  async sendRaw(
    webhookUrl: string,
    familyName: string,
    familyEmoji: string,
    trigger: DiscordTrigger,
    title: string,
    description: string,
    fields: Array<[string, string]> = [],
  ): Promise<void> {
    const url = webhookUrl.trim();
    if (
      !url.startsWith('https://discord.com/api/webhooks/') &&
      !url.startsWith('https://discordapp.com/api/webhooks/')
    ) {
      throw new Error('URL de Webhook do Discord inválida.');
    }
    const body = DiscordWebhookEngine.buildPayload(
      familyName,
      familyEmoji,
      trigger,
      title,
      description,
      fields,
    );
    const resp = await tauriBridge.httpRequest({
      url,
      method: 'POST',
      headers: { 'Content-Type': 'application/json; charset=utf-8' },
      body,
      timeoutMs: 10_000,
    });
    if (!resp.ok) {
      throw new Error(`Discord retornou HTTP ${resp.status}`);
    }
  },

  async dispatchIfEnabled(
    config: DiscordConfig,
    familyName: string,
    familyEmoji: string,
    trigger: DiscordTrigger,
    title: string,
    description: string,
    fields: Array<[string, string]> = [],
  ): Promise<void> {
    if (!isDiscordTriggerEnabled(config, trigger)) return;
    await discordWebhookClient
      .sendRaw(config.webhookUrl, familyName, familyEmoji, trigger, title, description, fields)
      .catch(() => {});
  },

  async sendTestWebhook(webhookUrl: string, familyName: string, familyEmoji: string): Promise<void> {
    await discordWebhookClient.sendRaw(
      webhookUrl,
      familyName,
      familyEmoji,
      'CHECK_IN_OUT',
      'Conexão Discord ativa!',
      'O SquadVault Windows está integrado ao canal desta família.',
      [
        ['Status', 'Pronto'],
        ['Gatilhos', '7 configuráveis'],
      ],
    );
  },
};
