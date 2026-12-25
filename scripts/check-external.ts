/**
 * External link check: fetches every outside link the lessons show.
 *
 *   npm run check:external
 *   npm run check:external -- --report freshness.md
 *
 * Broken, which fails the run: a 404 or 410, a host that does not resolve,
 * or a practice problem whose title, difficulty or free status has changed.
 *
 * Listed for a person to look at, which does not fail the run:
 * - Could not check: 401, 403, 429, 5xx, timeouts and certificate errors.
 *   Many sites turn scripts away, so a browser has to decide these.
 * - Anchor not found: the page loads, but nothing on it has the #fragment's
 *   id, so the link lands at the top of the page.
 * - Sent to the home page: a redirect ended at "/", which usually means the
 *   page was removed.
 *
 * LeetCode answers scripts with 403, so practice problems are checked through
 * the GraphQL endpoint that its own pages use. That endpoint is not a
 * documented API; if it changes, those checks land in "could not check".
 *
 * --report writes a Markdown report that also lists lessons due for a fact
 * check (src/lib/freshness.ts). In GitHub Actions the run also sets the step
 * output attention=true when anything needs a person.
 *
 * Requests carry a generic User-Agent and no cookies or personal details.
 * This check is not part of `npm run verify`: outside sites change on their
 * own schedule and must not block a deploy.
 */
import { appendFileSync, readFileSync, readdirSync, statSync, writeFileSync } from 'node:fs';
import { dirname, join, relative, sep } from 'node:path';
import { fileURLToPath } from 'node:url';
import { lessons } from '../src/data/curriculum.ts';
import { problems, type Problem } from '../src/data/problems.ts';
import { freshness, lastVerifiedIn, type Freshness } from '../src/lib/freshness.ts';
import { toLocalDate } from '../src/lib/revision.ts';

const root = dirname(dirname(fileURLToPath(import.meta.url)));
const docsDir = join(root, 'src', 'content', 'docs');

const USER_AGENT = 'Mozilla/5.0 (compatible; static-site-link-check/1.0)';
const TIMEOUT_MS = 20_000;
const RETRY_AFTER_MS = 3_000;
const HOSTS_AT_ONCE = 8;
const GAP_PER_HOST_MS = 300;
/** Domains that only appear as made-up examples. */
const EXAMPLE_HOST = /(^|\.)(example\.(com|org|net)|localhost|invalid|test)$/;

type Outcome =
  | { kind: 'ok' }
  | { kind: 'broken'; reason: string }
  | { kind: 'unchecked'; reason: string }
  | { kind: 'anchor'; reason: string }
  | { kind: 'home'; reason: string };

interface Finding {
  url: string;
  outcome: Outcome;
  usedOn: string[];
}

// ------------------------------------------------------------ collect links
function walk(dir: string): string[] {
  return readdirSync(dir).flatMap((name) => {
    const full = join(dir, name);
    return statSync(full).isDirectory() ? walk(full) : [full];
  });
}

/** Text a reader sees as a link: everything except code blocks and code spans. */
function linkableText(source: string): string {
  return source.replace(/^(```|~~~)[\s\S]*?^\1/gm, '').replace(/`[^`\n]*`/g, '');
}

function urlsIn(text: string): string[] {
  const found: string[] = [];
  for (const match of text.matchAll(/https?:\/\/[^\s"'<>)\]`]+/g)) {
    const url = match[0].replace(/[.,;:!?]+$/, '');
    if (/[{}$]/.test(url)) continue; // a template, not a link
    let host: string;
    try {
      host = new URL(url).hostname;
    } catch {
      continue;
    }
    if (!EXAMPLE_HOST.test(host) && host !== '127.0.0.1') found.push(url);
  }
  return found;
}

const pages = walk(docsDir).filter((f) => /\.mdx?$/.test(f));
const usedOn = new Map<string, Set<string>>();
for (const file of pages) {
  const page = relative(docsDir, file).split(sep).join('/').replace(/\.mdx?$/, '');
  for (const url of urlsIn(linkableText(readFileSync(file, 'utf8')))) {
    const set = usedOn.get(url) ?? new Set<string>();
    set.add(page);
    usedOn.set(url, set);
  }
}
const problemUrls = new Set(problems.map((p) => p.url));
const pageLinks = [...usedOn.keys()].filter((url) => !problemUrls.has(url)).sort();

// ------------------------------------------------------------------ fetching
const sleep = (ms: number) => new Promise((resolve) => setTimeout(resolve, ms));

function errorCode(error: unknown): string {
  if (error instanceof Error) {
    if (error.name === 'TimeoutError' || error.name === 'AbortError') return 'timeout';
    const cause = (error as Error & { cause?: { code?: unknown } }).cause;
    if (cause && typeof cause.code === 'string') return cause.code;
    return error.message;
  }
  return String(error);
}

function hasAnchor(html: string, fragment: string): boolean {
  const escaped = fragment.replace(/[.*+?^${}()|[\]\\]/g, '\\$&');
  return new RegExp(`\\s(?:id|name)=["']?${escaped}["'\\s>]`).test(html);
}

async function checkOnce(url: string): Promise<Outcome> {
  const target = new URL(url);
  const fragment = decodeURIComponent(target.hash.slice(1));
  target.hash = '';
  let response: Response;
  try {
    response = await fetch(target, {
      headers: { 'user-agent': USER_AGENT, accept: 'text/html,application/xhtml+xml,*/*;q=0.8' },
      redirect: 'follow',
      signal: AbortSignal.timeout(TIMEOUT_MS),
    });
  } catch (error) {
    const code = errorCode(error);
    if (code === 'ENOTFOUND') return { kind: 'broken', reason: 'host does not resolve' };
    return { kind: 'unchecked', reason: code };
  }
  const { status } = response;
  if (status === 404 || status === 410) {
    await response.body?.cancel();
    return { kind: 'broken', reason: `HTTP ${status}` };
  }
  if (status < 200 || status > 299) {
    await response.body?.cancel();
    return { kind: 'unchecked', reason: `HTTP ${status}` };
  }
  const landed = new URL(response.url);
  if (response.redirected && landed.pathname === '/' && target.pathname !== '/') {
    await response.body?.cancel();
    return { kind: 'home', reason: `redirected to ${landed.origin}/` };
  }
  if (fragment !== '' && (response.headers.get('content-type') ?? '').includes('html')) {
    const html = await response.text();
    return hasAnchor(html, fragment) ? { kind: 'ok' } : { kind: 'anchor', reason: `no id "${fragment}"` };
  }
  await response.body?.cancel();
  return { kind: 'ok' };
}

async function check(url: string): Promise<Outcome> {
  const first = await checkOnce(url);
  if (first.kind !== 'unchecked' || first.reason === 'HTTP 403' || first.reason === 'HTTP 401') return first;
  await sleep(RETRY_AFTER_MS);
  return checkOnce(url);
}

/** Checks hosts in parallel and each host's links one at a time. */
async function checkAll(urls: string[]): Promise<Map<string, Outcome>> {
  const byHost = new Map<string, string[]>();
  for (const url of urls) {
    const host = new URL(url).host;
    byHost.set(host, [...(byHost.get(host) ?? []), url]);
  }
  const queues = [...byHost.values()];
  const results = new Map<string, Outcome>();
  async function worker(): Promise<void> {
    for (let queue = queues.shift(); queue; queue = queues.shift()) {
      for (const url of queue) {
        results.set(url, await check(url));
        await sleep(GAP_PER_HOST_MS);
      }
    }
  }
  await Promise.all(Array.from({ length: HOSTS_AT_ONCE }, worker));
  return results;
}

// ----------------------------------------------------------- practice links
interface Question {
  title: string;
  difficulty: string;
  isPaidOnly: boolean;
}

const QUERY = `query q($slug: String!) {
  question(titleSlug: $slug) { title difficulty isPaidOnly }
}`;

async function askLeetCode(slug: string): Promise<Question | null | Outcome> {
  try {
    const response = await fetch('https://leetcode.com/graphql', {
      method: 'POST',
      headers: {
        'user-agent': USER_AGENT,
        'content-type': 'application/json',
        referer: 'https://leetcode.com/',
      },
      body: JSON.stringify({ query: QUERY, variables: { slug } }),
      signal: AbortSignal.timeout(TIMEOUT_MS),
    });
    if (!response.ok) {
      await response.body?.cancel();
      return { kind: 'unchecked', reason: `GraphQL HTTP ${response.status}` };
    }
    const body = (await response.json()) as { data?: { question?: Question | null } };
    if (!body.data || !('question' in body.data)) return { kind: 'unchecked', reason: 'unexpected GraphQL reply' };
    return body.data.question ?? null;
  } catch (error) {
    return { kind: 'unchecked', reason: errorCode(error) };
  }
}

async function checkProblem(problem: Problem): Promise<Outcome> {
  const slug = /^https:\/\/leetcode\.com\/problems\/([a-z0-9-]+)\/$/.exec(problem.url)?.[1];
  if (!slug) return check(problem.url);
  const answer = await askLeetCode(slug);
  if (answer === null) return { kind: 'broken', reason: 'LeetCode has no problem with this slug' };
  if ('kind' in answer) return answer;
  const changes: string[] = [];
  if (answer.title !== problem.title) changes.push(`title is now "${answer.title}"`);
  if (answer.difficulty.toLowerCase() !== problem.difficulty) {
    changes.push(`difficulty is now ${answer.difficulty.toLowerCase()}`);
  }
  if (answer.isPaidOnly) changes.push('now needs a paid plan');
  return changes.length > 0 ? { kind: 'broken', reason: changes.join('; ') } : { kind: 'ok' };
}

async function checkProblems(): Promise<Map<string, Outcome>> {
  const results = new Map<string, Outcome>();
  for (const problem of problems) {
    results.set(problem.url, await checkProblem(problem));
    await sleep(GAP_PER_HOST_MS);
  }
  return results;
}

// -------------------------------------------------------------------- report
function cell(text: string): string {
  return text.replaceAll('|', '\\|');
}

function table(rows: Finding[]): string {
  const lines = ['| Link | Result | Used on |', '| --- | --- | --- |'];
  for (const { url, outcome, usedOn: where } of rows) {
    const reason = outcome.kind === 'ok' ? 'ok' : outcome.reason;
    lines.push(`| <${url}> | ${cell(reason)} | ${cell(where.join(', '))} |`);
  }
  return lines.join('\n');
}

function dueTable(rows: Freshness[]): string {
  const lines = ['| Lesson | Last checked | Days since | Due after |', '| --- | --- | --- | --- |'];
  for (const f of rows) lines.push(`| ${f.id} | ${f.lastVerified} | ${f.ageDays} | ${f.limitDays} |`);
  return lines.join('\n');
}

function dueLessons(today: string): Freshness[] {
  const due: Freshness[] = [];
  for (const lesson of lessons) {
    if (lesson.status !== 'published') continue;
    const file = join(docsDir, lesson.track === 'dsa' ? 'dsa' : 'learn', `${lesson.id}.mdx`);
    let source: string;
    try {
      source = readFileSync(file, 'utf8');
    } catch {
      continue;
    }
    const verified = lastVerifiedIn(source);
    if (verified) {
      const f = freshness(lesson.id, verified, today);
      if (f.due) due.push(f);
    }
  }
  return due.sort((a, b) => b.ageDays - a.ageDays);
}

// ---------------------------------------------------------------------- main
const reportAt = process.argv.indexOf('--report');
const reportFile = reportAt >= 0 ? process.argv[reportAt + 1] : undefined;
if (reportAt >= 0 && !reportFile) {
  console.error('--report needs a file name');
  process.exit(2);
}

console.log(`Checking ${pageLinks.length} links from ${pages.length} pages and ${problems.length} practice problems...`);
const [pageResults, problemResults] = await Promise.all([checkAll(pageLinks), checkProblems()]);

const findings: Finding[] = [
  ...pageLinks.map((url) => ({
    url,
    outcome: pageResults.get(url) ?? { kind: 'unchecked' as const, reason: 'not run' },
    usedOn: [...(usedOn.get(url) ?? [])].sort(),
  })),
  ...problems.map((p) => ({
    url: p.url,
    outcome: problemResults.get(p.url) ?? { kind: 'unchecked' as const, reason: 'not run' },
    usedOn: [`practice: ${p.pattern}`],
  })),
];
const of = (kind: Outcome['kind']) => findings.filter((f) => f.outcome.kind === kind);
const broken = of('broken');
const unchecked = of('unchecked');
const anchors = of('anchor');
const home = of('home');
const today = toLocalDate();
const due = dueLessons(today);

const summary =
  `${findings.length} links checked: ${of('ok').length} fine, ${broken.length} broken, ` +
  `${unchecked.length} could not be checked, ${anchors.length} anchors not found, ` +
  `${home.length} sent to a home page. ${due.length} lessons due for a fact check.`;

for (const [title, rows] of [
  ['Broken', broken],
  ['Could not check', unchecked],
  ['Anchor not found', anchors],
  ['Sent to the home page', home],
] as const) {
  if (rows.length === 0) continue;
  console.log(`\n${title}:`);
  for (const f of rows) {
    const reason = f.outcome.kind === 'ok' ? '' : f.outcome.reason;
    console.log(`  - ${f.url}\n      ${reason}; used on ${f.usedOn.join(', ')}`);
  }
}
if (due.length > 0) {
  console.log('\nDue for a fact check:');
  for (const f of due) console.log(`  - ${f.id}: last checked ${f.lastVerified}, ${f.ageDays} days ago`);
}
console.log(`\n${summary}`);

const attention = broken.length + anchors.length + home.length + due.length > 0;
const problemsUnchecked = problems.filter((p) => problemResults.get(p.url)?.kind === 'unchecked').length;
const notes: string[] = [];
if (problems.length > 0 && problemsUnchecked === problems.length) {
  notes.push(
    `LeetCode turned away all ${problems.length} practice-problem checks from this machine, so none of them was ` +
      'checked. Run `npm run check:external` on your own machine to check them.',
  );
}
if (!attention) {
  notes.push(
    unchecked.length > 0
      ? `Nothing is broken, but ${unchecked.length} links could not be checked. Open them in a browser.`
      : 'Nothing needs attention.',
  );
}
for (const note of notes) console.log(note);
if (reportFile) {
  const sections = [`# Freshness report, ${today}`, summary, ...notes];
  const add = (title: string, intro: string, body: string) => sections.push(`## ${title}`, intro, body);
  if (broken.length > 0) {
    add('Broken links', 'Fix or replace these links.', table(broken));
  }
  if (due.length > 0) {
    add(
      'Lessons due for a fact check',
      'Recheck version-dependent claims against the official documentation, then update lastVerified.',
      dueTable(due),
    );
  }
  if (anchors.length > 0) {
    add('Anchor not found', 'The page loads, but the #section the link points to is gone.', table(anchors));
  }
  if (home.length > 0) {
    add('Sent to the home page', 'The page was probably removed. Find where it moved.', table(home));
  }
  if (unchecked.length > 0) {
    add(
      'Could not check',
      'These sites turned the script away or did not answer. Open them in a browser.',
      table(unchecked),
    );
  }
  sections.push('Written by `npm run check:external -- --report`.');
  writeFileSync(reportFile, `${sections.filter((s) => s !== '').join('\n\n')}\n`);
  console.log(`Report written to ${reportFile}`);
}
if (process.env.GITHUB_OUTPUT) appendFileSync(process.env.GITHUB_OUTPUT, `attention=${attention}\n`);

process.exit(broken.length > 0 ? 1 : 0);
