import React, { useEffect, useRef, useState } from 'react';
import { Check, CheckCircle2, ChevronDown, Play, Trophy, User, Users } from 'lucide-react';
import {
  GAME_STATUS_LABELS,
  type Family,
  type GameStatus,
  firstName,
  getMemberSnapshot,
} from '../types/models';
import { hexToRgba } from '../theme/themes';

export type PlayerScopeFilter =
  | { kind: 'all' }
  | { kind: 'mine' }
  | { kind: 'friends' }
  | { kind: 'specific'; uid: string };

export const PLAYER_SCOPE_ALL: PlayerScopeFilter = { kind: 'all' };

export function getPlayerAccentHex(family: Family, uid: string): string {
  return getMemberSnapshot(family, uid).avatarColorHex || '#CBA6F7';
}

export interface DesktopDropdownOption {
  value: string;
  label: string;
  dotColor?: string;
  badge?: string;
}

export const DesktopSelectDropdown: React.FC<{
  value: string;
  options: DesktopDropdownOption[];
  onChange: (value: string) => void;
  placeholder: string;
  icon?: React.ReactNode;
  activeAccent?: string;
  className?: string;
}> = ({ value, options, onChange, placeholder, icon, activeAccent, className = '' }) => {
  const [open, setOpen] = useState(false);
  const rootRef = useRef<HTMLDivElement>(null);

  useEffect(() => {
    if (!open) return;
    const onPointerDown = (e: MouseEvent) => {
      if (rootRef.current && !rootRef.current.contains(e.target as Node)) {
        setOpen(false);
      }
    };
    const onKeyDown = (e: KeyboardEvent) => {
      if (e.key === 'Escape') setOpen(false);
    };
    window.addEventListener('mousedown', onPointerDown);
    window.addEventListener('keydown', onKeyDown);
    return () => {
      window.removeEventListener('mousedown', onPointerDown);
      window.removeEventListener('keydown', onKeyDown);
    };
  }, [open]);

  const selected = options.find((o) => o.value === value);
  const isActive = Boolean(value && value !== 'ALL');
  const accent = selected?.dotColor || activeAccent;

  return (
    <div ref={rootRef} className={`relative inline-block ${className}`}>
      <button
        type="button"
        onClick={() => setOpen((o) => !o)}
        className="inline-flex h-10 items-center gap-2 rounded-[12px] px-3 text-[12px] font-semibold transition-all hover:brightness-110"
        style={{
          backgroundColor: isActive
            ? accent
              ? hexToRgba(accent, 0.16)
              : 'var(--sv-primary-container)'
            : 'var(--sv-surface)',
          border: `1px solid ${
            isActive
              ? accent
                ? hexToRgba(accent, 0.65)
                : 'color-mix(in srgb, var(--sv-primary) 65%, transparent)'
              : 'var(--sv-card-border)'
          }`,
          color: isActive ? (accent ?? 'var(--sv-primary)') : 'var(--sv-on-surface)',
        }}
      >
        {selected?.dotColor ? (
          <span className="h-2 w-2 shrink-0 rounded-full" style={{ backgroundColor: selected.dotColor }} />
        ) : (
          icon && <span className="shrink-0 opacity-80">{icon}</span>
        )}
        <span className="max-w-[155px] truncate">{selected ? selected.label : placeholder}</span>
        <ChevronDown
          className={`h-3.5 w-3.5 shrink-0 opacity-70 transition-transform ${open ? 'rotate-180' : ''}`}
        />
      </button>

      {open && (
        <div
          className="anim-fade absolute left-0 top-[calc(100%+6px)] z-40 max-h-[290px] min-w-[210px] overflow-y-auto rounded-[14px] p-1.5 shadow-2xl"
          style={{
            backgroundColor: 'var(--sv-surface-elevated, var(--sv-surface))',
            border: '1px solid var(--sv-card-border)',
          }}
        >
          {options.map((opt) => {
            const isSel = opt.value === value;
            return (
              <button
                key={opt.value}
                type="button"
                onClick={() => {
                  onChange(opt.value);
                  setOpen(false);
                }}
                className="flex w-full items-center justify-between gap-2 rounded-[10px] px-2.5 py-2 text-left text-[12px] font-semibold transition-colors hover:bg-white/10"
                style={{
                  backgroundColor: isSel
                    ? opt.dotColor
                      ? hexToRgba(opt.dotColor, 0.16)
                      : 'var(--sv-primary-container)'
                    : 'transparent',
                  color: isSel ? (opt.dotColor ?? 'var(--sv-primary)') : 'var(--sv-on-surface)',
                }}
              >
                <span className="flex min-w-0 items-center gap-2">
                  {opt.dotColor && (
                    <span
                      className="h-2.5 w-2.5 shrink-0 rounded-full"
                      style={{ backgroundColor: opt.dotColor }}
                    />
                  )}
                  <span className="truncate">{opt.label}</span>
                </span>
                <span className="flex shrink-0 items-center gap-1.5">
                  {opt.badge && (
                    <span
                      className="font-mono-code text-[10px] opacity-70"
                      style={{ color: 'var(--sv-on-surface-variant)' }}
                    >
                      {opt.badge}
                    </span>
                  )}
                  {isSel && <Check className="h-3.5 w-3.5 shrink-0" />}
                </span>
              </button>
            );
          })}
        </div>
      )}
    </div>
  );
};

export const PlayerScopeDropdown: React.FC<{
  family: Family;
  currentUserId: string;
  selected: PlayerScopeFilter;
  onSelect: (next: PlayerScopeFilter) => void;
  mineLabel?: string;
  showFriendsOption?: boolean;
}> = ({
  family,
  currentUserId,
  selected,
  onSelect,
  mineLabel = 'Meus',
  showFriendsOption = true,
}) => {
  const myProfile = getMemberSnapshot(family, currentUserId);
  const myColor = myProfile.avatarColorHex || '#CBA6F7';
  const otherMembers = family.memberUids.filter((u) => u !== currentUserId);

  const options: DesktopDropdownOption[] = [
    { value: 'ALL', label: 'Todos os jogadores' },
    { value: 'MINE', label: `${mineLabel} (${firstName(myProfile.name)})`, dotColor: myColor },
    ...(showFriendsOption && otherMembers.length > 0
      ? [{ value: 'FRIENDS', label: 'Apenas amigos' }]
      : []),
    ...otherMembers.map((mUid) => {
      const m = getMemberSnapshot(family, mUid);
      return {
        value: `UID:${mUid}`,
        label: firstName(m.name),
        dotColor: m.avatarColorHex || '#CBA6F7',
      };
    }),
  ];

  const currentValue =
    selected.kind === 'all'
      ? 'ALL'
      : selected.kind === 'mine'
        ? 'MINE'
        : selected.kind === 'friends'
          ? 'FRIENDS'
          : `UID:${selected.uid}`;

  return (
    <DesktopSelectDropdown
      value={currentValue}
      options={options}
      placeholder="Jogador"
      icon={<Users className="h-3.5 w-3.5" />}
      onChange={(val) => {
        if (val === 'ALL') onSelect({ kind: 'all' });
        else if (val === 'MINE') onSelect({ kind: 'mine' });
        else if (val === 'FRIENDS') onSelect({ kind: 'friends' });
        else if (val.startsWith('UID:')) onSelect({ kind: 'specific', uid: val.slice(4) });
      }}
    />
  );
};

export const PlayerColorBadge: React.FC<{
  name: string;
  colorHex: string;
  prefix?: string;
  suffix?: string;
  compact?: boolean;
}> = ({ name, colorHex, prefix, suffix, compact = false }) => {
  const short = firstName(name);
  const label = [prefix, short].filter(Boolean).join(' ') + (suffix ? ` · ${suffix}` : '');
  const accent = colorHex || '#CBA6F7';

  return (
    <span
      className={`inline-flex max-w-full items-center gap-1.5 rounded-full font-semibold ${
        compact ? 'px-2 py-0.5 text-[10px]' : 'px-2.5 py-0.5 text-[11px]'
      }`}
      style={{
        backgroundColor: hexToRgba(accent, 0.14),
        border: `1px solid ${hexToRgba(accent, 0.52)}`,
        color: 'var(--sv-on-surface)',
      }}
    >
      <span
        className={`shrink-0 rounded-full ${compact ? 'h-1.5 w-1.5' : 'h-2 w-2'}`}
        style={{ backgroundColor: accent }}
      />
      <span className="truncate">{label}</span>
    </span>
  );
};

export const MemberStatusPill: React.FC<{
  memberName: string;
  colorHex: string;
  status: GameStatus;
  rating?: number;
  isMe?: boolean;
}> = ({ memberName, colorHex, status, rating = 0, isMe = false }) => {
  const accent = colorHex || '#CBA6F7';
  const short = isMe ? 'Você' : firstName(memberName);
  const statusTint =
    status === 'PLATINADO' ? '#F2C94C' : status === 'ZERADO' ? '#34D399' : accent;

  return (
    <span
      className="inline-flex max-w-full items-center gap-1 rounded-full px-2 py-0.5 text-[10.5px] font-semibold"
      style={{
        backgroundColor: hexToRgba(accent, 0.14),
        border: `1px solid ${hexToRgba(accent, 0.55)}`,
        color: 'var(--sv-on-surface)',
      }}
    >
      <span className="h-1.5 w-1.5 shrink-0 rounded-full" style={{ backgroundColor: accent }} />
      {status === 'PLATINADO' ? (
        <Trophy className="h-3 w-3 shrink-0" style={{ color: statusTint }} />
      ) : status === 'ZERADO' ? (
        <CheckCircle2 className="h-3 w-3 shrink-0" style={{ color: statusTint }} />
      ) : (
        <Play className="h-3 w-3 shrink-0" style={{ color: statusTint }} />
      )}
      <span className="truncate">
        {short} · {GAME_STATUS_LABELS[status]}
        {rating > 0 ? ` ★${rating}` : ''}
      </span>
    </span>
  );
};

export const PlayerFilterBar: React.FC<{
  family: Family;
  currentUserId: string;
  selected: PlayerScopeFilter;
  onSelect: (next: PlayerScopeFilter) => void;
  showFriendsOption?: boolean;
  mineLabel?: string;
}> = ({
  family,
  currentUserId,
  selected,
  onSelect,
  showFriendsOption = true,
  mineLabel = 'Meus',
}) => {
  const myProfile = getMemberSnapshot(family, currentUserId);
  const myColor = myProfile.avatarColorHex || '#CBA6F7';
  const otherMembers = family.memberUids.filter((u) => u !== currentUserId);

  const allSelected = selected.kind === 'all';
  const mineSelected = selected.kind === 'mine';
  const friendsSelected = selected.kind === 'friends';

  return (
    <div className="no-scrollbar flex flex-wrap items-center gap-1.5 pb-0.5">
      <button
        type="button"
        onClick={() => onSelect({ kind: 'all' })}
        className="inline-flex shrink-0 items-center gap-1 rounded-[10px] px-2.5 py-1.5 text-[11.5px] font-semibold transition-colors"
        style={{
          backgroundColor: allSelected ? 'var(--sv-primary-container)' : 'var(--sv-surface)',
          border: allSelected
            ? '1px solid color-mix(in srgb, var(--sv-primary) 70%, transparent)'
            : '1px solid var(--sv-card-border)',
          color: allSelected ? 'var(--sv-primary)' : 'var(--sv-on-surface)',
        }}
      >
        Todos
      </button>

      <button
        type="button"
        onClick={() => onSelect(mineSelected ? { kind: 'all' } : { kind: 'mine' })}
        className="inline-flex shrink-0 items-center gap-1.5 rounded-[10px] px-2.5 py-1.5 text-[11.5px] font-semibold transition-colors"
        style={{
          backgroundColor: mineSelected ? hexToRgba(myColor, 0.22) : 'var(--sv-surface)',
          border: `1px solid ${hexToRgba(myColor, mineSelected ? 0.85 : 0.38)}`,
          color: mineSelected ? myColor : 'var(--sv-on-surface)',
        }}
      >
        <span className="h-2 w-2 rounded-full" style={{ backgroundColor: myColor }} />
        <User className="h-3 w-3" style={{ color: mineSelected ? myColor : 'var(--sv-on-surface-variant)' }} />
        {mineLabel}
      </button>

      {showFriendsOption && otherMembers.length > 0 && (
        <button
          type="button"
          onClick={() => onSelect(friendsSelected ? { kind: 'all' } : { kind: 'friends' })}
          className="inline-flex shrink-0 items-center gap-1.5 rounded-[10px] px-2.5 py-1.5 text-[11.5px] font-semibold transition-colors"
          style={{
            backgroundColor: friendsSelected
              ? 'color-mix(in srgb, var(--sv-secondary) 20%, transparent)'
              : 'var(--sv-surface)',
            border: friendsSelected
              ? '1px solid color-mix(in srgb, var(--sv-secondary) 75%, transparent)'
              : '1px solid var(--sv-card-border)',
            color: friendsSelected ? 'var(--sv-secondary)' : 'var(--sv-on-surface)',
          }}
        >
          <Users className="h-3.5 w-3.5" />
          Amigos
        </button>
      )}

      {otherMembers.map((memberUid) => {
        const member = getMemberSnapshot(family, memberUid);
        const color = member.avatarColorHex || '#CBA6F7';
        const isSelected = selected.kind === 'specific' && selected.uid === memberUid;
        return (
          <button
            key={memberUid}
            type="button"
            onClick={() =>
              onSelect(isSelected ? { kind: 'all' } : { kind: 'specific', uid: memberUid })
            }
            className="inline-flex shrink-0 items-center gap-1.5 rounded-[10px] px-2.5 py-1.5 text-[11.5px] font-semibold transition-colors"
            style={{
              backgroundColor: hexToRgba(color, isSelected ? 0.24 : 0.08),
              border: `${isSelected ? '1.5px' : '1px'} solid ${hexToRgba(color, isSelected ? 0.95 : 0.45)}`,
              color: isSelected ? color : 'var(--sv-on-surface)',
            }}
          >
            <span className="h-2 w-2 rounded-full" style={{ backgroundColor: color }} />
            {firstName(member.name)}
          </button>
        );
      })}
    </div>
  );
};
