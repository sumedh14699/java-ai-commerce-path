import { describe, expect, it } from 'vitest';
import { graphsAdvanced } from '../../../src/lib/algorithms/graphs-advanced.ts';
import { circle, edgeLabelPoint, placeEdgeLabels } from '../../../src/lib/algorithms/graph-common.ts';
import type { NodesPanel } from '../../../src/lib/algorithms/types.ts';
import { randomInt, seededRandom } from './random.ts';

/** The label points exactly as NodesView draws them, from the first step of a real trace. */
function labelPoints(links: string) {
  const parsed = graphsAdvanced.parse({ mode: 'dijkstra', links, start: 'A' });
  if (!parsed.ok) throw new Error(parsed.error);
  const panel = graphsAdvanced.run(parsed.input).steps[0]?.panels.find((p): p is NodesPanel => p.kind === 'nodes');
  if (!panel) throw new Error('no graph panel');
  const at = new Map(panel.nodes.map((n) => [n.id, n]));
  const labels = panel.edges.map((e) => {
    const a = at.get(e.from);
    const b = at.get(e.to);
    if (!a || !b) throw new Error('edge to a missing node');
    return edgeLabelPoint(a, b, e.labelAt);
  });
  return { labels, nodes: panel.nodes };
}

function closestPair(points: Array<{ x: number; y: number }>): number {
  let best = Infinity;
  points.forEach((p, i) => points.slice(i + 1).forEach((q) => (best = Math.min(best, Math.hypot(p.x - q.x, p.y - q.y)))));
  return best;
}

describe('edge labels', () => {
  it('moves the labels of crossing diameters apart', () => {
    // On a 4-node circle, A-C and B-D are both diameters: their middles are the same point.
    const at = placeEdgeLabels(circle(4), [[0, 2], [1, 3]]);
    expect(at[0]).toBe(0.5);
    expect(at[1]).not.toBe(0.5);
    const { labels } = labelPoints('A-C 1, B-D 2');
    expect(closestPair(labels)).toBeGreaterThanOrEqual(14);
  });

  it('never puts two labels on top of each other, or a label on a node, on random graphs', () => {
    const rand = seededRandom(42);
    const names = ['A', 'B', 'C', 'D', 'E', 'F', 'G'];
    for (let run = 0; run < 400; run++) {
      const n = 4 + randomInt(rand, 4);
      const pairs: Array<[number, number]> = [];
      for (let a = 0; a < n; a++) for (let b = a + 1; b < n; b++) pairs.push([a, b]);
      // Shuffle, then keep up to 12 links, always naming every node.
      for (let i = pairs.length - 1; i > 0; i--) {
        const j = randomInt(rand, i + 1);
        [pairs[i], pairs[j]] = [pairs[j] as [number, number], pairs[i] as [number, number]];
      }
      const count = Math.min(12, 1 + randomInt(rand, pairs.length));
      const links = pairs.slice(0, count).map(([a, b]) => `${names[a]}-${names[b]} ${1 + randomInt(rand, 99)}`);
      const lone = names.slice(0, n);
      const text = [...links, ...lone].join(', ');
      const { labels, nodes } = labelPoints(text);
      expect(closestPair(labels), text).toBeGreaterThanOrEqual(14);
      for (const p of labels) {
        for (const node of nodes) expect(Math.hypot(p.x - node.x, p.y + 5 - node.y), text).toBeGreaterThanOrEqual(22);
      }
    }
  });
});
