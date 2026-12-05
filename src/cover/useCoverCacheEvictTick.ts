import { useEffect } from 'react';
import { commands } from '@/generated/bindings';

/** Each tick walks the cover folder (~18k files for 4.6k albums), so not too often. */
const EVICT_TICK_MS = 10 * 60_000;

/** LRU eviction when cover disk cache crosses high watermark (spec §2.3). */
export function useCoverCacheEvictTick(enabled = true): void {
  useEffect(() => {
    if (!enabled) return;
    const tick = () => {
      void commands.coverCacheEvictTick().catch(() => {});
    };
    tick();
    const id = window.setInterval(tick, EVICT_TICK_MS);
    return () => window.clearInterval(id);
  }, [enabled]);
}
