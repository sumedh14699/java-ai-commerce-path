import { describe, expect, it } from 'vitest';
import {
  greedy,
  parseBookings,
  parseWarehouses,
  smallestGroup,
  traceBookings,
  traceJump,
  traceParcels,
  type GreedyInput,
  type Warehouse,
} from '../../../src/lib/algorithms/greedy.ts';
import { randomInt, seededRandom } from './random.ts';
import { expectWellFormed } from './trace-checks.ts';

// Same cases as GreedyTest.java and WarehouseAllocatorTest.java.

const code = (mode: GreedyInput['mode']) => greedy.pseudocode({ mode, bookings: [], steps: [], warehouses: [], order: [] }).length;

describe('bookings', () => {
  it('keeps the booking that ends first', () => {
    const trace = traceBookings([[9, 11], [10, 12], [11, 13], [13, 15], [9, 15]]);
    expect(trace.result.kept).toEqual([[9, 11], [11, 13], [13, 15]]);
    expect(trace.steps).toHaveLength(2 + 5 + 1);
    expectWellFormed(trace, code('bookings'));
    expect(traceBookings([[0, 10], [1, 2], [3, 4]]).result.kept).toHaveLength(2);
    expect(traceBookings([[0, 5], [4, 7], [6, 11]]).result.kept).toEqual([[0, 5], [6, 11]]);
  });

  it('handles no bookings, one, touching ones and repeats', () => {
    expect(traceBookings([]).result.kept).toEqual([]);
    expectWellFormed(traceBookings([]), code('bookings'));
    expect(traceBookings([[3, 4]]).result.kept).toEqual([[3, 4]]);
    expect(traceBookings([[1, 2], [2, 3]]).result.kept).toHaveLength(2);
    expect(traceBookings([[1, 3], [1, 3], [1, 3]]).result.kept).toHaveLength(1);
  });

  it('agrees with trying every subset on random bookings', () => {
    const rand = seededRandom(181);
    for (let trial = 0; trial < 300; trial++) {
      const list = Array.from({ length: randomInt(rand, 9) }, (): [number, number] => {
        const start = randomInt(rand, 20);
        return [start, start + 1 + randomInt(rand, 8)];
      });
      const kept = traceBookings(list).result.kept;
      let best = 0;
      for (let mask = 0; mask < 1 << list.length; mask++) {
        const chosen = list.filter((_, i) => (mask >> i) & 1);
        const clash = chosen.some((a, i) => chosen.slice(i + 1).some((b) => a[0] < b[1] && b[0] < a[1]));
        if (!clash) best = Math.max(best, chosen.length);
      }
      expect(kept.length).toBe(best);
      for (let i = 1; i < kept.length; i++) expect(kept[i]?.[0]).toBeGreaterThanOrEqual(kept[i - 1]?.[1] ?? 0);
    }
  });

  it('rejects bookings that do not end after they start', () => {
    expect(parseBookings('9-11, 13-15')).toEqual({ ok: true, value: [[9, 11], [13, 15]] });
    expect(parseBookings('')).toEqual({ ok: true, value: [] });
    expect(parseBookings('3-3').ok).toBe(false);
    expect(parseBookings('5-4').ok).toBe(false);
    expect(parseBookings('nine-ten').ok).toBe(false);
    expect(parseBookings('1-2, 2-3, 3-4, 4-5, 5-6, 6-7, 7-8, 8-9, 9-10').ok).toBe(false);
  });
});

describe('jump', () => {
  it('reaches the last square or gets stuck', () => {
    expect(traceJump([2, 0, 3, 1, 0, 2]).result).toBe(true);
    const stuck = traceJump([1, 2, 0, 0, 3]);
    expect(stuck.result).toBe(false);
    expect(stuck.resultText).toContain('square 4');
    expect(traceJump([0]).result).toBe(true);
    expect(traceJump([0, 1]).result).toBe(false);
    for (const t of [traceJump([2, 0, 3, 1, 0, 2]), stuck, traceJump([0])]) expectWellFormed(t, code('jump'));
  });

  it('agrees with marking every reachable square', () => {
    const rand = seededRandom(182);
    for (let trial = 0; trial < 300; trial++) {
      const squares = Array.from({ length: 1 + randomInt(rand, 12) }, () => randomInt(rand, 4));
      const reached = squares.map((_, i) => i === 0);
      squares.forEach((s, i) => {
        for (let j = i + 1; reached[i] && j <= i + s && j < squares.length; j++) reached[j] = true;
      });
      expect(traceJump(squares).result).toBe(reached[squares.length - 1]);
    }
  });
});

const WAREHOUSES: Warehouse[] = [
  { name: 'mumbai', items: ['shoes', 'socks', 'cap', 'bag'] },
  { name: 'delhi', items: ['shoes', 'socks', 'bottle'] },
  { name: 'chennai', items: ['cap', 'bag', 'watch'] },
];
const ORDER = ['shoes', 'socks', 'cap', 'bag', 'bottle', 'watch'];

describe('parcels', () => {
  it('shows greedy sending one parcel too many', () => {
    const trace = traceParcels(WAREHOUSES, ORDER);
    expect(trace.result.greedy).toEqual([
      { warehouse: 'mumbai', items: ['bag', 'cap', 'shoes', 'socks'] },
      { warehouse: 'delhi', items: ['bottle'] },
      { warehouse: 'chennai', items: ['watch'] },
    ]);
    expect(trace.result.best).toEqual(['delhi', 'chennai']);
    expect(trace.resultText).toBe('Greedy: 3 parcels. Best: 2 (delhi, chennai).');
    expectWellFormed(trace, code('parcels'));
  });

  it('handles empty orders, missing items and a single warehouse', () => {
    expect(traceParcels(WAREHOUSES, []).result).toEqual({ greedy: [], best: [] });
    const missing = traceParcels(WAREHOUSES, ['shoes', 'tent']);
    expect(missing.result).toEqual({ greedy: null, best: null });
    expect(missing.resultText).toContain('tent');
    expect(traceParcels([{ name: 'pune', items: ['tea'] }], ['tea', 'tea']).result).toEqual({ greedy: [{ warehouse: 'pune', items: ['tea'] }], best: ['pune'] });
    for (const t of [traceParcels(WAREHOUSES, []), missing]) expectWellFormed(t, code('parcels'));
  });

  it('never beats the smallest group, and sometimes loses to it', () => {
    const rand = seededRandom(185);
    let lost = 0;
    for (let trial = 0; trial < 500; trial++) {
      // More warehouses than the drawing allows, so that greedy has room to go wrong.
      const warehouses = Array.from({ length: 1 + randomInt(rand, 7) }, (_, i): Warehouse => ({
        name: `w${i}`,
        items: [...new Set(Array.from({ length: 1 + randomInt(rand, 4) }, () => `i${randomInt(rand, 7)}`))],
      }));
      const order = [...new Set(Array.from({ length: randomInt(rand, 8) }, () => `i${randomInt(rand, 7)}`))];
      const { greedy: sent, best } = traceParcels(warehouses, order).result;
      if (sent === null || best === null) {
        expect(smallestGroup(warehouses, order)).toBeNull();
        continue;
      }
      expect(sent.flatMap((p) => p.items).sort()).toEqual([...order].sort());
      expect(sent.length).toBeGreaterThanOrEqual(best.length);
      if (sent.length > best.length) lost++;
    }
    expect(lost).toBeGreaterThan(0);           // rare on random input; the example above is the clear case
  });

  it('reads warehouses and rejects bad ones', () => {
    expect(parseWarehouses('pune: tea mug; goa: mug')).toEqual({ ok: true, value: [{ name: 'pune', items: ['tea', 'mug'] }, { name: 'goa', items: ['mug'] }] });
    expect(parseWarehouses('pune: tea tea').ok && parseWarehouses('pune: tea tea')).toEqual({ ok: true, value: [{ name: 'pune', items: ['tea'] }] });
    expect(parseWarehouses('').ok).toBe(false);
    expect(parseWarehouses('pune tea').ok).toBe(false);
    expect(parseWarehouses('pune: tea; pune: mug').ok).toBe(false);
    expect(parseWarehouses('a: x; b: x; c: x; d: x; e: x; f: x').ok).toBe(false);
  });
});

describe('greedy algorithm', () => {
  it('runs every preset to a well-formed trace', () => {
    for (const preset of greedy.presets) {
      const parsed = greedy.parse(preset.values);
      if (!parsed.ok) throw new Error(`${preset.label}: ${parsed.error}`);
      expectWellFormed(greedy.run(parsed.input), greedy.pseudocode(parsed.input).length);
    }
  });

  it('rejects input it cannot draw', () => {
    expect(greedy.parse({ mode: 'jump', squares: '' }).ok).toBe(false);
    expect(greedy.parse({ mode: 'jump', squares: '1, 10' }).ok).toBe(false);
    expect(greedy.parse({ mode: 'parcels', warehouses: 'a: x', order: 'a b c d e f g h i' }).ok).toBe(false);
    expect(greedy.parse({ mode: 'parcels', warehouses: 'a: x', order: 'x-1' }).ok).toBe(false);
  });
});
