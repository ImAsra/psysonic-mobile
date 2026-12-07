import { afterEach, describe, expect, it, vi } from 'vitest';
import { isTouchSidebarRoot } from './sidebarRoutes';

afterEach(() => {
  vi.doUnmock('@/config/navItems');
  vi.resetModules();
});

describe('sidebarRoutes module graph', () => {
  // The bundler puts this module in the touch shell's chunk, which other chunks import in a
  // cycle. Pulling in the nav items there (an object of icon components, built when the module
  // runs) left one icon undefined in the release bundle, and the sidebar stopped rendering.
  it('needs only the route data, not the nav items with their icons', async () => {
    vi.resetModules();
    vi.doMock('@/config/navItems', () => {
      throw new Error('sidebarRoutes must not import the nav items');
    });
    const routes = await import('./sidebarRoutes');
    expect(routes.isTouchSidebarRoot('/albums')).toBe(true);
  });
});

describe('isTouchSidebarRoot', () => {
  it('counts the pages the sidebar and the top bar open', () => {
    for (const route of ['/', '/albums', '/artists', '/genres', '/playlists', '/favorites', '/settings', '/orbit', '/offline']) {
      expect(isTouchSidebarRoot(route)).toBe(true);
    }
  });

  it('leaves detail pages and the phone-only Library hub out', () => {
    for (const route of ['/album/a1', '/artist/x', '/playlists/p1', '/genres/rock', '/library']) {
      expect(isTouchSidebarRoot(route)).toBe(false);
    }
  });

  it('leaves out the pages the touch sidebar does not show', () => {
    for (const route of ['/statistics', '/help', '/device-sync', '/burn']) {
      expect(isTouchSidebarRoot(route)).toBe(false);
    }
  });
});
