import { create } from 'zustand';
import { buildCoverArtUrl, buildCoverArtUrlForServer } from '@/lib/api/subsonicStreamUrl';
import { findServerByIdOrIndexKey } from '@/lib/server/serverLookup';
import { connectBaseUrlForServer } from '@/lib/server/serverEndpoint';

export const useCastCover = create<{ contentId?: string; url?: string }>(() => ({}));

/** Large enough for a TV screen; the app's largest cover tier. */
export const RECEIVER_COVER_PX = 2000;

/**
 * Cover URL the Cast receiver loads itself, from the same server address as the stream
 * (the receiver already reaches it for the audio).
 */
export function receiverCoverUrl(serverId: string | undefined, coverArt: string | undefined): string {
  if (!coverArt) return '';
  const server = serverId ? findServerByIdOrIndexKey(serverId) : undefined;
  // Same fallback as the stream URL: the active server.
  if (!server) return buildCoverArtUrl(coverArt, RECEIVER_COVER_PX);
  return buildCoverArtUrlForServer(connectBaseUrlForServer(server), server.username, server.password, coverArt, RECEIVER_COVER_PX);
}
