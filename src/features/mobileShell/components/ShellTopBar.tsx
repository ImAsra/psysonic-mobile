import { useEffect, useRef } from 'react';
import { useLocation, useNavigate } from 'react-router';
import { useTranslation } from 'react-i18next';
import { Orbit as OrbitIcon, PanelRight, Search } from 'lucide-react';
import { requestOpenSearch } from '@/lib/dom/openSearch';
import { useOrbitPendingApprovalCount, useOrbitStore } from '@/features/orbit';
import MobileHeaderActions, { type MobileHeaderActionsProps } from '@/features/mobileShell/components/MobileHeaderActions';
import { activeMobileTab } from '@/features/mobileShell/utils/mobileTabs';

interface Props extends MobileHeaderActionsProps {
  /** The queue button: shown while the queue is closed, as in the desktop header. */
  queueOpen: boolean;
  onToggleQueue: () => void;
}

/**
 * The top bar of the sidebar layouts (medium and wide), the desktop header's place: the
 * search field, the server chip and the round buttons of the phone's Mainstage header, the
 * Orbit room (a tab on the phone) and the queue button.
 */
export default function ShellTopBar({ queueOpen, onToggleQueue, ...actions }: Props) {
  const { t } = useTranslation();
  const navigate = useNavigate();
  const { pathname } = useLocation();
  const orbitLive = useOrbitStore(s => s.role !== null && s.phase === 'active');
  // Host: guest suggestions waiting for approval, shown on the button wherever you are.
  const pendingApprovals = useOrbitPendingApprovalCount();
  const orbitActive = activeMobileTab(pathname) === 'orbit';
  // The queue button is gone while the queue is open; when it closes, the focus comes back
  // here instead of falling to the start of the page.
  const queueButtonRef = useRef<HTMLButtonElement>(null);
  const queueWasOpen = useRef(queueOpen);
  useEffect(() => {
    if (queueWasOpen.current && !queueOpen) queueButtonRef.current?.focus();
    queueWasOpen.current = queueOpen;
  }, [queueOpen]);

  return (
    <header className="mobile-shell-topbar">
      <button type="button" className="mobile-search-field mobile-shell-topbar__search" onClick={() => requestOpenSearch()}>
        <Search size={18} aria-hidden="true" />
        <span>{t('search.title')}</span>
      </button>
      <span className="mobile-mainstage-header__spacer" />
      <MobileHeaderActions {...actions}>
        <button
          type="button"
          className={`mobile-round-btn mobile-shell-topbar__orbit${orbitLive ? ' is-live' : ''}`}
          aria-label={t('orbit.triggerLabel')}
          aria-current={orbitActive ? 'page' : undefined}
          onClick={() => navigate('/orbit')}
        >
          <OrbitIcon size={21} strokeWidth={1.8} aria-hidden="true" />
          {/* A session is running: the button leads to its room. */}
          {orbitLive && (pendingApprovals > 0 ? (
            <>
              <span className="mobile-tabbar__badge" aria-hidden="true">{pendingApprovals > 99 ? '99+' : pendingApprovals}</span>
              <span className="mobile-visually-hidden">{`${pendingApprovals} ${t('orbit.approvalTitle')}`}</span>
            </>
          ) : (
            <>
              <span className="mobile-tabbar__live-dot" aria-hidden="true" />
              <span className="mobile-visually-hidden">{t('orbit.guestLive')}</span>
            </>
          ))}
        </button>
      </MobileHeaderActions>
      {!queueOpen && (
        <button
          ref={queueButtonRef}
          type="button"
          className="mobile-round-btn mobile-shell-topbar__queue"
          aria-label={t('player.toggleQueue')}
          onClick={onToggleQueue}
        >
          <PanelRight size={21} strokeWidth={1.8} aria-hidden="true" />
        </button>
      )}
    </header>
  );
}
