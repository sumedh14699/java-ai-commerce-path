/** Small pieces shared by the graph visualizers. */

/** Node names: short enough to fit inside a node circle. */
export const NODE_NAME = /^[A-Za-z0-9]{1,4}$/;

/** Fixed positions on a circle, starting at the top and going clockwise. Nodes never move while you step. */
export function circle(n: number): Array<{ x: number; y: number }> {
  if (n === 1) return [{ x: 0, y: 0 }];
  // Big enough that neighbouring nodes never touch, and a chord clears the nodes beside it.
  const r = n <= 4 ? 60 : n <= 6 ? 72 : 84;
  return Array.from({ length: n }, (_, i) => {
    const a = -Math.PI / 2 + (2 * Math.PI * i) / n;
    return { x: Math.round(r * Math.cos(a)), y: Math.round(r * Math.sin(a)) };
  });
}

/** "A", "A and B", "A, B and C". */
export const listNames = (names: string[]): string =>
  names.length <= 1 ? (names[0] ?? '') : `${names.slice(0, -1).join(', ')} and ${names[names.length - 1]}`;

/** Where NodesView draws an edge's label: a point along the edge, lifted a little above the line. */
export function edgeLabelPoint(a: { x: number; y: number }, b: { x: number; y: number }, at = 0.5): { x: number; y: number } {
  return { x: a.x + (b.x - a.x) * at, y: a.y + (b.y - a.y) * at - 5 };
}

/** Labels closer than this would overlap; nearer than LABEL_NODE_GAP to a node centre, a label touches its circle. */
export const LABEL_GAP = 16;
export const LABEL_NODE_GAP = 26;
const LABEL_SPOTS = [0.5, 0.4, 0.6, 0.3, 0.7, 0.25, 0.75];

/**
 * A position along each edge for its label, so that no two labels sit on top of each other and
 * none touches a node. On a circle, every diameter has the same middle; this moves all but one away.
 * The first spot that is clear wins; if none is, the one with the most room.
 */
export function placeEdgeLabels(points: Array<{ x: number; y: number }>, edges: Array<[number, number]>): number[] {
  const placed: Array<{ x: number; y: number }> = [];
  return edges.map(([a, b]) => {
    const pa = points[a] ?? { x: 0, y: 0 };
    const pb = points[b] ?? { x: 0, y: 0 };
    let best = 0.5;
    let bestRoom = -Infinity;
    for (const at of LABEL_SPOTS) {
      const p = edgeLabelPoint(pa, pb, at);
      const toLabel = Math.min(Infinity, ...placed.map((q) => Math.hypot(p.x - q.x, p.y - q.y)));
      // The label is drawn 5 above the line, so measure from the point on the line.
      const toNode = Math.min(Infinity, ...points.map((n) => Math.hypot(p.x - n.x, p.y + 5 - n.y)));
      const room = Math.min(toLabel / LABEL_GAP, toNode / LABEL_NODE_GAP);
      if (room >= 1) {
        best = at;
        break;
      }
      if (room > bestRoom) {
        bestRoom = room;
        best = at;
      }
    }
    placed.push(edgeLabelPoint(pa, pb, best));
    return best;
  });
}
