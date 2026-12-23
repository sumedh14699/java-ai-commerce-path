import { describe, expect, it } from 'vitest';
import { hashing, idBucket, traceDuplicates, traceTwoSum, valueBucket } from '../../../src/lib/algorithms/hashing.ts';
import { expectWellFormed } from './trace-checks.ts';

// Same cases as HashingTest.java and DuplicateEventFilterTest.java.

describe('two sum', () => {
  const cases: Array<[number[], number, [number, number] | null]> = [
    [[2, 7, 11, 15], 9, [0, 1]],
    [[3, 2, 4], 6, [1, 2]],
    [[], 1, null],
    [[5], 10, null],
    [[3, 3], 6, [0, 1]],
    [[1, 1, 1], 3, null],
    [[-3, 4, 3, 90], 0, [0, 2]],
    [[1, 2, 3], 100, null],
  ];
  it.each(cases)('%j with target %i gives %j', (values, target, expected) => {
    const trace = traceTwoSum(values, target);
    expect(trace.result.pair).toEqual(expected);
    expectWellFormed(trace, hashing.pseudocode({ mode: 'two-sum', values, target }).length);
  });

  it('agrees with brute force on random input', () => {
    let seed = 5;
    const rand = () => (seed = (seed * 1103515245 + 12345) % 2147483648) / 2147483648;
    for (let trial = 0; trial < 300; trial++) {
      const values = Array.from({ length: Math.floor(rand() * 12) }, () => Math.floor(rand() * 41) - 20);
      const target = Math.floor(rand() * 41) - 20;
      let exists = false;
      for (let i = 0; i < values.length; i++) for (let j = i + 1; j < values.length; j++) if ((values[i] ?? 0) + (values[j] ?? 0) === target) exists = true;
      const pair = traceTwoSum(values, target).result.pair;
      expect(pair !== null).toBe(exists);
      if (pair) expect((values[pair[0]] ?? 0) + (values[pair[1]] ?? 0)).toBe(target);
    }
  });

  it('places keys in the buckets Java would use (8-bucket table)', () => {
    expect(valueBucket(-3)).toBe(2);
    expect(valueBucket(99)).toBe(3);
  });
});

describe('duplicate events', () => {
  it('processes each ID once and skips repeats', () => {
    const trace = traceDuplicates(['ord-1', 'ord-2', 'ord-1', 'ord-3', 'ord-2']);
    expect(trace.result.accepted).toEqual([true, true, false, true, false]);
    expect(trace.resultText).toContain('Skipped 2 repeats: ord-1, ord-2');
    expectWellFormed(trace, hashing.pseudocode({ mode: 'duplicates', ids: [] }).length);
  });

  it('handles no events and one event', () => {
    expect(traceDuplicates([]).result.accepted).toEqual([]);
    expect(traceDuplicates(['a']).result.accepted).toEqual([true]);
  });

  it('keeps different IDs that share a bucket apart', () => {
    expect(idBucket('SOCK-7')).toBe(idBucket('BOT-8'));
    expect(traceDuplicates(['SOCK-7', 'BOT-8', 'SOCK-7']).result.accepted).toEqual([true, true, false]);
  });
});

describe('input', () => {
  it('runs every preset', () => {
    for (const preset of hashing.presets) {
      const parsed = hashing.parse({ ...hashing.defaults, ...preset.values });
      if (!parsed.ok) throw new Error(`${preset.label}: ${parsed.error}`);
      expectWellFormed(hashing.run(parsed.input), hashing.pseudocode(parsed.input).length);
    }
  });

  it('rejects bad input', () => {
    expect(hashing.parse({ mode: 'two-sum', values: '1, x', target: '2' }).ok).toBe(false);
    expect(hashing.parse({ mode: 'two-sum', values: '1, 2', target: '' }).ok).toBe(false);
    expect(hashing.parse({ mode: 'duplicates', ids: 'a-very-long-event-id' }).ok).toBe(false);
  });
});
