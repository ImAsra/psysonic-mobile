import { useCallback, useEffect, useLayoutEffect, useRef, useState } from 'react';
import { useTranslation } from 'react-i18next';
import MobileQueueContent from '@/features/mobileShell/components/MobileQueueContent';
import type { ShellLayout } from '@/features/mobileShell/utils/shellLayout';
import { drawerDragStarts, drawerSwipeCloses } from '@/features/mobileShell/utils/drawerSwipe';

/** How long the drawer takes to slide out; matches the closing transition below. */
const CLOSE_MS = 240;

function reducedMotion(): boolean {
  return typeof window.matchMedia === 'function'
    && window.matchMedia('(prefers-reduced-motion: reduce)').matches;
}

/**
 * The medium layout's queue: too narrow for a column, it slides in from the right over the
 * content. A tap beside it, Escape or a swipe to the right closes it; it follows the finger
 * as the phone's sheets do.
 */
function ShellQueueDrawer({ onClose }: { onClose: () => void }) {
  const { t } = useTranslation();
  const drawerRef = useRef<HTMLDivElement>(null);
  const [dragX, setDragX] = useState(0);
  const [closing, setClosing] = useState(false);
  const closingRef = useRef(false);
  const onCloseRef = useRef(onClose);
  useLayoutEffect(() => { onCloseRef.current = onClose; }, [onClose]);

  const requestClose = useCallback(() => {
    if (closingRef.current) return;
    if (reducedMotion()) {
      onCloseRef.current();
      return;
    }
    closingRef.current = true;
    setClosing(true);
    window.setTimeout(() => onCloseRef.current(), CLOSE_MS);
  }, []);

  // Focus moves into the drawer and back to where it was on close. The top bar's queue button
  // is gone while the drawer is open; ShellTopBar gives it the focus back itself.
  useEffect(() => {
    const opener = document.activeElement instanceof HTMLElement ? document.activeElement : null;
    drawerRef.current?.focus();
    const onKey = (e: KeyboardEvent) => { if (e.key === 'Escape') requestClose(); };
    document.addEventListener('keydown', onKey);
    return () => {
      document.removeEventListener('keydown', onKey);
      opener?.focus();
    };
  }, [requestClose]);

  // The queue scrolls natively and has its own gestures (lifting a row, the ring menu, row
  // swipes): the drawer moves only for a sideways pull to the right that no gesture took.
  useEffect(() => {
    const drawer = drawerRef.current;
    if (!drawer) return undefined;
    let start: { x: number; y: number } | null = null;
    let dragging = false;
    let last = { x: 0, at: 0, speed: 0 };
    let dx = 0;
    const onStart = (e: TouchEvent) => {
      start = e.touches.length === 1 ? { x: e.touches[0].clientX, y: e.touches[0].clientY } : null;
      dragging = false;
    };
    const onMove = (e: TouchEvent) => {
      if (!start) return;
      if (e.defaultPrevented && !dragging) {
        start = null;
        return;
      }
      const touch = e.touches[0];
      const moveX = touch.clientX - start.x;
      if (!dragging) {
        if (!drawerDragStarts(moveX, touch.clientY - start.y)) {
          if (Math.abs(touch.clientY - start.y) > Math.abs(moveX)) start = null;
          return;
        }
        dragging = true;
        last = { x: touch.clientX, at: performance.now(), speed: 0 };
      }
      e.preventDefault();
      const now = performance.now();
      const elapsed = now - last.at;
      last = { x: touch.clientX, at: now, speed: elapsed > 0 ? (touch.clientX - last.x) / elapsed : last.speed };
      dx = Math.max(0, moveX);
      setDragX(dx);
    };
    const onEnd = () => {
      if (dragging) {
        if (drawerSwipeCloses(dx, last.speed)) requestClose();
        else setDragX(0);
      }
      start = null;
      dragging = false;
      dx = 0;
    };
    drawer.addEventListener('touchstart', onStart, { passive: true });
    drawer.addEventListener('touchmove', onMove, { passive: false });
    drawer.addEventListener('touchend', onEnd);
    drawer.addEventListener('touchcancel', onEnd);
    return () => {
      drawer.removeEventListener('touchstart', onStart);
      drawer.removeEventListener('touchmove', onMove);
      drawer.removeEventListener('touchend', onEnd);
      drawer.removeEventListener('touchcancel', onEnd);
    };
  }, [requestClose]);

  const drawerStyle = closing
    ? { transform: 'translateX(100%)', transition: `transform ${CLOSE_MS}ms cubic-bezier(0.4, 0, 1, 1)` }
    : dragX > 0 ? { transform: `translateX(${dragX}px)`, transition: 'none' } : undefined;

  return (
    <div
      className={`mobile-shell-queue-scrim${closing ? ' is-closing' : ''}`}
      onClick={requestClose}
      data-testid="shell-queue-scrim"
    >
      {/* Not modal: the player bar beside the drawer stays usable, for screen readers too. */}
      <div
        ref={drawerRef}
        className="mobile-shell-queue mobile-shell-queue--drawer"
        role="dialog"
        aria-label={t('queue.title')}
        tabIndex={-1}
        onClick={e => e.stopPropagation()}
        style={drawerStyle}
      >
        <MobileQueueContent onClose={requestClose} />
      </div>
    </div>
  );
}

/** The queue of the sidebar layouts: a column beside the content when wide, a drawer when medium. */
export default function ShellQueue({ layout, open, onClose }: {
  layout: Exclude<ShellLayout, 'narrow'>;
  open: boolean;
  onClose: () => void;
}) {
  if (!open) return null;
  if (layout === 'medium') return <ShellQueueDrawer onClose={onClose} />;
  return (
    <div className="mobile-shell-queue mobile-shell-queue--column">
      <MobileQueueContent onClose={onClose} />
    </div>
  );
}
