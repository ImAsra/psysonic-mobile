import { create } from 'zustand';
import type { Track } from '@/lib/media/trackTypes';

type CastQueueView = { tracks: readonly Track[]; index: number; playIndex: (index: number) => void };

export const useCastQueueView = create<{ queue: CastQueueView | null }>(() => ({ queue: null }));
