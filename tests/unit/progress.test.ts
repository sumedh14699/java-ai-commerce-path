import { describe, expect, it } from 'vitest';
import {
  MASTERED_STAGE,
} from '../../src/lib/revision.ts';
import {
  PROGRESS_VERSION,
  STORAGE_KEY,
  dueItems,
  emptyProgress,
  exportProgress,
  loadProgress,
  markDone,
  recordQuiz,
  review,
  saveProgress,
  setRoute,
  unmark,
  validateProgress,
  type StorageLike,
} from '../../src/lib/progress.ts';

class MemoryStorage implements StorageLike {
  values = new Map<string, string>();
  getItem(key: string) {
    return this.values.get(key) ?? null;
  }
  setItem(key: string, value: string) {
    this.values.set(key, value);
  }
  removeItem(key: string) {
    this.values.delete(key);
  }
}

class BrokenStorage implements StorageLike {
  getItem(): string | null {
    throw new Error('SecurityError: storage is disabled');
  }
  setItem(): void {
    throw new Error('QuotaExceededError');
  }
  removeItem(): void {
    throw new Error('SecurityError');
  }
}

describe('progress changes', () => {
  it('marks an item done and schedules it for tomorrow', () => {
    const data = markDone(emptyProgress(), 'java-collections', 'lesson', '2026-12-24');
    expect(data.items['java-collections']).toMatchObject({
      kind: 'lesson',
      firstDoneOn: '2026-12-24',
      stage: 0,
      dueOn: '2026-12-25',
      reviews: 0,
      struggles: 0,
    });
  });

  it('does not mutate its input', () => {
    const start = emptyProgress();
    markDone(start, 'java-collections', 'lesson', '2026-12-24');
    expect(start.items).toEqual({});
  });

  it('leaves an item alone when it is marked done twice', () => {
    const once = markDone(emptyProgress(), 'x', 'lesson', '2026-12-24');
    expect(markDone(once, 'x', 'lesson', '2026-12-30')).toBe(once);
  });

  it('advances through reviews until mastered', () => {
    let data = markDone(emptyProgress(), 'x', 'problem', '2026-01-01');
    let day = '2026-01-01';
    for (let i = 0; i < 5; i++) {
      day = data.items.x?.dueOn ?? day;
      data = review(data, 'x', 'problem', 'good', day);
    }
    expect(data.items.x?.stage).toBe(MASTERED_STAGE);
    expect(data.items.x?.dueOn).toBeNull();
    expect(data.items.x?.reviews).toBe(5);
  });

  it('sends a struggled item back to the 1-day gap', () => {
    let data = markDone(emptyProgress(), 'x', 'lesson', '2026-01-01');
    data = review(data, 'x', 'lesson', 'good', '2026-01-02');
    data = review(data, 'x', 'lesson', 'good', '2026-01-05');
    expect(data.items.x?.stage).toBe(2);
    data = review(data, 'x', 'lesson', 'struggled', '2026-01-12');
    expect(data.items.x).toMatchObject({ stage: 0, dueOn: '2026-01-13', struggles: 1, reviews: 2 });
  });

  it('records "struggled" on an item that was never marked done', () => {
    const data = review(emptyProgress(), 'x', 'problem', 'struggled', '2026-01-01');
    expect(data.items.x).toMatchObject({ firstDoneOn: '2026-01-01', dueOn: '2026-01-02', struggles: 1 });
  });

  it('forgets an item', () => {
    const data = unmark(markDone(emptyProgress(), 'x', 'lesson', '2026-01-01'), 'x');
    expect(data.items.x).toBeUndefined();
  });

  it('keeps only the best quiz score', () => {
    let data = recordQuiz(emptyProgress(), 'java-collections', 3, 5, '2026-01-01');
    data = recordQuiz(data, 'java-collections', 2, 5, '2026-01-02');
    expect(data.quizzes['java-collections']).toEqual({ best: 3, total: 5, takenOn: '2026-01-01' });
    data = recordQuiz(data, 'java-collections', 5, 5, '2026-01-03');
    expect(data.quizzes['java-collections']?.best).toBe(5);
  });

  it('stores the chosen route', () => {
    expect(setRoute(emptyProgress(), 'fast-path').settings.route).toBe('fast-path');
  });

  it('lists due items, oldest first', () => {
    let data = markDone(emptyProgress(), 'b', 'lesson', '2026-01-03');
    data = markDone(data, 'a', 'lesson', '2026-01-01');
    data = markDone(data, 'c', 'lesson', '2026-01-10');
    expect(dueItems(data, '2026-01-05').map((d) => d.id)).toEqual(['a', 'b']);
  });
});

describe('validation', () => {
  const valid = () => {
    let data = markDone(emptyProgress(), 'java-collections', 'lesson', '2026-01-01');
    data = recordQuiz(data, 'java-collections', 4, 5, '2026-01-01');
    return JSON.parse(exportProgress(data)) as unknown;
  };

  it('accepts its own export', () => {
    const result = validateProgress(valid());
    expect(result.ok).toBe(true);
  });

  it('rejects other versions and shapes', () => {
    expect(validateProgress(null).ok).toBe(false);
    expect(validateProgress([]).ok).toBe(false);
    expect(validateProgress({ version: 2, items: {} }).ok).toBe(false);
    expect(validateProgress({ version: PROGRESS_VERSION, items: [] }).ok).toBe(false);
  });

  it('rejects bad dates, stages and counts', () => {
    const data = valid() as { items: Record<string, Record<string, unknown>> };
    const item = data.items['java-collections'];
    if (!item) throw new Error('fixture');
    for (const [field, value] of [
      ['dueOn', '2026-02-30'],
      ['firstDoneOn', 'yesterday'],
      ['stage', 99],
      ['stage', 1.5],
      ['reviews', -1],
      ['kind', 'video'],
    ] as const) {
      const copy = structuredClone(data);
      (copy.items['java-collections'] as Record<string, unknown>)[field] = value;
      expect(validateProgress(copy).ok, `${field}=${String(value)}`).toBe(false);
    }
  });

  it('rejects a quiz score above the total', () => {
    const data = valid() as { quizzes: Record<string, unknown> };
    data.quizzes['java-collections'] = { best: 6, total: 5, takenOn: '2026-01-01' };
    expect(validateProgress(data).ok).toBe(false);
  });

  it('drops unknown IDs with a warning when known IDs are given', () => {
    const data = valid() as { items: Record<string, unknown> };
    data.items['from-a-newer-site'] = structuredClone(data.items['java-collections']);
    const result = validateProgress(data, new Set(['java-collections']));
    expect(result.ok).toBe(true);
    if (result.ok) {
      expect(Object.keys(result.data.items)).toEqual(['java-collections']);
      expect(result.warnings).toHaveLength(1);
    }
  });

  it('rejects IDs that are not slugs', () => {
    const data = valid() as { items: Record<string, unknown> };
    data.items['<script>'] = structuredClone(data.items['java-collections']);
    expect(validateProgress(data).ok).toBe(false);
  });
});

describe('storage', () => {
  it('round-trips through storage', () => {
    const storage = new MemoryStorage();
    const data = markDone(emptyProgress(), 'java-collections', 'lesson', '2026-01-01');
    expect(saveProgress(data, storage)).toBe(true);
    expect(storage.values.has(STORAGE_KEY)).toBe(true);
    const loaded = loadProgress(storage);
    expect(loaded.available).toBe(true);
    expect(loaded.data.items['java-collections']?.dueOn).toBe('2026-01-02');
  });

  it('starts empty when nothing is saved', () => {
    expect(loadProgress(new MemoryStorage())).toMatchObject({ available: true, corrupted: false });
  });

  it('ignores corrupted data and says so', () => {
    const storage = new MemoryStorage();
    storage.setItem(STORAGE_KEY, '{"version":1,"items":"nope"}');
    expect(loadProgress(storage)).toMatchObject({ corrupted: true, data: emptyProgress() });
    storage.setItem(STORAGE_KEY, '{not json');
    expect(loadProgress(storage).data).toEqual(emptyProgress());
  });

  it('keeps working when storage throws', () => {
    const broken = new BrokenStorage();
    expect(loadProgress(broken)).toMatchObject({ available: false });
    expect(saveProgress(emptyProgress(), broken)).toBe(false);
  });

  it('keeps working with no storage at all', () => {
    expect(loadProgress(null)).toMatchObject({ available: false });
    expect(saveProgress(emptyProgress(), null)).toBe(false);
  });
});
