import React, { useEffect, useState } from 'react';
import { Copy, Minus, Pin, PinOff, Square, X } from 'lucide-react';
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
  const [maximized, setMaximized] = useState(false);

  useEffect(() => {
    tauriBridge.isMaximizedWindow().then(setMaximized).catch(() => {});
  }, []);

  const handleToggleMaximize = async () => {
    const next = await tauriBridge.toggleMaximizeWindow().catch(() => maximized);
    setMaximized(next);
  };

  return (
    <div
      data-tauri-drag-region
      onMouseDown={(e) => {
        if ((e.target as HTMLElement).closest('button')) return;
        if (e.buttons === 1 && e.detail === 1) {
          tauriBridge.startDragging().catch(() => {});
        }
      }}
      onDoubleClick={(e) => {
        if ((e.target as HTMLElement).closest('button')) return;
        handleToggleMaximize();
      }}
      className="flex h-9 shrink-0 items-center justify-between px-3 select-none"
      style={{
        backgroundColor: 'var(--sv-bg)',
        borderBottom: '1px solid color-mix(in srgb, var(--sv-card-border) 65%, transparent)',
      }}
    >
      <div data-tauri-drag-region className="pointer-events-none flex items-center gap-2">
        <img
          src="/assets/img_squadvault_icon.png"
          alt="SquadVault"
          className="h-4.5 w-4.5 rounded-[5px] object-cover"
        />
        <span className="font-display text-[12.5px] font-bold tracking-tight" style={{ color: 'var(--sv-on-bg)' }}>
          SquadVault
        </span>
        <span
          className="font-mono-code rounded px-1.5 py-0.5 text-[9.5px]"
          style={{
            backgroundColor: 'var(--sv-surface)',
            color: 'var(--sv-on-surface-variant)',
          }}
        >
          Windows · v{appVersion}
        </span>
      </div>

      <div className="flex items-center gap-1">
        <button
          type="button"
          onClick={onTogglePin}
          title={alwaysOnTop ? 'Desafixar do topo' : 'Fixar sempre no topo'}
          className="inline-flex h-7 items-center gap-1 rounded-md px-2 text-[11px] font-semibold transition-colors hover:opacity-90"
          style={{
            backgroundColor: alwaysOnTop ? 'var(--sv-primary-container)' : 'transparent',
            color: alwaysOnTop ? 'var(--sv-primary)' : 'var(--sv-on-surface-variant)',
          }}
        >
          {alwaysOnTop ? <Pin className="h-3.5 w-3.5" /> : <PinOff className="h-3.5 w-3.5" />}
          <span className="hidden sm:inline">{alwaysOnTop ? 'Fixado' : 'Fixar'}</span>
        </button>

        <div className="mx-0.5 h-3.5 w-px" style={{ backgroundColor: 'var(--sv-card-border)' }} />

        <button
          type="button"
          onClick={() => tauriBridge.minimizeWindow().catch(() => {})}
          title="Minimizar"
          className="flex h-7 w-8 items-center justify-center rounded-md transition-colors hover:bg-white/10"
          style={{ color: 'var(--sv-on-surface-variant)' }}
        >
          <Minus className="h-3.5 w-3.5" />
        </button>

        <button
          type="button"
          onClick={handleToggleMaximize}
          title={maximized ? 'Restaurar janela' : 'Maximizar janela'}
          className="flex h-7 w-8 items-center justify-center rounded-md transition-colors hover:bg-white/10"
          style={{ color: 'var(--sv-on-surface-variant)' }}
        >
          {maximized ? <Copy className="h-3 w-3 rotate-90" /> : <Square className="h-3 w-3" />}
        </button>

        <button
          type="button"
          onClick={() => {
            if (closeToTray) tauriBridge.hideToTray().catch(() => {});
            else tauriBridge.quitApp().catch(() => {});
          }}
          title={closeToTray ? 'Fechar para a bandeja do sistema' : 'Fechar SquadVault'}
          className="flex h-7 w-8 items-center justify-center rounded-md transition-colors hover:bg-rose-500/20 hover:text-rose-400"
          style={{ color: 'var(--sv-on-surface-variant)' }}
        >
          <X className="h-4 w-4" />
        </button>
      </div>
    </div>
  );
};
