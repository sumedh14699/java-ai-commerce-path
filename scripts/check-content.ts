/**
 * Content checks that keep quality up as lessons are added.
 *
 * Curriculum: unique IDs, valid phases, weeks and prerequisites, fast path.
 * Lessons: a page exists exactly for each published ID; it follows its
 *   template; main lessons have lastVerified, sources, 3-5 interview
 *   questions and a quiz; DSA lessons have a registered visualizer and a
 *   2/3/1 practice ladder; all imported Java exists and has a test.
 * Pages: no pasted Java, no links that skip the base path, no placeholders.
 * Quizzes: no quiz has every answer in the same position.
 * Warnings, which do not fail the check: lessons whose lastVerified date is
 *   older than src/lib/freshness.ts allows, and quiz answers that can be
 *   guessed by position or because they are the longest option.
 *
 *   npm run check
 */
import { existsSync, readFileSync, readdirSync, statSync } from 'node:fs';
import { dirname, join, relative, sep } from 'node:path';
import { fileURLToPath } from 'node:url';
import { fastPath, lessonEntryId, lessons, phases, type Lesson } from '../src/data/curriculum.ts';
import { LADDER_SHAPE, problems } from '../src/data/problems.ts';
import { DSA_TEMPLATE, INTERVIEW_QUESTIONS, MAIN_TEMPLATE } from '../src/data/templates.ts';
import { freshness, lastVerifiedIn } from '../src/lib/freshness.ts';
import { toLocalDate } from '../src/lib/revision.ts';

const root = dirname(dirname(fileURLToPath(import.meta.url)));
const docsDir = join(root, 'src', 'content', 'docs');
const quizDir = join(root, 'src', 'content', 'quizzes');
const javaMain = join(root, 'examples', 'src', 'main', 'java', 'dev', 'commercepath');
const javaTest = join(root, 'examples', 'src', 'test', 'java', 'dev', 'commercepath');
const registryFile = join(root, 'src', 'lib', 'algorithms', 'registry.ts');

const errors: string[] = [];
const fail = (message: string) => errors.push(message);
const warnings: string[] = [];
const today = toLocalDate();

// ---------------------------------------------------------------- curriculum
const EXPECTED = { main: 43, dsa: 18 };
const ids = new Set<string>();
for (const lesson of lessons) {
  if (ids.has(lesson.id)) fail(`Duplicate lesson ID: ${lesson.id}`);
  ids.add(lesson.id);
  if (!/^[a-z0-9]+(-[a-z0-9]+)*$/.test(lesson.id)) fail(`Lesson ID is not kebab-case: ${lesson.id}`);
  const phase = phases.find((p) => p.number === lesson.phase);
  if (!phase) fail(`${lesson.id}: unknown phase ${lesson.phase}`);
  else if (lesson.week < phase.weeks[0] || lesson.week > phase.weeks[1]) {
    fail(`${lesson.id}: week ${lesson.week} is outside phase ${phase.number} (weeks ${phase.weeks.join('-')})`);
  }
  if (lesson.track === 'dsa' && (!lesson.visualizer || !lesson.engineeringUse)) {
    fail(`${lesson.id}: DSA lessons need a visualizer and an engineering use`);
  }
}
for (const track of ['main', 'dsa'] as const) {
  const count = lessons.filter((l) => l.track === track).length;
  if (count !== EXPECTED[track]) fail(`Expected ${EXPECTED[track]} ${track} lessons, found ${count}`);
}
for (const lesson of lessons) {
  for (const pre of lesson.prerequisites) {
    if (!ids.has(pre)) fail(`${lesson.id}: unknown prerequisite ${pre}`);
    if (pre === lesson.id) fail(`${lesson.id}: lists itself as a prerequisite`);
  }
}
// Prerequisites must not form a cycle.
const visiting = new Set<string>();
const visited = new Set<string>();
function visit(id: string, path: string[]): void {
  if (visited.has(id)) return;
  if (visiting.has(id)) {
    fail(`Prerequisite cycle: ${[...path, id].join(' -> ')}`);
    return;
  }
  visiting.add(id);
  for (const pre of lessons.find((l) => l.id === id)?.prerequisites ?? []) visit(pre, [...path, id]);
  visiting.delete(id);
  visited.add(id);
}
for (const lesson of lessons) visit(lesson.id, []);

for (const week of fastPath) {
  for (const id of [...week.main, ...week.dsa]) {
    const lesson = lessons.find((l) => l.id === id);
    if (!lesson) fail(`Fast path week ${week.week}: unknown lesson ${id}`);
    else if (week.main.includes(id) && lesson.track !== 'main') fail(`Fast path week ${week.week}: ${id} is not main track`);
    else if (week.dsa.includes(id) && lesson.track !== 'dsa') fail(`Fast path week ${week.week}: ${id} is not DSA`);
  }
}

// ------------------------------------------------------------------ problems
const problemIds = new Set<string>();
for (const p of problems) {
  if (problemIds.has(p.id)) fail(`Duplicate problem ID: ${p.id}`);
  problemIds.add(p.id);
  const lesson = lessons.find((l) => l.id === p.pattern);
  if (!lesson || lesson.track !== 'dsa') fail(`${p.id}: pattern ${p.pattern} is not a DSA lesson`);
  if (!/^https:\/\/leetcode\.com\/problems\/[a-z0-9-]+\/$/.test(p.url)) fail(`${p.id}: unexpected URL ${p.url}`);
  if (p.id !== `lc-${p.url.split('/').at(-2)}`) fail(`${p.id}: ID does not match its URL`);
  if (p.hint.length < 10) fail(`${p.id}: hint is too short`);
  if (ids.has(p.id)) fail(`${p.id}: problem ID clashes with a lesson ID`);
}

// ------------------------------------------------------------------- lessons
function walk(dir: string): string[] {
  if (!existsSync(dir)) return [];
  return readdirSync(dir).flatMap((name) => {
    const full = join(dir, name);
    return statSync(full).isDirectory() ? walk(full) : [full];
  });
}

function frontmatter(source: string): string {
  return /^---\r?\n([\s\S]*?)\r?\n---/.exec(source)?.[1] ?? '';
}

/** Body without fenced code blocks, so headings inside code are ignored. */
function prose(source: string): string {
  return source.replace(/^---[\s\S]*?\n---/, '').replace(/^(```|~~~)[\s\S]*?^\1/gm, '');
}

function headings(source: string): string[] {
  return [...prose(source).matchAll(/^##\s+(.+?)\s*$/gm)].map((m) => (m[1] ?? '').trim());
}

function checkOrder(lesson: Lesson, found: string[], template: readonly string[]): void {
  const positions = template.map((h) => found.indexOf(h));
  template.forEach((h, i) => {
    if (positions[i] === -1) fail(`${lesson.id}: missing section "## ${h}"`);
  });
  const present = positions.filter((p) => p !== -1);
  if (present.some((p, i) => i > 0 && p < (present[i - 1] ?? 0))) {
    fail(`${lesson.id}: sections are out of order. Expected: ${template.join(', ')}`);
  }
}

function checkJavaImports(lesson: Lesson, source: string): void {
  for (const match of source.matchAll(/<JavaExample\b([^>]*)\/>/g)) {
    const attrs = match[1] ?? '';
    const file = /file="([^"]+)"/.exec(attrs)?.[1];
    if (!file) {
      fail(`${lesson.id}: <JavaExample> without a file`);
      continue;
    }
    const isTest = /\btest\b(?!=)/.test(attrs) || /\btest=\{true\}/.test(attrs);
    const path = join(isTest ? javaTest : javaMain, ...file.split('/'));
    if (!existsSync(path)) {
      fail(`${lesson.id}: Java file not found: ${relative(root, path)}`);
      continue;
    }
    const region = /region="([^"]+)"/.exec(attrs)?.[1];
    if (region && !new RegExp(`//\\s*region\\s+${region}\\s*$`, 'm').test(readFileSync(path, 'utf8'))) {
      fail(`${lesson.id}: region "${region}" not found in ${file}`);
    }
    if (!isTest) {
      const testPath = join(javaTest, ...file.replace(/\.java$/, 'Test.java').split('/'));
      if (!existsSync(testPath)) fail(`${lesson.id}: ${file} has no test at ${relative(root, testPath)}`);
    }
  }
}

const registry = existsSync(registryFile) ? readFileSync(registryFile, 'utf8') : '';
const docFiles = walk(docsDir).filter((f) => /\.mdx?$/.test(f));
const pageForLesson = new Map<string, string>();

for (const lesson of lessons) {
  const file = join(docsDir, `${lessonEntryId(lesson)}.mdx`);
  const exists = existsSync(file);
  if (lesson.status === 'planned') {
    if (exists) fail(`${lesson.id}: has a page but is marked planned in curriculum.ts`);
    continue;
  }
  if (!exists) {
    fail(`${lesson.id}: published, but ${relative(root, file)} does not exist`);
    continue;
  }
  pageForLesson.set(file, lesson.id);
  const source = readFileSync(file, 'utf8');
  const fm = frontmatter(source);
  const body = prose(source);

  if (lesson.track === 'main') {
    checkOrder(lesson, headings(source), MAIN_TEMPLATE);
    if (!/^lastVerified:\s*\d{4}-\d{2}-\d{2}\s*$/m.test(fm)) fail(`${lesson.id}: frontmatter needs lastVerified: YYYY-MM-DD`);
    if (!/^sources:\s*$/m.test(fm) || !/^\s+- title:/m.test(fm)) fail(`${lesson.id}: frontmatter needs at least one source`);
    if (!/<Sources\s*\/>/.test(body)) fail(`${lesson.id}: the Sources section must render <Sources />`);
    const qa = (body.match(/<details class="qa">/g) ?? []).length;
    if (qa < INTERVIEW_QUESTIONS.min || qa > INTERVIEW_QUESTIONS.max) {
      fail(`${lesson.id}: needs ${INTERVIEW_QUESTIONS.min}-${INTERVIEW_QUESTIONS.max} interview questions, found ${qa}`);
    }
    if (!new RegExp(`<Quiz id="${lesson.id}"\\s*/>`).test(body)) fail(`${lesson.id}: missing <Quiz id="${lesson.id}" />`);
    if (!existsSync(join(quizDir, `${lesson.id}.json`))) fail(`${lesson.id}: missing src/content/quizzes/${lesson.id}.json`);
  } else {
    checkOrder(lesson, headings(source), DSA_TEMPLATE);
    const viz = /<Visualizer\b[^>]*algorithm="([^"]+)"/.exec(body)?.[1];
    if (!viz) fail(`${lesson.id}: missing <Visualizer algorithm="..." />`);
    else if (!registry.includes(`'${viz}':`)) fail(`${lesson.id}: visualizer "${viz}" is not in registry.ts`);
    if (!new RegExp(`<PracticeLadder pattern="${lesson.id}"\\s*/>`).test(body)) {
      fail(`${lesson.id}: missing <PracticeLadder pattern="${lesson.id}" />`);
    }
    const ladder = problems.filter((p) => p.pattern === lesson.id);
    for (const [difficulty, count] of Object.entries(LADDER_SHAPE)) {
      const found = ladder.filter((p) => p.difficulty === difficulty).length;
      if (found !== count) fail(`${lesson.id}: practice ladder needs ${count} ${difficulty}, found ${found}`);
    }
  }
  checkJavaImports(lesson, body);
  const verified = lastVerifiedIn(source);
  if (verified) {
    const f = freshness(lesson.id, verified, today);
    if (f.due) {
      warnings.push(
        `${lesson.id}: facts last checked ${f.ageDays} days ago (${verified}); due after ${f.limitDays}`,
      );
    }
  }
}

// --------------------------------------------------------- every page rules
const PLACEHOLDER = /\b(TODO|TBD|FIXME|lorem ipsum|coming soon)\b/i;
for (const file of docFiles) {
  const rel = relative(root, file).split(sep).join('/');
  const source = readFileSync(file, 'utf8');
  const body = source.replace(/^---[\s\S]*?\n---/, '');
  if (/^(```|~~~)\s*java\b/m.test(body)) fail(`${rel}: pasted Java. Import it with <JavaExample> instead.`);
  if (/\]\(\/(?!\/)/.test(body)) fail(`${rel}: a Markdown link starts with "/" and skips the base path. Use <LessonLink> or <SiteLink>.`);
  if (/<a\s[^>]*href="\/(?!\/)/.test(body)) fail(`${rel}: an <a href> starts with "/" and skips the base path. Use <SiteLink>.`);
  if (PLACEHOLDER.test(prose(source))) fail(`${rel}: contains placeholder text (${PLACEHOLDER.exec(prose(source))?.[0]})`);
  for (const match of body.matchAll(/<LessonLink\s+id="([^"]+)"/g)) {
    if (!ids.has(match[1] ?? '')) fail(`${rel}: <LessonLink> to unknown lesson "${match[1]}"`);
  }
  const top = rel.replace('src/content/docs/', '').replace(/\.mdx?$/, '');
  if ((top.startsWith('learn/') || (top.startsWith('dsa/') && top !== 'dsa/index')) && !pageForLesson.has(file)) {
    fail(`${rel}: lesson page with no matching published lesson in curriculum.ts`);
  }
}

// ---------------------------------------------------------------- quizzes
// A test-wise learner should not be able to pass by position or by length.
const answerAt = [0, 0, 0, 0, 0];
let oneLongest = 0;
let longestIsAnswer = 0;
for (const file of walk(quizDir).filter((f) => f.endsWith('.json'))) {
  const id = file.split(sep).pop()?.replace(/\.json$/, '') ?? '';
  if (!ids.has(id)) fail(`Quiz ${id}.json does not match any lesson ID`);
  const { questions } = JSON.parse(readFileSync(file, 'utf8')) as {
    questions: { options: string[]; answer: number }[];
  };
  if (questions.length >= 3 && new Set(questions.map((q) => q.answer)).size === 1) {
    fail(`Quiz ${id}.json: every answer is option ${(questions[0]?.answer ?? 0) + 1}. Spread them out.`);
  }
  for (const { options, answer } of questions) {
    answerAt[answer] = (answerAt[answer] ?? 0) + 1;
    const lengths = options.map((o) => o.length);
    const longest = Math.max(...lengths);
    if (lengths.filter((l) => l === longest).length === 1) {
      oneLongest++;
      if (lengths[answer] === longest) longestIsAnswer++;
    }
  }
}
const answered = answerAt.reduce((a, b) => a + b, 0);
const QUIZ_CUE_LIMIT = 0.35;
answerAt.forEach((count, position) => {
  if (answered > 0 && count / answered > QUIZ_CUE_LIMIT) {
    warnings.push(`quizzes: ${count} of ${answered} answers are option ${position + 1}; aim for an even spread`);
  }
});
if (oneLongest > 0 && longestIsAnswer / oneLongest > QUIZ_CUE_LIMIT) {
  warnings.push(
    `quizzes: the longest option is the answer in ${longestIsAnswer} of ${oneLongest} questions ` +
      `(${Math.round((100 * longestIsAnswer) / oneLongest)}%). Make wrong options as specific as the right one.`,
  );
}

if (warnings.length > 0) {
  console.warn(`Warnings (${warnings.length}); these do not fail the check:\n`);
  for (const w of warnings) console.warn(`  - ${w}`);
  console.warn('');
}
if (errors.length > 0) {
  console.error(`Content check failed with ${errors.length} problem(s):\n`);
  for (const e of errors) console.error(`  - ${e}`);
  process.exit(1);
}
const published = lessons.filter((l) => l.status === 'published').length;
console.log(
  `Content check passed: ${lessons.length} lessons (${published} published), ${problems.length} problems, ${docFiles.length} pages.`,
);
