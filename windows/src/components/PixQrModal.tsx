import React, { useEffect, useState } from 'react';
import QRCode from 'qrcode';
import { Check, Copy, QrCode } from 'lucide-react';
import { PixEngine } from '../domain/pixEngine';
import { formatBrlCents } from '../domain/settlementEngine';
import { SquadBottomSheet } from './Common';

interface PixQrModalProps {
  recipientName: string;
  pixKey: string;
  pixCity: string;
  amountCents: number;
  description: string;
  onDismiss: () => void;
  onConfirmPaid?: () => void;
}

export const PixQrModal: React.FC<PixQrModalProps> = ({
  recipientName,
  pixKey,
  pixCity,
  amountCents,
  description,
  onDismiss,
  onConfirmPaid,
}) => {
  const [qrDataUrl, setQrDataUrl] = useState<string | null>(null);
  const [copied, setCopied] = useState(false);

  const brCode = pixKey.trim()
    ? PixEngine.generateBrCode(pixKey, recipientName, pixCity || 'SAO PAULO', amountCents)
    : '';

  useEffect(() => {
    if (!brCode) {
      setQrDataUrl(null);
      return;
    }
    QRCode.toDataURL(brCode, { width: 210, margin: 1, errorCorrectionLevel: 'L' })
      .then(setQrDataUrl)
      .catch(() => setQrDataUrl(null));
  }, [brCode]);

  const copyBrCode = async () => {
    if (!brCode) return;
    await navigator.clipboard.writeText(brCode);
    setCopied(true);
    setTimeout(() => setCopied(false), 2500);
  };

  return (
    <SquadBottomSheet
      size="sm"
      title={`Pix para ${recipientName}`}
      subtitle={`${formatBrlCents(amountCents)} · ${description}`}
      icon={QrCode}
      onDismiss={onDismiss}
      footer={
        <>
          <button
            type="button"
            onClick={onDismiss}
            className="rounded-[12px] px-3.5 py-2 text-[12.5px] font-semibold"
            style={{ color: 'var(--sv-on-surface-variant)' }}
          >
            Fechar
          </button>
          {onConfirmPaid && (
            <button
              type="button"
              onClick={() => {
                onConfirmPaid();
                onDismiss();
              }}
              className="rounded-[12px] px-4 py-2 text-[12.5px] font-semibold"
              style={{ backgroundColor: 'var(--sv-primary)', color: 'var(--sv-on-primary)' }}
            >
              Marcar como Pago
            </button>
          )}
        </>
      }
    >
      {!pixKey.trim() ? (
        <div
          className="rounded-[14px] p-4 text-[12.5px]"
          style={{
            backgroundColor: 'var(--sv-error-container)',
            color: 'var(--sv-on-error-container)',
          }}
        >
          {recipientName} ainda não cadastrou uma Chave Pix em <strong>Configurações → Perfil & Pix</strong>.
        </div>
      ) : (
        <div className="flex flex-col items-center gap-3">
          {qrDataUrl && (
            <div className="rounded-[18px] bg-white p-3 shadow-md">
              <img src={qrDataUrl} alt="QR Code Pix" className="h-[196px] w-[196px]" />
            </div>
          )}
          <div
            className="font-mono-code selectable w-full truncate rounded-[10px] px-3 py-2 text-center text-[11.5px]"
            style={{
              backgroundColor: 'var(--sv-bg)',
              border: '1px solid var(--sv-card-border)',
              color: 'var(--sv-on-surface-variant)',
            }}
          >
            Chave: {pixKey}
          </div>
          <button
            type="button"
            onClick={copyBrCode}
            className="flex h-11 w-full items-center justify-center gap-2 rounded-[12px] text-[12.5px] font-semibold transition-colors"
            style={{
              backgroundColor: copied ? 'var(--sv-success-container)' : 'transparent',
              border: `1px solid ${copied ? 'var(--sv-status-available)' : 'var(--sv-outline)'}`,
              color: copied ? 'var(--sv-status-available)' : 'var(--sv-on-surface)',
            }}
          >
            {copied ? <Check className="h-4 w-4" /> : <Copy className="h-4 w-4" />}
            {copied ? 'Pix Copia e Cola copiado!' : 'Copiar Pix Copia e Cola'}
          </button>
        </div>
      )}
    </SquadBottomSheet>
  );
};
