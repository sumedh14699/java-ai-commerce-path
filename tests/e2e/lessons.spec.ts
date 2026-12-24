import { readFileSync } from 'node:fs';
import { expect, test, type Locator, type Page } from '@playwright/test';
import { lessonPath, lessons } from '../../src/data/curriculum.ts';
import { problemsForPattern } from '../../src/data/problems.ts';
import { registry } from '../../src/lib/algorithms/registry.ts';
import { clearProgress } from './helpers.ts';

/** The main user flows on lesson pages: visualizer, quiz, practice ladder and progress. */

async function openVisualizer(page: Page): Promise<Locator> {
  await clearProgress(page);
  await page.goto('dsa/dsa-sliding-window/');
  const viz = page.getByTestId('visualizer');
  await viz.scrollIntoViewIfNeeded();
  await expect(viz.locator('.viz__counter')).toBeVisible();
  return viz;
}

async function totalSteps(viz: Locator): Promise<number> {
  const text = (await viz.locator('.viz__counter').textContent()) ?? '';
  const total = Number(/of (\d+)/.exec(text)?.[1]);
  expect(total).toBeGreaterThan(1);
  return total;
}

test.describe('visualizer', () => {
  test('runs custom input and steps forwards to the end and back to the start', async ({ page }) => {
    const viz = await openVisualizer(page);
    await viz.getByLabel('Problem').selectOption('fixed');
    await viz.getByLabel('Values (comma separated)').fill('5, 1, 3, 7, 2');
    await viz.getByLabel('Window size k').fill('2');
    await viz.getByRole('button', { name: 'Run', exact: true }).click();

    const counter = viz.locator('.viz__counter');
    await expect(counter).toHaveText(/^Step 1 of \d+$/);
    const total = await totalSteps(viz);

    const next = viz.getByRole('button', { name: 'Next step' });
    for (let i = 1; i < total; i++) await next.click();
    await expect(counter).toHaveText(`Step ${total} of ${total}`);
    await expect(next).toBeDisabled();
    // Windows of 2: 6, 4, 10, 9. The best is 3 + 7 = 10, starting at index 2.
    await expect(viz.getByTestId('viz-narration')).toContainText('Best sum of 2 consecutive values: 10, starting at index 2.');

    const back = viz.getByRole('button', { name: 'Step back' });
    for (let i = 1; i < total; i++) await back.click();
    await expect(counter).toHaveText(`Step 1 of ${total}`);
    await expect(back).toBeDisabled();
  });

  test('works by keyboard', async ({ page }) => {
    const viz = await openVisualizer(page);
    const counter = viz.locator('.viz__counter');
    const total = await totalSteps(viz);

    await viz.locator('.viz__stage').focus();
    await page.keyboard.press('End');
    await expect(counter).toHaveText(`Step ${total} of ${total}`);
    await page.keyboard.press('ArrowLeft');
    await expect(counter).toHaveText(`Step ${total - 1} of ${total}`);
    await page.keyboard.press('Home');
    await expect(counter).toHaveText(`Step 1 of ${total}`);
    await page.keyboard.press('ArrowRight');
    await expect(counter).toHaveText(`Step 2 of ${total}`);
    await expect(viz.locator('.viz__code [aria-current="step"]')).toHaveCount(1);

    // Presets are ordinary buttons: reachable with Tab and pressed with Enter.
    const preset = viz.getByRole('button', { name: 'Empty text' });
    await preset.focus();
    await page.keyboard.press('Enter');
    await expect(counter).toHaveText(/^Step 1 of \d+$/);
    await viz.locator('.viz__stage').focus();
    await page.keyboard.press('End');
    await expect(viz.getByTestId('viz-narration')).toContainText('Longest run without a repeat: 0 characters.');
  });

  test('a panel too wide for the screen scrolls with the arrow keys instead of stepping', async ({ page }) => {
    const viz = await openVisualizer(page);
    await viz.getByLabel('Problem').selectOption('fixed');
    await viz.getByLabel('Values (comma separated)').fill('101, 202, 303, 404, 505, 606, 707, 808, 909, 111, 222, 333, 444, 555, 666, 777');
    await viz.getByLabel('Window size k').fill('3');
    await viz.getByRole('button', { name: 'Run', exact: true }).click();
    const box = viz.locator('.viz-panel__body[tabindex="0"]').first();
    test.skip((await box.count()) === 0, 'Everything fits at this width, so there is nothing to scroll.');

    const counter = viz.locator('.viz__counter');
    const before = await counter.textContent();
    await box.focus();
    await page.keyboard.press('ArrowRight');
    await page.keyboard.press('ArrowRight');
    await expect.poll(() => box.evaluate((el) => el.scrollLeft)).toBeGreaterThan(0);
    await expect(counter).toHaveText(before ?? '');
  });

  test('explains bad input instead of running', async ({ page }) => {
    const viz = await openVisualizer(page);
    await viz.getByLabel('Problem').selectOption('fixed');
    await viz.getByLabel('Values (comma separated)').fill('1, x, 3');
    await viz.getByRole('button', { name: 'Run', exact: true }).click();
    await expect(viz.getByRole('alert')).not.toBeEmpty();
  });
});

test('quiz scores answers and remembers the best score', async ({ page }) => {
  const quizFile = new URL('../../src/content/quizzes/java-collections.json', import.meta.url);
  const { questions } = JSON.parse(readFileSync(quizFile, 'utf8')) as { questions: { answer: number }[] };

  await clearProgress(page);
  await page.goto('learn/java-collections/');
  const quiz = page.getByTestId('quiz');
  await quiz.scrollIntoViewIfNeeded();
  // The quiz is server-rendered, so its radios exist before it hydrates. A radio checked before
  // then never reaches the island's state, so wait until the island is live.
  await expect(page.locator('astro-island', { has: quiz })).not.toHaveAttribute('ssr');
  const fieldsets = quiz.locator('fieldset');
  await expect(fieldsets).toHaveCount(questions.length);

  for (const [i, q] of questions.entries()) {
    const fieldset = fieldsets.nth(i);
    await fieldset.getByRole('radio').nth(q.answer).check();
    await fieldset.getByRole('button', { name: 'Check answer' }).click();
    await expect(fieldset.getByRole('status')).toContainText('Correct');
  }
  await expect(quiz).toContainText(`You scored ${questions.length} out of ${questions.length}`);

  await page.reload();
  await page.getByTestId('quiz').scrollIntoViewIfNeeded();
  await expect(page.getByTestId('quiz')).toContainText(`Your best so far: ${questions.length} of ${questions.length}.`);
});

test('practice ladder links to the right problems and records progress', async ({ page }) => {
  const ladder = problemsForPattern('dsa-sliding-window');
  await clearProgress(page);
  await page.goto('dsa/dsa-sliding-window/');
  const list = page.getByTestId('problem-list');
  await list.scrollIntoViewIfNeeded();

  for (const p of ladder) {
    await expect(list.getByRole('link', { name: p.title })).toHaveAttribute('href', p.url);
  }

  const first = ladder[0];
  if (!first) throw new Error('empty ladder');
  await list.getByRole('button', { name: `Solved ${first.title}` }).click();
  await expect(list.getByRole('button', { name: `Undo ${first.title}` })).toBeVisible();

  await page.reload();
  await page.getByTestId('problem-list').scrollIntoViewIfNeeded();
  await expect(page.getByTestId('problem-list').getByRole('button', { name: `Undo ${first.title}` })).toBeVisible();
});

test('marking a lesson done shows on the roadmap', async ({ page }) => {
  await clearProgress(page);
  await page.goto('learn/java-collections/');
  const progress = page.getByTestId('lesson-progress');
  await progress.scrollIntoViewIfNeeded();
  await progress.getByRole('button', { name: 'Mark “Java collections” as done' }).click();
  await expect(progress.getByRole('status')).toContainText('Next review tomorrow');

  await page.goto('roadmap/');
  await expect(page.locator('[data-progress-id="java-collections"]').first()).toContainText('Done');
});

test('Java on the page links to its tested source file', async ({ page }) => {
  await page.goto('dsa/dsa-sliding-window/');
  await expect(
    page.locator('a[href$="/examples/src/main/java/dev/commercepath/dsa/slidingwindow/SlidingWindowRateLimiter.java"]'),
  ).toHaveCount(1);
  await expect(page.locator('.expressive-code').first()).toBeVisible();
});

/**
 * Every published DSA lesson: each preset runs in the page, steps to the end
 * and back to the start, and finishes with the same answer the pure step
 * function gives in Node.
 */
for (const lesson of lessons.filter((l) => l.track === 'dsa' && l.status === 'published')) {
  test(`${lesson.id}: every visualizer preset steps to the end and back`, async ({ page }, testInfo) => {
    test.skip(testInfo.project.name !== 'desktop', 'one viewport is enough; layout is covered by the a11y checks');
    const source = readFileSync(new URL(`../../src/content/docs${lessonPath(lesson).replace(/\/$/, '')}.mdx`, import.meta.url), 'utf8');
    const id = /<Visualizer\b[^>]*algorithm="([^"]+)"/.exec(source)?.[1] ?? '';
    const load = registry[id];
    if (!load) throw new Error(`${lesson.id}: no algorithm ${id}`);
    const algo = await load();

    await clearProgress(page);
    await page.goto(lessonPath(lesson).slice(1));
    const viz = page.getByTestId('visualizer');
    await viz.scrollIntoViewIfNeeded();
    const counter = viz.locator('.viz__counter');
    await expect(counter).toBeVisible();

    for (const preset of algo.presets) {
      const parsed = algo.parse({ ...algo.defaults, ...preset.values });
      if (!parsed.ok) throw new Error(`${preset.label}: ${parsed.error}`);
      const trace = algo.run(parsed.input);
      const total = trace.steps.length;

      await viz.getByRole('button', { name: preset.label, exact: true }).click();
      await expect(counter).toHaveText(`Step 1 of ${total}`);
      if (total > 1) {
        await viz.getByRole('button', { name: /^End/ }).click();
        await expect(counter).toHaveText(`Step ${total} of ${total}`);
      }
      // The last step's narration ends with the answer, and it matches the pure function's.
      await expect(viz.getByTestId('viz-narration')).toContainText(trace.resultText);
      if (total > 1) {
        await viz.getByRole('button', { name: 'Step back' }).click();
        await expect(counter).toHaveText(`Step ${total - 1} of ${total}`);
        await viz.getByRole('button', { name: /^End/ }).click();
        await viz.getByRole('button', { name: /^Reset/ }).click();
        await expect(counter).toHaveText(`Step 1 of ${total}`);
      }
    }
  });
}
