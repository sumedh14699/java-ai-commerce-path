/**
 * Trie (prefix tree), two ways:
 *  - insert: add words one letter at a time, creating nodes only where no word went before
 *  - search: walk a prefix, then collect the words below it in alphabetical order, up to a limit
 *
 * Mirrors examples/.../dsa/tries/Trie.java. Nodes are named by the prefix that leads to
 * them, and laid out once for the finished trie, so nodes never move while you step.
 */
import { fail, ok, parseIntValue } from './input.ts';
import { tidyLayout } from './tree-layout.ts';
import type { Algorithm, Cell, CellState, GraphEdge, GraphNode, NodesPanel, Panel, ParseResult, Step, Trace } from './types.ts';

export type TrieMode = 'insert' | 'search';

export interface TrieInput {
  mode: TrieMode;
  words: string[];
  prefix: string;
  limit: number;
}

const MAX_WORDS = 6;
const MAX_LETTERS = 6;

/** Every prefix of every word, with its children in alphabetical order. */
interface Shape {
  prefixes: string[];
  children: Map<string, string[]>;
  at: Map<string, { x: number; y: number }>;
}

function shapeOf(words: string[]): Shape {
  const set = new Set<string>(['']);
  for (const w of words) for (let i = 1; i <= w.length; i++) set.add(w.slice(0, i));
  const prefixes = [...set].sort((a, b) => a.length - b.length || (a < b ? -1 : 1));
  const children = new Map<string, string[]>(prefixes.map((p) => [p, []]));
  for (const p of prefixes) if (p !== '') children.get(p.slice(0, -1))?.push(p);
  for (const list of children.values()) list.sort();
  const index = new Map(prefixes.map((p, i) => [p, i]));
  const kids = prefixes.map((p) => (children.get(p) ?? []).map((c) => index.get(c) ?? 0));
  const points = tidyLayout(0, kids);
  const at = new Map(prefixes.map((p, i) => [p, points.get(i) ?? { x: 0, y: 0 }]));
  return { prefixes, children, at };
}

const nodeId = (prefix: string) => `p:${prefix}`;

function triePanel(shape: Shape, present: Set<string>, words: Set<string>, state: (prefix: string) => CellState): NodesPanel {
  const nodes: GraphNode[] = [];
  const edges: GraphEdge[] = [];
  for (const p of shape.prefixes) {
    if (!present.has(p)) continue;
    const point = shape.at.get(p) ?? { x: 0, y: 0 };
    const label = p === '' ? 'root' : p.slice(-1);
    const node: GraphNode = { id: nodeId(p), label, x: point.x, y: point.y, state: state(p) };
    // A word ends here: show the word above the node.
    if (p !== '' && words.has(p)) node.note = p;
    nodes.push(node);
    if (p !== '') edges.push({ from: nodeId(p.slice(0, -1)), to: nodeId(p) });
  }
  return { kind: 'nodes', title: 'Trie: a word over a node ends there', nodes, edges };
}

const quote = (s: string) => `"${s}"`;
const andList = (items: string[]) => (items.length <= 1 ? items.join('') : `${items.slice(0, -1).join(', ')} and ${items[items.length - 1]}`);

// ---------------------------------------------------------------- insert

const INSERT_CODE = [
  'insert(word):',
  '    node = root',
  '    for c in word:',
  '        if c not in node.children: node.children[c] = new Node()',
  '        node = node.children[c]',
  '    node.endsWord = true',
];

export function traceInsert(words: string[]): Trace<string[]> {
  const steps: Step[] = [];
  const shape = shapeOf(words);
  const present = new Set<string>(['']);
  const stored = new Set<string>();
  let current = '';
  let word = '';
  let at = -1;

  const panels = (finished = false): Panel[] => [
    triePanel(shape, present, stored, (p) =>
      finished ? 'default' : p === current ? 'active' : current.startsWith(p) ? 'window' : 'default',
    ),
    {
      kind: 'sequence',
      title: 'Word being inserted',
      cells: Array.from(word).map((c, i): Cell => ({ value: c, state: i === at ? 'active' : i < at ? 'done' : 'default' })),
      indices: true,
      pointers: at >= 0 && at < word.length ? [{ index: at, label: 'c' }] : [],
      emptyText: finished ? 'All words inserted' : 'None yet',
    },
    {
      kind: 'vars',
      title: 'Trie so far',
      vars: [
        { name: 'words', value: String(stored.size) },
        { name: 'nodes, root included', value: String(present.size) },
      ],
    },
  ];

  steps.push({
    text: words.length === 0 ? 'No words: the trie is just its root.' : 'Start with an empty trie: just the root. Each word walks down from it, one letter per level.',
    line: 0,
    panels: panels(),
  });
  for (const w of words) {
    word = w;
    current = '';
    for (let i = 0; i < w.length; i++) {
      at = i;
      const next = w.slice(0, i + 1);
      const c = w[i] ?? '';
      const lead = i === 0 ? `Insert ${quote(w)}, from the root. ` : '';
      if (present.has(next)) {
        current = next;
        const sharers = [...stored].filter((s) => s.startsWith(next));
        const shared = sharers.length > 0 ? ` ${andList(sharers.map(quote))} already ${sharers.length === 1 ? 'passes' : 'pass'} through it.` : '';
        steps.push({ text: `${lead}"${c}" is already a child: follow it, nothing new is stored.${shared}`, line: 4, panels: panels() });
      } else {
        present.add(next);
        current = next;
        steps.push({ text: `${lead}There is no child "${c}" yet, so create it and move down to it.`, line: 3, panels: panels() });
      }
    }
    at = w.length;
    if (stored.has(w)) {
      steps.push({ text: `${quote(w)} is already in the trie, so nothing changes. Insert returns false.`, line: 5, panels: panels() });
    } else {
      stored.add(w);
      const longer = words.some((o) => o !== w && o.startsWith(w));
      const note = longer ? ` A longer word may still continue below, so a flag is needed: reaching a node is not the same as a word ending there.` : '';
      steps.push({ text: `Mark the end of ${quote(w)}.${note}`, line: 5, panels: panels() });
    }
  }
  word = '';
  at = -1;
  current = '';
  if (words.length > 0) {
    const letters = [...stored].reduce((sum, w) => sum + w.length, 0);
    steps.push({
      text: `${stored.size} word${stored.size === 1 ? '' : 's'}, ${letters} letters in total, stored in ${present.size - 1} nodes below the root. Shared prefixes are stored once.`,
      panels: panels(true),
    });
  }
  const result = [...stored].sort();
  return { steps, result, resultText: `Stored ${result.length} word${result.length === 1 ? '' : 's'} in ${present.size} nodes, root included.` };
}

// ---------------------------------------------------------------- search

const SEARCH_CODE = [
  'node = root',
  'for c in prefix:                  // one step per letter',
  '    node = node.children[c]; if null: return []',
  'collect(node): depth first, children in order',
  '    if node.endsWord: add its word; stop at the limit',
];

export function traceSearch(words: string[], prefix: string, limit: number): Trace<string[]> {
  const steps: Step[] = [];
  const shape = shapeOf(words);
  const present = new Set(shape.prefixes);
  const stored = new Set(words);
  const found: string[] = [];
  const visited = new Set<string>();
  /** How much of the prefix the walk has matched so far. */
  let matched = '';
  /** The node being looked at now; undefined on the last step. */
  let current: string | undefined = '';
  let reached = false;

  const panels = (finished = false): Panel[] => [
    triePanel(shape, present, stored, (p) => {
      if (found.includes(p)) return 'found';
      if (p === current) return 'active';
      if (visited.has(p)) return 'done';
      if (prefix.startsWith(p) && p.length <= matched.length) return 'window';
      if (reached && !p.startsWith(prefix)) return 'muted';
      return 'default';
    }),
    {
      kind: 'vars',
      title: 'Search',
      vars: [
        { name: 'prefix', value: prefix === '' ? '(empty)' : quote(prefix) },
        { name: 'matched so far', value: matched === '' ? '(root)' : quote(matched) },
        { name: 'limit', value: String(limit) },
      ],
    },
    {
      kind: 'sequence',
      title: 'Suggestions, in order',
      cells: found.map((w, i): Cell => ({ value: w, state: !finished && i === found.length - 1 ? 'active' : 'found' })),
      indices: true,
      emptyText: 'None yet',
    },
  ];

  steps.push({
    text: prefix === '' ? 'The prefix is empty, so it matches at the root: every word is a candidate.' : `Walk ${quote(prefix)} down from the root, one letter per level.`,
    line: 0,
    panels: panels(),
  });
  for (let i = 0; i < prefix.length; i++) {
    const next = prefix.slice(0, i + 1);
    const c = prefix[i] ?? '';
    if (!present.has(next)) {
      steps.push({
        text: `There is no child "${c}" under ${matched === '' ? 'the root' : quote(matched)}. No word starts with ${quote(next)}, so the answer is empty after ${i + 1} step${i === 0 ? '' : 's'}.`,
        line: 2,
        panels: panels(),
      });
      return { steps, result: [], resultText: `No words start with ${quote(prefix)}.` };
    }
    matched = next;
    current = next;
    steps.push({ text: `Follow "${c}" to ${quote(next)}.`, line: 2, panels: panels() });
  }
  reached = true;
  const below = shape.prefixes.filter((p) => p.startsWith(prefix) && stored.has(p)).length;
  steps.push({
    text: `The prefix ends here, after ${prefix.length} step${prefix.length === 1 ? '' : 's'}, however many words the trie holds. Every word below this node starts with ${quote(prefix)}: ${below} of them.`,
    line: 3,
    panels: panels(),
  });

  // Depth-first, children in alphabetical order, so the words come out sorted.
  const stack = [prefix];
  while (stack.length > 0 && found.length < limit) {
    const p = stack.pop() ?? '';
    current = p;
    visited.add(p);
    if (stored.has(p)) {
      found.push(p);
      const full = found.length === limit ? ` That is ${limit}, the limit, so stop.` : '';
      steps.push({ text: `A word ends at ${quote(p)}: add it.${full}`, line: 4, panels: panels() });
    }
    const kids = shape.children.get(p) ?? [];
    for (let k = kids.length - 1; k >= 0; k--) stack.push(kids[k] ?? '');
  }
  current = undefined;
  const skipped = shape.prefixes.filter((p) => p.startsWith(prefix) && !visited.has(p)).length;
  const tail =
    found.length < limit
      ? `There are no more words below ${prefix === '' ? 'the root' : quote(prefix)}.`
      : skipped > 0
        ? `${skipped} node${skipped === 1 ? '' : 's'} below the prefix were never visited.`
        : 'Every node below the prefix was visited.';
  steps.push({ text: `Suggestions: ${found.length === 0 ? 'none' : found.join(', ')}. ${tail}`, panels: panels(true) });
  return { steps, result: found, resultText: found.length === 0 ? `No words start with ${quote(prefix)}.` : `Suggestions for ${quote(prefix)}: ${found.join(', ')}.` };
}

// ---------------------------------------------------------------- algorithm

function parseWords(text: string): { ok: true; value: string[] } | { ok: false; error: string } {
  const trimmed = text.trim();
  const parts = trimmed === '' ? [] : trimmed.split(/[\s,]+/);
  if (parts.length > MAX_WORDS) return { ok: false, error: `Words: enter at most ${MAX_WORDS}.` };
  for (const part of parts) {
    if (!new RegExp(`^[a-z]{1,${MAX_LETTERS}}$`, 'i').test(part)) {
      return { ok: false, error: `Words: "${part}" must be 1 to ${MAX_LETTERS} letters from a to z.` };
    }
  }
  return { ok: true, value: parts.map((p) => p.toLowerCase()) };
}

const SAMPLE = 'sofa, soap, sock, socks, sole, shoe';

export const trie: Algorithm<TrieInput, unknown> = {
  id: 'trie',
  title: 'Trie',
  fields: [
    {
      name: 'mode',
      label: 'Problem',
      kind: 'select',
      options: [
        { value: 'insert', label: 'Insert words' },
        { value: 'search', label: 'Find words with a prefix' },
      ],
    },
    { name: 'words', label: 'Words (comma separated)', kind: 'text', help: `Up to ${MAX_WORDS} words of 1 to ${MAX_LETTERS} letters, a to z.` },
    { name: 'prefix', label: 'Prefix typed so far', kind: 'text', help: `Up to ${MAX_LETTERS} letters. Empty matches every word.`, showWhen: { field: 'mode', values: ['search'] } },
    { name: 'limit', label: 'Most suggestions to show', kind: 'number', help: 'From 1 to 5.', showWhen: { field: 'mode', values: ['search'] } },
  ],
  defaults: { mode: 'insert', words: SAMPLE, prefix: 'so', limit: '3' },
  presets: [
    { label: 'Insert six words', values: { mode: 'insert', words: SAMPLE } },
    { label: 'Insert a duplicate', values: { mode: 'insert', words: 'mat, map, mat' } },
    { label: 'Suggest for "so"', values: { mode: 'search', words: SAMPLE, prefix: 'so', limit: '3' } },
    { label: 'Suggest for "sock"', values: { mode: 'search', words: SAMPLE, prefix: 'sock', limit: '3' } },
    { label: 'No match: "shx"', values: { mode: 'search', words: SAMPLE, prefix: 'shx', limit: '3' } },
  ],
  parse(values): ParseResult<TrieInput> {
    const mode: TrieMode = values.mode === 'search' ? 'search' : 'insert';
    const words = parseWords(values.words ?? '');
    if (!words.ok) return fail(words.error);
    let prefix = '';
    let limit = 3;
    if (mode === 'search') {
      prefix = (values.prefix ?? '').trim();
      if (!new RegExp(`^[a-z]{0,${MAX_LETTERS}}$`, 'i').test(prefix)) {
        return fail(`Prefix: use up to ${MAX_LETTERS} letters from a to z.`);
      }
      prefix = prefix.toLowerCase();
      const l = parseIntValue(values.limit ?? '', 'Most suggestions', 1, 5);
      if (!l.ok) return fail(l.error);
      limit = l.value;
    }
    return ok({ mode, words: words.value, prefix, limit });
  },
  run(input) {
    return input.mode === 'search' ? traceSearch(input.words, input.prefix, input.limit) : traceInsert(input.words);
  },
  pseudocode(input) {
    return input.mode === 'search' ? SEARCH_CODE : INSERT_CODE;
  },
};
