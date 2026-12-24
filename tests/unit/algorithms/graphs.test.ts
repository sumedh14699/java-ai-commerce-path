import { describe, expect, it } from 'vitest';
import { graphs, parseGraph, traceBfs, traceComponents, traceTopological, type GraphInput } from '../../../src/lib/algorithms/graphs.ts';
import type { NodesPanel, SequencePanel, Trace } from '../../../src/lib/algorithms/types.ts';
import { randomInt, seededRandom } from './random.ts';
import { expectWellFormed } from './trace-checks.ts';

// Same graphs as GraphsTest.java, with nodes numbered in the order their names first appear.

function input(mode: GraphInput['mode'], text: string, starts = ''): GraphInput {
  const parsed = graphs.parse({ mode, edges: text, arcs: text, starts });
  if (!parsed.ok) throw new Error(parsed.error);
  return parsed.input;
}

const code = (mode: GraphInput['mode']) => graphs.pseudocode({ mode, names: [], edges: [], starts: [] }).length;
const SMALL = 'A-B, A-C, B-D, C-D, D-E, F';
const SERVICES = 'cfg>db, cfg>auth, auth>cart, db>cart, db>cat, cat>web, cart>web';

describe('parseGraph', () => {
  it('numbers nodes in order of first appearance and keeps isolated nodes', () => {
    const g = parseGraph(SMALL, false);
    if (!g.ok) throw new Error(g.error);
    expect(g.value.names).toEqual(['A', 'B', 'C', 'D', 'E', 'F']);
    expect(g.value.edges).toEqual([[0, 1], [0, 2], [1, 3], [2, 3], [3, 4]]);
    const s = parseGraph(SERVICES, true);
    if (!s.ok) throw new Error(s.error);
    expect(s.value.names).toEqual(['cfg', 'db', 'auth', 'cart', 'cat', 'web']);
  });

  it('rejects input the drawing cannot show clearly', () => {
    expect(parseGraph('', false).ok).toBe(false);
    expect(parseGraph('A-A', false).ok).toBe(false);
    expect(parseGraph('A-B, B-A', false).ok).toBe(false); // the same link twice
    expect(parseGraph('A>B, B>A', true).ok).toBe(true); // two arrows, opposite ways
    expect(parseGraph('A>B, A>B', true).ok).toBe(false);
    expect(parseGraph('A-B-C', false).ok).toBe(false);
    expect(parseGraph('A>B', false).ok).toBe(false); // wrong separator for the mode
    expect(parseGraph('toolong-B', false).ok).toBe(false);
    expect(parseGraph('A, B, C, D, E, F, G, H, I', false).ok).toBe(false);
    expect(parseGraph('A-B, A-C, A-D, A-E, A-F, A-G, A-H, B-C, B-D, B-E, B-F, B-G, B-H', false).ok).toBe(false);
    expect(graphs.parse({ mode: 'bfs', edges: SMALL, starts: 'Z' }).ok).toBe(false);
    expect(graphs.parse({ mode: 'bfs', edges: SMALL, starts: 'a' }).ok).toBe(false);
    expect(graphs.parse({ mode: 'bfs', edges: SMALL, starts: '' }).ok).toBe(false);
  });
});

describe('breadth-first search', () => {
  it('finds fewest edges from one or more starts', () => {
    expect(traceBfs(input('bfs', SMALL, 'A')).result).toEqual([0, 1, 1, 2, 3, -1]);
    expect(traceBfs(input('bfs', SMALL, 'A, E')).result).toEqual([0, 1, 1, 1, 0, -1]);
    expect(traceBfs(input('bfs', SMALL, 'A, A')).result).toEqual([0, 1, 1, 2, 3, -1]);
    expect(traceBfs(input('bfs', 'A', 'A')).result).toEqual([0]);
    expectWellFormed(traceBfs(input('bfs', SMALL, 'A')), code('bfs'));
  });

  it('marks a node when it is queued, so the queue never holds it twice', () => {
    const rand = seededRandom(97);
    for (let trial = 0; trial < 200; trial++) {
      const g = randomGraph(rand, false);
      const trace = traceBfs({ ...g, mode: 'bfs', starts: [randomInt(rand, g.names.length)] });
      for (const step of trace.steps) {
        const queue = step.panels.find((p): p is SequencePanel => p.kind === 'sequence');
        const names = (queue?.cells ?? []).map((c) => c.value);
        expect(new Set(names).size).toBe(names.length);
      }
    }
  });
});

describe('components', () => {
  it('numbers components in order of their first node', () => {
    const trace = traceComponents(input('dfs', 'A-B, B-C, A-C, D-E, F'));
    expect(trace.result).toEqual([0, 0, 0, 1, 1, 2]);
    expect(trace.steps.at(-1)?.text).toContain('3 in all');
    expectWellFormed(trace, code('dfs'));
  });

  it('goes deep first: it marks a node when popped, so the newest neighbour is followed first', () => {
    // A-B, B-C, A-C: popping A pushes B then C; C is popped next and reaches B, so B is reached from C.
    const trace = traceComponents(input('dfs', 'A-B, B-C, A-C'));
    const graph = trace.steps.at(-1)?.panels.find((p): p is NodesPanel => p.kind === 'nodes');
    const thick = (graph?.edges ?? []).filter((e) => e.state === 'found').map((e) => `${e.from}-${e.to}`);
    expect(thick).toEqual(['g1-g2', 'g0-g2']); // B-C and A-C, not the star A-B, A-C
    expect(trace.steps.filter((s) => s.text.includes('pushed twice'))).toHaveLength(1);
  });
});

describe('topological order', () => {
  it("orders services with Kahn's algorithm", () => {
    const trace = traceTopological(input('topo', SERVICES));
    expect(trace.result).toEqual([0, 1, 2, 4, 3, 5]); // cfg, db, auth, cat, cart, web
    expect(trace.resultText).toBe('Order: cfg, db, auth, cat, cart, web.');
    expectWellFormed(trace, code('topo'));
  });

  it('names the cycle that blocks an order', () => {
    const trace = traceTopological(input('topo', 'cfg>db, db>cart, cart>db, cart>web'));
    expect(trace.result).toBeNull();
    const last = trace.steps.at(-1);
    expect(last?.text).toContain('db waits for cart, and cart waits for db');
    expect(last?.text).toContain('web waits behind it');
    expect(last?.text).not.toContain('another loop');
    const graph = last?.panels.find((p): p is NodesPanel => p.kind === 'nodes');
    expect(graph?.nodes.map((n) => n.state)).toEqual(['done', 'removed', 'removed', 'muted']);
    expect(graph?.edges.map((e) => e.state)).toEqual(['muted', 'removed', 'removed', undefined]);
    expectWellFormed(trace, code('topo'));
  });

  it('does not call a second loop "behind" the first', () => {
    const text = traceTopological(input('topo', 'a>b, b>a, c>d, d>c, b>e')).steps.at(-1)?.text ?? '';
    expect(text).toContain('a waits for b, and b waits for a');
    expect(text).toContain('e waits behind it.');
    expect(text).toContain('c and d are held up by another loop.');
  });

  it('handles nodes with no arrows', () => {
    expect(traceTopological(input('topo', 'a, b')).result).toEqual([0, 1]);
  });
});

describe('agrees with independent references on random graphs', () => {
  it('breadth-first distances match trying every path', () => {
    const rand = seededRandom(101);
    for (let trial = 0; trial < 300; trial++) {
      const g = randomGraph(rand, false);
      const start = randomInt(rand, g.names.length);
      const trace = traceBfs({ ...g, mode: 'bfs', starts: [start] });
      const adj = neighbours(g, false);
      expect(trace.result).toEqual(g.names.map((_, t) => everyPath(adj, start, t)));
      if (trial % 30 === 0) expectWellFormed(trace, code('bfs'));
    }
  });

  it('components match reachability', () => {
    const rand = seededRandom(103);
    for (let trial = 0; trial < 300; trial++) {
      const g = randomGraph(rand, false);
      const comp = traceComponents({ ...g, mode: 'dfs', starts: [] }).result;
      const adj = neighbours(g, false);
      for (let u = 0; u < g.names.length; u++) {
        for (let v = 0; v < g.names.length; v++) expect(comp[u] === comp[v]).toBe(everyPath(adj, u, v) >= 0);
      }
    }
  });

  it('a topological order exists exactly when there is no cycle', () => {
    const rand = seededRandom(107);
    let orders = 0;
    for (let trial = 0; trial < 400; trial++) {
      const g = randomGraph(rand, true);
      const trace: Trace<number[] | null> = traceTopological({ ...g, mode: 'topo', starts: [] });
      expect(trace.result !== null).toBe(!hasCycle(neighbours(g, true)));
      if (trace.result !== null) {
        orders++;
        const pos = new Map(trace.result.map((v, i) => [v, i]));
        expect(pos.size).toBe(g.names.length);
        for (const [a, b] of g.edges) expect(pos.get(a)).toBeLessThan(pos.get(b) ?? -1);
      } else {
        // The loop it draws is real: the dashed arrows join the dashed nodes in one ring,
        // each with exactly one such arrow in and one out.
        const graph = trace.steps.at(-1)?.panels.find((p): p is NodesPanel => p.kind === 'nodes');
        const ring = new Set((graph?.nodes ?? []).filter((n) => n.state === 'removed').map((n) => n.id));
        const arrows = (graph?.edges ?? []).filter((e) => e.state === 'removed');
        expect(ring.size).toBeGreaterThanOrEqual(2);
        expect(arrows).toHaveLength(ring.size);
        for (const id of ring) {
          expect(arrows.filter((e) => e.from === id)).toHaveLength(1);
          expect(arrows.filter((e) => e.to === id)).toHaveLength(1);
        }
        const next = new Map(arrows.map((e) => [e.from, e.to]));
        let at = [...ring][0] ?? '';
        for (let k = 0; k < ring.size; k++) at = next.get(at) ?? '';
        expect(at).toBe([...ring][0]); // one ring, not several
        const seen = new Set<string>();
        for (let k = 0, v = at; k < ring.size; k++, v = next.get(v) ?? '') seen.add(v);
        expect(seen.size).toBe(ring.size);
      }
      if (trial % 40 === 0) expectWellFormed(trace, code('topo'));
    }
    expect(orders).toBeGreaterThan(50);
    expect(orders).toBeLessThan(350);
  });
});

describe('algorithm', () => {
  it('runs every preset', () => {
    for (const preset of graphs.presets) {
      const parsed = graphs.parse({ ...graphs.defaults, ...preset.values });
      if (!parsed.ok) throw new Error(`${preset.label}: ${parsed.error}`);
      expectWellFormed(graphs.run(parsed.input), graphs.pseudocode(parsed.input).length);
    }
  });

  it('puts notes under the nodes in the lower half, where arrows arrive from above', () => {
    const trace = traceBfs(input('bfs', SMALL, 'A'));
    const graph = trace.steps[0]?.panels.find((p): p is NodesPanel => p.kind === 'nodes');
    for (const n of graph?.nodes ?? []) expect(n.noteBelow === true).toBe(n.y > 0);
  });
});

// ---------------------------------------------------------------- references

const NAMES = ['A', 'B', 'C', 'D', 'E', 'F', 'G', 'H'];

/** A random graph the parser would accept: no self loops, no repeated links. */
function randomGraph(rand: () => number, directed: boolean): Omit<GraphInput, 'mode' | 'starts'> {
  const n = 1 + randomInt(rand, 8);
  const names = NAMES.slice(0, n);
  const edges: Array<[number, number]> = [];
  const seen = new Set<string>();
  const count = randomInt(rand, 13);
  for (let k = 0; k < count; k++) {
    const a = randomInt(rand, n);
    const b = randomInt(rand, n);
    const key = directed || a < b ? `${a}>${b}` : `${b}>${a}`;
    if (a === b || seen.has(key)) continue;
    seen.add(key);
    edges.push([a, b]);
  }
  return { names, edges };
}

function neighbours(g: Omit<GraphInput, 'mode' | 'starts'>, directed: boolean): number[][] {
  const adj: number[][] = g.names.map(() => []);
  for (const [a, b] of g.edges) {
    adj[a]?.push(b);
    if (!directed) adj[b]?.push(a);
  }
  return adj;
}

/** Fewest edges by trying every path that does not repeat a node; -1 if none. */
function everyPath(adj: number[][], from: number, to: number, onPath = new Set<number>()): number {
  if (from === to) return 0;
  onPath.add(from);
  let best = -1;
  for (const next of adj[from] ?? []) {
    if (onPath.has(next)) continue;
    const rest = everyPath(adj, next, to, onPath);
    if (rest >= 0 && (best < 0 || rest + 1 < best)) best = rest + 1;
  }
  onPath.delete(from);
  return best;
}

function hasCycle(adj: number[][]): boolean {
  const state = adj.map(() => 0);
  const visit = (v: number): boolean => {
    state[v] = 1;
    for (const w of adj[v] ?? []) if (state[w] === 1 || (state[w] === 0 && visit(w))) return true;
    state[v] = 2;
    return false;
  };
  return adj.some((_, v) => state[v] === 0 && visit(v));
}
