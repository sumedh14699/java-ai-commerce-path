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
};

export function hasAlgorithm(id: string): boolean {
  return Object.prototype.hasOwnProperty.call(registry, id);
}
