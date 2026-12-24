import { expect, test } from '@playwright/test';
import { lessons, phases } from '../../src/data/curriculum.ts';
import { BASE } from '../../src/data/site.ts';
import { allPages, clearProgress } from './helpers.ts';

test.beforeEach(async ({ page }) => {
  await clearProgress(page);
});

test('home page says what to study today', async ({ page }) => {
  await page.goto('./');
  await expect(page.getByRole('heading', { level: 1, name: 'Today' })).toBeVisible();
  await expect(page.getByTestId('next-main')).toBeVisible();
  await expect(page.getByTestId('next-dsa')).toBeVisible();
  await expect(page.getByTestId('today-due')).toContainText('Nothing is due today');
  await expect(page.getByText('Progress is saved only in this browser')).toBeVisible();
});

test('roadmap shows every phase with both tracks', async ({ page }) => {
  await page.goto('roadmap/');
  for (const phase of phases) {
    await expect(page.getByRole('heading', { level: 2, name: new RegExp(phase.title) })).toBeVisible();
  }
  const planned = lessons.filter((l) => l.status === 'planned').length;
  await expect(page.locator('.status-label--planned')).toHaveCount(planned);
  for (const lesson of lessons) {
    await expect(page.locator('.roadmap-lesson__title', { hasText: lesson.title }).first()).toBeVisible();
  }
});

test('DSA page lists all eighteen patterns', async ({ page }) => {
  await page.goto('dsa/');
  await expect(page.locator('.dsa-card')).toHaveCount(18);
});

test('fast path lists six weeks', async ({ page }) => {
  await page.goto('fast-path/');
  await expect(page.locator('.fast-path__week')).toHaveCount(6);
});

test('capstone page lists the milestones in order', async ({ page }) => {
  await page.goto('capstone/');
  const milestones = lessons.filter((l) => l.id.startsWith('capstone-'));
  await expect(page.locator('.capstone__milestone')).toHaveCount(milestones.length);
  const titles = await page.locator('.capstone__title').allTextContents();
  milestones.forEach((lesson, i) => expect(titles[i]).toContain(lesson.title));
  for (const lesson of milestones.filter((l) => l.status === 'planned')) {
    await expect(page.locator(`#${lesson.id}`)).toContainText('(planned)');
  }
});

test('every internal link in the sidebar opens a page under the base path', async ({ page }) => {
  await page.goto('./');
  const hrefs = (
    await page
      .locator('nav[aria-label="Main"] a[href]')
      .evaluateAll((links) => links.map((a) => a.getAttribute('href') ?? ''))
  ).filter((href) => !/^https?:/.test(href));
  expect(hrefs.length).toBeGreaterThan(3);
  for (const href of hrefs) {
    expect(href.startsWith(`${BASE}/`), href).toBe(true);
    const response = await page.request.get(href);
    expect(response.status(), href).toBe(200);
  }
});

test('search is available', async ({ page }, testInfo) => {
  test.skip(testInfo.project.name !== 'desktop', 'one viewport is enough');
  await page.goto('./');
  const open = page.locator('button[data-open-modal]');
  await expect(open).toBeEnabled();
  await open.click();
  const input = page.locator('dialog .pagefind-ui__search-input');
  const results = page.locator('dialog .pagefind-ui__result-link');

  // Words from inside lesson bodies, not just titles, find the lesson, under the base path.
  for (const [query, path] of [
    ['removeEldestEntry', '/java-ai-commerce-path/learn/java-collections/'],
    ['sliding window log', '/java-ai-commerce-path/dsa/dsa-sliding-window/'],
  ] as const) {
    await input.fill(query);
    await expect(results.and(page.locator(`[href^="${path}"]`)).first()).toBeVisible({ timeout: 10_000 });
  }
});

test('sitemap lists the expected pages', () => {
  const pages = allPages();
  for (const path of ['', 'roadmap/', 'fast-path/', 'dsa/', 'practice/', 'revise/', 'capstone/', 'settings/']) expect(pages).toContain(path);
  for (const lesson of lessons.filter((l) => l.status === 'published')) {
    expect(pages).toContain(lesson.track === 'main' ? `learn/${lesson.id}/` : `dsa/${lesson.id}/`);
  }
});
