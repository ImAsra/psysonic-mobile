import { afterEach, describe, expect, it, vi } from 'vitest';
import { googleCast } from './googleCast';

const publish = (detail: unknown) =>
  window.dispatchEvent(new CustomEvent('psysonic:google-cast', { detail }));

describe('googleCast.subscribe', () => {
  afterEach(() => { delete window.PsysonicGoogleCast; });

  it('reports the bridge state once and skips repeats of the same state', () => {
    const listener = vi.fn();
    const stop = googleCast.subscribe(listener);
    expect(listener).toHaveBeenCalledTimes(1);
    expect(listener).toHaveBeenLastCalledWith({ status: 'disconnected' });

    publish({ status: 'disconnected' });
    publish({ status: 'disconnected' });
    expect(listener).toHaveBeenCalledTimes(1);

    publish({ status: 'connected', routeId: 'tv', position: 1 });
    publish({ status: 'connected', routeId: 'tv', position: 2 });
    expect(listener).toHaveBeenCalledTimes(3);
    stop();
    publish({ status: 'disconnected' });
    expect(listener).toHaveBeenCalledTimes(3);
  });
});
