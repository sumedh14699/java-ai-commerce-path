import { useState } from 'preact/hooks';
import ScrollBox from '../ScrollBox.tsx';
import { recordQuiz } from '../../lib/progress.ts';
import { useProgress } from '../progress/useProgress.ts';

export interface QuizQuestion {
  question: string;
  code?: string | undefined;
  options: string[];
  answer: number;
  explanation: string;
}

interface Props {
  lessonId: string;
  questions: QuizQuestion[];
}

interface Answer {
  selected: number | null;
  checked: boolean;
}

export default function QuizIsland({ lessonId, questions }: Props) {
  const progress = useProgress();
  const [answers, setAnswers] = useState<Answer[]>(() => questions.map(() => ({ selected: null, checked: false })));
  const [saved, setSaved] = useState(false);

  const checkedCount = answers.filter((a) => a.checked).length;
  const score = answers.filter((a, i) => a.checked && a.selected === questions[i]?.answer).length;
  const finished = checkedCount === questions.length;
  const best = progress.data.quizzes[lessonId];

  function select(index: number, option: number) {
    setAnswers((prev) => prev.map((a, i) => (i === index && !a.checked ? { ...a, selected: option } : a)));
  }

  function check(index: number) {
    const next = answers.map((a, i) => (i === index ? { ...a, checked: true } : a));
    setAnswers(next);
    if (next.every((a) => a.checked) && !saved) {
      const finalScore = next.filter((a, i) => a.selected === questions[i]?.answer).length;
      progress.update((data) => recordQuiz(data, lessonId, finalScore, questions.length, progress.today));
      setSaved(true);
    }
  }

  function reset() {
    setAnswers(questions.map(() => ({ selected: null, checked: false })));
    setSaved(false);
  }

  return (
    <div class="quiz not-content" data-testid="quiz">
      <ol class="quiz__list">
        {questions.map((q, index) => {
          const answer = answers[index] ?? { selected: null, checked: false };
          const name = `quiz-${lessonId}-${index}`;
          const correct = answer.checked && answer.selected === q.answer;
          return (
            <li class="quiz__item" key={name}>
              <fieldset class="quiz__fieldset">
                <legend class="quiz__question">{q.question}</legend>
                {q.code && (
                  <ScrollBox as="pre" class="quiz__code">
                    <code>{q.code}</code>
                  </ScrollBox>
                )}
                <div class="quiz__options">
                  {q.options.map((option, optionIndex) => {
                    const id = `${name}-${optionIndex}`;
                    const isAnswer = answer.checked && optionIndex === q.answer;
                    const isWrongPick = answer.checked && optionIndex === answer.selected && optionIndex !== q.answer;
                    return (
                      <label
                        key={id}
                        for={id}
                        class={['quiz__option', isAnswer && 'quiz__option--answer', isWrongPick && 'quiz__option--wrong']
                          .filter(Boolean)
                          .join(' ')}
                      >
                        <input
                          type="radio"
                          id={id}
                          name={name}
                          checked={answer.selected === optionIndex}
                          disabled={answer.checked}
                          onChange={() => select(index, optionIndex)}
                        />
                        <span>{option}</span>
                        {isAnswer && <span class="quiz__mark"> (correct answer)</span>}
                        {isWrongPick && <span class="quiz__mark"> (your answer)</span>}
                      </label>
                    );
                  })}
                </div>
                {!answer.checked ? (
                  <button
                    type="button"
                    class="btn btn--secondary"
                    disabled={answer.selected === null}
                    onClick={() => check(index)}
                  >
                    Check answer
                  </button>
                ) : (
                  <div class={`quiz__feedback ${correct ? 'quiz__feedback--right' : 'quiz__feedback--wrong'}`} role="status">
                    <p>
                      <strong>{correct ? '✓ Correct.' : '✗ Not quite.'}</strong> {q.explanation}
                    </p>
                  </div>
                )}
              </fieldset>
            </li>
          );
        })}
      </ol>
      <div class="quiz__summary" aria-live="polite">
        {finished ? (
          <p>
            You scored <strong>{score} out of {questions.length}</strong>.
            {score < questions.length && ' Reread the explanations above, then try again tomorrow.'}{' '}
            <button type="button" class="btn btn--ghost" onClick={reset}>
              Try again
            </button>
          </p>
        ) : (
          <p>
            {checkedCount} of {questions.length} answered.
            {progress.ready && best && ` Your best so far: ${best.best} of ${best.total}.`}
          </p>
        )}
      </div>
    </div>
  );
}
