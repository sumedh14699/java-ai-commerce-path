/**
 * The contract between algorithms and the shared visualizer player.
 *
 * An algorithm is a pure function from an input to a Trace: a list of Steps.
 * Each step describes, in data, what to draw (Panels) and says in words what
 * happened (text). The player renders the current step; it knows nothing
 * about any particular algorithm.
 */

/**
 * Visual states. Each is drawn with a shape or text cue as well as colour:
 *  active   thick solid border    the element being worked on now
 *  compare  dashed border         being compared or considered
 *  window   tinted, bracketed     inside the current window or range
 *  found    double border, ✓      part of the answer
 *  done     dotted underline      already processed
 *  muted    faded                 out of play
 *  removed  struck through        rejected or popped
 */
export type CellState = 'default' | 'active' | 'compare' | 'window' | 'found' | 'done' | 'muted' | 'removed';

export interface Cell {
  value: string;
  state?: CellState;
  /** Small text under the value, e.g. an index or a count. */
  note?: string;
}

export interface Pointer {
  index: number;
  label: string;
}

export interface Span {
  from: number;
  to: number;
  label: string;
}

/** A row of cells: an array, a string, a list, a stack or a row of bits. */
export interface SequencePanel {
  kind: 'sequence';
  title: string;
  cells: Cell[];
  pointers?: Pointer[];
  spans?: Span[];
  /** Show index numbers under the cells. */
  indices?: boolean;
  /** 'stack' draws the cells bottom-up with the top marked. */
  layout?: 'row' | 'stack';
  /** Draw arrows between cells, for linked lists. */
  linked?: boolean;
  emptyText?: string;
}

/** Named values such as sums, counters and the best answer so far. */
export interface VarsPanel {
  kind: 'vars';
  title: string;
  vars: Array<{ name: string; value: string; state?: CellState }>;
}

/** A grid with row and column headers: DP tables, distance tables, hash buckets. */
export interface TablePanel {
  kind: 'table';
  title: string;
  corner?: string;
  columns: string[];
  rows: Array<{ header: string; cells: Cell[] }>;
}

export interface GraphNode {
  id: string;
  label: string;
  x: number;
  y: number;
  state?: CellState;
  /** Small text next to the node, such as a distance. */
  note?: string;
  /** Put the note under the node instead of above it, for nodes that edges reach from above. */
  noteBelow?: boolean;
}

export interface GraphEdge {
  from: string;
  to: string;
  label?: string;
  /** Where the label sits along the edge, from 0 at `from` to 1 at `to`. The middle if not given. */
  labelAt?: number;
  state?: CellState;
}

/** Nodes and edges at given positions: trees, tries, decision trees and graphs. */
export interface NodesPanel {
  kind: 'nodes';
  title: string;
  nodes: GraphNode[];
  edges: GraphEdge[];
  directed?: boolean;
}

/** Bars on a shared axis: intervals and promotions over time. */
export interface TimelinePanel {
  kind: 'timeline';
  title: string;
  min: number;
  max: number;
  rows: Array<{ label: string; bars: Array<{ start: number; end: number; label: string; state?: CellState }> }>;
}

/** Line chart: how cost grows with input size. */
export interface ChartPanel {
  kind: 'chart';
  title: string;
  xLabel: string;
  yLabel: string;
  series: Array<{ name: string; points: Array<[number, number]>; state?: CellState }>;
  markerX?: number;
  yMax: number;
  xMax: number;
}

export type Panel = SequencePanel | VarsPanel | TablePanel | NodesPanel | TimelinePanel | ChartPanel;

export interface Step {
  /** What happened in this step, in one or two plain sentences. */
  text: string;
  /** Index of the pseudocode line to highlight. */
  line?: number;
  panels: Panel[];
}

export interface Trace<R = unknown> {
  steps: Step[];
  result: R;
  /** The answer in words, shown after the last step. */
  resultText: string;
}

export interface InputField {
  name: string;
  label: string;
  kind: 'text' | 'number' | 'select';
  help?: string;
  options?: Array<{ value: string; label: string }>;
  /** Only show this field when another field has one of these values. */
  showWhen?: { field: string; values: string[] };
}

export type ParseResult<I> = { ok: true; input: I } | { ok: false; error: string };

export type InputValues = Record<string, string>;

export interface Algorithm<I = unknown, R = unknown> {
  id: string;
  title: string;
  fields: InputField[];
  defaults: InputValues;
  /** Ready-made inputs to try, including edge cases. */
  presets: Array<{ label: string; values: InputValues }>;
  parse(values: InputValues): ParseResult<I>;
  run(input: I): Trace<R>;
  pseudocode(input: I): string[];
}

/** Erase the input type so algorithms can sit in one registry. */
export type AnyAlgorithm = Algorithm<any, unknown>; // eslint-disable-line @typescript-eslint/no-explicit-any
