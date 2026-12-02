import { create } from 'zustand';

export const useCastCover = create<{ contentId?: string; url?: string }>(() => ({}));
