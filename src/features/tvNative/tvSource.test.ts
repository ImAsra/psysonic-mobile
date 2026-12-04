import { beforeEach, describe, expect, it, vi } from 'vitest';
import { useAuthStore } from '@/store/authStore';

const mocks = vi.hoisted(() => ({ folders: vi.fn() }));
vi.mock('@/lib/api/subsonicLibrary', async importOriginal => ({
  ...(await importOriginal<typeof import('@/lib/api/subsonicLibrary')>()),
  getMusicFoldersForServer: mocks.folders,
}));

import { tvSourceAll, tvSourceServer, tvSourceState, tvSourceToggle } from './tvSource';

const folders = [{ id: 'm', name: 'Music' }, { id: 'a', name: 'Audiobooks' }, { id: 's', name: 'Soundtracks' }];
const server = (id: string) => ({ id, name: id, url: `https://${id}.example`, username: 'u', password: 'p' });

describe('tvSource', () => {
  beforeEach(() => {
    mocks.folders.mockReset();
    mocks.folders.mockImplementation(async (id: string) => (id === 'srv' ? folders : [{ id: 'x', name: 'Other' }]));
    useAuthStore.setState({
      servers: [server('srv'), server('two')] as never,
      activeServerId: 'srv',
      libraryBrowseServerIds: [],
      musicFoldersByServer: {},
      libraryBrowseSelectionByServer: {},
      musicLibrarySelectionByServer: {},
      musicLibraryFilterByServer: {},
    });
  });

  it('fetches the libraries and starts with all of them, only the active server browsed', async () => {
    const state = (await tvSourceState())!;
    expect(state.groups.map(g => g.serverId)).toEqual(['srv']);
    expect(state.groups[0].folders.map(f => f.id)).toEqual(['m', 'a', 's']);
    expect(state.groups[0].scope).toEqual([]);
    expect(state.servers.map(s => [s.id, s.included])).toEqual([['srv', true], ['two', false]]);
  });

  it('turning one off narrows the screens to the rest; turning it on again is all', async () => {
    await tvSourceState();
    const off = tvSourceToggle({ serverId: 'srv', libraryId: 's' })!;
    expect(off.groups[0].scope).toEqual(['m', 'a']);
    expect(tvSourceToggle({ serverId: 'srv', libraryId: 's' })!.groups[0].scope).toEqual([]);
  });

  it('the last library stays on; "all" brings every one back', async () => {
    await tvSourceState();
    tvSourceToggle({ serverId: 'srv', libraryId: 'a' });
    tvSourceToggle({ serverId: 'srv', libraryId: 's' });
    expect(tvSourceToggle({ serverId: 'srv', libraryId: 'm' })!.groups[0].selected).toEqual(['m']);
    expect(tvSourceAll({ serverId: 'srv' })!.groups[0].selected).toEqual([]);
  });

  it('adding a second server browses both, the active one first; the last one stays', async () => {
    const both = (await tvSourceServer({ serverId: 'two', included: true }))!;
    expect(both.groups.map(g => g.serverId)).toEqual(['srv', 'two']);
    expect(both.groups[1].folders.map(f => f.id)).toEqual(['x']);
    const one = (await tvSourceServer({ serverId: 'srv', included: false }))!;
    expect(one.groups.map(g => g.serverId)).toEqual(['two']);
    expect((await tvSourceServer({ serverId: 'two', included: false }))!.groups.map(g => g.serverId)).toEqual(['two']);
  });

  it('server away: keeps the last list', async () => {
    await tvSourceState();
    mocks.folders.mockRejectedValueOnce(new Error('offline'));
    expect((await tvSourceState())!.groups[0].folders).toHaveLength(3);
  });
  it('switching the active server off hands its role to the next one still on', async () => {
    await tvSourceServer({ serverId: 'two', included: true });
    await tvSourceServer({ serverId: 'srv', included: false });
    expect(useAuthStore.getState().activeServerId).toBe('two');
  });

  it('an active server that was already off moves on at the next look', async () => {
    useAuthStore.setState({ libraryBrowseServerIds: ['two'] });
    await tvSourceState();
    expect(useAuthStore.getState().activeServerId).toBe('two');
  });
});
