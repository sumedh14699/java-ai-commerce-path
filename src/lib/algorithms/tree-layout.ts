/**
 * Positions for drawing trees in a nodes panel. Pure functions, no drawing.
 *
 * binaryLayout: x is the node's in-order index. Two nodes on the same level
 * always have at least one node between them in in-order, so they sit at
 * least two steps apart and never overlap. A lone child still sits to the
 * left or right of its parent, so left and right stay readable, and a BST
 * reads in sorted order from left to right.
 *
 * tidyLayout: for trees with any number of children, such as tries. Leaves
 * take the next free slot and each parent sits centred over its children.
 */

/** Horizontal distance between neighbours in in-order. Same-level nodes are at least twice this apart. */
export const BINARY_STEP = 24;
/** Horizontal distance between two leaf slots in a tidy layout. */
export const TIDY_STEP = 48;
/** Vertical distance between levels. */
export const LEVEL_GAP = 62;

export interface Point {
  x: number;
  y: number;
}

/**
 * left[i] and right[i] are child indices, or -1 for none. Returns a point for
 * every node reachable from root; unreachable nodes are left out. Iterative,
 * so a deep chain cannot overflow the call stack.
 */
export function binaryLayout(root: number, left: readonly number[], right: readonly number[]): Map<number, Point> {
  const at = new Map<number, Point>();
  if (root < 0) return at;
  const depth = new Map<number, number>([[root, 0]]);
  const stack: number[] = [];
  let node = root;
  let rank = 0;
  while (node >= 0 || stack.length > 0) {
    while (node >= 0) {
      stack.push(node);
      const l = left[node] ?? -1;
      if (l >= 0) depth.set(l, (depth.get(node) ?? 0) + 1);
      node = l;
    }
    const top = stack.pop() ?? -1;
    at.set(top, { x: rank * BINARY_STEP, y: (depth.get(top) ?? 0) * LEVEL_GAP });
    rank++;
    const r = right[top] ?? -1;
    if (r >= 0) depth.set(r, (depth.get(top) ?? 0) + 1);
    node = r;
  }
  return at;
}

/**
 * children[i] lists node i's children in drawing order, left to right.
 * Returns a point for every node reachable from root.
 */
export function tidyLayout(root: number, children: readonly (readonly number[])[]): Map<number, Point> {
  const at = new Map<number, Point>();
  if (root < 0) return at;
  let nextSlot = 0;
  // Post-order without recursion: a node is placed once all its children are.
  const stack: Array<{ node: number; depth: number; next: number }> = [{ node: root, depth: 0, next: 0 }];
  while (stack.length > 0) {
    const frame = stack[stack.length - 1];
    if (!frame) break;
    const kids = children[frame.node] ?? [];
    if (frame.next < kids.length) {
      const child = kids[frame.next] ?? -1;
      frame.next++;
      stack.push({ node: child, depth: frame.depth + 1, next: 0 });
      continue;
    }
    stack.pop();
    const y = frame.depth * LEVEL_GAP;
    if (kids.length === 0) {
      at.set(frame.node, { x: nextSlot * TIDY_STEP, y });
      nextSlot++;
    } else {
      const first = at.get(kids[0] ?? -1)?.x ?? 0;
      const last = at.get(kids[kids.length - 1] ?? -1)?.x ?? 0;
      at.set(frame.node, { x: (first + last) / 2, y });
    }
  }
  return at;
}
