import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest';
import { act, fireEvent, screen } from '@testing-library/react';
import { renderWithProviders } from '@/test/helpers/renderWithProviders';
import { resetAllStores } from '@/test/helpers/storeReset';
import { swipe } from '@/test/helpers/touch';
import { makeTrack, seedQueue } from '@/test/helpers/factories';
import { registerDefaultCoverInvokeHandlers } from '@/test/mocks/tauri';
import { closeTopOverlay } from '@/features/mobileShell/android/androidBack';
import ShellQueue from './ShellQueue';

const drawer = () => screen.getByRole('dialog', { name: 'Queue' });
const scrim = () => screen.getByTestId('shell-queue-scrim');

describe('ShellQueue', () => {
  beforeEach(() => {
    vi.useFakeTimers();
    resetAllStores();
    registerDefaultCoverInvokeHandlers();
    seedQueue([makeTrack({ title: 'First song' }), makeTrack({ title: 'Second song' })]);
  });
  afterEach(() => vi.useRealTimers());

  it('shows nothing while closed', () => {
    const { container } = renderWithProviders(<ShellQueue layout="wide" open={false} onClose={vi.fn()} />);
    expect(container).toBeEmptyDOMElement();
  });

  it('wide: the queue is a column beside the content, no dialog', () => {
    const { container } = renderWithProviders(<ShellQueue layout="wide" open onClose={vi.fn()} />);
    expect(container.querySelector('.mobile-shell-queue--column')).toHaveTextContent('First song');
    expect(screen.queryByRole('dialog')).toBeNull();
  });

  it('medium: a drawer that takes the focus and gives it back on close', () => {
    const opener = document.createElement('button');
    document.body.appendChild(opener);
    opener.focus();
    const { unmount } = renderWithProviders(<ShellQueue layout="medium" open onClose={vi.fn()} />);
    // Not modal: the player bar beside it stays usable, for screen readers too.
    expect(drawer()).not.toHaveAttribute('aria-modal');
    expect(drawer()).toHaveTextContent('First song');
    expect(drawer()).toHaveFocus();
    unmount();
    expect(opener).toHaveFocus();
    opener.remove();
  });

  it('a tap beside the drawer closes it after it slid out; a tap inside does not', () => {
    const onClose = vi.fn();
    renderWithProviders(<ShellQueue layout="medium" open onClose={onClose} />);
    fireEvent.click(drawer());
    act(() => { vi.advanceTimersByTime(500); });
    expect(onClose).not.toHaveBeenCalled();

    fireEvent.click(scrim());
    expect(scrim()).toHaveClass('is-closing');
    expect(onClose).not.toHaveBeenCalled();
    act(() => { vi.advanceTimersByTime(240); });
    expect(onClose).toHaveBeenCalledOnce();
  });

  it('Escape closes the drawer', () => {
    const onClose = vi.fn();
    renderWithProviders(<ShellQueue layout="medium" open onClose={onClose} />);
    fireEvent.keyDown(document, { key: 'Escape' });
    act(() => { vi.advanceTimersByTime(240); });
    expect(onClose).toHaveBeenCalledOnce();
  });

  it('the Android back key closes the drawer before it goes back a page', () => {
    const onClose = vi.fn();
    renderWithProviders(<ShellQueue layout="medium" open onClose={onClose} />);
    expect(closeTopOverlay()).toBe(true);
    act(() => { vi.advanceTimersByTime(240); });
    expect(onClose).toHaveBeenCalledOnce();
  });

  it('a swipe to the right closes the drawer, a short one springs back', () => {
    const onClose = vi.fn();
    renderWithProviders(<ShellQueue layout="medium" open onClose={onClose} />);

    swipe(drawer(), { x: 100, y: 300 }, { x: 140, y: 302 }, 20);
    act(() => { vi.advanceTimersByTime(240); });
    expect(onClose).not.toHaveBeenCalled();
    expect(drawer().style.transform).toBe('');

    const moves = swipe(drawer(), { x: 100, y: 300 }, { x: 260, y: 305 });
    expect(moves[moves.length - 1].defaultPrevented).toBe(true);
    act(() => { vi.advanceTimersByTime(240); });
    expect(onClose).toHaveBeenCalledOnce();
  });

  it('a vertical swipe scrolls the queue and leaves the drawer where it is', () => {
    const onClose = vi.fn();
    renderWithProviders(<ShellQueue layout="medium" open onClose={onClose} />);
    const moves = swipe(drawer(), { x: 100, y: 300 }, { x: 120, y: 100 });
    expect(moves.some(e => e.defaultPrevented)).toBe(false);
    act(() => { vi.advanceTimersByTime(240); });
    expect(onClose).not.toHaveBeenCalled();
  });

  it('with reduced motion the drawer closes at once', () => {
    const original = window.matchMedia;
    window.matchMedia = ((query: string) => ({
      ...original(query),
      matches: query.includes('prefers-reduced-motion'),
    })) as typeof window.matchMedia;
    try {
      const onClose = vi.fn();
      renderWithProviders(<ShellQueue layout="medium" open onClose={onClose} />);
      fireEvent.click(scrim());
      expect(onClose).toHaveBeenCalledOnce();
    } finally {
      window.matchMedia = original;
    }
  });
});
