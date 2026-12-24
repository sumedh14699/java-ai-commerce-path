/**
 * Linked list, three ways:
 *  - reverse: turn every next link round in place (prev, curr, next)
 *  - middle:  fast and slow pointers
 *  - lru:     an LRU cache from a hash map and a doubly linked list (the engineering use)
 *
 * Mirrors examples/.../dsa/linkedlist/LinkedLists.java and LruCache.java.
 */
import { fail, ok, parseIntList, parseIntValue } from './input.ts';
import type { Algorithm, Cell, CellState, GraphEdge, GraphNode, Panel, ParseResult, Step, Trace } from './types.ts';

export interface CacheOp {
  op: 'get' | 'put';
  key: string;
}

export type LinkedListInput =
  | { mode: 'reverse'; values: number[] }
  | { mode: 'middle'; values: number[] }
  | { mode: 'lru'; capacity: number; ops: CacheOp[] };

const GAP = 64;
/** The LRU list draws two arrows between neighbours, so it needs more room. */
const LRU_GAP = 76;
const Y = 30;
const NULL_LEFT = 'null-left';
const NULL_RIGHT = 'null-right';

/** A target of a next link: a node index, or null drawn at the left or right end. */
type Target = number | 'L' | 'R';

const nodeId = (t: Target) => (t === 'L' ? NULL_LEFT : t === 'R' ? NULL_RIGHT : `n${t}`);

function labels(entries: Array<[Target | undefined, string]>): Map<string, string> {
  const at = new Map<string, string>();
  for (const [target, name] of entries) {
    if (target === undefined) continue;
    const id = nodeId(target);
    at.set(id, at.has(id) ? `${at.get(id)}, ${name}` : name);
  }
  return at;
}

function node(id: string, label: string, x: number, state: CellState, note: string | undefined): GraphNode {
  return note === undefined ? { id, label, x, y: Y, state } : { id, label, x, y: Y, state, note };
}

/** Follows next links from a start, for the text panels. */
function chain(values: number[], next: Target[], from: Target): Cell[] {
  const cells: Cell[] = [];
  let at = from;
  for (let guard = 0; typeof at === 'number' && guard <= values.length; guard++) {
    cells.push({ value: String(values[at]) });
    at = next[at] ?? 'R';
  }
  return cells;
}

const show = (values: number[], t: Target | undefined) => (t === undefined ? '-' : typeof t === 'number' ? String(values[t]) : 'null');

// ---------------------------------------------------------------- reverse

const REVERSE_CODE = [
  'prev = null; curr = head',
  'while curr != null:',
  '    next = curr.next           // 1. remember the rest of the list',
  '    curr.next = prev           // 2. point this node backwards',
  '    prev = curr; curr = next   // 3. move both pointers on',
  'return prev                    // the old tail is the new head',
];

export function traceReverse(values: number[]): Trace<number[]> {
  const n = values.length;
  const steps: Step[] = [];
  const next: Target[] = values.map((_, i) => (i + 1 < n ? i + 1 : 'R'));
  let prev: Target = 'L';
  let curr: Target = n > 0 ? 0 : 'R';
  let saved: Target | undefined;

  const panels = (rewired?: number, finished = false): Panel[] => {
    const notes = labels([[prev, 'prev'], [curr, 'curr'], [saved, 'next']]);
    const nodes: GraphNode[] = [
      node(NULL_LEFT, 'null', 0, 'muted', notes.get(NULL_LEFT)),
      ...values.map((v, i) =>
        node(`n${i}`, String(v), (i + 1) * GAP, finished ? 'found' : i === curr ? 'active' : typeof curr === 'number' && i < curr ? 'done' : curr === 'R' ? 'done' : 'default', notes.get(`n${i}`)),
      ),
      node(NULL_RIGHT, 'null', (n + 1) * GAP, 'muted', notes.get(NULL_RIGHT)),
    ];
    const edges: GraphEdge[] = next.map((t, i) => ({ from: `n${i}`, to: nodeId(t), state: finished ? 'found' : i === rewired ? 'active' : 'default' }));
    return [
      { kind: 'nodes', title: 'Nodes and their next links', nodes, edges, directed: true },
      {
        kind: 'vars',
        title: 'Pointers',
        vars: [
          { name: 'prev', value: show(values, prev) },
          { name: 'curr', value: show(values, curr), state: 'active' },
          { name: 'next', value: show(values, saved) },
        ],
      },
      // Right after curr's link turns round, curr belongs to the reversed part and the rest starts at next.
      { kind: 'sequence', title: 'Reversed part', cells: chain(values, next, rewired === undefined ? prev : curr), linked: true, emptyText: 'Nothing reversed yet' },
      { kind: 'sequence', title: 'Rest of the list', cells: chain(values, next, rewired === undefined ? curr : (saved ?? 'R')), linked: true, emptyText: 'Nothing left' },
    ];
  };

  steps.push({
    text: n === 0 ? 'The list is empty: head is null, and so is its reverse.' : `prev starts at null and curr at the head, ${values[0]}. Every link will be turned round, one node at a time.`,
    line: 0,
    panels: panels(),
  });
  while (typeof curr === 'number') {
    const c: number = curr;
    saved = next[c] ?? 'R';
    steps.push({
      text: `Save next = ${show(values, saved)} first. The next line overwrites ${values[c]}'s link, and without this the rest of the list would be lost.`,
      line: 2,
      panels: panels(),
    });
    next[c] = prev;
    steps.push({ text: `Point ${values[c]} back at ${show(values, prev)}. Its old link is gone, but next still holds the rest.`, line: 3, panels: panels(c) });
    prev = c;
    curr = saved;
    saved = undefined;
    steps.push({
      text: curr === 'R' ? `Move prev to ${values[c]} and curr to null.` : `Move prev to ${values[c]} and curr to ${show(values, curr)}.`,
      line: 4,
      panels: panels(),
    });
  }
  const result = chain(values, next, prev).map((c) => Number(c.value));
  if (n > 0) {
    steps.push({ text: `curr is null, so every link is turned round. prev, ${values[n - 1]}, is the new head. No new nodes were made: O(1) extra space.`, line: 5, panels: panels(undefined, true) });
  }
  return { steps, result, resultText: n === 0 ? 'An empty list reverses to an empty list.' : `Reversed: ${result.join(' → ')} → null.` };
}

// ---------------------------------------------------------------- middle

const MIDDLE_CODE = [
  'slow = head; fast = head',
  'while fast != null and fast.next != null:',
  '    slow = slow.next           // one step',
  '    fast = fast.next.next      // two steps',
  'return slow                    // with an even count, the second middle',
];

export function traceMiddle(values: number[]): Trace<number> {
  const n = values.length;
  const steps: Step[] = [];
  const nextOf = (t: Target): Target => (typeof t === 'number' ? (t + 1 < n ? t + 1 : 'R') : 'R');
  let slow: Target = n > 0 ? 0 : 'R';
  let fast: Target = slow;

  const panels = (finished = false): Panel[] => {
    const notes = labels([[slow, 'slow'], [fast, 'fast']]);
    const nodes: GraphNode[] = [
      ...values.map((v, i) =>
        node(`n${i}`, String(v), i * GAP, i === slow ? (finished ? 'found' : 'active') : i === fast ? 'compare' : typeof slow === 'number' && i < slow ? 'done' : 'default', notes.get(`n${i}`)),
      ),
      node(NULL_RIGHT, 'null', n * GAP, 'muted', notes.get(NULL_RIGHT)),
    ];
    const edges: GraphEdge[] = values.map((_, i) => ({ from: `n${i}`, to: nodeId(nextOf(i)) }));
    return [
      { kind: 'nodes', title: 'Nodes and their next links', nodes, edges, directed: true },
      {
        kind: 'vars',
        title: 'Pointers',
        vars: [
          { name: 'slow', value: show(values, slow), state: 'active' },
          { name: 'fast', value: show(values, fast), state: 'compare' },
        ],
      },
    ];
  };

  steps.push({
    text: n === 0 ? 'The list is empty, so there is no middle.' : `Both pointers start at the head, ${values[0]}. fast moves two nodes for each one slow moves.`,
    line: 0,
    panels: panels(),
  });
  let rounds = 0;
  while (fast !== 'R' && nextOf(fast) !== 'R') {
    slow = nextOf(slow);
    fast = nextOf(nextOf(fast));
    rounds++;
    steps.push({ text: `slow steps to ${show(values, slow)}; fast jumps two to ${show(values, fast)}.`, line: 3, panels: panels() });
  }
  if (n > 0) {
    steps.push({
      text:
        fast === 'R'
          ? `fast ran off the end, so slow is at the middle: ${show(values, slow)}. With ${n} nodes there are two middles; this finds the second.`
          : `fast is on the last node, so slow is at the middle: ${show(values, slow)}.`,
      line: 4,
      panels: panels(true),
    });
  }
  const index = typeof slow === 'number' ? slow : -1;
  return {
    steps,
    result: index,
    resultText: index < 0 ? 'An empty list has no middle.' : `The middle is ${values[index]}, node ${index + 1} of ${n}, found in ${rounds} round${rounds === 1 ? '' : 's'}.`,
  };
}

// ---------------------------------------------------------------- LRU cache

const LRU_CODE = [
  'get(key):',
  '    node = map.get(key); if there is none: return a miss',
  '    unlink(node); insertBeforeTail(node); return node.value',
  'put(key, value):',
  '    if key is in map: update it, unlink, insertBeforeTail; return',
  '    if size == capacity: evict head.next, the least recent',
  '    insertBeforeTail(new node); map.put(key, node)',
];

export interface LruResult {
  gets: Array<{ key: string; hit: boolean }>;
  order: string[];
}

export function traceLru(capacity: number, ops: CacheOp[]): Trace<LruResult> {
  if (capacity < 1) throw new Error('capacity must be at least 1');
  const steps: Step[] = [];
  const order: string[] = []; // least recent first, like the list from head to tail
  const gets: LruResult['gets'] = [];
  const outcome: string[] = ops.map(() => '');
  let at = -1;

  const panels = (touched?: string, evicted?: string): Panel[] => {
    const keys = evicted ? [evicted, ...order] : order;
    const nodes: GraphNode[] = [
      { id: 'head', label: 'head', x: 0, y: Y, state: 'muted' },
      ...keys.map((k, i): GraphNode => {
        const live = evicted ? i - 1 : i;
        const note = k === evicted ? 'evicted' : live === 0 && order.length > 1 ? 'oldest' : live === order.length - 1 && order.length > 1 ? 'newest' : undefined;
        return node(`k-${k}`, k, (i + 1) * LRU_GAP, k === evicted ? 'removed' : k === touched ? 'active' : 'default', note);
      }),
      { id: 'tail', label: 'tail', x: (keys.length + 1) * LRU_GAP, y: Y, state: 'muted' },
    ];
    const ids = nodes.map((nd) => nd.id);
    const edges: GraphEdge[] = [];
    for (let i = 0; i + 1 < ids.length; i++) {
      const a = ids[i] ?? '';
      const b = ids[i + 1] ?? '';
      const near = (touched && (a === `k-${touched}` || b === `k-${touched}`)) || (evicted && (a === `k-${evicted}` || b === `k-${evicted}`));
      const state: CellState = evicted && (a === `k-${evicted}` || b === `k-${evicted}`) ? 'removed' : near ? 'active' : 'default';
      edges.push({ from: a, to: b, state }, { from: b, to: a, state }); // next and prev
    }
    return [
      { kind: 'nodes', title: 'Use order: least recent next to head', nodes, edges, directed: true },
      {
        kind: 'sequence',
        title: 'Operations',
        cells: ops.map((o, i): Cell => {
          const cell: Cell = { value: `${o.op} ${o.key}`, state: i === at ? 'active' : i < at ? 'done' : 'default' };
          return outcome[i] ? { ...cell, note: outcome[i] } : cell;
        }),
        pointers: at >= 0 && at < ops.length ? [{ index: at, label: 'now' }] : [],
        emptyText: 'No operations',
      },
      {
        kind: 'vars',
        title: 'Hash map: key to node',
        vars: [
          { name: 'keys', value: order.length === 0 ? 'none' : [...order].sort().join(', ') },
          { name: 'size', value: `${order.length} of ${capacity}` },
        ],
      },
    ];
  };

  steps.push({
    text: `Capacity ${capacity}. The map finds a key's node in O(1); the list keeps nodes in order of use. head and tail are sentinels, so no link is ever null.`,
    panels: panels(),
  });
  for (let i = 0; i < ops.length; i++) {
    const { op, key } = ops[i] ?? { op: 'get', key: '' };
    at = i;
    const cached = order.indexOf(key);
    if (op === 'get') {
      if (cached < 0) {
        gets.push({ key, hit: false });
        outcome[i] = 'miss';
        steps.push({ text: `get ${key}: not in the map, a miss. The caller would load it from the database and put it.`, line: 1, panels: panels() });
      } else {
        order.splice(cached, 1);
        order.push(key);
        gets.push({ key, hit: true });
        outcome[i] = 'hit';
        steps.push({ text: `get ${key}: the map finds its node in O(1). Unlink it and insert it before tail: ${key} is now the most recent.`, line: 2, panels: panels(key) });
      }
      continue;
    }
    if (cached >= 0) {
      order.splice(cached, 1);
      order.push(key);
      outcome[i] = 'update';
      steps.push({ text: `put ${key}: already cached. Update its value and move it before tail. The size does not change.`, line: 4, panels: panels(key) });
      continue;
    }
    if (order.length === capacity) {
      const eldest = order.shift() ?? '';
      outcome[i] = `evicts ${eldest}`;
      steps.push({
        text: `put ${key}: the cache is full (${capacity} of ${capacity}). head.next is ${eldest}, the least recently used. Unlink it and remove it from the map.`,
        line: 5,
        panels: panels(undefined, eldest),
      });
    } else {
      outcome[i] = 'new';
    }
    order.push(key);
    steps.push({ text: `Insert a node for ${key} before tail and add it to the map. Both are O(1).`, line: 6, panels: panels(key) });
  }
  at = ops.length;
  const hits = gets.filter((g) => g.hit).map((g) => g.key);
  const misses = gets.filter((g) => !g.hit).map((g) => g.key);
  if (ops.length > 0) {
    steps.push({ text: `All operations done. From least to most recent: ${order.join(', ') || 'empty'}.`, panels: panels() });
  }
  return {
    steps,
    result: { gets, order },
    resultText: `Hits: ${hits.join(', ') || 'none'}. Misses: ${misses.join(', ') || 'none'}. Least to most recent: ${order.join(', ') || 'empty'}.`,
  };
}

// ---------------------------------------------------------------- algorithm

function parseOps(text: string): { ok: true; value: CacheOp[] } | { ok: false; error: string } {
  const parts = text
    .split(',')
    .map((s) => s.trim())
    .filter(Boolean);
  if (parts.length > 12) return { ok: false, error: 'Operations: enter at most 12.' };
  const value: CacheOp[] = [];
  for (const part of parts) {
    const m = /^(get|put)\s+([A-Za-z0-9]{1,3})$/i.exec(part);
    if (!m) return { ok: false, error: 'Operations: write each as "get KEY" or "put KEY", with keys of up to 3 letters or digits.' };
    value.push({ op: (m[1] ?? '').toLowerCase() === 'get' ? 'get' : 'put', key: (m[2] ?? '').toUpperCase() });
  }
  return { ok: true, value };
}

export const linkedList: Algorithm<LinkedListInput, unknown> = {
  id: 'linked-list',
  title: 'Linked list',
  fields: [
    {
      name: 'mode',
      label: 'Problem',
      kind: 'select',
      options: [
        { value: 'reverse', label: 'Reverse a list in place' },
        { value: 'middle', label: 'Find the middle (fast and slow pointers)' },
        { value: 'lru', label: 'LRU cache: hash map plus doubly linked list' },
      ],
    },
    { name: 'values', label: 'Node values, head first (comma separated)', kind: 'text', help: 'Up to 8 whole numbers from 0 to 99.', showWhen: { field: 'mode', values: ['reverse', 'middle'] } },
    { name: 'capacity', label: 'Capacity', kind: 'number', help: 'From 1 to 4.', showWhen: { field: 'mode', values: ['lru'] } },
    { name: 'ops', label: 'Operations (comma separated)', kind: 'text', help: 'Up to 12, such as put P1, get P1.', showWhen: { field: 'mode', values: ['lru'] } },
  ],
  defaults: {
    mode: 'reverse',
    values: '1, 2, 3, 4, 5',
    capacity: '2',
    ops: 'put P1, put P2, put P3, get P2, put P4, get P1, get P2',
  },
  presets: [
    { label: 'Reverse 1 to 5', values: { mode: 'reverse', values: '1, 2, 3, 4, 5' } },
    { label: 'Reverse one node', values: { mode: 'reverse', values: '7' } },
    { label: 'Middle of 5', values: { mode: 'middle', values: '1, 2, 3, 4, 5' } },
    { label: 'Middle of 4: two middles', values: { mode: 'middle', values: '1, 2, 3, 4' } },
    { label: 'Recently viewed, capacity 2', values: { mode: 'lru', capacity: '2', ops: 'put P1, put P2, put P3, get P2, put P4, get P1, get P2' } },
    { label: 'Update moves a key', values: { mode: 'lru', capacity: '2', ops: 'put A, put B, put A, put C, get B, get A' } },
  ],
  parse(values): ParseResult<LinkedListInput> {
    const mode = values.mode ?? 'reverse';
    if (mode === 'lru') {
      const capacity = parseIntValue(values.capacity ?? '', 'Capacity', 1, 4);
      if (!capacity.ok) return fail(capacity.error);
      const ops = parseOps(values.ops ?? '');
      if (!ops.ok) return fail(ops.error);
      return ok({ mode: 'lru', capacity: capacity.value, ops: ops.value });
    }
    const list = parseIntList(values.values ?? '', { label: 'Values', min: 0, max: 99, maxLength: 8 });
    if (!list.ok) return fail(list.error);
    return ok({ mode: mode === 'middle' ? 'middle' : 'reverse', values: list.value });
  },
  run(input) {
    if (input.mode === 'lru') return traceLru(input.capacity, input.ops);
    if (input.mode === 'middle') return traceMiddle(input.values);
    return traceReverse(input.values);
  },
  pseudocode(input) {
    if (input.mode === 'lru') return LRU_CODE;
    if (input.mode === 'middle') return MIDDLE_CODE;
    return REVERSE_CODE;
  },
};
