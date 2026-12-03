import React, { useMemo, useState } from 'react';
import {
  AlertTriangle,
  Check,
  Copy,
  Gamepad2,
  Loader2,
  LogOut,
  Plus,
  RefreshCw,
  Shield,
  SlidersHorizontal,
  Trash2,
  UserMinus,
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
  accountMatchesPlatform,
  matchesCatalogPlatform,
  normalizePlatformBucket,
} from '../services/operationsRepository';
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
      size="sm"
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

type DangerTab = 'PLATFORM' | 'PLAYER' | 'FAMILY';

type PendingDangerConfirm =
  | { type: 'PLATFORM'; platform: string; label: string; deleteCount: number; unlinkCount: number }
  | { type: 'PLAYER'; uid: string; name: string; deleteCount: number; unlinkCount: number }
  | { type: 'LEAVE_FAMILY' }
  | { type: 'DELETE_FAMILY' };

export const FamilyAdminDialog: React.FC<{ family: Family; onDismiss: () => void }> = ({
  family,
  onDismiss,
}) => {
  const { state, actions } = useSquadVault();
  const [name, setName] = useState(family.name);
  const [emoji, setEmoji] = useState(family.emoji);
  const [copied, setCopied] = useState(false);
  const [saving, setSaving] = useState(false);
  const [dangerTab, setDangerTab] = useState<DangerTab>(() =>
    getMemberRole(family, state.currentUserId) === 'ADMIN' ? 'PLATFORM' : 'PLAYER',
  );
  const [selectedPlatform, setSelectedPlatform] = useState<string>('Steam');
  const [selectedPlayerUid, setSelectedPlayerUid] = useState<string>(state.currentUserId);
  const [pendingConfirm, setPendingConfirm] = useState<PendingDangerConfirm | null>(null);
  const [runningDanger, setRunningDanger] = useState(false);

  const isAdmin = getMemberRole(family, state.currentUserId) === 'ADMIN';
  const members = getAllFamilyMembers(family);
  const accounts = state.live.accounts;
  const games = state.live.games;

  const platformOptions = useMemo(() => {
    const base = ['Steam', 'PlayStation', 'Xbox', 'Nintendo Switch', 'Streaming'];
    const seen = new Set(base.map((p) => normalizePlatformBucket(p)));
    const extras: string[] = [];
    for (const acc of accounts) {
      const clean = acc.platform.trim();
      const bucket = normalizePlatformBucket(clean);
      if (clean && bucket && !seen.has(bucket)) {
        seen.add(bucket);
        extras.push(clean);
      }
    }
    for (const g of games) {
      for (const c of g.copies) {
        const clean = c.platform.trim();
        const bucket = normalizePlatformBucket(clean);
        if (clean && bucket && !seen.has(bucket)) {
          seen.add(bucket);
          extras.push(clean);
        }
      }
    }
    return [...base, ...extras, 'ALL'];
  }, [accounts, games]);

  const computePlatformImpact = (filter: string) => {
    if (filter === 'ALL') {
      return { deleteCount: games.length, unlinkCount: 0 };
    }
    const isSteam = normalizePlatformBucket(filter) === 'steam';
    const accIds = new Set(accounts.filter((a) => accountMatchesPlatform(a, filter)).map((a) => a.id));
    let deleteCount = 0;
    let unlinkCount = 0;
    for (const g of games) {
      const matched = g.copies.filter(
        (c) => matchesCatalogPlatform(c.platform, filter) || accIds.has(c.accountId),
      );
      const remaining = g.copies.filter(
        (c) => !matchesCatalogPlatform(c.platform, filter) && !accIds.has(c.accountId),
      );
      const legacySteam =
        isSteam &&
        ((g.genres.length === 1 && g.genres[0].toLowerCase() === 'steam') ||
          (g.coverUrl ?? '').toLowerCase().includes('steamstatic.com'));
      const legacyGenre = g.genres.length === 1 && matchesCatalogPlatform(g.genres[0], filter);
      if (remaining.length > 0 && matched.length > 0) {
        unlinkCount++;
      } else if (
        remaining.length === 0 &&
        (matched.length > 0 || (g.copies.length === 0 && (legacySteam || legacyGenre)))
      ) {
        deleteCount++;
      }
    }
    return { deleteCount, unlinkCount };
  };

  const computePlayerImpact = (targetUid: string) => {
    const accIds = new Set(accounts.filter((a) => a.ownerId === targetUid).map((a) => a.id));
    let deleteCount = 0;
    let unlinkCount = 0;
    for (const g of games) {
      const playerCopies = g.copies.filter((c) => accIds.has(c.accountId));
      const otherCopies = g.copies.filter((c) => !accIds.has(c.accountId));
      if (otherCopies.length > 0 && playerCopies.length > 0) {
        unlinkCount++;
      } else if (
        otherCopies.length === 0 &&
        (playerCopies.length > 0 || (g.copies.length === 0 && g.createdByUid === targetUid))
      ) {
        deleteCount++;
      }
    }
    return { deleteCount, unlinkCount, accountCount: accIds.size };
  };

  const selectableMembers = isAdmin
    ? members
    : members.filter((m) => m.uid === state.currentUserId);
  const activePlayerUid = selectableMembers.some((m) => m.uid === selectedPlayerUid)
    ? selectedPlayerUid
    : (selectableMembers[0]?.uid ?? state.currentUserId);

  const selectedPlatformImpact = computePlatformImpact(selectedPlatform);
  const selectedPlayer = selectableMembers.find((m) => m.uid === activePlayerUid) ?? selectableMembers[0];
  const selectedPlayerImpact = computePlayerImpact(activePlayerUid);

  const executePendingDanger = async () => {
    if (!pendingConfirm) return;
    setRunningDanger(true);
    try {
      if (pendingConfirm.type === 'PLATFORM') {
        await actions.resetCatalogGamesByPlatform(pendingConfirm.platform);
        setPendingConfirm(null);
      } else if (pendingConfirm.type === 'PLAYER') {
        await actions.resetCatalogGamesByPlayer(pendingConfirm.uid);
        setPendingConfirm(null);
      } else if (pendingConfirm.type === 'LEAVE_FAMILY') {
        await actions.leaveActiveFamily();
        setPendingConfirm(null);
        onDismiss();
      } else if (pendingConfirm.type === 'DELETE_FAMILY') {
        await actions.deleteActiveFamily();
        setPendingConfirm(null);
        onDismiss();
      }
    } finally {
      setRunningDanger(false);
    }
  };

  return (
    <SquadBottomSheet
      title="Gerenciar Família"
      subtitle={`${family.name} · ${members.length} membro(s)`}
      icon={SlidersHorizontal}
      onDismiss={() => {
        if (!runningDanger) onDismiss();
      }}
      footer={
        <>
          <button
            type="button"
            disabled={runningDanger}
            onClick={onDismiss}
            className="px-3 py-2 text-[12.5px] disabled:opacity-40"
            style={{ color: 'var(--sv-on-surface-variant)' }}
          >
            Fechar
          </button>
          {isAdmin && (
            <button
              type="button"
              disabled={!name.trim() || saving || runningDanger}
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
          <div className="grid grid-cols-1 gap-2 sm:grid-cols-2">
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

        {/* Zona de Perigo */}
        <div
          className="flex flex-col gap-2.5 rounded-[14px] p-3"
          style={{
            backgroundColor: 'color-mix(in srgb, var(--sv-error) 8%, var(--sv-bg))',
            border: '1px solid color-mix(in srgb, var(--sv-error) 42%, transparent)',
          }}
        >
          <div className="flex items-center gap-1.5">
            <AlertTriangle className="h-4 w-4" style={{ color: 'var(--sv-error)' }} />
            <span className="font-mono-code text-[11px] font-bold tracking-wide" style={{ color: 'var(--sv-error)' }}>
              ZONA DE PERIGO
            </span>
          </div>

          {/* Abas da Zona de Perigo */}
          <div
            className="grid gap-1 rounded-[10px] p-1"
            style={{
              gridTemplateColumns: isAdmin ? 'repeat(3, minmax(0, 1fr))' : 'repeat(2, minmax(0, 1fr))',
              backgroundColor: 'var(--sv-bg)',
              border: '1px solid var(--sv-card-border)',
            }}
          >
            {isAdmin && (
              <button
                type="button"
                onClick={() => {
                  setDangerTab('PLATFORM');
                  setPendingConfirm(null);
                }}
                className="flex items-center justify-center gap-1 rounded-[8px] px-2 py-1.5 text-[11px] font-bold transition-colors"
                style={{
                  backgroundColor:
                    dangerTab === 'PLATFORM'
                      ? 'color-mix(in srgb, var(--sv-error) 20%, transparent)'
                      : 'transparent',
                  color: dangerTab === 'PLATFORM' ? 'var(--sv-error)' : 'var(--sv-on-surface-variant)',
                }}
              >
                <Gamepad2 className="h-3.5 w-3.5" />
                Plataforma
              </button>
            )}
            <button
              type="button"
              onClick={() => {
                setDangerTab('PLAYER');
                setPendingConfirm(null);
              }}
              className="flex items-center justify-center gap-1 rounded-[8px] px-2 py-1.5 text-[11px] font-bold transition-colors"
              style={{
                backgroundColor:
                  dangerTab === 'PLAYER'
                    ? 'color-mix(in srgb, var(--sv-error) 20%, transparent)'
                    : 'transparent',
                color: dangerTab === 'PLAYER' ? 'var(--sv-error)' : 'var(--sv-on-surface-variant)',
              }}
            >
              <UserMinus className="h-3.5 w-3.5" />
              Jogador
            </button>
            <button
              type="button"
              onClick={() => {
                setDangerTab('FAMILY');
                setPendingConfirm(null);
              }}
              className="flex items-center justify-center gap-1 rounded-[8px] px-2 py-1.5 text-[11px] font-bold transition-colors"
              style={{
                backgroundColor:
                  dangerTab === 'FAMILY'
                    ? 'color-mix(in srgb, var(--sv-error) 20%, transparent)'
                    : 'transparent',
                color: dangerTab === 'FAMILY' ? 'var(--sv-error)' : 'var(--sv-on-surface-variant)',
              }}
            >
              <Trash2 className="h-3.5 w-3.5" />
              Família
            </button>
          </div>

          {/* Aba 1: Resetar por Plataforma */}
          {dangerTab === 'PLATFORM' && isAdmin && (
            <div className="flex flex-col gap-2">
              <div className="text-[11px] leading-relaxed" style={{ color: 'var(--sv-on-surface-variant)' }}>
                Remove apenas jogos e cópias da plataforma escolhida. Jogos que também existem em outras plataformas são mantidos intactos.
              </div>
              <div className="flex flex-wrap gap-1.5">
                {platformOptions.map((plat) => {
                  const impact = computePlatformImpact(plat);
                  const total = impact.deleteCount + impact.unlinkCount;
                  const active = selectedPlatform === plat;
                  const label = plat === 'ALL' ? 'Todas' : plat;
                  return (
                    <button
                      key={plat}
                      type="button"
                      onClick={() => {
                        setSelectedPlatform(plat);
                        setPendingConfirm(null);
                      }}
                      className="rounded-[9px] px-2.5 py-1.5 text-[11px] font-semibold transition-colors"
                      style={{
                        backgroundColor: active
                          ? 'color-mix(in srgb, var(--sv-error) 22%, var(--sv-bg))'
                          : 'var(--sv-bg)',
                        border: `1px solid ${active ? 'var(--sv-error)' : 'var(--sv-card-border)'}`,
                        color: active ? 'var(--sv-error)' : 'var(--sv-on-surface)',
                      }}
                    >
                      {label} ({total})
                    </button>
                  );
                })}
              </div>
              <button
                type="button"
                disabled={
                  runningDanger ||
                  selectedPlatformImpact.deleteCount + selectedPlatformImpact.unlinkCount === 0
                }
                onClick={() =>
                  setPendingConfirm({
                    type: 'PLATFORM',
                    platform: selectedPlatform,
                    label: selectedPlatform === 'ALL' ? 'Todas as plataformas' : selectedPlatform,
                    deleteCount: selectedPlatformImpact.deleteCount,
                    unlinkCount: selectedPlatformImpact.unlinkCount,
                  })
                }
                className="flex h-9 w-full items-center justify-center gap-1.5 rounded-[10px] text-[12px] font-bold disabled:opacity-45"
                style={{
                  border: '1px solid var(--sv-error)',
                  backgroundColor: 'color-mix(in srgb, var(--sv-error) 14%, transparent)',
                  color: 'var(--sv-error)',
                }}
              >
                <RefreshCw className="h-3.5 w-3.5" />
                Resetar {selectedPlatform === 'ALL' ? 'todo o catálogo' : selectedPlatform} (
                {selectedPlatformImpact.deleteCount + selectedPlatformImpact.unlinkCount})
              </button>
            </div>
          )}

          {/* Aba 2: Resetar por Jogador */}
          {dangerTab === 'PLAYER' && (
            <div className="flex flex-col gap-2">
              <div className="text-[11px] leading-relaxed" style={{ color: 'var(--sv-on-surface-variant)' }}>
                Remove apenas as cópias vinculadas às contas do jogador selecionado. Jogos que outros amigos também possuem permanecem no catálogo.
              </div>
              <div className="flex flex-col gap-1.5">
                {selectableMembers.map((m) => {
                  const impact = computePlayerImpact(m.uid);
                  const total = impact.deleteCount + impact.unlinkCount;
                  const active = activePlayerUid === m.uid;
                  return (
                    <button
                      key={m.uid}
                      type="button"
                      onClick={() => {
                        setSelectedPlayerUid(m.uid);
                        setPendingConfirm(null);
                      }}
                      className="flex w-full items-center justify-between gap-2 rounded-[10px] px-2.5 py-2 text-left transition-colors"
                      style={{
                        backgroundColor: active
                          ? 'color-mix(in srgb, var(--sv-error) 16%, var(--sv-bg))'
                          : 'var(--sv-bg)',
                        border: `1px solid ${active ? 'var(--sv-error)' : 'var(--sv-card-border)'}`,
                      }}
                    >
                      <div className="flex min-w-0 items-center gap-2">
                        <PlayerAvatar name={m.name} colorHex={m.avatarColorHex} size={26} />
                        <div className="min-w-0">
                          <div className="truncate text-[12px] font-semibold">
                            {m.name} {m.uid === state.currentUserId ? '(Você)' : ''}
                          </div>
                          <div className="font-mono-code text-[10px]" style={{ color: 'var(--sv-on-surface-variant)' }}>
                            {impact.accountCount} conta(s) · {total} jogo(s) afetado(s)
                          </div>
                        </div>
                      </div>
                      <StatusPill
                        text={`${total}`}
                        color={active ? '#F38BA8' : '#94A3B8'}
                      />
                    </button>
                  );
                })}
              </div>
              {selectedPlayer && (
                <button
                  type="button"
                  disabled={
                    runningDanger ||
                    selectedPlayerImpact.deleteCount + selectedPlayerImpact.unlinkCount === 0
                  }
                  onClick={() =>
                    setPendingConfirm({
                      type: 'PLAYER',
                      uid: selectedPlayer.uid,
                      name: selectedPlayer.name,
                      deleteCount: selectedPlayerImpact.deleteCount,
                      unlinkCount: selectedPlayerImpact.unlinkCount,
                    })
                  }
                  className="flex h-9 w-full items-center justify-center gap-1.5 rounded-[10px] text-[12px] font-bold disabled:opacity-45"
                  style={{
                    border: '1px solid var(--sv-error)',
                    backgroundColor: 'color-mix(in srgb, var(--sv-error) 14%, transparent)',
                    color: 'var(--sv-error)',
                  }}
                >
                  <UserMinus className="h-3.5 w-3.5" />
                  Resetar jogos de {selectedPlayer.name} (
                  {selectedPlayerImpact.deleteCount + selectedPlayerImpact.unlinkCount})
                </button>
              )}
            </div>
          )}

          {/* Aba 3: Sair / Excluir Família */}
          {dangerTab === 'FAMILY' && (
            <div className="flex flex-col gap-2">
              {members.length > 1 && (
                <button
                  type="button"
                  disabled={runningDanger}
                  onClick={() => setPendingConfirm({ type: 'LEAVE_FAMILY' })}
                  className="flex h-9 w-full items-center justify-center gap-1.5 rounded-[10px] text-[12px] font-semibold disabled:opacity-45"
                  style={{
                    border: '1px solid color-mix(in srgb, var(--sv-error) 60%, transparent)',
                    backgroundColor: 'var(--sv-bg)',
                    color: 'var(--sv-error)',
                  }}
                >
                  <LogOut className="h-3.5 w-3.5" />
                  Sair da Família
                </button>
              )}
              {isAdmin && (
                <button
                  type="button"
                  disabled={runningDanger}
                  onClick={() => setPendingConfirm({ type: 'DELETE_FAMILY' })}
                  className="flex h-9 w-full items-center justify-center gap-1.5 rounded-[10px] text-[12px] font-bold disabled:opacity-45"
                  style={{
                    border: '1px solid var(--sv-error)',
                    backgroundColor: 'color-mix(in srgb, var(--sv-error) 20%, transparent)',
                    color: 'var(--sv-error)',
                  }}
                >
                  <Trash2 className="h-3.5 w-3.5" />
                  Excluir Família Permanentemente
                </button>
              )}
              {!isAdmin && members.length <= 1 && (
                <div className="text-[11px]" style={{ color: 'var(--sv-on-surface-variant)' }}>
                  Apenas administradores podem excluir a família.
                </div>
              )}
            </div>
          )}

          {/* Confirmação explícita */}
          {pendingConfirm && (
            <div
              className="flex flex-col gap-2 rounded-[12px] p-2.5"
              style={{
                backgroundColor: 'var(--sv-error-container)',
                border: '1px solid var(--sv-error)',
                color: 'var(--sv-on-error-container)',
              }}
            >
              <div className="text-[11.5px] font-bold">
                {pendingConfirm.type === 'PLATFORM' &&
                  `Confirmar reset de ${pendingConfirm.label}?`}
                {pendingConfirm.type === 'PLAYER' &&
                  `Confirmar reset dos jogos de ${pendingConfirm.name}?`}
                {pendingConfirm.type === 'LEAVE_FAMILY' && `Sair de "${family.name}"?`}
                {pendingConfirm.type === 'DELETE_FAMILY' &&
                  `Excluir "${family.name}" definitivamente?`}
              </div>
              <div className="text-[11px] leading-snug opacity-90">
                {pendingConfirm.type === 'PLATFORM' &&
                  (pendingConfirm.platform === 'ALL'
                    ? `Todos os ${pendingConfirm.deleteCount} jogo(s) do catálogo serão removidos para reimportação limpa.`
                    : `${pendingConfirm.deleteCount} jogo(s) exclusivo(s) serão removidos e ${pendingConfirm.unlinkCount} cópia(s) serão desvinculadas (demais plataformas mantidas).`)}
                {pendingConfirm.type === 'PLAYER' &&
                  `${pendingConfirm.deleteCount} jogo(s) exclusivo(s) de ${pendingConfirm.name} serão removidos e ${pendingConfirm.unlinkCount} cópia(s) serão desvinculadas (cópias dos amigos mantidas).`}
                {pendingConfirm.type === 'LEAVE_FAMILY' &&
                  'Você perderá acesso às contas, catálogo e chat desta família até receber um novo convite.'}
                {pendingConfirm.type === 'DELETE_FAMILY' &&
                  'Ação irreversível: código de convite, contas, catálogo, agenda, wishlists, rateios e chat serão removidos para todos os membros.'}
              </div>
              <div className="flex justify-end gap-2">
                <button
                  type="button"
                  disabled={runningDanger}
                  onClick={() => setPendingConfirm(null)}
                  className="rounded-[8px] px-2.5 py-1.5 text-[11px] font-semibold"
                  style={{ backgroundColor: 'var(--sv-bg)', color: 'var(--sv-on-surface)' }}
                >
                  Cancelar
                </button>
                <button
                  type="button"
                  disabled={runningDanger}
                  onClick={executePendingDanger}
                  className="inline-flex items-center gap-1 rounded-[8px] px-3 py-1.5 text-[11px] font-bold"
                  style={{ backgroundColor: 'var(--sv-error)', color: '#11111B' }}
                >
                  {runningDanger && <Loader2 className="h-3 w-3 animate-spin" />}
                  Confirmar
                </button>
              </div>
            </div>
          )}
        </div>
      </div>
    </SquadBottomSheet>
  );
};
