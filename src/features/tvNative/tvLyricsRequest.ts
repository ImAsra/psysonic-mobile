import type { Track } from '@/lib/media/trackTypes';
import type { LrcLine, WordLyricsLine } from '@/features/lyrics/types';

/**
 * Android TV build only: the native Now Playing screen asks for the lyrics of a track and
 * gets them from the very same `useLyrics` the phone and the desktop use (source order,
 * caches, word timing), so the TV never has a lyrics path of its own.
 */

export interface TvLyrics {
  source: string | null;
  /** Timed lines, `time` in seconds. */
  synced: LrcLine[] | null;
  /** Word timing for karaoke, where the source has it. */
  words: WordLyricsLine[] | null;
  plain: string | null;
  /** Every lyrics source is switched off (fresh installs, issue #810): nothing was asked. */
  off?: boolean;
}

export interface Request {
  track: Track;
  resolve: (lyrics: TvLyrics) => void;
}

const NONE: TvLyrics = { source: null, synced: null, words: null, plain: null };
let current: Request | null = null;

export function currentTvLyricsRequest() {
  return current;
}
const listeners = new Set<() => void>();

export function subscribeTvLyrics(listener: () => void) {
  listeners.add(listener);
  return () => listeners.delete(listener);
}

/** Lyrics for [track]; a newer request answers an older one that is still open with none. */
export function requestTvLyrics(track: Track): Promise<TvLyrics> {
  current?.resolve(NONE);
  return new Promise(resolve => {
    let done = false;
    current = {
      track,
      resolve: lyrics => {
        if (done) return;
        done = true;
        resolve(lyrics);
      },
    };
    listeners.forEach(listener => listener());
  });
}

