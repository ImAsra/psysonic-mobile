import { commands } from '@/generated/bindings';
import type { SubsonicSong } from '@/lib/api/subsonicTypes';
import { useAuthStore } from '@/store/authStore';
import {
  fetchRandomMixSongsUntilFull,
  getMixMinRatingsConfigFromAuth,
} from '@/features/playback/utils/mixRatingFilter';
import { filterRandomMixSongs } from '@/features/randomMix/utils/randomMixHelpers';
import { playRadioStream, stopRadio } from '@/features/playback/store/radioPlayer';

/**
 * Android TV build only: the random mix and internet radio for the native screens.
 * The mix is desktop's (`RandomMix.tsx`): size, rating window, audiobook and genre blacklist
 * from the same settings. Radio plays through the web side's radio player, as on desktop and
 * phone (the engine is stopped by the TV player first).
 */

type Args = Record<string, unknown>;

/** A random mix of the user's size, all genres or one. */
export async function tvRandomMix(args: Args): Promise<{ size: number; songs: SubsonicSong[] }> {
  const auth = useAuthStore.getState();
  const size = auth.randomMixSize;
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

/** Plays a station: playlist links (PLS/M3U) resolved first, as desktop's `playRadio` does. */
export async function tvRadioPlay(args: Args): Promise<boolean> {
  const url = typeof args.streamUrl === 'string' ? args.streamUrl : '';
  if (!url) return false;
  const resolved = await commands.resolveStreamUrl(url).catch(() => url);
  await playRadioStream(resolved || url, 1);
  return true;
}

export function tvRadioStop(): boolean {
  stopRadio();
  return true;
}
