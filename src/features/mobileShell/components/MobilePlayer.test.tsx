import { beforeEach, describe, expect, it, vi } from 'vitest';
import { act, fireEvent, screen, within } from '@testing-library/react';
import { useLocation } from 'react-router';
import { renderWithProviders } from '@/test/helpers/renderWithProviders';
import { resetAllStores } from '@/test/helpers/storeReset';
import { makeTrack, seedQueue } from '@/test/helpers/factories';
import { registerDefaultCoverInvokeHandlers } from '@/test/mocks/tauri';
import { swipe } from '@/test/helpers/touch';
import { usePlayerStore } from '@/features/playback/store/playerStore';
import { setTransitionMode } from '@/features/playback/utils/playback/playbackTransition';
import { useOrbitStore } from '@/features/orbit';
import MobilePlayer from './MobilePlayer';

function Location() {
  return <div data-testid="location">{useLocation().pathname}</div>;
}

function renderPlayer() {
  return renderWithProviders(<><MobilePlayer /><Location /></>, { route: '/now-playing' });
}

describe('MobilePlayer', () => {
  beforeEach(() => {
    resetAllStores();
    registerDefaultCoverInvokeHandlers();
    setTransitionMode('none');
    seedQueue([makeTrack({ title: 'Track One', artist: 'Stormwind', duration: 200 })]);
  });

  it('opens the Cast sheet before a receiver is available and selects a discovered route', () => {
    const bridge = {
      getState: () => JSON.stringify({ status: 'disconnected', routes: [] }),
      scan: vi.fn(), select: vi.fn(), refresh: vi.fn(), load: vi.fn(), control: vi.fn(), endSession: vi.fn(),
    };
    window.PsysonicGoogleCast = bridge;
    try {
      renderPlayer();
      fireEvent.click(screen.getByRole('button', { name: 'Google Cast' }));
      const sheet = screen.getByRole('dialog', { name: 'Google Cast' });
      expect(within(sheet).getByText(/Looking for Cast devices/)).toBeInTheDocument();
      expect(bridge.scan).toHaveBeenCalledWith(true);
      act(() => { window.dispatchEvent(new CustomEvent('psysonic:google-cast', {
        detail: { status: 'disconnected', routes: [{ id: 'tv', name: 'Living room' }] },
      })); });
      fireEvent.click(within(sheet).getByRole('button', { name: 'Living room' }));
      expect(bridge.select).toHaveBeenCalledWith('tv');
      expect(screen.queryByRole('dialog', { name: 'Google Cast' })).toBeNull();
      act(() => { window.dispatchEvent(new CustomEvent('psysonic:google-cast', {
        detail: { status: 'connected', routeId: 'tv', playing: true, position: 40, duration: 200, canSeek: true, volume: 0.6,
          routes: [{ id: 'tv', name: 'Living room' }] },
      })); });
      act(() => { window.dispatchEvent(new CustomEvent('psysonic:google-cast', {
        detail: { status: 'connected', routeId: 'tv', duration: 200, canSeek: false },
      })); });
      const position = screen.getByRole('slider', { name: 'Position in track' });
      expect(position).toHaveAttribute('aria-disabled', 'true');
      fireEvent.keyDown(position, { key: 'ArrowRight' });
      expect(bridge.control).not.toHaveBeenCalled();
      act(() => { window.dispatchEvent(new CustomEvent('psysonic:google-cast', {
        detail: { status: 'connected', routeId: 'tv', playing: true, position: 40, duration: 200, canSeek: true,
          routes: [{ id: 'tv', name: 'Living room' }] },
      })); });
      expect(position).not.toHaveAttribute('aria-disabled');
      const pause = screen.getByRole('button', { name: /pause/i });
      fireEvent.click(pause);
      expect(bridge.control).toHaveBeenCalledWith('toggle', 0);
      fireEvent.keyDown(screen.getByRole('slider', { name: 'Position in track' }), { key: 'ArrowRight' });
      expect(bridge.control).toHaveBeenCalledWith('seek', 45);
      fireEvent.change(screen.getByRole('slider', { name: /volume/i }), { target: { value: '0.3' } });
      expect(bridge.control).toHaveBeenCalledWith('volume', 0.3);
      fireEvent.click(screen.getByRole('button', { name: 'Google Cast' }));
      expect(screen.getByRole('button', { name: 'Living room', pressed: true })).toBeInTheDocument();
    } finally { delete window.PsysonicGoogleCast; }
  });

  it('swiping down closes the player', () => {
    const { container } = renderPlayer();
    const player = container.querySelector('.mobile-player') as HTMLElement;
    act(() => { swipe(player, { x: 200, y: 200 }, { x: 205, y: 450 }); });
    expect(screen.getByTestId('location')).toHaveTextContent(/^\/$/);
  });

  describe('swiping sideways across the cover', () => {
    const three = () => [
      makeTrack({ id: 'a', title: 'One', duration: 200 }),
      makeTrack({ id: 'b', title: 'Two', duration: 200 }),
      makeTrack({ id: 'c', title: 'Three', duration: 200 }),
    ];
    const current = () => usePlayerStore.getState().currentTrack?.id;
    const cover = (container: HTMLElement) => container.querySelector('.mobile-player__cover') as HTMLElement;

    it('to the left plays the next song, to the right the previous one', () => {
      seedQueue(three(), { index: 1 });
      const { container } = renderPlayer();
      act(() => { swipe(cover(container), { x: 300, y: 300 }, { x: 150, y: 310 }); });
      expect(current()).toBe('c');
      act(() => { swipe(cover(container), { x: 150, y: 300 }, { x: 300, y: 305 }); });
      expect(current()).toBe('b');
      expect(screen.getByTestId('location')).toHaveTextContent('/now-playing');
    });

    it('a short swipe, or one beside the cover, keeps the song', () => {
      seedQueue(three(), { index: 1 });
      const { container } = renderPlayer();
      act(() => { swipe(cover(container), { x: 300, y: 300 }, { x: 260, y: 300 }); });
      expect(current()).toBe('b');
      const meta = container.querySelector('.mobile-player__meta') as HTMLElement;
      act(() => { swipe(meta, { x: 300, y: 300 }, { x: 100, y: 300 }); });
      expect(current()).toBe('b');
    });

    it('an Orbit guest cannot skip by swiping either', () => {
      useOrbitStore.setState({ role: 'guest', phase: 'active' });
      seedQueue(three(), { index: 1 });
      const { container } = renderPlayer();
      act(() => { swipe(cover(container), { x: 300, y: 300 }, { x: 100, y: 300 }); });
      expect(current()).toBe('b');
    });
  });

  it('an Orbit guest cannot skip and is told why; the host can', () => {
    useOrbitStore.setState({ role: 'guest', phase: 'active' });
    const { unmount } = renderPlayer();
    for (const name of ['Previous Track', 'Next Track']) {
      const button = screen.getByRole('button', { name }) as HTMLButtonElement;
      expect(button.disabled).toBe(true);
      expect(button.title).toMatch(/Orbit host/);
    }
    unmount();
    useOrbitStore.setState({ role: 'host', phase: 'active' });
    renderPlayer();
    for (const name of ['Previous Track', 'Next Track']) {
      const button = screen.getByRole('button', { name }) as HTMLButtonElement;
      expect(button.disabled).toBe(false);
      expect(button.title).toBe('');
    }
  });

  it('favourite, lyrics, equalizer, queue and more are icon-only buttons in the bottom row, in that order', () => {
    const { container } = renderPlayer();
    const footer = container.querySelector('.mobile-player__footer') as HTMLElement;
    const meta = container.querySelector('.mobile-player__meta') as HTMLElement;
    const buttons = within(footer).getAllByRole('button');
    expect(buttons.map(b => b.getAttribute('aria-label'))).toEqual(['Favorite', 'Lyrics', 'Equalizer', 'Queue', 'More options']);
    for (const button of buttons) expect(button.textContent).toBe('');
    expect(within(meta).queryByRole('button')).toBeNull();
    expect(within(meta).getByText('Track One')).toBeInTheDocument();
  });

  it('the more button opens the song menu and a second tap closes it again', () => {
    renderPlayer();
    const more = screen.getByRole('button', { name: 'More options' });
    fireEvent.pointerDown(more);
    fireEvent.click(more);
    expect(usePlayerStore.getState().contextMenu.isOpen).toBe(true);
    // The real menu closes on mousedown; that happens between pointerdown and click.
    fireEvent.pointerDown(more);
    act(() => { usePlayerStore.getState().closeContextMenu(); });
    fireEvent.click(more);
    expect(usePlayerStore.getState().contextMenu.isOpen).toBe(false);
  });

  it('names the close button for VoiceOver with a real translation, not a raw key', () => {
    renderPlayer();
    expect(screen.getByRole('button', { name: 'Back' })).toHaveClass('mobile-player__close');
    expect(screen.queryByRole('button', { name: /^player\./ })).toBeNull();
  });

  it('a short swipe down keeps it open', () => {
    const { container } = renderPlayer();
    const player = container.querySelector('.mobile-player') as HTMLElement;
    act(() => { swipe(player, { x: 200, y: 200 }, { x: 202, y: 260 }); });
    expect(screen.getByTestId('location')).toHaveTextContent('/now-playing');
    expect(player.style.transform).toBe('');
  });

  it('dragging on the seek bar seeks instead of closing', () => {
    renderPlayer();
    const bar = screen.getByRole('slider', { name: 'Position in track' });
    act(() => { swipe(bar, { x: 200, y: 600 }, { x: 205, y: 850 }); });
    expect(screen.getByTestId('location')).toHaveTextContent('/now-playing');
  });

  it('shows the plain bar until the waveform is analysed, then the waveform', () => {
    const { container } = renderPlayer();
    expect(container.querySelector('.mobile-player__seek-slot > .mobile-player__bar')).not.toBeNull();
    expect(container.querySelector('.mobile-player__waveform canvas')).toBeNull();
    act(() => { usePlayerStore.setState({ waveformBins: [0.2, 0.5, 0.8, 0.4] }); });
    expect(container.querySelector('.mobile-player__waveform canvas')).not.toBeNull();
    expect(container.querySelector('.mobile-player__bar')).toBeNull();
    // Both live in the same fixed-height slot, so the cover keeps its size.
    expect(container.querySelector('.mobile-player__seek-slot > .mobile-player__waveform')).not.toBeNull();
  });

  it('the arrow under the transport opens the options sheet; the transitions are no longer on the player', () => {
    const { container } = renderPlayer();
    expect(container.querySelector('.mobile-player .mobile-transition-bar, .mobile-player .mobile-chips')).toBeNull();
    fireEvent.click(screen.getByRole('button', { name: 'Audio' }));
    const sheet = screen.getByRole('dialog', { name: 'Audio' });
    expect(within(sheet).getByRole('heading', { name: 'Track transitions' })).toBeInTheDocument();
    expect(within(sheet).getByRole('radiogroup', { name: 'Normalization' })).toBeInTheDocument();
  });

  it('offers the crossfade length only while crossfade is on', () => {
    renderPlayer();
    fireEvent.click(screen.getByRole('button', { name: 'Audio' }));
    expect(document.querySelector('.mobile-sheet--audio .mobile-crossfade-length')).toBeNull();
    act(() => { setTransitionMode('crossfade'); });
    expect(document.querySelector('.mobile-sheet--audio .mobile-crossfade-length')).not.toBeNull();
  });
});
