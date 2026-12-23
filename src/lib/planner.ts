/**
 * Decides what to study next. Pure functions over curriculum data and saved
 * progress, shared by the home page and tests.
 */
import {
  fastPath,
  lessons,
  phases,
  requireLesson,
  type Lesson,
  type PhaseNumber,
  type Track,
} from '../data/curriculum.ts';
import { problems } from '../data/problems.ts';
import { dueItems, type DueItem, type ProgressData, type Route } from './progress.ts';
import type { LocalDate } from './revision.ts';

/** Published lessons of a track, in the order of the chosen route. */
export function routeLessons(track: Track, route: Route): Lesson[] {
  if (route === 'fast-path') {
    const ids = fastPath.flatMap((week) => (track === 'main' ? week.main : week.dsa));
    return ids.map(requireLesson).filter((l) => l.status === 'published');
  }
  return lessons.filter((l) => l.track === track && l.status === 'published');
}

/** The first lesson on the route that is not done yet, if any. */
export function nextLesson(data: ProgressData, track: Track, route: Route): Lesson | undefined {
  return routeLessons(track, route).find((l) => data.items[l.id] === undefined);
}

export interface TrackSummary {
  track: Track;
  done: number;
  published: number;
  total: number;
}

export function trackSummary(data: ProgressData, track: Track): TrackSummary {
  const all = lessons.filter((l) => l.track === track);
  const published = all.filter((l) => l.status === 'published');
  return {
    track,
    done: published.filter((l) => data.items[l.id] !== undefined).length,
    published: published.length,
    total: all.length,
  };
}

export interface PhaseSummary {
  phase: PhaseNumber;
  title: string;
  done: number;
  published: number;
  total: number;
}

export function phaseSummaries(data: ProgressData): PhaseSummary[] {
  return phases.map((phase) => {
    const inPhase = lessons.filter((l) => l.phase === phase.number);
    const published = inPhase.filter((l) => l.status === 'published');
    return {
      phase: phase.number,
      title: phase.title,
      done: published.filter((l) => data.items[l.id] !== undefined).length,
      published: published.length,
      total: inPhase.length,
    };
  });
}

export interface DueEntry extends DueItem {
  title: string;
  href: string;
  external: boolean;
  detail: string;
}

/** Everything due, with a title and link for display. Unknown IDs are skipped. */
export function describeDueItems(
  data: ProgressData,
  today: LocalDate,
  hrefForLesson: (lesson: Lesson) => string,
): DueEntry[] {
  const result: DueEntry[] = [];
  for (const item of dueItems(data, today)) {
    if (item.record.kind === 'lesson') {
      const lesson = lessons.find((l) => l.id === item.id);
      if (!lesson) continue;
      result.push({
        ...item,
        title: lesson.title,
        href: hrefForLesson(lesson),
        external: false,
        detail: lesson.track === 'main' ? 'Main-track lesson' : 'DSA pattern',
      });
    } else {
      const problem = problems.find((p) => p.id === item.id);
      if (!problem) continue;
      result.push({
        ...item,
        title: problem.title,
        href: problem.url,
        external: true,
        detail: `${problem.difficulty[0]?.toUpperCase()}${problem.difficulty.slice(1)} problem`,
      });
    }
  }
  return result;
}

/** IDs that saved progress may refer to: every lesson and every problem. */
export function knownItemIds(): Set<string> {
  return new Set([...lessons.map((l) => l.id), ...problems.map((p) => p.id)]);
}
