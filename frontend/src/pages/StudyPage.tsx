import { useEffect, useState } from 'react';
import { Link, useParams } from 'react-router';
import { Bar, BarChart, CartesianGrid, ReferenceLine, ResponsiveContainer, Tooltip, XAxis, YAxis } from 'recharts';
import { AlertTriangle, FileText, Info, Lightbulb, Square } from 'lucide-react';
import { api, ApiError } from '../api/client';
import { useApi } from '../api/hooks';
import type { AlgorithmGrowth, Finding, GrowthSeries, ProgramAnalysis, ScalingAnalysis, StrategyAnalysis, StudyView } from '../api/types';
import { GrowthChart, MODE_COLORS, ScalingTimeChart, seriesColor, SpeedupChart, StrategySpeedupChart } from '../components/StudyCharts';
import { Badge, Button, Card, EmptyState, ErrorState, Notice, PageHeader, ProgressBar, Spinner, Stat, StatusBadge, Table } from '../components/ui';
import { formatBytes, formatDate, formatDuration } from '../lib/format';
import { modeLabel } from '../lib/labels';
import { finishedCount, SEVERITIES, VERDICTS } from '../lib/studies';

/** How often a running study is reloaded; the backend recomputes the analysis on every request. */
const POLL_MS = 2000;

export function StudyPage() {
  const { id = '' } = useParams();
  const study = useApi<StudyView>(`/api/v1/studies/${id}`);
  const [actionError, setActionError] = useState<ApiError>();
  const [cancelling, setCancelling] = useState(false);
  const active = study.data ? !study.data.complete : false;
  const reload = study.reload;

  useEffect(() => {
    if (!active) return;
    const timer = setInterval(reload, POLL_MS);
    return () => clearInterval(timer);
  }, [active, reload]);

  async function cancel() {
    setActionError(undefined);
    setCancelling(true);
    try {
      await api(`/api/v1/studies/${id}/cancel`, { method: 'POST' });
      reload();
    } catch (e) {
      setActionError(e instanceof ApiError ? e : new ApiError(0, 'UNKNOWN', String(e)));
    } finally {
      setCancelling(false);
    }
  }

  if (study.loading && !study.data) return <Spinner label="Loading the study" />;
  if (study.error && !study.data) return <ErrorState error={study.error} onRetry={reload} />;
  if (!study.data) return null;
  const s = study.data;
  const finished = finishedCount(s.counts);
  const report = (format: string) => `/api/v1/studies/${s.id}/report?format=${format}`;

  return (
    <>
      <PageHeader title={s.name}
        description={<span className="flex flex-wrap items-center gap-2">
          <StatusBadge status={s.status} />
          <Badge tone="violet">{s.kind === 'SCALING' ? 'scaling study' : s.kind === 'STRATEGY' ? 'strategy comparison' : s.kind === 'PROGRAM' ? 'program comparison' : 'complexity study'}</Badge>
          {/* One text run, so that wrapping never leaves a separator at the start of a line. */}
          <span>
            {s.points.length} experiments · {s.repetitions} measured run{s.repetitions === 1 ? '' : 's'} each after {s.warmUpRuns} warm-up
            run{s.warmUpRuns === 1 ? '' : 's'} · by {s.owner} on {formatDate(s.createdAt)}
          </span>
        </span>}
        actions={<>
          {active && <Button variant="danger" busy={cancelling} onClick={() => void cancel()}><Square className="h-4 w-4" aria-hidden />Cancel the study</Button>}
          {s.batchId && <Link to={`/batches/${s.batchId}`} className="text-sm text-blue-700 hover:underline dark:text-blue-400">Its batch</Link>}
          <span role="group" aria-label="Download the study report" className="inline-flex items-center gap-2 text-sm">
            <FileText className="h-4 w-4 text-slate-500" aria-hidden />
            <a href={report('pdf')} className="text-blue-700 hover:underline dark:text-blue-400">PDF</a>
            <a href={report('csv')} className="text-blue-700 hover:underline dark:text-blue-400">CSV</a>
            <a href={report('json')} className="text-blue-700 hover:underline dark:text-blue-400">JSON</a>
          </span>
        </>} />
      {actionError && <div className="mb-4"><ErrorState error={actionError} /></div>}

      <div className="mb-4 space-y-3">
        <ProgressBar value={finished} max={s.points.length} label="Experiments finished" />
        {!s.complete && (
          <Notice tone="blue">
            Provisional: the analysis covers the experiments finished so far and is recomputed as the others complete.
            This page refreshes by itself.
          </Notice>
        )}
      </div>

      <div className="space-y-4">
        <Findings findings={s.findings} />
        {s.program && <Program program={s.program} />}
        {s.strategy && <Strategy strategy={s.strategy} />}
        {s.scaling && <Scaling scaling={s.scaling} />}
        {s.complexity && <Complexity study={s} />}
        <Points study={s} />
        <p className="text-xs text-slate-500 dark:text-slate-400">
          Times are {s.basis === 'EXECUTION_TIME' ? "Core's execution time of the computation" : 'wall time measured by the application'};
          memory is the heap Core's computation allocated. Analysis computed {formatDate(s.computedAt)}.
        </p>
      </div>
    </>
  );
}

const SEVERITY_ICONS = { WARNING: AlertTriangle, INFO: Info, NOTE: Lightbulb } as const;

function Findings({ findings }: { findings: Finding[] }) {
  if (findings.length === 0) return null;
  return (
    <Card title="Findings" subtitle="What the measurements show, in words; the same findings open the PDF report">
      <ul className="space-y-3">
        {findings.map((f, i) => {
          const Icon = SEVERITY_ICONS[f.severity] ?? Info;
          return (
            <li key={i} className="flex gap-3 text-sm">
              <span className="shrink-0"><Badge tone={SEVERITIES[f.severity]?.tone ?? 'gray'}><Icon className="h-3 w-3" aria-hidden />{SEVERITIES[f.severity]?.label ?? f.severity}</Badge></span>
              <div><p className="font-medium">{f.title}</p><p className="text-slate-700 dark:text-slate-300">{f.text}</p></div>
            </li>
          );
        })}
      </ul>
    </Card>
  );
}

function Scaling({ scaling }: { scaling: ScalingAnalysis }) {
  const fit = scaling.fit;
  const one = scaling.unit === 'threads' ? 'thread' : 'worker';
  if (!fit) {
    return (
      <Card title={`Scaling with ${scaling.unit}`}>
        <EmptyState title="Waiting for the baseline and a level">The charts appear as soon as both have completed.</EmptyState>
      </Card>
    );
  }
  return (
    <>
      <div className="grid grid-cols-2 gap-3 md:grid-cols-4">
        <Stat label="Baseline" value={formatDuration(scaling.baselineMs)}
          hint={scaling.baseline === 'SEQUENTIAL' ? 'the sequential run' : `one ${one}`} />
        <Stat label="Best speedup" value={`${fit.bestSpeedup.toFixed(2)}×`} hint={`with ${fit.bestP} ${fit.bestP === 1 ? one : scaling.unit}`} tone="blue" />
        <Stat label="Efficient up to" value={fit.efficientUpTo === null ? 'none' : `${fit.efficientUpTo} ${fit.efficientUpTo === 1 ? one : scaling.unit}`}
          hint="efficiency at least 50%" />
        <Stat label="Serial fraction (Amdahl)" value={fit.serialFraction === null ? 'not estimated' : `${(100 * fit.serialFraction).toFixed(1)}%`}
          hint={fit.superlinear ? 'superlinear speedup: the law does not apply'
            : fit.serialFraction === null ? 'needs a level above 1'
              : fit.maxSpeedup === null ? 'no bound on the speedup' : `speedup bound ${fit.maxSpeedup.toFixed(1)}×`} />
      </div>
      <div className="grid gap-4 lg:grid-cols-2">
        <Card title={`Speedup against the number of ${scaling.unit}`}
          subtitle={`${modeLabel(scaling.mode)}; against ${scaling.baseline === 'SEQUENTIAL' ? 'the sequential run' : `one ${one}`}. This computer has ${scaling.localCores} cores.`}>
          <SpeedupChart scaling={scaling} />
        </Card>
        <Card title="Time" subtitle="The fastest measured run of each level">
          <ScalingTimeChart scaling={scaling} />
        </Card>
      </div>
      <Card title="Levels" subtitle="Speedup = baseline ÷ time; efficiency = speedup ÷ level; Karp–Flatt e = (1/S − 1/p) ÷ (1 − 1/p)">
        <Table>
          <thead><tr><th>{scaling.unit}</th><th>Time</th><th>Speedup</th><th>Efficiency</th><th>Karp–Flatt</th><th>Amdahl predicts</th></tr></thead>
          <tbody>{fit.points.map((p) => (
            <tr key={p.p}>
              <td className="tabular-nums">{p.p}</td>
              <td className="tabular-nums">{formatDuration(p.timeMs)}</td>
              <td className="tabular-nums">{p.speedup.toFixed(2)}×</td>
              <td className="tabular-nums">{(100 * p.efficiency).toFixed(0)}%</td>
              <td className="tabular-nums">{p.karpFlatt === null ? '—' : p.karpFlatt.toFixed(3)}</td>
              <td className="tabular-nums">{p.amdahlSpeedup === null ? '—' : `${p.amdahlSpeedup.toFixed(2)}×`}</td>
            </tr>))}</tbody>
        </Table>
      </Card>
    </>
  );
}

/** A program comparison (Program Lab): every configuration of the user's program, the recommendation, growth. */
function Program({ program }: { program: ProgramAnalysis }) {
  const d = program.definition;
  const measured = program.rows.filter((r) => r.programMs !== null);
  const fastest = measured.length ? measured.reduce((a, b) => (b.programMs! < a.programMs! ? b : a)) : undefined;
  const chart = program.rows.filter((r) => r.speedup !== null && (d.kind === 'MAIN' || r.size === Math.max(...d.sizes)));
  return (
    <>
      <div className="grid grid-cols-2 gap-3 md:grid-cols-4">
        <Stat label="Program" value={d.programName} hint={`${d.entryClass} · ${d.kind === 'MAIN' ? 'main()' : `${d.variants.length} algorithms`}`} />
        <Stat label="Configurations" value={program.rows.length} hint={`${measured.length} measured so far`} />
        <Stat label="Fastest" value={fastest ? formatDuration(fastest.programMs) : '—'} hint={fastest?.label ?? 'waiting for results'} tone="blue" />
        <Stat label="Same result everywhere" value={program.resultsIdentical === null ? '—' : program.resultsIdentical ? 'yes' : 'no'}
          hint={program.resultsIdentical === false ? 'see the findings' : 'compared by digest'} />
      </div>
      {program.recommendation && <Notice tone="blue"><span className="font-medium">Recommendation: </span>{program.recommendation}</Notice>}
      {chart.length > 1 && (
        <Card title="Speedup" subtitle={`Against ${program.baseline ?? 'the baseline'}${d.kind === 'BENCHMARK' ? `, at n = ${Math.max(...d.sizes).toLocaleString('en-US')}` : ''}; higher is faster`}>
          <div className="h-72" role="img" aria-label={`Speedups: ${chart.map((r) => `${r.label} ${r.speedup!.toFixed(2)}×`).join(', ')}`}>
            <ResponsiveContainer width="100%" height="100%">
              <BarChart data={chart.map((r) => ({ name: r.label, speedup: r.speedup }))} layout="vertical" margin={{ left: 8, right: 32 }}>
                <CartesianGrid strokeDasharray="3 3" stroke="var(--chart-grid)" horizontal={false} />
                <XAxis type="number" tick={{ fontSize: 12, fill: 'var(--chart-ink)' }} tickFormatter={(v: number) => `${v}×`} />
                <YAxis type="category" dataKey="name" width={260} tick={{ fontSize: 11, fill: 'var(--chart-ink)' }} />
                <ReferenceLine x={1} stroke="var(--chart-ink)" strokeDasharray="4 4" />
                <Tooltip formatter={(v) => [`${Number(v).toFixed(2)}×`, 'speedup']} />
                <Bar dataKey="speedup" fill="var(--series-1)" isAnimationActive={false} />
              </BarChart>
            </ResponsiveContainer>
          </div>
        </Card>
      )}
      <Card title="Configurations" subtitle="Program time is measured inside the JVM that ran it (start-up not counted), fastest measured run; end to end includes starting JVMs, transfers and scheduling">
        <Table>
          <thead><tr><th>Configuration</th><th>Status</th><th>Program time</th><th>End to end</th><th>Speedup</th><th>Result</th><th>Output / value</th><th /></tr></thead>
          <tbody>{program.rows.map((r) => (
            <tr key={r.position}>
              <td className={fastest === r ? 'font-semibold text-emerald-700 dark:text-emerald-400' : ''}>{r.label}</td>
              <td><StatusBadge status={r.status} /></td>
              <td className="tabular-nums">{formatDuration(r.programMs)}</td>
              <td className="tabular-nums">{formatDuration(r.endToEndMs)}</td>
              <td className="tabular-nums">{r.speedup === null ? '—' : `${r.speedup.toFixed(2)}×`}</td>
              <td>{r.matchesBaseline === null ? '—' : r.matchesBaseline ? <Badge tone="green">same</Badge> : <Badge tone="red">different</Badge>}</td>
              <td className="max-w-xs"><span className="line-clamp-2 font-mono text-xs" title={r.preview ?? r.error ?? undefined}>{r.error ? <span className="text-rose-700 dark:text-rose-400">{r.error}</span> : r.preview ?? '—'}</span></td>
              <td>{r.experimentId && <Link to={`/experiments/${r.experimentId}`} className="text-blue-700 hover:underline dark:text-blue-400">Open</Link>}</td>
            </tr>))}</tbody>
        </Table>
      </Card>
      {program.growth.length > 0 && (
        <Card title="How each algorithm grows" subtitle="Sequential time against n on log-log axes, fitted to growth classes">
          <Table>
            <thead><tr><th>Algorithm</th><th>Measured exponent</th><th>Best fit</th><th>In words</th></tr></thead>
            <tbody>{program.growth.map((g) => (
              <tr key={g.algorithm}>
                <td className="font-medium">{g.displayName}</td>
                <td className="tabular-nums">{exponent(g.time.measuredExponent)}</td>
                <td>{g.time.bestNotation ?? '—'}</td>
                <td className="text-xs">{g.time.explanation}</td>
              </tr>))}</tbody>
          </Table>
        </Card>
      )}
      <Notice tone="gray"><span className="font-medium">GPU: </span>{program.gpu}</Notice>
    </>
  );
}

function Strategy({ strategy }: { strategy: StrategyAnalysis }) {
  const labels: Record<string, string> = Object.fromEntries(strategy.modes.map((m) => [m, strategy.ranking.find((r) => r.mode === m)?.label ?? modeLabel(m)]));
  const leader = strategy.ranking.find((r) => r.wins > 0);
  const best = strategy.ranking.filter((r) => r.mode !== 'SEQUENTIAL_CPU' && r.meanSpeedup !== null)
    .sort((a, b) => (b.meanSpeedup ?? 0) - (a.meanSpeedup ?? 0))[0];
  const measured = strategy.algorithms.filter((a) => a.fastest !== null).length;
  return (
    <>
      <div className="grid grid-cols-2 gap-3 md:grid-cols-4">
        <Stat label="Algorithms" value={strategy.algorithms.length} hint={`${measured} with results so far`} />
        <Stat label="Strategies compared" value={strategy.modes.length} hint={strategy.modes.map((m) => labels[m] ?? m).join(', ')} />
        <Stat label="Wins most often" value={leader ? leader.label : '—'} hint={leader ? `fastest for ${leader.wins} of ${strategy.algorithms.length}` : 'waiting for results'} tone="blue" />
        <Stat label="Best mean speedup" value={best ? `${best.meanSpeedup!.toFixed(2)}×` : '—'} hint={best ? `${best.label}, geometric mean over sequential` : 'waiting for results'} />
      </div>
      <Card title="Speedup over the sequential run" subtitle="Higher is faster; the dashed line is the sequential baseline (1×). Every run was verified by Core on the CPU.">
        {measured === 0 ? <EmptyState title="Waiting for the first results">The chart appears as soon as an algorithm's sequential run and one strategy have completed.</EmptyState>
          : <StrategySpeedupChart strategy={strategy} />}
      </Card>
      <Card title="Algorithms × strategies" subtitle="The fastest measured run of each, with its speedup over sequential; the fastest strategy of each algorithm is marked">
        <Table>
          <thead><tr><th>Algorithm</th>{strategy.modes.map((m) => <th key={m}><span className="mr-1 inline-block h-2 w-2 rounded-sm align-middle" style={{ background: MODE_COLORS[m] }} aria-hidden />{labels[m] ?? m}</th>)}<th>Fastest</th></tr></thead>
          <tbody>{strategy.algorithms.map((a) => (
            <tr key={a.algorithm}>
              <td><span className="font-medium">{a.displayName}</span> <span className="font-mono text-xs text-slate-500">{a.algorithm}</span></td>
              {strategy.modes.map((m) => {
                const r = a.modes.find((x) => x.mode === m);
                const fastest = a.fastest === m;
                return (
                  <td key={m} className={`tabular-nums ${fastest ? 'font-semibold text-emerald-700 dark:text-emerald-400' : ''}`}>
                    {!r ? <span className="text-xs text-slate-400">not run</span>
                      : r.timeMs === null ? <StatusBadge status={r.status} />
                        : <>
                          {r.experimentId ? <Link to={`/experiments/${r.experimentId}`} className="hover:underline">{formatDuration(r.timeMs)}</Link> : formatDuration(r.timeMs)}
                          {r.speedup !== null && m !== 'SEQUENTIAL_CPU' && <span className="ml-1 text-xs">({r.speedup.toFixed(2)}×)</span>}
                          {r.efficiency !== null && <span className="block text-xs font-normal text-slate-500">{(100 * r.efficiency).toFixed(0)}% efficiency on {r.level} threads</span>}
                          {r.transferShare !== null && <span className="block text-xs font-normal text-slate-500">{(100 * r.transferShare).toFixed(0)}% host↔GPU copying</span>}
                        </>}
                  </td>
                );
              })}
              <td>{a.fastest ? <Badge tone="green">{labels[a.fastest] ?? a.fastest}</Badge> : '—'}</td>
            </tr>))}</tbody>
        </Table>
      </Card>
      <Card title="Ranking of the strategies" subtitle="Wins: algorithms for which the strategy was fastest. Mean speedup: geometric mean over the algorithms it ran">
        <Table>
          <thead><tr><th>Strategy</th><th>Wins</th><th>Algorithms measured</th><th>Mean speedup</th></tr></thead>
          <tbody>{strategy.ranking.map((r) => (
            <tr key={r.mode}>
              <td>{r.label}</td>
              <td className="tabular-nums">{r.wins}</td>
              <td className="tabular-nums">{r.measured}</td>
              <td className="tabular-nums">{r.meanSpeedup === null ? '—' : `${r.meanSpeedup.toFixed(2)}×`}</td>
            </tr>))}</tbody>
        </Table>
        {strategy.skipped.length > 0 && (
          <div className="mt-3"><Notice tone="gray">
            Not run on this server: {strategy.skipped.join('; ')}.
          </Notice></div>
        )}
      </Card>
    </>
  );
}

function exponent(value: number | null): string {
  return value === null ? '—' : value.toFixed(2);
}

function GrowthRow({ algorithm, quantity, series, first }: { algorithm: AlgorithmGrowth; quantity: string; series: GrowthSeries; first: boolean }) {
  const verdict = VERDICTS[series.verdict] ?? { label: series.verdict, tone: 'gray' as const };
  return (
    <tr>
      <td>{first && <><span className="font-medium">{algorithm.displayName}</span> <span className="font-mono text-xs text-slate-500">{algorithm.algorithm}</span></>}</td>
      <td>{quantity}</td>
      <td>{series.declaredNotation}</td>
      <td className="tabular-nums">{exponent(series.measuredExponent)}</td>
      <td className="tabular-nums">{exponent(series.declaredExponent)}</td>
      <td>{series.bestNotation ?? '—'}</td>
      <td><span title={series.explanation}><Badge tone={verdict.tone}>{verdict.label}</Badge></span></td>
    </tr>
  );
}

function Complexity({ study }: { study: StudyView }) {
  const { algorithms, comparison } = study.complexity!;
  const memory = study.points.some((p) => p.memoryBytes !== null && p.memoryBytes > 0);
  const name = (id: string) => algorithms.find((a) => a.algorithm === id)?.displayName ?? id;
  return (
    <>
      <Card title="Measured growth against the declared complexity"
        subtitle="The measured exponent is the slope on log-log axes; the expected one is what the declared class predicts over the same sizes">
        <Table>
          <thead><tr><th>Algorithm</th><th>Quantity</th><th>Declared</th><th>Measured exponent</th><th>Expected exponent</th><th>Best fit</th><th>Verdict</th></tr></thead>
          <tbody>{algorithms.flatMap((a) => [
            <GrowthRow key={`${a.algorithm}-time`} algorithm={a} quantity="time" series={a.time} first />,
            ...(a.memory ? [<GrowthRow key={`${a.algorithm}-memory`} algorithm={a} quantity="memory" series={a.memory} first={false} />] : []),
          ])}</tbody>
        </Table>
        <ul className="mt-3 space-y-1 text-xs text-slate-500 dark:text-slate-400">
          {algorithms.map((a) => (
            <li key={a.algorithm}>
              <span className="mr-1 inline-block h-0.5 w-3 align-middle" style={{ background: seriesColor(algorithms.indexOf(a)) }} aria-hidden />
              {a.displayName}: n is the {a.sizeDescription} (sets {a.sizeParameters.join(', ')}){a.note ? `. ${a.note}` : ''}.
            </li>
          ))}
        </ul>
      </Card>
      <div className="grid gap-4 lg:grid-cols-2">
        <Card title="Time against the problem size" subtitle="Log-log axes: a straight line of slope k is n^k">
          <GrowthChart algorithms={algorithms} points={study.points} quantity="timeMs" />
        </Card>
        {memory && (
          <Card title="Memory allocated by the computation" subtitle="Log-log axes; the input is prepared before and not counted">
            <GrowthChart algorithms={algorithms} points={study.points} quantity="memoryBytes" />
          </Card>
        )}
      </div>
      {comparison.length > 0 && (
        <Card title="Head to head" subtitle="The algorithms' times at the sizes all of them were measured at">
          <Table>
            <thead><tr><th>n</th>{algorithms.map((a) => <th key={a.algorithm}>{a.displayName}</th>)}<th>Fastest</th><th>Slowest ÷ fastest</th></tr></thead>
            <tbody>{comparison.map((c) => (
              <tr key={c.size}>
                <td className="tabular-nums">{c.size.toLocaleString('en-US')}</td>
                {algorithms.map((a) => <td key={a.algorithm} className="tabular-nums">{formatDuration(c.timeMs[a.algorithm])}</td>)}
                <td>{name(c.fastest)}</td>
                <td className="tabular-nums">{c.ratio.toFixed(1)}×</td>
              </tr>))}</tbody>
          </Table>
        </Card>
      )}
      <Card title="How well each growth class fits" subtitle="Relative RMS error of the best multiple of each class; classes marked as close fit as well as the best within the noise">
        <div className="grid gap-4 lg:grid-cols-2">
          {algorithms.map((a) => (
            <details key={a.algorithm} className="text-sm">
              <summary className="cursor-pointer font-medium">{a.displayName}: time</summary>
              <div className="mt-2"><Table>
                <thead><tr><th>Class</th><th>Error</th><th>Expected exponent</th><th>Close</th></tr></thead>
                <tbody>{a.time.fits.map((f) => (
                  <tr key={f.complexity}>
                    <td>{f.notation}{f.complexity === a.time.declared && <span className="ml-1 text-xs text-slate-500">(declared)</span>}</td>
                    <td className="tabular-nums">{(100 * f.relativeError).toFixed(1)}%</td>
                    <td className="tabular-nums">{f.expectedExponent.toFixed(2)}</td>
                    <td>{f.indistinguishable ? 'yes' : ''}</td>
                  </tr>))}</tbody>
              </Table></div>
            </details>
          ))}
        </div>
      </Card>
    </>
  );
}

function Points({ study }: { study: StudyView }) {
  const memory = study.points.some((p) => p.memoryBytes !== null);
  return (
    <Card title="Experiments" subtitle="In the order they ran. Time is the fastest measured run; variation is the coefficient of variation of the measured runs">
      <Table>
        <thead><tr><th>#</th><th>Point</th><th>Status</th><th>Runs</th><th>Time</th><th>Median</th><th>Variation</th>{memory && <th>Memory</th>}<th /></tr></thead>
        <tbody>{[...study.points].sort((a, b) => a.position - b.position).map((p) => (
          <tr key={p.position}>
            <td className="tabular-nums">{p.position}</td>
            <td>{p.label}</td>
            <td><StatusBadge status={p.status} /></td>
            <td className="tabular-nums">{p.completedRuns} / {p.repetitions}</td>
            <td className="tabular-nums">{formatDuration(p.timeMs)}</td>
            <td className="tabular-nums">{formatDuration(p.medianTimeMs)}</td>
            <td className="tabular-nums">{p.timeCv === null ? '—' : `${(100 * p.timeCv).toFixed(0)}%`}</td>
            {memory && <td className="tabular-nums">{formatBytes(p.memoryBytes)}</td>}
            <td>{p.experimentId && <Link to={`/experiments/${p.experimentId}`} className="text-blue-700 hover:underline dark:text-blue-400">Open</Link>}</td>
          </tr>))}</tbody>
      </Table>
    </Card>
  );
}
