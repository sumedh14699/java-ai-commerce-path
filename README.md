# Java + AI Commerce Path

A free, static learning site that takes a working Java backend engineer from modern Java to building AI-ready
commerce systems, with data structures and algorithms (DSA) practice alongside every phase.

**Live site:** https://sumedh14699.github.io/java-ai-commerce-path/

- 20-week path, about 10 hours a week, in six phases: modern Java, Spring and data, distributed systems, AI for Java
  engineers, commerce engineering, and a capstone with interview practice.
- A 6-week interview fast path through the same lessons.
- DSA patterns with step-by-step visualizers you can run on your own input, tested Java templates and practice ladders.
- Spaced revision (1, 3, 7, 21 and 60 days), progress export and import. Progress stays in your browser: there are no
  accounts, no backend, no tracking.

The full specification is in [AGENTS.md](AGENTS.md). [CLAUDE.md](CLAUDE.md) covers how coding agents work here.

## Run it locally

You need Node.js 24 (22.23 or newer works) and JDK 21 for the Java examples.

```bash
npm ci
npm run dev          # local site at http://localhost:4321/java-ai-commerce-path/
```

## Commands

| Command | What it does |
|---|---|
| `npm run dev` | Local development server |
| `npm run check` | Type check (`astro check`) and content checks (`scripts/check-content.ts`) |
| `npm run test` | Unit tests with Vitest |
| `npm run test:e2e` | Playwright tests against the built site, at 360px and desktop width, light and dark themes |
| `npm run test:java` | Java examples' tests through the Maven Wrapper (needs JDK 21+) |
| `npm run build` | Production build into `dist/` |
| `npm run check:links` | Internal link check over `dist/`, including the base path |
| `npm run check:external` | Fetch every external link and check every practice problem on LeetCode (not part of `verify`) |
| `npm run preview` | Serve the build with the GitHub Pages base path |
| `npm run verify` | Everything CI runs, in the same order |
| `npm run book` | Print every lesson as one A4 PDF into `book/` (gitignored), after `npm run build` |

Before the first `npm run test:e2e`, install the browser once with `npx playwright install chromium`.

`test:java` uses `JAVA_HOME` if it points at JDK 21 or newer, then `java` on your `PATH`, then a JDK under `~/.jdks`.

For a visual review, run `npm run preview` and then `node scripts/screenshots.ts` to capture every page at 360px and
desktop width in both themes, into `test-results/screenshots/`.

## Keeping facts current

Outside sites change without warning, so two checks run apart from the build and never block a deploy.

- `npm run check:external` fetches every external link in the lessons. A 404, a 410 or a host that does not
  resolve fails it. So does a practice problem whose title, difficulty or free status has changed on LeetCode.
  Sites that turn scripts away (403, 429, 5xx, timeouts) are listed under "could not check" for a person to open.
- [src/lib/freshness.ts](src/lib/freshness.ts) says when a lesson is due for a fact check: 90 days after its
  `lastVerified` date for fast-moving topics (AI libraries, MCP, agentic commerce, Cloud Run), 365 days for the
  rest. `npm run check` prints a warning for each lesson that is due, without failing.

The **Freshness report** workflow runs both on the 1st of each month and writes the result into one open issue
labelled `freshness`. It comments on that issue when something needs attention, and fails only when a link is
broken. To run it now, open **Actions > Freshness report > Run workflow**. After fixing a lesson, recheck its
claims against the official documentation and update `lastVerified`.

## Deploying to GitHub Pages

1. Push this repository to GitHub as `java-ai-commerce-path`.
2. In the repository, open **Settings > Pages** and set **Source** to **GitHub Actions**.
3. Push to `main`. The **CI** workflow runs every check; when they pass on `main`, its last job calls the
   **Deploy to GitHub Pages** workflow, which builds that commit and publishes it. Pull requests and other branches
   are checked but never deployed.

Until 25 December 2026, pushes to this repository did not start the **CI** workflow, and every run was started by
hand. Pushes have started it since 09:41 UTC that day; the cause of the earlier gap is not known. After a push,
check the **Actions** tab. If no CI run appears within a minute, run **CI** on that branch by hand
(**Run workflow**). For `main`, the **Start CI when a push did not** workflow also checks once a day and starts CI
for the newest commit if it has no run. A manual run of it worked; its schedule had not yet been seen to fire.

To redeploy without a new commit, run **CI** on `main` from the **Actions** tab (**Run workflow**). You can also run
**Deploy to GitHub Pages** by hand. It deploys only if CI has already passed for that exact commit.

The site is served from `https://<user>.github.io/<repo>/`. The user and repository names live in
[src/data/site.ts](src/data/site.ts); `astro.config.mjs` reads `site` and `base` from there. If you fork or rename the
repository, change them there.

## How the project is organised

```text
examples/                 Maven project: every piece of Java shown on the site, with tests
src/content/docs/         MDX pages: learn/<id>.mdx for main-track lessons, dsa/<id>.mdx for DSA
src/content/quizzes/      One JSON quiz per main-track lesson, validated at build time
src/data/curriculum.ts    The only source of lesson order, phases, prerequisites and the fast path
src/data/problems.ts      Practice ladders: title, difficulty, hint and link only
src/lib/algorithms/       Pure functions that turn an input into visualizer steps
src/lib/progress.ts       Progress in localStorage, versioned, validated on import
src/lib/revision.ts       Revision schedule on local calendar dates
src/components/           Astro components and Preact islands (visualizer player, quiz, progress)
scripts/                  Content checks, link checks, Java test runner, screenshots
tests/unit, tests/e2e     Vitest and Playwright tests
```

Rules that keep it maintainable:

- Lesson order, phases and prerequisites come only from `curriculum.ts`. Never rename a published ID.
- Java on a page is imported from `examples/` with `<JavaExample>`; it is never pasted into MDX.
- Internal links use `<LessonLink>` or `<SiteLink>` (or `withBase()` in code) so they work under the base path.
- Visualizers are pure step generators plus one shared player.

## Writing a lesson

Follow the steps in [CLAUDE.md](CLAUDE.md). In short: write and test the Java in `examples/`, write the MDX with the
template from AGENTS.md section 4, add the quiz and sources with `lastVerified`, mark the lesson `published` in
`curriculum.ts`, and run `npm run verify`. The content check fails if a section, source, quiz, test or ladder entry is
missing.

## Licence and content

Practice ladders link to problems on external sites and never copy their statements or solutions. Facts that change
over time (Java, Spring, Spring AI, MCP, commerce protocols) carry a `lastVerified` date and link to official sources.
