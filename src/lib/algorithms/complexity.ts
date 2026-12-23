/**
 * Big O, two ways:
 *  - growth: how 1, log n, n, n log n and n² grow as n doubles
 *  - cart:   pricing a cart with a nested loop over the catalogue, then with a map
 *
 * Mirrors examples/.../dsa/complexity/CartTotals.java; the tests check the
 * comparison counts against the same cart and catalogue.
 */
import { fail, ok, parseIntValue } from './input.ts';
import type { Algorithm, Cell, CellState, ParseResult, Step, Trace } from './types.ts';

export type ComplexityInput = { mode: 'growth'; nMax: number } | { mode: 'cart'; catalogue: string[]; cart: string[] };

// ---------------------------------------------------------------- growth

export const GROWTH = [
  { name: 'O(1)', cost: (_n: number) => 1 },
  { name: 'O(log n)', cost: (n: number) => Math.log2(n) },
  { name: 'O(n)', cost: (n: number) => n },
  { name: 'O(n log n)', cost: (n: number) => n * Math.log2(n) },
  { name: 'O(n²)', cost: (n: number) => n * n },
] as const;

const GROWTH_CODE = [
  'for n in 1, 2, 4, 8, …:',
  '    count the steps each kind of algorithm takes',
  '    plot them',
];

const fmt = (v: number) => (Number.isInteger(v) ? v.toLocaleString('en-IN') : v.toFixed(1));

/** n doubles from 1 up to nMax; nMax itself is the last point. */
export function growthSizes(nMax: number): number[] {
  const sizes: number[] = [];
  for (let n = 1; n < nMax; n *= 2) sizes.push(n);
  sizes.push(nMax);
  return sizes;
}

/**
 * The chart's height: twice the largest n log n, so n log n ends halfway up
 * and n² visibly leaves the top. A series that leaves the chart stops at the
 * edge (a clipped line drawn flat along the top would look constant).
 */
export function growthYMax(nMax: number): number {
  return 2 * nMax * Math.log2(nMax);
}

function clipToChart(points: Array<[number, number]>, cost: (n: number) => number, yMax: number): { points: Array<[number, number]>; clipped: boolean } {
  const inside: Array<[number, number]> = [];
  for (const [x, y] of points) {
    if (y <= yMax) {
      inside.push([x, y]);
      continue;
    }
    const prev = inside[inside.length - 1];
    if (prev) {
      // Find where the curve crosses the top, between the last point inside and this one.
      let lo = prev[0];
      let hi = x;
      for (let k = 0; k < 40; k++) {
        const mid = (lo + hi) / 2;
        if (cost(mid) <= yMax) lo = mid;
        else hi = mid;
      }
      inside.push([lo, yMax]);
    }
    return { points: inside, clipped: true };
  }
  return { points: inside, clipped: false };
}

export function traceGrowth(nMax: number): Trace<Record<string, number>> {
  if (nMax < 2) throw new Error('n must be at least 2');
  const sizes = growthSizes(nMax);
  const yMax = growthYMax(nMax);
  const steps: Step[] = sizes.map((n, i) => {
    const series = GROWTH.map((g, gi) => {
      const { points, clipped } = clipToChart(
        sizes.slice(0, i + 1).map((m) => [m, g.cost(m)] as [number, number]),
        g.cost,
        yMax,
      );
      return {
        name: clipped ? `${g.name} ↑ off the chart` : g.name,
        points,
        state: (gi === GROWTH.length - 1 ? 'active' : undefined) as CellState | undefined,
      };
    });
    const prev = sizes[i - 1];
    const text =
      prev === undefined
        ? `With n = ${n}, every kind does about one step. Differences only show as n grows.`
        : `n goes from ${prev} to ${n}. O(n) does ${fmt(n)} steps, O(n log n) ${fmt(n * Math.log2(n))}, and O(n²) ${fmt(n * n)}: ${
            n === prev * 2 ? 'doubling n made O(n²) four times the work.' : `${fmt((n * n) / (prev * prev))} times what it was.`
          }`;
    return {
      text,
      line: 1,
      panels: [
        { kind: 'chart', title: 'Steps as n grows', xLabel: 'n (input size)', yLabel: 'steps', series, xMax: nMax, yMax, markerX: n },
        {
          kind: 'vars',
          title: `Steps at n = ${n}`,
          vars: GROWTH.map((g, gi) => ({ name: g.name, value: fmt(g.cost(n)), state: gi === GROWTH.length - 1 ? 'active' : undefined })),
        },
      ],
    };
  });
  const result = Object.fromEntries(GROWTH.map((g) => [g.name, g.cost(nMax)]));
  return {
    steps,
    result,
    resultText: `At n = ${nMax}: O(log n) needs ${fmt(Math.log2(nMax))} steps, O(n) ${fmt(nMax)}, and O(n²) ${fmt(nMax * nMax)}.`,
  };
}

// ---------------------------------------------------------------- cart

export interface CartResult {
  nestedComparisons: number;
  indexedSteps: number;
}

const CART_CODE = [
  'for each line in cart:                 // nested loop',
  '    for each product in catalogue:',
  '        if product.sku == line.sku: use its price; stop scanning',
  'priceBySku = map of catalogue          // indexed: build once',
  'for each line in cart:',
  '    price = priceBySku.get(line.sku)   // one lookup',
];

export function traceCart(catalogue: string[], cart: string[]): Trace<CartResult> {
  for (const sku of cart) if (!catalogue.includes(sku)) throw new Error(`Unknown SKU ${sku}`);
  const steps: Step[] = [];
  const grid: CellState[][] = cart.map(() => catalogue.map(() => 'default'));
  const marks: string[][] = cart.map(() => catalogue.map(() => ''));
  const table = (title: string) => ({
    kind: 'table' as const,
    title,
    corner: 'cart ↓ / catalogue →',
    columns: catalogue,
    rows: cart.map((sku, r) => ({
      header: sku,
      cells: catalogue.map((_, c): Cell => ({ value: marks[r]?.[c] ?? '', state: grid[r]?.[c] })),
    })),
  });
  const counter = (comparisons: number, extra: Array<{ name: string; value: string }> = []) => ({
    kind: 'vars' as const,
    title: 'Work so far',
    vars: [{ name: 'comparisons', value: String(comparisons), state: 'active' as CellState }, ...extra],
  });

  let comparisons = 0;
  cart.forEach((sku, r) => {
    for (let c = 0; c < catalogue.length; c++) {
      comparisons++;
      const hit = catalogue[c] === sku;
      const row = grid[r];
      const markRow = marks[r];
      if (row) row[c] = hit ? 'found' : 'compare';
      if (markRow) markRow[c] = hit ? '=' : '≠';
      steps.push({
        text: hit
          ? `Line ${r + 1} (${sku}) matches catalogue item ${c + 1}. That line cost ${c + 1} comparison${c === 0 ? '' : 's'}.`
          : `Line ${r + 1} (${sku}): ${catalogue[c]} is not it. Keep scanning.`,
        line: hit ? 2 : 1,
        panels: [table('Nested loop: cart × catalogue'), counter(comparisons)],
      });
      if (row) row[c] = hit ? 'found' : 'done';
      if (hit) break;
    }
  });

  const worst = cart.length * catalogue.length;
  steps.push({
    text: `The nested loop made ${comparisons} comparisons. In the worst case, when every product is last, it makes c × m = ${cart.length} × ${catalogue.length} = ${worst}.`,
    line: 0,
    panels: [table('Nested loop: cart × catalogue'), counter(comparisons, [{ name: 'worst case c × m', value: String(worst) }])],
  });

  const mapCells = (filled: number, active = -1): Cell[] =>
    catalogue.map((sku, i) => ({ value: sku, state: i === active ? 'active' : i < filled ? 'done' : 'muted' }));
  catalogue.forEach((sku, i) => {
    steps.push({
      text: `Build the map once: put ${sku}. ${i + 1} of ${catalogue.length} products indexed.`,
      line: 3,
      panels: [
        { kind: 'sequence', title: 'priceBySku (map keys)', cells: mapCells(i + 1, i) },
        { kind: 'vars', title: 'Indexed version', vars: [{ name: 'map inserts', value: String(i + 1), state: 'active' }, { name: 'lookups', value: '0' }] },
      ],
    });
  });
  cart.forEach((sku, r) => {
    steps.push({
      text: `Look up ${sku} in one step: the map goes straight to its bucket instead of scanning.`,
      line: 5,
      panels: [
        { kind: 'sequence', title: 'priceBySku (map keys)', cells: mapCells(catalogue.length, catalogue.indexOf(sku)).map((cell, i) => (i === catalogue.indexOf(sku) ? { ...cell, state: 'found' } : cell)) },
        {
          kind: 'vars',
          title: 'Indexed version',
          vars: [
            { name: 'map inserts', value: String(catalogue.length) },
            { name: 'lookups', value: String(r + 1), state: 'active' },
          ],
        },
      ],
    });
  });

  const indexedSteps = catalogue.length + cart.length;
  return {
    steps,
    result: { nestedComparisons: comparisons, indexedSteps },
    resultText: `Nested loop: ${comparisons} comparisons, up to ${worst}. Map: ${catalogue.length} inserts + ${cart.length} lookups = ${indexedSteps} steps.`,
  };
}

// ---------------------------------------------------------------- algorithm

function parseSkus(text: string, label: string, max: number): { ok: true; value: string[] } | { ok: false; error: string } {
  const parts = text
    .split(',')
    .map((s) => s.trim().toUpperCase())
    .filter(Boolean);
  if (parts.length === 0) return { ok: false, error: `${label}: enter at least one SKU.` };
  if (parts.length > max) return { ok: false, error: `${label}: enter at most ${max} SKUs.` };
  const bad = parts.find((p) => !/^[A-Z0-9-]{1,10}$/.test(p));
  if (bad) return { ok: false, error: `${label}: "${bad}" should be letters, digits and dashes, up to 10 characters.` };
  return { ok: true, value: parts };
}

export const complexity: Algorithm<ComplexityInput, unknown> = {
  id: 'complexity',
  title: 'Growth of cost',
  fields: [
    {
      name: 'mode',
      label: 'Show',
      kind: 'select',
      options: [
        { value: 'cart', label: 'Pricing a cart: nested loop against a map' },
        { value: 'growth', label: 'Growth curves as n doubles' },
      ],
    },
    { name: 'catalogue', label: 'Catalogue SKUs (comma separated)', kind: 'text', help: 'Up to 8.', showWhen: { field: 'mode', values: ['cart'] } },
    { name: 'cart', label: 'Cart SKUs (comma separated)', kind: 'text', help: 'Up to 5, each from the catalogue.', showWhen: { field: 'mode', values: ['cart'] } },
    { name: 'nMax', label: 'Largest n', kind: 'number', help: 'From 2 to 64.', showWhen: { field: 'mode', values: ['growth'] } },
  ],
  defaults: { mode: 'cart', catalogue: 'CAP-1, BAG-2, TEE-4, RUN-9, SOCK-7', cart: 'RUN-9, SOCK-7, CAP-1', nMax: '64' },
  presets: [
    { label: 'Cart of 3', values: { mode: 'cart', catalogue: 'CAP-1, BAG-2, TEE-4, RUN-9, SOCK-7', cart: 'RUN-9, SOCK-7, CAP-1' } },
    { label: 'Worst case: always the last', values: { mode: 'cart', catalogue: 'A-1, B-2, C-3, D-4, E-5, F-6', cart: 'F-6, F-6, F-6' } },
    { label: 'One line', values: { mode: 'cart', catalogue: 'CAP-1', cart: 'CAP-1' } },
    { label: 'Growth to 64', values: { mode: 'growth', nMax: '64' } },
    { label: 'Growth to 16', values: { mode: 'growth', nMax: '16' } },
  ],
  parse(values): ParseResult<ComplexityInput> {
    if ((values.mode ?? 'cart') === 'growth') {
      const n = parseIntValue(values.nMax ?? '', 'Largest n', 2, 64);
      return n.ok ? ok({ mode: 'growth', nMax: n.value }) : fail(n.error);
    }
    const catalogue = parseSkus(values.catalogue ?? '', 'Catalogue', 8);
    if (!catalogue.ok) return fail(catalogue.error);
    if (new Set(catalogue.value).size !== catalogue.value.length) return fail('Catalogue: each SKU only once.');
    const cart = parseSkus(values.cart ?? '', 'Cart', 5);
    if (!cart.ok) return fail(cart.error);
    const unknown = cart.value.find((s) => !catalogue.value.includes(s));
    if (unknown) return fail(`Cart: ${unknown} is not in the catalogue.`);
    return ok({ mode: 'cart', catalogue: catalogue.value, cart: cart.value });
  },
  run(input) {
    return input.mode === 'growth' ? traceGrowth(input.nMax) : traceCart(input.catalogue, input.cart);
  },
  pseudocode(input) {
    return input.mode === 'growth' ? GROWTH_CODE : CART_CODE;
  },
};
