import { describe, expect, it } from 'vitest';
import { dp2d, traceEdit, traceKnapsack, traceLcs, type Dp2dInput } from '../../../src/lib/algorithms/dp-2d.ts';
import { randomInt, seededRandom } from './random.ts';
import { expectWellFormed } from './trace-checks.ts';

// Same cases as GridDpTest.java and BudgetPickerTest.java.

const code = (mode: Dp2dInput['mode']) => dp2d.pseudocode({ mode, a: '', b: '', weights: [], values: [], capacity: 0 }).length;

const randomWord = (rand: () => number, max: number) => Array.from({ length: randomInt(rand, max + 1) }, () => 'abc'[randomInt(rand, 3)]).join('');

function lcsLength(a: string, b: string): number {
  if (a === '' || b === '') return 0;
  if (a[0] === b[0]) return 1 + lcsLength(a.slice(1), b.slice(1));
  return Math.max(lcsLength(a.slice(1), b), lcsLength(a, b.slice(1)));
}

function isSubsequence(small: string, big: string): boolean {
  let i = 0;
  for (const ch of big) if (ch === small[i]) i++;
  return i === small.length;
}

function editByRecursion(a: string, b: string): number {
  if (a === '') return b.length;
  if (b === '') return a.length;
  if (a[0] === b[0]) return editByRecursion(a.slice(1), b.slice(1));
  return 1 + Math.min(editByRecursion(a.slice(1), b.slice(1)), editByRecursion(a.slice(1), b), editByRecursion(a, b.slice(1)));
}

describe('longest common subsequence', () => {
  it('finds one and the grid behind it', () => {
    const trace = traceLcs('CART', 'CHART');
    expect(trace.result).toBe('CART');
    expect(trace.steps).toHaveLength(1 + 4 * 5 + 1);
    expectWellFormed(trace, code('lcs'));
    expect(traceLcs('', 'ABC').result).toBe('');
    expect(traceLcs('AAAA', 'AA').result).toBe('AA');
    expect(traceLcs('ABCBDAB', 'BDCABA').result).toHaveLength(4);
  });

  it('agrees with plain recursion on random words', () => {
    const rand = seededRandom(223);
    for (let trial = 0; trial < 300; trial++) {
      const a = randomWord(rand, 7);
      const b = randomWord(rand, 7);
      const common = traceLcs(a, b).result;
      expect(common).toHaveLength(lcsLength(a, b));
      expect(isSubsequence(common, a) && isSubsequence(common, b)).toBe(true);
    }
  });
});

describe('edit distance', () => {
  it('counts the edits and lists them', () => {
    const trace = traceEdit('kitten', 'sitting');
    expect(trace.result).toEqual({ distance: 3, edits: ['replace k with s', 'replace e with i', 'insert g'] });
    expectWellFormed(trace, code('edit'));
    expect(traceEdit('shoes', 'shoes').result).toEqual({ distance: 0, edits: [] });
    expect(traceEdit('', 'abc').result.distance).toBe(3);
    expect(traceEdit('act', 'cat').result.distance).toBe(2); // a swap is two edits in plain Levenshtein
  });

  it('agrees with plain recursion, and its edits have the right count', () => {
    const rand = seededRandom(227);
    for (let trial = 0; trial < 300; trial++) {
      const a = randomWord(rand, 6);
      const b = randomWord(rand, 6);
      const { distance, edits } = traceEdit(a, b).result;
      expect(distance).toBe(editByRecursion(a, b));
      expect(edits).toHaveLength(distance);
    }
  });
});

describe('knapsack', () => {
  it('finds the most value and the items behind it', () => {
    const trace = traceKnapsack([1, 3, 4, 5], [1, 4, 5, 7], 7);
    expect(trace.result).toEqual({ best: 9, items: [1, 2] }); // weights 3 + 4
    expectWellFormed(trace, code('knapsack'));
    expect(traceKnapsack([6, 8], [5, 9], 5).result).toEqual({ best: 0, items: [] });
    expect(traceKnapsack([2, 2], [3, 3], 4).result).toEqual({ best: 6, items: [0, 1] });
  });

  it('agrees with trying every set of items', () => {
    const rand = seededRandom(229);
    for (let trial = 0; trial < 300; trial++) {
      const n = 1 + randomInt(rand, 5);
      const weights = Array.from({ length: n }, () => randomInt(rand, 11));
      const values = Array.from({ length: n }, () => randomInt(rand, 100));
      const capacity = randomInt(rand, 11);
      let expected = 0;
      for (let mask = 0; mask < 1 << n; mask++) {
        let w = 0;
        let v = 0;
        for (let i = 0; i < n; i++) {
          if (mask & (1 << i)) {
            w += weights[i] ?? 0;
            v += values[i] ?? 0;
          }
        }
        if (w <= capacity) expected = Math.max(expected, v);
      }
      const { best, items } = traceKnapsack(weights, values, capacity).result;
      expect(best).toBe(expected);
      expect(items.reduce((s, i) => s + (values[i] ?? 0), 0)).toBe(best);
      expect(items.reduce((s, i) => s + (weights[i] ?? 0), 0)).toBeLessThanOrEqual(capacity);
    }
  });
});

describe('algorithm', () => {
  it('runs every preset', () => {
    for (const preset of dp2d.presets) {
      const parsed = dp2d.parse({ ...dp2d.defaults, ...preset.values });
      if (!parsed.ok) throw new Error(`${preset.label}: ${parsed.error}`);
      expectWellFormed(dp2d.run(parsed.input), dp2d.pseudocode(parsed.input).length);
    }
  });

  it('rejects bad input', () => {
    expect(dp2d.parse({ mode: 'lcs', a: 'toolongword', b: 'x' }).ok).toBe(false);
    expect(dp2d.parse({ mode: 'edit', a: 'two words', b: 'x' }).ok).toBe(false);
    expect(dp2d.parse({ mode: 'knapsack', weights: '1, 2', values: '3', capacity: '5' }).ok).toBe(false);
    expect(dp2d.parse({ mode: 'knapsack', weights: '11', values: '3', capacity: '5' }).ok).toBe(false);
    expect(dp2d.parse({ mode: 'knapsack', weights: '1', values: '3', capacity: '11' }).ok).toBe(false);
    expect(dp2d.parse({ mode: 'lcs', a: '', b: '' }).ok).toBe(true);
  });
});
