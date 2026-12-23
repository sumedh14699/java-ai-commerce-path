import { describe, expect, it } from 'vitest';
import { traceDedupe, traceMerge, tracePairSum, twoPointers } from '../../../src/lib/algorithms/two-pointers.ts';
import { expectWellFormed } from './trace-checks.ts';

// Same cases as TwoPointersTest.java and PriceListMergerTest.java.

describe('pair sum', () => {
  const cases: Array<[number[], number, [number, number] | null]> = [
    [[1, 3, 4, 6, 8, 11], 10, [2, 3]],
    [[], 5, null],
    [[5], 10, null],
    [[1, 2, 3], 100, null],
    [[2, 2, 2], 4, [0, 2]],
    [[-5, -2, 0, 3, 7], 1, [1, 3]],
  ];
  it.each(cases)('%j with target %i gives %j', (values, target, expected) => {
    const trace = tracePairSum(values, target);
    expect(trace.result).toEqual(expected);
    expectWellFormed(trace, twoPointers.pseudocode({ mode: 'pair-sum', values, target }).length);
  });

  it('agrees with brute force on random sorted input', () => {
    let seed = 9;
    const rand = () => (seed = (seed * 1103515245 + 12345) % 2147483648) / 2147483648;
    for (let trial = 0; trial < 300; trial++) {
      const values = Array.from({ length: Math.floor(rand() * 12) }, () => Math.floor(rand() * 41) - 20).sort((a, b) => a - b);
      const target = Math.floor(rand() * 41) - 20;
      let exists = false;
      for (let i = 0; i < values.length; i++) for (let j = i + 1; j < values.length; j++) if ((values[i] ?? 0) + (values[j] ?? 0) === target) exists = true;
      const pair = tracePairSum(values, target).result;
      expect(pair !== null).toBe(exists);
    }
  });
});

describe('dedupe', () => {
  it.each([
    [[1, 1, 2, 3, 3, 3, 7], [1, 2, 3, 7]],
    [[], []],
    [[4], [4]],
    [[9, 9, 9, 9], [9]],
  ])('%j keeps %j', (values, expected) => {
    const trace = traceDedupe(values);
    expect(trace.result).toEqual(expected);
    expectWellFormed(trace, twoPointers.pseudocode({ mode: 'dedupe', values }).length);
  });

  it('does not change its input', () => {
    const values = [1, 1, 2];
    traceDedupe(values);
    expect(values).toEqual([1, 1, 2]);
  });
});

describe('merge price lists', () => {
  const p = (sku: string, price: number) => ({ sku, price });
  it('keeps the lower price and every other SKU', () => {
    const trace = traceMerge([p('BAG-2', 1299), p('CAP-1', 499), p('RUN-9', 3499)], [p('CAP-1', 399), p('RUN-9', 3999), p('TEE-4', 599)]);
    expect(trace.result).toEqual([p('BAG-2', 1299), p('CAP-1', 399), p('RUN-9', 3499), p('TEE-4', 599)]);
    expectWellFormed(trace, twoPointers.pseudocode({ mode: 'merge', base: [], promo: [] }).length);
  });

  it('handles empty lists and ties', () => {
    expect(traceMerge([], []).result).toEqual([]);
    expect(traceMerge([p('A', 1)], []).result).toEqual([p('A', 1)]);
    expect(traceMerge([], [p('A', 1)]).result).toEqual([p('A', 1)]);
    expect(traceMerge([p('A', 5)], [p('A', 5)]).result).toEqual([p('A', 5)]);
  });

  it('rejects unsorted lists', () => {
    expect(() => traceMerge([p('B', 1), p('A', 1)], [])).toThrow(/base/);
    expect(() => traceMerge([], [p('A', 1), p('A', 2)])).toThrow(/promo/);
  });
});

describe('input', () => {
  it('runs every preset', () => {
    for (const preset of twoPointers.presets) {
      const parsed = twoPointers.parse({ ...twoPointers.defaults, ...preset.values });
      if (!parsed.ok) throw new Error(`${preset.label}: ${parsed.error}`);
      expectWellFormed(twoPointers.run(parsed.input), twoPointers.pseudocode(parsed.input).length);
    }
  });

  it('rejects unsorted values and badly written prices', () => {
    expect(twoPointers.parse({ mode: 'pair-sum', values: '3, 1', target: '4' })).toEqual({ ok: false, error: expect.stringContaining('sorted') });
    expect(twoPointers.parse({ mode: 'merge', base: 'CAP-1 499', promo: '' }).ok).toBe(false);
    expect(twoPointers.parse({ mode: 'merge', base: 'RUN-9=1, CAP-1=2', promo: '' }).ok).toBe(false);
  });
});
