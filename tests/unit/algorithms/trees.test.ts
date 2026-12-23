import { describe, expect, it } from 'vitest';
import {
  findViolation,
  parseLevelOrder,
  traceBreadthFirst,
  traceDepthFirst,
  traceSearch,
  traceValidate,
  trees,
} from '../../../src/lib/algorithms/trees.ts';
import type { BinaryTree, Order } from '../../../src/lib/algorithms/trees.ts';
import { randomInt, seededRandom } from './random.ts';
import { expectWellFormed } from './trace-checks.ts';

// Same cases as TreesTest.java.

function tree(text: string): BinaryTree {
  const parsed = parseLevelOrder(text);
  if (!parsed.ok) throw new Error(parsed.error);
  return parsed.value;
}

const SAMPLE = tree('40, 20, 60, 10, 30, 50, 70');
const GAPS = tree('7, 3, 11, 1, null, 9, 14, null, 2');
const EMPTY = tree('');
const ONE = tree('5');

/** Random shape and values on up to 15 nodes; root is node 0. */
function randomTree(seed: number, size: number, maxValue: number): BinaryTree {
  const random = seededRandom(seed);
  const rand = (n: number) => randomInt(random, n);
  const t: BinaryTree = { values: [], left: [], right: [] };
  for (let i = 0; i < size; i++) {
    t.values.push(rand(maxValue));
    t.left.push(-1);
    t.right.push(-1);
    if (i === 0) continue;
    for (;;) {
      const p = rand(i);
      const side = rand(2) === 0 ? t.left : t.right;
      if (side[p] === -1) {
        side[p] = i;
        break;
      }
    }
  }
  return t;
}

/** Plain recursive references, written independently of the traces. */
function dfsReference(t: BinaryTree, order: Order): number[] {
  const out: number[] = [];
  const walk = (n: number) => {
    if (n < 0) return;
    if (order === 'pre') out.push(t.values[n] ?? 0);
    walk(t.left[n] ?? -1);
    if (order === 'in') out.push(t.values[n] ?? 0);
    walk(t.right[n] ?? -1);
    if (order === 'post') out.push(t.values[n] ?? 0);
  };
  walk(t.values.length > 0 ? 0 : -1);
  return out;
}

function isBstBruteForce(t: BinaryTree): boolean {
  const below = (n: number): number[] => (n < 0 ? [] : [t.values[n] ?? 0, ...below(t.left[n] ?? -1), ...below(t.right[n] ?? -1)]);
  const ok = (n: number): boolean => {
    if (n < 0) return true;
    const v = t.values[n] ?? 0;
    return below(t.left[n] ?? -1).every((x) => x < v) && below(t.right[n] ?? -1).every((x) => x > v) && ok(t.left[n] ?? -1) && ok(t.right[n] ?? -1);
  };
  return ok(t.values.length > 0 ? 0 : -1);
}

function bstFrom(values: number[]): BinaryTree {
  const t: BinaryTree = { values: [], left: [], right: [] };
  for (const v of values) {
    if (t.values.includes(v)) continue;
    t.values.push(v);
    t.left.push(-1);
    t.right.push(-1);
    const me = t.values.length - 1;
    if (me === 0) continue;
    let n = 0;
    for (;;) {
      const side = v < (t.values[n] ?? 0) ? t.left : t.right;
      const next = side[n] ?? -1;
      if (next < 0) {
        side[n] = me;
        break;
      }
      n = next;
    }
  }
  return t;
}

describe('level order input', () => {
  it('reads gaps the way LeetCode writes them', () => {
    expect(dfsReference(tree('1, null, 2, 3'), 'in')).toEqual([1, 3, 2]);
    expect(dfsReference(tree('1, null, null, null'), 'pre')).toEqual([1]);
    expect(tree('null').values).toEqual([]);
    expect(EMPTY.values).toEqual([]);
  });

  it.each([
    ['1, null, null, 5', /has no parent/],
    ['null, 1', /root is null/],
    ['1, x', /not a whole number or null/],
    ['100', /between 0 and 99/],
    ['-1', /not a whole number/],
    [Array.from({ length: 16 }, (_, i) => String(i)).join(','), /at most 15 nodes/],
    ['1, 2, null, 3, null, 4, null, 5, null, 6', /5 levels/],
  ])('rejects %s', (text, error) => {
    const parsed = parseLevelOrder(text);
    expect(parsed.ok).toBe(false);
    if (!parsed.ok) expect(parsed.error).toMatch(error);
  });
});

describe('depth-first', () => {
  const code = trees.pseudocode({ mode: 'pre', tree: EMPTY, target: 0 }).length;
  it.each([
    ['pre', [40, 20, 10, 30, 60, 50, 70]],
    ['in', [10, 20, 30, 40, 50, 60, 70]],
    ['post', [10, 30, 20, 50, 70, 60, 40]],
  ] as const)('%s-order of the sample', (order, expected) => {
    const trace = traceDepthFirst(SAMPLE, order);
    expect(trace.result).toEqual(expected);
    expectWellFormed(trace, code);
  });

  it('handles empty and one-node trees', () => {
    for (const order of ['pre', 'in', 'post'] as const) {
      expect(traceDepthFirst(EMPTY, order).result).toEqual([]);
      expect(traceDepthFirst(ONE, order).result).toEqual([5]);
      expectWellFormed(traceDepthFirst(EMPTY, order), code);
    }
  });

  it('matches a recursive reference on random trees, in at most three steps per node', () => {
    for (let seed = 1; seed <= 300; seed++) {
      const t = randomTree(seed, seed % 16, 10);
      for (const order of ['pre', 'in', 'post'] as const) {
        const trace = traceDepthFirst(t, order);
        expect(trace.result).toEqual(dfsReference(t, order));
        expect(trace.steps.length).toBeLessThanOrEqual(3 * t.values.length + 1);
        expectWellFormed(trace, code);
      }
    }
  });

  it('shows the call stack growing to the depth of the tree and back to empty', () => {
    const trace = traceDepthFirst(GAPS, 'in');
    const sizes = trace.steps.map((s) => {
      const p = s.panels.find((x) => x.title === 'Call stack');
      return p && p.kind === 'sequence' ? p.cells.length : -1;
    });
    expect(Math.max(...sizes)).toBe(4); // 7 -> 3 -> 1 -> 2
    expect(sizes[sizes.length - 1]).toBe(0);
  });
});

describe('breadth-first', () => {
  const code = trees.pseudocode({ mode: 'bfs', tree: EMPTY, target: 0 }).length;
  it('visits level by level', () => {
    expect(traceBreadthFirst(SAMPLE).result).toEqual([[40], [20, 60], [10, 30, 50, 70]]);
    expect(traceBreadthFirst(GAPS).result).toEqual([[7], [3, 11], [1, 9, 14], [2]]);
    expect(traceBreadthFirst(EMPTY).result).toEqual([]);
    expect(traceBreadthFirst(ONE).result).toEqual([[5]]);
    expectWellFormed(traceBreadthFirst(GAPS), code);
    expectWellFormed(traceBreadthFirst(EMPTY), code);
  });

  it('visits every node of random trees once, top level first', () => {
    for (let seed = 1; seed <= 200; seed++) {
      const t = randomTree(seed, seed % 16, 50);
      const trace = traceBreadthFirst(t);
      expect(trace.result.flat().sort((a, b) => a - b)).toEqual([...t.values].sort((a, b) => a - b));
      expectWellFormed(trace, code);
    }
  });
});

describe('search', () => {
  const code = trees.pseudocode({ mode: 'search', tree: EMPTY, target: 0 }).length;
  it.each([
    [50, true],
    [45, false],
    [10, true],
    [71, false],
  ])('finds %i: %s', (target, expected) => {
    const trace = traceSearch(SAMPLE, target);
    expect(trace.result).toBe(expected);
    expectWellFormed(trace, code);
  });

  it('agrees with includes on random binary search trees, checking at most the height', () => {
    for (let seed = 1; seed <= 200; seed++) {
      const rand = seededRandom(seed);
      const values = Array.from({ length: 12 }, () => randomInt(rand, 40));
      const t = bstFrom(values);
      for (let target = 0; target < 40; target++) {
        const trace = traceSearch(t, target);
        expect(trace.result).toBe(t.values.includes(target));
        expect(trace.steps.length).toBeLessThanOrEqual(t.values.length + 2);
      }
    }
    expect(traceSearch(EMPTY, 3).result).toBe(false);
  });
});

describe('validate', () => {
  const code = trees.pseudocode({ mode: 'validate', tree: EMPTY, target: 0 }).length;
  it.each([
    ['40, 20, 60, 10, 30, 50, 70', true],
    ['40, 20, 60, 10, 45, 50, 70', false],
    ['30, 20, 40, 10, 30', false],
    ['20, 20', false],
    ['20, null, 20', false],
    ['', true],
    ['5', true],
  ])('%s is a BST: %s', (text, expected) => {
    const trace = traceValidate(tree(text));
    expect(trace.result).toBe(expected);
    expect(findViolation(tree(text)) < 0).toBe(expected);
    expectWellFormed(trace, code);
  });

  it('explains why a node one level down is still out of range', () => {
    const trace = traceValidate(tree('40, 20, 60, 10, 45, 50, 70'));
    const failure = trace.steps.find((s) => s.text.includes('No.'))?.text ?? '';
    expect(failure).toContain('left subtree of 40');
    expect(failure).toContain('parent 20 alone would have missed');
  });

  it('agrees with brute force on random trees', () => {
    for (let seed = 1; seed <= 500; seed++) {
      const t = randomTree(seed, seed % 16, 12);
      expect(traceValidate(t).result).toBe(isBstBruteForce(t));
    }
  });
});

describe('algorithm', () => {
  it('runs every preset', () => {
    for (const preset of trees.presets) {
      const parsed = trees.parse({ ...trees.defaults, ...preset.values });
      if (!parsed.ok) throw new Error(`${preset.label}: ${parsed.error}`);
      expectWellFormed(trees.run(parsed.input), trees.pseudocode(parsed.input).length);
    }
  });

  it('refuses to search a tree that is not a BST', () => {
    const parsed = trees.parse({ mode: 'search', tree: '40, 20, 60, 10, 45', target: '45' });
    expect(parsed.ok).toBe(false);
    if (!parsed.ok) expect(parsed.error).toContain('45 is out of order');
    expect(trees.parse({ mode: 'search', tree: '40', target: '100' }).ok).toBe(false);
  });
});
