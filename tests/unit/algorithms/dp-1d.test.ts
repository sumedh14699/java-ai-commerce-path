import { describe, expect, it } from 'vitest';
import { dp1d, traceCoins, traceRobber, traceStairs, type Dp1dInput } from '../../../src/lib/algorithms/dp-1d.ts';
import { randomInt, seededRandom } from './random.ts';
import { expectWellFormed } from './trace-checks.ts';

// Same cases as LinearDpTest.java and PackSizesTest.java.

const code = (mode: Dp1dInput['mode']) => dp1d.pseudocode({ mode, n: 0, values: [] }).length;

describe('stairs', () => {
  it('counts the ways for every size it allows', () => {
    const expected = [1, 1, 2, 3, 5, 8, 13, 21, 34, 55, 89, 144, 233, 377, 610, 987];
    expected.forEach((ways, n) => expect(traceStairs(n).result).toBe(ways));
    const trace = traceStairs(6);
    expect(trace.steps).toHaveLength(1 + 5 + 1);
    expect(trace.steps.at(-1)?.text).toContain('25 calls');
    expectWellFormed(trace, code('stairs'));
    expectWellFormed(traceStairs(0), code('stairs'));
  });
});

describe('no two neighbours', () => {
  it('finds the best total and the items behind it', () => {
    const trace = traceRobber([6, 9, 7, 2, 1, 8]);
    expect(trace.result).toEqual({ best: 21, taken: [0, 2, 5] });
    expectWellFormed(trace, code('robber'));
    expect(traceRobber([]).result).toEqual({ best: 0, taken: [] });
    expect(traceRobber([5]).result).toEqual({ best: 5, taken: [0] });
    expect(traceRobber([4, 4, 4, 4]).result.best).toBe(8);
  });

  it('agrees with trying every set of items on random rows', () => {
    const rand = seededRandom(173);
    for (let trial = 0; trial < 300; trial++) {
      const values = Array.from({ length: randomInt(rand, 11) }, () => randomInt(rand, 100));
      const { best, taken } = traceRobber(values).result;
      let expected = 0;
      for (let mask = 0; mask < 1 << values.length; mask++) {
        if (mask & (mask >> 1)) continue;
        let total = 0;
        values.forEach((v, i) => {
          if (mask & (1 << i)) total += v;
        });
        expected = Math.max(expected, total);
      }
      expect(best).toBe(expected);
      expect(taken.reduce((s, i) => s + (values[i] ?? 0), 0)).toBe(best);
      for (let k = 1; k < taken.length; k++) expect((taken[k] ?? 0) - (taken[k - 1] ?? 0)).toBeGreaterThan(1);
    }
  });
});

describe('coins', () => {
  it('finds the fewest coins and which ones', () => {
    const trace = traceCoins([1, 5, 6], 11);
    expect(trace.result).toEqual({ fewest: 2, coins: [5, 6] });
    expectWellFormed(trace, code('coins'));
    expect(traceCoins([6, 10], 22).result).toEqual({ fewest: 3, coins: [6, 6, 10] });
    expect(traceCoins([4, 6], 9).result).toEqual({ fewest: -1, coins: [] });
    expect(traceCoins([3, 3, 7], 0).result).toEqual({ fewest: 0, coins: [] });
  });

  it('agrees with trying every mix on random coins', () => {
    const rand = seededRandom(179);
    const tryAll = (coins: number[], amount: number, i: number): number => {
      if (amount === 0) return 0;
      if (i === coins.length) return -1;
      let best = -1;
      for (let count = 0; count * (coins[i] ?? 1) <= amount; count++) {
        const rest = tryAll(coins, amount - count * (coins[i] ?? 1), i + 1);
        if (rest >= 0 && (best < 0 || rest + count < best)) best = rest + count;
      }
      return best;
    };
    for (let trial = 0; trial < 300; trial++) {
      const coins = Array.from({ length: 1 + randomInt(rand, 4) }, () => 1 + randomInt(rand, 20));
      const amount = randomInt(rand, 26);
      const { fewest, coins: used } = traceCoins(coins, amount).result;
      expect(fewest).toBe(tryAll(coins, amount, 0));
      if (fewest >= 0) {
        expect(used).toHaveLength(fewest);
        expect(used.reduce((s, c) => s + c, 0)).toBe(amount);
      }
    }
  });
});

describe('algorithm', () => {
  it('runs every preset', () => {
    for (const preset of dp1d.presets) {
      const parsed = dp1d.parse({ ...dp1d.defaults, ...preset.values });
      if (!parsed.ok) throw new Error(`${preset.label}: ${parsed.error}`);
      expectWellFormed(dp1d.run(parsed.input), dp1d.pseudocode(parsed.input).length);
    }
  });

  it('rejects bad input', () => {
    expect(dp1d.parse({ mode: 'stairs', steps: '16' }).ok).toBe(false);
    expect(dp1d.parse({ mode: 'robber', items: '1, 2, 3, 4, 5, 6, 7, 8, 9, 10, 11' }).ok).toBe(false);
    expect(dp1d.parse({ mode: 'coins', coins: '', amount: '5' }).ok).toBe(false);
    expect(dp1d.parse({ mode: 'coins', coins: '0, 2', amount: '5' }).ok).toBe(false);
    expect(dp1d.parse({ mode: 'coins', coins: '2', amount: '26' }).ok).toBe(false);
  });
});
