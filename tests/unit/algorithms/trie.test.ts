import { describe, expect, it } from 'vitest';
import { traceInsert, traceSearch, trie } from '../../../src/lib/algorithms/trie.ts';
import { randomInt, seededRandom } from './random.ts';
import { expectWellFormed } from './trace-checks.ts';

// Same cases as TrieTest.java.

const WORDS = ['sofa', 'soap', 'sock', 'socks', 'sole', 'shoe'];
const code = (mode: 'insert' | 'search') => trie.pseudocode({ mode, words: [], prefix: '', limit: 1 }).length;

/** startsWith, distinct, sorted, limited: the brute force from PrefixSearch.java. */
const bruteForce = (words: string[], prefix: string, limit: number) =>
  [...new Set(words.filter((w) => w.startsWith(prefix)))].sort().slice(0, limit);

function nodeCount(words: string[]): number {
  const prefixes = new Set<string>(['']);
  for (const w of words) for (let i = 1; i <= w.length; i++) prefixes.add(w.slice(0, i));
  return prefixes.size;
}

describe('insert', () => {
  it('stores shared prefixes once', () => {
    const trace = traceInsert(WORDS);
    expect(trace.result).toEqual(['shoe', 'soap', 'sock', 'socks', 'sofa', 'sole']);
    expect(trace.resultText).toContain(`${nodeCount(WORDS)} nodes`);
    expectWellFormed(trace, code('insert'));
  });

  it('creates a node only where no word went before', () => {
    const trace = traceInsert(['mat', 'map', 'mat']);
    expect(trace.steps.filter((s) => s.line === 3)).toHaveLength(4); // m, a, t, then p
    expect(trace.steps.some((s) => s.text.includes('already in the trie'))).toBe(true);
    expect(trace.result).toEqual(['map', 'mat']);
  });

  it('handles no words and one word', () => {
    expect(traceInsert([]).result).toEqual([]);
    expect(traceInsert(['a']).result).toEqual(['a']);
    expectWellFormed(traceInsert([]), code('insert'));
  });
});

describe('search', () => {
  it.each([
    ['so', 3, ['soap', 'sock', 'socks']],
    ['', 10, ['shoe', 'soap', 'sock', 'socks', 'sofa', 'sole']],
    ['sock', 3, ['sock', 'socks']],
    ['soc', 1, ['sock']],
    ['x', 3, []],
    ['shx', 3, []],
  ])('prefix "%s", limit %i', (prefix, limit, expected) => {
    const trace = traceSearch(WORDS, prefix, limit);
    expect(trace.result).toEqual(expected);
    expectWellFormed(trace, code('search'));
  });

  it('stops walking at the first missing letter', () => {
    const trace = traceSearch(WORDS, 'shx', 3);
    expect(trace.steps).toHaveLength(4); // start, s, h, then no x
  });

  it('marks the suggestions as the answer, and never a node where no word ends', () => {
    const trace = traceSearch(WORDS, 'so', 3);
    for (const step of trace.steps) {
      const panel = step.panels.find((p) => p.kind === 'nodes');
      if (panel?.kind !== 'nodes') continue;
      for (const n of panel.nodes) if (n.state === 'found') expect(WORDS).toContain(n.id.slice(2));
    }
  });

  it('ends with the walked prefix still marked and no node active', () => {
    for (const [prefix, limit] of [['so', 3], ['sock', 3], ['', 2]] as const) {
      const last = traceSearch(WORDS, prefix, limit).steps.at(-1);
      const tree = last?.panels.find((p) => p.kind === 'nodes');
      const vars = last?.panels.find((p) => p.kind === 'vars');
      if (tree?.kind !== 'nodes' || vars?.kind !== 'vars') throw new Error('missing panels');
      expect(tree.nodes.filter((n) => n.state === 'active')).toEqual([]);
      expect(vars.vars.find((v) => v.name === 'matched so far')?.value).toBe(prefix === '' ? '(root)' : `"${prefix}"`);
      // Every node on the prefix path is shown as walked, not out of play.
      for (const n of tree.nodes) if (prefix.startsWith(n.id.slice(2))) expect(n.state === 'muted').toBe(false);
    }
  });

  it('shows how much of the prefix is matched while it collects', () => {
    for (const step of traceSearch(WORDS, 'so', 3).steps.slice(3)) {
      const vars = step.panels.find((p) => p.kind === 'vars');
      if (vars?.kind === 'vars') expect(vars.vars.find((v) => v.name === 'matched so far')?.value).toBe('"so"');
    }
  });

  it('agrees with brute force on random words', () => {
    const rand = seededRandom(59);
    const word = (max: number) => Array.from({ length: 1 + randomInt(rand, max) }, () => 'abc'[randomInt(rand, 3)]).join('');
    for (let trial = 0; trial < 300; trial++) {
      const words = Array.from({ length: randomInt(rand, 7) }, () => word(6));
      const prefix = randomInt(rand, 4) === 0 ? '' : word(3);
      const limit = 1 + randomInt(rand, 5);
      const trace = traceSearch(words, prefix, limit);
      expect(trace.result).toEqual(bruteForce(words, prefix, limit));
      expect(traceInsert(words).result).toEqual([...new Set(words)].sort());
      if (trial % 25 === 0) {
        expectWellFormed(trace, code('search'));
        expectWellFormed(traceInsert(words), code('insert'));
      }
    }
  });
});

describe('algorithm', () => {
  it('runs every preset', () => {
    for (const preset of trie.presets) {
      const parsed = trie.parse({ ...trie.defaults, ...preset.values });
      if (!parsed.ok) throw new Error(`${preset.label}: ${parsed.error}`);
      expectWellFormed(trie.run(parsed.input), trie.pseudocode(parsed.input).length);
    }
  });

  it('normalises case and rejects bad input', () => {
    const parsed = trie.parse({ mode: 'search', words: 'Sofa, SOAP', prefix: 'SO', limit: '2' });
    expect(parsed.ok && parsed.input.words).toEqual(['sofa', 'soap']);
    expect(parsed.ok && parsed.input.prefix).toBe('so');
    expect(trie.parse({ mode: 'insert', words: 'a, b, c, d, e, f, g' }).ok).toBe(false);
    expect(trie.parse({ mode: 'insert', words: 'abcdefg' }).ok).toBe(false);
    expect(trie.parse({ mode: 'insert', words: 'café' }).ok).toBe(false);
    expect(trie.parse({ mode: 'search', words: 'a', prefix: 'a1', limit: '2' }).ok).toBe(false);
    expect(trie.parse({ mode: 'search', words: 'a', prefix: 'a', limit: '6' }).ok).toBe(false);
  });
});
