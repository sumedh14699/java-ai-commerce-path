/**
 * Screenshots of built pages at 360px and desktop width, in both themes, for
 * reviewing layout by eye. Start `npm run preview` first, then:
 *
 *   node scripts/screenshots.ts                 # every page in the sitemap
 *   node scripts/screenshots.ts roadmap/ dsa/   # only these pages
 *
 * Output goes to test-results/screenshots/ (not committed).
 */
import { mkdirSync, readFileSync } from 'node:fs';
import { dirname, join } from 'node:path';
import { fileURLToPath } from 'node:url';
import { chromium } from '@playwright/test';
import { BASE, SITE } from '../src/data/site.ts';

const root = dirname(dirname(fileURLToPath(import.meta.url)));
const out = join(root, 'test-results', 'screenshots');
mkdirSync(out, { recursive: true });

const origin = process.env.PREVIEW_ORIGIN ?? 'http://localhost:4321';
const fromSitemap = () => {
  const xml = readFileSync(join(root, 'dist', 'sitemap-0.xml'), 'utf8');
  const prefix = `${SITE}${BASE}/`;
  return [...xml.matchAll(/<loc>([^<]+)<\/loc>/g)].map((m) => (m[1] ?? '').slice(prefix.length));
};
const pages = process.argv.length > 2 ? process.argv.slice(2) : fromSitemap();
const viewports = [
  { name: '360', width: 360, height: 800 },
  { name: 'desktop', width: 1280, height: 900 },
];

const browser = await chromium.launch();
for (const theme of ['light', 'dark'] as const) {
  for (const viewport of viewports) {
    const context = await browser.newContext({ viewport, colorScheme: theme });
    await context.addInitScript((t) => localStorage.setItem('starlight-theme', t), theme);
    const page = await context.newPage();
    for (const path of pages) {
      await page.goto(`${origin}${BASE}/${path}`, { waitUntil: 'networkidle' });
      const name = (path.replace(/\/$/, '').replaceAll('/', '_') || 'home') + `-${viewport.name}-${theme}.png`;
      await page.screenshot({ path: join(out, name), fullPage: process.env.FULL === '1' });
      console.log(name);
    }
    await context.close();
  }
}
await browser.close();
