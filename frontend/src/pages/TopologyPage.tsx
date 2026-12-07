import { useEffect, useState } from 'react';
import { Link, useNavigate } from 'react-router';
import { useApi, useEventStream, useThrottled } from '../api/hooks';
import type { EventView, Worker } from '../api/types';
import { Badge, Card, EmptyState, ErrorState, PageHeader, Spinner, StatusBadge } from '../components/ui';
import { shortenIds } from '../lib/activity';
import { formatAge, formatBytes } from '../lib/format';

const EVENTS = ['WORKER_REGISTERED', 'WORKER_STATUS_CHANGED', 'WORKER_DISCONNECTED', 'WORKER_REMOVED', 'ATTEMPT_ASSIGNED',
  'ATTEMPT_SUCCEEDED', 'ATTEMPT_FAILED', 'TASK_FINISHED'];

const STATUS_COLOR: Record<string, string> = {
  ACTIVE: '#059669', SUSPECT: '#d97706', DRAINING: '#d97706', DEACTIVATED: '#d97706', QUARANTINED: '#e11d48',
  DISCONNECTED: '#94a3b8', NEVER_CONNECTED: '#cbd5e1',
};

interface Status {
  coordinator: { id: string; workerPort: number; advertisedHost: string; tls: boolean; schedulingPolicy: string };
  workers: { totalSlots: number; busySlots: number };
}

/** The coordinator and its workers, drawn from the live registry; edges carry the current assignments. */
export function TopologyPage() {
  const navigate = useNavigate();
  const workers = useApi<Worker[]>('/api/v1/workers');
  const status = useApi<Status>('/api/v1/system/status');
  const [tick, setTick] = useState(0);
  const refresh = useThrottled(() => { workers.reload(); status.reload(); setTick((t) => t + 1); }, 800);
  const stream = useEventStream('/api/v1/events/stream', EVENTS, refresh);

  if (workers.loading && !workers.data) return <Spinner label="Loading the topology" />;
  if (workers.error) return <ErrorState error={workers.error} onRetry={workers.reload} />;
  const list = (workers.data ?? []).filter((w) => w.status !== 'NEVER_CONNECTED');
  const size = 640;
  const c = size / 2;
  const radius = list.length <= 1 ? 170 : 220;

  return (
    <>
      <PageHeader title="Cluster topology" description="The application's coordinator and every worker it knows. Line width shows attempts running on a worker now; grey workers are disconnected."
        actions={<Badge tone={stream === 'open' ? 'green' : 'amber'}>{stream === 'open' ? 'live' : stream}</Badge>} />
      <div className="grid gap-4 lg:grid-cols-5">
      <Card className="lg:col-span-3">
        {list.length === 0 ? (
          <EmptyState title="Only the coordinator is running">No worker has connected. Sequential and parallel runs still work on the application server.</EmptyState>
        ) : (
          <svg viewBox={`0 0 ${size} ${size}`} className="mx-auto w-full max-w-2xl" role="img" aria-label={`Coordinator with ${list.length} workers`}>
            {list.map((w, i) => {
              const angle = (2 * Math.PI * i) / list.length - Math.PI / 2;
              const x = c + radius * Math.cos(angle);
              const y = c + radius * Math.sin(angle);
              const busy = w.connected ? (w.assignedTasks ?? 0) : 0;
              return (
                <g key={w.workerId} className="cursor-pointer" onClick={() => navigate(`/workers?selected=${w.workerId}`)}>
                  <line x1={c} y1={c} x2={x} y2={y} stroke={w.connected ? STATUS_COLOR[w.status] ?? '#64748b' : '#cbd5e1'}
                    strokeWidth={1.5 + busy * 2} strokeDasharray={w.connected ? (busy > 0 ? '6 4' : undefined) : '2 6'}
                    className={busy > 0 ? 'animate-[dash_1s_linear_infinite]' : undefined} />
                  <circle cx={x} cy={y} r={34} fill="white" stroke={STATUS_COLOR[w.status] ?? '#64748b'} strokeWidth={3} className="dark:fill-slate-900" />
                  <text x={x} y={y - 4} textAnchor="middle" className="fill-slate-800 text-[11px] font-medium dark:fill-slate-100">{w.workerId.length > 12 ? `${w.workerId.slice(0, 11)}…` : w.workerId}</text>
                  <text x={x} y={y + 10} textAnchor="middle" className="fill-slate-500 text-[10px]">{w.connected ? `${busy}/${w.slots ?? '?'} slots` : w.status.toLowerCase()}</text>
                  <title>{`${w.workerId} (${w.status.toLowerCase()})\n${w.cpuCores ?? '?'} cores, heap ${formatBytes(w.maxHeapBytes)}\n${busy} attempts running, ${w.completedTasks} completed, ${w.failedTasks} failed`}</title>
                </g>
              );
            })}
            <circle cx={c} cy={c} r={52} className="fill-blue-700 dark:fill-blue-600" />
            <text x={c} y={c - 4} textAnchor="middle" className="fill-white text-[12px] font-semibold">Coordinator</text>
            <text x={c} y={c + 12} textAnchor="middle" className="fill-blue-100 text-[10px]">
              {status.data ? `${status.data.workers.busySlots}/${status.data.workers.totalSlots} slots busy` : ''}
            </text>
          </svg>
        )}
        {status.data && (
          <p className="mt-3 text-center text-xs text-slate-500">
            Worker port {status.data.coordinator.advertisedHost}:{status.data.coordinator.workerPort}{status.data.coordinator.tls ? ' (TLS)' : ''} · default policy {status.data.coordinator.schedulingPolicy.toLowerCase().replace(/_/g, ' ')}
          </p>
        )}
      </Card>
      <div className="space-y-3 lg:col-span-2" aria-label="Workers">
        {list.map((w) => <WorkerLoad key={w.workerId} worker={w} tick={tick} />)}
      </div>
      </div>
    </>
  );
}

/** One worker beside the diagram: how busy it is now, what it has, and what it has done. */
function WorkerLoad({ worker: w, tick }: { worker: Worker; tick: number }) {
  const events = useApi<EventView[]>(`/api/v1/workers/${encodeURIComponent(w.workerId)}/events?limit=50`);
  const reloadEvents = events.reload;
  useEffect(() => { if (tick > 0) reloadEvents(); }, [tick, reloadEvents]);
  const attempts = (events.data ?? []).filter((e) => OUTCOMES.has(e.type)).slice(0, RECENT_ATTEMPTS);
  const busy = w.connected ? (w.assignedTasks ?? 0) : 0;
  const slots = w.slots ?? 0;
  const share = slots > 0 ? Math.min(1, busy / slots) : 0;
  return (
    <Card>
      <div className="flex items-center justify-between gap-2">
        <Link className="font-medium text-blue-700 hover:underline dark:text-blue-400" to={`/workers?selected=${w.workerId}`}>{w.workerId}</Link>
        <StatusBadge status={w.status} />
      </div>
      <div className="mt-3">
        <div className="flex justify-between text-xs text-slate-500"><span>Slots in use</span><span className="tabular-nums">{busy} of {w.slots ?? '?'}</span></div>
        <div className="mt-1 h-2 rounded bg-slate-100 dark:bg-slate-800" role="meter" aria-label={`${w.workerId} slots in use`}
          aria-valuemin={0} aria-valuemax={slots} aria-valuenow={busy}>
          <div className="h-2 rounded bg-blue-600" style={{ width: `${share * 100}%` }} />
        </div>
      </div>
      <dl className="mt-3 grid grid-cols-2 gap-x-3 gap-y-1 text-xs">
        <dt className="text-slate-500">Cores</dt><dd className="tabular-nums">{w.cpuCores ?? '—'}</dd>
        <dt className="text-slate-500">Memory (heap)</dt><dd className="tabular-nums">{formatBytes(w.maxHeapBytes)}</dd>
        <dt className="text-slate-500">CPU load</dt><dd className="tabular-nums">{w.processCpuLoad == null || w.processCpuLoad < 0 ? '—' : `${(w.processCpuLoad * 100).toFixed(0)} %`}</dd>
        <dt className="text-slate-500">Done since connecting</dt><dd className="tabular-nums">{w.completedTasks} completed, {w.failedTasks} failed</dd>
        <dt className="text-slate-500">Last heartbeat</dt><dd>{formatAge(w.lastHeartbeatAt)}</dd>
      </dl>
      <h3 className="mt-3 text-xs font-semibold uppercase tracking-wide text-slate-500">Recent attempts</h3>
      {attempts.length === 0 ? <p className="mt-1 text-xs text-slate-500">{events.loading && !events.data ? 'Loading…' : 'None yet.'}</p> : (
        <ul className="mt-1 space-y-1 text-xs" aria-label={`Recent attempts of ${w.workerId}`}>
          {attempts.map((e) => (
            <li key={e.id ?? e.occurredAt + e.message} className="flex items-center gap-2">
              <Badge tone={e.type === 'ATTEMPT_SUCCEEDED' ? 'green' : 'red'}>{e.type.replace('ATTEMPT_', '').toLowerCase().replace(/_/g, ' ')}</Badge>
              {e.experimentId ? <Link className="min-w-0 flex-1 truncate font-mono text-blue-700 hover:underline dark:text-blue-400"
                to={`/experiments/${e.experimentId}`} title={e.message}>{shortenIds(e.message)}</Link>
                : <span className="min-w-0 flex-1 truncate font-mono" title={e.message}>{shortenIds(e.message)}</span>}
              <span className="shrink-0 text-slate-500">{formatAge(e.occurredAt)}</span>
            </li>
          ))}
        </ul>
      )}
    </Card>
  );
}

/** The events DistriCompute-Distributed publishes when an attempt ends (a failure's message gives the reason). */
const OUTCOMES = new Set(['ATTEMPT_SUCCEEDED', 'ATTEMPT_FAILED']);
const RECENT_ATTEMPTS = 5;
