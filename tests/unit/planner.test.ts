import { describe, expect, it } from 'vitest';
import { lessons, type Lesson } from '../../src/data/curriculum.ts';
import { problems } from '../../src/data/problems.ts';
import {
  describeDueItems,
  nextLesson,
  revisionSummary,
  routeLessons,
  upcomingItems,
} from '../../src/lib/planner.ts';
import { emptyProgress, markDone, review, type ProgressData } from '../../src/lib/progress.ts';

const href = (l: Lesson) => `/x/${l.id}/`;
const DAY = '2026-03-10';
const problem = problems.find((p) => p.pattern === 'dsa-sliding-window');
if (!problem) throw new Error('no sliding window problem');

function seeded(): ProgressData {
  let data = emptyProgress();
  data = markDone(data, 'java-collections', 'lesson', '2026-03-09'); // due 03-10: due today
  data = markDone(data, problem!.id, 'problem', '2026-03-05'); // due 03-06: overdue
  data = markDone(data, 'dsa-sliding-window', 'lesson', DAY); // due 03-11: tomorrow
  return data;
}

describe('describeDueItems', () => {
  it('lists overdue items first, with titles and links', () => {
    const due = describeDueItems(seeded(), DAY, href);
    expect(due.map((d) => d.id)).toEqual([problem.id, 'java-collections']);
    expect(due[0]).toMatchObject({ title: problem.title, href: problem.url, external: true });
    expect(due[0]?.detail).toMatch(/problem · Sliding window$/);
    expect(due[1]).toMatchObject({ title: 'Java collections', href: '/x/java-collections/', external: false });
  });

  it('skips IDs it does not know', () => {
    const data = markDone(emptyProgress(), 'lesson-that-was-removed', 'lesson', '2026-01-01');
    expect(describeDueItems(data, DAY, href)).toEqual([]);
  });

  it('returns nothing for empty progress', () => {
    expect(describeDueItems(emptyProgress(), DAY, href)).toEqual([]);
  });
});

describe('upcomingItems', () => {
  it('lists items due after today and within the window, soonest first', () => {
    const data = review(seeded(), 'java-collections', 'lesson', 'good', DAY); // stage 1: due in 3 days
    const soon = upcomingItems(data, DAY, 7, href);
    expect(soon.map((d) => [d.id, d.record.dueOn])).toEqual([
      ['dsa-sliding-window', '2026-03-11'],
      ['java-collections', '2026-03-13'],
    ]);
    expect(upcomingItems(data, DAY, 1, href).map((d) => d.id)).toEqual(['dsa-sliding-window']);
  });

  it('never includes items due today or mastered', () => {
    let data = markDone(emptyProgress(), 'java-collections', 'lesson', '2026-01-01');
    for (const day of ['2026-01-02', '2026-01-05', '2026-01-12', '2026-02-02', '2026-04-03']) {
      data = review(data, 'java-collections', 'lesson', 'good', day);
    }
    expect(data.items['java-collections']?.dueOn).toBeNull();
    expect(upcomingItems(data, DAY, 365, href)).toEqual([]);
    expect(upcomingItems(seeded(), DAY, 7, href).map((d) => d.id)).not.toContain('java-collections');
  });
});

describe('revisionSummary', () => {
  it('counts tracked, due, mastered and struggled items', () => {
    let data = seeded();
    data = review(data, 'dsa-sliding-window', 'lesson', 'struggled', DAY);
    expect(revisionSummary(data, DAY)).toEqual({ tracked: 3, due: 2, mastered: 0, struggled: 1 });
  });

  it('ignores unknown IDs', () => {
    const data = markDone(emptyProgress(), 'not-a-real-id', 'problem', DAY);
    expect(revisionSummary(data, DAY).tracked).toBe(0);
  });
});

describe('nextLesson', () => {
  it('picks the first unfinished published lesson of the route', () => {
    const published = lessons.filter((l) => l.status === 'published' && l.track === 'main');
    const first = routeLessons('main', 'standard')[0];
    expect(first?.id).toBe(published[0]?.id);
    const done = markDone(emptyProgress(), first?.id ?? '', 'lesson', DAY);
    expect(nextLesson(done, 'main', 'standard')?.id).toBe(routeLessons('main', 'standard')[1]?.id);
  });
});
