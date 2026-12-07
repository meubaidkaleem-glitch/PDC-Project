import { screen, within } from '@testing-library/react';
import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest';
import workers from '../test/fixtures/workers.json';
import { fakeBackend, FakeEventSource } from '../test/server';
import { renderApp } from '../test/render';

const status = {
  coordinator: { id: 'app', workerPort: 7680, advertisedHost: 'localhost', tls: false, schedulingPolicy: 'LEAST_LOADED' },
  workers: { totalSlots: 4, busySlots: 1 },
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
    });
    renderApp('/topology');
    await screen.findByRole('img', { name: 'Coordinator with 2 workers' });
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
