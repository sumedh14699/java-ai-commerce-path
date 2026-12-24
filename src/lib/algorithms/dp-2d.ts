/**
 * Two-dimensional dynamic programming, three ways, each filling a grid row by row:
 *  - lcs:      longest common subsequence of two words
 *  - edit:     edit distance: fewest inserts, deletes and replacements
 *  - knapsack: the most value within a weight limit, each item used at most once
 *
 * Mirrors examples/.../dsa/dp/GridDp.java and BudgetPicker.java. Each step shows the cells it
 * reads and the one it writes; the last step walks back through the grid to read off the answer.
 */
import { fail, ok, parseIntList, parseIntValue } from './input.ts';
import type { Algorithm, Cell, CellState, Panel, ParseResult, Step, Trace } from './types.ts';

export type Dp2dMode = 'lcs' | 'edit' | 'knapsack';

export interface Dp2dInput {
  mode: Dp2dMode;
  a: string;
  b: string;
  weights: number[];
  values: number[];
  capacity: number;
}

type Grid = Array<Array<number | null>>;
type Key = `${number},${number}`;
const key = (i: number, j: number): Key => `${i},${j}`;

interface Look {
  write?: [number, number];
  read?: Array<[number, number]>;
  path?: Set<Key>;
}

function gridPanel(title: string, corner: string, columns: string[], rowHeaders: string[], grid: Grid, look: Look): Panel {
  const reads = new Set((look.read ?? []).map(([i, j]) => key(i, j)));
  return {
    kind: 'table',
    title,
    corner,
    columns,
    rows: grid.map((row, i) => ({
      header: rowHeaders[i] ?? '',
      cells: row.map((v, j): Cell => {
        const k = key(i, j);
        let state: CellState = v === null ? 'muted' : 'done';
        if (look.path) state = look.path.has(k) ? 'found' : v === null ? 'muted' : 'default';
        else if (look.write && look.write[0] === i && look.write[1] === j) state = 'active';
        else if (reads.has(k)) state = 'compare';
        return { value: v === null ? '?' : String(v), state };
      }),
    })),
  };
}

const prefixHeaders = (word: string) => ['—', ...Array.from(word)];

// ---------------------------------------------------------------- lcs

const LCS_CODE = [
  'len[0][*] = 0; len[*][0] = 0             // an empty prefix has nothing in common',
  'for i in 1 .. |a|, for j in 1 .. |b|:',
  '    if a[i-1] == b[j-1]: len[i][j] = len[i-1][j-1] + 1   // match: extend the diagonal',
  '    else: len[i][j] = max(len[i-1][j], len[i][j-1])      // drop a\'s last, or b\'s last',
  'walk back from the bottom-right corner to read off the letters',
];

export function traceLcs(a: string, b: string): Trace<string> {
  const n = a.length;
  const m = b.length;
  const len: Grid = Array.from({ length: n + 1 }, (_, i) => Array.from({ length: m + 1 }, (_, j) => (i === 0 || j === 0 ? 0 : null)));
  const steps: Step[] = [];
  const panel = (look: Look) => gridPanel(`len[i][j]: longest common subsequence of "${a}" (rows) and "${b}" (columns)`, 'a\u00a0\\\u00a0b', prefixHeaders(b), prefixHeaders(a), len, look);
  steps.push({ text: 'Fill the first row and column with 0: a word has nothing in common with an empty one.', line: 0, panels: [panel({})] });
  for (let i = 1; i <= n; i++) {
    for (let j = 1; j <= m; j++) {
      const x = a[i - 1] ?? '';
      const y = b[j - 1] ?? '';
      if (x === y) {
        const v = (len[i - 1]?.[j - 1] ?? 0) + 1;
        (len[i] ?? [])[j] = v;
        steps.push({ text: `${x} = ${y}: they match, so extend the diagonal. len[${i}][${j}] = len[${i - 1}][${j - 1}] + 1 = ${v}.`, line: 2, panels: [panel({ write: [i, j], read: [[i - 1, j - 1]] })] });
      } else {
        const up = len[i - 1]?.[j] ?? 0;
        const left = len[i]?.[j - 1] ?? 0;
        (len[i] ?? [])[j] = Math.max(up, left);
        steps.push({
          text: `${x} ≠ ${y}: drop one of them. Without ${x}: ${up}. Without ${y}: ${left}. len[${i}][${j}] = ${Math.max(up, left)}.`,
          line: 3,
          panels: [panel({ write: [i, j], read: [[i - 1, j], [i, j - 1]] })],
        });
      }
    }
  }
  const path = new Set<Key>();
  let out = '';
  let i = n;
  let j = m;
  while (i > 0 && j > 0) {
    path.add(key(i, j));
    if (a[i - 1] === b[j - 1]) {
      out = (a[i - 1] ?? '') + out;
      i--;
      j--;
    } else if ((len[i - 1]?.[j] ?? 0) >= (len[i]?.[j - 1] ?? 0)) i--;
    else j--;
  }
  path.add(key(i, j));
  steps.push({
    text: `len[${n}][${m}] = ${out.length}. Walking back from the corner, each diagonal step on a match gives one letter: "${out}".`,
    line: 4,
    panels: [panel({ path })],
  });
  return { steps, result: out, resultText: out === '' ? 'No letters in common.' : `Longest common subsequence: "${out}" (${out.length} letter${out.length === 1 ? '' : 's'}).` };
}

// ---------------------------------------------------------------- edit

const EDIT_CODE = [
  'd[i][0] = i; d[0][j] = j                  // delete every letter, or insert every letter',
  'for i in 1 .. |a|, for j in 1 .. |b|:',
  '    same = a[i-1] == b[j-1]',
  '    d[i][j] = min(d[i-1][j-1] + (same ? 0 : 1),   // keep it, or replace it',
  '                  d[i-1][j] + 1, d[i][j-1] + 1)   // delete from a, or insert from b',
  'answer: d[|a|][|b|]; walk back to see the edits',
];

export interface EditResult {
  distance: number;
  edits: string[];
}

export function traceEdit(a: string, b: string): Trace<EditResult> {
  const n = a.length;
  const m = b.length;
  const d: Grid = Array.from({ length: n + 1 }, (_, i) => Array.from({ length: m + 1 }, (_, j) => (i === 0 ? j : j === 0 ? i : null)));
  const steps: Step[] = [];
  const panel = (look: Look) => gridPanel(`d[i][j]: edits to turn the first i letters of "${a}" into the first j of "${b}"`, 'a\u00a0\\\u00a0b', prefixHeaders(b), prefixHeaders(a), d, look);
  steps.push({ text: 'Fill the edges: turning i letters into nothing takes i deletes, and nothing into j letters takes j inserts.', line: 0, panels: [panel({})] });
  for (let i = 1; i <= n; i++) {
    for (let j = 1; j <= m; j++) {
      const x = a[i - 1] ?? '';
      const y = b[j - 1] ?? '';
      const same = x === y;
      const diag = (d[i - 1]?.[j - 1] ?? 0) + (same ? 0 : 1);
      const del = (d[i - 1]?.[j] ?? 0) + 1;
      const ins = (d[i]?.[j - 1] ?? 0) + 1;
      const v = Math.min(diag, del, ins);
      (d[i] ?? [])[j] = v;
      steps.push({
        text: `${x} ${same ? '=' : '≠'} ${y}. ${same ? 'Keep' : 'Replace'}: ${diag}. Delete ${x}: ${del}. Insert ${y}: ${ins}. d[${i}][${j}] = ${v}.`,
        line: 3,
        panels: [panel({ write: [i, j], read: [[i - 1, j - 1], [i - 1, j], [i, j - 1]] })],
      });
    }
  }
  const path = new Set<Key>();
  const edits: string[] = [];
  let i = n;
  let j = m;
  while (i > 0 || j > 0) {
    path.add(key(i, j));
    const here = d[i]?.[j] ?? 0;
    if (i > 0 && j > 0 && a[i - 1] === b[j - 1] && here === d[i - 1]?.[j - 1]) {
      i--;
      j--;
    } else if (i > 0 && j > 0 && here === (d[i - 1]?.[j - 1] ?? 0) + 1) {
      edits.unshift(`replace ${a[i - 1]} with ${b[j - 1]}`);
      i--;
      j--;
    } else if (i > 0 && here === (d[i - 1]?.[j] ?? 0) + 1) {
      edits.unshift(`delete ${a[i - 1]}`);
      i--;
    } else {
      edits.unshift(`insert ${b[j - 1]}`);
      j--;
    }
  }
  path.add(key(0, 0));
  const distance = d[n]?.[m] ?? 0;
  steps.push({
    text: `d[${n}][${m}] = ${distance}. Walking back from the corner: ${edits.length === 0 ? 'the words are the same, so no edits' : edits.join(', ')}.`,
    line: 5,
    panels: [panel({ path })],
  });
  return { steps, result: { distance, edits }, resultText: `Edit distance ${distance}${edits.length > 0 ? `: ${edits.join(', ')}` : ''}.` };
}

// ---------------------------------------------------------------- knapsack

const KNAPSACK_CODE = [
  'best[0][c] = 0                            // no items, no value',
  'for each item i (weight w, value v), for c in 0 .. capacity:',
  '    best[i][c] = best[i-1][c]             // leave it out',
  '    if w <= c: best[i][c] = max(best[i][c], best[i-1][c-w] + v)   // or put it in',
  'walk back: if best[i][c] differs from best[i-1][c], item i is in; then c -= w',
];

export interface KnapsackResult {
  best: number;
  items: number[];
}

export function traceKnapsack(weights: number[], values: number[], capacity: number): Trace<KnapsackResult> {
  const n = weights.length;
  const best: Grid = Array.from({ length: n + 1 }, (_, i) => Array.from({ length: capacity + 1 }, () => (i === 0 ? 0 : null)));
  const steps: Step[] = [];
  const columns = Array.from({ length: capacity + 1 }, (_, c) => String(c));
  const rows = ['none', ...weights.map((w, i) => `${i + 1}: w${w} v${values[i]}`)];
  const panel = (look: Look) => gridPanel('best[i][c]: most value from the first i items with capacity c', 'item\u00a0\\\u00a0c', columns, rows, best, look);
  steps.push({ text: 'With no items, every capacity is worth 0.', line: 0, panels: [panel({})] });
  for (let i = 1; i <= n; i++) {
    const w = weights[i - 1] ?? 0;
    const v = values[i - 1] ?? 0;
    for (let c = 0; c <= capacity; c++) {
      const out = best[i - 1]?.[c] ?? 0;
      if (w > c) {
        (best[i] ?? [])[c] = out;
        steps.push({ text: `Item ${i} weighs ${w}, more than ${c}: leave it out. best[${i}][${c}] = ${out}.`, line: 2, panels: [panel({ write: [i, c], read: [[i - 1, c]] })] });
        continue;
      }
      const inside = (best[i - 1]?.[c - w] ?? 0) + v;
      (best[i] ?? [])[c] = Math.max(out, inside);
      steps.push({
        text: `Capacity ${c}. Leave item ${i} out: ${out}. Put it in: best[${i - 1}][${c - w}] + ${v} = ${inside}. best[${i}][${c}] = ${Math.max(out, inside)}.`,
        line: 3,
        panels: [panel({ write: [i, c], read: [[i - 1, c], [i - 1, c - w]] })],
      });
    }
  }
  const path = new Set<Key>();
  const items: number[] = [];
  let c = capacity;
  for (let i = n; i >= 1; i--) {
    path.add(key(i, c));
    if (best[i]?.[c] !== best[i - 1]?.[c]) {
      items.unshift(i - 1);
      c -= weights[i - 1] ?? 0;
    }
  }
  path.add(key(0, c));
  const answer = best[n]?.[capacity] ?? 0;
  const names = items.map((k) => `item ${k + 1}`);
  steps.push({
    text: `best[${n}][${capacity}] = ${answer}. Walking back, a row where the value changes means that item went in: ${names.length > 0 ? names.join(', ') : 'none'}.`,
    line: 4,
    panels: [panel({ path })],
  });
  return { steps, result: { best: answer, items }, resultText: `Best value ${answer}${names.length > 0 ? ` from ${names.join(', ')}` : ''}.` };
}

// ---------------------------------------------------------------- algorithm

const MODES = ['lcs', 'edit', 'knapsack'] as const;
const WORD = /^[A-Za-z0-9]{0,7}$/;

export const dp2d: Algorithm<Dp2dInput, unknown> = {
  id: 'dp-2d',
  title: '2D dynamic programming',
  fields: [
    {
      name: 'mode',
      label: 'Problem',
      kind: 'select',
      options: [
        { value: 'lcs', label: 'Longest common subsequence' },
        { value: 'edit', label: 'Edit distance' },
        { value: 'knapsack', label: 'Knapsack: most value within a limit' },
      ],
    },
    { name: 'a', label: 'First word', kind: 'text', help: 'Up to 7 letters or digits.', showWhen: { field: 'mode', values: ['lcs', 'edit'] } },
    { name: 'b', label: 'Second word', kind: 'text', help: 'Up to 7 letters or digits.', showWhen: { field: 'mode', values: ['lcs', 'edit'] } },
    { name: 'weights', label: 'Item weights (comma separated)', kind: 'text', help: '1 to 5 numbers from 0 to 10.', showWhen: { field: 'mode', values: ['knapsack'] } },
    { name: 'values', label: 'Item values (comma separated)', kind: 'text', help: 'One value from 0 to 99 for each weight.', showWhen: { field: 'mode', values: ['knapsack'] } },
    { name: 'capacity', label: 'Capacity', kind: 'number', help: 'From 0 to 10.', showWhen: { field: 'mode', values: ['knapsack'] } },
  ],
  defaults: { mode: 'lcs', a: 'CART', b: 'CHART', weights: '1, 3, 4, 5', values: '1, 4, 5, 7', capacity: '7' },
  presets: [
    { label: 'Common letters: CART, CHART', values: { mode: 'lcs', a: 'CART', b: 'CHART' } },
    { label: 'Edit distance: kitten, sitting', values: { mode: 'edit', a: 'kitten', b: 'sitting' } },
    { label: 'A typo: shoes, sohes', values: { mode: 'edit', a: 'shoes', b: 'sohes' } },
    { label: 'Knapsack, capacity 7', values: { mode: 'knapsack', weights: '1, 3, 4, 5', values: '1, 4, 5, 7', capacity: '7' } },
    { label: 'Nothing fits', values: { mode: 'knapsack', weights: '6, 8', values: '5, 9', capacity: '5' } },
  ],
  parse(values): ParseResult<Dp2dInput> {
    const raw = values.mode ?? 'lcs';
    const mode: Dp2dMode = MODES.find((m) => m === raw) ?? 'lcs';
    if (mode === 'knapsack') {
      const weights = parseIntList(values.weights ?? '', { label: 'Weights', min: 0, max: 10, minLength: 1, maxLength: 5 });
      if (!weights.ok) return fail(weights.error);
      const vals = parseIntList(values.values ?? '', { label: 'Values', min: 0, max: 99, minLength: 1, maxLength: 5 });
      if (!vals.ok) return fail(vals.error);
      if (vals.value.length !== weights.value.length) return fail(`Give one value for each weight: ${weights.value.length} weights, ${vals.value.length} values.`);
      const capacity = parseIntValue(values.capacity ?? '', 'Capacity', 0, 10);
      if (!capacity.ok) return fail(capacity.error);
      return ok({ mode, a: '', b: '', weights: weights.value, values: vals.value, capacity: capacity.value });
    }
    const a = (values.a ?? '').trim();
    const b = (values.b ?? '').trim();
    if (!WORD.test(a)) return fail('First word: use up to 7 letters or digits, with no spaces.');
    if (!WORD.test(b)) return fail('Second word: use up to 7 letters or digits, with no spaces.');
    return ok({ mode, a, b, weights: [], values: [], capacity: 0 });
  },
  run(input) {
    if (input.mode === 'knapsack') return traceKnapsack(input.weights, input.values, input.capacity);
    if (input.mode === 'edit') return traceEdit(input.a, input.b);
    return traceLcs(input.a, input.b);
  },
  pseudocode(input) {
    if (input.mode === 'knapsack') return KNAPSACK_CODE;
    if (input.mode === 'edit') return EDIT_CODE;
    return LCS_CODE;
  },
};
