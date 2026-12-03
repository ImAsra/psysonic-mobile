import { audioSetCrossfade, audioSetGapless, audioSetNormalization } from '@/lib/api/audio';
import { useAuthStore } from '@/store/authStore';
import { BUILTIN_PRESETS, useEqStore } from '@/store/eqStore';
import { getTransitionMode, setTransitionMode } from '@/features/playback/utils/playback/playbackTransition';

/**
 * Android TV build only: the playback settings the TV screens show (transitions, volume
 * levelling, equalizer) and their way into the Rust engine. The TV keeps no web player,
 * so the player's own engine sync never runs there; this is the part of it the TV needs.
 *
 * Transitions are one choice on the TV (off, gapless, crossfade or AutoDJ; AutoDJ's plan
 * comes from `tvAutodj`), levelling is ReplayGain or off: the measured loudness of the
 * desktop needs the web player's analysis.
 */

export type TvTransition = 'off' | 'gapless' | 'crossfade' | 'autodj';
export type TvLevelling = 'off' | 'track' | 'album' | 'auto';

const CROSSFADE_MIN = 1;
const CROSSFADE_MAX = 12;

/** The phone's one transition mode (`playbackTransition`), with "none" called "off". */
export function tvTransition(): TvTransition {
  const mode = getTransitionMode(useAuthStore.getState());
  return mode === 'none' ? 'off' : mode;
}

export function tvLevelling(): TvLevelling {
  const { normalizationEngine, replayGainEnabled, replayGainMode } = useAuthStore.getState();
  return normalizationEngine === 'replaygain' && replayGainEnabled ? replayGainMode : 'off';
}

export function tvAudioSettings() {
  const auth = useAuthStore.getState();
  const eq = useEqStore.getState();
  return {
    transition: tvTransition(),
    crossfadeSecs: auth.crossfadeSecs,
    levelling: tvLevelling(),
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

export function setTvLevelling(args: { mode?: unknown }) {
  const auth = useAuthStore.getState();
  const mode = String(args.mode ?? '');
  if (mode === 'off') {
    auth.setReplayGainEnabled(false);
    auth.setNormalizationEngine('off');
  } else if (mode === 'track' || mode === 'album' || mode === 'auto') {
    auth.setReplayGainMode(mode);
    auth.setReplayGainEnabled(true);
    auth.setNormalizationEngine('replaygain');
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
  return {
    crossfade: auth.crossfadeEnabled,
    secs: auth.crossfadeSecs,
    gapless: auth.gaplessEnabled,
    levelling: tvLevelling() === 'off' ? 'off' : 'replaygain',
    targetLufs: auth.loudnessTargetLufs,
  };
}

/** Pushes the settings to the engine now and on every change; returns the cleanup. */
export function installTvAudioSync(): () => void {
  let last = '';
  const push = () => {
    const state = engineState();
    const key = JSON.stringify(state);
    if (key === last) return;
    last = key;
    audioSetCrossfade({ enabled: state.crossfade, secs: state.secs }).catch(() => {});
    audioSetGapless({ enabled: state.gapless }).catch(() => {});
    audioSetNormalization({ engine: state.levelling, targetLufs: state.targetLufs, preAnalysisAttenuationDb: 0 }).catch(() => {});
  };
  push();
  useEqStore.getState().syncToRust();
  return useAuthStore.subscribe(push);
}
