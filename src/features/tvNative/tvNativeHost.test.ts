import { afterEach, describe, expect, it, vi } from 'vitest';
import { BRIDGE_SEP, tvNativeHost } from './tvNativeHost';

type Win = { PsysonicTvNative?: unknown };
const win = window as unknown as Win;

describe('tvNativeHost', () => {
  afterEach(() => { delete win.PsysonicTvNative; });

  it('is missing outside the TV build', () => {
    expect(tvNativeHost()).toBeUndefined();
  });

  it('uses an old JavaScript interface as it is', () => {
    const host = { reply: vi.fn(), changed: vi.fn() };
    win.PsysonicTvNative = host;
    expect(tvNativeHost()).toBe(host);
  });

  it('turns every call into one message for the message listener', () => {
    const postMessage = vi.fn();
    win.PsysonicTvNative = { postMessage };
    const host = tvNativeHost()!;
    host.reply('7', '{"ok":true}');
    host.changed('{"a":1}');
    host.hub?.('{"action":"play"}');
    host.log?.('bridge x 600 ms');
    host.radioGone?.();
    expect(postMessage.mock.calls.map(c => c[0])).toEqual([
      ['reply', '7', '{"ok":true}'].join(BRIDGE_SEP),
      ['changed', '{"a":1}'].join(BRIDGE_SEP),
      ['hub', '{"action":"play"}'].join(BRIDGE_SEP),
      ['log', 'bridge x 600 ms'].join(BRIDGE_SEP),
      'radioGone',
    ]);
  });

  it('a separator inside a log line cannot add an argument', () => {
    const postMessage = vi.fn();
    win.PsysonicTvNative = { postMessage };
    tvNativeHost()!.log?.(`a${BRIDGE_SEP}b`);
    expect(String(postMessage.mock.calls[0][0]).split(BRIDGE_SEP)).toEqual(['log', 'a b']);
  });

  it('calls postMessage on its object', () => {
    const target = { postMessage(this: unknown, _m: string) { expect(this).toBe(target); } };
    win.PsysonicTvNative = target;
    tvNativeHost()!.radioGone?.();
  });
});
