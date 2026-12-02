import type { DiscordTrigger } from '../types/models';

const EMBED_COLORS: Record<DiscordTrigger, number> = {
  CHECK_IN_OUT: 0x5eead4,
  QUEUE_OFFER: 0x38bdf8,
  NEW_EVENT: 0xcba6f7,
  NEW_CROWDFUND: 0xfbbf24,
  CROWDFUND_DONE: 0x34d399,
  TWO_FA_REQUEST: 0xfb7185,
  NEW_GAME: 0x818cf8,
};

export const DiscordWebhookEngine = {
  buildPayload(
    familyName: string,
    familyEmoji: string,
    trigger: DiscordTrigger,
    title: string,
    description: string,
    fields: Array<[string, string]> = [],
  ): string {
    const embed: Record<string, unknown> = {
      title: `${familyEmoji} ${title}`,
      description,
      color: EMBED_COLORS[trigger],
      footer: { text: `SquadVault • ${familyName}` },
    };
    if (fields.length > 0) {
      embed.fields = fields.map(([name, value]) => ({ name, value, inline: true }));
    }
    return JSON.stringify({
      username: 'SquadVault',
      embeds: [embed],
    });
  },
};
