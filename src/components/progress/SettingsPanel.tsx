import { useRef, useState } from 'preact/hooks';
import { knownItemIds } from '../../lib/planner.ts';
import {
  clearProgress,
  emptyProgress,
  exportProgress,
  setRoute,
  validateProgress,
  type ProgressData,
  type Route,
} from '../../lib/progress.ts';
import StorageNotice from './StorageNotice.tsx';
import { useProgress } from './useProgress.ts';

type Message = { kind: 'ok' | 'error'; text: string; details?: string[] } | null;

const MAX_IMPORT_BYTES = 1_000_000;

function counts(data: ProgressData) {
  const items = Object.values(data.items);
  return {
    lessons: items.filter((i) => i.kind === 'lesson').length,
    problems: items.filter((i) => i.kind === 'problem').length,
    quizzes: Object.keys(data.quizzes).length,
  };
}

const count = (n: number, noun: string) => `${n} ${noun}${n === 1 ? '' : 's'}`;

export default function SettingsPanel() {
  const progress = useProgress();
  const [message, setMessage] = useState<Message>(null);
  const [confirmReset, setConfirmReset] = useState(false);
  const fileInput = useRef<HTMLInputElement>(null);
  const summary = counts(progress.data);

  function download() {
    const blob = new Blob([exportProgress(progress.data)], { type: 'application/json' });
    const url = URL.createObjectURL(blob);
    const link = document.createElement('a');
    link.href = url;
    link.download = `java-ai-commerce-path-progress-${progress.today}.json`;
    document.body.append(link);
    link.click();
    link.remove();
    setTimeout(() => URL.revokeObjectURL(url), 1000);
    setMessage({ kind: 'ok', text: 'Backup downloaded. Keep the file somewhere safe.' });
  }

  async function importFile(file: File) {
    if (file.size > MAX_IMPORT_BYTES) {
      setMessage({ kind: 'error', text: 'That file is too large to be a progress backup.' });
      return;
    }
    let parsed: unknown;
    try {
      parsed = JSON.parse(await file.text());
    } catch {
      setMessage({ kind: 'error', text: 'That file is not valid JSON, so nothing was imported.' });
      return;
    }
    const result = validateProgress(parsed, knownItemIds());
    if (!result.ok) {
      setMessage({
        kind: 'error',
        text: 'That file is not a valid progress backup, so nothing was imported.',
        details: result.errors.slice(0, 8),
      });
      return;
    }
    progress.update(() => result.data);
    const c = counts(result.data);
    setMessage({
      kind: 'ok',
      text: `Imported ${c.lessons} lessons, ${c.problems} problems and ${c.quizzes} quiz results. This replaced the progress that was here.`,
      ...(result.warnings.length > 0 ? { details: result.warnings.slice(0, 8) } : {}),
    });
  }

  function onFileChange(event: Event) {
    const input = event.currentTarget as HTMLInputElement;
    const file = input.files?.[0];
    if (file) void importFile(file);
    input.value = '';
  }

  function reset() {
    clearProgress();
    progress.update(() => emptyProgress());
    setConfirmReset(false);
    setMessage({ kind: 'ok', text: 'Progress reset. Everything is marked as not started.' });
  }

  function chooseRoute(route: Route) {
    progress.update((d) => setRoute(d, route));
  }

  return (
    <div class="settings not-content" data-testid="settings">
      <StorageNotice available={progress.available} corrupted={progress.corrupted} always />

      <section class="settings__section" aria-labelledby="settings-route">
        <h2 id="settings-route">Study route</h2>
        <fieldset class="settings__route">
          <legend>The home page suggests lessons in this order:</legend>
          <label>
            <input
              type="radio"
              name="route"
              value="standard"
              checked={progress.data.settings.route === 'standard'}
              disabled={!progress.ready}
              onChange={() => chooseRoute('standard')}
            />{' '}
            Full path: 20 weeks, every lesson
          </label>
          <label>
            <input
              type="radio"
              name="route"
              value="fast-path"
              checked={progress.data.settings.route === 'fast-path'}
              disabled={!progress.ready}
              onChange={() => chooseRoute('fast-path')}
            />{' '}
            Interview fast path: 6 weeks, the most-asked topics
          </label>
        </fieldset>
      </section>

      <section class="settings__section" aria-labelledby="settings-backup">
        <h2 id="settings-backup">Back up and restore</h2>
        <p>
          This browser holds {count(summary.lessons, 'finished lesson')}, {count(summary.problems, 'finished problem')}{' '}
          and {count(summary.quizzes, 'quiz result')}.
          {progress.data.updatedAt && ` Last change: ${new Date(progress.data.updatedAt).toLocaleString()}.`}
        </p>
        <div class="settings__actions">
          <button type="button" class="btn btn--primary" onClick={download} disabled={!progress.ready}>
            Export progress as JSON
          </button>
          <button
            type="button"
            class="btn btn--secondary"
            onClick={() => fileInput.current?.click()}
            disabled={!progress.ready}
          >
            Import a backup…
          </button>
          <input
            ref={fileInput}
            type="file"
            accept="application/json,.json"
            class="visually-hidden"
            tabIndex={-1}
            aria-hidden="true"
            onChange={onFileChange}
            data-testid="import-input"
          />
        </div>
        <p class="settings__hint">Importing replaces the progress in this browser. Export first if you are unsure.</p>
      </section>

      <section class="settings__section" aria-labelledby="settings-reset">
        <h2 id="settings-reset">Reset</h2>
        {!confirmReset ? (
          <button type="button" class="btn btn--danger" onClick={() => setConfirmReset(true)} disabled={!progress.ready}>
            Reset all progress…
          </button>
        ) : (
          <div class="settings__confirm" role="group" aria-label="Confirm reset">
            <p>This deletes every finished lesson, problem, review date and quiz score in this browser. It cannot be undone.</p>
            <button type="button" class="btn btn--danger" onClick={reset}>
              Yes, delete my progress
            </button>{' '}
            <button type="button" class="btn btn--ghost" onClick={() => setConfirmReset(false)}>
              Cancel
            </button>
          </div>
        )}
      </section>

      <div aria-live="polite" class="settings__message">
        {message && (
          <div class={`notice ${message.kind === 'error' ? 'notice--warning' : 'notice--ok'}`}>
            <p>{message.text}</p>
            {message.details && (
              <ul>
                {message.details.map((d) => (
                  <li key={d}>{d}</li>
                ))}
              </ul>
            )}
          </div>
        )}
      </div>
    </div>
  );
}
