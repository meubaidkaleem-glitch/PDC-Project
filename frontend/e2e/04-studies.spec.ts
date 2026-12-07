import { readFileSync } from 'node:fs';
import { deflateSync } from 'node:zlib';
import { expect, test } from '@playwright/test';
import type { Page } from '@playwright/test';
import { apiCall, awaitExperiment, matrixTask, signIn } from './helpers';

interface Series { measuredExponent: number | null; verdict: string }
interface Study {
  id: string;
  complete: boolean;
  status: string;
  scaling: { fit: { points: { p: number; speedup: number }[] } | null } | null;
  complexity: { algorithms: { algorithm: string; time: Series; memory: Series | null }[] } | null;
}

/** The study shown on the current page, once all its experiments have finished. */
async function finishedStudy(page: Page): Promise<Study> {
  await expect(page.getByRole('button', { name: /Cancel the study/ })).toHaveCount(0, { timeout: 200_000 });
  const id = new URL(page.url()).pathname.split('/').pop()!;
  return apiCall<Study>(page, 'GET', `/api/v1/studies/${id}`);
}

test('a complexity study measures insertion sort growing faster than merge sort', async ({ page }) => {
  await signIn(page);
  await page.goto('/studies?kind=COMPLEXITY');
  await page.getByRole('checkbox', { name: /Merge sort/ }).check();
  await page.getByRole('checkbox', { name: /Insertion sort/ }).check();
  for (const name of ['Merge sort', 'Insertion sort']) {
    await page.getByLabel(new RegExp(`Sizes n for ${name}`)).fill('8000, 16000, 32000, 64000');
  }
  await page.getByLabel('Measured runs per experiment').fill('3');
  await page.getByRole('button', { name: /Start the complexity study/ }).click();

  await expect(page.getByRole('heading', { name: 'Complexity: Merge sort vs Insertion sort' })).toBeVisible();
  const study = await finishedStudy(page);
  expect(study.status).toBe('COMPLETED');
  const exponent = (id: string) => study.complexity!.algorithms.find((a) => a.algorithm === id)!.time.measuredExponent!;
  // What holds on any machine, as in the backend's integration test: on a busy one the runs may be too noisy for a
  // verdict, but insertion sort's time still grows faster than n log n (exponent 1.10 over these sizes) and faster
  // than merge sort's.
  expect(exponent('sort.insertion')).toBeGreaterThan(1.2);
  expect(exponent('sort.insertion')).toBeGreaterThan(exponent('sort.merge'));

  await expect(page.getByRole('heading', { name: 'Measured growth against the declared complexity' })).toBeVisible();
  await expect(page.getByRole('img', { name: /Time against the problem size on log-log axes/ })).toBeVisible();
  await expect(page.getByRole('heading', { name: 'Head to head' })).toBeVisible();
  await expect(page.getByText('Growth ranking')).toBeVisible();
  const group = page.getByRole('group', { name: 'Download the study report' });
  const [pdf] = await Promise.all([page.waitForEvent('download'), group.getByRole('link', { name: 'PDF' }).click()]);
  expect(readFileSync(await pdf.path()).subarray(0, 4).toString()).toBe('%PDF');
});

test('an experiment becomes a scaling study in one click and reports its speedup', async ({ page }) => {
  await signIn(page);
  const source = await apiCall<{ summary: { id: string } }>(page, 'POST', '/api/v1/experiments',
    { name: 'E2E scaling source', task: matrixTask(256, 'MULTITHREADED_CPU') });
  await awaitExperiment(page, source.summary.id);

  await page.goto(`/experiments/${source.summary.id}`);
  await page.getByRole('link', { name: 'Scaling study' }).click();
  await expect(page.getByLabel('Study name')).toHaveValue('Scaling of E2E scaling source');
  await expect(page.getByLabel('rowsA')).toHaveValue('256');
  await page.getByLabel('Numbers of threads').fill('1, 2');
  await page.getByLabel('Measured runs per experiment').fill('1');
  await page.getByRole('button', { name: /Start the scaling study/ }).click();

  await expect(page.getByRole('heading', { name: 'Scaling of E2E scaling source' })).toBeVisible();
  const study = await finishedStudy(page);
  expect(study.status).toBe('COMPLETED');
  expect(study.scaling!.fit!.points.map((p) => p.p)).toEqual([1, 2]);
  await expect(page.getByRole('img', { name: /Speedup against the number of threads: 1: .*×, 2: .*×/ })).toBeVisible();
  await expect(page.getByText('Best speedup').first()).toBeVisible();
});

/** A 48 × 32 RGB PNG: left half red, right half blue. */
function picture(): Buffer {
  const width = 48;
  const height = 32;
  const rows = Buffer.alloc(height * (1 + width * 3));
  for (let y = 0; y < height; y++) {
    const row = y * (1 + width * 3);
    for (let x = 0; x < width; x++) rows.set(x < width / 2 ? [220, 30, 30] : [30, 30, 220], row + 1 + x * 3);
  }
  const crcTable = Array.from({ length: 256 }, (_, n) => {
    let c = n;
    for (let k = 0; k < 8; k++) c = c & 1 ? 0xedb88320 ^ (c >>> 1) : c >>> 1;
    return c >>> 0;
  });
  const crc = (data: Buffer) => {
    let c = 0xffffffff;
    for (const byte of data) c = crcTable[(c ^ byte) & 0xff] ^ (c >>> 8);
    return (c ^ 0xffffffff) >>> 0;
  };
  const chunk = (type: string, data: Buffer) => {
    const body = Buffer.concat([Buffer.from(type, 'ascii'), data]);
    const out = Buffer.alloc(body.length + 8);
    out.writeUInt32BE(data.length, 0);
    body.copy(out, 4);
    out.writeUInt32BE(crc(body), body.length + 4);
    return out;
  };
  const header = Buffer.alloc(13);
  header.writeUInt32BE(width, 0);
  header.writeUInt32BE(height, 4);
  header.set([8, 2, 0, 0, 0], 8);
  return Buffer.concat([Buffer.from([0x89, 0x50, 0x4e, 0x47, 0x0d, 0x0a, 0x1a, 0x0a]), chunk('IHDR', header),
    chunk('IDAT', deflateSync(rows)), chunk('IEND', Buffer.alloc(0))]);
}

test('an uploaded picture is filtered on threads and the result is shown and stored as a PNG', async ({ page }) => {
  await signIn(page);
  await page.goto('/tasks/new');
  await page.getByRole('button', { name: /Image and signal processing/ }).click();
  await page.getByRole('button', { name: /Image filter/ }).click();
  await page.getByLabel(/Use my data/).check();
  await page.getByLabel('Upload a picture').setInputFiles({ name: 'halves.png', mimeType: 'image/png', buffer: picture() });
  await expect(page.getByText(/PNG picture, 48 × 32 pixels/)).toBeVisible();
  await expect(page.getByLabel('width')).toHaveValue('48');
  await page.getByLabel('filter').selectOption('INVERT');
  await page.getByLabel('Execution mode').selectOption('MULTITHREADED_CPU');
  await page.getByLabel('Experiment name').fill('E2E inverted picture');
  await page.getByRole('button', { name: 'Run with Parallel CPU (threads)' }).click();

  await expect(page.getByRole('heading', { name: 'E2E inverted picture' })).toBeVisible();
  await expect(page.getByText('completed', { exact: true }).first()).toBeVisible({ timeout: 120_000 });
  await page.getByRole('tab', { name: /Results/ }).click();
  const image = page.getByRole('img', { name: 'Result image of run 1, 48 × 32 pixels' });
  await expect(image).toBeVisible();
  // The browser decoded the stored PNG at its real size.
  expect(await image.evaluate((img: HTMLImageElement) => [img.naturalWidth, img.naturalHeight])).toEqual([48, 32]);
  const png = await page.request.get((await image.getAttribute('src'))!);
  expect(png.headers()['content-type']).toBe('image/png');
});
