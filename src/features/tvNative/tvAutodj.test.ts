import { beforeEach, describe, expect, it, vi } from 'vitest';
import { useAuthStore } from '@/store/authStore';
import { tvAutodjPlan, tvWaveform } from './tvAutodj';

const mocks = vi.hoisted(() => ({ waveform: vi.fn() }));
vi.mock('@/generated/bindings', () => ({ commands: { analysisGetWaveformForTrack: mocks.waveform } }));

/** The engine's answer for a song: its bins, or none yet. */
const answer = (b: number[] | null) => ({ status: 'ok', data: b ? { bins: b } : null });

/** 500 bins (one curve) over the song: loud music, quiet bins at the head and the end. */
function bins(quietHead = 0, quietEnd = 0): number[] {
  return Array.from({ length: 500 }, (_, i) => (i < quietHead || i >= 500 - quietEnd ? 0 : 200));
}

const ask = { serverKey: 'srv', trackId: 'a', duration: 250, nextTrackId: 'b', nextDuration: 200 };

describe('tvAutodjPlan', () => {
  beforeEach(() => {
    mocks.waveform.mockReset();
    useAuthStore.setState({ crossfadeSecs: 5, autodjOverlapCapMode: 'auto' });
  });

  it('no analysis yet: leaves the transition to the engine', async () => {
    mocks.waveform.mockResolvedValue(answer(null));
    expect(await tvAutodjPlan(ask)).toEqual({ drive: false, triggerAt: 0, overlapSecs: 0, outgoingFadeSecs: 0, startSecs: 0 });
  });

  it('dead air at the end: starts the next song before it, past the next one\'s quiet head', async () => {
    // 8 trailing bins of 0.5 s = 4 s of silence; the next song starts with 4 quiet bins (1.6 s).
    mocks.waveform.mockImplementation(async (trackId: string) => answer(trackId === 'a' ? bins(0, 8) : bins(4, 0)));
    const plan = await tvAutodjPlan(ask);
    expect(plan.drive).toBe(true);
    expect(plan.overlapSecs).toBeGreaterThan(0);
    // The blend ends where the music of the current song ends, not at the file's end.
    expect(plan.triggerAt + plan.overlapSecs).toBeLessThan(250 - 3);
    expect(plan.startSecs).toBeGreaterThan(1);
  });

  it('asks the engine fresh for both songs every time (a song analysed meanwhile counts)', async () => {
    mocks.waveform.mockResolvedValue(answer(null));
    await tvAutodjPlan(ask);
    mocks.waveform.mockResolvedValue(answer(bins(0, 8)));
    const plan = await tvAutodjPlan(ask);
    expect(mocks.waveform.mock.calls.map(([id]) => id)).toEqual(['a', 'b', 'a', 'b']);
    expect(plan.drive).toBe(true);
  });
});

describe('tvWaveform', () => {
  beforeEach(() => mocks.waveform.mockReset());

  it('no analysis yet: null, the player keeps the plain line', async () => {
    mocks.waveform.mockResolvedValue(answer(null));
    expect(await tvWaveform({ serverKey: 'srv', trackId: 'a' })).toBeNull();
  });

  it('a loud master still shows its shape: quiet parts low, the loudest bin full', async () => {
    // Loud song swaying only between 180 and 200, with a quiet break in the middle.
    const loud = Array.from({ length: 500 }, (_, i) => (i >= 240 && i < 260 ? 40 : 190 + 10 * Math.sin(i / 30)));
    mocks.waveform.mockResolvedValue(answer(loud));
    const fine = (await tvWaveform({ serverKey: 'srv', trackId: 'a' }))!;
    expect(fine).toHaveLength(1000);
    const outer = fine.slice(0, 500);
    expect(Math.max(...outer)).toBe(1);
    expect(outer[250]).toBeLessThan(0.2);
    const loudPart = outer.filter((_, i) => i < 230 || i > 270);
    expect(Math.max(...loudPart) - Math.min(...loudPart)).toBeGreaterThan(0.3);
    // A single curve serves for both layers; the inner one stays inside the outer one.
    expect(fine.slice(500).every((v, i) => v <= outer[i])).toBe(true);
  });

  it('v4 analysis: peaks make the outer layer, means the inner one, each over the whole song', async () => {
    // Peaks: quiet first half, loud second half. Means: the opposite.
    const peaks = Array.from({ length: 500 }, (_, i) => (i < 250 ? 30 : 220));
    const means = Array.from({ length: 500 }, (_, i) => (i < 250 ? 200 : 10));
    mocks.waveform.mockResolvedValue(answer([...peaks, ...means]));
    const fine = (await tvWaveform({ serverKey: 'srv', trackId: 'a' }))!;
    const outer = fine.slice(0, 500);
    const inner = fine.slice(500);
    expect(Math.max(...outer.slice(0, 250))).toBeLessThan(0.2);
    expect(Math.min(...outer.slice(250))).toBe(1);
    // The loud means of the first half are capped by its quiet peaks.
    expect(inner.slice(0, 250).every((v, i) => v <= outer[i])).toBe(true);
    expect(Math.max(...inner.slice(250))).toBeLessThan(0.15);
  });
});
