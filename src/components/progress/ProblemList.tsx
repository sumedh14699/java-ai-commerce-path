/**
 * A list of practice problems with progress. Used for the ladder on each DSA
 * page and, with filters, on the Practice page. Each entry links out to the
 * problem; nothing from the problem itself is copied here.
 */
import { useMemo, useState } from 'preact/hooks';
import type { Difficulty, Problem } from '../../data/problems.ts';
import { review, unmark, type ItemRecord } from '../../lib/progress.ts';
import { describeDue, isDue } from '../../lib/revision.ts';
import { useProgress } from './useProgress.ts';

type StatusFilter = 'all' | 'todo' | 'done' | 'due' | 'struggled';

interface Props {
  problems: Problem[];
  /** Show filters by pattern, difficulty and status (the Practice page). */
  filters?: boolean;
  /** Pattern ID -> title and link, to show and filter by pattern. */
  patterns?: Record<string, { title: string; href: string | null }>;
}

const DIFFICULTY_LABEL: Record<Difficulty, string> = { easy: 'Easy', medium: 'Medium', hard: 'Hard' };
const DIFFICULTY_SHAPE: Record<Difficulty, string> = { easy: '●', medium: '●●', hard: '●●●' };

function statusText(record: ItemRecord | undefined, today: string): string {
  if (!record) return 'Not solved yet';
  if (record.dueOn === null) return '✓ Solved, all reviews finished';
  if (isDue(record.dueOn, today)) return `↻ Review due ${describeDue(record.dueOn, today)}`;
  return `✓ Solved · review ${describeDue(record.dueOn, today)}`;
}

export default function ProblemList({ problems, filters = false, patterns }: Props) {
  const progress = useProgress();
  const [pattern, setPattern] = useState('all');
  const [difficulty, setDifficulty] = useState<'all' | Difficulty>('all');
  const [status, setStatus] = useState<StatusFilter>('all');
  const today = progress.today;

  const visible = useMemo(
    () =>
      problems.filter((p) => {
        if (pattern !== 'all' && p.pattern !== pattern) return false;
        if (difficulty !== 'all' && p.difficulty !== difficulty) return false;
        const record = progress.data.items[p.id];
        switch (status) {
          case 'todo':
            return !record;
          case 'done':
            return Boolean(record);
          case 'due':
            return Boolean(record && isDue(record.dueOn, today));
          case 'struggled':
            return Boolean(record && record.struggles > 0);
          default:
            return true;
        }
      }),
    [problems, pattern, difficulty, status, progress.data, today],
  );

  const solved = problems.filter((p) => progress.data.items[p.id]).length;

  return (
    <div class="problems not-content" data-testid="problem-list">
      {filters && (
        <form class="problems__filters" onSubmit={(e) => e.preventDefault()} aria-label="Filter problems">
          {patterns && (
            <label>
              Pattern
              <select value={pattern} onChange={(e) => setPattern((e.currentTarget as HTMLSelectElement).value)}>
                <option value="all">All patterns</option>
                {Object.entries(patterns).map(([id, p]) => (
                  <option key={id} value={id}>
                    {p.title}
                  </option>
                ))}
              </select>
            </label>
          )}
          <label>
            Difficulty
            <select
              value={difficulty}
              onChange={(e) => setDifficulty((e.currentTarget as HTMLSelectElement).value as 'all' | Difficulty)}
            >
              <option value="all">All</option>
              <option value="easy">Easy</option>
              <option value="medium">Medium</option>
              <option value="hard">Hard</option>
            </select>
          </label>
          <label>
            Status
            <select value={status} onChange={(e) => setStatus((e.currentTarget as HTMLSelectElement).value as StatusFilter)}>
              <option value="all">All</option>
              <option value="todo">Not solved yet</option>
              <option value="done">Solved</option>
              <option value="due">Due for review</option>
              <option value="struggled">Struggled at least once</option>
            </select>
          </label>
        </form>
      )}
      <p class="problems__count" aria-live="polite">
        {filters ? `Showing ${visible.length} of ${problems.length} problems. ` : ''}
        {progress.ready ? `${solved} of ${problems.length} solved.` : ''}
      </p>
      <ol class="problems__list">
        {visible.map((p) => {
          const record = progress.data.items[p.id];
          const due = record ? isDue(record.dueOn, today) : false;
          const patternInfo = patterns?.[p.pattern];
          return (
            <li key={p.id} class={`problem problem--${p.difficulty}`} data-problem-id={p.id}>
              <div class="problem__head">
                <span class={`difficulty difficulty--${p.difficulty}`}>
                  <span aria-hidden="true">{DIFFICULTY_SHAPE[p.difficulty]}</span> {DIFFICULTY_LABEL[p.difficulty]}
                </span>
                <a class="problem__title" href={p.url} target="_blank" rel="noopener">
                  {p.title}
                  <span class="visually-hidden"> (LeetCode, opens in a new tab)</span>
                  <span aria-hidden="true"> ↗</span>
                </a>
              </div>
              {patternInfo && (
                <p class="problem__pattern">
                  Pattern:{' '}
                  {patternInfo.href ? <a href={patternInfo.href}>{patternInfo.title}</a> : <span>{patternInfo.title}</span>}
                </p>
              )}
              <details class="problem__hint">
                <summary>Hint</summary>
                <p>{p.hint}</p>
              </details>
              <div class="problem__status">
                <span class={record ? (due ? 'is-due' : 'is-done') : ''} role="status">
                  {progress.ready ? statusText(record, today) : ''}
                </span>
                <span class="problem__actions">
                  {(!record || due) && (
                    <button
                      type="button"
                      class="btn btn--secondary"
                      disabled={!progress.ready}
                      onClick={() => progress.update((d) => review(d, p.id, 'problem', 'good', today))}
                    >
                      {record ? 'Reviewed: solved it' : 'Solved'}
                      <span class="visually-hidden"> {p.title}</span>
                    </button>
                  )}
                  <button
                    type="button"
                    class="btn btn--ghost"
                    disabled={!progress.ready}
                    onClick={() => progress.update((d) => review(d, p.id, 'problem', 'struggled', today))}
                  >
                    Struggled
                    <span class="visually-hidden"> with {p.title}</span>
                  </button>
                  {record && (
                    <button type="button" class="btn btn--ghost" onClick={() => progress.update((d) => unmark(d, p.id))}>
                      Undo
                      <span class="visually-hidden"> {p.title}</span>
                    </button>
                  )}
                </span>
              </div>
            </li>
          );
        })}
      </ol>
      {visible.length === 0 && <p>No problems match these filters.</p>}
    </div>
  );
}
