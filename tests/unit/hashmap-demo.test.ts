import { describe, expect, it } from 'vitest';
import { bucketIndex, fillBuckets, javaLongHash, javaStringHash, spreadHash } from '../../src/lib/hashmap-demo.ts';

// Printed by JDK 21: "key".hashCode(), then h ^ (h >>> 16), then & 15.
const FROM_JAVA: [string, number, number, number][] = [
  ['RUN-9', 78337367, 78336508, 12],
  ['BAG-2', 62958477, 62957645, 13],
  ['TEE-4', 79699099, 79698011, 11],
  ['CAP-1', 63890646, 63891224, 8],
  ['SOCK-7', -1843720082, -1843690891, 5],
  ['JKT-3', 70657049, 70656047, 15],
  ['RUN-10', -1866509119, -1866480514, 14],
  ['MAT-5', 73129704, 73128627, 3],
  ['BOT-8', 63388050, 63388245, 5],
  ['HAT-6', 68512100, 68513137, 1],
];

describe('hashmap demo', () => {
  it.each(FROM_JAVA)('matches Java for %s', (key, hash, spread, index) => {
    expect(javaStringHash(key)).toBe(hash);
    expect(spreadHash(hash)).toBe(spread);
    expect(bucketIndex(spread, 16)).toBe(index);
  });

  it('matches String.hashCode for the empty string and a known value', () => {
    expect(javaStringHash('')).toBe(0);
    expect(javaStringHash('hello')).toBe(99162322);
  });

  it('chains keys that share a bucket in insertion order', () => {
    const buckets = fillBuckets(['SOCK-7', 'BOT-8', 'SOCK-7'], 16);
    expect(buckets[5]?.keys).toEqual(['SOCK-7', 'BOT-8']);
    expect(buckets.filter((b) => b.keys.length > 0)).toHaveLength(1);
  });

  // Printed by JDK 21: Long.hashCode(v), then (h ^ (h >>> 16)) & 7.
  it.each([
    [-3, 2, 2],
    [5, 5, 5],
    [-1, 0, 0],
    [0, 0, 0],
    [-99, 98, 2],
    [99, 99, 3],
    [2147483647, 2147483647, 0],
    [-2147483648, 2147483647, 0],
  ])('Long.hashCode(%i) is %i, bucket %i of 8', (v, hash, bucket) => {
    expect(javaLongHash(v)).toBe(hash);
    expect(bucketIndex(spreadHash(hash), 8)).toBe(bucket);
  });

  it('rejects a table size that is not a power of two', () => {
    expect(() => bucketIndex(1, 12)).toThrow();
  });
});
