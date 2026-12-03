import React, { useEffect, useState } from 'react';
import {
  Compass,
  Gamepad2,
  Monitor,
  Search,
  Shield,
  Star,
  Trash2,
  Tv,
  X,
  type LucideIcon,
} from 'lucide-react';
import {
  ACCOUNT_RULE_PROFILES,
  type AccountRuleProfile,
  parseAccountRuleProfile,
} from '../types/models';
import { hexToRgba, pickCoverPalette } from '../theme/themes';

export const PlatformIcon: React.FC<{
  profile?: AccountRuleProfile | string;
  size?: number;
  color?: string;
}> = ({ profile, size = 15, color }) => {
  const p = parseAccountRuleProfile(profile);
  const tint = color ?? ACCOUNT_RULE_PROFILES[p].accentColor;
  if (p === 'STEAM_FAMILY') return <Monitor size={size} style={{ color: tint }} />;
  if (p === 'STREAMING_POOL') return <Tv size={size} style={{ color: tint }} />;
  return <Gamepad2 size={size} style={{ color: tint }} />;
};

export const SquadCard: React.FC<{
  children: React.ReactNode;
  highlightBorder?: string | null;
  className?: string;
  onClick?: () => void;
}> = ({ children, highlightBorder, className = '', onClick }) => (
  <div
    onClick={onClick}
    className={`w-full rounded-[16px] p-3.5 transition-all ${onClick ? 'cursor-pointer hover:-translate-y-[1px] hover:brightness-105' : ''} ${className}`}
    style={{
      backgroundColor: 'var(--sv-surface)',
      border: `1px solid ${highlightBorder ?? 'var(--sv-card-border)'}`,
    }}
  >
    {children}
  </div>
);

export const DesktopKpiCard: React.FC<{
  icon: LucideIcon;
  label: string;
  value: string;
  subtitle?: string;
  accentColor?: string;
}> = ({ icon: Icon, label, value, subtitle, accentColor }) => {
  const col = accentColor ?? 'var(--sv-primary)';
  return (
    <div
      className="flex items-center gap-3 rounded-[15px] px-3.5 py-3"
      style={{
        backgroundColor: 'var(--sv-surface)',
        border: '1px solid var(--sv-card-border)',
      }}
    >
      <div
        className="flex h-10 w-10 shrink-0 items-center justify-center rounded-[12px]"
        style={{
          backgroundColor: col.startsWith('#') ? hexToRgba(col, 0.16) : 'var(--sv-primary-container)',
          color: col,
        }}
      >
        <Icon className="h-5 w-5" />
      </div>
      <div className="min-w-0">
        <div className="font-mono-code truncate text-[10px] uppercase tracking-wider" style={{ color: 'var(--sv-on-surface-variant)' }}>
          {label}
        </div>
        <div className="font-display truncate text-[18px] font-bold leading-tight" style={{ color: 'var(--sv-on-surface)' }}>
          {value}
        </div>
        {subtitle && (
          <div className="truncate text-[10.5px]" style={{ color: 'var(--sv-on-surface-variant)' }}>
            {subtitle}
          </div>
        )}
      </div>
    </div>
  );
};

export const StatusPill: React.FC<{
  text: string;
  color: string;
  className?: string;
}> = ({ text, color, className = '' }) => (
  <span
    className={`inline-flex items-center gap-1 rounded-[8px] px-2 py-[3px] text-[10.5px] font-semibold leading-tight whitespace-nowrap ${className}`}
    style={{
      backgroundColor: hexToRgba(color.startsWith('#') ? color : '#CBA6F7', 0.16),
      border: `1px solid ${hexToRgba(color.startsWith('#') ? color : '#CBA6F7', 0.35)}`,
      color,
    }}
  >
    {text}
  </span>
);

export const PlayerAvatar: React.FC<{
  name: string;
  colorHex?: string;
  size?: number;
  showOnlineDot?: boolean;
  badgeColor?: string;
}> = ({ name, colorHex = '#CBA6F7', size = 32, showOnlineDot = false, badgeColor }) => {
  const words = (name || 'J').trim().split(/\s+/).filter(Boolean);
  const initials =
    words.length >= 2
      ? `${words[0][0]}${words[1][0]}`.toUpperCase()
      : (words[0]?.slice(0, 1) || 'J').toUpperCase();
  const safeHex = colorHex?.startsWith('#') ? colorHex : '#CBA6F7';

  return (
    <div className="relative inline-flex shrink-0" style={{ width: size, height: size }}>
      <div
        className="flex h-full w-full items-center justify-center rounded-full font-bold"
        style={{
          backgroundColor: hexToRgba(safeHex, 0.24),
          border: `1.2px solid ${hexToRgba(safeHex, 0.55)}`,
          color: safeHex,
          fontSize: Math.max(10, Math.round(size * 0.38)),
        }}
      >
        {initials}
      </div>
      {showOnlineDot && (
        <span
          className="absolute -right-0.5 -bottom-0.5 rounded-full"
          style={{
            width: 9,
            height: 9,
            backgroundColor: 'var(--sv-status-available)',
            border: '1.5px solid var(--sv-bg)',
          }}
        />
      )}
      {badgeColor && (
        <span
          className="absolute -right-0.5 -bottom-0.5 rounded-full"
          style={{
            width: 13,
            height: 13,
            backgroundColor: badgeColor,
            border: '2px solid var(--sv-surface)',
          }}
        />
      )}
    </div>
  );
};

export const EmptyModuleState: React.FC<{
  icon: LucideIcon;
  title: string;
  subtitle: string;
  ctaLabel?: string;
  onCta?: () => void;
  extra?: React.ReactNode;
}> = ({ icon: Icon, title, subtitle, ctaLabel, onCta, extra }) => (
  <div
    className="mx-auto flex w-full max-w-[460px] flex-col items-center rounded-[20px] p-8 text-center"
    style={{
      backgroundColor: 'var(--sv-surface)',
      border: '1px solid var(--sv-card-border)',
    }}
  >
    <div
      className="mb-3.5 flex h-14 w-14 items-center justify-center rounded-[16px]"
      style={{ backgroundColor: 'var(--sv-primary-container)', color: 'var(--sv-primary)' }}
    >
      <Icon className="h-7 w-7" />
    </div>
    <h3 className="font-display text-[17px] font-bold" style={{ color: 'var(--sv-on-surface)' }}>
      {title}
    </h3>
    <p className="mt-1.5 text-[13px] leading-relaxed" style={{ color: 'var(--sv-on-surface-variant)' }}>
      {subtitle}
    </p>
    {ctaLabel && onCta && (
      <button
        type="button"
        onClick={onCta}
        className="mt-5 rounded-[12px] px-5 py-2.5 text-[13px] font-bold transition-opacity hover:opacity-90"
        style={{ backgroundColor: 'var(--sv-primary)', color: 'var(--sv-on-primary)' }}
      >
        {ctaLabel}
      </button>
    )}
    {extra && <div className="mt-3 w-full">{extra}</div>}
  </div>
);

export const SquadSearchBar: React.FC<{
  value: string;
  onChange: (val: string) => void;
  placeholder: string;
  className?: string;
}> = ({ value, onChange, placeholder, className = '' }) => (
  <div
    className={`flex h-10 items-center gap-2 rounded-[12px] px-3 transition-colors focus-within:border-[var(--sv-primary)] ${className}`}
    style={{
      backgroundColor: 'var(--sv-surface)',
      border: '1px solid var(--sv-card-border)',
    }}
  >
    <Search className="h-4 w-4 shrink-0" style={{ color: 'var(--sv-on-surface-variant)' }} />
    <input
      type="text"
      value={value}
      onChange={(e) => onChange(e.target.value)}
      placeholder={placeholder}
      className="w-full bg-transparent text-[13px] outline-none placeholder:opacity-60"
      style={{ color: 'var(--sv-on-surface)' }}
    />
    {value && (
      <button
        type="button"
        onClick={() => onChange('')}
        className="flex h-6 w-6 items-center justify-center rounded-full hover:bg-white/10"
        style={{ color: 'var(--sv-on-surface-variant)' }}
      >
        <X className="h-3.5 w-3.5" />
      </button>
    )}
  </div>
);

export const SquadSegmentedBar: React.FC<{
  items: string[];
  selectedIndex: number;
  onSelect: (index: number) => void;
  className?: string;
}> = ({ items, selectedIndex, onSelect, className = '' }) => (
  <div
    className={`inline-flex items-center gap-1 rounded-[12px] p-1 ${className}`}
    style={{
      backgroundColor: 'var(--sv-surface)',
      border: '1px solid var(--sv-card-border)',
    }}
  >
    {items.map((label, idx) => {
      const active = idx === selectedIndex;
      return (
        <button
          key={label}
          type="button"
          onClick={() => onSelect(idx)}
          className="rounded-[9px] px-3.5 py-1.5 text-[12.5px] font-semibold transition-all whitespace-nowrap"
          style={{
            backgroundColor: active ? 'var(--sv-primary-container)' : 'transparent',
            border: active
              ? '1px solid color-mix(in srgb, var(--sv-primary) 45%, transparent)'
              : '1px solid transparent',
            color: active ? 'var(--sv-primary)' : 'var(--sv-on-surface-variant)',
          }}
        >
          {label}
        </button>
      );
    })}
  </div>
);

export const FilterChip: React.FC<{
  label: string;
  selected: boolean;
  onClick: () => void;
  icon?: React.ReactNode;
  accentColor?: string;
  disabled?: boolean;
}> = ({ label, selected, onClick, icon, accentColor, disabled }) => (
  <button
    type="button"
    disabled={disabled}
    onClick={onClick}
    className="inline-flex shrink-0 items-center gap-1.5 rounded-[10px] px-3 py-1.5 text-[12px] font-semibold transition-all hover:brightness-110 disabled:opacity-45"
    style={{
      backgroundColor: selected
        ? accentColor
          ? hexToRgba(accentColor, 0.18)
          : 'var(--sv-primary-container)'
        : 'var(--sv-surface)',
      border: `1px solid ${
        selected
          ? accentColor
            ? hexToRgba(accentColor, 0.65)
            : 'color-mix(in srgb, var(--sv-primary) 65%, transparent)'
          : 'var(--sv-card-border)'
      }`,
      color: selected ? (accentColor ?? 'var(--sv-primary)') : 'var(--sv-on-surface-variant)',
    }}
  >
    {icon}
    <span>{label}</span>
  </button>
);

export const SwitchControl: React.FC<{
  checked: boolean;
  onChange: (next: boolean) => void;
}> = ({ checked, onChange }) => (
  <button
    type="button"
    role="switch"
    aria-checked={checked}
    onClick={() => onChange(!checked)}
    className="relative inline-flex h-6 w-11 shrink-0 items-center rounded-full transition-colors"
    style={{
      backgroundColor: checked ? 'var(--sv-primary)' : 'var(--sv-surface-elevated)',
      border: `1px solid ${checked ? 'var(--sv-primary)' : 'var(--sv-outline)'}`,
    }}
  >
    <span
      className="inline-block h-4 w-4 rounded-full transition-transform"
      style={{
        backgroundColor: checked ? 'var(--sv-on-primary)' : 'var(--sv-on-surface-variant)',
        transform: checked ? 'translateX(22px)' : 'translateX(3px)',
      }}
    />
  </button>
);

export const FormInput: React.FC<{
  label?: string;
  value: string;
  onChange: (val: string) => void;
  placeholder?: string;
  maxLength?: number;
  multiline?: boolean;
  rows?: number;
  type?: string;
  className?: string;
}> = ({
  label,
  value,
  onChange,
  placeholder,
  maxLength,
  multiline = false,
  rows = 3,
  type = 'text',
  className = '',
}) => (
  <div className={`flex flex-col gap-1 ${className}`}>
    {label && (
      <label className="text-[11.5px] font-semibold" style={{ color: 'var(--sv-on-surface-variant)' }}>
        {label}
      </label>
    )}
    {multiline ? (
      <textarea
        rows={rows}
        value={value}
        maxLength={maxLength}
        placeholder={placeholder}
        onChange={(e) => onChange(e.target.value)}
        className="w-full resize-none rounded-[12px] px-3 py-2 text-[13px] outline-none transition-colors focus:border-[var(--sv-primary)]"
        style={{
          backgroundColor: 'var(--sv-bg)',
          border: '1px solid var(--sv-outline)',
          color: 'var(--sv-on-surface)',
        }}
      />
    ) : (
      <input
        type={type}
        value={value}
        maxLength={maxLength}
        placeholder={placeholder}
        onChange={(e) => onChange(e.target.value)}
        className="h-10 w-full rounded-[12px] px-3 text-[13px] outline-none transition-colors focus:border-[var(--sv-primary)]"
        style={{
          backgroundColor: 'var(--sv-bg)',
          border: '1px solid var(--sv-outline)',
          color: 'var(--sv-on-surface)',
        }}
      />
    )}
  </div>
);

export const GameCoverArtwork: React.FC<{
  title: string;
  coverUrl?: string | null;
  className?: string;
  showBottomScrim?: boolean;
  watermarkSize?: number;
  children?: React.ReactNode;
}> = ({
  title,
  coverUrl,
  className = '',
  showBottomScrim = false,
  watermarkSize = 48,
  children,
}) => {
  const [imgFailed, setImgFailed] = useState(false);
  const palette = pickCoverPalette(title);
  const WatermarkIcon =
    palette.icon === 'shield'
      ? Shield
      : palette.icon === 'explore'
        ? Compass
        : palette.icon === 'gamepad'
          ? Gamepad2
          : Star;

  return (
    <div
      className={`relative overflow-hidden ${className}`}
      style={{
        background: `linear-gradient(135deg, ${hexToRgba(palette.start, 0.92)}, ${hexToRgba(palette.end, 0.98)})`,
      }}
    >
      <WatermarkIcon
        size={watermarkSize}
        className="pointer-events-none absolute right-3 top-1/2 -translate-y-1/2 opacity-15"
        style={{ color: '#FFFFFF' }}
      />
      {coverUrl && !imgFailed && (
        <img
          src={coverUrl}
          alt={title}
          onError={() => setImgFailed(true)}
          className="absolute inset-0 h-full w-full object-cover transition-transform duration-300 group-hover:scale-[1.03]"
          loading="lazy"
        />
      )}
      {showBottomScrim && (
        <div
          className="pointer-events-none absolute inset-0"
          style={{
            background:
              'linear-gradient(180deg, rgba(0,0,0,0.34) 0%, rgba(0,0,0,0.16) 44%, rgba(14,16,24,0.92) 100%)',
          }}
        />
      )}
      {children && <div className="relative z-10 h-full w-full">{children}</div>}
    </div>
  );
};

const MODAL_SIZE_CLASS = {
  sm: 'max-w-[440px]',
  md: 'max-w-[540px]',
  lg: 'max-w-[780px]',
  xl: 'max-w-[960px]',
} as const;

/**
 * Centered Desktop Dialog (with Escape-to-close & optional right-docked drawer mode).
 * Preserves the SquadBottomSheet export name for clean reuse across all screens/modals.
 */
export const SquadBottomSheet: React.FC<{
  title?: string;
  subtitle?: string;
  icon?: LucideIcon;
  iconTint?: string;
  headerContent?: React.ReactNode;
  footer?: React.ReactNode;
  onDismiss: () => void;
  fullHeight?: boolean;
  size?: 'sm' | 'md' | 'lg' | 'xl';
  drawerSide?: 'right';
  children: React.ReactNode;
}> = ({
  title,
  subtitle,
  icon: Icon,
  iconTint,
  headerContent,
  footer,
  onDismiss,
  fullHeight = false,
  size = 'md',
  drawerSide,
  children,
}) => {
  const tint = iconTint ?? 'var(--sv-primary)';

  useEffect(() => {
    const onKeyDown = (e: KeyboardEvent) => {
      if (e.key === 'Escape') onDismiss();
    };
    window.addEventListener('keydown', onKeyDown);
    return () => window.removeEventListener('keydown', onKeyDown);
  }, [onDismiss]);

  if (drawerSide === 'right') {
    return (
      <div
        className="fixed inset-0 top-9 z-50 flex justify-end anim-fade backdrop-blur-[2px]"
        style={{ backgroundColor: 'rgba(0, 0, 0, 0.5)' }}
        onClick={(e) => {
          if (e.target === e.currentTarget) onDismiss();
        }}
      >
        <div
          className="anim-drawer-right flex h-full w-[420px] max-w-[92vw] flex-col shadow-2xl"
          style={{
            backgroundColor: 'var(--sv-surface)',
            borderLeft: '1px solid var(--sv-card-border)',
          }}
        >
          <div
            className="flex items-center justify-between gap-2 px-4 py-3"
            style={{ borderBottom: '1px solid var(--sv-card-border)' }}
          >
            <div className="min-w-0 flex-1">{headerContent}</div>
            <button
              type="button"
              onClick={onDismiss}
              title="Fechar (Esc)"
              className="flex h-8 w-8 shrink-0 items-center justify-center rounded-lg hover:bg-white/10"
              style={{ color: 'var(--sv-on-surface-variant)' }}
            >
              <X className="h-4.5 w-4.5" />
            </button>
          </div>
          <div className="min-h-0 flex-1 overflow-hidden">{children}</div>
        </div>
      </div>
    );
  }

  return (
    <div
      className="fixed inset-0 top-9 z-50 flex items-center justify-center p-5 anim-fade backdrop-blur-[3px]"
      style={{ backgroundColor: 'rgba(0, 0, 0, 0.62)' }}
      onClick={(e) => {
        if (e.target === e.currentTarget) onDismiss();
      }}
    >
      <div
        className={`anim-modal flex w-full flex-col rounded-[20px] shadow-2xl ${MODAL_SIZE_CLASS[size]} ${fullHeight ? 'h-[85vh]' : 'max-h-[86vh]'}`}
        style={{
          backgroundColor: 'var(--sv-surface)',
          border: '1px solid var(--sv-card-border)',
        }}
      >
        <div
          className="flex items-center justify-between gap-3 px-5 py-4"
          style={{ borderBottom: '1px solid color-mix(in srgb, var(--sv-card-border) 70%, transparent)' }}
        >
          {headerContent ? (
            <div className="min-w-0 flex-1">{headerContent}</div>
          ) : (
            <div className="flex min-w-0 flex-1 items-center gap-3">
              {Icon && (
                <div
                  className="flex h-10 w-10 shrink-0 items-center justify-center rounded-[12px]"
                  style={{
                    backgroundColor: tint.startsWith('#') ? hexToRgba(tint, 0.16) : 'var(--sv-primary-container)',
                    border: `1px solid ${tint.startsWith('#') ? hexToRgba(tint, 0.35) : 'color-mix(in srgb, var(--sv-primary) 35%, transparent)'}`,
                    color: tint,
                  }}
                >
                  <Icon className="h-5 w-5" />
                </div>
              )}
              <div className="min-w-0">
                {title && (
                  <h3 className="font-display truncate text-[17px] font-bold" style={{ color: 'var(--sv-on-surface)' }}>
                    {title}
                  </h3>
                )}
                {subtitle && (
                  <p className="truncate text-[12px]" style={{ color: 'var(--sv-on-surface-variant)' }}>
                    {subtitle}
                  </p>
                )}
              </div>
            </div>
          )}
          <button
            type="button"
            onClick={onDismiss}
            title="Fechar (Esc)"
            className="flex h-8 w-8 shrink-0 items-center justify-center rounded-lg hover:bg-white/10"
            style={{ color: 'var(--sv-on-surface-variant)' }}
          >
            <X className="h-4.5 w-4.5" />
          </button>
        </div>

        <div className="flex-1 overflow-y-auto px-5 py-4">{children}</div>

        {footer && (
          <div
            className="flex items-center justify-end gap-2 px-5 py-3.5"
            style={{ borderTop: '1px solid var(--sv-card-border)' }}
          >
            {footer}
          </div>
        )}
      </div>
    </div>
  );
};

export const RichChatText: React.FC<{ text: string }> = ({ text }) => {
  const [revealed, setRevealed] = useState(false);
  const regex = /(\|\|[^|]+\|\||@[A-Za-z0-9_]+)/g;
  const parts = text.split(regex);
  const hasSpoiler = /\|\|[^|]+\|\|/.test(text);

  return (
    <div className="selectable text-[13px] leading-relaxed break-words">
      <div>
        {parts.map((part, idx) => {
          if (part.startsWith('||') && part.endsWith('||') && part.length > 4) {
            const inner = part.slice(2, -2);
            return (
              <span
                key={idx}
                onClick={(e) => {
                  e.stopPropagation();
                  setRevealed((r) => !r);
                }}
                className="cursor-pointer rounded px-1.5 py-0.5 transition-colors"
                style={{
                  backgroundColor: revealed
                    ? 'var(--sv-primary-container)'
                    : 'var(--sv-surface-elevated)',
                  color: revealed ? 'var(--sv-on-surface)' : 'transparent',
                }}
                title="Clique para revelar/ocultar spoiler"
              >
                {revealed ? inner : 'spoiler'}
              </span>
            );
          }
          if (part.startsWith('@') && part.length > 1) {
            return (
              <span
                key={idx}
                className="rounded px-1 font-semibold"
                style={{
                  backgroundColor: 'var(--sv-primary-container)',
                  color: 'var(--sv-primary)',
                }}
              >
                {part}
              </span>
            );
          }
          return <React.Fragment key={idx}>{part}</React.Fragment>;
        })}
      </div>
      {hasSpoiler && (
        <button
          type="button"
          onClick={(e) => {
            e.stopPropagation();
            setRevealed((r) => !r);
          }}
          className="mt-1 text-[10.5px] underline opacity-75"
          style={{ color: 'var(--sv-on-surface-variant)' }}
        >
          {revealed ? 'Clique para ocultar spoiler' : 'Contém ||spoiler|| — clique para revelar'}
        </button>
      )}
    </div>
  );
};

export const ConfirmDialog: React.FC<{
  title: string;
  message: string;
  confirmLabel?: string;
  destructive?: boolean;
  onConfirm: () => void | Promise<void>;
  onDismiss: () => void;
}> = ({ title, message, confirmLabel = 'Excluir', destructive = true, onConfirm, onDismiss }) => {
  const [busy, setBusy] = useState(false);

  return (
    <SquadBottomSheet
      size="sm"
      title={title}
      icon={Trash2}
      iconTint={destructive ? '#FB7185' : undefined}
      onDismiss={() => {
        if (!busy) onDismiss();
      }}
      footer={
        <>
          <button
            type="button"
            disabled={busy}
            onClick={onDismiss}
            className="rounded-[10px] px-3.5 py-2 text-[12.5px] font-semibold disabled:opacity-50"
            style={{ color: 'var(--sv-on-surface-variant)' }}
          >
            Cancelar
          </button>
          <button
            type="button"
            disabled={busy}
            onClick={async () => {
              setBusy(true);
              try {
                await onConfirm();
                onDismiss();
              } finally {
                setBusy(false);
              }
            }}
            className="rounded-[11px] px-4 py-2 text-[12.5px] font-bold disabled:opacity-50"
            style={{
              backgroundColor: destructive ? 'var(--sv-error)' : 'var(--sv-primary)',
              color: destructive ? 'var(--sv-on-error)' : 'var(--sv-on-primary)',
            }}
          >
            {busy ? 'Excluindo...' : confirmLabel}
          </button>
        </>
      }
    >
      <p className="text-[13px] leading-relaxed" style={{ color: 'var(--sv-on-surface-variant)' }}>
        {message}
      </p>
    </SquadBottomSheet>
  );
};
