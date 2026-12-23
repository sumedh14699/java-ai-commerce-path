/**
 * The Revise page: everything due today or overdue, with a button for each
 * outcome, then what comes back in the next two weeks. Uses local calendar
 * dates throughout (see src/lib/revision.ts).
 */
import { useState } from 'preact/hooks';
import { describeDueItems, revisionSummary, upcomingItems, type DueEntry } from '../../lib/planner.ts';
import { lessonHref } from '../../lib/paths.ts';
import { review } from '../../lib/progress.ts';
import { MASTERED_STAGE, describeDue } from '../../lib/revision.ts';
import StorageNotice from './StorageNotice.tsx';
import { useProgress } from './useProgress.ts';

const UPCOMING_DAYS = 14;

function ItemLink({ item }: { item: DueEntry }) {
  return (
    <a href={item.href} {...(item.external ? { rel: 'noopener', target: '_blank' } : {})}>
      {item.title}
      {item.external && <span class="visually-hidden"> (opens in a new tab)</span>}
    </a>
  );
}

function howToReview(item: DueEntry): string {
  return item.record.kind === 'problem'
    ? 'Solve it again in a blank file, without your old code or the hint.'
    : 'Explain the lesson aloud from memory, then check the interview answers or retake the quiz.';
}

export default function RevisePanel() {
  const progress = useProgress();
  const [last, setLast] = useState<string>('');
  const { data, today } = progress;

  if (!progress.ready) {
    return (
      <div class="revise not-content" data-testid="revise">
        <p>Checking what is due…</p>
      </div>
    );
  }

  const due = describeDueItems(data, today, lessonHref);
  const soon = upcomingItems(data, today, UPCOMING_DAYS, lessonHref);
  const summary = revisionSummary(data, today);

  const record = (item: DueEntry, result: 'good' | 'struggled') => {
    const next = review(data, item.id, item.record.kind, result, today);
    progress.update(() => next);
    const after = next.items[item.id];
    if (!after) return;
    setLast(
      after.dueOn === null
        ? `${item.title}: all five reviews finished.`
        : `${item.title}: next review ${describeDue(after.dueOn, today)} (${after.dueOn}).`,
    );
  };

  return (
    <div class="revise not-content" data-testid="revise">
      <section aria-labelledby="revise-due-title">
        <h2 id="revise-due-title">Due now</h2>
        <p class="revise__announce" role="status">
          {last}
        </p>
        {due.length === 0 ? (
          <p data-testid="revise-empty">
            {summary.tracked === 0
              ? 'Nothing yet. Mark a lesson or a practice problem as done and it comes back here after 1 day.'
              : 'Nothing is due today. Well done.'}
          </p>
        ) : (
          <ol class="revise__list" data-testid="revise-due">
            {due.map((item) => (
              <li class="revise__item" key={item.id}>
                <p class="revise__title">
                  <ItemLink item={item} />
                </p>
                <p class="revise__detail">
                  {item.detail} · due {describeDue(item.record.dueOn, today)} · review{' '}
                  {Math.min(item.record.stage + 1, MASTERED_STAGE)} of {MASTERED_STAGE}
                </p>
                <p class="revise__how">{howToReview(item)}</p>
                <div class="revise__actions">
                  <button
                    type="button"
                    class="btn btn--primary"
                    aria-label={`I remembered it: ${item.title}`}
                    onClick={() => record(item, 'good')}
                  >
                    I remembered it
                  </button>
                  <button
                    type="button"
                    class="btn btn--secondary"
                    aria-label={`I struggled: ${item.title}`}
                    onClick={() => record(item, 'struggled')}
                  >
                    I struggled
                  </button>
                </div>
              </li>
            ))}
          </ol>
        )}
      </section>

      <section aria-labelledby="revise-soon-title">
        <h2 id="revise-soon-title">Coming up in the next {UPCOMING_DAYS} days</h2>
        {soon.length === 0 ? (
          <p>Nothing is scheduled in the next {UPCOMING_DAYS} days.</p>
        ) : (
          <ul class="revise__soon" data-testid="revise-soon">
            {soon.map((item) => (
              <li key={item.id}>
                <ItemLink item={item} />
                <span class="revise__detail">
                  {' '}
                  · {item.detail} · {describeDue(item.record.dueOn, today)} ({item.record.dueOn})
                </span>
              </li>
            ))}
          </ul>
        )}
      </section>

      <section aria-labelledby="revise-summary-title">
        <h2 id="revise-summary-title">So far</h2>
        <ul class="revise__summary">
          <li>
            <strong>{summary.tracked}</strong> lessons and problems in your schedule
          </li>
          <li>
            <strong>{summary.mastered}</strong> with all five reviews finished
          </li>
          <li>
            <strong>{summary.struggled}</strong> you struggled with at least once
          </li>
        </ul>
      </section>

      <StorageNotice available={progress.available} corrupted={progress.corrupted} always />
    </div>
  );
}
