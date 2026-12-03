import React, { useEffect, useMemo, useState } from 'react';
import { ArrowLeft, ArrowRight, Check, Copy, Sparkles, X } from 'lucide-react';
import { BadgesEngine } from '../domain/rankingAndBadgesEngine';
import { useSquadVault } from '../store/useSquadVault';

export const WrappedStoryOverlay: React.FC<{ onDismiss: () => void }> = ({ onDismiss }) => {
  const { state } = useSquadVault();
  const [slide, setSlide] = useState(0);
  const [copied, setCopied] = useState(false);

  const totalSlides = 5;

  useEffect(() => {
    const onKeyDown = (e: KeyboardEvent) => {
      if (e.key === 'Escape') onDismiss();
      else if (e.key === 'ArrowRight') setSlide((s) => Math.min(totalSlides - 1, s + 1));
      else if (e.key === 'ArrowLeft') setSlide((s) => Math.max(0, s - 1));
    };
    window.addEventListener('keydown', onKeyDown);
    return () => window.removeEventListener('keydown', onKeyDown);
  }, [onDismiss]);

  const badges = useMemo(
    () =>
      BadgesEngine.evaluateBadges(
        state.currentUserId,
        state.live.playLogs,
        state.globalGameProgress,
        state.live.accounts,
        state.live.crowdfundGoals,
        state.live.scheduledEvents,
        state.live.settlementPayments,
      ),
    [state],
  );

  const wrapped = useMemo(
    () =>
      BadgesEngine.computeWrapped(
        state.currentUserId,
        state.activeFamily,
        state.live.playLogs,
        state.globalGameProgress,
        state.live.scheduledEvents,
        badges,
      ),
    [state, badges],
  );

  const familyName = state.activeFamily?.name ?? 'Seu Squad';
  const totalSessions = state.live.playLogs.length;
  const uniqueGames = new Set(state.live.playLogs.map((l) => l.gameKey)).size;
  const totalTimeLabel = `${Math.trunc(wrapped.totalMinutes / 60)}h ${wrapped.totalMinutes % 60}m`;

  const shareText = [
    `✨ SquadVault Wrapped ${wrapped.year} — ${familyName}`,
    `⏱️ Tempo total: ${totalTimeLabel} (${totalSessions} sessões)`,
    `🎮 Jogo mais jogado: ${wrapped.topGameTitle}`,
    `🏆 ${wrapped.gamesBeaten} zerados · ${wrapped.gamesPlatinated} platinas`,
    `🤝 Dupla favorita: ${wrapped.favoritePartnerName} (${wrapped.coopEventsJoined} co-ops)`,
    `🎖️ Badges desbloqueadas: ${wrapped.unlockedBadgesCount}/8 · Pontualidade ${wrapped.punctualityPct}%`,
  ].join('\n');

  return (
    <div
      className="fixed inset-0 top-9 z-50 flex items-center justify-center p-6 anim-fade backdrop-blur-md"
      style={{
        background: 'radial-gradient(circle at 50% 25%, rgba(109,40,217,0.38), rgba(8,7,16,0.92) 68%)',
      }}
      onClick={(e) => {
        if (e.target === e.currentTarget) onDismiss();
      }}
    >
      <div
        className="anim-modal flex w-full max-w-[560px] flex-col gap-5 rounded-[24px] p-6 text-white shadow-2xl"
        style={{
          backgroundColor: '#131122',
          border: '1px solid color-mix(in srgb, var(--sv-primary) 42%, transparent)',
        }}
      >
        {/* Top Progress + Header */}
        <div className="flex flex-col gap-3">
          <div className="grid grid-cols-5 gap-1.5">
            {Array.from({ length: totalSlides }).map((_, i) => (
              <button
                key={i}
                type="button"
                onClick={() => setSlide(i)}
                className="h-1.5 rounded-full transition-colors"
                style={{ backgroundColor: i <= slide ? 'var(--sv-primary)' : 'rgba(255,255,255,0.18)' }}
                aria-label={`Ir para slide ${i + 1}`}
              />
            ))}
          </div>
          <div className="flex items-center justify-between">
            <div className="flex items-center gap-1.5 font-mono-code text-[11.5px] font-bold" style={{ color: 'var(--sv-primary)' }}>
              <Sparkles className="h-4 w-4" />
              SQUADVAULT WRAPPED {wrapped.year}
            </div>
            <button
              type="button"
              onClick={onDismiss}
              title="Fechar (Esc)"
              className="flex h-8 w-8 items-center justify-center rounded-full text-white/80 hover:bg-white/10 hover:text-white"
            >
              <X className="h-4.5 w-4.5" />
            </button>
          </div>
        </div>

        {/* Slide Content */}
        <div
          className="flex min-h-[290px] flex-col justify-center gap-4 rounded-[18px] p-5"
          style={{
            backgroundColor: '#1B1830',
            border: '1px solid rgba(255,255,255,0.08)',
          }}
        >
          {slide === 0 && (
            <>
              <div className="font-mono-code text-[11px] font-bold" style={{ color: 'var(--sv-primary)' }}>
                SLIDE 1 · O ANO EM NÚMEROS
              </div>
              <h2 className="font-display text-[22px] font-bold leading-snug">
                {familyName} não parou de jogar em {wrapped.year}!
              </h2>
              <HeroStatBox value={totalTimeLabel} caption={`somadas em ${totalSessions} sessões registradas`} />
              <div className="grid grid-cols-3 gap-2.5">
                <MiniTile emoji="🎮" value={String(uniqueGames)} label="Jogos diferentes" />
                <MiniTile emoji="🏁" value={String(wrapped.gamesBeaten)} label="Zerados no ano" />
                <MiniTile emoji="🏆" value={String(wrapped.gamesPlatinated)} label="Platinas 100%" />
              </div>
            </>
          )}

          {slide === 1 && (
            <>
              <div className="font-mono-code text-[11px] font-bold" style={{ color: 'var(--sv-primary)' }}>
                SLIDE 2 · O VÍCIO OFICIAL
              </div>
              <h2 className="font-display text-[22px] font-bold leading-snug">
                O jogo que mais dominou a biblioteca
              </h2>
              <HeroStatBox value={wrapped.topGameTitle} caption="Líder absoluto nas sessões da temporada" />
              <div className="grid grid-cols-2 gap-2.5">
                <MiniTile emoji="⏱️" value={totalTimeLabel} label="Horas totais" />
                <MiniTile emoji="🔥" value={String(state.live.games.length)} label="Jogos no catálogo" />
              </div>
            </>
          )}

          {slide === 2 && (
            <>
              <div className="font-mono-code text-[11px] font-bold" style={{ color: 'var(--sv-primary)' }}>
                SLIDE 3 · DUPLA & CO-OP
              </div>
              <h2 className="font-display text-[22px] font-bold leading-snug">
                Jogar junto sempre vale mais!
              </h2>
              <HeroStatBox value={wrapped.favoritePartnerName} caption="Sua parceria mais frequente nas jogatinas" />
              <div className="grid grid-cols-2 gap-2.5">
                <MiniTile emoji="🤝" value={String(wrapped.coopEventsJoined)} label="Jogatinas Co-op" />
                <MiniTile emoji="🎯" value={`${wrapped.punctualityPct}%`} label="Pontualidade" />
              </div>
            </>
          )}

          {slide === 3 && (
            <>
              <div className="font-mono-code text-[11px] font-bold" style={{ color: 'var(--sv-primary)' }}>
                SLIDE 4 · CONQUISTAS & BADGES
              </div>
              <h2 className="font-display text-[22px] font-bold leading-snug">
                Suas insígnias da temporada
              </h2>
              <HeroStatBox value={`${wrapped.unlockedBadgesCount} / 8`} caption="badges desbloqueadas no SquadVault" />
              <p className="text-[12.5px] leading-relaxed text-white/75">
                Continue registrando sessões, zerando jogos e mantendo a pontualidade nos slots para completar todas as 8 conquistas!
              </p>
            </>
          )}

          {slide === 4 && (
            <>
              <div className="font-mono-code text-[11px] font-bold" style={{ color: '#34D399' }}>
                SLIDE 5 · RESUMO DO SQUAD
              </div>
              <h2 className="font-display text-[22px] font-bold leading-snug">
                Pronto para compartilhar com a galera!
              </h2>
              <pre
                className="selectable whitespace-pre-wrap rounded-[14px] p-3.5 text-[12px] leading-relaxed text-white/90"
                style={{ backgroundColor: '#0E0E1A', border: '1px solid rgba(255,255,255,0.08)' }}
              >
                {shareText}
              </pre>
            </>
          )}
        </div>

        {/* Footer Share + Navigation */}
        <div className="flex flex-col gap-3">
          <button
            type="button"
            onClick={() => {
              navigator.clipboard.writeText(shareText);
              setCopied(true);
              setTimeout(() => setCopied(false), 2500);
            }}
            className="flex h-11 w-full items-center justify-center gap-2 rounded-[13px] text-[13px] font-bold transition-opacity hover:opacity-90"
            style={{ backgroundColor: 'var(--sv-primary)', color: 'var(--sv-on-primary)' }}
          >
            {copied ? <Check className="h-4 w-4" /> : <Copy className="h-4 w-4" />}
            {copied ? 'Resumo copiado!' : 'Copiar Resumo (WhatsApp / Discord)'}
          </button>

          <div className="flex items-center justify-between text-white">
            <button
              type="button"
              disabled={slide === 0}
              onClick={() => setSlide((s) => Math.max(0, s - 1))}
              className="inline-flex items-center gap-1.5 rounded-lg px-3 py-1.5 text-[12.5px] font-semibold hover:bg-white/10 disabled:opacity-35"
            >
              <ArrowLeft className="h-4 w-4" />
              Anterior
            </button>
            <span className="font-mono-code text-[11.5px] text-white/65">
              {slide + 1} / {totalSlides} · ← →
            </span>
            <button
              type="button"
              onClick={() => (slide < totalSlides - 1 ? setSlide((s) => s + 1) : onDismiss())}
              className="inline-flex items-center gap-1.5 rounded-lg px-3.5 py-1.5 text-[12.5px] font-semibold hover:bg-white/10"
              style={{ border: '1px solid rgba(255,255,255,0.22)' }}
            >
              {slide < totalSlides - 1 ? 'Próximo' : 'Concluir'}
              <ArrowRight className="h-4 w-4" />
            </button>
          </div>
        </div>
      </div>
    </div>
  );
};

const HeroStatBox: React.FC<{ value: string; caption: string }> = ({ value, caption }) => (
  <div
    className="flex flex-col items-center rounded-[16px] px-5 py-5 text-center"
    style={{
      backgroundColor: 'var(--sv-primary-container)',
      border: '1px solid color-mix(in srgb, var(--sv-primary) 30%, transparent)',
    }}
  >
    <div className="font-display text-[28px] font-extrabold leading-tight" style={{ color: 'var(--sv-primary)' }}>
      {value}
    </div>
    <div className="mt-1 text-[12px] text-white/80">{caption}</div>
  </div>
);

const MiniTile: React.FC<{ emoji: string; value: string; label: string }> = ({ emoji, value, label }) => (
  <div
    className="flex flex-col items-center rounded-[14px] p-3 text-center"
    style={{ backgroundColor: '#0E0E1A', border: '1px solid rgba(255,255,255,0.08)' }}
  >
    <span className="text-[20px]">{emoji}</span>
    <span className="font-display mt-1 text-[17px] font-bold">{value}</span>
    <span className="mt-0.5 text-[10px] leading-tight text-white/65">{label}</span>
  </div>
);
