/**
 * When a lesson's facts are due for another check against the official
 * documentation.
 *
 * Fast-moving topics are due 90 days after their lastVerified date: the AI
 * libraries, MCP, agentic commerce protocols and Cloud Run. Everything else
 * is due after 365 days. Which lessons count as fast-moving is a judgement
 * call; move an ID between the lists as a topic settles or speeds up.
 */
import { daysBetween, type LocalDate } from './revision.ts';

export const FAST_MOVING_DAYS = 90;
export const STEADY_DAYS = 365;

export const FAST_MOVING: ReadonlySet<string> = new Set([
  'cloud-gcp',
  'ai-llm-basics',
  'ai-spring-ai',
  'ai-langchain4j',
  'ai-rag',
  'ai-tools',
  'ai-mcp',
  'ai-evals',
  'ai-security',
  'commerce-agentic',
  'capstone-agent',
  'capstone-evals',
  'capstone-deploy',
]);

export interface Freshness {
  id: string;
  lastVerified: LocalDate;
  /** Whole days since lastVerified. */
  ageDays: number;
  limitDays: number;
  due: boolean;
}

export function freshness(id: string, lastVerified: LocalDate, today: LocalDate): Freshness {
  const limitDays = FAST_MOVING.has(id) ? FAST_MOVING_DAYS : STEADY_DAYS;
  const ageDays = daysBetween(lastVerified, today);
  return { id, lastVerified, ageDays, limitDays, due: ageDays > limitDays };
}

/** The lastVerified date in a page's frontmatter, or null if it has none. */
export function lastVerifiedIn(source: string): LocalDate | null {
  const frontmatter = /^---\r?\n([\s\S]*?)\r?\n---/.exec(source)?.[1] ?? '';
  return /^lastVerified:\s*(\d{4}-\d{2}-\d{2})\s*$/m.exec(frontmatter)?.[1] ?? null;
}
