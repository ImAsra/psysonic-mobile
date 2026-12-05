/**
 * Strip dangerous tags / attributes from server-provided HTML (artist & album
 * biographies). Removes embedded/active elements and `on*` / `javascript:` /
 * `data:` handlers before the result is fed to `dangerouslySetInnerHTML`.
 */
export function sanitizeHtml(html: string): string {
  const parser = new DOMParser();
  const doc = parser.parseFromString(html, 'text/html');
  doc.querySelectorAll(
    'script, style, iframe, frame, frameset, object, embed, form, input, button, select, textarea, base, meta, link, svg, math, template',
  ).forEach(el => el.remove());
  doc.querySelectorAll('*').forEach(el => {
    Array.from(el.attributes).forEach(attr => {
      const name = attr.name.toLowerCase();
      if (name.startsWith('on') || name === 'style' || name === 'srcset' || name === 'formaction'
        || (URL_ATTRIBUTES.has(name) && !isSafeUrl(attr.value))) {
        el.removeAttribute(attr.name);
      }
    });
  });
  return doc.body.innerHTML;
}

/** Attributes the browser follows or loads as a URL. */
const URL_ATTRIBUTES = new Set(['href', 'src', 'xlink:href', 'action', 'poster', 'background', 'cite', 'data']);

/** Schemes a link in server HTML may use; anything else (javascript:, data:, intent: …) is dropped. */
const SAFE_SCHEMES = new Set(['http:', 'https:', 'mailto:']);

/**
 * Judges a URL the way the browser will read it: the URL parser drops tabs and
 * newlines anywhere and control characters and spaces at the ends, so
 * `java&#9;script:` is still `javascript:`. Relative URLs have no scheme.
 */
function isSafeUrl(value: string): boolean {
  // eslint-disable-next-line no-control-regex
  const url = value.replace(/[\t\n\r]/g, '').replace(/^[\u0000- ]+|[\u0000- ]+$/g, '').toLowerCase();
  const scheme = /^([a-z][a-z0-9+.-]*):/.exec(url);
  return !scheme || SAFE_SCHEMES.has(`${scheme[1]}:`);
}

/** `sanitizeHtml` for artist bios: also drops the trailing "Read more on Last.fm"
 * style link, so clamped bios end cleanly. Used by the touch shell; the desktop
 * keeps its own older pattern in `nowPlayingHelpers.sanitizeHtml`. */
export function sanitizeBioHtml(html: string): string {
  // Only the last link: the match may not run across another `<a`, or a link
  // earlier in the text would take everything after it along.
  return sanitizeHtml(html).replace(/<a\b[^>]*>(?:(?!<a\b)[\s\S])*?<\/a>\.?\s*$/i, '').trim();
}
