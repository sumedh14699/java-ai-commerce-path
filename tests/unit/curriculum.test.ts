import { describe, expect, it } from 'vitest';
import {
  fastPath,
  fastPathWeekHours,
  getLesson,
  lessonEntryId,
  lessonFromEntryId,
  lessonPath,
  lessons,
  lessonsInPhase,
  phases,
} from '../../src/data/curriculum.ts';
import { buildSidebar } from '../../src/data/sidebar.ts';

// The IDs from AGENTS.md section 3. They appear in URLs and saved progress,
// so this list must never shrink or change spelling.
const SPEC_MAIN = [
  'java-modern-syntax', 'java-collections', 'java-streams', 'java-concurrency', 'java-jvm', 'java-testing',
  'spring-core', 'spring-rest', 'data-sql', 'data-transactions', 'data-jpa', 'spring-caching', 'spring-security',
  'kafka-basics', 'kafka-patterns', 'resilience', 'observability', 'design-method', 'design-cases', 'cloud-gcp',
  'ai-llm-basics', 'ai-spring-ai', 'ai-langchain4j', 'ai-rag', 'ai-tools', 'ai-mcp', 'ai-evals', 'ai-security',
  'commerce-catalogue', 'commerce-pricing', 'commerce-cart-inventory', 'commerce-orders', 'commerce-hybris-map',
  'commerce-agentic',
  'capstone-brief', 'capstone-api', 'capstone-agent', 'capstone-evals', 'capstone-deploy',
  'interview-java', 'interview-design', 'interview-behavioural', 'interview-resume',
];
const SPEC_DSA = [
  'dsa-complexity', 'dsa-arrays-hashing', 'dsa-two-pointers', 'dsa-sliding-window', 'dsa-stack', 'dsa-binary-search',
  'dsa-linked-list', 'dsa-trees', 'dsa-tries', 'dsa-heap', 'dsa-backtracking', 'dsa-graphs', 'dsa-graphs-advanced',
  'dsa-dp-1d', 'dsa-dp-2d', 'dsa-greedy', 'dsa-intervals', 'dsa-bits-math',
];

describe('curriculum', () => {
  it('contains exactly the lesson IDs from the specification', () => {
    expect(lessons.filter((l) => l.track === 'main').map((l) => l.id).sort()).toEqual([...SPEC_MAIN].sort());
    expect(lessons.filter((l) => l.track === 'dsa').map((l) => l.id)).toEqual(SPEC_DSA);
  });

  it('puts DSA patterns in the specified phases', () => {
    const phaseOf = (id: string) => getLesson(id)?.phase;
    expect(phaseOf('dsa-sliding-window')).toBe(1);
    expect(phaseOf('dsa-trees')).toBe(2);
    expect(phaseOf('dsa-graphs')).toBe(3);
    expect(phaseOf('dsa-dp-2d')).toBe(4);
    expect(phaseOf('dsa-intervals')).toBe(5);
    expect(phaseOf('dsa-bits-math')).toBe(6);
  });

  it('covers 20 weeks in six phases with no gaps', () => {
    expect(phases.map((p) => p.weeks)).toEqual([
      [1, 3],
      [4, 7],
      [8, 11],
      [12, 15],
      [16, 17],
      [18, 20],
    ]);
    for (const phase of phases) expect(lessonsInPhase(phase.number).length).toBeGreaterThan(0);
  });

  it('keeps study order within each track in week order', () => {
    for (const track of ['main', 'dsa'] as const) {
      const weeks = lessons.filter((l) => l.track === track).map((l) => l.week);
      expect(weeks).toEqual([...weeks].sort((a, b) => a - b));
    }
  });

  it('lists only prerequisites that come earlier in the plan', () => {
    for (const lesson of lessons) {
      for (const id of lesson.prerequisites) {
        const pre = getLesson(id);
        expect(pre, `${lesson.id} -> ${id}`).toBeDefined();
        expect(pre!.week, `${lesson.id} -> ${id}`).toBeLessThanOrEqual(lesson.week);
      }
    }
  });

  it('builds the fast path from six weeks of existing lessons', () => {
    expect(fastPath.map((w) => w.week)).toEqual([1, 2, 3, 4, 5, 6]);
    for (const week of fastPath) {
      for (const id of week.main) expect(getLesson(id)?.track).toBe('main');
      for (const id of week.dsa) expect(getLesson(id)?.track).toBe('dsa');
    }
  });

  it('adds up the hours of each fast-path week from its lessons', () => {
    const week = { week: 1, focus: 'test', main: ['java-collections'], dsa: ['dsa-sliding-window'] };
    expect(fastPathWeekHours(week)).toBe(getLesson('java-collections')!.hours + getLesson('dsa-sliding-window')!.hours);
    for (const w of fastPath) expect(fastPathWeekHours(w)).toBeGreaterThan(0);
  });

  it('maps lessons to URLs and content entries both ways', () => {
    const main = getLesson('java-collections')!;
    const dsa = getLesson('dsa-sliding-window')!;
    expect(lessonPath(main)).toBe('/learn/java-collections/');
    expect(lessonPath(dsa)).toBe('/dsa/dsa-sliding-window/');
    expect(lessonFromEntryId(lessonEntryId(main))).toBe(main);
    expect(lessonFromEntryId(lessonEntryId(dsa))).toBe(dsa);
    expect(lessonFromEntryId('learn/dsa-sliding-window')).toBeUndefined();
    expect(lessonFromEntryId('roadmap')).toBeUndefined();
  });
});

describe('sidebar', () => {
  it('lists only published lessons, in curriculum order', () => {
    const slugs = JSON.stringify(buildSidebar());
    for (const lesson of lessons) {
      const listed = slugs.includes(`"${lessonEntryId(lesson)}"`);
      expect(listed, lesson.id).toBe(lesson.status === 'published');
    }
  });

  it('starts with the site pages', () => {
    const first = buildSidebar()[0];
    expect(first && 'label' in first ? first.label : '').toBe('Start here');
  });
});
