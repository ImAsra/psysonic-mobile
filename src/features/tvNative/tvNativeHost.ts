/**
 * The native side of the TV build as one object. A current WebView injects `PsysonicTvNative`
 * through a message listener that only the app's own page reaches (`TvWeb.install`); it has
 * nothing but `postMessage`, so each call becomes one message: its name and arguments joined by
 * the unit separator, which JSON never contains unescaped. An old WebView without that listener
 * gets the JavaScript interface with the methods themselves.
 */
export interface NativeHost {
  reply(id: string, json: string): void;
  changed(json: string): void;
  /** A hub command for the native player (`tvHubLink.ts`). */
  hub?(json: string): void;
  /** A line for the TV log (`tvServers.ts`). */
  log?(message: string): void;
  /** The station went away by itself (`watchTvRadio`). */
  radioGone?(): void;
}

/** Between a message's name and its arguments; `TvBridge.SEP` on the native side. */
export const BRIDGE_SEP = '\u001f';

type Poster = { postMessage(message: string): void };

export function tvNativeHost(): NativeHost | undefined {
  const raw = (window as unknown as { PsysonicTvNative?: unknown }).PsysonicTvNative;
  if (!raw || typeof raw !== 'object') return undefined;
  // The JavaScript interface of an old WebView carries the methods themselves.
  if (typeof (raw as Partial<Poster>).postMessage !== 'function') return raw as NativeHost;
  const poster = raw as Poster;
  const send = (name: string, ...args: string[]) =>
    poster.postMessage([name, ...args.map(a => a.split(BRIDGE_SEP).join(' '))].join(BRIDGE_SEP));
  return {
    reply: (id, json) => send('reply', id, json),
    changed: json => send('changed', json),
    hub: json => send('hub', json),
    log: message => send('log', message),
    radioGone: () => send('radioGone'),
  };
}
