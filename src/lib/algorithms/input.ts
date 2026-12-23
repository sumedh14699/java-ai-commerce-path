/**
 * Parsing helpers for visualizer inputs. Every limit keeps the drawing
 * readable at 360px and the trace short enough to step through by hand.
 */
import type { ParseResult } from './types.ts';

export function ok<I>(input: I): ParseResult<I> {
  return { ok: true, input };
}

export function fail<I>(error: string): ParseResult<I> {
  return { ok: false, error };
}

export interface IntListOptions {
  label: string;
  min?: number;
  max?: number;
  minLength?: number;
  maxLength?: number;
}

/** "3, 1, 4" or "3 1 4" -> [3, 1, 4]. An empty string is an empty list. */
export function parseIntList(text: string, options: IntListOptions): { ok: true; value: number[] } | { ok: false; error: string } {
  const { label, min = -999, max = 999, minLength = 0, maxLength = 16 } = options;
  const trimmed = text.trim();
  const parts = trimmed === '' ? [] : trimmed.split(/[\s,]+/);
  const values: number[] = [];
  for (const part of parts) {
    if (!/^-?\d+$/.test(part)) return { ok: false, error: `${label}: "${part}" is not a whole number.` };
    const n = Number(part);
    if (n < min || n > max) return { ok: false, error: `${label}: keep numbers between ${min} and ${max}.` };
    values.push(n);
  }
  if (values.length < minLength) {
    return { ok: false, error: `${label}: enter at least ${minLength} number${minLength === 1 ? '' : 's'}.` };
  }
  if (values.length > maxLength) return { ok: false, error: `${label}: enter at most ${maxLength} numbers.` };
  return { ok: true, value: values };
}

export function parseIntValue(
  text: string,
  label: string,
  min: number,
  max: number,
): { ok: true; value: number } | { ok: false; error: string } {
  const trimmed = text.trim();
  if (!/^-?\d+$/.test(trimmed)) return { ok: false, error: `${label}: enter a whole number.` };
  const n = Number(trimmed);
  if (n < min || n > max) return { ok: false, error: `${label}: choose a number from ${min} to ${max}.` };
  return { ok: true, value: n };
}

export function parseText(
  text: string,
  label: string,
  maxLength: number,
): { ok: true; value: string } | { ok: false; error: string } {
  const chars = Array.from(text);
  if (chars.length > maxLength) return { ok: false, error: `${label}: use at most ${maxLength} characters.` };
  return { ok: true, value: text };
}

/** Shows a value in a cell; spaces become a visible marker. */
export function show(value: string): string {
  return value === ' ' ? '␣' : value;
}
