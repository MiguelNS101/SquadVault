import React from 'react';
import { Minus, Pin, PinOff, X } from 'lucide-react';
import { tauriBridge } from '../services/tauriBridge';

interface TitleBarProps {
  alwaysOnTop: boolean;
  onTogglePin: () => void;
  closeToTray: boolean;
  appVersion: string;
}

export const TitleBar: React.FC<TitleBarProps> = ({
  alwaysOnTop,
  onTogglePin,
  closeToTray,
  appVersion,
}) => {
  return (
    <div
      data-tauri-drag-region
      onMouseDown={(e) => {
        if ((e.target as HTMLElement).closest('button')) return;
        if (e.buttons === 1) {
          tauriBridge.startDragging().catch(() => {});
        }
      }}
      className="flex h-8 shrink-0 items-center justify-between px-2.5 select-none"
      style={{
        backgroundColor: 'var(--sv-bg)',
        borderBottom: '1px solid color-mix(in srgb, var(--sv-card-border) 55%, transparent)',
      }}
    >
      <div data-tauri-drag-region className="flex items-center gap-1.5 pointer-events-none">
        <img
          src="/assets/img_squadvault_icon.png"
          alt="SquadVault"
          className="h-4 w-4 rounded-[4px] object-cover"
        />
        <span className="font-display text-[11.5px] font-bold tracking-tight" style={{ color: 'var(--sv-on-bg)' }}>
          SquadVault
        </span>
        <span
          className="font-mono-code rounded px-1 py-0.5 text-[9px]"
          style={{
            backgroundColor: 'var(--sv-surface)',
            color: 'var(--sv-on-surface-variant)',
          }}
        >
          v{appVersion}
        </span>
      </div>

      <div className="flex items-center gap-0.5">
        <button
          type="button"
          onClick={onTogglePin}
          title={alwaysOnTop ? 'Desafixar do topo' : 'Fixar sempre no topo'}
          className="flex h-6 w-7 items-center justify-center rounded-md transition-colors hover:opacity-90"
          style={{
            backgroundColor: alwaysOnTop ? 'var(--sv-primary-container)' : 'transparent',
            color: alwaysOnTop ? 'var(--sv-primary)' : 'var(--sv-on-surface-variant)',
          }}
        >
          {alwaysOnTop ? <Pin className="h-3.5 w-3.5" /> : <PinOff className="h-3.5 w-3.5" />}
        </button>

        <button
          type="button"
          onClick={() => tauriBridge.minimizeWindow().catch(() => {})}
          title="Minimizar"
          className="flex h-6 w-7 items-center justify-center rounded-md transition-colors hover:bg-white/10"
          style={{ color: 'var(--sv-on-surface-variant)' }}
        >
          <Minus className="h-3.5 w-3.5" />
        </button>

        <button
          type="button"
          onClick={() => {
            if (closeToTray) tauriBridge.hideToTray().catch(() => {});
            else tauriBridge.quitApp().catch(() => {});
          }}
          title={closeToTray ? 'Fechar para a bandeja do sistema' : 'Fechar SquadVault'}
          className="flex h-6 w-7 items-center justify-center rounded-md transition-colors hover:bg-rose-500/20 hover:text-rose-400"
          style={{ color: 'var(--sv-on-surface-variant)' }}
        >
          <X className="h-3.5 w-3.5" />
        </button>
      </div>
    </div>
  );
};
