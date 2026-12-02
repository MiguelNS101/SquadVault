import React, { useEffect, useState } from 'react';
import { Clock, Loader2, RefreshCw, TrendingDown, Users } from 'lucide-react';
import { formatBrlCents } from '../domain/settlementEngine';
import {
  gameInsightsClient,
  type GameInsights,
  type ItadPriceHistoryPoint,
} from '../services/remoteClients';
import { GameCoverArtwork, SquadBottomSheet, StatusPill } from './Common';

function formatHours(h: number): string {
  return Number.isInteger(h) ? `${h}h` : `${h.toFixed(1).replace('.', ',')}h`;
}

function formatMonthYear(iso?: string | null): string {
  if (!iso || iso.length < 7) return '';
  const [y, m] = iso.slice(0, 7).split('-');
  const months = ['Jan', 'Fev', 'Mar', 'Abr', 'Mai', 'Jun', 'Jul', 'Ago', 'Set', 'Out', 'Nov', 'Dez'];
  const idx = Math.max(0, Math.min(11, Number(m) - 1));
  return `${months[idx]}/${y.slice(-2)}`;
}

const PriceHistoryChart: React.FC<{ history: ItadPriceHistoryPoint[] }> = ({ history }) => {
  if (history.length < 2) return null;
  const prices = history.map((h) => h.priceCents);
  const minP = Math.min(...prices);
  const maxP = Math.max(...prices);
  const range = Math.max(1, maxP - minP);

  const w = 320;
  const h = 88;
  const padX = 8;
  const padY = 10;
  const plotW = w - padX * 2;
  const plotH = h - padY * 2;

  const coords = history.map((pt, i) => {
    const x = padX + (i / (history.length - 1)) * plotW;
    const y = padY + plotH - ((pt.priceCents - minP) / range) * plotH;
    return { x, y, pt };
  });

  let minIdx = 0;
  for (let i = 1; i < history.length; i++) {
    if (history[i].priceCents < history[minIdx].priceCents) minIdx = i;
  }

  const linePath = coords.map((c, i) => `${i === 0 ? 'M' : 'L'} ${c.x.toFixed(1)} ${c.y.toFixed(1)}`).join(' ');
  const areaPath = `${linePath} L ${coords[coords.length - 1].x.toFixed(1)} ${(h - padY).toFixed(1)} L ${coords[0].x.toFixed(1)} ${(h - padY).toFixed(1)} Z`;

  return (
    <div className="mt-2.5">
      <div className="mb-1 flex items-center justify-between text-[10px]" style={{ color: 'var(--sv-on-surface-variant)' }}>
        <span>Últimos 12 meses</span>
        <span className="font-mono-code">
          Mín {formatBrlCents(minP)} · Máx {formatBrlCents(maxP)}
        </span>
      </div>
      <svg viewBox={`0 0 ${w} ${h}`} className="h-[88px] w-full overflow-visible">
        <defs>
          <linearGradient id="svPriceFill" x1="0" y1="0" x2="0" y2="1">
            <stop offset="0%" stopColor="var(--sv-primary)" stopOpacity="0.32" />
            <stop offset="100%" stopColor="var(--sv-primary)" stopOpacity="0.02" />
          </linearGradient>
        </defs>
        {[0, 0.5, 1].map((r) => {
          const y = padY + r * plotH;
          return (
            <line
              key={r}
              x1={padX}
              x2={w - padX}
              y1={y}
              y2={y}
              stroke="var(--sv-card-border)"
              strokeDasharray="3 3"
              strokeWidth="0.8"
            />
          );
        })}
        <path d={areaPath} fill="url(#svPriceFill)" />
        <path d={linePath} fill="none" stroke="var(--sv-primary)" strokeWidth="2.2" strokeLinejoin="round" />
        {/* Lowest historic point */}
        <circle
          cx={coords[minIdx].x}
          cy={coords[minIdx].y}
          r="6.5"
          fill="var(--sv-status-available)"
          opacity="0.24"
        />
        <circle cx={coords[minIdx].x} cy={coords[minIdx].y} r="3.4" fill="var(--sv-status-available)" />
        {/* Latest point */}
        <circle
          cx={coords[coords.length - 1].x}
          cy={coords[coords.length - 1].y}
          r="3.2"
          fill="var(--sv-primary)"
        />
      </svg>
      <div className="flex justify-between font-mono-code text-[9.5px]" style={{ color: 'var(--sv-on-surface-variant)' }}>
        <span>{formatMonthYear(history[0].timestamp)}</span>
        <span>{formatMonthYear(history[history.length - 1].timestamp)}</span>
      </div>
    </div>
  );
};

export const GameInsightsSection: React.FC<{
  title: string;
  platform?: string | null;
  steamAppId?: string | null;
  showEmptyState?: boolean;
}> = ({ title, platform, steamAppId, showEmptyState = false }) => {
  const [insights, setInsights] = useState<GameInsights | null>(null);
  const [loading, setLoading] = useState(true);

  const load = async (force = false) => {
    setLoading(true);
    try {
      const data = await gameInsightsClient.fetchInsights(title, platform, steamAppId, force);
      setInsights(data);
    } finally {
      setLoading(false);
    }
  };

  useEffect(() => {
    load(false);
  }, [title, platform, steamAppId]);

  if (loading) {
    return (
      <div
        className="flex items-center gap-2.5 rounded-[14px] p-3 text-[12px]"
        style={{ backgroundColor: 'var(--sv-bg)', border: '1px solid var(--sv-card-border)', color: 'var(--sv-on-surface-variant)' }}
      >
        <Loader2 className="h-4 w-4 animate-spin" style={{ color: 'var(--sv-primary)' }} />
        <span>Buscando jogadores ao vivo, tempo e histórico de preços...</span>
      </div>
    );
  }

  if (!insights || !insights.hasAnyData) {
    if (!showEmptyState) return null;
    return (
      <div
        className="flex items-center justify-between rounded-[14px] p-3 text-[12px]"
        style={{ backgroundColor: 'var(--sv-bg)', border: '1px solid var(--sv-card-border)', color: 'var(--sv-on-surface-variant)' }}
      >
        <span>Sem dados de insights disponíveis para este título.</span>
        <button type="button" onClick={() => load(true)} className="rounded-lg p-1.5 hover:bg-white/10">
          <RefreshCw className="h-4 w-4" />
        </button>
      </div>
    );
  }

  return (
    <div className="flex flex-col gap-2.5">
      {/* 1. Steam Live Players */}
      {insights.steamPlayers && (
        <div
          className="flex items-center justify-between rounded-[14px] px-3 py-2.5"
          style={{
            backgroundColor: 'rgba(52, 211, 153, 0.12)',
            border: '1px solid rgba(52, 211, 153, 0.4)',
          }}
        >
          <div className="flex items-center gap-2.5">
            <span className="h-2.5 w-2.5 animate-pulse rounded-full" style={{ backgroundColor: 'var(--sv-status-available)' }} />
            <Users className="h-4 w-4" style={{ color: 'var(--sv-status-available)' }} />
            <div>
              <div className="text-[13px] font-bold" style={{ color: 'var(--sv-status-available)' }}>
                {insights.steamPlayers.playerCount.toLocaleString('pt-BR')} jogando agora
              </div>
              <div className="text-[10.5px]" style={{ color: 'var(--sv-on-surface-variant)' }}>
                Jogadores ao vivo na Steam
              </div>
            </div>
          </div>
          <button
            type="button"
            onClick={() => load(true)}
            className="flex h-7 w-7 items-center justify-center rounded-lg hover:bg-white/10"
            style={{ color: 'var(--sv-status-available)' }}
          >
            <RefreshCw className="h-3.5 w-3.5" />
          </button>
        </div>
      )}

      {/* 2. IGDB Time to Beat */}
      {insights.timeToBeat?.hasAnyTime && (
        <div
          className="rounded-[14px] p-3"
          style={{ backgroundColor: 'var(--sv-bg)', border: '1px solid var(--sv-card-border)' }}
        >
          <div className="mb-2 flex items-center justify-between">
            <div className="flex items-center gap-1.5 text-[12.5px] font-bold" style={{ color: 'var(--sv-on-surface)' }}>
              <Clock className="h-4 w-4" style={{ color: 'var(--sv-primary)' }} />
              Tempo para Zerar
            </div>
            <span className="font-mono-code text-[10px]" style={{ color: 'var(--sv-on-surface-variant)' }}>
              {insights.timeToBeat.count} jogadores · IGDB
            </span>
          </div>
          <div className="grid grid-cols-3 gap-2">
            {insights.timeToBeat.hastilyHours !== null && (
              <div className="rounded-[10px] p-2 text-center" style={{ backgroundColor: 'var(--sv-surface)' }}>
                <div className="font-display text-[15px] font-bold" style={{ color: 'var(--sv-status-available)' }}>
                  {formatHours(insights.timeToBeat.hastilyHours)}
                </div>
                <div className="text-[10px]" style={{ color: 'var(--sv-on-surface-variant)' }}>
                  História
                </div>
              </div>
            )}
            {insights.timeToBeat.normallyHours !== null && (
              <div className="rounded-[10px] p-2 text-center" style={{ backgroundColor: 'var(--sv-surface)' }}>
                <div className="font-display text-[15px] font-bold" style={{ color: 'var(--sv-primary)' }}>
                  {formatHours(insights.timeToBeat.normallyHours)}
                </div>
                <div className="text-[10px]" style={{ color: 'var(--sv-on-surface-variant)' }}>
                  Com Extras
                </div>
              </div>
            )}
            {insights.timeToBeat.completelyHours !== null && (
              <div className="rounded-[10px] p-2 text-center" style={{ backgroundColor: 'var(--sv-surface)' }}>
                <div className="font-display text-[15px] font-bold" style={{ color: '#F2C94C' }}>
                  {formatHours(insights.timeToBeat.completelyHours)}
                </div>
                <div className="text-[10px]" style={{ color: 'var(--sv-on-surface-variant)' }}>
                  100% / Platina
                </div>
              </div>
            )}
          </div>
        </div>
      )}

      {/* 3. ITAD Price History */}
      {insights.itad && (
        <div
          className="rounded-[14px] p-3"
          style={{
            backgroundColor: 'var(--sv-bg)',
            border: `1px solid ${insights.itad.isAtHistoricLow ? 'rgba(52,211,153,0.6)' : 'var(--sv-card-border)'}`,
          }}
        >
          <div className="mb-2 flex items-center justify-between gap-2">
            <div className="flex items-center gap-1.5 text-[12.5px] font-bold" style={{ color: 'var(--sv-on-surface)' }}>
              <TrendingDown className="h-4 w-4" style={{ color: 'var(--sv-primary)' }} />
              Histórico de Preços (PC)
            </div>
            {insights.itad.isAtHistoricLow && <StatusPill text="Menor histórico!" color="#34D399" />}
          </div>
          <div className="grid grid-cols-2 gap-2">
            {insights.itad.current && (
              <div className="rounded-[10px] p-2.5" style={{ backgroundColor: 'var(--sv-surface)' }}>
                <div className="text-[10px]" style={{ color: 'var(--sv-on-surface-variant)' }}>
                  Melhor atual
                </div>
                <div className="mt-0.5 flex items-baseline gap-1.5">
                  <span className="font-display text-[15px] font-bold" style={{ color: 'var(--sv-on-surface)' }}>
                    {formatBrlCents(insights.itad.current.priceCents)}
                  </span>
                  {insights.itad.current.discountPercent > 0 && (
                    <span className="font-mono-code text-[10px] font-bold" style={{ color: 'var(--sv-status-available)' }}>
                      -{insights.itad.current.discountPercent}%
                    </span>
                  )}
                </div>
                <div className="truncate text-[10px]" style={{ color: 'var(--sv-on-surface-variant)' }}>
                  {insights.itad.current.shop}
                </div>
              </div>
            )}
            {insights.itad.lowest && (
              <div
                className="rounded-[10px] p-2.5"
                style={{
                  backgroundColor: 'var(--sv-success-container)',
                  border: '1px solid rgba(52,211,153,0.35)',
                }}
              >
                <div className="text-[10px]" style={{ color: 'var(--sv-status-available)' }}>
                  Menor histórico
                </div>
                <div className="mt-0.5 flex items-baseline gap-1.5">
                  <span className="font-display text-[15px] font-bold" style={{ color: 'var(--sv-status-available)' }}>
                    {formatBrlCents(insights.itad.lowest.priceCents)}
                  </span>
                  {insights.itad.lowest.discountPercent > 0 && (
                    <span className="font-mono-code text-[10px] font-bold" style={{ color: 'var(--sv-status-available)' }}>
                      -{insights.itad.lowest.discountPercent}%
                    </span>
                  )}
                </div>
                <div className="truncate text-[10px]" style={{ color: 'var(--sv-on-surface-variant)' }}>
                  {insights.itad.lowest.shop}
                  {insights.itad.lowest.timestamp ? ` · ${formatMonthYear(insights.itad.lowest.timestamp)}` : ''}
                </div>
              </div>
            )}
          </div>
          <PriceHistoryChart history={insights.itad.history} />
        </div>
      )}
    </div>
  );
};

export const WishlistInsightsBottomSheet: React.FC<{
  title: string;
  platform: string;
  coverUrl?: string | null;
  onDismiss: () => void;
}> = ({ title, platform, coverUrl, onDismiss }) => (
  <SquadBottomSheet title={title} subtitle={`Insights · ${platform}`} onDismiss={onDismiss}>
    <div className="flex flex-col gap-3">
      <GameCoverArtwork title={title} coverUrl={coverUrl} showBottomScrim className="h-[124px] w-full rounded-[14px]">
        <div className="flex h-full flex-col justify-end p-3">
          <div className="font-display text-[16px] font-bold text-white">{title}</div>
          <div className="text-[11px] text-white/75">{platform}</div>
        </div>
      </GameCoverArtwork>
      <GameInsightsSection title={title} platform={platform} showEmptyState />
    </div>
  </SquadBottomSheet>
);
