import React, { useState } from 'react';
import {
  Check,
  Copy,
  Plus,
  RefreshCw,
  Shield,
  SlidersHorizontal,
  UserPlus,
  Users,
} from 'lucide-react';
import { useSquadVault } from '../store/useSquadVault';
import {
  AVATAR_COLORS,
  FAMILY_EMOJIS,
  type Family,
  getAllFamilyMembers,
  getMemberRole,
  parseDiscordConfig,
} from '../types/models';
import {
  FormInput,
  PlayerAvatar,
  SquadBottomSheet,
  StatusPill,
} from '../components/Common';
import { hexToRgba } from '../theme/themes';

export const FamilySwitcherDialog: React.FC<{
  onCreateFamily: () => void;
  onJoinFamily: () => void;
  onManageFamily: () => void;
  onDismiss: () => void;
}> = ({ onCreateFamily, onJoinFamily, onManageFamily, onDismiss }) => {
  const { state, actions } = useSquadVault();

  return (
    <SquadBottomSheet
      title="Suas Famílias"
      subtitle="Troque de grupo ou gerencie convites"
      icon={Users}
      onDismiss={onDismiss}
      footer={
        <div className="flex w-full flex-col gap-2">
          <div className="grid grid-cols-2 gap-2">
            <button
              type="button"
              onClick={() => {
                onDismiss();
                onCreateFamily();
              }}
              className="flex h-10 items-center justify-center gap-1.5 rounded-[12px] text-[12px] font-bold"
              style={{ backgroundColor: 'var(--sv-primary)', color: 'var(--sv-on-primary)' }}
            >
              <Plus className="h-4 w-4" />
              Criar
            </button>
            <button
              type="button"
              onClick={() => {
                onDismiss();
                onJoinFamily();
              }}
              className="flex h-10 items-center justify-center gap-1.5 rounded-[12px] text-[12px] font-semibold"
              style={{ border: '1px solid var(--sv-outline)' }}
            >
              <UserPlus className="h-4 w-4" />
              Convite
            </button>
          </div>
          {state.activeFamily && (
            <button
              type="button"
              onClick={() => {
                onDismiss();
                onManageFamily();
              }}
              className="flex h-9 w-full items-center justify-center gap-1.5 rounded-[10px] text-[11.5px] font-semibold"
              style={{ backgroundColor: 'var(--sv-subtle-surface)', color: 'var(--sv-primary)' }}
            >
              <Shield className="h-3.5 w-3.5" />
              Gerenciar Família Ativa
            </button>
          )}
        </div>
      }
    >
      <div className="flex flex-col gap-2">
        {state.families.length === 0 ? (
          <p className="py-4 text-center text-[12.5px]" style={{ color: 'var(--sv-on-surface-variant)' }}>
            Você ainda não faz parte de nenhuma família. Crie uma ou entre com um código de convite!
          </p>
        ) : (
          state.families.map((fam) => {
            const active = fam.id === state.activeFamilyId;
            const col = fam.accentColorHex || '#CBA6F7';
            return (
              <button
                key={fam.id}
                type="button"
                onClick={() => {
                  actions.selectFamily(fam.id);
                  onDismiss();
                }}
                className="flex w-full items-center justify-between gap-2 rounded-[14px] p-3 text-left transition-colors"
                style={{
                  backgroundColor: active ? hexToRgba(col, 0.18) : 'var(--sv-bg)',
                  border: `1px solid ${active ? col : 'var(--sv-card-border)'}`,
                }}
              >
                <div className="flex min-w-0 items-center gap-2.5">
                  <span className="text-[20px]">{fam.emoji}</span>
                  <div className="min-w-0">
                    <div className="truncate text-[13.5px] font-bold">{fam.name}</div>
                    <div className="font-mono-code text-[10.5px]" style={{ color: 'var(--sv-on-surface-variant)' }}>
                      {fam.memberUids.length} membro(s) · {fam.inviteCode}
                    </div>
                  </div>
                </div>
                {active && <Check className="h-5 w-5 shrink-0" style={{ color: col }} />}
              </button>
            );
          })
        )}
      </div>
    </SquadBottomSheet>
  );
};

export const CreateFamilyDialog: React.FC<{ onDismiss: () => void }> = ({ onDismiss }) => {
  const { actions } = useSquadVault();
  const [name, setName] = useState('');
  const [emoji, setEmoji] = useState('🎮');
  const [accent, setAccent] = useState(AVATAR_COLORS[0]);
  const [saving, setSaving] = useState(false);

  return (
    <SquadBottomSheet
      title="Criar Nova Família"
      subtitle="Monte o cofre compartilhado do seu grupo"
      icon={Plus}
      onDismiss={onDismiss}
      footer={
        <>
          <button type="button" onClick={onDismiss} className="px-3 py-2 text-[12.5px]" style={{ color: 'var(--sv-on-surface-variant)' }}>
            Cancelar
          </button>
          <button
            type="button"
            disabled={!name.trim() || saving}
            onClick={async () => {
              setSaving(true);
              try {
                await actions.createFamily(name.trim(), emoji, accent);
                onDismiss();
              } finally {
                setSaving(false);
              }
            }}
            className="rounded-[12px] px-4 py-2 text-[12.5px] font-bold disabled:opacity-50"
            style={{ backgroundColor: 'var(--sv-primary)', color: 'var(--sv-on-primary)' }}
          >
            Criar Família
          </button>
        </>
      }
    >
      <div className="flex flex-col gap-3">
        <FormInput
          label="Nome da família / squad"
          value={name}
          onChange={setName}
          placeholder="Ex: Squad dos Crias"
          maxLength={60}
        />

        <div>
          <div className="mb-1.5 text-[11px] font-semibold" style={{ color: 'var(--sv-on-surface-variant)' }}>
            Emoji
          </div>
          <div className="flex flex-wrap gap-1.5">
            {FAMILY_EMOJIS.map((em) => (
              <button
                key={em}
                type="button"
                onClick={() => setEmoji(em)}
                className="flex h-9 w-9 items-center justify-center rounded-[10px] text-[18px]"
                style={{
                  backgroundColor: emoji === em ? 'var(--sv-primary-container)' : 'var(--sv-bg)',
                  border: `1px solid ${emoji === em ? 'var(--sv-primary)' : 'var(--sv-card-border)'}`,
                }}
              >
                {em}
              </button>
            ))}
          </div>
        </div>

        <div>
          <div className="mb-1.5 text-[11px] font-semibold" style={{ color: 'var(--sv-on-surface-variant)' }}>
            Cor de destaque
          </div>
          <div className="flex gap-2">
            {AVATAR_COLORS.map((col) => (
              <button
                key={col}
                type="button"
                onClick={() => setAccent(col)}
                className="flex h-8 w-8 items-center justify-center rounded-full"
                style={{
                  backgroundColor: col,
                  outline: accent === col ? '2px solid white' : 'none',
                  outlineOffset: 2,
                }}
              >
                {accent === col && <Check className="h-4 w-4 text-black" />}
              </button>
            ))}
          </div>
        </div>
      </div>
    </SquadBottomSheet>
  );
};

export const JoinFamilyDialog: React.FC<{ onDismiss: () => void }> = ({ onDismiss }) => {
  const { actions } = useSquadVault();
  const [code, setCode] = useState('');
  const [joining, setJoining] = useState(false);

  return (
    <SquadBottomSheet
      title="Entrar por Convite"
      subtitle="Digite o código de 8 caracteres da família"
      icon={UserPlus}
      onDismiss={onDismiss}
      footer={
        <>
          <button type="button" onClick={onDismiss} className="px-3 py-2 text-[12.5px]" style={{ color: 'var(--sv-on-surface-variant)' }}>
            Cancelar
          </button>
          <button
            type="button"
            disabled={code.trim().length < 4 || joining}
            onClick={async () => {
              setJoining(true);
              try {
                await actions.joinFamily(code);
                onDismiss();
              } finally {
                setJoining(false);
              }
            }}
            className="rounded-[12px] px-4 py-2 text-[12.5px] font-bold disabled:opacity-50"
            style={{ backgroundColor: 'var(--sv-primary)', color: 'var(--sv-on-primary)' }}
          >
            Entrar no Squad
          </button>
        </>
      }
    >
      <FormInput
        label="Código de convite"
        value={code}
        onChange={(v) => setCode(v.toUpperCase().replace(/[^A-Z0-9_-]/g, ''))}
        placeholder="Ex: ABCD2345"
        maxLength={16}
      />
    </SquadBottomSheet>
  );
};

export const FamilyAdminDialog: React.FC<{ family: Family; onDismiss: () => void }> = ({
  family,
  onDismiss,
}) => {
  const { state, actions } = useSquadVault();
  const [name, setName] = useState(family.name);
  const [emoji, setEmoji] = useState(family.emoji);
  const [copied, setCopied] = useState(false);
  const [saving, setSaving] = useState(false);

  const isAdmin = getMemberRole(family, state.currentUserId) === 'ADMIN';
  const members = getAllFamilyMembers(family);

  return (
    <SquadBottomSheet
      title="Gerenciar Família"
      subtitle={`${family.name} · ${members.length} membro(s)`}
      icon={SlidersHorizontal}
      onDismiss={onDismiss}
      footer={
        <>
          <button type="button" onClick={onDismiss} className="px-3 py-2 text-[12.5px]" style={{ color: 'var(--sv-on-surface-variant)' }}>
            Fechar
          </button>
          {isAdmin && (
            <button
              type="button"
              disabled={!name.trim() || saving}
              onClick={async () => {
                setSaving(true);
                try {
                  await actions.updateFamilySettings(
                    name.trim(),
                    emoji.trim() || '🎮',
                    family.accentColorHex,
                    parseDiscordConfig(family.discordConfig),
                  );
                  onDismiss();
                } finally {
                  setSaving(false);
                }
              }}
              className="rounded-[12px] px-4 py-2 text-[12.5px] font-bold disabled:opacity-50"
              style={{ backgroundColor: 'var(--sv-primary)', color: 'var(--sv-on-primary)' }}
            >
              Salvar
            </button>
          )}
        </>
      }
    >
      <div className="flex flex-col gap-3">
        {/* Invite Code Box */}
        <div
          className="flex items-center justify-between gap-2 rounded-[14px] p-3"
          style={{
            backgroundColor: 'var(--sv-primary-container)',
            border: '1px solid color-mix(in srgb, var(--sv-primary) 45%, transparent)',
          }}
        >
          <div>
            <div className="text-[10.5px] font-semibold" style={{ color: 'var(--sv-primary)' }}>
              Código de Convite
            </div>
            <div className="font-mono-code selectable text-[17px] font-bold tracking-wider">
              {family.inviteCode}
            </div>
          </div>
          <div className="flex items-center gap-1.5">
            <button
              type="button"
              onClick={() => {
                navigator.clipboard.writeText(family.inviteCode);
                setCopied(true);
                setTimeout(() => setCopied(false), 2000);
              }}
              className="flex h-9 w-9 items-center justify-center rounded-[10px]"
              style={{ backgroundColor: 'var(--sv-bg)', color: 'var(--sv-primary)' }}
              title="Copiar código"
            >
              {copied ? <Check className="h-4 w-4" /> : <Copy className="h-4 w-4" />}
            </button>
            {isAdmin && (
              <button
                type="button"
                onClick={() => actions.regenerateInviteCode()}
                className="flex h-9 w-9 items-center justify-center rounded-[10px]"
                style={{ backgroundColor: 'var(--sv-bg)', color: 'var(--sv-on-surface)' }}
                title="Gerar novo código"
              >
                <RefreshCw className="h-4 w-4" />
              </button>
            )}
          </div>
        </div>

        {isAdmin && (
          <div className="grid grid-cols-4 gap-2">
            <FormInput label="Emoji" value={emoji} onChange={setEmoji} maxLength={4} />
            <FormInput label="Nome da família" value={name} onChange={setName} maxLength={60} className="col-span-3" />
          </div>
        )}

        <div>
          <div className="mb-1.5 font-mono-code text-[10.5px] font-bold" style={{ color: 'var(--sv-on-surface-variant)' }}>
            MEMBROS ({members.length})
          </div>
          <div className="flex flex-col gap-1.5">
            {members.map((m) => {
              const role = getMemberRole(family, m.uid);
              const isSelf = m.uid === state.currentUserId;
              return (
                <div
                  key={m.uid}
                  className="flex items-center justify-between gap-2 rounded-[12px] px-2.5 py-2"
                  style={{ backgroundColor: 'var(--sv-bg)', border: '1px solid var(--sv-card-border)' }}
                >
                  <div className="flex min-w-0 items-center gap-2">
                    <PlayerAvatar name={m.name} colorHex={m.avatarColorHex} size={30} />
                    <div className="min-w-0">
                      <div className="truncate text-[12.5px] font-semibold">
                        {m.name} {isSelf ? '(Você)' : ''}
                      </div>
                      <div className="font-mono-code text-[10px]" style={{ color: 'var(--sv-on-surface-variant)' }}>
                        {m.handle}
                      </div>
                    </div>
                  </div>
                  {isAdmin && !isSelf ? (
                    <button
                      type="button"
                      onClick={() => actions.toggleMemberAdminRole(m.uid)}
                      title="Alternar papel Admin/Membro"
                    >
                      <StatusPill text={role} color={role === 'ADMIN' ? '#CBA6F7' : '#94A3B8'} />
                    </button>
                  ) : (
                    <StatusPill text={role} color={role === 'ADMIN' ? '#CBA6F7' : '#94A3B8'} />
                  )}
                </div>
              );
            })}
          </div>
        </div>
      </div>
    </SquadBottomSheet>
  );
};
