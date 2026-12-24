/**
 * Greedy choices, one where the rule is provably right and one where it is not:
 *  - bookings: the most bookings that do not overlap, keeping the one that ends first (right)
 *  - jump:     can you reach the last square, tracking the farthest reach so far (right)
 *  - parcels:  fewest parcels for an order, taking the warehouse with the most items first (can fail)
 *
 * Mirrors examples/.../dsa/greedy/Greedy.java and WarehouseAllocator.java. Bookings include their
 * start and end just before their end, so one may start exactly when another ends.
 */
import { fail, ok, parseIntList } from './input.ts';
import type { Algorithm, Cell, CellState, Panel, ParseResult, Pointer, Step, Trace } from './types.ts';

export type GreedyMode = 'bookings' | 'jump' | 'parcels';

export interface Warehouse {
  name: string;
  items: string[];
}

export interface GreedyInput {
  mode: GreedyMode;
  /** bookings: [start, end] pairs, in the order given. */
  bookings: Array<[number, number]>;
  /** jump: how far forward each square lets you move. */
  steps: number[];
  /** parcels: what each warehouse holds, and the items ordered. */
  warehouses: Warehouse[];
  order: string[];
}

const MODES: GreedyMode[] = ['bookings', 'jump', 'parcels'];
const MAX_BOOKINGS = 8;
const MAX_TIME = 99;
const MAX_SQUARES = 12;
const MAX_WAREHOUSES = 5;
const MAX_ITEMS = 8;
const NAME = /^[A-Za-z0-9]{1,8}$/;

const span = ([s, e]: [number, number]) => `${s}–${e}`;

// ---------------------------------------------------------------- bookings

const BOOKINGS_CODE = [
  'sort bookings by end time',
  'freeFrom = -∞',
  'for each booking b, in that order:',
  '    if b.start >= freeFrom:',
  '        keep b; freeFrom = b.end',
  '    else: skip b               // it overlaps the last one kept',
];

export interface BookingsResult {
  kept: Array<[number, number]>;
}

/** Parses "9-11, 10-12" into [start, end] pairs. */
export function parseBookings(text: string): { ok: true; value: Array<[number, number]> } | { ok: false; error: string } {
  const parts = text.split(',').map((p) => p.trim()).filter((p) => p !== '');
  if (parts.length > MAX_BOOKINGS) return { ok: false, error: `Use at most ${MAX_BOOKINGS} bookings.` };
  const out: Array<[number, number]> = [];
  for (const part of parts) {
    const m = /^(\d{1,2})\s*[-–]\s*(\d{1,2})$/.exec(part);
    if (!m) return { ok: false, error: `"${part}" is not a booking. Write start-end, such as 9-11.` };
    const start = Number(m[1]);
    const end = Number(m[2]);
    if (end <= start) return { ok: false, error: `${part}: a booking must end after it starts.` };
    if (end > MAX_TIME) return { ok: false, error: `${part}: keep times from 0 to ${MAX_TIME}.` };
    out.push([start, end]);
  }
  return { ok: true, value: out };
}

export function traceBookings(bookings: Array<[number, number]>): Trace<BookingsResult> {
  const steps: Step[] = [];
  const min = bookings.length ? Math.min(...bookings.map((b) => b[0])) : 0;
  const max = bookings.length ? Math.max(...bookings.map((b) => b[1])) : 1;
  // Sort by end, then start, as the Java comparator does. The sort is stable for full ties.
  const byEnd = bookings.map((b, i) => ({ b, i })).sort((x, y) => x.b[1] - y.b[1] || x.b[0] - y.b[0]);
  const state: CellState[] = byEnd.map(() => 'default');
  const kept: Array<[number, number]> = [];
  let freeFrom = -Infinity;

  const panels = (order: Array<{ b: [number, number] }>, states: CellState[], words: string[]): Panel[] => [
    {
      kind: 'timeline',
      title: 'Bookings (each one ends just before its end time)',
      min,
      max,
      rows: order.map(({ b }, r) => ({
        label: span(b),
        bars: [{ start: b[0], end: b[1], label: words[r] ?? '', state: states[r] ?? 'default' }],
      })),
    },
    {
      kind: 'timeline',
      title: 'Kept: none of these overlap',
      min,
      max,
      rows: [{ label: 'kept', bars: kept.map((b) => ({ start: b[0], end: b[1], label: span(b), state: 'found' as CellState })) }],
    },
    {
      kind: 'vars',
      title: 'State',
      vars: [
        { name: 'freeFrom', value: freeFrom === -Infinity ? '-∞' : String(freeFrom) },
        { name: 'kept', value: String(kept.length) },
      ],
    },
  ];
  const words = () => state.map((s) => (s === 'found' ? 'kept' : s === 'removed' ? 'skip' : ''));

  if (bookings.length === 0) {
    steps.push({ text: 'There are no bookings, so there is nothing to keep.', line: 0, panels: panels([], [], []) });
    return { steps, result: { kept }, resultText: 'No bookings to keep.' };
  }
  steps.push({
    text: `${bookings.length} booking${bookings.length === 1 ? '' : 's'}, as given. The rule: keep the one that ends first, because it leaves the most time for the rest.`,
    line: 0,
    panels: panels(bookings.map((b) => ({ b })), bookings.map(() => 'default'), []),
  });
  steps.push({
    text: `Sorted by end time: ${byEnd.map(({ b }) => span(b)).join(', ')}. Nothing is kept yet, so the room is free from the start.`,
    line: 1,
    panels: panels(byEnd, state, words()),
  });
  byEnd.forEach(({ b }, r) => {
    if (b[0] >= freeFrom) {
      const was = freeFrom;
      state[r] = 'found';
      kept.push(b);
      freeFrom = b[1];
      steps.push({
        text:
          was === -Infinity
            ? `${span(b)} ends first of all. Keep it. The room is now free from ${b[1]}.`
            : `${span(b)} starts at ${b[0]}, and the room is free from ${was}. Keep it. The room is now free from ${b[1]}.`,
        line: 4,
        panels: panels(byEnd, state, words()),
      });
    } else {
      state[r] = 'removed';
      const last = kept[kept.length - 1] ?? b;
      steps.push({
        text: `${span(b)} starts at ${b[0]}, before ${freeFrom}, when ${span(last)} ends. Skip it. Keeping it would mean dropping ${span(last)}, which ends sooner.`,
        line: 5,
        panels: panels(byEnd, state, words()),
      });
    }
  });
  steps.push({
    text: `Done: ${kept.length} of ${bookings.length} kept. Each choice left the room free as early as possible, so no other choice could fit more.`,
    line: 2,
    panels: panels(byEnd, state, words()),
  });
  return {
    steps,
    result: { kept },
    resultText: `Most bookings with no overlap: ${kept.length} (${kept.map(span).join(', ')}).`,
  };
}

// ---------------------------------------------------------------- jump

const JUMP_CODE = [
  'farthest = 0',
  'for i in 0 .. n - 1:',
  '    if i > farthest: return false      // nothing reaches square i',
  '    farthest = max(farthest, i + steps[i])',
  'return true',
];

export function traceJump(squares: number[]): Trace<boolean> {
  const n = squares.length;
  const steps: Step[] = [];
  let farthest = 0;
  const panel = (i: number, stuck: boolean, finished: boolean): Panel[] => {
    const reach = Math.min(farthest, n - 1);
    const cells = squares.map((v, k): Cell => {
      let state: CellState;
      if (stuck && k === i) state = 'removed';
      else if (finished && k === n - 1 && !stuck) state = 'found';
      else if (k === i && !finished) state = 'active';
      else if (k < i) state = 'done';
      else state = k <= reach ? 'window' : 'muted';
      return { value: String(v), state };
    });
    const pointers: Pointer[] = finished && !stuck ? [] : [{ index: Math.min(i, n - 1), label: 'i' }];
    return [
      {
        kind: 'sequence',
        title: 'steps[i]: how far square i lets you move',
        cells,
        pointers,
        spans: [{ from: 0, to: reach, label: `reachable: 0 to ${reach}` }],
        indices: true,
      },
      {
        kind: 'vars',
        title: 'State',
        vars: [
          { name: 'i', value: finished && !stuck ? '-' : String(i) },
          { name: 'farthest', value: String(farthest), state: 'window' },
        ],
      },
    ];
  };

  steps.push({ text: `Start on square 0, so the farthest square reached so far is 0. The last square is ${n - 1}.`, line: 0, panels: panel(0, false, false) });
  for (let i = 0; i < n; i++) {
    if (i > farthest) {
      steps.push({
        text: `Square ${i} is past the farthest reach, ${farthest}. No square before it can get here, so the last square cannot be reached.`,
        line: 2,
        panels: panel(i, true, true),
      });
      return { steps, result: false, resultText: `Stuck: nothing reaches square ${i}, so the last square is out of reach.` };
    }
    const before = farthest;
    farthest = Math.max(farthest, i + (squares[i] ?? 0));
    steps.push({
      text:
        farthest > before
          ? `Square ${i} is within reach. From here you can move up to ${squares[i]}, to square ${i + (squares[i] ?? 0)}. The farthest reach grows to ${farthest}.`
          : `Square ${i} is within reach. From here you get to square ${i + (squares[i] ?? 0)} at most, which is no farther than ${before}.`,
      line: 3,
      panels: panel(i, false, false),
    });
  }
  steps.push({
    text: `Every square up to ${n - 1} was within reach, so the last square can be reached. One pass, and no square looked at twice.`,
    line: 4,
    panels: panel(n - 1, false, true),
  });
  return { steps, result: true, resultText: `Yes: the last square, ${n - 1}, can be reached.` };
}

// ---------------------------------------------------------------- parcels

const PARCELS_CODE = [
  'needed = every item in the order',
  'while needed is not empty:',
  '    w = the warehouse holding the most needed items',
  '    if w holds none: stop       // an item is in no warehouse',
  '    send a parcel from w; remove its items from needed',
  'check: try every group of warehouses; keep the smallest that holds all',
];

export interface ParcelsResult {
  /** The greedy parcels in the order chosen, or null if some item is in no warehouse. */
  greedy: Array<{ warehouse: string; items: string[] }> | null;
  /** The warehouses in a smallest group that holds every item, in list order. */
  best: string[] | null;
}

/** "mumbai: shoes socks; delhi: bottle" into warehouses. */
export function parseWarehouses(text: string): { ok: true; value: Warehouse[] } | { ok: false; error: string } {
  const parts = text.split(';').map((p) => p.trim()).filter((p) => p !== '');
  if (parts.length === 0) return { ok: false, error: 'Add at least one warehouse, such as "mumbai: shoes socks".' };
  if (parts.length > MAX_WAREHOUSES) return { ok: false, error: `Use at most ${MAX_WAREHOUSES} warehouses.` };
  const out: Warehouse[] = [];
  for (const part of parts) {
    const m = /^([^:]+):(.*)$/.exec(part);
    if (!m) return { ok: false, error: `"${part}": write the warehouse name, a colon, then its items.` };
    const name = (m[1] ?? '').trim();
    if (!NAME.test(name)) return { ok: false, error: `"${name}": use 1 to 8 letters or digits for a warehouse name.` };
    if (out.some((w) => w.name === name)) return { ok: false, error: `Two warehouses are called ${name}.` };
    const items = words(m[2] ?? '');
    if (!items.ok) return items;
    out.push({ name, items: [...new Set(items.value)] });
  }
  return { ok: true, value: out };
}

function words(text: string): { ok: true; value: string[] } | { ok: false; error: string } {
  const list = text.trim() === '' ? [] : text.trim().split(/[\s,]+/);
  for (const w of list) if (!NAME.test(w)) return { ok: false, error: `"${w}": use 1 to 8 letters or digits for an item.` };
  return { ok: true, value: list };
}

/** Bit i of a group set: warehouse i is in it. The smallest group that holds every item; the lowest number among ties. */
export function smallestGroup(warehouses: Warehouse[], order: string[]): number | null {
  let best: number | null = null;
  for (let group = 0; group < 1 << warehouses.length; group++) {
    if (best !== null && popcount(group) >= popcount(best)) continue;
    const held = new Set(warehouses.filter((_, i) => (group >> i) & 1).flatMap((w) => w.items));
    if (order.every((item) => held.has(item))) best = group;
  }
  return best;
}

const popcount = (x: number) => {
  let count = 0;
  for (let v = x; v !== 0; v &= v - 1) count++;
  return count;
};

export function traceParcels(warehouses: Warehouse[], orderInput: string[]): Trace<ParcelsResult> {
  const order = [...new Set(orderInput)];
  const steps: Step[] = [];
  const needed = new Set(order);
  const sentBy = new Map<string, string>(); // item -> warehouse that sent it
  const parcels: Array<{ warehouse: string; items: string[] }> = [];

  const table = (active: string | null, group: number | null): Panel => ({
    kind: 'table',
    title: '● the warehouse holds this item',
    corner: 'from \\ item',
    columns: order,
    rows: warehouses.map((w, r) => ({
      header: w.name,
      cells: order.map((item): Cell => {
        const holds = w.items.includes(item);
        let state: CellState = 'default';
        if (group !== null) state = (group >> r) & 1 && holds ? 'found' : 'muted';
        else if (sentBy.get(item) === w.name) state = 'found';
        else if (!needed.has(item)) state = 'muted';
        else if (w.name === active && holds) state = 'active';
        return { value: holds ? '●' : '', state };
      }),
    })),
  });
  const counts = (): Panel => ({
    kind: 'vars',
    title: 'Needed items each warehouse holds',
    vars: warehouses.map((w) => ({ name: w.name, value: String(w.items.filter((i) => needed.has(i)).length) })),
  });

  steps.push({
    text:
      order.length === 0
        ? 'The order is empty, so no parcel is needed.'
        : `The order has ${order.length} item${order.length === 1 ? '' : 's'}. Each parcel comes from one warehouse. Greedy rule: each time, take the warehouse that holds the most of what is still needed.`,
    line: 0,
    panels: [table(null, null), counts()],
  });
  let round = 0;
  while (needed.size > 0) {
    round++;
    let best: Warehouse | null = null;
    let bestItems: string[] = [];
    for (const w of warehouses) {
      const items = w.items.filter((i) => needed.has(i)).sort();
      if (items.length > bestItems.length) {
        best = w;
        bestItems = items;
      }
    }
    if (!best) {
      const missing = [...needed].sort();
      steps.push({
        text: `No warehouse holds ${missing.join(', ')}. The order cannot be sent in full.`,
        line: 3,
        panels: [table(null, null), counts()],
      });
      return { steps, result: { greedy: null, best: null }, resultText: `No warehouse holds ${missing.join(', ')}, so the order cannot be sent in full.` };
    }
    const chosen = best;
    const ties = warehouses.filter((w) => w !== chosen && w.items.filter((i) => needed.has(i)).length === bestItems.length).map((w) => w.name);
    steps.push({
      text: `Round ${round}: ${chosen.name} holds ${bestItems.length} of the ${needed.size} items still needed${ties.length ? `, as many as ${ties.join(' and ')}; ties go to the warehouse listed first` : ', more than any other'}.`,
      line: 2,
      panels: [table(chosen.name, null), counts()],
    });
    for (const item of bestItems) {
      needed.delete(item);
      sentBy.set(item, chosen.name);
    }
    parcels.push({ warehouse: chosen.name, items: bestItems });
    steps.push({
      text: `Send a parcel from ${chosen.name} with ${bestItems.join(', ')}. ${needed.size === 0 ? 'Nothing is left.' : `Still needed: ${[...needed].sort().join(', ')}.`}`,
      line: 4,
      panels: [table(null, null), counts()],
    });
  }
  const group = smallestGroup(warehouses, order) ?? 0;
  const bestNames = warehouses.filter((_, i) => (group >> i) & 1).map((w) => w.name);
  const lost = parcels.length > bestNames.length;
  steps.push({
    text:
      order.length === 0
        ? 'No parcels, and no group of warehouses could do better.'
        : lost
          ? `Greedy sent ${parcels.length} parcels. Trying every group of warehouses finds ${bestNames.join(' and ')}, which between them hold everything: ${bestNames.length} parcel${bestNames.length === 1 ? '' : 's'}. The first choice looked best and was not.`
          : `Greedy sent ${parcels.length} parcel${parcels.length === 1 ? '' : 's'}. Trying every group of warehouses finds none smaller, so greedy happened to be right this time.`,
    line: 5,
    panels: [table(null, order.length === 0 ? null : group), counts()],
  });
  return {
    steps,
    result: { greedy: parcels, best: bestNames },
    resultText:
      order.length === 0
        ? 'Nothing to send.'
        : lost
          ? `Greedy: ${parcels.length} parcels. Best: ${bestNames.length} (${bestNames.join(', ')}).`
          : `Greedy: ${parcels.length} parcel${parcels.length === 1 ? '' : 's'}, which is the best possible here.`,
  };
}

// ---------------------------------------------------------------- algorithm

export const greedy: Algorithm<GreedyInput, unknown> = {
  id: 'greedy',
  title: 'Greedy choices',
  fields: [
    {
      name: 'mode',
      label: 'Problem',
      kind: 'select',
      options: [
        { value: 'bookings', label: 'Most bookings with no overlap (greedy is right)' },
        { value: 'jump', label: 'Reach the last square (greedy is right)' },
        { value: 'parcels', label: 'Fewest parcels from warehouses (greedy can fail)' },
      ],
    },
    { name: 'bookings', label: 'Bookings, start-end (comma separated)', kind: 'text', help: `Up to ${MAX_BOOKINGS}, times from 0 to ${MAX_TIME}.`, showWhen: { field: 'mode', values: ['bookings'] } },
    { name: 'squares', label: 'Steps from each square (comma separated)', kind: 'text', help: `From 1 to ${MAX_SQUARES} numbers, each 0 to 9.`, showWhen: { field: 'mode', values: ['jump'] } },
    { name: 'warehouses', label: 'Warehouses: name, colon, items (semicolon between)', kind: 'text', help: `Up to ${MAX_WAREHOUSES} warehouses.`, showWhen: { field: 'mode', values: ['parcels'] } },
    { name: 'order', label: 'Items ordered (space separated)', kind: 'text', help: `Up to ${MAX_ITEMS} items.`, showWhen: { field: 'mode', values: ['parcels'] } },
  ],
  defaults: {
    mode: 'bookings',
    bookings: '9-11, 10-12, 11-13, 13-15, 9-15',
    squares: '2, 3, 1, 1, 4',
    warehouses: 'mumbai: shoes socks cap bag; delhi: shoes socks bottle; chennai: cap bag watch',
    order: 'shoes socks cap bag bottle watch',
  },
  presets: [
    { label: 'Room bookings', values: { mode: 'bookings', bookings: '9-11, 10-12, 11-13, 13-15, 9-15' } },
    { label: 'Shortest first would fail', values: { mode: 'bookings', bookings: '0-5, 4-7, 6-11' } },
    { label: 'Reach the end', values: { mode: 'jump', squares: '2, 3, 1, 1, 4' } },
    { label: 'Stuck on a zero', values: { mode: 'jump', squares: '3, 2, 1, 0, 4' } },
    {
      label: 'Warehouses: greedy fails',
      values: { mode: 'parcels', warehouses: 'mumbai: shoes socks cap bag; delhi: shoes socks bottle; chennai: cap bag watch', order: 'shoes socks cap bag bottle watch' },
    },
    { label: 'Warehouses: greedy is fine', values: { mode: 'parcels', warehouses: 'pune: tea mug; goa: mug fan; agra: fan', order: 'tea mug fan' } },
  ],
  parse(values): ParseResult<GreedyInput> {
    const raw = values.mode ?? 'bookings';
    const mode: GreedyMode = MODES.find((m) => m === raw) ?? 'bookings';
    const empty: GreedyInput = { mode, bookings: [], steps: [], warehouses: [], order: [] };
    if (mode === 'bookings') {
      const b = parseBookings(values.bookings ?? '');
      return b.ok ? ok({ ...empty, bookings: b.value }) : fail(b.error);
    }
    if (mode === 'jump') {
      const s = parseIntList(values.squares ?? '', { label: 'Steps', min: 0, max: 9, minLength: 1, maxLength: MAX_SQUARES });
      return s.ok ? ok({ ...empty, steps: s.value }) : fail(s.error);
    }
    const w = parseWarehouses(values.warehouses ?? '');
    if (!w.ok) return fail(w.error);
    const o = words(values.order ?? '');
    if (!o.ok) return fail(o.error);
    const order = [...new Set(o.value)];
    if (order.length > MAX_ITEMS) return fail(`Order at most ${MAX_ITEMS} different items.`);
    return ok({ ...empty, warehouses: w.value, order });
  },
  run(input) {
    if (input.mode === 'jump') return traceJump(input.steps);
    if (input.mode === 'parcels') return traceParcels(input.warehouses, input.order);
    return traceBookings(input.bookings);
  },
  pseudocode(input) {
    if (input.mode === 'jump') return JUMP_CODE;
    if (input.mode === 'parcels') return PARCELS_CODE;
    return BOOKINGS_CODE;
  },
};
