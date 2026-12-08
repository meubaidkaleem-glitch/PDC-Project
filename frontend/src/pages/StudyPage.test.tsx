import { screen, within } from '@testing-library/react';
import userEvent from '@testing-library/user-event';
import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest';
import complexity from '../test/fixtures/study-complexity.json';
import queued from '../test/fixtures/study-scaling-queued.json';
import scaling from '../test/fixtures/study-scaling.json';
import strategy from '../test/fixtures/study-strategy.json';
import { modeLabel } from '../lib/labels';
import { fakeBackend } from '../test/server';
import { renderApp } from '../test/render';

const session = { authenticated: true, id: 1, username: 'admin', role: 'ADMIN' };

beforeEach(() => {
  document.cookie = 'XSRF-TOKEN=test-token';
});
afterEach(() => vi.unstubAllGlobals());

function backend(routes: Record<string, unknown>) {
  return fakeBackend({ 'GET /api/v1/auth/session': session, ...routes } as Parameters<typeof fakeBackend>[0]);
}

describe('StudyPage', () => {
  it('shows a scaling study: findings, speedup, efficiency, Amdahl and the levels', async () => {
    backend({ [`GET /api/v1/studies/${scaling.id}`]: scaling });
    renderApp(`/studies/${scaling.id}`);
    expect(await screen.findByRole('heading', { name: scaling.name })).toBeInTheDocument();
    expect(screen.getByRole('progressbar', { name: 'Experiments finished' })).toHaveAttribute('aria-valuenow', '4');
    expect(screen.queryByText(/Provisional/)).not.toBeInTheDocument();
    expect(screen.queryByRole('button', { name: /Cancel the study/ })).not.toBeInTheDocument();

    // The backend's findings, in its order.
    const findings = within(screen.getByRole('heading', { name: 'Findings' }).closest('section')!).getAllByRole('listitem');
    expect(findings.map((f) => f.querySelector('p.font-medium')!.textContent)).toEqual(scaling.findings.map((f) => f.title));

    const stat = (label: string) => screen.getByText(label, { selector: 'p.uppercase' }).parentElement!;
    expect(stat('Best speedup')).toHaveTextContent('3.44×with 4 threads');
    expect(stat('Efficient up to')).toHaveTextContent('4 threads');
    expect(stat('Serial fraction (Amdahl)')).toHaveTextContent('10.5%speedup bound 9.5×');
    expect(screen.getByRole('img', { name: /Speedup against the number of threads: 1: 0\.83×, 2: 1\.64×, 4: 3\.44×/ })).toBeInTheDocument();

    const levels = within(screen.getByRole('heading', { name: 'Levels' }).closest('section')!).getAllByRole('row').slice(1);
    expect(levels.map((r) => within(r).getAllByRole('cell').map((c) => c.textContent))).toEqual([
      ['1', '145 ms', '0.83×', '83%', '—', '1.00×'],
      ['2', '73 ms', '1.64×', '82%', '0.218', '1.81×'],
      ['4', '35 ms', '3.44×', '86%', '0.055', '3.04×'],
    ]);

    const report = screen.getByRole('group', { name: 'Download the study report' });
    expect(within(report).getAllByRole('link').map((l) => l.getAttribute('href'))).toEqual(['pdf', 'csv', 'json']
      .map((f) => `/api/v1/studies/${scaling.id}/report?format=${f}`));
    expect(screen.getByRole('link', { name: 'Its batch' })).toHaveAttribute('href', `/batches/${scaling.batchId}`);
  });

  it('shows a complexity study: verdicts against the declared classes, growth charts and the head-to-head', async () => {
    backend({ [`GET /api/v1/studies/${complexity.id}`]: complexity });
    renderApp(`/studies/${complexity.id}`);
    const table = within((await screen.findByRole('heading', { name: 'Measured growth against the declared complexity' })).closest('section')!);
    const rows = table.getAllByRole('row').slice(1).map((r) => within(r).getAllByRole('cell').map((c) => c.textContent));
    expect(rows.map((r) => [r[1], r[2], r[6]])).toEqual([
      ['time', 'O(n log n)', 'consistent'], ['memory', 'O(n)', 'consistent'],
      ['time', 'O(n²)', 'consistent'], ['memory', 'O(n)', 'consistent'],
    ]);
    expect(rows[0][0]).toBe('Merge sort sort.merge');
    expect(rows[2][3]).toBe('2.17');

    expect(screen.getByRole('img', { name: 'Time against the problem size on log-log axes for Merge sort, Insertion sort' })).toBeInTheDocument();
    expect(screen.getByRole('img', { name: /Allocated memory against the problem size/ })).toBeInTheDocument();

    const h2h = within(screen.getByRole('heading', { name: 'Head to head' }).closest('section')!).getAllByRole('row').slice(1);
    expect(h2h).toHaveLength(complexity.complexity.comparison.length);
    expect(within(h2h[h2h.length - 1]).getAllByRole('cell')[0]).toHaveTextContent('64,000');
    expect(within(h2h[h2h.length - 1]).getAllByRole('cell')[3]).toHaveTextContent('Merge sort');

    // Every experiment links to its own page.
    const experiments = within(screen.getByRole('heading', { name: 'Experiments' }).closest('section')!);
    expect(experiments.getAllByRole('link', { name: 'Open' })).toHaveLength(complexity.points.length);
  });

  it('marks a running study as provisional, refreshes it and can cancel it', async () => {
    const { requests } = backend({
      [`GET /api/v1/studies/${queued.id}`]: queued,
      [`POST /api/v1/studies/${queued.id}/cancel`]: { ...queued, status: 'CANCELLED', complete: true },
    });
    renderApp(`/studies/${queued.id}`);
    expect(await screen.findByText(/Provisional: the analysis covers the experiments finished so far/)).toBeInTheDocument();
    expect(screen.getByText('Waiting for the baseline and a level')).toBeInTheDocument();
    const loads = () => requests.filter((r) => r.method === 'GET' && r.path === `/api/v1/studies/${queued.id}`).length;
    await vi.waitFor(() => expect(loads()).toBeGreaterThan(1), { timeout: 3500 });

    await userEvent.click(screen.getByRole('button', { name: /Cancel the study/ }));
    await vi.waitFor(() => expect(requests.some((r) => r.method === 'POST' && r.path === `/api/v1/studies/${queued.id}/cancel`)).toBe(true));
  });

  it('reports a study that does not exist or belongs to someone else', async () => {
    backend({ 'GET /api/v1/studies/missing': { status: 404, body: { code: 'NOT_FOUND', detail: 'Study not found' } } });
    renderApp('/studies/missing');
    expect(await screen.findByText('Study not found')).toBeInTheDocument();
  });

  it('shows a strategy comparison: every algorithm in every mode, the fastest and the ranking', async () => {
    backend({ [`GET /api/v1/studies/${strategy.id}`]: strategy });
    renderApp(`/studies/${strategy.id}`);
    expect(await screen.findByRole('heading', { name: strategy.name })).toBeInTheDocument();
    expect(screen.getByText('strategy comparison')).toBeInTheDocument();
    const stat = (label: string) => screen.getByText(label, { selector: 'p.uppercase' }).parentElement!;
    expect(stat('Wins most often')).toHaveTextContent('GPUfastest for 2 of 2');
    expect(stat('Best mean speedup')).toHaveTextContent('50.00×');
    expect(screen.getByRole('img', { name: /Speedup over sequential: Matrix multiplication \(cache-blocked\): parallel CPU 6\.00×, GPU 25\.00×/ })).toBeInTheDocument();

    const table = within(screen.getByRole('heading', { name: 'Algorithms × strategies' }).closest('section')!);
    const rows = table.getAllByRole('row').slice(1).map((r) => within(r).getAllByRole('cell').map((c) => c.textContent));
    expect(rows[0][2]).toContain('(6.00×)');
    expect(rows[0][2]).toContain('75% efficiency on 8 threads');
    expect(rows[0][3]).toContain('(25.00×)');
    expect(rows[0][3]).toContain('25% host↔GPU copying');
    expect(rows.map((r) => r[r.length - 1])).toEqual(['GPU', 'GPU']);

    const ranking = within(screen.getByRole('heading', { name: 'Ranking of the strategies' }).closest('section')!);
    expect(ranking.getAllByRole('row').slice(1).map((r) => within(r).getAllByRole('cell')[0].textContent))
      .toEqual(['GPU', 'parallel CPU', 'sequential CPU']);
    expect(ranking.getByText(/Not run on this server: .*no connected worker can run it/)).toBeInTheDocument();
  });

  it('names a requested mode that ran for no algorithm, and leaves it out of the ranking', async () => {
    const unrun = { ...strategy, strategy: { ...strategy.strategy, modes: [...strategy.strategy.modes, 'DISTRIBUTED_CPU'] } };
    backend({ [`GET /api/v1/studies/${strategy.id}`]: unrun });
    renderApp(`/studies/${strategy.id}`);
    expect(await screen.findByRole('heading', { name: strategy.name })).toBeInTheDocument();
    const table = within(screen.getByRole('heading', { name: 'Algorithms × strategies' }).closest('section')!);
    expect(table.getByRole('columnheader', { name: modeLabel('DISTRIBUTED_CPU') })).toBeInTheDocument();
    expect(screen.queryByText('DISTRIBUTED_CPU')).not.toBeInTheDocument();
    const ranking = within(screen.getByRole('heading', { name: 'Ranking of the strategies' }).closest('section')!);
    expect(ranking.getAllByRole('row').slice(1)).toHaveLength(3);
  });
});
