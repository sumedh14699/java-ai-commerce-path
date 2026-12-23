import { describe, expect, it } from 'vitest';
import { linkedList, traceLru, traceMiddle, traceReverse } from '../../../src/lib/algorithms/linked-list.ts';
import type { CacheOp } from '../../../src/lib/algorithms/linked-list.ts';
import { expectWellFormed } from './trace-checks.ts';

// Same cases as LinkedListsTest.java and LruCacheTest.java.

describe('reverse', () => {
  const code = linkedList.pseudocode({ mode: 'reverse', values: [] }).length;
  it.each([
    [[1, 2, 3, 4, 5], [5, 4, 3, 2, 1]],
    [[], []],
    [[7], [7]],
    [[2, 2, 1], [1, 2, 2]],
  ])('%j reverses to %j', (values, expected) => {
    const trace = traceReverse(values);
    expect(trace.result).toEqual(expected);
    expectWellFormed(trace, code);
  });

  it('saves next before turning each link round, once per node', () => {
    const trace = traceReverse([1, 2, 3, 4]);
    const lines = trace.steps.map((s) => s.line);
    expect(lines.filter((l) => l === 3)).toHaveLength(4);
    lines.forEach((l, i) => {
      if (l === 3) expect(lines[i - 1]).toBe(2);
    });
  });
});

describe('middle', () => {
  const code = linkedList.pseudocode({ mode: 'middle', values: [] }).length;
  it.each([
    [[1, 2, 3, 4, 5], 2],
    [[1, 2, 3, 4], 2],
    [[9], 0],
    [[], -1],
  ])('%j has its middle at index %i', (values, expected) => {
    const trace = traceMiddle(values);
    expect(trace.result).toBe(expected);
    expectWellFormed(trace, code);
  });

  it('matches n / 2 for every length', () => {
    for (let n = 1; n <= 8; n++) expect(traceMiddle(Array.from({ length: n }, (_, i) => i)).result).toBe(Math.floor(n / 2));
  });
});

describe('LRU cache', () => {
  const code = linkedList.pseudocode({ mode: 'lru', capacity: 1, ops: [] }).length;
  const ops = (text: string): CacheOp[] =>
    text.split(',').map((s) => {
      const [op, key] = s.trim().split(' ');
      return { op: op === 'get' ? 'get' : 'put', key: key ?? '' };
    });

  it('evicts the least recently used key', () => {
    const trace = traceLru(2, ops('put RUN, put SOK, get RUN, put CAP, get SOK'));
    expect(trace.result.order).toEqual(['RUN', 'CAP']);
    expect(trace.result.gets).toEqual([
      { key: 'RUN', hit: true },
      { key: 'SOK', hit: false },
    ]);
    expectWellFormed(trace, code);
  });

  it('moves an updated key without growing', () => {
    const trace = traceLru(2, ops('put A, put B, put A, put C'));
    expect(trace.result.order).toEqual(['A', 'C']);
    expectWellFormed(trace, code);
  });

  it('works with capacity 1 and with no operations', () => {
    expect(traceLru(1, ops('put A, put B, get A, get B')).result).toEqual({ gets: [{ key: 'A', hit: false }, { key: 'B', hit: true }], order: ['B'] });
    expect(traceLru(3, []).result).toEqual({ gets: [], order: [] });
    expect(() => traceLru(0, [])).toThrow();
  });

  it('agrees with an insertion-ordered Map used as a reference LRU', () => {
    let seed = 42;
    const rand = () => (seed = (seed * 1103515245 + 12345) % 2147483648) / 2147483648;
    for (let trial = 0; trial < 300; trial++) {
      const capacity = 1 + Math.floor(rand() * 4);
      const sequence: CacheOp[] = Array.from({ length: Math.floor(rand() * 12) }, () => ({ op: rand() < 0.5 ? 'get' : 'put', key: 'ABCDEF'[Math.floor(rand() * 6)] ?? 'A' }));
      const reference = new Map<string, true>();
      const gets: Array<{ key: string; hit: boolean }> = [];
      for (const { op, key } of sequence) {
        const hit = reference.has(key);
        if (op === 'get') gets.push({ key, hit });
        if (hit) reference.delete(key);
        if (hit || op === 'put') reference.set(key, true);
        if (reference.size > capacity) reference.delete(reference.keys().next().value ?? '');
      }
      const trace = traceLru(capacity, sequence);
      expect(trace.result).toEqual({ gets, order: [...reference.keys()] });
      expectWellFormed(trace, code);
    }
  });
});

describe('input', () => {
  it('runs every preset', () => {
    for (const preset of linkedList.presets) {
      const parsed = linkedList.parse({ ...linkedList.defaults, ...preset.values });
      if (!parsed.ok) throw new Error(`${preset.label}: ${parsed.error}`);
      expectWellFormed(linkedList.run(parsed.input), linkedList.pseudocode(parsed.input).length);
    }
  });

  it('rejects bad operations and sizes', () => {
    expect(linkedList.parse({ mode: 'lru', capacity: '5', ops: 'put A' }).ok).toBe(false);
    expect(linkedList.parse({ mode: 'lru', capacity: '2', ops: 'delete A' }).ok).toBe(false);
    expect(linkedList.parse({ mode: 'lru', capacity: '2', ops: 'put ABCD' }).ok).toBe(false);
    expect(linkedList.parse({ mode: 'reverse', values: '1, 2, 3, 4, 5, 6, 7, 8, 9' }).ok).toBe(false);
    const parsed = linkedList.parse({ mode: 'lru', capacity: '2', ops: 'PUT p1, Get p1' });
    expect(parsed.ok && parsed.input).toEqual({ mode: 'lru', capacity: 2, ops: [{ op: 'put', key: 'P1' }, { op: 'get', key: 'P1' }] });
  });
});
