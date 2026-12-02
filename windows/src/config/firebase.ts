import { initializeApp, getApps, deleteApp, type FirebaseApp } from 'firebase/app';
import { getAuth, type Auth } from 'firebase/auth';
import { getFirestore, type Firestore } from 'firebase/firestore';
import { preferencesStore, type StoredFirebaseWebConfig } from '../services/preferencesStore';

export const DEFAULT_FIREBASE_PROJECT_ID = 'gen-lang-client-0139889209';
export const DEFAULT_FIRESTORE_DATABASE_ID =
  'ai-studio-android-squadvau-2f4b7e78-282a-46fe-8f6c-9d3325b9cc8c';
export const DEFAULT_STEAM_PROXY_URL = 'https://squadvault-steam-proxy.ntdarkzz.workers.dev';
export const DEFAULT_GITHUB_REPO = 'MiguelNS101/SquadVault';

export interface ResolvedAppConfig {
  apiKey: string;
  authDomain: string;
  projectId: string;
  storageBucket: string;
  messagingSenderId: string;
  appId: string;
  firestoreDatabaseId: string;
  steamProxyUrl: string;
  githubRepo: string;
  isConfigured: boolean;
}

export function resolveAppConfig(): ResolvedAppConfig {
  const override = preferencesStore.getFirebaseConfigOverride();

  const projectId =
    override?.projectId ||
    import.meta.env.VITE_FIREBASE_PROJECT_ID?.trim() ||
    DEFAULT_FIREBASE_PROJECT_ID;

  const apiKey = override?.apiKey || import.meta.env.VITE_FIREBASE_API_KEY?.trim() || '';
  const authDomain =
    override?.authDomain ||
    import.meta.env.VITE_FIREBASE_AUTH_DOMAIN?.trim() ||
    `${projectId}.firebaseapp.com`;
  const storageBucket =
    override?.storageBucket ||
    import.meta.env.VITE_FIREBASE_STORAGE_BUCKET?.trim() ||
    `${projectId}.firebasestorage.app`;
  const messagingSenderId =
    override?.messagingSenderId || import.meta.env.VITE_FIREBASE_MESSAGING_SENDER_ID?.trim() || '';
  const appId = override?.appId || import.meta.env.VITE_FIREBASE_APP_ID?.trim() || '';
  const firestoreDatabaseId =
    override?.firestoreDatabaseId ||
    import.meta.env.VITE_FIRESTORE_DATABASE_ID?.trim() ||
    DEFAULT_FIRESTORE_DATABASE_ID;

  const steamProxyUrl = (
    import.meta.env.VITE_STEAM_PROXY_URL?.trim() || DEFAULT_STEAM_PROXY_URL
  ).replace(/\/+$/, '');

  const githubRepo = (
    import.meta.env.VITE_GITHUB_REPO?.trim() || DEFAULT_GITHUB_REPO
  )
    .replace(/^https:\/\/github\.com\//i, '')
    .replace(/^\/+|\/+$/g, '');

  return {
    apiKey,
    authDomain,
    projectId,
    storageBucket,
    messagingSenderId,
    appId,
    firestoreDatabaseId,
    steamProxyUrl,
    githubRepo,
    isConfigured: Boolean(apiKey && projectId),
  };
}

/**
 * Parses either a Firebase Web Config JSON (`{ apiKey, authDomain, projectId, appId }`)
 * OR an Android `google-services.json` pasted directly by the user.
 */
export function parsePastedFirebaseConfig(raw: string): StoredFirebaseWebConfig | null {
  const trimmed = raw.trim();
  if (!trimmed) return null;

  try {
    // Allow JS snippet like `const firebaseConfig = { apiKey: "...", ... };`
    const jsonCandidate = trimmed.startsWith('{')
      ? trimmed
      : trimmed
          .replace(/^[^{]*/, '')
          .replace(/;?\s*$/, '')
          .replace(/([{,]\s*)([a-zA-Z0-9_]+)\s*:/g, '$1"$2":')
          .replace(/'/g, '"')
          .replace(/,\s*}/g, '}');

    const obj = JSON.parse(jsonCandidate) as Record<string, unknown>;

    // Case 1: Android google-services.json
    if (obj.project_info && Array.isArray(obj.client)) {
      const pInfo = obj.project_info as Record<string, string>;
      const firstClient = obj.client[0] as Record<string, unknown> | undefined;
      const apiKeys = firstClient?.api_key as Array<{ current_key?: string }> | undefined;
      const clientInfo = firstClient?.client_info as Record<string, string> | undefined;
      const apiKey = apiKeys?.[0]?.current_key?.trim() || '';
      const projectId = pInfo.project_id?.trim() || DEFAULT_FIREBASE_PROJECT_ID;
      if (!apiKey) return null;
      return {
        apiKey,
        projectId,
        authDomain: `${projectId}.firebaseapp.com`,
        storageBucket: pInfo.storage_bucket?.trim() || `${projectId}.firebasestorage.app`,
        messagingSenderId: pInfo.project_number?.trim() || '',
        appId: clientInfo?.mobilesdk_app_id?.trim() || '',
        firestoreDatabaseId: DEFAULT_FIRESTORE_DATABASE_ID,
      };
    }

    // Case 2: Standard Firebase Web Config JSON
    const apiKey = typeof obj.apiKey === 'string' ? obj.apiKey.trim() : '';
    const projectId =
      typeof obj.projectId === 'string' && obj.projectId.trim()
        ? obj.projectId.trim()
        : DEFAULT_FIREBASE_PROJECT_ID;
    if (!apiKey) return null;

    return {
      apiKey,
      projectId,
      authDomain:
        typeof obj.authDomain === 'string' && obj.authDomain.trim()
          ? obj.authDomain.trim()
          : `${projectId}.firebaseapp.com`,
      storageBucket:
        typeof obj.storageBucket === 'string' ? obj.storageBucket.trim() : `${projectId}.firebasestorage.app`,
      messagingSenderId: typeof obj.messagingSenderId === 'string' ? obj.messagingSenderId.trim() : '',
      appId: typeof obj.appId === 'string' ? obj.appId.trim() : '',
      firestoreDatabaseId:
        typeof obj.firestoreDatabaseId === 'string' && obj.firestoreDatabaseId.trim()
          ? obj.firestoreDatabaseId.trim()
          : DEFAULT_FIRESTORE_DATABASE_ID,
    };
  } catch {
    return null;
  }
}

let cachedApp: FirebaseApp | null = null;
let cachedAuth: Auth | null = null;
let cachedDb: Firestore | null = null;

export function getFirebaseClients(): { app: FirebaseApp; auth: Auth; db: Firestore; config: ResolvedAppConfig } | null {
  const config = resolveAppConfig();
  if (!config.isConfigured) return null;

  if (cachedApp && cachedAuth && cachedDb) {
    return { app: cachedApp, auth: cachedAuth, db: cachedDb, config };
  }

  const existing = getApps()[0];
  cachedApp =
    existing ??
    initializeApp({
      apiKey: config.apiKey,
      authDomain: config.authDomain,
      projectId: config.projectId,
      storageBucket: config.storageBucket || undefined,
      messagingSenderId: config.messagingSenderId || undefined,
      appId: config.appId || undefined,
    });

  cachedAuth = getAuth(cachedApp);
  cachedDb = getFirestore(cachedApp, config.firestoreDatabaseId);
  return { app: cachedApp, auth: cachedAuth, db: cachedDb, config };
}

export async function resetFirebaseClients(): Promise<void> {
  if (cachedApp) {
    try {
      await deleteApp(cachedApp);
    } catch {
      // ignore cleanup error
    }
  }
  cachedApp = null;
  cachedAuth = null;
  cachedDb = null;
}
