import type { EventView } from '../api/types';

/** One line of the overview's activity list: an event, or several alike in a row. */
export interface ActivityItem {
  key: string;
  type: string;
  severity: EventView['severity'];
  message: string;
  experimentId: string | null;
  count: number;
  occurredAt: string;
}

const UUID = /\b([0-9a-f]{8})-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{12}(-[a-z0-9]+)?\b/gi;

/** Shortens identifiers such as task and experiment ids to their first 8 characters, which are enough to tell them apart. */
export function shortenIds(message: string): string {
  return message.replace(UUID, (_, head: string, suffix?: string) => `${head}…${suffix ?? ''}`);
}

/**
 * Merges events of the same type for the same experiment that follow each other (newest first, as listed), so that
 * a run's many status changes take one line with a count; the newest event's message and time are kept.
 */
export function summarizeActivity(events: EventView[]): ActivityItem[] {
  const items: ActivityItem[] = [];
  for (const e of events) {
    const last = items[items.length - 1];
    if (last && last.type === e.type && last.experimentId === e.experimentId && last.severity === e.severity) {
      last.count += 1;
      continue;
    }
    items.push({ key: String(e.id ?? e.occurredAt + e.type), type: e.type, severity: e.severity,
      message: shortenIds(e.message), experimentId: e.experimentId, count: 1, occurredAt: e.occurredAt });
  }
  return items;
}
