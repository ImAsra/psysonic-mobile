import { useAuthStore } from '@/store/authStore';
import { autodjMaxOverlapCapSec } from '@/lib/audio/autodjOverlapCap';
import { analyzeBoundary, computeWaveformSilence, planCrossfadeTransition } from '@/lib/waveform/waveformSilence';
import { commands } from '@/generated/bindings';
import { coerceWaveformBins } from '@/lib/waveform/waveformParse';
import { analysisTrackRef } from '@/features/playback/store/analysisTrackRef';
import {
  autodjJsTriggerAtSec,
  computeAutodjJsOverlap,
  shouldJsDriveAutodjTransition,
} from '@/features/playback/utils/playback/autodjAutoAdvance';

/**
 * Android TV build only: AutoDJ's plan for one transition, from the two songs' cached
 * waveforms, with the web player's own rules (`audioEventHandlers` progress handling and
 * `crossfadePreload`). The TV queue asks once per song and carries it out itself.
 *
 * - `drive`: the TV starts the next song at `triggerAt` with `overlapSecs` and
 *   `outgoingFadeSecs`, and keeps the engine's own early crossfade off meanwhile.
 *   Otherwise the engine crossfades as usual.
 * - `startSecs`: where the next song starts, past its quiet head (both cases).
 *
 * Songs without an analysis yet (first play) get the plain crossfade: no waveform, no plan.
 */
export interface TvAutodjPlan {
  drive: boolean;
  triggerAt: number;
  overlapSecs: number;
  outgoingFadeSecs: number;
  startSecs: number;
}

interface PlanArgs {
  serverKey?: unknown;
  trackId?: unknown;
  duration?: unknown;
  nextTrackId?: unknown;
  nextDuration?: unknown;
}

/**
 * A song's waveform straight from the engine's analysis cache. Not `fetchWaveformBins`: that
 * keeps a "none yet" until the web player's analysis events clear it, and on the TV those
 * listeners never run, so a song analysed while it played would stay without a waveform.
 */
async function waveformOf(trackId: string, serverKey: string): Promise<number[] | null> {
  const ref = analysisTrackRef(trackId, serverKey);
  if (!ref.trackId || !ref.serverIndexKey) return null;
  try {
    const res = await commands.analysisGetWaveformForTrack(ref.trackId, ref.serverIndexKey);
    if (res.status === 'error') return null;
    const bins = res.data ? coerceWaveformBins(res.data.bins) : null;
    return bins && bins.length > 0 ? bins : null;
  } catch {
    return null;
  }
}

/**
 * The player's waveform bar: the song's analysed peaks in `bars` buckets, each 0..1 against the
 * loudest one, or null while the song has no analysis yet (the TV asks again a little later).
 */
export async function tvWaveform(args: { trackId?: unknown; serverKey?: unknown; bars?: unknown }): Promise<number[] | null> {
  const bins = await waveformOf(String(args.trackId ?? ''), String(args.serverKey ?? ''));
  if (!bins) return null;
  const bars = Math.max(16, Math.min(400, Math.round(Number(args.bars ?? 120)) || 120));
  const out: number[] = [];
  for (let i = 0; i < bars; i++) {
    const from = Math.floor((i * bins.length) / bars);
    const to = Math.max(from + 1, Math.floor(((i + 1) * bins.length) / bars));
    let peak = 0;
    for (let j = from; j < to && j < bins.length; j++) peak = Math.max(peak, Math.abs(bins[j]));
    out.push(peak);
  }
  const max = Math.max(...out);
  if (max <= 0) return null;
  // Loud masters peak near the top almost everywhere; spread the range between the quiet
  // floor (10th percentile) and the loudest bar so the song's shape still shows.
  const sorted = [...out].sort((a, b) => a - b);
  const floor = Math.min(sorted[Math.floor(sorted.length * 0.1)], max * 0.9);
  return out.map(v => {
    const t = Math.max(0, (v - floor) / (max - floor));
    const shaped = v < floor ? (v / Math.max(floor, 1e-6)) * 0.15 : 0.15 + 0.85 * t ** 1.6;
    return Math.round(Math.min(1, shaped) * 1000) / 1000;
  });
}

export async function tvAutodjPlan(args: PlanArgs): Promise<TvAutodjPlan> {
  const serverKey = String(args.serverKey ?? '');
  const duration = Number(args.duration ?? 0);
  const nextDuration = Number(args.nextDuration ?? 0);
  const [bins, nextBins] = await Promise.all([
    waveformOf(String(args.trackId ?? ''), serverKey),
    waveformOf(String(args.nextTrackId ?? ''), serverKey),
  ]);
  const auth = useAuthStore.getState();
  const maxCapSec = autodjMaxOverlapCapSec(auth);
  const trailSilenceSec = computeWaveformSilence(bins, duration).trailSilenceSec;
  const plan = bins || nextBins
    ? planCrossfadeTransition(bins, duration, nextBins, nextDuration, { maxOverlapSec: maxCapSec })
    : null;

  let contentOverlap: number;
  let aRidesOwnFade: boolean;
  if (plan && plan.overlapSec > 0) {
    contentOverlap = plan.overlapSec;
    aRidesOwnFade = plan.outgoingFadeSec <= 0.001;
  } else {
    const shape = analyzeBoundary(bins, duration);
    contentOverlap = shape.outroFadeSec;
    aRidesOwnFade = shape.outroFadeSec >= 1.0;
  }
  const startSecs = plan?.bStartSec ?? 0;
  // Without either waveform there is nothing to plan from: the engine's crossfade.
  if (!bins && !nextBins) {
    return { drive: false, triggerAt: 0, overlapSecs: 0, outgoingFadeSecs: 0, startSecs: 0 };
  }
  if (!shouldJsDriveAutodjTransition(trailSilenceSec, contentOverlap, auth.crossfadeSecs, aRidesOwnFade)) {
    return { drive: false, triggerAt: 0, overlapSecs: 0, outgoingFadeSecs: 0, startSecs };
  }
  const { overlapSec, outgoingFadeSec } = computeAutodjJsOverlap(contentOverlap, aRidesOwnFade, maxCapSec);
  return {
    drive: true,
    triggerAt: autodjJsTriggerAtSec(duration, trailSilenceSec, overlapSec),
    overlapSecs: overlapSec,
    outgoingFadeSecs: outgoingFadeSec,
    startSecs,
  };
}
