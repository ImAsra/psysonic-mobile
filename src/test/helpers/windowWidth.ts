/**
 * A window whose width the test sets: `(min-width: Npx)` media queries answer from it and
 * fire `change` when it moves across their line (unfolding a foldable, turning a tablet).
 * Other queries never match. `restore()` puts the setup's `matchMedia` back.
 */
export function fakeWindowWidth(initial: number) {
  let width = initial;
  const lists: Array<{ min: number | null; matches: boolean; listeners: Set<() => void> }> = [];
  const original = window.matchMedia;
  window.matchMedia = ((query: string) => {
    const found = /min-width:\s*(\d+)px/.exec(query);
    const min = found ? Number(found[1]) : null;
    const entry = { min, matches: min !== null && width >= min, listeners: new Set<() => void>() };
    lists.push(entry);
    return {
      media: query,
      get matches() { return entry.matches; },
      onchange: null,
      addEventListener: (_: string, cb: () => void) => entry.listeners.add(cb),
      removeEventListener: (_: string, cb: () => void) => entry.listeners.delete(cb),
      addListener: (cb: () => void) => entry.listeners.add(cb),
      removeListener: (cb: () => void) => entry.listeners.delete(cb),
      dispatchEvent: () => false,
    } as unknown as MediaQueryList;
  }) as typeof window.matchMedia;
  return {
    resize(next: number) {
      width = next;
      for (const entry of lists) {
        const matches = entry.min !== null && width >= entry.min;
        if (matches === entry.matches) continue;
        entry.matches = matches;
        entry.listeners.forEach(cb => cb());
      }
    },
    restore() { window.matchMedia = original; },
  };
}
