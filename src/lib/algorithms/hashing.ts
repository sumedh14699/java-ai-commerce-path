/**
 * Arrays and hashing, with the hash table drawn as buckets:
 *  - two-sum:    for each value, look up its partner in a map
 *  - duplicates: drop repeated event IDs with a set (the engineering use)
 *
 * Buckets are chosen as Java's HashMap does: hashCode, spread with
 * h ^ (h >>> 16), then the low bits. Java starts with 16 buckets; the drawing
 * uses 8 so it fits. Mirrors examples/.../dsa/hashing/Hashing.java and
 * DuplicateEventFilter.java.
 */
import { bucketIndex, javaLongHash, javaStringHash, spreadHash } from '../hashmap-demo.ts';
import { fail, ok, parseIntList, parseIntValue } from './input.ts';
import type { Algorithm, Cell, CellState, ParseResult, Step, TablePanel, Trace } from './types.ts';

export const BUCKETS = 8;

export type HashingInput = { mode: 'two-sum'; values: number[]; target: number } | { mode: 'duplicates'; ids: string[] };

interface Entry {
  key: string;
  bucket: number;
}

function bucketsPanel(title: string, entries: Entry[], highlight: { key: string; state: CellState } | null, probe: number | null): TablePanel {
  return {
    kind: 'table',
    title,
    corner: 'bucket',
    // The map stores value=index entries; the set stores keys alone.
    columns: [title.startsWith('indexOf') ? 'entries, value=index' : 'keys in this bucket'],
    rows: Array.from({ length: BUCKETS }, (_, b) => {
      const keys = entries.filter((e) => e.bucket === b).map((e) => e.key);
      const hit = highlight && keys.includes(highlight.key);
      const state: CellState | undefined = hit ? highlight.state : b === probe ? 'compare' : keys.length > 0 ? 'done' : undefined;
      return { header: String(b), cells: [{ value: keys.length > 0 ? keys.join(' → ') : '—', state } satisfies Cell] };
    }),
  };
}

// ---------------------------------------------------------------- two sum

export interface TwoSumResult {
  pair: [number, number] | null;
}

const TWO_SUM_CODE = [
  'indexOf = empty map',
  'for i from 0 to n-1:',
  '    partner = target - values[i]',
  '    if partner in indexOf: return (indexOf[partner], i)',
  '    if values[i] not in indexOf: indexOf[values[i]] = i',
  'return no pair',
];

/** Bucket for a value used as a Long key, as in Hashing.twoSum. */
export const valueBucket = (v: number) => bucketIndex(spreadHash(javaLongHash(v)), BUCKETS);

export function traceTwoSum(values: number[], target: number): Trace<TwoSumResult> {
  const steps: Step[] = [];
  const entries: Entry[] = [];
  const firstIndex = new Map<number, number>();
  const row = (i: number, found: number | null): Cell[] =>
    values.map((v, k) => ({
      value: String(v),
      state: k === i ? (found !== null ? 'found' : 'active') : k === found ? 'found' : k < i ? 'done' : 'default',
    }));
  const vars = (i: number, partner: number | null) => ({
    kind: 'vars' as const,
    title: 'State',
    vars: [
      { name: 'target', value: String(target) },
      { name: 'i', value: i >= 0 ? String(i) : '—' },
      { name: 'partner', value: partner === null ? '—' : String(partner), state: (partner === null ? undefined : 'active') as CellState | undefined },
    ],
  });

  steps.push({
    text: `Find two values that add up to ${target}. Start with an empty map from value to index.`,
    line: 0,
    panels: [{ kind: 'sequence', title: 'Values', cells: row(-1, null), indices: true }, bucketsPanel('indexOf (map buckets)', entries, null, null), vars(-1, null)],
  });

  for (let i = 0; i < values.length; i++) {
    const v = values[i] ?? 0;
    const partner = target - v;
    const probe = valueBucket(partner);
    const j = firstIndex.get(partner);
    if (j !== undefined) {
      steps.push({
        text: `values[${i}] = ${v} needs ${partner}. Bucket ${probe} has it, at index ${j}. ${values[j]} + ${v} = ${target}.`,
        line: 3,
        panels: [
          { kind: 'sequence', title: 'Values', cells: row(i, j), indices: true, pointers: [{ index: i, label: 'i' }] },
          bucketsPanel('indexOf (map buckets)', entries, { key: `${partner}=${j}`, state: 'found' }, probe),
          vars(i, partner),
        ],
      });
      return { steps, result: { pair: [j, i] }, resultText: `Found it: indices ${j} and ${i} (${values[j]} + ${v} = ${target}).` };
    }
    steps.push({
      text: `values[${i}] = ${v} needs ${partner}. Look in bucket ${probe}: not there, so no earlier value pairs with it.`,
      line: 3,
      panels: [
        { kind: 'sequence', title: 'Values', cells: row(i, null), indices: true, pointers: [{ index: i, label: 'i' }] },
        bucketsPanel('indexOf (map buckets)', entries, null, probe),
        vars(i, partner),
      ],
    });
    if (!firstIndex.has(v)) {
      firstIndex.set(v, i);
      const bucket = valueBucket(v);
      entries.push({ key: `${v}=${i}`, bucket });
      steps.push({
        text: `Remember ${v} at index ${i}. Its hash code picks bucket ${bucket}.`,
        line: 4,
        panels: [
          { kind: 'sequence', title: 'Values', cells: row(i, null), indices: true, pointers: [{ index: i, label: 'i' }] },
          bucketsPanel('indexOf (map buckets)', entries, { key: `${v}=${i}`, state: 'active' }, null),
          vars(i, partner),
        ],
      });
    } else {
      steps.push({
        text: `${v} is already in the map at index ${firstIndex.get(v)}. Keep the first index.`,
        line: 4,
        panels: [
          { kind: 'sequence', title: 'Values', cells: row(i, null), indices: true, pointers: [{ index: i, label: 'i' }] },
          bucketsPanel('indexOf (map buckets)', entries, { key: `${v}=${firstIndex.get(v)}`, state: 'compare' }, null),
          vars(i, partner),
        ],
      });
    }
  }
  steps.push({
    text: `Every value was checked once. No two of them add up to ${target}.`,
    line: 5,
    panels: [{ kind: 'sequence', title: 'Values', cells: row(values.length, null), indices: true }, bucketsPanel('indexOf (map buckets)', entries, null, null), vars(-1, null)],
  });
  return { steps, result: { pair: null }, resultText: `No pair adds up to ${target}.` };
}

// ---------------------------------------------------------------- duplicates

export interface DuplicatesResult {
  accepted: boolean[];
}

const DUP_CODE = ['seen = empty set', 'for each event id:', '    if seen.add(id): process the event', '    else: skip it, it is a repeat'];

export const idBucket = (id: string) => bucketIndex(spreadHash(javaStringHash(id)), BUCKETS);

export function traceDuplicates(ids: string[]): Trace<DuplicatesResult> {
  const steps: Step[] = [];
  const entries: Entry[] = [];
  const accepted: boolean[] = [];
  const row = (i: number): Cell[] =>
    ids.map((id, k) => ({ value: id, state: k === i ? 'active' : k < i ? (accepted[k] ? 'done' : 'removed') : 'default' }));

  steps.push({
    text: 'Events arrive one by one. A set of IDs already processed starts empty.',
    line: 0,
    panels: [{ kind: 'sequence', title: 'Event IDs, in arrival order', cells: row(-1), indices: true, emptyText: 'No events' }, bucketsPanel('seen (set buckets)', entries, null, null)],
  });

  ids.forEach((id, i) => {
    const bucket = idBucket(id);
    const repeat = entries.some((e) => e.key === id);
    if (!repeat) entries.push({ key: id, bucket });
    accepted.push(!repeat);
    steps.push({
      text: repeat
        ? `${id} is already in bucket ${bucket}: a repeat delivery. Skip it, so the order is not processed twice.`
        : `${id} hashes to bucket ${bucket}. It is new: add it and process the event.`,
      line: repeat ? 3 : 2,
      panels: [
        { kind: 'sequence', title: 'Event IDs, in arrival order', cells: row(i), indices: true },
        bucketsPanel('seen (set buckets)', entries, { key: id, state: repeat ? 'compare' : 'active' }, null),
      ],
    });
  });

  const skipped = ids.filter((_, i) => !accepted[i]);
  return {
    steps,
    result: { accepted },
    resultText:
      ids.length === 0
        ? 'No events.'
        : `Processed ${ids.length - skipped.length} of ${ids.length} events. Skipped ${skipped.length} repeat${skipped.length === 1 ? '' : 's'}${
            skipped.length > 0 ? `: ${skipped.join(', ')}` : ''
          }.`,
  };
}

// ---------------------------------------------------------------- algorithm

export const hashing: Algorithm<HashingInput, unknown> = {
  id: 'hashing',
  title: 'Arrays and hashing',
  fields: [
    {
      name: 'mode',
      label: 'Problem',
      kind: 'select',
      options: [
        { value: 'two-sum', label: 'Two values that add up to a target (map)' },
        { value: 'duplicates', label: 'Skip repeated event IDs (set)' },
      ],
    },
    { name: 'values', label: 'Values (comma separated)', kind: 'text', help: 'Up to 12 whole numbers from -99 to 99.', showWhen: { field: 'mode', values: ['two-sum'] } },
    { name: 'target', label: 'Target', kind: 'number', showWhen: { field: 'mode', values: ['two-sum'] } },
    { name: 'ids', label: 'Event IDs (comma separated)', kind: 'text', help: 'Up to 10, each up to 12 characters.', showWhen: { field: 'mode', values: ['duplicates'] } },
  ],
  defaults: { mode: 'two-sum', values: '4, 12, 9, 6, 13', target: '15', ids: 'ord-1, ord-2, ord-1, ord-3, ord-2' },
  presets: [
    { label: 'Pair found', values: { mode: 'two-sum', values: '4, 12, 9, 6, 13', target: '15' } },
    { label: 'Duplicates: 5, 5', values: { mode: 'two-sum', values: '5, 5', target: '10' } },
    { label: 'No pair', values: { mode: 'two-sum', values: '1, 2, 3', target: '100' } },
    { label: 'Repeat deliveries', values: { mode: 'duplicates', ids: 'ord-1, ord-2, ord-1, ord-3, ord-2' } },
    { label: 'Shared bucket', values: { mode: 'duplicates', ids: 'SOCK-7, BOT-8, SOCK-7' } },
  ],
  parse(values): ParseResult<HashingInput> {
    if ((values.mode ?? 'two-sum') === 'duplicates') {
      const ids = (values.ids ?? '')
        .split(',')
        .map((s) => s.trim())
        .filter(Boolean);
      if (ids.length > 10) return fail('Event IDs: enter at most 10.');
      const long = ids.find((id) => Array.from(id).length > 12);
      if (long) return fail(`Event IDs: "${long}" is longer than 12 characters.`);
      return ok({ mode: 'duplicates', ids });
    }
    const list = parseIntList(values.values ?? '', { label: 'Values', min: -99, max: 99, maxLength: 12 });
    if (!list.ok) return fail(list.error);
    const target = parseIntValue(values.target ?? '', 'Target', -198, 198);
    if (!target.ok) return fail(target.error);
    return ok({ mode: 'two-sum', values: list.value, target: target.value });
  },
  run(input) {
    return input.mode === 'duplicates' ? traceDuplicates(input.ids) : traceTwoSum(input.values, input.target);
  },
  pseudocode(input) {
    return input.mode === 'duplicates' ? DUP_CODE : TWO_SUM_CODE;
  },
};
