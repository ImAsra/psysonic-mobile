import { beforeEach, describe, expect, it, vi } from 'vitest';

const mocks = vi.hoisted(() => ({
  status: vi.fn(),
  enqueue: vi.fn(async () => {}),
  hasWork: vi.fn(() => false),
  browsed: vi.fn(() => ['srv']),
}));

vi.mock('@/lib/api/library', () => ({ libraryGetStatus: mocks.status }));
vi.mock('@/lib/library/librarySyncQueue', () => ({
  enqueueLibrarySync: mocks.enqueue,
  hasLibrarySyncWork: mocks.hasWork,
}));
vi.mock('./tvSource', () => ({ tvBrowsedServerIds: mocks.browsed }));

import { useAuthStore } from '@/store/authStore';
import { tvLibrarySync, tvLibrarySyncStatus } from './tvLibrarySync';

describe('tvLibrarySync', () => {
  beforeEach(() => {
    mocks.status.mockReset();
    mocks.enqueue.mockClear();
    mocks.hasWork.mockReturnValue(false);
    mocks.browsed.mockReturnValue(['srv']);
    useAuthStore.setState({
      servers: [{ id: 'srv', name: 'Home', url: 'https://srv.example', username: 'u', password: 'p' }] as never,
      activeServerId: 'srv',
    });
  });

  it('reports the latest of delta and full sync per server', async () => {
    mocks.status.mockResolvedValue({ syncPhase: 'ready', lastDeltaSyncAt: 2000, lastFullSyncAt: 1000, lastError: null });
    const [row] = await tvLibrarySyncStatus();
    expect(row).toMatchObject({ serverId: 'srv', name: 'Home', running: false, lastSyncAt: 2000, error: null });
  });

  it('counts a queued sync as running', async () => {
    mocks.status.mockResolvedValue({ syncPhase: 'ready', lastFullSyncAt: 1000 });
    mocks.hasWork.mockReturnValue(true);
    const [row] = await tvLibrarySyncStatus();
    expect(row.running).toBe(true);
  });

  it('a delta on a server never read in full becomes a full read', async () => {
    mocks.status.mockResolvedValue({ syncPhase: 'idle', lastFullSyncAt: null });
    expect(await tvLibrarySync({ serverId: 'srv', kind: 'delta' })).toEqual({ ok: true, kind: 'full' });
    expect(mocks.enqueue).toHaveBeenCalledWith({ serverId: expect.any(String), kind: 'full' });
  });

  it('a delta stays a delta once the server was read in full', async () => {
    mocks.status.mockResolvedValue({ syncPhase: 'ready', lastFullSyncAt: 1000 });
    expect(await tvLibrarySync({ serverId: 'srv', kind: 'delta' })).toEqual({ ok: true, kind: 'delta' });
  });

  it('full asks no status', async () => {
    expect(await tvLibrarySync({ serverId: 'srv', kind: 'full' })).toEqual({ ok: true, kind: 'full' });
    expect(mocks.status).not.toHaveBeenCalled();
  });
});
