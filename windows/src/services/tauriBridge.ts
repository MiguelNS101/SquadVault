import { invoke } from '@tauri-apps/api/core';
import { listen, type UnlistenFn } from '@tauri-apps/api/event';
import { getCurrentWindow } from '@tauri-apps/api/window';
import {
  isPermissionGranted,
  requestPermission,
  sendNotification,
} from '@tauri-apps/plugin-notification';

export interface ProxyHttpResponse {
  status: number;
  ok: boolean;
  body: string;
}

export interface GoogleAuthTokens {
  idToken?: string | null;
  accessToken?: string | null;
  email?: string | null;
  displayName?: string | null;
}

export interface GitHubReleaseUpdate {
  currentVersion: string;
  latestVersion: string;
  tagName: string;
  title: string;
  releaseNotes: string;
  publishedAt: string;
  downloadUrl?: string | null;
  assetName?: string | null;
  releasePageUrl: string;
  assetSizeBytes?: number | null;
}

export interface UpdateCheckResponse {
  status: 'update_available' | 'up_to_date' | 'error';
  currentVersion: string;
  latestTag?: string | null;
  update?: GitHubReleaseUpdate | null;
  message?: string | null;
}

export interface UpdateProgressPayload {
  stage: 'downloading' | 'verifying' | 'applying';
  downloadedBytes: number;
  totalBytes?: number | null;
  percent: number;
}

export function isTauriRuntime(): boolean {
  return typeof window !== 'undefined' && '__TAURI_INTERNALS__' in window;
}

export const tauriBridge = {
  async getAppVersion(): Promise<string> {
    if (!isTauriRuntime()) return '1.0.0';
    return invoke<string>('get_app_version');
  },

  async setAlwaysOnTop(enabled: boolean): Promise<boolean> {
    if (!isTauriRuntime()) return enabled;
    return invoke<boolean>('set_always_on_top', { enabled });
  },

  async setCloseToTray(enabled: boolean): Promise<boolean> {
    if (!isTauriRuntime()) return enabled;
    return invoke<boolean>('set_close_to_tray', { enabled });
  },

  async minimizeWindow(): Promise<void> {
    if (!isTauriRuntime()) return;
    await getCurrentWindow().minimize();
  },

  async toggleMaximizeWindow(): Promise<boolean> {
    if (!isTauriRuntime()) return false;
    const win = getCurrentWindow();
    await win.toggleMaximize();
    return win.isMaximized();
  },

  async isMaximizedWindow(): Promise<boolean> {
    if (!isTauriRuntime()) return false;
    return getCurrentWindow().isMaximized();
  },

  async hideToTray(): Promise<void> {
    if (!isTauriRuntime()) return;
    await invoke('hide_to_tray');
  },

  async quitApp(): Promise<void> {
    if (!isTauriRuntime()) return;
    await invoke('quit_app');
  },

  async startDragging(): Promise<void> {
    if (!isTauriRuntime()) return;
    await getCurrentWindow().startDragging();
  },

  async openExternalUrl(url: string): Promise<void> {
    if (!isTauriRuntime()) {
      window.open(url, '_blank', 'noopener,noreferrer');
      return;
    }
    await invoke('open_external_url', { url });
  },

  async httpRequest(opts: {
    url: string;
    method?: 'GET' | 'POST';
    headers?: Record<string, string>;
    body?: string;
    timeoutMs?: number;
  }): Promise<ProxyHttpResponse> {
    if (isTauriRuntime()) {
      return invoke<ProxyHttpResponse>('proxy_http_request', {
        req: {
          url: opts.url,
          method: opts.method ?? 'GET',
          headers: opts.headers,
          body: opts.body,
          timeoutMs: opts.timeoutMs,
        },
      });
    }
    const resp = await fetch(opts.url, {
      method: opts.method ?? 'GET',
      headers: opts.headers,
      body: opts.body,
    });
    const body = await resp.text();
    return { status: resp.status, ok: resp.ok, body };
  },

  async startGoogleAuthLoopback(config: {
    apiKey: string;
    authDomain: string;
    projectId: string;
    appId?: string;
  }): Promise<GoogleAuthTokens> {
    if (!isTauriRuntime()) {
      throw new Error('Loopback OAuth disponível apenas no app desktop Tauri.');
    }
    return invoke<GoogleAuthTokens>('start_google_auth', { config });
  },

  async cancelGoogleAuthLoopback(): Promise<void> {
    if (!isTauriRuntime()) return;
    await invoke('cancel_google_auth');
  },

  async checkForGitHubUpdate(repoSlug?: string): Promise<UpdateCheckResponse> {
    if (!isTauriRuntime()) {
      return { status: 'up_to_date', currentVersion: '1.0.0', latestTag: 'v1.0.0' };
    }
    return invoke<UpdateCheckResponse>('check_for_github_update', { repoSlug });
  },

  async downloadAndApplyPortableUpdate(downloadUrl: string): Promise<void> {
    if (!isTauriRuntime()) {
      window.open(downloadUrl, '_blank', 'noopener,noreferrer');
      return;
    }
    await invoke('download_and_apply_portable_update', { downloadUrl });
  },

  async onUpdateProgress(cb: (payload: UpdateProgressPayload) => void): Promise<UnlistenFn> {
    if (!isTauriRuntime()) return () => {};
    return listen<UpdateProgressPayload>('portable-update-progress', (ev) => cb(ev.payload));
  },

  async onTrayCheckUpdates(cb: () => void): Promise<UnlistenFn> {
    if (!isTauriRuntime()) return () => {};
    return listen('tray-check-updates', () => cb());
  },

  async onTrayPinChanged(cb: (pinned: boolean) => void): Promise<UnlistenFn> {
    if (!isTauriRuntime()) return () => {};
    return listen<boolean>('tray-pin-changed', (ev) => cb(ev.payload));
  },

  async notifyDesktop(title: string, body: string): Promise<void> {
    try {
      if (isTauriRuntime()) {
        let granted = await isPermissionGranted();
        if (!granted) {
          const perm = await requestPermission();
          granted = perm === 'granted';
        }
        if (granted) {
          sendNotification({ title, body });
        }
        return;
      }
      if ('Notification' in window) {
        if (Notification.permission === 'granted') {
          new Notification(title, { body });
        } else if (Notification.permission !== 'denied') {
          const perm = await Notification.requestPermission();
          if (perm === 'granted') new Notification(title, { body });
        }
      }
    } catch {
      // Non-critical desktop notification error
    }
  },
};
