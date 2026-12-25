/**
 * Prints the whole site as one PDF book, for reading offline.
 *
 *   npm run build && npm run book
 *   npm run book -- --only java-collections,dsa-graphs   (a quick trial)
 *
 * It serves dist/ on a local port, collects every published lesson in
 * curriculum order, and prints them with Chromium from Playwright. Quizzes are
 * printed with their answers after the questions, practice ladders as plain
 * lists, and each visualizer as two still frames with a link to the live page.
 *
 * The PDF goes to book/, which is gitignored. Do not commit it.
 */
import { createServer, type Server } from 'node:http';
import { existsSync, mkdirSync, readFileSync, statSync, writeFileSync } from 'node:fs';
import { dirname, extname, join, normalize, sep } from 'node:path';
import { fileURLToPath } from 'node:url';
import type { AddressInfo } from 'node:net';
import { chromium, type Page } from '@playwright/test';
import { fastPath, isPublished, lessons, lessonPath, phases, type Lesson } from '../src/data/curriculum.ts';
import { BASE, REPO_URL, SITE, SITE_TITLE } from '../src/data/site.ts';

const root = dirname(dirname(fileURLToPath(import.meta.url)));
const dist = join(root, 'dist');
const outDir = join(root, 'book');
const outFile = join(outDir, 'java-ai-commerce-path.pdf');
const BOOK_PATH = `${BASE}/__book__/`;

/** The printable width of A4 with 15 mm side margins, in CSS pixels. */
const PRINT_WIDTH_PX = Math.round(((210 - 30) / 25.4) * 96);
/** The printable height of A4 with 14 mm and 16 mm margins, in CSS pixels. */
const PRINT_HEIGHT_PX = Math.round(((297 - 30) / 25.4) * 96);
/** Blocks taller than this may break across pages, so short pages do not end in big gaps. */
const LONG_BLOCK_PX = 320;

interface QuizQuestion {
  question: string;
  code?: string;
  options: string[];
  answer: number;
  explanation: string;
}

interface Frame {
  label: string;
  html: string;
}

interface Chapter {
  id: string;
  track: Lesson['track'];
  phase: number;
  title: string;
  path: string;
  quiz: QuizQuestion[] | null;
  frames: Frame[];
}

interface BookData {
  base: string;
  site: string;
  bookTitle: string;
  repoUrl: string;
  printedOn: string;
  chapters: Chapter[];
  parts: { number: number; title: string; weeks: readonly [number, number]; goal: string; mainFocus: string; dsaFocus: string }[];
  fastPath: { week: number; focus: string; main: readonly string[]; dsa: readonly string[] }[];
  titles: Record<string, string>;
}

interface BuildResult {
  html: string;
  counts: { chapters: number; quizzes: number; problems: number; codeBlocksIn: number; codeBlocksOut: number };
  problems: string[];
}

/**
 * Reads the page number of each named destination (an id that a link points
 * at) from a PDF that Chromium wrote. Chromium writes these objects as plain
 * text, so no PDF library is needed. Returns null if the layout is not the one
 * expected, and the contents is then printed without page numbers.
 */
function destinationPages(pdf: Buffer): Map<string, number> | null {
  const text = pdf.toString('latin1');
  // One pass for where each object starts; then read only the small ones needed.
  const offsets = new Map<number, number>();
  for (const m of text.matchAll(/\n(\d+) 0 obj\b/g)) offsets.set(Number(m[1]), m.index);
  const objectAt = (id: number): string => {
    const at = offsets.get(id);
    if (at === undefined) return '';
    const end = text.indexOf('endobj', at);
    return end < 0 ? '' : text.slice(at, end);
  };
  const ref = (body: string, key: string) => {
    const id = body.match(new RegExp(`/${key}\\s+(\\d+) 0 R`))?.[1];
    return id === undefined ? undefined : Number(id);
  };
  const rootId = ref(text.slice(text.lastIndexOf('trailer')), 'Root');
  const catalog = rootId === undefined ? '' : objectAt(rootId);
  const pagesId = ref(catalog, 'Pages');
  const destsId = ref(catalog, 'Dests');
  if (pagesId === undefined || destsId === undefined) return null;
  const order: number[] = [];
  const walk = (id: number) => {
    const body = objectAt(id);
    if (!/\/Type\s*\/Pages\b/.test(body)) {
      order.push(id);
      return;
    }
    const kids = body.match(/\/Kids\s*\[([^\]]*)\]/)?.[1] ?? '';
    for (const kid of kids.matchAll(/(\d+) 0 R/g)) walk(Number(kid[1]));
  };
  walk(pagesId);
  const pageOf = new Map(order.map((id, i) => [id, i + 1]));
  const found = new Map<string, number>();
  for (const m of objectAt(destsId).matchAll(/\/([A-Za-z0-9_.#-]+)\s*\[(\d+) 0 R/g)) {
    const page = pageOf.get(Number(m[2]));
    const name = m[1]?.replace(/#([0-9A-Fa-f]{2})/g, (_, h: string) => String.fromCharCode(parseInt(h, 16)));
    if (name && page) found.set(name, page);
  }
  return found.size > 0 ? found : null;
}

function localDate(date = new Date()): string {
  const pad = (n: number) => String(n).padStart(2, '0');
  return `${date.getFullYear()}-${pad(date.getMonth() + 1)}-${pad(date.getDate())}`;
}

function parseOnly(argv: string[]): Set<string> | null {
  const i = argv.indexOf('--only');
  const value = i >= 0 ? argv[i + 1] : undefined;
  if (!value) return null;
  return new Set(value.split(',').map((s) => s.trim()).filter(Boolean));
}

const TYPES: Record<string, string> = {
  '.html': 'text/html; charset=utf-8',
  '.css': 'text/css; charset=utf-8',
  '.js': 'text/javascript; charset=utf-8',
  '.mjs': 'text/javascript; charset=utf-8',
  '.json': 'application/json; charset=utf-8',
  '.svg': 'image/svg+xml',
  '.png': 'image/png',
  '.woff2': 'font/woff2',
  '.txt': 'text/plain; charset=utf-8',
  '.xml': 'application/xml',
};

/** A small static server for dist/ under the base path, plus the book page. */
function serve(bookHtml: { value: string }): Promise<Server> {
  const server = createServer((req, res) => {
    const url = new URL(req.url ?? '/', 'http://localhost');
    if (url.pathname === BOOK_PATH || url.pathname === `${BOOK_PATH}book.css`) {
      const css = url.pathname.endsWith('.css');
      res.writeHead(200, { 'content-type': (css ? TYPES['.css'] : TYPES['.html']) ?? 'text/plain' });
      res.end(css ? BOOK_CSS : bookHtml.value);
      return;
    }
    if (!url.pathname.startsWith(`${BASE}/`)) {
      res.writeHead(404).end();
      return;
    }
    let rel = decodeURIComponent(url.pathname.slice(BASE.length + 1));
    if (rel === '' || rel.endsWith('/')) rel += 'index.html';
    const file = normalize(join(dist, rel));
    if (!file.startsWith(dist + sep) || !existsSync(file) || !statSync(file).isFile()) {
      res.writeHead(404).end();
      return;
    }
    res.writeHead(200, { 'content-type': TYPES[extname(file)] ?? 'application/octet-stream' });
    res.end(readFileSync(file));
  });
  return new Promise((resolve) => server.listen(0, '127.0.0.1', () => resolve(server)));
}

/**
 * Opens a DSA page, waits for its visualizer and copies two frames: one from
 * the middle of the run and the last one, with the inputs that produced them.
 */
async function visualizerFrames(page: Page, origin: string, path: string): Promise<Frame[]> {
  await page.goto(`${origin}${path}`);
  const viz = page.locator('[data-testid="visualizer"]').first();
  await viz.scrollIntoViewIfNeeded();
  await viz.locator('.viz__body').waitFor();
  const scrub = viz.locator('.viz__scrub input[type="range"]');
  const total = Number(await scrub.getAttribute('max'));
  const frames: Frame[] = [];
  const wanted = total > 2 ? [Math.ceil(total / 2), total] : [total];
  for (const step of wanted) {
    // Playwright cannot fill a range input, so set it the way a drag would.
    await scrub.evaluate((input, value) => {
      (input as HTMLInputElement).value = value;
      input.dispatchEvent(new Event('input', { bubbles: true }));
    }, String(step));
    await viz.locator('.viz__counter').filter({ hasText: `Step ${step} of ${total}` }).waitFor();
    frames.push(
      await viz.evaluate((section, { label, tag }) => {
        const inputs = [...section.querySelectorAll<HTMLElement>('.viz__field')]
          .map((field) => {
            const name = field.querySelector('label')?.textContent?.trim();
            const control = field.querySelector<HTMLInputElement | HTMLSelectElement>('input, select');
            if (!name || !control) return '';
            const value =
              control instanceof HTMLSelectElement ? (control.selectedOptions[0]?.textContent ?? '') : control.value;
            return `${name}: ${value}`;
          })
          .filter(Boolean);
        // Both frames come from one page, so give each copy its own ids (SVG
        // arrowheads refer to them), drop focus stops, and keep panel titles
        // out of the book's outline.
        const parts = ['.viz__body', '.viz__narration', '.viz__legend']
          .map((sel) => {
            const copy = section.querySelector(sel)?.cloneNode(true) as Element | undefined;
            if (!copy) return '';
            const all = [copy, ...copy.querySelectorAll('*')];
            const ids = new Set(all.map((el) => el.id).filter(Boolean));
            for (const el of all) {
              if (el.id) el.id = `${el.id}-${tag}`;
              for (const attr of [...el.attributes]) {
                if (attr.value.includes('url(#')) {
                  el.setAttribute(attr.name, attr.value.replace(/url\(#([^)]+)\)/g, (m, id: string) => (ids.has(id) ? `url(#${id}-${tag})` : m)));
                }
              }
              for (const name of ['aria-describedby', 'aria-labelledby', 'aria-live', 'tabindex']) el.removeAttribute(name);
            }
            for (const h of copy.querySelectorAll('h1, h2, h3, h4, h5, h6')) {
              const p = document.createElement('p');
              for (const attr of [...h.attributes]) p.setAttribute(attr.name, attr.value);
              while (h.firstChild) p.appendChild(h.firstChild);
              h.replaceWith(p);
            }
            return copy.outerHTML;
          })
          .join('');
        const counter = section.querySelector('.viz__counter')?.textContent?.trim() ?? '';
        return { label: `${label}: ${counter}. ${inputs.join('; ')}`, html: parts };
      }, { label: step === total ? 'The last step' : 'A step in the middle', tag: `f${step}` }),
    );
  }
  return frames;
}

/**
 * Runs in the browser. Fetches every lesson page, keeps its content, rewrites
 * ids and links for one document, and returns the book as one HTML string.
 */
async function buildBook(data: BookData): Promise<BuildResult> {
  const problems: string[] = [];
  const origin = location.origin;
  const inBook = new Set(data.chapters.map((c) => c.id));
  const esc = (s: string) =>
    s.replace(/&/g, '&amp;').replace(/</g, '&lt;').replace(/>/g, '&gt;').replace(/"/g, '&quot;');
  const live = (path: string) => `${data.site}${path}`;

  const links: string[] = [];
  const styles: string[] = [];
  let codeBlocksIn = 0;

  /** A lesson link becomes an in-book anchor; any other site page, the live URL. */
  const rewriteHref = (href: string, pageUrl: string, prefix: string, ids: Set<string>): string => {
    if (href.startsWith('#')) {
      const id = decodeURIComponent(href.slice(1));
      if (id === '_top' || id === '') return `#${prefix.slice(0, -2)}`;
      return ids.has(id) ? `#${prefix}${id}` : href;
    }
    let url: URL;
    try {
      url = new URL(href, pageUrl);
    } catch {
      return href;
    }
    if (url.origin !== origin) return href;
    const match = url.pathname.match(new RegExp(`^${data.base}/(?:learn|dsa)/([a-z0-9-]+)/?$`));
    const target = match?.[1];
    if (target && inBook.has(target)) {
      const hash = decodeURIComponent(url.hash.slice(1));
      return hash && hash !== '_top' ? `#${target}--${hash}` : `#${target}`;
    }
    return live(url.pathname + url.search + url.hash);
  };

  const renameHeading = (el: Element, level: number) => {
    const next = document.createElement(`h${Math.min(level, 6)}`);
    for (const attr of [...el.attributes]) next.setAttribute(attr.name, attr.value);
    next.classList.add(`book-h${el.tagName.slice(1)}`);
    while (el.firstChild) next.appendChild(el.firstChild);
    el.replaceWith(next);
  };

  const quizHtml = (quiz: QuizQuestion[]) => {
    const letters = 'ABCDEFGH';
    const questions = quiz
      .map(
        (q) =>
          `<li class="book-quiz__q"><p>${esc(q.question)}</p>` +
          (q.code ? `<pre class="book-quiz__code"><code>${esc(q.code)}</code></pre>` : '') +
          `<ol class="book-quiz__options" type="A">${q.options.map((o) => `<li>${esc(o)}</li>`).join('')}</ol></li>`,
      )
      .join('');
    const answers = quiz
      .map((q) => `<li><strong>${letters[q.answer] ?? '?'}.</strong> ${esc(q.explanation)}</li>`)
      .join('');
    return (
      `<div class="book-quiz"><ol class="book-quiz__list">${questions}</ol>` +
      `<div class="book-answers"><p class="book-answers__title">Answers</p><ol>${answers}</ol></div></div>`
    );
  };

  const chapterHtml: Record<string, string> = {};
  let quizzes = 0;
  let problemCount = 0;

  for (const chapter of data.chapters) {
    const pageUrl = `${origin}${chapter.path}`;
    const res = await fetch(pageUrl);
    if (!res.ok) {
      problems.push(`${chapter.id}: page returned ${res.status}`);
      continue;
    }
    const doc = new DOMParser().parseFromString(await res.text(), 'text/html');
    for (const link of doc.querySelectorAll<HTMLLinkElement>('link[rel="stylesheet"]')) {
      const href = new URL(link.getAttribute('href') ?? '', pageUrl).pathname;
      if (!links.includes(href)) links.push(href);
    }
    for (const style of doc.querySelectorAll('style')) {
      const text = style.textContent ?? '';
      if (text && !styles.includes(text)) styles.push(text);
    }
    const content = doc.querySelector('.sl-markdown-content');
    const meta = doc.querySelector('.lesson-meta');
    if (!content) {
      problems.push(`${chapter.id}: no lesson content found`);
      continue;
    }
    codeBlocksIn += content.querySelectorAll('.expressive-code').length;

    // Stylesheet links inside the content are already in the head.
    content.querySelectorAll('script, link, .sl-anchor-link, .lesson-progress').forEach((el) => el.remove());
    content.querySelectorAll('h2[id^="progress-"]').forEach((h) => (h.closest('.sl-heading-wrapper') ?? h).remove());

    for (const island of [...content.querySelectorAll('astro-island')]) {
      const component = island.getAttribute('component-url') ?? '';
      if (component.includes('/QuizIsland.')) {
        if (!chapter.quiz) problems.push(`${chapter.id}: quiz on the page but no quiz data`);
        island.outerHTML = chapter.quiz ? quizHtml(chapter.quiz) : '';
        quizzes += chapter.quiz ? 1 : 0;
      } else if (component.includes('/Visualizer.')) {
        const url = live(chapter.path) + '#visualizer';
        const frames = chapter.frames
          .map(
            (f) =>
              `<figure class="book-viz viz not-content"><figcaption class="book-viz__label">${esc(f.label)}</figcaption>${f.html}</figure>`,
          )
          .join('');
        if (chapter.frames.length === 0) problems.push(`${chapter.id}: no visualizer frames`);
        island.outerHTML =
          `<p class="book-note">The visualizer is interactive on the website, where you can change the input and ` +
          `step forwards and backwards: <a href="${esc(url)}">${esc(url)}</a>. ` +
          `Here are two frames from its first example.</p>${frames}`;
      } else if (component.includes('/ProblemList.')) {
        island.querySelectorAll('.problem__status, .problems__count').forEach((el) => el.remove());
        island.querySelectorAll('.visually-hidden, .problem__title [aria-hidden="true"]').forEach((el) => el.remove());
        island.querySelectorAll<HTMLAnchorElement>('a.problem__title').forEach((a) => {
          const address = (a.getAttribute('href') ?? '').replace(/^https?:\/\//, '').replace(/\/$/, '');
          a.insertAdjacentHTML('afterend', `<span class="book-url">${esc(address)}</span>`);
        });
        problemCount += island.querySelectorAll('.problem').length;
        island.replaceWith(...island.childNodes);
      } else if (component.includes('/LessonProgress.')) {
        island.remove();
      } else {
        problems.push(`${chapter.id}: unknown island ${component}`);
        island.replaceWith(...island.childNodes);
      }
    }
    content.querySelectorAll('style').forEach((el) => el.remove());
    for (const details of [...content.querySelectorAll('details')]) {
      const block = document.createElement('div');
      block.className = `${details.className} book-details`.trim();
      for (const child of [...details.childNodes]) {
        if (child instanceof Element && child.tagName.toLowerCase() === 'summary') {
          const summary = document.createElement('p');
          summary.className = 'book-summary';
          while (child.firstChild) summary.appendChild(child.firstChild);
          block.appendChild(summary);
        } else {
          block.appendChild(child);
        }
      }
      details.replaceWith(block);
    }
    content.querySelectorAll('.expressive-code .copy').forEach((el) => el.remove());

    // One document: prefix every id, and every reference to one.
    const prefix = `${chapter.id}--`;
    const ids = new Set<string>();
    content.querySelectorAll('[id]').forEach((el) => {
      ids.add(el.id);
      el.id = prefix + el.id;
    });
    const refAttrs = ['aria-labelledby', 'aria-describedby', 'aria-controls', 'for', 'headers'];
    content.querySelectorAll('*').forEach((el) => {
      for (const name of refAttrs) {
        const value = el.getAttribute(name);
        if (value) el.setAttribute(name, value.split(/\s+/).map((t) => (ids.has(t) ? prefix + t : t)).join(' '));
      }
      for (const attr of [...el.attributes]) {
        if (attr.value.includes('url(#')) {
          el.setAttribute(attr.name, attr.value.replace(/url\(#([^)]+)\)/g, (m, id: string) => (ids.has(id) ? `url(#${prefix}${id})` : m)));
        }
      }
      const svgHref = el.tagName.toLowerCase() === 'use' ? (el.getAttribute('href') ?? el.getAttribute('xlink:href')) : null;
      if (svgHref?.startsWith('#') && ids.has(svgHref.slice(1))) el.setAttribute('href', `#${prefix}${svgHref.slice(1)}`);
    });
    const metaClone = meta?.cloneNode(true) as Element | undefined;
    metaClone?.querySelectorAll('.lesson-meta__status').forEach((el) => el.remove());
    for (const scope of [content, metaClone].filter(Boolean) as Element[]) {
      scope.querySelectorAll('a[href]').forEach((a) => {
        if (a.tagName.toLowerCase() === 'use') return;
        a.setAttribute('href', rewriteHref(a.getAttribute('href') ?? '', pageUrl, prefix, ids));
        a.removeAttribute('target');
      });
    }

    // Part is h1, chapter is h2, so the lesson's own headings move down one level.
    content.querySelectorAll('h2, h3, h4, h5').forEach((h) => renameHeading(h, Number(h.tagName.slice(1)) + 1));

    const kicker = `Phase ${chapter.phase} · ${chapter.track === 'main' ? 'Main track' : 'DSA track'}`;
    chapterHtml[chapter.id] =
      `<section class="book-chapter" id="${chapter.id}" data-track="${chapter.track}">` +
      `<p class="book-kicker">${kicker}</p><h2 class="book-chapter__title">${esc(chapter.title)}</h2>` +
      (metaClone?.outerHTML ?? '') +
      `<p class="book-online">Online: <a href="${esc(live(chapter.path))}">${esc(live(chapter.path))}</a></p>` +
      `<div class="sl-markdown-content">${content.innerHTML}</div></section>`;
  }

  const byPart = data.parts.map((part) => ({
    part,
    main: data.chapters.filter((c) => c.phase === part.number && c.track === 'main'),
    dsa: data.chapters.filter((c) => c.phase === part.number && c.track === 'dsa'),
  }));

  const tocRow = (id: string, title: string) =>
    `<span class="book-toc__row"><a href="#${id}">${title}</a><span class="book-toc__dots"></span>` +
    `<span class="book-toc__page" data-for="${id}"></span></span>`;
  const tocLink = (c: Chapter) => `<li>${tocRow(c.id, esc(c.title))}</li>`;
  const toc = byPart
    .filter((p) => p.main.length + p.dsa.length > 0)
    .map(
      ({ part, main, dsa }) =>
        `<li class="book-toc__part">${tocRow(`part-${part.number}`, `Part ${part.number}: ${esc(part.title)}`)}` +
        (main.length ? `<p class="book-toc__track">Main track</p><ol>${main.map(tocLink).join('')}</ol>` : '') +
        (dsa.length ? `<p class="book-toc__track">DSA track</p><ol>${dsa.map(tocLink).join('')}</ol>` : '') +
        `</li>`,
    )
    .join('');

  const parts = byPart
    .filter((p) => p.main.length + p.dsa.length > 0)
    .map(
      ({ part, main, dsa }) =>
        `<section class="book-part" id="part-${part.number}"><p class="book-kicker">Weeks ${part.weeks[0]} to ${part.weeks[1]}</p>` +
        `<h1>Part ${part.number}: ${esc(part.title)}</h1><p class="book-part__goal">${esc(part.goal)}</p>` +
        `<dl class="book-part__focus"><dt>Main track</dt><dd>${esc(part.mainFocus)}</dd><dt>DSA track</dt><dd>${esc(part.dsaFocus)}</dd></dl></section>` +
        [...main, ...dsa].map((c) => chapterHtml[c.id] ?? '').join(''),
    )
    .join('');

  const lessonRef = (id: string) =>
    inBook.has(id)
      ? `<a href="#${id}">${esc(data.titles[id] ?? id)}</a>`
      : `<a href="${esc(live(`${data.base}/`))}">${esc(data.titles[id] ?? id)}</a>`;
  const fastPathRows = data.fastPath
    .map(
      (w) =>
        `<tr><td>${w.week}</td><td>${esc(w.focus)}</td><td>${w.main.map(lessonRef).join(', ')}</td><td>${w.dsa.map(lessonRef).join(', ')}</td></tr>`,
    )
    .join('');

  const front =
    `<section class="book-cover"><p class="book-kicker">A study book</p><h1 class="book-cover__title">${esc(data.bookTitle)}</h1>` +
    `<p class="book-cover__sub">From modern Java to AI-ready commerce systems, with a DSA track alongside every phase.</p>` +
    `<p class="book-cover__meta">${data.chapters.filter((c) => c.track === 'main').length} main-track lessons and ` +
    `${data.chapters.filter((c) => c.track === 'dsa').length} DSA patterns. Printed from the website on ${data.printedOn}.</p>` +
    `<p class="book-cover__meta">Website: <a href="${esc(live(`${data.base}/`))}">${esc(live(`${data.base}/`))}</a></p></section>` +
    `<section class="book-intro"><h1 id="how-to-read">How to read this book</h1>` +
    `<p>This book holds the same lessons as the website, in the same order. Each part is one phase of the 20-week plan. ` +
    `It starts with the main-track lessons for that phase, then the DSA patterns studied alongside them.</p>` +
    `<p>Some parts of the site only work in a browser. Quizzes are printed with the answers after the questions, so ` +
    `cover them while you answer. Interview answers are printed open. Each visualizer is shown as two still frames, ` +
    `and the website lets you run it on your own input. Progress, revision dates and the practice list stay on the ` +
    `website, saved in your browser.</p>` +
    `<p>Every Java listing comes from the examples project, where it compiles and has tests: ` +
    `<a href="${esc(data.repoUrl)}/tree/main/examples">${esc(data.repoUrl)}/tree/main/examples</a>. ` +
    `A lesson that depends on fast-changing tools shows the date its facts were last checked.</p>` +
    `<h1 id="contents">Contents</h1><ol class="book-toc">${toc}` +
    `<li class="book-toc__part">${tocRow('fast-path', 'Appendix: the 6-week interview fast path')}</li></ol></section>`;

  const appendix =
    `<section class="book-part" id="fast-path"><h1>Appendix: the 6-week interview fast path</h1>` +
    `<p>A shorter route through the same lessons, for someone interviewing now.</p>` +
    `<div class="sl-markdown-content"><table><thead><tr><th>Week</th><th>Focus</th><th>Main track</th><th>DSA</th></tr></thead>` +
    `<tbody>${fastPathRows}</tbody></table></div></section>`;

  const html =
    `<!doctype html><html lang="en" dir="ltr" data-theme="light"><head><meta charset="utf-8">` +
    `<title>${esc(data.bookTitle)}</title>` +
    links.map((href) => `<link rel="stylesheet" href="${esc(href)}">`).join('') +
    styles.map((s) => `<style>${s}</style>`).join('') +
    `<link rel="stylesheet" href="${data.base}/__book__/book.css"></head>` +
    `<body class="book">${front}${parts}${appendix}</body></html>`;

  const codeBlocksOut = (html.match(/class="expressive-code"/g) ?? []).length;
  return {
    html,
    counts: { chapters: Object.keys(chapterHtml).length, quizzes, problems: problemCount, codeBlocksIn, codeBlocksOut },
    problems,
  };
}

/** Print rules for the book page. */
const BOOK_CSS = `
@page { size: A4; margin: 14mm 15mm 16mm; }
html { font-size: 14px; background: #fff; }
body.book { font-variant-emoji: text; margin: 0; color: var(--sl-color-text); background: #fff; font-family: var(--__sl-font); line-height: 1.55; }
.book a { color: var(--sl-color-text-accent); }
.book-kicker { font-size: 0.85rem; letter-spacing: 0.04em; text-transform: uppercase; color: var(--sl-color-gray-3); margin: 0 0 0.3rem; }
.book-cover { min-height: 230mm; display: flex; flex-direction: column; justify-content: center; }
.book-cover__title { font-size: 2.6rem; line-height: 1.15; margin: 0 0 1rem; }
.book-cover__sub { font-size: 1.25rem; margin: 0 0 2rem; max-width: 34em; }
.book-cover__meta { margin: 0.3rem 0; color: var(--sl-color-gray-2); }
.book-intro { break-before: page; }
.book-intro h1 { font-size: 1.6rem; margin: 0 0 0.8rem; }
.book-intro h1#contents { margin-top: 2rem; }
.book-intro p, .book-part > p, .book-cover p { max-width: 42em; margin: 0 0 0.8rem; }
.book-toc, .book-toc ol { list-style: none; padding: 0; margin: 0; }
.book-toc__part { margin: 0.9rem 0 0; break-inside: avoid; }
.book-toc__part > .book-toc__row { font-weight: 700; }
.book-toc__row { display: flex; align-items: baseline; gap: 0.4rem; }
.book-toc__dots { flex: 1; border-bottom: 1px dotted var(--sl-color-gray-4); }
.book-toc__page { min-width: 2.5em; text-align: right; font-variant-numeric: tabular-nums; }
.book-intro .book-toc__track { margin: 0.3rem 0 0.1rem 1rem; font-size: 0.85rem; color: var(--sl-color-gray-3); }
.book-toc ol li { margin-left: 2rem; }
.book-part { break-before: page; padding-top: 30mm; }
.book-part h1 { font-size: 2rem; margin: 0 0 1rem; }
.book-part__goal { font-size: 1.15rem; }
.book-part__focus dt { font-weight: 700; margin-top: 0.6rem; }
.book-part__focus dd { margin: 0; }
.book-chapter { break-before: page; }
.book-chapter__title { font-size: 1.9rem; line-height: 1.2; margin: 0 0 0.6rem; color: var(--sl-color-white); }
.book-online { font-size: 0.85rem; color: var(--sl-color-gray-3); margin: 0.2rem 0 1rem; }
.book .lesson-meta { margin: 0; }
.book .sl-markdown-content h3.book-h2 { font-size: 1.45rem; margin-top: 1.8rem; }
.book .sl-markdown-content h4.book-h3 { font-size: 1.15rem; margin-top: 1.3rem; }
.book .sl-markdown-content h5.book-h4 { font-size: 1rem; margin-top: 1rem; }
.book .sl-markdown-content :is(h3, h4, h5, h6) { break-after: avoid; color: var(--sl-color-white); line-height: 1.25; }
.book .sl-heading-wrapper { break-after: avoid; }
.book p, .book li { orphans: 3; widows: 3; }
.book { --jacp-measure: 78ch; }
.book .book-details.qa { margin: 0.75rem 0; padding: 0.6rem 0.9rem; border: 1px solid var(--sl-color-gray-5); border-radius: var(--jacp-radius); }
.book .book-details.qa > .book-summary { font-weight: 700; color: var(--sl-color-white); margin: 0 0 0.4rem; break-after: avoid; }
.book .book-details.qa > :last-child { margin-bottom: 0; }
.book .sl-markdown-content .book-long { break-inside: auto; }

/* Code: fit 80 to 86 columns on the line, wrap only as a fallback. */
.book .expressive-code { margin-block: 0.8rem; }
.book .expressive-code pre { font-size: 7.6pt !important; overflow: visible !important; }
.book .expressive-code .ec-line .code { white-space: pre-wrap !important; overflow-wrap: anywhere; }
.book .expressive-code .ec-line { break-inside: avoid; }
.book .expressive-code figcaption { break-after: avoid; }
.book pre { overflow: visible !important; white-space: pre-wrap; overflow-wrap: anywhere; }
.book-quiz__code { font-size: 8pt; padding: 0.5rem 0.7rem; background: var(--sl-color-gray-6); border: 1px solid var(--sl-color-gray-5); }

/* Tables and diagrams must not scroll on paper. */
.book .sl-markdown-content table { display: table !important; width: 100%; overflow: visible !important; font-size: 0.85rem; }
/* Wrap between words, never inside one; a table that is still too wide gets book-tight. */
.book .sl-markdown-content :is(td, th), .book .sl-markdown-content :is(td, th) * { overflow-wrap: break-word !important; }
.book .sl-markdown-content :is(td, th) code { white-space: normal; }
.book .sl-markdown-content table.book-tight :is(td, th) code { overflow-wrap: anywhere !important; }
.book .sl-markdown-content tr { break-inside: avoid; }
.book :is([data-scrollbox], .viz-panel__body, figure, .diagram) { overflow: visible !important; max-width: 100%; }
.book .diagram, .book .flow { break-inside: avoid; }

/* Quiz and answers. */
.book-quiz__list { padding-left: 1.4rem; }
.book-quiz__q { margin-bottom: 0.8rem; break-inside: avoid; }
.book-quiz__q > p { margin: 0 0 0.3rem; font-weight: 600; }
.book-quiz__options { margin: 0.2rem 0 0; }
.book-answers { border-top: 1px solid var(--sl-color-gray-5); margin-top: 1rem; padding-top: 0.5rem; font-size: 0.92rem; break-inside: avoid; }
.book-answers__title { font-weight: 700; margin: 0 0 0.3rem; }

/* Practice ladder. */
.book .problems__list { padding-left: 1.4rem; }
.book .problem { break-inside: avoid; margin-bottom: 0.5rem; }
.book .problem__hint .book-summary { font-weight: 600; margin: 0; color: var(--sl-color-gray-2); }
.book .problem__hint p { margin: 0.1rem 0 0; }
.book .book-url { margin-left: 0.6rem; font-size: 0.8rem; color: var(--sl-color-gray-3); overflow-wrap: anywhere; }

/* Visualizer stills. */
.book-note { border-left: 3px solid var(--jacp-dsa-border, #a8650a); padding: 0.4rem 0.8rem; background: var(--jacp-dsa-bg, #fbf0dc); }
.book-viz { margin: 1rem 0; border: 1px solid var(--sl-color-gray-5); padding: 0.6rem; break-inside: avoid; zoom: 0.7; }
.book-viz__label { font-size: 0.85rem; font-weight: 600; margin-bottom: 0.5rem; }
.book-viz :is(.viz__stage, .viz__code, [data-scrollbox], .viz-panel__body, ol, table) { overflow: visible !important; max-height: none !important; }
.book-viz .viz__body { grid-template-columns: minmax(0, 1fr) !important; }
`;

async function main() {
  if (!existsSync(join(dist, 'index.html'))) {
    console.error('dist/ is missing. Run `npm run build` first.');
    process.exit(1);
  }
  const only = parseOnly(process.argv.slice(2));
  const published = lessons.filter(isPublished).filter((l) => !only || only.has(l.id));
  if (only && published.length !== only.size) {
    console.error(`Unknown or unpublished lesson in --only: ${[...only].filter((id) => !published.some((l) => l.id === id)).join(', ')}`);
    process.exit(1);
  }
  const ordered = phases.flatMap((p) => [
    ...published.filter((l) => l.phase === p.number && l.track === 'main'),
    ...published.filter((l) => l.phase === p.number && l.track === 'dsa'),
  ]);

  const bookHtml = { value: '' };
  const server = await serve(bookHtml);
  const origin = `http://127.0.0.1:${(server.address() as AddressInfo).port}`;
  const browser = await chromium.launch();
  try {
    const page = await browser.newPage({ colorScheme: 'light', viewport: { width: 1280, height: 900 } });
    await page.addInitScript(() => {
      try {
        localStorage.setItem('starlight-theme', 'light');
      } catch {
        // Storage may be unavailable; the colour scheme is light anyway.
      }
    });

    const chapters: Chapter[] = [];
    for (const lesson of ordered) {
      const quizFile = join(root, 'src', 'content', 'quizzes', `${lesson.id}.json`);
      const quiz = existsSync(quizFile)
        ? (JSON.parse(readFileSync(quizFile, 'utf8')) as { questions: QuizQuestion[] }).questions
        : null;
      const path = `${BASE}${lessonPath(lesson)}`;
      const frames = lesson.track === 'dsa' ? await visualizerFrames(page, origin, path) : [];
      chapters.push({ id: lesson.id, track: lesson.track, phase: lesson.phase, title: lesson.title, path, quiz, frames });
      process.stdout.write('.');
    }
    process.stdout.write('\n');

    const data: BookData = {
      base: BASE,
      site: SITE,
      bookTitle: SITE_TITLE,
      repoUrl: REPO_URL,
      printedOn: localDate(),
      chapters,
      parts: phases.map((p) => ({ ...p })),
      fastPath: fastPath.map((w) => ({ ...w })),
      titles: Object.fromEntries(lessons.map((l) => [l.id, l.title])),
    };

    await page.goto(`${origin}${BASE}/`);
    const started = Date.now();
    const result = await page.evaluate(buildBook, data);
    bookHtml.value = result.html;
    const seconds = () => `${Math.round((Date.now() - started) / 1000)} s`;
    console.log(`Book page: ${(result.html.length / 1024 / 1024).toFixed(1)} MB of HTML, built in ${seconds()}`);

    await page.setViewportSize({ width: PRINT_WIDTH_PX, height: 1100 });
    await page.emulateMedia({ media: 'print', colorScheme: 'light' });
    await page.goto(`${origin}${BOOK_PATH}`, { waitUntil: 'load', timeout: 900_000 });
    await page.evaluate(() => document.fonts.ready.then(() => undefined));
    console.log(`Loaded at ${seconds()}`);
    await page.evaluate((limit) => {
      // Code only: diagrams and visualizer frames stay whole. Starlight's print
      // rules keep every figure and pre whole, so free the listing's wrappers too.
      for (const code of document.querySelectorAll<HTMLElement>('.expressive-code')) {
        if (code.offsetHeight <= limit) continue;
        const wrapper = code.closest('figure.java-example');
        for (const el of [code, ...code.querySelectorAll('figure, pre'), ...(wrapper ? [wrapper] : [])]) {
          el.classList.add('book-long');
        }
      }
    }, LONG_BLOCK_PX);

    // Fit the layout to the page: a table that is still too wide may break its
    // code anywhere, and a diagram or frame near a page tall is scaled down.
    const fitted = await page.evaluate((pageHeight) => {
      let tight = 0;
      let scaled = 0;
      const right = document.body.getBoundingClientRect().right;
      for (const table of document.querySelectorAll('.book table')) {
        if (table.getBoundingClientRect().right > right + 1) {
          table.classList.add('book-tight');
          tight++;
        }
      }
      // Leave room for the heading that must stay with the figure.
      const target = pageHeight * 0.8;
      for (const el of document.querySelectorAll<HTMLElement>('.book-viz, .diagram')) {
        const height = el.getBoundingClientRect().height;
        if (height <= target) continue;
        const zoom = Number(getComputedStyle(el).zoom) || 1;
        el.style.zoom = String(zoom * Math.max(0.55, target / height));
        scaled++;
      }
      return { tight, scaled };
    }, PRINT_HEIGHT_PX);
    console.log(`Fitted: ${fitted.tight} wide tables may break code anywhere; ${fitted.scaled} tall figures scaled down`);

    const checks = await page.evaluate(
      ({ host, pageHeight }) => {
        const issues: string[] = [];
        const ids = new Set([...document.querySelectorAll('[id]')].map((el) => el.id));
        for (const a of document.querySelectorAll('a[href]')) {
          const href = a.getAttribute('href') ?? '';
          if (href.startsWith('#') && !ids.has(decodeURIComponent(href.slice(1)))) issues.push(`missing anchor ${href}`);
          if (/localhost|127\.0\.0\.1/.test(href) || href.includes(host)) issues.push(`local link ${href}`);
        }
        const where = (el: Element) => {
          const cls = typeof el.className === 'string' && el.className ? `.${el.className.trim().split(/\s+/).join('.')}` : '';
          return `${el.closest('.book-chapter')?.id ?? 'front'}: ${el.tagName.toLowerCase()}${cls}`;
        };
        const hidden = '.visually-hidden, .sr-only';
        // Wrapped code keeps its spaces, and a space at the end of a line hangs
        // past the box without being drawn. Measure to the last visible character.
        const inkRight = (el: Element, box: DOMRect) => {
          if (!el.closest('.ec-line')) return box.right;
          let last: Text | null = null;
          let at = 0;
          const walker = document.createTreeWalker(el, NodeFilter.SHOW_TEXT);
          for (let node = walker.nextNode(); node; node = walker.nextNode()) {
            const i = (node.textContent ?? '').search(/\S\s*$/);
            if (i >= 0) {
              last = node as Text;
              at = i;
            }
          }
          if (!last) return -Infinity;
          const range = document.createRange();
          range.setStart(last, at);
          range.setEnd(last, at + 1);
          return range.getBoundingClientRect().right;
        };
        const right = document.body.getBoundingClientRect().right;
        const pastEdge: string[] = [];
        const clipped: string[] = [];
        for (const el of document.body.querySelectorAll('*')) {
          const box = el.getBoundingClientRect();
          if (box.width <= 1 || box.height <= 1) continue;
          if (box.right > right + 1 && !el.closest(hidden) && inkRight(el, box) > right + 1) {
            const sample = (el.closest('.ec-line, p, li, td') ?? el).textContent?.trim().slice(0, 120) ?? '';
            pastEdge.push(`${where(el)} ends ${Math.round(box.right - right)}px past the edge: "${sample}"`);
          }
          if (el.scrollWidth > el.clientWidth + 1 && el.clientWidth > 0 && getComputedStyle(el).overflowX !== 'visible') {
            clipped.push(`${where(el)} shows ${el.clientWidth}px of ${el.scrollWidth}px`);
          }
        }
        const tall = [...document.querySelectorAll('.book-viz, .diagram')]
          .filter((el) => el.getBoundingClientRect().height > pageHeight)
          .map((el) => `${where(el)} is ${Math.round(el.getBoundingClientRect().height)}px tall`);
        return { issues, pastEdge, clipped, tall, duplicateIds: document.querySelectorAll('[id]').length - ids.size };
      },
      { host: new URL(origin).host, pageHeight: PRINT_HEIGHT_PX },
    );

    console.log('Counts:', JSON.stringify(result.counts));
    const problems = [...result.problems, ...checks.issues];
    if (checks.duplicateIds > 0) problems.push(`${checks.duplicateIds} duplicate ids`);
    if (result.counts.codeBlocksIn !== result.counts.codeBlocksOut) problems.push('code blocks were lost');
    for (const [name, list] of [
      ['past the right edge', checks.pastEdge],
      ['clipped by a scroll box', checks.clipped],
      ['taller than a page', checks.tall],
    ] as const) {
      if (list.length === 0) continue;
      problems.push(`${list.length} elements ${name}`);
      console.log(`Elements ${name} (${list.length}):`);
      for (const line of list.slice(0, 30)) console.log(`  ${line}`);
    }
    if (problems.length > 0) {
      console.error(`Problems (${problems.length}):`);
      for (const p of problems.slice(0, 50)) console.error(`  ${p}`);
      process.exitCode = 1;
    }

    mkdirSync(outDir, { recursive: true });
    const footer =
      `<div style="font-size:8px;width:100%;padding:0 15mm;color:#555;display:flex;justify-content:space-between;font-family:sans-serif">` +
      `<span>${SITE_TITLE}</span><span><span class="pageNumber"></span> / <span class="totalPages"></span></span></div>`;
    const print = () =>
      page.pdf({
        format: 'A4',
        printBackground: true,
        preferCSSPageSize: true,
        displayHeaderFooter: true,
        headerTemplate: '<span></span>',
        footerTemplate: footer,
        outline: true,
        tagged: true,
      });
    console.log(`Checked at ${seconds()}; printing`);
    const first = await print();
    const pages = destinationPages(first);
    let pdf = first;
    if (pages) {
      await page.evaluate((found) => {
        for (const slot of document.querySelectorAll<HTMLElement>('.book-toc__page')) {
          slot.textContent = String(found[slot.dataset['for'] ?? ''] ?? '');
        }
      }, Object.fromEntries(pages));
      console.log(`Printed ${seconds()}; printing again with page numbers in the contents`);
      pdf = await print();
      const again = destinationPages(pdf);
      const moved = [...pages].filter(([id, n]) => again?.get(id) !== n).map(([id]) => id);
      if (moved.length > 0) {
        console.error(`Contents page numbers are wrong for: ${moved.join(', ')}`);
        process.exitCode = 1;
      }
    } else {
      console.log('Could not read page numbers from the PDF; the contents has links but no numbers.');
    }
    const file = only ? outFile.replace(/\.pdf$/, '-trial.pdf') : outFile;
    writeFileSync(file, pdf);
    console.log(`Wrote ${file} (${(pdf.length / 1024 / 1024).toFixed(1)} MB)`);
  } finally {
    await browser.close();
    server.close();
  }
}

await main();
