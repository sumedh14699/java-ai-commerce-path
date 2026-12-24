/**
 * Backtracking, three ways, each drawn as the tree of choices it explores:
 *  - subsets:      take or skip each value; every leaf is one subset
 *  - permutations: choose an unused value at each level, then undo it
 *  - bundle:       one option per slot within a budget, pruning branches that cannot fit
 *
 * Mirrors examples/.../dsa/backtracking/Backtracking.java and BundleFinder.java.
 * The search runs once and records every node it visits; the tree is laid out once from
 * that, so nodes never move while you step. Every return from a branch is a step of its own,
 * back at the parent node: that is the undo.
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

/** One node of the tree of choices. Nodes are laid out once, so they never move while you step. */
interface TreeNode {
  parent: number;
  label: string;
  note?: string;
  pruned: boolean;
  recorded: boolean;
  /** The choices on the path to this node, for the path panel. A pruned node was never added, so it keeps its parent's path. */
  path: string[];
}

/** One step: the nodes shown so far, the node the search is at, and what happened. */
interface Frame {
  shown: number;
  current: number;
  text: string;
  line: number;
  /** Answers recorded so far. */
  found: string[];
}

/** Collects nodes and frames as the search runs. */
class Recorder {
  readonly nodes: TreeNode[] = [];
  readonly frames: Frame[] = [];
  readonly found: string[] = [];

  /** A new node, and the step that reaches it. Returns its index. */
  visit(node: TreeNode, text: string, line: number): number {
    this.nodes.push(node);
    const at = this.nodes.length - 1;
    this.frames.push({ shown: this.nodes.length, current: at, text, line, found: [...this.found] });
    return at;
  }

  /** A step back at an existing node: the undo after a branch is finished. */
  back(at: number, text: string, line: number): void {
    this.frames.push({ shown: this.nodes.length, current: at, text, line, found: [...this.found] });
  }
}

function treePanels(nodes: TreeNode[], at: Map<number, { x: number; y: number }>, frame: Frame | undefined, pathTitle: string, foundTitle: string, found: string[]): Panel[] {
  const finished = frame === undefined;
  const current = frame?.current ?? -1;
  const onPath = new Set<number>();
  for (let i = current; i >= 0; i = nodes[i]?.parent ?? -1) onPath.add(i);
  const shown = nodes.slice(0, frame?.shown ?? nodes.length);
  const state = (i: number, v: TreeNode): CellState => {
    if (v.pruned) return 'removed';
    if (i === current) return 'active';
    if (v.recorded) return 'found';
    if (onPath.has(i)) return 'window';
    return 'done';
  };
  const graphNodes: GraphNode[] = shown.map((v, i) => {
    const p = at.get(i) ?? { x: 0, y: 0 };
    const node: GraphNode = { id: `n${i}`, label: v.label, x: p.x, y: p.y, state: state(i, v) };
    if (v.note !== undefined) node.note = v.note;
    return node;
  });
  const edges: GraphEdge[] = shown.flatMap((v, i) => (v.parent < 0 ? [] : [{ from: `n${v.parent}`, to: `n${i}`, ...(onPath.has(i) ? { state: 'active' as CellState } : {}) }]));
  const answers = frame?.found ?? found;
  const justRecorded = !finished && nodes[current]?.recorded === true && frame.shown === current + 1;
  return [
    { kind: 'nodes', title: 'Tree of choices explored', nodes: graphNodes, edges },
    {
      kind: 'sequence',
      title: pathTitle,
      cells: (finished ? [] : (nodes[current]?.path ?? [])).map((c): Cell => ({ value: c, state: 'window' })),
      emptyText: finished ? 'Every choice undone' : 'No choices yet',
    },
    {
      kind: 'sequence',
      title: foundTitle,
      cells: answers.map((f, k, all): Cell => ({ value: f, state: justRecorded && k === all.length - 1 ? 'active' : 'found' })),
      indices: true,
      emptyText: 'None yet',
    },
  ];
}

function toTrace(rec: Recorder, pathTitle: string, foundTitle: string, summary: string, resultText: string): Trace<string[]> {
  const children: number[][] = rec.nodes.map(() => []);
  rec.nodes.forEach((v, i) => {
    if (v.parent >= 0) children[v.parent]?.push(i);
  });
  const at = tidyLayout(rec.nodes.length > 0 ? 0 : -1, children);
  const steps: Step[] = rec.frames.map((f) => ({ text: f.text, line: f.line, panels: treePanels(rec.nodes, at, f, pathTitle, foundTitle, rec.found) }));
  steps.push({ text: summary, panels: treePanels(rec.nodes, at, undefined, pathTitle, foundTitle, rec.found) });
  return { steps, result: [...rec.found], resultText };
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
  const rec = new Recorder();
  const n = values.length;
  const visit = (parent: number, i: number, path: number[], took: boolean | undefined): void => {
    const leaf = i === n;
    if (leaf) rec.found.push(setText(path));
    const value = values[i - 1];
    let text: string;
    if (took === undefined) text = n === 0 ? 'There are no values: the only subset is the empty one. Record {}.' : `Start with nothing chosen. Each level decides one value: take it or skip it.`;
    else if (took) text = `Take ${value}: the path is ${setText(path)}.`;
    else text = `Skip ${value}: the path stays ${setText(path)}.`;
    if (leaf && n > 0) text += ` All ${n} values are decided, so record ${setText(path)}.`;
    const me = rec.visit({ parent, label: parent < 0 ? 'root' : setLabel(path), pruned: false, recorded: leaf, path: path.map(String) }, text, leaf ? 1 : took === undefined ? 0 : took ? 2 : 4);
    if (leaf) return;
    const next = values[i] ?? 0;
    visit(me, i + 1, [...path, next], true);
    rec.back(me, `Back from the "take ${next}" branch. Undo: remove ${next}, so the path is ${setText(path)} again.`, 3);
    visit(me, i + 1, path, false);
  };
  visit(-1, 0, [], undefined);
  const found = rec.found;
  return toTrace(rec, 'Path: values taken so far', 'Subsets recorded', `Every value is decided on every path: ${found.length} subsets of ${n} value${n === 1 ? '' : 's'}, which is 2^${n}. Each leaf is one.`, `Subsets: ${found.join(' ')}.`);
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

const listText = (path: number[]) => `[${path.join(', ')}]`;

export function tracePermutations(values: number[]): Trace<string[]> {
  const rec = new Recorder();
  const n = values.length;
  const explore = (parent: number, path: number[], used: boolean[]): void => {
    const leaf = path.length === n;
    if (leaf) rec.found.push(listText(path));
    let text: string;
    if (parent < 0) text = n === 0 ? 'There are no values: the only ordering is the empty one. Record [].' : 'Start with an empty path. Each level picks one value not used yet.';
    else text = `Choose ${path[path.length - 1]}: the path is ${listText(path)}.`;
    if (leaf && n > 0) text += ` Every value is used, so record it.`;
    const me = rec.visit({ parent, label: parent < 0 ? 'root' : path.join(''), pruned: false, recorded: leaf, path: path.map(String) }, text, leaf ? 1 : parent < 0 ? 0 : 3);
    if (leaf) return;
    values.forEach((v, i) => {
      if (used[i]) return;
      const next = [...used];
      next[i] = true;
      explore(me, [...path, v], next);
      rec.back(me, `Back from ${listText([...path, v])}. Undo: remove ${v} and mark it unused, so the path is ${listText(path)} again.`, 5);
    });
  };
  explore(-1, [], values.map(() => false));
  const found = rec.found;
  return toTrace(rec, 'Path: values chosen so far', 'Orderings recorded', `Every branch is explored: ${found.length} orderings of ${n} value${n === 1 ? '' : 's'}, which is ${n}! = ${found.length}.`, `Permutations: ${found.join(' ')}.`);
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
  const rec = new Recorder();
  let tried = 0;
  let pruned = 0;
  const pathText = (path: Array<{ price: number; name: string }>) => path.map((p) => `${p.name} ${p.price}`);
  const explore = (parent: number, slot: number, total: number, path: Array<{ price: number; name: string }>): void => {
    const leaf = slot === sorted.length;
    if (leaf) rec.found.push(`${path.map((p) => p.name).join('+')}=${total}`);
    const last = path[path.length - 1];
    let text: string;
    if (parent < 0) {
      text = `Budget ${budget}. Options in each slot are sorted, cheapest first. The cheapest possible bundle costs ${cheapestRest[0]}.`;
    } else if (leaf) {
      text = `Choose ${last?.name} at ${last?.price}: the bundle ${path.map((p) => p.name).join(' + ')} costs ${total}, within budget. Record it.`;
    } else {
      text = `Choose ${last?.name} at ${last?.price}: the total is ${total}, and the cheapest finish adds ${cheapestRest[slot] ?? 0}.`;
    }
    const me = rec.visit(
      { parent, label: parent < 0 ? 'root' : String(total), ...(last ? { note: last.name } : {}), pruned: false, recorded: leaf, path: pathText(path) },
      text,
      leaf ? 1 : parent < 0 ? 0 : 4,
    );
    if (leaf) return;
    for (const option of sorted[slot] ?? []) {
      const best = total + option.price + (cheapestRest[slot + 1] ?? 0);
      if (best > budget) {
        pruned++;
        const later = (sorted[slot] ?? []).filter((o) => o.price >= option.price && o !== option).length;
        rec.visit(
          { parent: me, label: String(total + option.price), note: option.name, pruned: true, recorded: false, path: pathText(path) },
          `${option.name} at ${option.price}: even with the cheapest finish the total would be ${best}, over ${budget}. Prune it${later > 0 ? `, and the ${later} later option${later === 1 ? '' : 's'} in this slot, which cost at least as much` : ''}: break.`,
          3,
        );
        break;
      }
      tried++;
      explore(me, slot + 1, total + option.price, [...path, option]);
      rec.back(me, `Back from ${option.name}. Undo: remove it, so the total is ${total} again.`, 5);
    }
  };
  explore(-1, 0, 0, []);
  const found = rec.found;
  const all = sorted.reduce((product, s) => product * s.length, 1);
  const summary =
    found.length === 0
      ? `No bundle fits a budget of ${budget}. The search tried ${tried} choice${tried === 1 ? '' : 's'}.`
      : `${found.length} of ${all} bundles fit. The search tried ${tried} choice${tried === 1 ? '' : 's'} and pruned ${pruned} branch${pruned === 1 ? '' : 'es'}.`;
  return toTrace(rec, 'Path: options chosen so far', 'Bundles within budget', summary, found.length === 0 ? 'No bundle fits.' : `Bundles: ${found.join(', ')}.`);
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
