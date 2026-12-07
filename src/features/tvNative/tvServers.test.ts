import { beforeEach, describe, expect, it, vi } from 'vitest';

const mocks = vi.hoisted(() => ({
  status: vi.fn(async () => ({ localTrackCount: 12 })),
  purge: vi.fn(async () => {}),
  ping: vi.fn(async () => ({ ok: true })),
  clearHttp: vi.fn(async () => {}),
  syncHttp: vi.fn(async () => {}),
  switchTo: vi.fn(async (server: { id: string }) => {
    useAuthStore.getState().setActiveServer(server.id);
    useAuthStore.getState().setLoggedIn(true);
    return true;
  }),
}));

vi.mock('@/lib/api/library', async importOriginal => ({
  ...(await importOriginal<object>()),
  libraryGetStatus: mocks.status,
  libraryDeleteServerData: mocks.purge,
}));
vi.mock('@/lib/api/subsonic', async importOriginal => ({
  ...(await importOriginal<object>()),
  pingWithCredentialsForProfile: mocks.ping,
}));
vi.mock('@/lib/server/syncServerHttpContext', async importOriginal => ({
  ...(await importOriginal<object>()),
  clearServerHttpContext: mocks.clearHttp,
  syncServerHttpContextForProfile: mocks.syncHttp,
}));
vi.mock('@/utils/server/switchActiveServer', () => ({ switchActiveServer: mocks.switchTo }));

import { useAuthStore } from '@/store/authStore';
import { serverIndexKeyForProfile } from '@/lib/server/serverBaseUrl';
import { tvServerList, tvServerRemove, tvServerUpdate } from './tvServers';

const home = { id: 'a', name: 'Home', url: 'https://home.example', username: 'u', password: 'p' };
const backup = { id: 'b', name: 'Backup', url: 'https://backup.example', username: 'u', password: 'p' };

describe('tvServers', () => {
  beforeEach(() => {
    vi.clearAllMocks();
    useAuthStore.setState({ servers: [backup, home] as never, activeServerId: 'a', isLoggedIn: true });
  });

  it('lists the active server first with its track count', async () => {
    const list = await tvServerList();
    expect(list.map(s => [s.id, s.active, s.tracks])).toEqual([['a', true, 12], ['b', false, 12]]);
  });

  it('lists the servers without a count while the index does not answer', async () => {
    vi.useFakeTimers();
    mocks.status.mockReturnValue(new Promise(() => {}) as never);
    const pending = tvServerList();
    await vi.advanceTimersByTimeAsync(1500);
    expect((await pending).map(s => s.tracks)).toEqual([null, null]);
    vi.useRealTimers();
    mocks.status.mockResolvedValue({ localTrackCount: 12 });
  });

  it('removing another server deletes its index and keeps the active one', async () => {
    expect(await tvServerRemove({ serverId: 'b' })).toEqual({ ok: true, switchedTo: null });
    expect(useAuthStore.getState().servers.map(s => s.id)).toEqual(['a']);
    expect(useAuthStore.getState().activeServerId).toBe('a');
    expect(mocks.purge).toHaveBeenCalledWith(serverIndexKeyForProfile(backup as never));
  });

  it('a failed index removal logs the kind of error, never its text', async () => {
    const log = vi.fn();
    (window as unknown as { PsysonicTvNative?: unknown }).PsysonicTvNative = { log };
    mocks.purge.mockRejectedValueOnce(new TypeError('index of https://backup.example?u=u&t=secret is locked'));
    await tvServerRemove({ serverId: 'b' });
    await vi.waitFor(() => expect(log).toHaveBeenCalled());
    const line = String(log.mock.calls[0][0]);
    expect(line).toMatch(/server index removal failed after \d+ ms: TypeError$/);
    expect(line).not.toContain('backup.example');
    delete (window as unknown as { PsysonicTvNative?: unknown }).PsysonicTvNative;
  });

  it('removing the active server hands over to the next one first', async () => {
    expect(await tvServerRemove({ serverId: 'a' })).toEqual({ ok: true, switchedTo: 'b' });
    const auth = useAuthStore.getState();
    expect([auth.activeServerId, auth.isLoggedIn]).toEqual(['b', true]);
    expect(mocks.purge).toHaveBeenCalledWith(serverIndexKeyForProfile(home as never));
  });

  it('removing the last server leads to the sign-in', async () => {
    useAuthStore.setState({ servers: [home] as never, activeServerId: 'a', isLoggedIn: true });
    await tvServerRemove({ serverId: 'a' });
    expect(useAuthStore.getState().isLoggedIn).toBe(false);
    expect(mocks.switchTo).not.toHaveBeenCalled();
  });

  it('keeps the index while another profile reads the same server', async () => {
    useAuthStore.setState({ servers: [home, { ...home, id: 'c', username: 'other' }] as never, activeServerId: 'c' });
    await tvServerRemove({ serverId: 'a' });
    expect(mocks.purge).not.toHaveBeenCalled();
  });

  it('a rename needs no check and keeps the index', async () => {
    expect(await tvServerUpdate({ serverId: 'b', name: 'Old' })).toEqual({ ok: true });
    expect(useAuthStore.getState().servers.find(s => s.id === 'b')?.name).toBe('Old');
    expect(mocks.ping).not.toHaveBeenCalled();
    expect(mocks.purge).not.toHaveBeenCalled();
  });

  it('an empty password keeps the saved one', async () => {
    await tvServerUpdate({ serverId: 'b', username: 'v', password: '' });
    expect(mocks.ping).toHaveBeenCalledWith({ url: backup.url, username: 'v', password: 'p' }, backup.url);
  });

  it('a new address that does not answer changes nothing', async () => {
    mocks.ping.mockResolvedValueOnce({ ok: false });
    expect(await tvServerUpdate({ serverId: 'b', url: 'https://moved.example' })).toEqual({ ok: false });
    expect(useAuthStore.getState().servers.find(s => s.id === 'b')?.url).toBe(backup.url);
  });

  it('a new address of another server drops the old index', async () => {
    await tvServerUpdate({ serverId: 'b', url: 'https://moved.example' });
    expect(mocks.purge).toHaveBeenCalledWith(serverIndexKeyForProfile(backup as never));
  });
});
