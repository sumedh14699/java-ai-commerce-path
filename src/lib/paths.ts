/**
 * Base-aware links. GitHub Pages serves the site under /<repo>/, so a bare
 * "/roadmap/" works locally and returns 404 in production. Build every
 * internal href with withBase().
 */
import { lessonPath, type Lesson } from '../data/curriculum.ts';

function readBase(): string {
  // import.meta.env exists under Vite (Astro build, islands, Vitest). Node
  // scripts that import this file fall back to the root.
  const env = (import.meta as { env?: { BASE_URL?: string } }).env;
  return env?.BASE_URL ?? '/';
}

/** Join the base path and a site-relative path. Keeps hashes and queries. */
export function withBase(path: string, base: string = readBase()): string {
  if (/^[a-z][a-z0-9+.-]*:/i.test(path) || path.startsWith('//') || path.startsWith('#')) {
    return path;
  }
  const trimmedBase = base.replace(/\/+$/, '');
  const relative = path.startsWith('/') ? path : `/${path}`;
  return `${trimmedBase}${relative}`;
}

export function lessonHref(lesson: Pick<Lesson, 'id' | 'track'>, base?: string): string {
  return withBase(lessonPath(lesson), base);
}

/** How the practice list names a pattern: a link once its lesson is published, and "(planned)" text before that. */
export function patternLink(
  lesson: Pick<Lesson, 'id' | 'track' | 'title' | 'status'>,
  base?: string,
): { title: string; href: string | null } {
  return lesson.status === 'published'
    ? { title: lesson.title, href: lessonHref(lesson, base) }
    : { title: `${lesson.title} (planned)`, href: null };
}
