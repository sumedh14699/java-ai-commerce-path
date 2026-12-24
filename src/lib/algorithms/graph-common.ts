/** Small pieces shared by the graph visualizers. */

/** Node names: short enough to fit inside a node circle. */
export const NODE_NAME = /^[A-Za-z0-9]{1,4}$/;

/** Fixed positions on a circle, starting at the top and going clockwise. Nodes never move while you step. */
export function circle(n: number): Array<{ x: number; y: number }> {
  if (n === 1) return [{ x: 0, y: 0 }];
  // Big enough that neighbouring nodes never touch, and a chord clears the nodes beside it.
  const r = n <= 4 ? 60 : n <= 6 ? 72 : 84;
  return Array.from({ length: n }, (_, i) => {
    const a = -Math.PI / 2 + (2 * Math.PI * i) / n;
    return { x: Math.round(r * Math.cos(a)), y: Math.round(r * Math.sin(a)) };
  });
}

/** "A", "A and B", "A, B and C". */
export const listNames = (names: string[]): string =>
  names.length <= 1 ? (names[0] ?? '') : `${names.slice(0, -1).join(', ')} and ${names[names.length - 1]}`;
