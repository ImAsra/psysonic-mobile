import { afterEach, describe, expect, it, vi } from 'vitest';
import { installTvNativeBridge } from './tvNativeBridge';

function fakeHost() {
  return { reply: vi.fn<(id: string, json: string) => void>(), changed: vi.fn<(json: string) => void>() };
}

afterEach(() => {
  delete window.PsysonicTvNative;
  delete window.__psysonicTv;
});

describe('installTvNativeBridge', () => {
  it('does nothing outside the TV build (no native host)', () => {
    const stop = installTvNativeBridge();
    expect(window.__psysonicTv).toBeUndefined();
    stop();
  });

  it('sends the state at once and answers calls through the host', async () => {
    const host = fakeHost();
    window.PsysonicTvNative = host;
    const stop = installTvNativeBridge();
    expect(host.changed).toHaveBeenCalledTimes(1);
    const first = JSON.parse(host.changed.mock.calls[0]![0]);
    expect(first).toHaveProperty('loggedIn');
    expect(Array.isArray(first.servers)).toBe(true);

    window.__psysonicTv!.call('7', 'state', '{}');
    await vi.waitFor(() => expect(host.reply).toHaveBeenCalled());
    const [id, json] = host.reply.mock.calls[0]!;
    expect(id).toBe('7');
    expect(JSON.parse(json)).toMatchObject({ ok: true, value: { servers: expect.any(Array) } });
    stop();
    expect(window.__psysonicTv).toBeUndefined();
  });

  it('answers an unknown call with an error instead of hanging', async () => {
    const host = fakeHost();
    window.PsysonicTvNative = host;
    const stop = installTvNativeBridge();
    window.__psysonicTv!.call('8', 'nope', '{}');
    await vi.waitFor(() => expect(host.reply).toHaveBeenCalled());
    expect(JSON.parse(host.reply.mock.calls[0]![1])).toMatchObject({ ok: false });
    stop();
  });

  it('turns a failed sign-in into ok: false without storing a server', async () => {
    const host = fakeHost();
    window.PsysonicTvNative = host;
    const stop = installTvNativeBridge();
    window.__psysonicTv!.call('9', 'login', JSON.stringify({ url: '', username: '' }));
    await vi.waitFor(() => expect(host.reply).toHaveBeenCalled());
    expect(JSON.parse(host.reply.mock.calls[0]![1])).toMatchObject({ ok: true, value: { ok: false } });
    stop();
  });
});
