/**
 * Learner progress, saved in this browser's localStorage under one versioned
 * key. Every read and write is wrapped in try/catch: the site must keep working
 * when storage is blocked, full or corrupted.
 *
 * Never read storage during the Astro build. Call loadProgress() only in the
 * browser, after an island has mounted.
 */
import {
  MASTERED_STAGE,
  advance,
  isDue,
  isLocalDate,
  restart,
  type LocalDate,
} from './revision.ts';

export const STORAGE_KEY = 'jacp-progress-v1';
export const PROGRESS_VERSION = 1;
export const CHANGE_EVENT = 'jacp:progress-change';

export type ItemKind = 'lesson' | 'problem';
export type Route = 'standard' | 'fast-path';
export type ReviewResult = 'good' | 'struggled';

export interface ItemRecord {
  kind: ItemKind;
  /** The day it was first marked done. */
  firstDoneOn: LocalDate;
  /** The day it was last marked done or reviewed. */
  lastReviewedOn: LocalDate;
  /** Index into REVISION_INTERVALS; MASTERED_STAGE once all reviews are done. */
  stage: number;
  /** Next review date, or null when no review is left. */
  dueOn: LocalDate | null;
  /** Successful reviews so far. */
  reviews: number;
  /** Times the learner reported struggling. */
  struggles: number;
}

export interface QuizRecord {
  best: number;
  total: number;
  takenOn: LocalDate;
}

export interface ProgressData {
  version: typeof PROGRESS_VERSION;
  items: Record<string, ItemRecord>;
  quizzes: Record<string, QuizRecord>;
  settings: { route: Route };
  /** ISO timestamp of the last change, for the learner's information only. */
  updatedAt: string;
}

export function emptyProgress(): ProgressData {
  return { version: PROGRESS_VERSION, items: {}, quizzes: {}, settings: { route: 'standard' }, updatedAt: '' };
}

function touched(data: ProgressData): ProgressData {
  return { ...data, updatedAt: new Date().toISOString() };
}

// ---------------------------------------------------------------------------
// Pure state changes. Each returns a new object and never mutates its input.
// ---------------------------------------------------------------------------

/** Mark an item done. If it is already done, nothing changes. */
export function markDone(data: ProgressData, id: string, kind: ItemKind, today: LocalDate): ProgressData {
  if (data.items[id]) return data;
  const schedule = restart(today);
  const record: ItemRecord = {
    kind,
    firstDoneOn: today,
    lastReviewedOn: today,
    stage: schedule.stage,
    dueOn: schedule.dueOn,
    reviews: 0,
    struggles: 0,
  };
  return touched({ ...data, items: { ...data.items, [id]: record } });
}

/** Record a review. "struggled" also works on an item that was never marked done. */
export function review(
  data: ProgressData,
  id: string,
  kind: ItemKind,
  result: ReviewResult,
  today: LocalDate,
): ProgressData {
  const existing = data.items[id];
  if (!existing) {
    const started = markDone(data, id, kind, today);
    return result === 'struggled' ? review(started, id, kind, 'struggled', today) : started;
  }
  const schedule = result === 'good' ? advance(existing.stage, today) : restart(today);
  const record: ItemRecord = {
    ...existing,
    lastReviewedOn: today,
    stage: schedule.stage,
    dueOn: schedule.dueOn,
    reviews: existing.reviews + (result === 'good' ? 1 : 0),
    struggles: existing.struggles + (result === 'struggled' ? 1 : 0),
  };
  return touched({ ...data, items: { ...data.items, [id]: record } });
}

/** Forget an item entirely, as if it was never done. */
export function unmark(data: ProgressData, id: string): ProgressData {
  if (!data.items[id]) return data;
  const items = { ...data.items };
  delete items[id];
  return touched({ ...data, items });
}

/** Keep the best quiz score for a lesson. */
export function recordQuiz(
  data: ProgressData,
  lessonId: string,
  score: number,
  total: number,
  today: LocalDate,
): ProgressData {
  const previous = data.quizzes[lessonId];
  if (previous && previous.total === total && previous.best >= score) return data;
  return touched({
    ...data,
    quizzes: { ...data.quizzes, [lessonId]: { best: score, total, takenOn: today } },
  });
}

export function setRoute(data: ProgressData, route: Route): ProgressData {
  if (data.settings.route === route) return data;
  return touched({ ...data, settings: { ...data.settings, route } });
}

export function isDone(data: ProgressData, id: string): boolean {
  return data.items[id] !== undefined;
}

export function isMastered(record: ItemRecord): boolean {
  return record.stage >= MASTERED_STAGE;
}

export interface DueItem {
  id: string;
  record: ItemRecord;
}

/** Items due today or overdue, oldest due date first. */
export function dueItems(data: ProgressData, today: LocalDate): DueItem[] {
  return Object.entries(data.items)
    .filter(([, record]) => isDue(record.dueOn, today))
    .map(([id, record]) => ({ id, record }))
    .sort((a, b) => (a.record.dueOn ?? '').localeCompare(b.record.dueOn ?? '') || a.id.localeCompare(b.id));
}

// ---------------------------------------------------------------------------
// Validation, for imported files and for whatever is found in storage.
// ---------------------------------------------------------------------------

export type ValidationResult =
  | { ok: true; data: ProgressData; warnings: string[] }
  | { ok: false; errors: string[] };

function isRecord(value: unknown): value is Record<string, unknown> {
  return typeof value === 'object' && value !== null && !Array.isArray(value);
}

const ID_PATTERN = /^[a-z0-9][a-z0-9-]{0,80}$/;
const MAX_ITEMS = 5000;

/**
 * Check an unknown value and return a clean ProgressData. Unknown IDs are kept
 * only when `knownIds` is not given; otherwise they are dropped with a warning,
 * so a file from a newer version of the site cannot break this one.
 */
export function validateProgress(raw: unknown, knownIds?: ReadonlySet<string>): ValidationResult {
  const errors: string[] = [];
  const warnings: string[] = [];
  if (!isRecord(raw)) return { ok: false, errors: ['The file does not contain a progress object.'] };
  if (raw.version !== PROGRESS_VERSION) {
    return { ok: false, errors: [`Unsupported progress version: ${String(raw.version)}. Expected ${PROGRESS_VERSION}.`] };
  }
  if (!isRecord(raw.items)) errors.push('"items" must be an object.');
  if (raw.quizzes !== undefined && !isRecord(raw.quizzes)) errors.push('"quizzes" must be an object.');
  if (errors.length > 0) return { ok: false, errors };

  const items: Record<string, ItemRecord> = {};
  const rawItems = raw.items as Record<string, unknown>;
  const entries = Object.entries(rawItems);
  if (entries.length > MAX_ITEMS) return { ok: false, errors: [`Too many items (${entries.length}).`] };

  for (const [id, value] of entries) {
    if (!ID_PATTERN.test(id)) {
      errors.push(`Invalid item ID: ${JSON.stringify(id).slice(0, 60)}`);
      continue;
    }
    if (knownIds && !knownIds.has(id)) {
      warnings.push(`Skipped unknown item "${id}".`);
      continue;
    }
    if (!isRecord(value)) {
      errors.push(`Item "${id}" is not an object.`);
      continue;
    }
    const { kind, firstDoneOn, lastReviewedOn, stage, dueOn, reviews, struggles } = value;
    const problems: string[] = [];
    if (kind !== 'lesson' && kind !== 'problem') problems.push('kind');
    if (!isLocalDate(firstDoneOn)) problems.push('firstDoneOn');
    if (!isLocalDate(lastReviewedOn)) problems.push('lastReviewedOn');
    if (typeof stage !== 'number' || !Number.isInteger(stage) || stage < 0 || stage > MASTERED_STAGE) problems.push('stage');
    if (dueOn !== null && !isLocalDate(dueOn)) problems.push('dueOn');
    if (typeof reviews !== 'number' || !Number.isInteger(reviews) || reviews < 0) problems.push('reviews');
    if (typeof struggles !== 'number' || !Number.isInteger(struggles) || struggles < 0) problems.push('struggles');
    if (problems.length > 0) {
      errors.push(`Item "${id}" has invalid ${problems.join(', ')}.`);
      continue;
    }
    items[id] = {
      kind: kind as ItemKind,
      firstDoneOn: firstDoneOn as LocalDate,
      lastReviewedOn: lastReviewedOn as LocalDate,
      stage: stage as number,
      dueOn: dueOn as LocalDate | null,
      reviews: reviews as number,
      struggles: struggles as number,
    };
  }

  const quizzes: Record<string, QuizRecord> = {};
  for (const [id, value] of Object.entries((raw.quizzes as Record<string, unknown> | undefined) ?? {})) {
    if (!ID_PATTERN.test(id) || (knownIds && !knownIds.has(id))) {
      warnings.push(`Skipped quiz result for unknown lesson "${id.slice(0, 60)}".`);
      continue;
    }
    if (
      !isRecord(value) ||
      typeof value.best !== 'number' ||
      typeof value.total !== 'number' ||
      !Number.isInteger(value.best) ||
      !Number.isInteger(value.total) ||
      value.total < 1 ||
      value.best < 0 ||
      value.best > value.total ||
      !isLocalDate(value.takenOn)
    ) {
      errors.push(`Quiz result for "${id}" is invalid.`);
      continue;
    }
    quizzes[id] = { best: value.best, total: value.total, takenOn: value.takenOn };
  }

  let route: Route = 'standard';
  if (isRecord(raw.settings) && raw.settings.route !== undefined) {
    if (raw.settings.route === 'standard' || raw.settings.route === 'fast-path') route = raw.settings.route;
    else warnings.push('Unknown route setting; using the standard route.');
  }

  if (errors.length > 0) return { ok: false, errors };
  const updatedAt = typeof raw.updatedAt === 'string' ? raw.updatedAt.slice(0, 40) : '';
  return { ok: true, data: { version: PROGRESS_VERSION, items, quizzes, settings: { route }, updatedAt }, warnings };
}

// ---------------------------------------------------------------------------
// Storage. Browser only.
// ---------------------------------------------------------------------------

export interface StorageLike {
  getItem(key: string): string | null;
  setItem(key: string, value: string): void;
  removeItem(key: string): void;
}

function defaultStorage(): StorageLike | null {
  try {
    if (typeof window === 'undefined') return null;
    return window.localStorage;
  } catch {
    return null;
  }
}

export interface LoadResult {
  data: ProgressData;
  /** False when storage is blocked or unavailable: changes will not persist. */
  available: boolean;
  /** True when saved data existed but could not be read, and was ignored. */
  corrupted: boolean;
}

export function loadProgress(storage: StorageLike | null = defaultStorage()): LoadResult {
  if (!storage) return { data: emptyProgress(), available: false, corrupted: false };
  try {
    const text = storage.getItem(STORAGE_KEY);
    if (text === null) return { data: emptyProgress(), available: true, corrupted: false };
    const result = validateProgress(JSON.parse(text));
    if (result.ok) return { data: result.data, available: true, corrupted: false };
    return { data: emptyProgress(), available: true, corrupted: true };
  } catch {
    return { data: emptyProgress(), available: false, corrupted: false };
  }
}

/** Save and notify other islands on this page. Returns false if storage failed. */
export function saveProgress(data: ProgressData, storage: StorageLike | null = defaultStorage()): boolean {
  let saved = false;
  try {
    if (storage) {
      storage.setItem(STORAGE_KEY, JSON.stringify(data));
      saved = true;
    }
  } catch {
    saved = false;
  }
  try {
    if (typeof window !== 'undefined') {
      window.dispatchEvent(new CustomEvent<ProgressData>(CHANGE_EVENT, { detail: data }));
    }
  } catch {
    // Events are a convenience; ignore failures.
  }
  return saved;
}

export function clearProgress(storage: StorageLike | null = defaultStorage()): boolean {
  try {
    storage?.removeItem(STORAGE_KEY);
    if (typeof window !== 'undefined') {
      window.dispatchEvent(new CustomEvent<ProgressData>(CHANGE_EVENT, { detail: emptyProgress() }));
    }
    return storage !== null;
  } catch {
    return false;
  }
}

/** Pretty JSON for the export file. */
export function exportProgress(data: ProgressData): string {
  return `${JSON.stringify(data, null, 2)}\n`;
}
