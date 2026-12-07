import { act, renderHook } from '@testing-library/react';
import { beforeEach, describe, expect, it } from 'vitest';
import { usePlayerStore } from '@/features/playback';
import { resetAllStores } from '@/test/helpers/storeReset';
import type { ShellLayout } from '@/features/mobileShell/utils/shellLayout';
import { useShellQueue } from './useShellQueue';

describe('useShellQueue', () => {
  beforeEach(() => resetAllStores());

  it('wide: the column follows the player queue setting, as on the desktop', () => {
    usePlayerStore.setState({ isQueueVisible: true });
    const { result } = renderHook(() => useShellQueue('wide'));
    expect(result.current.open).toBe(true);

    act(() => result.current.close());
    expect(result.current.open).toBe(false);
    expect(usePlayerStore.getState().isQueueVisible).toBe(false);

    // Closing a closed column does not flip it open again.
    act(() => result.current.close());
    expect(usePlayerStore.getState().isQueueVisible).toBe(false);

    act(() => result.current.toggle());
    expect(usePlayerStore.getState().isQueueVisible).toBe(true);
  });

  it('medium: the drawer starts closed, whatever the column setting says', () => {
    usePlayerStore.setState({ isQueueVisible: true });
    const { result } = renderHook(() => useShellQueue('medium'));
    expect(result.current.open).toBe(false);

    act(() => result.current.toggle());
    expect(result.current.open).toBe(true);
    // The drawer is not the column's setting.
    expect(usePlayerStore.getState().isQueueVisible).toBe(true);

    act(() => result.current.close());
    expect(result.current.open).toBe(false);
  });

  it('medium: the drawer closes when the window leaves the medium width', () => {
    usePlayerStore.setState({ isQueueVisible: false });
    const { result, rerender } = renderHook(({ layout }: { layout: ShellLayout }) => useShellQueue(layout), {
      initialProps: { layout: 'medium' },
    });
    act(() => result.current.toggle());
    expect(result.current.open).toBe(true);

    rerender({ layout: 'wide' });
    expect(result.current.open).toBe(false);
    rerender({ layout: 'medium' });
    expect(result.current.open).toBe(false);
  });

  it('narrow: no queue of the sidebar layouts', () => {
    usePlayerStore.setState({ isQueueVisible: true });
    const { result } = renderHook(() => useShellQueue('narrow'));
    expect(result.current.open).toBe(false);
  });
});
