import { isMastered, markDone, review, unmark } from '../../lib/progress.ts';
import { describeDue } from '../../lib/revision.ts';
import { useProgress } from './useProgress.ts';
import StorageNotice from './StorageNotice.tsx';

interface Props {
  lessonId: string;
  title: string;
}

/** "Mark as done" and "I struggled" for one lesson, with its next review date. */
export default function LessonProgress({ lessonId, title }: Props) {
  const progress = useProgress();
  const record = progress.data.items[lessonId];
  const today = progress.today;

  let status: string;
  if (!progress.ready) status = 'Loading your progress…';
  else if (!record) status = 'Not marked as done yet.';
  else if (isMastered(record)) status = `✓ Done on ${record.firstDoneOn}. All five reviews finished.`;
  else status = `✓ Done on ${record.firstDoneOn}. Next review ${describeDue(record.dueOn, today)} (${record.dueOn}).`;

  return (
    <section class="lesson-progress not-content" aria-labelledby={`progress-${lessonId}`} data-testid="lesson-progress">
      <h2 id={`progress-${lessonId}`} class="lesson-progress__title">
        Your progress
      </h2>
      <p class="lesson-progress__status" role="status">
        {status}
      </p>
      <div class="lesson-progress__actions">
        {!record ? (
          <>
            <button
              type="button"
              class="btn btn--primary"
              disabled={!progress.ready}
              onClick={() => progress.update((d) => markDone(d, lessonId, 'lesson', today))}
            >
              Mark “{title}” as done
            </button>
            <button
              type="button"
              class="btn btn--secondary"
              disabled={!progress.ready}
              onClick={() => progress.update((d) => review(d, lessonId, 'lesson', 'struggled', today))}
            >
              Done, but I struggled
            </button>
          </>
        ) : (
          <>
            <button
              type="button"
              class="btn btn--secondary"
              onClick={() => progress.update((d) => review(d, lessonId, 'lesson', 'struggled', today))}
            >
              I struggled: review it tomorrow
            </button>
            <button type="button" class="btn btn--ghost" onClick={() => progress.update((d) => unmark(d, lessonId))}>
              Undo: mark as not done
            </button>
          </>
        )}
      </div>
      <StorageNotice available={progress.available} corrupted={progress.corrupted} />
    </section>
  );
}
