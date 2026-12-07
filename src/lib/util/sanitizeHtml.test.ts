import { describe, expect, it } from 'vitest';
import { sanitizeBioHtml, sanitizeHtml } from './sanitizeHtml';

describe('sanitizeHtml', () => {
  const hrefOf = (html: string) => {
    const a = new DOMParser().parseFromString(sanitizeHtml(html), 'text/html').querySelector('a');
    return a?.getAttribute('href') ?? null;
  };

  it('keeps web and mail links and relative ones', () => {
    expect(hrefOf('<a href="https://example.org/x">x</a>')).toBe('https://example.org/x');
    expect(hrefOf('<a href="mailto:band@example.org">x</a>')).toBe('mailto:band@example.org');
    expect(hrefOf('<a href="/x">x</a>')).toBe('/x');
  });

  it('drops javascript links, also disguised ones', () => {
    expect(hrefOf('<a href="javascript:alert(1)">x</a>')).toBeNull();
    expect(hrefOf('<a href="java&#9;script:alert(1)">x</a>')).toBeNull();
    expect(hrefOf('<a href="java&#10;script:alert(1)">x</a>')).toBeNull();
    expect(hrefOf('<a href="&#1;javascript:alert(1)">x</a>')).toBeNull();
    expect(hrefOf('<a href=" JavaScript:alert(1)">x</a>')).toBeNull();
  });

  it('drops other schemes', () => {
    expect(hrefOf('<a href="data:text/html,x">x</a>')).toBeNull();
    expect(hrefOf('<a href="intent://x#Intent;end">x</a>')).toBeNull();
    expect(hrefOf('<a href="vbscript:x">x</a>')).toBeNull();
  });

  it('removes svg and math, which carry their own link attributes', () => {
    const out = sanitizeHtml('a<svg><a xlink:href="javascript:alert(1)"><text>x</text></a></svg><math></math>b');
    expect(out).toBe('ab');
  });

  it('removes handlers and inline styles', () => {
    expect(sanitizeHtml('<p onclick="x()" style="position:fixed">t</p>')).toBe('<p>t</p>');
  });
});

describe('sanitizeBioHtml', () => {
  it('drops the trailing "Read more on Last.fm" link', () => {
    expect(sanitizeBioHtml('A band. <a href="https://www.last.fm/music/x">Read more on Last.fm</a>.'))
      .toBe('A band.');
  });

  it('keeps links earlier in the text and everything after them', () => {
    expect(sanitizeBioHtml(
      'Formed in <a href="https://example.org/dresden">Dresden</a> in 1986. <a href="https://www.last.fm/music/x">Read more on Last.fm</a>',
    )).toBe('Formed in <a href="https://example.org/dresden">Dresden</a> in 1986.');
  });

  it('leaves a bio without a trailing link alone', () => {
    expect(sanitizeBioHtml('See <a href="https://example.org">site</a> for more.'))
      .toBe('See <a href="https://example.org">site</a> for more.');
  });
});
