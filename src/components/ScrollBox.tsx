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
  children: ComponentChildren;
}

export default function ScrollBox({ as = 'div', class: className, label, labelledBy, children }: Props) {
  const ref = useRef<HTMLElement>(null);
  const [overflows, setOverflows] = useState(false);
  const measure = () => {
    const el = ref.current;
    if (el) setOverflows(el.scrollWidth > el.clientWidth + 1);
  };

  // Content changes with every visualizer step, so measure after each render.
  useLayoutEffect(measure);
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
