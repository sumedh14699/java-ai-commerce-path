/**
 * Every visualizer algorithm, loaded on demand so each lesson page only
 * downloads the one it shows. The key is the `algorithm` prop of <Visualizer>.
 */
import type { AnyAlgorithm } from './types.ts';

export const registry: Record<string, () => Promise<AnyAlgorithm>> = {
  'complexity': () => import('./complexity.ts').then((m) => m.complexity as AnyAlgorithm),
  'hashing': () => import('./hashing.ts').then((m) => m.hashing as AnyAlgorithm),
  'two-pointers': () => import('./two-pointers.ts').then((m) => m.twoPointers as AnyAlgorithm),
  'sliding-window': () => import('./sliding-window.ts').then((m) => m.slidingWindow as AnyAlgorithm),
  'stack': () => import('./stack.ts').then((m) => m.stack as AnyAlgorithm),
  'binary-search': () => import('./binary-search.ts').then((m) => m.binarySearch as AnyAlgorithm),
  'linked-list': () => import('./linked-list.ts').then((m) => m.linkedList as AnyAlgorithm),
  'trees': () => import('./trees.ts').then((m) => m.trees as AnyAlgorithm),
  'trie': () => import('./trie.ts').then((m) => m.trie as AnyAlgorithm),
  'heap': () => import('./heap.ts').then((m) => m.heap as AnyAlgorithm),
  'backtracking': () => import('./backtracking.ts').then((m) => m.backtracking as AnyAlgorithm),
  'graphs': () => import('./graphs.ts').then((m) => m.graphs as AnyAlgorithm),
  'graphs-advanced': () => import('./graphs-advanced.ts').then((m) => m.graphsAdvanced as AnyAlgorithm),
  'dp-1d': () => import('./dp-1d.ts').then((m) => m.dp1d as AnyAlgorithm),
  'dp-2d': () => import('./dp-2d.ts').then((m) => m.dp2d as AnyAlgorithm),
  'greedy': () => import('./greedy.ts').then((m) => m.greedy as AnyAlgorithm),
  'intervals': () => import('./intervals.ts').then((m) => m.intervals as AnyAlgorithm),
  'bits-math': () => import('./bits-math.ts').then((m) => m.bitsMath as AnyAlgorithm),
};

export function hasAlgorithm(id: string): boolean {
  return Object.prototype.hasOwnProperty.call(registry, id);
}
