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

/** Peak and mean curves of the fine waveform, `WAVE_BINS` values each. */
const WAVE_BINS = 500;
/** Inner (mean) layer relative to its spread value, so it sits inside the peak. */
const FINE_INNER_SCALE = 0.8;
const FINE_MIN_OUTER = 0.08;

/**
 * Spread 0..1 values between the quiet floor (10th percentile, at most 90 % of the maximum)
 * and the maximum, so loud masters still show their shape: below the floor 0..0.15, above it
 * `0.15 + 0.85 * t^1.6`.
 */
function spread(values: number[]): number[] {
  const max = values.reduce((m, v) => Math.max(m, v), 0);
  if (values.length === 0 || max <= 0) return values.map(() => 0);
  const sorted = [...values].sort((a, b) => a - b);
  const floor = Math.min(sorted[Math.floor(values.length * 0.1)], max * 0.9);
  const range = max - floor;
  return values.map(v => {
    const shaped = v < floor
      ? (v / Math.max(floor, 1e-6)) * 0.15
      : 0.15 + 0.85 * (range > 0 ? (v - floor) / range : 1) ** 1.6;
    return Math.max(0, Math.min(1, shaped));
  });
}

function resample(src: number[], from: number, len: number): number[] {
  return Array.from({ length: WAVE_BINS }, (_, i) =>
    Math.max(0, Math.min(1, src[from + Math.min(len - 1, Math.floor((i / WAVE_BINS) * len))] / 255)));
}

/**
 * The player's waveform: desktop's fine waveform (Frank, 04.12.2026: "goes unchanged onto the
 * TV"). 1000 values: 500 for the peak curve (outer, light layer), then 500 for the mean curve
 * (inner, solid layer), both spread. v4 analysis carries both; a legacy single curve serves
 * for both layers. Null while the song has no analysis yet (the TV asks again a little later).
 */
export async function tvWaveform(args: { trackId?: unknown; serverKey?: unknown }): Promise<number[] | null> {
  const src = await waveformOf(String(args.trackId ?? ''), String(args.serverKey ?? ''));
  if (!src) return null;
  const dual = src.length === WAVE_BINS * 2;
  const peak = resample(src, 0, dual ? WAVE_BINS : Math.max(1, src.length));
  const mean = dual ? resample(src, WAVE_BINS, WAVE_BINS) : peak;
  if (peak.every(v => v <= 0)) return null;
  const outer = spread(peak).map(v => Math.max(FINE_MIN_OUTER, v));
  const inner = spread(mean).map((v, i) => Math.min(outer[i], v * FINE_INNER_SCALE));
  return [...outer, ...inner].map(v => Math.round(v * 1000) / 1000);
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
