import { screen, within } from '@testing-library/react';
import userEvent from '@testing-library/user-event';
import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest';
import type { CreateStudy, TaskDraft } from '../api/types';
import algorithms from '../test/fixtures/algorithms.json';
import experiment from '../test/fixtures/experiment.json';
import studies from '../test/fixtures/studies.json';
import complexity from '../test/fixtures/study-complexity.json';
import scaling from '../test/fixtures/study-scaling.json';
import strategy from '../test/fixtures/study-strategy.json';
import { fakeBackend } from '../test/server';
import type { Route } from '../test/server';
import { renderApp } from '../test/render';

const session = { authenticated: true, id: 2, username: 'alice', role: 'USER' };
const task: TaskDraft = { algorithm: 'matrix.multiply', parameters: { rowsA: 768, colsA: 768, colsB: 768 }, inputs: {},
  execution: { mode: 'DISTRIBUTED_CPU', repetitions: 3 } };

beforeEach(() => {
  document.cookie = 'XSRF-TOKEN=test-token';
  localStorage.clear();
});
afterEach(() => vi.unstubAllGlobals());

function backend(routes: Record<string, Route> = {}) {
  return fakeBackend({
    'GET /api/v1/auth/session': session,
    'GET /api/v1/algorithms': algorithms,
    'GET /api/v1/studies': studies,
    [`GET /api/v1/studies/${scaling.id}`]: scaling,
    [`GET /api/v1/studies/${complexity.id}`]: complexity,
    [`GET /api/v1/studies/${strategy.id}`]: strategy,
    [`GET /api/v1/experiments/${experiment.summary.id}`]: experiment,
    [`GET /api/v1/experiments/${experiment.summary.id}/task`]: task,
    ...routes,
  });
}

const posted = (requests: { method: string; path: string; body: unknown }[]) =>
  requests.find((r) => r.method === 'POST' && r.path === '/api/v1/studies')!.body as CreateStudy;

describe('StudiesPage', () => {
  it('lists the studies with their kind, algorithms and status', async () => {
    backend();
    renderApp('/studies');
    const link = await screen.findByRole('link', { name: scaling.name });
    expect(link).toHaveAttribute('href', `/studies/${scaling.id}`);
    const rows = within(screen.getByRole('heading', { name: 'Your studies' }).closest('section')!).getAllByRole('row').slice(1);
    expect(rows.map((r) => within(r).getAllByRole('cell').slice(1, 4).map((c) => c.textContent))).toEqual([
      ['scaling', 'matrix.multiply', '4'], ['complexity', 'sort.merge, sort.insertion', '10']]);
  });

  it('compares algorithms in a complexity study at the sizes Core suggests or the user types', async () => {
    const { requests } = backend({ 'POST /api/v1/studies': { status: 202, body: complexity } });
    renderApp('/studies?algorithms=sort.merge');
    expect(await screen.findByRole('tab', { name: /Complexity/, selected: true })).toBeInTheDocument();
    // Only algorithms with a declared complexity are offered, with it.
    expect(await screen.findByRole('checkbox', { name: /Merge sort.*time O\(n log n\) · space O\(n\)/ })).toBeChecked();
    expect(screen.getByLabelText(/Sizes n for Merge sort/)).toHaveValue('125000, 250000, 500000, 1000000, 2000000, 4000000');

    await userEvent.click(screen.getByRole('checkbox', { name: /Insertion sort/ }));
    const sizes = screen.getByLabelText(/Sizes n for Insertion sort/);
    await userEvent.clear(sizes);
    await userEvent.type(sizes, '4000, 8000');
    expect(screen.getByText('Give at least three different sizes')).toBeInTheDocument();
    expect(screen.getByRole('button', { name: /Start the complexity study/ })).toBeDisabled();
    await userEvent.type(sizes, ', 16000');
    expect(screen.getByText(/9 experiments, largest sizes first/)).toBeInTheDocument();

    await userEvent.click(screen.getByRole('button', { name: /Start the complexity study/ }));
    expect(await screen.findByRole('heading', { name: complexity.name })).toBeInTheDocument();
    expect(posted(requests)).toEqual({
      name: 'Complexity: Merge sort vs Insertion sort', kind: 'COMPLEXITY', algorithms: ['sort.merge', 'sort.insertion'],
      sizes: { 'sort.merge': [125000, 250000, 500000, 1000000, 2000000, 4000000], 'sort.insertion': [4000, 8000, 16000] },
      repetitions: 3,
    });
  });

  it('starts a scaling study from an experiment with its parameters and the chosen levels', async () => {
    const { requests } = backend({ 'POST /api/v1/studies': { status: 202, body: scaling } });
    renderApp(`/studies?kind=SCALING&from=${experiment.summary.id}`);
    expect(await screen.findByDisplayValue('Scaling of Distributed 768 x3')).toBeInTheDocument();
    expect(screen.getByLabelText('Algorithm')).toHaveValue('matrix.multiply');
    expect(screen.getByLabelText('rowsA')).toHaveValue('768');
    expect(screen.getByLabelText('Connected workers')).toBeChecked();

    await userEvent.click(screen.getByLabelText('Threads on this computer'));
    await userEvent.type(screen.getByLabelText('Numbers of threads'), '1, 2, 4');
    expect(screen.getByText(/4 experiments, each with one warm-up and 3 measured runs/)).toBeInTheDocument();
    await userEvent.click(screen.getByRole('button', { name: /Start the scaling study/ }));
    expect(await screen.findByRole('heading', { name: scaling.name })).toBeInTheDocument();
    expect(posted(requests)).toEqual({
      name: 'Scaling of Distributed 768 x3', kind: 'SCALING',
      task: { algorithm: 'matrix.multiply', parameters: { rowsA: 768, colsA: 768, colsB: 768 }, inputs: {}, execution: { mode: 'MULTITHREADED_CPU' } },
      levels: [1, 2, 4], includeSequential: true, repetitions: 3,
    });
  });

  it('offers only parallel algorithms for scaling and shows what the backend rejects', async () => {
    backend({ 'POST /api/v1/studies': { status: 400, body: { code: 'VALIDATION_FAILED', detail: 'A speedup needs at least two measurements: add a level or the sequential baseline',
      violations: [{ field: 'levels', code: 'TOO_FEW', message: 'A speedup needs at least two measurements: add a level or the sequential baseline' }] } } });
    renderApp('/studies');
    const select = await screen.findByLabelText('Algorithm');
    const options = within(select).getAllByRole('option').map((o) => o.getAttribute('value'));
    expect(options).toContain('sort.merge');
    expect(options).not.toContain('sort.insertion');

    await userEvent.selectOptions(select, 'primes.count');
    await userEvent.type(screen.getByLabelText('Numbers of threads'), '2, x');
    expect(screen.getByText('Enter whole numbers of at least 1, separated by commas')).toBeInTheDocument();
    await userEvent.clear(screen.getByLabelText('Numbers of threads'));
    await userEvent.type(screen.getByLabelText('Numbers of threads'), '4');
    await userEvent.click(screen.getByLabelText(/Also run it sequentially/));
    await userEvent.click(screen.getByRole('button', { name: /Start the scaling study/ }));
    expect(await screen.findAllByText('A speedup needs at least two measurements: add a level or the sequential baseline')).not.toHaveLength(0);
  });

  it('compares algorithms sequentially, in parallel and on the GPU, and says when there is no GPU', async () => {
    const { requests } = backend({ 'POST /api/v1/studies': { status: 202, body: strategy } });
    renderApp('/studies?kind=STRATEGY');
    expect(await screen.findByRole('tab', { name: /Strategies/, selected: true })).toBeInTheDocument();
    // The fixture's server has no GPU: the mode is offered, marked unavailable, and the form says what happens.
    expect(await screen.findByRole('checkbox', { name: /GPU \(CUDA\)/ })).toBeChecked();
    expect(screen.getByRole('checkbox', { name: /GPU \(CUDA\)/ }).parentElement).toHaveTextContent('not available here');
    expect(screen.queryByRole('button', { name: /Start the comparison/ })).not.toBeInTheDocument();

    await userEvent.click(screen.getByRole('checkbox', { name: /matrix\.multiply/ }));
    await userEvent.click(screen.getByRole('checkbox', { name: /numeric\.monte-carlo/ }));
    expect(screen.getByText(/No GPU is available on this server/)).toBeInTheDocument();
    await userEvent.click(screen.getByRole('button', { name: /Start the comparison/ }));
    expect(await screen.findByRole('heading', { name: strategy.name })).toBeInTheDocument();
    expect(posted(requests)).toMatchObject({
      kind: 'STRATEGY', algorithms: ['matrix.multiply', 'numeric.monte-carlo'],
      modes: ['MULTITHREADED_CPU', 'DISTRIBUTED_CPU', 'GPU'], repetitions: 3,
    });
    expect(Object.keys(posted(requests).parameters!)).toEqual(['matrix.multiply', 'numeric.monte-carlo']);
  });
});
