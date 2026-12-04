import { beforeEach, describe, expect, it } from 'vitest';
import { useAuthStore } from '@/store/authStore';
import { useResumePointsStore } from '@/features/resume';
import { usePrivateModeStore } from '@/features/privateMode';
import { tvResumePoints, tvResumeRemove, tvResumeSave } from './tvResume';

const point = {
  serverId: 'srv-1',
  kind: 'album',
  id: 'album-1',
  name: 'Album',
  trackId: 'song-3',
  trackIndex: 2,
  trackCount: 10,
  positionSec: 42.5,
  durationSec: 200,
  albumId: 'album-1',
  coverArt: 'cover-1',
};

describe('tvResume', () => {
  beforeEach(() => {
    useAuthStore.setState({ servers: [] });
    useResumePointsStore.setState({ points: [], session: null });
    usePrivateModeStore.setState({ active: false });
  });

  it('writes a point the start page reads back, newest first', () => {
    expect(tvResumeSave(point)).toBe(true);
    expect(tvResumeSave({ ...point, kind: 'playlist', id: 'pl-1', name: 'Playlist' })).toBe(true);
    const points = tvResumePoints({ serverId: 'srv-1' });
    expect(points.map(p => p.id)).toEqual(['pl-1', 'album-1']);
    expect(points[1]).toMatchObject({ kind: 'album', trackId: 'song-3', trackIndex: 2, positionSec: 42.5, coverArt: 'cover-1' });
  });

  it('a second write for the same list replaces the first', () => {
    tvResumeSave(point);
    tvResumeSave({ ...point, trackId: 'song-4', trackIndex: 3, positionSec: 5 });
    const points = tvResumePoints({ serverId: 'srv-1' });
    expect(points).toHaveLength(1);
    expect(points[0]).toMatchObject({ trackId: 'song-4', positionSec: 5 });
  });

  it('keeps other servers apart and removes a finished list', () => {
    tvResumeSave(point);
    tvResumeSave({ ...point, serverId: 'srv-2' });
    expect(tvResumeRemove({ serverId: 'srv-1', kind: 'album', id: 'album-1' })).toBe(true);
    expect(tvResumePoints({ serverId: 'srv-1' })).toEqual([]);
    expect(tvResumePoints({ serverId: 'srv-2' })).toHaveLength(1);
  });

  it('private mode records nothing', () => {
    usePrivateModeStore.setState({ active: true });
    expect(tvResumeSave(point)).toBe(false);
    expect(useResumePointsStore.getState().points).toEqual([]);
  });

  it('ignores incomplete points', () => {
    expect(tvResumeSave({ ...point, kind: 'radio' })).toBe(false);
    expect(tvResumeSave({ ...point, trackId: '' })).toBe(false);
    expect(useResumePointsStore.getState().points).toEqual([]);
  });
});
