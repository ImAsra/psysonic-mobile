import { expect, it, vi } from 'vitest';
import { reportPlayback, reportNowPlaying } from '@/lib/api/subsonicScrobble';
import { isFeatureActiveForServer } from '@/lib/serverCapabilities/storeView';
import { useAuthStore } from '@/store/authStore';
import { createCastPresence } from './castPresence';

vi.mock('@/lib/api/subsonicScrobble', () => ({ reportPlayback: vi.fn(), reportNowPlaying: vi.fn() }));
vi.mock('@/lib/serverCapabilities/storeView', () => ({ isFeatureActiveForServer: vi.fn() }));
vi.mock('@/features/privateMode', () => ({ isPrivateModeActive: () => false }));

it('reports confirmed receiver transitions and seeks without changing play counts', async () => {
  useAuthStore.setState({ nowPlayingEnabled: true });
  vi.mocked(isFeatureActiveForServer).mockReturnValue(true);
  const presence = createCastPresence();
  presence.update('server', 'one', false, 0);
  presence.update('server', 'one', true, 8);
  presence.update('server', 'one', true, 8);
  presence.update('server', 'one', true, 45);
  presence.update('server', 'one', false, 46);
  presence.update('server', 'two', true, 0);
  presence.stop();
  await vi.waitFor(() => expect(reportPlayback).toHaveBeenCalledTimes(7));
  expect(vi.mocked(reportPlayback).mock.calls.map(([server, p]) =>
    [server, p.mediaId, p.state, p.positionMs, p.ignoreScrobble])).toEqual([
    ['server', 'one', 'starting', 8000, true], ['server', 'one', 'playing', 8000, true],
    ['server', 'one', 'playing', 45000, true], ['server', 'one', 'paused', 46000, true],
    ['server', 'two', 'starting', 0, true], ['server', 'two', 'playing', 0, true],
    ['server', 'two', 'stopped', 0, true],
  ]);
});

it('uses legacy presence once per track and respects the Now Playing setting', async () => {
  useAuthStore.setState({ nowPlayingEnabled: false });
  vi.mocked(isFeatureActiveForServer).mockReturnValue(false);
  const presence = createCastPresence();
  presence.update('server', 'hidden', true, 0);
  useAuthStore.setState({ nowPlayingEnabled: true });
  presence.update('server', 'visible', true, 0);
  presence.update('server', 'visible', true, 1);
  await vi.waitFor(() => expect(reportNowPlaying).toHaveBeenCalledWith('visible', 'server'));
  expect(reportNowPlaying).toHaveBeenCalledTimes(1);
});
