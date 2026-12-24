/**
 * Graph search, three ways, on one drawing whose nodes never move (they sit on a circle):
 *  - bfs:  fewest edges from one or more starts, with a queue
 *  - dfs:  connected components, with a stack
 *  - topo: Kahn's topological order, with in-degree counts and a queue of ready nodes
 *
 * Mirrors examples/.../dsa/graphs/Graphs.java. Nodes are numbered in the order their names first
 * appear, and each node keeps its neighbours in the order the links were listed, so both visit
 * nodes in the same order.
 */
import { fail, ok } from './input.ts';
import type { Algorithm, Cell, CellState, GraphEdge, GraphNode, Panel, ParseResult, Step, Trace } from './types.ts';

export type GraphMode = 'bfs' | 'dfs' | 'topo';

export interface GraphInput {
  mode: GraphMode;
  names: string[];
  /** [a, b]: a link between a and b, or in topo mode an arrow from a to b (a comes first). */
  edges: Array<[number, number]>;
  /** bfs: the nodes the search starts from. */
  starts: number[];
}

const MAX_NODES = 8;
const MAX_EDGES = 12;
const NAME = /^[A-Za-z0-9]{1,4}$/;

type Parsed<T> = { ok: true; value: T } | { ok: false; error: string };

/** "A-B, B-C, D" (or "A>B" when directed) -> names in order of first appearance, and edges. */
export function parseGraph(text: string, directed: boolean): Parsed<{ names: string[]; edges: Array<[number, number]> }> {
  const sep = directed ? '>' : '-';
  const what = directed ? 'arrow' : 'link';
  const names: string[] = [];
  const indexOf = (name: string): number => {
    const at = names.indexOf(name);
    if (at >= 0) return at;
    names.push(name);
    return names.length - 1;
  };
  const edges: Array<[number, number]> = [];
  const seen = new Map<string, string>();
  const tokens = text.split(',').map((t) => t.trim()).filter((t) => t !== '');
  for (const token of tokens) {
    const parts = token.split(sep).map((p) => p.trim());
    if (parts.length > 2) return { ok: false, error: `"${token}": put one ${sep} between two names.` };
    for (const part of parts) {
      if (!NAME.test(part)) return { ok: false, error: `"${part}" is not a name. Use 1 to 4 letters or digits, with ${sep} between two names.` };
    }
    const [from, to] = parts as [string, string | undefined];
    if (to === undefined) {
      indexOf(from);
      continue;
    }
    if (from === to) return { ok: false, error: `"${token}": a node cannot ${directed ? 'point to' : 'link to'} itself in this drawing.` };
    const key = directed || from < to ? `${from}${sep}${to}` : `${to}${sep}${from}`;
    const earlier = seen.get(key);
    if (earlier !== undefined) return { ok: false, error: `"${token}" repeats ${earlier}. List each ${what} once.` };
    seen.set(key, token);
    edges.push([indexOf(from), indexOf(to)]);
  }
  if (names.length === 0) return { ok: false, error: 'Enter at least one node.' };
  if (names.length > MAX_NODES) return { ok: false, error: `Use at most ${MAX_NODES} nodes, so the drawing stays readable.` };
  if (edges.length > MAX_EDGES) return { ok: false, error: `Use at most ${MAX_EDGES} ${what}s.` };
  return { ok: true, value: { names, edges } };
}

/** Fixed positions on a circle, starting at the top and going clockwise. */
function circle(n: number): Array<{ x: number; y: number }> {
  if (n === 1) return [{ x: 0, y: 0 }];
  // Big enough that neighbouring nodes never touch, and a chord clears the nodes beside it.
  const r = n <= 4 ? 60 : n <= 6 ? 72 : 84;
  return Array.from({ length: n }, (_, i) => {
    const a = -Math.PI / 2 + (2 * Math.PI * i) / n;
    return { x: Math.round(r * Math.cos(a)), y: Math.round(r * Math.sin(a)) };
  });
}

/** Each node's outgoing (or, when undirected, all) neighbours, with the edge that leads there. */
function adjacency(n: number, edges: Array<[number, number]>, directed: boolean): Array<Array<{ to: number; edge: number }>> {
  const adj: Array<Array<{ to: number; edge: number }>> = Array.from({ length: n }, () => []);
  edges.forEach(([a, b], edge) => {
    adj[a]?.push({ to: b, edge });
    if (!directed) adj[b]?.push({ to: a, edge });
  });
  return adj;
}

interface View {
  nodes: CellState[];
  notes: string[];
  edges: CellState[];
}

function graphPanel(input: GraphInput, view: View, directed: boolean): Panel {
  const at = circle(input.names.length);
  const nodes: GraphNode[] = input.names.map((name, i) => {
    const p = at[i] ?? { x: 0, y: 0 };
    const node: GraphNode = { id: `g${i}`, label: name, x: p.x, y: p.y, state: view.nodes[i] ?? 'default' };
    const note = view.notes[i];
    if (note) node.note = note;
    if (p.y > 0) node.noteBelow = true;
    return node;
  });
  const edges: GraphEdge[] = input.edges.map(([a, b], i) => {
    const edge: GraphEdge = { from: `g${a}`, to: `g${b}` };
    const state = view.edges[i];
    if (state && state !== 'default') edge.state = state;
    return edge;
  });
  return { kind: 'nodes', title: 'Graph', nodes, edges, directed };
}

const listNames = (names: string[]) => (names.length <= 1 ? (names[0] ?? '') : `${names.slice(0, -1).join(', ')} and ${names[names.length - 1]}`);

// ---------------------------------------------------------------- bfs

const BFS_CODE = [
  'for each start s: dist[s] = 0; queue.add(s)',
  'while queue is not empty:',
  '    u = queue.poll()',
  '    for each neighbour v of u:',
  '        if dist[v] != -1: continue                 // seen already',
  '        dist[v] = dist[u] + 1; queue.add(v)        // mark when queued',
];

export function traceBfs(input: GraphInput): Trace<number[]> {
  const { names, starts } = input;
  const n = names.length;
  const adj = adjacency(n, input.edges, false);
  const dist = Array<number>(n).fill(-1);
  const expanded = Array<boolean>(n).fill(false);
  const tree = new Set<number>();
  const queue: number[] = [];
  const steps: Step[] = [];
  const push = (text: string, line: number, current: number, checking = -1, edge = -1, finished = false) => {
    const view: View = {
      nodes: names.map((_, i): CellState => {
        if (finished) return dist[i] === -1 ? 'muted' : 'found';
        if (i === checking) return 'compare';
        if (i === current) return 'active';
        if (expanded[i]) return 'done';
        if (dist[i] !== -1) return 'window';
        return 'default';
      }),
      notes: dist.map((d) => (d === -1 ? '' : `d=${d}`)),
      edges: input.edges.map((_, i): CellState => (i === edge ? 'active' : tree.has(i) ? 'found' : 'default')),
    };
    steps.push({
      text,
      line,
      panels: [
        graphPanel(input, view, false),
        {
          kind: 'sequence',
          title: 'Queue (front on the left)',
          cells: queue.map((v): Cell => ({ value: names[v] ?? '?', note: `d=${dist[v]}` })),
          ...(queue.length > 0 ? { pointers: [{ index: 0, label: 'front' }] } : {}),
          emptyText: 'Empty',
        },
      ],
    });
  };

  const firsts: string[] = [];
  for (const s of starts) {
    if (dist[s] !== -1) continue;
    dist[s] = 0;
    queue.push(s);
    firsts.push(names[s] ?? '?');
  }
  push(
    firsts.length === 1
      ? `Start at ${firsts[0]}: distance 0. Put it in the queue.`
      : `Start at ${listNames(firsts)} together: each is at distance 0, and all are in the queue. A node one edge from any of them is at distance 1.`,
    0,
    -1,
  );
  while (queue.length > 0) {
    const u = queue.shift() ?? 0;
    const du = dist[u] ?? 0;
    const name = names[u] ?? '?';
    push(`Take ${name} from the front of the queue (distance ${du}). ${adj[u]?.length ? 'Check its neighbours.' : 'It has no neighbours.'}`, 2, u);
    for (const { to: v, edge } of adj[u] ?? []) {
      const vName = names[v] ?? '?';
      if (dist[v] !== -1) {
        push(`${vName} was seen already, at distance ${dist[v]}: skip it.`, 4, u, v, edge);
        continue;
      }
      dist[v] = du + 1;
      tree.add(edge);
      queue.push(v);
      push(`${vName} is new: distance ${du} + 1 = ${du + 1}. Mark it now and add it to the back of the queue.`, 5, u, v, edge);
    }
    expanded[u] = true;
  }
  const reached = names.map((nm, i) => (dist[i] === -1 ? '' : `${nm} ${dist[i]}`)).filter((t) => t !== '');
  const missed = names.filter((_, i) => dist[i] === -1);
  const from = listNames(starts.map((s) => names[s] ?? '?').filter((v, i, all) => all.indexOf(v) === i));
  push(
    `The queue is empty. Fewest edges from ${from}: ${reached.join(', ')}.${missed.length > 0 ? ` ${listNames(missed)} cannot be reached.` : ''} The thick edges are the ones that found each node: they form shortest paths.`,
    1,
    -1,
    -1,
    -1,
    true,
  );
  return {
    steps,
    result: [...dist],
    resultText: `Distances: ${names.map((nm, i) => `${nm} ${dist[i] === -1 ? 'unreachable' : dist[i]}`).join(', ')}.`,
  };
}

// ---------------------------------------------------------------- dfs

const DFS_CODE = [
  'for each node s, in order:',
  '    if comp[s] is set: continue             // reached from an earlier start',
  '    count++; stack.push(s)',
  '    while stack is not empty:',
  '        u = stack.pop()',
  '        if comp[u] is set: continue         // pushed twice, reached already',
  '        comp[u] = count                     // mark when popped',
  '        for each neighbour v of u: if comp[v] is unset: stack.push(v)',
];

export function traceComponents(input: GraphInput): Trace<number[]> {
  const { names } = input;
  const n = names.length;
  const adj = adjacency(n, input.edges, false);
  const comp = Array<number>(n).fill(-1);
  const tree = new Set<number>();
  /** Each entry remembers the edge that pushed it, so the tree edge is drawn when it is popped. */
  const stack: Array<{ node: number; edge: number }> = [];
  const steps: Step[] = [];
  let count = 0;
  const label = (c: number) => `C${c + 1}`;
  const push = (text: string, line: number, current: number, checking = -1, edge = -1, finished = false) => {
    const onStack = new Set(stack.map((e) => e.node));
    const view: View = {
      nodes: names.map((_, i): CellState => {
        if (finished) return 'done';
        if (i === checking) return 'compare';
        if (i === current) return 'active';
        if (comp[i] !== -1) return 'done';
        if (onStack.has(i)) return 'window';
        return 'default';
      }),
      notes: comp.map((c) => (c === -1 ? '' : label(c))),
      edges: input.edges.map((_, i): CellState => (i === edge ? 'active' : tree.has(i) ? 'found' : 'default')),
    };
    steps.push({
      text,
      line,
      panels: [
        graphPanel(input, view, false),
        { kind: 'sequence', title: 'Stack', layout: 'stack', cells: stack.map((e): Cell => ({ value: names[e.node] ?? '?' })), emptyText: 'Empty' },
        { kind: 'vars', title: 'Count', vars: [{ name: 'components', value: String(count) }] },
      ],
    });
  };

  for (let s = 0; s < n; s++) {
    const sName = names[s] ?? '?';
    if (comp[s] !== -1) {
      push(`${sName} already belongs to ${label(comp[s] ?? 0)}, reached from an earlier start: skip it.`, 1, s);
      continue;
    }
    count++;
    stack.push({ node: s, edge: -1 });
    push(`${sName} has no component yet, so it starts ${label(count - 1)}. Push it onto the stack.`, 2, s);
    while (stack.length > 0) {
      const { node: u, edge: via } = stack.pop() ?? { node: 0, edge: -1 };
      const uName = names[u] ?? '?';
      if (comp[u] !== -1) {
        push(`Pop ${uName}: it was pushed twice and is in ${label(comp[u] ?? 0)} already. Skip it.`, 5, u, -1, via);
        continue;
      }
      comp[u] = count - 1;
      if (via >= 0) tree.add(via);
      push(`Pop ${uName} and mark it: it joins ${label(count - 1)}. ${adj[u]?.length ? 'Push each neighbour not reached yet.' : 'It has no neighbours.'}`, 6, u);
      for (const { to: v, edge } of adj[u] ?? []) {
        const vName = names[v] ?? '?';
        if (comp[v] !== -1) {
          push(`${vName} is in ${label(comp[v] ?? 0)} already: do not push it.`, 7, u, v, edge);
          continue;
        }
        stack.push({ node: v, edge });
        push(`${vName} is not reached yet: push it. The last one pushed is the next one popped, so the search goes deeper first.`, 7, u, v, edge);
      }
    }
  }
  const groups = Array.from({ length: count }, (_, c) => `${label(c)}: ${names.filter((_, i) => comp[i] === c).join(', ')}`);
  push(`Every node has a component: ${count} in all. ${groups.join('. ')}. The thick edges are the ones the search followed.`, 0, -1, -1, -1, true);
  return { steps, result: [...comp], resultText: `${count} component${count === 1 ? '' : 's'}. ${groups.join('. ')}.` };
}

// ---------------------------------------------------------------- topo

const TOPO_CODE = [
  'inDegree[v] = number of edges into v',
  'queue every v with inDegree[v] == 0',
  'while queue is not empty:',
  '    u = queue.poll(); order.add(u)',
  '    for each edge u -> v:',
  '        inDegree[v]--; if inDegree[v] == 0: queue.add(v)',
  'if order has fewer than n nodes: a cycle blocks the rest',
];

/**
 * Every node left over waits for another left-over node. Following those waits from the first
 * one must come back to a node already seen: that loop is a cycle. Returned in "waits for"
 * order, with the first name repeated at the end.
 */
function findCycle(n: number, edges: Array<[number, number]>, placed: boolean[]): number[] {
  const start = placed.findIndex((p) => !p);
  const seenAt = new Map<number, number>();
  const walk: number[] = [];
  let at = start;
  while (!seenAt.has(at)) {
    seenAt.set(at, walk.length);
    walk.push(at);
    const into = edges.find(([a, b]) => b === at && !placed[a]);
    at = into?.[0] ?? start;
  }
  return [...walk.slice(seenAt.get(at) ?? 0), at].filter((v) => v >= 0 && v < n);
}

export function traceTopological(input: GraphInput): Trace<number[] | null> {
  const { names, edges } = input;
  const n = names.length;
  const adj = adjacency(n, edges, true);
  const inDegree = Array<number>(n).fill(0);
  for (const [, b] of edges) inDegree[b] = (inDegree[b] ?? 0) + 1;
  const position = Array<number>(n).fill(-1);
  const order: number[] = [];
  const queued = Array<boolean>(n).fill(false);
  const used = new Set<number>();
  const queue: number[] = [];
  const steps: Step[] = [];
  let cycle: number[] = [];
  const cycleEdges = new Set<number>();
  const push = (text: string, line: number, current: number, checking = -1, edge = -1, finished = false) => {
    const onCycle = new Set(cycle);
    const view: View = {
      nodes: names.map((_, i): CellState => {
        if (finished) return position[i] !== -1 ? (cycle.length === 0 ? 'found' : 'done') : onCycle.has(i) ? 'removed' : 'muted';
        if (i === checking) return 'compare';
        if (i === current) return 'active';
        if (position[i] !== -1) return 'done';
        if (queued[i]) return 'window';
        return 'default';
      }),
      notes: names.map((_, i) => (position[i] !== -1 ? `#${(position[i] ?? 0) + 1}` : `in ${inDegree[i]}`)),
      edges: edges.map((_, i): CellState => (i === edge ? 'active' : cycleEdges.has(i) ? 'removed' : used.has(i) ? 'muted' : 'default')),
    };
    steps.push({
      text,
      line,
      panels: [
        graphPanel(input, view, true),
        {
          kind: 'sequence',
          title: 'Ready queue (front on the left)',
          cells: queue.map((v): Cell => ({ value: names[v] ?? '?' })),
          ...(queue.length > 0 ? { pointers: [{ index: 0, label: 'front' }] } : {}),
          emptyText: 'Empty',
        },
        { kind: 'sequence', title: 'Order so far', cells: order.map((v): Cell => ({ value: names[v] ?? '?', state: 'done' })), indices: true, emptyText: 'Nothing placed yet' },
      ],
    });
  };

  const first = edges[0];
  push(
    first === undefined
      ? 'There are no arrows, so no node waits for another: every in-degree is 0.'
      : `Count the arrows into each node: "in 2" means 2 nodes must come first. ${names[first[0]]} > ${names[first[1]]} means ${names[first[1]]} waits for ${names[first[0]]}.`,
    0,
    -1,
  );
  for (let v = 0; v < n; v++) {
    if (inDegree[v] === 0) {
      queue.push(v);
      queued[v] = true;
    }
  }
  const free = queue.map((v) => names[v] ?? '?');
  push(
    free.length === 0
      ? 'Every node waits for another, so none can go first. The queue starts empty.'
      : `${listNames(free)} wait${free.length === 1 ? 's' : ''} for nothing: queue ${free.length === 1 ? 'it' : 'them'}.`,
    1,
    -1,
  );
  while (queue.length > 0) {
    const u = queue.shift() ?? 0;
    position[u] = order.length;
    order.push(u);
    const uName = names[u] ?? '?';
    push(`Take ${uName} from the queue and place it at position ${order.length}. ${adj[u]?.length ? 'Follow its arrows.' : 'Nothing waits for it.'}`, 3, u);
    for (const { to: v, edge } of adj[u] ?? []) {
      inDegree[v] = (inDegree[v] ?? 0) - 1;
      used.add(edge);
      const vName = names[v] ?? '?';
      const left = inDegree[v] ?? 0;
      if (left === 0) {
        queue.push(v);
        queued[v] = true;
      }
      push(
        `${uName} > ${vName}: ${vName} now waits for ${left} more node${left === 1 ? '' : 's'}.${left === 0 ? ` It is ready: add it to the queue.` : ''}`,
        5,
        u,
        v,
        edge,
      );
    }
  }
  if (order.length === n) {
    push(`The queue is empty and all ${n} node${n === 1 ? ' is' : 's are'} placed: ${order.map((v) => names[v]).join(', ')}. Every arrow points forward in this order.`, 6, -1, -1, -1, true);
    return { steps, result: [...order], resultText: `Order: ${order.map((v) => names[v]).join(', ')}.` };
  }
  cycle = findCycle(n, edges, position.map((p) => p !== -1));
  for (let k = 0; k + 1 < cycle.length; k++) {
    const waiter = cycle[k];
    const waitedFor = cycle[k + 1];
    const i = edges.findIndex(([a, b]) => a === waitedFor && b === waiter);
    if (i >= 0) cycleEdges.add(i);
  }
  const loop = cycle.map((v) => names[v] ?? '?');
  const waits = loop.slice(0, -1).map((nm, k) => `${nm} waits for ${loop[k + 1]}`);
  // Left-over nodes the loop's arrows lead to wait behind it; any others are held up by another loop.
  const behindSet = new Set<number>();
  const frontier = [...cycle];
  while (frontier.length > 0) {
    const u = frontier.pop() ?? 0;
    for (const { to } of adj[u] ?? []) {
      if (position[to] === -1 && !cycle.includes(to) && !behindSet.has(to)) {
        behindSet.add(to);
        frontier.push(to);
      }
    }
  }
  const behind = names.filter((_, i) => behindSet.has(i));
  const other = names.filter((_, i) => position[i] === -1 && !cycle.includes(i) && !behindSet.has(i));
  const plural = (list: string[], one: string, many: string) => (list.length === 1 ? one : many);
  push(
    `The queue is empty, but only ${order.length} of ${n} nodes are placed. ${waits.join(', and ')}: a cycle, so no order exists.` +
      (behind.length > 0 ? ` ${listNames(behind)} ${plural(behind, 'waits', 'wait')} behind it.` : '') +
      (other.length > 0 ? ` ${listNames(other)} ${plural(other, 'is', 'are')} held up by another loop.` : ''),
    6,
    -1,
    -1,
    -1,
    true,
  );
  return { steps, result: null, resultText: `No order: ${loop.join(' waits for ')}.` };
}

// ---------------------------------------------------------------- algorithm

function parseStarts(text: string, names: string[]): Parsed<number[]> {
  const parts = text.split(/[\s,]+/).filter((p) => p !== '');
  if (parts.length === 0) return { ok: false, error: 'Start: enter at least one node.' };
  const starts: number[] = [];
  for (const p of parts) {
    const i = names.indexOf(p);
    if (i < 0) return { ok: false, error: `Start: "${p}" is not in the graph. Names are case sensitive.` };
    starts.push(i);
  }
  return { ok: true, value: starts };
}

const MODES = ['bfs', 'dfs', 'topo'] as const;

export const graphs: Algorithm<GraphInput, unknown> = {
  id: 'graphs',
  title: 'Graph search',
  fields: [
    {
      name: 'mode',
      label: 'Search',
      kind: 'select',
      options: [
        { value: 'bfs', label: 'Breadth-first: fewest edges from the start' },
        { value: 'dfs', label: 'Depth-first: connected components' },
        { value: 'topo', label: "Topological order: Kahn's algorithm" },
      ],
    },
    {
      name: 'edges',
      label: 'Links (comma separated)',
      kind: 'text',
      help: 'Like A-B, B-C. A name on its own is a node with no links. Names are 1 to 4 letters or digits; up to 8 nodes and 12 links.',
      showWhen: { field: 'mode', values: ['bfs', 'dfs'] },
    },
    { name: 'starts', label: 'Start from', kind: 'text', help: 'One name, or several separated by commas.', showWhen: { field: 'mode', values: ['bfs'] } },
    {
      name: 'arcs',
      label: 'Dependencies (comma separated)',
      kind: 'text',
      help: 'db>api means db comes before api: api needs db. Up to 8 nodes and 12 arrows.',
      showWhen: { field: 'mode', values: ['topo'] },
    },
  ],
  defaults: { mode: 'bfs', edges: 'A-B, A-C, B-D, C-D, D-E, F', starts: 'A', arcs: 'cfg>db, cfg>auth, auth>cart, db>cart, db>cat, cat>web, cart>web' },
  presets: [
    { label: 'BFS from A', values: { mode: 'bfs', edges: 'A-B, A-C, B-D, C-D, D-E, F', starts: 'A' } },
    { label: 'BFS from A and E', values: { mode: 'bfs', edges: 'A-B, A-C, B-D, C-D, D-E, F', starts: 'A, E' } },
    { label: 'Count components', values: { mode: 'dfs', edges: 'A-B, B-C, A-C, D-E, F' } },
    { label: 'Service start order', values: { mode: 'topo', arcs: 'cfg>db, cfg>auth, auth>cart, db>cart, db>cat, cat>web, cart>web' } },
    { label: 'A dependency cycle', values: { mode: 'topo', arcs: 'cfg>db, db>cart, cart>db, cart>web' } },
    { label: 'One node', values: { mode: 'bfs', edges: 'A', starts: 'A' } },
  ],
  parse(values): ParseResult<GraphInput> {
    const raw = values.mode ?? 'bfs';
    const mode: GraphMode = MODES.find((m) => m === raw) ?? 'bfs';
    const graph = parseGraph((mode === 'topo' ? values.arcs : values.edges) ?? '', mode === 'topo');
    if (!graph.ok) return fail(graph.error);
    const { names, edges } = graph.value;
    if (mode !== 'bfs') return ok({ mode, names, edges, starts: [] });
    const starts = parseStarts(values.starts ?? '', names);
    if (!starts.ok) return fail(starts.error);
    return ok({ mode, names, edges, starts: starts.value });
  },
  run(input) {
    if (input.mode === 'topo') return traceTopological(input);
    if (input.mode === 'dfs') return traceComponents(input);
    return traceBfs(input);
  },
  pseudocode(input) {
    if (input.mode === 'topo') return TOPO_CODE;
    if (input.mode === 'dfs') return DFS_CODE;
    return BFS_CODE;
  },
};
