/**
 * The one shared visualizer player. Every DSA lesson uses it:
 *   <Visualizer client:visible algorithm="sliding-window" />
 *
 * It loads the algorithm from the registry, parses the learner's input, runs
 * the pure step generator, and lets the learner play, pause, step forward and
 * back, change speed, scrub and reset. Arrow keys step when the stage has
 * focus. Each step is described in text, announced politely to screen readers.
 * With prefers-reduced-motion, steps change without animation.
 */
import ScrollBox from '../ScrollBox.tsx';
import { useCallback, useEffect, useMemo, useRef, useState } from 'preact/hooks';
import { registry } from '../../lib/algorithms/registry.ts';
import type { AnyAlgorithm, InputValues, Trace } from '../../lib/algorithms/types.ts';
import { PanelView, STATE_LABELS, statesIn } from './panels.tsx';

interface Props {
  algorithm: string;
  /** Override some default input values. */
  initial?: InputValues;
}

const SPEEDS = [
  { label: '0.5×', ms: 2000 },
  { label: '1×', ms: 1100 },
  { label: '2×', ms: 550 },
  { label: '4×', ms: 275 },
];

let instances = 0;

export default function Visualizer({ algorithm, initial }: Props) {
  const [algo, setAlgo] = useState<AnyAlgorithm | null>(null);
  const [loadError, setLoadError] = useState<string | null>(null);
  const [values, setValues] = useState<InputValues>({});
  const [trace, setTrace] = useState<Trace | null>(null);
  const [code, setCode] = useState<string[]>([]);
  const [error, setError] = useState<string | null>(null);
  const [index, setIndex] = useState(0);
  const [playing, setPlaying] = useState(false);
  const [speed, setSpeed] = useState(1);
  const idBase = useRef(`viz-${algorithm}-${++instances}`).current;

  const apply = useCallback(
    (a: AnyAlgorithm, next: InputValues) => {
      const parsed = a.parse(next);
      if (!parsed.ok) {
        setError(parsed.error);
        setPlaying(false);
        return;
      }
      setError(null);
      setTrace(a.run(parsed.input));
      setCode(a.pseudocode(parsed.input));
      setIndex(0);
      setPlaying(false);
    },
    [],
  );

  useEffect(() => {
    const load = registry[algorithm];
    if (!load) {
      setLoadError(`Unknown visualizer "${algorithm}".`);
      return;
    }
    let cancelled = false;
    load()
      .then((a) => {
        if (cancelled) return;
        const start = { ...a.defaults, ...initial };
        setAlgo(a);
        setValues(start);
        apply(a, start);
      })
      .catch(() => setLoadError('The visualizer could not be loaded. Check your connection and reload the page.'));
    return () => {
      cancelled = true;
    };
  }, [algorithm]);

  const total = trace?.steps.length ?? 0;
  const last = Math.max(0, total - 1);
  const step = trace?.steps[Math.min(index, last)];
  const atEnd = index >= last;

  useEffect(() => {
    if (!playing) return;
    if (atEnd) {
      setPlaying(false);
      return;
    }
    const timer = window.setTimeout(() => setIndex((i) => Math.min(i + 1, last)), SPEEDS[speed]?.ms ?? 1100);
    return () => window.clearTimeout(timer);
  }, [playing, index, speed, atEnd, last]);

  const legend = useMemo(() => (trace ? statesIn(trace.steps.map((s) => s.panels)) : []), [trace]);

  const go = (i: number) => {
    setPlaying(false);
    setIndex(Math.max(0, Math.min(last, i)));
  };

  const onStageKey = (event: KeyboardEvent) => {
    // Inside a panel that scrolls sideways, let the arrow keys scroll it.
    if (event.target !== event.currentTarget) return;
    const keys: Record<string, () => void> = {
      ArrowRight: () => go(index + 1),
      ArrowLeft: () => go(index - 1),
      Home: () => go(0),
      End: () => go(last),
      ' ': () => setPlaying((p) => !p && !atEnd),
      k: () => setPlaying((p) => !p && !atEnd),
    };
    const action = keys[event.key];
    if (action) {
      event.preventDefault();
      action();
    }
  };

  if (loadError) return <p class="notice notice--warning">{loadError}</p>;

  const visibleFields = (algo?.fields ?? []).filter(
    (f) => !f.showWhen || f.showWhen.values.includes(values[f.showWhen.field] ?? ''),
  );

  return (
    <section class="viz not-content" aria-label={`${algo?.title ?? 'Algorithm'} visualizer`} data-testid="visualizer">
      {!algo ? (
        <p class="viz__loading">Loading the visualizer…</p>
      ) : (
        <>
          <form
            class="viz__form"
            onSubmit={(event) => {
              event.preventDefault();
              apply(algo, values);
            }}
          >
            <div class="viz__fields">
              {visibleFields.map((field) => {
                const id = `${idBase}-${field.name}`;
                const helpId = `${id}-help`;
                return (
                  <div class={`viz__field viz__field--${field.kind}`} key={field.name}>
                    <label for={id}>{field.label}</label>
                    {field.kind === 'select' ? (
                      <select
                        id={id}
                        value={values[field.name] ?? ''}
                        onChange={(e) => {
                          const next = { ...values, [field.name]: (e.currentTarget as HTMLSelectElement).value };
                          setValues(next);
                          apply(algo, next);
                        }}
                      >
                        {field.options?.map((o) => (
                          <option key={o.value} value={o.value}>
                            {o.label}
                          </option>
                        ))}
                      </select>
                    ) : (
                      <input
                        id={id}
                        type="text"
                        inputMode={field.kind === 'number' ? 'numeric' : 'text'}
                        value={values[field.name] ?? ''}
                        autoComplete="off"
                        spellcheck={false}
                        aria-describedby={field.help ? helpId : undefined}
                        onInput={(e) => setValues({ ...values, [field.name]: (e.currentTarget as HTMLInputElement).value })}
                      />
                    )}
                    {field.help && (
                      <span id={helpId} class="viz__help">
                        {field.help}
                      </span>
                    )}
                  </div>
                );
              })}
              <div class="viz__field viz__field--submit">
                <button type="submit" class="btn btn--primary">
                  Run
                </button>
              </div>
            </div>
            {algo.presets.length > 0 && (
              <div class="viz__presets" role="group" aria-label="Try an example">
                <span class="viz__presets-label">Try:</span>
                {algo.presets.map((preset) => (
                  <button
                    type="button"
                    class="btn btn--ghost viz__preset"
                    key={preset.label}
                    onClick={() => {
                      const next = { ...values, ...preset.values };
                      setValues(next);
                      apply(algo, next);
                    }}
                  >
                    {preset.label}
                  </button>
                ))}
              </div>
            )}
            <p class="viz__error" role="alert">
              {error ?? ''}
            </p>
          </form>

          {trace && step && (
            <>
              <div class="viz__controls" role="group" aria-label="Playback">
                <button type="button" class="btn" onClick={() => go(0)} disabled={index === 0} aria-label="Reset to the first step">
                  <span aria-hidden="true">⏮</span> Reset
                </button>
                <button type="button" class="btn" onClick={() => go(index - 1)} disabled={index === 0} aria-label="Step back">
                  <span aria-hidden="true">◀</span> Back
                </button>
                <button
                  type="button"
                  class="btn btn--primary viz__play"
                  onClick={() => (atEnd ? (setIndex(0), setPlaying(true)) : setPlaying((p) => !p))}
                  aria-label={playing ? 'Pause' : atEnd ? 'Replay from the start' : 'Play'}
                >
                  <span aria-hidden="true">{playing ? '⏸' : '▶'}</span> {playing ? 'Pause' : atEnd ? 'Replay' : 'Play'}
                </button>
                <button type="button" class="btn" onClick={() => go(index + 1)} disabled={atEnd} aria-label="Next step">
                  Next <span aria-hidden="true">▶</span>
                </button>
                <button type="button" class="btn" onClick={() => go(last)} disabled={atEnd} aria-label="End: jump to the last step">
                  End <span aria-hidden="true">⏭</span>
                </button>
                <label class="viz__speed">
                  Speed{' '}
                  <select value={String(speed)} onChange={(e) => setSpeed(Number((e.currentTarget as HTMLSelectElement).value))}>
                    {SPEEDS.map((s, i) => (
                      <option key={s.label} value={String(i)}>
                        {s.label}
                      </option>
                    ))}
                  </select>
                </label>
              </div>
              <div class="viz__scrub">
                <label for={`${idBase}-scrub`} class="viz__counter">
                  Step {index + 1} of {total}
                </label>
                <input
                  id={`${idBase}-scrub`}
                  type="range"
                  min={1}
                  max={total}
                  value={index + 1}
                  onInput={(e) => go(Number((e.currentTarget as HTMLInputElement).value) - 1)}
                />
              </div>

              <div class="viz__body">
                <div
                  class="viz__stage"
                  role="group"
                  tabIndex={0}
                  onKeyDown={onStageKey}
                  aria-label="Algorithm state. Use the left and right arrow keys to step, Space to play or pause."
                  aria-describedby={`${idBase}-narration`}
                  data-testid="viz-stage"
                >
                  {step.panels.map((panel, i) => (
                    <PanelView panel={panel} key={`${panel.kind}-${i}`} />
                  ))}
                </div>
                {code.length > 0 && (
                  <div class="viz__code">
                    <p class="viz__code-title" id={`${idBase}-code`}>
                      Pseudocode
                    </p>
                    <ScrollBox as="ol" labelledBy={`${idBase}-code`}>
                      {code.map((line, i) => (
                        <li key={i} aria-current={step.line === i ? 'step' : undefined} class={step.line === i ? 'is-current' : ''}>
                          <span class="viz__code-marker" aria-hidden="true">
                            {step.line === i ? '\u25B6\uFE0E' : ''}
                          </span>
                          <code>{line}</code>
                        </li>
                      ))}
                    </ScrollBox>
                  </div>
                )}
              </div>

              <p id={`${idBase}-narration`} class="viz__narration" aria-live="polite" data-testid="viz-narration">
                <span class="viz__narration-step">Step {index + 1}.</span> {step.text}
                {atEnd && <strong class="viz__result"> {trace.resultText}</strong>}
              </p>

              {legend.length > 0 && (
                <ul class="viz__legend" aria-label="Legend">
                  {legend.map((state) => (
                    <li key={state}>
                      <span class="viz-cell viz-swatch" data-state={state} aria-hidden="true">
                        <span class="viz-cell__value">a</span>
                      </span>
                      {STATE_LABELS[state]}
                    </li>
                  ))}
                </ul>
              )}
            </>
          )}
        </>
      )}
    </section>
  );
}
