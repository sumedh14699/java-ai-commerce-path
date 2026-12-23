/**
 * Binary min-heap, four ways:
 *  - push:    add values one at a time, sifting each up
 *  - poll:    remove the smallest repeatedly, sifting the last value down from the root
 *  - heapify: build a heap from all values at once, bottom up
 *  - top-k:   keep the k largest of a stream in a min-heap of size k (the engineering use)
 *
 * Mirrors examples/.../dsa/heap/MinHeap.java and TopK.java. The sift rules match
 * java.util.PriorityQueue: sift-down takes the right child only when it is strictly smaller.
 */
import { fail, ok, parseIntList, parseIntValue } from './input.ts';
import { binaryLayout } from './tree-layout.ts';
import type { Algorithm, CellState, GraphEdge, GraphNode, Panel, ParseResult, Step, Trace } from './types.ts';

export type HeapMode = 'push' | 'poll' | 'heapify' | 'top-k';

export interface HeapInput {
  mode: HeapMode;
  values: number[];
  /** poll: how many to remove. top-k: how many to keep. */
  k: number;
}

const parent = (i: number) => (i - 1) >> 1;

/** The tree and the array it is stored in. Positions come from the full shape of `slots` nodes, so nodes never move. */
function heapPanels(name: string, heap: number[], slots: number, marks: Map<number, CellState>, finished = false): Panel[] {
  const n = Math.max(slots, heap.length);
  const left = Array.from({ length: n }, (_, i) => (2 * i + 1 < n ? 2 * i + 1 : -1));
  const right = Array.from({ length: n }, (_, i) => (2 * i + 2 < n ? 2 * i + 2 : -1));
  const at = binaryLayout(n > 0 ? 0 : -1, left, right);
  const state = (i: number): CellState => marks.get(i) ?? (finished ? 'found' : 'default');
  const nodes: GraphNode[] = heap.map((v, i) => {
    const p = at.get(i) ?? { x: 0, y: 0 };
    return { id: `h${i}`, label: String(v), x: p.x, y: p.y, state: state(i), note: `[${i}]` };
  });
  const edges: GraphEdge[] = heap.slice(1).map((_, j) => {
    const i = j + 1;
    const pair = marks.has(i) && marks.has(parent(i));
    return pair ? { from: `h${parent(i)}`, to: `h${i}`, state: 'active' } : { from: `h${parent(i)}`, to: `h${i}` };
  });
  return [
    { kind: 'nodes', title: `${name} as a tree`, nodes, edges },
    { kind: 'sequence', title: `${name} as stored: an array`, cells: heap.map((v, i) => ({ value: String(v), state: state(i) })), indices: true, emptyText: 'Empty' },
  ];
}

/** swapped is false for the step that stops the sift because the values are in order. */
type Record = (text: string, marks: Map<number, CellState>, swapped: boolean) => void;

/** Sifts heap[i] up. Calls record after each swap and when it stops for being in order. */
function siftUp(heap: number[], start: number, record?: Record): number {
  let i = start;
  while (i > 0) {
    const p = parent(i);
    const v = heap[i] ?? 0;
    const pv = heap[p] ?? 0;
    if (pv <= v) {
      record?.(`Its parent at [${p}] holds ${pv}, which is not larger than ${v}. In order, so stop.`, new Map([[i, 'active'], [p, 'compare']]), false);
      return i;
    }
    heap[p] = v;
    heap[i] = pv;
    const root = p === 0 ? ` ${v} is at the root now: the smallest value.` : '';
    record?.(`Its parent at [${p}] holds ${pv}, which is larger, so swap them. ${v} moves up to [${p}].${root}`, new Map([[p, 'active'], [i, 'compare']]), true);
    i = p;
  }
  return i;
}

/** Sifts heap[i] down within the first `size` slots. */
function siftDown(heap: number[], start: number, size: number, record?: Record): number {
  let i = start;
  for (;;) {
    const l = 2 * i + 1;
    if (l >= size) return i;
    const r = l + 1;
    const c = r < size && (heap[r] ?? 0) < (heap[l] ?? 0) ? r : l;
    const v = heap[i] ?? 0;
    const cv = heap[c] ?? 0;
    const which = r < size ? `Its smaller child is ${cv} at [${c}]` : `Its only child is ${cv} at [${c}]`;
    if (v <= cv) {
      record?.(`${which}, which is not smaller than ${v}. In order, so stop.`, new Map([[i, 'active'], [c, 'compare']]), false);
      return i;
    }
    heap[c] = v;
    heap[i] = cv;
    const leaf = 2 * c + 1 >= size ? ` [${c}] has no children, so ${v} stops there.` : '';
    record?.(`${which}, smaller than ${v}, so swap them. ${v} moves down to [${c}].${leaf}`, new Map([[c, 'active'], [i, 'compare']]), true);
    i = c;
  }
}

const list = (values: number[]) => (values.length === 0 ? 'none' : values.join(', '));

// ---------------------------------------------------------------- push

const PUSH_CODE = [
  'add(value):                  // parent(i) = (i - 1) / 2',
  '    heap[size] = value; i = size; size++',
  '    while i > 0 and heap[parent(i)] > heap[i]:',
  '        swap(i, parent(i)); i = parent(i)',
];

export function tracePush(values: number[]): Trace<number[]> {
  const steps: Step[] = [];
  const heap: number[] = [];
  const slots = values.length;
  const push = (text: string, line: number | undefined, marks: Map<number, CellState>, finished = false) =>
    steps.push(line === undefined ? { text, panels: heapPanels('Heap', heap, slots, marks, finished) } : { text, line, panels: heapPanels('Heap', heap, slots, marks, finished) });

  push(values.length === 0 ? 'There are no values to add, so the heap stays empty.' : 'Start with an empty heap. Each value goes into the next free slot, then sifts up.', 0, new Map());
  for (const v of values) {
    heap.push(v);
    const i = heap.length - 1;
    push(
      i === 0
        ? `Add ${v} at [0]. It is the only value, so it is the root.`
        : `Add ${v} at [${i}], the next free slot, so the tree stays complete. Its parent is at [${parent(i)}].`,
      1,
      new Map([[i, 'active']]),
    );
    if (i > 0) siftUp(heap, i, (text, marks, swapped) => push(text, swapped ? 3 : 2, marks));
  }
  if (values.length > 0) {
    push(`All ${values.length} values are in. Every parent is at most its children, and the smallest, ${heap[0]}, is at [0].`, undefined, new Map(), true);
  }
  return { steps, result: [...heap], resultText: `Heap array: [${heap.join(', ')}].` };
}

// ---------------------------------------------------------------- heapify

const HEAPIFY_CODE = [
  'for i = size / 2 - 1 down to 0:    // the last parent first',
  '    j = i',
  '    while j has a child:',
  '        child = the smaller child of j',
  '        if heap[j] <= heap[child]: break',
  '        swap(j, child); j = child',
];

export function heapify(values: number[]): number[] {
  const heap = [...values];
  for (let i = (heap.length >> 1) - 1; i >= 0; i--) siftDown(heap, i, heap.length);
  return heap;
}

export function traceHeapify(values: number[]): Trace<number[]> {
  const steps: Step[] = [];
  const heap = [...values];
  const n = heap.length;
  const push = (text: string, line: number | undefined, marks: Map<number, CellState>, finished = false) =>
    steps.push(line === undefined ? { text, panels: heapPanels('Heap', heap, n, marks, finished) } : { text, line, panels: heapPanels('Heap', heap, n, marks, finished) });

  if (n <= 1) {
    push(n === 0 ? 'There are no values: an empty heap.' : `One value, ${heap[0]}, is already a heap.`, undefined, new Map(), true);
    return { steps, result: heap, resultText: `Heap array: [${heap.join(', ')}].` };
  }
  const lastParent = (n >> 1) - 1;
  const leaves = new Map<number, CellState>();
  for (let i = lastParent + 1; i < n; i++) leaves.set(i, 'done');
  push(
    `The values in the order given: not a heap yet. Slots [${lastParent + 1}] to [${n - 1}] are leaves, and a leaf on its own is already a heap. Start at the last parent, [${lastParent}].`,
    undefined,
    leaves,
  );
  for (let i = lastParent; i >= 0; i--) {
    push(`Sift down ${heap[i]} at [${i}]. Everything below it is already a heap.`, 0, new Map([[i, 'active']]));
    siftDown(heap, i, n, (text, marks, swapped) => push(text, swapped ? 5 : 4, marks));
  }
  push(
    `Done: [${heap.join(', ')}] is a heap. Most parents sit near the bottom and sift down only a step or two, which is why building all at once is O(n), not O(n log n).`,
    undefined,
    new Map(),
    true,
  );
  return { steps, result: [...heap], resultText: `Heap array: [${heap.join(', ')}].` };
}

// ---------------------------------------------------------------- poll

const POLL_CODE = [
  'poll():',
  '    min = heap[0]',
  '    heap[0] = heap[size - 1]; size--   // the last value fills the root',
  '    while i has a child:',
  '        child = the smaller child of i',
  '        if heap[i] <= heap[child]: stop',
  '        swap(i, child); i = child',
  '    return min',
];

export function tracePoll(values: number[], count: number): Trace<number[]> {
  const steps: Step[] = [];
  const heap = heapify(values);
  const slots = heap.length;
  const removed: number[] = [];
  const push = (text: string, line: number | undefined, marks: Map<number, CellState>, finished = false) => {
    const panels: Panel[] = [
      ...heapPanels('Heap', heap, slots, marks, false),
      {
        kind: 'sequence',
        title: 'Removed, in order',
        cells: removed.map((v, k) => ({ value: String(v), state: finished ? 'found' : k === removed.length - 1 && (line === 1 || line === 2) ? 'active' : 'done' })),
        emptyText: 'Nothing removed yet',
      },
    ];
    steps.push(line === undefined ? { text, panels } : { text, line, panels });
  };

  push(`The values, built into a heap: [${heap.join(', ')}]. The smallest, ${heap[0]}, is at the root.`, undefined, new Map([[0, 'compare']]));
  for (let round = 0; round < count && heap.length > 0; round++) {
    const min = heap[0] ?? 0;
    removed.push(min);
    const last = heap.pop() ?? 0;
    if (heap.length === 0) {
      push(`Remove ${min} from the root. It was the last value, so the heap is now empty.`, 1, new Map());
      break;
    }
    heap[0] = last;
    push(`Remove ${min} from the root. The last value, ${last}, moves into the hole at [0], so the tree stays complete.`, 2, new Map([[0, 'active']]));
    siftDown(heap, 0, heap.length, (text, marks, swapped) => push(text, swapped ? 6 : 5, marks));
    if (heap.length === 1) push(`${last} is the only value left, so there is nothing to compare.`, 3, new Map([[0, 'active']]));
  }
  push(`Removed ${removed.length}: ${removed.join(', ')}. They come out in ascending order, which is how heap sort works.`, 7, new Map(), true);
  return { steps, result: removed, resultText: `Removed in order: ${removed.join(', ')}.` };
}

// ---------------------------------------------------------------- top k

const TOPK_CODE = [
  'kept = empty min-heap             // the k largest so far',
  'for value in values:',
  '    if kept.size() < k: kept.add(value)',
  '    else if value > kept.peek():   // beats the weakest kept',
  '        kept.poll(); kept.add(value)',
  'return kept, largest first',
];

export function traceTopK(values: number[], k: number): Trace<number[]> {
  const steps: Step[] = [];
  const kept: number[] = [];
  const dropped: number[] = [];
  let at = -1;
  const push = (text: string, line: number | undefined, marks: Map<number, CellState>, finished = false) => {
    const panels: Panel[] = [
      {
        kind: 'sequence',
        title: 'Values, in arrival order',
        cells: values.map((v, i) => ({ value: String(v), state: i === at ? 'active' : i < at ? 'done' : 'default' })),
        indices: true,
        pointers: at >= 0 && at < values.length ? [{ index: at, label: 'value' }] : [],
        emptyText: 'No values',
      },
      ...heapPanels(`Kept (min-heap of size ${k})`, kept, Math.min(k, values.length), marks, finished),
      {
        kind: 'vars',
        title: 'So far',
        vars: [
          { name: 'weakest kept (peek)', value: kept.length > 0 ? String(kept[0]) : '-', state: 'compare' },
          { name: 'dropped', value: list(dropped) },
        ],
      },
    ];
    steps.push(line === undefined ? { text, panels } : { text, line, panels });
  };

  push(`Keep the ${k} largest values seen so far in a min-heap. Its root is the weakest of them: the first to go when a bigger value arrives.`, 0, new Map());
  values.forEach((v, i) => {
    at = i;
    if (kept.length < k) {
      kept.push(v);
      const end = siftUp(kept, kept.length - 1);
      push(`${v}: the heap has room (${kept.length} of ${k}), so add it. The weakest kept is now ${kept[0]}.`, 2, new Map([[end, 'active']]));
      return;
    }
    const weakest = kept[0] ?? 0;
    if (v <= weakest) {
      dropped.push(v);
      push(`${v} is not larger than the weakest kept, ${weakest}, so it cannot be in the top ${k}. Skip it: one comparison, O(1).`, 3, new Map([[0, 'compare']]));
      return;
    }
    dropped.push(weakest);
    const last = kept.pop() ?? 0;
    if (kept.length > 0) {
      kept[0] = last;
      siftDown(kept, 0, kept.length);
    }
    kept.push(v);
    const end = siftUp(kept, kept.length - 1);
    push(
      `${v} beats the weakest kept, ${weakest}. Poll ${weakest} out and add ${v}, each O(log k). The weakest kept is now ${kept[0]}.`,
      4,
      new Map([[end, 'active']]),
    );
  });
  at = values.length;
  const result = [...kept].sort((a, b) => b - a);
  push(
    values.length === 0
      ? 'There were no values, so nothing is kept.'
      : `All ${values.length} values seen. The heap holds the top ${result.length} in heap order. Sorting just those gives: ${result.join(', ')}.`,
    5,
    new Map(),
    true,
  );
  return { steps, result, resultText: `Top ${k}: ${list(result)}.` };
}

// ---------------------------------------------------------------- algorithm

export const heap: Algorithm<HeapInput, unknown> = {
  id: 'heap',
  title: 'Heap and top K',
  fields: [
    {
      name: 'mode',
      label: 'Problem',
      kind: 'select',
      options: [
        { value: 'push', label: 'Add values one at a time (sift up)' },
        { value: 'poll', label: 'Remove the smallest, repeatedly (sift down)' },
        { value: 'heapify', label: 'Build a heap from all values at once' },
        { value: 'top-k', label: 'Top K: keep the k largest in a min-heap' },
      ],
    },
    { name: 'values', label: 'Values (comma separated)', kind: 'text', help: 'Up to 12 whole numbers from 0 to 99.' },
    { name: 'count', label: 'How many to remove', kind: 'number', help: 'From 1 to the number of values.', showWhen: { field: 'mode', values: ['poll'] } },
    { name: 'k', label: 'k, how many to keep', kind: 'number', help: 'From 1 to 5.', showWhen: { field: 'mode', values: ['top-k'] } },
  ],
  defaults: { mode: 'push', values: '20, 8, 15, 3, 11, 9', count: '3', k: '3' },
  presets: [
    { label: 'Add six values', values: { mode: 'push', values: '20, 8, 15, 3, 11, 9' } },
    { label: 'Add in falling order', values: { mode: 'push', values: '9, 7, 5, 3, 1' } },
    { label: 'Remove three', values: { mode: 'poll', values: '20, 8, 15, 3, 11, 9', count: '3' } },
    { label: 'Remove all, with repeats', values: { mode: 'poll', values: '5, 1, 5, 1, 5', count: '5' } },
    { label: 'Build 9 down to 1', values: { mode: 'heapify', values: '9, 8, 7, 6, 5, 4, 3, 2, 1' } },
    { label: 'Top 3 of a stream', values: { mode: 'top-k', values: '12, 40, 7, 33, 40, 18, 5, 29', k: '3' } },
  ],
  parse(values): ParseResult<HeapInput> {
    const raw = values.mode ?? 'push';
    const mode: HeapMode = (['push', 'poll', 'heapify', 'top-k'] as const).find((m) => m === raw) ?? 'push';
    const parsed = parseIntList(values.values ?? '', { label: 'Values', min: 0, max: 99, maxLength: 12, minLength: mode === 'poll' ? 1 : 0 });
    if (!parsed.ok) return fail(parsed.error);
    let k = 0;
    if (mode === 'poll') {
      const c = parseIntValue(values.count ?? '', 'How many to remove', 1, parsed.value.length);
      if (!c.ok) return fail(c.error);
      k = c.value;
    } else if (mode === 'top-k') {
      const c = parseIntValue(values.k ?? '', 'k', 1, 5);
      if (!c.ok) return fail(c.error);
      k = c.value;
    }
    return ok({ mode, values: parsed.value, k });
  },
  run(input) {
    switch (input.mode) {
      case 'poll':
        return tracePoll(input.values, input.k);
      case 'heapify':
        return traceHeapify(input.values);
      case 'top-k':
        return traceTopK(input.values, input.k);
      default:
        return tracePush(input.values);
    }
  },
  pseudocode(input) {
    switch (input.mode) {
      case 'poll':
        return POLL_CODE;
      case 'heapify':
        return HEAPIFY_CODE;
      case 'top-k':
        return TOPK_CODE;
      default:
        return PUSH_CODE;
    }
  },
};
