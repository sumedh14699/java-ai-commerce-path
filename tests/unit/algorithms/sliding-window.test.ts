import { describe, expect, it } from 'vitest';
import { slidingWindow, traceFixed, traceRate, traceUnique } from '../../../src/lib/algorithms/sliding-window.ts';
import { expectWellFormed } from './trace-checks.ts';

// Same cases as SlidingWindowTest.java and SlidingWindowRateLimiterTest.java.

describe('fixed window', () => {
  const cases: Array<[number[], number, number]> = [
    [[4, 2, 12, 3, 8, 1, 9, 7], 3, 23],
    [[5], 1, 5],
    [[-3, -1, -4, -1, -5], 2, -4],
    [[2, 2, 2, 2], 2, 4],
    [[1, 2, 3], 3, 6],
  ];
  it.each(cases)('max sum of %j with k=%i is %i', (values, k, expected) => {
    const trace = traceFixed(values, k);
    expect(trace.result.best).toBe(expected);
    expectWellFormed(trace, slidingWindow.pseudocode({ mode: 'fixed', values, k }).length);
  });

  it('reports where the best window starts', () => {
    expect(traceFixed([4, 2, 12, 3, 8, 1, 9, 7], 3).result.start).toBe(2);
  });

  it('rejects impossible window sizes', () => {
    expect(() => traceFixed([], 1)).toThrow();
    expect(() => traceFixed([1, 2], 0)).toThrow();
    expect(() => traceFixed([1, 2], 3)).toThrow();
  });

  it('agrees with brute force on random input', () => {
    let seed = 42;
    const rand = () => (seed = (seed * 1103515245 + 12345) % 2147483648) / 2147483648;
    for (let trial = 0; trial < 200; trial++) {
      const values = Array.from({ length: 1 + Math.floor(rand() * 16) }, () => Math.floor(rand() * 41) - 20);
      const k = 1 + Math.floor(rand() * values.length);
      let brute = -Infinity;
      for (let s = 0; s + k <= values.length; s++) brute = Math.max(brute, values.slice(s, s + k).reduce((a, b) => a + b, 0));
      expect(traceFixed(values, k).result.best).toBe(brute);
    }
  });
});

describe('longest run without a repeat', () => {
  const cases: Array<[string, number]> = [
    ['', 0],
    ['a', 1],
    ['abcabcbb', 3],
    ['pwwkew', 3],
    ['dvdf', 3],
    ['aaaa', 1],
    ['abba', 2],
    ['\u{1F600}a\u{1F600}', 2],
  ];
  it.each(cases)('"%s" -> %i', (text, expected) => {
    const trace = traceUnique(text);
    expect(trace.result.length).toBe(expected);
    expectWellFormed(trace, slidingWindow.pseudocode({ mode: 'unique', text }).length);
  });

  it('handles long text', () => {
    expect(traceUnique('abcdefghij'.repeat(2)).result.length).toBe(10);
  });
});

describe('rate limiter', () => {
  it('allows up to the limit, then rejects', () => {
    const trace = traceRate([1, 2, 3, 3, 5, 8, 9, 9, 10], 5, 3);
    expect(trace.result).toEqual([true, true, true, false, false, true, true, true, false]);
    expectWellFormed(trace, slidingWindow.pseudocode({ mode: 'rate', times: [], window: 1, limit: 1 }).length);
  });

  it('handles no requests and one request', () => {
    expect(traceRate([], 5, 3).result).toEqual([]);
    expect(traceRate([42], 5, 1).result).toEqual([true]);
  });

  it('treats the window as open at the start', () => {
    expect(traceRate([0, 5], 5, 1).result).toEqual([true, true]);
    expect(traceRate([0, 4], 5, 1).result).toEqual([true, false]);
  });

  it('handles many requests at the same instant', () => {
    expect(traceRate([7, 7, 7, 7], 10, 2).result).toEqual([true, true, false, false]);
  });
});

describe('input parsing', () => {
  it('accepts the defaults and every preset', () => {
    expect(slidingWindow.parse(slidingWindow.defaults).ok).toBe(true);
    for (const preset of slidingWindow.presets) {
      const parsed = slidingWindow.parse({ ...slidingWindow.defaults, ...preset.values });
      expect(parsed.ok, preset.label).toBe(true);
      if (parsed.ok) expect(slidingWindow.run(parsed.input).steps.length).toBeGreaterThan(0);
    }
  });

  it('explains bad input', () => {
    const bad = (values: Record<string, string>) => slidingWindow.parse({ ...slidingWindow.defaults, ...values });
    expect(bad({ mode: 'fixed', values: '1, x' })).toMatchObject({ ok: false });
    expect(bad({ mode: 'fixed', values: '1, 2', k: '3' })).toMatchObject({ ok: false });
    expect(bad({ mode: 'fixed', values: '' })).toMatchObject({ ok: false });
    expect(bad({ mode: 'unique', text: 'x'.repeat(21) })).toMatchObject({ ok: false });
    expect(bad({ mode: 'rate', times: '5, 1' })).toMatchObject({ ok: false });
    expect(bad({ mode: 'rate', limit: '0' })).toMatchObject({ ok: false });
  });
});
