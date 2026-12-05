import { describe, expect, it } from 'vitest';
import type { AlgorithmGrowth, StudyPointResult } from '../api/types';
import complexity from '../test/fixtures/study-complexity.json';
import { compact, finishedCount, growthRows, logTicks, parseCounts } from './studies';

describe('study helpers', () => {
  it('parses typed levels and sizes', () => {
    expect(parseCounts('1, 2;4  8')).toEqual({ values: [1, 2, 4, 8] });
    expect(parseCounts('64_000, 128000')).toEqual({ values: [64000, 128000] });
    expect(parseCounts('')).toEqual({ values: [] });
    expect(parseCounts('2, 0').error).toMatch(/at least 1/);
    expect(parseCounts('1.5').error).toMatch(/whole numbers/);
  });

  it('counts finished experiments of every final status', () => {
    expect(finishedCount({ COMPLETED: 3, FAILED: 1, CANCELLED: 1, RUNNING: 2, QUEUED: 4 })).toBe(5);
  });

  it('lays out one column per algorithm by size, skipping what was not measured', () => {
    const rows = growthRows(complexity.complexity!.algorithms as AlgorithmGrowth[], complexity.points as StudyPointResult[], 'timeMs');
    expect(rows.map((r) => r.size)).toEqual([4000, 8000, 16000, 32000, 64000]);
    expect(Object.keys(rows[0]).sort()).toEqual(['size', 'sort.insertion', 'sort.merge']);
    const merge = complexity.points.find((p) => p.algorithm === 'sort.merge' && p.size === 64000)!;
    expect(rows[4]['sort.merge']).toBe(merge.timeMs);
    expect(growthRows([], complexity.points as StudyPointResult[], 'timeMs')).toEqual([]);
  });

  it('chooses logarithmic ticks: 1, 2, 5 steps over a narrow range, decades over a wide one', () => {
    expect(logTicks(4000, 64000)).toEqual([5000, 10000, 20000, 50000]);
    expect(logTicks(0.2, 15)).toEqual([0.2, 0.5, 1, 2, 5, 10]);
    expect(logTicks(0.2, 400)).toEqual([1, 10, 100]);
    expect(logTicks(0.5, 20000)).toEqual([1, 10, 100, 1000, 10000]);
    expect(logTicks(0, 10)).toEqual([]);
    expect(compact(64000)).toBe('64K');
    expect(compact(2_000_000)).toBe('2M');
  });
});
