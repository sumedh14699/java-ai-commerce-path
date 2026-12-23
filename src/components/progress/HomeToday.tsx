import { getPhase, type Lesson } from '../../data/curriculum.ts';
import { lessonHref, withBase } from '../../lib/paths.ts';
import { describeDueItems, nextLesson, phaseSummaries, routeLessons, trackSummary } from '../../lib/planner.ts';
import { describeDue } from '../../lib/revision.ts';
import StorageNotice from './StorageNotice.tsx';
import { useProgress } from './useProgress.ts';

function NextCard({ lesson, track, published }: { lesson: Lesson | undefined; track: 'main' | 'dsa'; published: number }) {
  const label = track === 'main' ? 'Next main-track lesson' : 'Next DSA pattern';
  return (
    <article class={`today-card today-card--${track}`} data-testid={`next-${track}`}>
      <h2 class="today-card__label">
        <span class="track-badge__shape" aria-hidden="true">
          {track === 'main' ? '■' : '◆'}
        </span>{' '}
        {label}
      </h2>
      {lesson ? (
        <>
          <p class="today-card__title">
            <a href={lessonHref(lesson)}>{lesson.title}</a>
          </p>
          <p class="today-card__summary">{lesson.summary}</p>
          <p class="today-card__meta">
            Phase {lesson.phase}: {getPhase(lesson.phase).title} · Week {lesson.week} · About {lesson.hours} hours
          </p>
        </>
      ) : published === 0 ? (
        <p class="today-card__summary">
          No lesson on this track is published yet. The <a href={withBase('/roadmap/')}>roadmap</a> shows what is
          planned.
        </p>
      ) : (
        <p class="today-card__summary">
          You have finished every published lesson on this track. Keep your reviews up on the{' '}
          <a href={withBase('/revise/')}>Revise page</a> and work through the{' '}
          <a href={withBase('/practice/')}>practice problems</a>.
        </p>
      )}
    </article>
  );
}

function Meter({ done, of, label }: { done: number; of: number; label: string }) {
  const percent = of === 0 ? 0 : Math.round((done / of) * 100);
  return (
    <div class="meter">
      <div class="meter__label">
        <span>{label}</span>
        <span>
          {done} of {of} done
        </span>
      </div>
      <div
        class="meter__bar"
        role="progressbar"
        aria-label={label}
        aria-valuemin={0}
        aria-valuemax={of}
        aria-valuenow={done}
        aria-valuetext={`${done} of ${of} done`}
      >
        <span style={{ width: `${percent}%` }} />
      </div>
    </div>
  );
}

export default function HomeToday() {
  const progress = useProgress();
  const { data, today } = progress;
  const route = data.settings.route;
  const main = nextLesson(data, 'main', route);
  const dsa = nextLesson(data, 'dsa', route);
  const due = describeDueItems(data, today, (lesson) => lessonHref(lesson));
  const mainSummary = trackSummary(data, 'main');
  const dsaSummary = trackSummary(data, 'dsa');
  const phasesSummary = phaseSummaries(data).filter((p) => p.published > 0);

  return (
    <div class="today not-content" data-testid="today">
      <p class="today__route">
        {route === 'fast-path' ? (
          <>
            Following the <a href={withBase('/fast-path/')}>6-week interview fast path</a>. Switch routes in{' '}
            <a href={withBase('/settings/')}>Settings</a>.
          </>
        ) : (
          <>
            Following the 20-week path, about 10 hours a week. Interviewing soon? Try the{' '}
            <a href={withBase('/fast-path/')}>6-week fast path</a>.
          </>
        )}
      </p>

      <div class="today__cards">
        <NextCard lesson={main} track="main" published={routeLessons('main', route).length} />
        <NextCard lesson={dsa} track="dsa" published={routeLessons('dsa', route).length} />
      </div>

      <section class="today-due" aria-labelledby="today-due-title" data-testid="today-due">
        <h2 id="today-due-title">Revision due</h2>
        {!progress.ready ? (
          <p>Checking what is due…</p>
        ) : due.length === 0 ? (
          <p>Nothing is due today. Lessons and problems you finish come back after 1, 3, 7, 21 and 60 days.</p>
        ) : (
          <>
            <p>
              {due.length === 1 ? '1 item is' : `${due.length} items are`} due. Review them on the{' '}
              <a href={withBase('/revise/')}>Revise page</a>.
            </p>
            <ul class="today-due__list">
              {due.slice(0, 5).map((item) => (
                <li key={item.id}>
                  <a href={item.href} {...(item.external ? { rel: 'noopener', target: '_blank' } : {})}>
                    {item.title}
                    {item.external && <span class="visually-hidden"> (opens in a new tab)</span>}
                  </a>{' '}
                  <span class="today-due__detail">
                    {item.detail}, due {describeDue(item.record.dueOn, today)}
                  </span>
                </li>
              ))}
            </ul>
          </>
        )}
      </section>

      <section class="today-progress" aria-labelledby="today-progress-title">
        <h2 id="today-progress-title">Overall progress</h2>
        <Meter label="Main track" done={mainSummary.done} of={mainSummary.published} />
        <Meter label="DSA track" done={dsaSummary.done} of={dsaSummary.published} />
        {mainSummary.published + dsaSummary.published < mainSummary.total + dsaSummary.total && (
          <p class="today-progress__note">
            Counts cover the {mainSummary.published + dsaSummary.published} published lessons. The other{' '}
            {mainSummary.total + dsaSummary.total - mainSummary.published - dsaSummary.published} are planned.
          </p>
        )}
        <details class="today-progress__phases">
          <summary>By phase</summary>
          {phasesSummary.map((p) => (
            <Meter key={p.phase} label={`Phase ${p.phase}: ${p.title}`} done={p.done} of={p.published} />
          ))}
        </details>
      </section>

      <StorageNotice available={progress.available} corrupted={progress.corrupted} always />
    </div>
  );
}
