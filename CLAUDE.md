# CLAUDE.md

@AGENTS.md

`AGENTS.md` is the full specification. This file only covers how Claude Code should work in this repository. If the two conflict, `AGENTS.md` wins.

## Starting a session

1. Read the build phases in `AGENTS.md` section 12 and find the first unfinished one.
2. Check `git status` and recent commits. Do not overwrite uncommitted work.
3. Say in one or two lines what you will build this session, then start.

Work on **one build phase per session**. Do not start the next phase until the owner says so. For phases D to G, work in batches of 2 or 3 lessons, verifying each batch.

If the repository is empty, start with phase A. You need two values from the owner: the GitHub username and the repository name. Suggest `java-ai-commerce-path` for the repository.

## Commands

Create these scripts in phase A and keep this list accurate.

```bash
npm run dev          # local site
npm run check        # type and content checks
npm run test         # unit tests
npm run test:e2e     # Playwright
npm run test:java    # Java examples
npm run build        # production build
npm run check:links  # internal link check over the build, with the base path
npm run check:external  # fetch external links and practice problems (monthly, not in verify)
npm run preview      # serve the build with the Pages base path
npm run verify       # everything CI runs
npm run book         # print every lesson into book/java-ai-commerce-path.pdf (after build)
```

Run `npm run verify` before saying a phase is finished. Report failures as they are; do not skip or weaken a test to get a pass.

## Writing a main-track lesson

1. Check the current official documentation for anything version-dependent.
2. Write the Java example and its test in `examples/`, and run it.
3. Write the MDX using the main-track template, importing the code.
4. Add the quiz and sources, and set `lastVerified`.
5. Mark the lesson as published in `curriculum.ts`.
6. Open the page in the preview and read it as the learner would.

## Writing a DSA lesson

1. Write the Java solution and tests, covering empty input, one element, duplicates and the largest sensible case.
2. Write the TypeScript step generator as a pure function and test its final answer against the same cases.
3. Render it with the shared visualizer player. Do not build a new player.
4. Write the MDX using the DSA template, then add the practice ladder to `problems.ts`.
5. Step the visualizer forwards and backwards to the end with custom input.

## Easy mistakes in this repository

- Internal links that ignore `base` work locally and return 404 on GitHub Pages.
- Reading `localStorage` during the Astro build crashes it. Read it only in the browser.
- Revision dates taken from `toISOString()` use UTC and are a day off in India for part of the night. Use local dates.
- Spring AI and MCP change quickly. Do not write their APIs from memory.
- Java pasted into MDX goes stale. Import it from `examples/`.
- Many thin lessons are worse than a few good ones. Depth comes first.

## Git

- Use a branch per phase or lesson batch, with small commits such as `feat(dsa): add sliding window lesson`.
- Ask before pushing, merging, changing repository settings or deleting files you did not create.
- Never commit API keys, `.env` files or build output.

## Ending a session

Update the checklist in `AGENTS.md`, then report briefly:

- what now works, and where to look at it
- what was verified, and what was not
- the next step, plus any decision needed from the owner
