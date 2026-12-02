export type AppThemePresetId =
  | 'vault_dark'
  | 'amoled_black'
  | 'cyber_emerald'
  | 'night_ocean'
  | 'night_ruby'
  | 'modern_light';

export interface AppThemePreset {
  id: AppThemePresetId;
  displayName: string;
  subtitle: string;
  bgHex: string;
  surfaceHex: string;
  surfaceElevatedHex: string;
  accentHex: string;
  secondaryHex: string;
  isDark: boolean;
}

export const APP_THEME_PRESETS: AppThemePreset[] = [
  {
    id: 'vault_dark',
    displayName: 'Vault Escuro',
    subtitle: 'Padrão · Roxo Lavanda',
    bgHex: '#181926',
    surfaceHex: '#24273A',
    surfaceElevatedHex: '#2E324B',
    accentHex: '#CBA6F7',
    secondaryHex: '#5EEAD4',
    isDark: true,
  },
  {
    id: 'amoled_black',
    displayName: 'AMOLED Preto',
    subtitle: 'Contraste máximo OLED',
    bgHex: '#07080D',
    surfaceHex: '#12141F',
    surfaceElevatedHex: '#1B1F30',
    accentHex: '#C4B5FD',
    secondaryHex: '#38BDF8',
    isDark: true,
  },
  {
    id: 'cyber_emerald',
    displayName: 'Esmeralda Cyber',
    subtitle: 'Neon tático turquesa',
    bgHex: '#0C1517',
    surfaceHex: '#162428',
    surfaceElevatedHex: '#1F3339',
    accentHex: '#5EEAD4',
    secondaryHex: '#A7F3D0',
    isDark: true,
  },
  {
    id: 'night_ocean',
    displayName: 'Oceano Noturno',
    subtitle: 'Azul abissal cristalino',
    bgHex: '#0B1220',
    surfaceHex: '#152036',
    surfaceElevatedHex: '#1E2D4A',
    accentHex: '#7DD3FC',
    secondaryHex: '#93C5FD',
    isDark: true,
  },
  {
    id: 'night_ruby',
    displayName: 'Rubi Noturno',
    subtitle: 'Carmesim e rosa vibrante',
    bgHex: '#170F15',
    surfaceHex: '#261822',
    surfaceElevatedHex: '#362231',
    accentHex: '#FDA4AF',
    secondaryHex: '#FBBF24',
    isDark: true,
  },
  {
    id: 'modern_light',
    displayName: 'Claro Moderno',
    subtitle: 'Limpo diurno violeta',
    bgHex: '#F4F5FA',
    surfaceHex: '#FFFFFF',
    surfaceElevatedHex: '#EAECEF',
    accentHex: '#6D28D9',
    secondaryHex: '#0D9488',
    isDark: false,
  },
];

export function getThemePreset(id?: string | null): AppThemePreset {
  return APP_THEME_PRESETS.find((p) => p.id === id) ?? APP_THEME_PRESETS[0];
}

export function hexToRgba(hex: string, alpha: number): string {
  const clean = hex.replace('#', '').trim();
  if (clean.length !== 6) return `rgba(203, 166, 247, ${alpha})`;
  const r = parseInt(clean.slice(0, 2), 16);
  const g = parseInt(clean.slice(2, 4), 16);
  const b = parseInt(clean.slice(4, 6), 16);
  return `rgba(${r}, ${g}, ${b}, ${alpha})`;
}

export function applyThemeCssVars(preset: AppThemePreset): void {
  const root = document.documentElement;
  root.dataset.theme = preset.id;
  root.style.colorScheme = preset.isDark ? 'dark' : 'light';

  const vars: Record<string, string> = preset.isDark
    ? {
        '--sv-bg': preset.bgHex,
        '--sv-surface': preset.surfaceHex,
        '--sv-surface-elevated': preset.surfaceElevatedHex,
        '--sv-surface-low': preset.surfaceHex,
        '--sv-primary': preset.accentHex,
        '--sv-on-primary': '#12121A',
        '--sv-primary-container': hexToRgba(preset.accentHex, 0.18),
        '--sv-secondary': preset.secondaryHex,
        '--sv-on-secondary': '#0B1416',
        '--sv-secondary-container': hexToRgba(preset.secondaryHex, 0.16),
        '--sv-tertiary': '#FBBF24',
        '--sv-on-bg': '#F1F5F9',
        '--sv-on-surface': '#F1F5F9',
        '--sv-on-surface-variant': '#A6ADC8',
        '--sv-outline': '#3E445E',
        '--sv-outline-variant': '#2F3449',
        '--sv-card-border': '#363B54',
        '--sv-subtle-surface': hexToRgba(preset.surfaceElevatedHex, 0.65),
        '--sv-warning-banner': '#3D2E14',
        '--sv-success-container': '#11352B',
        '--sv-error': '#F87171',
        '--sv-on-error': '#2B0707',
        '--sv-error-container': '#451218',
        '--sv-on-error-container': '#FECACA',
        '--sv-status-available': '#34D399',
        '--sv-status-in-use': '#FBBF24',
        '--sv-status-offered': '#38BDF8',
        '--sv-status-urgent': '#FB7185',
        '--sv-status-offline': '#94A3B8',
      }
    : {
        '--sv-bg': preset.bgHex,
        '--sv-surface': preset.surfaceHex,
        '--sv-surface-elevated': preset.surfaceElevatedHex,
        '--sv-surface-low': preset.surfaceHex,
        '--sv-primary': preset.accentHex,
        '--sv-on-primary': '#FFFFFF',
        '--sv-primary-container': hexToRgba(preset.accentHex, 0.12),
        '--sv-secondary': preset.secondaryHex,
        '--sv-on-secondary': '#FFFFFF',
        '--sv-secondary-container': hexToRgba(preset.secondaryHex, 0.12),
        '--sv-tertiary': '#D97706',
        '--sv-on-bg': '#111827',
        '--sv-on-surface': '#111827',
        '--sv-on-surface-variant': '#4B5563',
        '--sv-outline': '#D1D5DB',
        '--sv-outline-variant': '#E5E7EB',
        '--sv-card-border': '#E2E5F0',
        '--sv-subtle-surface': '#F1F3F9',
        '--sv-warning-banner': '#FEF3C7',
        '--sv-success-container': '#D1FAE5',
        '--sv-error': '#DC2626',
        '--sv-on-error': '#FFFFFF',
        '--sv-error-container': '#FEE2E2',
        '--sv-on-error-container': '#991B1B',
        '--sv-status-available': '#059669',
        '--sv-status-in-use': '#D97706',
        '--sv-status-offered': '#0284C7',
        '--sv-status-urgent': '#E11D48',
        '--sv-status-offline': '#64748B',
      };

  for (const [k, v] of Object.entries(vars)) {
    root.style.setProperty(k, v);
  }
}

export interface CoverPalette {
  start: string;
  end: string;
  accent: string;
  icon: 'shield' | 'explore' | 'gamepad' | 'star';
}

export const COVER_PALETTES: CoverPalette[] = [
  { start: '#6B5A2E', end: '#1A1B26', accent: '#F2C94C', icon: 'shield' },
  { start: '#1F5D6B', end: '#131A26', accent: '#56CCF2', icon: 'shield' },
  { start: '#284687', end: '#131626', accent: '#7AA2F7', icon: 'explore' },
  { start: '#7B335E', end: '#191426', accent: '#F5C2E7', icon: 'explore' },
  { start: '#236E59', end: '#121C22', accent: '#A6E3A1', icon: 'gamepad' },
  { start: '#66388A', end: '#171326', accent: '#CBA6F7', icon: 'star' },
];

export function pickCoverPalette(title: string): CoverPalette {
  const lower = title.toLowerCase();
  let h = 0;
  for (let i = 0; i < lower.length; i++) {
    h = (Math.imul(31, h) + lower.charCodeAt(i)) | 0;
  }
  return COVER_PALETTES[Math.abs(h) % COVER_PALETTES.length];
}
