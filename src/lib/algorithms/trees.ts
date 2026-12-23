/**
 * Binary trees, four ways:
 *  - pre, in, post: depth-first, with the call stack drawn as a stack
 *  - bfs:           breadth-first, level by level, with a queue
 *  - search:        follow one path down a binary search tree
 *  - validate:      check every node against the range its ancestors allow
 *
 * Mirrors examples/.../dsa/trees/Trees.java.
 */
import { fail, ok, parseIntValue } from './input.ts';
import { binaryLayout } from './tree-layout.ts';
import type { Algorithm, Cell, CellState, GraphEdge, GraphNode, NodesPanel, Panel, ParseResult, Step, Trace } from './types.ts';

export type Order = 'pre' | 'in' | 'post';
export type TreeMode = Order | 'bfs' | 'search' | 'validate';

/** Nodes are numbered in level order. left[i] and right[i] are child numbers, or -1. */
export interface BinaryTree {
  values: number[];
  left: number[];
  right: number[];
}

export interface TreesInput {
  mode: TreeMode;
  tree: BinaryTree;
  target: number;
}

const MAX_NODES = 15;
const MAX_LEVELS = 5;

// ---------------------------------------------------------------- input

/** "40, 20, null, 10" in level order, the format LeetCode uses. */
export function parseLevelOrder(text: string): { ok: true; value: BinaryTree } | { ok: false; error: string } {
  const trimmed = text.trim();
  const parts = trimmed === '' ? [] : trimmed.split(/[\s,]+/);
  if (parts.length > 31) return { ok: false, error: 'Tree: enter at most 31 entries, nulls included.' };
  const entries: Array<number | null> = [];
  for (const part of parts) {
    if (/^null$/i.test(part)) {
      entries.push(null);
      continue;
    }
    if (!/^\d+$/.test(part)) return { ok: false, error: `Tree: "${part}" is not a whole number or null.` };
    const n = Number(part);
    if (n > 99) return { ok: false, error: 'Tree: keep values between 0 and 99.' };
    entries.push(n);
  }
  const tree: BinaryTree = { values: [], left: [], right: [] };
  const first = entries[0];
  if (first === undefined || first === null) {
    const orphan = entries.find((e) => e !== null);
    if (orphan !== undefined) return { ok: false, error: `Tree: the root is null, so ${orphan} has no parent.` };
    return { ok: true, value: tree };
  }
  const depth: number[] = [];
  const add = (value: number, d: number): number => {
    tree.values.push(value);
    tree.left.push(-1);
    tree.right.push(-1);
    depth.push(d);
    return tree.values.length - 1;
  };
  add(first, 0);
  const parents: number[] = [0];
  let i = 1;
  while (i < entries.length) {
    const parent = parents.shift();
    if (parent === undefined) {
      const orphan = entries.slice(i).find((e) => e !== null);
      if (orphan !== undefined && orphan !== null) {
        return { ok: false, error: `Tree: ${orphan} has no parent. A null leaves a gap, and a gap has no children.` };
      }
      break;
    }
    for (const side of [tree.left, tree.right]) {
      if (i >= entries.length) break;
      const v = entries[i++];
      if (v === null || v === undefined) continue;
      const child = add(v, (depth[parent] ?? 0) + 1);
      side[parent] = child;
      parents.push(child);
    }
  }
  if (tree.values.length > MAX_NODES) return { ok: false, error: `Tree: use at most ${MAX_NODES} nodes.` };
  if (Math.max(...depth) >= MAX_LEVELS) return { ok: false, error: `Tree: keep it to ${MAX_LEVELS} levels at most.` };
  return { ok: true, value: tree };
}

// ---------------------------------------------------------------- shared drawing

const id = (i: number) => `t${i}`;

function parentsOf(tree: BinaryTree): number[] {
  const parent = tree.values.map(() => -1);
  tree.values.forEach((_, i) => {
    const l = tree.left[i] ?? -1;
    const r = tree.right[i] ?? -1;
    if (l >= 0) parent[l] = i;
    if (r >= 0) parent[r] = i;
  });
  return parent;
}

function treePanel(
  title: string,
  tree: BinaryTree,
  state: (i: number) => CellState,
  note: (i: number) => string | undefined = () => undefined,
  edgeState: (child: number) => CellState | undefined = () => undefined,
): NodesPanel {
  const at = binaryLayout(tree.values.length > 0 ? 0 : -1, tree.left, tree.right);
  const nodes: GraphNode[] = tree.values.map((v, i) => {
    const p = at.get(i) ?? { x: 0, y: 0 };
    const n = note(i);
    return n === undefined ? { id: id(i), label: String(v), x: p.x, y: p.y, state: state(i) } : { id: id(i), label: String(v), x: p.x, y: p.y, state: state(i), note: n };
  });
  const edges: GraphEdge[] = [];
  parentsOf(tree).forEach((p, child) => {
    if (p < 0) return;
    const s = edgeState(child);
    edges.push(s === undefined ? { from: id(p), to: id(child) } : { from: id(p), to: id(child), state: s });
  });
  return { kind: 'nodes', title, nodes, edges };
}

const valueCells = (tree: BinaryTree, order: number[], state: (k: number) => CellState): Cell[] =>
  order.map((n, k) => ({ value: String(tree.values[n]), state: state(k) }));

// ---------------------------------------------------------------- depth-first

const DFS_CODE: Record<Order, string[]> = {
  pre: ['dfs(node):', '    if node == null: return', '    visit(node)        // pre-order: before the children', '    dfs(node.left)', '    dfs(node.right)'],
  in: ['dfs(node):', '    if node == null: return', '    dfs(node.left)', '    visit(node)        // in-order: between the children', '    dfs(node.right)'],
  post: ['dfs(node):', '    if node == null: return', '    dfs(node.left)', '    dfs(node.right)', '    visit(node)        // post-order: after the children'],
};
const DFS_LINES: Record<Order, { visit: number; left: number; right: number }> = {
  pre: { visit: 2, left: 3, right: 4 },
  in: { left: 2, visit: 3, right: 4 },
  post: { left: 2, right: 3, visit: 4 },
};
const ORDER_NAME: Record<Order, string> = { pre: 'Pre-order', in: 'In-order', post: 'Post-order' };

export function traceDepthFirst(tree: BinaryTree, order: Order): Trace<number[]> {
  const steps: Step[] = [];
  const L = DFS_LINES[order];
  const v = (i: number) => String(tree.values[i]);
  const parent = parentsOf(tree);
  const visited: number[] = [];
  // Each frame is a call still running: stage 0 just entered, 1 left subtree done, 2 right subtree done.
  const stack: Array<{ node: number; stage: 0 | 1 | 2 }> = [];

  const panels = (justVisited: boolean, finished = false): Panel[] => {
    const current = stack[stack.length - 1]?.node ?? -1;
    const waiting = new Set(stack.slice(0, -1).map((f) => f.node));
    const visitNo = new Map(visited.map((n, k) => [n, k + 1]));
    return [
      treePanel(
        'Tree',
        tree,
        (i) => (finished ? 'found' : i === current ? 'active' : waiting.has(i) ? 'window' : visitNo.has(i) ? 'done' : 'default'),
        (i) => (visitNo.has(i) ? `#${visitNo.get(i)}` : undefined),
      ),
      {
        kind: 'sequence',
        title: 'Call stack',
        layout: 'stack',
        cells: stack.map((f, k): Cell => {
          if (k === stack.length - 1) return { value: `dfs(${v(f.node)})`, state: 'active', note: 'running' };
          return { value: `dfs(${v(f.node)})`, note: f.stage === 1 ? 'waiting on left' : 'waiting on right' };
        }),
        emptyText: 'Empty: every call has returned',
      },
      {
        kind: 'sequence',
        title: 'Visit order',
        cells: valueCells(tree, visited, (k) => (finished ? 'found' : justVisited && k === visited.length - 1 ? 'active' : 'done')),
        indices: true,
        emptyText: 'Nothing visited yet',
      },
    ];
  };

  if (tree.values.length === 0) {
    steps.push({ text: 'The tree is empty. dfs(null) returns at once, and nothing is visited.', line: 1, panels: panels(false) });
    return { steps, result: [], resultText: 'An empty tree has nothing to visit.' };
  }

  const returnsTo = (i: number) => ((parent[i] ?? -1) >= 0 ? ` to dfs(${v(parent[i] ?? 0)})` : '');
  stack.push({ node: 0, stage: 0 });
  while (stack.length > 0) {
    const top = stack[stack.length - 1];
    if (!top) break;
    const i = top.node;
    const l = tree.left[i] ?? -1;
    const r = tree.right[i] ?? -1;

    if (top.stage === 0) {
      if (l < 0 && r < 0) {
        visited.push(i);
        steps.push({ text: `${v(i)} is a leaf: both children are null. Visit it, and the call returns${returnsTo(i)}.`, line: L.visit, panels: panels(true) });
        stack.pop();
        continue;
      }
      let text: string;
      if (order === 'pre') {
        visited.push(i);
        text = `Enter ${v(i)} and visit it: pre-order visits a node before its children. ${l >= 0 ? `Next, its left child ${v(l)}.` : `It has no left child, so next is its right child ${v(r)}.`}`;
      } else if (l >= 0) {
        text = `Enter ${v(i)}. Its left subtree runs first, from ${v(l)}, while dfs(${v(i)}) waits on the stack.`;
      } else if (order === 'in') {
        text = `Enter ${v(i)}. It has no left child, so dfs(left) returns at once.`;
      } else {
        text = `Enter ${v(i)}. It has no left child, so its right subtree runs next, from ${v(r)}.`;
      }
      steps.push({ text, line: order === 'pre' ? L.visit : L.left, panels: panels(order === 'pre') });
      top.stage = 1;
      if (l >= 0) stack.push({ node: l, stage: 0 });
      continue;
    }

    if (top.stage === 1) {
      if (order === 'in') {
        visited.push(i);
        const next = r >= 0 ? `Then its right subtree, from ${v(r)}.` : `It has no right child, so the call returns${returnsTo(i)}.`;
        steps.push({ text: `Back at ${v(i)}: everything to its left is visited, so visit ${v(i)} now. ${next}`, line: L.visit, panels: panels(true) });
      } else if (l >= 0) {
        const next =
          r >= 0 ? `Now its right subtree, from ${v(r)}.` : order === 'post' ? 'It has no right child.' : `It has no right child, so the call returns${returnsTo(i)}.`;
        steps.push({ text: `Back at ${v(i)} from the left. ${next}`, line: L.right, panels: panels(false) });
      }
      top.stage = 2;
      if (r >= 0) {
        stack.push({ node: r, stage: 0 });
        continue;
      }
    }

    // Stage 2: both subtrees are done.
    if (order === 'post') {
      visited.push(i);
      steps.push({ text: `Both subtrees of ${v(i)} are done, so visit ${v(i)} last. The call returns${returnsTo(i)}.`, line: L.visit, panels: panels(true) });
    } else if (r >= 0) {
      steps.push({ text: `Back at ${v(i)} from the right. Both subtrees are done, so the call returns${returnsTo(i)}.`, line: L.right, panels: panels(false) });
    }
    stack.pop();
  }

  const result = visited.map((n) => tree.values[n] ?? 0);
  const sorted = result.every((x, k) => k === 0 || (result[k - 1] ?? 0) < x);
  const note = order === 'in' && sorted ? ' The values come out in ascending order, as in-order always gives for a binary search tree.' : '';
  steps.push({ text: `Every call has returned. ${ORDER_NAME[order]}: ${result.join(', ')}.${note}`, panels: panels(false, true) });
  return { steps, result, resultText: `${ORDER_NAME[order]} visits ${result.join(', ')}.` };
}

// ---------------------------------------------------------------- breadth-first

const BFS_CODE = [
  'queue = [root]',
  'while queue is not empty:',
  '    size = queue.size()          // exactly one level is queued',
  '    repeat size times:',
  '        node = queue.remove()',
  '        visit(node); add its children that are not null',
];

export function traceBreadthFirst(tree: BinaryTree): Trace<number[][]> {
  const steps: Step[] = [];
  const v = (i: number) => String(tree.values[i]);
  const level = new Map<number, number>();
  const visited: number[] = [];
  const levels: number[][] = [];
  let queue: number[] = [];
  let current = -1;
  let levelEnd = 0; // how many of the queued nodes belong to the level being visited

  const panels = (finished = false): Panel[] => {
    const inLevel = new Set(queue.slice(0, levelEnd));
    const queued = new Set(queue);
    const visitNo = new Map(visited.map((n, k) => [n, k + 1]));
    return [
      treePanel(
        'Tree',
        tree,
        (i) => (finished ? 'found' : i === current ? 'active' : inLevel.has(i) ? 'window' : queued.has(i) ? 'compare' : visitNo.has(i) ? 'done' : 'default'),
        (i) => (visitNo.has(i) ? `#${visitNo.get(i)}` : undefined),
      ),
      {
        kind: 'sequence',
        title: 'Queue, front first',
        cells: queue.map((n, k): Cell => ({ value: v(n), note: `level ${level.get(n) ?? 0}`, state: k < levelEnd ? 'window' : 'compare' })),
        pointers: queue.length > 0 ? [{ index: 0, label: 'front' }] : [],
        emptyText: 'Empty',
      },
      {
        kind: 'vars',
        title: 'Levels so far',
        vars: levels.length === 0 ? [{ name: 'levels', value: 'none yet' }] : levels.map((lv, k) => ({ name: `level ${k}`, value: lv.length === 0 ? 'starting' : lv.map(v).join(', ') })),
      },
    ];
  };

  if (tree.values.length === 0) {
    steps.push({ text: 'The tree is empty, so the queue starts empty and there is nothing to visit.', line: 1, panels: panels() });
    return { steps, result: [], resultText: 'An empty tree has no levels.' };
  }

  queue = [0];
  level.set(0, 0);
  steps.push({ text: `Put the root, ${v(0)}, in the queue.`, line: 0, panels: panels() });
  while (queue.length > 0) {
    levelEnd = queue.length;
    const depth = level.get(queue[0] ?? 0) ?? 0;
    levels.push([]);
    steps.push({
      text: `Level ${depth}: the queue holds ${levelEnd} node${levelEnd === 1 ? '' : 's'}, all of them on this level. Visit exactly that many before moving down.`,
      line: 2,
      panels: panels(),
    });
    for (let k = levelEnd; k > 0; k--) {
      const node = queue.shift() ?? 0;
      levelEnd--;
      current = node;
      visited.push(node);
      levels[levels.length - 1]?.push(node);
      const kids = [tree.left[node] ?? -1, tree.right[node] ?? -1].filter((c) => c >= 0);
      for (const c of kids) {
        level.set(c, depth + 1);
        queue.push(c);
      }
      const added = kids.length === 0 ? 'It has no children to add.' : `Add ${kids.map(v).join(' and ')} to the back of the queue, for level ${depth + 1}.`;
      steps.push({ text: `Remove ${v(node)} from the front and visit it. ${added}`, line: 5, panels: panels() });
    }
    current = -1;
  }
  const result = levels.map((lv) => lv.map((n) => tree.values[n] ?? 0));
  steps.push({ text: `The queue is empty. Every node was visited, top level first: ${result.map((lv) => `[${lv.join(', ')}]`).join(' ')}.`, panels: panels(true) });
  return { steps, result, resultText: `${result.length} level${result.length === 1 ? '' : 's'}: ${result.map((lv) => `[${lv.join(', ')}]`).join(' ')}.` };
}

// ---------------------------------------------------------------- search

const SEARCH_CODE = [
  'node = root',
  'while node != null:',
  '    if target == node.value: return true',
  '    node = target < node.value ? node.left : node.right',
  'return false',
];

function subtreeOf(tree: BinaryTree, root: number): number[] {
  const out: number[] = [];
  const stack = root >= 0 ? [root] : [];
  while (stack.length > 0) {
    const n = stack.pop() ?? 0;
    out.push(n);
    for (const c of [tree.right[n] ?? -1, tree.left[n] ?? -1]) if (c >= 0) stack.push(c);
  }
  return out;
}

export function traceSearch(tree: BinaryTree, target: number): Trace<boolean> {
  const steps: Step[] = [];
  const v = (i: number) => String(tree.values[i]);
  const path: number[] = [];
  const skipped = new Set<number>();
  let node = tree.values.length > 0 ? 0 : -1;
  let found = false;

  const panels = (): Panel[] => [
    treePanel(
      'Tree',
      tree,
      (i) => (found && i === node ? 'found' : i === node ? 'active' : path.includes(i) ? 'done' : skipped.has(i) ? 'muted' : 'default'),
      () => undefined,
      (child) => (path.includes(child) || child === node ? 'active' : undefined),
    ),
    {
      kind: 'vars',
      title: 'Search',
      vars: [
        { name: 'target', value: String(target) },
        { name: 'node', value: node >= 0 ? v(node) : 'null', state: 'active' },
        { name: 'nodes checked', value: String(path.length + (node >= 0 && found ? 1 : 0)) },
        { name: 'nodes skipped', value: String(skipped.size) },
      ],
    },
  ];

  if (node < 0) {
    steps.push({ text: `The tree is empty, so ${target} is not in it.`, line: 4, panels: panels() });
    return { steps, result: false, resultText: `${target} is not in the tree.` };
  }
  steps.push({ text: `Start at the root, ${v(0)}.`, line: 0, panels: panels() });
  while (node >= 0) {
    const value = tree.values[node] ?? 0;
    if (target === value) {
      found = true;
      steps.push({ text: `${target} equals ${v(node)}: found, after checking ${path.length + 1} of ${tree.values.length} nodes.`, line: 2, panels: panels() });
      break;
    }
    const goLeft = target < value;
    const next = goLeft ? (tree.left[node] ?? -1) : (tree.right[node] ?? -1);
    const away = goLeft ? (tree.right[node] ?? -1) : (tree.left[node] ?? -1);
    const skip = subtreeOf(tree, away);
    skip.forEach((n) => skipped.add(n));
    path.push(node);
    const side = goLeft ? 'left' : 'right';
    const skipText =
      skip.length === 0
        ? ''
        : ` Everything in ${v(node)}'s ${goLeft ? 'right' : 'left'} subtree is ${goLeft ? 'larger' : 'smaller'} than ${v(node)}, so ${skip.length === 1 ? 'that node is' : `those ${skip.length} nodes are`} skipped.`;
    const prev = node;
    node = next;
    if (next < 0) {
      steps.push({
        text: `${target} is ${goLeft ? 'less' : 'greater'} than ${v(prev)}, so go ${side}. But ${v(prev)} has no ${side} child.${skipText}`,
        line: 3,
        panels: panels(),
      });
      steps.push({ text: `node is null, so ${target} is not in the tree. That took ${path.length} of ${tree.values.length} nodes to find out.`, line: 4, panels: panels() });
      break;
    }
    steps.push({ text: `${target} is ${goLeft ? 'less' : 'greater'} than ${v(prev)}, so go ${side} to ${v(next)}.${skipText}`, line: 3, panels: panels() });
  }
  return { steps, result: found, resultText: found ? `${target} is in the tree.` : `${target} is not in the tree.` };
}

// ---------------------------------------------------------------- validate

const VALIDATE_CODE = [
  'valid(node, low, high):        // need low < node.value < high',
  '    if node == null: return true',
  '    if node.value <= low or node.value >= high: return false',
  '    return valid(node.left, low, node.value)',
  '        and valid(node.right, node.value, high)',
];

interface Bound {
  value: number;
  /** The ancestor that set this limit. */
  owner: number;
}

/** The first node, in pre-order, outside the range its ancestors allow, or -1. Used by parse to check search input. */
export function findViolation(tree: BinaryTree): number {
  const stack: Array<{ node: number; low?: Bound; high?: Bound }> = tree.values.length > 0 ? [{ node: 0 }] : [];
  while (stack.length > 0) {
    const f = stack.pop();
    if (!f) break;
    const value = tree.values[f.node] ?? 0;
    if ((f.low && value <= f.low.value) || (f.high && value >= f.high.value)) return f.node;
    const self: Bound = { value, owner: f.node };
    const r = tree.right[f.node] ?? -1;
    const l = tree.left[f.node] ?? -1;
    if (r >= 0) stack.push(f.high ? { node: r, low: self, high: f.high } : { node: r, low: self });
    if (l >= 0) stack.push(f.low ? { node: l, low: f.low, high: self } : { node: l, high: self });
  }
  return -1;
}

export function traceValidate(tree: BinaryTree): Trace<boolean> {
  const steps: Step[] = [];
  const v = (i: number) => String(tree.values[i]);
  const checked = new Set<number>();
  let current = -1;
  let bad = -1;
  let low: Bound | undefined;
  let high: Bound | undefined;
  const range = () => `${low ? low.value : '-∞'} < value < ${high ? high.value : '∞'}`;

  const panels = (finished = false): Panel[] => [
    treePanel('Tree', tree, (i) =>
      i === bad ? 'removed' : finished && bad < 0 ? 'found' : i === current ? 'active' : checked.has(i) ? 'done' : bad >= 0 && finished ? 'muted' : 'default',
    ),
    {
      kind: 'vars',
      title: 'Allowed range',
      vars: [
        { name: 'node', value: current >= 0 ? v(current) : '-', state: bad >= 0 ? 'removed' : 'active' },
        { name: 'low', value: low ? `${low.value} (from ${v(low.owner)})` : '-∞' },
        { name: 'high', value: high ? `${high.value} (from ${v(high.owner)})` : '∞' },
        { name: 'checked', value: `${checked.size} of ${tree.values.length}` },
      ],
    },
  ];

  if (tree.values.length === 0) {
    steps.push({ text: 'The tree is empty. An empty tree is a valid binary search tree.', line: 1, panels: panels(true) });
    return { steps, result: true, resultText: 'Valid: an empty tree breaks no rule.' };
  }

  // Pre-order with an explicit stack, in the same order the recursion would check nodes.
  const stack: Array<{ node: number; low?: Bound; high?: Bound }> = [{ node: 0 }];
  while (stack.length > 0) {
    const f = stack.pop();
    if (!f) break;
    current = f.node;
    low = f.low;
    high = f.high;
    const value = tree.values[current] ?? 0;
    if ((low && value <= low.value) || (high && value >= high.value)) {
      bad = current;
      let why: string;
      if (low && value <= low.value) {
        why =
          value === low.value
            ? `It equals ${low.value}. Values must be strictly ordered, so a duplicate breaks the rule too.`
            : `${v(current)} is in the right subtree of ${v(low.owner)}, so it must be greater than ${low.value}.`;
      } else {
        const h = high ?? { value: 0, owner: 0 };
        why =
          value === h.value
            ? `It equals ${h.value}. Values must be strictly ordered, so a duplicate breaks the rule too.`
            : `${v(current)} is in the left subtree of ${v(h.owner)}, so it must be less than ${h.value}.`;
      }
      const parentNote = (() => {
        const p = parentsOf(tree)[current] ?? -1;
        if (p < 0) return '';
        const pv = tree.values[p] ?? 0;
        const fine = tree.left[p] === current ? value < pv : value > pv;
        return fine ? ` Comparing it with its parent ${v(p)} alone would have missed this.` : '';
      })();
      steps.push({ text: `Check ${v(current)}: is ${range()}? No. ${why}${parentNote} Not a binary search tree.`, line: 2, panels: panels() });
      steps.push({ text: `valid() returns false, and the && stops every call above it from checking anything else.`, panels: panels(true) });
      return { steps, result: false, resultText: `Not a binary search tree: ${v(current)} is outside ${range()}.` };
    }
    checked.add(current);
    const l = tree.left[current] ?? -1;
    const r = tree.right[current] ?? -1;
    const kids =
      l < 0 && r < 0
        ? 'It is a leaf.'
        : `Everything to its left must stay below ${v(current)}, and everything to its right above it.`;
    steps.push({ text: `Check ${v(current)}: is ${range()}? Yes. ${kids}`, line: l >= 0 || r >= 0 ? 3 : 2, panels: panels() });
    const self: Bound = { value, owner: current };
    if (r >= 0) stack.push(high ? { node: r, low: self, high } : { node: r, low: self });
    if (l >= 0) stack.push(low ? { node: l, low, high: self } : { node: l, high: self });
  }
  current = -1;
  low = undefined;
  high = undefined;
  steps.push({ text: `All ${tree.values.length} nodes are inside their allowed ranges. This is a valid binary search tree.`, panels: panels(true) });
  return { steps, result: true, resultText: 'Valid: every node is inside the range its ancestors allow.' };
}

// ---------------------------------------------------------------- algorithm

const SAMPLE = '40, 20, 60, 10, 30, 50, 70';

export const trees: Algorithm<TreesInput, unknown> = {
  id: 'trees',
  title: 'Trees and BST',
  fields: [
    {
      name: 'mode',
      label: 'Problem',
      kind: 'select',
      options: [
        { value: 'pre', label: 'Depth-first: pre-order' },
        { value: 'in', label: 'Depth-first: in-order' },
        { value: 'post', label: 'Depth-first: post-order' },
        { value: 'bfs', label: 'Breadth-first: level by level' },
        { value: 'search', label: 'Search a binary search tree' },
        { value: 'validate', label: 'Check it is a binary search tree' },
      ],
    },
    {
      name: 'tree',
      label: 'Tree in level order (comma separated)',
      kind: 'text',
      help: 'Root first, then each level left to right. Write null for a missing child. Up to 15 nodes from 0 to 99, and 5 levels.',
    },
    { name: 'target', label: 'Value to find', kind: 'number', help: 'From 0 to 99.', showWhen: { field: 'mode', values: ['search'] } },
  ],
  defaults: { mode: 'in', tree: SAMPLE, target: '50' },
  presets: [
    { label: 'Pre-order', values: { mode: 'pre', tree: SAMPLE } },
    { label: 'In-order: sorted for a BST', values: { mode: 'in', tree: SAMPLE } },
    { label: 'Post-order', values: { mode: 'post', tree: SAMPLE } },
    { label: 'Level by level, with gaps', values: { mode: 'bfs', tree: '7, 3, 11, 1, null, 9, 14, null, 2' } },
    { label: 'Search: 50 is there', values: { mode: 'search', tree: SAMPLE, target: '50' } },
    { label: 'Search: 45 is not', values: { mode: 'search', tree: SAMPLE, target: '45' } },
    { label: 'Not a BST: 45 is too big', values: { mode: 'validate', tree: '40, 20, 60, 10, 45, 50, 70' } },
    { label: 'Not a BST: a duplicate', values: { mode: 'validate', tree: '30, 20, 40, 10, 30' } },
  ],
  parse(values): ParseResult<TreesInput> {
    const raw = values.mode ?? 'in';
    const mode: TreeMode = (['pre', 'in', 'post', 'bfs', 'search', 'validate'] as const).find((m) => m === raw) ?? 'in';
    const tree = parseLevelOrder(values.tree ?? '');
    if (!tree.ok) return fail(tree.error);
    let target = 0;
    if (mode === 'search') {
      const t = parseIntValue(values.target ?? '', 'Value to find', 0, 99);
      if (!t.ok) return fail(t.error);
      target = t.value;
      const bad = findViolation(tree.value);
      if (bad >= 0) {
        return fail(`Search needs a binary search tree, and ${tree.value.values[bad]} is out of order. Choose "Check it is a binary search tree" to see why.`);
      }
    }
    return ok({ mode, tree: tree.value, target });
  },
  run(input) {
    switch (input.mode) {
      case 'bfs':
        return traceBreadthFirst(input.tree);
      case 'search':
        return traceSearch(input.tree, input.target);
      case 'validate':
        return traceValidate(input.tree);
      default:
        return traceDepthFirst(input.tree, input.mode);
    }
  },
  pseudocode(input) {
    switch (input.mode) {
      case 'bfs':
        return BFS_CODE;
      case 'search':
        return SEARCH_CODE;
      case 'validate':
        return VALIDATE_CODE;
      default:
        return DFS_CODE[input.mode];
    }
  },
};
