import React, { useState } from 'react';
import {
  Calendar,
  ChevronDown,
  Gamepad2,
  Gift,
  Key,
  Menu,
  MessageSquare,
  Plus,
  Settings,
  SlidersHorizontal,
  Trophy,
  UserPlus,
  Wallet,
  X,
} from 'lucide-react';
import { SQUAD_TABS, type SquadTab } from '../types/models';
import { hexToRgba } from '../theme/themes';
import { useSquadVault } from '../store/useSquadVault';

function TabIcon({ tab, className = 'h-4 w-4' }: { tab: SquadTab; className?: string }) {
  switch (tab) {
    case 'ACCOUNTS':
      return <Key className={className} />;
    case 'AGENDA':
      return <Calendar className={className} />;
    case 'CATALOG':
      return <Gamepad2 className={className} />;
    case 'WISHLISTS':
      return <Gift className={className} />;
    case 'SETTLEMENT':
      return <Wallet className={className} />;
    case 'RANKING':
      return <Trophy className={className} />;
    case 'CHAT':
      return <MessageSquare className={className} />;
  }
}

interface AppShellProps {
  onOpenFamilySwitcher: () => void;
  onOpenCreateFamily: () => void;
  onOpenJoinFamily: () => void;
  onOpenManageFamily: () => void;
  onOpenSettings: () => void;
  onOpenQuickChat: () => void;
  children: React.ReactNode;
}

export const AppShell: React.FC<AppShellProps> = ({
  onOpenFamilySwitcher,
  onOpenCreateFamily,
  onOpenJoinFamily,
  onOpenManageFamily,
  onOpenSettings,
  onOpenQuickChat,
  children,
}) => {
  const { state, actions } = useSquadVault();
  const [drawerOpen, setDrawerOpen] = useState(false);

  const activeFamily = state.activeFamily;
  const activeTabMeta = SQUAD_TABS.find((t) => t.id === state.activeTab) ?? SQUAD_TABS[0];
  const pillAccent = activeFamily?.accentColorHex || '#CBA6F7';
  const chatBadge = state.unreadChatCount + state.pendingTwoFactorCount;

  return (
    <div className="relative flex min-h-0 flex-1 flex-col overflow-hidden" style={{ backgroundColor: 'var(--sv-bg)' }}>
      {/* Top Bar matching Android AppShell.kt */}
      <header
        className="flex shrink-0 items-center justify-between px-2 py-1.5"
        style={{
          backgroundColor: 'var(--sv-bg)',
          borderBottom: '1px solid color-mix(in srgb, var(--sv-card-border) 65%, transparent)',
        }}
      >
        <div className="flex min-w-0 flex-1 items-center gap-1">
          <button
            type="button"
            onClick={() => setDrawerOpen(true)}
            aria-label="Abrir menu lateral"
            className="flex h-9 w-9 shrink-0 items-center justify-center rounded-xl transition-colors hover:bg-white/10"
            style={{ color: 'var(--sv-on-bg)' }}
          >
            <Menu className="h-5 w-5" />
          </button>

          <button
            type="button"
            onClick={onOpenFamilySwitcher}
            className="flex min-w-0 items-center gap-2 rounded-[14px] px-1.5 py-1 transition-colors hover:bg-white/5"
          >
            <div className="relative shrink-0">
              <div
                className="flex h-8 w-8 items-center justify-center rounded-full text-[15px]"
                style={{
                  backgroundColor: hexToRgba(pillAccent, 0.22),
                  border: `1.2px solid ${hexToRgba(pillAccent, 0.65)}`,
                }}
              >
                {activeFamily?.emoji || '🎮'}
              </div>
              {(state.otherFamiliesAlertCount > 0 || state.pendingTwoFactorCount > 0) && (
                <span
                  className="absolute -top-0.5 -right-0.5 h-2.5 w-2.5 rounded-full"
                  style={{ backgroundColor: 'var(--sv-status-in-use)', border: '1.5px solid var(--sv-bg)' }}
                />
              )}
            </div>
            <div className="min-w-0 text-left">
              <div className="flex items-center gap-0.5">
                <span className="truncate text-[13px] font-bold leading-tight" style={{ color: 'var(--sv-on-bg)' }}>
                  {activeFamily?.name || 'Sem Família'}
                </span>
                <ChevronDown className="h-3.5 w-3.5 shrink-0" style={{ color: 'var(--sv-on-surface-variant)' }} />
              </div>
              <div
                className="font-mono-code truncate text-[10px]"
                style={{ color: 'var(--sv-on-surface-variant)' }}
              >
                {activeTabMeta.title}
              </div>
            </div>
          </button>
        </div>

        {/* Right: Quick Chat Button with badge */}
        <button
          type="button"
          onClick={onOpenQuickChat}
          title="Abrir Chat Rápido"
          className="relative flex h-9 w-9 shrink-0 items-center justify-center rounded-xl transition-colors hover:bg-white/10"
          style={{
            color: state.activeTab === 'CHAT' ? 'var(--sv-primary)' : 'var(--sv-on-bg)',
          }}
        >
          <MessageSquare className="h-5 w-5" />
          {chatBadge > 0 && (
            <span
              className="font-mono-code absolute top-1 right-0.5 flex min-w-[16px] items-center justify-center rounded-full px-1 py-0.5 text-[9px] font-bold leading-none"
              style={{ backgroundColor: 'var(--sv-status-urgent)', color: 'var(--sv-on-error)' }}
            >
              {chatBadge > 9 ? '9+' : chatBadge}
            </span>
          )}
        </button>
      </header>

      {/* Main Content Area */}
      <main className="relative min-h-0 flex-1 overflow-y-auto">{children}</main>

      {/* Snackbar Toast */}
      {state.snackbar && (
        <div className="pointer-events-none absolute right-3 bottom-3 left-3 z-40 flex justify-center anim-sheet">
          <div
            onClick={actions.clearToast}
            className="pointer-events-auto flex max-w-full cursor-pointer items-center gap-2 rounded-[12px] px-3.5 py-2.5 text-[12px] font-medium shadow-xl"
            style={{
              backgroundColor: 'var(--sv-surface-elevated)',
              border: '1px solid var(--sv-card-border)',
              color: 'var(--sv-on-surface)',
            }}
          >
            <span className="line-clamp-2">{state.snackbar}</span>
          </div>
        </div>
      )}

      {/* Slide-over Modal Navigation Drawer (matching Android ModalDrawerSheet) */}
      {drawerOpen && (
        <div
          className="fixed inset-0 z-50 flex anim-fade"
          style={{ backgroundColor: 'rgba(0,0,0,0.62)' }}
          onClick={(e) => {
            if (e.target === e.currentTarget) setDrawerOpen(false);
          }}
        >
          <aside
            className="anim-drawer flex h-full w-[276px] max-w-[82%] flex-col p-3 shadow-2xl"
            style={{
              backgroundColor: 'var(--sv-surface)',
              borderRight: '1px solid var(--sv-card-border)',
            }}
          >
            {/* Brand Header */}
            <div className="flex items-center justify-between px-1 py-1">
              <div className="flex items-center gap-2">
                <img
                  src="/assets/img_squadvault_icon.png"
                  alt="SquadVault"
                  className="h-7 w-7 rounded-[7px] object-cover"
                />
                <span className="font-display text-[17px] font-bold" style={{ color: 'var(--sv-on-surface)' }}>
                  SquadVault
                </span>
              </div>
              <button
                type="button"
                onClick={() => setDrawerOpen(false)}
                className="flex h-8 w-8 items-center justify-center rounded-lg hover:bg-white/10"
                style={{ color: 'var(--sv-on-surface-variant)' }}
              >
                <X className="h-4 w-4" />
              </button>
            </div>

            {/* Active Family Card */}
            <button
              type="button"
              onClick={() => {
                setDrawerOpen(false);
                onOpenFamilySwitcher();
              }}
              className="mt-2 flex w-full items-center justify-between rounded-[12px] p-2.5 text-left transition-opacity hover:opacity-90"
              style={{
                backgroundColor: 'var(--sv-subtle-surface)',
                border: '1px solid var(--sv-card-border)',
              }}
            >
              <div className="flex min-w-0 items-center gap-2">
                <span className="text-[16px]">{activeFamily?.emoji || '🛡️'}</span>
                <div className="min-w-0">
                  <div className="truncate text-[13px] font-semibold" style={{ color: 'var(--sv-on-surface)' }}>
                    {activeFamily?.name || 'Criar ou entrar'}
                  </div>
                  <div className="font-mono-code text-[10px]" style={{ color: 'var(--sv-on-surface-variant)' }}>
                    {activeFamily ? `${activeFamily.memberUids.length} membro(s)` : 'Nenhuma família ativa'}
                  </div>
                </div>
              </div>
              <ChevronDown className="h-4 w-4 shrink-0" style={{ color: 'var(--sv-on-surface-variant)' }} />
            </button>

            {/* Quick Family Action Chips */}
            <div className="mt-2 grid grid-cols-3 gap-1.5">
              <button
                type="button"
                onClick={() => {
                  setDrawerOpen(false);
                  onOpenCreateFamily();
                }}
                className="flex items-center justify-center gap-1 rounded-[10px] py-1.5 text-[11px] font-semibold"
                style={{ backgroundColor: 'var(--sv-primary-container)', color: 'var(--sv-primary)' }}
              >
                <Plus className="h-3.5 w-3.5" />
                Criar
              </button>
              <button
                type="button"
                onClick={() => {
                  setDrawerOpen(false);
                  onOpenJoinFamily();
                }}
                className="flex items-center justify-center gap-1 rounded-[10px] py-1.5 text-[11px] font-semibold"
                style={{ backgroundColor: 'var(--sv-primary-container)', color: 'var(--sv-primary)' }}
              >
                <UserPlus className="h-3.5 w-3.5" />
                Convite
              </button>
              {activeFamily && (
                <button
                  type="button"
                  onClick={() => {
                    setDrawerOpen(false);
                    onOpenManageFamily();
                  }}
                  className="flex items-center justify-center gap-1 rounded-[10px] py-1.5 text-[11px] font-semibold"
                  style={{ backgroundColor: 'var(--sv-primary-container)', color: 'var(--sv-primary)' }}
                >
                  <SlidersHorizontal className="h-3.5 w-3.5" />
                  Gerir
                </button>
              )}
            </div>

            <div className="my-2.5 h-px w-full" style={{ backgroundColor: 'var(--sv-card-border)' }} />

            {/* 7 Navigation Tabs */}
            <nav className="flex flex-1 flex-col gap-1 overflow-y-auto">
              {SQUAD_TABS.map((tab) => {
                const selected = state.activeTab === tab.id;
                const badge =
                  tab.id === 'ACCOUNTS'
                    ? state.pendingTwoFactorCount + state.myActiveOffersCount
                    : tab.id === 'CHAT'
                      ? state.unreadChatCount
                      : 0;

                return (
                  <button
                    key={tab.id}
                    type="button"
                    onClick={() => {
                      actions.selectTab(tab.id);
                      setDrawerOpen(false);
                    }}
                    className="flex w-full items-center justify-between rounded-[12px] px-3 py-2.5 transition-colors hover:brightness-110"
                    style={{
                      backgroundColor: selected ? 'var(--sv-primary-container)' : 'transparent',
                      color: selected ? 'var(--sv-on-surface)' : 'var(--sv-on-surface-variant)',
                    }}
                  >
                    <div className="flex items-center gap-3">
                      <span style={{ color: selected ? 'var(--sv-primary)' : 'var(--sv-on-surface-variant)' }}>
                        <TabIcon tab={tab.id} className="h-[18px] w-[18px]" />
                      </span>
                      <span className={`text-[13px] ${selected ? 'font-bold' : 'font-medium'}`}>
                        {tab.title}
                      </span>
                    </div>
                    {badge > 0 && (
                      <span
                        className="font-mono-code rounded-full px-1.5 py-0.5 text-[10px] font-bold"
                        style={{ backgroundColor: 'var(--sv-primary)', color: 'var(--sv-on-primary)' }}
                      >
                        {badge > 99 ? '99+' : badge}
                      </span>
                    )}
                  </button>
                );
              })}
            </nav>

            <div className="my-2 h-px w-full" style={{ backgroundColor: 'var(--sv-card-border)' }} />

            {/* Footer: Settings */}
            <button
              type="button"
              onClick={() => {
                setDrawerOpen(false);
                onOpenSettings();
              }}
              className="flex w-full items-center gap-3 rounded-[12px] px-3 py-2.5 text-left transition-opacity hover:opacity-90"
              style={{ backgroundColor: 'var(--sv-subtle-surface)' }}
            >
              <Settings className="h-5 w-5 shrink-0" style={{ color: 'var(--sv-primary)' }} />
              <div className="min-w-0">
                <div className="text-[13px] font-semibold" style={{ color: 'var(--sv-on-surface)' }}>
                  Configurações
                </div>
                <div className="font-mono-code text-[10px]" style={{ color: 'var(--sv-on-surface-variant)' }}>
                  6 Temas · Pix · Discord · Updates
                </div>
              </div>
            </button>
          </aside>
        </div>
      )}
    </div>
  );
};
