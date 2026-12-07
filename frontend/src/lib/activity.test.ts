import { describe, expect, it } from 'vitest';
import type { EventView } from '../api/types';
import { shortenIds, summarizeActivity } from './activity';

function event(id: number, type: string, experimentId: string | null, message = `event ${id}`): EventView {
  return { id, experimentId, runId: null, taskRef: null, workerId: null, source: 'RUNTIME', type, severity: 'INFO',
    message, details: {}, simulated: false, occurredAt: `2026-12-07T16:0${id}:00Z` };
}

describe('activity summary', () => {
  it('shortens long identifiers and keeps their suffix', () => {
    expect(shortenIds('task cea6ce57-e14a-4d63-93fa-b1780904fc60-r1 COMPLETED'))
      .toBe('task cea6ce57…-r1 COMPLETED');
    expect(shortenIds('Worker local-1 registered')).toBe('Worker local-1 registered');
  });

  it('merges events of the same type for the same experiment that follow each other', () => {
    const items = summarizeActivity([event(9, 'TASK_STATUS_CHANGED', 'a', 'newest'), event(8, 'TASK_STATUS_CHANGED', 'a'),
      event(7, 'TASK_STATUS_CHANGED', 'a'), event(6, 'RUN_FINISHED', 'a'), event(5, 'TASK_STATUS_CHANGED', 'a'),
      event(4, 'TASK_STATUS_CHANGED', 'b')]);
    expect(items.map((i) => [i.type, i.experimentId, i.count])).toEqual([['TASK_STATUS_CHANGED', 'a', 3],
      ['RUN_FINISHED', 'a', 1], ['TASK_STATUS_CHANGED', 'a', 1], ['TASK_STATUS_CHANGED', 'b', 1]]);
    expect(items[0].message).toBe('newest');
    expect(items[0].occurredAt).toBe('2026-12-07T16:09:00Z');
  });

  it('keeps an empty list empty', () => {
    expect(summarizeActivity([])).toEqual([]);
  });
});
