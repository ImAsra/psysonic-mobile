import { fetchSimilarTracksRouted } from '@/lib/api/subsonicArtists';
import { filterSongsToActiveLibrary, getRandomSongs } from '@/lib/api/subsonicLibrary';
import type { SubsonicSong } from '@/lib/api/subsonicTypes';
import { runWithLuckyMixLibraryScope } from '@/lib/library/luckyMixScopeOverride';
import { deriveEffectiveLibraryBrowseServerIds } from '@/lib/library/libraryBrowseScope';
import { useAuthStore } from '@/store/authStore';
import { switchActiveServer } from '@/utils/server/switchActiveServer';
import { tvBrowsedServerIds } from './tvSource';
import { isLuckyMixAvailable } from '@/features/randomMix/hooks/useLuckyMixAvailable';
import {
  filterSongsForLuckyMixRatings,
  filterTopArtistsForMixRatings,
  getMixMinRatingsConfigFromAuth,
} from '@/features/playback/utils/mixRatingFilter';
import {
  MIX_TARGET_SIZE,
  SEED_TARGET_SIZE,
  deriveTopArtistsFromFrequentAlbums,
  fetchFrequentAlbumsPool,
  pickGoodRatedSongs,
  pickSongsForAlbum,
  pickSongsForArtist,
  sampleRandom,
  uniqueAppend,
  uniqueBySongId,
} from '@/features/randomMix/utils/luckyMixHelpers';
import {
  luckyMixLibraryCandidates,
  pickLuckyMixTarget,
} from '@/features/randomMix/utils/luckyMixLibraryPick';

/**
 * Android TV build only: Lucky Mix for the native queue, the same recipe as desktop's
 * `buildAndPlayLuckyMix` (top artists and albums, well rated songs, then AudioMuse's similar
 * songs, filled up with random ones), without the web player. In two steps, so music starts
 * at once: `start` answers the first song, `fill` the rest of the 50.
 */

type Args = Record<string, unknown>;

interface Run {
  id: number;
  serverId: string;
  libraryId: string;
  first: SubsonicSong;
  seeds: SubsonicSong[];
}

let lastRunId = 0;
let run: Run | null = null;

function serverOf(args: Args): string {
  return typeof args.serverId === 'string' && args.serverId
    ? args.serverId
    : useAuthStore.getState().activeServerId ?? '';
}

/** The servers a mix may come from: every browsed one (as desktop), else this one. */
function mixServerIds(args: Args): string[] {
  const browsed = tvBrowsedServerIds();
  return browsed.length > 1 ? browsed : [serverOf(args)];
}

/** Whether a browsed server can build a Lucky Mix (AudioMuse on, menu entry not hidden). */
export function tvLuckyMixAvailable(args: Args): boolean {
  const auth = useAuthStore.getState();
  const serverId = serverOf(args);
  const ids = mixServerIds(args);
  return isLuckyMixAvailable({
    activeServerId: serverId,
    libraryBrowseServerIds: deriveEffectiveLibraryBrowseServerIds(auth).filter(id => ids.includes(id)),
    audiomuseByServer: auth.audiomuseNavidromeByServer,
    showLuckyMixMenu: auth.showLuckyMixMenu,
  });
}

/** The seeds (top artists, top albums, well rated, random fill) and the song that starts. */
export type TvLuckyStart = { runId: number; first: SubsonicSong } | { failed: string };

export async function tvLuckyMixStart(args: Args): Promise<TvLuckyStart> {
  if (!tvLuckyMixAvailable(args)) return { failed: 'unavailable' };
  const auth = useAuthStore.getState();
  const serverId = serverOf(args);
  const candidates = luckyMixLibraryCandidates({
    servers: auth.servers,
    libraryBrowseServerIds: mixServerIds(args),
    musicFoldersByServer: auth.musicFoldersByServer,
    libraryBrowseSelectionByServer: auth.libraryBrowseSelectionByServer,
    audiomuseByServer: auth.audiomuseNavidromeByServer,
  });
  // The TV never loads the server's music folders (desktop does at start, measured on the
  // projector 04.12.2026: no candidates): then the mix uses the whole library ('' = no scope).
  const target = candidates.length > 0 ? await pickLuckyMixTarget(candidates) : { serverId, libraryId: '' };
  // The pick on another server: it becomes the active one first (desktop does the same).
  if (target.serverId !== useAuthStore.getState().activeServerId) {
    const server = auth.servers.find(s => s.id === target.serverId);
    if (!server || !(await switchActiveServer(server))) return { failed: 'server-switch' };
  }
  const ratings = getMixMinRatingsConfigFromAuth();

  const seeds = await runWithLuckyMixLibraryScope(target.libraryId, async () => {
    let picked: SubsonicSong[] = [];
    const albums = (await fetchFrequentAlbumsPool()).filter(a => (a.playCount ?? 0) > 0);
    const artists = await filterTopArtistsForMixRatings(deriveTopArtistsFromFrequentAlbums(albums), ratings);
    for (const artist of sampleRandom(artists, 2)) {
      picked = uniqueAppend(picked, await pickSongsForArtist(artist, 3, ratings));
    }
    for (const album of sampleRandom(albums, 2)) {
      picked = uniqueAppend(picked, await pickSongsForAlbum(album.id, 3, ratings));
    }
    picked = uniqueAppend(picked, await pickGoodRatedSongs(new Set(picked.map(s => s.id)), 3, ratings));
    let out = await filterSongsForLuckyMixRatings(picked, ratings);
    for (let i = 0; i < 10 && out.length < SEED_TARGET_SIZE; i++) {
      const random = await filterSongsToActiveLibrary(await getRandomSongs(80));
      out = uniqueAppend(out, await filterSongsForLuckyMixRatings(random, ratings));
    }
    return out.slice(0, SEED_TARGET_SIZE);
  });
  const first = seeds[0];
  if (!first) return { failed: 'no-seeds' };
  lastRunId += 1;
  run = { id: lastRunId, serverId: target.serverId, libraryId: target.libraryId, first, seeds };
  return { runId: lastRunId, first: { ...first, serverId: target.serverId } };
}

/** The rest of the mix after the first song: similar songs of the seeds, half the seeds, random fill. */
export async function tvLuckyMixFill(args: Args): Promise<SubsonicSong[]> {
  const current = run;
  if (!current || current.id !== Number(args.runId)) return [];
  const ratings = getMixMinRatingsConfigFromAuth();
  return runWithLuckyMixLibraryScope(current.libraryId, async () => {
    const queue: SubsonicSong[] = [];
    const known = new Set<string>([current.first.id]);
    const add = async (songs: SubsonicSong[]) => {
      const fresh = uniqueBySongId(songs).filter(s => !known.has(s.id));
      const allowed = await filterSongsForLuckyMixRatings(fresh, ratings);
      const room = MIX_TARGET_SIZE - 1 - queue.length;
      for (const song of sampleRandom(allowed, Math.min(room, allowed.length))) {
        known.add(song.id);
        queue.push(song);
      }
    };
    for (const seed of current.seeds) {
      if (run?.id !== current.id || queue.length >= MIX_TARGET_SIZE - 1) break;
      const similar = await fetchSimilarTracksRouted(seed.id, 60).catch(() => [] as SubsonicSong[]);
      await add(await filterSongsToActiveLibrary(similar));
    }
    await add(current.seeds.filter(() => Math.random() < 0.5));
    for (let i = 0; i < 10 && queue.length < MIX_TARGET_SIZE - 1 && run?.id === current.id; i++) {
      await add(await filterSongsToActiveLibrary(await getRandomSongs(120)));
    }
    return queue.map(song => ({ ...song, serverId: current.serverId }));
  });
}
