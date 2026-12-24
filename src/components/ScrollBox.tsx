/**
 * A box that scrolls sideways when its content is too wide. While it
 * overflows it is a tab stop, so keyboard users can focus it and scroll with
 * the arrow keys (WCAG 2.1.1); when everything fits it adds no tab stop.
 */
import type { ComponentChildren } from 'preact';
import { useEffect, useLayoutEffect, useRef, useState } from 'preact/hooks';

interface Props {
  as?: 'div' | 'ol' | 'pre';
  class?: string;
  /** Name for a div box, announced when it gets focus. */
  label?: string;
  labelledBy?: string;
  /**
   * A CSS selector for the item to keep in view, such as the active cell of a
   * visualizer panel. After each render, the box scrolls sideways just enough to
   * show it. Only the box scrolls, never the page. An element marked
   * `data-sticky`, such as a table's row-header column, stays pinned to the
   * left edge, so the item is kept to the right of it.
   */
  follow?: string;
  children: ComponentChildren;
}

const FOLLOW_MARGIN = 24;

export default function ScrollBox({ as = 'div', class: className, label, labelledBy, follow, children }: Props) {
  const ref = useRef<HTMLElement>(null);
  const [overflows, setOverflows] = useState(false);
  const measure = () => {
    const el = ref.current;
    if (el) setOverflows(el.scrollWidth > el.clientWidth + 1);
  };

  const keepInView = () => {
    const el = ref.current;
    if (!el || !follow || el.scrollWidth <= el.clientWidth + 1) return;
    const target = el.querySelector(follow);
    if (!target) return;
    const box = el.getBoundingClientRect();
    const item = target.getBoundingClientRect();
    const pinned = el.querySelector('[data-sticky]');
    const left = box.left + FOLLOW_MARGIN + (pinned && pinned !== target ? pinned.getBoundingClientRect().width : 0);
    if (item.left < left) el.scrollLeft -= left - item.left;
    else if (item.right > box.right - FOLLOW_MARGIN) el.scrollLeft += item.right - (box.right - FOLLOW_MARGIN);
  };

  // Content changes with every visualizer step, so measure after each render.
  useLayoutEffect(() => {
    measure();
    keepInView();
  });
  useEffect(() => {
    const el = ref.current;
    if (!el || typeof ResizeObserver === 'undefined') return;
    const observer = new ResizeObserver(measure);
    observer.observe(el);
    return () => observer.disconnect();
  }, []);

  const Tag = as;
  // A plain div needs a role before it may carry a name; ol and pre keep their own semantics.
  const naming =
    as === 'div'
      ? { role: 'group' as const, 'aria-label': label, 'aria-labelledby': labelledBy }
      : as === 'ol'
        ? { 'aria-label': label, 'aria-labelledby': labelledBy }
        : {};
  return (
    <Tag ref={ref as never} class={className} tabIndex={overflows ? 0 : undefined} data-scrollbox="" {...naming}>
      {children}
    </Tag>
  );
}
