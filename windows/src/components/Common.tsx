import React, { useState } from 'react';
import {
  Compass,
  Gamepad2,
  Monitor,
  Search,
  Shield,
  Star,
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
    className={`w-full rounded-[14px] p-3 transition-colors ${onClick ? 'cursor-pointer hover:brightness-105' : ''} ${className}`}
    style={{
      backgroundColor: 'var(--sv-surface)',
      border: `1px solid ${highlightBorder ?? 'var(--sv-card-border)'}`,
    }}
  >
    {children}
  </div>
);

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
    className="flex w-full flex-col items-center rounded-[18px] p-6 text-center"
    style={{
      backgroundColor: 'var(--sv-surface)',
      border: '1px solid var(--sv-card-border)',
    }}
  >
    <div
      className="mb-3 flex h-12 w-12 items-center justify-center rounded-[14px]"
      style={{ backgroundColor: 'var(--sv-primary-container)', color: 'var(--sv-primary)' }}
    >
      <Icon className="h-6 w-6" />
    </div>
    <h3 className="font-display text-[15px] font-semibold" style={{ color: 'var(--sv-on-surface)' }}>
      {title}
    </h3>
    <p className="mt-1 text-[12.5px] leading-relaxed" style={{ color: 'var(--sv-on-surface-variant)' }}>
      {subtitle}
    </p>
    {ctaLabel && onCta && (
      <button
        type="button"
        onClick={onCta}
        className="mt-4 rounded-[12px] px-4 py-2.5 text-[12.5px] font-semibold transition-opacity hover:opacity-90"
        style={{ backgroundColor: 'var(--sv-primary)', color: 'var(--sv-on-primary)' }}
      >
        {ctaLabel}
      </button>
    )}
    {extra && <div className="mt-2.5 w-full">{extra}</div>}
  </div>
);

export const SquadSearchBar: React.FC<{
  value: string;
  onChange: (val: string) => void;
  placeholder: string;
  className?: string;
}> = ({ value, onChange, placeholder, className = '' }) => (
  <div
    className={`flex h-[42px] items-center gap-2 rounded-[14px] px-3 ${className}`}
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
      className="w-full bg-transparent text-[12.5px] outline-none placeholder:opacity-60"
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
    className={`flex items-center gap-1 rounded-[14px] p-1 ${className}`}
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
          className="flex-1 rounded-[10px] px-2 py-1.5 text-[12px] font-semibold transition-all truncate"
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
    className="inline-flex shrink-0 items-center gap-1.5 rounded-[10px] px-2.5 py-1.5 text-[11.5px] font-semibold transition-all disabled:opacity-45"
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
      <label className="text-[11px] font-semibold" style={{ color: 'var(--sv-on-surface-variant)' }}>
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
        className="w-full resize-none rounded-[12px] px-3 py-2 text-[12.5px] outline-none transition-colors focus:border-[var(--sv-primary)]"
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
        className="h-10 w-full rounded-[12px] px-3 text-[12.5px] outline-none transition-colors focus:border-[var(--sv-primary)]"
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
  watermarkSize = 44,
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
        className="pointer-events-none absolute right-2 top-1/2 -translate-y-1/2 opacity-15"
        style={{ color: '#FFFFFF' }}
      />
      {coverUrl && !imgFailed && (
        <img
          src={coverUrl}
          alt={title}
          onError={() => setImgFailed(true)}
          className="absolute inset-0 h-full w-full object-cover"
          loading="lazy"
        />
      )}
      {showBottomScrim && (
        <div
          className="pointer-events-none absolute inset-0"
          style={{
            background:
              'linear-gradient(180deg, rgba(0,0,0,0.34) 0%, rgba(0,0,0,0.18) 42%, rgba(14,16,24,0.92) 100%)',
          }}
        />
      )}
      {children && <div className="relative z-10 h-full w-full">{children}</div>}
    </div>
  );
};

export const SquadBottomSheet: React.FC<{
  title?: string;
  subtitle?: string;
  icon?: LucideIcon;
  iconTint?: string;
  headerContent?: React.ReactNode;
  footer?: React.ReactNode;
  onDismiss: () => void;
  fullHeight?: boolean;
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
  children,
}) => {
  const tint = iconTint ?? 'var(--sv-primary)';
  return (
    <div
      className="fixed inset-0 z-50 flex flex-col justify-end anim-fade"
      style={{ backgroundColor: 'rgba(0, 0, 0, 0.66)' }}
      onClick={(e) => {
        if (e.target === e.currentTarget) onDismiss();
      }}
    >
      <div
        className={`anim-sheet flex w-full flex-col rounded-t-[26px] shadow-2xl ${fullHeight ? 'h-[88%]' : 'max-h-[86%]'}`}
        style={{
          backgroundColor: 'var(--sv-surface)',
          borderTop: '1px solid var(--sv-card-border)',
        }}
      >
        <div className="flex justify-center pt-2.5 pb-1">
          <div className="h-1 w-9 rounded-full opacity-40" style={{ backgroundColor: 'var(--sv-on-surface-variant)' }} />
        </div>

        <div className="flex items-center justify-between gap-2 px-4 pt-1 pb-3">
          {headerContent ? (
            <div className="min-w-0 flex-1">{headerContent}</div>
          ) : (
            <div className="flex min-w-0 flex-1 items-center gap-3">
              {Icon && (
                <div
                  className="flex h-10 w-10 shrink-0 items-center justify-center rounded-[13px]"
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
                  <h3 className="font-display truncate text-[16px] font-bold" style={{ color: 'var(--sv-on-surface)' }}>
                    {title}
                  </h3>
                )}
                {subtitle && (
                  <p className="truncate text-[11.5px]" style={{ color: 'var(--sv-on-surface-variant)' }}>
                    {subtitle}
                  </p>
                )}
              </div>
            </div>
          )}
          <button
            type="button"
            onClick={onDismiss}
            className="flex h-9 w-9 shrink-0 items-center justify-center rounded-full hover:bg-white/10"
            style={{ color: 'var(--sv-on-surface-variant)' }}
          >
            <X className="h-5 w-5" />
          </button>
        </div>

        <div className="flex-1 overflow-y-auto px-4 pb-4">{children}</div>

        {footer && (
          <div
            className="flex items-center justify-end gap-2 px-4 py-3"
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
    <div className="selectable text-[12.5px] leading-relaxed break-words">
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
          className="mt-1 text-[10px] underline opacity-75"
          style={{ color: 'var(--sv-on-surface-variant)' }}
        >
          {revealed ? 'Toque para ocultar spoiler' : 'Contém ||spoiler|| — toque para revelar'}
        </button>
      )}
    </div>
  );
};
