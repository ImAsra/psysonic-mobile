import { useAuthStore } from '@/store/authStore';
import { libraryDeleteServerData, libraryGetStatus } from '@/lib/api/library';
import { pingWithCredentialsForProfile } from '@/lib/api/subsonic';
import { serverIndexKeyForProfile } from '@/lib/server/serverBaseUrl';
import { clearServerHttpContext, syncServerHttpContextForProfile } from '@/lib/server/syncServerHttpContext';
import { switchActiveServer } from '@/utils/server/switchActiveServer';
import { tvNativeHost } from './tvNativeHost';

type Args = Record<string, unknown>;

const text = (value: unknown) => String(value ?? '').trim();

/** The list must not wait on a busy index (a repair after a broken first read takes minutes). */
const STATUS_WAIT_MS = 1500;

function trackCount(serverId: string): Promise<number | null> {
  const status = libraryGetStatus(serverId).then(s => s?.localTrackCount ?? null, () => null);
  const late = new Promise<null>(resolve => setTimeout(() => resolve(null), STATUS_WAIT_MS));
  return Promise.race([status, late]);
}

/** Every server the TV knows, the active one first, with the tracks its index holds. */
export async function tvServerList() {
  const { servers, activeServerId } = useAuthStore.getState();
  const ordered = [...servers].sort((a, b) => Number(b.id === activeServerId) - Number(a.id === activeServerId));
  return Promise.all(ordered.map(async server => {
    const tracks = await trackCount(server.id);
    return {
      id: server.id,
      name: server.name,
      url: server.url,
      username: server.username,
      active: server.id === activeServerId,
      tracks,
    };
  }));
}

export async function tvServerSwitch(args: Args) {
  const server = useAuthStore.getState().servers.find(s => s.id === text(args.serverId));
  if (!server) return { ok: false };
  return { ok: await switchActiveServer(server) };
}

/**
 * Deletes the index of a removed profile in the background, unless another profile reads the
 * same server (as the desktop does). The purge stops a running sync of that server first.
 */
function dropIndex(indexKey: string) {
  const shared = useAuthStore.getState().servers.some(s => serverIndexKeyForProfile(s) === indexKey);
  if (shared) return;
  const started = Date.now();
  const log = (line: string) => tvNativeHost()?.log?.(line);
  void libraryDeleteServerData(indexKey).then(
    () => log(`server index removed after ${Date.now() - started} ms`),
    // The kind of error only: its text can carry the server's address.
    (err: unknown) => log(`server index removal failed after ${Date.now() - started} ms: ${err instanceof Error ? err.name : typeof err}`),
  );
}

/**
 * Removes a server completely: sign-in, the TV's index of it and what the profile kept.
 * The active server first hands over to the next one; the last one leads to the sign-in.
 * The answer comes at once, the index is deleted afterwards.
 */
export async function tvServerRemove(args: Args) {
  const auth = useAuthStore.getState();
  const server = auth.servers.find(s => s.id === text(args.serverId));
  if (!server) return { ok: false };
  const indexKey = serverIndexKeyForProfile(server);
  let switchedTo: string | null = null;
  if (auth.activeServerId === server.id) {
    const next = auth.servers.find(s => s.id !== server.id);
    if (next && await switchActiveServer(next)) switchedTo = next.id;
  }
  useAuthStore.getState().removeServer(server.id);
  void clearServerHttpContext(server).catch(() => {});
  dropIndex(indexKey);
  return { ok: true, switchedTo };
}

/**
 * Changes name, address, user or password; an empty password keeps the saved one. A new
 * address or user is checked against the server first. When the address leads to another
 * server, the index of the old one goes.
 */
export async function tvServerUpdate(args: Args) {
  const auth = useAuthStore.getState();
  const server = auth.servers.find(s => s.id === text(args.serverId));
  if (!server) return { ok: false };
  const url = text(args.url) || server.url;
  const username = text(args.username) || server.username;
  const password = String(args.password ?? '') || server.password;
  const name = text(args.name) || server.name;
  const loginChanged = url !== server.url || username !== server.username || password !== server.password;
  if (loginChanged) {
    const ping = await pingWithCredentialsForProfile({ url, username, password }, url).catch(() => ({ ok: false }));
    if (!ping.ok) return { ok: false };
  }
  const oldKey = serverIndexKeyForProfile(server);
  auth.updateServer(server.id, { name, url, username, password });
  const saved = useAuthStore.getState().servers.find(s => s.id === server.id);
  if (saved && loginChanged) void syncServerHttpContextForProfile(saved);
  if (saved && serverIndexKeyForProfile(saved) !== oldKey) dropIndex(oldKey);
  return { ok: true };
}
