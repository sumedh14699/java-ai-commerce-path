import { describe, expect, it } from 'vitest';
import { randomInt, seededRandom } from './random.ts';
import { BINARY_STEP, LEVEL_GAP, TIDY_STEP, binaryLayout, tidyLayout } from '../../../src/lib/algorithms/tree-layout.ts';

/** A random binary tree on n nodes as left and right child arrays, node 0 the root. */
function randomBinaryTree(n: number, seed: number): { left: number[]; right: number[] } {
  const rand = seededRandom(seed);
  const left = Array<number>(n).fill(-1);
  const right = Array<number>(n).fill(-1);
  for (let i = 1; i < n; i++) {
    for (;;) {
      const parent = Math.floor(rand() * i);
      const side = rand() < 0.5 ? left : right;
      if ((side[parent] ?? 0) === -1) {
        side[parent] = i;
        break;
      }
    }
  }
  return { left, right };
}

describe('binaryLayout', () => {
  it('places an empty tree nowhere', () => {
    expect(binaryLayout(-1, [], []).size).toBe(0);
  });

  it('uses in-order rank for x and depth for y', () => {
    //     0
    //    / \
    //   1   2
    //    \
    //     3
    const at = binaryLayout(0, [1, -1, -1, -1], [2, 3, -1, -1]);
    expect(at.get(1)).toEqual({ x: 0, y: LEVEL_GAP });
    expect(at.get(3)).toEqual({ x: BINARY_STEP, y: 2 * LEVEL_GAP });
    expect(at.get(0)).toEqual({ x: 2 * BINARY_STEP, y: 0 });
    expect(at.get(2)).toEqual({ x: 3 * BINARY_STEP, y: LEVEL_GAP });
  });

  it('keeps a lone child to its side of the parent', () => {
    const leftOnly = binaryLayout(0, [1, -1], [-1, -1]);
    expect(leftOnly.get(1)?.x ?? 0).toBeLessThan(leftOnly.get(0)?.x ?? 0);
    const rightOnly = binaryLayout(0, [-1, -1], [1, -1]);
    expect(rightOnly.get(1)?.x ?? 0).toBeGreaterThan(rightOnly.get(0)?.x ?? 0);
  });

  it('never puts two nodes on the same level closer than two steps, for random trees', () => {
    for (let seed = 1; seed <= 200; seed++) {
      const n = 1 + (seed % 15);
      const { left, right } = randomBinaryTree(n, seed);
      const at = binaryLayout(0, left, right);
      expect(at.size).toBe(n);
      const points = [...at.values()];
      for (let i = 0; i < points.length; i++) {
        for (let j = i + 1; j < points.length; j++) {
          const a = points[i];
          const b = points[j];
          if (a && b && a.y === b.y) expect(Math.abs(a.x - b.x)).toBeGreaterThanOrEqual(2 * BINARY_STEP);
        }
      }
    }
  });

  it('lays out a deep chain without recursion', () => {
    const n = 100_000;
    const left = Array.from({ length: n }, (_, i) => (i + 1 < n ? i + 1 : -1));
    const right = Array<number>(n).fill(-1);
    const at = binaryLayout(0, left, right);
    expect(at.get(n - 1)).toEqual({ x: 0, y: (n - 1) * LEVEL_GAP });
  });
});

describe('tidyLayout', () => {
  it('places an empty tree nowhere', () => {
    expect(tidyLayout(-1, []).size).toBe(0);
  });

  it('gives leaves consecutive slots and centres parents over their children', () => {
    //      0
    //    / | \
    //   1  2  3
    //  / \
    // 4   5
    const at = tidyLayout(0, [[1, 2, 3], [4, 5], [], [], [], []]);
    expect(at.get(4)).toEqual({ x: 0, y: 2 * LEVEL_GAP });
    expect(at.get(5)).toEqual({ x: TIDY_STEP, y: 2 * LEVEL_GAP });
    expect(at.get(1)).toEqual({ x: TIDY_STEP / 2, y: LEVEL_GAP });
    expect(at.get(2)).toEqual({ x: 2 * TIDY_STEP, y: LEVEL_GAP });
    expect(at.get(3)).toEqual({ x: 3 * TIDY_STEP, y: LEVEL_GAP });
    expect(at.get(0)).toEqual({ x: (TIDY_STEP / 2 + 3 * TIDY_STEP) / 2, y: 0 });
  });

  it('keeps nodes on the same level at least one slot apart, because subtrees own separate slots', () => {
    // Random trees: each node picks a random earlier parent.
    for (let seed = 1; seed <= 100; seed++) {
      const rand = seededRandom(seed);
      const n = 1 + (seed % 25);
      const children: number[][] = Array.from({ length: n }, () => []);
      for (let i = 1; i < n; i++) children[randomInt(rand, i)]?.push(i);
      const at = tidyLayout(0, children);
      expect(at.size).toBe(n);
      const points = [...at.values()];
      for (let i = 0; i < points.length; i++) {
        for (let j = i + 1; j < points.length; j++) {
          const a = points[i];
          const b = points[j];
          if (a && b && a.y === b.y) expect(Math.abs(a.x - b.x)).toBeGreaterThanOrEqual(TIDY_STEP);
        }
      }
    }
  });
});
