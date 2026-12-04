import { beforeEach, describe, expect, it, vi } from 'vitest';
import type { SubsonicSong } from '@/lib/api/subsonicTypes';
import { useAuthStore } from '@/store/authStore';

const mocks = vi.hoisted(() => ({ fetch: vi.fn(), resolve: vi.fn(), play: vi.fn(), stop: vi.fn() }));
vi.mock('@/generated/bindings', () => ({ commands: { resolveStreamUrl: mocks.resolve } }));
vi.mock('@/features/playback/store/radioPlayer', () => ({ playRadioStream: mocks.play, stopRadio: mocks.stop }));
vi.mock('@/features/playback/utils/mixRatingFilter', async importOriginal => ({
  ...(await importOriginal<typeof import('@/features/playback/utils/mixRatingFilter')>()),
  fetchRandomMixSongsUntilFull: mocks.fetch,
}));

import { tvRadioPlay, tvRandomMix } from './tvMixPages';

const song = (id: string, genre = 'Rock') => ({ id, title: id, artist: 'Band', album: 'Album', genre, duration: 100 }) as SubsonicSong;

describe('tvRandomMix', () => {
  beforeEach(() => {
    mocks.fetch.mockReset();
    useAuthStore.setState({ randomMixSize: 50, excludeAudiobooks: true, customGenreBlacklist: ['Schlager'] });
  });

  it('asks for the user size and genre, drops audiobooks and blacklisted genres', async () => {
    mocks.fetch.mockResolvedValue([song('a'), song('b', 'Audiobook'), song('c', 'Schlager'), song('d')]);
    const mix = await tvRandomMix({ genre: 'Rock' });
    expect(mocks.fetch).toHaveBeenCalledWith(expect.anything(), expect.objectContaining({ genre: 'Rock', targetSize: 50 }));
    expect(mix.songs.map(s => s.id)).toEqual(['a', 'd']);
    expect(mix.size).toBe(50);
  });

  it('all genres when none is given', async () => {
    mocks.fetch.mockResolvedValue([]);
    await tvRandomMix({});
    expect(mocks.fetch).toHaveBeenCalledWith(expect.anything(), expect.objectContaining({ genre: undefined }));
  });
});

describe('tvRadioPlay', () => {
  it('resolves a playlist link before playing, the original link when that fails', async () => {
    mocks.resolve.mockResolvedValueOnce('https://stream.example/live');
    await tvRadioPlay({ streamUrl: 'https://radio.example/list.pls' });
    expect(mocks.play).toHaveBeenLastCalledWith('https://stream.example/live', 1);
    mocks.resolve.mockRejectedValueOnce(new Error('offline'));
    await tvRadioPlay({ streamUrl: 'https://radio.example/direct' });
    expect(mocks.play).toHaveBeenLastCalledWith('https://radio.example/direct', 1);
  });
});
