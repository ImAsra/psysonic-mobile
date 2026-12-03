import { useAuthStore } from '@/store/authStore';
import { useMigrationStore } from '@/store/migrationStore';
import { pingWithCredentialsForProfile, scheduleInstantMixProbeForServer } from '@/lib/api/subsonic';
import { admitSuccessfulPingForProfile } from '@/lib/server/serverEndpoint';
import { syncServerHttpContextForProfile } from '@/lib/server/syncServerHttpContext';
import { serverIndexKeyForProfile } from '@/lib/server/serverBaseUrl';
import { shortHostFromServerUrl } from '@/lib/server/serverDisplayName';
import { resolveAlbum } from '@/features/offline/utils/offlineMediaResolve';

/**
 * Android TV build only: the native TV screens' way into the web side, which there runs
 * without a page of its own and keeps only the sign-in, the migrations and the library sync.
 *
 * The TV screens call `window.__psysonicTv.call(id, name, argsJson)`; the answer goes back
 * through the activity's JavaScript interface as `PsysonicTvNative.reply(id, json)`.
 */

interface NativeHost {
  reply(id: string, json: string): void;
  changed(json: string): void;
}

declare global {
  interface Window {
    PsysonicTvNative?: NativeHost;
    __psysonicTv?: { call(id: string, name: string, argsJson: string): void };
  }
}

type Args = Record<string, unknown>;

function snapshot() {
  const auth = useAuthStore.getState();
  return {
    loggedIn: auth.isLoggedIn,
    activeServerId: auth.activeServerId,
    migration: useMigrationStore.getState().phase,
    servers: auth.servers.map(server => ({
      id: server.id,
      name: server.name,
      url: server.url,
      username: server.username,
      password: server.password,
      indexKey: serverIndexKeyForProfile(server),
    })),
  };
}

/** The web sign-in without its page (`Login.tsx` `attemptConnect`, plain profile only). */
async function login(args: Args): Promise<{ ok: boolean }> {
  const url = String(args.url ?? '').trim();
  const username = String(args.username ?? '').trim();
  const password = String(args.password ?? '');
  if (!url || !username) return { ok: false };
  const auth = useAuthStore.getState();
  auth.setConnecting(true);
  auth.setConnectionError(null);
  let ping: Awaited<ReturnType<typeof pingWithCredentialsForProfile>>;
  try {
    ping = await pingWithCredentialsForProfile({ url, username, password }, url);
  } catch {
    ping = { ok: false };
  }
  auth.setConnecting(false);
  if (!ping.ok) return { ok: false };

  const existing = auth.servers.find(s => s.url === url && s.username === username);
  let serverId: string;
  if (existing) {
    auth.updateServer(existing.id, { password });
    serverId = existing.id;
  } else {
    serverId = auth.addServer({ name: shortHostFromServerUrl(url), url, username, password });
  }
  const saved = useAuthStore.getState().servers.find(s => s.id === serverId);
  if (!saved) return { ok: false };
  try {
    await admitSuccessfulPingForProfile(saved, url, ping);
  } catch {
    return { ok: false };
  }
  const identity = { type: ping.type, serverVersion: ping.serverVersion, openSubsonic: ping.openSubsonic };
  useAuthStore.getState().setSubsonicServerIdentity(serverId, identity);
  scheduleInstantMixProbeForServer(serverId, url, username, password, identity);
  void syncServerHttpContextForProfile(saved);
  useAuthStore.getState().setActiveServer(serverId);
  useAuthStore.getState().setLoggedIn(true);
  return { ok: true };
}

/** An album's tracks, local index first (`resolveAlbum`), in the shape the TV queue needs. */
async function albumTracks(args: Args) {
  const serverId = String(args.serverId ?? useAuthStore.getState().activeServerId ?? '');
  const resolved = await resolveAlbum(serverId, String(args.albumId ?? ''));
  return (resolved?.songs ?? []).map(song => ({
    id: song.id,
    title: song.title,
    artist: song.artist ?? '',
    album: song.album ?? '',
    albumId: song.albumId ?? null,
    coverArt: song.coverArt ?? null,
    duration: song.duration ?? 0,
    suffix: song.suffix ?? null,
  }));
}

const handlers: Record<string, (args: Args) => unknown> = {
  state: () => snapshot(),
  login,
  albumTracks,
};

export function installTvNativeBridge(): () => void {
  const host = window.PsysonicTvNative;
  if (!host) return () => {};
  window.__psysonicTv = {
    call(id, name, argsJson) {
      void (async () => {
        let answer: unknown;
        try {
          const handler = handlers[name];
          if (!handler) throw new Error(`unknown call: ${name}`);
          answer = { ok: true, value: await handler(JSON.parse(argsJson || '{}') as Args) };
        } catch (error) {
          answer = { ok: false, error: String(error instanceof Error ? error.message : error) };
        }
        host.reply(id, JSON.stringify(answer));
      })();
    },
  };
  // The TV screens follow sign-in and migration changes without asking.
  const push = () => host.changed(JSON.stringify(snapshot()));
  const stopAuth = useAuthStore.subscribe(push);
  const stopMigration = useMigrationStore.subscribe(push);
  push();
  return () => {
    stopAuth();
    stopMigration();
    delete window.__psysonicTv;
  };
}
