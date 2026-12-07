/**
 * The touch shell's three layouts, chosen by the width of the app's window (CSS px), never
 * by the device: an iPad in Split View or a folded phone is as narrow as its window.
 *
 * - narrow: the phone layout (tab bar at the bottom, queue as a sheet).
 * - medium: tablets upright, unfolded foldables, a two-thirds Split View.
 * - wide: tablets in landscape, large tablets; sidebar and queue as columns, as on the desktop.
 *
 * Styles key off `data-layout` on `.app-shell`, so these numbers stay the only source.
 */
export type ShellLayout = 'narrow' | 'medium' | 'wide';

/** First width of the medium layout: Android's large-screen line (sw600dp), iPad mini upright is 744. */
export const SHELL_MEDIUM_MIN_WIDTH = 600;
/** First width of the wide layout: leaves the content at least ~460 px beside sidebar and queue. */
export const SHELL_WIDE_MIN_WIDTH = 1024;

export function shellLayoutForWidth(width: number): ShellLayout {
  if (width >= SHELL_WIDE_MIN_WIDTH) return 'wide';
  if (width >= SHELL_MEDIUM_MIN_WIDTH) return 'medium';
  return 'narrow';
}

export const SHELL_MEDIUM_QUERY = `(min-width: ${SHELL_MEDIUM_MIN_WIDTH}px)`;
export const SHELL_WIDE_QUERY = `(min-width: ${SHELL_WIDE_MIN_WIDTH}px)`;
