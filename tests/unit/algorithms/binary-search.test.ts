import { describe, expect, it } from 'vitest';
import { binarySearch, traceFind, traceFirstAtLeast, traceTier } from '../../../src/lib/algorithms/binary-search.ts';
import { expectWellFormed } from './trace-checks.ts';

// Same cases as BinarySearchTest.java and PriceTiersTest.java.

const PRICES = [99, 149, 199, 249, 299, 349, 399, 449];

describe('find', () => {
  const code = binarySearch.pseudocode({ mode: 'find', values: [], target: 0 }).length;

  it('finds every present value', () => {
    PRICES.forEach((p, i) => {
      const trace = traceFind(PRICES, p);
      expect(trace.result).toBe(i);
      expectWellFormed(trace, code);
    });
  });

  it.each([
    [PRICES, 300, -1],
    [PRICES, 1, -1],
    [PRICES, 1000, -1],
    [[], 5, -1],
    [[5], 5, 0],
    [[5], 4, -1],
  ])('%j, %i gives %i', (values, target, expected) => {
    const trace = traceFind(values, target);
    expect(trace.result).toBe(expected);
    expectWellFormed(trace, code);
  });

  it('finds some copy of a duplicate, in at most log2(n) + 1 looks', () => {
    const values = [1, 2, 2, 2, 3];
    expect(values[traceFind(values, 2).result]).toBe(2);
    const big = Array.from({ length: 16 }, (_, i) => i * 3);
    for (let t = -1; t < 50; t++) {
      const looks = traceFind(big, t).steps.filter((s) => s.line === 3 || s.line === 4 || s.line === 5).length;
      expect(looks).toBeLessThanOrEqual(5);
    }
  });
});

describe('first at least', () => {
  const code = binarySearch.pseudocode({ mode: 'first-at-least', values: [], target: 0 }).length;

  it.each([
    [PRICES, 250, 4],
    [PRICES, 249, 3],
    [PRICES, 1, 0],
    [PRICES, 500, 8],
    [[1, 2, 2, 2, 3], 2, 1],
    [[7, 7, 7], 7, 0],
    [[], 5, 0],
    [[5], 5, 0],
    [[5], 6, 1],
  ])('%j, %i gives %i', (values, target, expected) => {
    const trace = traceFirstAtLeast(values, target);
    expect(trace.result).toBe(expected);
    expectWellFormed(trace, code);
  });

  it('agrees with a linear scan', () => {
    let seed = 34;
    const rand = () => (seed = (seed * 1103515245 + 12345) % 2147483648) / 2147483648;
    for (let trial = 0; trial < 300; trial++) {
      const values = Array.from({ length: Math.floor(rand() * 16) }, () => Math.floor(rand() * 20)).sort((a, b) => a - b);
      const target = Math.floor(rand() * 22) - 1;
      const expected = values.findIndex((v) => v >= target);
      expect(traceFirstAtLeast(values, target).result).toBe(expected < 0 ? values.length : expected);
    }
  });
});

describe('price tiers', () => {
  const tiers = [
    { minQuantity: 1, unitPrice: 250 },
    { minQuantity: 10, unitPrice: 220 },
    { minQuantity: 50, unitPrice: 200 },
    { minQuantity: 100, unitPrice: 180 },
  ];
  const code = binarySearch.pseudocode({ mode: 'price-tier', tiers: [], quantity: 1 }).length;

  it.each([
    [1, 250],
    [9, 250],
    [10, 220],
    [49, 220],
    [50, 200],
    [1_000_000, 180],
  ])('quantity %i costs %i each', (quantity, price) => {
    const trace = traceTier(tiers, quantity);
    expect(trace.result).toBe(price);
    expectWellFormed(trace, code);
  });

  it('marks the best tier so far while searching', () => {
    const trace = traceTier(tiers, 50);
    const lastSearchStep = trace.steps[trace.steps.length - 2];
    const panel = lastSearchStep?.panels[0];
    if (panel?.kind !== 'sequence') throw new Error('expected the tiers panel first');
    expect(panel.pointers?.some((p) => p.label === 'best' && p.index === 2)).toBe(true);
    expect(panel.cells[2]?.state).toBe('compare');
  });

  it('works with one tier and states the line total', () => {
    expect(traceTier([{ minQuantity: 1, unitPrice: 99 }], 5).result).toBe(99);
    expect(traceTier(tiers, 12).resultText).toContain('₹2,640');
  });

  it('rejects bad tiers', () => {
    expect(() => traceTier([], 1)).toThrow(/start at quantity 1/);
    expect(() => traceTier([{ minQuantity: 5, unitPrice: 1 }], 5)).toThrow(/start at quantity 1/);
    expect(() => traceTier([{ minQuantity: 1, unitPrice: 1 }, { minQuantity: 1, unitPrice: 1 }], 5)).toThrow(/increasing/);
    expect(() => traceTier(tiers, 0)).toThrow(/at least 1/);
  });
});

describe('input', () => {
  it('runs every preset', () => {
    for (const preset of binarySearch.presets) {
      const parsed = binarySearch.parse({ ...binarySearch.defaults, ...preset.values });
      if (!parsed.ok) throw new Error(`${preset.label}: ${parsed.error}`);
      expectWellFormed(binarySearch.run(parsed.input), binarySearch.pseudocode(parsed.input).length);
    }
  });

  it('rejects unsorted values and bad tiers', () => {
    expect(binarySearch.parse({ mode: 'find', values: '3, 1', target: '1' })).toEqual({ ok: false, error: expect.stringContaining('sorted') });
    expect(binarySearch.parse({ mode: 'price-tier', tiers: '2=100', quantity: '3' })).toEqual({ ok: false, error: expect.stringContaining('start at quantity 1') });
    expect(binarySearch.parse({ mode: 'price-tier', tiers: '1=100, 10=90, 5=80', quantity: '3' }).ok).toBe(false);
    expect(binarySearch.parse({ mode: 'price-tier', tiers: '1=100', quantity: '0' }).ok).toBe(false);
  });
});
