/**
 * Java's String.hashCode and HashMap's bucket choice, reproduced so the
 * java-collections diagram is computed, not drawn by hand. Values are checked
 * against output from JDK 21 in tests/unit/hashmap-demo.test.ts.
 */

/** String.hashCode: s[0]*31^(n-1) + ... + s[n-1], in 32-bit int arithmetic over UTF-16 units. */
export function javaStringHash(s: string): number {
  let h = 0;
  for (let i = 0; i < s.length; i++) {
    h = (Math.imul(31, h) + s.charCodeAt(i)) | 0;
  }
  return h;
}

/** HashMap.hash: mixes the high 16 bits into the low 16, because the index uses only low bits. */
export function spreadHash(h: number): number {
  return (h ^ (h >>> 16)) | 0;
}

/** The bucket index in a table of size n (a power of two): (n - 1) & hash. */
export function bucketIndex(hash: number, tableSize: number): number {
  if (tableSize < 1 || (tableSize & (tableSize - 1)) !== 0) throw new Error('table size must be a power of two');
  return hash & (tableSize - 1);
}

export interface Bucket {
  index: number;
  keys: string[];
}

/** Insert keys in order into a table of the given size, as HashMap does: new keys go to the end of the chain. */
export function fillBuckets(keys: readonly string[], tableSize: number): Bucket[] {
  const buckets: Bucket[] = Array.from({ length: tableSize }, (_, index) => ({ index, keys: [] }));
  for (const key of keys) {
    const bucket = buckets[bucketIndex(spreadHash(javaStringHash(key)), tableSize)];
    if (bucket && !bucket.keys.includes(key)) bucket.keys.push(key);
  }
  return buckets;
}

/**
 * Long.hashCode for whole numbers that fit in an int: (int) (v ^ (v >>> 32)).
 * For v >= 0 the high word is 0, so the hash is v; for v < 0 it is all ones,
 * so the hash is ~v.
 */
export function javaLongHash(v: number): number {
  if (!Number.isInteger(v) || v < -2147483648 || v > 2147483647) throw new Error('only int-sized values are supported');
  return v >= 0 ? v | 0 : ~(v | 0);
}
