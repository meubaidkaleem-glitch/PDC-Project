import { screen, within } from '@testing-library/react';
import userEvent from '@testing-library/user-event';
import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest';
import type { ProgramCheck, ProgramExample, ProgramRun } from '../api/types';
import { fakeBackend, FakeEventSource } from '../test/server';
import { renderApp } from '../test/render';

const session = { authenticated: true, id: 2, username: 'alice', role: 'USER' };
const example: ProgramExample = { id: 'primes-main', title: 'Count primes', kind: 'MAIN', description: 'An example',
  source: 'public class CountPrimes { public static void main(String[] a) { System.out.println("Primes: 9592"); } }',
  stdin: '', arguments: '100000' };
const status = { enabled: true, compiler: 'javac', pinning: true, processors: 8, workersRunningPrograms: 2 };

beforeEach(() => {
  vi.stubGlobal('EventSource', FakeEventSource);
  document.cookie = 'XSRF-TOKEN=test-token';
});
afterEach(() => vi.unstubAllGlobals());

function backend(routes: Record<string, unknown>) {
  return fakeBackend({
    'GET /api/v1/auth/session': session,
    'GET /api/v1/programs/examples': [example],
    'GET /api/v1/programs': [],
    ...routes,
  } as Parameters<typeof fakeBackend>[0]);
}

describe('Your programs', () => {
  it('says when an administrator has not enabled it', async () => {
    backend({ 'GET /api/v1/programs/status': { ...status, enabled: false } });
    renderApp('/tasks/new?tab=programs');
    expect(await screen.findByText(/Running your own programs is switched off/)).toBeInTheDocument();
    expect(screen.getByRole('tab', { name: 'Your programs', selected: true })).toBeInTheDocument();
  });

  it('runs a program and shows its output, then checks it', async () => {
    const run: ProgramRun = { ok: true, messages: [], exitCode: 0, timedOut: false, stdout: 'Primes: 9592\n', stderr: '',
      programMs: 12.5, wallMs: 300, error: null };
    const check: ProgramCheck = { ok: false, kind: null, entryClass: 'CountPrimes', compiler: 'javac',
      messages: [{ kind: 'FORBIDDEN', line: 0, column: 0, message: 'CountPrimes uses java.io.File, which programs may not use' }],
      variants: [], size: null, error: null };
    const { requests } = backend({ 'GET /api/v1/programs/status': status, 'POST /api/v1/programs/run': run,
      'POST /api/v1/programs/check': check });
    renderApp('/tasks/new?tab=programs');
    // The first example is loaded into the editor.
    expect(await screen.findByDisplayValue(example.source)).toHaveAttribute('id', 'program-source');
    expect(screen.getByLabelText('Arguments')).toHaveValue('100000');

    await userEvent.click(screen.getByRole('button', { name: /^Run$/ }));
    expect(await screen.findByLabelText('Standard output')).toHaveTextContent('Primes: 9592');
    expect(screen.getByText('exit code 0')).toBeInTheDocument();
    expect(requests.find((r) => r.path === '/api/v1/programs/run')!.body).toEqual({ source: example.source, stdin: '', arguments: '100000' });

    await userEvent.click(screen.getByRole('button', { name: /^Check$/ }));
    const card = within((await screen.findByRole('heading', { name: 'Check' })).closest('section')!);
    expect(card.getByText('not allowed')).toBeInTheDocument();
    expect(card.getByText(/java\.io\.File/)).toBeInTheDocument();
  });

  it('offers serial, parallel, distributed and JVM settings, and explains GPU', async () => {
    backend({ 'GET /api/v1/programs/status': status });
    renderApp('/tasks/new?tab=programs');
    expect(await screen.findByRole('checkbox', { name: /Serial/ })).toBeChecked();
    expect(screen.getByRole('checkbox', { name: /Parallel/ })).toBeChecked();
    expect(screen.getByRole('checkbox', { name: /Distributed/ })).toBeChecked();
    expect(screen.getByRole('checkbox', { name: /JVM settings/ })).toBeChecked();
    expect(screen.getByText(/GPU: not available for Java programs/)).toBeInTheDocument();
  });
});
