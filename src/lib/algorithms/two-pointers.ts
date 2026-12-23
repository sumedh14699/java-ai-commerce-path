/**
 * Two pointers, three ways:
 *  - pair-sum: two values in a sorted list that add up to a target (pointers move inwards)
 *  - dedupe:   remove repeats from a sorted list in place (read and write pointers)
 *  - merge:    merge two price lists sorted by SKU, keeping the lower price (the engineering use)
 *
 * Mirrors examples/.../dsa/twopointers/TwoPointers.java and PriceListMerger.java.
 */
import { fail, ok, parseIntList, parseIntValue } from './input.ts';
import type { Algorithm, Cell, CellState, ParseResult, Step, Trace } from './types.ts';

export interface PriceEntry {
  sku: string;
  price: number;
}

export type TwoPointersInput =
  | { mode: 'pair-sum'; values: number[]; target: number }
  | { mode: 'dedupe'; values: number[] }
  | { mode: 'merge'; base: PriceEntry[]; promo: PriceEntry[] };

// ---------------------------------------------------------------- pair sum

const PAIR_CODE = [
  'left = 0; right = n - 1',
  'while left < right:',
  '    sum = values[left] + values[right]',
  '    if sum == target: return (left, right)',
  '    if sum < target: left += 1     // need a bigger sum',
  '    else: right -= 1               // need a smaller sum',
  'return no pair',
];

export function tracePairSum(values: number[], target: number): Trace<[number, number] | null> {
  const steps: Step[] = [];
  let left = 0;
  let right = values.length - 1;
  const cells = (found = false): Cell[] =>
    values.map((v, i) => ({
      value: String(v),
      state: (i === left || i === right ? (found ? 'found' : 'active') : i < left || i > right ? 'removed' : 'window') as CellState,
    }));
  const pointers = () => (values.length === 0 ? [] : [{ index: left, label: 'left' }, { index: right, label: 'right' }].filter((p) => p.index >= 0 && p.index < values.length));

  steps.push({
    text:
      values.length < 2
        ? `With ${values.length} value${values.length === 1 ? '' : 's'} there is no pair to try.`
        : `The values are sorted. Start with the smallest (left) and the largest (right).`,
    line: 0,
    panels: [{ kind: 'sequence', title: 'Sorted values', cells: cells(), indices: true, pointers: pointers(), emptyText: 'No values' }],
  });

  while (left < right) {
    const a = values[left] ?? 0;
    const b = values[right] ?? 0;
    const sum = a + b;
    const vars = { kind: 'vars' as const, title: 'State', vars: [{ name: 'target', value: String(target) }, { name: 'sum', value: `${a} + ${b} = ${sum}`, state: 'active' as CellState }] };
    if (sum === target) {
      steps.push({ text: `${a} + ${b} = ${sum}, the target. Done.`, line: 3, panels: [{ kind: 'sequence', title: 'Sorted values', cells: cells(true), indices: true, pointers: pointers() }, vars] });
      return { steps, result: [left, right], resultText: `Found ${a} + ${b} = ${target} at indices ${left} and ${right}.` };
    }
    if (sum < target) {
      steps.push({
        text: `${a} + ${b} = ${sum}, less than ${target}. Even the largest value left is not enough with ${a}, so ${a} cannot be in a pair. Move left.`,
        line: 4,
        panels: [{ kind: 'sequence', title: 'Sorted values', cells: cells(), indices: true, pointers: pointers() }, vars],
      });
      left++;
    } else {
      steps.push({
        text: `${a} + ${b} = ${sum}, more than ${target}. Even the smallest value left is too much with ${b}, so ${b} cannot be in a pair. Move right.`,
        line: 5,
        panels: [{ kind: 'sequence', title: 'Sorted values', cells: cells(), indices: true, pointers: pointers() }, vars],
      });
      right--;
    }
  }
  if (values.length >= 2) {
    steps.push({
      text: 'The pointers met. Every value was ruled out once, so no pair adds up to the target.',
      line: 6,
      panels: [{ kind: 'sequence', title: 'Sorted values', cells: values.map((v) => ({ value: String(v), state: 'removed' })), indices: true }],
    });
  }
  return { steps, result: null, resultText: `No two values add up to ${target}.` };
}

// ---------------------------------------------------------------- dedupe

const DEDUPE_CODE = [
  'if n == 0: return 0',
  'write = 1',
  'for read from 1 to n-1:',
  '    if values[read] != values[write-1]:',
  '        values[write] = values[read]; write += 1',
  'return write                       // distinct values are in [0, write)',
];

export function traceDedupe(input: number[]): Trace<number[]> {
  const values = [...input];
  const steps: Step[] = [];
  const cells = (read: number, write: number): Cell[] =>
    values.map((v, i) => ({ value: String(v), state: (i === read ? 'active' : i < write ? 'found' : i < read ? 'muted' : 'default') as CellState }));
  if (values.length === 0) {
    steps.push({ text: 'No values, so there are no distinct values either.', line: 0, panels: [{ kind: 'sequence', title: 'Sorted values', cells: [], emptyText: 'No values' }] });
    return { steps, result: [], resultText: 'No values: 0 distinct.' };
  }
  let write = 1;
  steps.push({
    text: `The first value, ${values[0]}, is always kept. write points to where the next new value goes.`,
    line: 1,
    panels: [{ kind: 'sequence', title: 'Sorted values (changed in place)', cells: cells(-1, write), indices: true, pointers: values.length > 1 ? [{ index: 1, label: 'write' }] : [] }],
  });
  for (let read = 1; read < values.length; read++) {
    const v = values[read] ?? 0;
    const last = values[write - 1] ?? 0;
    const pointers = [
      { index: read, label: 'read' },
      ...(write < values.length && write !== read ? [{ index: write, label: 'write' }] : []),
    ];
    if (v !== last) {
      values[write] = v;
      write++;
      steps.push({
        text: `${v} differs from the last kept value, ${last}. Copy it to position ${write - 1} and move write.`,
        line: 4,
        panels: [{ kind: 'sequence', title: 'Sorted values (changed in place)', cells: cells(read, write), indices: true, pointers }],
      });
    } else {
      steps.push({
        text: `${v} repeats the last kept value. Skip it: only read moves.`,
        line: 3,
        panels: [{ kind: 'sequence', title: 'Sorted values (changed in place)', cells: cells(read, write), indices: true, pointers }],
      });
    }
  }
  const distinct = values.slice(0, write);
  steps.push({
    text: `Done. The first ${write} positions hold the distinct values; the rest are leftovers to ignore.`,
    line: 5,
    panels: [
      { kind: 'sequence', title: 'Sorted values (changed in place)', cells: values.map((v, i) => ({ value: String(v), state: i < write ? 'found' : 'muted' })), indices: true, spans: [{ from: 0, to: write - 1, label: 'distinct' }] },
    ],
  });
  return { steps, result: distinct, resultText: `${write} distinct value${write === 1 ? '' : 's'}: ${distinct.join(', ')}.` };
}

// ---------------------------------------------------------------- merge

const MERGE_CODE = [
  'i = 0; j = 0',
  'while i < base.size and j < promo.size:',
  '    if base[i].sku < promo[j].sku: take base[i]; i += 1',
  '    else if base[i].sku > promo[j].sku: take promo[j]; j += 1',
  '    else: take the cheaper; i += 1; j += 1',
  'take whatever is left in either list',
];

const label = (e: PriceEntry) => `${e.sku} ₹${e.price}`;

export function traceMerge(base: PriceEntry[], promo: PriceEntry[]): Trace<PriceEntry[]> {
  for (const [name, list] of [['base', base], ['promo', promo]] as const) {
    for (let k = 1; k < list.length; k++) {
      if ((list[k - 1]?.sku ?? '') >= (list[k]?.sku ?? '')) throw new Error(`${name} must be sorted by SKU with no repeats`);
    }
  }
  const steps: Step[] = [];
  const merged: PriceEntry[] = [];
  let i = 0;
  let j = 0;
  const panels = (active: 'both' | 'base' | 'promo' | 'none') => [
    {
      kind: 'sequence' as const,
      title: 'Base price list',
      cells: base.map((e, k): Cell => ({ value: e.sku, note: `₹${e.price}`, state: k < i ? 'done' : k === i && (active === 'both' || active === 'base') ? 'active' : 'default' })),
      pointers: i < base.length ? [{ index: i, label: 'i' }] : [],
      emptyText: 'Empty',
    },
    {
      kind: 'sequence' as const,
      title: 'Promotion price list',
      cells: promo.map((e, k): Cell => ({ value: e.sku, note: `₹${e.price}`, state: k < j ? 'done' : k === j && (active === 'both' || active === 'promo') ? 'active' : 'default' })),
      pointers: j < promo.length ? [{ index: j, label: 'j' }] : [],
      emptyText: 'Empty',
    },
    {
      kind: 'sequence' as const,
      title: 'Merged: lowest price per SKU',
      cells: merged.map((e, k): Cell => ({ value: e.sku, note: `₹${e.price}`, state: k === merged.length - 1 ? 'found' : 'done' })),
      emptyText: 'Nothing yet',
    },
  ];

  steps.push({ text: 'Both lists are sorted by SKU. Point i at the start of one and j at the start of the other.', line: 0, panels: panels('both') });
  while (i < base.length && j < promo.length) {
    const a = base[i];
    const b = promo[j];
    if (!a || !b) break;
    if (a.sku < b.sku) {
      merged.push(a);
      i++;
      steps.push({ text: `${a.sku} comes before ${b.sku}, so no promotion can price it. Take the base price.`, line: 2, panels: panels('both') });
    } else if (a.sku > b.sku) {
      merged.push(b);
      j++;
      steps.push({ text: `${b.sku} comes before ${a.sku}: only the promotion list has it. Take that price.`, line: 3, panels: panels('both') });
    } else {
      const cheaper = a.price <= b.price ? a : b;
      merged.push(cheaper);
      i++;
      j++;
      steps.push({
        text: `Both lists price ${a.sku}: ₹${a.price} and ₹${b.price}. Keep ₹${cheaper.price} and move both pointers.`,
        line: 4,
        panels: panels('both'),
      });
    }
  }
  const rest = [...base.slice(i), ...promo.slice(j)];
  if (rest.length > 0) {
    merged.push(...rest);
    i = base.length;
    j = promo.length;
    steps.push({ text: `One list is used up. Copy the ${rest.length} entr${rest.length === 1 ? 'y' : 'ies'} left in the other.`, line: 5, panels: panels('none') });
  }
  return { steps, result: merged, resultText: `${merged.length} SKU${merged.length === 1 ? '' : 's'}: ${merged.map(label).join(', ') || 'none'}.` };
}

// ---------------------------------------------------------------- algorithm

function parsePrices(text: string, name: string): { ok: true; value: PriceEntry[] } | { ok: false; error: string } {
  const parts = text
    .split(',')
    .map((s) => s.trim())
    .filter(Boolean);
  if (parts.length > 6) return { ok: false, error: `${name}: enter at most 6 entries.` };
  const value: PriceEntry[] = [];
  for (const part of parts) {
    const m = /^([A-Za-z0-9-]{1,8})\s*=\s*(\d{1,6})$/.exec(part);
    if (!m) return { ok: false, error: `${name}: write each entry as SKU=price, for example CAP-1=499.` };
    value.push({ sku: (m[1] ?? '').toUpperCase(), price: Number(m[2]) });
  }
  for (let k = 1; k < value.length; k++) {
    if ((value[k - 1]?.sku ?? '') >= (value[k]?.sku ?? '')) return { ok: false, error: `${name}: list the SKUs in alphabetical order, each once.` };
  }
  return { ok: true, value };
}

const sortedError = 'Values: two pointers need sorted input. Sort them first.';

export const twoPointers: Algorithm<TwoPointersInput, unknown> = {
  id: 'two-pointers',
  title: 'Two pointers',
  fields: [
    {
      name: 'mode',
      label: 'Problem',
      kind: 'select',
      options: [
        { value: 'pair-sum', label: 'Pair with a target sum (pointers move inwards)' },
        { value: 'dedupe', label: 'Remove repeats in place (read and write pointers)' },
        { value: 'merge', label: 'Merge two sorted price lists' },
      ],
    },
    { name: 'values', label: 'Sorted values (comma separated)', kind: 'text', help: 'Up to 16 whole numbers, smallest first.', showWhen: { field: 'mode', values: ['pair-sum', 'dedupe'] } },
    { name: 'target', label: 'Target sum', kind: 'number', showWhen: { field: 'mode', values: ['pair-sum'] } },
    { name: 'base', label: 'Base prices (SKU=price, comma separated)', kind: 'text', help: 'Up to 6, in SKU order.', showWhen: { field: 'mode', values: ['merge'] } },
    { name: 'promo', label: 'Promotion prices (SKU=price, comma separated)', kind: 'text', help: 'Up to 6, in SKU order.', showWhen: { field: 'mode', values: ['merge'] } },
  ],
  defaults: {
    mode: 'pair-sum',
    values: '1, 3, 4, 6, 8, 11',
    target: '10',
    base: 'BAG-2=1299, CAP-1=499, RUN-9=3499',
    promo: 'CAP-1=399, RUN-9=3999, TEE-4=599',
  },
  presets: [
    { label: 'Pair: target 10', values: { mode: 'pair-sum', values: '1, 3, 4, 6, 8, 11', target: '10' } },
    { label: 'No pair', values: { mode: 'pair-sum', values: '1, 2, 3', target: '100' } },
    { label: 'Repeats: 1 1 2 3 3 3 7', values: { mode: 'dedupe', values: '1, 1, 2, 3, 3, 3, 7' } },
    { label: 'All the same', values: { mode: 'dedupe', values: '9, 9, 9, 9' } },
    { label: 'Two price lists', values: { mode: 'merge', base: 'BAG-2=1299, CAP-1=499, RUN-9=3499', promo: 'CAP-1=399, RUN-9=3999, TEE-4=599' } },
    { label: 'Empty promotion list', values: { mode: 'merge', base: 'BAG-2=1299, CAP-1=499', promo: '' } },
  ],
  parse(values): ParseResult<TwoPointersInput> {
    const mode = values.mode ?? 'pair-sum';
    if (mode === 'merge') {
      const base = parsePrices(values.base ?? '', 'Base prices');
      if (!base.ok) return fail(base.error);
      const promo = parsePrices(values.promo ?? '', 'Promotion prices');
      if (!promo.ok) return fail(promo.error);
      return ok({ mode: 'merge', base: base.value, promo: promo.value });
    }
    const list = parseIntList(values.values ?? '', { label: 'Values', maxLength: 16 });
    if (!list.ok) return fail(list.error);
    if (list.value.some((v, i) => i > 0 && v < (list.value[i - 1] ?? 0))) return fail(sortedError);
    if (mode === 'dedupe') return ok({ mode: 'dedupe', values: list.value });
    const target = parseIntValue(values.target ?? '', 'Target sum', -1998, 1998);
    if (!target.ok) return fail(target.error);
    return ok({ mode: 'pair-sum', values: list.value, target: target.value });
  },
  run(input) {
    if (input.mode === 'merge') return traceMerge(input.base, input.promo);
    if (input.mode === 'dedupe') return traceDedupe(input.values);
    return tracePairSum(input.values, input.target);
  },
  pseudocode(input) {
    if (input.mode === 'merge') return MERGE_CODE;
    if (input.mode === 'dedupe') return DEDUPE_CODE;
    return PAIR_CODE;
  },
};
