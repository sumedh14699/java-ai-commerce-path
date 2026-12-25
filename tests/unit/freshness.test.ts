import { describe, expect, it } from 'vitest';
import { lessons } from '../../src/data/curriculum.ts';
import {
  FAST_MOVING,
  FAST_MOVING_DAYS,
  STEADY_DAYS,
  freshness,
  lastVerifiedIn,
} from '../../src/lib/freshness.ts';

describe('freshness', () => {
  it('gives fast-moving lessons 90 days and the rest 365', () => {
    expect(freshness('ai-mcp', '2026-01-01', '2026-04-01').limitDays).toBe(FAST_MOVING_DAYS);
    expect(freshness('java-collections', '2026-01-01', '2026-04-01').limitDays).toBe(STEADY_DAYS);
  });

  it('is due only after the limit has passed, counted in calendar days', () => {
    // 2026-01-01 + 90 days = 2026-04-01.
    expect(freshness('ai-mcp', '2026-01-01', '2026-04-01')).toMatchObject({ ageDays: 90, due: false });
    expect(freshness('ai-mcp', '2026-01-01', '2026-04-02')).toMatchObject({ ageDays: 91, due: true });
    expect(freshness('java-jvm', '2026-01-01', '2027-01-01')).toMatchObject({ ageDays: 365, due: false });
    expect(freshness('java-jvm', '2026-01-01', '2027-01-02').due).toBe(true);
  });

  it('lists only lesson IDs that exist', () => {
    const ids = new Set(lessons.map((l) => l.id));
    for (const id of FAST_MOVING) expect(ids.has(id), id).toBe(true);
  });

  it('reads lastVerified from frontmatter only', () => {
    const page = '---\ntitle: X\nlastVerified: 2026-12-24\n---\n\nlastVerified: 2020-01-01\n';
    expect(lastVerifiedIn(page)).toBe('2026-12-24');
    expect(lastVerifiedIn('---\ntitle: X\n---\n\nlastVerified: 2020-01-01\n')).toBeNull();
    expect(lastVerifiedIn('no frontmatter')).toBeNull();
  });
});
