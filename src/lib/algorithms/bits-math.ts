/**
 * Bits and a little maths, each drawn as a grid (bit positions as columns, values as rows):
 *  - count: count the 1 bits by clearing the lowest one each time, x & (x - 1)
 *  - xor:   XOR every value; pairs cancel, so the value without a pair is left
 *  - mask:  permissions as bits, checked with one AND
 *  - gcd:   Euclid's algorithm, gcd(a, b) = gcd(b, a mod b)
 *
 * Mirrors examples/.../dsa/bitsmath/Bits.java, Permissions.java and NumberMath.java. Values stay
 * small and non-negative, and every shift uses >>>, so JavaScript's signed 32-bit operators never
 * show a minus sign.
 */
import { fail, ok, parseIntList, parseIntValue } from './input.ts';
import type { Algorithm, Cell, CellState, Panel, ParseResult, Step, Trace } from './types.ts';

export type BitsMode = 'count' | 'xor' | 'mask' | 'gcd';

export interface BitsInput {
  mode: BitsMode;
  /** count: [x]; xor: the values; gcd: [a, b]. */
  values: number[];
  /** mask: permission names. */
  granted: string[];
  required: string[];
}

const MODES: BitsMode[] = ['count', 'xor', 'mask', 'gcd'];
const MAX_BITS_VALUE = 65_535;
const MAX_XOR_VALUES = 9;
const MAX_GCD = 9_999;

/** Bit numbers match Permissions.java. */
export const PERMISSIONS = ['view', 'refund', 'prices', 'promos', 'users'] as const;

const widthFor = (max: number) => (max < 256 ? 8 : 16);
const bitOf = (v: number, i: number) => (v >>> i) & 1;
const binary = (v: number, width: number) => (v >>> 0).toString(2).padStart(width, '0');
/** Column headers from the highest bit down to bit 0. */
const positions = (width: number) => Array.from({ length: width }, (_, k) => String(width - 1 - k));

function bitRow(header: string, v: number, width: number, stateAt: (bit: number) => CellState = () => 'default') {
  return {
    header,
    cells: positions(width).map((p): Cell => {
      const bit = Number(p);
      return { value: String(bitOf(v, bit)), state: stateAt(bit) };
    }),
  };
}

// ---------------------------------------------------------------- count

const COUNT_CODE = [
  'count = 0',
  'while x != 0:',
  '    x = x & (x - 1)     // clears the lowest 1 bit',
  '    count += 1',
  'answer: count',
];

export function traceCount(start: number): Trace<number> {
  const width = widthFor(start);
  const steps: Step[] = [];
  let x = start >>> 0;
  let count = 0;
  const vars = (): Panel => ({ kind: 'vars', title: 'State', vars: [{ name: 'x', value: `${x} = ${binary(x, width)}` }, { name: 'count', value: String(count), state: 'found' }] });

  steps.push({
    text:
      x === 0
        ? 'x is 0, so it has no 1 bits. The loop does not run.'
        : `x = ${x}, ${binary(x, width)} in binary. Count its 1 bits by clearing the lowest one each time, instead of testing every position.`,
    line: 0,
    panels: [{ kind: 'table', title: 'Bits, highest on the left', corner: 'bit', columns: positions(width), rows: [bitRow('x', x, width)] }, vars()],
  });
  while (x !== 0) {
    const low = x & -x;
    const lowBit = Math.log2(low);
    const minus = x - 1;
    const next = x & minus;
    steps.push({
      text: `The lowest 1 in x is bit ${lowBit}. x − 1 = ${minus} flips that bit to 0 and every bit below it to 1. x & (x − 1) = ${next}: only that one bit is gone.`,
      line: 2,
      panels: [
        {
          kind: 'table',
          title: 'Clearing the lowest 1',
          corner: 'bit',
          columns: positions(width),
          rows: [
            bitRow('x', x, width, (b) => (b === lowBit ? 'active' : 'default')),
            bitRow('x − 1', minus, width, (b) => (b <= lowBit ? 'compare' : 'default')),
            bitRow('x & (x − 1)', next, width, (b) => (b === lowBit ? 'removed' : 'default')),
          ],
        },
        vars(),
      ],
    });
    x = next;
    count++;
    steps.push({
      text: x === 0 ? `x is now 0. count = ${count}.` : `x = ${x} now, and count = ${count}. There ${count === 1 ? 'is' : 'are'} still 1 bits, so go round again.`,
      line: 3,
      panels: [{ kind: 'table', title: 'Bits, highest on the left', corner: 'bit', columns: positions(width), rows: [bitRow('x', x, width)] }, vars()],
    });
  }
  steps.push({
    text: `${start} has ${count} bit${count === 1 ? '' : 's'} set. The loop ran ${count} time${count === 1 ? '' : 's'}; testing every position of an int would take 32.`,
    line: 4,
    panels: [{ kind: 'table', title: 'Bits, highest on the left', corner: 'bit', columns: positions(width), rows: [bitRow(String(start), start, width, (b) => (bitOf(start, b) ? 'found' : 'default'))] }, vars()],
  });
  return { steps, result: count, resultText: `${start} = ${binary(start, width)} has ${count} bit${count === 1 ? '' : 's'} set.` };
}

// ---------------------------------------------------------------- xor

const XOR_CODE = [
  'result = 0',
  'for each value v:',
  '    result = result ^ v     // a bit flips wherever v has a 1',
  'answer: result              // pairs cancel: x ^ x = 0',
];

export function traceXor(values: number[]): Trace<number> {
  const width = widthFor(Math.max(0, ...values));
  const steps: Step[] = [];
  let result = 0;
  const table = (upTo: number, flipped: number): Panel => ({
    kind: 'table',
    title: 'XOR, one value at a time',
    corner: 'bit',
    columns: positions(width),
    rows: [
      ...values.map((v, i) => bitRow(String(v), v, width, (b) => (i === upTo && bitOf(v, b) ? 'active' : i < upTo ? 'done' : i > upTo ? 'muted' : 'default'))),
      bitRow('result', result, width, (b) => (upTo === values.length ? 'found' : bitOf(flipped, b) ? 'compare' : 'default')),
    ],
  });
  steps.push({
    text: `result starts at 0. XOR each value into it. Where the value has a 1, the bit in result flips; where it has a 0, nothing changes.`,
    line: 0,
    panels: [table(-1, 0)],
  });
  values.forEach((v, i) => {
    const before = result;
    result = (result ^ v) >>> 0;
    const seen = values.slice(0, i + 1).filter((x) => x === v).length;
    const cancelled = v !== 0 && seen % 2 === 0 ? ` ${v} has now come in ${seen === 2 ? 'twice' : `${seen} times`}, so its bits have flipped back.` : '';
    steps.push({
      text: `${before} ^ ${v} = ${result}. ${v === 0 ? 'XOR with 0 changes nothing.' : `The bits where ${v} has a 1 flipped.`}${cancelled}`,
      line: 2,
      panels: [table(i, v)],
    });
  });
  const counts = new Map<number, number>();
  values.forEach((v) => counts.set(v, (counts.get(v) ?? 0) + 1));
  const odd = [...counts].filter(([, c]) => c % 2 === 1).map(([v]) => v);
  steps.push({
    text:
      odd.length === 1
        ? `Every other value came in pairs and cancelled out, so ${result} is the value without a pair.`
        : `The XOR of all the values is ${result}. That is the single value only when every other value appears exactly twice.`,
    line: 3,
    panels: [table(values.length, 0)],
  });
  return { steps, result, resultText: odd.length === 1 ? `The value without a pair: ${result}.` : `XOR of all the values: ${result}.` };
}

// ---------------------------------------------------------------- mask

const MASK_CODE = [
  'granted = 0; for each permission p the user has: granted |= 1 << p.bit',
  'needed  = 0; for each permission p the action needs: needed |= 1 << p.bit',
  'allowed = (granted & needed) == needed',
];

export interface MaskResult {
  granted: number;
  needed: number;
  allowed: boolean;
  missing: string[];
}

const encode = (names: string[]) => names.reduce((mask, n) => mask | (1 << PERMISSIONS.indexOf(n as (typeof PERMISSIONS)[number])), 0) >>> 0;

export function traceMask(grantedNames: string[], requiredNames: string[]): Trace<MaskResult> {
  const width = PERMISSIONS.length;
  const columns = positions(width).map((p) => `${PERMISSIONS[Number(p)]} ${p}`);
  const granted = encode(grantedNames);
  const needed = encode(requiredNames);
  const both = granted & needed;
  const missing = PERMISSIONS.filter((_, b) => bitOf(needed, b) && !bitOf(granted, b));
  const allowed = missing.length === 0;
  const table = (rows: ReturnType<typeof bitRow>[]): Panel => ({ kind: 'table', title: 'Permission bits', corner: 'name, bit', columns, rows });
  const names = (list: string[]) => (list.length === 0 ? 'nothing' : list.join(' + '));
  const steps: Step[] = [
    {
      text: `The user may do ${names(grantedNames)}. Each permission owns one bit, so together they are ${binary(granted, width)}, the number ${granted}. That one number is what the database stores.`,
      line: 0,
      panels: [table([bitRow('granted', granted, width, (b) => (bitOf(granted, b) ? 'active' : 'default'))])],
    },
    {
      text: `The action needs ${names(requiredNames)}: ${binary(needed, width)}, the number ${needed}.`,
      line: 1,
      panels: [table([bitRow('granted', granted, width), bitRow('needed', needed, width, (b) => (bitOf(needed, b) ? 'active' : 'default'))])],
    },
    {
      text: `granted & needed keeps only the needed bits that are also granted: ${binary(both, width)}. ${allowed ? 'It equals needed, so every needed permission is there.' : `It differs from needed at ${missing.join(' and ')}.`}`,
      line: 2,
      panels: [
        table([
          bitRow('granted', granted, width),
          bitRow('needed', needed, width),
          bitRow('granted & needed', both, width, (b) => (bitOf(needed, b) ? (bitOf(granted, b) ? 'found' : 'removed') : 'muted')),
        ]),
      ],
    },
  ];
  return {
    steps,
    result: { granted, needed, allowed, missing: [...missing] },
    resultText: allowed ? 'Allowed: every needed permission is granted.' : `Refused: missing ${missing.join(' and ')}.`,
  };
}

// ---------------------------------------------------------------- gcd

const GCD_CODE = [
  'while b != 0:',
  '    r = a mod b',
  '    a, b = b, r        // gcd(a, b) = gcd(b, a mod b)',
  'answer: a',
];

export function traceGcd(a0: number, b0: number): Trace<number> {
  const steps: Step[] = [];
  const rows: Array<{ header: string; cells: Cell[] }> = [];
  const table = (): Panel => ({ kind: 'table', title: 'Euclid, one round per row', corner: 'round', columns: ['a', 'b', 'a mod b'], rows: rows.map((r) => ({ header: r.header, cells: r.cells.map((c) => ({ ...c })) })) });
  let a = a0;
  let b = b0;
  steps.push({
    text: `Find the greatest common divisor of ${a0} and ${b0}: the largest number that divides both. Instead of trying every candidate, replace (a, b) with (b, a mod b) until b is 0.`,
    line: 0,
    panels: [table()],
  });
  let round = 0;
  while (b !== 0) {
    round++;
    const r = a % b;
    rows.forEach((row) => row.cells.forEach((c) => (c.state = 'done')));
    rows.push({ header: String(round), cells: [{ value: String(a) }, { value: String(b) }, { value: String(r), state: 'active' }] });
    steps.push({
      text: `${a} mod ${b} = ${r}. Any number that divides ${a} and ${b} also divides ${r}, and the other way round, so gcd(${a}, ${b}) = gcd(${b}, ${r}).`,
      line: 1,
      panels: [table()],
    });
    a = b;
    b = r;
  }
  rows.forEach((row) => row.cells.forEach((c) => (c.state = 'done')));
  const lcm = a === 0 ? 0 : (a0 / a) * b0;
  steps.push({
    text:
      a === 0
        ? 'Both numbers are 0. Every number divides 0, so by convention the answer is 0.'
        : `b is 0, so the answer is a = ${a}, after ${round} round${round === 1 ? '' : 's'}. The least common multiple follows: ${a0} / ${a} × ${b0} = ${lcm}.`,
    line: 3,
    panels: [table(), { kind: 'vars', title: 'Answer', vars: [{ name: 'gcd', value: String(a), state: 'found' }, { name: 'lcm', value: String(lcm) }] }],
  });
  return { steps, result: a, resultText: `gcd(${a0}, ${b0}) = ${a}.` };
}

// ---------------------------------------------------------------- algorithm

function parseNames(text: string, label: string): { ok: true; value: string[] } | { ok: false; error: string } {
  const list = text.trim() === '' ? [] : text.trim().toLowerCase().split(/[\s,]+/);
  for (const name of list) {
    if (!PERMISSIONS.includes(name as (typeof PERMISSIONS)[number])) {
      return { ok: false, error: `${label}: "${name}" is not a permission. Use ${PERMISSIONS.join(', ')}.` };
    }
  }
  return { ok: true, value: [...new Set(list)].sort((x, y) => PERMISSIONS.indexOf(x as never) - PERMISSIONS.indexOf(y as never)) };
}

export const bitsMath: Algorithm<BitsInput, unknown> = {
  id: 'bits-math',
  title: 'Bits and maths',
  fields: [
    {
      name: 'mode',
      label: 'Problem',
      kind: 'select',
      options: [
        { value: 'count', label: 'Count the 1 bits' },
        { value: 'xor', label: 'XOR: the value without a pair' },
        { value: 'mask', label: 'Permissions as bits' },
        { value: 'gcd', label: 'Greatest common divisor (Euclid)' },
      ],
    },
    { name: 'x', label: 'Number', kind: 'number', help: `From 0 to ${MAX_BITS_VALUE}.`, showWhen: { field: 'mode', values: ['count'] } },
    { name: 'values', label: 'Values (comma separated)', kind: 'text', help: `1 to ${MAX_XOR_VALUES} numbers from 0 to ${MAX_BITS_VALUE}.`, showWhen: { field: 'mode', values: ['xor'] } },
    { name: 'granted', label: 'The user may (space separated)', kind: 'text', help: `Any of: ${PERMISSIONS.join(', ')}.`, showWhen: { field: 'mode', values: ['mask'] } },
    { name: 'required', label: 'The action needs (space separated)', kind: 'text', help: `Any of: ${PERMISSIONS.join(', ')}.`, showWhen: { field: 'mode', values: ['mask'] } },
    { name: 'a', label: 'First number', kind: 'number', help: `From 0 to ${MAX_GCD}.`, showWhen: { field: 'mode', values: ['gcd'] } },
    { name: 'b', label: 'Second number', kind: 'number', help: `From 0 to ${MAX_GCD}.`, showWhen: { field: 'mode', values: ['gcd'] } },
  ],
  defaults: { mode: 'count', x: '44', values: '4, 1, 2, 1, 2', granted: 'view refund', required: 'refund prices', a: '1071', b: '462' },
  presets: [
    { label: 'Count bits in 44', values: { mode: 'count', x: '44' } },
    { label: 'Count bits in 65,535', values: { mode: 'count', x: '65535' } },
    { label: 'XOR: one without a pair', values: { mode: 'xor', values: '4, 1, 2, 1, 2' } },
    { label: 'Permissions: refused', values: { mode: 'mask', granted: 'view refund', required: 'refund prices' } },
    { label: 'Permissions: allowed', values: { mode: 'mask', granted: 'view refund prices', required: 'refund prices' } },
    { label: 'GCD of 1071 and 462', values: { mode: 'gcd', a: '1071', b: '462' } },
  ],
  parse(values): ParseResult<BitsInput> {
    const raw = values.mode ?? 'count';
    const mode: BitsMode = MODES.find((m) => m === raw) ?? 'count';
    const empty: BitsInput = { mode, values: [], granted: [], required: [] };
    if (mode === 'count') {
      const x = parseIntValue(values.x ?? '', 'Number', 0, MAX_BITS_VALUE);
      return x.ok ? ok({ ...empty, values: [x.value] }) : fail(x.error);
    }
    if (mode === 'xor') {
      const list = parseIntList(values.values ?? '', { label: 'Values', min: 0, max: MAX_BITS_VALUE, minLength: 1, maxLength: MAX_XOR_VALUES });
      return list.ok ? ok({ ...empty, values: list.value }) : fail(list.error);
    }
    if (mode === 'mask') {
      const granted = parseNames(values.granted ?? '', 'The user may');
      if (!granted.ok) return fail(granted.error);
      const required = parseNames(values.required ?? '', 'The action needs');
      if (!required.ok) return fail(required.error);
      return ok({ ...empty, granted: granted.value, required: required.value });
    }
    const a = parseIntValue(values.a ?? '', 'First number', 0, MAX_GCD);
    if (!a.ok) return fail(a.error);
    const b = parseIntValue(values.b ?? '', 'Second number', 0, MAX_GCD);
    if (!b.ok) return fail(b.error);
    return ok({ ...empty, values: [a.value, b.value] });
  },
  run(input) {
    if (input.mode === 'xor') return traceXor(input.values);
    if (input.mode === 'mask') return traceMask(input.granted, input.required);
    if (input.mode === 'gcd') return traceGcd(input.values[0] ?? 0, input.values[1] ?? 0);
    return traceCount(input.values[0] ?? 0);
  },
  pseudocode(input) {
    if (input.mode === 'xor') return XOR_CODE;
    if (input.mode === 'mask') return MASK_CODE;
    if (input.mode === 'gcd') return GCD_CODE;
    return COUNT_CODE;
  },
};
