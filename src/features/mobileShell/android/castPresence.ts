import { reportNowPlaying, reportPlayback } from '@/lib/api/subsonicScrobble';
import { FEATURE_PLAYBACK_REPORT } from '@/lib/serverCapabilities/catalog';
import { isFeatureActiveForServer } from '@/lib/serverCapabilities/storeView';
import { isPrivateModeActive } from '@/features/privateMode';
import { useAuthStore } from '@/store/authStore';

type Sample = { server: string; track: string; playing: boolean; position: number; time: number };

export function createCastPresence() {
  let last: Sample | undefined;
  let pending = Promise.resolve();
  function report(sample: Sample, state: 'starting' | 'playing' | 'paused' | 'stopped') {
    pending = pending.then(async () => {
      if (state !== 'stopped' && (!useAuthStore.getState().nowPlayingEnabled || isPrivateModeActive())) return;
      if (isFeatureActiveForServer(sample.server, FEATURE_PLAYBACK_REPORT)) {
        await reportPlayback(sample.server, { mediaId: sample.track, positionMs: Math.round(sample.position * 1000),
          state, playbackRate: 1, ignoreScrobble: true });
      } else if (state === 'starting') {
        await reportNowPlaying(sample.track, sample.server);
      }
    }).catch(() => {});
  }
  function stop() {
    if (last) report(last, 'stopped');
    last = undefined;
  }
  function update(server: string | undefined, track: string, playing: boolean, position: number) {
    if (!server || !useAuthStore.getState().nowPlayingEnabled || isPrivateModeActive()) return stop();
    const time = Date.now();
    const sample = { server, track, playing, position, time };
    if (last && last.server !== server) stop();
    if (!last || last.track !== track) {
      if (!playing) return;
      report(sample, 'starting');
    } else {
      const elapsed = (time - last.time) / 1000;
      const expected = last.position + (last.playing ? elapsed : 0);
      if (last.playing === playing && Math.abs(position - expected) < 2 && elapsed < 30) return;
    }
    last = sample;
    report(sample, playing ? 'playing' : 'paused');
  }
  return { update, stop };
}
