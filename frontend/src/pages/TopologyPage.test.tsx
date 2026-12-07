import { screen, within } from '@testing-library/react';
import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest';
import workers from '../test/fixtures/workers.json';
import { fakeBackend, FakeEventSource } from '../test/server';
import { renderApp } from '../test/render';

const status = {
  coordinator: { id: 'app', workerPort: 7680, advertisedHost: 'localhost', tls: false, schedulingPolicy: 'LEAST_LOADED' },
  workers: { totalSlots: 4, busySlots: 1 },
};

const attempt = {
  id: 1, experimentId: 'd847ce57-7499-4b08-b357-49496ebb478c', runId: 1, taskRef: null, workerId: 'lab-a',
  source: 'RUNTIME', type: 'ATTEMPT_SUCCEEDED', severity: 'INFO',
  message: 'd847ce57-7499-4b08-b357-49496ebb478c-r1/p0/a1 SUCCEEDED', details: {}, simulated: false,
  occurredAt: new Date().toISOString(),
};

beforeEach(() => {
  vi.stubGlobal('EventSource', FakeEventSource);
});
afterEach(() => vi.unstubAllGlobals());

describe('TopologyPage', () => {
  it('shows each worker beside the diagram with its load, cores and work done', async () => {
    const busy = [{ ...workers[0], assignedTasks: 1, processCpuLoad: 0.42 }, workers[1]];
    fakeBackend({
      'GET /api/v1/auth/session': { authenticated: true, id: 1, username: 'admin', role: 'ADMIN' },
      'GET /api/v1/workers': busy,
      'GET /api/v1/system/status': status,
      'GET /api/v1/workers/lab-a/events?limit=50': [
        { ...attempt, id: 3, type: 'ATTEMPT_FAILED', message: 'd847ce57-7499-4b08-b357-49496ebb478c-r1/p2/a1 FAILED: connection lost' },
        { ...attempt, id: 2, type: 'ATTEMPT_ACCEPTED', message: 'accepted' },
        { ...attempt, id: 1 },
      ],
      'GET /api/v1/workers/lab-b/events?limit=50': [],
    });
    renderApp('/topology');
    await screen.findByRole('img', { name: 'Coordinator with 2 workers' });
    // Only the attempts' outcomes are listed, newest first, linked to their experiment, with short ids.
    const recent = await screen.findByRole('list', { name: 'Recent attempts of lab-a' });
    const items = within(recent).getAllByRole('listitem');
    expect(items.map((i) => i.textContent)).toEqual([expect.stringMatching(/^failed.*d847ce57…-r1\/p2\/a1 FAILED: connection lost/),
      expect.stringMatching(/^succeeded.*d847ce57…-r1\/p0\/a1 SUCCEEDED/)]);
    expect(within(items[0]).getByRole('link')).toHaveAttribute('href', '/experiments/d847ce57-7499-4b08-b357-49496ebb478c');
    expect(within(screen.getByLabelText('Workers')).getByText('None yet.')).toBeInTheDocument();
    const panel = within(screen.getByLabelText('Workers'));
    expect(panel.getByRole('link', { name: 'lab-a' })).toHaveAttribute('href', '/workers?selected=lab-a');
    const meter = panel.getByRole('meter', { name: 'lab-a slots in use' });
    expect(meter).toHaveAttribute('aria-valuenow', '1');
    expect(meter).toHaveAttribute('aria-valuemax', '2');
    expect(panel.getByText('1 of 2')).toBeInTheDocument();
    expect(panel.getByText('42 %')).toBeInTheDocument();
    expect(panel.getAllByText('12 completed, 0 failed')).toHaveLength(2);
    expect(screen.getByText(/localhost:7680/)).toBeInTheDocument();
  });

  it('says when only the coordinator is running', async () => {
    fakeBackend({
      'GET /api/v1/auth/session': { authenticated: true, id: 1, username: 'admin', role: 'ADMIN' },
      'GET /api/v1/workers': [],
      'GET /api/v1/system/status': { ...status, workers: { totalSlots: 0, busySlots: 0 } },
    });
    renderApp('/topology');
    expect(await screen.findByText('Only the coordinator is running')).toBeInTheDocument();
  });
});
