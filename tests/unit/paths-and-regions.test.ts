import { describe, expect, it } from 'vitest';
import { dedent, extractRegion, listRegions, stripMarkers } from '../../src/lib/code-regions.ts';
import { lessonHref, patternLink, withBase } from '../../src/lib/paths.ts';

describe('withBase', () => {
  const base = '/java-ai-commerce-path/';

  it('prefixes site paths with the base', () => {
    expect(withBase('/roadmap/', base)).toBe('/java-ai-commerce-path/roadmap/');
    expect(withBase('roadmap/', base)).toBe('/java-ai-commerce-path/roadmap/');
    expect(withBase('/', base)).toBe('/java-ai-commerce-path/');
    expect(withBase('/roadmap/#phase-2', '/java-ai-commerce-path')).toBe('/java-ai-commerce-path/roadmap/#phase-2');
  });

  it('leaves external links and same-page anchors alone', () => {
    expect(withBase('https://leetcode.com/problems/two-sum/', base)).toBe('https://leetcode.com/problems/two-sum/');
    expect(withBase('mailto:someone@example.com', base)).toBe('mailto:someone@example.com');
    expect(withBase('#quiz', base)).toBe('#quiz');
  });

  it('works at the root too', () => {
    expect(withBase('/roadmap/', '/')).toBe('/roadmap/');
  });

  it('builds lesson links', () => {
    expect(lessonHref({ id: 'dsa-stack', track: 'dsa' }, base)).toBe('/java-ai-commerce-path/dsa/dsa-stack/');
    expect(lessonHref({ id: 'data-sql', track: 'main' }, base)).toBe('/java-ai-commerce-path/learn/data-sql/');
  });

  it('links a published pattern and marks a planned one, so no practice link can 404', () => {
    expect(patternLink({ id: 'dsa-stack', track: 'dsa', title: 'Stack', status: 'published' }, base)).toEqual({
      title: 'Stack',
      href: '/java-ai-commerce-path/dsa/dsa-stack/',
    });
    // Every DSA lesson is published now, so this case uses a made-up lesson.
    expect(patternLink({ id: 'dsa-made-up', track: 'dsa', title: 'Made up', status: 'planned' }, base)).toEqual({
      title: 'Made up (planned)',
      href: null,
    });
  });
});

describe('code regions', () => {
  const source = [
    'package demo;',
    '',
    'class Demo {',
    '    // region greet',
    '    String greet(String name) {',
    '        return "Hi " + name;',
    '    }',
    '    // endregion greet',
    '',
    '    // region other',
    '    int other() { return 1; }',
    '    // endregion other',
    '}',
  ].join('\n');

  it('extracts and dedents one region', () => {
    expect(extractRegion(source, 'greet')).toBe('String greet(String name) {\n    return "Hi " + name;\n}');
  });

  it('lists regions', () => {
    expect(listRegions(source)).toEqual(['greet', 'other']);
  });

  it('strips markers from the whole file', () => {
    const whole = stripMarkers(source);
    expect(whole).not.toContain('region');
    expect(whole.startsWith('package demo;')).toBe(true);
  });

  it('fails loudly on a missing or unclosed region', () => {
    expect(() => extractRegion(source, 'missing')).toThrow(/not found/);
    expect(() => extractRegion('// region open\nint x;', 'open')).toThrow(/not closed/);
  });

  it('handles Windows line endings', () => {
    expect(extractRegion(source.replaceAll('\n', '\r\n'), 'other')).toBe('int other() { return 1; }');
  });

  it('dedents mixed blank lines', () => {
    expect(dedent(['', '    a', '', '      b', ''])).toBe('a\n\n  b');
  });
});
