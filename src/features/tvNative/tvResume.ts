import { canonicalQueueServerKey } from '@/lib/server/serverIndexKey';
import { isPrivateModeActive } from '@/features/privateMode';
import { useResumePointsStore, type ResumePoint } from '@/features/resume';

/**
 * Android TV build only: "continue listening" for the native queue. The TV player keeps its
 * queue in Kotlin, so desktop's resume tracker never sees it; the player reports where a list
 * stands and these write the same store the desktop rail reads (`resumePointsStore`).
 */

type Args = Record<string, unknown>;

type ResumeKind = ResumePoint['kind'];

function kindOf(value: unknown): ResumeKind | null {
  return value === 'album' || value === 'playlist' ? value : null;
}

function text(value: unknown): string {
  return typeof value === 'string' ? value : '';
}

function num(value: unknown): number {
  const n = Number(value);
  return Number.isFinite(n) ? n : 0;
}

/** Writes where a list stands. Private mode records no listening, as on desktop. */
export function tvResumeSave(args: Args): boolean {
  const kind = kindOf(args.kind);
  const id = text(args.id);
  const serverId = text(args.serverId);
  const trackId = text(args.trackId);
  if (!kind || !id || !serverId || !trackId || isPrivateModeActive()) return false;
  const albumId = text(args.albumId) || undefined;
  const coverArt = text(args.coverArt) || undefined;
  useResumePointsStore.getState().savePoint({
    kind,
    id,
    serverId,
    serverKey: canonicalQueueServerKey(serverId),
    name: text(args.name),
    trackId,
    trackIndex: Math.max(0, Math.floor(num(args.trackIndex))),
    trackCount: Math.max(0, Math.floor(num(args.trackCount))),
    positionSec: Math.max(0, num(args.positionSec)),
    durationSec: Math.max(0, num(args.durationSec)),
    cover: { albumId, coverArt },
    updatedAt: Date.now(),
  });
  return true;
}

/** Drops a list's point (it ran out, or the user removed it). */
export function tvResumeRemove(args: Args): boolean {
  const kind = kindOf(args.kind);
  const id = text(args.id);
  const serverId = text(args.serverId);
  if (!kind || !id || !serverId) return false;
  useResumePointsStore.getState().removePoint({ kind, id, serverKey: canonicalQueueServerKey(serverId) });
  return true;
}

/** The server's points, newest first, as the start page's "continue listening" row shows them. */
export function tvResumePoints(args: Args) {
  const serverKey = canonicalQueueServerKey(text(args.serverId));
  return useResumePointsStore.getState().points
    .filter(point => point.serverKey === serverKey)
    .sort((a, b) => b.updatedAt - a.updatedAt)
    .map(point => ({
      kind: point.kind,
      id: point.id,
      name: point.name,
      trackId: point.trackId,
      trackIndex: point.trackIndex,
      trackCount: point.trackCount,
      positionSec: point.positionSec,
      durationSec: point.durationSec,
      coverArt: point.cover.coverArt ?? point.cover.albumId ?? null,
    }));
}
