import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest';

// Desktop window/webview hooks still run in the touch shell; jsdom has no Tauri
// window. Every method is an async no-op (listeners return an unlisten no-op).
const tauriHandle = vi.hoisted(() => new Proxy({}, {
  get: () => async () => () => {},
}));
vi.mock('@tauri-apps/api/window', async importOriginal => ({
  ...(await importOriginal<typeof import('@tauri-apps/api/window')>()),
  getCurrentWindow: () => tauriHandle,
}));
const setZoom = vi.hoisted(() => vi.fn(async () => {}));
vi.mock('@tauri-apps/api/webview', async importOriginal => ({
  ...(await importOriginal<typeof import('@tauri-apps/api/webview')>()),
  getCurrentWebview: () => new Proxy({}, {
    get: (_target, key) => (key === 'setZoom' ? setZoom : async () => () => {}),
  }),
}));
import { act, fireEvent, screen, within } from '@testing-library/react';
import { renderWithProviders } from '@/test/helpers/renderWithProviders';
import { resetAllStores } from '@/test/helpers/storeReset';
import { makeServer, makeTrack, seedQueue } from '@/test/helpers/factories';
import { onInvoke, registerDefaultCoverInvokeHandlers } from '@/test/mocks/tauri';
import { useFontStore } from '@/store/fontStore';
import { useHelpModalStore, useOrbitAccountPickerStore } from '@/features/orbit';
import { usePlayerStore } from '@/features/playback';
import { useHubStore } from '@/features/hub';
import { resetShellLayoutQueriesForTests } from '@/features/mobileShell/hooks/useShellLayout';
import { fakeWindowWidth } from '@/test/helpers/windowWidth';
import { AppShell } from './AppShell';

describe('AppShell in the touch shell build', () => {
  beforeEach(() => {
    resetAllStores();
    registerDefaultCoverInvokeHandlers();
    onInvoke('library_cover_backfill_set_ui_priority', () => undefined);
  });

  it('renders the touch chrome instead of sidebar, header and player bar', async () => {
    seedQueue([makeTrack({ title: 'Song', artist: 'Band' })]);
    const { container } = renderWithProviders(<AppShell />, { route: '/' });
    await act(async () => { await Promise.resolve(); });

    const shell = container.querySelector('.app-shell') as HTMLElement;
    expect(shell).toHaveAttribute('data-mobile-app');
    expect(document.documentElement).toHaveAttribute('data-mobile-app', 'true');

    expect(container.querySelector('.mobile-tabbar')).not.toBeNull();
    expect(container.querySelector('.mobile-miniplayer')).toHaveTextContent('Song');
    expect(container.querySelector('.mobile-mainstage-header')).not.toBeNull();

    expect(container.querySelector('.sidebar')).toBeNull();
    expect(container.querySelector('.content-header')).toBeNull();
    expect(container.querySelector('.player-bar')).toBeNull();
    expect(container.querySelector('.bottom-nav')).toBeNull();
  });

  it('hides tab bar and mini player behind the full-screen player', async () => {
    seedQueue([makeTrack({ title: 'Song' })]);
    const { container } = renderWithProviders(<AppShell />, { route: '/now-playing' });
    await act(async () => { await Promise.resolve(); });
    expect(container.querySelector('.mobile-player')).not.toBeNull();
    expect(container.querySelector('.mobile-tabbar')).toBeNull();
    expect(container.querySelector('.mobile-miniplayer')).toBeNull();
    expect(screen.getAllByText('Song').length).toBeGreaterThan(0);
  });

  it('sub-pages get the back button', async () => {
    const { container } = renderWithProviders(<AppShell />, { route: '/settings' });
    await act(async () => { await Promise.resolve(); });
    expect(container.querySelector('.mobile-back-bar')).not.toBeNull();
    expect(container.querySelector('.mobile-mainstage-header')).toBeNull();
  });

  it('leaves the long-press menu to text fields so Android can offer Paste', async () => {
    const { container } = renderWithProviders(<AppShell />, { route: '/' });
    await act(async () => { await Promise.resolve(); });
    const host = container.querySelector('.main-content') as HTMLElement;
    const longPress = (el: Element) => {
      const e = new MouseEvent('contextmenu', { bubbles: true, cancelable: true });
      el.dispatchEvent(e);
      return e.defaultPrevented;
    };
    const field = (html: string) => {
      const wrap = document.createElement('div');
      wrap.innerHTML = html;
      host.appendChild(wrap);
      return wrap.firstElementChild as Element;
    };

    expect(longPress(field('<input type="password">'))).toBe(false);
    expect(longPress(field('<textarea></textarea>'))).toBe(false);
    expect(longPress(field('<div contenteditable="true"><b>note</b></div>').firstElementChild!)).toBe(false);
    // Everything else still drops the WebView's menu: the shell opens its own.
    expect(longPress(field('<span>Album</span>'))).toBe(true);
    expect(longPress(field('<div contenteditable="false">x</div>'))).toBe(true);
  });

  it('does not zoom the web view with a desktop interface scale', async () => {
    useFontStore.setState({ uiScale: 1.25 });
    setZoom.mockClear();
    renderWithProviders(<AppShell />, { route: '/' });
    await act(async () => { await Promise.resolve(); });
    expect(setZoom).not.toHaveBeenCalled();
  });

  it('opens the Orbit help as a touch sheet, not the desktop modal', async () => {
    renderWithProviders(<AppShell />, { route: '/' });
    await act(async () => { useHelpModalStore.getState().open(); });
    expect(document.querySelector('.mobile-sheet--orbit-help')).not.toBeNull();
    expect(document.querySelector('.orbit-help-modal')).toBeNull();
  });

  it('asks for the account as a touch sheet, not the desktop modal', async () => {
    renderWithProviders(<AppShell />, { route: '/' });
    await act(async () => { void useOrbitAccountPickerStore.getState().request([makeServer({ id: 'a' }), makeServer({ id: 'b' })]); });
    expect(document.querySelector('.mobile-sheet--orbit-form')).not.toBeNull();
    expect(document.querySelector('.orbit-account-picker')).toBeNull();
    act(() => { useOrbitAccountPickerStore.getState().cancel(); });
  });
});

describe('AppShell in the touch shell on tablets and foldables', () => {
  let win: ReturnType<typeof fakeWindowWidth> | null = null;

  beforeEach(() => {
    resetAllStores();
    resetShellLayoutQueriesForTests();
    registerDefaultCoverInvokeHandlers();
    onInvoke('library_cover_backfill_set_ui_priority', () => undefined);
  });
  afterEach(() => {
    win?.restore();
    win = null;
    resetShellLayoutQueriesForTests();
    useHubStore.setState({ enabled: false, url: '', token: '' });
  });

  async function renderAt(width: number, route = '/') {
    win = fakeWindowWidth(width);
    const view = renderWithProviders(<AppShell />, { route });
    await act(async () => { await Promise.resolve(); });
    return { ...view, shell: view.container.querySelector('.app-shell') as HTMLElement };
  }

  it('wide (iPad in landscape): sidebar, top bar, queue column and the desktop player bar', async () => {
    seedQueue([makeTrack({ title: 'Song' })]);
    usePlayerStore.setState({ isQueueVisible: true });
    const { container, shell } = await renderAt(1194);

    expect(shell).toHaveAttribute('data-layout', 'wide');
    // The desktop's small-window rules stay off: the parts keep their desktop look.
    expect(shell).not.toHaveAttribute('data-mobile');
    expect(shell.style.getPropertyValue('--queue-width')).toBe('340px');

    expect(container.querySelector('.sidebar')).not.toBeNull();
    expect(container.querySelector('.sidebar')).not.toHaveClass('collapsed');
    expect(container.querySelector('.mobile-shell-topbar')).not.toBeNull();
    expect(container.querySelector('.mobile-shell-queue--column')).not.toBeNull();
    expect(container.querySelector('.player-bar')).toHaveTextContent('Song');

    expect(container.querySelector('.mobile-tabbar')).toBeNull();
    expect(container.querySelector('.mobile-miniplayer')).toBeNull();
    // The Mainstage keeps its title, the top bar carries the header buttons.
    expect(container.querySelector('.mobile-mainstage-header')).not.toBeNull();
    expect(container.querySelector('.mobile-mainstage-header .mobile-server-chip')).toBeNull();
  });

  it('wide: the queue column closes and the top bar brings it back', async () => {
    usePlayerStore.setState({ isQueueVisible: false });
    const { container, shell } = await renderAt(1194);
    expect(container.querySelector('.mobile-shell-queue--column')).toBeNull();
    expect(shell.style.getPropertyValue('--queue-width')).toBe('0px');
    fireEvent.click(screen.getByRole('button', { name: 'Toggle Queue' }));
    expect(container.querySelector('.mobile-shell-queue--column')).not.toBeNull();
  });

  it('medium (unfolded foldable, iPad upright): the collapsed sidebar, queue as a drawer', async () => {
    usePlayerStore.setState({ isQueueVisible: true });
    const { container, shell } = await renderAt(834);

    expect(shell).toHaveAttribute('data-layout', 'medium');
    expect(shell.style.getPropertyValue('--sidebar-width')).toBe('72px');
    expect(container.querySelector('.sidebar.collapsed')).not.toBeNull();
    // The column setting does not open the drawer at the start.
    expect(screen.queryByRole('dialog', { name: 'Queue' })).toBeNull();
    expect(shell.style.getPropertyValue('--queue-width')).toBe('0px');

    fireEvent.click(screen.getByRole('button', { name: 'Toggle Queue' }));
    expect(screen.getByRole('dialog', { name: 'Queue' })).toBeInTheDocument();
  });

  it('a page the sidebar opens has no back bar; the phone keeps it', async () => {
    const tablet = await renderAt(834, '/favorites');
    expect(tablet.container.querySelector('.mobile-back-bar')).toBeNull();
    tablet.unmount();
    win?.restore();
    resetShellLayoutQueriesForTests();

    const phone = await renderAt(390, '/favorites');
    expect(phone.container.querySelector('.mobile-back-bar')).not.toBeNull();
  });

  it('the full-screen player still covers everything', async () => {
    seedQueue([makeTrack({ title: 'Song' })]);
    const { container, shell } = await renderAt(1194, '/now-playing');
    expect(container.querySelector('.mobile-player')).not.toBeNull();
    expect(shell.style.getPropertyValue('--sidebar-width')).toBe('');
    expect(container.querySelector('.sidebar')).toBeNull();
    expect(container.querySelector('.player-bar')).toBeNull();
    expect(container.querySelector('.mobile-shell-topbar')).toBeNull();
  });

  it('unfolding switches the layout without a reload: the page stays, playback goes on', async () => {
    seedQueue([makeTrack({ title: 'Song' })]);
    usePlayerStore.setState({ isPlaying: true });
    const { container } = await renderAt(390);
    const page = container.querySelector('.main-content');
    expect(container.querySelector('.mobile-tabbar')).not.toBeNull();

    act(() => win!.resize(707));
    expect(container.querySelector('.app-shell')).toHaveAttribute('data-layout', 'medium');
    expect(container.querySelector('.sidebar.collapsed')).not.toBeNull();
    expect(container.querySelector('.mobile-tabbar')).toBeNull();
    // Same element: the page was not mounted anew.
    expect(container.querySelector('.main-content')).toBe(page);
    expect(usePlayerStore.getState().isPlaying).toBe(true);
    expect(usePlayerStore.getState().currentTrack?.title).toBe('Song');

    act(() => win!.resize(390));
    expect(container.querySelector('.app-shell')).toHaveAttribute('data-mobile');
    expect(container.querySelector('.sidebar')).toBeNull();
    expect(container.querySelector('.main-content')).toBe(page);
  });

  // Every width the sidebar layouts take: both ends of medium (a narrow Split View, an
  // unfolded foldable, an iPad upright) and wide (an iPad sideways, the largest iPad).
  it.each([
    ['medium', 600], ['medium', 674], ['medium', 744], ['medium', 834], ['medium', 1023],
    ['wide', 1024], ['wide', 1194], ['wide', 1366],
  ])(
    '%s at %i px: with a hub set up, its button sits right in the player bar, not behind "…"',
    async (layout, width) => {
      seedQueue([makeTrack({ title: 'Song' })]);
      useHubStore.setState({ enabled: true, url: 'https://hub.test', token: 'tok' });
      const { container, shell } = await renderAt(width);
      expect(shell).toHaveAttribute('data-layout', layout);
      const bar = container.querySelector('.player-bar') as HTMLElement;
      expect(within(bar).getByRole('button', { name: 'Play on a device' })).toBeInTheDocument();
      expect(document.querySelector('.player-overflow-menu')).toBeNull();
    },
  );

  it('folded (phone layout): the hub button sits in the mini player, as on the phone', async () => {
    seedQueue([makeTrack({ title: 'Song' })]);
    useHubStore.setState({ enabled: true, url: 'https://hub.test', token: 'tok' });
    const { container, shell } = await renderAt(344);
    expect(shell).toHaveAttribute('data-layout', 'narrow');
    const mini = container.querySelector('.mobile-miniplayer') as HTMLElement;
    expect(within(mini).getByRole('button', { name: 'Play on a device' })).toBeInTheDocument();
  });

  it('without a hub the player bar has no hub button', async () => {
    seedQueue([makeTrack({ title: 'Song' })]);
    const { container } = await renderAt(834);
    const bar = container.querySelector('.player-bar') as HTMLElement;
    expect(within(bar).queryByRole('button', { name: 'Play on a device' })).toBeNull();
  });

  it('while a cast receiver plays, the touch bar stands in for the player bar', async () => {
    window.PsysonicGoogleCast = {
      getState: () => JSON.stringify({ status: 'connected', deviceName: 'Receiver' }),
      select: () => {}, load: () => {}, control: () => {}, refresh: () => {}, scan: () => {}, endSession: () => {},
    };
    try {
      seedQueue([makeTrack({ title: 'Song' })]);
      const { container } = await renderAt(1194);
      expect(container.querySelector('.player-bar')).toBeNull();
      expect(container.querySelector('.mobile-miniplayer')).not.toBeNull();
      expect(container.querySelector('.sidebar')).not.toBeNull();
      // The hub button stays at hand while casting: the touch bar carries it.
      act(() => useHubStore.setState({ enabled: true, url: 'https://hub.test', token: 'tok' }));
      const mini = container.querySelector('.mobile-miniplayer') as HTMLElement;
      expect(within(mini).getByRole('button', { name: 'Play on a device' })).toBeInTheDocument();
    } finally {
      delete window.PsysonicGoogleCast;
    }
  });
});
