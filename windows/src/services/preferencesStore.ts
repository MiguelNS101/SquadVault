import {
  DEFAULT_NOTIFICATION_PREFERENCES,
  type NotificationPreferences,
} from '../types/models';
import type { AppThemePresetId } from '../theme/themes';

export interface StoredFirebaseWebConfig {
  apiKey: string;
  authDomain: string;
  projectId: string;
  storageBucket?: string;
  messagingSenderId?: string;
  appId?: string;
  firestoreDatabaseId?: string;
}

const KEYS = {
  themePreset: 'sv_theme_preset_id',
  lastActiveFamilyId: 'sv_last_active_family_id',
  onboardingCompleted: 'sv_onboarding_completed',
  notifPrefs: 'sv_notification_preferences',
  alwaysOnTop: 'sv_always_on_top',
  closeToTray: 'sv_close_to_tray',
  firebaseOverride: 'sv_firebase_web_config',
  promoNotifiedMap: 'sv_promo_notified_v1',
};

export const preferencesStore = {
  getThemePresetId(): AppThemePresetId {
    return (localStorage.getItem(KEYS.themePreset) as AppThemePresetId) || 'vault_dark';
  },
  setThemePresetId(id: AppThemePresetId): void {
    localStorage.setItem(KEYS.themePreset, id);
  },

  getLastActiveFamilyId(): string | null {
    return localStorage.getItem(KEYS.lastActiveFamilyId) || null;
  },
  setLastActiveFamilyId(id: string | null): void {
    if (!id?.trim()) localStorage.removeItem(KEYS.lastActiveFamilyId);
    else localStorage.setItem(KEYS.lastActiveFamilyId, id.trim());
  },

  getOnboardingCompleted(): boolean {
    return localStorage.getItem(KEYS.onboardingCompleted) === 'true';
  },
  setOnboardingCompleted(done: boolean): void {
    localStorage.setItem(KEYS.onboardingCompleted, done ? 'true' : 'false');
  },

  getNotificationPreferences(): NotificationPreferences {
    try {
      const raw = localStorage.getItem(KEYS.notifPrefs);
      if (!raw) return { ...DEFAULT_NOTIFICATION_PREFERENCES };
      const parsed = JSON.parse(raw) as Partial<NotificationPreferences>;
      return {
        chatEnabled: parsed.chatEnabled ?? true,
        urgentEnabled: parsed.urgentEnabled ?? true,
        promosEnabled: parsed.promosEnabled ?? true,
      };
    } catch {
      return { ...DEFAULT_NOTIFICATION_PREFERENCES };
    }
  },
  setNotificationPreferences(prefs: NotificationPreferences): void {
    localStorage.setItem(KEYS.notifPrefs, JSON.stringify(prefs));
  },

  getAlwaysOnTop(): boolean {
    return localStorage.getItem(KEYS.alwaysOnTop) === 'true';
  },
  setAlwaysOnTop(enabled: boolean): void {
    localStorage.setItem(KEYS.alwaysOnTop, enabled ? 'true' : 'false');
  },

  getCloseToTray(): boolean {
    const raw = localStorage.getItem(KEYS.closeToTray);
    return raw === null ? true : raw === 'true';
  },
  setCloseToTray(enabled: boolean): void {
    localStorage.setItem(KEYS.closeToTray, enabled ? 'true' : 'false');
  },

  getFirebaseConfigOverride(): StoredFirebaseWebConfig | null {
    try {
      const raw = localStorage.getItem(KEYS.firebaseOverride);
      if (!raw) return null;
      const parsed = JSON.parse(raw) as Partial<StoredFirebaseWebConfig>;
      if (!parsed.apiKey?.trim() || !parsed.projectId?.trim()) return null;
      return {
        apiKey: parsed.apiKey.trim(),
        authDomain: parsed.authDomain?.trim() || `${parsed.projectId.trim()}.firebaseapp.com`,
        projectId: parsed.projectId.trim(),
        storageBucket: parsed.storageBucket?.trim(),
        messagingSenderId: parsed.messagingSenderId?.trim(),
        appId: parsed.appId?.trim(),
        firestoreDatabaseId: parsed.firestoreDatabaseId?.trim(),
      };
    } catch {
      return null;
    }
  },
  setFirebaseConfigOverride(cfg: StoredFirebaseWebConfig | null): void {
    if (!cfg) localStorage.removeItem(KEYS.firebaseOverride);
    else localStorage.setItem(KEYS.firebaseOverride, JSON.stringify(cfg));
  },

  getPromoNotifiedCache(): Record<string, { priceCents: number; notifiedAt: number }> {
    try {
      const raw = localStorage.getItem(KEYS.promoNotifiedMap);
      return raw ? JSON.parse(raw) : {};
    } catch {
      return {};
    }
  },
  setPromoNotifiedCache(map: Record<string, { priceCents: number; notifiedAt: number }>): void {
    localStorage.setItem(KEYS.promoNotifiedMap, JSON.stringify(map));
  },
};
