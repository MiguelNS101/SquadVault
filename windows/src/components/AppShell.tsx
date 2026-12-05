import React, { useEffect } from 'react';
import {
  Calendar,
  ChevronDown,
  Gamepad2,
  Gift,
  Key,
  MessageSquare,
  Newspaper,
  Plus,
  Radio,
  Settings,
  SlidersHorizontal,
  Trophy,
  UserPlus,
  Wallet,
} from 'lucide-react';
import {
  SQUAD_TABS,
  type SquadTab,
  firstName,
  getMemberSnapshot,
} from '../types/models';
import { hexToRgba } from '../theme/themes';
import { useSquadVault } from '../store/useSquadVault';
import { PlayerAvatar } from './Common';

const TAB_HEADER_META: Record<SquadTab, { title: string; subtitle: string }> = {
  ACCOUNTS: {
    title: 'Contas Compartilhadas',
    subtitle: 'Check-in em tempo real, fila FIFO, modo offline e códigos 2FA privados',
  },
  FEED: {
    title: 'Feed Social',
    subtitle: 'Postagens de texto, reviews de jogos, reações e comentários da família',
  },
  AGENDA: {
    title: 'Agenda & Reservas',
    subtitle: 'Sessões Co-op com RSVP e reservas de horários sem conflito',
  },
  CATALOG: {
    title: 'Catálogo de Jogos',
    subtitle: 'Biblioteca unificada do squad com Insights, Roleta e importação da Steam',
  },
  WISHLISTS: {
    title: 'Wishlists & Radar',
    subtitle: 'Votação de hype, alertas de preço alvo e promoções ao vivo na Steam BR',
  },
  SETTLEMENT: {
    title: 'Vaquinha & Rateio',
    subtitle: 'Acerto simplificado mensal, assinaturas compartilhadas e QR Code Pix EMV',
  },
  RANKING: {
    title: 'Ranking & Conquistas',
    subtitle: 'Placar do grupo, 8 badges automáticas e retrospectiva Wrapped',
  },
  CHAT: {
    title: 'Chat da Família',
    subtitle: 'Mensagens em tempo real, menções, spoilers, cards vivos e Webhook Discord',
  },
};

function TabIcon({ tab, className = 'h-[18px] w-[18px]' }: { tab: SquadTab; className?: string }) {
  switch (tab) {
    case 'ACCOUNTS':
      return <Key className={className} />;
    case 'FEED':
      return <Newspaper className={className} />;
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

  // Desktop keyboard shortcuts: Ctrl+1..7 to switch tabs
  useEffect(() => {
    const onKeyDown = (e: KeyboardEvent) => {
      if ((e.ctrlKey || e.metaKey) && !e.shiftKey && !e.altKey) {
        const idx = Number(e.key) - 1;
        if (idx >= 0 && idx < SQUAD_TABS.length) {
          e.preventDefault();
          actions.selectTab(SQUAD_TABS[idx].id);
        }
      }
    };
    window.addEventListener('keydown', onKeyDown);
    return () => window.removeEventListener('keydown', onKeyDown);
  }, [actions]);

  const activeFamily = state.activeFamily;
  const pillAccent = activeFamily?.accentColorHex || '#CBA6F7';
  const chatBadge = state.unreadChatCount + state.pendingTwoFactorCount;
  const headerMeta = TAB_HEADER_META[state.activeTab];
  const liveSessions = state.live.activeSessions.filter((s) => s.status === 'ACTIVE');

  return (
    <div className="relative flex min-h-0 flex-1 overflow-hidden" style={{ backgroundColor: 'var(--sv-bg)' }}>
      {/* Persistent Desktop Left Sidebar */}
      <aside
        className="flex w-[248px] shrink-0 flex-col p-3"
        style={{
          backgroundColor: 'var(--sv-surface)',
          borderRight: '1px solid var(--sv-card-border)',
        }}
      >
        {/* Active Family Switcher Card */}
        <button
          type="button"
          onClick={onOpenFamilySwitcher}
          className="flex w-full items-center justify-between gap-2 rounded-[14px] p-2.5 text-left transition-all hover:brightness-110"
          style={{
            backgroundColor: hexToRgba(pillAccent, 0.14),
            border: `1px solid ${hexToRgba(pillAccent, 0.4)}`,
          }}
        >
          <div className="flex min-w-0 items-center gap-2.5">
            <div className="relative shrink-0">
              <div
                className="flex h-9 w-9 items-center justify-center rounded-[11px] text-[18px]"
                style={{
                  backgroundColor: hexToRgba(pillAccent, 0.24),
                  border: `1px solid ${hexToRgba(pillAccent, 0.55)}`,
                }}
              >
                {activeFamily?.emoji || '🛡️'}
              </div>
              {(state.otherFamiliesAlertCount > 0 || state.pendingTwoFactorCount > 0) && (
                <span
                  className="absolute -top-0.5 -right-0.5 h-2.5 w-2.5 rounded-full"
                  style={{ backgroundColor: 'var(--sv-status-in-use)', border: '1.5px solid var(--sv-surface)' }}
                />
              )}
            </div>
            <div className="min-w-0">
              <div className="truncate text-[13.5px] font-bold leading-tight" style={{ color: 'var(--sv-on-surface)' }}>
                {activeFamily?.name || 'Criar ou entrar'}
              </div>
              <div className="font-mono-code mt-0.5 text-[10px]" style={{ color: 'var(--sv-on-surface-variant)' }}>
                {activeFamily
                  ? `${activeFamily.memberUids.length} membro(s) · ${state.families.length} grupo(s)`
                  : 'Nenhuma família ativa'}
              </div>
            </div>
          </div>
          <ChevronDown className="h-4 w-4 shrink-0" style={{ color: 'var(--sv-on-surface-variant)' }} />
        </button>

        {/* Quick Family Actions */}
        <div className="mt-2 grid grid-cols-3 gap-1.5">
          <button
            type="button"
            onClick={onOpenCreateFamily}
            className="flex items-center justify-center gap-1 rounded-[10px] py-1.5 text-[11px] font-semibold transition-opacity hover:opacity-90"
            style={{ backgroundColor: 'var(--sv-primary-container)', color: 'var(--sv-primary)' }}
          >
            <Plus className="h-3.5 w-3.5" />
            Criar
          </button>
          <button
            type="button"
            onClick={onOpenJoinFamily}
            className="flex items-center justify-center gap-1 rounded-[10px] py-1.5 text-[11px] font-semibold transition-opacity hover:opacity-90"
            style={{ backgroundColor: 'var(--sv-primary-container)', color: 'var(--sv-primary)' }}
          >
            <UserPlus className="h-3.5 w-3.5" />
            Convite
          </button>
          {activeFamily && (
            <button
              type="button"
              onClick={onOpenManageFamily}
              className="flex items-center justify-center gap-1 rounded-[10px] py-1.5 text-[11px] font-semibold transition-opacity hover:opacity-90"
              style={{ backgroundColor: 'var(--sv-primary-container)', color: 'var(--sv-primary)' }}
            >
              <SlidersHorizontal className="h-3.5 w-3.5" />
              Gerir
            </button>
          )}
        </div>

        <div className="my-3 h-px w-full" style={{ backgroundColor: 'var(--sv-card-border)' }} />

        {/* Navigation Links */}
        <div className="mb-1.5 px-2 font-mono-code text-[9.5px] font-bold tracking-wider" style={{ color: 'var(--sv-on-surface-variant)' }}>
          NAVEGAÇÃO
        </div>
        <nav className="flex flex-1 flex-col gap-1 overflow-y-auto">
          {SQUAD_TABS.map((tab, idx) => {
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
                onClick={() => actions.selectTab(tab.id)}
                className="group relative flex w-full items-center justify-between rounded-[12px] px-3 py-2.5 transition-all hover:bg-white/5"
                style={{
                  backgroundColor: selected ? 'var(--sv-primary-container)' : undefined,
                  color: selected ? 'var(--sv-on-surface)' : 'var(--sv-on-surface-variant)',
                }}
              >
                {selected && (
                  <span
                    className="absolute left-0 top-2 bottom-2 w-[3px] rounded-r-full"
                    style={{ backgroundColor: 'var(--sv-primary)' }}
                  />
                )}
                <div className="flex items-center gap-2.5">
                  <span style={{ color: selected ? 'var(--sv-primary)' : 'var(--sv-on-surface-variant)' }}>
                    <TabIcon tab={tab.id} />
                  </span>
                  <span className={`text-[13px] ${selected ? 'font-bold' : 'font-medium'}`}>
                    {tab.title}
                  </span>
                </div>
                <div className="flex items-center gap-1.5">
                  {badge > 0 ? (
                    <span
                      className="font-mono-code rounded-full px-1.5 py-0.5 text-[10px] font-bold"
                      style={{ backgroundColor: 'var(--sv-primary)', color: 'var(--sv-on-primary)' }}
                    >
                      {badge > 99 ? '99+' : badge}
                    </span>
                  ) : (
                    <span
                      className="font-mono-code text-[9.5px] opacity-0 transition-opacity group-hover:opacity-55"
                      style={{ color: 'var(--sv-on-surface-variant)' }}
                    >
                      ^{idx + 1}
                    </span>
                  )}
                </div>
              </button>
            );
          })}
        </nav>

        {/* Live Playing Now Mini-Widget in Sidebar */}
        {activeFamily && liveSessions.length > 0 && (
          <button
            type="button"
            onClick={() => actions.selectTab('ACCOUNTS')}
            className="mt-2 flex flex-col gap-1.5 rounded-[12px] p-2.5 text-left transition-colors hover:brightness-110"
            style={{
              backgroundColor: 'var(--sv-bg)',
              border: '1px solid var(--sv-card-border)',
            }}
          >
            <div className="flex items-center justify-between">
              <span className="inline-flex items-center gap-1.5 font-mono-code text-[10px] font-bold" style={{ color: 'var(--sv-status-available)' }}>
                <Radio className="h-3 w-3 animate-pulse" />
                JOGANDO AGORA
              </span>
              <span className="font-mono-code text-[10px]" style={{ color: 'var(--sv-on-surface-variant)' }}>
                {liveSessions.length}
              </span>
            </div>
            <div className="flex flex-col gap-1">
              {liveSessions.slice(0, 3).map((s) => {
                const member = getMemberSnapshot(activeFamily, s.userId);
                const acc = state.live.accounts.find((a) => a.id === s.accountId);
                return (
                  <div key={s.id} className="flex items-center gap-1.5 text-[11px]">
                    <PlayerAvatar name={member.name} colorHex={member.avatarColorHex} size={18} />
                    <span className="truncate font-semibold">{firstName(member.name)}</span>
                    <span className="truncate opacity-65">· {s.gameTitle || acc?.name || 'Jogando'}</span>
                  </div>
                );
              })}
            </div>
          </button>
        )}

        <div className="my-2.5 h-px w-full" style={{ backgroundColor: 'var(--sv-card-border)' }} />

        {/* User Profile & Settings Footer */}
        <button
          type="button"
          onClick={onOpenSettings}
          className="flex w-full items-center justify-between gap-2 rounded-[12px] p-2 text-left transition-colors hover:brightness-110"
          style={{ backgroundColor: 'var(--sv-bg)', border: '1px solid var(--sv-card-border)' }}
        >
          <div className="flex min-w-0 items-center gap-2.5">
            <PlayerAvatar
              name={state.userProfile?.name || 'Jogador'}
              colorHex={state.userProfile?.avatarColorHex || '#CBA6F7'}
              size={32}
              showOnlineDot
            />
            <div className="min-w-0">
              <div className="truncate text-[12.5px] font-bold" style={{ color: 'var(--sv-on-surface)' }}>
                {state.userProfile?.name || 'Meu Perfil'}
              </div>
              <div className="font-mono-code truncate text-[10px]" style={{ color: 'var(--sv-on-surface-variant)' }}>
                {state.userProfile?.handle || 'Configurações'}
              </div>
            </div>
          </div>
          <Settings className="h-4 w-4 shrink-0" style={{ color: 'var(--sv-primary)' }} />
        </button>
      </aside>

      {/* Main Content Column */}
      <div className="flex min-h-0 min-w-0 flex-1 flex-col">
        {/* Desktop Top Section Header */}
        <header
          className="flex h-14 shrink-0 items-center justify-between gap-4 px-6"
          style={{
            backgroundColor: 'var(--sv-bg)',
            borderBottom: '1px solid color-mix(in srgb, var(--sv-card-border) 65%, transparent)',
          }}
        >
          <div className="min-w-0">
            <div className="flex items-center gap-2.5">
              <h1 className="font-display truncate text-[18px] font-bold tracking-tight" style={{ color: 'var(--sv-on-bg)' }}>
                {headerMeta.title}
              </h1>
              {activeFamily && (
                <span
                  className="hidden md:inline-flex items-center gap-1 rounded-full px-2.5 py-0.5 font-mono-code text-[10.5px] font-semibold"
                  style={{
                    backgroundColor: hexToRgba(pillAccent, 0.16),
                    color: pillAccent,
                  }}
                >
                  {activeFamily.emoji} {activeFamily.name}
                </span>
              )}
            </div>
            <p className="truncate text-[11.5px]" style={{ color: 'var(--sv-on-surface-variant)' }}>
              {headerMeta.subtitle}
            </p>
          </div>

          <div className="flex shrink-0 items-center gap-2">
            {state.activeTab !== 'CHAT' && (
              <button
                type="button"
                onClick={onOpenQuickChat}
                className="relative inline-flex h-9 items-center gap-2 rounded-[11px] px-3 text-[12px] font-semibold transition-colors hover:brightness-110"
                style={{
                  backgroundColor: 'var(--sv-surface)',
                  border: '1px solid var(--sv-card-border)',
                  color: 'var(--sv-on-surface)',
                }}
              >
                <MessageSquare className="h-4 w-4" style={{ color: 'var(--sv-primary)' }} />
                <span>Chat Rápido</span>
                {chatBadge > 0 && (
                  <span
                    className="font-mono-code rounded-full px-1.5 py-0.5 text-[10px] font-bold leading-none"
                    style={{ backgroundColor: 'var(--sv-status-urgent)', color: 'var(--sv-on-error)' }}
                  >
                    {chatBadge > 9 ? '9+' : chatBadge}
                  </span>
                )}
              </button>
            )}

            <button
              type="button"
              onClick={onOpenSettings}
              title="Configurações"
              className="flex h-9 w-9 items-center justify-center rounded-[11px] transition-colors hover:brightness-110"
              style={{
                backgroundColor: 'var(--sv-surface)',
                border: '1px solid var(--sv-card-border)',
                color: 'var(--sv-on-surface-variant)',
              }}
            >
              <Settings className="h-4 w-4" />
            </button>
          </div>
        </header>

        {/* Scrollable Workspace Content */}
        <main
          className={`relative min-h-0 flex-1 ${
            state.activeTab === 'CHAT' ? 'flex flex-col overflow-hidden' : 'overflow-y-auto'
          }`}
        >
          <div className={state.activeTab === 'CHAT' ? 'flex h-full min-h-0 w-full flex-col' : 'mx-auto w-full max-w-[1440px]'}>
            {children}
          </div>
        </main>
      </div>

      {/* Desktop Floating Toast Notification (Bottom-Right) */}
      {state.snackbar && (
        <div className="pointer-events-none fixed right-5 bottom-5 z-50 anim-modal">
          <div
            onClick={actions.clearToast}
            className="pointer-events-auto flex max-w-[380px] cursor-pointer items-center gap-2.5 rounded-[13px] px-4 py-3 text-[12.5px] font-medium shadow-2xl"
            style={{
              backgroundColor: 'var(--sv-surface-elevated)',
              border: '1px solid var(--sv-card-border)',
              borderLeft: '3px solid var(--sv-primary)',
              color: 'var(--sv-on-surface)',
            }}
          >
            <span>{state.snackbar}</span>
          </div>
        </div>
      )}
    </div>
  );
};
