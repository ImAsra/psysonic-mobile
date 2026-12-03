import { useEffect, useSyncExternalStore } from 'react';
import { useLyrics } from '@/features/lyrics/hooks/useLyrics';
import { useAuthStore } from '@/store/authStore';
import { currentTvLyricsRequest, subscribeTvLyrics, type Request } from './tvLyricsRequest';

/** Answers `requestTvLyrics` with the shared `useLyrics` (Android TV build only). */
function Probe({ request }: { request: Request }) {
  const lyrics = useLyrics(request.track);
  const off = useAuthStore(s => !s.lyricsSources.some(source => source.enabled));
  useEffect(() => {
    if (lyrics.loading) return;
    request.resolve({
      source: lyrics.source,
      synced: lyrics.syncedLines,
      words: lyrics.wordLines,
      plain: lyrics.plainLyrics,
      off,
    });
  }, [request, off, lyrics.loading, lyrics.source, lyrics.syncedLines, lyrics.wordLines, lyrics.plainLyrics]);
  return null;
}

/** Mounted once in `TvNativeApp`; renders nothing. */
export function TvLyricsHost() {
  const request = useSyncExternalStore(subscribeTvLyrics, currentTvLyricsRequest);
  // A fresh probe per request, so no state of the previous track leaks into the answer.
  return request ? <Probe key={`${request.track.serverId ?? ''}:${request.track.id}`} request={request} /> : null;
}
