/**
 * Revision scheduling on local calendar dates.
 *
 * A finished lesson or problem comes back after 1, 3, 7, 21 and then 60 days.
 * Each gap is counted from the day it was last reviewed. "Struggled" sends it
 * back to the 1-day gap. After the 60-day review it leaves the queue.
 *
 * Dates are plain "YYYY-MM-DD" strings in the learner's own time zone. Never
 * use toISOString() for them: it is UTC, which is a day behind in India
 * between midnight and 05:30.
 */

/** A calendar date in the learner's time zone, formatted YYYY-MM-DD. */
export type LocalDate = string;

export const REVISION_INTERVALS: readonly number[] = [1, 3, 7, 21, 60];

/** Stage reached after the last scheduled review: nothing more is due. */
export const MASTERED_STAGE = REVISION_INTERVALS.length;

const DATE_PATTERN = /^(\d{4})-(\d{2})-(\d{2})$/;
const MS_PER_DAY = 86_400_000;

function pad(value: number, width = 2): string {
  return String(value).padStart(width, '0');
}

/** Today's date in the time zone of the given clock (the browser's, by default). */
export function toLocalDate(date: Date = new Date()): LocalDate {
  return `${pad(date.getFullYear(), 4)}-${pad(date.getMonth() + 1)}-${pad(date.getDate())}`;
}

export function isLocalDate(value: unknown): value is LocalDate {
  if (typeof value !== 'string') return false;
  const match = DATE_PATTERN.exec(value);
  if (!match) return false;
  const [year, month, day] = [Number(match[1]), Number(match[2]), Number(match[3])];
  const check = new Date(Date.UTC(year, month - 1, day));
  return (
    check.getUTCFullYear() === year && check.getUTCMonth() === month - 1 && check.getUTCDate() === day
  );
}

/** Day number since 1970-01-01, using pure calendar arithmetic (no time zones). */
function dayNumber(date: LocalDate): number {
  if (!isLocalDate(date)) throw new Error(`Not a valid date: ${date}`);
  const [year, month, day] = date.split('-').map(Number) as [number, number, number];
  return Date.UTC(year, month - 1, day) / MS_PER_DAY;
}

function fromDayNumber(days: number): LocalDate {
  const d = new Date(days * MS_PER_DAY);
  return `${pad(d.getUTCFullYear(), 4)}-${pad(d.getUTCMonth() + 1)}-${pad(d.getUTCDate())}`;
}

export function addDays(date: LocalDate, days: number): LocalDate {
  return fromDayNumber(dayNumber(date) + days);
}

/** Whole days from `from` to `to`. Positive when `to` is later. */
export function daysBetween(from: LocalDate, to: LocalDate): number {
  return dayNumber(to) - dayNumber(from);
}

export function compareDates(a: LocalDate, b: LocalDate): number {
  return dayNumber(a) - dayNumber(b);
}

export interface Schedule {
  stage: number;
  dueOn: LocalDate | null;
}

/** Schedule for an item that was just finished, or that the learner struggled with. */
export function restart(today: LocalDate): Schedule {
  return { stage: 0, dueOn: addDays(today, REVISION_INTERVALS[0] ?? 1) };
}

/** Schedule after a successful review at `stage`. */
export function advance(stage: number, today: LocalDate): Schedule {
  const next = stage + 1;
  const gap = REVISION_INTERVALS[next];
  if (gap === undefined) return { stage: MASTERED_STAGE, dueOn: null };
  return { stage: next, dueOn: addDays(today, gap) };
}

export function isDue(dueOn: LocalDate | null, today: LocalDate): boolean {
  return dueOn !== null && compareDates(dueOn, today) <= 0;
}

/** Short human text such as "today", "tomorrow", "in 3 days" or "2 days ago". */
export function describeDue(dueOn: LocalDate | null, today: LocalDate): string {
  if (dueOn === null) return 'no more reviews';
  const diff = daysBetween(today, dueOn);
  if (diff === 0) return 'today';
  if (diff === 1) return 'tomorrow';
  if (diff === -1) return 'yesterday';
  return diff > 0 ? `in ${diff} days` : `${-diff} days ago`;
}
