import { readFileSync } from 'node:fs';
import { dirname, join } from 'node:path';
import { fileURLToPath } from 'node:url';
import type { Page } from '@playwright/test';
import { BASE, SITE } from '../../src/data/site.ts';

const root = dirname(dirname(dirname(fileURLToPath(import.meta.url))));

/** Every page in the built sitemap, as a path relative to the base (e.g. "roadmap/"). */
export function allPages(): string[] {
  const xml = readFileSync(join(root, 'dist', 'sitemap-0.xml'), 'utf8');
  const prefix = `${SITE}${BASE}/`;
  return [...xml.matchAll(/<loc>([^<]+)<\/loc>/g)]
    .map((m) => m[1] ?? '')
    .filter((url) => url.startsWith(prefix))
    .map((url) => url.slice(prefix.length))
    .sort();
}

export type Theme = 'light' | 'dark';

/** Starlight keeps the chosen theme in localStorage under "starlight-theme". */
export async function useTheme(page: Page, theme: Theme): Promise<void> {
  await page.addInitScript((value) => {
    try {
      localStorage.setItem('starlight-theme', value);
    } catch {
      // storage may be blocked in a test; the default theme is then used
    }
  }, theme);
}

/** Start every test with no saved progress. */
export async function clearProgress(page: Page): Promise<void> {
  await page.addInitScript(() => {
    try {
      if (!sessionStorage.getItem('jacp-test-started')) {
        localStorage.removeItem('jacp-progress-v1');
        sessionStorage.setItem('jacp-test-started', '1');
      }
    } catch {
      // ignore
    }
  });
}

/** Seed saved progress before the page loads. */
export async function seedProgress(page: Page, data: unknown): Promise<void> {
  await page.addInitScript((value) => {
    try {
      if (!sessionStorage.getItem('jacp-test-seeded')) {
        localStorage.setItem('jacp-progress-v1', value);
        sessionStorage.setItem('jacp-test-seeded', '1');
      }
    } catch {
      // ignore
    }
  }, JSON.stringify(data));
}

/** Local calendar date in the browser, the same way the site computes it. */
export async function browserToday(page: Page): Promise<string> {
  return page.evaluate(() => {
    const d = new Date();
    const pad = (n: number) => String(n).padStart(2, '0');
    return `${d.getFullYear()}-${pad(d.getMonth() + 1)}-${pad(d.getDate())}`;
  });
}
