/**
 * The page templates from AGENTS.md section 4. scripts/check-content.ts checks
 * that every published lesson has these level-2 headings, in this order.
 */
export const MAIN_TEMPLATE: readonly string[] = [
  'Why it matters',
  'Core idea',
  'Working example',
  'What goes wrong',
  'Interview questions',
  'Exercise',
  'Quiz',
  'Sources',
];

export const DSA_TEMPLATE: readonly string[] = [
  'How to recognise it',
  'Visualizer',
  'Brute force first',
  'Java template',
  'Complexity',
  'Practice ladder',
  'Common mistakes',
  'Engineering use',
  'Self-check',
];

/** Interview questions per main-track lesson, as <details class="qa"> blocks. */
export const INTERVIEW_QUESTIONS = { min: 3, max: 5 } as const;
