import { beforeEach, describe, expect, it, vi } from 'vitest';
import type { SubsonicSong } from '@/lib/api/subsonicTypes';

const song = (id: string) => ({ id, title: id, artist: 'Band', album: 'Album', albumId: 'a', duration: 100 }) as SubsonicSong;

const mocks = vi.hoisted(() => ({
  available: vi.fn(() => true),
  similar: vi.fn(),
  random: vi.fn(),
  candidates: vi.fn(() => [{ serverId: 'srv', libraryId: 'lib' }]),
  switchServer: vi.fn(async () => true),
}));

vi.mock('@/utils/server/switchActiveServer', () => ({ switchActiveServer: mocks.switchServer }));

vi.mock('@/features/randomMix/hooks/useLuckyMixAvailable', () => ({ isLuckyMixAvailable: mocks.available }));
vi.mock('@/lib/api/subsonicArtists', async importOriginal => ({
  ...(await importOriginal<typeof import('@/lib/api/subsonicArtists')>()),
  fetchSimilarTracksRouted: mocks.similar,
}));
vi.mock('@/lib/api/subsonicLibrary', async importOriginal => ({
  ...(await importOriginal<typeof import('@/lib/api/subsonicLibrary')>()),
  filterSongsToActiveLibrary: async (songs: SubsonicSong[]) => songs,
  getRandomSongs: mocks.random,
}));
vi.mock('@/lib/library/libraryBrowseScope', async importOriginal => ({
  ...(await importOriginal<typeof import('@/lib/library/libraryBrowseScope')>()),
  deriveEffectiveLibraryBrowseServerIds: () => ['srv'],
}));
vi.mock('@/features/playback/utils/mixRatingFilter', () => ({
  filterSongsForLuckyMixRatings: async (songs: SubsonicSong[]) => songs,
  filterTopArtistsForMixRatings: async <T,>(artists: T[]) => artists,
  getMixMinRatingsConfigFromAuth: () => ({ enabled: false }),
}));
vi.mock('@/features/randomMix/utils/luckyMixLibraryPick', () => ({
  luckyMixLibraryCandidates: mocks.candidates,
  pickLuckyMixTarget: async (c: unknown[]) => c[0],
}));
vi.mock('@/features/randomMix/utils/luckyMixHelpers', async importOriginal => ({
  ...(await importOriginal<typeof import('@/features/randomMix/utils/luckyMixHelpers')>()),
  fetchFrequentAlbumsPool: async () => [],
  pickSongsForArtist: async () => [],
  pickSongsForAlbum: async () => [],
  pickGoodRatedSongs: async () => [song('rated-1'), song('rated-2')],
}));

import { useAuthStore } from '@/store/authStore';
import { tvLuckyMixFill, tvLuckyMixStart } from './tvLuckyMix';

describe('tvLuckyMix', () => {
  beforeEach(() => {
    mocks.available.mockReturnValue(true);
    mocks.switchServer.mockClear();
    useAuthStore.setState({
      servers: [
        { id: 'srv', name: 'srv', url: 'https://srv.example', username: 'u', password: 'p' },
        { id: 'two', name: 'two', url: 'https://two.example', username: 'u', password: 'p' },
      ] as never,
      activeServerId: 'srv',
      libraryBrowseServerIds: [],
    });
    mocks.similar.mockReset();
    mocks.random.mockReset();
    mocks.random.mockImplementation(async (n: number) => Array.from({ length: n }, (_, i) => song(`r-${Math.random()}-${i}`)));
  });

  it('nothing without AudioMuse', async () => {
    mocks.available.mockReturnValue(false);
    expect(await tvLuckyMixStart({ serverId: 'srv' })).toEqual({ failed: 'unavailable' });
  });

  it('starts with one song, fills up to 50 in all without repeating it', async () => {
    mocks.similar.mockImplementation(async (id: string) => [song(`${id}-sim-1`), song(`${id}-sim-2`)]);
    const started = await tvLuckyMixStart({ serverId: 'srv' });
    if ('failed' in started) throw new Error(started.failed);
    const rest = await tvLuckyMixFill({ runId: started.runId });
    expect(rest.length).toBe(49);
    const ids = rest.map(s => s.id);
    expect(new Set(ids).size).toBe(ids.length);
    expect(ids).not.toContain(started.first.id);
    expect(ids.some(id => id.includes('-sim-'))).toBe(true);
  });

  it('no music folders known (the TV never loads them): the whole library', async () => {
    mocks.candidates.mockReturnValueOnce([]);
    mocks.similar.mockResolvedValue([]);
    const started = await tvLuckyMixStart({ serverId: 'srv' });
    expect('failed' in started).toBe(false);
  });

  it('a pick on another server switches to it first and marks the songs with it', async () => {
    mocks.candidates.mockReturnValueOnce([{ serverId: 'two', libraryId: 'x' }]);
    mocks.similar.mockResolvedValue([]);
    const started = await tvLuckyMixStart({ serverId: 'srv' });
    if ('failed' in started) throw new Error(started.failed);
    expect(mocks.switchServer).toHaveBeenCalledWith(expect.objectContaining({ id: 'two' }));
    expect(started.first.serverId).toBe('two');
  });

  it('a newer mix makes the older fill answer nothing', async () => {
    mocks.similar.mockResolvedValue([]);
    const older = await tvLuckyMixStart({ serverId: 'srv' });
    if ('failed' in older) throw new Error(older.failed);
    await tvLuckyMixStart({ serverId: 'srv' });
    expect(await tvLuckyMixFill({ runId: older.runId })).toEqual([]);
  });
});
