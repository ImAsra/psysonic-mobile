import { openExternalUrl } from '@/lib/api/externalLink';

/**
 * Following a link to another site inside the app's web view would replace the
 * app with that site, and the site could reach the native bridges. Links in
 * server HTML (album notes, artist bios) are plain `<a href>`; this catches any
 * such click that no component handled and opens web links in the system browser.
 * The native side refuses the navigation as well (`navigation_guard.rs`).
 */
export function handleExternalLinkClick(event: MouseEvent, origin = window.location.origin): void {
  if (event.defaultPrevented || event.button !== 0) return;
  const link = (event.target as Element | null)?.closest?.('a[href]');
  if (!(link instanceof HTMLAnchorElement)) return;
  const href = link.getAttribute('href') ?? '';
  if (href.startsWith('#')) return;
  let url: URL;
  try {
    url = new URL(href, window.location.href);
  } catch {
    event.preventDefault();
    return;
  }
  if (url.origin === origin && (url.protocol === 'http:' || url.protocol === 'https:' || url.protocol === 'tauri:')) return;
  event.preventDefault();
  if (url.protocol === 'http:' || url.protocol === 'https:' || url.protocol === 'mailto:') {
    void openExternalUrl(url.href).catch(() => {});
  }
}

let installed = false;

/** Bubble phase on purpose: components that open links themselves call preventDefault first. */
export function installExternalLinkGuard(): void {
  if (installed) return;
  installed = true;
  document.addEventListener('click', handleExternalLinkClick);
}
