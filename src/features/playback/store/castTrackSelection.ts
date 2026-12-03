import type { Track } from '@/lib/media/trackTypes';

type Selection = (track: Track, queue?: Track[], index?: number) => boolean;
let handler: Selection | undefined;

export function registerCastTrackSelection(select: Selection) {
  handler = select;
  return () => { if (handler === select) handler = undefined; };
}

export function selectCastTrack(track: Track, queue?: Track[], index?: number) {
  return handler?.(track, queue, index) ?? false;
}

type QueueAdd = (tracks: Track[], mode: 'next' | 'end') => boolean;
let queueAddHandler: QueueAdd | undefined;

export function registerCastQueueAdd(handler: QueueAdd) {
  queueAddHandler = handler;
  return () => { if (queueAddHandler === handler) queueAddHandler = undefined; };
}

export function addToCastQueue(tracks: Track[], mode: 'next' | 'end') {
  return queueAddHandler?.(tracks, mode) ?? false;
}
