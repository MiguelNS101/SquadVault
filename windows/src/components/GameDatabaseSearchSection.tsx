import React, { useEffect, useState } from 'react';
import { Loader2, Search, Sparkles, X } from 'lucide-react';
import { formatBrlCents } from '../domain/settlementEngine';
import {
  GAME_SEARCH_SOURCES,
  gameDatabaseClient,
  type GameDetailsMetadata,
  type GameSearchResult,
  type GameSearchSource,
} from '../services/remoteClients';
import { FilterChip } from './Common';

interface GameDatabaseSearchSectionProps {
  selectedCoverUrl: string | null;
  onClearCover: () => void;
  onSelectResult: (result: GameSearchResult, details: GameDetailsMetadata | null) => void;
}

function platformBadgeColor(platform: string): string {
  const p = platform.toLowerCase();
  if (p.includes('switch') || p.includes('nintendo')) return '#E53935';
  if (p.includes('playstation') || p.includes('psn')) return '#42A5F5';
  if (p.includes('xbox')) return '#66BB6A';
  return 'var(--sv-primary)';
}

export const GameDatabaseSearchSection: React.FC<GameDatabaseSearchSectionProps> = ({
  selectedCoverUrl,
  onClearCover,
  onSelectResult,
}) => {
  const [queryText, setQueryText] = useState('');
  const [source, setSource] = useState<GameSearchSource>('ALL');
  const [results, setResults] = useState<GameSearchResult[]>([]);
  const [loading, setLoading] = useState(false);

  useEffect(() => {
    const trimmed = queryText.trim();
    if (trimmed.length < 2) {
      setResults([]);
      setLoading(false);
      return;
    }
    setLoading(true);
    const timer = window.setTimeout(async () => {
      try {
        const list = await gameDatabaseClient.searchGames(trimmed, source);
        setResults(list.slice(0, 6));
      } catch {
        setResults([]);
      } finally {
        setLoading(false);
      }
    }, 500);
    return () => window.clearTimeout(timer);
  }, [queryText, source]);

  const handlePick = async (item: GameSearchResult) => {
    setResults([]);
    setQueryText('');
    onSelectResult(item, null);
    const steamId = item.steamAppId || (/^\d+$/.test(item.appId) ? item.appId : null);
    if (steamId) {
      const details = await gameDatabaseClient.fetchGameDetails(steamId);
      if (details) {
        onSelectResult(item, {
          releaseYear: details.releaseYear ?? item.prefilledYear,
          genres: details.genres.length > 0 ? details.genres : item.prefilledGenres,
          coop: details.coop || item.prefilledCoop,
          coverUrl: item.coverUrl || details.coverUrl,
        });
      }
    }
  };

  return (
    <div className="flex flex-col gap-2">
      <label className="text-[11px] font-semibold" style={{ color: 'var(--sv-on-surface-variant)' }}>
        Buscar jogo (Steam, Switch, Xbox, PSN)
      </label>

      <div
        className="flex h-10 items-center gap-2 rounded-[12px] px-3"
        style={{ backgroundColor: 'var(--sv-bg)', border: '1px solid var(--sv-outline)' }}
      >
        <Search className="h-4 w-4 shrink-0" style={{ color: 'var(--sv-on-surface-variant)' }} />
        <input
          type="text"
          value={queryText}
          onChange={(e) => setQueryText(e.target.value)}
          placeholder="Ex: Zelda, Elden Ring, Spider-Man..."
          className="w-full bg-transparent text-[12.5px] outline-none placeholder:opacity-55"
          style={{ color: 'var(--sv-on-surface)' }}
        />
        {loading ? (
          <Loader2 className="h-4 w-4 animate-spin" style={{ color: 'var(--sv-primary)' }} />
        ) : queryText ? (
          <button type="button" onClick={() => setQueryText('')}>
            <X className="h-4 w-4" style={{ color: 'var(--sv-on-surface-variant)' }} />
          </button>
        ) : null}
      </div>

      <div className="no-scrollbar flex gap-1.5 overflow-x-auto pb-0.5">
        {GAME_SEARCH_SOURCES.map((s) => (
          <FilterChip
            key={s.id}
            label={s.label}
            selected={source === s.id}
            onClick={() => setSource(s.id)}
          />
        ))}
      </div>

      {results.length > 0 && (
        <div
          className="flex flex-col divide-y overflow-hidden rounded-[12px]"
          style={{
            backgroundColor: 'var(--sv-bg)',
            border: '1px solid var(--sv-card-border)',
          }}
        >
          {results.map((item) => (
            <button
              key={`${item.appId}_${item.title}`}
              type="button"
              onClick={() => handlePick(item)}
              className="flex items-center gap-2.5 p-2 text-left transition-colors hover:bg-white/5"
              style={{ borderColor: 'var(--sv-card-border)' }}
            >
              {item.thumbnailUrl ? (
                <img
                  src={item.thumbnailUrl}
                  alt={item.title}
                  className="h-9 w-[66px] shrink-0 rounded-[7px] object-cover"
                />
              ) : (
                <div
                  className="flex h-9 w-[66px] shrink-0 items-center justify-center rounded-[7px] text-[10px]"
                  style={{ backgroundColor: 'var(--sv-surface-elevated)', color: 'var(--sv-on-surface-variant)' }}
                >
                  Sem capa
                </div>
              )}
              <div className="min-w-0 flex-1">
                <div className="truncate text-[12px] font-semibold" style={{ color: 'var(--sv-on-surface)' }}>
                  {item.title}
                </div>
                <div className="mt-0.5 flex flex-wrap items-center gap-1.5 text-[10.5px]">
                  <span style={{ color: platformBadgeColor(item.sourcePlatform) }} className="font-semibold">
                    {item.sourcePlatform}
                  </span>
                  {item.priceCentsBrl !== null && (
                    <span style={{ color: 'var(--sv-on-surface-variant)' }}>
                      {item.priceCentsBrl === 0 ? 'Grátis' : formatBrlCents(item.priceCentsBrl)}
                    </span>
                  )}
                  {item.discountPercent > 0 && (
                    <span
                      className="rounded px-1 font-mono-code font-bold"
                      style={{
                        backgroundColor: 'var(--sv-success-container)',
                        color: 'var(--sv-status-available)',
                      }}
                    >
                      -{item.discountPercent}%
                    </span>
                  )}
                </div>
              </div>
              <Sparkles className="h-4 w-4 shrink-0" style={{ color: 'var(--sv-primary)' }} />
            </button>
          ))}
        </div>
      )}

      {selectedCoverUrl && (
        <div
          className="flex items-center gap-2.5 rounded-[12px] p-2"
          style={{
            backgroundColor: 'var(--sv-subtle-surface)',
            border: '1px solid var(--sv-card-border)',
          }}
        >
          <img
            src={selectedCoverUrl}
            alt="Capa"
            className="h-10 w-[82px] shrink-0 rounded-[8px] object-cover"
          />
          <div className="min-w-0 flex-1">
            <div className="text-[11.5px] font-semibold" style={{ color: 'var(--sv-on-surface)' }}>
              Capa oficial carregada
            </div>
            <div className="text-[10.5px]" style={{ color: 'var(--sv-on-surface-variant)' }}>
              Será exibida nos cards do app
            </div>
          </div>
          <button
            type="button"
            onClick={onClearCover}
            className="flex h-7 w-7 items-center justify-center rounded-full hover:bg-white/10"
            style={{ color: 'var(--sv-on-surface-variant)' }}
          >
            <X className="h-4 w-4" />
          </button>
        </div>
      )}
    </div>
  );
};
