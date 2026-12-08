import { useEffect, useState } from 'react';
import { Link, useSearchParams } from 'react-router';
import { AlertTriangle, Info, XCircle } from 'lucide-react';
import { Bar, BarChart, CartesianGrid, ErrorBar, Legend, ReferenceLine, ResponsiveContainer, Scatter, ScatterChart, Tooltip, XAxis, YAxis } from 'recharts';
import { api, ApiError } from '../api/client';
import { useApi } from '../api/hooks';
import type { AmdahlView, ComparedExperiment, Comparison, ComparisonBasis, ComparisonIssue, ExecutionMode, OverviewRow, Stats, WorkloadGroup } from '../api/types';
import { Badge, Button, Card, EmptyState, ErrorState, Field, Notice, PageHeader, SelectInput, Spinner, Stat, Table } from '../components/ui';
import { formatDate, formatDuration, formatMetric, formatNumber } from '../lib/format';
import { metricLabel, MODE_SHORT, modeLabel } from '../lib/labels';
import { usePreferences } from '../lib/preferences';
import { DownloadLinks } from './ReportsPage';

/** Phases of the time breakdown, in execution order, with the chart colour slot of each. */
const PHASES: { key: string; label: string; metrics: string[]; color: string }[] = [
  { key: 'waiting', label: 'Waiting to start', metrics: ['waiting'], color: 'var(--series-1)' },
  { key: 'preparation', label: 'Validation and input', metrics: ['validation_time', 'input_preparation_time'], color: 'var(--series-2)' },
  { key: 'partitioning', label: 'Partitioning', metrics: ['partitioning_time'], color: 'var(--series-3)' },
  { key: 'compute', label: 'Compute', metrics: ['compute_time'], color: 'var(--series-4)' },
  { key: 'aggregation', label: 'Aggregation', metrics: ['aggregation_time'], color: 'var(--series-5)' },
  { key: 'verification', label: 'Verification', metrics: ['verification_time'], color: 'var(--series-6)' },
  { key: 'other', label: 'Other (storing the result, scheduling, transfer)', metrics: ['other'], color: 'var(--series-7)' },
];

const BASES: { id: ComparisonBasis; label: string }[] = [
  { id: 'EXECUTION_TIME', label: 'Core execution time' },
  { id: 'WALL_TIME', label: 'Wall time' },
];

const INDICATOR_UNITS: Record<string, string> = {
  communication_ratio: 'ratio', worker_utilization: 'ratio', load_imbalance: 'ratio', cpu_utilization: 'ratio',
  transfer_time_sum: 'ms', bytes_sent: 'bytes', bytes_received: 'bytes', attempts: 'count', retries: 'count',
  failed_attempts: 'count',
};

const AXIS = { fontSize: 12, fill: 'var(--chart-ink)' };

export function AnalysisPage() {
  const [search, setSearch] = useSearchParams();
  const ids = (search.get('ids') ?? '').split(',').map((s) => s.trim()).filter(Boolean);
  const baseline = search.get('baseline') ?? undefined;
  const basis = (search.get('basis') as ComparisonBasis | null) ?? undefined;
  const update = (changes: Record<string, string>) => {
    const next: Record<string, string> = { ids: ids.join(',') };
    if (baseline) next.baseline = baseline;
    if (basis) next.basis = basis;
    setSearch({ ...next, ...changes });
  };
  return (
    <>
      <PageHeader title="Performance analysis" description="Compare completed experiments of the same workload: measured times, variation, speedup and efficiency against a baseline. Every figure is computed from stored runs." />
      {ids.length >= 2
        ? <ComparisonView ids={ids} baseline={baseline} basis={basis} onBaseline={(id) => update({ baseline: id })} onBasis={(b) => update({ basis: b })} />
        : (
          <>
            {ids.length === 1 && <div className="mb-4"><Notice tone="amber">Select at least two experiments to compare.</Notice></div>}
            <Overview />
            <div className="mt-4"><Workloads /></div>
          </>
        )}
    </>
  );
}

function Workloads() {
  const groups = useApi<WorkloadGroup[]>('/api/v1/analysis/workloads');
  if (groups.loading && !groups.data) return <Spinner label="Grouping completed experiments" />;
  if (groups.error) return <ErrorState error={groups.error} onRetry={groups.reload} />;
  if (!groups.data || groups.data.length === 0) {
    return (
      <Card>
        <EmptyState title="No completed experiments yet" action={<Link to="/tasks/new" className="text-sm text-blue-700 hover:underline dark:text-blue-400">Create a task</Link>}>
          Run the same task in different modes (or with different settings), then compare them here.
        </EmptyState>
      </Card>
    );
  }
  return (
    <Card title="Workloads" subtitle="Completed experiments grouped by algorithm and size. Compare a group, or pick experiments in the history.">
      <Table>
        <thead><tr><th>Algorithm</th><th>Size</th><th>Experiments</th><th>Modes</th><th>Last completed</th><th><span className="sr-only">Actions</span></th></tr></thead>
        <tbody>
          {groups.data.map((g) => (
            <tr key={g.key}>
              <td className="font-mono text-xs">{g.algorithm} {g.algorithmVersion}</td>
              <td className="text-xs">{dimensionsText(g.dimensions)}</td>
              <td className="tabular-nums">{g.experiments}</td>
              <td><div className="flex flex-wrap gap-1">{Object.entries(g.modes).map(([m, n]) => <Badge key={m}>{MODE_SHORT[m as keyof typeof MODE_SHORT] ?? m} {n}</Badge>)}</div></td>
              <td className="whitespace-nowrap text-xs">{formatDate(g.lastCompletedAt)}</td>
              <td>
                {g.experimentIds.length >= 2
                  ? <Link className="text-sm text-blue-700 hover:underline dark:text-blue-400" to={`/analysis?ids=${g.experimentIds.join(',')}`}>Compare {g.experimentIds.length}</Link>
                  : <span className="text-xs text-slate-500">one experiment</span>}
              </td>
            </tr>
          ))}
        </tbody>
      </Table>
    </Card>
  );
}

interface ViewProps {
  ids: string[];
  baseline: string | undefined;
  basis: ComparisonBasis | undefined;
  onBaseline: (id: string) => void;
  onBasis: (basis: ComparisonBasis) => void;
}

function ComparisonView({ ids, baseline, basis, onBaseline, onBasis }: ViewProps) {
  const { level } = usePreferences();
  const advanced = level === 'advanced';
  const [comparison, setComparison] = useState<Comparison>();
  const [error, setError] = useState<ApiError>();
  const key = ids.join(',') + '|' + (baseline ?? '') + '|' + (basis ?? '');

  useEffect(() => {
    let cancelled = false;
    setError(undefined);
    api<Comparison>('/api/v1/analysis/compare', { body: { experimentIds: ids, baselineId: baseline ?? null, basis: basis ?? null } })
      .then((c) => { if (!cancelled) setComparison(c); })
      .catch((e: unknown) => { if (!cancelled) setError(e instanceof ApiError ? e : new ApiError(0, 'UNKNOWN', String(e))); });
    return () => { cancelled = true; };
    // The key covers ids and baseline, which are new arrays on every render.
  }, [key]); // eslint-disable-line react-hooks/exhaustive-deps

  if (error) return <ErrorState error={error} />;
  if (!comparison) return <Spinner label="Comparing" />;
  const c = comparison;
  const measured = c.experiments.filter((e) => e.wallTime);
  const number = (e: ComparedExperiment) => c.experiments.indexOf(e) + 1;
  const tick = (e: ComparedExperiment) => `${number(e)}. ${MODE_SHORT[e.mode] ?? e.mode}`;
  const time = (e: ComparedExperiment): Stats | null => (c.basis === 'EXECUTION_TIME' ? e.executionTime : e.wallTime);
  const basisLabel = BASES.find((b) => b.id === c.basis)?.label ?? c.basis;

  return (
    <div className="space-y-4">
      <div className="flex flex-wrap items-center justify-between gap-3">
        <Link to="/analysis" className="text-sm text-blue-700 hover:underline dark:text-blue-400">All workloads</Link>
        <DownloadLinks label="Download this comparison" href={(f) => {
          const q = new URLSearchParams({ format: f, ids: ids.join(','), basis: c.basis });
          if (c.baselineId) q.set('baseline', c.baselineId);
          return `/api/v1/analysis/report?${q}`;
        }} />
      </div>
      <div className="grid gap-3 md:grid-cols-2">
        <Field label="Compare by" htmlFor="basis" hint={c.basisDescription}>
          <SelectInput id="basis" value={c.basis} onChange={(e) => onBasis(e.target.value as ComparisonBasis)}>
            {BASES.map((b) => <option key={b.id} value={b.id}>{b.label}</option>)}
          </SelectInput>
        </Field>
        <Field label="Baseline" htmlFor="baseline" hint={c.baselineReason}>
          <SelectInput id="baseline" value={c.baselineId ?? ''} onChange={(e) => onBaseline(e.target.value)}>
            {c.experiments.map((e) => <option key={e.id} value={e.id} disabled={!e.wallTime}>{number(e)}. {e.name}</option>)}
          </SelectInput>
        </Field>
      </div>

      <Issues issues={c.issues} advanced={advanced} />

      <Card title="Findings" subtitle={`Speedup = baseline ÷ experiment, from the median ${basisLabel.toLowerCase()}`}>
        <ul className="list-disc space-y-1 pl-5 text-sm">{c.summary.map((s, i) => <li key={i}>{s}</li>)}</ul>
      </Card>

      <Card title="Experiments">
        <Table>
          <thead>
            <tr><th>#</th><th>Experiment</th><th>Mode</th><th>Runs</th><th>Median {basisLabel.toLowerCase()}</th><th>Fastest – slowest</th><th>Variation</th><th>Speedup</th><th>Efficiency</th><th>Result</th></tr>
          </thead>
          <tbody>
            {c.experiments.map((e) => (
              <tr key={e.id}>
                <td className="tabular-nums">{number(e)}</td>
                <td className="min-w-48">
                  <Link className="font-medium text-blue-700 hover:underline dark:text-blue-400" to={`/experiments/${e.id}`}>{e.name}</Link>
                  {e.id === c.baselineId && <span className="ml-2"><Badge tone="blue">baseline</Badge></span>}
                </td>
                <td className="whitespace-nowrap">{modeLabel(e.mode)}{units(e)}</td>
                <td className="tabular-nums">{e.completedRuns} / {e.repetitions}</td>
                <td className="tabular-nums">{formatDuration(time(e)?.median)}</td>
                <td className="whitespace-nowrap tabular-nums">{time(e) ? `${formatDuration(time(e)!.min)} – ${formatDuration(time(e)!.max)}` : '—'}</td>
                <td className="tabular-nums">{time(e)?.cv != null ? `${(time(e)!.cv! * 100).toFixed(1)} %` : time(e) ? <span className="text-xs text-slate-500">one run</span> : '—'}</td>
                <td className="tabular-nums" title={e.speedupRange ? `from ${e.speedupRange[0].toFixed(2)}× (slowest run) to ${e.speedupRange[1].toFixed(2)}× (fastest run)` : undefined}>
                  {e.speedup != null ? `${e.speedup.toFixed(2)}×` : '—'}
                </td>
                <td className="tabular-nums">{e.efficiency != null ? <>{(e.efficiency * 100).toFixed(0)} % <span className="text-xs text-slate-500">per {e.efficiencyBasis}</span></> : '—'}</td>
                <td>{!e.wallTime ? '—' : e.resultsConsistent
                  ? <span className="font-mono text-xs" title={e.resultDigest ?? undefined}>{e.resultDigest?.substring(7, 15) ?? '—'}</span>
                  : <Badge tone="amber">runs differ</Badge>}</td>
              </tr>
            ))}
          </tbody>
        </Table>
        <p className="mt-2 text-xs text-slate-500">
          Efficiency is the speedup divided by the threads of a parallel run or the workers of a distributed run, against a sequential baseline. Workers can have several cores, so a distributed efficiency above 100 % is possible. Result shows the start of the verified result's digest: equal digests mean equal results.
        </p>
      </Card>

      {measured.length > 0 && (
        <div className="grid gap-4 lg:grid-cols-2">
          <Card title={`Median ${basisLabel.toLowerCase()}`} subtitle="Whiskers: fastest and slowest run">
            <div className="h-64">
              <ResponsiveContainer width="100%" height="100%">
                <BarChart data={measured.filter((e) => time(e)).map((e) => ({ label: tick(e), name: e.name, median: time(e)!.median / 1000,
                  range: [(time(e)!.median - time(e)!.min) / 1000, (time(e)!.max - time(e)!.median) / 1000], runs: time(e)!.count }))} maxBarSize={56}>
                  <CartesianGrid strokeDasharray="3 3" stroke="var(--chart-grid)" vertical={false} />
                  <XAxis dataKey="label" tick={AXIS} />
                  <YAxis tick={AXIS} unit=" s" />
                  <Tooltip formatter={(v, _n, item) => [`${Number(v).toFixed(3)} s (median of ${(item.payload as { runs: number }).runs})`, (item.payload as { name: string }).name]} />
                  <Bar dataKey="median" fill="var(--series-1)" radius={[4, 4, 0, 0]} isAnimationActive={false}>
                    <ErrorBar dataKey="range" width={6} stroke="var(--chart-ink)" />
                  </Bar>
                </BarChart>
              </ResponsiveContainer>
            </div>
          </Card>
          <Card title="Speedup over the baseline" subtitle={c.comparable ? 'Above 1: faster than the baseline' : 'Not computed: the experiments are not comparable'}>
            {c.comparable ? (
              <div className="h-64">
                <ResponsiveContainer width="100%" height="100%">
                  <BarChart data={measured.filter((e) => e.speedup != null).map((e) => ({ label: tick(e), name: e.name, speedup: e.speedup }))} maxBarSize={56} margin={{ right: 56 }}>
                    <CartesianGrid strokeDasharray="3 3" stroke="var(--chart-grid)" vertical={false} />
                    <XAxis dataKey="label" tick={AXIS} />
                    <YAxis tick={AXIS} unit="×" />
                    <ReferenceLine y={1} stroke="var(--chart-ink)" strokeDasharray="4 4" label={{ value: 'baseline', position: 'right', fill: 'var(--chart-ink)', fontSize: 11 }} />
                    <Tooltip formatter={(v, _n, item) => [`${Number(v).toFixed(2)}×`, (item.payload as { name: string }).name]} />
                    <Bar dataKey="speedup" fill="var(--series-1)" radius={[4, 4, 0, 0]} isAnimationActive={false} />
                  </BarChart>
                </ResponsiveContainer>
              </div>
            ) : <EmptyState title="No speedup">The issues above explain why.</EmptyState>}
          </Card>
        </div>
      )}

      {c.comparable && ((c.amdahl ?? []).length > 0 || measured.some((e) => e.efficiency != null)) && <EfficiencyAmdahl comparison={c} measured={measured} tick={tick} />}

      <div className="grid gap-4 lg:grid-cols-2">
        {measured.some((e) => e.runs.length > 0) && <RunByRun comparison={c} measured={measured} number={number} />}
        {measured.some((e) => e.throughput != null && e.throughput !== undefined) && <Throughput measured={measured} tick={tick} />}
      </div>

      {measured.some((e) => e.gpu) && <GpuSplit measured={measured} tick={tick} />}

      {measured.some((e) => Object.keys(e.breakdown).length > 0) && <Breakdown experiments={measured} tick={tick} />}

      {advanced && measured.some((e) => Object.keys(e.indicators).length > 0) && <Indicators experiments={measured} number={number} />}
    </div>
  );
}

const OVERVIEW_MODES: ExecutionMode[] = ['SEQUENTIAL_CPU', 'MULTITHREADED_CPU', 'DISTRIBUTED_CPU', 'GPU'];

/** The fastest median time of every mode, per workload: which strategy wins for which algorithm and size. */
function Overview() {
  const rows = useApi<OverviewRow[]>('/api/v1/analysis/overview');
  if (rows.loading && !rows.data) return <Spinner label="Summarising every workload" />;
  if (rows.error) return <ErrorState error={rows.error} onRetry={rows.reload} />;
  if (!rows.data || rows.data.length === 0) return null;
  const modes = OVERVIEW_MODES.filter((m) => rows.data!.some((r) => r.bestMs[m] !== undefined));
  const wins = Object.fromEntries(modes.map((m) => [m, rows.data!.filter((r) => r.fastest === m).length]));
  return (
    <Card title="Overview: the fastest strategy for every workload" subtitle="Fastest median Core execution time of each mode you have measured, per algorithm and size; the winner is highlighted">
      <div className="mb-3 flex flex-wrap gap-2 text-xs">
        {modes.map((m) => <Badge key={m} tone={wins[m] > 0 ? 'green' : 'gray'}>{modeLabel(m)}: fastest for {wins[m]} of {rows.data!.length}</Badge>)}
      </div>
      <Table>
        <thead><tr><th>Algorithm</th><th>Size</th>{modes.map((m) => <th key={m}>{MODE_SHORT[m]}</th>)}<th>Fastest</th><th>Best speedup</th><th><span className="sr-only">Actions</span></th></tr></thead>
        <tbody>{rows.data.map((r) => (
          <tr key={r.key}>
            <td className="font-mono text-xs">{r.algorithm}</td>
            <td className="text-xs">{dimensionsText(r.dimensions)}</td>
            {modes.map((m) => (
              <td key={m} className={`tabular-nums ${r.fastest === m ? 'font-semibold text-emerald-700 dark:text-emerald-400' : ''}`}>
                {r.bestMs[m] === undefined ? <span className="text-xs text-slate-400">—</span> : formatDuration(r.bestMs[m])}
              </td>
            ))}
            <td>{r.fastest ? MODE_SHORT[r.fastest] : '—'}</td>
            <td className="tabular-nums">{r.bestSpeedup != null ? `${r.bestSpeedup.toFixed(2)}×` : <span className="text-xs text-slate-500">no sequential run</span>}</td>
            <td>{r.experimentIds.length >= 2
              ? <Link className="text-sm text-blue-700 hover:underline dark:text-blue-400" to={`/analysis?ids=${r.experimentIds.join(',')}`}>Compare</Link>
              : null}</td>
          </tr>))}</tbody>
      </Table>
    </Card>
  );
}

function amdahlText(a: AmdahlView): string {
  const f = a.fit;
  if (f.superlinear) return 'Superlinear speedup: Amdahl\'s law does not apply.';
  if (f.serialFraction === null) return 'One level only: a serial fraction needs more than one thread or worker.';
  return `Serial fraction f = ${(100 * f.serialFraction).toFixed(1)} %, so at most ${f.maxSpeedup === null ? '∞' : `${f.maxSpeedup.toFixed(1)}×`} however many ${a.unit} are added (model error ${f.fitError === null ? '—' : `${(100 * f.fitError).toFixed(0)} %`}).`;
}

function EfficiencyAmdahl({ comparison, measured, tick }: { comparison: Comparison; measured: ComparedExperiment[]; tick: (e: ComparedExperiment) => string }) {
  const parallel = measured.filter((e) => e.efficiency != null);
  return (
    <Card title="Efficiency and Amdahl's law" subtitle="Efficiency = speedup ÷ threads or workers. Karp–Flatt e = (1/S − 1/p) ÷ (1 − 1/p) is the serial fraction the measurements imply; Amdahl's law S(p) = 1 ÷ (f + (1 − f)/p) is fitted to all levels of a mode">
      <div className="grid gap-4 lg:grid-cols-2">
        {parallel.length > 0 && (
          <div className="h-64" role="img" aria-label={`Efficiency: ${parallel.map((e) => `${tick(e)} ${(100 * e.efficiency!).toFixed(0)}%`).join(', ')}`}>
            <ResponsiveContainer width="100%" height="100%">
              <BarChart data={parallel.map((e) => ({ label: tick(e), name: e.name, efficiency: 100 * e.efficiency! }))} maxBarSize={56} margin={{ right: 40 }}>
                <CartesianGrid strokeDasharray="3 3" stroke="var(--chart-grid)" vertical={false} />
                <XAxis dataKey="label" tick={AXIS} />
                <YAxis tick={AXIS} unit=" %" domain={[0, (max: number) => Math.max(100, Math.ceil(max / 10) * 10)]} />
                <ReferenceLine y={100} stroke="var(--chart-ink)" strokeDasharray="4 4" label={{ value: 'ideal', position: 'right', fill: 'var(--chart-ink)', fontSize: 11 }} />
                <ReferenceLine y={50} stroke="var(--series-2)" strokeDasharray="2 4" />
                <Tooltip formatter={(v, _n, item) => [`${Number(v).toFixed(0)} %`, (item.payload as { name: string }).name]} />
                <Bar dataKey="efficiency" fill="var(--series-3)" radius={[4, 4, 0, 0]} isAnimationActive={false} />
              </BarChart>
            </ResponsiveContainer>
          </div>
        )}
        <div className="space-y-4">
          {(comparison.amdahl ?? []).map((a) => (
            <div key={a.mode} className="space-y-2">
              <div className="grid grid-cols-3 gap-2">
                <Stat label={`Serial fraction (${MODE_SHORT[a.mode]})`} value={a.fit.serialFraction === null ? '—' : `${(100 * a.fit.serialFraction).toFixed(1)}%`} />
                <Stat label="Speedup limit" value={a.fit.maxSpeedup === null ? '—' : `${a.fit.maxSpeedup.toFixed(1)}×`} hint="1 ÷ f" />
                <Stat label="Efficient up to" value={a.fit.efficientUpTo === null ? 'none' : `${a.fit.efficientUpTo} ${a.unit}`} hint="efficiency ≥ 50%" />
              </div>
              <p className="text-sm text-slate-700 dark:text-slate-300">{amdahlText(a)}</p>
              <Table>
                <thead><tr><th>{a.unit}</th><th>Time</th><th>Speedup</th><th>Efficiency</th><th>Karp–Flatt</th><th>Amdahl predicts</th></tr></thead>
                <tbody>{a.fit.points.map((p) => (
                  <tr key={p.p}>
                    <td className="tabular-nums">{p.p}</td>
                    <td className="tabular-nums">{formatDuration(p.timeMs)}</td>
                    <td className="tabular-nums">{p.speedup.toFixed(2)}×</td>
                    <td className="tabular-nums">{(100 * p.efficiency).toFixed(0)}%</td>
                    <td className="tabular-nums">{p.karpFlatt === null ? '—' : p.karpFlatt.toFixed(3)}</td>
                    <td className="tabular-nums">{p.amdahlSpeedup === null ? '—' : `${p.amdahlSpeedup.toFixed(2)}×`}</td>
                  </tr>))}</tbody>
              </Table>
            </div>
          ))}
        </div>
      </div>
    </Card>
  );
}

/** Every completed run as a point, so outliers and spread are visible, with a check that all results agree. */
function RunByRun({ comparison, measured, number }: { comparison: Comparison; measured: ComparedExperiment[]; number: (e: ComparedExperiment) => number }) {
  const execution = comparison.basis === 'EXECUTION_TIME';
  const points = measured.flatMap((e) => e.runs.map((r) => ({ x: number(e), y: execution ? r.executionMs : r.wallTimeMs, run: r.runIndex, name: e.name, mode: e.mode })))
    .filter((p): p is { x: number; y: number; run: number; name: string; mode: ExecutionMode } => p.y != null);
  const digests = new Set(measured.flatMap((e) => e.runs.map((r) => r.resultDigest)).filter(Boolean));
  const byMode = [...new Set(points.map((p) => p.mode))];
  const colors: Record<string, string> = { SEQUENTIAL_CPU: 'var(--series-7)', MULTITHREADED_CPU: 'var(--series-1)', DISTRIBUTED_CPU: 'var(--series-2)', GPU: 'var(--series-3)' };
  return (
    <Card title="Every run" subtitle={`Each completed run's ${execution ? 'Core execution time' : 'wall time'}, by experiment number: the spread shows how repeatable the measurement is`}>
      <div className="h-64" role="img" aria-label={`Times of ${points.length} runs`}>
        <ResponsiveContainer width="100%" height="100%">
          <ScatterChart margin={{ top: 8, right: 16, bottom: 8, left: 0 }}>
            <CartesianGrid strokeDasharray="3 3" stroke="var(--chart-grid)" />
            <XAxis dataKey="x" type="number" name="Experiment" tick={AXIS} allowDecimals={false} domain={[0.5, measured.length + 0.5]} ticks={measured.map(number)} />
            <YAxis dataKey="y" type="number" name="Time" tick={AXIS} unit=" ms" width={64} />
            <Tooltip cursor={{ strokeDasharray: '3 3' }} formatter={(v, n) => [n === 'Time' ? formatDuration(Number(v)) : String(v), String(n)]} />
            <Legend wrapperStyle={{ fontSize: 12 }} formatter={(value) => <span style={{ color: 'var(--chart-ink)' }}>{value}</span>} />
            {byMode.map((m) => <Scatter key={m} name={modeLabel(m)} data={points.filter((p) => p.mode === m)} fill={colors[m] ?? 'var(--series-4)'} isAnimationActive={false} />)}
          </ScatterChart>
        </ResponsiveContainer>
      </div>
      <p className="mt-2 text-sm">
        {digests.size === 1
          ? <Badge tone="green">All {points.length} runs produced the identical verified result</Badge>
          : digests.size > 1
            ? <Badge tone="amber">{digests.size} different verified results (within each algorithm's tolerance)</Badge>
            : null}
      </p>
    </Card>
  );
}

function Throughput({ measured, tick }: { measured: ComparedExperiment[]; tick: (e: ComparedExperiment) => string }) {
  const rows = measured.filter((e) => e.throughput != null).map((e) => ({ label: tick(e), name: e.name, throughput: e.throughput! }));
  const unit = measured.find((e) => e.operationUnit)?.operationUnit ?? 'operations';
  return (
    <Card title="Throughput" subtitle={`Core's estimated ${unit} per second of execution time (median); higher is better`}>
      <div className="h-64" role="img" aria-label={`Throughput: ${rows.map((r) => `${r.label} ${formatNumber(r.throughput)}/s`).join(', ')}`}>
        <ResponsiveContainer width="100%" height="100%">
          <BarChart data={rows} maxBarSize={56}>
            <CartesianGrid strokeDasharray="3 3" stroke="var(--chart-grid)" vertical={false} />
            <XAxis dataKey="label" tick={AXIS} />
            <YAxis tick={AXIS} width={64} tickFormatter={(v: number) => new Intl.NumberFormat('en-US', { notation: 'compact' }).format(v)} />
            <Tooltip formatter={(v, _n, item) => [`${formatNumber(Number(v))} ${unit}/s`, (item.payload as { name: string }).name]} />
            <Bar dataKey="throughput" fill="var(--series-4)" radius={[4, 4, 0, 0]} isAnimationActive={false} />
          </BarChart>
        </ResponsiveContainer>
      </div>
    </Card>
  );
}

const GPU_PARTS = [
  { key: 'toDeviceMs', label: 'Copy to GPU', color: 'var(--series-2)' },
  { key: 'kernelMs', label: 'Kernels', color: 'var(--series-3)' },
  { key: 'toHostMs', label: 'Copy back', color: 'var(--series-5)' },
] as const;

/** GPU runs: how much of the time was copying data, and how much the kernels themselves. */
function GpuSplit({ measured, tick }: { measured: ComparedExperiment[]; tick: (e: ComparedExperiment) => string }) {
  const gpu = measured.filter((e) => e.gpu);
  return (
    <Card title="GPU time breakdown" subtitle="Median over completed runs: copying the inputs to GPU memory, the kernels, and copying the result back">
      <div className="grid gap-4 lg:grid-cols-2">
        <div className="h-56">
          <ResponsiveContainer width="100%" height="100%">
            <BarChart data={gpu.map((e) => ({ label: tick(e), ...e.gpu! }))} layout="vertical" maxBarSize={36} margin={{ left: 8, right: 24 }}>
              <CartesianGrid strokeDasharray="3 3" stroke="var(--chart-grid)" horizontal={false} />
              <XAxis type="number" tick={AXIS} unit=" ms" />
              <YAxis type="category" dataKey="label" tick={AXIS} width={90} />
              <Tooltip formatter={(v, n) => [formatDuration(Number(v)), String(n)]} />
              <Legend wrapperStyle={{ fontSize: 12 }} formatter={(value) => <span style={{ color: 'var(--chart-ink)' }}>{value}</span>} />
              {GPU_PARTS.map((p) => <Bar key={p.key} dataKey={p.key} name={p.label} stackId="gpu" fill={p.color} isAnimationActive={false} />)}
            </BarChart>
          </ResponsiveContainer>
        </div>
        <ul className="space-y-2 text-sm">
          {gpu.map((e) => (
            <li key={e.id}>
              <span className="font-medium">{tick(e)}</span>: kernels {formatDuration(e.gpu!.kernelMs)}, copies {formatDuration(e.gpu!.toDeviceMs + e.gpu!.toHostMs)}
              {e.gpu!.transferShare != null && <> — <Badge tone={e.gpu!.transferShare > 0.5 ? 'amber' : 'green'}>{(100 * e.gpu!.transferShare).toFixed(0)}% of the time is copying</Badge></>}
            </li>
          ))}
          <li className="text-xs text-slate-500">When copying dominates, the GPU is limited by the PCIe transfer rather than by computation; algorithms with more work per byte (matrix multiplication, Mandelbrot, Monte Carlo) gain more.</li>
        </ul>
      </div>
    </Card>
  );
}

function Breakdown({ experiments, tick }: { experiments: ComparedExperiment[]; tick: (e: ComparedExperiment) => string }) {
  const [asTable, setAsTable] = useState(false);
  const rows = experiments.map((e) => {
    const row: Record<string, number | string> = { label: tick(e), name: e.name };
    for (const p of PHASES) row[p.key] = p.metrics.reduce((sum, m) => sum + (e.breakdown[m] ?? 0), 0) / 1000;
    return row;
  });
  return (
    <Card title="Where the wall time goes" subtitle="Median of each phase over completed runs, as Core and the application measured them"
      actions={<Button variant="ghost" onClick={() => setAsTable(!asTable)}>{asTable ? 'Show chart' : 'Show table'}</Button>}>
      {asTable ? (
        <Table>
          <thead><tr><th>Experiment</th>{PHASES.map((p) => <th key={p.key}>{p.label}</th>)}</tr></thead>
          <tbody>{rows.map((r) => (
            <tr key={String(r.label)}><td>{String(r.label)}</td>{PHASES.map((p) => <td key={p.key} className="tabular-nums">{formatDuration(Number(r[p.key]) * 1000)}</td>)}</tr>
          ))}</tbody>
        </Table>
      ) : (
        <div className="h-72">
          <ResponsiveContainer width="100%" height="100%">
            <BarChart data={rows} maxBarSize={56}>
              <CartesianGrid strokeDasharray="3 3" stroke="var(--chart-grid)" vertical={false} />
              <XAxis dataKey="label" tick={AXIS} />
              <YAxis tick={AXIS} unit=" s" />
              <Tooltip formatter={(v, n) => [`${formatDuration(Number(v) * 1000)}`, String(n)]} />
              {/* Legend in stack order (bottom first), in text colour; the swatch carries the identity. */}
              <Legend wrapperStyle={{ fontSize: 12 }} itemSorter={(item) => PHASES.findIndex((p) => p.key === item.dataKey)}
                formatter={(value) => <span style={{ color: 'var(--chart-ink)' }}>{value}</span>} />
              {PHASES.map((p) => (
                <Bar key={p.key} dataKey={p.key} name={p.label} stackId="time" fill={p.color} stroke="var(--chart-surface)" strokeWidth={1} isAnimationActive={false} />
              ))}
            </BarChart>
          </ResponsiveContainer>
        </div>
      )}
    </Card>
  );
}

function Indicators({ experiments, number }: { experiments: ComparedExperiment[]; number: (e: ComparedExperiment) => number }) {
  const names = [...new Set(experiments.flatMap((e) => Object.keys(e.indicators)))];
  return (
    <Card title="Further measurements" subtitle="Medians over completed runs; distributed runs report communication and worker figures">
      <Table>
        <thead><tr><th>Measurement</th>{experiments.map((e) => <th key={e.id}>{number(e)}. {MODE_SHORT[e.mode] ?? e.mode}</th>)}</tr></thead>
        <tbody>
          {names.map((n) => (
            <tr key={n}>
              <td>{metricLabel(n)}</td>
              {experiments.map((e) => (
                <td key={e.id} className="tabular-nums">
                  {e.indicators[n] === undefined ? '—' : n === 'throughput_operations'
                    ? `${formatNumber(e.indicators[n])} ${e.operationUnit ?? 'operations'}/s`
                    : formatMetric(e.indicators[n], INDICATOR_UNITS[n], n)}
                </td>
              ))}
            </tr>
          ))}
        </tbody>
      </Table>
    </Card>
  );
}

function Issues({ issues, advanced }: { issues: ComparisonIssue[]; advanced: boolean }) {
  const shown = issues.filter((i) => advanced || i.severity !== 'INFO' || i.code === 'RESULTS_IDENTICAL' || i.code === 'SMALL_WORKLOAD');
  if (shown.length === 0) return null;
  const groups: [ComparisonIssue['severity'], 'red' | 'amber' | 'gray'][] = [['ERROR', 'red'], ['WARNING', 'amber'], ['INFO', 'gray']];
  return (
    <div className="space-y-2">
      {groups.map(([severity, tone]) => {
        const list = shown.filter((i) => i.severity === severity);
        if (list.length === 0) return null;
        const Icon = severity === 'ERROR' ? XCircle : severity === 'WARNING' ? AlertTriangle : Info;
        return (
          <Notice key={severity} tone={tone}>
            <ul className="space-y-1">
              {list.map((i, n) => <li key={n} className="flex gap-2"><Icon className="mt-0.5 h-4 w-4 shrink-0" aria-hidden /><span>{i.message}</span></li>)}
            </ul>
          </Notice>
        );
      })}
    </div>
  );
}

function units(e: ComparedExperiment): string {
  if (e.mode === 'MULTITHREADED_CPU' && e.threads) return `, ${e.threads} threads`;
  if (e.mode === 'DISTRIBUTED_CPU' && e.workers) return `, ${e.workers} worker${e.workers === 1 ? '' : 's'}`;
  return '';
}

function dimensionsText(d: Record<string, number>): string {
  const entries = Object.entries(d);
  return entries.length ? entries.map(([k, v]) => `${k} ${formatNumber(v)}`).join(', ') : '—';
}
