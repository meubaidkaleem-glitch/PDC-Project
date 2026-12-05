/** Helpers of the study pages (docs/studies.md). The analysis itself is the backend's; these only present it. */
import type { AlgorithmGrowth, FindingSeverity, GrowthVerdict, StudyPointResult } from '../api/types';
import type { Tone } from '../components/ui';

/**
 * Parses a list of positive whole numbers typed as "1, 2, 4" (commas, spaces or semicolons; thousands may be
 * written with underscores). An empty text is an empty list: the backend then uses its defaults.
 */
export function parseCounts(text: string): { values: number[]; error?: string } {
  const parts = text.split(/[\s,;]+/).filter(Boolean);
  const values = parts.map((p) => Number(p.replace(/_/g, '')));
  if (values.some((v) => !Number.isInteger(v) || v < 1)) return { values: [], error: 'Enter whole numbers of at least 1, separated by commas' };
  return { values };
}

export const VERDICTS: Record<GrowthVerdict, { label: string; tone: Tone }> = {
  CONSISTENT: { label: 'consistent', tone: 'green' },
  GROWS_FASTER: { label: 'grows faster', tone: 'amber' },
  GROWS_SLOWER: { label: 'grows slower', tone: 'blue' },
  INSUFFICIENT_DATA: { label: 'no verdict', tone: 'gray' },
};

export const SEVERITIES: Record<FindingSeverity, { label: string; tone: Tone }> = {
  WARNING: { label: 'warning', tone: 'amber' },
  INFO: { label: 'finding', tone: 'blue' },
  NOTE: { label: 'note', tone: 'gray' },
};

/** How many experiments of a study have finished (completed, failed or cancelled). */
export function finishedCount(counts: Record<string, number>): number {
  return ['COMPLETED', 'FAILED', 'CANCELLED'].reduce((sum, s) => sum + (counts[s] ?? 0), 0);
}

/**
 * Rows for a chart of a measured quantity against the problem size, one column per algorithm (by its id); a size
 * an algorithm was not measured at has no value there, so its line skips it.
 */
export function growthRows(algorithms: AlgorithmGrowth[], points: StudyPointResult[], quantity: 'timeMs' | 'memoryBytes'):
  Record<string, number>[] {
  const bySize = new Map<number, Record<string, number>>();
  for (const p of points) {
    const value = p[quantity];
    if (p.size === null || value === null || value <= 0 || !algorithms.some((a) => a.algorithm === p.algorithm)) continue;
    const row = bySize.get(p.size) ?? { size: p.size };
    row[p.algorithm] = value;
    bySize.set(p.size, row);
  }
  return [...bySize.values()].sort((a, b) => a.size - b.size);
}

/** Powers of ten (and 2× and 5× them when the range is narrow) within [min, max], for logarithmic axes. */
export function logTicks(min: number, max: number): number[] {
  if (!(min > 0) || !(max >= min)) return [];
  const narrow = Math.log10(max) - Math.log10(min) <= 2;
  const ticks: number[] = [];
  for (let e = Math.floor(Math.log10(min)); e <= Math.ceil(Math.log10(max)); e++) {
    for (const m of narrow ? [1, 2, 5] : [1]) {
      const t = m * 10 ** e;
      if (t >= min * 0.999 && t <= max * 1.001) ticks.push(t);
    }
  }
  return ticks;
}

/** A compact number for axis ticks: 64,000 → 64k, 2,000,000 → 2M. */
export function compact(value: number): string {
  return new Intl.NumberFormat('en-US', { notation: 'compact', maximumSignificantDigits: 3 }).format(value);
}
