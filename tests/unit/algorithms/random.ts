/**
 * A small seeded random number generator (mulberry32) for repeatable random tests.
 * It works in 32-bit integers with Math.imul, so, unlike a linear congruential
 * generator written with plain multiplication, it never loses precision.
 */
export function seededRandom(seed: number): () => number {
  let a = seed >>> 0;
  return () => {
    a = (a + 0x6d2b79f5) >>> 0;
    let t = a;
    t = Math.imul(t ^ (t >>> 15), t | 1);
    t ^= t + Math.imul(t ^ (t >>> 7), t | 61);
    return ((t ^ (t >>> 14)) >>> 0) / 4294967296;
  };
}

/** A whole number from 0 to n - 1. */
export function randomInt(rand: () => number, n: number): number {
  return Math.floor(rand() * n);
}
