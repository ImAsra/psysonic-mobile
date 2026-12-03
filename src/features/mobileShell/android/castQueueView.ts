import { create } from 'zustand';
import type { Track } from '@/lib/media/trackTypes';

type CastQueueView = { tracks: readonly Track[]; index: number; playIndex: (index: number) => void };

export const useCastQueueView = create<{ queue: CastQueueView | null }>(() => ({ queue: null }));

/** Shuffle and repeat of the Cast queue; kept here so they survive closing the player. */
export const useCastModes = create<{ shuffle: boolean; repeat: 0 | 1 | 2 }>(() => ({ shuffle: false, repeat: 0 }));
