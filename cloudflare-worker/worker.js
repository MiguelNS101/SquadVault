/**
 * SquadVault — Game Intelligence & Steam Proxy (Cloudflare Worker)
 *
 * Keeps all third-party API keys strictly server-side (Cloudflare Secrets)
 * so no API key is ever embedded in the Android APK / Google Play AAB.
 *
 * Secrets (configure in Cloudflare Dashboard -> Worker -> Settings -> Variables and Secrets):
 *   - STEAM_API_KEY                 (Secret, REQUIRED for /steam/recent & /steam/owned)
 *   - TWITCH_CLIENT_ID              (Secret, REQUIRED for /igdb/search, /igdb/time-to-beat & /game/insights)
 *   - TWITCH_CLIENT_SECRET          (Secret, REQUIRED for /igdb/search, /igdb/time-to-beat & /game/insights)
 *   - ITAD_API_KEY                  (Secret, OPTIONAL for /itad/prices & /game/insights price history)
 *   - FIREBASE_SERVICE_ACCOUNT_JSON (Secret, OPTIONAL for POST /notify FCM push notifications)
 *
 * Variables:
 *   - FIREBASE_PROJECT_ID           (e.g. "gen-lang-client-0139889209")
 *   - FIRESTORE_DATABASE_ID         (e.g. "ai-studio-android-squadvau-2f4b7e78-282a-46fe-8f6c-9d3325b9cc8c")
 *   - REQUIRE_AUTH_FOR_GAME_API     (Optional, "true" to require Firebase Auth on /igdb/*, /itad/*, /steam/players & /game/insights)
 */

const GOOGLE_JWKS_URL =
  "https://www.googleapis.com/service_accounts/v1/jwk/securetoken@system.gserviceaccount.com";
const DEFAULT_FIRESTORE_DATABASE_ID =
  "ai-studio-android-squadvau-2f4b7e78-282a-46fe-8f6c-9d3325b9cc8c";

const CORS_HEADERS = {
  "Access-Control-Allow-Origin": "*",
  "Access-Control-Allow-Methods": "GET, POST, OPTIONS",
  "Access-Control-Allow-Headers": "Authorization, Content-Type",
};

const IGDB_SEARCH_CACHE_TTL_SECONDS = 60 * 60 * 24 * 7; // 7 days
const STEAM_APPID_CACHE_TTL_SECONDS = 60 * 60 * 24 * 7; // 7 days
const STEAM_PLAYERS_CACHE_TTL_SECONDS = 60 * 5; // 5 minutes
const ITAD_CACHE_TTL_SECONDS = 60 * 60 * 6; // 6 hours (protects ITAD quota)
const IGDB_TTB_CACHE_TTL_SECONDS = 60 * 60 * 24 * 14; // 14 days (completion hours rarely change)
const INSIGHTS_CACHE_TTL_SECONDS = 60 * 5; // 5 minutes (live players refresh while ITAD/IGDB stay cached)
const NOTIFY_RATE_LIMIT_PER_MIN = 25;

// IGDB v4 platform IDs per storefront filter
const IGDB_PLATFORM_FILTERS = {
  pc: "6,14,3",
  steam: "6,14,3",
  playstation: "167,48,9,8,7,46,38",
  psn: "167,48,9,8,7,46,38",
  xbox: "169,49,12,11",
  switch: "130,508",
  nintendo: "130,508,41,37,5,20,21,19,18",
};

const IGDB_PC_PLATFORM_IDS = new Set([6, 14, 3]);
const IGDB_PS_PLATFORM_IDS = new Set([167, 48, 9, 8, 7, 46, 38, 165, 390]);
const IGDB_XBOX_PLATFORM_IDS = new Set([169, 49, 12, 11]);
const IGDB_NINTENDO_PLATFORM_IDS = new Set([130, 508, 41, 37, 5, 20, 21, 19, 18, 4, 24, 33]);

// In-isolate Twitch OAuth token cache (also backed by Cloudflare Edge Cache)
let cachedTwitchToken = null;
let cachedTwitchTokenExpiryMs = 0;

// In-isolate Google Service Account OAuth2 token cache (FCM + Firestore REST)
let cachedGoogleAccessToken = null;
let cachedGoogleAccessTokenExpiryMs = 0;

// In-isolate per-user rate-limit window for POST /notify
const notifyRateBuckets = new Map();

function jsonResponse(body, status = 200, extraHeaders = {}) {
  return new Response(JSON.stringify(body), {
    status,
    headers: {
      "Content-Type": "application/json; charset=utf-8",
      ...CORS_HEADERS,
      ...extraHeaders,
    },
  });
}

// Authenticated endpoints (/notify, /steam/recent) omit wildcard CORS and disable caching
function privateJsonResponse(body, status = 200, extraHeaders = {}) {
  return new Response(JSON.stringify(body), {
    status,
    headers: {
      "Content-Type": "application/json; charset=utf-8",
      "Cache-Control": "no-store",
      "X-Content-Type-Options": "nosniff",
      ...extraHeaders,
    },
  });
}

function checkNotifyRateLimit(uid) {
  const now = Date.now();
  const windowStart = now - 60_000;
  const timestamps = (notifyRateBuckets.get(uid) || []).filter((ts) => ts > windowStart);
  if (timestamps.length >= NOTIFY_RATE_LIMIT_PER_MIN) {
    notifyRateBuckets.set(uid, timestamps);
    return false;
  }
  timestamps.push(now);
  notifyRateBuckets.set(uid, timestamps);
  // Keep map bounded in long-lived isolates
  if (notifyRateBuckets.size > 500) {
    for (const [k, arr] of notifyRateBuckets.entries()) {
      if (!arr.length || arr[arr.length - 1] <= windowStart) {
        notifyRateBuckets.delete(k);
      }
    }
  }
  return true;
}

function normalizeTitle(raw) {
  return String(raw || "")
    .normalize("NFD")
    .replace(/[\u0300-\u036f]/g, "")
    .toLowerCase()
    .replace(/[^a-z0-9]/g, "");
}

function isConsoleExclusivePlatformHint(platform) {
  const p = String(platform || "").trim().toLowerCase();
  if (!p || p === "all" || p === "multiplataforma") return false;
  if (p.includes("steam") || p.includes("pc") || p.includes("windows")) return false;
  return (
    p.includes("switch") ||
    p.includes("nintendo") ||
    p.includes("playstation") ||
    p.includes("psn") ||
    p.includes("ps4") ||
    p.includes("ps5") ||
    p.includes("xbox")
  );
}

function sanitizeApicalypseSearch(raw) {
  return String(raw || "")
    .replace(/["\\;\r\n\t]/g, " ")
    .replace(/\s+/g, " ")
    .trim()
    .slice(0, 80);
}

function base64UrlToUint8Array(str) {
  const pad = "=".repeat((4 - (str.length % 4)) % 4);
  const b64 = (str + pad).replace(/-/g, "+").replace(/_/g, "/");
  const raw = atob(b64);
  const arr = new Uint8Array(raw.length);
  for (let i = 0; i < raw.length; i++) arr[i] = raw.charCodeAt(i);
  return arr;
}

async function verifyFirebaseIdToken(token, projectId) {
  const parts = token.split(".");
  if (parts.length !== 3) throw new Error("Token inválido.");

  const header = JSON.parse(new TextDecoder().decode(base64UrlToUint8Array(parts[0])));
  const payload = JSON.parse(new TextDecoder().decode(base64UrlToUint8Array(parts[1])));

  const now = Math.floor(Date.now() / 1000);
  if (header.alg !== "RS256" || !header.kid) throw new Error("Algoritmo JWT inválido.");
  if (payload.aud !== projectId) throw new Error("Audience do token não corresponde ao projeto.");
  if (payload.iss !== `https://securetoken.google.com/${projectId}`) {
    throw new Error("Issuer do token inválido.");
  }
  if (!payload.sub || typeof payload.sub !== "string") throw new Error("UID ausente no token.");
  if (payload.exp <= now) throw new Error("Token expirado.");

  const jwksRes = await fetch(GOOGLE_JWKS_URL, { cf: { cacheTtl: 3600, cacheEverything: true } });
  if (!jwksRes.ok) throw new Error("Falha ao obter chaves públicas do Firebase.");
  const { keys } = await jwksRes.json();
  const jwk = keys.find((k) => k.kid === header.kid);
  if (!jwk) throw new Error("Chave de assinatura do token não encontrada.");

  const cryptoKey = await crypto.subtle.importKey(
    "jwk",
    jwk,
    { name: "RSASSA-PKCS1-v1_5", hash: "SHA-256" },
    false,
    ["verify"]
  );

  const data = new TextEncoder().encode(`${parts[0]}.${parts[1]}`);
  const signature = base64UrlToUint8Array(parts[2]);
  const valid = await crypto.subtle.verify("RSASSA-PKCS1-v1_5", cryptoKey, signature, data);
  if (!valid) throw new Error("Assinatura do token Firebase inválida.");
  return payload.sub;
}

function isGameApiAuthRequired(env) {
  return env.REQUIRE_AUTH_FOR_GAME_API === "true" || env.REQUIRE_AUTH_FOR_RAWG === "true";
}

async function enforceOptionalFirebaseAuth(request, env, requiredFlag) {
  if (!env.FIREBASE_PROJECT_ID || !requiredFlag) return null;
  const authHeader = request.headers.get("Authorization") || "";
  const token = authHeader.startsWith("Bearer ") ? authHeader.slice(7).trim() : "";
  if (!token) {
    return jsonResponse({ error: "Autenticação Firebase obrigatória." }, 401);
  }
  try {
    await verifyFirebaseIdToken(token, env.FIREBASE_PROJECT_ID);
    return null;
  } catch (err) {
    return jsonResponse({ error: `Não autorizado: ${err.message}` }, 401);
  }
}

function putInCache(ctx, cache, key, response) {
  if (ctx && typeof ctx.waitUntil === "function") {
    ctx.waitUntil(cache.put(key, response.clone()));
  } else {
    cache.put(key, response.clone());
  }
}

async function getOrSetProviderCache(origin, cachePath, queryParams, ttlSeconds, ctx, fetcher) {
  const cacheUrl = new URL(origin);
  cacheUrl.pathname = cachePath;
  for (const [k, v] of Object.entries(queryParams)) {
    if (v !== null && v !== undefined && String(v).length > 0) {
      cacheUrl.searchParams.set(k, String(v));
    }
  }
  const cacheKey = new Request(cacheUrl.toString(), { method: "GET" });
  const cache = caches.default;

  const cached = await cache.match(cacheKey);
  if (cached) {
    try {
      const parsed = await cached.json();
      return parsed?.value ?? null;
    } catch {
      // Fall through to refresh on corrupt cache entry
    }
  }

  const value = await fetcher();
  const payload = new Response(JSON.stringify({ value }), {
    status: 200,
    headers: {
      "Content-Type": "application/json; charset=utf-8",
      // Cache null misses briefly (15 min) so repeated misses don't hammer upstream APIs
      "Cache-Control": `public, max-age=${value !== null ? ttlSeconds : 900}, s-maxage=${
        value !== null ? ttlSeconds : 900
      }`,
    },
  });
  putInCache(ctx, cache, cacheKey, payload);
  return value;
}

/* ===========================
 * 1. STEAM LIVE PLAYERS
 * =========================== */

async function resolveSteamAppIdByTitle(title) {
  const targetNorm = normalizeTitle(title);
  if (targetNorm.length < 2) return null;

  const searchUrl = new URL("https://store.steampowered.com/api/storesearch/");
  searchUrl.searchParams.set("term", title);
  searchUrl.searchParams.set("l", "brazilian");
  searchUrl.searchParams.set("cc", "BR");

  const res = await fetch(searchUrl.toString(), {
    headers: { Accept: "application/json", "User-Agent": "SquadVaultWorker/1.0" },
    cf: { cacheTtl: 86400, cacheEverything: true },
  });
  if (!res.ok) return null;

  const data = await res.json();
  const items = Array.isArray(data?.items) ? data.items : [];
  // Strict exact normalized title match so console exclusives never match unrelated Steam games
  const exact = items.find((item) => normalizeTitle(item?.name) === targetNorm);
  if (!exact || !exact.id) return null;
  return { appId: String(exact.id), matchedTitle: String(exact.name || title) };
}

async function fetchSteamLivePlayers({ appId, title }) {
  let resolvedAppId = appId && /^\d{1,10}$/.test(appId) ? appId : null;
  let matchedTitle = title || "";

  if (!resolvedAppId && title) {
    const resolved = await resolveSteamAppIdByTitle(title);
    if (!resolved) return null;
    resolvedAppId = resolved.appId;
    matchedTitle = resolved.matchedTitle;
  }
  if (!resolvedAppId) return null;

  const playersUrl = new URL(
    "https://api.steampowered.com/ISteamUserStats/GetNumberOfCurrentPlayers/v1/"
  );
  playersUrl.searchParams.set("appid", resolvedAppId);

  const res = await fetch(playersUrl.toString(), {
    headers: { Accept: "application/json", "User-Agent": "SquadVaultWorker/1.0" },
    cf: { cacheTtl: STEAM_PLAYERS_CACHE_TTL_SECONDS, cacheEverything: true },
  });
  if (!res.ok) return null;

  const data = await res.json();
  if (data?.response?.result !== 1 || typeof data?.response?.player_count !== "number") {
    return null;
  }

  return {
    appId: resolvedAppId,
    matchedTitle,
    playerCount: Math.max(0, Math.floor(data.response.player_count)),
  };
}

/* ===========================
 * 2. ISTHEREANYDEAL (ITAD v2)
 * =========================== */

function toCentsFromItadPrice(priceObj) {
  if (!priceObj || typeof priceObj !== "object") return null;
  if (typeof priceObj.amountInt === "number" && Number.isFinite(priceObj.amountInt)) {
    return Math.max(0, Math.round(priceObj.amountInt));
  }
  if (typeof priceObj.amount === "number" && Number.isFinite(priceObj.amount)) {
    return Math.max(0, Math.round(priceObj.amount * 100));
  }
  return null;
}

async function fetchItadPriceInsights({ title, appId }, env) {
  if (!env.ITAD_API_KEY) return null;

  // Step 1: Lookup ITAD UUID by Steam AppID first (most accurate), else exact title
  let itadGameId = null;

  if (appId && /^\d{1,10}$/.test(appId)) {
    const lookupUrl = new URL("https://api.isthereanydeal.com/games/lookup/v1");
    lookupUrl.searchParams.set("key", env.ITAD_API_KEY);
    lookupUrl.searchParams.set("appid", appId);
    const res = await fetch(lookupUrl.toString(), {
      headers: { Accept: "application/json", "User-Agent": "SquadVaultWorker/1.0" },
      cf: { cacheTtl: 86400, cacheEverything: true },
    });
    if (res.ok) {
      const json = await res.json();
      if (json?.found && json?.game?.id) {
        itadGameId = String(json.game.id);
      }
    }
  }

  if (!itadGameId && title) {
    const lookupUrl = new URL("https://api.isthereanydeal.com/games/lookup/v1");
    lookupUrl.searchParams.set("key", env.ITAD_API_KEY);
    lookupUrl.searchParams.set("title", title);
    const res = await fetch(lookupUrl.toString(), {
      headers: { Accept: "application/json", "User-Agent": "SquadVaultWorker/1.0" },
      cf: { cacheTtl: 86400, cacheEverything: true },
    });
    if (res.ok) {
      const json = await res.json();
      if (json?.found && json?.game?.id) {
        const matchedName = json?.game?.title || "";
        // Verify exact normalized title match so we never return wrong game prices
        if (!matchedName || normalizeTitle(matchedName) === normalizeTitle(title)) {
          itadGameId = String(json.game.id);
        }
      }
    }
  }

  if (!itadGameId) return null;

  // Step 2 & 3: Fetch overview (current best + historical low) AND 12-month history in parallel
  const overviewUrl = new URL("https://api.isthereanydeal.com/games/overview/v2");
  overviewUrl.searchParams.set("key", env.ITAD_API_KEY);
  overviewUrl.searchParams.set("country", "BR");
  overviewUrl.searchParams.set("vouchers", "true");

  const oneYearAgoIso = new Date(Date.now() - 365 * 24 * 60 * 60 * 1000).toISOString();
  const historyUrl = new URL("https://api.isthereanydeal.com/games/history/v2");
  historyUrl.searchParams.set("key", env.ITAD_API_KEY);
  historyUrl.searchParams.set("id", itadGameId);
  historyUrl.searchParams.set("country", "BR");
  historyUrl.searchParams.set("since", oneYearAgoIso);

  const [overviewRes, historyRes] = await Promise.all([
    fetch(overviewUrl.toString(), {
      method: "POST",
      headers: {
        "Content-Type": "application/json",
        Accept: "application/json",
        "User-Agent": "SquadVaultWorker/1.0",
      },
      body: JSON.stringify([itadGameId]),
    }),
    fetch(historyUrl.toString(), {
      headers: { Accept: "application/json", "User-Agent": "SquadVaultWorker/1.0" },
    }),
  ]);

  let current = null;
  let lowest = null;
  let currency = "BRL";
  let gameUrl = null;

  if (overviewRes.ok) {
    const overview = await overviewRes.json();
    const entry = Array.isArray(overview?.prices) ? overview.prices[0] : null;
    if (entry) {
      gameUrl = entry?.urls?.game || null;
      if (entry.current) {
        const curPrice = toCentsFromItadPrice(entry.current.price);
        const curReg = toCentsFromItadPrice(entry.current.regular);
        const curCurr = entry.current.price?.currency || "BRL";
        if (curPrice !== null) {
          currency = curCurr;
          current = {
            priceCents: curPrice,
            regularCents: curReg ?? curPrice,
            discountPercent: Number(entry.current.cut || 0),
            shop: entry.current.shop?.name || "Loja PC",
            timestamp: entry.current.timestamp || null,
            url: entry.current.url || null,
          };
        }
      }
      if (entry.lowest) {
        const lowPrice = toCentsFromItadPrice(entry.lowest.price);
        const lowReg = toCentsFromItadPrice(entry.lowest.regular);
        const lowCurr = entry.lowest.price?.currency || currency;
        if (lowPrice !== null) {
          if (!current) currency = lowCurr;
          lowest = {
            priceCents: lowPrice,
            regularCents: lowReg ?? lowPrice,
            discountPercent: Number(entry.lowest.cut || 0),
            shop: entry.lowest.shop?.name || "Loja PC",
            timestamp: entry.lowest.timestamp || null,
            url: null,
          };
        }
      }
    }
  }

  // Parse and deduplicate daily price points for clean mobile chart rendering
  let history = [];
  if (historyRes.ok) {
    const rawHistory = await historyRes.json();
    if (Array.isArray(rawHistory)) {
      const byDay = new Map();
      for (const item of rawHistory) {
        const ts = item?.timestamp;
        const deal = item?.deal;
        if (!ts || !deal) continue;
        const ptCurr = deal?.price?.currency || currency;
        if (ptCurr !== currency) continue;
        const priceCents = toCentsFromItadPrice(deal.price);
        if (priceCents === null) continue;
        const dayKey = String(ts).slice(0, 10);
        const existing = byDay.get(dayKey);
        if (!existing || priceCents < existing.priceCents) {
          byDay.set(dayKey, {
            timestamp: ts,
            priceCents,
            shop: item?.shop?.name || "Loja PC",
            discountPercent: Number(deal.cut || 0),
          });
        }
      }
      const sorted = Array.from(byDay.values()).sort((a, b) =>
        String(a.timestamp).localeCompare(String(b.timestamp))
      );
      // Keep up to 24 evenly distributed points (always preserving first, last, and lowest point)
      if (sorted.length <= 24) {
        history = sorted;
      } else {
        let minIdx = 0;
        for (let i = 1; i < sorted.length; i++) {
          if (sorted[i].priceCents < sorted[minIdx].priceCents) minIdx = i;
        }
        const indices = new Set([0, sorted.length - 1, minIdx]);
        const step = (sorted.length - 1) / 21;
        for (let k = 1; k < 21; k++) {
          indices.add(Math.round(k * step));
        }
        history = Array.from(indices)
          .sort((a, b) => a - b)
          .map((idx) => sorted[idx]);
      }
    }
  }

  if (!current && !lowest && history.length === 0) return null;

  return {
    gameId: itadGameId,
    currency,
    current,
    lowest,
    history,
    gameUrl,
  };
}

/* ===========================
 * 3. IGDB GAME SEARCH & TIME TO BEAT (Twitch OAuth2)
 * =========================== */

async function getTwitchAppAccessToken(env, forceRefresh = false) {
  if (!env.TWITCH_CLIENT_ID || !env.TWITCH_CLIENT_SECRET) return null;
  const now = Date.now();
  if (!forceRefresh && cachedTwitchToken && now < cachedTwitchTokenExpiryMs) {
    return cachedTwitchToken;
  }

  const tokenUrl = new URL("https://id.twitch.tv/oauth2/token");
  tokenUrl.searchParams.set("client_id", env.TWITCH_CLIENT_ID);
  tokenUrl.searchParams.set("client_secret", env.TWITCH_CLIENT_SECRET);
  tokenUrl.searchParams.set("grant_type", "client_credentials");

  const res = await fetch(tokenUrl.toString(), {
    method: "POST",
    headers: { Accept: "application/json" },
  });
  if (!res.ok) return null;

  const json = await res.json();
  if (!json?.access_token) return null;

  const expiresInSec = Number(json.expires_in || 3600);
  cachedTwitchToken = json.access_token;
  // Refresh 5 minutes before actual expiry, capped at 12h inside isolate
  cachedTwitchTokenExpiryMs = now + Math.min(Math.max(expiresInSec - 300, 60), 43200) * 1000;
  return cachedTwitchToken;
}

async function igdbPost(endpointPath, apicalypseBody, env) {
  let token = await getTwitchAppAccessToken(env, false);
  if (!token) return null;

  const doRequest = (accessToken) =>
    fetch(`https://api.igdb.com/v4/${endpointPath}`, {
      method: "POST",
      headers: {
        "Client-ID": env.TWITCH_CLIENT_ID,
        Authorization: `Bearer ${accessToken}`,
        Accept: "application/json",
        "Content-Type": "text/plain",
      },
      body: apicalypseBody,
    });

  let res = await doRequest(token);
  if (res.status === 401) {
    // Token may have been revoked early — refresh once and retry
    cachedTwitchToken = null;
    cachedTwitchTokenExpiryMs = 0;
    token = await getTwitchAppAccessToken(env, true);
    if (!token) return null;
    res = await doRequest(token);
  }
  return res;
}

function secondsToRoundedHours(seconds) {
  if (typeof seconds !== "number" || !Number.isFinite(seconds) || seconds <= 0) return null;
  const hours = seconds / 3600;
  return Math.round(hours * 10) / 10;
}

function mapIgdbParentPlatforms(platforms) {
  if (!Array.isArray(platforms)) return [];
  const slugs = new Set();
  for (const p of platforms) {
    if (!p || typeof p !== "object") continue;
    const id = Number(p.id);
    const family = Number(p.platform_family);
    if (IGDB_PC_PLATFORM_IDS.has(id) || family === 4) {
      slugs.add("pc");
    } else if (family === 1 || IGDB_PS_PLATFORM_IDS.has(id)) {
      slugs.add("playstation");
    } else if (family === 2 || IGDB_XBOX_PLATFORM_IDS.has(id)) {
      slugs.add("xbox");
    } else if (family === 5 || IGDB_NINTENDO_PLATFORM_IDS.has(id)) {
      slugs.add("nintendo");
    }
  }
  return Array.from(slugs);
}

function pickIgdbImages(game) {
  const artworks = Array.isArray(game?.artworks) ? game.artworks : [];
  const landscapeArtwork = artworks.find(
    (a) => a?.image_id && Number(a.width || 0) > Number(a.height || 0)
  );
  const coverId = game?.cover?.image_id || "";
  const screenshotId = Array.isArray(game?.screenshots) ? game.screenshots[0]?.image_id || "" : "";

  // Prefer HD landscape artwork for 16:9 cards, else crisp official box art, else gameplay screenshot
  if (landscapeArtwork?.image_id) {
    return {
      coverUrl: `https://images.igdb.com/igdb/image/upload/t_720p/${landscapeArtwork.image_id}.jpg`,
      thumbnailUrl: `https://images.igdb.com/igdb/image/upload/t_screenshot_med/${landscapeArtwork.image_id}.jpg`,
    };
  }
  if (coverId) {
    return {
      coverUrl: `https://images.igdb.com/igdb/image/upload/t_cover_big_2x/${coverId}.jpg`,
      thumbnailUrl: `https://images.igdb.com/igdb/image/upload/t_cover_big/${coverId}.jpg`,
    };
  }
  if (screenshotId) {
    return {
      coverUrl: `https://images.igdb.com/igdb/image/upload/t_screenshot_big/${screenshotId}.jpg`,
      thumbnailUrl: `https://images.igdb.com/igdb/image/upload/t_screenshot_med/${screenshotId}.jpg`,
    };
  }
  return { coverUrl: "", thumbnailUrl: "" };
}

function extractIgdbCoopInfo(game) {
  const modes = Array.isArray(game?.game_modes) ? game.game_modes : [];
  const mpModes = Array.isArray(game?.multiplayer_modes) ? game.multiplayer_modes : [];

  const modeHasCoop = modes.some((m) => {
    const slug = String(m?.slug || "").toLowerCase();
    return slug === "co-operative" || slug === "split-screen";
  });

  let mpHasCoop = false;
  let maxCoopPlayers = 0;
  for (const mp of mpModes) {
    if (!mp || typeof mp !== "object") continue;
    const onlineMax = Number(mp.onlinecoopmax || 0);
    const offlineMax = Number(mp.offlinecoopmax || 0);
    if (onlineMax > maxCoopPlayers) maxCoopPlayers = onlineMax;
    if (offlineMax > maxCoopPlayers) maxCoopPlayers = offlineMax;
    if (
      mp.onlinecoop === true ||
      mp.offlinecoop === true ||
      mp.lancoop === true ||
      mp.splitscreen === true ||
      onlineMax > 1 ||
      offlineMax > 1
    ) {
      mpHasCoop = true;
    }
  }

  return {
    coop: modeHasCoop || mpHasCoop,
    maxCoopPlayers: maxCoopPlayers > 1 ? Math.min(maxCoopPlayers, 16) : null,
  };
}

function scoreIgdbSearchCandidate(game, queryNorm) {
  const nameNorm = normalizeTitle(game?.name);
  let score = 0;

  if (nameNorm === queryNorm) score += 1000;
  else if (nameNorm.startsWith(queryNorm)) score += 420;
  else if (nameNorm.includes(queryNorm)) score += 180;

  const gameType =
    typeof game?.game_type === "number"
      ? game.game_type
      : typeof game?.category === "number"
        ? game.category
        : null;

  if (gameType === 0) score += 260; // Main game
  else if (gameType === 8 || gameType === 9 || gameType === 10 || gameType === 4 || gameType === 11) {
    score += 170; // Remake, Remaster, Expanded, Standalone Expansion, Port
  } else if (gameType === 1 || gameType === 2 || gameType === 3) {
    score -= 100; // DLC, Expansion, Bundle
  } else if (gameType === 5 || gameType === 6 || gameType === 7 || gameType === 12 || gameType === 13 || gameType === 14) {
    score -= 260; // Mod, Episode, Season, Fork, Pack, Update
  }

  if (game?.version_parent) score -= 180; // Deluxe / Collector's / GOTY editions below base game
  if (game?.cover?.image_id || (Array.isArray(game?.artworks) && game.artworks.length > 0)) {
    score += 90;
  }
  if (typeof game?.first_release_date === "number") score += 20;

  const ratingCount = Math.max(Number(game?.total_rating_count || 0), Number(game?.rating_count || 0));
  if (ratingCount > 0) {
    score += Math.min(180, Math.log10(ratingCount + 1) * 50);
  }
  return score;
}

async function fetchIgdbTimeToBeat(title, env) {
  if (!env.TWITCH_CLIENT_ID || !env.TWITCH_CLIENT_SECRET) return null;
  const cleanSearch = sanitizeApicalypseSearch(title);
  const targetNorm = normalizeTitle(cleanSearch);
  if (targetNorm.length < 2) return null;

  // Step 1: Search IGDB /v4/games and pick strict exact normalized match
  const gamesRes = await igdbPost(
    "games",
    `fields id,name,game_type,version_parent; search "${cleanSearch}"; limit 12;`,
    env
  );
  if (!gamesRes || !gamesRes.ok) return null;

  const games = await gamesRes.json();
  if (!Array.isArray(games) || games.length === 0) return null;

  // Prefer exact normalized match (main game without version_parent first)
  const exactMatches = games.filter((g) => normalizeTitle(g?.name) === targetNorm);
  const matchedGame =
    exactMatches.find((g) => g.game_type === 0 && !g.version_parent) ||
    exactMatches.find((g) => g.game_type === 0) ||
    exactMatches[0] ||
    null;

  if (!matchedGame || !matchedGame.id) return null;

  // Step 2: Query /v4/game_time_to_beats for that exact game_id
  const ttbRes = await igdbPost(
    "game_time_to_beats",
    `fields game_id,hastily,normally,completely,count; where game_id = ${Number(matchedGame.id)}; limit 1;`,
    env
  );
  if (!ttbRes || !ttbRes.ok) return null;

  const ttbList = await ttbRes.json();
  const entry = Array.isArray(ttbList) ? ttbList[0] : null;
  if (!entry) return null;

  const hastilyHours = secondsToRoundedHours(entry.hastily);
  const normallyHours = secondsToRoundedHours(entry.normally);
  const completelyHours = secondsToRoundedHours(entry.completely);

  if (hastilyHours === null && normallyHours === null && completelyHours === null) {
    return null;
  }

  return {
    igdbGameId: Number(matchedGame.id),
    matchedTitle: String(matchedGame.name || title),
    hastilyHours,
    normallyHours,
    completelyHours,
    count: Number(entry.count || 0),
  };
}

/* ===========================
 * ROUTE HANDLERS
 * =========================== */

async function handleIgdbSearch(request, url, env, ctx) {
  if (!env.TWITCH_CLIENT_ID || !env.TWITCH_CLIENT_SECRET) {
    return jsonResponse(
      {
        error:
          "TWITCH_CLIENT_ID / TWITCH_CLIENT_SECRET não configurados nos Secrets do Cloudflare Worker.",
      },
      501
    );
  }

  const authErr = await enforceOptionalFirebaseAuth(request, env, isGameApiAuthRequired(env));
  if (authErr) return authErr;

  const rawQuery = (url.searchParams.get("q") || url.searchParams.get("search") || "").trim();
  const cleanSearch = sanitizeApicalypseSearch(rawQuery);
  if (cleanSearch.length < 2 || cleanSearch.length > 80) {
    return jsonResponse({ error: "Informe um termo de busca entre 2 e 80 caracteres." }, 400);
  }

  const normalizedQuery = cleanSearch.toLowerCase();
  const queryNorm = normalizeTitle(cleanSearch);
  const platformKey = (url.searchParams.get("platform") || "all").trim().toLowerCase();
  const platformIds = IGDB_PLATFORM_FILTERS[platformKey] || "";
  const rawPageSize = parseInt(url.searchParams.get("pageSize") || "8", 10);
  const pageSize = Number.isFinite(rawPageSize) ? Math.min(Math.max(rawPageSize, 1), 10) : 8;

  const cacheUrl = new URL(url.origin);
  cacheUrl.pathname = "/_cache/igdb/search";
  cacheUrl.searchParams.set("q", normalizedQuery);
  cacheUrl.searchParams.set("p", platformIds ? platformKey : "all");
  cacheUrl.searchParams.set("n", String(pageSize));
  const cacheKey = new Request(cacheUrl.toString(), { method: "GET" });
  const cache = caches.default;

  const cached = await cache.match(cacheKey);
  if (cached) {
    const hitHeaders = new Headers(cached.headers);
    hitHeaders.set("X-Cache", "HIT");
    return new Response(cached.body, { status: cached.status, headers: hitHeaders });
  }

  const whereClause = platformIds ? ` where platforms = (${platformIds});` : "";
  const apicalypseQuery =
    `search "${cleanSearch}";` +
    ` fields id,name,cover.image_id,artworks.image_id,artworks.width,artworks.height,screenshots.image_id,` +
    `first_release_date,genres.name,platforms.id,platforms.platform_family,` +
    `game_modes.slug,multiplayer_modes.onlinecoop,multiplayer_modes.offlinecoop,multiplayer_modes.lancoop,` +
    `multiplayer_modes.splitscreen,multiplayer_modes.onlinecoopmax,multiplayer_modes.offlinecoopmax,` +
    `total_rating,total_rating_count,rating_count,game_type,version_parent;` +
    whereClause +
    ` limit 24;`;

  try {
    const upstream = await igdbPost("games", apicalypseQuery, env);
    if (!upstream) {
      return jsonResponse({ error: "Falha ao autenticar com Twitch OAuth2 para IGDB." }, 502);
    }
    if (!upstream.ok) {
      return jsonResponse(
        { error: `IGDB API retornou HTTP ${upstream.status}.` },
        upstream.status === 429 ? 429 : 502
      );
    }

    const rawGames = await upstream.json();
    const candidates = Array.isArray(rawGames) ? rawGames : [];

    // Rank candidates so main games & exact matches appear above DLCs, mods, or editions
    const ranked = candidates
      .filter((g) => g && Number(g.id) > 0 && typeof g.name === "string" && g.name.trim().length > 0)
      .map((g) => ({ game: g, score: scoreIgdbSearchCandidate(g, queryNorm) }))
      .sort((a, b) => b.score - a.score);

    // Deduplicate identical normalized titles while keeping highest-ranked entry
    const seenTitles = new Set();
    const results = [];
    for (const { game: g } of ranked) {
      const titleKey = normalizeTitle(g.name);
      if (titleKey && seenTitles.has(titleKey)) continue;
      if (titleKey) seenTitles.add(titleKey);

      const { coverUrl, thumbnailUrl } = pickIgdbImages(g);
      const genres = (Array.isArray(g.genres) ? g.genres : [])
        .map((x) => String(x?.name || "").trim())
        .filter(Boolean)
        .slice(0, 4);
      const parentPlatforms = mapIgdbParentPlatforms(g.platforms);
      const { coop, maxCoopPlayers } = extractIgdbCoopInfo(g);
      const released =
        typeof g.first_release_date === "number" && Number.isFinite(g.first_release_date)
          ? new Date(g.first_release_date * 1000).toISOString().slice(0, 10)
          : "";
      const rating =
        typeof g.total_rating === "number" && Number.isFinite(g.total_rating)
          ? Math.round(g.total_rating)
          : null;

      results.push({
        id: Number(g.id),
        name: String(g.name).trim(),
        cover_url: coverUrl,
        thumbnail_url: thumbnailUrl,
        background_image: coverUrl,
        released,
        rating,
        genres,
        parent_platforms: parentPlatforms,
        coop,
        max_coop_players: maxCoopPlayers,
      });

      if (results.length >= pageSize) break;
    }

    const response = jsonResponse(
      { results },
      200,
      {
        "Cache-Control": `public, max-age=${IGDB_SEARCH_CACHE_TTL_SECONDS}, s-maxage=${IGDB_SEARCH_CACHE_TTL_SECONDS}`,
        "X-Cache": "MISS",
      }
    );

    putInCache(ctx, cache, cacheKey, response);
    return response;
  } catch (err) {
    return jsonResponse({ error: `Erro ao consultar IGDB: ${err.message}` }, 502);
  }
}

async function handleSteamPlayers(request, url, env, ctx) {
  const authErr = await enforceOptionalFirebaseAuth(request, env, isGameApiAuthRequired(env));
  if (authErr) return authErr;

  const appId = (url.searchParams.get("appid") || "").trim();
  const title = (url.searchParams.get("title") || "").trim();
  if (!appId && title.length < 2) {
    return jsonResponse({ error: "Informe appid ou title." }, 400);
  }

  const cacheUrl = new URL(url.origin);
  cacheUrl.pathname = "/_cache/steam/players";
  cacheUrl.searchParams.set("id", appId || normalizeTitle(title));
  const cacheKey = new Request(cacheUrl.toString(), { method: "GET" });
  const cache = caches.default;

  const cached = await cache.match(cacheKey);
  if (cached) {
    const hitHeaders = new Headers(cached.headers);
    hitHeaders.set("X-Cache", "HIT");
    return new Response(cached.body, { status: cached.status, headers: hitHeaders });
  }

  const data = await fetchSteamLivePlayers({ appId, title }).catch(() => null);
  const response = jsonResponse(
    { steamPlayers: data },
    200,
    {
      "Cache-Control": `public, max-age=${STEAM_PLAYERS_CACHE_TTL_SECONDS}, s-maxage=${STEAM_PLAYERS_CACHE_TTL_SECONDS}`,
      "X-Cache": "MISS",
    }
  );
  putInCache(ctx, cache, cacheKey, response);
  return response;
}

async function handleItadPrices(request, url, env, ctx) {
  if (!env.ITAD_API_KEY) {
    return jsonResponse(
      { error: "ITAD_API_KEY não configurada nos Secrets do Cloudflare Worker." },
      501
    );
  }

  const authErr = await enforceOptionalFirebaseAuth(request, env, isGameApiAuthRequired(env));
  if (authErr) return authErr;

  const title = (url.searchParams.get("title") || "").trim();
  const appId = (url.searchParams.get("appid") || "").trim();
  if (!appId && title.length < 2) {
    return jsonResponse({ error: "Informe title ou appid." }, 400);
  }

  const cacheUrl = new URL(url.origin);
  cacheUrl.pathname = "/_cache/itad/prices";
  cacheUrl.searchParams.set("k", appId || normalizeTitle(title));
  const cacheKey = new Request(cacheUrl.toString(), { method: "GET" });
  const cache = caches.default;

  const cached = await cache.match(cacheKey);
  if (cached) {
    const hitHeaders = new Headers(cached.headers);
    hitHeaders.set("X-Cache", "HIT");
    return new Response(cached.body, { status: cached.status, headers: hitHeaders });
  }

  const data = await fetchItadPriceInsights({ title, appId }, env).catch(() => null);
  const response = jsonResponse(
    { itad: data },
    200,
    {
      "Cache-Control": `public, max-age=${ITAD_CACHE_TTL_SECONDS}, s-maxage=${ITAD_CACHE_TTL_SECONDS}`,
      "X-Cache": "MISS",
    }
  );
  putInCache(ctx, cache, cacheKey, response);
  return response;
}

async function handleIgdbTimeToBeat(request, url, env, ctx) {
  if (!env.TWITCH_CLIENT_ID || !env.TWITCH_CLIENT_SECRET) {
    return jsonResponse(
      { error: "TWITCH_CLIENT_ID / TWITCH_CLIENT_SECRET não configurados nos Secrets do Worker." },
      501
    );
  }

  const authErr = await enforceOptionalFirebaseAuth(request, env, isGameApiAuthRequired(env));
  if (authErr) return authErr;

  const title = (url.searchParams.get("title") || "").trim();
  if (title.length < 2 || title.length > 100) {
    return jsonResponse({ error: "Informe o título do jogo." }, 400);
  }

  const cacheUrl = new URL(url.origin);
  cacheUrl.pathname = "/_cache/igdb/ttb";
  cacheUrl.searchParams.set("t", normalizeTitle(title));
  const cacheKey = new Request(cacheUrl.toString(), { method: "GET" });
  const cache = caches.default;

  const cached = await cache.match(cacheKey);
  if (cached) {
    const hitHeaders = new Headers(cached.headers);
    hitHeaders.set("X-Cache", "HIT");
    return new Response(cached.body, { status: cached.status, headers: hitHeaders });
  }

  const data = await fetchIgdbTimeToBeat(title, env).catch(() => null);
  const response = jsonResponse(
    { timeToBeat: data },
    200,
    {
      "Cache-Control": `public, max-age=${IGDB_TTB_CACHE_TTL_SECONDS}, s-maxage=${IGDB_TTB_CACHE_TTL_SECONDS}`,
      "X-Cache": "MISS",
    }
  );
  putInCache(ctx, cache, cacheKey, response);
  return response;
}

async function handleGameInsights(request, url, env, ctx) {
  const authErr = await enforceOptionalFirebaseAuth(request, env, isGameApiAuthRequired(env));
  if (authErr) return authErr;

  const title = (url.searchParams.get("title") || "").trim();
  const platform = (url.searchParams.get("platform") || "").trim();
  const appId = (url.searchParams.get("appid") || "").trim();

  if (title.length < 2 || title.length > 100) {
    return jsonResponse({ error: "Informe o título do jogo (2 a 100 caracteres)." }, 400);
  }

  const consoleOnly = isConsoleExclusivePlatformHint(platform);
  const cacheUrl = new URL(url.origin);
  cacheUrl.pathname = "/_cache/game/insights";
  cacheUrl.searchParams.set("t", normalizeTitle(title));
  cacheUrl.searchParams.set("c", consoleOnly ? "console" : "pc");
  if (appId && /^\d{1,10}$/.test(appId)) {
    cacheUrl.searchParams.set("a", appId);
  }
  const cacheKey = new Request(cacheUrl.toString(), { method: "GET" });
  const cache = caches.default;

  const cached = await cache.match(cacheKey);
  if (cached) {
    const hitHeaders = new Headers(cached.headers);
    hitHeaders.set("X-Cache", "HIT");
    return new Response(cached.body, { status: cached.status, headers: hitHeaders });
  }

  // Resolve Steam AppID with 7-day Edge Cache so Steam Store search is rarely called
  let resolvedAppId = appId && /^\d{1,10}$/.test(appId) ? appId : null;
  let resolvedSteamTitle = title;
  if (!consoleOnly && !resolvedAppId) {
    const found = await getOrSetProviderCache(
      url.origin,
      "/_cache/provider/steam_appid",
      { t: normalizeTitle(title) },
      STEAM_APPID_CACHE_TTL_SECONDS,
      ctx,
      () => resolveSteamAppIdByTitle(title).catch(() => null)
    );
    if (found) {
      resolvedAppId = found.appId;
      resolvedSteamTitle = found.matchedTitle;
    }
  }

  // Independent per-provider Edge Caches:
  // Steam Live Players = 5 min | ITAD Prices = 6 hours | IGDB Time-to-Beat = 14 days
  const [steamPlayersResult, itadResult, ttbResult] = await Promise.allSettled([
    consoleOnly
      ? Promise.resolve(null)
      : fetchSteamLivePlayers({ appId: resolvedAppId, title: resolvedSteamTitle }),
    consoleOnly || !env.ITAD_API_KEY
      ? Promise.resolve(null)
      : getOrSetProviderCache(
          url.origin,
          "/_cache/provider/itad",
          { k: resolvedAppId || normalizeTitle(title) },
          ITAD_CACHE_TTL_SECONDS,
          ctx,
          () => fetchItadPriceInsights({ title, appId: resolvedAppId }, env).catch(() => null)
        ),
    !env.TWITCH_CLIENT_ID || !env.TWITCH_CLIENT_SECRET
      ? Promise.resolve(null)
      : getOrSetProviderCache(
          url.origin,
          "/_cache/provider/igdb_ttb",
          { t: normalizeTitle(title) },
          IGDB_TTB_CACHE_TTL_SECONDS,
          ctx,
          () => fetchIgdbTimeToBeat(title, env).catch(() => null)
        ),
  ]);

  const payload = {
    title,
    steamPlayers: steamPlayersResult.status === "fulfilled" ? steamPlayersResult.value : null,
    itad: itadResult.status === "fulfilled" ? itadResult.value : null,
    timeToBeat: ttbResult.status === "fulfilled" ? ttbResult.value : null,
    availability: {
      itadConfigured: Boolean(env.ITAD_API_KEY),
      igdbConfigured: Boolean(env.TWITCH_CLIENT_ID && env.TWITCH_CLIENT_SECRET),
    },
  };

  const response = jsonResponse(payload, 200, {
    "Cache-Control": `public, max-age=${INSIGHTS_CACHE_TTL_SECONDS}, s-maxage=${INSIGHTS_CACHE_TTL_SECONDS}`,
    "X-Cache": "MISS",
  });
  putInCache(ctx, cache, cacheKey, response);
  return response;
}

/* ===========================================
 * 5. PUSH NOTIFICATIONS (FCM HTTP v1 + Zero-Trust Firestore Verification)
 * =========================================== */

const ALLOWED_NOTIFY_TYPES = new Set(["CHAT", "NUDGE", "TWO_FA_REQUEST", "TWO_FA_REPLY"]);
const ALLOWED_OPEN_TABS = new Set([
  "ACCOUNTS",
  "FEED",
  "AGENDA",
  "CATALOG",
  "WISHLISTS",
  "SETTLEMENT",
  "RANKING",
  "CHAT",
]);
const SAFE_DOC_ID_REGEX = /^[a-zA-Z0-9_-]{1,128}$/;

function uint8ArrayToBase64Url(bytes) {
  let binary = "";
  for (let i = 0; i < bytes.length; i++) {
    binary += String.fromCharCode(bytes[i]);
  }
  return btoa(binary).replace(/\+/g, "-").replace(/\//g, "_").replace(/=+$/g, "");
}

function stringToBase64Url(str) {
  return uint8ArrayToBase64Url(new TextEncoder().encode(str));
}

function pemToArrayBuffer(pem) {
  const b64 = String(pem || "")
    .replace(/-----BEGIN [A-Z ]+-----/g, "")
    .replace(/-----END [A-Z ]+-----/g, "")
    .replace(/\s+/g, "");
  const raw = atob(b64);
  const bytes = new Uint8Array(raw.length);
  for (let i = 0; i < raw.length; i++) {
    bytes[i] = raw.charCodeAt(i);
  }
  return bytes.buffer;
}

function parseServiceAccount(env) {
  if (!env.FIREBASE_SERVICE_ACCOUNT_JSON) return null;
  try {
    const parsed = JSON.parse(env.FIREBASE_SERVICE_ACCOUNT_JSON);
    if (!parsed || !parsed.client_email || !parsed.private_key || !parsed.project_id) {
      return null;
    }
    return parsed;
  } catch {
    return null;
  }
}

async function getGoogleServiceAccessToken(serviceAccount) {
  const nowMs = Date.now();
  if (cachedGoogleAccessToken && nowMs < cachedGoogleAccessTokenExpiryMs - 300_000) {
    return cachedGoogleAccessToken;
  }

  const nowSec = Math.floor(nowMs / 1000);
  const headerB64 = stringToBase64Url(JSON.stringify({ alg: "RS256", typ: "JWT" }));
  const claimB64 = stringToBase64Url(
    JSON.stringify({
      iss: serviceAccount.client_email,
      sub: serviceAccount.client_email,
      aud: "https://oauth2.googleapis.com/token",
      scope:
        "https://www.googleapis.com/auth/firebase.messaging https://www.googleapis.com/auth/datastore",
      iat: nowSec,
      exp: nowSec + 3600,
    })
  );

  const signingInput = `${headerB64}.${claimB64}`;
  const keyBuffer = pemToArrayBuffer(serviceAccount.private_key);
  const privateKey = await crypto.subtle.importKey(
    "pkcs8",
    keyBuffer,
    { name: "RSASSA-PKCS1-v1_5", hash: "SHA-256" },
    false,
    ["sign"]
  );

  const signatureBuffer = await crypto.subtle.sign(
    "RSASSA-PKCS1-v1_5",
    privateKey,
    new TextEncoder().encode(signingInput)
  );
  const assertion = `${signingInput}.${uint8ArrayToBase64Url(new Uint8Array(signatureBuffer))}`;

  const tokenRes = await fetch("https://oauth2.googleapis.com/token", {
    method: "POST",
    headers: { "Content-Type": "application/x-www-form-urlencoded" },
    body: new URLSearchParams({
      grant_type: "urn:ietf:params:oauth:grant-type:jwt-bearer",
      assertion,
    }).toString(),
  });

  if (!tokenRes.ok) {
    throw new Error(`Falha OAuth2 Google (HTTP ${tokenRes.status}).`);
  }

  const tokenData = await tokenRes.json();
  if (!tokenData?.access_token) {
    throw new Error("Token OAuth2 Google ausente na resposta.");
  }

  const expiresInSec = typeof tokenData.expires_in === "number" ? tokenData.expires_in : 3600;
  cachedGoogleAccessToken = tokenData.access_token;
  cachedGoogleAccessTokenExpiryMs = Date.now() + expiresInSec * 1000;
  return cachedGoogleAccessToken;
}

function extractFirestoreStringArray(docJson, fieldName) {
  const values = docJson?.fields?.[fieldName]?.arrayValue?.values;
  if (!Array.isArray(values)) return [];
  return values
    .map((v) => (typeof v?.stringValue === "string" ? v.stringValue.trim() : ""))
    .filter((s) => s.length > 0);
}

async function fetchFirestoreDocument(projectId, databaseId, accessToken, docPath) {
  const endpoint = `https://firestore.googleapis.com/v1/projects/${encodeURIComponent(
    projectId
  )}/databases/${encodeURIComponent(databaseId)}/documents/${docPath}`;
  const res = await fetch(endpoint, {
    headers: {
      Authorization: `Bearer ${accessToken}`,
      Accept: "application/json",
    },
  });
  if (res.status === 404) return null;
  if (!res.ok) {
    throw new Error(`Firestore REST retornou HTTP ${res.status}.`);
  }
  return res.json();
}

function sanitizeNotificationText(raw, maxLen) {
  return String(raw || "")
    .replace(/[\u0000-\u001F\u007F]/g, " ")
    .replace(/\s+/g, " ")
    .trim()
    .slice(0, maxLen);
}

async function handlePushNotify(request, env) {
  const serviceAccount = parseServiceAccount(env);
  if (!serviceAccount) {
    return privateJsonResponse(
      { ok: false, configured: false, error: "Notificações push ainda não ativadas no servidor." },
      503
    );
  }

  const projectId = (env.FIREBASE_PROJECT_ID || serviceAccount.project_id || "").trim();
  const databaseId = (env.FIRESTORE_DATABASE_ID || DEFAULT_FIRESTORE_DATABASE_ID).trim();

  // Mandatory Firebase Auth verification — never trust senderUid from request body
  const authHeader = request.headers.get("Authorization") || "";
  const idToken = authHeader.startsWith("Bearer ") ? authHeader.slice(7).trim() : "";
  if (!idToken) {
    return privateJsonResponse({ error: "Autenticação Firebase obrigatória." }, 401);
  }

  let senderUid;
  try {
    senderUid = await verifyFirebaseIdToken(idToken, projectId);
  } catch (err) {
    return privateJsonResponse({ error: `Não autorizado: ${err.message}` }, 401);
  }

  if (!checkNotifyRateLimit(senderUid)) {
    return privateJsonResponse(
      { error: "Muitas notificações enviadas em pouco tempo. Aguarde um instante." },
      429
    );
  }

  const rawBody = await request.text();
  if (rawBody.length > 4096) {
    return privateJsonResponse({ error: "Payload excede o limite permitido." }, 413);
  }

  let body;
  try {
    body = JSON.parse(rawBody);
  } catch {
    return privateJsonResponse({ error: "JSON inválido." }, 400);
  }

  const type = String(body?.type || "").trim().toUpperCase();
  const familyId = String(body?.familyId || "").trim();
  const targetUid = typeof body?.targetUid === "string" ? body.targetUid.trim() : "";
  const title = sanitizeNotificationText(body?.title, 100);
  const messageBody = sanitizeNotificationText(body?.body, 240);
  const requestedTab = String(body?.openTab || "").trim().toUpperCase();

  if (!ALLOWED_NOTIFY_TYPES.has(type)) {
    return privateJsonResponse({ error: "Tipo de notificação inválido." }, 400);
  }
  if (!SAFE_DOC_ID_REGEX.test(familyId)) {
    return privateJsonResponse({ error: "familyId inválido." }, 400);
  }
  if (targetUid && !SAFE_DOC_ID_REGEX.test(targetUid)) {
    return privateJsonResponse({ error: "targetUid inválido." }, 400);
  }
  if (!title || !messageBody) {
    return privateJsonResponse({ error: "Título e mensagem são obrigatórios." }, 400);
  }

  const defaultTab = type === "CHAT" ? "CHAT" : "ACCOUNTS";
  const openTab = ALLOWED_OPEN_TABS.has(requestedTab) ? requestedTab : defaultTab;
  const isUrgent = type === "NUDGE" || type === "TWO_FA_REQUEST" || type === "TWO_FA_REPLY";
  const channelId = isUrgent ? "squad_urgent" : "squad_chat";

  let accessToken;
  try {
    accessToken = await getGoogleServiceAccessToken(serviceAccount);
  } catch (err) {
    return privateJsonResponse({ error: `Erro de credencial push: ${err.message}` }, 500);
  }

  // Zero-trust server-side membership check against Firestore
  let familyDoc;
  try {
    familyDoc = await fetchFirestoreDocument(
      projectId,
      databaseId,
      accessToken,
      `families/${encodeURIComponent(familyId)}`
    );
  } catch (err) {
    return privateJsonResponse({ error: `Falha ao validar família: ${err.message}` }, 502);
  }

  if (!familyDoc) {
    return privateJsonResponse({ error: "Família não encontrada." }, 404);
  }

  const memberUids = extractFirestoreStringArray(familyDoc, "memberUids");
  if (!memberUids.includes(senderUid)) {
    return privateJsonResponse({ error: "Acesso negado: remetente não pertence à família." }, 403);
  }

  let recipientUids = [];
  if (isUrgent) {
    // Strict privacy: Nudge & 2FA notifications must target exactly one other family member
    if (!targetUid || targetUid === senderUid || !memberUids.includes(targetUid)) {
      return privateJsonResponse({ error: "Destinatário inválido para esta notificação privada." }, 400);
    }
    recipientUids = [targetUid];
  } else {
    recipientUids = memberUids.filter((u) => u !== senderUid).slice(0, 50);
  }

  if (recipientUids.length === 0) {
    return privateJsonResponse({ ok: true, recipients: 0, delivered: 0, failed: 0 });
  }

  // Fetch recipients' private fcmTokens server-side (never exposed to clients)
  const userDocs = await Promise.allSettled(
    recipientUids.map((uid) =>
      fetchFirestoreDocument(projectId, databaseId, accessToken, `users/${encodeURIComponent(uid)}`)
    )
  );

  const tokensSet = new Set();
  for (const res of userDocs) {
    if (res.status !== "fulfilled" || !res.value) continue;
    const tokens = extractFirestoreStringArray(res.value, "fcmTokens");
    for (const tok of tokens.slice(0, 10)) {
      if (tok.length >= 20 && tok.length <= 512) {
        tokensSet.add(tok);
      }
    }
  }

  const tokens = Array.from(tokensSet);
  if (tokens.length === 0) {
    return privateJsonResponse({ ok: true, recipients: recipientUids.length, delivered: 0, failed: 0 });
  }

  const fcmUrl = `https://fcm.googleapis.com/v1/projects/${encodeURIComponent(
    projectId
  )}/messages:send`;

  const sendResults = await Promise.allSettled(
    tokens.map((token) =>
      fetch(fcmUrl, {
        method: "POST",
        headers: {
          Authorization: `Bearer ${accessToken}`,
          "Content-Type": "application/json; charset=utf-8",
        },
        body: JSON.stringify({
          message: {
            token,
            notification: {
              title,
              body: messageBody,
            },
            android: {
              priority: isUrgent ? "HIGH" : "NORMAL",
              notification: {
                channel_id: channelId,
              },
            },
            data: {
              type,
              family_id: familyId,
              open_tab: openTab,
              title,
              body: messageBody,
              channel_id: channelId,
            },
          },
        }),
      })
    )
  );

  let delivered = 0;
  let failed = 0;
  for (const r of sendResults) {
    if (r.status === "fulfilled" && r.value.ok) {
      delivered++;
    } else {
      failed++;
    }
  }

  return privateJsonResponse({
    ok: true,
    recipients: recipientUids.length,
    delivered,
    failed,
  });
}

export default {
  async fetch(request, env, ctx) {
    if (request.method === "OPTIONS") {
      return new Response(null, { status: 204, headers: CORS_HEADERS });
    }

    const url = new URL(request.url);
    const path = url.pathname.replace(/\/+$/, "") || "/";

    if (path === "/notify") {
      if (request.method !== "POST") {
        return jsonResponse({ error: "Método não permitido. Use POST em /notify." }, 405);
      }
      return handlePushNotify(request, env);
    }

    if (request.method !== "GET") {
      return jsonResponse({ error: "Método não permitido. Use GET." }, 405);
    }

    if (path === "/health") {
      const igdbEnabled = Boolean(env.TWITCH_CLIENT_ID && env.TWITCH_CLIENT_SECRET);
      return jsonResponse({
        ok: true,
        service: "squadvault-steam-proxy",
        igdbEnabled,
        igdbSearchEnabled: igdbEnabled,
        itadEnabled: Boolean(env.ITAD_API_KEY),
        steamPlayersEnabled: true,
        pushNotifyEnabled: Boolean(parseServiceAccount(env)),
      });
    }

    if (path === "/igdb/search") {
      return handleIgdbSearch(request, url, env, ctx);
    }

    if (path === "/steam/players") {
      return handleSteamPlayers(request, url, env, ctx);
    }

    if (path === "/itad/prices") {
      return handleItadPrices(request, url, env, ctx);
    }

    if (path === "/igdb/time-to-beat") {
      return handleIgdbTimeToBeat(request, url, env, ctx);
    }

    if (path === "/game/insights") {
      return handleGameInsights(request, url, env, ctx);
    }

    if (path === "/steam/owned") {
      if (!env.STEAM_API_KEY) {
        return privateJsonResponse(
          { error: "STEAM_API_KEY não configurada nos Secrets do Cloudflare Worker." },
          500
        );
      }

      const authErr = await enforceOptionalFirebaseAuth(request, env, true);
      if (authErr) return authErr;

      const steamId = (url.searchParams.get("steamId") || url.searchParams.get("steamid") || "").trim();
      if (!/^\d{17}$/.test(steamId)) {
        return privateJsonResponse(
          { error: "SteamID64 inválido. Informe os 17 dígitos do seu perfil Steam." },
          400
        );
      }

      const steamUrl = new URL("https://api.steampowered.com/IPlayerService/GetOwnedGames/v1/");
      steamUrl.searchParams.set("key", env.STEAM_API_KEY);
      steamUrl.searchParams.set("steamid", steamId);
      steamUrl.searchParams.set("include_appinfo", "1");
      steamUrl.searchParams.set("include_played_free_games", "1");
      steamUrl.searchParams.set("include_free_sub", "1");
      steamUrl.searchParams.set("skip_unvetted_apps", "0");
      steamUrl.searchParams.set("format", "json");

      try {
        const upstream = await fetch(steamUrl.toString(), {
          headers: { Accept: "application/json" },
        });

        if (!upstream.ok) {
          return privateJsonResponse(
            {
              error: `Steam Web API retornou HTTP ${upstream.status}. Verifique se os "Detalhes dos jogos" do seu perfil Steam estão Públicos.`,
            },
            502
          );
        }

        const data = await upstream.json();
        const rawGames = Array.isArray(data?.response?.games) ? data.response.games : [];
        const normalized = rawGames
          .filter((g) => g && g.appid && typeof g.name === "string" && g.name.trim().length > 0)
          .sort((a, b) => {
            const diff = (Number(b.playtime_forever) || 0) - (Number(a.playtime_forever) || 0);
            if (diff !== 0) return diff;
            return String(a.name).localeCompare(String(b.name));
          })
          .slice(0, 5000)
          .map((g) => ({
            appid: Number(g.appid),
            name: String(g.name).trim().slice(0, 120),
            playtime_forever: Number(g.playtime_forever) || 0,
            playtime_2weeks: Number(g.playtime_2weeks) || 0,
            cover_url: `https://shared.fastly.steamstatic.com/store_item_assets/steam/apps/${Number(g.appid)}/header.jpg`,
          }));

        return privateJsonResponse(
          {
            total_count: Number(data?.response?.game_count) || normalized.length,
            games: normalized,
          },
          200,
          { "Cache-Control": "private, max-age=600" }
        );
      } catch (err) {
        return privateJsonResponse(
          { error: `Erro ao buscar biblioteca Steam: ${err.message}` },
          502
        );
      }
    }

    if (path !== "/" && path !== "/steam/recent") {
      return jsonResponse(
        {
          error:
            "Rota não encontrada. Use /health, /steam/recent, /steam/owned, /igdb/search, /steam/players, /itad/prices, /igdb/time-to-beat ou /game/insights.",
        },
        404
      );
    }

    if (!env.STEAM_API_KEY) {
      return privateJsonResponse(
        { error: "STEAM_API_KEY não configurada nos Secrets do Cloudflare Worker." },
        500
      );
    }

    const authErr = await enforceOptionalFirebaseAuth(request, env, true);
    if (authErr) return authErr;

    const steamId = (url.searchParams.get("steamId") || url.searchParams.get("steamid") || "").trim();
    if (!/^\d{17}$/.test(steamId)) {
      return privateJsonResponse(
        { error: "SteamID64 inválido. Informe os 17 dígitos do seu perfil Steam." },
        400
      );
    }

    const rawCount = parseInt(url.searchParams.get("count") || "10", 10);
    const count = Number.isFinite(rawCount) ? Math.min(Math.max(rawCount, 1), 25) : 10;

    const steamUrl = new URL("https://api.steampowered.com/IPlayerService/GetRecentlyPlayedGames/v1/");
    steamUrl.searchParams.set("key", env.STEAM_API_KEY);
    steamUrl.searchParams.set("steamid", steamId);
    steamUrl.searchParams.set("count", String(count));

    try {
      const upstream = await fetch(steamUrl.toString(), {
        headers: { Accept: "application/json" },
      });

      if (!upstream.ok) {
        return privateJsonResponse(
          { error: `Steam Web API retornou HTTP ${upstream.status}. Verifique se o perfil é público.` },
          502
        );
      }

      const data = await upstream.json();
      return privateJsonResponse(data, 200, {
        "Cache-Control": "private, max-age=300",
      });
    } catch (err) {
      return privateJsonResponse({ error: `Erro ao consultar a Steam: ${err.message}` }, 502);
    }
  },
};
