/**
 * Sliding window, three ways:
 *  - fixed:  the best sum of k consecutive values (window of constant size)
 *  - unique: the longest run with no repeated character (grows and shrinks)
 *  - rate:   a sliding-window-log rate limiter (the engineering use)
 *
 * Mirrors examples/.../dsa/slidingwindow/SlidingWindow.java and
 * SlidingWindowRateLimiter.java. Tests check both against the same cases.
 */
import { fail, ok, parseIntList, parseIntValue, parseText, show } from './input.ts';
import type { Algorithm, Cell, CellState, ParseResult, Step, Trace } from './types.ts';

export type SlidingWindowInput =
  | { mode: 'fixed'; values: number[]; k: number }
  | { mode: 'unique'; text: string }
  | { mode: 'rate'; times: number[]; window: number; limit: number };

// ---------------------------------------------------------------- fixed size

export interface FixedResult {
  best: number;
  start: number;
}

const FIXED_CODE = [
  'sum = values[0] + … + values[k-1]',
  'best = sum; bestStart = 0',
  'for right from k to n-1:',
  '    sum += values[right]        // value entering',
  '    sum -= values[right - k]    // value leaving',
  '    if sum > best: best = sum; bestStart = right-k+1',
  'return best',
];

export function traceFixed(values: number[], k: number): Trace<FixedResult> {
  if (k < 1 || k > values.length) throw new Error('k must be between 1 and the number of values');
  const steps: Step[] = [];
  const n = values.length;

  const cells = (from: number, to: number, extra: Record<number, CellState> = {}): Cell[] =>
    values.map((v, i) => ({
      value: String(v),
      state: extra[i] ?? (i >= from && i <= to ? 'window' : 'default'),
    }));

  let sum = 0;
  for (let i = 0; i < k; i++) {
    sum += values[i] ?? 0;
    steps.push({
      text: `Build the first window: add ${values[i]} (index ${i}). Running sum is ${sum}.`,
      line: 0,
      panels: [
        { kind: 'sequence', title: 'Values', cells: cells(0, i, { [i]: 'active' }), indices: true, spans: [{ from: 0, to: i, label: 'window' }] },
        { kind: 'vars', title: 'State', vars: [{ name: 'k', value: String(k) }, { name: 'sum', value: String(sum), state: 'active' }] },
      ],
    });
  }

  let best = sum;
  let bestStart = 0;
  steps.push({
    text: `The first window holds ${k} value${k === 1 ? '' : 's'} with sum ${sum}. It is the best so far.`,
    line: 1,
    panels: [
      { kind: 'sequence', title: 'Values', cells: cells(0, k - 1), indices: true, spans: [{ from: 0, to: k - 1, label: 'window' }] },
      { kind: 'vars', title: 'State', vars: [{ name: 'sum', value: String(sum) }, { name: 'best', value: String(best), state: 'found' }, { name: 'bestStart', value: '0' }] },
    ],
  });

  for (let right = k; right < n; right++) {
    const leaving = right - k;
    const entering = values[right] ?? 0;
    const left = leaving + 1;
    sum += entering;
    sum -= values[leaving] ?? 0;
    steps.push({
      text: `Slide right: ${entering} enters at index ${right} and ${values[leaving]} leaves from index ${leaving}. The sum changes by ${entering - (values[leaving] ?? 0)} to ${sum}, with no re-adding.`,
      line: 4,
      panels: [
        {
          kind: 'sequence',
          title: 'Values',
          cells: cells(left, right, { [right]: 'active', [leaving]: 'removed' }),
          indices: true,
          spans: [{ from: left, to: right, label: 'window' }],
          pointers: [
            { index: left, label: 'left' },
            { index: right, label: 'right' },
          ],
        },
        { kind: 'vars', title: 'State', vars: [{ name: 'sum', value: String(sum), state: 'active' }, { name: 'best', value: String(best) }, { name: 'bestStart', value: String(bestStart) }] },
      ],
    });
    const better = sum > best;
    if (better) {
      best = sum;
      bestStart = left;
    }
    steps.push({
      text: better
        ? `${sum} beats the best so far, so the best window now starts at index ${left}.`
        : `${sum} is not more than the best (${best}), so the best stays.`,
      line: 5,
      panels: [
        { kind: 'sequence', title: 'Values', cells: cells(left, right), indices: true, spans: [{ from: left, to: right, label: 'window' }] },
        { kind: 'vars', title: 'State', vars: [{ name: 'sum', value: String(sum), state: 'compare' }, { name: 'best', value: String(best), state: better ? 'found' : 'default' }, { name: 'bestStart', value: String(bestStart) }] },
      ],
    });
  }

  steps.push({
    text: `Done after one pass. The best ${k} consecutive values start at index ${bestStart} and sum to ${best}.`,
    line: 6,
    panels: [
      {
        kind: 'sequence',
        title: 'Values',
        cells: values.map((v, i) => ({ value: String(v), state: i >= bestStart && i < bestStart + k ? 'found' : 'muted' })),
        indices: true,
        spans: [{ from: bestStart, to: bestStart + k - 1, label: 'best' }],
      },
      { kind: 'vars', title: 'Answer', vars: [{ name: 'best', value: String(best), state: 'found' }, { name: 'bestStart', value: String(bestStart) }] },
    ],
  });

  return { steps, result: { best, start: bestStart }, resultText: `Best sum of ${k} consecutive values: ${best}, starting at index ${bestStart}.` };
}

// --------------------------------------------------------- longest no repeat

export interface UniqueResult {
  length: number;
  start: number;
}

const UNIQUE_CODE = [
  'lastSeen = empty map; left = 0; best = 0',
  'for right from 0 to n-1:',
  '    c = text[right]',
  '    if c in lastSeen and lastSeen[c] >= left:',
  '        left = lastSeen[c] + 1      // jump past the repeat',
  '    lastSeen[c] = right',
  '    best = max(best, right - left + 1)',
  'return best',
];

export function traceUnique(text: string): Trace<UniqueResult> {
  const chars = Array.from(text); // code points, so emoji count as one character
  const steps: Step[] = [];
  const lastSeen = new Map<string, number>();
  let left = 0;
  let best = 0;
  let bestStart = 0;

  const mapPanel = (highlight?: string) => ({
    kind: 'table' as const,
    title: 'lastSeen (character → index)',
    corner: 'char',
    columns: ['index'],
    rows: [...lastSeen.entries()].map(([c, i]) => ({
      header: show(c),
      cells: [{ value: String(i), state: (c === highlight ? 'active' : i < left ? 'muted' : 'default') as CellState }],
    })),
  });

  const row = (right: number, states: Record<number, CellState> = {}): Cell[] =>
    chars.map((c, i) => ({
      value: show(c),
      state: states[i] ?? (i < left ? 'muted' : i >= left && i <= right ? 'window' : 'default'),
    }));

  if (chars.length === 0) {
    steps.push({
      text: 'The text is empty, so there is no character to scan. The longest run is 0.',
      line: 7,
      panels: [{ kind: 'sequence', title: 'Text', cells: [], emptyText: '(empty text)' }],
    });
    return { steps, result: { length: 0, start: 0 }, resultText: 'Longest run without a repeat: 0 characters.' };
  }

  steps.push({
    text: 'Start with an empty window and an empty lastSeen map.',
    line: 0,
    panels: [
      { kind: 'sequence', title: 'Text', cells: chars.map((c) => ({ value: show(c) })), indices: true },
      { kind: 'vars', title: 'State', vars: [{ name: 'left', value: '0' }, { name: 'best', value: '0' }] },
    ],
  });

  for (let right = 0; right < chars.length; right++) {
    const c = chars[right] ?? '';
    const seen = lastSeen.get(c);
    if (seen !== undefined && seen >= left) {
      steps.push({
        text: `"${show(c)}" at index ${right} repeats the one at index ${seen}, which is inside the window.`,
        line: 3,
        panels: [
          { kind: 'sequence', title: 'Text', cells: row(right - 1, { [right]: 'active', [seen]: 'compare' }), indices: true, spans: right - 1 >= left ? [{ from: left, to: right - 1, label: 'window' }] : [], pointers: [{ index: left, label: 'left' }, { index: right, label: 'right' }] },
          mapPanel(c),
        ],
      });
      left = seen + 1;
      steps.push({
        text: `Shrink: move left to ${left}, just past the earlier "${show(c)}". Everything before it is out of the window.`,
        line: 4,
        panels: [
          { kind: 'sequence', title: 'Text', cells: row(right, { [right]: 'active' }), indices: true, spans: [{ from: left, to: right, label: 'window' }], pointers: [{ index: left, label: 'left' }, { index: right, label: 'right' }] },
          mapPanel(c),
        ],
      });
    }
    lastSeen.set(c, right);
    const length = right - left + 1;
    const improved = length > best;
    if (improved) {
      best = length;
      bestStart = left;
    }
    steps.push({
      text: improved
        ? `Grow: the window "${chars.slice(left, right + 1).map(show).join('')}" has ${length} distinct characters, the longest so far.`
        : `Grow: the window has ${length} distinct characters; the best is still ${best}.`,
      line: 6,
      panels: [
        { kind: 'sequence', title: 'Text', cells: row(right, { [right]: 'active' }), indices: true, spans: [{ from: left, to: right, label: 'window' }], pointers: [{ index: left, label: 'left' }, { index: right, label: 'right' }] },
        mapPanel(c),
        { kind: 'vars', title: 'State', vars: [{ name: 'left', value: String(left) }, { name: 'length', value: String(length) }, { name: 'best', value: String(best), state: improved ? 'found' : 'default' }] },
      ],
    });
  }

  steps.push({
    text: `Done in one pass: each index entered the window once, and left only moved forward. The longest run is ${best}.`,
    line: 7,
    panels: [
      {
        kind: 'sequence',
        title: 'Text',
        cells: chars.map((c, i) => ({ value: show(c), state: i >= bestStart && i < bestStart + best ? 'found' : 'muted' })),
        indices: true,
        spans: [{ from: bestStart, to: bestStart + best - 1, label: 'longest' }],
      },
      { kind: 'vars', title: 'Answer', vars: [{ name: 'best', value: String(best), state: 'found' }, { name: 'start', value: String(bestStart) }] },
    ],
  });

  return {
    steps,
    result: { length: best, start: bestStart },
    resultText: `Longest run without a repeat: ${best} character${best === 1 ? '' : 's'} ("${chars.slice(bestStart, bestStart + best).join('')}").`,
  };
}

// ------------------------------------------------------------- rate limiter

const RATE_CODE = [
  'log = empty queue of accepted request times',
  'for each request at time t:',
  '    while log is not empty and t - log.first >= window:',
  '        log.removeFirst()          // too old to count',
  '    if log.size < limit:',
  '        log.addLast(t); allow',
  '    else: reject',
];

export function traceRate(times: number[], window: number, limit: number): Trace<boolean[]> {
  const steps: Step[] = [];
  const decisions: boolean[] = [];
  const log: number[] = [];

  const requests = (current: number): Cell[] =>
    times.map((t, i) => ({
      value: String(t),
      state: i === current ? 'active' : i < current ? (decisions[i] ? 'found' : 'removed') : 'default',
      note: i < current ? (decisions[i] ? 'ok' : 'no') : undefined,
    })) as Cell[];

  const logPanel = (evicted: number[] = []) => ({
    kind: 'sequence' as const,
    title: `Accepted in the last ${window}s (the log)`,
    cells: [...evicted.map((t) => ({ value: String(t), state: 'removed' as CellState })), ...log.map((t) => ({ value: String(t), state: 'window' as CellState }))],
    emptyText: '(empty)',
  });

  if (times.length === 0) {
    steps.push({ text: 'No requests arrive, so nothing is allowed or rejected.', line: 0, panels: [{ kind: 'sequence', title: 'Requests (time in seconds)', cells: [], emptyText: '(no requests)' }] });
    return { steps, result: [], resultText: 'No requests.' };
  }

  steps.push({
    text: `Allow at most ${limit} request${limit === 1 ? '' : 's'} in any ${window}-second window. The log starts empty.`,
    line: 0,
    panels: [
      { kind: 'sequence', title: 'Requests (time in seconds)', cells: requests(-1), indices: true },
      logPanel(),
    ],
  });

  times.forEach((t, i) => {
    const evicted: number[] = [];
    while (log.length > 0 && t - (log[0] ?? 0) >= window) evicted.push(log.shift() ?? 0);
    if (evicted.length > 0) {
      steps.push({
        text: `A request arrives at ${t}s. Requests at or before ${t - window}s are ${window}s old or more, so ${evicted.join(', ')} leave${evicted.length === 1 ? 's' : ''} the window.`,
        line: 3,
        panels: [
          { kind: 'sequence', title: 'Requests (time in seconds)', cells: requests(i), indices: true },
          logPanel(evicted),
          { kind: 'vars', title: 'Check', vars: [{ name: 't', value: `${t}s` }, { name: 'counts after', value: `${t - window}s` }, { name: 'in window', value: `${log.length} of ${limit}` }] },
        ],
      });
    }
    const allowed = log.length < limit;
    decisions.push(allowed);
    if (allowed) log.push(t);
    steps.push({
      text: allowed
        ? `${evicted.length > 0 ? '' : `A request arrives at ${t}s. `}The window held ${log.length - 1} of ${limit}, so it is allowed and logged.`
        : `${evicted.length > 0 ? '' : `A request arrives at ${t}s. `}The window already holds ${limit}, so it is rejected (HTTP 429 in a real API).`,
      line: allowed ? 5 : 6,
      panels: [
        { kind: 'sequence', title: 'Requests (time in seconds)', cells: requests(i).map((c, j) => (j === i ? { ...c, state: allowed ? 'found' : 'removed', note: allowed ? 'ok' : 'no' } : c)), indices: true },
        logPanel(),
        { kind: 'vars', title: 'Check', vars: [{ name: 't', value: `${t}s` }, { name: 'in window', value: `${log.length} of ${limit}`, state: allowed ? 'found' : 'removed' }] },
      ],
    });
  });

  const allowedCount = decisions.filter(Boolean).length;
  steps.push({
    text: `Done. ${allowedCount} of ${times.length} requests were allowed. The log never held more than ${limit} times, so memory stays bounded by the limit.`,
    line: 1,
    panels: [
      { kind: 'sequence', title: 'Requests (time in seconds)', cells: times.map((t, i) => ({ value: String(t), state: decisions[i] ? 'found' : 'removed', note: decisions[i] ? 'ok' : 'no' })), indices: true },
      logPanel(),
    ],
  });

  return { steps, result: decisions, resultText: `Allowed ${allowedCount} of ${times.length} requests.` };
}

// ---------------------------------------------------------------- algorithm

export const slidingWindow: Algorithm<SlidingWindowInput, unknown> = {
  id: 'sliding-window',
  title: 'Sliding window',
  fields: [
    {
      name: 'mode',
      label: 'Problem',
      kind: 'select',
      options: [
        { value: 'fixed', label: 'Best sum of k consecutive values (fixed window)' },
        { value: 'unique', label: 'Longest run with no repeats (growing and shrinking)' },
        { value: 'rate', label: 'Rate limiter: sliding window log' },
      ],
    },
    { name: 'values', label: 'Values (comma separated)', kind: 'text', help: 'Up to 16 whole numbers, e.g. daily orders.', showWhen: { field: 'mode', values: ['fixed'] } },
    { name: 'k', label: 'Window size k', kind: 'number', showWhen: { field: 'mode', values: ['fixed'] } },
    { name: 'text', label: 'Text', kind: 'text', help: 'Up to 20 characters.', showWhen: { field: 'mode', values: ['unique'] } },
    { name: 'times', label: 'Request times in seconds', kind: 'text', help: 'Up to 16, in order, e.g. 1, 2, 2, 5.', showWhen: { field: 'mode', values: ['rate'] } },
    { name: 'window', label: 'Window (seconds)', kind: 'number', showWhen: { field: 'mode', values: ['rate'] } },
    { name: 'limit', label: 'Limit per window', kind: 'number', showWhen: { field: 'mode', values: ['rate'] } },
  ],
  defaults: { mode: 'unique', values: '4, 2, 12, 3, 8, 1, 9, 7', k: '3', text: 'shopshoes', times: '1, 2, 3, 3, 5, 8, 9, 9, 10', window: '5', limit: '3' },
  presets: [
    { label: 'Repeats: "shopshoes"', values: { mode: 'unique', text: 'shopshoes' } },
    { label: 'All the same: "aaaa"', values: { mode: 'unique', text: 'aaaa' } },
    { label: 'Empty text', values: { mode: 'unique', text: '' } },
    { label: 'Orders, k = 3', values: { mode: 'fixed', values: '4, 2, 12, 3, 8, 1, 9, 7', k: '3' } },
    { label: 'Negative values, k = 2', values: { mode: 'fixed', values: '-3, -1, -4, -1, -5', k: '2' } },
    { label: 'Burst of requests', values: { mode: 'rate', times: '1, 2, 3, 3, 5, 8, 9, 9, 10', window: '5', limit: '3' } },
  ],
  parse(values): ParseResult<SlidingWindowInput> {
    const mode = values.mode ?? 'unique';
    if (mode === 'fixed') {
      const list = parseIntList(values.values ?? '', { label: 'Values', minLength: 1, maxLength: 16 });
      if (!list.ok) return fail(list.error);
      const k = parseIntValue(values.k ?? '', 'Window size k', 1, list.value.length);
      if (!k.ok) return fail(k.error);
      return ok({ mode: 'fixed', values: list.value, k: k.value });
    }
    if (mode === 'unique') {
      const text = parseText(values.text ?? '', 'Text', 20);
      if (!text.ok) return fail(text.error);
      return ok({ mode: 'unique', text: text.value });
    }
    if (mode === 'rate') {
      const times = parseIntList(values.times ?? '', { label: 'Request times', min: 0, max: 999, maxLength: 16 });
      if (!times.ok) return fail(times.error);
      if (times.value.some((t, i) => i > 0 && t < (times.value[i - 1] ?? 0))) return fail('Request times: list them in time order.');
      const window = parseIntValue(values.window ?? '', 'Window', 1, 100);
      if (!window.ok) return fail(window.error);
      const limit = parseIntValue(values.limit ?? '', 'Limit', 1, 10);
      if (!limit.ok) return fail(limit.error);
      return ok({ mode: 'rate', times: times.value, window: window.value, limit: limit.value });
    }
    return fail('Choose a problem.');
  },
  run(input) {
    if (input.mode === 'fixed') return traceFixed(input.values, input.k);
    if (input.mode === 'unique') return traceUnique(input.text);
    return traceRate(input.times, input.window, input.limit);
  },
  pseudocode(input) {
    if (input.mode === 'fixed') return FIXED_CODE;
    if (input.mode === 'unique') return UNIQUE_CODE;
    return RATE_CODE;
  },
};
