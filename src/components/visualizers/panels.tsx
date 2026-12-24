/**
 * Renderers for each panel kind. They draw data from a Step and hold no state.
 * Every visual state has a non-colour cue (border style, symbol or text),
 * styled in visualizer.css.
 */
import ScrollBox from '../ScrollBox.tsx';
import { edgeLabelPoint } from '../../lib/algorithms/graph-common.ts';
import type {
  CellState,
  ChartPanel,
  NodesPanel,
  Panel,
  SequencePanel,
  TablePanel,
  TimelinePanel,
  VarsPanel,
} from '../../lib/algorithms/types.ts';

export const STATE_LABELS: Record<CellState, string> = {
  default: 'Not yet looked at',
  active: 'Working on now',
  compare: 'Being compared',
  window: 'Inside the window or range',
  found: 'Part of the answer',
  done: 'Already processed',
  muted: 'Out of play',
  removed: 'Rejected or removed',
};

/** Words for screen readers, appended to a cell's value when its state matters. */
const STATE_WORDS: Partial<Record<CellState, string>> = {
  active: 'current',
  compare: 'compared',
  window: 'in window',
  found: 'answer',
  done: 'processed',
  muted: 'out of play',
  removed: 'removed',
};

function stateOf(state: CellState | undefined): CellState {
  return state ?? 'default';
}

function srState(state: CellState | undefined): string {
  const word = STATE_WORDS[stateOf(state)];
  return word ? ` (${word})` : '';
}

function SequenceView({ panel }: { panel: SequencePanel }) {
  const n = panel.cells.length;
  if (n === 0) return <p class="viz-empty">{panel.emptyText ?? '(empty)'}</p>;

  if (panel.layout === 'stack') {
    const topFirst = [...panel.cells].reverse();
    // A cell just popped is still drawn, struck through, above the stack; the top is the first one left.
    const top = topFirst.findIndex((cell) => cell.state !== 'removed');
    return (
      <ol class="viz-stack" aria-label={`${panel.title}, top first`}>
        {topFirst.map((cell, i) => (
          <li class="viz-cell" data-state={stateOf(cell.state)} key={i}>
            <span class="viz-cell__value">{cell.value}</span>
            {cell.note && <span class="viz-cell__note">{cell.note}</span>}
            {i === top && <span class="viz-stack__top">← top</span>}
            <span class="visually-hidden">{srState(cell.state)}</span>
          </li>
        ))}
      </ol>
    );
  }

  const spans = panel.spans ?? [];
  const pointerAt = new Map<number, string[]>();
  for (const p of panel.pointers ?? []) {
    if (p.index < 0 || p.index >= n) continue;
    pointerAt.set(p.index, [...(pointerAt.get(p.index) ?? []), p.label]);
  }
  const spanRows = spans.length;
  const cellRow = spanRows + 1;

  return (
    <div
      class={`viz-seq${panel.linked ? ' viz-seq--linked' : ''}`}
      style={{ gridTemplateColumns: `repeat(${n}, minmax(2.75rem, max-content))` }}
      role="list"
      aria-label={panel.title}
    >
      {spans.map((span, j) => (
        <div
          key={`span-${j}`}
          class="viz-span"
          aria-hidden="true"
          style={{ gridColumn: `${Math.max(0, span.from) + 1} / ${Math.min(n - 1, span.to) + 2}`, gridRow: j + 1 }}
        >
          {span.label}
        </div>
      ))}
      {panel.cells.map((cell, i) => (
        <div
          key={`cell-${i}`}
          role="listitem"
          class="viz-cell"
          data-state={stateOf(cell.state)}
          style={{ gridColumn: i + 1, gridRow: cellRow }}
        >
          <span class="viz-cell__value">{cell.value}</span>
          {cell.note && <span class="viz-cell__note">{cell.note}</span>}
          <span class="visually-hidden">
            {panel.indices ? ` at index ${i}` : ''}
            {srState(cell.state)}
            {pointerAt.has(i) ? `, ${pointerAt.get(i)?.join(' and ')} here` : ''}
          </span>
        </div>
      ))}
      {panel.indices &&
        panel.cells.map((_, i) => (
          <div key={`idx-${i}`} class="viz-index" aria-hidden="true" style={{ gridColumn: i + 1, gridRow: cellRow + 1 }}>
            {i}
          </div>
        ))}
      {[...pointerAt.entries()].map(([i, labels]) => (
        <div
          key={`ptr-${i}`}
          class="viz-pointer"
          aria-hidden="true"
          style={{ gridColumn: i + 1, gridRow: cellRow + (panel.indices ? 2 : 1) }}
        >
          ↑ {labels.join(', ')}
        </div>
      ))}
    </div>
  );
}

function VarsView({ panel }: { panel: VarsPanel }) {
  return (
    <dl class="viz-vars">
      {panel.vars.map((v) => (
        <div class="viz-var" data-state={stateOf(v.state)} key={v.name}>
          <dt>{v.name}</dt>
          <dd>
            {v.value}
            <span class="visually-hidden">{srState(v.state)}</span>
          </dd>
        </div>
      ))}
    </dl>
  );
}

function TableView({ panel }: { panel: TablePanel }) {
  if (panel.rows.length === 0) return <p class="viz-empty">(empty)</p>;
  return (
    <table class="viz-table">
      <thead>
        <tr>
          <th scope="col" data-sticky="">
            {panel.corner ?? ''}
          </th>
          {panel.columns.map((c, i) => (
            <th scope="col" key={i}>
              {c}
            </th>
          ))}
        </tr>
      </thead>
      <tbody>
        {panel.rows.map((row, r) => (
          <tr key={r}>
            <th scope="row" data-sticky="">
              {row.header}
            </th>
            {row.cells.map((cell, c) => (
              <td key={c} data-state={stateOf(cell.state)}>
                {cell.value}
                <span class="visually-hidden">{srState(cell.state)}</span>
              </td>
            ))}
          </tr>
        ))}
      </tbody>
    </table>
  );
}

const NODE_R = 18;
const PAIR_OFFSET = 5;

function NodesView({ panel }: { panel: NodesPanel }) {
  if (panel.nodes.length === 0) return <p class="viz-empty">(empty)</p>;
  const xs = panel.nodes.map((n) => n.x);
  const ys = panel.nodes.map((n) => n.y);
  const pad = NODE_R + 22;
  const minX = Math.min(...xs) - pad;
  const minY = Math.min(...ys) - pad;
  const width = Math.max(...xs) - Math.min(...xs) + pad * 2;
  const height = Math.max(...ys) - Math.min(...ys) + pad * 2;
  const byId = new Map(panel.nodes.map((n) => [n.id, n]));
  // A pair of edges a->b and b->a, as in a doubly linked list, is drawn as two parallel lines.
  const pairs = new Set(panel.edges.map((e) => `${e.from}->${e.to}`));
  const markerId = `arrow-${panel.title.replace(/\W+/g, '-')}`;
  const description = panel.nodes
    .map((n) => `${n.label}${srState(n.state)}${n.note ? ` ${n.note}` : ''}`)
    .join(', ');

  return (
    <svg
      class="viz-nodes"
      viewBox={`${minX} ${minY} ${width} ${height}`}
      // Shrink to fit narrow screens, but not below 80%: past that the labels get too small
      // to read, so the panel scrolls sideways instead.
      style={{ maxWidth: `${Math.max(width, 160)}px`, minWidth: `${Math.round(Math.max(width, 160) * 0.8)}px` }}
      role="img"
      aria-label={`${panel.title}: ${description}`}
    >
      {panel.directed && (
        <defs>
          <marker id={markerId} viewBox="0 0 10 10" refX="9" refY="5" markerWidth="7" markerHeight="7" orient="auto-start-reverse">
            <path d="M 0 0 L 10 5 L 0 10 z" class="viz-arrowhead" />
          </marker>
        </defs>
      )}
      {panel.edges.map((e, i) => {
        const a = byId.get(e.from);
        const b = byId.get(e.to);
        if (!a || !b) return null;
        const dx = b.x - a.x;
        const dy = b.y - a.y;
        const len = Math.hypot(dx, dy) || 1;
        // Each direction of a two-way pair moves to its own side of the centre line.
        const shift = panel.directed && pairs.has(`${e.to}->${e.from}`) ? PAIR_OFFSET : 0;
        const ox = (-dy / len) * shift;
        const oy = (dx / len) * shift;
        const x1 = a.x + (dx / len) * NODE_R + ox;
        const y1 = a.y + (dy / len) * NODE_R + oy;
        const x2 = b.x - (dx / len) * (NODE_R + (panel.directed ? 2 : 0)) + ox;
        const y2 = b.y - (dy / len) * (NODE_R + (panel.directed ? 2 : 0)) + oy;
        return (
          <g key={i} class="viz-edge" data-state={stateOf(e.state)}>
            <line x1={x1} y1={y1} x2={x2} y2={y2} {...(panel.directed ? { 'marker-end': `url(#${markerId})` } : {})} />
            {e.label && (
              <text x={edgeLabelPoint(a, b, e.labelAt).x} y={edgeLabelPoint(a, b, e.labelAt).y} class="viz-edge__label">
                {e.label}
              </text>
            )}
          </g>
        );
      })}
      {panel.nodes.map((n) => (
        <g key={n.id} class="viz-node" data-state={stateOf(n.state)}>
          <circle cx={n.x} cy={n.y} r={NODE_R} />
          {stateOf(n.state) === 'found' && <circle cx={n.x} cy={n.y} r={NODE_R - 4} class="viz-node__inner" />}
          <text x={n.x} y={n.y} class="viz-node__label">
            {n.label}
          </text>
          {n.note && (
            <text x={n.x} y={n.noteBelow ? n.y + NODE_R + 14 : n.y - NODE_R - 6} class="viz-node__note">
              {n.note}
            </text>
          )}
        </g>
      ))}
    </svg>
  );
}

function TimelineView({ panel }: { panel: TimelinePanel }) {
  const span = Math.max(1, panel.max - panel.min);
  const pct = (v: number) => `${((v - panel.min) / span) * 100}%`;
  const ticks = [panel.min, Math.round(panel.min + span / 2), panel.max];
  return (
    <div class="viz-timeline">
      {panel.rows.map((row, r) => (
        <div class="viz-timeline__row" key={r}>
          <span class="viz-timeline__label">{row.label}</span>
          <div class="viz-timeline__track">
            {row.bars.map((bar, b) => (
              <span
                key={b}
                class="viz-bar"
                data-state={stateOf(bar.state)}
                style={{ left: pct(bar.start), width: `max(0.4rem, ${((bar.end - bar.start) / span) * 100}%)` }}
              >
                <span class="viz-bar__label">{bar.label}</span>
                <span class="visually-hidden">{srState(bar.state)}</span>
              </span>
            ))}
          </div>
        </div>
      ))}
      <div class="viz-timeline__row viz-timeline__axis" aria-hidden="true">
        <span class="viz-timeline__label" />
        <div class="viz-timeline__track">
          {ticks.map((t) => (
            <span key={t} class="viz-tick" style={{ left: pct(t) }}>
              {t}
            </span>
          ))}
        </div>
      </div>
    </div>
  );
}

function ChartView({ panel }: { panel: ChartPanel }) {
  const W = 320;
  const H = 180;
  const x = (v: number) => (v / panel.xMax) * W;
  const y = (v: number) => H - (Math.min(v, panel.yMax) / panel.yMax) * H;
  // Series that end close together would print their names on top of each
  // other, so spread the labels at least LABEL_GAP apart, keeping their order.
  const LABEL_GAP = 12;
  const ends = panel.series
    .map((s) => ({ name: s.name, at: s.points[s.points.length - 1] }))
    .filter((e): e is { name: string; at: [number, number] } => e.at !== undefined)
    .map((e) => ({ name: e.name, y: Math.max(y(e.at[1]), 8) }))
    .sort((a, b) => b.y - a.y);
  const labelYs = new Map<string, number>();
  let floor = H + 4;
  for (const e of ends) {
    const placed = Math.min(e.y, floor - LABEL_GAP);
    labelYs.set(e.name, placed);
    floor = placed;
  }
  return (
    <figure class="viz-chart">
      <svg viewBox={`-40 -10 ${W + 60} ${H + 40}`} role="img" aria-label={`${panel.title}. ${panel.series.map((s) => s.name).join(', ')}.`}>
        <line x1={0} y1={H} x2={W} y2={H} class="viz-axis" />
        <line x1={0} y1={0} x2={0} y2={H} class="viz-axis" />
        <text x={W / 2} y={H + 30} class="viz-axis__label">
          {panel.xLabel}
        </text>
        <text x={-30} y={H / 2} class="viz-axis__label" transform={`rotate(-90 -30 ${H / 2})`}>
          {panel.yLabel}
        </text>
        {panel.markerX !== undefined && (
          <line x1={x(panel.markerX)} y1={0} x2={x(panel.markerX)} y2={H} class="viz-marker" />
        )}
        {panel.series.map((s, i) => {
          const last = s.points[s.points.length - 1];
          const labelY = labelYs.get(s.name);
          return (
            <g key={s.name} class="viz-series" data-state={stateOf(s.state)} data-index={i}>
              <polyline points={s.points.map(([px, py]) => `${x(px)},${y(py)}`).join(' ')} />
              {last && labelY !== undefined && (
                <text x={Math.min(x(last[0]) + 4, W + 4)} y={labelY} class="viz-series__label">
                  {s.name}
                </text>
              )}
            </g>
          );
        })}
      </svg>
    </figure>
  );
}

export function PanelView({ panel }: { panel: Panel }) {
  let body;
  switch (panel.kind) {
    case 'sequence':
      body = <SequenceView panel={panel} />;
      break;
    case 'vars':
      body = <VarsView panel={panel} />;
      break;
    case 'table':
      body = <TableView panel={panel} />;
      break;
    case 'nodes':
      body = <NodesView panel={panel} />;
      break;
    case 'timeline':
      body = <TimelineView panel={panel} />;
      break;
    case 'chart':
      body = <ChartView panel={panel} />;
      break;
  }
  return (
    <section class={`viz-panel viz-panel--${panel.kind}`}>
      <h3 class="viz-panel__title">{panel.title}</h3>
      <ScrollBox class="viz-panel__body" label={`${panel.title}, scrolls sideways`} follow='[data-state="active"]'>
        {body}
      </ScrollBox>
    </section>
  );
}

/** Every state used anywhere in a trace, for the legend. */
export function statesIn(panels: Panel[][]): CellState[] {
  const found = new Set<CellState>();
  const add = (s: CellState | undefined) => {
    if (s && s !== 'default') found.add(s);
  };
  for (const list of panels) {
    for (const p of list) {
      if (p.kind === 'sequence') p.cells.forEach((c) => add(c.state));
      else if (p.kind === 'vars') p.vars.forEach((v) => add(v.state));
      else if (p.kind === 'table') p.rows.forEach((r) => r.cells.forEach((c) => add(c.state)));
      else if (p.kind === 'nodes') {
        p.nodes.forEach((n) => add(n.state));
        p.edges.forEach((e) => add(e.state));
      } else if (p.kind === 'timeline') p.rows.forEach((r) => r.bars.forEach((b) => add(b.state)));
      else if (p.kind === 'chart') p.series.forEach((s) => add(s.state));
    }
  }
  const order: CellState[] = ['active', 'compare', 'window', 'found', 'done', 'muted', 'removed'];
  return order.filter((s) => found.has(s));
}
