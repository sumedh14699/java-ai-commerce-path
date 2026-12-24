import { describe, expect, it } from 'vitest';
import { intervals, parseRanges, traceInsert, traceMerge, traceMost, type IntervalsInput, type Range } from '../../../src/lib/algorithms/intervals.ts';
import { randomInt, seededRandom } from './random.ts';
import { expectWellFormed } from './trace-checks.ts';

// Same cases as IntervalsTest.java.

const code = (mode: IntervalsInput['mode']) => intervals.pseudocode({ mode, intervals: [], added: [0, 1] }).length;

function pairs(...flat: number[]): Range[] {
  const out: Range[] = [];
  for (let i = 0; i < flat.length; i += 2) out.push([flat[i] ?? 0, flat[i + 1] ?? 0]);
  return out;
}

/** Join any two that overlap or touch, until no pair does. */
function mergeByRepeating(list: Range[]): Range[] {
  const work = list.map((r): Range => [r[0], r[1]]);
  for (let joined = true; joined; ) {
    joined = false;
    outer: for (let i = 0; i < work.length; i++) {
      for (let j = i + 1; j < work.length; j++) {
        const a = work[i] as Range;
        const b = work[j] as Range;
        if (a[0] <= b[1] && b[0] <= a[1]) {
          work[i] = [Math.min(a[0], b[0]), Math.max(a[1], b[1])];
          work.splice(j, 1);
          joined = true;
          break outer;
        }
      }
    }
  }
  return work.sort((a, b) => a[0] - b[0]);
}

describe('merge', () => {
  it('merges overlapping and touching intervals', () => {
    const trace = traceMerge(pairs(1, 3, 2, 6, 8, 10, 10, 12, 15, 18));
    expect(trace.result).toEqual(pairs(1, 6, 8, 12, 15, 18));
    expect(trace.steps).toHaveLength(1 + 5 + 1);
    expect(trace.steps[4]?.text).toContain('touches it');
    expectWellFormed(trace, code('merge'));
    expect(traceMerge(pairs(4, 5, 1, 10, 2, 3, 4, 5)).result).toEqual(pairs(1, 10));
    expect(traceMerge([]).result).toEqual([]);
    expectWellFormed(traceMerge([]), code('merge'));
    expect(traceMerge(pairs(4, 5)).result).toEqual(pairs(4, 5));
  });

  it('agrees with joining pairs until none are left, on random input', () => {
    const rand = seededRandom(191);
    for (let trial = 0; trial < 300; trial++) {
      const list = Array.from({ length: randomInt(rand, 9) }, (): Range => {
        const start = randomInt(rand, 30);
        return [start, start + 1 + randomInt(rand, 6)];
      });
      const merged = traceMerge(list).result;
      expect(merged).toEqual(mergeByRepeating(list));
      for (let i = 1; i < merged.length; i++) expect(merged[i]?.[0]).toBeGreaterThan(merged[i - 1]?.[1] ?? 0);
    }
  });
});

describe('insert', () => {
  it('joins the new interval with everything it overlaps or touches', () => {
    const trace = traceInsert(pairs(1, 2, 3, 5, 6, 7, 8, 10, 12, 16), [4, 8]);
    expect(trace.result).toEqual(pairs(1, 2, 3, 10, 12, 16));
    expectWellFormed(trace, code('insert'));
    expect(traceInsert([], [4, 8]).result).toEqual(pairs(4, 8));
    expect(traceInsert(pairs(1, 2), [4, 8]).result).toEqual(pairs(1, 2, 4, 8));
    expect(traceInsert(pairs(10, 12), [4, 8]).result).toEqual(pairs(4, 8, 10, 12));
    expect(traceInsert(pairs(1, 20), [4, 8]).result).toEqual(pairs(1, 20));
    for (const t of [traceInsert([], [4, 8]), traceInsert(pairs(10, 12), [4, 8])]) expectWellFormed(t, code('insert'));
  });

  it('matches merging the list with the new interval, on random input', () => {
    const rand = seededRandom(192);
    for (let trial = 0; trial < 300; trial++) {
      const list = mergeByRepeating(
        Array.from({ length: randomInt(rand, 7) }, (): Range => {
          const start = randomInt(rand, 30);
          return [start, start + 1 + randomInt(rand, 5)];
        }),
      );
      const start = randomInt(rand, 30);
      const added: Range = [start, start + 1 + randomInt(rand, 8)];
      expect(traceInsert(list, added).result).toEqual(mergeByRepeating([...list, added]));
    }
  });
});

describe('most at once', () => {
  it('counts the most running at the same moment', () => {
    const trace = traceMost(pairs(9, 11, 10, 12, 11, 13, 9, 15));
    expect(trace.result).toEqual({ most: 3, at: 10 });
    expectWellFormed(trace, code('most'));
    expect(traceMost(pairs(1, 2, 2, 3, 3, 4)).result.most).toBe(1);
    expect(traceMost(pairs(1, 5, 1, 5, 1, 5)).result.most).toBe(3);
    expect(traceMost([]).result).toEqual({ most: 0, at: null });
    expectWellFormed(traceMost([]), code('most'));
    expect(traceMost(pairs(7, 8)).result).toEqual({ most: 1, at: 7 });
  });

  it('agrees with counting at every start, on random input', () => {
    const rand = seededRandom(193);
    for (let trial = 0; trial < 300; trial++) {
      const list = Array.from({ length: randomInt(rand, 9) }, (): Range => {
        const start = randomInt(rand, 20);
        return [start, start + 1 + randomInt(rand, 6)];
      });
      const counted = Math.max(0, ...list.map(([t]) => list.filter(([s, e]) => s <= t && t < e).length));
      expect(traceMost(list).result.most).toBe(counted);
    }
  });
});

describe('intervals algorithm', () => {
  it('runs every preset to a well-formed trace', () => {
    for (const preset of intervals.presets) {
      const parsed = intervals.parse(preset.values);
      if (!parsed.ok) throw new Error(`${preset.label}: ${parsed.error}`);
      expectWellFormed(intervals.run(parsed.input), intervals.pseudocode(parsed.input).length);
    }
  });

  it('reads intervals and rejects ones it cannot use', () => {
    expect(parseRanges('1-3, 2-6', 'X')).toEqual({ ok: true, value: pairs(1, 3, 2, 6) });
    expect(parseRanges('', 'X')).toEqual({ ok: true, value: [] });
    expect(parseRanges('3-3', 'X').ok).toBe(false);
    expect(parseRanges('5-2', 'X').ok).toBe(false);
    expect(parseRanges('1-100', 'X').ok).toBe(false);
    expect(parseRanges('a-b', 'X').ok).toBe(false);
    expect(intervals.parse({ mode: 'insert', intervals: '1-3, 2-6', added: '4-5' }).ok).toBe(false);
    expect(intervals.parse({ mode: 'insert', intervals: '1-3, 3-6', added: '4-5' }).ok).toBe(false);
    expect(intervals.parse({ mode: 'insert', intervals: '1-3', added: '' }).ok).toBe(false);
    expect(intervals.parse({ mode: 'insert', intervals: '1-3', added: '4-5, 6-7' }).ok).toBe(false);
  });
});
