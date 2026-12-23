/**
 * The practice ladder for every DSA pattern: 2 easy, 3 medium and 1 hard.
 *
 * Entries hold only a title, difficulty, pattern hint and external link.
 * Never copy problem statements, editorials or paid content. Every link was
 * checked to point at the named, free problem; see `checked`.
 *
 * Problem IDs are saved in progress data, so never rename one.
 */
import type { LocalDate } from '../lib/revision.ts';

export type Difficulty = 'easy' | 'medium' | 'hard';

export interface Problem {
  /** Stable ID, "lc-" plus the LeetCode slug. */
  id: string;
  title: string;
  difficulty: Difficulty;
  /** DSA lesson ID this problem practises. */
  pattern: string;
  /** A nudge towards the idea, not the solution. */
  hint: string;
  url: string;
  checked: LocalDate;
}

export const DIFFICULTY_ORDER: readonly Difficulty[] = ['easy', 'medium', 'hard'];
export const LADDER_SHAPE: Readonly<Record<Difficulty, number>> = { easy: 2, medium: 3, hard: 1 };

function lc(
  slug: string,
  title: string,
  difficulty: Difficulty,
  pattern: string,
  hint: string,
  checked: LocalDate,
): Problem {
  return { id: `lc-${slug}`, title, difficulty, pattern, hint, url: `https://leetcode.com/problems/${slug}/`, checked };
}

export const problems: readonly Problem[] = [];

// Keep `lc` referenced while the list is being filled in, so strict builds pass.
void lc;

export function problemsForPattern(pattern: string): Problem[] {
  return problems
    .filter((p) => p.pattern === pattern)
    .sort((a, b) => DIFFICULTY_ORDER.indexOf(a.difficulty) - DIFFICULTY_ORDER.indexOf(b.difficulty));
}

const byId = new Map(problems.map((p) => [p.id, p]));

export function getProblem(id: string): Problem | undefined {
  return byId.get(id);
}
