import React, { useEffect, useState } from 'react';
import { onAuthStateChanged, signOut, type User } from 'firebase/auth';
import { Loader2 } from 'lucide-react';
import { getFirebaseClients, resolveAppConfig } from './config/firebase';
import { preferencesStore } from './services/preferencesStore';
import { tauriBridge, type GitHubReleaseUpdate } from './services/tauriBridge';
import {
  applyThemeCssVars,
  getThemePreset,
  type AppThemePresetId,
} from './theme/themes';
import { SquadVaultProvider, useSquadVault } from './store/useSquadVault';
import { TitleBar } from './components/TitleBar';
import { AppShell } from './components/AppShell';
import { OnboardingScreen } from './screens/OnboardingScreen';
import { AccountsScreen } from './screens/AccountsScreen';
import { FeedScreen } from './screens/FeedScreen';
import { AgendaScreen } from './screens/AgendaScreen';
import { CatalogScreen } from './screens/CatalogScreen';
import { WishlistsScreen } from './screens/WishlistsScreen';
import { SettlementScreen } from './screens/SettlementScreen';
import { RankingScreen } from './screens/RankingScreen';
import { ChatScreen, QuickChatBottomSheet } from './screens/ChatScreen';
import {
  CreateFamilyDialog,
  FamilyAdminDialog,
  FamilySwitcherDialog,
  JoinFamilyDialog,
} from './modals/FamilyModals';
import { ProfileEditDialog, SettingsDialog, type SettingsSection } from './modals/ProfileAndSettingsModals';
import { WrappedStoryOverlay } from './modals/WrappedStoryOverlay';
import { UpdateAvailableModal } from './modals/UpdateModal';

const AuthenticatedHost: React.FC<{
  appVersion: string;
  alwaysOnTop: boolean;
  onToggleAlwaysOnTop: (v: boolean) => void;
  closeToTray: boolean;
  onToggleCloseToTray: (v: boolean) => void;
  onUpdateFound: (u: GitHubReleaseUpdate) => void;
  onSignedOut: () => void;
}> = ({
  appVersion,
  alwaysOnTop,
  onToggleAlwaysOnTop,
  closeToTray,
  onToggleCloseToTray,
  onUpdateFound,
  onSignedOut,
}) => {
  const { state, actions } = useSquadVault();

  const [showFamilySwitcher, setShowFamilySwitcher] = useState(false);
  const [showCreateFamily, setShowCreateFamily] = useState(false);
  const [showJoinFamily, setShowJoinFamily] = useState(false);
  const [showManageFamily, setShowManageFamily] = useState(false);
  const [showEditProfile, setShowEditProfile] = useState(false);
  const [settingsSection, setSettingsSection] = useState<SettingsSection | null>(null);
  const [showQuickChat, setShowQuickChat] = useState(false);
  const [showWrapped, setShowWrapped] = useState(false);

  const handleSignOut = async () => {
    const clients = getFirebaseClients();
    if (clients) {
      await signOut(clients.auth).catch(() => {});
    }
    onSignedOut();
  };

  return (
    <>
      <AppShell
        onOpenFamilySwitcher={() => setShowFamilySwitcher(true)}
        onOpenCreateFamily={() => setShowCreateFamily(true)}
        onOpenJoinFamily={() => setShowJoinFamily(true)}
        onOpenManageFamily={() => setShowManageFamily(true)}
        onOpenSettings={() => setSettingsSection('profile')}
        onOpenQuickChat={() => setShowQuickChat(true)}
      >
        {state.isLoading ? (
          <div className="flex h-full items-center justify-center">
            <Loader2 className="h-7 w-7 animate-spin" style={{ color: 'var(--sv-primary)' }} />
          </div>
        ) : (
          <div className="h-full anim-fade" key={state.activeTab}>
            {state.activeTab === 'ACCOUNTS' && (
              <AccountsScreen onCreateFamily={() => setShowCreateFamily(true)} />
            )}
            {state.activeTab === 'FEED' && (
              <FeedScreen onCreateFamily={() => setShowCreateFamily(true)} />
            )}
            {state.activeTab === 'AGENDA' && (
              <AgendaScreen onCreateFamily={() => setShowCreateFamily(true)} />
            )}
            {state.activeTab === 'CATALOG' && (
              <CatalogScreen onCreateFamily={() => setShowCreateFamily(true)} />
            )}
            {state.activeTab === 'WISHLISTS' && (
              <WishlistsScreen onCreateFamily={() => setShowCreateFamily(true)} />
            )}
            {state.activeTab === 'SETTLEMENT' && (
              <SettlementScreen
                onCreateFamily={() => setShowCreateFamily(true)}
                onOpenEditProfile={() => setShowEditProfile(true)}
              />
            )}
            {state.activeTab === 'RANKING' && (
              <RankingScreen
                onCreateFamily={() => setShowCreateFamily(true)}
                onOpenWrapped={() => setShowWrapped(true)}
              />
            )}
            {state.activeTab === 'CHAT' && (
              <ChatScreen
                onCreateFamily={() => setShowCreateFamily(true)}
                onOpenDiscordSettings={() => setSettingsSection('discord')}
              />
            )}
          </div>
        )}
      </AppShell>

      {showFamilySwitcher && (
        <FamilySwitcherDialog
          onCreateFamily={() => setShowCreateFamily(true)}
          onJoinFamily={() => setShowJoinFamily(true)}
          onManageFamily={() => setShowManageFamily(true)}
          onDismiss={() => setShowFamilySwitcher(false)}
        />
      )}

      {showCreateFamily && <CreateFamilyDialog onDismiss={() => setShowCreateFamily(false)} />}
      {showJoinFamily && <JoinFamilyDialog onDismiss={() => setShowJoinFamily(false)} />}
      {showManageFamily && state.activeFamily && (
        <FamilyAdminDialog family={state.activeFamily} onDismiss={() => setShowManageFamily(false)} />
      )}
      {showEditProfile && <ProfileEditDialog onDismiss={() => setShowEditProfile(false)} />}

      {settingsSection && (
        <SettingsDialog
          initialSection={settingsSection}
          appVersion={appVersion}
          alwaysOnTop={alwaysOnTop}
          onToggleAlwaysOnTop={onToggleAlwaysOnTop}
          closeToTray={closeToTray}
          onToggleCloseToTray={onToggleCloseToTray}
          onOpenManageFamily={() => setShowManageFamily(true)}
          onOpenWrapped={() => setShowWrapped(true)}
          onUpdateFound={onUpdateFound}
          onSignOut={handleSignOut}
          onAccountDeleted={handleSignOut}
          onDismiss={() => setSettingsSection(null)}
        />
      )}

      {showQuickChat && (
        <QuickChatBottomSheet
          onCreateFamily={() => setShowCreateFamily(true)}
          onOpenDiscordSettings={() => setSettingsSection('discord')}
          onExpandToFullChat={() => actions.selectTab('CHAT')}
          onDismiss={() => setShowQuickChat(false)}
        />
      )}

      {showWrapped && <WrappedStoryOverlay onDismiss={() => setShowWrapped(false)} />}
    </>
  );
};

export const App: React.FC = () => {
  const [themeId, setThemeId] = useState<AppThemePresetId>(() => preferencesStore.getThemePresetId());
  const [alwaysOnTop, setAlwaysOnTop] = useState(() => preferencesStore.getAlwaysOnTop());
  const [closeToTray, setCloseToTray] = useState(() => preferencesStore.getCloseToTray());
  const [appVersion, setAppVersion] = useState('1.0.0');
  const [configVersion, setConfigVersion] = useState(0);

  const [authReady, setAuthReady] = useState(false);
  const [currentUser, setCurrentUser] = useState<User | null>(null);
  const [availableUpdate, setAvailableUpdate] = useState<GitHubReleaseUpdate | null>(null);

  // Apply active theme CSS custom properties
  useEffect(() => {
    applyThemeCssVars(getThemePreset(themeId));
    preferencesStore.setThemePresetId(themeId);
  }, [themeId]);

  // Initialize native Windows window preferences, version, tray listeners & GitHub auto-update check
  useEffect(() => {
    tauriBridge.getAppVersion().then(setAppVersion).catch(() => {});
    tauriBridge.setAlwaysOnTop(alwaysOnTop).catch(() => {});
    tauriBridge.setCloseToTray(closeToTray).catch(() => {});

    const checkUpdate = () => {
      const repo = resolveAppConfig().githubRepo;
      tauriBridge
        .checkForGitHubUpdate(repo)
        .then((res) => {
          if (res.status === 'update_available' && res.update) {
            setAvailableUpdate(res.update);
          }
        })
        .catch(() => {});
    };

    checkUpdate();

    let unlistenUpdate: (() => void) | null = null;
    let unlistenPin: (() => void) | null = null;
    tauriBridge.onTrayCheckUpdates(checkUpdate).then((u) => {
      unlistenUpdate = u;
    });
    tauriBridge.onTrayPinChanged((pinned) => {
      setAlwaysOnTop(pinned);
      preferencesStore.setAlwaysOnTop(pinned);
    }).then((u) => {
      unlistenPin = u;
    });

    return () => {
      if (unlistenUpdate) unlistenUpdate();
      if (unlistenPin) unlistenPin();
    };
  }, []);

  // Firebase Auth state observer
  useEffect(() => {
    const clients = getFirebaseClients();
    if (!clients) {
      setCurrentUser(null);
      setAuthReady(true);
      return;
    }
    setAuthReady(false);
    const unsub = onAuthStateChanged(clients.auth, (user) => {
      setCurrentUser(user);
      setAuthReady(true);
    });
    return () => unsub();
  }, [configVersion]);

  const handleTogglePin = async (next?: boolean) => {
    const target = typeof next === 'boolean' ? next : !alwaysOnTop;
    setAlwaysOnTop(target);
    preferencesStore.setAlwaysOnTop(target);
    await tauriBridge.setAlwaysOnTop(target).catch(() => {});
  };

  const handleToggleCloseToTray = async (next: boolean) => {
    setCloseToTray(next);
    preferencesStore.setCloseToTray(next);
    await tauriBridge.setCloseToTray(next).catch(() => {});
  };

  return (
    <div
      className="flex h-full w-full flex-col overflow-hidden"
      style={{
        backgroundColor: 'var(--sv-bg)',
        color: 'var(--sv-on-bg)',
      }}
    >
      <TitleBar
        alwaysOnTop={alwaysOnTop}
        onTogglePin={() => handleTogglePin()}
        closeToTray={closeToTray}
        appVersion={appVersion}
      />

      {!authReady ? (
        <div className="flex flex-1 items-center justify-center">
          <Loader2 className="h-7 w-7 animate-spin" style={{ color: 'var(--sv-primary)' }} />
        </div>
      ) : currentUser ? (
        <SquadVaultProvider
          key={currentUser.uid}
          userId={currentUser.uid}
          themePresetId={themeId}
          onThemeChange={setThemeId}
        >
          <AuthenticatedHost
            appVersion={appVersion}
            alwaysOnTop={alwaysOnTop}
            onToggleAlwaysOnTop={handleTogglePin}
            closeToTray={closeToTray}
            onToggleCloseToTray={handleToggleCloseToTray}
            onUpdateFound={setAvailableUpdate}
            onSignedOut={() => setCurrentUser(null)}
          />
        </SquadVaultProvider>
      ) : (
        <OnboardingScreen
          startOnLoginPage={preferencesStore.getOnboardingCompleted()}
          onOnboardingCompleted={() => preferencesStore.setOnboardingCompleted(true)}
          onAuthSuccess={() => {
            const clients = getFirebaseClients();
            setCurrentUser(clients?.auth.currentUser ?? null);
          }}
          onConfigUpdated={() => setConfigVersion((v) => v + 1)}
        />
      )}

      {availableUpdate && (
        <UpdateAvailableModal
          update={availableUpdate}
          onDismiss={() => setAvailableUpdate(null)}
        />
      )}
    </div>
  );
};
