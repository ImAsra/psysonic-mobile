import { useAuthStore } from '@/store/authStore';
import { libraryGetStatus } from '@/lib/api/library';
import { resolveIndexKey } from '@/lib/server/serverIndexKey';
import { enqueueLibrarySync, hasLibrarySyncWork } from '@/lib/library/librarySyncQueue';
import { syncIngestDisplayCount } from '@/lib/library/libraryReady';
import { tvBrowsedServerIds } from './tvSource';

type Args = Record<string, unknown>;

/**
 * The index state of each server the TV shows, for the settings' sync rows: when it last
 * synced, whether a sync runs now (with the tracks read so far on a full read) and the last error.
 */
export async function tvLibrarySyncStatus() {
  const { servers, activeServerId } = useAuthStore.getState();
  const browsed = tvBrowsedServerIds();
  const ids = browsed.length > 0 ? browsed : activeServerId ? [activeServerId] : [];
  return Promise.all(ids.map(async id => {
    const server = servers.find(s => s.id === id);
    const key = resolveIndexKey(id);
    const status = await libraryGetStatus(id).catch(() => null);
    const initial = status?.syncPhase === 'initial_sync';
    const last = Math.max(status?.lastDeltaSyncAt ?? 0, status?.lastFullSyncAt ?? 0);
    return {
      serverId: id,
      name: server?.name || server?.url || id,
      running: initial || hasLibrarySyncWork(key),
      count: initial && status ? syncIngestDisplayCount(status) : 0,
      lastSyncAt: last > 0 ? last : null,
      error: status?.lastError ?? null,
    };
  }));
}

/**
 * Starts a sync of one server without waiting for it: `full` reads the whole index anew and
 * drops what the server no longer has, anything else fetches the changes (a full read when the
 * server was never read in full, as the desktop does).
 */
export async function tvLibrarySync(args: Args) {
  const id = String(args.serverId ?? '') || useAuthStore.getState().activeServerId || '';
  if (!id) return { ok: false };
  const key = resolveIndexKey(id);
  let kind: 'full' | 'delta' = args.kind === 'full' ? 'full' : 'delta';
  if (kind === 'delta') {
    const status = await libraryGetStatus(id).catch(() => null);
    if (!status?.lastFullSyncAt) kind = 'full';
  }
  void enqueueLibrarySync({ serverId: key, kind }).catch(() => {});
  return { ok: true, kind };
}
