import { act, renderHook } from '@testing-library/react';
import { afterEach, beforeEach, describe, expect, it } from 'vitest';
import { resetShellLayoutQueriesForTests, useShellLayout } from './useShellLayout';
import {
  SHELL_MEDIUM_MIN_WIDTH,
  SHELL_WIDE_MIN_WIDTH,
  shellLayoutForWidth,
} from '@/features/mobileShell/utils/shellLayout';
import { fakeWindowWidth } from '@/test/helpers/windowWidth';

describe('shellLayoutForWidth', () => {
  it('keeps phones narrow, also an iPad Split View third', () => {
    expect(shellLayoutForWidth(390)).toBe('narrow');
    expect(shellLayoutForWidth(320)).toBe('narrow');
    expect(shellLayoutForWidth(SHELL_MEDIUM_MIN_WIDTH - 1)).toBe('narrow');
  });

  it('gives tablets upright and unfolded foldables the medium layout', () => {
    expect(shellLayoutForWidth(SHELL_MEDIUM_MIN_WIDTH)).toBe('medium');
    expect(shellLayoutForWidth(707)).toBe('medium');
    expect(shellLayoutForWidth(834)).toBe('medium');
    expect(shellLayoutForWidth(SHELL_WIDE_MIN_WIDTH - 1)).toBe('medium');
  });

  it('gives tablets in landscape and large tablets the wide layout', () => {
    expect(shellLayoutForWidth(SHELL_WIDE_MIN_WIDTH)).toBe('wide');
    expect(shellLayoutForWidth(1032)).toBe('wide');
    expect(shellLayoutForWidth(1194)).toBe('wide');
  });
});

describe('useShellLayout', () => {
  let win: ReturnType<typeof fakeWindowWidth>;

  beforeEach(() => resetShellLayoutQueriesForTests());
  afterEach(() => {
    win.restore();
    resetShellLayoutQueriesForTests();
  });

  it('reads the layout of the window it starts in', () => {
    win = fakeWindowWidth(1194);
    const { result } = renderHook(() => useShellLayout());
    expect(result.current).toBe('wide');
  });

  it('follows unfolding and folding without a remount', () => {
    win = fakeWindowWidth(390);
    const { result } = renderHook(() => useShellLayout());
    expect(result.current).toBe('narrow');

    act(() => win.resize(707));
    expect(result.current).toBe('medium');

    act(() => win.resize(823));
    expect(result.current).toBe('medium');

    act(() => win.resize(390));
    expect(result.current).toBe('narrow');
  });

  it('follows a tablet turning between upright and landscape', () => {
    win = fakeWindowWidth(834);
    const { result } = renderHook(() => useShellLayout());
    expect(result.current).toBe('medium');

    act(() => win.resize(1194));
    expect(result.current).toBe('wide');

    act(() => win.resize(834));
    expect(result.current).toBe('medium');
  });
});
