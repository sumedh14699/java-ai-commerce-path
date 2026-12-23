import { defineCollection } from 'astro:content';
import { glob } from 'astro/loaders';
import { z } from 'astro/zod';
import { docsLoader } from '@astrojs/starlight/loaders';
import { docsSchema } from '@astrojs/starlight/schema';

/**
 * YAML reads an unquoted 2026-12-24 as a Date at UTC midnight. Accept either
 * form and keep the plain YYYY-MM-DD string.
 */
const calendarDate = z
  .union([z.iso.date(), z.date()])
  .transform((value) => (typeof value === 'string' ? value : value.toISOString().slice(0, 10)));

const source = z.object({
  title: z.string().min(3),
  url: z.url({ protocol: /^https$/ }),
  /** The day this source was last read and checked against the lesson. */
  checked: calendarDate,
});

const docs = defineCollection({
  loader: docsLoader(),
  schema: docsSchema({
    extend: z.object({
      /** Required on lessons that cover anything version-dependent. */
      lastVerified: calendarDate.optional(),
      sources: z.array(source).optional(),
    }),
  }),
});

const quizQuestion = z
  .object({
    question: z.string().min(10),
    /** Optional short code snippet shown with the question. */
    code: z.string().optional(),
    options: z.array(z.string().min(1)).min(2).max(5),
    /** Index of the correct option. */
    answer: z.number().int().min(0),
    explanation: z.string().min(20),
  })
  .refine((q) => q.answer < q.options.length, { message: 'answer must index one of the options' });

const quizzes = defineCollection({
  loader: glob({ pattern: '**/*.json', base: './src/content/quizzes' }),
  schema: z.object({
    questions: z.array(quizQuestion).min(3).max(5),
  }),
});

export const collections = { docs, quizzes };
