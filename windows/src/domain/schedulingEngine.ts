import {
  type ScheduledEvent,
  parseEventType,
  tsToMillis,
} from '../types/models';

export interface RsvpSummary {
  goingCount: number;
  maybeCount: number;
  declinedCount: number;
}

export const SchedulingEngine = {
  summarizeRsvps(event: ScheduledEvent): RsvpSummary {
    let goingCount = 0;
    let maybeCount = 0;
    let declinedCount = 0;
    for (const raw of Object.values(event.rsvps ?? {})) {
      const up = String(raw).toUpperCase();
      if (up === 'GOING') goingCount++;
      else if (up === 'MAYBE') maybeCount++;
      else if (up === 'DECLINED') declinedCount++;
    }
    return { goingCount, maybeCount, declinedCount };
  },

  findOverlappingReservations(
    existingEvents: ScheduledEvent[],
    accountId: string | null | undefined,
    newStartMillis: number,
    newDurationMinutes: number,
    ignoreEventId?: string,
  ): ScheduledEvent[] {
    if (!accountId?.trim()) return [];
    const newEndMillis = newStartMillis + newDurationMinutes * 60_000;
    return existingEvents.filter((ev) => {
      if (ignoreEventId && ev.id === ignoreEventId) return false;
      if (parseEventType(ev.type) !== 'SLOT_RESERVATION') return false;
      if (ev.accountId !== accountId) return false;
      const start = tsToMillis(ev.startAt);
      if (start === null) return false;
      const end = start + ev.durationMinutes * 60_000;
      return newStartMillis < end && newEndMillis > start;
    });
  },
};
