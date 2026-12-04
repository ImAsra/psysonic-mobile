import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest';
import { useHubStore } from '@/features/hub/hubStore';
import { tvHubCancel, tvHubFormatCode, tvHubHttpBase, tvHubPoll, tvHubSignOut, tvHubStart, tvHubState } from './tvHub';

function answer(status: number, body: unknown) {
  return new Response(JSON.stringify(body), { status, headers: { 'content-type': 'application/json' } });
}

describe('tvHub', () => {
  const fetchMock = vi.fn();
  beforeEach(() => {
    fetchMock.mockReset();
    vi.stubGlobal('fetch', fetchMock);
    tvHubCancel();
    useHubStore.setState({ enabled: false, url: '', token: '', deviceName: 'Psysonic TV' });
  });
  afterEach(() => vi.unstubAllGlobals());

  it('turns a typed address into the hub origin', () => {
    expect(tvHubHttpBase('192.168.1.5:5533')).toBe('http://192.168.1.5:5533');
    expect(tvHubHttpBase('https://hub.example.com/')).toBe('https://hub.example.com');
    expect(tvHubHttpBase('')).toBeNull();
  });

  it('shows the code in two groups of three (protocol test value)', () => {
    expect(tvHubFormatCode('482913')).toBe('482 913');
    expect(tvHubFormatCode(' 482-913 ')).toBe('482 913');
  });

  it('starts, polls pending, then saves the token on approval without handing it back', async () => {
    fetchMock.mockResolvedValueOnce(answer(200, { code: '482913', secret: 'a'.repeat(64), expiresIn: 300, interval: 2 }));
    const started = await tvHubStart({ address: '192.168.1.5:5533', name: 'Psysonic TV · Beamer' });
    expect(started).toEqual({ code: '482 913', expiresIn: 300, interval: 2, host: '192.168.1.5:5533', name: 'Psysonic TV · Beamer' });
    expect(fetchMock).toHaveBeenCalledWith('http://192.168.1.5:5533/quick-connect/start', expect.objectContaining({ method: 'POST' }));

    fetchMock.mockResolvedValueOnce(answer(200, { status: 'pending' }));
    expect(await tvHubPoll()).toEqual({ status: 'pending' });

    fetchMock.mockResolvedValueOnce(answer(200, { status: 'approved', token: 'device-token' }));
    const done = await tvHubPoll();
    expect(done).toEqual({ status: 'approved' });
    expect(JSON.stringify(done)).not.toContain('device-token');
    const s = useHubStore.getState();
    expect(s).toMatchObject({ enabled: true, url: '192.168.1.5:5533', token: 'device-token', deviceName: 'Psysonic TV · Beamer' });
    expect(JSON.stringify(tvHubState())).not.toContain('device-token');
    expect(tvHubState()).toMatchObject({ signedIn: true, host: '192.168.1.5:5533' });
  });

  it('an expired code answers expired and forgets the secret', async () => {
    fetchMock.mockResolvedValueOnce(answer(200, { code: '111222', secret: 'b'.repeat(64), expiresIn: 300, interval: 2 }));
    await tvHubStart({ address: 'hub.local:5533' });
    fetchMock.mockResolvedValueOnce(answer(404, { status: 'expired' }));
    expect(await tvHubPoll()).toEqual({ status: 'expired' });
    expect(await tvHubPoll()).toEqual({ status: 'none' });
  });

  it('an unreachable hub is an error, not a crash', async () => {
    fetchMock.mockRejectedValueOnce(new TypeError('Failed to fetch'));
    expect(await tvHubStart({ address: '10.0.0.9:5533' })).toEqual({ error: 'unreachable' });
  });

  it('sign out drops the token', () => {
    useHubStore.setState({ enabled: true, url: 'hub.local:5533', token: 'x' });
    expect(tvHubSignOut()).toMatchObject({ signedIn: false });
    expect(useHubStore.getState().token).toBe('');
  });
});
