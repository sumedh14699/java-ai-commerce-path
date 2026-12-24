/**
 * One-dimensional dynamic programming, three ways, each filling a table from left to right:
 *  - stairs: ways to climb n steps, 1 or 2 at a time
 *  - robber: the most value from a row of items when no two neighbours may both be taken
 *  - coins:  the fewest coins (or packs) that make an exact amount
 *
 * Mirrors examples/.../dsa/dp/LinearDp.java and PackSizes.java. Each step shows the cells it
 * reads and the cell it writes, so you can see that every entry is worked out once.
 */
import { fail, ok, parseIntList, parseIntValue } from './input.ts';
import type { Algorithm, Cell, CellState, Panel, ParseResult, Pointer, Step, Trace } from './types.ts';

export type Dp1dMode = 'stairs' | 'robber' | 'coins';

export interface Dp1dInput {
  mode: Dp1dMode;
  /** stairs: steps to climb; coins: the amount. */
  n: number;
  /** robber: item values; coins: coin values. */
  values: number[];
}

function tablePanel(title: string, values: Array<string>, states: CellState[], pointers: Pointer[]): Panel {
  return {
    kind: 'sequence',
    title,
    cells: values.map((value, i): Cell => ({ value, state: states[i] ?? 'default' })),
    pointers,
    indices: true,
  };
}

// ---------------------------------------------------------------- stairs

const STAIRS_CODE = [
  'ways[0] = 1; ways[1] = 1                  // nothing to climb, or one step',
  'for i in 2 .. n:',
  '    ways[i] = ways[i - 1] + ways[i - 2]   // the last move was 1 step, or 2',
  'answer: ways[n]',
];

export function traceStairs(n: number): Trace<number> {
  const size = Math.max(2, n + 1);
  const ways: Array<number | null> = Array.from({ length: size }, () => null);
  const steps: Step[] = [];
  const push = (text: string, line: number, write: number[], read: number[], finished = false) => {
    const states = ways.map((w, i): CellState => {
      if (finished) return i === n ? 'found' : i > n ? 'muted' : 'done';
      if (write.includes(i)) return 'active';
      if (read.includes(i)) return 'compare';
      return w === null ? 'muted' : 'done';
    });
    const pointers: Pointer[] = finished ? [{ index: n, label: 'answer' }] : write.map((i) => ({ index: i, label: 'i' }));
    steps.push({ text, line, panels: [tablePanel('ways[i]: ways to climb i steps', ways.map((w) => (w === null ? '?' : String(w))), states, pointers)] });
  };
  ways[0] = 1;
  ways[1] = 1;
  push('ways[0] = 1: there is one way to climb nothing, which is to do nothing. ways[1] = 1: a single step.', 0, [0, 1], []);
  for (let i = 2; i <= n; i++) {
    const a = ways[i - 1] ?? 0;
    const b = ways[i - 2] ?? 0;
    ways[i] = a + b;
    push(`ways[${i}] = ways[${i - 1}] + ways[${i - 2}] = ${a} + ${b} = ${a + b}. Every climb of ${i} ends with a 1-step move from ${i - 1} or a 2-step move from ${i - 2}.`, 2, [i], [i - 1, i - 2]);
  }
  const answer = ways[n] ?? 1;
  push(
    `ways[${n}] = ${answer}. Each entry was worked out once from two before it: ${Math.max(0, n - 1)} addition${n - 1 === 1 ? '' : 's'}, where plain recursion would make ${calls(n)} calls.`,
    3,
    [],
    [],
    true,
  );
  return { steps, result: answer, resultText: `${answer} way${answer === 1 ? '' : 's'} to climb ${n} step${n === 1 ? '' : 's'}.` };
}

/** Calls plain recursion makes for ways(n): c(0) = c(1) = 1, c(n) = 1 + c(n - 1) + c(n - 2). */
function calls(n: number): number {
  let before = 1;
  let last = 1;
  for (let i = 2; i <= n; i++) [before, last] = [last, 1 + last + before];
  return last;
}

// ---------------------------------------------------------------- robber

const ROBBER_CODE = [
  'best[0] = 0; best[1] = values[0]',
  'for i in 2 .. n:',
  '    best[i] = max(best[i - 1],                  // skip item i',
  '                  best[i - 2] + values[i - 1])  // take it, so skip the one before',
  'walk back from n to see which items were taken',
];

export interface RobberResult {
  best: number;
  taken: number[];
}

export function traceRobber(values: number[]): Trace<RobberResult> {
  const n = values.length;
  const best: Array<number | null> = Array.from({ length: n + 1 }, () => null);
  const steps: Step[] = [];
  let taken: number[] = [];
  const push = (text: string, line: number, write: number, read: number[], item: number, finished = false) => {
    const states = best.map((b, i): CellState => {
      if (finished) return i === n ? 'found' : 'done';
      if (i === write) return 'active';
      if (read.includes(i)) return 'compare';
      return b === null ? 'muted' : 'done';
    });
    steps.push({
      text,
      line,
      panels: [
        {
          kind: 'sequence',
          title: 'Items in a row',
          cells: values.map((v, i): Cell => ({ value: String(v), state: finished ? (taken.includes(i) ? 'found' : 'muted') : i === item ? 'active' : 'default' })),
          indices: true,
          emptyText: 'No items',
        },
        tablePanel(
          'best[i]: the most from the first i items',
          best.map((b) => (b === null ? '?' : String(b))),
          states,
          finished ? [{ index: n, label: 'answer' }] : write >= 0 ? [{ index: write, label: 'i' }] : [],
        ),
      ],
    });
  };
  best[0] = 0;
  if (n === 0) {
    push('There are no items, so the best is 0.', 0, 0, [], -1);
  } else {
    best[1] = values[0] ?? 0;
    push(`best[0] = 0: no items, nothing taken. best[1] = ${values[0]}: with one item, take it.`, 0, 1, [0], 0);
  }
  for (let i = 2; i <= n; i++) {
    const skip = best[i - 1] ?? 0;
    const take = (best[i - 2] ?? 0) + (values[i - 1] ?? 0);
    best[i] = Math.max(skip, take);
    const head = `Item ${i - 1} is worth ${values[i - 1]}. Skip it: best[${i - 1}] = ${skip}. Take it: best[${i - 2}] + ${values[i - 1]} = ${take}.`;
    push(take > skip ? `${head} Taking it is better: best[${i}] = ${take}.` : `${head} Skipping it is at least as good: best[${i}] = ${skip}.`, take > skip ? 3 : 2, i, [i - 1, i - 2], i - 1);
  }
  // Walk back: if best[i] equals best[i - 1], item i - 1 was skipped; otherwise it was taken.
  const picked: number[] = [];
  for (let i = n; i >= 1; ) {
    if (i >= 2 && best[i] === best[i - 1]) i--;
    else {
      picked.push(i - 1);
      i -= 2;
    }
  }
  taken = picked.reverse();
  const answer = best[n] ?? 0;
  push(
    n === 0
      ? 'The best is 0.'
      : `The best is ${answer}. Walking back through the table, an entry equal to the one before it means that item was skipped: take items ${taken.join(', ')}.`,
    4,
    -1,
    [],
    -1,
    true,
  );
  return { steps, result: { best: answer, taken }, resultText: `Best total ${answer}${taken.length > 0 ? `, from items ${taken.join(', ')}` : ''}.` };
}

// ---------------------------------------------------------------- coins

const COINS_CODE = [
  'fewest[0] = 0; every other amount starts at ∞',
  'for a in 1 .. amount:',
  '    for each coin c <= a, smallest first, with fewest[a - c] < ∞:',
  '        if fewest[a - c] + 1 < fewest[a]: fewest[a] = fewest[a - c] + 1; last[a] = c',
  'answer: fewest[amount], or impossible if it is still ∞; follow last[] back for the coins',
];

export interface CoinsResult {
  fewest: number;
  coins: number[];
}

export function traceCoins(coinValues: number[], amount: number): Trace<CoinsResult> {
  const coins = [...new Set(coinValues)].sort((a, b) => a - b);
  const fewest: Array<number | null> = Array.from({ length: amount + 1 }, () => null); // null: ∞
  const filled: boolean[] = fewest.map(() => false);
  const last: number[] = fewest.map(() => 0);
  const steps: Step[] = [];
  let used: number[] = [];
  const show = (f: number | null, i: number) => (!filled[i] ? '?' : f === null ? '∞' : String(f));
  const push = (text: string, line: number, write: number, read: number[], coin: number, finished = false, path: number[] = []) => {
    const states = fewest.map((f, i): CellState => {
      if (finished) return path.includes(i) ? 'found' : f === null ? 'muted' : 'done';
      if (i === write) return 'active';
      if (read.includes(i)) return 'compare';
      return !filled[i] ? 'muted' : f === null ? 'removed' : 'done';
    });
    steps.push({
      text,
      line,
      panels: [
        {
          kind: 'sequence',
          title: 'Coins (or pack sizes)',
          cells: coins.map((c): Cell => ({ value: String(c), state: finished ? (used.includes(c) ? 'found' : 'default') : c === coin ? 'active' : 'default' })),
          emptyText: 'No coins',
        },
        tablePanel(
          'fewest[a]: fewest coins that make exactly a',
          fewest.map((f, i) => show(f, i)),
          states,
          finished ? [{ index: amount, label: 'answer' }] : write >= 0 ? [{ index: write, label: 'a' }] : [],
        ),
      ],
    });
  };
  fewest[0] = 0;
  filled[0] = true;
  push('fewest[0] = 0: no coins make 0. Every other amount starts at ∞, meaning "not possible yet".', 0, 0, [], -1);
  for (let a = 1; a <= amount; a++) {
    filled[a] = true;
    const tries: string[] = [];
    const read: number[] = [];
    for (const c of coins) {
      if (c > a) break;
      const before = fewest[a - c] ?? null;
      if (before === null) {
        tries.push(`with ${c}, ${a - c} is impossible`);
        continue;
      }
      read.push(a - c);
      tries.push(`with ${c} last, 1 + fewest[${a - c}] = ${before + 1}`);
      const now = fewest[a] ?? null;
      if (now === null || before + 1 < now) {
        fewest[a] = before + 1;
        last[a] = c;
      }
    }
    const f = fewest[a] ?? null;
    push(
      tries.length === 0
        ? `a = ${a}: every coin is bigger than ${a}, so fewest[${a}] stays ∞.`
        : `a = ${a}: ${tries.join('; ')}. ${f === null ? `No coin works, so fewest[${a}] stays ∞.` : `The fewest is ${f}, ending with a ${last[a]}.`}`,
      f === null ? 2 : 3,
      a,
      read,
      f === null ? -1 : (last[a] ?? -1),
    );
  }
  const answer = fewest[amount] ?? null;
  const path: number[] = [];
  if (answer !== null) {
    for (let a = amount; a > 0; a -= last[a] ?? a) {
      path.push(a);
      used.push(last[a] ?? 0);
    }
    path.push(0);
  }
  used = used.sort((x, y) => x - y);
  push(
    answer === null
      ? `fewest[${amount}] is still ∞: no mix of these coins makes exactly ${amount}.`
      : `fewest[${amount}] = ${answer}. Following the last coin back from ${amount}${path.length > 1 ? ` (${path.join(' → ')})` : ''} gives ${used.length > 0 ? used.join(' + ') : 'no coins at all'}.`,
    4,
    -1,
    [],
    -1,
    true,
    path,
  );
  return {
    steps,
    result: { fewest: answer ?? -1, coins: used },
    resultText: answer === null ? `${amount} cannot be made exactly.` : `${answer} coin${answer === 1 ? '' : 's'}${used.length > 0 ? `: ${used.join(' + ')}` : ''}.`,
  };
}

// ---------------------------------------------------------------- algorithm

const MODES = ['stairs', 'robber', 'coins'] as const;

export const dp1d: Algorithm<Dp1dInput, unknown> = {
  id: 'dp-1d',
  title: '1D dynamic programming',
  fields: [
    {
      name: 'mode',
      label: 'Problem',
      kind: 'select',
      options: [
        { value: 'stairs', label: 'Climbing stairs: count the ways' },
        { value: 'robber', label: 'No two neighbours: the most value' },
        { value: 'coins', label: 'Fewest coins or packs for an exact amount' },
      ],
    },
    { name: 'steps', label: 'Steps to climb', kind: 'number', help: 'From 0 to 15.', showWhen: { field: 'mode', values: ['stairs'] } },
    { name: 'items', label: 'Item values in a row (comma separated)', kind: 'text', help: 'Up to 10 numbers from 0 to 99.', showWhen: { field: 'mode', values: ['robber'] } },
    { name: 'coins', label: 'Coin or pack sizes (comma separated)', kind: 'text', help: 'Up to 4 numbers from 1 to 20.', showWhen: { field: 'mode', values: ['coins'] } },
    { name: 'amount', label: 'Amount to make', kind: 'number', help: 'From 0 to 25.', showWhen: { field: 'mode', values: ['coins'] } },
  ],
  defaults: { mode: 'stairs', steps: '6', items: '6, 9, 7, 2, 1, 8', coins: '1, 5, 6', amount: '11' },
  presets: [
    { label: 'Stairs: 6 steps', values: { mode: 'stairs', steps: '6' } },
    { label: 'No two neighbours', values: { mode: 'robber', items: '6, 9, 7, 2, 1, 8' } },
    { label: 'Coins 1, 5, 6 for 11', values: { mode: 'coins', coins: '1, 5, 6', amount: '11' } },
    { label: 'Packs of 6 and 10 for 22', values: { mode: 'coins', coins: '6, 10', amount: '22' } },
    { label: 'Impossible amount', values: { mode: 'coins', coins: '4, 6', amount: '9' } },
  ],
  parse(values): ParseResult<Dp1dInput> {
    const raw = values.mode ?? 'stairs';
    const mode: Dp1dMode = MODES.find((m) => m === raw) ?? 'stairs';
    if (mode === 'stairs') {
      const n = parseIntValue(values.steps ?? '', 'Steps', 0, 15);
      return n.ok ? ok({ mode, n: n.value, values: [] }) : fail(n.error);
    }
    if (mode === 'robber') {
      const list = parseIntList(values.items ?? '', { label: 'Items', min: 0, max: 99, maxLength: 10 });
      return list.ok ? ok({ mode, n: 0, values: list.value }) : fail(list.error);
    }
    const coins = parseIntList(values.coins ?? '', { label: 'Coins', min: 1, max: 20, minLength: 1, maxLength: 4 });
    if (!coins.ok) return fail(coins.error);
    const amount = parseIntValue(values.amount ?? '', 'Amount', 0, 25);
    if (!amount.ok) return fail(amount.error);
    return ok({ mode, n: amount.value, values: coins.value });
  },
  run(input) {
    if (input.mode === 'robber') return traceRobber(input.values);
    if (input.mode === 'coins') return traceCoins(input.values, input.n);
    return traceStairs(input.n);
  },
  pseudocode(input) {
    if (input.mode === 'robber') return ROBBER_CODE;
    if (input.mode === 'coins') return COINS_CODE;
    return STAIRS_CODE;
  },
};
