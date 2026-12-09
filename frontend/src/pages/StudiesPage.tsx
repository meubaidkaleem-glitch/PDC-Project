import { useEffect, useMemo, useState } from 'react';
import { Link, useNavigate, useSearchParams } from 'react-router';
import { Play } from 'lucide-react';
import { api, ApiError } from '../api/client';
import { useApi } from '../api/hooks';
import type { Algorithm, CreateStudy, ExecutionMode, ExperimentDetail, InputUpload, StudyKind, StudySummary, StudyView, TaskDraft } from '../api/types';
import { EMPTY_PARAMETERS, ParameterForm, toDraftParameters } from '../components/ParameterForm';
import type { ParameterState } from '../components/ParameterForm';
import { Badge, Button, Card, EmptyState, ErrorState, Field, Notice, PageHeader, SelectInput, Spinner, StatusBadge, Table, Tabs, TextInput } from '../components/ui';
import { formatDate } from '../lib/format';
import { usePreferences } from '../lib/preferences';
import { parseCounts } from '../lib/studies';

const PARALLEL: { mode: ExecutionMode; label: string; unit: string }[] = [
  { mode: 'MULTITHREADED_CPU', label: 'Threads on this computer', unit: 'threads' },
  { mode: 'DISTRIBUTED_CPU', label: 'Connected workers', unit: 'workers' },
];

const STUDY_KIND_LABELS: Record<StudyKind, string> = { SCALING: 'scaling', COMPLEXITY: 'complexity', STRATEGY: 'strategies', PROGRAM: 'your program' };

/** Modes a strategy study can compare with the sequential baseline, in the order they run. */
const COMPARED: { mode: ExecutionMode; label: string; hint: string }[] = [
  { mode: 'MULTITHREADED_CPU', label: 'Parallel CPU (threads)', hint: "all the server's processors" },
  { mode: 'DISTRIBUTED_CPU', label: 'Distributed (workers)', hint: 'every connected worker' },
  { mode: 'GPU', label: 'GPU (CUDA)', hint: 'the NVIDIA GPU of the server' },
];

/** The most algorithms one complexity study compares (the backend's limit). */
const MAX_ALGORITHMS = 6;

const executable = (a: Algorithm, mode: ExecutionMode) => a.modes.some((m) => m.mode === mode && m.executable);

export function StudiesPage() {
  const [search] = useSearchParams();
  const initialKind: StudyKind = search.get('kind') === 'STRATEGY' ? 'STRATEGY'
    : search.get('kind') === 'COMPLEXITY' || search.has('algorithms') ? 'COMPLEXITY' : 'SCALING';
  const [kind, setKind] = useState<StudyKind>(initialKind);
  const algorithms = useApi<Algorithm[]>('/api/v1/algorithms');
  const studies = useApi<StudySummary[]>('/api/v1/studies?limit=50');

  return (
    <>
      <PageHeader title="Studies"
        description="Run a whole series of experiments in one go and get the analysis: how several algorithms compare sequentially, in parallel, on workers and on the GPU; how a task speeds up with more threads or workers; or how algorithms' time and memory grow with the problem size compared with their declared complexity. Every study ends in findings, charts and a PDF, CSV or JSON report." />
      <Card title="New study">
        <Tabs<StudyKind> value={kind} onChange={setKind} tabs={[
          { id: 'STRATEGY', label: 'Strategies: sequential vs parallel vs GPU' },
          { id: 'SCALING', label: 'Scaling: speedup and efficiency' },
          { id: 'COMPLEXITY', label: 'Complexity: time and space growth' },
        ]} />
        {algorithms.loading && !algorithms.data && <Spinner label="Loading Core's algorithm catalog" />}
        {algorithms.error && <ErrorState error={algorithms.error} onRetry={algorithms.reload} />}
        {algorithms.data && (kind === 'STRATEGY' ? <StrategyForm algorithms={algorithms.data} />
          : kind === 'SCALING' ? <ScalingForm algorithms={algorithms.data} />
            : <ComplexityForm algorithms={algorithms.data} />)}
      </Card>
      <div className="mt-4">
        <Card title="Your studies" subtitle={studies.data ? `${studies.data.length} shown, newest first` : undefined}>
          {studies.loading && !studies.data && <Spinner label="Loading studies" />}
          {studies.error && <ErrorState error={studies.error} onRetry={studies.reload} />}
          {studies.data && studies.data.length === 0 && <EmptyState title="No studies yet">Start one above; its experiments run in the background.</EmptyState>}
          {studies.data && studies.data.length > 0 && (
            <Table>
              <thead><tr><th>Name</th><th>Kind</th><th>Algorithms</th><th>Experiments</th><th>Status</th><th>Created</th></tr></thead>
              <tbody>{studies.data.map((s) => (
                <tr key={s.id}>
                  <td><Link to={`/studies/${s.id}`} className="text-blue-700 hover:underline dark:text-blue-400">{s.name}</Link></td>
                  <td><Badge tone="violet">{STUDY_KIND_LABELS[s.kind]}</Badge></td>
                  <td className="font-mono text-xs">{s.subject}</td>
                  <td className="tabular-nums">{s.experiments}</td>
                  <td><StatusBadge status={s.status} /></td>
                  <td className="whitespace-nowrap text-xs">{formatDate(s.createdAt)}</td>
                </tr>))}</tbody>
            </Table>
          )}
        </Card>
      </div>
    </>
  );
}

/** Submits the study and opens it; returns the error to show, if any. */
function useSubmit() {
  const navigate = useNavigate();
  const [busy, setBusy] = useState(false);
  const [error, setError] = useState<ApiError>();
  async function submit(body: CreateStudy) {
    setBusy(true);
    setError(undefined);
    try {
      const study = await api<StudyView>('/api/v1/studies', { body });
      navigate(`/studies/${study.id}`);
    } catch (e) {
      setError(e instanceof ApiError ? e : new ApiError(0, 'UNKNOWN', String(e)));
      setBusy(false);
    }
  }
  return { submit, busy, error };
}

function Repetitions({ value, onChange }: { value: string; onChange: (v: string) => void }) {
  return (
    <Field label="Measured runs per experiment" htmlFor="study-repetitions"
      hint="After one warm-up run that is not analysed; the fastest measured run is used, the others show the noise (1 to 10)">
      <TextInput id="study-repetitions" inputMode="numeric" value={value} onChange={(e) => onChange(e.target.value)} />
    </Field>
  );
}

function ScalingForm({ algorithms }: { algorithms: Algorithm[] }) {
  const { level } = usePreferences();
  const [search] = useSearchParams();
  const from = search.get('from');
  const source = useApi<ExperimentDetail>(from ? `/api/v1/experiments/${from}` : null);
  const sourceTask = useApi<TaskDraft>(from ? `/api/v1/experiments/${from}/task` : null);
  const scalable = algorithms.filter((a) => PARALLEL.some((p) => executable(a, p.mode)));
  const [algorithmId, setAlgorithmId] = useState('');
  const [params, setParams] = useState<ParameterState>(EMPTY_PARAMETERS);
  const [mode, setMode] = useState<ExecutionMode>('MULTITHREADED_CPU');
  const [levels, setLevels] = useState('');
  const [sequential, setSequential] = useState(true);
  const [repetitions, setRepetitions] = useState('3');
  const [name, setName] = useState('');
  const { submit, busy, error } = useSubmit();
  const algorithm = scalable.find((a) => a.id === algorithmId);

  // Start from an experiment (?from=<id>): its algorithm, parameters and uploaded data.
  useEffect(() => {
    const task = sourceTask.data;
    if (!task || !source.data || !scalable.some((a) => a.id === task.algorithm)) return;
    let cancelled = false;
    void (async () => {
      const values: Record<string, string> = {};
      for (const [k, v] of Object.entries(task.parameters)) {
        if (v && typeof v === 'object' && !Array.isArray(v)) continue;
        values[k] = Array.isArray(v) ? v.join(', ') : String(v);
      }
      const uploads: Record<string, InputUpload> = {};
      for (const [parameter, id] of Object.entries(task.inputs ?? {})) {
        try {
          uploads[parameter] = await api<InputUpload>(`/api/v1/inputs/${id}`);
        } catch {
          // An upload that is gone is not prefilled; the form asks for the data again.
        }
      }
      if (cancelled) return;
      setAlgorithmId(task.algorithm);
      setParams({ values, uploads });
      if (task.execution.mode === 'DISTRIBUTED_CPU' || task.execution.mode === 'MULTITHREADED_CPU') setMode(task.execution.mode);
      setName(`Scaling of ${source.data!.summary.name}`);
    })();
    return () => { cancelled = true; };
  }, [sourceTask.data, source.data]); // eslint-disable-line react-hooks/exhaustive-deps

  useEffect(() => {
    if (algorithm && !executable(algorithm, mode)) setMode(PARALLEL.find((p) => executable(algorithm, p.mode))!.mode);
  }, [algorithm, mode]);

  const draft = algorithm ? toDraftParameters(algorithm, params) : undefined;
  const parsedLevels = parseCounts(levels);
  const reps = Number(repetitions);
  const repsError = Number.isInteger(reps) && reps >= 1 && reps <= 10 ? undefined : 'Enter a whole number from 1 to 10';
  const unit = PARALLEL.find((p) => p.mode === mode)!.unit;
  const problems = !draft || Object.keys(draft.problems).length > 0 || !!parsedLevels.error || !!repsError;
  const violations: Record<string, string> = { ...(draft?.problems ?? {}) };
  error?.violations.forEach((v) => { violations[v.field.replace(/^task\./, '')] = v.message; });
  const count = parsedLevels.values.length > 0 ? parsedLevels.values.length + (sequential ? 1 : 0) : null;

  function start() {
    if (!algorithm || !draft || problems) return;
    void submit({
      name: name.trim() || `${algorithm.displayName}: scaling with ${unit}`,
      kind: 'SCALING',
      task: { algorithm: algorithm.id, parameters: draft.parameters, inputs: draft.inputs, execution: { mode } },
      levels: parsedLevels.values.length > 0 ? parsedLevels.values : undefined,
      includeSequential: sequential,
      repetitions: reps,
    });
  }

  return (
    <div className="space-y-4">
      <p className="text-sm text-slate-600 dark:text-slate-400">
        Runs the same task sequentially and with 1, 2, 4, … {unit}, then reports speedup, efficiency, the Karp–Flatt
        metric and the serial fraction of Amdahl's law. Use a task that takes at least a few hundred milliseconds
        sequentially; smaller ones mostly measure overhead.
      </p>
      {from && (source.loading || sourceTask.loading) && <Spinner label="Loading the experiment to start from" />}
      {from && source.data && sourceTask.data && !scalable.some((a) => a.id === sourceTask.data!.algorithm) && (
        <Notice tone="amber">{source.data.summary.algorithm} cannot run in parallel, so it cannot be studied for scaling.</Notice>
      )}
      <div className="grid gap-4 md:grid-cols-2">
        <Field label="Algorithm" htmlFor="study-algorithm">
          <SelectInput id="study-algorithm" value={algorithmId} onChange={(e) => { setAlgorithmId(e.target.value); setParams(EMPTY_PARAMETERS); }}>
            <option value="">Choose an algorithm…</option>
            {scalable.map((a) => <option key={a.id} value={a.id}>{a.displayName} ({a.id})</option>)}
          </SelectInput>
        </Field>
        <fieldset className="space-y-1">
          <legend className="text-sm font-medium text-slate-800 dark:text-slate-200">Scale with</legend>
          <div className="flex flex-wrap gap-4 pt-1 text-sm">
            {PARALLEL.map((p) => (
              <label key={p.mode} className="flex items-center gap-2">
                <input type="radio" name="study-mode" checked={mode === p.mode} disabled={!!algorithm && !executable(algorithm, p.mode)}
                  onChange={() => setMode(p.mode)} /> {p.label}
              </label>
            ))}
          </div>
        </fieldset>
      </div>
      {algorithm && (
        <>
          <div className="rounded-md border border-slate-200 p-3 dark:border-slate-800">
            <p className="mb-3 text-sm font-medium">Task parameters <span className="font-normal text-slate-500">(the same for every level)</span></p>
            <ParameterForm algorithm={algorithm} state={params} onChange={setParams} advanced={level === 'advanced'} violations={violations} />
          </div>
          <div className="grid gap-4 md:grid-cols-3">
            <Field label={`Numbers of ${unit}`} htmlFor="study-levels" error={parsedLevels.error ?? violations.levels}
              hint={`For example 1, 2, 4, 8. Empty: powers of two up to the ${unit === 'threads' ? "server's processors" : 'workers that can run the task'}`}>
              <TextInput id="study-levels" value={levels} placeholder="1, 2, 4, …" onChange={(e) => setLevels(e.target.value)} />
            </Field>
            <Repetitions value={repetitions} onChange={setRepetitions} />
            <Field label="Study name" htmlFor="study-name">
              <TextInput id="study-name" maxLength={160} value={name} placeholder={`${algorithm.displayName}: scaling with ${unit}`} onChange={(e) => setName(e.target.value)} />
            </Field>
          </div>
          <label className="flex items-center gap-2 text-sm">
            <input type="checkbox" checked={sequential} onChange={(e) => setSequential(e.target.checked)} />
            Also run it sequentially as the baseline (otherwise one {unit === 'threads' ? 'thread' : 'worker'} is the baseline)
          </label>
          {repsError && <p className="text-xs text-rose-700 dark:text-rose-400">{repsError}</p>}
          {error && <ErrorState error={error} />}
          <div className="flex flex-wrap items-center gap-3">
            <Button variant="primary" busy={busy} disabled={problems} onClick={start}><Play className="h-4 w-4" aria-hidden />Start the scaling study</Button>
            <span className="text-xs text-slate-500">
              {count !== null ? `${count} experiments` : 'The backend chooses the levels'}, each with one warm-up and {repsError ? '…' : reps} measured run{reps === 1 ? '' : 's'}, one after another.
            </span>
          </div>
        </>
      )}
    </div>
  );
}

function ComplexityForm({ algorithms }: { algorithms: Algorithm[] }) {
  const [search] = useSearchParams();
  const candidates = useMemo(() => algorithms.filter((a) => a.complexity !== null), [algorithms]);
  const [selected, setSelected] = useState<string[]>(() => (search.get('algorithms') ?? '').split(',')
    .filter((id) => candidates.some((a) => a.id === id)).slice(0, MAX_ALGORITHMS));
  const [sizes, setSizes] = useState<Record<string, string>>({});
  const [repetitions, setRepetitions] = useState('3');
  const [name, setName] = useState('');
  const { submit, busy, error } = useSubmit();

  const chosen = selected.map((id) => candidates.find((a) => a.id === id)!).filter(Boolean);
  const sizeText = (a: Algorithm) => sizes[a.id] ?? a.complexity!.suggestedSizes.join(', ');
  const parsed = Object.fromEntries(chosen.map((a) => [a.id, parseCounts(sizeText(a))]));
  const sizeErrors: Record<string, string | undefined> = {};
  for (const a of chosen) {
    const p = parsed[a.id];
    sizeErrors[a.id] = p.error ?? (new Set(p.values).size < 3 ? 'Give at least three different sizes' : undefined);
  }
  error?.violations.forEach((v) => {
    const match = /^sizes\.(.+)$/.exec(v.field) ?? /^parameters\.(.+?)\./.exec(v.field);
    if (match && chosen.some((a) => a.id === match[1])) sizeErrors[match[1]] = v.message;
  });
  const reps = Number(repetitions);
  const repsError = Number.isInteger(reps) && reps >= 1 && reps <= 10 ? undefined : 'Enter a whole number from 1 to 10';
  const count = chosen.reduce((sum, a) => sum + new Set(parsed[a.id].values).size, 0);
  const meanings = new Set(chosen.map((a) => a.complexity!.sizeDescription));
  const problems = chosen.length === 0 || !!repsError || chosen.some((a) => parsed[a.id].error || new Set(parsed[a.id].values).size < 3);

  function toggle(id: string) {
    setSelected((list) => list.includes(id) ? list.filter((x) => x !== id) : list.length < MAX_ALGORITHMS ? [...list, id] : list);
  }

  function start() {
    if (problems) return;
    void submit({
      name: name.trim() || `Complexity: ${chosen.map((a) => a.displayName).join(' vs ')}`,
      kind: 'COMPLEXITY',
      algorithms: chosen.map((a) => a.id),
      sizes: Object.fromEntries(chosen.map((a) => [a.id, parsed[a.id].values])),
      repetitions: reps,
    });
  }

  return (
    <div className="space-y-4">
      <p className="text-sm text-slate-600 dark:text-slate-400">
        Runs each algorithm sequentially at growing sizes n, measures its time and the memory its computation
        allocates, fits the measurements against every growth class and says whether they match the time and
        space complexity Core declares. Algorithms measured at the same sizes are also compared head to head.
      </p>
      <fieldset>
        <legend className="mb-2 text-sm font-medium">Algorithms to compare <span className="font-normal text-slate-500">(up to {MAX_ALGORITHMS})</span></legend>
        <div className="grid gap-2 sm:grid-cols-2 lg:grid-cols-3">
          {candidates.map((a) => (
            <label key={a.id} className="flex cursor-pointer items-start gap-2 rounded-md border border-slate-200 p-2 text-sm hover:border-blue-400 dark:border-slate-800">
              <input type="checkbox" className="mt-1" checked={selected.includes(a.id)} onChange={() => toggle(a.id)}
                disabled={!selected.includes(a.id) && selected.length >= MAX_ALGORITHMS} />
              <span>
                <span className="font-medium">{a.displayName}</span> <span className="font-mono text-xs text-slate-500">{a.id}</span>
                <span className="block text-xs text-slate-500">time {a.complexity!.timeNotation} · space {a.complexity!.spaceNotation}</span>
              </span>
            </label>
          ))}
        </div>
      </fieldset>
      {chosen.length > 0 && (
        <div className="space-y-3">
          {chosen.map((a) => (
            <Field key={a.id} htmlFor={`sizes-${a.id}`} error={sizeErrors[a.id]}
              label={<>Sizes n for {a.displayName} <span className="font-normal text-slate-500">(n is the {a.complexity!.sizeDescription}; sets {a.complexity!.sizeParameters.join(', ')})</span></>}
              hint="Three to ten sizes, ideally doubling. Core's suggestion is filled in; other parameters keep Core's defaults.">
              <TextInput id={`sizes-${a.id}`} value={sizeText(a)} onChange={(e) => setSizes({ ...sizes, [a.id]: e.target.value })} />
            </Field>
          ))}
          {meanings.size > 1 && (
            <Notice tone="gray">These algorithms' sizes mean different things, so their times are not compared head to head; each is still compared with its own declared complexity.</Notice>
          )}
          <div className="grid gap-4 md:grid-cols-2">
            <Repetitions value={repetitions} onChange={setRepetitions} />
            <Field label="Study name" htmlFor="study-name">
              <TextInput id="study-name" maxLength={160} value={name} placeholder={`Complexity: ${chosen.map((a) => a.displayName).join(' vs ')}`}
                onChange={(e) => setName(e.target.value)} />
            </Field>
          </div>
          {repsError && <p className="text-xs text-rose-700 dark:text-rose-400">{repsError}</p>}
          {error && <ErrorState error={error} />}
          <div className="flex flex-wrap items-center gap-3">
            <Button variant="primary" busy={busy} disabled={problems} onClick={start}><Play className="h-4 w-4" aria-hidden />Start the complexity study</Button>
            <span className="text-xs text-slate-500">{count} experiments, largest sizes first, each with one warm-up and {repsError ? '…' : reps} measured run{reps === 1 ? '' : 's'}.</span>
          </div>
        </div>
      )}
    </div>
  );
}

function StrategyForm({ algorithms }: { algorithms: Algorithm[] }) {
  const { level } = usePreferences();
  const [selected, setSelected] = useState<string[]>([]);
  const [params, setParams] = useState<Record<string, ParameterState>>({});
  const [modes, setModes] = useState<ExecutionMode[]>(['MULTITHREADED_CPU', 'DISTRIBUTED_CPU', 'GPU']);
  const [threads, setThreads] = useState('');
  const [repetitions, setRepetitions] = useState('3');
  const [name, setName] = useState('');
  const { submit, busy, error } = useSubmit();

  const chosen = selected.map((id) => algorithms.find((a) => a.id === id)!).filter(Boolean);
  const gpuCapable = algorithms.filter((a) => executable(a, 'GPU'));
  const gpuReason = algorithms.flatMap((a) => a.modes).find((m) => m.mode === 'GPU' && !m.executable)?.reason ?? undefined;
  const drafts = Object.fromEntries(chosen.map((a) => [a.id, toDraftParameters(a, params[a.id] ?? EMPTY_PARAMETERS)]));
  const violations: Record<string, Record<string, string>> = {};
  for (const a of chosen) violations[a.id] = { ...(drafts[a.id]?.problems ?? {}) };
  // Violations of one algorithm's parameters come back as parameters.<algorithm>.<parameter>.
  error?.violations.forEach((v) => {
    const owner = chosen.find((a) => v.field.startsWith(`parameters.${a.id}.`));
    if (owner) violations[owner.id][v.field.slice(`parameters.${owner.id}.`.length)] = v.message;
  });
  const reps = Number(repetitions);
  const repsError = Number.isInteger(reps) && reps >= 1 && reps <= 10 ? undefined : 'Enter a whole number from 1 to 10';
  const threadCount = threads.trim() === '' ? undefined : Number(threads);
  const threadsError = threadCount === undefined || (Number.isInteger(threadCount) && threadCount >= 1) ? undefined : 'Enter a whole number of threads';
  const runnable = (a: Algorithm) => modes.filter((m) => executable(a, m)).length;
  const count = chosen.reduce((sum, a) => sum + 1 + runnable(a), 0);
  const problems = chosen.length === 0 || modes.length === 0 || !!repsError || !!threadsError
    || chosen.some((a) => Object.keys(drafts[a.id]?.problems ?? {}).length > 0);

  function toggle(id: string) {
    setSelected((list) => list.includes(id) ? list.filter((x) => x !== id) : list.length < MAX_ALGORITHMS ? [...list, id] : list);
  }

  function toggleMode(mode: ExecutionMode) {
    setModes((list) => list.includes(mode) ? list.filter((m) => m !== mode) : [...list, mode]);
  }

  function start() {
    if (problems) return;
    void submit({
      name: name.trim() || `Strategies: ${chosen.map((a) => a.displayName).join(', ')}`,
      kind: 'STRATEGY',
      algorithms: chosen.map((a) => a.id),
      parameters: Object.fromEntries(chosen.map((a) => [a.id, drafts[a.id].parameters])),
      modes,
      threads: threadCount,
      repetitions: reps,
    });
  }

  return (
    <div className="space-y-4">
      <p className="text-sm text-slate-600 dark:text-slate-400">
        Runs every chosen algorithm sequentially (the baseline) and in each chosen strategy: on all the server's
        threads, on the connected workers and on the GPU. It then compares them automatically: the speedup of each
        strategy for each algorithm, the fastest one, and how the strategies rank across all the algorithms. The
        experiments run one after another, so the strategies never compete for the machine and the times are fair.
      </p>
      <fieldset>
        <legend className="mb-2 text-sm font-medium">Algorithms <span className="font-normal text-slate-500">(up to {MAX_ALGORITHMS})</span></legend>
        {gpuCapable.length > 0 && (
          <div className="mb-2">
            <Button onClick={() => setSelected(gpuCapable.slice(0, MAX_ALGORITHMS).map((a) => a.id))}>Choose the GPU-capable algorithms</Button>
          </div>
        )}
        <div className="grid gap-2 sm:grid-cols-2 lg:grid-cols-3">
          {algorithms.map((a) => (
            <label key={a.id} className="flex cursor-pointer items-start gap-2 rounded-md border border-slate-200 p-2 text-sm hover:border-blue-400 dark:border-slate-800">
              <input type="checkbox" className="mt-1" checked={selected.includes(a.id)} onChange={() => toggle(a.id)}
                disabled={!selected.includes(a.id) && selected.length >= MAX_ALGORITHMS} />
              <span>
                <span className="font-medium">{a.displayName}</span> <span className="font-mono text-xs text-slate-500">{a.id}</span>
                <span className="mt-0.5 flex flex-wrap gap-1">
                  {COMPARED.filter((c) => executable(a, c.mode)).map((c) => <Badge key={c.mode} tone={c.mode === 'GPU' ? 'green' : 'gray'}>{c.mode === 'GPU' ? 'GPU' : c.mode === 'MULTITHREADED_CPU' ? 'threads' : 'workers'}</Badge>)}
                </span>
              </span>
            </label>
          ))}
        </div>
      </fieldset>
      <fieldset>
        <legend className="mb-2 text-sm font-medium">Compare the sequential run with</legend>
        <div className="flex flex-wrap gap-4 text-sm">
          {COMPARED.map((c) => {
            const any = algorithms.some((a) => executable(a, c.mode));
            return (
              <label key={c.mode} className="flex items-center gap-2" title={!any && c.mode === 'GPU' ? gpuReason : c.hint}>
                <input type="checkbox" checked={modes.includes(c.mode)} onChange={() => toggleMode(c.mode)} />
                {c.label}
                {!any && <span className="text-xs text-amber-700 dark:text-amber-400">(not available here)</span>}
              </label>
            );
          })}
        </div>
        {modes.includes('GPU') && gpuCapable.length === 0 && (
          <div className="mt-2"><Notice tone="amber">No GPU is available on this server{gpuReason ? `: ${gpuReason}` : ''}. GPU runs are left out; run DistriCompute on a machine with an NVIDIA GPU, for example Google Colab (docs/gpu-cuda.md), to include them.</Notice></div>
        )}
      </fieldset>
      {chosen.length > 0 && (
        <div className="space-y-3">
          {chosen.map((a) => (
            <details key={a.id} className="rounded-md border border-slate-200 p-3 dark:border-slate-800">
              <summary className="cursor-pointer text-sm font-medium">
                Parameters of {a.displayName} <span className="font-normal text-slate-500">(Core's defaults; the same in every mode{runnable(a) < modes.length ? `; ${modes.length - runnable(a)} chosen mode(s) cannot run it here` : ''})</span>
              </summary>
              <div className="mt-3">
                <ParameterForm algorithm={a} state={params[a.id] ?? EMPTY_PARAMETERS} onChange={(state) => setParams({ ...params, [a.id]: state })}
                  advanced={level === 'advanced'} violations={violations[a.id]} />
              </div>
            </details>
          ))}
          <div className="grid gap-4 md:grid-cols-3">
            <Repetitions value={repetitions} onChange={setRepetitions} />
            <Field label="Threads for the parallel runs" htmlFor="study-threads" error={threadsError} hint="Empty: all the server's processors">
              <TextInput id="study-threads" inputMode="numeric" value={threads} onChange={(e) => setThreads(e.target.value)} />
            </Field>
            <Field label="Study name" htmlFor="study-name">
              <TextInput id="study-name" maxLength={160} value={name} placeholder={`Strategies: ${chosen.map((a) => a.displayName).join(', ')}`}
                onChange={(e) => setName(e.target.value)} />
            </Field>
          </div>
          {repsError && <p className="text-xs text-rose-700 dark:text-rose-400">{repsError}</p>}
          {error && <ErrorState error={error} />}
          <div className="flex flex-wrap items-center gap-3">
            <Button variant="primary" busy={busy} disabled={problems} onClick={start}><Play className="h-4 w-4" aria-hidden />Start the comparison</Button>
            <span className="text-xs text-slate-500">About {count} experiments, each with one warm-up and {repsError ? '…' : reps} measured run{reps === 1 ? '' : 's'}, one after another.</span>
          </div>
        </div>
      )}
    </div>
  );
}
