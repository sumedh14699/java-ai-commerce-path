import { describe, expect, it } from 'vitest';
import { backtracking, traceBundle, tracePermutations, traceSubsets } from '../../../src/lib/algorithms/backtracking.ts';
import { randomInt, seededRandom } from './random.ts';
import { expectWellFormed } from './trace-checks.ts';

// Same cases as BacktrackingTest.java and BundleFinderTest.java.

const code = (mode: 'subsets' | 'permutations' | 'bundle') => backtracking.pseudocode({ mode, values: [], slots: [], budget: 0 }).length;

/** Every combination in search order (options sorted by price, then name), filtered by budget. */
function everyBundle(slots: number[][], budget: number): string[] {
  const sorted = slots.map((s, si) => s.map((price, k) => ({ price, name: `${'ABC'[si]}${k + 1}` })).sort((a, b) => a.price - b.price || (a.name < b.name ? -1 : 1)));
  const out: string[] = [];
  const walk = (i: number, total: number, names: string[]) => {
    if (i === sorted.length) {
      if (total <= budget) out.push(`${names.join('+')}=${total}`);
      return;
    }
    for (const o of sorted[i] ?? []) walk(i + 1, total + o.price, [...names, o.name]);
  };
  walk(0, 0, []);
  return out;
}

describe('subsets', () => {
  it('lists subsets in take-then-skip order', () => {
    const trace = traceSubsets([1, 2, 3]);
    expect(trace.result).toEqual(['{1, 2, 3}', '{1, 2}', '{1, 3}', '{1}', '{2, 3}', '{2}', '{3}', '{}']);
    expect(trace.steps).toHaveLength(15 + 1); // one step per node of the full tree, then a summary
    expectWellFormed(trace, code('subsets'));
  });

  it('handles no values and one value', () => {
    expect(traceSubsets([]).result).toEqual(['{}']);
    expect(traceSubsets([5]).result).toEqual(['{5}', '{}']);
    expectWellFormed(traceSubsets([]), code('subsets'));
  });
});

describe('permutations', () => {
  it('lists orderings in order', () => {
    const trace = tracePermutations([1, 2, 3]);
    expect(trace.result).toEqual(['[1, 2, 3]', '[1, 3, 2]', '[2, 1, 3]', '[2, 3, 1]', '[3, 1, 2]', '[3, 2, 1]']);
    // An undo comes before every choice that is not a node's first child: [1, 3], [2], [2, 3], [3] and [3, 2].
    expect(trace.steps.filter((s) => s.text.startsWith('Undo'))).toHaveLength(5);
    expectWellFormed(trace, code('permutations'));
  });

  it('handles no values and one value', () => {
    expect(tracePermutations([]).result).toEqual(['[]']);
    expect(tracePermutations([7]).result).toEqual(['[7]']);
  });
});

describe('bundle', () => {
  const SLOTS = [[40, 60], [25, 10], [15, 30]];

  it('finds bundles within budget, cheapest choices first', () => {
    const trace = traceBundle(SLOTS, 90);
    expect(trace.result).toEqual(['A1+B2+C1=65', 'A1+B2+C2=80', 'A1+B1+C1=80', 'A2+B2+C1=85']);
    expectWellFormed(trace, code('bundle'));
  });

  it('prunes with the cheapest finish, not just the total so far', () => {
    // A2 costs 60; with the cheapest B and C it is 85, over a budget of 70, so no A2 branch is explored.
    const trace = traceBundle(SLOTS, 70);
    expect(trace.result).toEqual(['A1+B2+C1=65']);
    const prunes = trace.steps.filter((s) => s.line === 3);
    expect(prunes.map((s) => s.text.split(' ')[0])).toEqual(['C2', 'B1', 'A2']);
    expect(traceBundle(SLOTS, 50).result).toEqual([]);
  });

  it('agrees with trying every combination on random slots', () => {
    const rand = seededRandom(73);
    for (let trial = 0; trial < 400; trial++) {
      const slots = Array.from({ length: 1 + randomInt(rand, 3) }, () => Array.from({ length: 1 + randomInt(rand, 3) }, () => randomInt(rand, 100)));
      const budget = randomInt(rand, 301);
      const trace = traceBundle(slots, budget);
      expect(trace.result).toEqual(everyBundle(slots, budget));
      if (trial % 40 === 0) expectWellFormed(trace, code('bundle'));
    }
  });
});

describe('algorithm', () => {
  it('runs every preset', () => {
    for (const preset of backtracking.presets) {
      const parsed = backtracking.parse({ ...backtracking.defaults, ...preset.values });
      if (!parsed.ok) throw new Error(`${preset.label}: ${parsed.error}`);
      expectWellFormed(backtracking.run(parsed.input), backtracking.pseudocode(parsed.input).length);
    }
  });

  it('rejects bad input', () => {
    expect(backtracking.parse({ mode: 'subsets', values: '1, 2, 3, 4' }).ok).toBe(false);
    expect(backtracking.parse({ mode: 'subsets', values: '1, 1' }).ok).toBe(false);
    expect(backtracking.parse({ mode: 'permutations', values: '0' }).ok).toBe(false);
    expect(backtracking.parse({ mode: 'bundle', slots: '1 | 2 | 3 | 4', budget: '9' }).ok).toBe(false);
    expect(backtracking.parse({ mode: 'bundle', slots: '1, 2, 3, 4', budget: '9' }).ok).toBe(false);
    expect(backtracking.parse({ mode: 'bundle', slots: '1 | | 3', budget: '9' }).ok).toBe(false);
    expect(backtracking.parse({ mode: 'bundle', slots: '1 | 2', budget: '301' }).ok).toBe(false);
  });
});
