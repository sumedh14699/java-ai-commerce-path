import { describe, expect, it } from 'vitest';
import { graphsAdvanced, parseWeighted, traceDijkstra, traceKruskal, type WeightedInput } from '../../../src/lib/algorithms/graphs-advanced.ts';
import { randomInt, seededRandom } from './random.ts';
import { expectWellFormed } from './trace-checks.ts';

// Same graphs as ShortestPathsTest.java and SpanningTreeTest.java, nodes numbered by first appearance.

function input(mode: WeightedInput['mode'], links: string, start = 'A'): WeightedInput {
  const parsed = graphsAdvanced.parse({ mode, links, start });
  if (!parsed.ok) throw new Error(parsed.error);
  return parsed.input;
}

const code = (mode: WeightedInput['mode']) => graphsAdvanced.pseudocode({ mode, names: [], edges: [], start: 0 }).length;
const ROADS = 'A-B 4, A-C 1, C-B 2, B-D 5, C-D 8, D-E 3, F';
const NETWORK = 'A-B 4, A-C 1, C-B 2, B-D 5, C-D 8, D-E 3, B-E 7';

describe('parseWeighted', () => {
  it('reads links with costs and lone nodes', () => {
    const g = parseWeighted(ROADS);
    if (!g.ok) throw new Error(g.error);
    expect(g.value.names).toEqual(['A', 'B', 'C', 'D', 'E', 'F']);
    expect(g.value.edges).toEqual([[0, 1, 4], [0, 2, 1], [2, 1, 2], [1, 3, 5], [2, 3, 8], [3, 4, 3]]);
  });

  it('rejects input the drawing cannot show clearly', () => {
    for (const bad of ['', 'A-B', 'A-B x', 'A-B 100', 'A-A 3', 'A-B 1, B-A 2', 'toolong-B 1', 'A, B, C, D, E, F, G, H']) {
      expect(parseWeighted(bad).ok, bad).toBe(false);
    }
    expect(parseWeighted('A-B 0').ok).toBe(true);
    expect(graphsAdvanced.parse({ mode: 'dijkstra', links: ROADS, start: 'Z' }).ok).toBe(false);
    expect(graphsAdvanced.parse({ mode: 'dijkstra', links: ROADS, start: '' }).ok).toBe(false);
  });
});

describe('dijkstra', () => {
  it('finds the cheapest costs and the node before each on its route', () => {
    const trace = traceDijkstra(input('dijkstra', ROADS));
    expect(trace.result.dist).toEqual([0, 3, 1, 8, 11, null]);
    expect(trace.result.prev).toEqual([-1, 2, 0, 1, 3, -1]); // B via C, C via A, D via B, E via D
    // (B, 4) and (D, 9) were queued before cheaper routes were found, and come out stale.
    expect(trace.steps.filter((s) => s.line === 3).map((s) => s.text.split(')')[0])).toEqual(['Take (B, 4', 'Take (D, 9']);
    expectWellFormed(trace, code('dijkstra'));
  });

  it('prefers a cheaper route with more links', () => {
    const trace = traceDijkstra(input('dijkstra', 'A-D 9, A-B 1, B-C 1, C-D 1'));
    expect(trace.result.dist).toEqual([0, 3, 1, 2]); // A, D, B, C
  });

  it('handles one node', () => {
    expect(traceDijkstra(input('dijkstra', 'A')).result.dist).toEqual([0]);
  });

  it('agrees with relaxing every link on random graphs', () => {
    const rand = seededRandom(139);
    for (let trial = 0; trial < 400; trial++) {
      const g = randomWeighted(rand);
      const start = randomInt(rand, g.names.length);
      const { dist, prev } = traceDijkstra({ ...g, mode: 'dijkstra', start }).result;
      expect(dist).toEqual(bellmanFord(g.names.length, g.edges, start));
      dist.forEach((d, v) => {
        if (d === null || v === start) return;
        const p = prev[v] ?? -1;
        const w = g.edges.find(([a, b]) => (a === p && b === v) || (a === v && b === p))?.[2];
        expect(w, `link ${p}-${v}`).toBeDefined();
        expect((dist[p] ?? NaN) + (w ?? NaN)).toBe(d);
      });
      if (trial % 40 === 0) expectWellFormed(traceDijkstra({ ...g, mode: 'dijkstra', start }), code('dijkstra'));
    }
  });
});

describe('kruskal', () => {
  it('keeps the cheapest links that do not close a cycle, then stops', () => {
    const trace = traceKruskal(input('kruskal', NETWORK));
    expect(trace.result).toEqual({ links: [1, 2, 5, 3], total: 11 }); // A-C, C-B, D-E, B-D
    expect(trace.steps.filter((s) => s.line === 3).map((s) => s.text.split(' ')[0])).toEqual(['A-B']);
    expect(trace.steps.some((s) => s.line === 2)).toBe(true); // stops before B-E and C-D
    expectWellFormed(trace, code('kruskal'));
  });

  it('reports a graph that cannot be joined', () => {
    const trace = traceKruskal(input('kruskal', 'A-B 2, B-C 3, A-C 1, D-E 4'));
    expect(trace.result.links).toBeNull();
    expect(trace.steps.at(-1)?.text).toContain('2 separate parts');
    expect(traceKruskal(input('kruskal', 'A')).result).toEqual({ links: [], total: 0 });
  });

  it('agrees with trying every choice of links on random graphs', () => {
    const rand = seededRandom(149);
    for (let trial = 0; trial < 300; trial++) {
      const g = randomWeighted(rand, 6, 9);
      const { links, total } = traceKruskal({ ...g, mode: 'kruskal', start: 0 }).result;
      const best = cheapestTree(g.names.length, g.edges);
      expect(links === null ? null : total).toBe(best);
      if (links !== null) expect(links).toHaveLength(g.names.length - 1);
    }
  });
});

describe('algorithm', () => {
  it('runs every preset', () => {
    for (const preset of graphsAdvanced.presets) {
      const parsed = graphsAdvanced.parse({ ...graphsAdvanced.defaults, ...preset.values });
      if (!parsed.ok) throw new Error(`${preset.label}: ${parsed.error}`);
      expectWellFormed(graphsAdvanced.run(parsed.input), graphsAdvanced.pseudocode(parsed.input).length);
    }
  });
});

// ---------------------------------------------------------------- references

const NAMES = ['A', 'B', 'C', 'D', 'E', 'F', 'G'];

function randomWeighted(rand: () => number, maxNodes = 7, maxLinks = 12): Omit<WeightedInput, 'mode' | 'start'> {
  const n = 1 + randomInt(rand, maxNodes);
  const edges: Array<[number, number, number]> = [];
  const seen = new Set<string>();
  const count = randomInt(rand, maxLinks + 1);
  for (let k = 0; k < count; k++) {
    const a = randomInt(rand, n);
    const b = randomInt(rand, n);
    const key = a < b ? `${a}-${b}` : `${b}-${a}`;
    if (a === b || seen.has(key)) continue;
    seen.add(key);
    edges.push([a, b, randomInt(rand, 20)]);
  }
  return { names: NAMES.slice(0, n), edges };
}

function bellmanFord(n: number, edges: Array<[number, number, number]>, start: number): Array<number | null> {
  const dist: Array<number | null> = Array.from({ length: n }, () => null);
  dist[start] = 0;
  for (let round = 1; round < n; round++) {
    for (const [a, b, w] of edges) {
      for (const [u, v] of [[a, b], [b, a]] as const) {
        const du = dist[u] ?? null;
        const dv = dist[v] ?? null;
        if (du !== null && (dv === null || du + w < dv)) dist[v] = du + w;
      }
    }
  }
  return dist;
}

/** The cheapest total over every set of n - 1 links that joins all nodes; null if none does. */
function cheapestTree(n: number, edges: Array<[number, number, number]>): number | null {
  if (n <= 1) return 0;
  let best: number | null = null;
  for (let mask = 0; mask < 1 << edges.length; mask++) {
    let bits = 0;
    for (let m = mask; m; m &= m - 1) bits++;
    if (bits !== n - 1) continue;
    const label = Array.from({ length: n }, (_, i) => i);
    let total = 0;
    edges.forEach(([a, b, w], i) => {
      if (!(mask & (1 << i))) return;
      total += w;
      const from = label[b];
      for (let k = 0; k < n; k++) if (label[k] === from) label[k] = label[a] ?? 0;
    });
    if (new Set(label).size === 1 && (best === null || total < best)) best = total;
  }
  return best;
}
