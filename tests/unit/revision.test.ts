import { describe, expect, it } from 'vitest';
import {
  MASTERED_STAGE,
  REVISION_INTERVALS,
  addDays,
  advance,
  compareDates,
  daysBetween,
  describeDue,
  isDue,
  isLocalDate,
  restart,
  toLocalDate,
} from '../../src/lib/revision.ts';

describe('local dates', () => {
  it('uses the local calendar day, not the UTC one', () => {
    // 00:30 in India on 11 March is still 10 March in UTC.
    const justAfterMidnightInIndia = new Date('2026-03-10T19:00:00Z');
    expect(justAfterMidnightInIndia.toISOString().slice(0, 10)).toBe('2026-03-10');
    expect(toLocalDate(justAfterMidnightInIndia)).toBe('2026-03-11');
  });

  it('validates real calendar dates only', () => {
    expect(isLocalDate('2026-12-24')).toBe(true);
    expect(isLocalDate('2028-02-29')).toBe(true);
    expect(isLocalDate('2026-02-29')).toBe(false);
    expect(isLocalDate('2026-13-01')).toBe(false);
    expect(isLocalDate('2026-1-01')).toBe(false);
    expect(isLocalDate(20261224)).toBe(false);
    expect(isLocalDate(null)).toBe(false);
  });

  it('adds days across month, year and leap-day boundaries', () => {
    expect(addDays('2026-12-31', 1)).toBe('2027-01-01');
    expect(addDays('2028-02-28', 1)).toBe('2028-02-29');
    expect(addDays('2027-02-28', 1)).toBe('2027-03-01');
    expect(addDays('2026-03-01', -1)).toBe('2026-02-28');
    expect(addDays('2026-01-01', 60)).toBe('2026-03-02');
  });

  it('counts whole days between dates', () => {
    expect(daysBetween('2026-12-24', '2026-12-25')).toBe(1);
    expect(daysBetween('2026-12-25', '2026-12-24')).toBe(-1);
    expect(daysBetween('2026-01-01', '2027-01-01')).toBe(365);
    expect(compareDates('2026-01-02', '2026-01-01')).toBeGreaterThan(0);
  });

  it('rejects invalid input instead of guessing', () => {
    expect(() => addDays('24/12/2026', 1)).toThrow();
  });
});

describe('revision schedule', () => {
  it('uses 1, 3, 7, 21 and 60 day gaps', () => {
    expect(REVISION_INTERVALS).toEqual([1, 3, 7, 21, 60]);
  });

  it('brings a finished item back the next day', () => {
    expect(restart('2026-12-24')).toEqual({ stage: 0, dueOn: '2026-12-25' });
  });

  it('walks through every gap, counted from each review, then stops', () => {
    let day = '2026-01-01';
    let schedule = restart(day);
    const gaps: number[] = [];
    while (schedule.dueOn !== null) {
      gaps.push(daysBetween(day, schedule.dueOn));
      day = schedule.dueOn;
      schedule = advance(schedule.stage, day);
    }
    expect(gaps).toEqual([1, 3, 7, 21, 60]);
    expect(schedule.stage).toBe(MASTERED_STAGE);
  });

  it('counts the gap from the day of a late review', () => {
    // Due on the 2nd, reviewed on the 5th: the 3-day gap starts on the 5th.
    expect(advance(0, '2026-01-05')).toEqual({ stage: 1, dueOn: '2026-01-08' });
  });

  it('treats overdue items as due and future items as not due', () => {
    expect(isDue('2026-12-24', '2026-12-24')).toBe(true);
    expect(isDue('2026-12-20', '2026-12-24')).toBe(true);
    expect(isDue('2026-12-25', '2026-12-24')).toBe(false);
    expect(isDue(null, '2026-12-24')).toBe(false);
  });

  it('describes due dates in words', () => {
    expect(describeDue('2026-12-24', '2026-12-24')).toBe('today');
    expect(describeDue('2026-12-25', '2026-12-24')).toBe('tomorrow');
    expect(describeDue('2026-12-23', '2026-12-24')).toBe('yesterday');
    expect(describeDue('2026-12-31', '2026-12-24')).toBe('in 7 days');
    expect(describeDue('2026-12-20', '2026-12-24')).toBe('4 days ago');
    expect(describeDue(null, '2026-12-24')).toBe('no more reviews');
  });
});
