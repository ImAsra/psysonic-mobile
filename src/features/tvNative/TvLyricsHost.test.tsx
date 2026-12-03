import { act, render } from '@testing-library/react';
import { describe, expect, it, vi } from 'vitest';
import { useAuthStore } from '@/store/authStore';
import type { Track } from '@/lib/media/trackTypes';

const mocks = vi.hoisted(() => ({
  results: new Map<string, { loading: boolean; syncedLines: unknown; wordLines: unknown; plainLyrics: string | null; source: string | null }>(),
}));

vi.mock('@/features/lyrics/hooks/useLyrics', () => ({
  useLyrics: (track: Track | null) =>
    mocks.results.get(track?.id ?? '') ?? { loading: true, syncedLines: null, wordLines: null, plainLyrics: null, source: null },
}));

import { TvLyricsHost } from './TvLyricsHost';
import { requestTvLyrics } from './tvLyricsRequest';

const track = (id: string): Track => ({ id, title: 'Song', artist: 'Band', album: 'Album', albumId: 'release-1', duration: 200 });

describe('TvLyricsHost', () => {
  useAuthStore.setState({ lyricsSources: [{ id: 'server', enabled: true }] });

  it('answers with the shared loader result once it has loaded', async () => {
    mocks.results.set('song-1', {
      loading: false,
      syncedLines: [{ time: 1.5, text: 'Line one' }],
      wordLines: null,
      plainLyrics: null,
      source: 'server',
    });
    render(<TvLyricsHost />);
    let answer: unknown;
    await act(async () => {
      answer = await requestTvLyrics(track('song-1'));
    });
    expect(answer).toEqual({ source: 'server', synced: [{ time: 1.5, text: 'Line one' }], words: null, plain: null, off: false });
  });

  it('answers an older open request with no lyrics when a newer one comes', async () => {
    render(<TvLyricsHost />);
    const older = requestTvLyrics(track('song-slow'));
    mocks.results.set('song-2', { loading: false, syncedLines: null, wordLines: null, plainLyrics: 'Plain text', source: 'lrclib' });
    let newer: unknown;
    await act(async () => {
      newer = await requestTvLyrics(track('song-2'));
    });
    await expect(older).resolves.toEqual({ source: null, synced: null, words: null, plain: null });
    expect(newer).toEqual({ source: 'lrclib', synced: null, words: null, plain: 'Plain text', off: false });
  });
});
