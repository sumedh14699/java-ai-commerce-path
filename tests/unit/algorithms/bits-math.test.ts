import { describe, expect, it } from 'vitest';
import { bitsMath, PERMISSIONS, traceCount, traceGcd, traceMask, traceXor, type BitsInput } from '../../../src/lib/algorithms/bits-math.ts';
import type { TablePanel } from '../../../src/lib/algorithms/types.ts';
import { randomInt, seededRandom } from './random.ts';
import { expectWellFormed } from './trace-checks.ts';

// Same cases as BitsTest.java, PermissionsTest.java and NumberMathTest.java.

const code = (mode: BitsInput['mode']) => bitsMath.pseudocode({ mode, values: [], granted: [], required: [] }).length;

const popcount = (x: number) => [...x.toString(2)].filter((c) => c === '1').length;
const gcdByTrying = (a: number, b: number) => {
  for (let d = Math.max(a, b); d > 0; d--) if (a % d === 0 && b % d === 0) return d;
  return 0;
};

describe('count', () => {
  it('counts the 1 bits with one round per bit', () => {
    const trace = traceCount(44);
    expect(trace.result).toBe(3);
    expect(trace.steps).toHaveLength(1 + 2 * 3 + 1);
    expect(trace.resultText).toBe('44 = 00101100 has 3 bits set.');
    expectWellFormed(trace, code('count'));
    expect(traceCount(0).result).toBe(0);
    expect(traceCount(1).result).toBe(1);
    expect(traceCount(65_535).result).toBe(16);
    expectWellFormed(traceCount(0), code('count'));
    expectWellFormed(traceCount(65_535), code('count'));
  });

  it('agrees with counting the binary digits, and never shows a minus sign', () => {
    const rand = seededRandom(201);
    const wrong: string[] = [];
    for (let trial = 0; trial < 500; trial++) {
      const x = randomInt(rand, 65_536);
      const trace = traceCount(x);
      if (trace.result !== popcount(x)) wrong.push(`${x}: counted ${trace.result}`);
      for (const step of trace.steps) {
        for (const panel of step.panels) {
          if (panel.kind !== 'table') continue;
          for (const row of panel.rows) for (const cell of row.cells) if (cell.value !== '0' && cell.value !== '1') wrong.push(`${x}: cell ${cell.value}`);
        }
      }
    }
    expect(wrong).toEqual([]);
  });

  it('draws 8 columns for a byte and 16 above it', () => {
    const columns = (x: number) => (traceCount(x).steps[0]?.panels[0] as TablePanel).columns;
    expect(columns(255)).toEqual(['7', '6', '5', '4', '3', '2', '1', '0']);
    expect(columns(256)).toHaveLength(16);
  });
});

describe('xor', () => {
  it('finds the value without a pair', () => {
    const trace = traceXor([4, 1, 2, 1, 2]);
    expect(trace.result).toBe(4);
    expect(trace.resultText).toBe('The value without a pair: 4.');
    expect(trace.steps[4]?.text).toContain('1 has now come in twice');
    expectWellFormed(trace, code('xor'));
    expect(traceXor([7]).result).toBe(7);
    expect(traceXor([0]).result).toBe(0);
    expect(traceXor([3, 3, 3, 3, 9]).result).toBe(9);
    expect(traceXor([1, 2]).resultText).toBe('XOR of all the values: 3.');
  });

  it('matches folding with ^ on random values', () => {
    const rand = seededRandom(202);
    for (let trial = 0; trial < 300; trial++) {
      const values = Array.from({ length: 1 + randomInt(rand, 9) }, () => randomInt(rand, 65_536));
      expect(traceXor(values).result).toBe(values.reduce((a, b) => a ^ b, 0));
    }
  });
});

describe('mask', () => {
  it('allows an action only when every needed bit is granted', () => {
    const refused = traceMask(['view', 'refund'], ['refund', 'prices']);
    expect(refused.result).toEqual({ granted: 0b00011, needed: 0b00110, allowed: false, missing: ['prices'] });
    expect(refused.resultText).toBe('Refused: missing prices.');
    expectWellFormed(refused, code('mask'));
    expect(traceMask(['view', 'refund', 'prices'], ['refund', 'prices']).result.allowed).toBe(true);
    expect(traceMask([], []).result).toEqual({ granted: 0, needed: 0, allowed: true, missing: [] });
    expect(traceMask([...PERMISSIONS], ['users']).result.granted).toBe(0b11111);
  });

  it('matches Permissions.java bit numbers', () => {
    expect(PERMISSIONS).toEqual(['view', 'refund', 'prices', 'promos', 'users']);
  });
});

describe('gcd', () => {
  it('follows Euclid to the answer', () => {
    const trace = traceGcd(1071, 462);
    expect(trace.result).toBe(21);
    expect(trace.steps).toHaveLength(1 + 3 + 1);
    expect(trace.steps.at(-1)?.text).toContain('1071 / 21 × 462 = 23562');
    expectWellFormed(trace, code('gcd'));
    expect(traceGcd(48, 18).result).toBe(6);
    expect(traceGcd(18, 48).result).toBe(6);
    expect(traceGcd(7, 0).result).toBe(7);
    expect(traceGcd(0, 7).result).toBe(7);
    expect(traceGcd(0, 0).result).toBe(0);
    expectWellFormed(traceGcd(0, 0), code('gcd'));
  });

  it('agrees with trying every divisor', () => {
    const rand = seededRandom(204);
    for (let trial = 0; trial < 300; trial++) {
      const a = randomInt(rand, 2_000);
      const b = randomInt(rand, 2_000);
      expect(traceGcd(a, b).result).toBe(gcdByTrying(a, b));
    }
  });
});

describe('bits-math algorithm', () => {
  it('runs every preset to a well-formed trace', () => {
    for (const preset of bitsMath.presets) {
      const parsed = bitsMath.parse(preset.values);
      if (!parsed.ok) throw new Error(`${preset.label}: ${parsed.error}`);
      expectWellFormed(bitsMath.run(parsed.input), bitsMath.pseudocode(parsed.input).length);
    }
  });

  it('rejects input it cannot draw', () => {
    expect(bitsMath.parse({ mode: 'count', x: '65536' }).ok).toBe(false);
    expect(bitsMath.parse({ mode: 'count', x: '-1' }).ok).toBe(false);
    expect(bitsMath.parse({ mode: 'xor', values: '' }).ok).toBe(false);
    expect(bitsMath.parse({ mode: 'mask', granted: 'view delete', required: '' }).ok).toBe(false);
    expect(bitsMath.parse({ mode: 'gcd', a: '10000', b: '5' }).ok).toBe(false);
    const mask = bitsMath.parse({ mode: 'mask', granted: 'Refund VIEW refund', required: '' });
    expect(mask.ok && mask.input.granted).toEqual(['view', 'refund']);
  });
});
