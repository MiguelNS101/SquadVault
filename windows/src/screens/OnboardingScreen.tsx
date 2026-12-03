import React, { useState } from 'react';
import {
  Bell,
  Calendar,
  Cloud,
  Gamepad2,
  Key,
  Loader2,
  PiggyBank,
  Settings2,
  ShieldCheck,
  Sparkles,
  Trophy,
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

const FEATURE_CARDS = [
  {
    icon: Key,
    accent: '#CBA6F7',
    title: 'Contas & 2FA Privado',
    description: 'Check-in online/offline, fila FIFO automática, cutucões e códigos 2FA privados.',
  },
  {
    icon: Gamepad2,
    accent: '#66C0F4',
    title: 'Catálogo & Steam Sync',
    description: 'Importe sua biblioteca Steam, veja jogadores ao vivo, menor preço e tempo para zerar.',
  },
  {
    icon: PiggyBank,
    accent: '#34D399',
    title: 'Vaquinha, Wishlist & Pix',
    description: 'Vote em desejos, monitore promoções e gere QR Code Pix EMV no acerto mensal.',
  },
  {
    icon: Trophy,
    accent: '#FBBF24',
    title: 'Agenda, Ranking & Chat',
    description: 'Jogatinas Co-op com RSVP, 8 conquistas, Wrapped anual e integração com Discord.',
  },
];

export const OnboardingScreen: React.FC<OnboardingScreenProps> = ({
  onOnboardingCompleted,
  onAuthSuccess,
  onConfigUpdated,
}) => {
  const [signingIn, setSigningIn] = useState(false);
  const [authError, setAuthError] = useState<string | null>(null);
  const [showConfigSheet, setShowConfigSheet] = useState(false);
  const [configInput, setConfigInput] = useState('');
  const [configError, setConfigError] = useState<string | null>(null);

  const appConfig = resolveAppConfig();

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
      className="flex min-h-0 flex-1 items-center justify-center overflow-y-auto p-6"
      style={{
        background:
          'radial-gradient(circle at 20% 15%, var(--sv-primary-container) 0%, var(--sv-bg) 52%)',
      }}
    >
      <div
        className="grid w-full max-w-[960px] grid-cols-1 overflow-hidden rounded-[24px] shadow-2xl lg:grid-cols-12"
        style={{
          backgroundColor: 'var(--sv-surface)',
          border: '1px solid var(--sv-card-border)',
        }}
      >
        {/* Left Hero & Feature Grid */}
        <div
          className="flex flex-col justify-between gap-6 p-7 lg:col-span-7"
          style={{
            background:
              'linear-gradient(160deg, color-mix(in srgb, var(--sv-primary) 12%, var(--sv-surface)) 0%, var(--sv-bg) 100%)',
            borderRight: '1px solid var(--sv-card-border)',
          }}
        >
          <div>
            <div className="flex items-center gap-3">
              <img
                src="/assets/img_squadvault_icon.png"
                alt="SquadVault"
                className="h-11 w-11 rounded-[12px] object-cover shadow-lg"
              />
              <div>
                <span
                  className="font-mono-code inline-flex items-center gap-1 rounded-full px-2.5 py-0.5 text-[10px] font-bold tracking-wider"
                  style={{ backgroundColor: 'var(--sv-primary-container)', color: 'var(--sv-primary)' }}
                >
                  <Sparkles className="h-3 w-3" />
                  SQUADVAULT WINDOWS
                </span>
                <h1 className="font-display mt-1 text-[24px] font-bold leading-tight" style={{ color: 'var(--sv-on-bg)' }}>
                  O cofre gamer do seu squad no PC
                </h1>
              </div>
            </div>
            <p className="mt-3 text-[13px] leading-relaxed" style={{ color: 'var(--sv-on-surface-variant)' }}>
              Gerencie contas compartilhadas, biblioteca unificada, vaquinhas com Pix e chat em tempo real — tudo sincronizado instantaneamente com o app Android.
            </p>
          </div>

          <div className="grid grid-cols-1 gap-3 sm:grid-cols-2">
            {FEATURE_CARDS.map((feat) => {
              const Icon = feat.icon;
              return (
                <div
                  key={feat.title}
                  className="flex flex-col gap-2 rounded-[16px] p-3.5"
                  style={{
                    backgroundColor: 'color-mix(in srgb, var(--sv-surface) 88%, transparent)',
                    border: '1px solid var(--sv-card-border)',
                  }}
                >
                  <div
                    className="flex h-9 w-9 items-center justify-center rounded-[10px]"
                    style={{ backgroundColor: `${feat.accent}22`, color: feat.accent }}
                  >
                    <Icon className="h-4.5 w-4.5" />
                  </div>
                  <div className="font-display text-[13.5px] font-bold" style={{ color: 'var(--sv-on-surface)' }}>
                    {feat.title}
                  </div>
                  <p className="text-[11.5px] leading-relaxed" style={{ color: 'var(--sv-on-surface-variant)' }}>
                    {feat.description}
                  </p>
                </div>
              );
            })}
          </div>
        </div>

        {/* Right Sign-In Column */}
        <div className="flex flex-col justify-between gap-6 p-7 lg:col-span-5">
          <div className="flex items-center justify-between">
            <span className="font-mono-code text-[10.5px] font-bold tracking-wider" style={{ color: 'var(--sv-primary)' }}>
              ACESSO SEGURO
            </span>
            <button
              type="button"
              onClick={() => setShowConfigSheet(true)}
              className="inline-flex items-center gap-1 rounded-lg px-2 py-1 text-[11px] font-semibold hover:bg-white/5"
              style={{ color: 'var(--sv-on-surface-variant)' }}
            >
              <Settings2 className="h-3.5 w-3.5" />
              Firebase
            </button>
          </div>

          <div className="flex flex-col gap-4">
            <div
              className="flex h-14 w-14 items-center justify-center rounded-[16px]"
              style={{
                backgroundColor: 'var(--sv-primary-container)',
                border: '1px solid color-mix(in srgb, var(--sv-primary) 45%, transparent)',
                color: 'var(--sv-primary)',
              }}
            >
              <ShieldCheck className="h-7 w-7" />
            </div>

            <div>
              <h2 className="font-display text-[22px] font-bold">Entre com sua conta Google</h2>
              <p className="mt-1.5 text-[12.5px] leading-relaxed" style={{ color: 'var(--sv-on-surface-variant)' }}>
                Use a mesma conta Google do SquadVault Android para carregar suas famílias, contas, catálogos e histórico na hora.
              </p>
            </div>

            <div
              className="flex flex-col gap-2.5 rounded-[14px] p-3.5 text-[12px]"
              style={{ backgroundColor: 'var(--sv-bg)', border: '1px solid var(--sv-card-border)' }}
            >
              <div className="flex items-center gap-2">
                <Cloud className="h-4 w-4 shrink-0" style={{ color: 'var(--sv-status-available)' }} />
                <span>Mesmo banco Firestore Zero-Trust do Android</span>
              </div>
              <div className="flex items-center gap-2">
                <Bell className="h-4 w-4 shrink-0" style={{ color: 'var(--sv-primary)' }} />
                <span>Notificações nativas do Windows + System Tray</span>
              </div>
              <div className="flex items-center gap-2">
                <Calendar className="h-4 w-4 shrink-0" style={{ color: 'var(--sv-secondary)' }} />
                <span>Atualizações automáticas portáteis via GitHub</span>
              </div>
            </div>

            {!appConfig.isConfigured && (
              <div
                className="rounded-[12px] p-3 text-[11.5px]"
                style={{
                  backgroundColor: 'var(--sv-warning-banner)',
                  border: '1px solid color-mix(in srgb, var(--sv-status-in-use) 45%, transparent)',
                }}
              >
                <strong>Conexão Firebase pendente:</strong> clique abaixo para colar seu{' '}
                <span className="font-mono-code">firebaseConfig</span> ou{' '}
                <span className="font-mono-code">google-services.json</span>.
              </div>
            )}

            {authError && (
              <div
                className="rounded-[12px] p-3 text-[12px]"
                style={{
                  backgroundColor: 'var(--sv-error-container)',
                  color: 'var(--sv-on-error-container)',
                }}
              >
                {authError}
              </div>
            )}
          </div>

          <div className="flex flex-col gap-2">
            {!appConfig.isConfigured ? (
              <button
                type="button"
                onClick={() => setShowConfigSheet(true)}
                className="flex h-12 w-full items-center justify-center gap-2 rounded-[14px] text-[13.5px] font-bold transition-opacity hover:opacity-90"
                style={{ backgroundColor: 'var(--sv-primary)', color: 'var(--sv-on-primary)' }}
              >
                <Settings2 className="h-4 w-4" />
                Configurar Conexão Firebase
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
        </div>
      </div>

      {showConfigSheet && (
        <SquadBottomSheet
          title="Conectar ao Firebase"
          subtitle="Mesma database do SquadVault Android"
          icon={Settings2}
          size="md"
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
                className="rounded-[12px] px-4 py-2 text-[12.5px] font-bold"
                style={{ backgroundColor: 'var(--sv-primary)', color: 'var(--sv-on-primary)' }}
              >
                Salvar e Conectar
              </button>
            </>
          }
        >
          <div className="flex flex-col gap-3 text-[12.5px]">
            <p style={{ color: 'var(--sv-on-surface-variant)' }}>
              Cole abaixo o JSON do <strong>firebaseConfig</strong> (Firebase Console → Configurações do Projeto → Seus apps → Web) <strong>ou</strong> o conteúdo do arquivo{' '}
              <span className="font-mono-code">app/google-services.json</span>.
            </p>
            <textarea
              rows={8}
              value={configInput}
              onChange={(e) => setConfigInput(e.target.value)}
              placeholder='{"apiKey": "AIza...", "authDomain": "gen-lang-client-0139889209.firebaseapp.com", "projectId": "gen-lang-client-0139889209"}'
              className="font-mono-code w-full rounded-[12px] p-3 text-[11.5px] outline-none"
              style={{
                backgroundColor: 'var(--sv-bg)',
                border: '1px solid var(--sv-outline)',
                color: 'var(--sv-on-surface)',
              }}
            />
            {configError && (
              <div
                className="rounded-[10px] p-2.5 text-[12px]"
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
