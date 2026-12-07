import { commands } from '@/generated/bindings';
import type { SubsonicSong } from '@/lib/api/subsonicTypes';
import { useAuthStore } from '@/store/authStore';
import {
  fetchRandomMixSongsUntilFull,
  getMixMinRatingsConfigFromAuth,
  playRadioStream,
  stopRadio,
  usePlayerStore,
} from '@/features/playback';
import { filterRandomMixSongs } from '@/features/randomMix';

/**
 * Android TV build only: the random mix and internet radio for the native screens.
 * The mix is desktop's (`RandomMix.tsx`): size, rating window, audiobook and genre blacklist
 * from the same settings. Radio plays through the web side's radio player, as on desktop and
 * phone (the engine is stopped by the TV player first).
 */

type Args = Record<string, unknown>;

/** A random mix of the user's size (or the size asked for), all genres or one. */
export async function tvRandomMix(args: Args): Promise<{ size: number; songs: SubsonicSong[] }> {
  const auth = useAuthStore.getState();
  // The genre page asks for a fixed 50 (07.12.2026); the random mix page takes the user's size.
  const asked = typeof args.size === 'number' && Number.isInteger(args.size) && args.size > 0 ? args.size : null;
  const size = asked ?? auth.randomMixSize;
  const genre = typeof args.genre === 'string' && args.genre ? args.genre : undefined;
  const mixRatingCfg = getMixMinRatingsConfigFromAuth();
  const raw = await fetchRandomMixSongsUntilFull(mixRatingCfg, { genre, targetSize: size, timeout: 45000 });
  const songs = filterRandomMixSongs(raw, {
    excludeAudiobooks: auth.excludeAudiobooks,
    customGenreBlacklist: auth.customGenreBlacklist,
    mixRatingCfg,
  });
  return { size, songs: songs.slice(0, size) };
}

/** A station's address from the server: only http(s), never a local file or another scheme. */
function isWebStream(url: string): boolean {
  try {
    const { protocol, host } = new URL(url);
    return (protocol === 'http:' || protocol === 'https:') && host !== '';
  } catch {
    return false;
  }
}

/** Plays a station: playlist links (PLS/M3U) resolved first, as desktop's `playRadio` does. */
export async function tvRadioPlay(args: Args): Promise<boolean> {
  const url = typeof args.streamUrl === 'string' ? args.streamUrl : '';
  if (!isWebStream(url)) return false;
  const resolved = await commands.resolveStreamUrl(url).catch(() => url);
  // A playlist can point anywhere: its entry is checked as well.
  if (resolved && !isWebStream(resolved)) return false;
  // The radio player's reconnect after a stall and its error and end paths follow the
  // store's station; nothing else on the TV's web side listens to the store.
  usePlayerStore.setState({
    currentRadio: {
      id: typeof args.id === 'string' ? args.id : url,
      name: typeof args.name === 'string' ? args.name : '',
      streamUrl: url,
    },
    isPlaying: true,
  });
  try {
    await playRadioStream(resolved || url, 1);
  } catch {
    usePlayerStore.setState({ currentRadio: null, isPlaying: false });
    return false;
  }
  return true;
}

export function tvRadioStop(): boolean {
  usePlayerStore.setState({ currentRadio: null, isPlaying: false });
  stopRadio();
  return true;
}

/**
 * Tells the native screens when the station went away by itself: the stream ended, broke
 * or stayed dead after the radio player's reconnects. A stop from the screens clears their
 * own state first, so the report then changes nothing there.
 */
export function watchTvRadio(onGone: () => void): () => void {
  return usePlayerStore.subscribe((state, prev) => {
    if (prev.currentRadio && !state.currentRadio) onGone();
  });
}
