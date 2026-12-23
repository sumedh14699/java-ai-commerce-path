/**
 * Content that scrolls sideways must be reachable by keyboard (WCAG 2.1.1).
 * Starlight makes wide Markdown tables scroll inside their own box. This makes
 * each such table a tab stop while it is too wide for the screen, and removes
 * the tab stop again when it fits. Islands handle their own boxes with
 * src/components/ScrollBox.tsx.
 */
const SELECTOR = '.sl-markdown-content table';

function update(el: HTMLElement): void {
  if (el.scrollWidth > el.clientWidth + 1) el.tabIndex = 0;
  else el.removeAttribute('tabindex');
}

const boxes = [...document.querySelectorAll<HTMLElement>(SELECTOR)];
if (boxes.length > 0) {
  boxes.forEach(update);
  if (typeof ResizeObserver !== 'undefined') {
    const observer = new ResizeObserver((entries) => entries.forEach((e) => update(e.target as HTMLElement)));
    boxes.forEach((el) => observer.observe(el));
  }
}
