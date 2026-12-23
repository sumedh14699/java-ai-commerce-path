import { describe, expect, it } from 'vitest';
import { heap, heapify, traceHeapify, tracePoll, tracePush, traceTopK } from '../../../src/lib/algorithms/heap.ts';
import { randomInt, seededRandom } from './random.ts';
import { expectWellFormed } from './trace-checks.ts';

// Same cases as MinHeapTest.java and TopKTest.java.

const isHeap = (a: number[]) => a.every((v, i) => i === 0 || (a[(i - 1) >> 1] ?? 0) <= v);
const sorted = (a: number[]) => [...a].sort((x, y) => x - y);
const code = (mode: 'push' | 'poll' | 'heapify' | 'top-k') => heap.pseudocode({ mode, values: [], k: 1 }).length;

describe('push', () => {
  it('sifts each value up into place', () => {
    const trace = tracePush([20, 8, 15, 3, 11, 9]);
    expect(trace.result).toEqual([3, 8, 9, 20, 11, 15]);
    expectWellFormed(trace, code('push'));
  });

  it('handles no values, one value and repeats', () => {
    expect(tracePush([]).result).toEqual([]);
    expect(tracePush([7]).result).toEqual([7]);
    expect(isHeap(tracePush([5, 5, 1, 5, 1]).result)).toBe(true);
    expectWellFormed(tracePush([]), code('push'));
  });

  it('highlights the swap line only for swaps', () => {
    const trace = tracePush([9, 7, 5, 3, 1]);
    for (const step of trace.steps) {
      if (step.line === 3) expect(step.text).toContain('swap them');
      if (step.line === 2) expect(step.text).toContain('stop');
    }
  });
});

describe('heapify', () => {
  it.each([
    [[20, 8, 15, 3, 11, 9], [3, 8, 9, 20, 11, 15]],
    [[9, 8, 7, 6, 5, 4, 3, 2, 1], [1, 2, 3, 6, 5, 4, 7, 8, 9]],
    [[], []],
    [[7], [7]],
  ])('%j becomes %j', (values, expected) => {
    const trace = traceHeapify(values);
    expect(trace.result).toEqual(expected);
    expect(heapify(values)).toEqual(expected);
    expectWellFormed(trace, code('heapify'));
  });
});

describe('poll', () => {
  it('removes in ascending order', () => {
    expect(tracePoll([20, 8, 15, 3, 11, 9], 3).result).toEqual([3, 8, 9]);
    expect(tracePoll([20, 8, 15, 3, 11, 9], 6).result).toEqual([3, 8, 9, 11, 15, 20]);
    expect(tracePoll([5, 1, 5, 1, 5], 5).result).toEqual([1, 1, 5, 5, 5]);
    expect(tracePoll([7], 1).result).toEqual([7]);
    expectWellFormed(tracePoll([20, 8, 15, 3, 11, 9], 6), code('poll'));
    expectWellFormed(tracePoll([7], 1), code('poll'));
  });
});

describe('top k', () => {
  it.each([
    [[12, 40, 7, 33, 40, 18, 5, 29], 3, [40, 40, 33]],
    [[], 3, []],
    [[4], 1, [4]],
    [[4, 9], 5, [9, 4]],
    [[2, 2, 2], 2, [2, 2]],
  ])('%j, k = %i: %j', (values, k, expected) => {
    const trace = traceTopK(values, k);
    expect(trace.result).toEqual(expected);
    expectWellFormed(trace, code('top-k'));
  });
});

describe('random input', () => {
  it('keeps the heap rule and agrees with sorting', () => {
    const rand = seededRandom(19);
    for (let trial = 0; trial < 400; trial++) {
      const values = Array.from({ length: randomInt(rand, 13) }, () => randomInt(rand, 20));
      const pushed = tracePush(values);
      expect(isHeap(pushed.result)).toBe(true);
      expect(sorted(pushed.result)).toEqual(sorted(values));
      // Each value takes at most 1 + height + 1 steps.
      expect(pushed.steps.length).toBeLessThanOrEqual(2 + values.length * 6);

      const built = traceHeapify(values);
      expect(isHeap(built.result)).toBe(true);
      expect(sorted(built.result)).toEqual(sorted(values));

      if (values.length > 0) {
        const count = 1 + randomInt(rand, values.length);
        expect(tracePoll(values, count).result).toEqual(sorted(values).slice(0, count));
      }
      const k = 1 + randomInt(rand, 5);
      expect(traceTopK(values, k).result).toEqual(sorted(values).reverse().slice(0, k));
      if (trial % 20 === 0) {
        expectWellFormed(pushed, code('push'));
        expectWellFormed(built, code('heapify'));
        expectWellFormed(traceTopK(values, k), code('top-k'));
      }
    }
  });
});

describe('algorithm', () => {
  it('runs every preset', () => {
    for (const preset of heap.presets) {
      const parsed = heap.parse({ ...heap.defaults, ...preset.values });
      if (!parsed.ok) throw new Error(`${preset.label}: ${parsed.error}`);
      expectWellFormed(heap.run(parsed.input), heap.pseudocode(parsed.input).length);
    }
  });

  it('rejects bad input', () => {
    expect(heap.parse({ mode: 'poll', values: '', count: '1' }).ok).toBe(false);
    expect(heap.parse({ mode: 'poll', values: '1, 2', count: '3' }).ok).toBe(false);
    expect(heap.parse({ mode: 'top-k', values: '1, 2', k: '6' }).ok).toBe(false);
    expect(heap.parse({ mode: 'push', values: '1, 2, 3, 4, 5, 6, 7, 8, 9, 10, 11, 12, 13' }).ok).toBe(false);
    expect(heap.parse({ mode: 'push', values: '100' }).ok).toBe(false);
  });
});
