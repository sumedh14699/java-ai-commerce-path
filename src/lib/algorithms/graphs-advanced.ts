/**
 * Weighted graphs, two ways, on one drawing whose nodes never move (they sit on a circle):
 *  - dijkstra: cheapest paths from a start, with a distance table and a priority queue
 *  - kruskal:  a minimum spanning tree, cheapest links first, with union-find sets
 *
 * Mirrors examples/.../dsa/advancedgraphs/ShortestPaths.java, UnionFind.java and SpanningTree.java.
 * Nodes are numbered in the order their names first appear, as in the Java tests.
 */
import { circle, listNames, NODE_NAME, placeEdgeLabels } from './graph-common.ts';
import { fail, ok } from './input.ts';
import type { Algorithm, Cell, CellState, GraphEdge, GraphNode, Panel, ParseResult, Step, Trace } from './types.ts';

export type WeightedMode = 'dijkstra' | 'kruskal';

export interface WeightedInput {
  mode: WeightedMode;
  names: string[];
  /** [a, b, cost]: a two-way link. */
  edges: Array<[number, number, number]>;
  start: number;
}

const MAX_NODES = 7;
const MAX_EDGES = 12;
const MAX_WEIGHT = 99;
const LINK = /^([A-Za-z0-9]{1,4})\s*-\s*([A-Za-z0-9]{1,4})\s+(\d{1,3})$/;

type Parsed<T> = { ok: true; value: T } | { ok: false; error: string };

/** "A-B 4, A-C 1, F" -> names in order of first appearance, and weighted links. */
export function parseWeighted(text: string): Parsed<{ names: string[]; edges: Array<[number, number, number]> }> {
  const names: string[] = [];
  const indexOf = (name: string): number => {
    const at = names.indexOf(name);
    if (at >= 0) return at;
    names.push(name);
    return names.length - 1;
  };
  const edges: Array<[number, number, number]> = [];
  const seen = new Map<string, string>();
  for (const token of text.split(',').map((t) => t.trim()).filter((t) => t !== '')) {
    if (NODE_NAME.test(token)) {
      indexOf(token);
      continue;
    }
    const m = LINK.exec(token);
    if (!m) return { ok: false, error: `"${token}" is not a link. Write it like A-B 4: two names of 1 to 4 letters or digits, then the cost.` };
    const [, from = '', to = '', w = '0'] = m;
    const cost = Number(w);
    if (cost > MAX_WEIGHT) return { ok: false, error: `"${token}": keep costs from 0 to ${MAX_WEIGHT}.` };
    if (from === to) return { ok: false, error: `"${token}": a node cannot link to itself in this drawing.` };
    const key = from < to ? `${from}-${to}` : `${to}-${from}`;
    const earlier = seen.get(key);
    if (earlier !== undefined) return { ok: false, error: `"${token}" repeats ${earlier}. List each link once.` };
    seen.set(key, token);
    edges.push([indexOf(from), indexOf(to), cost]);
  }
  if (names.length === 0) return { ok: false, error: 'Enter at least one node.' };
  if (names.length > MAX_NODES) return { ok: false, error: `Use at most ${MAX_NODES} nodes, so the drawing stays readable.` };
  if (edges.length > MAX_EDGES) return { ok: false, error: `Use at most ${MAX_EDGES} links.` };
  return { ok: true, value: { names, edges } };
}

interface View {
  nodes: CellState[];
  notes: string[];
  edges: CellState[];
}

function graphPanel(input: WeightedInput, view: View): Panel {
  const at = circle(input.names.length);
  const nodes: GraphNode[] = input.names.map((name, i) => {
    const p = at[i] ?? { x: 0, y: 0 };
    const node: GraphNode = { id: `w${i}`, label: name, x: p.x, y: p.y, state: view.nodes[i] ?? 'default' };
    const note = view.notes[i];
    if (note) node.note = note;
    if (p.y > 0) node.noteBelow = true;
    return node;
  });
  const labelAt = placeEdgeLabels(at, input.edges.map(([a, b]): [number, number] => [a, b]));
  const edges: GraphEdge[] = input.edges.map(([a, b, w], i) => {
    const edge: GraphEdge = { from: `w${a}`, to: `w${b}`, label: String(w) };
    const spot = labelAt[i] ?? 0.5;
    if (spot !== 0.5) edge.labelAt = spot;
    const state = view.edges[i];
    if (state && state !== 'default') edge.state = state;
    return edge;
  });
  return { kind: 'nodes', title: 'Graph (numbers on links are costs)', nodes, edges };
}

const linkText = (input: WeightedInput, i: number) => {
  const [a, b, w] = input.edges[i] ?? [0, 0, 0];
  return `${input.names[a]}-${input.names[b]} ${w}`;
};

// ---------------------------------------------------------------- dijkstra

const DIJKSTRA_CODE = [
  'dist[all] = ∞; dist[s] = 0; queue.add((0, s))',
  'while queue is not empty:',
  '    (d, u) = queue.poll()                    // smallest distance first',
  '    if d > dist[u]: continue                 // stale entry',
  '    for each link u - v with cost w:         // u is settled',
  '        if dist[u] + w >= dist[v]: continue',
  '        dist[v] = dist[u] + w; prev[v] = u; queue.add((dist[v], v))',
];

export interface DijkstraResult {
  dist: Array<number | null>;
  prev: number[];
}

export function traceDijkstra(input: WeightedInput): Trace<DijkstraResult> {
  const { names, edges, start } = input;
  const adj: Array<Array<{ to: number; w: number; edge: number }>> = names.map(() => []);
  edges.forEach(([a, b, w], edge) => {
    adj[a]?.push({ to: b, w, edge });
    adj[b]?.push({ to: a, w, edge });
  });
  const dist: Array<number | null> = names.map(() => null); // null is ∞
  const prev = names.map(() => -1);
  const prevEdge = names.map(() => -1);
  const settled = names.map(() => false);
  let seq = 0;
  const queue: Array<{ d: number; v: number; seq: number }> = [];
  const add = (d: number, v: number) => {
    queue.push({ d, v, seq: seq++ });
    queue.sort((x, y) => x.d - y.d || x.seq - y.seq);
  };
  const steps: Step[] = [];
  const show = (d: number | null) => (d === null ? '∞' : String(d));
  const push = (text: string, line: number, current: number, checking = -1, edge = -1, updated = -1, finished = false) => {
    const tree = new Set(prevEdge.filter((e) => e >= 0));
    const view: View = {
      nodes: names.map((_, i): CellState => {
        if (finished) return dist[i] === null ? 'muted' : 'found';
        if (i === checking) return 'compare';
        if (i === current) return 'active';
        if (settled[i]) return 'done';
        if (dist[i] !== null) return 'window';
        return 'default';
      }),
      notes: dist.map((d) => (d === null ? '' : `d=${d}`)),
      edges: edges.map((_, i): CellState => (i === edge ? 'active' : tree.has(i) ? 'found' : 'default')),
    };
    const cellState = (i: number): CellState => (i === updated ? 'found' : i === current ? 'active' : i === checking ? 'compare' : settled[i] ? 'done' : 'default');
    steps.push({
      text,
      line,
      panels: [
        graphPanel(input, view),
        {
          kind: 'table',
          title: 'Distance table',
          corner: 'node',
          columns: [...names],
          rows: [
            { header: 'dist', cells: names.map((_, i): Cell => ({ value: show(dist[i] ?? null), state: cellState(i) })) },
            { header: 'via', cells: names.map((_, i): Cell => ({ value: prev[i] === -1 ? '–' : (names[prev[i] ?? 0] ?? '?'), state: cellState(i) })) },
          ],
        },
        {
          kind: 'sequence',
          title: 'Priority queue (smallest first)',
          cells: queue.map((q): Cell => ({ value: `${names[q.v]} ${q.d}`, state: q.d > (dist[q.v] ?? Infinity) ? 'muted' : 'default' })),
          emptyText: 'Empty',
        },
      ],
    });
  };

  dist[start] = 0;
  add(0, start);
  push(`Every distance starts at ∞, except ${names[start]} at 0. Put (${names[start]}, 0) in the priority queue.`, 0, -1);
  while (queue.length > 0) {
    const top = queue.shift() ?? { d: 0, v: 0, seq: 0 };
    const u = top.v;
    const uName = names[u] ?? '?';
    if (top.d > (dist[u] ?? Infinity)) {
      push(`Take (${uName}, ${top.d}). ${uName} was settled at ${dist[u]} already, so this entry is stale: skip it.`, 3, u);
      continue;
    }
    settled[u] = true;
    push(
      `Take (${uName}, ${top.d}), the smallest in the queue. ${uName} is settled at ${top.d}: any other route would have to pass a node still waiting, which is at least ${top.d} away, and no cost is negative.`,
      2,
      u,
    );
    for (const { to: v, w, edge } of adj[u] ?? []) {
      const vName = names[v] ?? '?';
      const d = top.d + w;
      const old = dist[v] ?? null;
      if (old !== null && d >= old) {
        push(`${uName}-${vName} costs ${w}: ${top.d} + ${w} = ${d}, which is not less than ${old}. Keep ${vName} as it is.`, 5, u, v, edge);
        continue;
      }
      dist[v] = d;
      prev[v] = u;
      prevEdge[v] = edge;
      add(d, v);
      push(`${uName}-${vName} costs ${w}: ${top.d} + ${w} = ${d}, less than ${show(old)}. Update ${vName} to ${d}, via ${uName}, and add (${vName}, ${d}) to the queue.`, 6, u, v, edge, v);
    }
  }
  const reached = names.map((nm, i) => (dist[i] === null ? '' : `${nm} ${dist[i]}`)).filter((t) => t !== '');
  const missed = names.filter((_, i) => dist[i] === null);
  push(
    `The queue is empty. Cheapest costs from ${names[start]}: ${reached.join(', ')}.${missed.length > 0 ? ` ${listNames(missed)} cannot be reached.` : ''} The thick links form the cheapest routes.`,
    1,
    -1,
    -1,
    -1,
    -1,
    true,
  );
  return {
    steps,
    result: { dist: [...dist], prev: [...prev] },
    resultText: `Cheapest costs: ${names.map((nm, i) => `${nm} ${dist[i] === null ? 'unreachable' : dist[i]}`).join(', ')}.`,
  };
}

// ---------------------------------------------------------------- kruskal

const KRUSKAL_CODE = [
  'sort links by cost; every node starts in a set of its own',
  'for each link a - b, cheapest first:',
  '    if tree has n - 1 links: stop',
  '    if find(a) == find(b): continue          // joined already: it would close a cycle',
  '    union(a, b); tree.add(link)',
];

export interface KruskalResult {
  /** Indexes into the input links, in the order they were kept; null if the graph is not connected. */
  links: number[] | null;
  total: number;
}

export function traceKruskal(input: WeightedInput): Trace<KruskalResult> {
  const { names, edges } = input;
  const n = names.length;
  const order = edges.map((_, i) => i).sort((x, y) => {
    const [ax, bx, wx] = edges[x] ?? [0, 0, 0];
    const [ay, by, wy] = edges[y] ?? [0, 0, 0];
    return wx - wy || ax - ay || bx - by;
  });
  // Union-find exactly as UnionFind.java: union by size, path halving in find.
  const parent = names.map((_, i) => i);
  const size = names.map(() => 1);
  const find = (x: number): number => {
    let at = x;
    while (parent[at] !== at) {
      parent[at] = parent[parent[at] ?? at] ?? at;
      at = parent[at] ?? at;
    }
    return at;
  };
  let sets = n;
  /** The second half of UnionFind.union, given the two roots it found: hang the smaller tree under the larger. */
  const joinRoots = (ra: number, rb: number): void => {
    const [big, small] = (size[ra] ?? 0) < (size[rb] ?? 0) ? [rb, ra] : [ra, rb];
    parent[small] = big;
    size[big] = (size[big] ?? 0) + (size[small] ?? 0);
    sets--;
  };
  const kept: number[] = [];
  const skipped = new Set<number>();
  let total = 0;
  const steps: Step[] = [];
  const push = (text: string, line: number, current: number, stopped = false, finished = false) => {
    const [ca, cb] = current >= 0 ? (edges[current] ?? [-1, -1]) : [-1, -1];
    const keptSet = new Set(kept);
    const view: View = {
      nodes: names.map((_, i): CellState => {
        if (finished) return sets <= 1 ? 'found' : 'default';
        if (i === ca || i === cb) return 'compare';
        return 'default';
      }),
      notes: [],
      edges: edges.map((_, i): CellState => (i === current ? 'active' : keptSet.has(i) ? 'found' : skipped.has(i) ? 'removed' : stopped || finished ? 'muted' : 'default')),
    };
    steps.push({
      text,
      line,
      panels: [
        graphPanel(input, view),
        {
          kind: 'sequence',
          title: 'Links, cheapest first',
          cells: order.map((i): Cell => ({
            value: linkText(input, i),
            state: i === current ? 'active' : keptSet.has(i) ? 'found' : skipped.has(i) ? 'removed' : stopped || finished ? 'muted' : 'default',
          })),
          emptyText: 'No links',
        },
        {
          kind: 'table',
          title: 'Sets (union-find)',
          corner: 'node',
          columns: [...names],
          rows: [{ header: 'parent', cells: names.map((_, i): Cell => ({ value: names[parent[i] ?? i] ?? '?', state: parent[i] === i ? 'window' : 'default' })) }],
        },
        {
          kind: 'vars',
          title: 'Tree so far',
          vars: [
            { name: 'links kept', value: `${kept.length} of ${Math.max(0, n - 1)}` },
            { name: 'total cost', value: String(total) },
          ],
        },
      ],
    });
  };

  push(
    order.length === 0
      ? 'There are no links to sort. Every node starts in a set of its own: its parent is itself.'
      : `Sort the links by cost: ${order.map((i) => linkText(input, i)).join(', ')}. Every node starts in a set of its own: its parent is itself.`,
    0,
    -1,
  );
  for (const i of order) {
    if (kept.length === n - 1) {
      push(`${kept.length} link${kept.length === 1 ? '' : 's'} already join all ${n} nodes: a tree on ${n} nodes has ${n - 1}. Stop; the rest are not needed.`, 2, -1, true);
      break;
    }
    const [a, b, w] = edges[i] ?? [0, 0, 0];
    const [aName, bName] = [names[a] ?? '?', names[b] ?? '?'];
    const ra = find(a);
    const rb = find(b);
    if (ra === rb) {
      skipped.add(i);
      push(`${aName}-${bName} costs ${w}, but ${aName} and ${bName} are in the same set already (its root is ${names[ra]}). Adding it would close a cycle: skip it.`, 3, i);
      continue;
    }
    joinRoots(ra, rb);
    kept.push(i);
    total += w;
    push(`${aName}-${bName} costs ${w}. ${aName} and ${bName} are in different sets (roots ${names[ra]} and ${names[rb]}), so keep the link and join the sets. Total so far: ${total}.`, 4, i);
  }
  const connected = sets <= 1;
  const keptText = kept.map((i) => linkText(input, i)).join(', ');
  push(
    connected
      ? `Every node is joined with ${kept.length} link${kept.length === 1 ? '' : 's'}${keptText ? `: ${keptText}` : ''}. Total cost ${total}, the least possible.`
      : `The links run out with ${sets} separate parts left, so no tree joins every node. ${kept.length} link${kept.length === 1 ? '' : 's'} kept, costing ${total}.`,
    1,
    -1,
    false,
    true,
  );
  return {
    steps,
    result: { links: connected ? [...kept] : null, total },
    resultText: connected ? `Minimum spanning tree: ${keptText || 'no links needed'}. Total ${total}.` : `Not connected: ${sets} parts.`,
  };
}

// ---------------------------------------------------------------- algorithm

const MODES = ['dijkstra', 'kruskal'] as const;

export const graphsAdvanced: Algorithm<WeightedInput, unknown> = {
  id: 'graphs-advanced',
  title: 'Weighted graphs',
  fields: [
    {
      name: 'mode',
      label: 'Algorithm',
      kind: 'select',
      options: [
        { value: 'dijkstra', label: "Dijkstra: cheapest paths from a start" },
        { value: 'kruskal', label: "Kruskal: minimum spanning tree" },
      ],
    },
    {
      name: 'links',
      label: 'Links with costs (comma separated)',
      kind: 'text',
      help: 'Like A-B 4: two names and the cost, from 0 to 99. A name on its own is a node with no links. Up to 7 nodes and 12 links.',
    },
    { name: 'start', label: 'Start from', kind: 'text', help: 'One name from the graph.', showWhen: { field: 'mode', values: ['dijkstra'] } },
  ],
  defaults: { mode: 'dijkstra', links: 'A-B 4, A-C 1, C-B 2, B-D 5, C-D 8, D-E 3, F', start: 'A' },
  presets: [
    { label: 'Dijkstra from A', values: { mode: 'dijkstra', links: 'A-B 4, A-C 1, C-B 2, B-D 5, C-D 8, D-E 3, F', start: 'A' } },
    { label: 'Fewer links, higher cost', values: { mode: 'dijkstra', links: 'A-D 9, A-B 1, B-C 1, C-D 1', start: 'A' } },
    { label: 'Kruskal: cheapest network', values: { mode: 'kruskal', links: 'A-B 4, A-C 1, C-B 2, B-D 5, C-D 8, D-E 3, B-E 7' } },
    { label: 'Kruskal: two parts', values: { mode: 'kruskal', links: 'A-B 2, B-C 3, A-C 1, D-E 4' } },
    { label: 'One node', values: { mode: 'dijkstra', links: 'A', start: 'A' } },
  ],
  parse(values): ParseResult<WeightedInput> {
    const raw = values.mode ?? 'dijkstra';
    const mode: WeightedMode = MODES.find((m) => m === raw) ?? 'dijkstra';
    const graph = parseWeighted(values.links ?? '');
    if (!graph.ok) return fail(graph.error);
    const { names, edges } = graph.value;
    if (mode === 'kruskal') return ok({ mode, names, edges, start: 0 });
    const name = (values.start ?? '').trim();
    const start = names.indexOf(name);
    if (name === '') return fail('Start: enter a node name.');
    if (start < 0) return fail(`Start: "${name}" is not in the graph. Names are case sensitive.`);
    return ok({ mode, names, edges, start });
  },
  run(input) {
    return input.mode === 'kruskal' ? traceKruskal(input) : traceDijkstra(input);
  },
  pseudocode(input) {
    return input.mode === 'kruskal' ? KRUSKAL_CODE : DIJKSTRA_CODE;
  },
};
