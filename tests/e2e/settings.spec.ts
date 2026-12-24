import { readFileSync } from 'node:fs';
import { expect, test } from '@playwright/test';
import { clearProgress, seedProgress } from './helpers.ts';

const backup = {
  version: 1,
  items: {
    'java-collections': {
      kind: 'lesson',
      firstDoneOn: '2026-01-01',
      lastReviewedOn: '2026-01-01',
      stage: 0,
      dueOn: '2026-01-02',
      reviews: 0,
      struggles: 0,
    },
  },
  quizzes: {},
  settings: { route: 'fast-path' },
  updatedAt: '2026-01-01T10:00:00.000Z',
};

test('exports progress as a JSON file', async ({ page }) => {
  await seedProgress(page, backup);
  await page.goto('settings/');
  await expect(page.getByText('This browser holds 1 finished lesson,')).toBeVisible();
  const download = page.waitForEvent('download');
  await page.getByRole('button', { name: 'Export progress as JSON' }).click();
  const file = await download;
  expect(file.suggestedFilename()).toMatch(/^java-ai-commerce-path-progress-\d{4}-\d{2}-\d{2}\.json$/);
  const saved = JSON.parse(readFileSync(await file.path(), 'utf8')) as typeof backup;
  expect(saved.items['java-collections']?.dueOn).toBe('2026-01-02');
  expect(saved.settings.route).toBe('fast-path');
});

test('imports a valid backup and rejects a broken one', async ({ page }) => {
  await clearProgress(page);
  await page.goto('settings/');
  // The file input is in the server-rendered HTML, but its change handler is attached only once the
  // island hydrates. The Import button is disabled until then, so wait for it as a user would.
  await expect(page.getByRole('button', { name: 'Import a backup…' })).toBeEnabled();
  const input = page.getByTestId('import-input');

  await input.setInputFiles({ name: 'broken.json', mimeType: 'application/json', buffer: Buffer.from('{oops') });
  await expect(page.getByText('That file is not valid JSON')).toBeVisible();

  const wrong = { ...backup, version: 7 };
  await input.setInputFiles({ name: 'wrong.json', mimeType: 'application/json', buffer: Buffer.from(JSON.stringify(wrong)) });
  await expect(page.getByText('not a valid progress backup')).toBeVisible();
  await expect(page.getByText('Unsupported progress version: 7')).toBeVisible();

  await input.setInputFiles({ name: 'good.json', mimeType: 'application/json', buffer: Buffer.from(JSON.stringify(backup)) });
  await expect(page.getByText('Imported 1 lessons, 0 problems and 0 quiz results')).toBeVisible();
  await expect(page.getByRole('radio', { name: /Interview fast path/ })).toBeChecked();

  const stored = await page.evaluate(() => localStorage.getItem('jacp-progress-v1'));
  expect(JSON.parse(stored ?? '{}').items['java-collections'].firstDoneOn).toBe('2026-01-01');
});

test('reset needs confirmation, then clears progress', async ({ page }) => {
  await seedProgress(page, backup);
  await page.goto('settings/');
  await page.getByRole('button', { name: 'Reset all progress…' }).click();
  await page.getByRole('button', { name: 'Cancel' }).click();
  await expect(page.getByText('This browser holds 1 finished lesson,')).toBeVisible();
  await page.getByRole('button', { name: 'Reset all progress…' }).click();
  await page.getByRole('button', { name: 'Yes, delete my progress' }).click();
  await expect(page.getByText('This browser holds 0 finished lessons')).toBeVisible();
  expect(await page.evaluate(() => localStorage.getItem('jacp-progress-v1'))).not.toContain('java-collections');
});

test('the site still works when storage is blocked', async ({ page }) => {
  await page.addInitScript(() => {
    Object.defineProperty(window, 'localStorage', {
      get() {
        throw new DOMException('Blocked', 'SecurityError');
      },
    });
  });
  await page.goto('./');
  await expect(page.getByTestId('next-main')).toBeVisible();
  await expect(page.getByRole('alert')).toContainText('blocking local storage');
});

test('keyboard users can skip to the content and see focus', async ({ page }, testInfo) => {
  test.skip(testInfo.project.name !== 'desktop', 'one viewport is enough');
  await page.goto('roadmap/');
  await page.keyboard.press('Tab');
  const skip = page.getByRole('link', { name: /skip to content/i });
  await expect(skip).toBeFocused();
  const outline = await skip.evaluate((el) => getComputedStyle(el).outlineStyle);
  expect(outline).not.toBe('none');
});
