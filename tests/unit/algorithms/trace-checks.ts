import { expect } from 'vitest';
import type { Panel, Trace } from '../../../src/lib/algorithms/types.ts';

/**
 * Checks every visualizer trace must pass, whatever the algorithm:
 * at least one step, text on every step, valid pseudocode lines, and panels
 * whose pointers, spans and edges refer to things that exist.
 */
export function expectWellFormed(trace: Trace, codeLines: number): void {
  expect(trace.steps.length).toBeGreaterThan(0);
  expect(trace.resultText.length).toBeGreaterThan(0);
  trace.steps.forEach((step, i) => {
    expect(step.text.trim().length, `step ${i} text`).toBeGreaterThan(5);
    if (step.line !== undefined) {
      expect(step.line, `step ${i} line`).toBeGreaterThanOrEqual(0);
      expect(step.line, `step ${i} line`).toBeLessThan(codeLines);
    }
    expect(step.panels.length, `step ${i} panels`).toBeGreaterThan(0);
    step.panels.forEach((panel) => checkPanel(panel, i));
  });
}

function checkPanel(panel: Panel, step: number): void {
  const where = `step ${step}, panel "${panel.title}"`;
  expect(panel.title.length, where).toBeGreaterThan(0);
  if (panel.kind === 'sequence') {
    for (const p of panel.pointers ?? []) {
      expect(p.index, `${where} pointer ${p.label}`).toBeGreaterThanOrEqual(0);
      expect(p.index, `${where} pointer ${p.label}`).toBeLessThan(panel.cells.length);
    }
    for (const s of panel.spans ?? []) {
      expect(s.from, `${where} span`).toBeLessThanOrEqual(s.to);
      expect(s.from, `${where} span`).toBeGreaterThanOrEqual(0);
      expect(s.to, `${where} span`).toBeLessThan(panel.cells.length);
    }
  } else if (panel.kind === 'nodes') {
    const ids = new Set(panel.nodes.map((n) => n.id));
    expect(ids.size, `${where} unique node ids`).toBe(panel.nodes.length);
    for (const e of panel.edges) {
      expect(ids.has(e.from) && ids.has(e.to), `${where} edge ${e.from}->${e.to}`).toBe(true);
    }
    for (const n of panel.nodes) expect(Number.isFinite(n.x) && Number.isFinite(n.y), `${where} node ${n.id}`).toBe(true);
  } else if (panel.kind === 'table') {
    for (const row of panel.rows) expect(row.cells.length, `${where} row ${row.header}`).toBe(panel.columns.length);
  } else if (panel.kind === 'timeline') {
    expect(panel.max, where).toBeGreaterThanOrEqual(panel.min);
    for (const row of panel.rows) for (const b of row.bars) expect(b.end, `${where} bar ${b.label}`).toBeGreaterThanOrEqual(b.start);
  } else if (panel.kind === 'chart') {
    expect(panel.xMax, where).toBeGreaterThan(0);
    expect(panel.yMax, where).toBeGreaterThan(0);
  }
}
