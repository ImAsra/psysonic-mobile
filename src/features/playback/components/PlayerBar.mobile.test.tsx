/**
 * The desktop player bar in the touch shell's sidebar layouts (tablets, unfolded foldables):
 * the same bar, less what the touch shell has no place for.
 */
import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest';
import { fireEvent, screen } from '@testing-library/react';
import { Route, Routes } from 'react-router';
import PlayerBar from '@/features/playback/components/PlayerBar';
import { renderWithProviders } from '@/test/helpers/renderWithProviders';
import { usePlayerStore } from '@/features/playback/store/playerStore';
import { usePlayerBarLayoutStore } from '@/features/playback/store/playerBarLayoutStore';
import { useThemeStore } from '@/store/themeStore';
import { useAuthStore } from '@/store/authStore';
import { resetAllStores } from '@/test/helpers/storeReset';
import { makeTrack } from '@/test/helpers/factories';
import { registerDefaultCoverInvokeHandlers } from '@/test/mocks/tauri';
import {
  resetActiveServerConnectionSnapshot,
  setActiveServerReachable,
  setConnectionStatus,
} from '@/lib/network/activeServerReachability';

function renderBar() {
  return renderWithProviders(
    <Routes>
      <Route path="/now-playing" element={<p>Touch player</p>} />
      <Route path="*" element={<PlayerBar />} />
    </Routes>,
    { route: '/albums' },
  );
}

describe('PlayerBar in the touch shell', () => {
  beforeEach(() => {
    resetAllStores();
    const id = useAuthStore.getState().addServer({ name: 'T', url: 'https://x.test', username: 'u', password: 'p' });
    useAuthStore.getState().setActiveServer(id);
    registerDefaultCoverInvokeHandlers();
    usePlayerStore.setState({ currentTrack: makeTrack({ title: 'Glass Harbour' }), isPlaying: false });
    // Every item switched on, as a desktop backup might bring them.
    const layout = usePlayerBarLayoutStore.getState();
    layout.setItems(layout.items.map(item => ({ ...item, visible: true })));
  });

  it('keeps the transport controls', () => {
    renderBar();
    expect(screen.getByLabelText('Play')).toBeInTheDocument();
    expect(screen.getByLabelText('Next Track')).toBeInTheDocument();
  });

  it('the extras sit in the "…" menu: no volume, no mini player window, no desktop equalizer', () => {
    renderBar();
    fireEvent.click(screen.getByLabelText('More options'));
    expect(document.querySelector('.player-overflow-menu')).not.toBeNull();
    expect(screen.queryByLabelText('Volume')).toBeNull();
    expect(screen.queryByRole('button', { name: 'Mini Player' })).toBeNull();
    expect(screen.queryByRole('button', { name: 'Equalizer' })).toBeNull();
  });

  it('shows no rating stars: they are too small for a finger, the track menus rate', () => {
    // Online, ratings switched on: everything the desktop bar needs to show its stars.
    setActiveServerReachable(true);
    setConnectionStatus('connected');
    useAuthStore.setState({ showStarRatings: true });
    renderBar();
    expect(screen.getByText('Glass Harbour')).toBeInTheDocument();
    expect(document.querySelector('.player-track-rating')).toBeNull();
    resetActiveServerConnectionSnapshot();
  });

  describe('as wide as a large iPad in landscape', () => {
    beforeEach(() => {
      vi.spyOn(HTMLElement.prototype, 'clientWidth', 'get').mockReturnValue(1366);
    });
    afterEach(() => vi.restoreAllMocks());

    it('the extras still sit in the menu, the bar keeps its room for the seekbar', () => {
      renderBar();
      expect(screen.getByLabelText('More options')).toBeInTheDocument();
      expect(screen.queryByLabelText('Volume')).toBeNull();
      expect(screen.queryByLabelText('Mute')).toBeNull();
      expect(screen.queryByLabelText('Mini Player')).toBeNull();
      expect(screen.queryByLabelText('Equalizer')).toBeNull();
    });
  });

  it('a tap on the cover opens the touch player', () => {
    const { container } = renderBar();
    fireEvent.click(container.querySelector('.player-album-art-wrap') as HTMLElement);
    expect(screen.getByText('Touch player')).toBeInTheDocument();
  });

  it('stays in its grid row: no floating bar', () => {
    useThemeStore.setState({ floatingPlayerBar: true });
    const { container } = renderBar();
    expect(container.querySelector('.player-bar')).not.toHaveClass('floating');
  });
});
