function emvField(id: string, value: string): string {
  return `${id}${String(value.length).padStart(2, '0')}${value}`;
}

function sanitizeAscii(input: string, maxLen: number, fallback: string): string {
  const cleaned = input
    .trim()
    .normalize('NFD')
    .replace(/[\u0300-\u036f]/g, '')
    .replace(/[^A-Za-z0-9 @._\-/]/g, '')
    .trim()
    .slice(0, maxLen);
  return cleaned || fallback;
}

export const PixEngine = {
  crc16Ccitt(payload: string): string {
    const bytes = new TextEncoder().encode(payload);
    let crc = 0xffff;
    for (const b of bytes) {
      crc ^= (b & 0xff) << 8;
      for (let i = 0; i < 8; i++) {
        crc = (crc & 0x8000) !== 0 ? ((crc << 1) ^ 0x1021) & 0xffff : (crc << 1) & 0xffff;
      }
    }
    return crc.toString(16).toUpperCase().padStart(4, '0');
  },

  generateBrCode(
    pixKey: string,
    merchantName: string,
    merchantCity: string,
    amountCents: number | null = null,
    txId: string = 'SQUADVAULT',
  ): string {
    const cleanKey = pixKey.trim();
    if (!cleanKey) return '';

    const cleanName = sanitizeAscii(merchantName, 25, 'SQUADVAULT').toUpperCase();
    const cleanCity = sanitizeAscii(merchantCity, 15, 'SAO PAULO').toUpperCase();
    const cleanTxId = sanitizeAscii(txId.replace(/ /g, ''), 25, 'SQUADVAULT');

    const merchantAccount = emvField('00', 'br.gov.bcb.pix') + emvField('01', cleanKey);
    const additionalData = emvField('05', cleanTxId);

    let payload = '';
    payload += emvField('00', '01');
    payload += emvField('26', merchantAccount);
    payload += emvField('52', '0000');
    payload += emvField('53', '986');
    if (amountCents !== null && amountCents > 0) {
      payload += emvField('54', (amountCents / 100).toFixed(2));
    }
    payload += emvField('58', 'BR');
    payload += emvField('59', cleanName);
    payload += emvField('60', cleanCity);
    payload += emvField('62', additionalData);
    payload += '6304';

    return payload + PixEngine.crc16Ccitt(payload);
  },
};
