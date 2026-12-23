/**
 * Decorates server-rendered lists with the learner's progress. Any element
 * with data-progress-id gets a text status (never colour alone) and a class.
 * Runs only in the browser.
 */
import { CHANGE_EVENT, isMastered, loadProgress, type ProgressData } from '../lib/progress.ts';
import { describeDue, isDue, toLocalDate } from '../lib/revision.ts';

function render(data: ProgressData): void {
  const today = toLocalDate();
  document.querySelectorAll<HTMLElement>('[data-progress-id]').forEach((el) => {
    const id = el.dataset.progressId ?? '';
    const record = data.items[id];
    el.classList.remove('is-done', 'is-due');
    if (!record) {
      el.textContent = '';
      el.hidden = true;
      return;
    }
    const due = isDue(record.dueOn, today);
    el.classList.add(due ? 'is-due' : 'is-done');
    if (due) el.textContent = `↻ Review due ${describeDue(record.dueOn, today)}`;
    else if (isMastered(record)) el.textContent = '✓ Done, all reviews finished';
    else el.textContent = `✓ Done · next review ${describeDue(record.dueOn, today)}`;
    el.hidden = false;
  });
  document.querySelectorAll<HTMLElement>('[data-progress-count]').forEach((el) => {
    const ids = (el.dataset.progressCount ?? '').split(',').filter(Boolean);
    const done = ids.filter((id) => data.items[id] !== undefined).length;
    el.textContent = `${done} of ${ids.length} done`;
    el.hidden = false;
  });
}

function refresh(): void {
  render(loadProgress().data);
}

refresh();
window.addEventListener(CHANGE_EVENT, (event) => {
  const detail = (event as CustomEvent<ProgressData>).detail;
  if (detail) render(detail);
});
window.addEventListener('storage', refresh);
