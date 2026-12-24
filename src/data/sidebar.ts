/**
 * Builds the Starlight sidebar from curriculum.ts. Only published lessons are
 * listed, because Starlight fails the build on a slug that has no page.
 * Planned lessons still appear on the roadmap, marked "Planned".
 */
import { lessonEntryId, lessonsInPhase, phases, type Lesson } from './curriculum.ts';

interface SlugItem {
  slug: string;
  label?: string;
}

interface Group {
  label: string;
  collapsed?: boolean;
  items: Array<SlugItem | Group>;
}

export type SidebarItem = SlugItem | Group;

/** Site-level pages, in the order a new learner needs them. */
export const sitePages: ReadonlyArray<{ slug: string; label: string }> = [
  { slug: 'index', label: 'Today' },
  { slug: 'roadmap', label: 'Roadmap' },
  { slug: 'fast-path', label: 'Interview fast path' },
  { slug: 'dsa', label: 'DSA patterns' },
  { slug: 'practice', label: 'Practice problems' },
  { slug: 'revise', label: 'Revise' },
  { slug: 'capstone', label: 'Capstone project' },
  { slug: 'settings', label: 'Settings and backup' },
];

function lessonItems(list: Lesson[]): SlugItem[] {
  return list
    .filter((lesson) => lesson.status === 'published')
    .map((lesson) => ({ slug: lessonEntryId(lesson), label: lesson.title }));
}

export function buildSidebar(): SidebarItem[] {
  const sidebar: SidebarItem[] = [{ label: 'Start here', items: [...sitePages] }];

  for (const phase of phases) {
    const main = lessonItems(lessonsInPhase(phase.number, 'main'));
    const dsa = lessonItems(lessonsInPhase(phase.number, 'dsa'));
    const items: Group[] = [];
    if (main.length > 0) items.push({ label: 'Main track', items: main });
    if (dsa.length > 0) items.push({ label: 'DSA track', items: dsa });
    if (items.length === 0) continue;
    sidebar.push({
      label: `Phase ${phase.number}: ${phase.title}`,
      collapsed: phase.number !== 1,
      items,
    });
  }
  return sidebar;
}
