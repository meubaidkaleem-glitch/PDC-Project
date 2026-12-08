import { Bar, BarChart, CartesianGrid, Legend, Line, LineChart, ReferenceLine, ResponsiveContainer, Tooltip, XAxis, YAxis } from 'recharts';
import type { AlgorithmGrowth, ScalingAnalysis, StrategyAnalysis, StudyPointResult } from '../api/types';
import { formatBytes, formatDuration } from '../lib/format';
import { modeLabel } from '../lib/labels';
import { compact, growthRows, logTicks } from '../lib/studies';

const AXIS = { fontSize: 12, fill: 'var(--chart-ink)' };
const legendText = (value: string) => <span style={{ color: 'var(--chart-ink)' }}>{value}</span>;

/** Series colours in a fixed order: the n-th algorithm of a study always has the n-th colour. */
export const seriesColor = (index: number) => `var(--series-${(index % 7) + 1})`;

/**
 * Measured speedup against the number of threads or workers, with the ideal (speedup = p) and, when it could be
 * fitted, Amdahl's law. The x axis is logarithmic, so doubling levels are evenly spaced.
 */
export function SpeedupChart({ scaling }: { scaling: ScalingAnalysis }) {
  const fit = scaling.fit;
  if (!fit) return null;
  const levels = fit.points.map((p) => p.p);
  const amdahl = fit.serialFraction !== null && !fit.superlinear;
  const rows = fit.points.map((p) => ({ p: p.p, measured: p.speedup, ideal: p.p, amdahl: amdahl ? p.amdahlSpeedup : null }));
  const log = levels.length > 1 && levels[levels.length - 1] / levels[0] >= 2;
  const summary = fit.points.map((p) => `${p.p}: ${p.speedup.toFixed(2)}×`).join(', ');
  return (
    <div className="h-72" role="img" aria-label={`Speedup against the number of ${scaling.unit}: ${summary}`}>
      <ResponsiveContainer width="100%" height="100%">
        <LineChart data={rows} margin={{ top: 12, right: 16, bottom: 8, left: 0 }}>
          <CartesianGrid strokeDasharray="3 3" stroke="var(--chart-grid)" />
          <XAxis dataKey="p" type="number" scale={log ? 'log' : 'linear'} domain={log ? [levels[0] / 1.15, levels[levels.length - 1] * 1.15] : ['dataMin', 'dataMax']}
            ticks={levels} tick={AXIS} allowDataOverflow
            label={{ value: `Number of ${scaling.unit}`, position: 'insideBottom', offset: -4, fill: 'var(--chart-ink)', fontSize: 12 }} height={40} />
          <YAxis tick={AXIS} domain={[0, 'auto']} tickFormatter={(v: number) => `${v}×`} width={44} />
          <Tooltip labelFormatter={(p) => `${p} ${scaling.unit}`}
            formatter={(v, name) => [v === null || v === undefined ? '—' : `${Number(v).toFixed(2)}×`, String(name)]} />
          <Legend verticalAlign="top" height={28} wrapperStyle={{ fontSize: 12 }} formatter={legendText}
            itemSorter={(item) => ['measured', 'amdahl', 'ideal'].indexOf(String(item.dataKey))} />
          <Line dataKey="ideal" name={`Ideal (speedup = ${scaling.unit})`} stroke="var(--chart-ink)" strokeDasharray="4 4"
            strokeWidth={1.5} dot={false} isAnimationActive={false} />
          {amdahl && (
            <Line dataKey="amdahl" name={`Amdahl's law, f = ${(100 * fit.serialFraction!).toFixed(1)}%`} stroke="var(--series-2)"
              strokeDasharray="6 3" strokeWidth={2} dot={false} isAnimationActive={false} />
          )}
          <Line dataKey="measured" name="Measured speedup" stroke="var(--series-1)" strokeWidth={2}
            dot={{ r: 4, strokeWidth: 2, stroke: 'var(--chart-surface)', fill: 'var(--series-1)' }} isAnimationActive={false} />
        </LineChart>
      </ResponsiveContainer>
    </div>
  );
}

/** The analysed (fastest measured) time of every level, with the sequential run as a reference line. */
export function ScalingTimeChart({ scaling }: { scaling: ScalingAnalysis }) {
  const fit = scaling.fit;
  if (!fit) return null;
  const rows = fit.points.map((p) => ({ label: `${p.p}`, time: p.timeMs }));
  return (
    <div className="h-72" role="img" aria-label={`Time with each number of ${scaling.unit}: ${fit.points.map((p) => `${p.p}: ${formatDuration(p.timeMs)}`).join(', ')}`}>
      <ResponsiveContainer width="100%" height="100%">
        <BarChart data={rows} maxBarSize={56} margin={{ top: 8, right: 72, bottom: 8, left: 8 }}>
          <CartesianGrid strokeDasharray="3 3" stroke="var(--chart-grid)" vertical={false} />
          <XAxis dataKey="label" tick={AXIS} height={40}
            label={{ value: `Number of ${scaling.unit}`, position: 'insideBottom', offset: -4, fill: 'var(--chart-ink)', fontSize: 12 }} />
          <YAxis tick={AXIS} tickFormatter={(v: number) => (v === 0 ? '0' : formatDuration(v))} width={64} />
          <Tooltip labelFormatter={(p) => `${p} ${scaling.unit}`} formatter={(v) => [formatDuration(Number(v)), 'time']} />
          {scaling.baseline === 'SEQUENTIAL' && scaling.baselineMs !== null && (
            <ReferenceLine y={scaling.baselineMs} stroke="var(--chart-ink)" strokeDasharray="4 4"
              label={{ value: 'sequential', position: 'right', fill: 'var(--chart-ink)', fontSize: 11 }} />
          )}
          <Bar dataKey="time" fill="var(--series-1)" radius={[4, 4, 0, 0]} isAnimationActive={false} />
        </BarChart>
      </ResponsiveContainer>
    </div>
  );
}

/**
 * Time or allocated memory against the problem size n on log-log axes, one line per algorithm: on these axes a
 * power law n^k is a straight line of slope k, so steeper lines grow faster.
 */
export function GrowthChart({ algorithms, points, quantity }:
  { algorithms: AlgorithmGrowth[]; points: StudyPointResult[]; quantity: 'timeMs' | 'memoryBytes' }) {
  const rows = growthRows(algorithms, points, quantity);
  const shown = algorithms.filter((a) => rows.some((r) => a.algorithm in r));
  if (rows.length === 0 || shown.length === 0) return null;
  const format = quantity === 'timeMs' ? formatDuration : formatBytes;
  const sizes = rows.map((r) => r.size);
  const values = rows.flatMap((r) => shown.map((a) => r[a.algorithm]).filter((v): v is number => v !== undefined));
  const [minX, maxX] = [Math.min(...sizes), Math.max(...sizes)];
  const [minY, maxY] = [Math.min(...values), Math.max(...values)];
  const xTicks = logTicks(minX, maxX);
  // Bytes get ticks at round numbers of KiB or MiB (50 KiB, 100 KiB, …), not of bytes.
  const unit = quantity === 'memoryBytes' ? 1024 ** Math.max(0, Math.floor(Math.log(maxY) / Math.log(1024))) : 1;
  const yTicks = logTicks(minY / 1.3 / unit, maxY * 1.3 / unit).map((t) => t * unit);
  const what = quantity === 'timeMs' ? 'Time' : 'Allocated memory';
  return (
    <div className="h-80" role="img" aria-label={`${what} against the problem size on log-log axes for ${shown.map((a) => a.displayName).join(', ')}`}>
      <ResponsiveContainer width="100%" height="100%">
        <LineChart data={rows} margin={{ top: 8, right: 16, bottom: 8, left: 8 }}>
          <CartesianGrid strokeDasharray="3 3" stroke="var(--chart-grid)" />
          <XAxis dataKey="size" type="number" scale="log" domain={[minX / 1.15, maxX * 1.15]} allowDataOverflow
            ticks={xTicks.length >= 2 ? xTicks : sizes} tickFormatter={compact} tick={AXIS} height={40}
            label={{ value: 'Problem size n (log scale)', position: 'insideBottom', offset: -4, fill: 'var(--chart-ink)', fontSize: 12 }} />
          <YAxis type="number" scale="log" domain={[minY / 1.3, maxY * 1.3]} allowDataOverflow
            ticks={yTicks.length >= 2 ? yTicks : undefined} tickFormatter={(v: number) => format(v)} tick={AXIS} width={72} />
          <Tooltip labelFormatter={(n) => `n = ${Number(n).toLocaleString('en-US')}`}
            formatter={(v, name) => [format(Number(v)), String(name)]} />
          {shown.length > 1 && <Legend verticalAlign="top" height={28} wrapperStyle={{ fontSize: 12 }} formatter={legendText}
            itemSorter={(item) => algorithms.findIndex((a) => a.algorithm === item.dataKey)} />}
          {algorithms.map((a, i) => shown.includes(a) && (
            <Line key={a.algorithm} dataKey={a.algorithm} name={a.displayName} stroke={seriesColor(i)} strokeWidth={2} connectNulls
              dot={{ r: 4, strokeWidth: 2, stroke: 'var(--chart-surface)', fill: seriesColor(i) }} isAnimationActive={false} />
          ))}
        </LineChart>
      </ResponsiveContainer>
    </div>
  );
}

/** Colour of an execution mode in strategy charts, the same on every page. */
export const MODE_COLORS: Record<string, string> = {
  SEQUENTIAL_CPU: 'var(--series-7)',
  MULTITHREADED_CPU: 'var(--series-1)',
  DISTRIBUTED_CPU: 'var(--series-2)',
  GPU: 'var(--series-3)',
};

/**
 * Speedup over the sequential run of every algorithm in every compared mode, grouped by algorithm, with the
 * sequential run as the reference line at 1×. Large spreads (a GPU 100× faster next to threads 4× faster) use a
 * logarithmic axis so that every bar stays readable.
 */
export function StrategySpeedupChart({ strategy }: { strategy: StrategyAnalysis }) {
  const modes = strategy.modes.filter((m) => m !== 'SEQUENTIAL_CPU');
  const labels: Record<string, string> = Object.fromEntries(strategy.modes.map((m) => [m, strategy.ranking.find((r) => r.mode === m)?.label ?? modeLabel(m)]));
  const rows = strategy.algorithms.map((a) => {
    const row: Record<string, string | number | null> = { name: a.displayName };
    for (const m of modes) row[m] = a.modes.find((r) => r.mode === m)?.speedup ?? null;
    return row;
  });
  const values = rows.flatMap((r) => modes.map((m) => r[m])).filter((v): v is number => typeof v === 'number' && v > 0);
  if (values.length === 0) return null;
  const min = Math.min(1, ...values);
  const max = Math.max(1, ...values);
  const log = max / min >= 20;
  const summary = strategy.algorithms.map((a) => `${a.displayName}: ${a.modes.filter((r) => r.speedup !== null && r.mode !== 'SEQUENTIAL_CPU')
    .map((r) => `${r.label} ${r.speedup!.toFixed(2)}×`).join(', ')}`).join('; ');
  return (
    <div className="h-80" role="img" aria-label={`Speedup over sequential: ${summary}`}>
      <ResponsiveContainer width="100%" height="100%">
        <BarChart data={rows} margin={{ top: 8, right: 16, bottom: 8, left: 0 }}>
          <CartesianGrid strokeDasharray="3 3" stroke="var(--chart-grid)" vertical={false} />
          <XAxis dataKey="name" tick={AXIS} interval={0} height={40} />
          <YAxis tick={AXIS} width={52} scale={log ? 'log' : 'linear'} domain={log ? [min / 1.5, max * 1.5] : [0, 'auto']}
            allowDataOverflow tickFormatter={(v: number) => `${compact(v)}×`} />
          <Tooltip formatter={(v, name) => [v === null || v === undefined ? 'not run' : `${Number(v).toFixed(2)}×`, String(name)]} />
          <Legend verticalAlign="top" height={28} wrapperStyle={{ fontSize: 12 }} formatter={legendText} />
          <ReferenceLine y={1} stroke="var(--chart-ink)" strokeDasharray="4 4" label={{ value: 'sequential', position: 'insideTopLeft', fill: 'var(--chart-ink)', fontSize: 11 }} />
          {modes.map((m) => (
            <Bar key={m} dataKey={m} name={labels[m] ?? m} fill={MODE_COLORS[m] ?? 'var(--series-4)'} isAnimationActive={false} />
          ))}
        </BarChart>
      </ResponsiveContainer>
    </div>
  );
}
