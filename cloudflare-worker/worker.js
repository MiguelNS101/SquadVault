/**
 * SquadVault — Steam Web API Proxy (Cloudflare Worker)
 *
 * Keeps STEAM_API_KEY strictly server-side (Cloudflare Secret) so no API key
 * is ever embedded in the Android APK / Google Play AAB.
 *
 * Environment variables / Secrets:
 *   - STEAM_API_KEY (Secret, REQUIRED): Your Steam Web API key from https://steamcommunity.com/dev/apikey
 *   - FIREBASE_PROJECT_ID (Variable, OPTIONAL): If set (e.g. "gen-lang-client-0139889209"),
 *     verifies the Firebase Auth Bearer JWT signature + audience before calling Steam.
 */

const GOOGLE_JWKS_URL =
  "https://www.googleapis.com/service_accounts/v1/jwk/securetoken@system.gserviceaccount.com";

const CORS_HEADERS = {
  "Access-Control-Allow-Origin": "*",
  "Access-Control-Allow-Methods": "GET, OPTIONS",
  "Access-Control-Allow-Headers": "Authorization, Content-Type",
};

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

export default {
  async fetch(request, env) {
    if (request.method === "OPTIONS") {
      return new Response(null, { status: 204, headers: CORS_HEADERS });
    }

    if (request.method !== "GET") {
      return jsonResponse({ error: "Método não permitido. Use GET." }, 405);
    }

    const url = new URL(request.url);
    const path = url.pathname.replace(/\/+$/, "") || "/";

    if (path === "/health") {
      return jsonResponse({ ok: true, service: "squadvault-steam-proxy" });
    }

    if (path !== "/" && path !== "/steam/recent") {
      return jsonResponse({ error: "Rota não encontrada. Use /steam/recent?steamId=..." }, 404);
    }

    if (!env.STEAM_API_KEY) {
      return jsonResponse(
        { error: "STEAM_API_KEY não configurada nos Secrets do Cloudflare Worker." },
        500
      );
    }

    // Optional (recommended for Play Store): verify Firebase Auth ID Token
    if (env.FIREBASE_PROJECT_ID) {
      const authHeader = request.headers.get("Authorization") || "";
      const token = authHeader.startsWith("Bearer ") ? authHeader.slice(7).trim() : "";
      if (!token) {
        return jsonResponse({ error: "Autenticação Firebase obrigatória." }, 401);
      }
      try {
        await verifyFirebaseIdToken(token, env.FIREBASE_PROJECT_ID);
      } catch (err) {
        return jsonResponse({ error: `Não autorizado: ${err.message}` }, 401);
      }
    }

    const steamId = (url.searchParams.get("steamId") || url.searchParams.get("steamid") || "").trim();
    if (!/^\d{17}$/.test(steamId)) {
      return jsonResponse(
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
        return jsonResponse(
          { error: `Steam Web API retornou HTTP ${upstream.status}. Verifique se o perfil é público.` },
          502
        );
      }

      const data = await upstream.json();
      return jsonResponse(data, 200, {
        "Cache-Control": "private, max-age=300",
      });
    } catch (err) {
      return jsonResponse({ error: `Erro ao consultar a Steam: ${err.message}` }, 502);
    }
  },
};
