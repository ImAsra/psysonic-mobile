import { listen } from '@tauri-apps/api/event';
import { commands } from '@/generated/bindings';
import { audioSetCrossfade, audioSetGapless, audioSetNormalization, audioUpdateReplayGain } from '@/lib/api/audio';
import { effectiveLoudnessPreAnalysisAttenuationDb } from '@/lib/audio/loudnessPreAnalysisSlider';
import { useAuthStore } from '@/store/authStore';
import { LOUDNESS_LUFS_PRESETS } from '@/store/authStoreDefaults';
import type { LoudnessLufsPreset } from '@/store/authStoreTypes';
import { BUILTIN_PRESETS, useEqStore } from '@/store/eqStore';
import { chooseNormalizationEngine } from '@/store/normalizationEngineChoice';
import { getTransitionMode, setTransitionMode } from '@/features/playback/utils/playback/playbackTransition';

/**
 * Android TV build only: the playback settings the TV screens show (transitions, volume
 * levelling, equalizer) and their way into the Rust engine. The TV keeps no web player,
 * so the player's own engine sync never runs there; this is the part of it the TV needs.
 *
 * Transitions are one choice on the TV (off, gapless, crossfade or AutoDJ; AutoDJ's plan
 * comes from `tvAutodj`). Levelling is off, ReplayGain (track, album, auto) or measured
 * loudness. With loudness the engine reads each song's measured gain itself when the song
 * starts; a song not measured yet plays at the cautious pre-analysis level until the
 * engine's analysis of it is done, then the gain is applied again.
 */

export type TvTransition = 'off' | 'gapless' | 'crossfade' | 'autodj';
export type TvLevelling = 'off' | 'track' | 'album' | 'auto' | 'loudness';

const CROSSFADE_MIN = 1;
const CROSSFADE_MAX = 12;

/** Loudest first, as the phone lists the targets. */
const LOUDNESS_TARGETS = [...LOUDNESS_LUFS_PRESETS].sort((a, b) => b - a);

/** The phone's one transition mode (`playbackTransition`), with "none" called "off". */
export function tvTransition(): TvTransition {
  const mode = getTransitionMode(useAuthStore.getState());
  return mode === 'none' ? 'off' : mode;
}

export function tvLevelling(): TvLevelling {
  const { normalizationEngine, replayGainEnabled, replayGainMode } = useAuthStore.getState();
  if (normalizationEngine === 'loudness') return 'loudness';
  return normalizationEngine === 'replaygain' && replayGainEnabled ? replayGainMode : 'off';
}

export function tvAudioSettings() {
  const auth = useAuthStore.getState();
  const eq = useEqStore.getState();
  return {
    transition: tvTransition(),
    crossfadeSecs: auth.crossfadeSecs,
    levelling: tvLevelling(),
    loudnessTargetLufs: auth.loudnessTargetLufs,
    loudnessTargets: LOUDNESS_TARGETS,
    replayGainPreGainDb: auth.replayGainPreGainDb,
    replayGainFallbackDb: auth.replayGainFallbackDb,
    eqEnabled: eq.enabled,
    eqPreset: eq.activePreset,
    eqPresets: [...BUILTIN_PRESETS, ...eq.customPresets].map(preset => preset.name),
  };
}

export function setTvTransition(args: { mode?: unknown; secs?: unknown }) {
  const auth = useAuthStore.getState();
  const mode = String(args.mode ?? tvTransition());
  if (mode === 'off') setTransitionMode('none');
  else if (mode === 'gapless' || mode === 'crossfade' || mode === 'autodj') setTransitionMode(mode);
  const secs = Number(args.secs);
  if (Number.isFinite(secs)) {
    auth.setCrossfadeSecs(Math.min(CROSSFADE_MAX, Math.max(CROSSFADE_MIN, Math.round(secs))));
  }
}

function isLoudnessTarget(value: number): value is LoudnessLufsPreset {
  return (LOUDNESS_LUFS_PRESETS as number[]).includes(value);
}

/** [mode]: off, a ReplayGain mode or "loudness"; [targetLufs]: one of the loudness targets. */
export function setTvLevelling(args: { mode?: unknown; targetLufs?: unknown }) {
  const auth = useAuthStore.getState();
  const mode = String(args.mode ?? '');
  if (mode === 'off') {
    chooseNormalizationEngine('off');
  } else if (mode === 'track' || mode === 'album' || mode === 'auto') {
    auth.setReplayGainMode(mode);
    chooseNormalizationEngine('replaygain');
  } else if (mode === 'loudness') {
    chooseNormalizationEngine('loudness');
  }
  const target = Number(args.targetLufs);
  if (isLoudnessTarget(target) && target !== useAuthStore.getState().loudnessTargetLufs) {
    useAuthStore.getState().setLoudnessTargetLufs(target);
  }
}

export function setTvEq(args: { enabled?: unknown; preset?: unknown }) {
  const eq = useEqStore.getState();
  if (typeof args.preset === 'string') eq.applyPreset(args.preset);
  if (typeof args.enabled === 'boolean') eq.setEnabled(args.enabled);
}

/** The settings as the engine takes them, sent whenever one of them changes. */
function engineState() {
  const auth = useAuthStore.getState();
  const levelling = tvLevelling();
  return {
    crossfade: auth.crossfadeEnabled,
    secs: auth.crossfadeSecs,
    gapless: auth.gaplessEnabled,
    levelling: levelling === 'off' ? 'off' : levelling === 'loudness' ? 'loudness' : 'replaygain',
    targetLufs: auth.loudnessTargetLufs,
    preAnalysisDb: effectiveLoudnessPreAnalysisAttenuationDb(
      auth.loudnessPreAnalysisAttenuationDb,
      auth.loudnessTargetLufs,
    ),
  };
}

/**
 * Loudness: the playing song's gain again, which the engine resolves from its measured
 * loudness (or the pre-analysis level while there is none). The TV plays at full volume.
 */
function reapplyLoudness() {
  audioUpdateReplayGain({
    volume: 1,
    replayGainDb: null,
    replayGainPeak: null,
    loudnessGainDb: null,
    // ReplayGain's own trims; the engine leaves them aside with loudness.
    preGainDb: 0,
    fallbackDb: 0,
  }).catch(() => {});
}

/** Pushes the settings to the engine now and on every change; returns the cleanup. */
export function installTvAudioSync(): () => void {
  let last = '';
  let lastNormalization = '';
  const push = () => {
    const state = engineState();
    const key = JSON.stringify(state);
    if (key === last) return;
    last = key;
    audioSetCrossfade({ enabled: state.crossfade, secs: state.secs }).catch(() => {});
    audioSetGapless({ enabled: state.gapless }).catch(() => {});
    const normalizationKey = `${state.levelling}|${state.targetLufs}|${state.preAnalysisDb}`;
    if (normalizationKey === lastNormalization) return;
    const first = lastNormalization === '';
    lastNormalization = normalizationKey;
    const sent = audioSetNormalization({
      engine: state.levelling,
      targetLufs: state.targetLufs,
      preAnalysisAttenuationDb: state.preAnalysisDb,
    });
    // Switched to loudness or a new target while a song plays: it takes the new gain now.
    if (!first && state.levelling === 'loudness') sent.then(reapplyLoudness, () => {});
    else sent.catch(() => {});
  };
  push();
  useEqStore.getState().syncToRust();
  const unsubscribe = useAuthStore.subscribe(push);

  // A finished analysis may be the playing song's first measurement. Several in a row (the
  // next songs measured ahead) are taken together.
  let timer: ReturnType<typeof setTimeout> | null = null;
  let stopped = false;
  let unlisten: (() => void) | null = null;
  listen('analysis:waveform-updated', () => {
    if (tvLevelling() !== 'loudness' || timer) return;
    timer = setTimeout(() => {
      timer = null;
      if (tvLevelling() === 'loudness') reapplyLoudness();
    }, 300);
  }).then(fn => {
    if (stopped) fn();
    else unlisten = fn;
  }).catch(() => {});

  return () => {
    stopped = true;
    unsubscribe();
    unlisten?.();
    if (timer) clearTimeout(timer);
  };
}

/**
 * The next song's analysis ahead of its turn (waveform and loudness), as desktop's hot cache
 * has it: the engine fetches and measures it in its analysis queue, and the song starts with
 * its measured gain. A song analysed already is skipped there.
 */
export async function tvAnalyzeAhead(args: { trackId?: unknown; serverKey?: unknown; url?: unknown }) {
  const trackId = typeof args.trackId === 'string' ? args.trackId : '';
  const serverKey = typeof args.serverKey === 'string' ? args.serverKey : '';
  const url = typeof args.url === 'string' ? args.url : '';
  if (!trackId || !serverKey || !url) return { ok: false };
  const res = await commands.analysisEnqueueSeedFromUrl(trackId, url, null, serverKey, 'high');
  return { ok: res.status === 'ok', outcome: res.status === 'ok' ? res.data : null };
}
