/**
 * Binary search, three ways:
 *  - find:           the index of a target in a sorted list, or -1
 *  - first-at-least: the first index whose value is at least the target (the insertion point)
 *  - price-tier:     the unit price for a quantity, from tiers sorted by minimum quantity
 *
 * Mirrors examples/.../dsa/binarysearch/BinarySearch.java and PriceTiers.java.
 */
import { fail, ok, parseIntList, parseIntValue } from './input.ts';
import type { Algorithm, Cell, CellState, Panel, ParseResult, Pointer, Step, Trace } from './types.ts';

export interface Tier {
  minQuantity: number;
  unitPrice: number;
}

export type BinarySearchInput =
  | { mode: 'find'; values: number[]; target: number }
  | { mode: 'first-at-least'; values: number[]; target: number }
  | { mode: 'price-tier'; tiers: Tier[]; quantity: number };

const rupees = (n: number) => `₹${n.toLocaleString('en-IN')}`;

function rangeCells(values: string[], lo: number, hi: number, mid: number, opts: { notes?: string[]; end?: boolean; found?: number; best?: number }): Cell[] {
  const cells = values.map((value, i): Cell => {
    let state: CellState = i >= lo && i <= hi ? 'window' : 'muted';
    if (i === opts.best) state = 'compare';
    if (i === mid) state = 'active';
    if (i === opts.found) state = 'found';
    const note = opts.notes?.[i];
    return note === undefined ? { value, state } : { value, state, note };
  });
  if (opts.end) {
    const n = values.length;
    cells.push({ value: 'end', state: opts.found === n ? 'found' : mid === n ? 'active' : hi === n ? 'window' : 'muted', note: 'none' });
  }
  return cells;
}

/** Pointers that fall inside the drawn cells; lo and hi may step outside the list. */
function pointers(list: Array<[number, string]>, size: number): Pointer[] {
  return list.filter(([index]) => index >= 0 && index < size).map(([index, label]) => ({ index, label }));
}

// ---------------------------------------------------------------- find

const FIND_CODE = [
  'lo = 0; hi = n - 1               // the answer, if any, is in [lo, hi]',
  'while lo <= hi:',
  '    mid = (lo + hi) >>> 1',
  '    if values[mid] == target: return mid',
  '    if values[mid] < target: lo = mid + 1   // drop mid and everything left',
  '    else: hi = mid - 1                      // drop mid and everything right',
  'return -1',
];

export function traceFind(values: number[], target: number): Trace<number> {
  const steps: Step[] = [];
  const shown = values.map(String);
  let lo = 0;
  let hi = values.length - 1;
  const vars = (mid?: number): Panel => ({
    kind: 'vars',
    title: 'State',
    vars: [
      { name: 'target', value: String(target) },
      { name: 'range', value: lo <= hi ? `[${lo}, ${hi}], ${hi - lo + 1} left` : 'empty' },
      ...(mid === undefined ? [] : [{ name: 'values[mid]', value: String(values[mid]), state: 'active' as CellState }]),
    ],
  });
  const seq = (mid: number, found?: number): Panel => ({
    kind: 'sequence',
    title: 'Sorted values',
    cells: rangeCells(shown, lo, hi, mid, found === undefined ? {} : { found }),
    indices: true,
    pointers: pointers([[lo, 'lo'], [mid, 'mid'], [hi, 'hi']], values.length),
    emptyText: 'No values',
  });

  steps.push({
    text: values.length === 0 ? 'There are no values, so the range is empty from the start.' : `The target is somewhere in [0, ${hi}], if it is here at all. Look at the middle.`,
    line: 0,
    panels: [seq(-1), vars()],
  });
  let probes = 0;
  while (lo <= hi) {
    const mid = (lo + hi) >>> 1;
    const v = values[mid] ?? 0;
    probes++;
    if (v === target) {
      steps.push({ text: `values[${mid}] is ${v}, the target. Found it after ${probes} look${probes === 1 ? '' : 's'}.`, line: 3, panels: [seq(mid, mid), vars(mid)] });
      return { steps, result: mid, resultText: `Found ${target} at index ${mid}, after ${probes} look${probes === 1 ? '' : 's'} at the middle.` };
    }
    if (v < target) {
      steps.push({ text: `values[${mid}] is ${v}, less than ${target}. The list is sorted, so ${v} and everything left of it are too small.`, line: 4, panels: [seq(mid), vars(mid)] });
      lo = mid + 1;
    } else {
      steps.push({ text: `values[${mid}] is ${v}, more than ${target}. Everything from index ${mid} rightwards is too big.`, line: 5, panels: [seq(mid), vars(mid)] });
      hi = mid - 1;
    }
  }
  if (values.length > 0) {
    steps.push({ text: `lo (${lo}) has passed hi (${hi}): the range is empty, so ${target} is not in the list.`, line: 6, panels: [seq(-1), vars()] });
  }
  return { steps, result: -1, resultText: `${target} is not in the list: -1, after ${probes} look${probes === 1 ? '' : 's'}.` };
}

// ---------------------------------------------------------------- first at least

const FIRST_CODE = [
  'lo = 0; hi = n                   // the answer is in [lo, hi]; n means none',
  'while lo < hi:',
  '    mid = (lo + hi) >>> 1',
  '    if values[mid] >= target: hi = mid    // mid could be the answer: keep it',
  '    else: lo = mid + 1                    // mid is too small: drop it',
  'return lo                        // lo == hi',
];

export function traceFirstAtLeast(values: number[], target: number): Trace<number> {
  const steps: Step[] = [];
  const shown = values.map(String);
  let lo = 0;
  let hi = values.length;
  const seq = (mid: number, found?: number): Panel => ({
    kind: 'sequence',
    title: 'Sorted values',
    cells: rangeCells(shown, lo, hi, mid, found === undefined ? { end: true } : { end: true, found }),
    indices: true,
    pointers: pointers([[lo, 'lo'], [mid, 'mid'], [hi, 'hi']], values.length + 1),
  });
  const vars = (mid?: number): Panel => ({
    kind: 'vars',
    title: 'State',
    vars: [
      { name: 'target', value: String(target) },
      { name: 'range', value: `[${lo}, ${hi}]` },
      ...(mid === undefined ? [] : [{ name: 'values[mid]', value: String(values[mid]), state: 'active' as CellState }]),
    ],
  });

  steps.push({
    text: `The answer is an index from 0 to ${values.length}. Index ${values.length}, "end", means every value is smaller than ${target}.`,
    line: 0,
    panels: [seq(-1), vars()],
  });
  while (lo < hi) {
    const mid = (lo + hi) >>> 1;
    const v = values[mid] ?? 0;
    if (v >= target) {
      steps.push({ text: `values[${mid}] is ${v}, at least ${target}. It could be the first one, so keep it: hi = ${mid}.`, line: 3, panels: [seq(mid), vars(mid)] });
      hi = mid;
    } else {
      steps.push({ text: `values[${mid}] is ${v}, less than ${target}. It and everything left of it are out: lo = ${mid + 1}.`, line: 4, panels: [seq(mid), vars(mid)] });
      lo = mid + 1;
    }
  }
  const at = lo;
  steps.push({
    text:
      at === values.length
        ? `lo and hi meet at ${at}, the end. No value is at least ${target}; ${target} would go after the last one.`
        : `lo and hi meet at ${at}. values[${at}] = ${values[at]} is the first value that is at least ${target}.`,
    line: 5,
    panels: [seq(-1, at), vars()],
  });
  return {
    steps,
    result: at,
    resultText: at === values.length ? `Index ${at}: every value is less than ${target}.` : `Index ${at}: ${values[at]} is the first value at least ${target}.`,
  };
}

// ---------------------------------------------------------------- price tiers

const TIER_CODE = [
  'lo = 0; hi = t                   // find the first tier whose minimum is > quantity',
  'while lo < hi:',
  '    mid = (lo + hi) >>> 1',
  '    if minimum[mid] > quantity: hi = mid',
  '    else: lo = mid + 1',
  'return price[lo - 1]             // the tier just before it applies',
];

export function traceTier(tiers: Tier[], quantity: number): Trace<number> {
  if (tiers.length === 0 || tiers[0]?.minQuantity !== 1) throw new Error('The first tier must start at quantity 1');
  if (tiers.some((t, i) => i > 0 && t.minQuantity <= (tiers[i - 1]?.minQuantity ?? 0))) throw new Error('Tiers must have strictly increasing minimums');
  if (quantity < 1) throw new Error('quantity must be at least 1');
  const steps: Step[] = [];
  const shown = tiers.map((t) => `${t.minQuantity}+`);
  const notes = tiers.map((t) => rupees(t.unitPrice));
  let lo = 0;
  let hi = tiers.length;
  const seq = (mid: number, found?: number): Panel => ({
    kind: 'sequence',
    title: 'Tiers by minimum quantity',
    // While searching, tier lo - 1 is the best answer so far: it is drawn dashed and marked "best".
    cells: rangeCells(shown, lo, hi, mid, found === undefined ? { notes, end: true, best: lo - 1 } : { notes, end: true, found }),
    indices: true,
    pointers: pointers(found === undefined ? [[lo - 1, 'best'], [lo, 'lo'], [mid, 'mid'], [hi, 'hi']] : [[lo, 'lo'], [hi, 'hi']], tiers.length + 1),
  });
  const vars = (mid?: number): Panel => ({
    kind: 'vars',
    title: 'State',
    vars: [
      { name: 'quantity', value: String(quantity) },
      { name: 'range', value: `[${lo}, ${hi}]` },
      ...(mid === undefined ? [] : [{ name: 'minimum[mid]', value: String(tiers[mid]?.minQuantity), state: 'active' as CellState }]),
    ],
  });

  steps.push({
    text: `Which tier does ${quantity} fall in? Look for the first tier whose minimum is more than ${quantity}; the tier before it applies.`,
    line: 0,
    panels: [seq(-1), vars()],
  });
  while (lo < hi) {
    const mid = (lo + hi) >>> 1;
    const min = tiers[mid]?.minQuantity ?? 0;
    if (min > quantity) {
      steps.push({ text: `Tier ${mid} starts at ${min}, more than ${quantity}. ${quantity} is below it: hi = ${mid}.`, line: 3, panels: [seq(mid), vars(mid)] });
      hi = mid;
    } else {
      steps.push({ text: `Tier ${mid} starts at ${min}, which ${quantity} reaches. It is the best tier so far; a later one may still apply: lo = ${mid + 1}.`, line: 4, panels: [seq(mid), vars(mid)] });
      lo = mid + 1;
    }
  }
  const tier = lo - 1;
  const t = tiers[tier] ?? { minQuantity: 1, unitPrice: 0 };
  const next = tiers[lo];
  steps.push({
    text: `lo and hi meet at ${lo}. ${next ? `Tier ${lo} starts at ${next.minQuantity}, too many for ${quantity}` : 'No tier starts above it'}, so tier ${tier} (${t.minQuantity}+) applies: ${rupees(t.unitPrice)} each.`,
    line: 5,
    panels: [seq(-1, tier), vars()],
  });
  return {
    steps,
    result: t.unitPrice,
    resultText: `${quantity} unit${quantity === 1 ? '' : 's'} at ${rupees(t.unitPrice)} each (the ${t.minQuantity}+ tier): ${rupees(t.unitPrice * quantity)} in total.`,
  };
}

// ---------------------------------------------------------------- algorithm

function parseTiers(text: string): { ok: true; value: Tier[] } | { ok: false; error: string } {
  const parts = text
    .split(',')
    .map((s) => s.trim())
    .filter(Boolean);
  if (parts.length === 0) return { ok: false, error: 'Tiers: enter at least one tier, starting at 1.' };
  if (parts.length > 8) return { ok: false, error: 'Tiers: enter at most 8.' };
  const value: Tier[] = [];
  for (const part of parts) {
    const m = /^(\d{1,6})\s*=\s*(\d{1,6})$/.exec(part);
    if (!m) return { ok: false, error: 'Tiers: write each as minimum=price, for example 10=220.' };
    value.push({ minQuantity: Number(m[1]), unitPrice: Number(m[2]) });
  }
  if (value[0]?.minQuantity !== 1) return { ok: false, error: 'Tiers: the first tier must start at quantity 1.' };
  if (value.some((t, i) => i > 0 && t.minQuantity <= (value[i - 1]?.minQuantity ?? 0))) {
    return { ok: false, error: 'Tiers: each minimum must be larger than the one before.' };
  }
  return { ok: true, value };
}

export const binarySearch: Algorithm<BinarySearchInput, unknown> = {
  id: 'binary-search',
  title: 'Binary search',
  fields: [
    {
      name: 'mode',
      label: 'Problem',
      kind: 'select',
      options: [
        { value: 'find', label: 'Find a value' },
        { value: 'first-at-least', label: 'First value at least the target (insertion point)' },
        { value: 'price-tier', label: 'Price tier for a quantity' },
      ],
    },
    { name: 'values', label: 'Sorted values (comma separated)', kind: 'text', help: 'Up to 16 whole numbers, smallest first.', showWhen: { field: 'mode', values: ['find', 'first-at-least'] } },
    { name: 'target', label: 'Target', kind: 'number', showWhen: { field: 'mode', values: ['find', 'first-at-least'] } },
    { name: 'tiers', label: 'Tiers (minimum=price in ₹, comma separated)', kind: 'text', help: 'Up to 8, starting at 1, minimums rising.', showWhen: { field: 'mode', values: ['price-tier'] } },
    { name: 'quantity', label: 'Quantity', kind: 'number', showWhen: { field: 'mode', values: ['price-tier'] } },
  ],
  defaults: {
    mode: 'find',
    values: '99, 149, 199, 249, 299, 349, 399, 449',
    target: '349',
    tiers: '1=250, 10=220, 50=200, 100=180',
    quantity: '12',
  },
  presets: [
    { label: 'Find 349', values: { mode: 'find', values: '99, 149, 199, 249, 299, 349, 399, 449', target: '349' } },
    { label: 'Not there: 300', values: { mode: 'find', values: '99, 149, 199, 249, 299, 349, 399, 449', target: '300' } },
    { label: 'First at least 2, with repeats', values: { mode: 'first-at-least', values: '1, 2, 2, 2, 3', target: '2' } },
    { label: 'Past the end', values: { mode: 'first-at-least', values: '99, 149, 199', target: '500' } },
    { label: 'Tier for 12 units', values: { mode: 'price-tier', tiers: '1=250, 10=220, 50=200, 100=180', quantity: '12' } },
    { label: 'Tier boundary: 50', values: { mode: 'price-tier', tiers: '1=250, 10=220, 50=200, 100=180', quantity: '50' } },
  ],
  parse(values): ParseResult<BinarySearchInput> {
    const mode = values.mode ?? 'find';
    if (mode === 'price-tier') {
      const tiers = parseTiers(values.tiers ?? '');
      if (!tiers.ok) return fail(tiers.error);
      const quantity = parseIntValue(values.quantity ?? '', 'Quantity', 1, 1_000_000);
      if (!quantity.ok) return fail(quantity.error);
      return ok({ mode: 'price-tier', tiers: tiers.value, quantity: quantity.value });
    }
    const list = parseIntList(values.values ?? '', { label: 'Values', maxLength: 16 });
    if (!list.ok) return fail(list.error);
    if (list.value.some((v, i) => i > 0 && v < (list.value[i - 1] ?? 0))) return fail('Values: binary search needs sorted input. Sort them first.');
    const target = parseIntValue(values.target ?? '', 'Target', -999, 999);
    if (!target.ok) return fail(target.error);
    return ok({ mode: mode === 'first-at-least' ? 'first-at-least' : 'find', values: list.value, target: target.value });
  },
  run(input) {
    if (input.mode === 'price-tier') return traceTier(input.tiers, input.quantity);
    if (input.mode === 'first-at-least') return traceFirstAtLeast(input.values, input.target);
    return traceFind(input.values, input.target);
  },
  pseudocode(input) {
    if (input.mode === 'price-tier') return TIER_CODE;
    if (input.mode === 'first-at-least') return FIRST_CODE;
    return FIND_CODE;
  },
};
