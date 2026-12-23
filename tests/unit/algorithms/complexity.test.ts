import { describe, expect, it } from 'vitest';
import { complexity, growthSizes, growthYMax, traceCart, traceGrowth } from '../../../src/lib/algorithms/complexity.ts';
import { expectWellFormed } from './trace-checks.ts';

// Same cart and catalogue as CartTotalsTest.java.
const CATALOGUE = ['CAP-1', 'BAG-2', 'TEE-4', 'RUN-9', 'SOCK-7'];

describe('cart', () => {
  it('counts comparisons by position in the catalogue, as CartTotals.nestedComparisons does', () => {
    const trace = traceCart(CATALOGUE, ['RUN-9', 'SOCK-7', 'CAP-1']);
    expect(trace.result).toEqual({ nestedComparisons: 4 + 5 + 1, indexedSteps: 5 + 3 });
    expectWellFormed(trace, complexity.pseudocode({ mode: 'cart', catalogue: CATALOGUE, cart: [] }).length);
  });

  it('reaches c × m in the worst case', () => {
    const catalogue = ['A', 'B', 'C', 'D', 'E', 'F'];
    expect(traceCart(catalogue, ['F', 'F', 'F']).result.nestedComparisons).toBe(3 * 6);
  });

  it('handles one line and a repeated SKU', () => {
    expect(traceCart(['CAP-1'], ['CAP-1']).result).toEqual({ nestedComparisons: 1, indexedSteps: 2 });
    expect(traceCart(CATALOGUE, ['CAP-1', 'CAP-1']).result.nestedComparisons).toBe(2);
  });

  it('rejects an unknown SKU, as the Java version does', () => {
    expect(() => traceCart(CATALOGUE, ['NOPE-0'])).toThrow(/Unknown SKU/);
  });
});

describe('growth', () => {
  it('doubles n up to the largest size', () => {
    expect(growthSizes(64)).toEqual([1, 2, 4, 8, 16, 32, 64]);
    expect(growthSizes(10)).toEqual([1, 2, 4, 8, 10]);
    expect(growthSizes(2)).toEqual([1, 2]);
  });

  it('reports the cost of each class at the largest n', () => {
    const trace = traceGrowth(64);
    expect(trace.result).toEqual({ 'O(1)': 1, 'O(log n)': 6, 'O(n)': 64, 'O(n log n)': 384, 'O(n²)': 4096 });
    expect(trace.steps).toHaveLength(7);
    expectWellFormed(trace, complexity.pseudocode({ mode: 'growth', nMax: 64 }).length);
  });

  it('stops a curve where it leaves the chart instead of drawing it flat along the top', () => {
    const last = traceGrowth(64).steps.at(-1);
    const chart = last?.panels.find((p) => p.kind === 'chart');
    if (chart?.kind !== 'chart') throw new Error('no chart');
    const yMax = growthYMax(64);
    expect(chart.yMax).toBe(yMax);
    const square = chart.series.find((s) => s.name.startsWith('O(n²)'));
    expect(square?.name).toBe('O(n²) ↑ off the chart');
    const end = square?.points.at(-1);
    expect(end?.[1]).toBe(yMax);
    expect(end?.[0]).toBeCloseTo(Math.sqrt(yMax), 3);
    for (const s of chart.series) for (const [, y] of s.points) expect(y).toBeLessThanOrEqual(yMax);
    expect(chart.series.find((s) => s.name === 'O(n log n)')?.points.at(-1)?.[1]).toBe(yMax / 2);
  });

  it('says that doubling n quadruples quadratic work', () => {
    expect(traceGrowth(8).steps[3]?.text).toContain('four times');
  });
});

describe('input', () => {
  it('parses and rejects input', () => {
    expect(complexity.parse({ mode: 'cart', catalogue: 'a-1, b-2', cart: 'B-2' })).toEqual({ ok: true, input: { mode: 'cart', catalogue: ['A-1', 'B-2'], cart: ['B-2'] } });
    expect(complexity.parse({ mode: 'cart', catalogue: 'A-1', cart: 'Z-9' }).ok).toBe(false);
    expect(complexity.parse({ mode: 'cart', catalogue: 'A-1, A-1', cart: 'A-1' }).ok).toBe(false);
    expect(complexity.parse({ mode: 'cart', catalogue: '', cart: 'A-1' }).ok).toBe(false);
    expect(complexity.parse({ mode: 'growth', nMax: '65' }).ok).toBe(false);
  });

  it('runs every preset', () => {
    for (const preset of complexity.presets) {
      const parsed = complexity.parse({ ...complexity.defaults, ...preset.values });
      if (!parsed.ok) throw new Error(`${preset.label}: ${parsed.error}`);
      expectWellFormed(complexity.run(parsed.input), complexity.pseudocode(parsed.input).length);
    }
  });
});
