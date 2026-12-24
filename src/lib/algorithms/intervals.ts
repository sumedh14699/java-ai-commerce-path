/**
 * Intervals on a timeline, three ways:
 *  - merge:  sort by start, then extend the last merged range or start a new one
 *  - insert: add one interval to a sorted list of separate ones, joining where needed
 *  - most:   the most intervals running at once, by sweeping sorted starts and ends
 *
 * Mirrors examples/.../dsa/intervals/Intervals.java. Every interval includes its start and ends
 * just before its end: 1-3 and 3-5 touch without overlapping, and merging joins them.
 */
import { fail, ok } from './input.ts';
import type { Algorithm, CellState, Panel, ParseResult, Step, Trace } from './types.ts';

export type IntervalsMode = 'merge' | 'insert' | 'most';
export type Range = [number, number];

export interface IntervalsInput {
  mode: IntervalsMode;
  intervals: Range[];
  /** insert: the interval to add. */
  added: Range;
}

const MODES: IntervalsMode[] = ['merge', 'insert', 'most'];
const MAX_INTERVALS = 8;
const MAX_VALUE = 99;

const show = ([s, e]: Range) => `${s}–${e}`;
const byStart = (a: Range, b: Range) => a[0] - b[0] || a[1] - b[1];

/** "2-5, 4-9" into ranges. Each must end after it starts. */
export function parseRanges(text: string, label: string, max = MAX_INTERVALS): { ok: true; value: Range[] } | { ok: false; error: string } {
  const parts = text.split(',').map((p) => p.trim()).filter((p) => p !== '');
  if (parts.length > max) return { ok: false, error: `${label}: use at most ${max}.` };
  const out: Range[] = [];
  for (const part of parts) {
    const m = /^(\d{1,2})\s*[-–]\s*(\d{1,2})$/.exec(part);
    if (!m) return { ok: false, error: `${label}: "${part}" is not an interval. Write start-end, such as 2-6.` };
    const range: Range = [Number(m[1]), Number(m[2])];
    if (range[1] <= range[0]) return { ok: false, error: `${label}: ${part} must end after it starts.` };
    if (range[1] > MAX_VALUE) return { ok: false, error: `${label}: keep values from 0 to ${MAX_VALUE}.` };
    out.push(range);
  }
  return { ok: true, value: out };
}

function bounds(ranges: Range[]): { min: number; max: number } {
  if (ranges.length === 0) return { min: 0, max: 1 };
  return { min: Math.min(...ranges.map((r) => r[0])), max: Math.max(...ranges.map((r) => r[1])) };
}

interface Row {
  label: string;
  bars: Array<{ range: Range; state: CellState }>;
}

/** Bars carry no text, because a short bar would clip it. Row labels and a list beside the drawing give the ranges. */
function timeline(title: string, rows: Row[], min: number, max: number): Panel {
  return {
    kind: 'timeline',
    title,
    min,
    max,
    rows: rows.map((r) => ({
      label: r.label,
      bars: r.bars.map((b) => ({ start: b.range[0], end: b.range[1], label: '', state: b.state })),
    })),
  };
}

const listPanel = (title: string, name: string, ranges: Range[]): Panel => ({
  kind: 'vars',
  title,
  vars: [{ name, value: ranges.length ? ranges.map(show).join(', ') : 'none yet' }],
});

// ---------------------------------------------------------------- merge

const MERGE_CODE = [
  'sort intervals by start',
  'for each interval x, in that order:',
  '    if merged is empty or x.start > last.end:',
  '        add x to merged                  // a gap: a new range',
  '    else:',
  '        last.end = max(last.end, x.end)  // overlaps or touches: join',
];

export function traceMerge(input: Range[]): Trace<Range[]> {
  const steps: Step[] = [];
  const { min, max } = bounds(input);
  const sorted = [...input].sort(byStart);
  const merged: Range[] = [];
  const state: CellState[] = sorted.map(() => 'default');
  const panels = (lastState: CellState): Panel[] => [
    timeline('Intervals, sorted by start', sorted.map((r, i) => ({ label: show(r), bars: [{ range: r, state: state[i] ?? 'default' }] })), min, max),
    timeline(
      'Merged',
      [{ label: 'merged', bars: merged.map((r, i) => ({ range: r, state: i === merged.length - 1 ? lastState : 'found' })) }],
      min,
      max,
    ),
    listPanel('Merged so far', 'ranges', merged),
  ];

  if (input.length === 0) {
    steps.push({ text: 'There are no intervals, so there is nothing to merge.', line: 0, panels: panels('found') });
    return { steps, result: [], resultText: 'No intervals.' };
  }
  steps.push({
    text: `Sorted by start: ${sorted.map(show).join(', ')}. Now any interval that joins the last merged range comes straight after it.`,
    line: 0,
    panels: panels('found'),
  });
  sorted.forEach((x, i) => {
    const last = merged[merged.length - 1];
    if (state[i - 1] === 'active') state[i - 1] = 'done';
    state[i] = 'active';
    if (!last || x[0] > last[1]) {
      merged.push([x[0], x[1]]);
      steps.push({
        text: last
          ? `${show(x)} starts at ${x[0]}, after the last range ends at ${last[1]}. There is a gap, so it starts a new range.`
          : `${show(x)} is the first interval, so it starts the first range.`,
        line: 3,
        panels: panels('active'),
      });
    } else {
      const before = show(last);
      const lastEnd = last[1];
      last[1] = Math.max(lastEnd, x[1]);
      const how = x[0] === lastEnd ? 'touches it' : 'overlaps it';
      steps.push({
        text:
          x[1] > lastEnd
            ? `${show(x)} starts at ${x[0]}, no later than ${before} ends, so it ${how}. The range grows to ${show(last)}.`
            : `${show(x)} starts at ${x[0]} and ends no later than ${before} does, so the range stays ${show(last)}.`,
        line: 5,
        panels: panels('active'),
      });
    }
  });
  state.forEach((s, i) => (state[i] = s === 'active' ? 'done' : s));
  steps.push({
    text: `Done: ${input.length} interval${input.length === 1 ? '' : 's'} became ${merged.length} separate range${merged.length === 1 ? '' : 's'}, with a gap between each.`,
    line: 1,
    panels: panels('found'),
  });
  return { steps, result: merged, resultText: `Merged: ${merged.map(show).join(', ')}.` };
}

// ---------------------------------------------------------------- insert

const INSERT_CODE = [
  'add every interval that ends before new.start      // wholly before, with a gap',
  'while the next interval starts at or before new.end:',
  '    new = new joined with it                       // overlaps or touches',
  'add new',
  'add every interval left                            // wholly after',
];

export function traceInsert(list: Range[], added: Range): Trace<Range[]> {
  const steps: Step[] = [];
  const { min, max } = bounds([...list, added]);
  const out: Range[] = [];
  const state: CellState[] = list.map(() => 'default');
  let joined: Range = [added[0], added[1]];
  let joinedState: CellState = 'compare';
  const panels = (): Panel[] => [
    timeline(
      'Sorted list, and the interval to add',
      [
        ...list.map((r, i) => ({ label: show(r), bars: [{ range: r, state: state[i] ?? 'default' }] })),
        { label: 'add', bars: [{ range: joined, state: joinedState }] },
      ],
      min,
      max,
    ),
    timeline('Result', [{ label: 'result', bars: out.map((r) => ({ range: r, state: 'found' as CellState })) }], min, max),
    {
      kind: 'vars',
      title: 'So far',
      vars: [
        { name: 'adding', value: show(joined) },
        { name: 'result', value: out.length ? out.map(show).join(', ') : 'none yet' },
      ],
    },
  ];

  steps.push({
    text: `Add ${show(added)} to a sorted list of ${list.length} separate interval${list.length === 1 ? '' : 's'}. The list is already sorted, so one pass is enough.`,
    line: 0,
    panels: panels(),
  });
  let i = 0;
  while (i < list.length && (list[i]?.[1] ?? 0) < added[0]) {
    const r = list[i] as Range;
    state[i] = 'done';
    out.push(r);
    steps.push({ text: `${show(r)} ends at ${r[1]}, before ${added[0]}, with a gap. It goes to the result unchanged.`, line: 0, panels: panels() });
    i++;
  }
  while (i < list.length && (list[i]?.[0] ?? 0) <= joined[1]) {
    const r = list[i] as Range;
    const before = joined;
    joined = [Math.min(before[0], r[0]), Math.max(before[1], r[1])];
    state[i] = 'removed';
    joinedState = 'active';
    steps.push({
      text: `${show(r)} starts at ${r[0]}, no later than ${show(before)} ends, so it ${r[0] === before[1] || r[1] === before[0] ? 'touches' : 'overlaps'} it. Join them: ${show(joined)}.`,
      line: 2,
      panels: panels(),
    });
    i++;
  }
  out.push(joined);
  joinedState = 'found';
  steps.push({
    text: `Nothing else joins ${show(joined)}, so it goes to the result.`,
    line: 3,
    panels: panels(),
  });
  if (i < list.length) {
    const rest = list.slice(i);
    rest.forEach((r, k) => {
      state[i + k] = 'done';
      out.push(r);
    });
    steps.push({ text: `The rest, ${rest.map(show).join(', ')}, start after ${joined[1]}. They go to the result unchanged.`, line: 4, panels: panels() });
  }
  steps.push({ text: `Done: ${out.length} separate interval${out.length === 1 ? '' : 's'}, still sorted.`, line: 4, panels: panels() });
  return { steps, result: out, resultText: `Result: ${out.map(show).join(', ')}.` };
}

// ---------------------------------------------------------------- most at once

const MOST_CODE = [
  'starts = sorted starts; ends = sorted ends',
  'for each start s, in order:',
  '    while the earliest unused end <= s: running -= 1   // that one is over',
  '    running += 1; most = max(most, running)',
  'answer: most',
];

export interface MostResult {
  most: number;
  /** A start time at which that many run. */
  at: number | null;
}

export function traceMost(input: Range[]): Trace<MostResult> {
  const steps: Step[] = [];
  const { min, max } = bounds(input);
  const rows = [...input].sort(byStart);
  const starts = rows.map((r) => r[0]);
  const ends = rows.map((r) => r[1]).sort((a, b) => a - b);
  let running = 0;
  let most = 0;
  let at: number | null = null;
  let e = 0;
  // Rows and starts share one order, so the state comes from the loop index k: row k has just
  // started, earlier rows still running are in the window, and later rows have not started.
  const panels = (k: number | null, shown: number): Panel[] => {
    const now = k === null ? null : (starts[k] ?? 0);
    return [
      timeline(
        now === null ? 'Intervals, sorted by start' : `At time ${now}`,
        rows.map((r, i) => {
          let state: CellState = 'default';
          if (k !== null && now !== null) state = i === k ? 'active' : i > k ? 'default' : r[1] > now ? 'window' : 'muted';
          return { label: show(r), bars: [{ range: r, state }] };
        }),
        min,
        max,
      ),
      {
        kind: 'vars',
        title: 'Sweep',
        vars: [
          { name: 'running', value: String(shown), state: 'window' },
          { name: 'most', value: String(most), state: most > 0 ? 'found' : 'default' },
          { name: 'ends used', value: `${e} of ${ends.length}` },
        ],
      },
    ];
  };

  if (input.length === 0) {
    steps.push({ text: 'There are no intervals, so none run at once.', line: 0, panels: panels(null, 0) });
    return { steps, result: { most: 0, at: null }, resultText: 'None: there are no intervals.' };
  }
  steps.push({
    text: `Starts in order: ${starts.join(', ')}. Ends in order: ${ends.join(', ')}. Walk through the starts; before each, count off the ends that have passed.`,
    line: 0,
    panels: panels(null, 0),
  });
  let peak = 0;
  for (let k = 0; k < starts.length; k++) {
    const s = starts[k] ?? 0;
    let freed = 0;
    while (e < ends.length && (ends[e] ?? 0) <= s) {
      running--;
      e++;
      freed++;
    }
    running++;
    const newMost = running > most;
    if (newMost) {
      most = running;
      at = s;
      peak = k;
    }
    steps.push({
      text: `At ${s}: ${freed === 0 ? 'nothing has ended' : `${freed} ended at or before ${s}`}, and one starts. ${running} running${newMost ? `, the most so far` : ''}.`,
      line: 3,
      panels: panels(k, running),
    });
  }
  steps.push({
    text: `The most running at once is ${most}, first reached at ${at}. Ends that equal a start were counted off first, because an interval is over at its end.`,
    line: 4,
    panels: panels(peak, most),
  });
  return { steps, result: { most, at }, resultText: `At most ${most} at once (from time ${at}).` };
}

// ---------------------------------------------------------------- algorithm

export const intervals: Algorithm<IntervalsInput, unknown> = {
  id: 'intervals',
  title: 'Intervals',
  fields: [
    {
      name: 'mode',
      label: 'Problem',
      kind: 'select',
      options: [
        { value: 'merge', label: 'Merge overlapping intervals' },
        { value: 'insert', label: 'Insert into a sorted list' },
        { value: 'most', label: 'Most running at once (rooms needed)' },
      ],
    },
    { name: 'intervals', label: 'Intervals, start-end (comma separated)', kind: 'text', help: `Up to ${MAX_INTERVALS}, values from 0 to ${MAX_VALUE}. Each ends just before its end.` },
    { name: 'added', label: 'Interval to add', kind: 'text', help: 'One start-end, such as 5-9.', showWhen: { field: 'mode', values: ['insert'] } },
  ],
  defaults: { mode: 'merge', intervals: '2-5, 4-9, 11-13, 13-16, 20-22', added: '5-9' },
  presets: [
    { label: 'Merge: overlapping and touching', values: { mode: 'merge', intervals: '2-5, 4-9, 11-13, 13-16, 20-22' } },
    { label: 'Merge: nested and repeated', values: { mode: 'merge', intervals: '4-5, 1-10, 2-3, 4-5' } },
    { label: 'Insert into a list', values: { mode: 'insert', intervals: '0-2, 4-6, 7-8, 9-11, 14-18', added: '5-9' } },
    { label: 'Most at once', values: { mode: 'most', intervals: '9-11, 10-12, 11-13, 9-15' } },
    { label: 'Back to back', values: { mode: 'most', intervals: '1-2, 2-3, 3-4' } },
  ],
  parse(values): ParseResult<IntervalsInput> {
    const raw = values.mode ?? 'merge';
    const mode: IntervalsMode = MODES.find((m) => m === raw) ?? 'merge';
    const list = parseRanges(values.intervals ?? '', 'Intervals');
    if (!list.ok) return fail(list.error);
    if (mode !== 'insert') return ok({ mode, intervals: list.value, added: [0, 1] });
    const added = parseRanges(values.added ?? '', 'Interval to add', 1);
    if (!added.ok) return fail(added.error);
    const one = added.value[0];
    if (!one) return fail('Interval to add: enter one start-end, such as 5-9.');
    const sorted = [...list.value].sort(byStart);
    for (let i = 1; i < sorted.length; i++) {
      if ((sorted[i]?.[0] ?? 0) <= (sorted[i - 1]?.[1] ?? 0)) {
        return fail('Intervals: for insert, the list must already be separate, with a gap between each. Merge it first.');
      }
    }
    return ok({ mode, intervals: sorted, added: one });
  },
  run(input) {
    if (input.mode === 'insert') return traceInsert(input.intervals, input.added);
    if (input.mode === 'most') return traceMost(input.intervals);
    return traceMerge(input.intervals);
  },
  pseudocode(input) {
    if (input.mode === 'insert') return INSERT_CODE;
    if (input.mode === 'most') return MOST_CODE;
    return MERGE_CODE;
  },
};
