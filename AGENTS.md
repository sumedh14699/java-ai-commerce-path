# AGENTS.md: Java + AI Commerce Learning Site

Instructions for any coding agent working in this repository. Read this file fully before changing anything.

## 1. What we are building

A free, static learning website hosted on GitHub Pages. It takes a working Java backend engineer from modern Java to building AI-ready commerce systems, with DSA practice running alongside every phase.

**Primary learner:** a backend engineer with several years of Java / Spring Boot / SAP Commerce (Hybris) experience, preparing for job interviews in India. Assume they know basic Java, REST and SQL. Do not teach `for` loops.

**The site succeeds when the learner can:**

1. Open it and see within 5 seconds what to study today.
2. Learn a DSA pattern, watch it run step by step, and solve problems with it.
3. Explain each backend and AI topic in an interview.
4. Finish with a deployed capstone they can show.

**Not in scope:** user accounts, a backend, payments, comments, ads, analytics, or an online Java compiler. The site must work as plain static files.

## 2. Learning flow

There are two tracks. Each week mixes both. The default pace is 20 weeks at about 10 hours a week: roughly 5 hours on the main track, 4 on DSA and 1 on revision. Pace is a guide, never a lock: every page is always open.

| Phase | Weeks | Main track | DSA track |
|---|---|---|---|
| 1. Modern Java | 1-3 | Java 21+, concurrency, JVM, testing | Complexity, arrays and hashing, two pointers, sliding window |
| 2. Spring and data | 4-7 | Spring Boot, SQL, transactions, caching, security | Stack, binary search, linked list, trees |
| 3. Distributed systems | 8-11 | Kafka, resilience, observability, system design, GCP | Tries, heap, backtracking, graphs |
| 4. AI for Java engineers | 12-15 | LLM basics, Spring AI, RAG, tool calling, MCP, evaluation | Advanced graphs, 1D DP, 2D DP |
| 5. Commerce engineering | 16-17 | Catalogue, pricing, cart, orders, agentic commerce | Greedy, intervals |
| 6. Capstone and interviews | 18-20 | Shopping agent, deployment, mock interviews | Bit manipulation, maths, mixed timed revision |

### Interview fast path (6 weeks)

A second route through the same pages for someone interviewing now. It adds no duplicate content; it is an ordered list of lesson IDs.

| Week | Main track | DSA |
|---|---|---|
| 1 | Java collections, concurrency | Arrays and hashing, two pointers |
| 2 | JVM, Spring internals | Sliding window, stack |
| 3 | SQL, transactions, caching | Binary search, linked list |
| 4 | Kafka, resilience | Trees, heap |
| 5 | System design | Graphs, backtracking |
| 6 | Spring AI overview, mock interviews | 1D DP, intervals, timed revision |

## 3. Curriculum

Use these IDs in URLs, progress data and links. Never rename an ID after it is published.

### Phase 1: Modern Java
- `java-modern-syntax`: records, sealed types, pattern matching, switch expressions
- `java-collections`: HashMap internals, choosing a collection, equality pitfalls
- `java-streams`: streams, collectors, when a loop is better
- `java-concurrency`: executors, CompletableFuture, locks, virtual threads
- `java-jvm`: memory, garbage collection, profiling a slow service
- `java-testing`: JUnit, Mockito, Testcontainers

### Phase 2: Spring and data
- `spring-core`: dependency injection, bean lifecycle, proxies, auto-configuration
- `spring-rest`: API design, validation, errors, versioning, idempotency
- `data-sql`: joins, indexes, query plans
- `data-transactions`: isolation levels, propagation, optimistic and pessimistic locks
- `data-jpa`: N+1 queries, fetching, when to use plain SQL
- `spring-caching`: Redis, invalidation, cache stampede
- `spring-security`: OAuth2, JWT, common mistakes

### Phase 3: Distributed systems
- `kafka-basics`: partitions, consumer groups, ordering, delivery guarantees
- `kafka-patterns`: outbox, retries, dead-letter topics, idempotent consumers
- `resilience`: timeouts, retries, circuit breakers, bulkheads
- `observability`: logs, metrics, traces, OpenTelemetry
- `design-method`: a repeatable system design interview method
- `design-cases`: rate limiter, product search, flash sale, order system
- `cloud-gcp`: containers, Cloud Run, Pub/Sub, CI/CD

### Phase 4: AI for Java engineers
- `ai-llm-basics`: tokens, context, temperature, hallucination, cost
- `ai-spring-ai`: chat client, prompts, structured output, streaming
- `ai-langchain4j`: the same task in LangChain4j, and how to choose
- `ai-rag`: chunking, embeddings, vector search, retrieval quality
- `ai-tools`: tool calling, permissions, confirming risky actions
- `ai-mcp`: exposing a Java service through an MCP server
- `ai-evals`: test sets, regression checks, tracing, cost limits
- `ai-security`: prompt injection, data leakage, least privilege

### Phase 5: Commerce engineering
- `commerce-catalogue`: products, variants, search, clean product data
- `commerce-pricing`: price lists, promotions, rounding, coupon stacking
- `commerce-cart-inventory`: reservations, overselling, concurrency
- `commerce-orders`: state machines, payments, refunds, sagas
- `commerce-hybris-map`: Hybris concepts mapped to general architecture
- `commerce-agentic`: agent-readable APIs, protocols, permissions, fraud

### Phase 6: Capstone and interviews
- `capstone-brief`, `capstone-api`, `capstone-agent`, `capstone-evals`, `capstone-deploy`
- `interview-java`, `interview-design`, `interview-behavioural`, `interview-resume`

### DSA track

Each pattern has a visualizer and one real engineering use. The use must be technically honest; if a link is weak, say the pattern is mainly for interviews.

| ID | Pattern | Visualizer | Engineering use |
|---|---|---|---|
| `dsa-complexity` | Big O | Growth curves | Why a nested loop over cart and catalogue fails |
| `dsa-arrays-hashing` | Arrays, hashing | Bucket fill | SKU lookup, duplicate events |
| `dsa-two-pointers` | Two pointers | Moving pointers | Merging two sorted price lists |
| `dsa-sliding-window` | Sliding window | Growing and shrinking window | Rate limiter |
| `dsa-stack` | Stack | Push and pop | Parsing nested promotion rules |
| `dsa-binary-search` | Binary search | Shrinking range | Quantity-based price tiers |
| `dsa-linked-list` | Linked list | Pointer rewiring | LRU cache |
| `dsa-trees` | Trees, BST | DFS and BFS traversal | Category hierarchy |
| `dsa-tries` | Trie | Prefix walk | Search autocomplete |
| `dsa-heap` | Heap, top K | Sift up and down | Best sellers |
| `dsa-backtracking` | Backtracking | Decision tree | Product bundle combinations |
| `dsa-graphs` | BFS, DFS, topological sort | Frontier expansion | Service dependency order |
| `dsa-graphs-advanced` | Dijkstra, union-find, MST | Distance table | Delivery routing |
| `dsa-dp-1d` | 1D DP | Table fill | Mainly interviews |
| `dsa-dp-2d` | 2D DP, knapsack | Grid fill | Choosing items within a budget |
| `dsa-greedy` | Greedy | Step choice | Simple warehouse allocation, and where greedy fails |
| `dsa-intervals` | Intervals | Timeline merge | Overlapping promotion dates |
| `dsa-bits-math` | Bits, maths | Bit grid | Feature flags, permissions |

## 4. Page templates

### Main-track lesson
1. **Why it matters**: two or three sentences.
2. **Core idea**: plain explanation with a diagram where it helps.
3. **Working example**: tested Java code.
4. **What goes wrong**: real failure modes.
5. **Interview questions**: 3 to 5, with answers hidden until opened.
6. **Exercise**: one task with a clear finish line.
7. **Quiz**: 3 to 5 questions with explanations.
8. **Sources**: official documentation, with the date checked.

### DSA lesson
1. **How to recognise it**: clues in a problem statement.
2. **Visualizer**: play, pause, step forward, step back, speed, reset, editable input.
3. **Brute force first**, then the better idea and why it works.
4. **Java template**: tested code.
5. **Complexity**: time and space, with the reason.
6. **Practice ladder**: 2 easy, 3 medium, 1 hard.
7. **Common mistakes**
8. **Engineering use**
9. **Self-check**: explain it aloud in 60 seconds.

Practice ladder entries hold only the problem title, difficulty, pattern hint and external link. Never copy problem statements, editorials or paid content from LeetCode, NeetCode or anywhere else. Check that every link points to the right problem.

## 5. Site features

| Page | Purpose |
|---|---|
| `/` | Today's next main lesson, next DSA lesson, revision due, overall progress |
| `/roadmap` | Visual map of all phases with both tracks side by side |
| `/fast-path` | 6-week interview route |
| `/learn/<id>` | Main-track lessons |
| `/dsa` | Pattern grid with progress |
| `/dsa/<id>` | DSA lessons |
| `/practice` | All problems, filtered by pattern, difficulty and status |
| `/revise` | Items due for revision |
| `/capstone` | Project milestones |
| `/settings` | Export, import and reset progress |

**Progress:** stored in `localStorage` under one versioned key. Wrap every read and write in try/catch; the site must still work when storage is unavailable. Support JSON export and import because browser data can be lost. Validate imported data before saving it. Tell the learner that progress stays in that browser.

**Revision:** when a problem or lesson is marked done, it is due again after 1, 3, 7, 21 and 60 days. "Struggled" returns it to day 1. Use local calendar dates.

**Search:** static, client-side, covering all lessons.

## 6. Tech stack

- Astro with Starlight, MDX and TypeScript in strict mode
- Preact islands only where interaction is needed: visualizers, quizzes, progress
- Plain CSS with custom properties
- Vitest for logic, Playwright for main user flows
- Java 21 and Maven with JUnit 5 for all sample code
- GitHub Actions and GitHub Pages

Use current stable versions that work together, confirmed from official documentation, and commit the lockfile. Do not add a dependency when a small amount of code will do. Do not switch frameworks without asking.

## 7. Structure

```text
.
├── AGENTS.md
├── CLAUDE.md
├── README.md
├── .github/workflows/
│   ├── ci.yml
│   └── deploy.yml
├── examples/                  # Maven project: all Java shown on the site
│   ├── pom.xml
│   └── src/{main,test}/java/
├── src/
│   ├── content/docs/          # MDX lessons
│   ├── data/
│   │   ├── curriculum.ts      # phases, lesson IDs, order, prerequisites
│   │   └── problems.ts        # practice ladder
│   ├── components/
│   │   ├── visualizers/
│   │   ├── quiz/
│   │   └── progress/
│   ├── lib/
│   │   ├── algorithms/        # pure functions that return visualizer steps
│   │   ├── progress.ts
│   │   └── revision.ts
│   └── styles/
├── tests/
└── astro.config.mjs
```

**Rules that keep it maintainable**

- `curriculum.ts` is the only source of order, phase and prerequisites. The roadmap, home page, navigation and fast path all read from it.
- Java shown on a page is imported from `examples/`, never pasted into MDX. If it is on the site, it compiles and has a test.
- Visualizers separate logic from drawing. An algorithm function returns an array of steps; the component renders the current step.
- Build one shared visualizer player and reuse it for every pattern.

## 8. GitHub Pages

- A project site is served from `https://<user>.github.io/<repo>/`. Set `site` and `base` in `astro.config.mjs`, and make every internal link and asset respect `base`.
- Deploy with the official Pages actions from the default branch, only after CI passes.
- CI runs: install, type check, unit tests, Java tests, site build, internal link check, Playwright.
- The README must tell the owner to set **Settings > Pages > Source** to **GitHub Actions**.
- Never commit secrets. AI examples read keys from environment variables, and their tests use a mock model so CI needs no key and costs nothing.

## 9. Design

- Calm, readable and technical. It should feel like a well-made engineering notebook, not a marketing page.
- Body text 16px or larger, line length around 70 characters.
- One accent colour for the main track and one for DSA, used consistently. Never rely on colour alone.
- Light and dark themes, both with WCAG AA contrast.
- Works at 360px wide. Wide code and tables scroll inside their own box.
- Every control works by keyboard with visible focus. Respect `prefers-reduced-motion`; visualizers then change by step without animation, and each step has a text description.
- No stock illustrations, gradient hero sections, confetti or fake statistics.

## 10. Content quality

- Simple English, short sentences, concrete examples. Define a term the first time it is used.
- Do not invent facts, benchmarks, salaries, version numbers or quotes.
- For anything that changes (Java, Spring, Spring AI, MCP, commerce protocols, SAP Commerce), check official documentation and add `lastVerified: YYYY-MM-DD` to the page frontmatter.
- Mark predictions about AI or commerce as opinion.
- Finish a lesson properly or leave it out. Unwritten lessons show as "Planned" on the roadmap; never publish placeholder text.

## 11. Capstone

The site guides the learner through building it in a **separate repository**. Do not build it here.

**Shopping agent backend:** a Spring Boot service that answers a request such as "running shoes under ₹4,000, size 9, by Friday". It searches a catalogue, checks stock, applies pricing rules and prepares a cart.

- PostgreSQL with vector search, Redis, Kafka and Spring AI
- Tools for search, stock, price and cart, with an MCP server
- Price and stock always come from the service, never from model text
- The user confirms before any order; payment is simulated
- Evaluation set of at least 30 requests, including prompt injection attempts
- Deployed on GCP with a budget alert, a README, an architecture diagram and a 2-minute demo

## 12. Build phases

Finish and verify each phase before starting the next.

- [x] **A. Foundation:** scaffold, theme, curriculum data, roadmap page, CI, live deployment
- [x] **B. First complete slice:** `java-collections` and `dsa-sliding-window` in full, including visualizer, tested Java, quiz and progress
- [x] **C. Learning system:** home page, revision, practice list, search, export and import
- [x] **D. DSA track:** remaining patterns, in curriculum order
- [ ] **E. Phases 1 to 3 content**, then the fast path (done except `cloud-gcp`, which waits for access to the Google Cloud documentation)
- [x] **F. Phases 4 and 5 content**
- [ ] **G. Capstone and interview pages** (done except `capstone-deploy`, for the same reason)
- [ ] **H. Final pass:** accessibility, mobile, performance, links, facts (done on 2026-12-25 for the 59 published lessons; repeat it for the two above, and recheck the `docs.hibernate.org` links, which returned a server certificate error, 526, that day)

Phase B sets the quality bar. Get the owner's approval on it before producing more lessons.

## 13. Definition of done

A change is done when:

- [ ] Type check, unit tests, Java tests and build all pass
- [ ] It works with the GitHub Pages `base` path, not just at `/`
- [ ] It has been checked at 360px and desktop widths, in both themes
- [ ] It works by keyboard
- [ ] Lesson pages follow the template in section 4
- [ ] External links and technical claims have been checked
- [ ] The phase checklist above is updated

## 14. Ask first

Ask the owner before you: change the stack, rename a published ID, change the saved progress format without a migration, add tracking or a paid service, or cut anything from the curriculum.
