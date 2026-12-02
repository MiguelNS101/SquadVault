import React from 'react';
import { Percent, Scale } from 'lucide-react';
import { SettlementEngine, formatBrlCents } from '../domain/settlementEngine';
import { type MemberProfileSnapshot, firstName } from '../types/models';
import { FilterChip, PlayerAvatar } from './Common';

interface SplitDistributionSectionProps {
  members: MemberProfileSnapshot[];
  totalCents: number;
  selectedUids: string[];
  onToggleMember: (uid: string) => void;
  useCustomPercent: boolean;
  onToggleCustomPercent: (custom: boolean) => void;
  percentInputs: Record<string, string>;
  onChangePercent: (uid: string, value: string) => void;
  onEqualizePercents: () => void;
}

export function equalizePercentsHamilton(uids: string[]): Record<string, string> {
  if (uids.length === 0) return {};
  const baseTenths = Math.trunc(1000 / uids.length);
  const rem = 1000 % uids.length;
  const out: Record<string, string> = {};
  uids.forEach((uid, idx) => {
    const tenths = baseTenths + (idx < rem ? 1 : 0);
    out[uid] = (tenths / 10).toFixed(tenths % 10 === 0 ? 0 : 1);
  });
  return out;
}

export function parsePercentMap(
  selectedUids: string[],
  percentInputs: Record<string, string>,
): { map: Record<string, number>; sum: number; isValid: boolean } {
  const map: Record<string, number> = {};
  let sum = 0;
  for (const uid of selectedUids) {
    const raw = (percentInputs[uid] ?? '').replace(',', '.').trim();
    const val = Number.parseFloat(raw);
    const safe = Number.isFinite(val) && val > 0 ? val : 0;
    map[uid] = safe;
    sum += safe;
  }
  const isValid = selectedUids.length > 0 && Math.abs(sum - 100) <= 0.05;
  return { map, sum, isValid };
}

export const SplitDistributionSection: React.FC<SplitDistributionSectionProps> = ({
  members,
  totalCents,
  selectedUids,
  onToggleMember,
  useCustomPercent,
  onToggleCustomPercent,
  percentInputs,
  onChangePercent,
  onEqualizePercents,
}) => {
  const { map: pctMap, sum, isValid } = parsePercentMap(selectedUids, percentInputs);
  const preview = SettlementEngine.allocateCentsByPercentage(
    Math.max(0, totalCents),
    selectedUids,
    useCustomPercent ? pctMap : null,
  );

  const diff = 100 - sum;

  return (
    <div className="flex flex-col gap-2">
      <div className="flex items-center justify-between">
        <span className="text-[11px] font-semibold" style={{ color: 'var(--sv-on-surface-variant)' }}>
          Divisão do valor
        </span>
        {useCustomPercent && (
          <button
            type="button"
            onClick={onEqualizePercents}
            className="text-[11px] font-semibold underline"
            style={{ color: 'var(--sv-primary)' }}
          >
            Igualar %
          </button>
        )}
      </div>

      <div className="flex gap-2">
        <FilterChip
          label="Divisão Igual"
          selected={!useCustomPercent}
          onClick={() => onToggleCustomPercent(false)}
          icon={<Scale className="h-3.5 w-3.5" />}
        />
        <FilterChip
          label="Por Porcentagem"
          selected={useCustomPercent}
          onClick={() => {
            onToggleCustomPercent(true);
            if (Object.keys(percentInputs).length === 0) onEqualizePercents();
          }}
          icon={<Percent className="h-3.5 w-3.5" />}
        />
      </div>

      {useCustomPercent && (
        <div
          className="rounded-[10px] px-3 py-1.5 text-[11.5px] font-semibold"
          style={{
            backgroundColor: isValid ? 'var(--sv-success-container)' : 'var(--sv-error-container)',
            color: isValid ? 'var(--sv-status-available)' : 'var(--sv-on-error-container)',
          }}
        >
          {isValid
            ? 'Total: 100% fechado'
            : diff > 0
              ? `Faltam ${diff.toFixed(1).replace('.', ',')}% (atual: ${sum.toFixed(1).replace('.', ',')}%)`
              : `Excede ${Math.abs(diff).toFixed(1).replace('.', ',')}% (atual: ${sum.toFixed(1).replace('.', ',')}%)`}
        </div>
      )}

      <div className="flex flex-col gap-1.5">
        {members.map((m) => {
          const checked = selectedUids.includes(m.uid);
          const shareCents = preview[m.uid] ?? 0;
          return (
            <div
              key={m.uid}
              className="flex items-center justify-between gap-2 rounded-[12px] px-2.5 py-2"
              style={{
                backgroundColor: checked ? 'var(--sv-subtle-surface)' : 'var(--sv-bg)',
                border: `1px solid ${checked ? 'color-mix(in srgb, var(--sv-primary) 40%, transparent)' : 'var(--sv-card-border)'}`,
              }}
            >
              <button
                type="button"
                onClick={() => onToggleMember(m.uid)}
                className="flex min-w-0 flex-1 items-center gap-2 text-left"
              >
                <input
                  type="checkbox"
                  checked={checked}
                  readOnly
                  className="h-4 w-4 accent-[var(--sv-primary)]"
                />
                <PlayerAvatar name={m.name} colorHex={m.avatarColorHex} size={26} />
                <div className="min-w-0">
                  <div className="truncate text-[12px] font-semibold" style={{ color: 'var(--sv-on-surface)' }}>
                    {firstName(m.name)}
                  </div>
                  {checked && totalCents > 0 && (
                    <div className="font-mono-code text-[10px]" style={{ color: 'var(--sv-status-available)' }}>
                      {formatBrlCents(shareCents)}
                    </div>
                  )}
                </div>
              </button>

              {useCustomPercent && checked && (
                <div className="flex items-center gap-1">
                  <input
                    type="text"
                    inputMode="decimal"
                    value={percentInputs[m.uid] ?? ''}
                    onChange={(e) => onChangePercent(m.uid, e.target.value)}
                    placeholder="0"
                    className="h-8 w-[64px] rounded-[8px] px-2 text-right font-mono-code text-[12px] outline-none"
                    style={{
                      backgroundColor: 'var(--sv-bg)',
                      border: '1px solid var(--sv-outline)',
                      color: 'var(--sv-on-surface)',
                    }}
                  />
                  <span className="text-[11px]" style={{ color: 'var(--sv-on-surface-variant)' }}>
                    %
                  </span>
                </div>
              )}
            </div>
          );
        })}
      </div>
    </div>
  );
};
