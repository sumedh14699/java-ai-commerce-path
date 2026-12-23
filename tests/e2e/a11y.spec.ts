import AxeBuilder from '@axe-core/playwright';
import { expect, test } from '@playwright/test';
import { allPages, clearProgress, exerciseIslands, hydrateAll, useTheme, type Theme } from './helpers.ts';

/**
 * Accessibility and layout on every built page:
 *  - axe-core finds no WCAG 2.x A/AA violations (including colour contrast),
 *    in both the light and the dark theme;
 *  - nothing makes the page scroll sideways, at 360px or on desktop.
 * Both run after every island has hydrated and been put into a working state
 * (visualizer mid-trace, answers and hints open, a quiz answer checked).
 */
const pages = allPages();
const themes: Theme[] = ['light', 'dark'];

for (const theme of themes) {
  test.describe(`${theme} theme`, () => {
    for (const path of pages) {
      test(`axe: /${path}`, async ({ page }) => {
        await clearProgress(page);
        await useTheme(page, theme);
        await page.goto(path);
        await expect(page.locator('html')).toHaveAttribute('data-theme', theme);
        await hydrateAll(page);
        await exerciseIslands(page);
        const results = await new AxeBuilder({ page })
          .withTags(['wcag2a', 'wcag2aa', 'wcag21a', 'wcag21aa'])
          // Expressive Code themes its own code blocks; they are checked separately.
          .exclude('.expressive-code')
          .analyze();
        const summary = results.violations.map((v) => ({
          id: v.id,
          help: v.help,
          nodes: v.nodes.slice(0, 3).map((n) => n.target.join(' ')),
        }));
        expect(summary, JSON.stringify(summary, null, 2)).toEqual([]);
      });
    }
  });
}

for (const path of pages) {
  test(`no sideways scroll: /${path}`, async ({ page }) => {
    await clearProgress(page);
    await page.goto(path);
    await hydrateAll(page);
    await exerciseIslands(page);
    const overflow = await page.evaluate(() => {
      const doc = document.documentElement;
      const wide = [...document.querySelectorAll<HTMLElement>('body *')]
        .filter((el) => el.getBoundingClientRect().right > doc.clientWidth + 1)
        .filter((el) => {
          // Elements inside their own scroll box are fine.
          for (let p = el.parentElement; p; p = p.parentElement) {
            const style = getComputedStyle(p);
            if (/(auto|scroll|hidden)/.test(style.overflowX) && p.scrollWidth > p.clientWidth) return false;
          }
          return getComputedStyle(el).position !== 'fixed';
        })
        .slice(0, 5)
        .map((el) => `${el.tagName.toLowerCase()}.${[...el.classList].join('.')}`);
      return { scroll: doc.scrollWidth, client: doc.clientWidth, wide };
    });
    expect(overflow.scroll, JSON.stringify(overflow)).toBeLessThanOrEqual(overflow.client);
  });
}
