import React, { useState } from 'react';
import {
  Bell,
  Check,
  ChevronRight,
  LogOut,
  Palette,
  Send,
  Settings,
  Shield,
  SlidersHorizontal,
  Sparkles,
  Trash2,
  User,
} from 'lucide-react';
import { APP_THEME_PRESETS } from '../theme/themes';
import { tauriBridge, type GitHubReleaseUpdate } from '../services/tauriBridge';
import { useSquadVault } from '../store/useSquadVault';
import {
  AVATAR_COLORS,
  DISCORD_TRIGGERS,
  parseDiscordConfig,
} from '../types/models';
import {
  FormInput,
  PlayerAvatar,
  SquadBottomSheet,
  SwitchControl,
} from '../components/Common';
import { AppUpdateSettingsCard } from './UpdateModal';

export type SettingsSection = 'profile' | 'appearance' | 'alerts' | 'discord' | 'account';

export const ProfileEditDialog: React.FC<{ onDismiss: () => void }> = ({ onDismiss }) => {
  const { state, actions } = useSquadVault();
  const p = state.userProfile;
  const [name, setName] = useState(p?.name ?? '');
  const [handle, setHandle] = useState(p?.handle ?? '@player');
  const [color, setColor] = useState(p?.avatarColorHex ?? AVATAR_COLORS[0]);
  const [pixKey, setPixKey] = useState(p?.pixKey ?? '');
  const [pixCity, setPixCity] = useState(p?.pixCity ?? 'SAO PAULO');
  const [steamId, setSteamId] = useState(p?.steamId ?? '');
  const [saving, setSaving] = useState(false);

  return (
    <SquadBottomSheet
      size="md"
      title="Editar Perfil, Pix & Steam"
      subtitle="Sincronizado em todas as suas famílias"
      icon={User}
      onDismiss={onDismiss}
      footer={
        <>
          <button type="button" onClick={onDismiss} className="px-3 py-2 text-[12.5px]" style={{ color: 'var(--sv-on-surface-variant)' }}>
            Cancelar
          </button>
          <button
            type="button"
            disabled={saving}
            onClick={async () => {
              setSaving(true);
              try {
                await actions.updateProfile(name, handle, color, pixKey, pixCity, steamId);
                onDismiss();
              } finally {
                setSaving(false);
              }
            }}
            className="rounded-[12px] px-4 py-2 text-[12.5px] font-bold disabled:opacity-50"
            style={{ backgroundColor: 'var(--sv-primary)', color: 'var(--sv-on-primary)' }}
          >
            Salvar Perfil
          </button>
        </>
      }
    >
      <div className="flex flex-col gap-3.5">
        <div className="flex items-center gap-3.5 rounded-[14px] p-3" style={{ backgroundColor: 'var(--sv-bg)', border: '1px solid var(--sv-card-border)' }}>
          <PlayerAvatar name={name || 'J'} colorHex={color} size={50} showOnlineDot />
          <div className="flex flex-wrap gap-2">
            {AVATAR_COLORS.map((c) => (
              <button
                key={c}
                type="button"
                onClick={() => setColor(c)}
                className="flex h-7 w-7 items-center justify-center rounded-full transition-transform hover:scale-110"
                style={{
                  backgroundColor: c,
                  outline: color === c ? '2px solid white' : 'none',
                  outlineOffset: 2,
                }}
              >
                {color === c && <Check className="h-3.5 w-3.5 text-black" />}
              </button>
            ))}
          </div>
        </div>
        <div className="grid grid-cols-1 gap-3 sm:grid-cols-2">
          <FormInput label="Nome de exibição" value={name} onChange={setName} maxLength={60} />
          <FormInput label="@Handle" value={handle} onChange={setHandle} maxLength={40} />
        </div>
        <FormInput label="Chave Pix (CPF, e-mail, telefone ou aleatória)" value={pixKey} onChange={setPixKey} maxLength={140} />
        <div className="grid grid-cols-1 gap-3 sm:grid-cols-2">
          <FormInput label="Cidade Pix (EMV)" value={pixCity} onChange={setPixCity} placeholder="SAO PAULO" maxLength={40} />
          <FormInput label="SteamID64 (17 dígitos)" value={steamId} onChange={(v) => setSteamId(v.replace(/\D/g, '').slice(0, 17))} placeholder="76561198000000000" />
        </div>
      </div>
    </SquadBottomSheet>
  );
};

const SETTINGS_NAV: Array<{ id: SettingsSection; label: string; icon: typeof User }> = [
  { id: 'profile', label: 'Perfil & Pix', icon: User },
  { id: 'appearance', label: 'Aparência (6 Temas)', icon: Palette },
  { id: 'alerts', label: 'Janela & Alertas', icon: Bell },
  { id: 'discord', label: 'Webhook Discord', icon: Send },
  { id: 'account', label: 'Atualizações & Conta', icon: Shield },
];

export const SettingsDialog: React.FC<{
  initialSection?: SettingsSection;
  appVersion: string;
  alwaysOnTop: boolean;
  onToggleAlwaysOnTop: (v: boolean) => void;
  closeToTray: boolean;
  onToggleCloseToTray: (v: boolean) => void;
  onOpenManageFamily: () => void;
  onOpenWrapped: () => void;
  onUpdateFound: (u: GitHubReleaseUpdate) => void;
  onSignOut: () => void;
  onAccountDeleted: () => void;
  onDismiss: () => void;
}> = ({
  initialSection = 'profile',
  appVersion,
  alwaysOnTop,
  onToggleAlwaysOnTop,
  closeToTray,
  onToggleCloseToTray,
  onOpenManageFamily,
  onOpenWrapped,
  onUpdateFound,
  onSignOut,
  onAccountDeleted,
  onDismiss,
}) => {
  const { state, actions } = useSquadVault();
  const [section, setSection] = useState<SettingsSection>(initialSection);

  const p = state.userProfile;
  const [name, setName] = useState(p?.name ?? '');
  const [handle, setHandle] = useState(p?.handle ?? '@player');
  const [color, setColor] = useState(p?.avatarColorHex ?? AVATAR_COLORS[0]);
  const [pixKey, setPixKey] = useState(p?.pixKey ?? '');
  const [pixCity, setPixCity] = useState(p?.pixCity ?? 'SAO PAULO');
  const [steamId, setSteamId] = useState(p?.steamId ?? '');
  const [confirmDelete, setConfirmDelete] = useState(false);

  const [discordCfg, setDiscordCfg] = useState(() => parseDiscordConfig(state.activeFamily?.discordConfig));

  return (
    <SquadBottomSheet
      size="lg"
      fullHeight
      title="Configurações do SquadVault"
      subtitle="Perfil, temas visuais, notificações Windows, Webhook Discord e atualizações"
      icon={Settings}
      onDismiss={onDismiss}
    >
      <div className="flex h-full flex-col gap-5 md:flex-row">
        {/* Left Vertical Navigation */}
        <nav className="flex shrink-0 flex-row gap-1 overflow-x-auto pb-1 md:w-[196px] md:flex-col md:overflow-visible md:pb-0">
          {SETTINGS_NAV.map((item) => {
            const Icon = item.icon;
            const active = section === item.id;
            return (
              <button
                key={item.id}
                type="button"
                onClick={() => setSection(item.id)}
                className="flex shrink-0 items-center gap-2.5 rounded-[11px] px-3 py-2.5 text-left text-[12.5px] font-semibold transition-all hover:bg-white/5"
                style={{
                  backgroundColor: active ? 'var(--sv-primary-container)' : 'transparent',
                  border: active
                    ? '1px solid color-mix(in srgb, var(--sv-primary) 45%, transparent)'
                    : '1px solid transparent',
                  color: active ? 'var(--sv-primary)' : 'var(--sv-on-surface-variant)',
                }}
              >
                <Icon className="h-4 w-4 shrink-0" />
                <span className="truncate">{item.label}</span>
              </button>
            );
          })}
        </nav>

        {/* Divider on Desktop */}
        <div className="hidden w-px self-stretch md:block" style={{ backgroundColor: 'var(--sv-card-border)' }} />

        {/* Right Detail Pane */}
        <div className="min-w-0 flex-1 overflow-y-auto pr-1">
          {/* SECTION 1: PROFILE & PIX */}
          {section === 'profile' && (
            <div className="flex flex-col gap-4">
              <div className="flex items-center justify-between gap-2">
                <div>
                  <h4 className="font-display text-[15.5px] font-bold">Perfil, Chave Pix & Steam</h4>
                  <p className="text-[12px]" style={{ color: 'var(--sv-on-surface-variant)' }}>
                    Essas informações aparecem nos acertos, ranking e sincronização Steam
                  </p>
                </div>
                <button
                  type="button"
                  onClick={() => {
                    onDismiss();
                    onOpenWrapped();
                  }}
                  className="inline-flex shrink-0 items-center gap-1.5 rounded-[10px] px-3 py-1.5 text-[12px] font-bold"
                  style={{ backgroundColor: 'var(--sv-primary-container)', color: 'var(--sv-primary)' }}
                >
                  <Sparkles className="h-3.5 w-3.5" />
                  Abrir Wrapped
                </button>
              </div>

              <div
                className="flex items-center gap-3.5 rounded-[14px] p-3.5"
                style={{ backgroundColor: 'var(--sv-bg)', border: '1px solid var(--sv-card-border)' }}
              >
                <PlayerAvatar name={name || 'J'} colorHex={color} size={52} showOnlineDot />
                <div className="flex flex-col gap-1.5">
                  <div className="text-[11.5px] font-semibold" style={{ color: 'var(--sv-on-surface-variant)' }}>
                    Cor do seu avatar no SquadVault
                  </div>
                  <div className="flex flex-wrap gap-2">
                    {AVATAR_COLORS.map((c) => (
                      <button
                        key={c}
                        type="button"
                        onClick={() => setColor(c)}
                        className="flex h-7 w-7 items-center justify-center rounded-full transition-transform hover:scale-110"
                        style={{ backgroundColor: c, outline: color === c ? '2px solid white' : 'none', outlineOffset: 2 }}
                      >
                        {color === c && <Check className="h-3.5 w-3.5 text-black" />}
                      </button>
                    ))}
                  </div>
                </div>
              </div>

              <div className="grid grid-cols-1 gap-3 sm:grid-cols-2">
                <FormInput label="Nome de exibição" value={name} onChange={setName} maxLength={60} />
                <FormInput label="@Handle" value={handle} onChange={setHandle} maxLength={40} />
              </div>
              <FormInput
                label="Chave Pix (CPF, e-mail, celular ou chave aleatória)"
                value={pixKey}
                onChange={setPixKey}
                placeholder="Ex: voce@email.com"
                maxLength={140}
              />
              <div className="grid grid-cols-1 gap-3 sm:grid-cols-2">
                <FormInput label="Cidade Pix (EMV)" value={pixCity} onChange={setPixCity} maxLength={40} />
                <FormInput
                  label="SteamID64 (17 dígitos)"
                  value={steamId}
                  onChange={(v) => setSteamId(v.replace(/\D/g, '').slice(0, 17))}
                  placeholder="76561198000000000"
                />
              </div>

              <div className="flex justify-end pt-1">
                <button
                  type="button"
                  onClick={() => actions.updateProfile(name, handle, color, pixKey, pixCity, steamId)}
                  className="h-10 rounded-[12px] px-5 text-[12.5px] font-bold transition-opacity hover:opacity-90"
                  style={{ backgroundColor: 'var(--sv-primary)', color: 'var(--sv-on-primary)' }}
                >
                  Salvar Perfil, Pix & Steam
                </button>
              </div>
            </div>
          )}

          {/* SECTION 2: APPEARANCE (6 THEMES IN 3-COLUMN GRID) */}
          {section === 'appearance' && (
            <div className="flex flex-col gap-3.5">
              <div>
                <h4 className="font-display text-[15.5px] font-bold">Tema & Aparência</h4>
                <p className="text-[12px]" style={{ color: 'var(--sv-on-surface-variant)' }}>
                  Escolha entre os 6 temas oficiais do SquadVault (salvos localmente no PC)
                </p>
              </div>

              <div className="grid grid-cols-2 gap-3 sm:grid-cols-3">
                {APP_THEME_PRESETS.map((preset) => {
                  const selected = state.themePresetId === preset.id;
                  return (
                    <button
                      key={preset.id}
                      type="button"
                      onClick={() => actions.selectTheme(preset.id)}
                      className="flex flex-col gap-2.5 rounded-[15px] p-3 text-left transition-all hover:brightness-110"
                      style={{
                        backgroundColor: selected ? 'var(--sv-primary-container)' : 'var(--sv-bg)',
                        border: `${selected ? '1.5px' : '1px'} solid ${selected ? 'var(--sv-primary)' : 'var(--sv-card-border)'}`,
                      }}
                    >
                      <div
                        className="flex h-12 w-full flex-col justify-between rounded-[10px] p-2"
                        style={{ backgroundColor: preset.bgHex, border: '1px solid rgba(128,128,128,0.25)' }}
                      >
                        <div className="flex items-center justify-between">
                          <div className="h-2 w-10 rounded-full" style={{ backgroundColor: preset.accentHex }} />
                          <div className="flex gap-1">
                            <span className="h-2.5 w-2.5 rounded-full opacity-55" style={{ backgroundColor: preset.accentHex }} />
                            <span className="h-2.5 w-2.5 rounded-full" style={{ backgroundColor: preset.accentHex }} />
                          </div>
                        </div>
                        <div className="h-3.5 w-full rounded-md" style={{ backgroundColor: preset.surfaceHex }} />
                      </div>
                      <div className="flex items-center justify-between gap-1">
                        <div className="min-w-0">
                          <div className="truncate text-[12.5px] font-bold">{preset.displayName}</div>
                          <div className="truncate text-[10px]" style={{ color: 'var(--sv-on-surface-variant)' }}>
                            {preset.subtitle}
                          </div>
                        </div>
                        {selected && (
                          <span
                            className="flex h-5 w-5 shrink-0 items-center justify-center rounded-full"
                            style={{ backgroundColor: 'var(--sv-primary)', color: 'var(--sv-on-primary)' }}
                          >
                            <Check className="h-3 w-3" />
                          </span>
                        )}
                      </div>
                    </button>
                  );
                })}
              </div>
            </div>
          )}

          {/* SECTION 3: WINDOW & WINDOWS ALERTS */}
          {section === 'alerts' && (
            <div className="flex flex-col gap-4">
              <div>
                <h4 className="font-display text-[15.5px] font-bold">Janela & Alertas do Windows</h4>
                <p className="text-[12px]" style={{ color: 'var(--sv-on-surface-variant)' }}>
                  Controle o comportamento da janela desktop e notificações nativas
                </p>
              </div>

              <div
                className="flex flex-col gap-3 rounded-[15px] p-4"
                style={{ backgroundColor: 'var(--sv-bg)', border: '1px solid var(--sv-card-border)' }}
              >
                <span className="font-mono-code text-[10px] font-bold tracking-wider" style={{ color: 'var(--sv-on-surface-variant)' }}>
                  COMPORTAMENTO DA JANELA WINDOWS
                </span>
                <div className="flex items-center justify-between gap-3">
                  <div>
                    <div className="text-[13px] font-semibold">Fixar sempre no topo</div>
                    <div className="text-[11px]" style={{ color: 'var(--sv-on-surface-variant)' }}>
                      Mantém o SquadVault visível sobre outros aplicativos ou jogos em janela
                    </div>
                  </div>
                  <SwitchControl checked={alwaysOnTop} onChange={onToggleAlwaysOnTop} />
                </div>
                <div className="h-px w-full" style={{ backgroundColor: 'var(--sv-card-border)' }} />
                <div className="flex items-center justify-between gap-3">
                  <div>
                    <div className="text-[13px] font-semibold">Minimizar para a bandeja (System Tray) ao fechar</div>
                    <div className="text-[11px]" style={{ color: 'var(--sv-on-surface-variant)' }}>
                      Continua monitorando pedidos de 2FA, mensagens e promoções em segundo plano
                    </div>
                  </div>
                  <SwitchControl checked={closeToTray} onChange={onToggleCloseToTray} />
                </div>
              </div>

              <div
                className="flex flex-col gap-3 rounded-[15px] p-4"
                style={{ backgroundColor: 'var(--sv-bg)', border: '1px solid var(--sv-card-border)' }}
              >
                <span className="font-mono-code text-[10px] font-bold tracking-wider" style={{ color: 'var(--sv-on-surface-variant)' }}>
                  NOTIFICAÇÕES NATIVAS DO WINDOWS
                </span>
                <div className="flex items-center justify-between gap-3">
                  <div>
                    <div className="text-[13px] font-semibold">Chat da família</div>
                    <div className="text-[11px]" style={{ color: 'var(--sv-on-surface-variant)' }}>
                      Avisos para novas mensagens e menções @handle
                    </div>
                  </div>
                  <SwitchControl
                    checked={state.notificationPreferences.chatEnabled}
                    onChange={(v) => actions.setNotificationPref({ chatEnabled: v })}
                  />
                </div>
                <div className="h-px w-full" style={{ backgroundColor: 'var(--sv-card-border)' }} />
                <div className="flex items-center justify-between gap-3">
                  <div>
                    <div className="text-[13px] font-semibold">Alertas urgentes (2FA, Cutucão e Fila)</div>
                    <div className="text-[11px]" style={{ color: 'var(--sv-on-surface-variant)' }}>
                      Pedidos/respostas de código 2FA, cutucões e ofertas de vaga
                    </div>
                  </div>
                  <SwitchControl
                    checked={state.notificationPreferences.urgentEnabled}
                    onChange={(v) => actions.setNotificationPref({ urgentEnabled: v })}
                  />
                </div>
                <div className="h-px w-full" style={{ backgroundColor: 'var(--sv-card-border)' }} />
                <div className="flex items-center justify-between gap-3">
                  <div>
                    <div className="text-[13px] font-semibold">Radar de promoções da Wishlist</div>
                    <div className="text-[11px]" style={{ color: 'var(--sv-on-surface-variant)' }}>
                      Verifica ofertas na Steam a cada 6h em segundo plano (zero leituras Firestore)
                    </div>
                  </div>
                  <SwitchControl
                    checked={state.notificationPreferences.promosEnabled}
                    onChange={(v) => actions.setNotificationPref({ promosEnabled: v })}
                  />
                </div>
              </div>

              <button
                type="button"
                onClick={() =>
                  tauriBridge.notifyDesktop(
                    'SquadVault Windows',
                    'As notificações nativas do Windows estão ativas!',
                  )
                }
                className="inline-flex h-10 items-center justify-center gap-2 self-start rounded-[11px] px-4 text-[12px] font-semibold transition-colors hover:bg-white/5"
                style={{ border: '1px solid var(--sv-outline)' }}
              >
                <Bell className="h-4 w-4" style={{ color: 'var(--sv-primary)' }} />
                Testar Notificação no Windows
              </button>
            </div>
          )}

          {/* SECTION 4: DISCORD WEBHOOK */}
          {section === 'discord' && (
            !state.activeFamily ? (
              <div className="rounded-[14px] p-5 text-[13px]" style={{ backgroundColor: 'var(--sv-bg)', color: 'var(--sv-on-surface-variant)' }}>
                Selecione ou crie uma família para configurar o Webhook do Discord.
              </div>
            ) : (
              <div className="flex flex-col gap-4">
                <div className="flex items-center justify-between gap-3">
                  <div>
                    <h4 className="font-display text-[15.5px] font-bold">Ponte Webhook Discord</h4>
                    <p className="text-[12px]" style={{ color: 'var(--sv-on-surface-variant)' }}>
                      Família ativa: {state.activeFamily.emoji} {state.activeFamily.name}
                    </p>
                  </div>
                  <SwitchControl
                    checked={discordCfg.enabled}
                    onChange={(v) => setDiscordCfg((c) => ({ ...c, enabled: v }))}
                  />
                </div>

                <FormInput
                  label="URL do Webhook do Discord"
                  value={discordCfg.webhookUrl}
                  onChange={(v) => setDiscordCfg((c) => ({ ...c, webhookUrl: v.trim() }))}
                  placeholder="https://discord.com/api/webhooks/..."
                />

                <div>
                  <div className="mb-2 text-[12px] font-bold">7 Gatilhos de Notificação</div>
                  <div className="grid grid-cols-1 gap-2 sm:grid-cols-2">
                    {DISCORD_TRIGGERS.map((tr) => (
                      <div
                        key={tr.id}
                        className="flex items-center justify-between gap-2 rounded-[12px] px-3 py-2.5"
                        style={{ backgroundColor: 'var(--sv-bg)', border: '1px solid var(--sv-card-border)' }}
                      >
                        <span className="text-[12px]">{tr.label}</span>
                        <SwitchControl
                          checked={Boolean(discordCfg[tr.key])}
                          onChange={(v) => setDiscordCfg((c) => ({ ...c, [tr.key]: v }))}
                        />
                      </div>
                    ))}
                  </div>
                </div>

                <div className="flex items-center justify-end gap-2 pt-1">
                  <button
                    type="button"
                    disabled={!discordCfg.webhookUrl.trim()}
                    onClick={() => actions.testDiscordWebhook(discordCfg.webhookUrl)}
                    className="inline-flex h-10 items-center justify-center gap-1.5 rounded-[11px] px-4 text-[12px] font-semibold disabled:opacity-45"
                    style={{ border: '1px solid var(--sv-outline)' }}
                  >
                    <Send className="h-3.5 w-3.5" />
                    Testar Webhook
                  </button>
                  <button
                    type="button"
                    onClick={() =>
                      actions.updateFamilySettings(
                        state.activeFamily!.name,
                        state.activeFamily!.emoji,
                        state.activeFamily!.accentColorHex,
                        discordCfg,
                      )
                    }
                    className="h-10 rounded-[11px] px-5 text-[12.5px] font-bold"
                    style={{ backgroundColor: 'var(--sv-primary)', color: 'var(--sv-on-primary)' }}
                  >
                    Salvar Configurações
                  </button>
                </div>
              </div>
            )
          )}

          {/* SECTION 5: UPDATES, FAMILY & ACCOUNT */}
          {section === 'account' && (
            <div className="flex flex-col gap-4">
              <div>
                <h4 className="font-display text-[15.5px] font-bold">Atualizações & Conta</h4>
                <p className="text-[12px]" style={{ color: 'var(--sv-on-surface-variant)' }}>
                  Auto-updater portátil via GitHub Releases, gestão da família e sessão Google
                </p>
              </div>

              <AppUpdateSettingsCard appVersion={appVersion} onUpdateFound={onUpdateFound} />

              {state.activeFamily && (
                <button
                  type="button"
                  onClick={() => {
                    onDismiss();
                    onOpenManageFamily();
                  }}
                  className="flex w-full items-center justify-between rounded-[14px] px-4 py-3.5 text-left transition-colors hover:brightness-110"
                  style={{ backgroundColor: 'var(--sv-bg)', border: '1px solid var(--sv-card-border)' }}
                >
                  <div className="flex items-center gap-3">
                    <SlidersHorizontal className="h-4.5 w-4.5" style={{ color: 'var(--sv-primary)' }} />
                    <div>
                      <div className="text-[13px] font-semibold">Gerenciar Família & Convites</div>
                      <div className="font-mono-code text-[11px]" style={{ color: 'var(--sv-on-surface-variant)' }}>
                        {state.activeFamily.emoji} {state.activeFamily.name} · Código {state.activeFamily.inviteCode}
                      </div>
                    </div>
                  </div>
                  <ChevronRight className="h-4 w-4" style={{ color: 'var(--sv-on-surface-variant)' }} />
                </button>
              )}

              <div
                className="flex flex-col gap-2.5 rounded-[14px] p-4"
                style={{ backgroundColor: 'var(--sv-bg)', border: '1px solid var(--sv-card-border)' }}
              >
                <div className="font-mono-code text-[10px] font-bold tracking-wider" style={{ color: 'var(--sv-on-surface-variant)' }}>
                  SESSÃO E PRIVACIDADE
                </div>
                <button
                  type="button"
                  onClick={() => {
                    onDismiss();
                    onSignOut();
                  }}
                  className="flex h-10 w-full items-center justify-center gap-2 rounded-[11px] text-[12.5px] font-semibold transition-colors hover:bg-white/5"
                  style={{ border: '1px solid var(--sv-outline)', color: 'var(--sv-on-surface)' }}
                >
                  <LogOut className="h-4 w-4" />
                  Sair da conta Google
                </button>

                {!confirmDelete ? (
                  <button
                    type="button"
                    onClick={() => setConfirmDelete(true)}
                    className="flex h-9 w-full items-center justify-center gap-1.5 rounded-[11px] text-[12px] font-semibold hover:bg-white/5"
                    style={{ color: 'var(--sv-error)' }}
                  >
                    <Trash2 className="h-3.5 w-3.5" />
                    Excluir minha conta permanentemente
                  </button>
                ) : (
                  <div
                    className="flex flex-col gap-2.5 rounded-[12px] p-3.5"
                    style={{ backgroundColor: 'var(--sv-error-container)', color: 'var(--sv-on-error-container)' }}
                  >
                    <p className="text-[12px] font-semibold">
                      Tem certeza? Seu perfil global, progresso e listas pessoais serão removidos permanentemente.
                    </p>
                    <div className="flex justify-end gap-2">
                      <button type="button" onClick={() => setConfirmDelete(false)} className="px-3 py-1.5 text-[12px]">
                        Cancelar
                      </button>
                      <button
                        type="button"
                        onClick={async () => {
                          const ok = await actions.deleteMyAccount();
                          if (ok) {
                            onDismiss();
                            onAccountDeleted();
                          }
                        }}
                        className="rounded-lg px-3.5 py-1.5 text-[12px] font-bold"
                        style={{ backgroundColor: 'var(--sv-error)', color: 'var(--sv-on-error)' }}
                      >
                        Confirmar Exclusão
                      </button>
                    </div>
                  </div>
                )}
              </div>
            </div>
          )}
        </div>
      </div>
    </SquadBottomSheet>
  );
};
