/**
 * Stack, three ways:
 *  - brackets:    is every bracket closed by the most recent open one?
 *  - next-higher: days until a higher price, with a monotonic stack
 *  - rule:        evaluate a nested promotion rule with a stack of frames (the engineering use)
 *
 * Mirrors examples/.../dsa/stack/Stacks.java and PromotionRule.java.
 */
import { fail, ok, parseIntList, parseText, show } from './input.ts';
import type { Algorithm, Cell, CellState, Panel, ParseResult, Step, Trace } from './types.ts';

export type StackInput =
  | { mode: 'brackets'; text: string }
  | { mode: 'next-higher'; prices: number[] }
  | { mode: 'rule'; rule: string; facts: string[] };

// ---------------------------------------------------------------- brackets

const BRACKETS_CODE = [
  'for each character c:',
  '    if c opens a bracket: push c',
  '    else if c closes a bracket:',
  '        if stack is empty or pop() does not match c: return false',
  'return stack is empty           // anything still open is unbalanced',
];

const OPENER_FOR: Record<string, string> = { ')': '(', ']': '[', '}': '{' };
const isOpener = (c: string) => c === '(' || c === '[' || c === '{';

export function traceBrackets(text: string): Trace<boolean> {
  const chars = Array.from(text);
  const steps: Step[] = [];
  const open: number[] = []; // indices of open brackets, top last
  let at = -1;
  let bad = -1;

  const textCell = (c: string, i: number): Cell => {
    const bracket = isOpener(c) || c in OPENER_FOR;
    let state: CellState = 'default';
    if (i === bad) state = 'removed';
    else if (i === at) state = 'active';
    else if (!bracket) state = 'muted';
    else if (i < at) state = open.includes(i) ? 'compare' : 'done';
    return { value: show(c), state };
  };
  const panels = (popped?: number): Panel[] => [
    {
      kind: 'sequence',
      title: 'Text',
      cells: chars.map(textCell),
      indices: true,
      pointers: at >= 0 && at < chars.length ? [{ index: at, label: 'c' }] : [],
      emptyText: 'No characters',
    },
    {
      kind: 'sequence',
      title: 'Stack of open brackets',
      layout: 'stack',
      cells: [
        ...open.map((i): Cell => ({ value: chars[i] ?? '', note: `index ${i}` })),
        ...(popped === undefined ? [] : [{ value: chars[popped] ?? '', note: `index ${popped}`, state: 'removed' as CellState }]),
      ],
      emptyText: 'Empty: nothing is open',
    },
  ];

  steps.push({
    text:
      chars.length === 0
        ? 'There is no text, so nothing is left open. Empty text is balanced.'
        : 'Read the text left to right. Each opening bracket waits on the stack until its closing bracket arrives.',
    line: 0,
    panels: panels(),
  });

  for (let i = 0; i < chars.length; i++) {
    const c = chars[i] ?? '';
    at = i;
    if (isOpener(c)) {
      open.push(i);
      steps.push({ text: `"${c}" opens a bracket. Push it: it is now the most recent one still open.`, line: 1, panels: panels() });
    } else if (c in OPENER_FOR) {
      const want = OPENER_FOR[c] ?? '';
      const top = open.pop();
      if (top === undefined) {
        bad = i;
        steps.push({ text: `"${c}" closes a bracket, but the stack is empty: nothing is open to close.`, line: 3, panels: panels() });
        return { steps, result: false, resultText: `Not balanced: the "${c}" at index ${i} has nothing to close.` };
      }
      const got = chars[top] ?? '';
      if (got !== want) {
        bad = i;
        steps.push({
          text: `"${c}" needs "${want}", but the most recent open bracket is "${got}" at index ${top}. They cross, so stop.`,
          line: 3,
          panels: panels(top),
        });
        return { steps, result: false, resultText: `Not balanced: the "${c}" at index ${i} meets "${got}" from index ${top}.` };
      }
      steps.push({ text: `"${c}" closes the "${got}" from index ${top}, the most recent open bracket. Pop it.`, line: 3, panels: panels(top) });
    }
    // other characters are skipped without a step; they show faded
  }
  at = chars.length;
  if (chars.length > 0) {
    steps.push({
      text: open.length === 0 ? 'The end of the text, and the stack is empty: every bracket was closed in order.' : `The end of the text, but ${open.length} bracket${open.length === 1 ? ' is' : 's are'} still open.`,
      line: 4,
      panels: panels(),
    });
  }
  if (open.length > 0) {
    const first = open[open.length - 1] ?? 0;
    return { steps, result: false, resultText: `Not balanced: the "${chars[first]}" at index ${first} is never closed.` };
  }
  return { steps, result: true, resultText: 'Balanced: every bracket closes the most recent one still open.' };
}

// ---------------------------------------------------------------- next higher

const NEXT_CODE = [
  'for day from 0 to n-1:',
  '    while stack not empty and prices[top] < prices[day]:',
  '        earlier = pop(); wait[earlier] = day - earlier',
  '    push(day)',
  'days left on the stack keep wait = 0',
];

export function traceNextHigher(prices: number[]): Trace<number[]> {
  const steps: Step[] = [];
  const wait: Array<number | null> = prices.map(() => null);
  const stack: number[] = [];
  let day = -1;

  const panels = (popped?: number, answered?: number): Panel[] => [
    {
      kind: 'sequence',
      title: 'Price by day',
      cells: prices.map((p, i): Cell => ({
        value: String(p),
        state: i === day ? 'active' : i === popped ? 'compare' : stack.includes(i) ? 'window' : i < day ? 'done' : 'default',
      })),
      indices: true,
      pointers: day >= 0 && day < prices.length ? [{ index: day, label: 'day' }] : [],
      emptyText: 'No prices',
    },
    {
      kind: 'sequence',
      title: 'Stack: days still waiting',
      layout: 'stack',
      cells: [
        ...stack.map((i): Cell => ({ value: String(prices[i]), note: `day ${i}` })),
        ...(popped === undefined ? [] : [{ value: String(prices[popped]), note: `day ${popped}`, state: 'removed' as CellState }]),
      ],
      emptyText: 'Empty',
    },
    {
      kind: 'sequence',
      title: 'Days until a higher price',
      cells: wait.map((w, i): Cell => ({ value: w === null ? '?' : String(w), state: i === answered ? 'found' : w === null ? 'default' : 'done' })),
      indices: true,
      emptyText: 'No days',
    },
  ];

  steps.push({
    text:
      prices.length === 0
        ? 'There are no days, so there is nothing to answer.'
        : 'Walk through the days once. The stack holds days still waiting for a higher price; their prices never rise from bottom to top.',
    line: 0,
    panels: panels(),
  });

  for (day = 0; day < prices.length; day++) {
    const price = prices[day] ?? 0;
    let top = stack[stack.length - 1];
    while (top !== undefined && (prices[top] ?? 0) < price) {
      stack.pop();
      wait[top] = day - top;
      steps.push({
        text: `Day ${day}'s price, ${price}, beats day ${top}'s ${prices[top]}. Day ${top} waited ${day - top} day${day - top === 1 ? '' : 's'}. Pop it.`,
        line: 2,
        panels: panels(top, top),
      });
      top = stack[stack.length - 1];
    }
    stack.push(day);
    steps.push({
      text:
        top === undefined
          ? `Nothing is waiting below, so day ${day} (${price}) waits on its own. Push it.`
          : `${price} does not beat day ${top}'s ${prices[top]}, so the popping stops. Push day ${day} to wait too.`,
      line: 3,
      panels: panels(),
    });
  }
  day = prices.length;
  const result = wait.map((w) => w ?? 0);
  if (prices.length > 0) {
    for (let i = 0; i < wait.length; i++) wait[i] = wait[i] ?? 0;
    steps.push({
      text:
        stack.length === 0
          ? 'Every day found a higher price later.'
          : `The days left on the stack (${stack.join(', ')}) never see a higher price, so they stay 0. Each day was pushed once and popped at most once: O(n).`,
      line: 4,
      panels: panels(),
    });
  }
  return { steps, result, resultText: prices.length === 0 ? 'No days, no answers.' : `Days until a higher price: ${result.join(', ')}.` };
}

// ---------------------------------------------------------------- promotion rule

const RULE_CODE = [
  'for each token in the rule:',
  '    if token is AND( or OR( or NOT(: push a new frame',
  '    if token is a fact: add true or false to the top frame',
  '    if token is ")": value = combine(pop())',
  '        add value to the frame now on top, or keep it as the result',
  'return result',
];

const TOKEN = /\s*(AND\(|OR\(|NOT\(|\)|,|[A-Z][A-Z0-9_]*)/y;

/** Splits a rule into tokens, as PromotionRule.tokens does. Throws on anything else. */
export function ruleTokens(rule: string): string[] {
  const tokens: string[] = [];
  let at = 0;
  while (at < rule.length) {
    TOKEN.lastIndex = at;
    const m = TOKEN.exec(rule);
    if (!m) {
      if (rule.slice(at).trim() === '') break;
      throw new Error(`Unexpected text at position ${at}: ${rule.slice(at).trim()}`);
    }
    tokens.push(m[1] ?? '');
    at = TOKEN.lastIndex;
  }
  return tokens;
}

interface Frame {
  op: 'AND' | 'OR' | 'NOT';
  values: boolean[];
}

function combine(frame: Frame): boolean {
  const v = frame.values;
  if (frame.op === 'NOT') {
    if (v.length !== 1) throw new Error(`NOT takes exactly one rule, got ${v.length}`);
    return !v[0];
  }
  if (v.length === 0) throw new Error(`${frame.op} needs at least one rule`);
  return frame.op === 'AND' ? !v.includes(false) : v.includes(true);
}

const frameText = (f: Frame) => `${f.op}(${f.values.join(', ')}`;

export function traceRule(rule: string, facts: string[]): Trace<boolean> {
  const tokens = ruleTokens(rule);
  const truth = new Set(facts);
  const steps: Step[] = [];
  const stack: Frame[] = [];
  let result: boolean | null = null;
  let at = -1;
  let previous = ''; // the token before this one
  const afterSeparator = () => previous.endsWith('(') || previous === ',';
  /** Inside an operator, a rule must come straight after the opening bracket or a comma. */
  const requireSeparatorBefore = (token: string) => {
    if (stack.length > 0 && !afterSeparator()) throw new Error(`Expected a comma before ${token}`);
  };

  const panels = (popped?: Frame, value?: boolean): Panel[] => [
    {
      kind: 'sequence',
      title: 'Rule, as tokens',
      cells: tokens.map((t, i): Cell => ({ value: t, state: i === at ? 'active' : i < at ? 'done' : t === ',' ? 'muted' : 'default' })),
      pointers: at >= 0 && at < tokens.length ? [{ index: at, label: 'token' }] : [],
      emptyText: 'No tokens',
    },
    {
      kind: 'sequence',
      title: 'Stack of open operators',
      layout: 'stack',
      cells: [
        ...stack.map((f): Cell => ({ value: frameText(f) })),
        ...(popped ? [{ value: `${frameText(popped)})`, note: `= ${value}`, state: 'removed' as CellState }] : []),
      ],
      emptyText: 'Empty',
    },
    {
      kind: 'vars',
      title: 'Facts about this cart',
      vars: [
        { name: 'true', value: facts.length === 0 ? 'none' : facts.join(', ') },
        ...(result === null ? [] : [{ name: 'result', value: String(result), state: 'found' as CellState }]),
      ],
    },
  ];
  const add = (value: boolean, token: string): void => {
    const top = stack[stack.length - 1];
    if (top) {
      top.values.push(value);
      return;
    }
    if (result !== null) throw new Error(`Text after the end of the rule: ${token}`);
    result = value;
  };

  steps.push({ text: 'Read the rule one token at a time. Each open operator gets a frame on the stack that collects its inputs.', line: 0, panels: panels() });

  for (let i = 0; i < tokens.length; i++) {
    const token = tokens[i] ?? '';
    at = i;
    if (token === 'AND(' || token === 'OR(' || token === 'NOT(') {
      if (result !== null) throw new Error(`Text after the end of the rule: ${token}`);
      requireSeparatorBefore(token);
      stack.push({ op: token.slice(0, -1) as Frame['op'], values: [] });
      steps.push({ text: `${token.slice(0, -1)} opens. Push a new frame for its inputs.`, line: 1, panels: panels() });
    } else if (token === ',') {
      if (stack.length === 0) throw new Error('A comma outside any operator');
      if (afterSeparator()) throw new Error('A comma must follow a rule');
    } else if (token === ')') {
      if (stack.length === 0) throw new Error("A ')' with nothing open");
      if (previous === ',') throw new Error("A ')' right after a comma");
      const done = stack.pop();
      if (!done) throw new Error("A ')' with nothing open");
      const value = combine(done);
      add(value, token);
      const below = stack[stack.length - 1];
      steps.push({
        text: `")" closes ${done.op}: ${done.op} of ${done.values.join(', ')} is ${value}. ${below ? `Pop it and hand ${value} to the ${below.op} below.` : 'That was the outermost operator, so it is the answer.'}`,
        line: below ? 4 : 3,
        panels: panels(done, value),
      });
    } else {
      const value = truth.has(token);
      const top = stack[stack.length - 1];
      requireSeparatorBefore(token);
      add(value, token);
      steps.push({
        text: top ? `${token} is ${value} for this cart. Add ${value} to the ${top.op} frame on top.` : `The whole rule is the fact ${token}, which is ${value}.`,
        line: 2,
        panels: panels(),
      });
    }
    previous = token;
  }
  if (stack.length > 0) throw new Error(`${stack.length} operator(s) not closed`);
  if (result === null) throw new Error('Empty rule');
  at = tokens.length;
  steps.push({ text: `The stack is empty and every token is read. The rule is ${result}.`, line: 5, panels: panels() });
  return {
    steps,
    result,
    resultText: result ? 'The promotion applies: the rule is true for this cart.' : 'The promotion does not apply: the rule is false for this cart.',
  };
}

// ---------------------------------------------------------------- algorithm

const MAX_TOKENS = 24;

export const stack: Algorithm<StackInput, unknown> = {
  id: 'stack',
  title: 'Stack',
  fields: [
    {
      name: 'mode',
      label: 'Problem',
      kind: 'select',
      options: [
        { value: 'brackets', label: 'Balanced brackets' },
        { value: 'next-higher', label: 'Days until a higher price (monotonic stack)' },
        { value: 'rule', label: 'Evaluate a nested promotion rule' },
      ],
    },
    { name: 'text', label: 'Text with brackets', kind: 'text', help: 'Up to 24 characters. ( ) [ ] { } count; anything else is skipped.', showWhen: { field: 'mode', values: ['brackets'] } },
    { name: 'prices', label: 'Price for each day (comma separated)', kind: 'text', help: 'Up to 12 whole numbers from 0 to 999.', showWhen: { field: 'mode', values: ['next-higher'] } },
    {
      name: 'rule',
      label: 'Rule',
      kind: 'text',
      help: 'AND( ), OR( ) and NOT( ) around fact names, such as AND(MEMBER, NOT(SALE)). Up to 24 tokens.',
      showWhen: { field: 'mode', values: ['rule'] },
    },
    { name: 'facts', label: 'Facts that are true (comma separated)', kind: 'text', help: 'Any fact not listed is false.', showWhen: { field: 'mode', values: ['rule'] } },
  ],
  defaults: {
    mode: 'brackets',
    text: '{[()()]}',
    prices: '120, 115, 118, 130, 125, 110, 140, 135',
    rule: 'AND(MEMBER, OR(COUPON, FIRST_ORDER), NOT(SALE_ITEM))',
    facts: 'MEMBER, COUPON',
  },
  presets: [
    { label: 'Balanced: {[()()]}', values: { mode: 'brackets', text: '{[()()]}' } },
    { label: 'Crossed: ([)]', values: { mode: 'brackets', text: '([)]' } },
    { label: 'Left open: ((', values: { mode: 'brackets', text: '((' } },
    { label: 'Daily prices', values: { mode: 'next-higher', prices: '120, 115, 118, 130, 125, 110, 140, 135' } },
    { label: 'Prices only fall', values: { mode: 'next-higher', prices: '9, 7, 5, 3' } },
    { label: 'Rule: applies', values: { mode: 'rule', rule: 'AND(MEMBER, OR(COUPON, FIRST_ORDER), NOT(SALE_ITEM))', facts: 'MEMBER, COUPON' } },
    { label: 'Rule: sale item blocks it', values: { mode: 'rule', rule: 'AND(MEMBER, OR(COUPON, FIRST_ORDER), NOT(SALE_ITEM))', facts: 'MEMBER, FIRST_ORDER, SALE_ITEM' } },
  ],
  parse(values): ParseResult<StackInput> {
    const mode = values.mode ?? 'brackets';
    if (mode === 'next-higher') {
      const prices = parseIntList(values.prices ?? '', { label: 'Prices', min: 0, max: 999, maxLength: 12 });
      return prices.ok ? ok({ mode: 'next-higher', prices: prices.value }) : fail(prices.error);
    }
    if (mode === 'rule') {
      const rule = (values.rule ?? '').toUpperCase();
      const facts = (values.facts ?? '')
        .toUpperCase()
        .split(',')
        .map((f) => f.trim())
        .filter(Boolean);
      if (facts.length > 8) return fail('Facts: list at most 8.');
      const bad = facts.find((f) => !/^[A-Z][A-Z0-9_]*$/.test(f));
      if (bad) return fail(`Facts: "${bad}" is not a fact name. Use letters, digits and _ only.`);
      try {
        const tokens = ruleTokens(rule);
        if (tokens.length > MAX_TOKENS) return fail(`Rule: keep it to ${MAX_TOKENS} tokens or fewer; this one has ${tokens.length}.`);
        traceRule(rule, facts); // the same checks PromotionRule.evaluate makes
      } catch (error) {
        return fail(`Rule: ${error instanceof Error ? error.message : String(error)}.`);
      }
      return ok({ mode: 'rule', rule, facts });
    }
    const text = parseText(values.text ?? '', 'Text', 24);
    return text.ok ? ok({ mode: 'brackets', text: text.value }) : fail(text.error);
  },
  run(input) {
    if (input.mode === 'next-higher') return traceNextHigher(input.prices);
    if (input.mode === 'rule') return traceRule(input.rule, input.facts);
    return traceBrackets(input.text);
  },
  pseudocode(input) {
    if (input.mode === 'next-higher') return NEXT_CODE;
    if (input.mode === 'rule') return RULE_CODE;
    return BRACKETS_CODE;
  },
};
