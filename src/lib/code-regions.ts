/**
 * Pick a named region out of a Java source file, so a lesson can show part of
 * a tested file without copying it into MDX.
 *
 *   // region template
 *   ...code...
 *   // endregion template
 *
 * Region marker lines never appear in the output.
 */

const START = /^\s*\/\/\s*region\s+([\w-]+)\s*$/;
const END = /^\s*\/\/\s*endregion\s+([\w-]+)\s*$/;

function isMarker(line: string): boolean {
  return START.test(line) || END.test(line);
}

/** Remove common leading indentation and surrounding blank lines. */
export function dedent(lines: string[]): string {
  let start = 0;
  let end = lines.length;
  while (start < end && (lines[start] ?? '').trim() === '') start++;
  while (end > start && (lines[end - 1] ?? '').trim() === '') end--;
  const body = lines.slice(start, end);
  const indents = body
    .filter((line) => line.trim() !== '')
    .map((line) => (/^[ \t]*/.exec(line)?.[0].length ?? 0));
  const cut = indents.length > 0 ? Math.min(...indents) : 0;
  return body.map((line) => line.slice(Math.min(cut, line.length - line.trimStart().length))).join('\n');
}

export function listRegions(source: string): string[] {
  const names: string[] = [];
  for (const line of source.split(/\r?\n/)) {
    const match = START.exec(line);
    if (match?.[1]) names.push(match[1]);
  }
  return names;
}

/** The whole file without region markers. */
export function stripMarkers(source: string): string {
  return dedent(source.split(/\r?\n/).filter((line) => !isMarker(line)));
}

/** The lines inside one region, dedented. Throws if the region is missing or unclosed. */
export function extractRegion(source: string, name: string): string {
  const lines = source.split(/\r?\n/);
  const startIndex = lines.findIndex((line) => START.exec(line)?.[1] === name);
  if (startIndex === -1) throw new Error(`Region "${name}" not found`);
  const endIndex = lines.findIndex((line, i) => i > startIndex && END.exec(line)?.[1] === name);
  if (endIndex === -1) throw new Error(`Region "${name}" is not closed`);
  const inner = lines.slice(startIndex + 1, endIndex).filter((line) => !isMarker(line));
  return dedent(inner);
}
