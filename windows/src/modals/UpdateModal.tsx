import React, { useEffect, useState } from 'react';
import { Download, ExternalLink, Loader2, RefreshCw, Sparkles } from 'lucide-react';
import { resolveAppConfig } from '../config/firebase';
import {
  tauriBridge,
  type GitHubReleaseUpdate,
  type UpdateProgressPayload,
} from '../services/tauriBridge';
import { SquadBottomSheet, StatusPill } from '../components/Common';

export const UpdateAvailableModal: React.FC<{
  update: GitHubReleaseUpdate;
  onDismiss: () => void;
}> = ({ update, onDismiss }) => {
  const [updating, setUpdating] = useState(false);
  const [progress, setProgress] = useState<UpdateProgressPayload | null>(null);
  const [error, setError] = useState<string | null>(null);

  useEffect(() => {
    let unlisten: (() => void) | null = null;
    tauriBridge.onUpdateProgress((p) => setProgress(p)).then((u) => {
      unlisten = u;
    });
    return () => {
      if (unlisten) unlisten();
    };
  }, []);

  const sizeMb = update.assetSizeBytes
    ? `${(update.assetSizeBytes / (1024 * 1024)).toFixed(1).replace('.', ',')} MB`
    : null;

  const handleInstallPortable = async () => {
    if (!update.downloadUrl) {
      await tauriBridge.openExternalUrl(update.releasePageUrl);
      onDismiss();
      return;
    }
    setUpdating(true);
    setError(null);
    try {
      await tauriBridge.downloadAndApplyPortableUpdate(update.downloadUrl);
    } catch (e) {
      setError(e instanceof Error ? e.message : 'Erro ao atualizar automaticamente.');
      setUpdating(false);
    }
  };

  return (
    <SquadBottomSheet
      title="Nova atualização disponível!"
      subtitle={update.title}
      icon={Sparkles}
      onDismiss={() => {
        if (!updating) onDismiss();
      }}
      footer={
        <>
          <button
            type="button"
            disabled={updating}
            onClick={() => tauriBridge.openExternalUrl(update.releasePageUrl)}
            className="inline-flex items-center gap-1 px-2.5 py-2 text-[12px] font-semibold disabled:opacity-40"
            style={{ color: 'var(--sv-on-surface-variant)' }}
          >
            GitHub
            <ExternalLink className="h-3.5 w-3.5" />
          </button>
          <button
            type="button"
            disabled={updating}
            onClick={onDismiss}
            className="px-2.5 py-2 text-[12px] font-semibold disabled:opacity-40"
            style={{ color: 'var(--sv-on-surface-variant)' }}
          >
            Depois
          </button>
          <button
            type="button"
            disabled={updating}
            onClick={handleInstallPortable}
            className="inline-flex items-center gap-1.5 rounded-[12px] px-3.5 py-2 text-[12px] font-bold disabled:opacity-65"
            style={{ backgroundColor: 'var(--sv-primary)', color: 'var(--sv-on-primary)' }}
          >
            {updating ? <Loader2 className="h-4 w-4 animate-spin" /> : <Download className="h-4 w-4" />}
            {updating
              ? 'Atualizando...'
              : update.downloadUrl
                ? 'Atualizar Agora'
                : 'Abrir Release'}
          </button>
        </>
      }
    >
      <div className="flex flex-col gap-3">
        <div className="flex flex-wrap gap-1.5">
          <StatusPill text={`v${update.currentVersion} → v${update.latestVersion}`} color="#34D399" />
          {sizeMb && <StatusPill text={`Portable EXE · ${sizeMb}`} color="#CBA6F7" />}
        </div>

        <div
          className="max-h-40 overflow-y-auto rounded-[12px] p-3 text-[12px] whitespace-pre-wrap leading-relaxed"
          style={{
            backgroundColor: 'var(--sv-bg)',
            border: '1px solid var(--sv-card-border)',
            color: 'var(--sv-on-surface)',
          }}
        >
          {update.releaseNotes}
        </div>

        {updating && (
          <div className="flex flex-col gap-1.5">
            <div className="flex justify-between font-mono-code text-[11px]" style={{ color: 'var(--sv-primary)' }}>
              <span>
                {progress?.stage === 'verifying'
                  ? 'Verificando executável...'
                  : progress?.stage === 'applying'
                    ? 'Substituindo executável e reiniciando...'
                    : 'Baixando atualização portátil...'}
              </span>
              <span>{progress?.percent ?? 0}%</span>
            </div>
            <div className="h-2 w-full overflow-hidden rounded-full" style={{ backgroundColor: 'var(--sv-bg)' }}>
              <div
                className="h-full rounded-full transition-all"
                style={{ width: `${progress?.percent ?? 0}%`, backgroundColor: 'var(--sv-primary)' }}
              />
            </div>
          </div>
        )}

        {error && (
          <div
            className="rounded-[10px] p-2.5 text-[11.5px]"
            style={{ backgroundColor: 'var(--sv-error-container)', color: 'var(--sv-on-error-container)' }}
          >
            {error}
          </div>
        )}
      </div>
    </SquadBottomSheet>
  );
};

export const AppUpdateSettingsCard: React.FC<{
  appVersion: string;
  onUpdateFound: (update: GitHubReleaseUpdate) => void;
}> = ({ appVersion, onUpdateFound }) => {
  const repo = resolveAppConfig().githubRepo;
  const [checking, setChecking] = useState(false);
  const [statusText, setStatusText] = useState<string | null>(null);
  const [statusIsError, setStatusIsError] = useState(false);

  const handleCheck = async () => {
    setChecking(true);
    setStatusText(null);
    setStatusIsError(false);
    try {
      const res = await tauriBridge.checkForGitHubUpdate(repo);
      if (res.status === 'update_available' && res.update) {
        setStatusIsError(false);
        setStatusText(`Nova versão disponível: v${res.update.latestVersion}!`);
        onUpdateFound(res.update);
      } else if (res.status === 'up_to_date') {
        setStatusIsError(false);
        setStatusText(`Você já está na versão mais recente (v${res.currentVersion}).`);
      } else {
        setStatusIsError(true);
        setStatusText(res.message || 'Erro ao verificar atualizações.');
      }
    } finally {
      setChecking(false);
    }
  };

  return (
    <div
      className="flex flex-col gap-2.5 rounded-[14px] p-3"
      style={{ backgroundColor: 'var(--sv-bg)', border: '1px solid var(--sv-card-border)' }}
    >
      <div className="flex items-center justify-between">
        <div>
          <div className="text-[12.5px] font-bold">Atualização Automática (GitHub)</div>
          <div className="font-mono-code text-[10px]" style={{ color: 'var(--sv-on-surface-variant)' }}>
            {repo} · Portable v{appVersion}
          </div>
        </div>
        <StatusPill text={`v${appVersion}`} color="#CBA6F7" />
      </div>

      {statusText && (
        <div
          className="text-[11.5px]"
          style={{ color: statusIsError ? 'var(--sv-error)' : 'var(--sv-status-available)' }}
        >
          {statusText}
        </div>
      )}

      <div className="grid grid-cols-2 gap-2">
        <button
          type="button"
          disabled={checking}
          onClick={handleCheck}
          className="inline-flex h-9 items-center justify-center gap-1.5 rounded-[10px] text-[11.5px] font-bold"
          style={{ backgroundColor: 'var(--sv-primary-container)', color: 'var(--sv-primary)' }}
        >
          <RefreshCw className={`h-3.5 w-3.5 ${checking ? 'animate-spin' : ''}`} />
          Verificar agora
        </button>
        <button
          type="button"
          onClick={() => tauriBridge.openExternalUrl(`https://github.com/${repo}/releases`)}
          className="inline-flex h-9 items-center justify-center gap-1 rounded-[10px] text-[11.5px] font-semibold"
          style={{ border: '1px solid var(--sv-outline)', color: 'var(--sv-on-surface)' }}
        >
          <ExternalLink className="h-3.5 w-3.5" />
          Releases
        </button>
      </div>
    </div>
  );
};
