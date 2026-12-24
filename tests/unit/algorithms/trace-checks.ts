import { expect } from 'vitest';
import type { Panel, Trace } from '../../../src/lib/algorithms/types.ts';

/**
 * Checks every visualizer trace must pass, whatever the algorithm:
 * at least one step, text on every step, valid pseudocode lines, and panels
 * whose pointers, spans and edges refer to things that exist.
 *
 * Problems are collected in plain code and asserted once. Random tests check
 * hundreds of traces, and one matcher call per field made them slow enough to
 * time out on a busy machine. The comparisons are written as `!(a >= b)` so a
 * NaN or a missing number still counts as a problem.
 */
export function expectWellFormed(trace: Trace, codeLines: number): void {
  const problems: string[] = [];
  if (!(trace.steps.length > 0)) problems.push('no steps');
  if (!(trace.resultText.length > 0)) problems.push('no result text');
  trace.steps.forEach((step, i) => {
    if (!(step.text.trim().length > 5)) problems.push(`step ${i}: text "${step.text}" is too short`);
    if (step.line !== undefined && !(step.line >= 0 && step.line < codeLines)) {
      problems.push(`step ${i}: line ${step.line} is outside 0..${codeLines - 1}`);
    }
    if (!(step.panels.length > 0)) problems.push(`step ${i}: no panels`);
    step.panels.forEach((panel) => checkPanel(panel, i, problems));
  });
  expect(problems).toEqual([]);
}

function checkPanel(panel: Panel, step: number, problems: string[]): void {
  const where = `step ${step}, panel "${panel.title}"`;
  if (!(panel.title.length > 0)) problems.push(`step ${step}: a panel has no title`);
  if (panel.kind === 'sequence') {
    for (const p of panel.pointers ?? []) {
      if (!(p.index >= 0 && p.index < panel.cells.length)) {
        problems.push(`${where}: pointer ${p.label} at ${p.index} is outside 0..${panel.cells.length - 1}`);
      }
    }
    for (const s of panel.spans ?? []) {
      if (!(s.from <= s.to && s.from >= 0 && s.to < panel.cells.length)) {
        problems.push(`${where}: span ${s.from}..${s.to} is not inside 0..${panel.cells.length - 1}`);
      }
    }
  } else if (panel.kind === 'nodes') {
    const ids = new Set(panel.nodes.map((n) => n.id));
    if (ids.size !== panel.nodes.length) problems.push(`${where}: duplicate node ids`);
    for (const e of panel.edges) {
      if (!ids.has(e.from) || !ids.has(e.to)) problems.push(`${where}: edge ${e.from}->${e.to} to a missing node`);
    }
    for (const n of panel.nodes) {
      if (!Number.isFinite(n.x) || !Number.isFinite(n.y)) problems.push(`${where}: node ${n.id} has no position`);
    }
    // Circles have radius 18: centres closer than 40 would touch.
    for (let a = 0; a < panel.nodes.length; a++) {
      for (let b = a + 1; b < panel.nodes.length; b++) {
        const p = panel.nodes[a];
        const q = panel.nodes[b];
        if (p && q && Math.hypot(p.x - q.x, p.y - q.y) < 40) problems.push(`${where}: nodes ${p.id} and ${q.id} overlap`);
      }
    }
  } else if (panel.kind === 'table') {
    for (const row of panel.rows) {
      if (row.cells.length !== panel.columns.length) {
        problems.push(`${where}: row ${row.header} has ${row.cells.length} cells for ${panel.columns.length} columns`);
      }
    }
  } else if (panel.kind === 'timeline') {
    if (!(panel.max >= panel.min)) problems.push(`${where}: max ${panel.max} is below min ${panel.min}`);
    for (const row of panel.rows) {
      for (const b of row.bars) {
        if (!(b.end >= b.start)) problems.push(`${where}: bar ${b.label} ends before it starts`);
      }
    }
  } else if (panel.kind === 'chart') {
    if (!(panel.xMax > 0 && panel.yMax > 0)) problems.push(`${where}: axis maximum is not positive`);
  }
}
