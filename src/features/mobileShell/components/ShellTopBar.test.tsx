import { useState } from 'react';
import { beforeEach, describe, expect, it, vi } from 'vitest';
import { fireEvent, screen } from '@testing-library/react';
import { Route, Routes } from 'react-router';
import { renderWithProviders } from '@/test/helpers/renderWithProviders';
import { resetAllStores } from '@/test/helpers/storeReset';
import { makeInitialOrbitState, ORBIT_DEFAULT_SETTINGS } from '@/features/orbit/api/orbit';
import { useOrbitStore } from '@/features/orbit';
import { OPEN_SEARCH_EVENT } from '@/lib/dom/openSearch';
import ShellTopBar from './ShellTopBar';

function session(role: 'host' | 'guest', guestSuggestions: number) {
  const base = makeInitialOrbitState({ sid: 'sess', host: 'host', name: 'Room' });
  const queue = Array.from({ length: guestSuggestions }, (_, i) => ({ trackId: `g${i}`, addedBy: 'guest1', addedAt: i }));
  useOrbitStore.setState({ role, phase: 'active', state: { ...base, queue, settings: { ...ORBIT_DEFAULT_SETTINGS, autoApprove: false } } });
}

function renderBar(over: { queueOpen?: boolean; onToggleQueue?: () => void; route?: string } = {}) {
  const onToggleQueue = over.onToggleQueue ?? vi.fn();
  renderWithProviders(
    <Routes>
      <Route path="*" element={(
        <ShellTopBar
          serverName="Home server"
          connStatus="connected"
          isLan={false}
          queueOpen={over.queueOpen ?? false}
          onToggleQueue={onToggleQueue}
        />
      )} />
    </Routes>,
    { route: over.route ?? '/' },
  );
  return { onToggleQueue };
}

const orbitButton = () => screen.getByRole('button', { name: /Orbit/ });

/** The top bar with a queue it opens, and a close button standing in for the queue's own. */
function BarWithQueue() {
  const [open, setOpen] = useState(false);
  return (
    <>
      <ShellTopBar
        serverName="Home server"
        connStatus="connected"
        isLan={false}
        queueOpen={open}
        onToggleQueue={() => setOpen(o => !o)}
      />
      {open && <button type="button" onClick={() => setOpen(false)}>Close the queue</button>}
    </>
  );
}

describe('ShellTopBar', () => {
  beforeEach(() => resetAllStores());

  it('the search field opens the search overlay', () => {
    const opened = vi.fn();
    window.addEventListener(OPEN_SEARCH_EVENT, opened);
    renderBar();
    fireEvent.click(screen.getByRole('button', { name: 'Search' }));
    expect(opened).toHaveBeenCalledOnce();
    window.removeEventListener(OPEN_SEARCH_EVENT, opened);
  });

  it('carries the Mainstage header buttons: server chip and profile', () => {
    renderBar();
    expect(screen.getByRole('button', { name: /Home server/ })).toBeInTheDocument();
    expect(document.querySelector('.mobile-shell-topbar .mobile-server-chip')).not.toBeNull();
  });

  it('the queue button gets the focus back when the queue closes', () => {
    renderWithProviders(<BarWithQueue />);
    fireEvent.click(screen.getByRole('button', { name: 'Toggle Queue' }));
    expect(screen.queryByRole('button', { name: 'Toggle Queue' })).toBeNull();
    const close = screen.getByRole('button', { name: 'Close the queue' });
    close.focus();
    fireEvent.click(close);
    expect(screen.getByRole('button', { name: 'Toggle Queue' })).toHaveFocus();
  });

  it('the Orbit button leads to the room and marks it while you are there', () => {
    renderBar({ route: '/orbit' });
    expect(orbitButton()).toHaveAttribute('aria-current', 'page');
  });

  it('the Orbit button is not marked elsewhere', () => {
    renderBar({ route: '/albums' });
    expect(orbitButton()).not.toHaveAttribute('aria-current');
  });

  it('a running session shows the live dot', () => {
    session('guest', 2);
    renderBar();
    expect(orbitButton().querySelector('.mobile-tabbar__live-dot')).not.toBeNull();
    expect(orbitButton().querySelector('.mobile-tabbar__badge')).toBeNull();
  });

  it('the host sees how many suggestions wait, VoiceOver too', () => {
    session('host', 3);
    renderBar();
    expect(orbitButton().querySelector('.mobile-tabbar__badge')?.textContent).toBe('3');
    expect(orbitButton()).toHaveTextContent('3 Pending approvals');
  });

  it('the queue button shows while the queue is closed and opens it', () => {
    const { onToggleQueue } = renderBar({ queueOpen: false });
    fireEvent.click(screen.getByRole('button', { name: 'Toggle Queue' }));
    expect(onToggleQueue).toHaveBeenCalledOnce();
  });

  it('no queue button while the queue is open: the queue has its own Close', () => {
    renderBar({ queueOpen: true });
    expect(screen.queryByRole('button', { name: 'Toggle Queue' })).toBeNull();
  });
});
