/**
 * Backtracking, three ways, each drawn as the tree of choices it explores:
 *  - subsets:      take or skip each value; every leaf is one subset
 *  - permutations: choose an unused value at each level, then undo it
 *  - bundle:       one option per slot within a budget, pruning branches that cannot fit
 *
 * Mirrors examples/.../dsa/backtracking/Backtracking.java and BundleFinder.java.
 * The search runs once and records every node it visits; the tree is laid out once from
 * that, so nodes never move while you step.
 */
import { fail, ok, parseIntList, parseIntValue } from './input.ts';
import { tidyLayout } from './tree-layout.ts';
import type { Algorithm, Cell, CellState, GraphEdge, GraphNode, Panel, ParseResult, Step, Trace } from './types.ts';

export type BacktrackMode = 'subsets' | 'permutations' | 'bundle';

export interface BacktrackInput {
  mode: BacktrackMode;
  values: number[];
  /** bundle: option prices per slot. */
  slots: number[][];
  budget: number;
}

interface Visit {
  parent: number;
  label: string;
  note?: string;
  pruned: boolean;
  recorded: boolean;
  text: string;
  line: number;
  /** The choices on the path to this node, for the path panel. */
  path: string[];
  /** Answers recorded so far, including this node's. */
  found: string[];
}

/** Draws the explored tree up to visit `upTo`; upTo = visits.length means finished. */
function treePanels(visits: Visit[], upTo: number, pathTitle: string, foundTitle: string): Panel[] {
  const finished = upTo >= visits.length;
  const current = finished ? -1 : upTo;
  const children: number[][] = visits.map(() => []);
  visits.forEach((v, i) => {
    if (v.parent >= 0) children[v.parent]?.push(i);
  });
  const at = tidyLayout(visits.length > 0 ? 0 : -1, children);
  const onPath = new Set<number>();
  for (let i = current; i >= 0; i = visits[i]?.parent ?? -1) onPath.add(i);
  const shown = visits.slice(0, finished ? visits.length : upTo + 1);
  const state = (i: number, v: Visit): CellState => {
    if (v.pruned) return 'removed';
    if (v.recorded) return 'found';
    if (i === current) return 'active';
    if (onPath.has(i)) return 'window';
    return 'done';
  };
  const nodes: GraphNode[] = shown.map((v, i) => {
    const p = at.get(i) ?? { x: 0, y: 0 };
    const node: GraphNode = { id: `n${i}`, label: v.label, x: p.x, y: p.y, state: i === current && v.recorded ? 'active' : state(i, v) };
    if (v.note !== undefined) node.note = v.note;
    return node;
  });
  const edges: GraphEdge[] = shown.flatMap((v, i) => (v.parent < 0 ? [] : [{ from: `n${v.parent}`, to: `n${i}`, ...(onPath.has(i) ? { state: 'active' as CellState } : {}) }]));
  const last = visits[Math.min(upTo, visits.length - 1)];
  return [
    { kind: 'nodes', title: 'Tree of choices explored', nodes, edges },
    {
      kind: 'sequence',
      title: pathTitle,
      cells: (finished ? [] : (last?.path ?? [])).map((c): Cell => ({ value: c, state: 'window' })),
      emptyText: finished ? 'Every choice undone' : 'No choices yet',
    },
    {
      kind: 'sequence',
      title: foundTitle,
      cells: (last?.found ?? []).map((f, k, all): Cell => ({ value: f, state: !finished && k === all.length - 1 && last?.recorded ? 'active' : 'found' })),
      indices: true,
      emptyText: 'None yet',
    },
  ];
}

function toTrace(visits: Visit[], pathTitle: string, foundTitle: string, summary: string, result: string[], resultText: string): Trace<string[]> {
  const steps: Step[] = visits.map((v, i) => ({ text: v.text, line: v.line, panels: treePanels(visits, i, pathTitle, foundTitle) }));
  steps.push({ text: summary, panels: treePanels(visits, visits.length, pathTitle, foundTitle) });
  return { steps, result, resultText };
}

const setLabel = (path: number[]) => (path.length === 0 ? '∅' : path.join(''));
const setText = (path: number[]) => `{${path.join(', ')}}`;

// ---------------------------------------------------------------- subsets

const SUBSETS_CODE = [
  'explore(i, path):',
  '    if i == n: record(copy of path); return',
  '    path.add(values[i]); explore(i + 1, path)   // take',
  '    path.removeLast()                           // undo',
  '    explore(i + 1, path)                        // skip',
];

export function traceSubsets(values: number[]): Trace<string[]> {
  const visits: Visit[] = [];
  const found: string[] = [];
  const n = values.length;
  const visit = (parent: number, i: number, path: number[], took: boolean | undefined): void => {
    const leaf = i === n;
    if (leaf) found.push(setText(path));
    const value = values[i - 1];
    let text: string;
    if (took === undefined) text = n === 0 ? 'There are no values: the only subset is the empty one. Record {}.' : `Start with nothing chosen. Each level decides one value: take it or skip it.`;
    else if (took) text = `Take ${value}: the path is ${setText(path)}.`;
    else text = `Undo taking ${value}, then skip it: the path is ${setText(path)}.`;
    if (leaf && n > 0) text += ` All ${n} values are decided, so record ${setText(path)}.`;
    const me = visits.length;
    visits.push({
      parent,
      label: parent < 0 ? 'root' : setLabel(path),
      pruned: false,
      recorded: leaf,
      text,
      line: leaf ? 1 : took === undefined ? 0 : took ? 2 : 4,
      path: path.map(String),
      found: [...found],
    });
    if (leaf) return;
    visit(me, i + 1, [...path, values[i] ?? 0], true);
    visit(me, i + 1, path, false);
  };
  visit(-1, 0, [], undefined);
  return toTrace(visits, 'Path: values taken so far', 'Subsets recorded', `Every value is decided on every path: ${found.length} subsets of ${n} value${n === 1 ? '' : 's'}, which is 2^${n}. Each leaf is one.`, found, `Subsets: ${found.join(' ')}.`);
}

// ---------------------------------------------------------------- permutations

const PERMUTATIONS_CODE = [
  'explore(path, used):',
  '    if path.size() == n: record(copy of path); return',
  '    for i in 0 .. n-1 where not used[i]:',
  '        used[i] = true; path.add(values[i])    // choose',
  '        explore(path, used)',
  '        path.removeLast(); used[i] = false     // undo',
];

export function tracePermutations(values: number[]): Trace<string[]> {
  const visits: Visit[] = [];
  const found: string[] = [];
  const n = values.length;
  let lastUndone: number | undefined;
  const explore = (parent: number, path: number[], used: boolean[]): void => {
    const me = visits.length;
    const leaf = path.length === n;
    if (leaf) found.push(`[${path.join(', ')}]`);
    const chosen = path[path.length - 1];
    let text: string;
    if (parent < 0) text = n === 0 ? 'There are no values: the only ordering is the empty one.' : 'Start with an empty path. Each level picks one value not used yet.';
    else {
      const back = path.length === 1 ? 'the empty path' : `[${path.slice(0, -1).join(', ')}]`;
      text = `${lastUndone !== undefined ? `Undo back to ${back}. ` : ''}Choose ${chosen}: the path is [${path.join(', ')}].`;
    }
    if (leaf && n > 0) text += ` Every value is used, so record it.`;
    lastUndone = undefined;
    visits.push({
      parent,
      label: parent < 0 ? 'root' : path.join(''),
      pruned: false,
      recorded: leaf,
      text,
      line: leaf ? 1 : parent < 0 ? 0 : 3,
      path: path.map(String),
      found: [...found],
    });
    if (leaf) {
      lastUndone = chosen;
      return;
    }
    values.forEach((v, i) => {
      if (used[i]) return;
      const next = [...used];
      next[i] = true;
      explore(me, [...path, v], next);
      lastUndone = v;
    });
  };
  explore(-1, [], values.map(() => false));
  return toTrace(visits, 'Path: values chosen so far', 'Orderings recorded', `Every branch is explored: ${found.length} orderings of ${n} value${n === 1 ? '' : 's'}, which is ${n}! = ${found.length}.`, found, `Permutations: ${found.join(' ')}.`);
}

// ---------------------------------------------------------------- bundle

const BUNDLE_CODE = [
  'explore(slot, total, path):',
  '    if slot == number of slots: record(path); return',
  '    for option in slots[slot], cheapest first:',
  '        if total + option + cheapestRest[slot + 1] > budget: break',
  '        path.add(option); explore(slot + 1, total + option, path)',
  '        path.removeLast()                              // undo',
];

const SLOT_NAMES = 'ABC';

export function traceBundle(slots: number[][], budget: number): Trace<string[]> {
  // Options are named by slot letter and the order they were entered: A1, A2, B1...
  const sorted = slots.map((s, si) => s.map((price, k) => ({ price, name: `${SLOT_NAMES[si] ?? '?'}${k + 1}` })).sort((a, b) => a.price - b.price || (a.name < b.name ? -1 : 1)));
  const cheapestRest = Array<number>(sorted.length + 1).fill(0);
  for (let i = sorted.length - 1; i >= 0; i--) cheapestRest[i] = (cheapestRest[i + 1] ?? 0) + (sorted[i]?.[0]?.price ?? 0);
  const visits: Visit[] = [];
  const found: string[] = [];
  let tried = 0;
  let pruned = 0;
  const explore = (parent: number, slot: number, total: number, path: Array<{ price: number; name: string }>): void => {
    const me = visits.length;
    const leaf = slot === sorted.length;
    if (leaf) found.push(`${path.map((p) => p.name).join('+')}=${total}`);
    const last = path[path.length - 1];
    let text: string;
    if (parent < 0) {
      text = `Budget ${budget}. Options in each slot are sorted, cheapest first. The cheapest possible bundle costs ${cheapestRest[0]}.`;
    } else {
      text = `Choose ${last?.name} at ${last?.price}: the total is ${total}, and the cheapest finish adds ${cheapestRest[slot] ?? 0}.`;
      if (leaf) text = `Choose ${last?.name} at ${last?.price}: the bundle ${path.map((p) => p.name).join(' + ')} costs ${total}, within budget. Record it.`;
    }
    visits.push({
      parent,
      label: parent < 0 ? 'root' : String(total),
      ...(last ? { note: last.name } : {}),
      pruned: false,
      recorded: leaf,
      text,
      line: leaf ? 1 : parent < 0 ? 0 : 4,
      path: path.map((p) => `${p.name} ${p.price}`),
      found: [...found],
    });
    if (leaf) return;
    for (const option of sorted[slot] ?? []) {
      const best = total + option.price + (cheapestRest[slot + 1] ?? 0);
      if (best > budget) {
        pruned++;
        const later = (sorted[slot] ?? []).filter((o) => o.price >= option.price && o !== option).length;
        visits.push({
          parent: me,
          label: String(total + option.price),
          note: option.name,
          pruned: true,
          recorded: false,
          text: `${option.name} at ${option.price}: even with the cheapest finish the total would be ${best}, over ${budget}. Prune it${later > 0 ? `, and the ${later} later option${later === 1 ? '' : 's'} in this slot, which cost at least as much` : ''}: break.`,
          line: 3,
          path: [...path, option].map((p) => `${p.name} ${p.price}`),
          found: [...found],
        });
        break;
      }
      tried++;
      explore(me, slot + 1, total + option.price, [...path, option]);
    }
  };
  explore(-1, 0, 0, []);
  const all = sorted.reduce((product, s) => product * s.length, 1);
  const summary =
    found.length === 0
      ? `No bundle fits a budget of ${budget}. The search tried ${tried} choice${tried === 1 ? '' : 's'}.`
      : `${found.length} of ${all} bundles fit. The search tried ${tried} choice${tried === 1 ? '' : 's'} and pruned ${pruned} branch${pruned === 1 ? '' : 'es'}.`;
  return toTrace(visits, 'Path: options chosen so far', 'Bundles within budget', summary, found, found.length === 0 ? 'No bundle fits.' : `Bundles: ${found.join(', ')}.`);
}

// ---------------------------------------------------------------- algorithm

function parseSlots(text: string): { ok: true; value: number[][] } | { ok: false; error: string } {
  const groups = text.split('|').map((g) => g.trim());
  if (groups.length > 3) return { ok: false, error: 'Slots: use at most 3, separated by |.' };
  const slots: number[][] = [];
  for (const [i, g] of groups.entries()) {
    const list = parseIntList(g, { label: `Slot ${SLOT_NAMES[i] ?? i + 1}`, min: 0, max: 99, minLength: 1, maxLength: 3 });
    if (!list.ok) return list;
    slots.push(list.value);
  }
  return { ok: true, value: slots };
}

export const backtracking: Algorithm<BacktrackInput, unknown> = {
  id: 'backtracking',
  title: 'Backtracking',
  fields: [
    {
      name: 'mode',
      label: 'Problem',
      kind: 'select',
      options: [
        { value: 'subsets', label: 'Subsets: take or skip each value' },
        { value: 'permutations', label: 'Permutations: every ordering' },
        { value: 'bundle', label: 'Bundles within a budget, with pruning' },
      ],
    },
    { name: 'values', label: 'Values (comma separated)', kind: 'text', help: 'Up to 3 different digits from 1 to 9.', showWhen: { field: 'mode', values: ['subsets', 'permutations'] } },
    { name: 'slots', label: 'Option prices per slot', kind: 'text', help: 'Up to 3 slots separated by |, each with 1 to 3 prices from 0 to 99.', showWhen: { field: 'mode', values: ['bundle'] } },
    { name: 'budget', label: 'Budget', kind: 'number', help: 'From 0 to 300.', showWhen: { field: 'mode', values: ['bundle'] } },
  ],
  defaults: { mode: 'subsets', values: '1, 2, 3', slots: '40, 60 | 25, 10 | 15, 30', budget: '90' },
  presets: [
    { label: 'Subsets of 1, 2, 3', values: { mode: 'subsets', values: '1, 2, 3' } },
    { label: 'Permutations of 1, 2, 3', values: { mode: 'permutations', values: '1, 2, 3' } },
    { label: 'Bundles under 90', values: { mode: 'bundle', slots: '40, 60 | 25, 10 | 15, 30', budget: '90' } },
    { label: 'Tight budget: 70', values: { mode: 'bundle', slots: '40, 60 | 25, 10 | 15, 30', budget: '70' } },
    { label: 'Nothing fits', values: { mode: 'bundle', slots: '40, 60 | 25, 10 | 15, 30', budget: '50' } },
  ],
  parse(values): ParseResult<BacktrackInput> {
    const raw = values.mode ?? 'subsets';
    const mode: BacktrackMode = (['subsets', 'permutations', 'bundle'] as const).find((m) => m === raw) ?? 'subsets';
    if (mode === 'bundle') {
      const slots = parseSlots(values.slots ?? '');
      if (!slots.ok) return fail(slots.error);
      const budget = parseIntValue(values.budget ?? '', 'Budget', 0, 300);
      if (!budget.ok) return fail(budget.error);
      return ok({ mode, values: [], slots: slots.value, budget: budget.value });
    }
    const list = parseIntList(values.values ?? '', { label: 'Values', min: 1, max: 9, maxLength: 3 });
    if (!list.ok) return fail(list.error);
    if (new Set(list.value).size !== list.value.length) return fail('Values: use different digits, so every node label is clear.');
    return ok({ mode, values: list.value, slots: [], budget: 0 });
  },
  run(input) {
    if (input.mode === 'bundle') return traceBundle(input.slots, input.budget);
    if (input.mode === 'permutations') return tracePermutations(input.values);
    return traceSubsets(input.values);
  },
  pseudocode(input) {
    if (input.mode === 'bundle') return BUNDLE_CODE;
    if (input.mode === 'permutations') return PERMUTATIONS_CODE;
    return SUBSETS_CODE;
  },
};
