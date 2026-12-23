/**
 * Every visualizer algorithm, loaded on demand so each lesson page only
 * downloads the one it shows. The key is the `algorithm` prop of <Visualizer>.
 */
import type { AnyAlgorithm } from './types.ts';

export const registry: Record<string, () => Promise<AnyAlgorithm>> = {
  'sliding-window': () => import('./sliding-window.ts').then((m) => m.slidingWindow as AnyAlgorithm),
};

export function hasAlgorithm(id: string): boolean {
  return Object.prototype.hasOwnProperty.call(registry, id);
}
