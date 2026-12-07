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

import { usePlayerStore } from '@/features/playback/store/playerStore';
import { tvRadioPlay, tvRadioStop, tvRandomMix, watchTvRadio } from './tvMixPages';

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

  it('a fixed size when one is asked for (the genre page mixes 50), the user size otherwise', async () => {
    useAuthStore.setState({ randomMixSize: 100 });
    mocks.fetch.mockResolvedValue(Array.from({ length: 80 }, (_, i) => song(`s${i}`)));
    const mix = await tvRandomMix({ genre: 'Rock', size: 50 });
    expect(mocks.fetch).toHaveBeenCalledWith(expect.anything(), expect.objectContaining({ targetSize: 50 }));
    expect(mix.size).toBe(50);
    expect(mix.songs).toHaveLength(50);
    await tvRandomMix({ genre: 'Rock', size: 'lots' });
    expect(mocks.fetch).toHaveBeenLastCalledWith(expect.anything(), expect.objectContaining({ targetSize: 100 }));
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

  it('plays only web streams, also after a playlist was resolved', async () => {
    mocks.play.mockClear();
    mocks.resolve.mockClear();
    expect(await tvRadioPlay({ streamUrl: 'file:///data/data/dev.psysonic.player/x' })).toBe(false);
    expect(await tvRadioPlay({ streamUrl: 'javascript:alert(1)' })).toBe(false);
    expect(mocks.resolve).not.toHaveBeenCalled();
    mocks.resolve.mockResolvedValueOnce('content://evil/stream');
    expect(await tvRadioPlay({ streamUrl: 'https://radio.example/list.m3u' })).toBe(false);
    expect(mocks.play).not.toHaveBeenCalled();
  });
});

describe('TV radio and the store', () => {
  it('puts the station in the store, so the radio player reconnects after a stall', async () => {
    usePlayerStore.setState({ currentRadio: null, isPlaying: false });
    mocks.resolve.mockResolvedValueOnce('https://radio.example/a');
    expect(await tvRadioPlay({ streamUrl: 'https://radio.example/a', id: 'st-1', name: 'Station' })).toBe(true);
    expect(usePlayerStore.getState().currentRadio).toMatchObject({ id: 'st-1', name: 'Station', streamUrl: 'https://radio.example/a' });
    tvRadioStop();
    expect(usePlayerStore.getState().currentRadio).toBeNull();
  });

  it('a station that does not start leaves nothing behind', async () => {
    usePlayerStore.setState({ currentRadio: null, isPlaying: false });
    mocks.resolve.mockResolvedValueOnce('https://radio.example/dead');
    mocks.play.mockRejectedValueOnce(new Error('NotAllowedError'));
    expect(await tvRadioPlay({ streamUrl: 'https://radio.example/dead' })).toBe(false);
    expect(usePlayerStore.getState().currentRadio).toBeNull();
  });

  it('reports a station that went away by itself', () => {
    const gone = vi.fn();
    const stop = watchTvRadio(gone);
    usePlayerStore.setState({ currentRadio: { id: 'st-1', name: 'Station', streamUrl: 'https://radio.example/a' } });
    expect(gone).not.toHaveBeenCalled();
    // The radio player's error or give-up path.
    usePlayerStore.setState({ currentRadio: null, isPlaying: false });
    expect(gone).toHaveBeenCalledTimes(1);
    stop();
  });
});
