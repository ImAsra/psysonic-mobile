import { useSyncExternalStore } from 'react';
import {
  SHELL_MEDIUM_QUERY,
  SHELL_WIDE_QUERY,
  type ShellLayout,
} from '@/features/mobileShell/utils/shellLayout';

let queries: { medium: MediaQueryList; wide: MediaQueryList } | null = null;

function lists(): { medium: MediaQueryList; wide: MediaQueryList } {
  if (!queries) {
    queries = { medium: window.matchMedia(SHELL_MEDIUM_QUERY), wide: window.matchMedia(SHELL_WIDE_QUERY) };
  }
  return queries;
}

function subscribe(onChange: () => void): () => void {
  const { medium, wide } = lists();
  medium.addEventListener('change', onChange);
  wide.addEventListener('change', onChange);
  return () => {
    medium.removeEventListener('change', onChange);
    wide.removeEventListener('change', onChange);
  };
}

function snapshot(): ShellLayout {
  const { medium, wide } = lists();
  if (wide.matches) return 'wide';
  if (medium.matches) return 'medium';
  return 'narrow';
}

/**
 * The touch shell's layout for the current window width (see `utils/shellLayout.ts`).
 * Follows the window live: unfolding, turning a tablet or resizing a Split View switches it
 * without a reload.
 */
export function useShellLayout(): ShellLayout {
  return useSyncExternalStore(subscribe, snapshot, () => 'narrow');
}

/** Tests: forget the cached media queries (a test swaps `window.matchMedia`). */
export function resetShellLayoutQueriesForTests(): void {
  queries = null;
}
