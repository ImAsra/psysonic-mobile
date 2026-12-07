import { useCallback, useEffect, useState } from 'react';
import { usePlayerStore } from '@/features/playback';
import type { ShellLayout } from '@/features/mobileShell/utils/shellLayout';

export interface ShellQueueState {
  open: boolean;
  toggle: () => void;
  close: () => void;
}

/**
 * Whether the sidebar layouts show the queue. Wide: the column, shown and hidden as on the
 * desktop (the player's queue setting, kept across starts). Medium: the drawer, closed at
 * every start and whenever the window leaves the medium width.
 */
export function useShellQueue(layout: ShellLayout): ShellQueueState {
  const isQueueVisible = usePlayerStore(s => s.isQueueVisible);
  const toggleQueue = usePlayerStore(s => s.toggleQueue);
  const [drawerOpen, setDrawerOpen] = useState(false);

  useEffect(() => {
    // React Compiler set-state-in-effect rule: the drawer closes when the layout changes
    // under it (the tablet turned, the phone unfolded further).
    // eslint-disable-next-line react-hooks/set-state-in-effect
    if (layout !== 'medium') setDrawerOpen(false);
  }, [layout]);

  const toggleDrawer = useCallback(() => setDrawerOpen(open => !open), []);
  const closeDrawer = useCallback(() => setDrawerOpen(false), []);
  const closeColumn = useCallback(() => {
    if (usePlayerStore.getState().isQueueVisible) toggleQueue();
  }, [toggleQueue]);

  if (layout === 'wide') return { open: isQueueVisible, toggle: toggleQueue, close: closeColumn };
  return { open: layout === 'medium' && drawerOpen, toggle: toggleDrawer, close: closeDrawer };
}
