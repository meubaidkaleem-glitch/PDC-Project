import { useEffect, useState } from 'react';
import { Link, useNavigate, useSearchParams } from 'react-router';
import { CheckCircle2, FileCode2, Play, Plus, Save, Scale, Trash2, XCircle } from 'lucide-react';
import { api, ApiError } from '../api/client';
import { useApi } from '../api/hooks';
import type { CompilerMessage, ExecutionMode, ProgramCheck, ProgramExample, ProgramKind, ProgramRun, ProgramStatus, ProgramSummary, SavedProgram, StudyView } from '../api/types';
import { useAuth } from '../auth/AuthContext';
import { Badge, Button, Card, EmptyState, ErrorState, Field, Notice, PageHeader, Spinner, Table, Tabs, TextArea, TextInput } from '../components/ui';
import { formatDate, formatDuration } from '../lib/format';

/** The tab bar under the New task header: catalog algorithms or your own programs. */
export function TaskTabs({ value }: { value: 'catalog' | 'programs' }) {
  const [, setSearch] = useSearchParams();
  return (
    <Tabs<'catalog' | 'programs'> value={value} onChange={(tab) => setSearch(tab === 'programs' ? { tab } : {})} tabs={[
      { id: 'catalog', label: 'Catalog algorithms' },
      { id: 'programs', label: 'Your programs' },
    ]} />
  );
}

const COMPARE_MODES: { mode: ExecutionMode; label: string; main: string; benchmark: string }[] = [
  { mode: 'SEQUENTIAL_CPU', label: 'Serial', main: 'pinned to one CPU core', benchmark: 'every algorithm on one thread, at every size' },
  { mode: 'MULTITHREADED_CPU', label: 'Parallel', main: 'on all cores (input sets at the same time)', benchmark: 'parallel and map-reduce algorithms on 2, 4, … threads' },
  { mode: 'DISTRIBUTED_CPU', label: 'Distributed', main: 'on a worker (input sets spread over workers)', benchmark: 'map-reduce algorithms in slices on the workers' },
];

interface Editor {
  id: number | null;
  name: string;
  source: string;
  stdin: string;
  args: string;
  kind: ProgramKind | null;
}

const EMPTY: Editor = { id: null, name: '', source: '', stdin: '', args: '', kind: null };

function toError(e: unknown) {
  return e instanceof ApiError ? e : new ApiError(0, 'UNKNOWN', String(e));
}

/**
 * Your programs (Program Lab, docs/program-lab.md): write or paste a Java program, check it, run it and see its
 * output, and compare it serially, in parallel, on workers and with JVM settings; or compare several algorithms
 * written as @Variant methods of a Benchmark.
 */
export function ProgramsPanel() {
  const { isAdmin } = useAuth();
  const navigate = useNavigate();
  const status = useApi<ProgramStatus>('/api/v1/programs/status');
  const examples = useApi<ProgramExample[]>('/api/v1/programs/examples');
  const saved = useApi<ProgramSummary[]>('/api/v1/programs');
  const [editor, setEditor] = useState<Editor>(EMPTY);
  const [check, setCheck] = useState<ProgramCheck>();
  const [run, setRun] = useState<ProgramRun>();
  const [busy, setBusy] = useState<'check' | 'run' | 'save' | 'compare'>();
  const [error, setError] = useState<ApiError>();
  const [message, setMessage] = useState<string>();
  const [modes, setModes] = useState<ExecutionMode[]>(['SEQUENTIAL_CPU', 'MULTITHREADED_CPU', 'DISTRIBUTED_CPU']);
  const [gc, setGc] = useState(true);
  const [sizes, setSizes] = useState('1000, 10000, 100000');
  const [threads, setThreads] = useState('');
  const [repetitions, setRepetitions] = useState('3');
  const [timeout, setTimeoutSeconds] = useState('120');

  const kind = check?.kind ?? editor.kind;

  function load(next: Editor) {
    setEditor(next);
    setCheck(undefined);
    setRun(undefined);
    setError(undefined);
    setMessage(undefined);
  }

  async function open(id: number) {
    try {
      const p = await api<SavedProgram>(`/api/v1/programs/${id}`);
      load({ id: p.id, name: p.name, source: p.source, stdin: p.stdin ?? '', args: p.arguments ?? '', kind: p.kind });
    } catch (e) {
      setError(toError(e));
    }
  }

  async function act<T>(what: 'check' | 'run' | 'save' | 'compare', action: () => Promise<T>) {
    setBusy(what);
    setError(undefined);
    setMessage(undefined);
    try {
      return await action();
    } catch (e) {
      setError(toError(e));
      return undefined;
    } finally {
      setBusy(undefined);
    }
  }

  const doCheck = () => act('check', async () => {
    setRun(undefined);
    setCheck(await api<ProgramCheck>('/api/v1/programs/check', { body: { source: editor.source } }));
  });

  const doRun = () => act('run', async () => {
    setRun(await api<ProgramRun>('/api/v1/programs/run', { body: { source: editor.source, stdin: editor.stdin, arguments: editor.args } }));
  });

  async function save(): Promise<number | undefined> {
    const body = { name: editor.name.trim() || 'My program', source: editor.source, stdin: editor.stdin, arguments: editor.args };
    const p = await api<SavedProgram>(editor.id ? `/api/v1/programs/${editor.id}` : '/api/v1/programs',
      { method: editor.id ? 'PUT' : 'POST', body });
    setEditor((e) => ({ ...e, id: p.id, name: p.name, kind: p.kind }));
    saved.reload();
    return p.id;
  }

  const doSave = () => act('save', async () => {
    await save();
    setMessage('Saved.');
  });

  const doCompare = () => act('compare', async () => {
    const id = await save();
    const parsedSizes = sizes.split(/[\s,]+/).filter(Boolean).map(Number);
    const parsedThreads = threads.split(/[\s,]+/).filter(Boolean).map(Number);
    const study = await api<StudyView>(`/api/v1/programs/${id}/compare`, {
      body: {
        modes, gcVariants: kind === 'MAIN' ? gc : undefined,
        sizes: kind === 'BENCHMARK' && parsedSizes.length ? parsedSizes : undefined,
        threads: kind === 'BENCHMARK' && parsedThreads.length ? parsedThreads : undefined,
        repetitions: Number(repetitions), timeoutSeconds: Number(timeout),
      },
    });
    navigate(`/studies/${study.id}`);
  });

  async function remove() {
    if (!editor.id) return;
    await act('save', async () => {
      await api(`/api/v1/programs/${editor.id}`, { method: 'DELETE' });
      saved.reload();
      load(EMPTY);
    });
  }

  useEffect(() => {
    if (!editor.source && examples.data?.length) {
      const first = examples.data[0];
      load({ ...EMPTY, name: first.title, source: first.source, stdin: first.stdin, args: first.arguments, kind: first.kind });
    }
  }, [examples.data]); // eslint-disable-line react-hooks/exhaustive-deps

  const header = (
    <>
      <PageHeader title="New task" description="Write or paste your own Java program: DistriCompute compiles it, runs it in a separate, sandboxed JVM, shows its output, and compares it serially, in parallel, on the workers and with different JVM settings. Or write several algorithms for the same job and let it find the best one." />
      <TaskTabs value="programs" />
    </>
  );

  if (status.loading && !status.data) return <>{header}<Spinner label="Checking the Program Lab" /></>;
  if (status.error) return <>{header}<ErrorState error={status.error} onRetry={status.reload} /></>;
  if (status.data && !status.data.enabled) {
    return (
      <>
        {header}
        <Notice tone="amber">
          Running your own programs is switched off on this server. {isAdmin
            ? <>Enable it under <Link to="/settings" className="underline">Settings › Your programs</Link>.</>
            : 'Ask an administrator to enable it in Settings.'}
        </Notice>
      </>
    );
  }

  return (
    <>
      {header}
      <div className="grid gap-4 xl:grid-cols-[18rem_1fr]">
        <div className="space-y-4">
          <Card title="Your programs" actions={<Button variant="ghost" onClick={() => load(EMPTY)}><Plus className="h-4 w-4" aria-hidden />New</Button>}>
            {saved.data && saved.data.length === 0 && <p className="text-sm text-slate-500">None saved yet.</p>}
            <ul className="space-y-1">
              {saved.data?.map((p) => (
                <li key={p.id}>
                  <button type="button" onClick={() => void open(p.id)}
                    className={`w-full rounded-md px-2 py-1.5 text-left text-sm hover:bg-slate-100 dark:hover:bg-slate-800 ${editor.id === p.id ? 'bg-blue-50 dark:bg-blue-950' : ''}`}>
                    <span className="font-medium">{p.name}</span>
                    <span className="block text-xs text-slate-500">{p.kind === 'BENCHMARK' ? 'algorithm comparison' : p.kind === 'MAIN' ? 'program' : 'not compiled'} · {formatDate(p.updatedAt)}</span>
                  </button>
                </li>
              ))}
            </ul>
          </Card>
          <Card title="Examples" subtitle="Load one, then change it">
            <ul className="space-y-2">
              {examples.data?.map((x) => (
                <li key={x.id}>
                  <button type="button" className="w-full rounded-md border border-slate-200 p-2 text-left text-sm hover:border-blue-400 dark:border-slate-800"
                    onClick={() => load({ ...EMPTY, name: x.title, source: x.source, stdin: x.stdin, args: x.arguments, kind: x.kind })}>
                    <span className="flex items-center gap-1 font-medium"><FileCode2 className="h-4 w-4" aria-hidden />{x.title}</span>
                    <span className="block text-xs text-slate-500">{x.description}</span>
                  </button>
                </li>
              ))}
            </ul>
          </Card>
          {status.data && (
            <Card title="This server">
              <ul className="space-y-1 text-xs text-slate-600 dark:text-slate-400">
                <li>Compiler: {status.data.compiler === 'javac' ? 'the JDK compiler (javac)' : 'the Eclipse compiler (ecj)'}, Java 21</li>
                <li>Processors: {status.data.processors}; serial runs {status.data.pinning ? 'pinned to one core' : 'cannot be pinned here'}</li>
                <li>Workers that run programs: {status.data.workersRunningPrograms}</li>
                <li>GPU: not for Java programs (see the comparison page)</li>
              </ul>
            </Card>
          )}
        </div>

        <div className="space-y-4">
          <Card title={editor.id ? `Program #${editor.id}` : 'New program'}
            actions={kind && <Badge tone="violet">{kind === 'BENCHMARK' ? 'algorithm comparison (Benchmark)' : 'program with main()'}</Badge>}>
            <div className="space-y-3">
              <Field label="Name" htmlFor="program-name">
                <TextInput id="program-name" maxLength={200} value={editor.name} placeholder="My program" onChange={(e) => setEditor({ ...editor, name: e.target.value })} />
              </Field>
              <Field label="Java source" htmlFor="program-source" hint="One file: a class with public static void main(String[] args), or a class that implements Benchmark with @Variant methods. Files, network, processes and reflection are not available.">
                <TextArea id="program-source" rows={22} spellCheck={false} value={editor.source} className="text-xs leading-5"
                  onChange={(e) => { setEditor({ ...editor, source: e.target.value }); setCheck(undefined); }} />
              </Field>
              {kind !== 'BENCHMARK' && (
                <div className="grid gap-3 md:grid-cols-2">
                  <Field label="Arguments" htmlFor="program-args" hint="One line per input set: several lines run the program several times (and spread them over workers)">
                    <TextArea id="program-args" rows={3} value={editor.args} onChange={(e) => setEditor({ ...editor, args: e.target.value })} />
                  </Field>
                  <Field label="Standard input" htmlFor="program-stdin">
                    <TextArea id="program-stdin" rows={3} value={editor.stdin} onChange={(e) => setEditor({ ...editor, stdin: e.target.value })} />
                  </Field>
                </div>
              )}
              <div className="flex flex-wrap gap-2">
                <Button busy={busy === 'check'} disabled={!editor.source.trim()} onClick={() => void doCheck()}><CheckCircle2 className="h-4 w-4" aria-hidden />Check</Button>
                {kind !== 'BENCHMARK' && <Button variant="primary" busy={busy === 'run'} disabled={!editor.source.trim()} onClick={() => void doRun()}><Play className="h-4 w-4" aria-hidden />Run</Button>}
                <Button busy={busy === 'save'} disabled={!editor.source.trim()} onClick={() => void doSave()}><Save className="h-4 w-4" aria-hidden />Save</Button>
                {editor.id && <Button variant="danger" onClick={() => void remove()}><Trash2 className="h-4 w-4" aria-hidden />Delete</Button>}
                {message && <span className="self-center text-sm text-emerald-700 dark:text-emerald-400">{message}</span>}
              </div>
              {error && <ErrorState error={error} />}
            </div>
          </Card>

          {check && <CheckResult check={check} />}
          {run && <RunResult run={run} />}

          <Card title="Compare" subtitle="Runs every configuration one after another, then analyses them; the program is saved first">
            <div className="space-y-3">
              <fieldset>
                <legend className="mb-1 text-sm font-medium">Execution modes</legend>
                <div className="space-y-1 text-sm">
                  {COMPARE_MODES.map((m) => (
                    <label key={m.mode} className="flex items-start gap-2">
                      <input type="checkbox" className="mt-1" checked={modes.includes(m.mode)}
                        onChange={() => setModes((list) => list.includes(m.mode) ? list.filter((x) => x !== m.mode) : [...list, m.mode])} />
                      <span><span className="font-medium">{m.label}</span> <span className="text-slate-500">— {kind === 'BENCHMARK' ? m.benchmark : m.main}</span></span>
                    </label>
                  ))}
                  {kind !== 'BENCHMARK' && (
                    <label className="flex items-start gap-2">
                      <input type="checkbox" className="mt-1" checked={gc} onChange={(e) => setGc(e.target.checked)} />
                      <span><span className="font-medium">JVM settings</span> <span className="text-slate-500">— the serial, parallel and G1 garbage collectors, on all cores</span></span>
                    </label>
                  )}
                  <p className="text-xs text-slate-500">GPU: not available for Java programs (they would need CUDA kernels); the comparison page says why.</p>
                </div>
              </fieldset>
              <div className="grid gap-3 md:grid-cols-4">
                {kind === 'BENCHMARK' && (
                  <>
                    <Field label="Sizes n" htmlFor="program-sizes" hint="Passed to prepare(n, seed)">
                      <TextInput id="program-sizes" value={sizes} onChange={(e) => setSizes(e.target.value)} />
                    </Field>
                    <Field label="Threads" htmlFor="program-threads" hint="Empty: 2, 4, … up to the processors">
                      <TextInput id="program-threads" value={threads} placeholder="2, 4, 8" onChange={(e) => setThreads(e.target.value)} />
                    </Field>
                  </>
                )}
                <Field label="Measured runs" htmlFor="program-reps" hint="Per configuration; the fastest is analysed">
                  <TextInput id="program-reps" inputMode="numeric" value={repetitions} onChange={(e) => setRepetitions(e.target.value)} />
                </Field>
                <Field label="Time limit (s)" htmlFor="program-timeout" hint="Per run">
                  <TextInput id="program-timeout" inputMode="numeric" value={timeout} onChange={(e) => setTimeoutSeconds(e.target.value)} />
                </Field>
              </div>
              <Button variant="primary" busy={busy === 'compare'} disabled={!editor.source.trim() || modes.length === 0}
                onClick={() => void doCompare()}><Scale className="h-4 w-4" aria-hidden />Run the comparison</Button>
            </div>
          </Card>
        </div>
      </div>
    </>
  );
}

function Messages({ messages }: { messages: CompilerMessage[] }) {
  if (messages.length === 0) return null;
  return (
    <ul className="space-y-1 text-sm">
      {messages.map((m, i) => (
        <li key={i} className="flex gap-2">
          <Badge tone={m.kind === 'WARNING' ? 'amber' : 'red'}>{m.kind === 'FORBIDDEN' ? 'not allowed' : m.kind.toLowerCase()}</Badge>
          <span className="font-mono text-xs">{m.line > 0 ? `line ${m.line}: ` : ''}{m.message}</span>
        </li>
      ))}
    </ul>
  );
}

function CheckResult({ check }: { check: ProgramCheck }) {
  return (
    <Card title="Check" subtitle={check.entryClass ? `${check.entryClass}, compiled with ${check.compiler}` : undefined}
      actions={check.ok ? <Badge tone="green">ready to run</Badge> : <Badge tone="red">not runnable</Badge>}>
      <div className="space-y-3">
        <Messages messages={check.messages} />
        {check.error && <Notice tone="red">{check.error}</Notice>}
        {check.ok && check.kind === 'MAIN' && <p className="text-sm">A program with main(): use Run to see its output, or Compare.</p>}
        {check.variants.length > 0 && (
          <Table>
            <thead><tr><th>Variant</th><th>Kind</th><th>Time at n = {check.size}</th><th>Result</th><th>Same as the first</th></tr></thead>
            <tbody>{check.variants.map((v) => (
              <tr key={v.name}>
                <td className="font-medium">{v.name}</td>
                <td>{v.kind.toLowerCase()}</td>
                <td className="tabular-nums">{formatDuration(v.timeMs)}</td>
                <td className="font-mono text-xs">{v.preview ?? '—'}</td>
                <td>{v.matchesFirst === null ? '—' : v.matchesFirst ? <Badge tone="green">same</Badge> : <Badge tone="red">different</Badge>}</td>
              </tr>))}</tbody>
          </Table>
        )}
      </div>
    </Card>
  );
}

function RunResult({ run }: { run: ProgramRun }) {
  return (
    <Card title="Output" subtitle={run.programMs != null ? `main() took ${formatDuration(run.programMs)}; the JVM ${formatDuration(run.wallMs)} with start-up` : undefined}
      actions={run.ok ? <Badge tone="green">exit code 0</Badge> : <Badge tone="red">{run.timedOut ? 'time limit' : run.exitCode == null ? 'did not run' : `exit code ${run.exitCode}`}</Badge>}>
      <div className="space-y-3">
        <Messages messages={run.messages} />
        {run.error && !run.ok && <Notice tone="red">{run.error}</Notice>}
        {run.stdout ? <pre aria-label="Standard output" className="max-h-96 overflow-auto rounded-md bg-slate-950 p-3 text-xs text-slate-100">{run.stdout}</pre>
          : run.exitCode != null && <EmptyState title="No output">The program printed nothing.</EmptyState>}
        {run.stderr && <pre aria-label="Standard error" className="max-h-64 overflow-auto rounded-md bg-rose-950 p-3 text-xs text-rose-100">{run.stderr}</pre>}
        {run.exitCode != null && !run.ok && <p className="text-xs text-slate-500"><XCircle className="mr-1 inline h-3 w-3" aria-hidden />The program did not finish normally.</p>}
      </div>
    </Card>
  );
}
