import { afterEach, beforeEach, describe, expect, it } from 'vitest';
import { act } from '@testing-library/react';
import { renderWithProviders } from '@/test/helpers/renderWithProviders';
import { resetAllStores } from '@/test/helpers/storeReset';
import { useSidebarStore } from '@/features/sidebar/store/sidebarStore';
import { useAuthStore } from '@/store/authStore';
import {
  resetActiveServerConnectionSnapshot,
  setActiveServerReachable,
  setConnectionStatus,
} from '@/lib/network/activeServerReachability';
import Sidebar from './Sidebar';

const hrefs = (root: ParentNode) => [...root.querySelectorAll('a[href]')].map(a => a.getAttribute('href'));

async function renderSidebar(isCollapsed: boolean) {
  const view = renderWithProviders(<Sidebar isCollapsed={isCollapsed} />, { route: '/albums' });
  await act(async () => { await Promise.resolve(); });
  return view.container;
}

describe('Sidebar in the touch shell (tablets, unfolded foldables)', () => {
  beforeEach(() => {
    resetAllStores();
    const id = useAuthStore.getState().addServer({ name: 'Home server', url: 'https://x.test', username: 'u', password: 'p' });
    useAuthStore.getState().setActiveServer(id);
    setActiveServerReachable(true);
    setConnectionStatus('connected');
    // Every entry switched on, as a desktop backup might bring them.
    const s = useSidebarStore.getState();
    useSidebarStore.setState({ items: s.items.map(item => ({ ...item, visible: true })) });
  });
  afterEach(() => resetActiveServerConnectionSnapshot());

  it('leaves out the pages the touch shell does not have', async () => {
    const links = hrefs(await renderSidebar(false));
    for (const route of ['/statistics', '/help', '/device-sync', '/burn']) {
      expect(links).not.toContain(route);
    }
  });

  it('keeps Mainstage and Playlists, the phone tabs it replaces', async () => {
    const links = hrefs(await renderSidebar(false));
    expect(links).toContain('/');
    expect(links).toContain('/albums');
    expect(links.some(href => href === '/playlists' || href?.startsWith('/playlist'))).toBe(true);
  });

  it('collapsed: the single P logo at the top, every icon named for VoiceOver and TalkBack', async () => {
    const container = await renderSidebar(true);
    expect(container.querySelector('.sidebar.collapsed')).not.toBeNull();
    expect(container.querySelector('.sidebar-brand svg, .sidebar-brand img')).not.toBeNull();
    const navLinks = [...container.querySelectorAll('.sidebar a.nav-link')];
    expect(navLinks.length).toBeGreaterThan(3);
    for (const link of navLinks) {
      expect(link.getAttribute('aria-label') ?? '').not.toBe('');
    }
  });
});
