/**
 * The single source of order, phase and prerequisites for the whole site.
 *
 * The roadmap, home page, sidebar, pagination and fast path all read from this
 * file. Lesson IDs appear in URLs and in saved progress, so never rename an ID
 * once its status is 'published'.
 *
 * This file is imported by astro.config.mjs and by Node scripts, so it must use
 * only erasable TypeScript syntax and relative imports with explicit extensions.
 */

export type Track = 'main' | 'dsa';
export type LessonStatus = 'published' | 'planned';
export type PhaseNumber = 1 | 2 | 3 | 4 | 5 | 6;

export interface Phase {
  number: PhaseNumber;
  title: string;
  weeks: readonly [number, number];
  goal: string;
  mainFocus: string;
  dsaFocus: string;
}

export interface Lesson {
  id: string;
  track: Track;
  phase: PhaseNumber;
  /** The week of the 20-week plan in which this lesson starts. */
  week: number;
  title: string;
  summary: string;
  /** Lesson IDs worth finishing first. Advice only: every page is always open. */
  prerequisites: readonly string[];
  status: LessonStatus;
  /** Rough study time in hours, including the exercise or practice ladder. */
  hours: number;
  /** DSA only: what the visualizer shows. */
  visualizer?: string;
  /** DSA only: one honest engineering use. */
  engineeringUse?: string;
}

export interface FastPathWeek {
  week: number;
  focus: string;
  main: readonly string[];
  dsa: readonly string[];
}

export const TOTAL_WEEKS = 20;
export const HOURS_PER_WEEK = 10;

export const phases: readonly Phase[] = [
  {
    number: 1,
    title: 'Modern Java',
    weeks: [1, 3],
    goal: 'Write and explain idiomatic Java 21 with confidence.',
    mainFocus: 'Java 21+, collections, streams, concurrency, the JVM and testing',
    dsaFocus: 'Complexity, arrays and hashing, two pointers, sliding window',
  },
  {
    number: 2,
    title: 'Spring and data',
    weeks: [4, 7],
    goal: 'Build a correct, fast Spring Boot service on a relational database.',
    mainFocus: 'Spring Boot, REST, SQL, transactions, JPA, caching and security',
    dsaFocus: 'Stack, binary search, linked list, trees',
  },
  {
    number: 3,
    title: 'Distributed systems',
    weeks: [8, 11],
    goal: 'Design services that stay correct when the network and other services fail.',
    mainFocus: 'Kafka, resilience, observability, system design and GCP',
    dsaFocus: 'Tries, heap, backtracking, graphs',
  },
  {
    number: 4,
    title: 'AI for Java engineers',
    weeks: [12, 15],
    goal: 'Add LLM features to a Java service safely, and measure whether they work.',
    mainFocus: 'LLM basics, Spring AI, LangChain4j, RAG, tool calling, MCP, evaluation and security',
    dsaFocus: 'Advanced graphs, 1D DP, 2D DP',
  },
  {
    number: 5,
    title: 'Commerce engineering',
    weeks: [16, 17],
    goal: 'Model catalogue, pricing, cart and orders the way real commerce platforms do.',
    mainFocus: 'Catalogue, pricing, cart and inventory, orders, Hybris concepts, agentic commerce',
    dsaFocus: 'Greedy, intervals',
  },
  {
    number: 6,
    title: 'Capstone and interviews',
    weeks: [18, 20],
    goal: 'Ship a shopping-agent backend you can demo, and practise the interview loop.',
    mainFocus: 'Shopping agent capstone, deployment, mock interviews',
    dsaFocus: 'Bit manipulation, maths, mixed timed revision',
  },
];

const P = 'published' as const;
const PLANNED = 'planned' as const;

/** Main-track lessons in study order. */
const mainLessons: readonly Lesson[] = [
  // Phase 1: Modern Java
  {
    id: 'java-modern-syntax', track: 'main', phase: 1, week: 1, hours: 4, status: P,
    title: 'Modern Java syntax',
    summary: 'Records, sealed types, pattern matching and switch expressions.',
    prerequisites: [],
  },
  {
    id: 'java-collections', track: 'main', phase: 1, week: 1, hours: 5, status: P,
    title: 'Java collections',
    summary: 'HashMap internals, choosing a collection, and equality pitfalls.',
    prerequisites: [],
  },
  {
    id: 'java-streams', track: 'main', phase: 1, week: 2, hours: 4, status: P,
    title: 'Streams and collectors',
    summary: 'Streams, collectors, and when a plain loop is better.',
    prerequisites: ['java-collections'],
  },
  {
    id: 'java-concurrency', track: 'main', phase: 1, week: 2, hours: 6, status: P,
    title: 'Concurrency',
    summary: 'Executors, CompletableFuture, locks and virtual threads.',
    prerequisites: ['java-collections'],
  },
  {
    id: 'java-jvm', track: 'main', phase: 1, week: 3, hours: 5, status: P,
    title: 'The JVM',
    summary: 'Memory, garbage collection, and profiling a slow service.',
    prerequisites: ['java-concurrency'],
  },
  {
    id: 'java-testing', track: 'main', phase: 1, week: 3, hours: 4, status: P,
    title: 'Testing',
    summary: 'JUnit, Mockito and Testcontainers.',
    prerequisites: ['java-modern-syntax'],
  },

  // Phase 2: Spring and data
  {
    id: 'spring-core', track: 'main', phase: 2, week: 4, hours: 5, status: P,
    title: 'Spring core',
    summary: 'Dependency injection, bean lifecycle, proxies and auto-configuration.',
    prerequisites: ['java-modern-syntax'],
  },
  {
    id: 'spring-rest', track: 'main', phase: 2, week: 4, hours: 5, status: P,
    title: 'REST APIs with Spring',
    summary: 'API design, validation, errors, versioning and idempotency.',
    prerequisites: ['spring-core'],
  },
  {
    id: 'data-sql', track: 'main', phase: 2, week: 5, hours: 5, status: P,
    title: 'SQL that performs',
    summary: 'Joins, indexes and reading query plans.',
    prerequisites: [],
  },
  {
    id: 'data-transactions', track: 'main', phase: 2, week: 5, hours: 5, status: P,
    title: 'Transactions and locking',
    summary: 'Isolation levels, propagation, optimistic and pessimistic locks.',
    prerequisites: ['data-sql', 'spring-core'],
  },
  {
    id: 'data-jpa', track: 'main', phase: 2, week: 6, hours: 5, status: P,
    title: 'JPA without surprises',
    summary: 'N+1 queries, fetching strategies, and when to use plain SQL.',
    prerequisites: ['data-transactions'],
  },
  {
    id: 'spring-caching', track: 'main', phase: 2, week: 6, hours: 4, status: P,
    title: 'Caching',
    summary: 'Redis, invalidation and cache stampede.',
    prerequisites: ['spring-core'],
  },
  {
    id: 'spring-security', track: 'main', phase: 2, week: 7, hours: 5, status: P,
    title: 'Spring Security',
    summary: 'OAuth2, JWT and the common mistakes.',
    prerequisites: ['spring-rest'],
  },

  // Phase 3: Distributed systems
  {
    id: 'kafka-basics', track: 'main', phase: 3, week: 8, hours: 5, status: P,
    title: 'Kafka basics',
    summary: 'Partitions, consumer groups, ordering and delivery guarantees.',
    prerequisites: [],
  },
  {
    id: 'kafka-patterns', track: 'main', phase: 3, week: 8, hours: 5, status: P,
    title: 'Kafka patterns',
    summary: 'Outbox, retries, dead-letter topics and idempotent consumers.',
    prerequisites: ['kafka-basics', 'data-transactions'],
  },
  {
    id: 'resilience', track: 'main', phase: 3, week: 9, hours: 4, status: P,
    title: 'Resilience',
    summary: 'Timeouts, retries, circuit breakers and bulkheads.',
    prerequisites: ['spring-rest'],
  },
  {
    id: 'observability', track: 'main', phase: 3, week: 9, hours: 4, status: P,
    title: 'Observability',
    summary: 'Logs, metrics, traces and OpenTelemetry.',
    prerequisites: ['spring-rest'],
  },
  {
    id: 'design-method', track: 'main', phase: 3, week: 10, hours: 4, status: P,
    title: 'A system design method',
    summary: 'A repeatable method for the system design interview.',
    prerequisites: ['kafka-basics', 'spring-caching'],
  },
  {
    id: 'design-cases', track: 'main', phase: 3, week: 10, hours: 6, status: P,
    title: 'System design cases',
    summary: 'Rate limiter, product search, flash sale and order system.',
    prerequisites: ['design-method'],
  },
  {
    id: 'cloud-gcp', track: 'main', phase: 3, week: 11, hours: 5, status: PLANNED,
    title: 'Shipping to GCP',
    summary: 'Containers, Cloud Run, Pub/Sub and CI/CD.',
    prerequisites: ['spring-rest'],
  },

  // Phase 4: AI for Java engineers
  {
    id: 'ai-llm-basics', track: 'main', phase: 4, week: 12, hours: 3, status: PLANNED,
    title: 'LLM basics for engineers',
    summary: 'Tokens, context, temperature, hallucination and cost.',
    prerequisites: [],
  },
  {
    id: 'ai-spring-ai', track: 'main', phase: 4, week: 12, hours: 5, status: PLANNED,
    title: 'Spring AI',
    summary: 'Chat client, prompts, structured output and streaming.',
    prerequisites: ['ai-llm-basics', 'spring-core'],
  },
  {
    id: 'ai-langchain4j', track: 'main', phase: 4, week: 13, hours: 3, status: PLANNED,
    title: 'LangChain4j',
    summary: 'The same task in LangChain4j, and how to choose between the two.',
    prerequisites: ['ai-spring-ai'],
  },
  {
    id: 'ai-rag', track: 'main', phase: 4, week: 13, hours: 6, status: PLANNED,
    title: 'Retrieval-augmented generation',
    summary: 'Chunking, embeddings, vector search and retrieval quality.',
    prerequisites: ['ai-spring-ai', 'data-sql'],
  },
  {
    id: 'ai-tools', track: 'main', phase: 4, week: 14, hours: 5, status: PLANNED,
    title: 'Tool calling',
    summary: 'Tool calling, permissions, and confirming risky actions.',
    prerequisites: ['ai-spring-ai'],
  },
  {
    id: 'ai-mcp', track: 'main', phase: 4, week: 14, hours: 4, status: PLANNED,
    title: 'MCP servers in Java',
    summary: 'Exposing a Java service through a Model Context Protocol server.',
    prerequisites: ['ai-tools'],
  },
  {
    id: 'ai-evals', track: 'main', phase: 4, week: 15, hours: 5, status: PLANNED,
    title: 'Evaluating AI features',
    summary: 'Test sets, regression checks, tracing and cost limits.',
    prerequisites: ['ai-rag', 'ai-tools'],
  },
  {
    id: 'ai-security', track: 'main', phase: 4, week: 15, hours: 4, status: PLANNED,
    title: 'AI security',
    summary: 'Prompt injection, data leakage and least privilege.',
    prerequisites: ['ai-tools'],
  },

  // Phase 5: Commerce engineering
  {
    id: 'commerce-catalogue', track: 'main', phase: 5, week: 16, hours: 4, status: PLANNED,
    title: 'Catalogue',
    summary: 'Products, variants, search and clean product data.',
    prerequisites: ['data-sql'],
  },
  {
    id: 'commerce-pricing', track: 'main', phase: 5, week: 16, hours: 4, status: PLANNED,
    title: 'Pricing and promotions',
    summary: 'Price lists, promotions, rounding and coupon stacking.',
    prerequisites: ['commerce-catalogue'],
  },
  {
    id: 'commerce-cart-inventory', track: 'main', phase: 5, week: 16, hours: 4, status: PLANNED,
    title: 'Cart and inventory',
    summary: 'Reservations, overselling and concurrency.',
    prerequisites: ['commerce-pricing', 'data-transactions'],
  },
  {
    id: 'commerce-orders', track: 'main', phase: 5, week: 17, hours: 5, status: PLANNED,
    title: 'Orders and payments',
    summary: 'State machines, payments, refunds and sagas.',
    prerequisites: ['commerce-cart-inventory', 'kafka-patterns'],
  },
  {
    id: 'commerce-hybris-map', track: 'main', phase: 5, week: 17, hours: 3, status: PLANNED,
    title: 'Hybris concepts, mapped',
    summary: 'SAP Commerce (Hybris) concepts mapped to general architecture.',
    prerequisites: ['commerce-orders'],
  },
  {
    id: 'commerce-agentic', track: 'main', phase: 5, week: 17, hours: 4, status: PLANNED,
    title: 'Agentic commerce',
    summary: 'Agent-readable APIs, protocols, permissions and fraud.',
    prerequisites: ['ai-mcp', 'commerce-orders'],
  },

  // Phase 6: Capstone and interviews
  {
    id: 'capstone-brief', track: 'main', phase: 6, week: 18, hours: 2, status: PLANNED,
    title: 'Capstone brief',
    summary: 'What the shopping agent does, its rules, and how it will be judged.',
    prerequisites: ['commerce-agentic'],
  },
  {
    id: 'capstone-api', track: 'main', phase: 6, week: 18, hours: 8, status: PLANNED,
    title: 'Capstone: the commerce API',
    summary: 'Catalogue, stock, pricing and cart services with PostgreSQL, Redis and Kafka.',
    prerequisites: ['capstone-brief'],
  },
  {
    id: 'interview-java', track: 'main', phase: 6, week: 18, hours: 3, status: PLANNED,
    title: 'Interview: Java and Spring',
    summary: 'A mock round of Java, Spring and data questions with model answers.',
    prerequisites: [],
  },
  {
    id: 'capstone-agent', track: 'main', phase: 6, week: 19, hours: 8, status: PLANNED,
    title: 'Capstone: the agent',
    summary: 'Tools, an MCP server, and a confirmation step before any order.',
    prerequisites: ['capstone-api', 'ai-tools', 'ai-mcp'],
  },
  {
    id: 'capstone-evals', track: 'main', phase: 6, week: 19, hours: 4, status: PLANNED,
    title: 'Capstone: evaluation',
    summary: 'An evaluation set of 30+ requests, including prompt injection attempts.',
    prerequisites: ['capstone-agent', 'ai-evals'],
  },
  {
    id: 'interview-design', track: 'main', phase: 6, week: 19, hours: 3, status: PLANNED,
    title: 'Interview: system design',
    summary: 'A full mock design round, timed, with a scoring guide.',
    prerequisites: ['design-cases'],
  },
  {
    id: 'capstone-deploy', track: 'main', phase: 6, week: 20, hours: 5, status: PLANNED,
    title: 'Capstone: deploy and demo',
    summary: 'Cloud Run, a budget alert, a README, an architecture diagram and a 2-minute demo.',
    prerequisites: ['capstone-evals', 'cloud-gcp'],
  },
  {
    id: 'interview-behavioural', track: 'main', phase: 6, week: 20, hours: 2, status: PLANNED,
    title: 'Interview: behavioural',
    summary: 'Stories from your own work, told with structure and numbers you can defend.',
    prerequisites: [],
  },
  {
    id: 'interview-resume', track: 'main', phase: 6, week: 20, hours: 2, status: PLANNED,
    title: 'Interview: resume and portfolio',
    summary: 'A resume and project page that show the capstone and your real experience.',
    prerequisites: ['capstone-deploy'],
  },
];

/** DSA lessons in study order. */
const dsaLessons: readonly Lesson[] = [
  {
    id: 'dsa-complexity', track: 'dsa', phase: 1, week: 1, hours: 3, status: P,
    title: 'Big O and complexity',
    summary: 'Count the work an algorithm does as input grows.',
    prerequisites: [],
    visualizer: 'Growth curves',
    engineeringUse: 'Why a nested loop over cart and catalogue fails',
  },
  {
    id: 'dsa-arrays-hashing', track: 'dsa', phase: 1, week: 1, hours: 4, status: P,
    title: 'Arrays and hashing',
    summary: 'Trade memory for speed with hash maps and sets.',
    prerequisites: ['dsa-complexity'],
    visualizer: 'Bucket fill',
    engineeringUse: 'SKU lookup and duplicate event detection',
  },
  {
    id: 'dsa-two-pointers', track: 'dsa', phase: 1, week: 2, hours: 4, status: P,
    title: 'Two pointers',
    summary: 'Walk a sorted sequence from both ends, or two sequences at once.',
    prerequisites: ['dsa-arrays-hashing'],
    visualizer: 'Moving pointers',
    engineeringUse: 'Merging two sorted price lists',
  },
  {
    id: 'dsa-sliding-window', track: 'dsa', phase: 1, week: 3, hours: 4, status: P,
    title: 'Sliding window',
    summary: 'Keep a running answer over a contiguous range instead of recomputing it.',
    prerequisites: ['dsa-two-pointers'],
    visualizer: 'Growing and shrinking window',
    engineeringUse: 'Rate limiter',
  },
  {
    id: 'dsa-stack', track: 'dsa', phase: 2, week: 4, hours: 4, status: P,
    title: 'Stack',
    summary: 'Last in, first out: matching, nesting and "next greater" problems.',
    prerequisites: ['dsa-arrays-hashing'],
    visualizer: 'Push and pop',
    engineeringUse: 'Parsing nested promotion rules',
  },
  {
    id: 'dsa-binary-search', track: 'dsa', phase: 2, week: 5, hours: 4, status: P,
    title: 'Binary search',
    summary: 'Halve the search space on anything sorted or monotonic.',
    prerequisites: ['dsa-arrays-hashing'],
    visualizer: 'Shrinking range',
    engineeringUse: 'Quantity-based price tiers',
  },
  {
    id: 'dsa-linked-list', track: 'dsa', phase: 2, week: 6, hours: 4, status: P,
    title: 'Linked list',
    summary: 'Rewire pointers safely: reversal, fast and slow pointers, merging.',
    prerequisites: ['dsa-two-pointers'],
    visualizer: 'Pointer rewiring',
    engineeringUse: 'LRU cache',
  },
  {
    id: 'dsa-trees', track: 'dsa', phase: 2, week: 7, hours: 5, status: P,
    title: 'Trees and BST',
    summary: 'Depth-first and breadth-first traversal, and binary search trees.',
    prerequisites: ['dsa-stack', 'dsa-linked-list'],
    visualizer: 'DFS and BFS traversal',
    engineeringUse: 'Category hierarchy',
  },
  {
    id: 'dsa-tries', track: 'dsa', phase: 3, week: 8, hours: 3, status: P,
    title: 'Tries',
    summary: 'A tree of characters for fast prefix lookups.',
    prerequisites: ['dsa-trees'],
    visualizer: 'Prefix walk',
    engineeringUse: 'Search autocomplete',
  },
  {
    id: 'dsa-heap', track: 'dsa', phase: 3, week: 9, hours: 4, status: P,
    title: 'Heap and top K',
    summary: 'Keep the smallest or largest items ready in logarithmic time.',
    prerequisites: ['dsa-trees'],
    visualizer: 'Sift up and down',
    engineeringUse: 'Best sellers',
  },
  {
    id: 'dsa-backtracking', track: 'dsa', phase: 3, week: 10, hours: 5, status: P,
    title: 'Backtracking',
    summary: 'Explore choices depth-first, and undo them when they fail.',
    prerequisites: ['dsa-trees'],
    visualizer: 'Decision tree',
    engineeringUse: 'Product bundle combinations',
  },
  {
    id: 'dsa-graphs', track: 'dsa', phase: 3, week: 11, hours: 5, status: P,
    title: 'Graphs: BFS, DFS and topological sort',
    summary: 'Explore connections level by level, or follow one path to the end.',
    prerequisites: ['dsa-trees'],
    visualizer: 'Frontier expansion',
    engineeringUse: 'Service dependency order',
  },
  {
    id: 'dsa-graphs-advanced', track: 'dsa', phase: 4, week: 12, hours: 5, status: P,
    title: 'Advanced graphs',
    summary: "Dijkstra's shortest paths, union-find and minimum spanning trees.",
    prerequisites: ['dsa-graphs', 'dsa-heap'],
    visualizer: 'Distance table',
    engineeringUse: 'Delivery routing',
  },
  {
    id: 'dsa-dp-1d', track: 'dsa', phase: 4, week: 13, hours: 5, status: P,
    title: '1D dynamic programming',
    summary: 'Solve each subproblem once and build the answer from smaller ones.',
    prerequisites: ['dsa-backtracking'],
    visualizer: 'Table fill',
    engineeringUse: 'Mainly interviews',
  },
  {
    id: 'dsa-dp-2d', track: 'dsa', phase: 4, week: 14, hours: 6, status: P,
    title: '2D dynamic programming and knapsack',
    summary: 'Fill a grid of subproblems: two strings, or items against a budget.',
    prerequisites: ['dsa-dp-1d'],
    visualizer: 'Grid fill',
    engineeringUse: 'Choosing items within a budget',
  },
  {
    id: 'dsa-greedy', track: 'dsa', phase: 5, week: 16, hours: 4, status: P,
    title: 'Greedy',
    summary: 'Take the best local choice, and prove it is safe before trusting it.',
    prerequisites: ['dsa-heap'],
    visualizer: 'Step choice',
    engineeringUse: 'Simple warehouse allocation, and where greedy fails',
  },
  {
    id: 'dsa-intervals', track: 'dsa', phase: 5, week: 17, hours: 3, status: P,
    title: 'Intervals',
    summary: 'Sort by start, then merge, insert or count overlaps.',
    prerequisites: ['dsa-greedy'],
    visualizer: 'Timeline merge',
    engineeringUse: 'Overlapping promotion dates',
  },
  {
    id: 'dsa-bits-math', track: 'dsa', phase: 6, week: 18, hours: 3, status: P,
    title: 'Bits and maths',
    summary: 'Bit masks, XOR tricks, and the number theory interviews still ask.',
    prerequisites: ['dsa-complexity'],
    visualizer: 'Bit grid',
    engineeringUse: 'Feature flags and permissions',
  },
];

export const lessons: readonly Lesson[] = [...mainLessons, ...dsaLessons];

/** The 6-week interview route. It is only an ordered list of lesson IDs. */
export const fastPath: readonly FastPathWeek[] = [
  {
    week: 1,
    focus: 'Collections and concurrency',
    main: ['java-collections', 'java-concurrency'],
    dsa: ['dsa-arrays-hashing', 'dsa-two-pointers'],
  },
  {
    week: 2,
    focus: 'JVM and Spring internals',
    main: ['java-jvm', 'spring-core'],
    dsa: ['dsa-sliding-window', 'dsa-stack'],
  },
  {
    week: 3,
    focus: 'SQL, transactions and caching',
    main: ['data-sql', 'data-transactions', 'spring-caching'],
    dsa: ['dsa-binary-search', 'dsa-linked-list'],
  },
  {
    week: 4,
    focus: 'Kafka and resilience',
    main: ['kafka-basics', 'resilience'],
    dsa: ['dsa-trees', 'dsa-heap'],
  },
  {
    week: 5,
    focus: 'System design',
    main: ['design-method', 'design-cases'],
    dsa: ['dsa-graphs', 'dsa-backtracking'],
  },
  {
    week: 6,
    focus: 'Spring AI overview and mock interviews',
    main: ['ai-spring-ai', 'interview-java', 'interview-design', 'interview-behavioural'],
    dsa: ['dsa-dp-1d', 'dsa-intervals'],
  },
];

// ---------------------------------------------------------------------------
// Lookups. Keep these small and pure: islands, pages and scripts all use them.
// ---------------------------------------------------------------------------

const byId = new Map(lessons.map((lesson) => [lesson.id, lesson]));

export function getLesson(id: string): Lesson | undefined {
  return byId.get(id);
}

export function requireLesson(id: string): Lesson {
  const lesson = byId.get(id);
  if (!lesson) throw new Error(`Unknown lesson ID: ${id}`);
  return lesson;
}

export function getPhase(number: PhaseNumber): Phase {
  const phase = phases.find((p) => p.number === number);
  if (!phase) throw new Error(`Unknown phase: ${number}`);
  return phase;
}

export function lessonsInTrack(track: Track): Lesson[] {
  return lessons.filter((lesson) => lesson.track === track);
}

export function lessonsInPhase(phase: PhaseNumber, track?: Track): Lesson[] {
  return lessons.filter((l) => l.phase === phase && (track === undefined || l.track === track));
}

export function isPublished(lesson: Lesson): boolean {
  return lesson.status === 'published';
}

/** Path of a lesson relative to the site root, without the base path. */
export function lessonPath(lesson: Pick<Lesson, 'id' | 'track'>): string {
  return lesson.track === 'main' ? `/learn/${lesson.id}/` : `/dsa/${lesson.id}/`;
}

/** Content collection entry ID for a lesson (its MDX file path without extension). */
export function lessonEntryId(lesson: Pick<Lesson, 'id' | 'track'>): string {
  return lesson.track === 'main' ? `learn/${lesson.id}` : `dsa/${lesson.id}`;
}

/** Find the lesson that owns a content entry ID such as "dsa/dsa-sliding-window". */
export function lessonFromEntryId(entryId: string): Lesson | undefined {
  const match = /^(learn|dsa)\/([a-z0-9-]+)$/.exec(entryId);
  if (!match) return undefined;
  const lesson = byId.get(match[2] ?? '');
  if (!lesson) return undefined;
  return lessonEntryId(lesson) === entryId ? lesson : undefined;
}

export function fastPathLessonIds(): string[] {
  return fastPath.flatMap((week) => [...week.main, ...week.dsa]);
}

/** Hours of lessons in one fast-path week, from each lesson's own estimate. */
export function fastPathWeekHours(week: FastPathWeek): number {
  return [...week.main, ...week.dsa].reduce((sum, id) => sum + requireLesson(id).hours, 0);
}
