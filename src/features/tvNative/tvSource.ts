import { useAuthStore } from '@/store/authStore';
import { getMusicFoldersForServer } from '@/lib/api/subsonicLibrary';
import { librarySelectionForServer } from '@/lib/api/subsonicClient';
import { serverListDisplayLabel } from '@/lib/server/serverDisplayName';
import { deriveLibraryBrowseServerIdsWithFallback } from '@/lib/library/libraryBrowseScope';

/**
 * Android TV build only: which servers and libraries the TV browses — the phone's source
 * sheet (`MobileSourceSheet`) on the same store, so phone, desktop and TV agree on it.
 * The libraries are fetched here, since the TV does not mount the shell that discovers them
 * on desktop and phone.
 */

type Args = Record<string, unknown>;

export type TvSourceGroup = {
  serverId: string;
  serverLabel: string;
  folders: { id: string; name: string }[];
  /** Picked libraries; empty = all of them. */
  selected: string[];
  /** What the screens filter by (every library picked one by one collapses to all). */
  scope: string[];
};

export type TvSourceState = {
  activeServerId: string;
  servers: { id: string; label: string; included: boolean }[];
  /** One per browsed server, the active one first. */
  groups: TvSourceGroup[];
};

function browsedServerIds(): string[] {
  const auth = useAuthStore.getState();
  return deriveLibraryBrowseServerIdsWithFallback({
    servers: auth.servers,
    activeServerId: auth.activeServerId,
    libraryBrowseServerIds: auth.libraryBrowseServerIds,
  });
}

/** The servers the TV browses, the active one first (search, favorites, playlists mix them). */
export function tvBrowsedServerIds(): string[] {
  const active = useAuthStore.getState().activeServerId;
  const ids = browsedServerIds();
  return active && ids.includes(active) ? [active, ...ids.filter(id => id !== active)] : ids;
}

function snapshot(): TvSourceState | null {
  const auth = useAuthStore.getState();
  const active = auth.activeServerId;
  if (!active || !auth.servers.some(s => s.id === active)) return null;
  const browsed = browsedServerIds();
  const order = [active, ...browsed.filter(id => id !== active)];
  return {
    activeServerId: active,
    servers: auth.servers.map(s => ({ id: s.id, label: serverListDisplayLabel(s, auth.servers), included: browsed.includes(s.id) })),
    groups: order.filter(id => browsed.includes(id)).flatMap(id => {
      const server = auth.servers.find(s => s.id === id);
      if (!server) return [];
      const folders = auth.musicFoldersByServer[id] ?? (id === active ? auth.musicFolders : []) ?? [];
      return [{
        serverId: id,
        serverLabel: serverListDisplayLabel(server, auth.servers),
        folders: folders.map(f => ({ id: f.id, name: f.name })),
        selected: auth.libraryBrowseSelectionByServer[id] ?? [],
        scope: librarySelectionForServer(id),
      }];
    }),
  };
}

/** The browsed servers' libraries (fetched fresh, the last list kept when a server is away). */
export async function tvSourceState(): Promise<TvSourceState | null> {
  // The active server was switched off earlier (before the TV moved it on by itself).
  const auth = useAuthStore.getState();
  const browsed = browsedServerIds();
  if (auth.activeServerId && browsed.length > 0 && !browsed.includes(auth.activeServerId)) auth.setActiveServer(browsed[0]);
  await Promise.all(browsedServerIds().map(async serverId => {
    const folders = await getMusicFoldersForServer(serverId).catch(() => null);
    if (folders) useAuthStore.getState().setMusicFoldersForServer(serverId, folders);
  }));
  return snapshot();
}

/** Turns one library of a server on or off; the last one cannot go (that would be none). */
export function tvSourceToggle(args: Args): TvSourceState | null {
  const state = snapshot();
  const serverId = String(args.serverId ?? state?.activeServerId ?? '');
  const group = state?.groups.find(g => g.serverId === serverId);
  const id = String(args.libraryId ?? '');
  if (!group || !group.folders.some(f => f.id === id)) return state;
  const all = group.folders.map(f => f.id);
  const on = group.selected.length === 0 ? all : group.selected;
  const next = on.includes(id) ? on.filter(x => x !== id) : [...on, id];
  if (next.length === 0) return state;
  // Every library picked is the same as all of them.
  const keep = next.length === all.length ? [] : all.filter(x => next.includes(x));
  useAuthStore.getState().setLibraryBrowseSelectionForServer(serverId, keep);
  return snapshot();
}

/** All libraries of a server again. */
export function tvSourceAll(args: Args = {}): TvSourceState | null {
  const state = snapshot();
  const serverId = String(args.serverId ?? state?.activeServerId ?? '');
  if (state?.groups.some(g => g.serverId === serverId)) {
    useAuthStore.getState().setLibraryBrowseSelectionForServer(serverId, []);
  }
  return snapshot();
}

/** A server joins or leaves what the TV browses; the last one stays (the store refuses it). */
export async function tvSourceServer(args: Args): Promise<TvSourceState | null> {
  const serverId = String(args.serverId ?? '');
  const included = args.included === true;
  const auth = useAuthStore.getState();
  // Browsing only the active server is kept as "nothing picked": pick it explicitly first,
  // so adding another one browses both instead of switching over.
  if (included && auth.libraryBrowseServerIds.length === 0 && auth.activeServerId && auth.activeServerId !== serverId) {
    auth.setLibraryBrowseServerSelected(auth.activeServerId, true);
  }
  useAuthStore.getState().setLibraryBrowseServerSelected(serverId, included);
  // A server switched off is not the TV's own server any more: the first one still on takes
  // over (playback, the hub's server check and the home page follow the active server).
  const after = useAuthStore.getState();
  if (!included && after.activeServerId === serverId) {
    const next = browsedServerIds().find(id => id !== serverId);
    if (next) after.setActiveServer(next);
  }
  return tvSourceState();
}
