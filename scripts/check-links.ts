/**
 * Internal link check over the built site in dist/.
 *
 * Every internal href and src must include the GitHub Pages base path and
 * point at a file that exists. Links to a #fragment must match an id on the
 * target page. External links are not fetched here.
 *
 *   npm run build && npm run check:links
 */
import { existsSync, readFileSync, readdirSync, statSync } from 'node:fs';
import { dirname, join, relative, sep } from 'node:path';
import { fileURLToPath } from 'node:url';
import { BASE } from '../src/data/site.ts';

const root = dirname(dirname(fileURLToPath(import.meta.url)));
const dist = join(root, 'dist');

if (!existsSync(dist)) {
  console.error('dist/ does not exist. Run `npm run build` first.');
  process.exit(1);
}

function walk(dir: string): string[] {
  return readdirSync(dir).flatMap((name) => {
    const full = join(dir, name);
    return statSync(full).isDirectory() ? walk(full) : [full];
  });
}

const htmlFiles = walk(dist).filter((f) => f.endsWith('.html'));
const idCache = new Map<string, Set<string>>();

function idsIn(file: string): Set<string> {
  let ids = idCache.get(file);
  if (!ids) {
    ids = new Set();
    const html = readFileSync(file, 'utf8');
    for (const match of html.matchAll(/<[a-zA-Z][^>]*?\s(?:id|name)=["']([^"']+)["']/g)) {
      if (match[1]) ids.add(match[1]);
    }
    idCache.set(file, ids);
  }
  return ids;
}

/** URL path of a built file, e.g. dist/roadmap/index.html -> /base/roadmap/ */
function pageUrl(file: string): string {
  const rel = relative(dist, file).split(sep).join('/');
  const path = rel.endsWith('index.html') ? rel.slice(0, -'index.html'.length) : rel;
  return `${BASE}/${path}`;
}

/** The file in dist that serves a site path, or null. */
function resolveTarget(pathname: string): string | null {
  const inside = decodeURIComponent(pathname.slice(BASE.length)).replace(/^\//, '');
  const direct = join(dist, inside);
  if (inside === '' || pathname.endsWith('/')) {
    const index = join(direct, 'index.html');
    return existsSync(index) ? index : null;
  }
  return existsSync(direct) && statSync(direct).isFile() ? direct : null;
}

const errors: string[] = [];
let checked = 0;
const ATTR = /<([a-zA-Z][\w-]*)\b[^>]*?\s(href|src)=["']([^"']*)["']/g;

for (const file of htmlFiles) {
  const html = readFileSync(file, 'utf8');
  const from = pageUrl(file);
  for (const match of html.matchAll(ATTR)) {
    const raw = (match[3] ?? '').replaceAll('&amp;', '&');
    const where = `${relative(dist, file)} -> ${raw}`;
    if (raw === '' || /^(?:[a-z][a-z0-9+.-]*:|\/\/)/i.test(raw)) continue; // external, mailto:, data:
    checked++;

    if (raw.startsWith('#')) {
      const fragment = decodeURIComponent(raw.slice(1));
      if (fragment !== '' && fragment !== 'top' && !idsIn(file).has(fragment)) {
        errors.push(`${where}: no element with id "${fragment}" on this page`);
      }
      continue;
    }

    const url = new URL(raw, `https://example.test${from}`);
    if (!url.pathname.startsWith(`${BASE}/`) && url.pathname !== BASE) {
      errors.push(`${where}: internal link without the "${BASE}" base path`);
      continue;
    }
    const target = resolveTarget(url.pathname);
    if (!target) {
      const hint = url.pathname.endsWith('/') ? '' : ' (pages need a trailing slash)';
      errors.push(`${where}: target does not exist${hint}`);
      continue;
    }
    const fragment = decodeURIComponent(url.hash.slice(1));
    if (fragment && target.endsWith('.html') && !idsIn(target).has(fragment)) {
      errors.push(`${where}: no element with id "${fragment}" on ${relative(dist, target)}`);
    }
  }
}

if (errors.length > 0) {
  console.error(`Link check failed: ${errors.length} broken internal links.\n`);
  for (const e of errors) console.error(`  ${e}`);
  process.exit(1);
}
console.log(`Link check passed: ${checked} internal links in ${htmlFiles.length} pages.`);
