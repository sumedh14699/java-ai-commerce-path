import { expect, test } from '@playwright/test';
import { problems, problemsForPattern } from '../../src/data/problems.ts';
import { lessons } from '../../src/data/curriculum.ts';
import { clearProgress, seedProgress } from './helpers.ts';

/** The learning system: the practice list with filters, the revision queue and the home page's due list. */

/** A local calendar date, offset from today. The browser runs on this machine, so it shares the time zone. */
function localDate(offsetDays = 0): string {
  const d = new Date();
  d.setDate(d.getDate() + offsetDays);
  const pad = (n: number) => String(n).padStart(2, '0');
  return `${d.getFullYear()}-${pad(d.getMonth() + 1)}-${pad(d.getDate())}`;
}

function record(kind: 'lesson' | 'problem', doneDaysAgo: number, dueInDays: number, stage = 0) {
  return {
    kind,
    firstDoneOn: localDate(-doneDaysAgo),
    lastReviewedOn: localDate(-doneDaysAgo),
    stage,
    dueOn: localDate(dueInDays),
    reviews: stage,
    struggles: 0,
  };
}

const ladder = problemsForPattern('dsa-sliding-window');
const hard = ladder.find((p) => p.difficulty === 'hard');
const easy = ladder.find((p) => p.difficulty === 'easy');
if (!hard || !easy) throw new Error('ladder is missing a difficulty');

test('practice page filters by pattern, difficulty and status', async ({ page }) => {
  await clearProgress(page);
  await page.goto('practice/');
  const list = page.getByTestId('problem-list');
  const count = list.locator('.problems__count');
  await expect(count).toContainText(`Showing ${problems.length} of ${problems.length} problems.`);

  await list.getByLabel('Pattern').selectOption('dsa-sliding-window');
  await expect(count).toContainText(`Showing ${ladder.length} of ${problems.length} problems.`);
  await expect(list.locator('.problem')).toHaveCount(ladder.length);

  await list.getByLabel('Difficulty').selectOption('hard');
  await expect(list.locator('.problem')).toHaveCount(1);
  await expect(list.getByRole('link', { name: hard.title })).toHaveAttribute('href', hard.url);

  await list.getByLabel('Difficulty').selectOption('all');
  await list.getByRole('button', { name: `Solved ${easy.title}` }).click();
  await list.getByLabel('Status').selectOption('done');
  await expect(list.locator('.problem')).toHaveCount(1);
  await list.getByLabel('Status').selectOption('todo');
  await expect(list.locator('.problem')).toHaveCount(ladder.length - 1);

  // A pattern with a published lesson links to it; a planned one says so.
  await list.getByLabel('Status').selectOption('all');
  await expect(list.locator('.problem__pattern a').first()).toHaveAttribute('href', /\/dsa\/dsa-sliding-window\/$/);
  const planned = lessons.find((l) => l.track === 'dsa' && l.status !== 'published' && problems.some((p) => p.pattern === l.id));
  if (planned) {
    await list.getByLabel('Pattern').selectOption(planned.id);
    await expect(list.locator('.problem__pattern').first()).toContainText('(planned)');
  }
});

test('revise page reviews due items and schedules the next review', async ({ page }) => {
  await clearProgress(page);
  await seedProgress(page, {
    version: 1,
    items: {
      'java-collections': record('lesson', 2, -1),
      [easy.id]: record('problem', 1, 0),
      'dsa-sliding-window': record('lesson', 0, 5, 1),
    },
    quizzes: {},
    settings: { route: 'standard' },
    updatedAt: '',
  });
  await page.goto('revise/');
  const due = page.getByTestId('revise-due');
  await expect(due.locator('.revise__item')).toHaveCount(2);
  // Overdue first.
  await expect(due.locator('.revise__item').first()).toContainText('Java collections');
  await expect(page.getByTestId('revise-soon')).toContainText('Sliding window');

  await page.getByRole('button', { name: 'I remembered it: Java collections' }).click();
  await expect(page.locator('.revise__announce')).toContainText(`Java collections: next review in 3 days (${localDate(3)}).`);
  await expect(due.locator('.revise__item')).toHaveCount(1);
  await expect(page.getByTestId('revise-soon')).toContainText('Java collections');

  await page.getByRole('button', { name: `I struggled: ${easy.title}` }).click();
  await expect(page.locator('.revise__announce')).toContainText(`${easy.title}: next review tomorrow (${localDate(1)}).`);
  await expect(page.getByTestId('revise-empty')).toHaveText('Nothing is due today. Well done.');

  await page.reload();
  await expect(page.getByTestId('revise-empty')).toBeVisible();
  await expect(page.getByTestId('revise-soon').locator('li')).toHaveCount(3);
});

test('revise page explains itself when nothing has been done yet', async ({ page }) => {
  await clearProgress(page);
  await page.goto('revise/');
  await expect(page.getByTestId('revise-empty')).toContainText('Mark a lesson or a practice problem as done');
});

test('home page shows what is due and links to the revise page', async ({ page }) => {
  await clearProgress(page);
  await seedProgress(page, {
    version: 1,
    items: { 'java-collections': record('lesson', 1, 0) },
    quizzes: {},
    settings: { route: 'standard' },
    updatedAt: '',
  });
  await page.goto('');
  const due = page.getByTestId('today-due');
  await expect(due).toContainText('1 item is due.');
  await due.getByRole('link', { name: 'Revise page' }).click();
  await expect(page).toHaveURL(/\/revise\/$/);
  await expect(page.getByTestId('revise-due').locator('.revise__item')).toHaveCount(1);
});
