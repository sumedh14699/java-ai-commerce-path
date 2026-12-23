import { describe, expect, it } from 'vitest';
import { ruleTokens, stack, traceBrackets, traceNextHigher, traceRule } from '../../../src/lib/algorithms/stack.ts';
import { expectWellFormed } from './trace-checks.ts';

// Same cases as StacksTest.java and PromotionRuleTest.java.

const bracketCode = stack.pseudocode({ mode: 'brackets', text: '' }).length;

describe('brackets', () => {
  it.each([
    ['{[()()]}', true],
    ['AND(a, OR(b, c))', true],
    ['(]', false],
    ['([)]', false],
    ['((', false],
    ['())', false],
    [')', false],
    ['', true],
    ['x', true],
    ['(', false],
  ])('%j is balanced: %s', (text, expected) => {
    const trace = traceBrackets(text);
    expect(trace.result).toBe(expected);
    expectWellFormed(trace, bracketCode);
  });

  it('agrees with a counting check on random bracket strings', () => {
    let seed = 5;
    const rand = () => (seed = (seed * 1103515245 + 12345) % 2147483648) / 2147483648;
    for (let trial = 0; trial < 500; trial++) {
      const text = Array.from({ length: Math.floor(rand() * 10) }, () => '()[]'[Math.floor(rand() * 4)]).join('');
      // Reference: repeatedly delete adjacent matching pairs.
      let rest = text;
      for (let prev = ''; prev !== rest; ) {
        prev = rest;
        rest = rest.replace(/\(\)|\[\]/g, '');
      }
      expect(traceBrackets(text).result, text).toBe(rest === '');
    }
  });
});

describe('days until a higher price', () => {
  const brute = (prices: number[]) =>
    prices.map((p, i) => {
      for (let j = i + 1; j < prices.length; j++) if ((prices[j] ?? 0) > p) return j - i;
      return 0;
    });

  it.each([
    [[73, 74, 75, 71, 69, 72, 76, 73], [1, 1, 4, 2, 1, 1, 0, 0]],
    [[], []],
    [[5], [0]],
    [[5, 5, 5], [0, 0, 0]],
    [[5, 4, 3], [0, 0, 0]],
    [[1, 2, 3], [1, 1, 0]],
  ])('%j waits %j', (prices, expected) => {
    const trace = traceNextHigher(prices);
    expect(trace.result).toEqual(expected);
    expectWellFormed(trace, stack.pseudocode({ mode: 'next-higher', prices }).length);
  });

  it('agrees with brute force and pushes and pops each day once', () => {
    let seed = 13;
    const rand = () => (seed = (seed * 1103515245 + 12345) % 2147483648) / 2147483648;
    for (let trial = 0; trial < 300; trial++) {
      const prices = Array.from({ length: Math.floor(rand() * 12) }, () => Math.floor(rand() * 6));
      const trace = traceNextHigher(prices);
      expect(trace.result).toEqual(brute(prices));
      const pops = trace.steps.filter((s) => s.line === 2).length;
      const pushes = trace.steps.filter((s) => s.line === 3).length;
      expect(pushes).toBe(prices.length);
      expect(pops).toBeLessThanOrEqual(prices.length);
    }
  });
});

describe('promotion rule', () => {
  const RULE = 'AND(MEMBER, OR(COUPON, FIRST_ORDER), NOT(SALE_ITEM))';
  const code = stack.pseudocode({ mode: 'rule', rule: '', facts: [] }).length;

  it.each([
    [['MEMBER', 'COUPON'], true],
    [['MEMBER'], false],
    [['MEMBER', 'FIRST_ORDER', 'SALE_ITEM'], false],
  ])('with %j the rule is %s', (facts, expected) => {
    const trace = traceRule(RULE, facts);
    expect(trace.result).toBe(expected);
    expectWellFormed(trace, code);
  });

  it('accepts a single fact', () => {
    expect(traceRule('MEMBER', ['MEMBER']).result).toBe(true);
    expect(traceRule('  MEMBER  ', []).result).toBe(false);
  });

  it('handles nested NOTs', () => {
    expect(traceRule('NOT(NOT(MEMBER))', ['MEMBER']).result).toBe(true);
    expect(traceRule('NOT(NOT(NOT(MEMBER)))', ['MEMBER']).result).toBe(false);
  });

  it('rejects malformed rules with the same messages as Java', () => {
    expect(() => traceRule('AND(MEMBER', [])).toThrow(/not closed/);
    expect(() => traceRule('MEMBER)', [])).toThrow(/nothing open/);
    expect(() => traceRule('AND()', [])).toThrow(/at least one/);
    expect(() => traceRule('NOT(A, B)', [])).toThrow(/exactly one/);
    expect(() => traceRule('A B', [])).toThrow(/after the end/);
    expect(() => traceRule('', [])).toThrow(/Empty/);
    expect(() => traceRule('AND(member)', [])).toThrow(/Unexpected/);
    expect(() => traceRule('A, B', [])).toThrow(/comma/);
  });

  it('rejects missing and misplaced commas, as Java does', () => {
    expect(() => traceRule('OR(COUPON FIRST_ORDER)', [])).toThrow('Expected a comma before FIRST_ORDER');
    expect(() => traceRule('AND(A NOT(B))', [])).toThrow('Expected a comma before NOT(');
    expect(() => traceRule('AND(A,,B)', [])).toThrow(/must follow a rule/);
    expect(() => traceRule('AND(,A)', [])).toThrow(/must follow a rule/);
    expect(() => traceRule('AND(A,)', [])).toThrow(/right after a comma/);
    expect(() => traceRule('AND(A)NOT(B)', [])).toThrow(/after the end/);
  });

  it('splits tokens like the Java tokenizer', () => {
    expect(ruleTokens(' AND( A ,OR(B, C)) ')).toEqual(['AND(', 'A', ',', 'OR(', 'B', ',', 'C', ')', ')']);
  });
});

describe('input', () => {
  it('runs every preset', () => {
    for (const preset of stack.presets) {
      const parsed = stack.parse({ ...stack.defaults, ...preset.values });
      if (!parsed.ok) throw new Error(`${preset.label}: ${parsed.error}`);
      expectWellFormed(stack.run(parsed.input), stack.pseudocode(parsed.input).length);
    }
  });

  it('upper-cases rules and facts, and explains bad rules', () => {
    const parsed = stack.parse({ mode: 'rule', rule: 'and(member, not(sale))', facts: 'member' });
    expect(parsed.ok && stack.run(parsed.input).result).toBe(true);
    expect(stack.parse({ mode: 'rule', rule: 'AND(MEMBER', facts: '' })).toEqual({ ok: false, error: expect.stringContaining('not closed') });
    expect(stack.parse({ mode: 'rule', rule: 'AND(A, B, C, D, E, F, G, H, I, J, K, L)', facts: '' })).toEqual({ ok: false, error: expect.stringContaining('24 tokens') });
    expect(stack.parse({ mode: 'next-higher', prices: '1, 1000' }).ok).toBe(false);
    expect(stack.parse({ mode: 'brackets', text: '('.repeat(25) }).ok).toBe(false);
  });
});
