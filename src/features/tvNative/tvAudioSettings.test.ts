import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest';
import { useAuthStore } from '@/store/authStore';
import { installTvAudioSync, setTvLevelling, tvAnalyzeAhead, tvAudioSettings, tvLevelling } from './tvAudioSettings';

const mocks = vi.hoisted(() => ({
  setNormalization: vi.fn(),
  updateReplayGain: vi.fn(),
  listeners: new Map<string, () => void>(),
  enqueue: vi.fn(),
}));

vi.mock('@/generated/bindings', () => ({ commands: { analysisEnqueueSeedFromUrl: mocks.enqueue } }));

vi.mock('@/lib/api/audio', () => ({
  audioSetCrossfade: vi.fn(() => Promise.resolve()),
  audioSetGapless: vi.fn(() => Promise.resolve()),
  audioSetEq: vi.fn(() => Promise.resolve()),
  audioSetNormalization: mocks.setNormalization,
  audioUpdateReplayGain: mocks.updateReplayGain,
}));
vi.mock('@tauri-apps/api/event', () => ({
  listen: vi.fn(async (name: string, fn: () => void) => {
    mocks.listeners.set(name, fn);
    return () => mocks.listeners.delete(name);
  }),
}));

describe('TV levelling', () => {
  let stop: (() => void) | null = null;

  beforeEach(() => {
    vi.useFakeTimers();
    mocks.setNormalization.mockReset().mockResolvedValue(undefined);
    mocks.updateReplayGain.mockReset().mockResolvedValue(undefined);
    mocks.listeners.clear();
    useAuthStore.setState({
      normalizationEngine: 'off',
      replayGainEnabled: false,
      loudnessTargetLufs: -12,
      loudnessPreAnalysisAttenuationDb: -4.5,
    });
  });

  afterEach(() => {
    stop?.();
    stop = null;
    vi.useRealTimers();
  });

  it('offers the measured loudness with its targets, loudest first', () => {
    setTvLevelling({ mode: 'loudness' });
    expect(tvLevelling()).toBe('loudness');
    expect(tvAudioSettings()).toMatchObject({
      levelling: 'loudness',
      loudnessTargetLufs: -12,
      loudnessTargets: [-10, -12, -14, -16],
    });
  });

  it('takes a target only from the list', () => {
    setTvLevelling({ mode: 'loudness', targetLufs: -16 });
    expect(useAuthStore.getState().loudnessTargetLufs).toBe(-16);
    setTvLevelling({ mode: 'loudness', targetLufs: -20 });
    expect(useAuthStore.getState().loudnessTargetLufs).toBe(-16);
  });

  it('a ReplayGain mode leaves loudness', () => {
    setTvLevelling({ mode: 'loudness' });
    setTvLevelling({ mode: 'album' });
    expect(tvLevelling()).toBe('album');
    expect(useAuthStore.getState().normalizationEngine).toBe('replaygain');
  });

  it('hands loudness, target and the pre-analysis level to the engine', async () => {
    stop = installTvAudioSync();
    setTvLevelling({ mode: 'loudness', targetLufs: -14 });
    expect(mocks.setNormalization).toHaveBeenLastCalledWith({
      engine: 'loudness',
      targetLufs: -14,
      // Stored at the −14 LUFS reference, so it stays as it is for that target.
      preAnalysisAttenuationDb: -4.5,
    });
    // The playing song takes the new levelling at once.
    await vi.runAllTimersAsync();
    expect(mocks.updateReplayGain).toHaveBeenCalledWith(expect.objectContaining({ volume: 1, loudnessGainDb: null }));
  });

  it('a finished analysis applies the measured gain, several in a row once', async () => {
    stop = installTvAudioSync();
    setTvLevelling({ mode: 'loudness' });
    await vi.runAllTimersAsync();
    mocks.updateReplayGain.mockClear();
    const analysed = mocks.listeners.get('analysis:waveform-updated');
    analysed?.();
    analysed?.();
    analysed?.();
    await vi.advanceTimersByTimeAsync(400);
    expect(mocks.updateReplayGain).toHaveBeenCalledTimes(1);
  });

  it('a finished analysis does nothing with ReplayGain', async () => {
    stop = installTvAudioSync();
    setTvLevelling({ mode: 'track' });
    await vi.runAllTimersAsync();
    mocks.listeners.get('analysis:waveform-updated')?.();
    await vi.advanceTimersByTimeAsync(400);
    expect(mocks.updateReplayGain).not.toHaveBeenCalled();
  });
});

describe('tvAnalyzeAhead', () => {
  it('queues the next song in the engine analysis, ahead of the rest', async () => {
    mocks.enqueue.mockReset().mockResolvedValue({ status: 'ok', data: 'enqueued' });
    const res = await tvAnalyzeAhead({ trackId: 't2', serverKey: 'srv', url: 'https://example.invalid/stream' });
    expect(mocks.enqueue).toHaveBeenCalledWith('t2', 'https://example.invalid/stream', null, 'srv', 'high');
    expect(res).toEqual({ ok: true, outcome: 'enqueued' });
  });

  it('asks nothing without a song or server', async () => {
    mocks.enqueue.mockReset();
    expect(await tvAnalyzeAhead({ trackId: 't2' })).toEqual({ ok: false });
    expect(mocks.enqueue).not.toHaveBeenCalled();
  });
});
