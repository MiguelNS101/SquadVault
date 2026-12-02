import React, { useState } from 'react';
import {
  ArrowLeft,
  ArrowRight,
  Bell,
  Calendar,
  Cloud,
  Key,
  Loader2,
  Palette,
  PiggyBank,
  Settings2,
  ShieldCheck,
  Sparkles,
  Trophy,
  Users,
  Wallet,
} from 'lucide-react';
import { GoogleAuthProvider, signInWithCredential, signInWithPopup } from 'firebase/auth';
import {
  getFirebaseClients,
  parsePastedFirebaseConfig,
  resetFirebaseClients,
  resolveAppConfig,
} from '../config/firebase';
import { preferencesStore } from '../services/preferencesStore';
import { isTauriRuntime, tauriBridge } from '../services/tauriBridge';
import { SquadBottomSheet } from '../components/Common';

interface OnboardingScreenProps {
  startOnLoginPage: boolean;
  onOnboardingCompleted: () => void;
  onAuthSuccess: () => void;
  onConfigUpdated: () => void;
}

const SLIDES = [
  {
    badge: 'SEU COFRE GAMER',
    title: 'Bem-vindo ao SquadVault',
    subtitle:
      'Organize contas compartilhadas, biblioteca de jogos, vaquinhas e chat do seu grupo em um só lugar.',
    icon: Sparkles,
    highlights: [
      { icon: Users, text: 'Múltiplas famílias com convites de 8 caracteres' },
      { icon: Cloud, text: 'Sincronizado em tempo real com seu Android' },
      { icon: Palette, text: '6 temas visuais exclusivos + modo sempre no topo' },
    ],
  },
  {
    badge: 'SEM CONFLITO PARA JOGAR',
    title: 'Contas e Fila Organizada',
    subtitle:
      'Veja quem está jogando agora, use modo offline sem travar ninguém e entre na fila FIFO automática.',
    icon: Key,
    highlights: [
      { icon: ShieldCheck, text: '2FA privado legível apenas por solicitante e dono' },
      { icon: Key, text: 'Regras para Steam Family, PSN, Xbox, Switch e Streaming' },
      { icon: Bell, text: 'Cutucão com prazo de graça e oferta automática de vaga' },
    ],
  },
  {
    badge: 'RACHAR SEM DOR DE CABEÇA',
    title: 'Wishlist, Vaquinha e Pix',
    subtitle:
      'Vote nos próximos jogos, acompanhe o menor preço histórico e rache assinaturas ou compras com Pix.',
    icon: PiggyBank,
    highlights: [
      { icon: Wallet, text: 'Divisão igual ou por % com QR Code Pix EMV integrado' },
      { icon: Sparkles, text: 'Vaquinha concluída migra direto para o catálogo' },
      { icon: Bell, text: 'Radar de promoções Steam + histórico ITAD e tempo IGDB' },
    ],
  },
  {
    badge: 'JOGUE COM A GALERA',
    title: 'Agenda, Ranking e Chat',
    subtitle:
      'Marque jogatinas Co-op com RSVP, acompanhe badges e retrospectiva Wrapped e converse em tempo real.',
    icon: Trophy,
    highlights: [
      { icon: Calendar, text: 'Reserva de slots com alerta de conflito e overbooking' },
      { icon: Trophy, text: 'Pódio do squad, 8 conquistas e Wrapped anual' },
      { icon: Bell, text: 'Chat com @menções, ||spoilers||, cards vivos e Discord' },
    ],
  },
  {
    badge: 'TUDO PRONTO',
    title: 'Entre no SquadVault',
    subtitle:
      'Use a mesma conta Google do app Android para acessar instantaneamente suas famílias e seu banco na nuvem.',
    icon: ShieldCheck,
    isLoginPage: true,
    highlights: [
      { icon: Cloud, text: 'Mesma base Firestore Zero-Trust do aplicativo Android' },
      { icon: Bell, text: 'Notificações nativas do Windows na bandeja do sistema' },
      { icon: ShieldCheck, text: 'Login oficial Google pelo navegador seguro do sistema' },
    ],
  },
];

export const OnboardingScreen: React.FC<OnboardingScreenProps> = ({
  startOnLoginPage,
  onOnboardingCompleted,
  onAuthSuccess,
  onConfigUpdated,
}) => {
  const [slideIdx, setSlideIdx] = useState(startOnLoginPage ? SLIDES.length - 1 : 0);
  const [signingIn, setSigningIn] = useState(false);
  const [authError, setAuthError] = useState<string | null>(null);
  const [showConfigSheet, setShowConfigSheet] = useState(false);
  const [configInput, setConfigInput] = useState('');
  const [configError, setConfigError] = useState<string | null>(null);

  const appConfig = resolveAppConfig();
  const slide = SLIDES[slideIdx];
  const HeroIcon = slide.icon;

  const handleGoogleSignIn = async () => {
    setAuthError(null);
    const clients = getFirebaseClients();
    if (!clients) {
      setShowConfigSheet(true);
      return;
    }

    setSigningIn(true);
    try {
      if (isTauriRuntime()) {
        const tokens = await tauriBridge.startGoogleAuthLoopback({
          apiKey: clients.config.apiKey,
          authDomain: clients.config.authDomain,
          projectId: clients.config.projectId,
          appId: clients.config.appId,
        });
        const credential = GoogleAuthProvider.credential(
          tokens.idToken ?? null,
          tokens.accessToken ?? null,
        );
        await signInWithCredential(clients.auth, credential);
      } else {
        const provider = new GoogleAuthProvider();
        await signInWithPopup(clients.auth, provider);
      }
      onOnboardingCompleted();
      onAuthSuccess();
    } catch (e) {
      const msg = e instanceof Error ? e.message : 'Falha ao autenticar com Google.';
      if (!msg.toLowerCase().includes('cancelad')) {
        setAuthError(msg);
      }
    } finally {
      setSigningIn(false);
    }
  };

  const handleCancelSignIn = async () => {
    await tauriBridge.cancelGoogleAuthLoopback().catch(() => {});
    setSigningIn(false);
  };

  const handleSaveFirebaseConfig = async () => {
    setConfigError(null);
    const parsed = parsePastedFirebaseConfig(configInput);
    if (!parsed) {
      setConfigError(
        'Não foi possível ler a configuração. Cole o objeto firebaseConfig do Console Firebase ou o conteúdo do google-services.json.',
      );
      return;
    }
    preferencesStore.setFirebaseConfigOverride(parsed);
    await resetFirebaseClients();
    onConfigUpdated();
    setShowConfigSheet(false);
    setConfigInput('');
    setAuthError(null);
  };

  return (
    <div
      className="flex min-h-0 flex-1 flex-col justify-between overflow-y-auto px-4 py-3"
      style={{ backgroundColor: 'var(--sv-bg)' }}
    >
      {/* Top Row */}
      <div className="flex items-center justify-between">
        <div className="flex items-center gap-2">
          <img
            src="/assets/img_squadvault_icon.png"
            alt="SquadVault"
            className="h-7 w-7 rounded-[8px] object-cover"
          />
          <span className="font-display text-[15px] font-bold" style={{ color: 'var(--sv-on-bg)' }}>
            SquadVault
          </span>
        </div>
        {slideIdx < SLIDES.length - 1 ? (
          <button
            type="button"
            onClick={() => {
              onOnboardingCompleted();
              setSlideIdx(SLIDES.length - 1);
            }}
            className="rounded-lg px-2.5 py-1 text-[12px] font-semibold hover:bg-white/5"
            style={{ color: 'var(--sv-primary)' }}
          >
            Pular
          </button>
        ) : (
          <div className="flex items-center gap-1">
            <button
              type="button"
              onClick={() => setShowConfigSheet(true)}
              title="Configurar Firebase"
              className="flex h-8 w-8 items-center justify-center rounded-lg hover:bg-white/10"
              style={{ color: 'var(--sv-on-surface-variant)' }}
            >
              <Settings2 className="h-4 w-4" />
            </button>
            <button
              type="button"
              onClick={() => setSlideIdx(0)}
              className="rounded-lg px-2 py-1 text-[12px] font-semibold hover:bg-white/5"
              style={{ color: 'var(--sv-primary)' }}
            >
              Ver guia
            </button>
          </div>
        )}
      </div>

      {/* Main Slide Body */}
      <div className="my-auto flex flex-col items-center gap-3.5 py-3 text-center">
        {/* Hero Card */}
        <div
          className="flex h-[146px] w-full items-center justify-center rounded-[22px]"
          style={{
            background:
              'radial-gradient(circle at center, var(--sv-primary-container) 0%, var(--sv-surface) 82%)',
            border: '1px solid color-mix(in srgb, var(--sv-primary) 35%, transparent)',
          }}
        >
          <div
            className="flex h-[76px] w-[76px] items-center justify-center rounded-[22px]"
            style={{
              backgroundColor: 'var(--sv-primary-container)',
              border: '1.5px solid color-mix(in srgb, var(--sv-primary) 50%, transparent)',
              color: 'var(--sv-primary)',
            }}
          >
            <HeroIcon className="h-9 w-9" />
          </div>
        </div>

        {/* Badge Pill */}
        <span
          className="font-mono-code rounded-full px-3 py-1 text-[10px] font-bold tracking-wider"
          style={{
            backgroundColor: 'var(--sv-primary-container)',
            color: 'var(--sv-primary)',
          }}
        >
          {slide.badge}
        </span>

        <div>
          <h1 className="font-display text-[20px] font-bold leading-tight" style={{ color: 'var(--sv-on-bg)' }}>
            {slide.title}
          </h1>
          <p
            className="mt-1.5 text-[12.5px] leading-relaxed"
            style={{ color: 'var(--sv-on-surface-variant)' }}
          >
            {slide.subtitle}
          </p>
        </div>

        {/* Highlights Card */}
        <div
          className="flex w-full flex-col gap-3 rounded-[18px] p-3.5 text-left"
          style={{
            backgroundColor: 'var(--sv-surface)',
            border: '1px solid var(--sv-card-border)',
          }}
        >
          {slide.highlights.map((h, i) => {
            const HIcon = h.icon;
            return (
              <div key={i} className="flex items-center gap-2.5">
                <HIcon className="h-[17px] w-[17px] shrink-0" style={{ color: 'var(--sv-primary)' }} />
                <span className="text-[12px] leading-snug" style={{ color: 'var(--sv-on-surface)' }}>
                  {h.text}
                </span>
              </div>
            );
          })}
        </div>

        {slide.isLoginPage && !appConfig.isConfigured && (
          <div
            className="w-full rounded-[12px] p-3 text-left text-[11.5px]"
            style={{
              backgroundColor: 'var(--sv-warning-banner)',
              border: '1px solid color-mix(in srgb, var(--sv-status-in-use) 45%, transparent)',
              color: 'var(--sv-on-surface)',
            }}
          >
            <strong>Conexão Firebase pendente:</strong> cole a configuração do seu projeto Firebase
            (<span className="font-mono-code">firebaseConfig</span> ou{' '}
            <span className="font-mono-code">google-services.json</span>) para conectar à mesma base do
            Android.
          </div>
        )}

        {slide.isLoginPage && authError && (
          <div
            className="w-full rounded-[12px] p-2.5 text-left text-[11.5px]"
            style={{
              backgroundColor: 'var(--sv-error-container)',
              color: 'var(--sv-on-error-container)',
            }}
          >
            {authError}
          </div>
        )}
      </div>

      {/* Bottom Controls */}
      <div className="flex flex-col gap-3 pt-1">
        {/* Dot indicators */}
        <div className="flex items-center justify-center gap-1.5">
          {SLIDES.map((_, idx) => (
            <button
              key={idx}
              type="button"
              onClick={() => setSlideIdx(idx)}
              className="h-2 rounded-full transition-all"
              style={{
                width: idx === slideIdx ? 24 : 8,
                backgroundColor: idx === slideIdx ? 'var(--sv-primary)' : 'var(--sv-outline)',
              }}
            />
          ))}
        </div>

        {!slide.isLoginPage ? (
          <div className="flex items-center gap-2">
            {slideIdx > 0 && (
              <button
                type="button"
                onClick={() => setSlideIdx((i) => Math.max(0, i - 1))}
                className="flex h-12 w-12 shrink-0 items-center justify-center rounded-[14px]"
                style={{
                  backgroundColor: 'var(--sv-surface)',
                  border: '1px solid var(--sv-card-border)',
                  color: 'var(--sv-on-surface)',
                }}
              >
                <ArrowLeft className="h-5 w-5" />
              </button>
            )}
            <button
              type="button"
              onClick={() => {
                if (slideIdx === SLIDES.length - 2) onOnboardingCompleted();
                setSlideIdx((i) => Math.min(SLIDES.length - 1, i + 1));
              }}
              className="flex h-12 flex-1 items-center justify-center gap-2 rounded-[14px] text-[13.5px] font-bold transition-opacity hover:opacity-90"
              style={{ backgroundColor: 'var(--sv-primary)', color: 'var(--sv-on-primary)' }}
            >
              <span>{slideIdx === SLIDES.length - 2 ? 'Ir para o login' : 'Próximo'}</span>
              <ArrowRight className="h-4 w-4" />
            </button>
          </div>
        ) : (
          <div className="flex flex-col gap-2">
            {!appConfig.isConfigured ? (
              <button
                type="button"
                onClick={() => setShowConfigSheet(true)}
                className="flex h-12 w-full items-center justify-center gap-2 rounded-[14px] text-[13.5px] font-bold transition-opacity hover:opacity-90"
                style={{ backgroundColor: 'var(--sv-primary)', color: 'var(--sv-on-primary)' }}
              >
                <Settings2 className="h-4 w-4" />
                <span>Configurar Conexão Firebase</span>
              </button>
            ) : (
              <button
                type="button"
                disabled={signingIn}
                onClick={handleGoogleSignIn}
                className="flex h-12 w-full items-center justify-center gap-2 rounded-[14px] text-[13.5px] font-bold transition-opacity hover:opacity-90 disabled:opacity-65"
                style={{ backgroundColor: 'var(--sv-primary)', color: 'var(--sv-on-primary)' }}
              >
                {signingIn ? (
                  <>
                    <Loader2 className="h-4 w-4 animate-spin" />
                    <span>Conclua o login no navegador...</span>
                  </>
                ) : (
                  <span>Entrar com Google</span>
                )}
              </button>
            )}
            {signingIn && (
              <button
                type="button"
                onClick={handleCancelSignIn}
                className="h-9 w-full rounded-[10px] text-[12px] font-semibold"
                style={{ color: 'var(--sv-on-surface-variant)' }}
              >
                Cancelar login
              </button>
            )}
          </div>
        )}
      </div>

      {/* Firebase Config Sheet */}
      {showConfigSheet && (
        <SquadBottomSheet
          title="Conectar ao Firebase"
          subtitle="Mesma database do SquadVault Android"
          icon={Settings2}
          onDismiss={() => setShowConfigSheet(false)}
          footer={
            <>
              <button
                type="button"
                onClick={() => setShowConfigSheet(false)}
                className="rounded-[12px] px-3.5 py-2 text-[12.5px] font-semibold"
                style={{ color: 'var(--sv-on-surface-variant)' }}
              >
                Cancelar
              </button>
              <button
                type="button"
                onClick={handleSaveFirebaseConfig}
                className="rounded-[12px] px-4 py-2 text-[12.5px] font-semibold"
                style={{ backgroundColor: 'var(--sv-primary)', color: 'var(--sv-on-primary)' }}
              >
                Salvar e Conectar
              </button>
            </>
          }
        >
          <div className="flex flex-col gap-2.5 text-[12px]">
            <p style={{ color: 'var(--sv-on-surface-variant)' }}>
              Cole abaixo o JSON do <strong>firebaseConfig</strong> (Firebase Console → Configurações do
              Projeto → Seus apps → Web) <strong>ou</strong> o conteúdo do arquivo{' '}
              <span className="font-mono-code">app/google-services.json</span>. O database nomeado do
              Android já está pré-configurado automaticamente.
            </p>
            <textarea
              rows={7}
              value={configInput}
              onChange={(e) => setConfigInput(e.target.value)}
              placeholder='{"apiKey": "AIza...", "authDomain": "gen-lang-client-0139889209.firebaseapp.com", "projectId": "gen-lang-client-0139889209"}'
              className="font-mono-code w-full rounded-[12px] p-2.5 text-[11px] outline-none"
              style={{
                backgroundColor: 'var(--sv-bg)',
                border: '1px solid var(--sv-outline)',
                color: 'var(--sv-on-surface)',
              }}
            />
            {configError && (
              <div
                className="rounded-[10px] p-2 text-[11.5px]"
                style={{ backgroundColor: 'var(--sv-error-container)', color: 'var(--sv-on-error-container)' }}
              >
                {configError}
              </div>
            )}
          </div>
        </SquadBottomSheet>
      )}
    </div>
  );
};
