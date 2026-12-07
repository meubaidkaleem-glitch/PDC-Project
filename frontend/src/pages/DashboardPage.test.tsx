import { act, screen, within } from '@testing-library/react';
import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest';
import dashboard from '../test/fixtures/dashboard.json';
import { fakeBackend, FakeEventSource } from '../test/server';
import { renderApp } from '../test/render';

beforeEach(() => {
  FakeEventSource.instances = [];
  vi.stubGlobal('EventSource', FakeEventSource);
});
afterEach(() => vi.unstubAllGlobals());

describe('DashboardPage', () => {
  it('shows the figures the backend reports and the state of the live stream', async () => {
    fakeBackend({ 'GET /api/v1/auth/session': { authenticated: true, id: 1, username: 'admin', role: 'ADMIN' }, 'GET /api/v1/dashboard': dashboard });
    renderApp('/');
    await screen.findByRole('heading', { name: 'Overview' });
    const stat = (label: string) => screen.getByText(label, { selector: 'p' }).parentElement!;
    expect(within(stat('Experiments')).getByText(String(dashboard.experiments.total))).toBeInTheDocument();
    expect(within(stat('Connected workers')).getByText(String(dashboard.workers.connected))).toBeInTheDocument();
    const recent = within(screen.getByRole('table'));
    for (const e of dashboard.recentExperiments) expect(recent.getByRole('link', { name: e.name })).toBeInTheDocument();
    // Activity: alike events in a row take one line, linked to their experiment by name, with short ids.
    expect(screen.getByText('attempt succeeded ×4')).toBeInTheDocument();
    expect(screen.getByText('attempt accepted ×3')).toBeInTheDocument();
    expect(screen.getByText('task status changed ×2')).toBeInTheDocument();
    const linked = screen.getAllByRole('link', { name: 'Distributed 768 x3' })
      .filter((a) => a.getAttribute('href') === '/experiments/d847ce57-7499-4b08-b357-49496ebb478c');
    expect(linked.length).toBeGreaterThan(1);
    expect(screen.getByText(/task d847ce57…-r3: AGGREGATING -> COMPLETED/)).toBeInTheDocument();
    expect(screen.getAllByText('connecting').length).toBeGreaterThan(0);

    act(() => FakeEventSource.instances[0].open());
    expect(screen.getAllByText('live').length).toBeGreaterThan(0);
  });

  it('reloads when the stream reports a finished experiment', async () => {
    const { requests } = fakeBackend({ 'GET /api/v1/auth/session': { authenticated: true, id: 1, username: 'admin', role: 'ADMIN' }, 'GET /api/v1/dashboard': dashboard });
    renderApp('/');
    await screen.findByRole('heading', { name: 'Overview' });
    const before = requests.filter((r) => r.path === '/api/v1/dashboard').length;
    act(() => FakeEventSource.instances[0].emit('EXPERIMENT_FINISHED', { type: 'EXPERIMENT_FINISHED' }));
    await vi.waitFor(() => expect(requests.filter((r) => r.path === '/api/v1/dashboard').length).toBe(before + 1));
  });

  it('shows the error and offers a retry when the backend fails', async () => {
    fakeBackend({
      'GET /api/v1/auth/session': { authenticated: true, id: 1, username: 'admin', role: 'ADMIN' },
      'GET /api/v1/dashboard': { status: 503, body: { code: 'UNAVAILABLE', detail: 'The database is not reachable' } },
    });
    renderApp('/');
    expect(await screen.findByText('The database is not reachable')).toBeInTheDocument();
    expect(screen.getByRole('button', { name: /retry/i })).toBeInTheDocument();
  });
});
