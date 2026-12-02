import React, { useState } from 'react';
import {
  Bell,
  Check,
  ChevronRight,
  LogOut,
  Send,
  Settings,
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
  SquadSegmentedBar,
  SwitchControl,
} from '../components/Common';
import { AppUpdateSettingsCard } from './UpdateModal';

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
      <div className="flex flex-col gap-3">
        <div className="flex items-center gap-3">
          <PlayerAvatar name={name || 'J'} colorHex={color} size={46} showOnlineDot />
          <div className="flex flex-wrap gap-1.5">
            {AVATAR_COLORS.map((c) => (
              <button
                key={c}
                type="button"
                onClick={() => setColor(c)}
                className="flex h-7 w-7 items-center justify-center rounded-full"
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
        <FormInput label="Nome de exibição" value={name} onChange={setName} maxLength={60} />
        <FormInput label="@Handle" value={handle} onChange={setHandle} maxLength={40} />
        <FormInput label="Chave Pix (CPF, e-mail, telefone ou aleatória)" value={pixKey} onChange={setPixKey} maxLength={140} />
        <FormInput label="Cidade Pix (EMV)" value={pixCity} onChange={setPixCity} placeholder="SAO PAULO" maxLength={40} />
        <FormInput label="SteamID64 (17 dígitos)" value={steamId} onChange={(v) => setSteamId(v.replace(/\D/g, '').slice(0, 17))} placeholder="76561198000000000" />
      </div>
    </SquadBottomSheet>
  );
};

export const SettingsDialog: React.FC<{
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
  const [tab, setTab] = useState(0);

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
    <SquadBottomSheet title="Configurações" subtitle="Perfil, temas, alertas Windows e Discord" icon={Settings} onDismiss={onDismiss} fullHeight>
      <div className="flex flex-col gap-3.5 pb-4">
        <SquadSegmentedBar items={['Geral', 'Alertas', 'Discord']} selectedIndex={tab} onSelect={setTab} />

        {/* TAB 0: GERAL */}
        {tab === 0 && (
          <>
            {/* Inline Profile Card */}
            <div
              className="flex flex-col gap-2.5 rounded-[16px] p-3"
              style={{ backgroundColor: 'var(--sv-bg)', border: '1px solid var(--sv-card-border)' }}
            >
              <div className="flex items-center justify-between">
                <span className="font-mono-code text-[10px] font-bold tracking-wider" style={{ color: 'var(--sv-on-surface-variant)' }}>
                  PERFIL, PIX & STEAM
                </span>
                <button
                  type="button"
                  onClick={() => {
                    onDismiss();
                    onOpenWrapped();
                  }}
                  className="inline-flex items-center gap-1 rounded-lg px-2 py-1 text-[11px] font-bold"
                  style={{ backgroundColor: 'var(--sv-primary-container)', color: 'var(--sv-primary)' }}
                >
                  <Sparkles className="h-3 w-3" />
                  Wrapped
                </button>
              </div>

              <div className="flex items-center gap-2.5">
                <PlayerAvatar name={name || 'J'} colorHex={color} size={40} showOnlineDot />
                <div className="flex flex-wrap gap-1.5">
                  {AVATAR_COLORS.map((c) => (
                    <button
                      key={c}
                      type="button"
                      onClick={() => setColor(c)}
                      className="flex h-6 w-6 items-center justify-center rounded-full"
                      style={{ backgroundColor: c, outline: color === c ? '2px solid white' : 'none', outlineOffset: 1 }}
                    >
                      {color === c && <Check className="h-3 w-3 text-black" />}
                    </button>
                  ))}
                </div>
              </div>

              <div className="grid grid-cols-2 gap-2">
                <FormInput label="Nome" value={name} onChange={setName} maxLength={60} />
                <FormInput label="Handle" value={handle} onChange={setHandle} maxLength={40} />
              </div>
              <FormInput label="Chave Pix" value={pixKey} onChange={setPixKey} placeholder="CPF, e-mail, celular ou chave aleatória" maxLength={140} />
              <div className="grid grid-cols-2 gap-2">
                <FormInput label="Cidade Pix" value={pixCity} onChange={setPixCity} maxLength={40} />
                <FormInput label="SteamID64" value={steamId} onChange={(v) => setSteamId(v.replace(/\D/g, '').slice(0, 17))} />
              </div>
              <button
                type="button"
                onClick={() => actions.updateProfile(name, handle, color, pixKey, pixCity, steamId)}
                className="h-10 w-full rounded-[12px] text-[12px] font-bold"
                style={{ backgroundColor: 'var(--sv-primary)', color: 'var(--sv-on-primary)' }}
              >
                Salvar Perfil, Pix & Steam
              </button>
            </div>

            {/* 6 Themes Visual Grid */}
            <div>
              <div className="mb-2 font-mono-code text-[10px] font-bold tracking-wider" style={{ color: 'var(--sv-on-surface-variant)' }}>
                TEMA E APARÊNCIA (6 TEMAS)
              </div>
              <div className="grid grid-cols-2 gap-2">
                {APP_THEME_PRESETS.map((preset) => {
                  const selected = state.themePresetId === preset.id;
                  return (
                    <button
                      key={preset.id}
                      type="button"
                      onClick={() => actions.selectTheme(preset.id)}
                      className="flex flex-col gap-2 rounded-[14px] p-2.5 text-left transition-all"
                      style={{
                        backgroundColor: selected ? 'var(--sv-primary-container)' : 'var(--sv-bg)',
                        border: `${selected ? '1.5px' : '1px'} solid ${selected ? 'var(--sv-primary)' : 'var(--sv-card-border)'}`,
                      }}
                    >
                      <div
                        className="flex h-8 w-full items-center justify-between rounded-[9px] px-2"
                        style={{ backgroundColor: preset.bgHex, border: '1px solid rgba(128,128,128,0.25)' }}
                      >
                        <div className="h-3 flex-1 rounded" style={{ backgroundColor: preset.surfaceHex }} />
                        <div className="ml-2 flex gap-1">
                          <span className="h-3 w-3 rounded-full opacity-60" style={{ backgroundColor: preset.accentHex }} />
                          <span className="h-3 w-3 rounded-full" style={{ backgroundColor: preset.accentHex }} />
                        </div>
                      </div>
                      <div className="flex items-center justify-between gap-1">
                        <div className="min-w-0">
                          <div className="truncate text-[11.5px] font-bold">{preset.displayName}</div>
                          <div className="truncate text-[9.5px]" style={{ color: 'var(--sv-on-surface-variant)' }}>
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

            {/* Windows Desktop App Behavior */}
            <div
              className="flex flex-col gap-2.5 rounded-[14px] p-3"
              style={{ backgroundColor: 'var(--sv-bg)', border: '1px solid var(--sv-card-border)' }}
            >
              <span className="font-mono-code text-[10px] font-bold tracking-wider" style={{ color: 'var(--sv-on-surface-variant)' }}>
                JANELA WINDOWS PORTABLE
              </span>
              <div className="flex items-center justify-between gap-2">
                <div>
                  <div className="text-[12px] font-semibold">Fixar sempre no topo</div>
                  <div className="text-[10.5px]" style={{ color: 'var(--sv-on-surface-variant)' }}>
                    Mantém o card do SquadVault sobre outros apps
                  </div>
                </div>
                <SwitchControl checked={alwaysOnTop} onChange={onToggleAlwaysOnTop} />
              </div>
              <div className="h-px w-full" style={{ backgroundColor: 'var(--sv-card-border)' }} />
              <div className="flex items-center justify-between gap-2">
                <div>
                  <div className="text-[12px] font-semibold">Minimizar para a bandeja ao fechar</div>
                  <div className="text-[10.5px]" style={{ color: 'var(--sv-on-surface-variant)' }}>
                    Continua recebendo alertas de Chat, 2FA e Promos
                  </div>
                </div>
                <SwitchControl checked={closeToTray} onChange={onToggleCloseToTray} />
              </div>
            </div>

            {state.activeFamily && (
              <button
                type="button"
                onClick={() => {
                  onDismiss();
                  onOpenManageFamily();
                }}
                className="flex w-full items-center justify-between rounded-[14px] px-3 py-3 text-left"
                style={{ backgroundColor: 'var(--sv-bg)', border: '1px solid var(--sv-card-border)' }}
              >
                <div className="flex items-center gap-2.5">
                  <SlidersHorizontal className="h-4 w-4" style={{ color: 'var(--sv-primary)' }} />
                  <div>
                    <div className="text-[12.5px] font-semibold">Gerenciar Família & Convites</div>
                    <div className="font-mono-code text-[10px]" style={{ color: 'var(--sv-on-surface-variant)' }}>
                      {state.activeFamily.name} · {state.activeFamily.inviteCode}
                    </div>
                  </div>
                </div>
                <ChevronRight className="h-4 w-4" style={{ color: 'var(--sv-on-surface-variant)' }} />
              </button>
            )}

            <AppUpdateSettingsCard appVersion={appVersion} onUpdateFound={onUpdateFound} />

            {/* Account Actions */}
            <div className="flex flex-col gap-2 pt-1">
              <button
                type="button"
                onClick={() => {
                  onDismiss();
                  onSignOut();
                }}
                className="flex h-10 w-full items-center justify-center gap-2 rounded-[12px] text-[12.5px] font-semibold"
                style={{ border: '1px solid var(--sv-outline)', color: 'var(--sv-on-surface)' }}
              >
                <LogOut className="h-4 w-4" />
                Sair da conta Google
              </button>

              {!confirmDelete ? (
                <button
                  type="button"
                  onClick={() => setConfirmDelete(true)}
                  className="flex h-9 w-full items-center justify-center gap-1.5 rounded-[12px] text-[11.5px] font-semibold"
                  style={{ color: 'var(--sv-error)' }}
                >
                  <Trash2 className="h-3.5 w-3.5" />
                  Excluir minha conta permanentemente
                </button>
              ) : (
                <div
                  className="flex flex-col gap-2 rounded-[12px] p-3"
                  style={{ backgroundColor: 'var(--sv-error-container)', color: 'var(--sv-on-error-container)' }}
                >
                  <p className="text-[11.5px] font-semibold">
                    Tem certeza? Seu perfil global, progresso e listas pessoais serão removidos permanentemente.
                  </p>
                  <div className="flex justify-end gap-2">
                    <button type="button" onClick={() => setConfirmDelete(false)} className="px-2.5 py-1 text-[11.5px]">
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
                      className="rounded-lg px-3 py-1 text-[11.5px] font-bold"
                      style={{ backgroundColor: 'var(--sv-error)', color: 'var(--sv-on-error)' }}
                    >
                      Confirmar Exclusão
                    </button>
                  </div>
                </div>
              )}
            </div>
          </>
        )}

        {/* TAB 1: ALERTAS WINDOWS */}
        {tab === 1 && (
          <div className="flex flex-col gap-3">
            <div
              className="flex flex-col gap-3 rounded-[16px] p-3.5"
              style={{ backgroundColor: 'var(--sv-bg)', border: '1px solid var(--sv-card-border)' }}
            >
              <div className="flex items-center justify-between gap-2">
                <div>
                  <div className="text-[12.5px] font-semibold">Chat da família</div>
                  <div className="text-[11px]" style={{ color: 'var(--sv-on-surface-variant)' }}>
                    Notificações nativas do Windows para novas mensagens e menções @
                  </div>
                </div>
                <SwitchControl
                  checked={state.notificationPreferences.chatEnabled}
                  onChange={(v) => actions.setNotificationPref({ chatEnabled: v })}
                />
              </div>

              <div className="h-px w-full" style={{ backgroundColor: 'var(--sv-card-border)' }} />

              <div className="flex items-center justify-between gap-2">
                <div>
                  <div className="text-[12.5px] font-semibold">Alertas urgentes (2FA, Cutucão e Fila)</div>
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

              <div className="flex items-center justify-between gap-2">
                <div>
                  <div className="text-[12.5px] font-semibold">Radar de promoções da Wishlist</div>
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
              className="flex h-10 w-full items-center justify-center gap-2 rounded-[12px] text-[12px] font-semibold"
              style={{ border: '1px solid var(--sv-outline)' }}
            >
              <Bell className="h-4 w-4" style={{ color: 'var(--sv-primary)' }} />
              Testar Notificação no Windows
            </button>
          </div>
        )}

        {/* TAB 2: DISCORD */}
        {tab === 2 &&
          (!state.activeFamily ? (
            <p className="text-[12.5px]" style={{ color: 'var(--sv-on-surface-variant)' }}>
              Selecione ou crie uma família para configurar o Webhook do Discord.
            </p>
          ) : (
            <div className="flex flex-col gap-3">
              <div className="flex items-center justify-between">
                <span className="text-[13px] font-semibold">Ativar Webhook ({state.activeFamily.name})</span>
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

              <div className="text-[12px] font-bold">7 Gatilhos de Notificação</div>
              <div
                className="flex flex-col gap-2.5 rounded-[14px] p-3"
                style={{ backgroundColor: 'var(--sv-bg)', border: '1px solid var(--sv-card-border)' }}
              >
                {DISCORD_TRIGGERS.map((tr) => (
                  <div key={tr.id} className="flex items-center justify-between gap-2">
                    <span className="text-[11.5px]">{tr.label}</span>
                    <SwitchControl
                      checked={Boolean(discordCfg[tr.key])}
                      onChange={(v) => setDiscordCfg((c) => ({ ...c, [tr.key]: v }))}
                    />
                  </div>
                ))}
              </div>

              <div className="grid grid-cols-2 gap-2">
                <button
                  type="button"
                  disabled={!discordCfg.webhookUrl.trim()}
                  onClick={() => actions.testDiscordWebhook(discordCfg.webhookUrl)}
                  className="inline-flex h-10 items-center justify-center gap-1.5 rounded-[12px] text-[12px] font-semibold disabled:opacity-45"
                  style={{ border: '1px solid var(--sv-outline)' }}
                >
                  <Send className="h-3.5 w-3.5" />
                  Testar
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
                  className="h-10 rounded-[12px] text-[12px] font-bold"
                  style={{ backgroundColor: 'var(--sv-primary)', color: 'var(--sv-on-primary)' }}
                >
                  Salvar
                </button>
              </div>
            </div>
          ))}
      </div>
    </SquadBottomSheet>
  );
};
