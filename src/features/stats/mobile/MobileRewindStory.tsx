import { useCallback, useEffect, useMemo, useRef, useState } from 'react';
import { createPortal } from 'react-dom';
import { useTranslation } from 'react-i18next';
import { Download, Pause, Play, X } from 'lucide-react';
import PsysonicLogo from '@/ui/PsysonicLogo';
import { showToast } from '@/lib/dom/toast';
import { usableLocale } from '@/lib/format/localeTag';
import { GalleryPermissionError, saveAllPages } from '@/features/stats/mobile/saveRewindImages';
import RecapSlideView from '@/features/stats/components/RecapSlideView';
import { buildRecapSlides, type RecapSlide } from '@/features/stats/utils/recapSlides/model';
import { nextFunFact } from '@/features/stats/utils/recapSlides/funFacts';
import { renderRecapSlideBlob } from '@/features/stats/utils/recapSlides/render';
import { useRewindAnnouncementStore } from '@/features/stats/store/rewindStore';
import { type YearRecapData } from '@/features/stats/hooks/useYearRecapData';

/** How long each page stays before the story moves on by itself (as on the desktop). */
export const PAGE_DURATION_MS = 7000;
/** A press longer than this pauses (hold), a shorter one is a tap. */
const HOLD_MS = 220;
/** Finger travel that turns a press into a swipe. */
const SWIPE_PX = 48;
/** Downward travel that closes the story. */
const CLOSE_PX = 110;
/** Wait before the next page is mounted: well after the 200 ms enter animation. */
const PRELOAD_DELAY_MS = 450;

const prefersReducedMotion = () =>
  typeof window !== 'undefined' && window.matchMedia?.('(prefers-reduced-motion: reduce)').matches === true;

interface Props {
  data: YearRecapData;
  onClose: () => void;
}

/**
 * Rewind on the phone, as a story: one page fills the screen, tap right/left for
 * the next/previous, hold to pause, swipe sideways to flip, swipe down to close.
 * Only the current page is mounted (the next one waits transparent, already drawn,
 * so its pictures are ready), so a page change costs one small enter animation, not a scroll of all
 * pages. After the last page comes the end screen, which saves every page at once.
 * With reduced motion the story starts paused and pages change without movement.
 */
export default function MobileRewindStory({ data, onClose }: Props) {
  const { t, i18n } = useTranslation();
  const locale = usableLocale(i18n.resolvedLanguage ?? i18n.language) ?? 'en';
  const finish = useRewindAnnouncementStore(s => s.dismissReminder);
  const [funFact] = useState(() => nextFunFact(data.recap.totalListenedSec));
  const slides = useMemo<RecapSlide[]>(
    () => buildRecapSlides(data, { t, locale, funFact }),
    [data, t, locale, funFact],
  );
  const [index, setIndex] = useState(0);
  const [direction, setDirection] = useState<'next' | 'prev'>('next');
  const [playing, setPlaying] = useState(() => !prefersReducedMotion());
  const [holding, setHolding] = useState(false);
  const [hidden, setHidden] = useState(() => typeof document !== 'undefined' && document.hidden);
  const rootRef = useRef<HTMLDivElement | null>(null);
  const stageRef = useRef<HTMLDivElement | null>(null);
  const press = useRef<{ x: number; y: number; t: number; timer: number; held: boolean } | null>(null);

  const [preloaded, setPreloaded] = useState(1);
  const onEnd = index >= slides.length;
  const running = playing && !holding && !hidden && !onEnd;
  const go = useCallback(
    (next: number) => {
      const clamped = Math.max(0, Math.min(slides.length, next));
      setDirection(clamped >= index ? 'next' : 'prev');
      setIndex(clamped);
    },
    [slides.length, index],
  );

  useEffect(() => {
    // Mount the next page only after this one's enter animation, so the change itself stays light.
    const timer = window.setTimeout(() => setPreloaded(index + 1), PRELOAD_DELAY_MS);
    return () => window.clearTimeout(timer);
  }, [index]);

  useEffect(() => {
    if (onEnd) finish(data.year);
  }, [onEnd, finish, data.year]);

  useEffect(() => {
    const onVisibility = () => setHidden(document.hidden);
    document.addEventListener('visibilitychange', onVisibility);
    return () => document.removeEventListener('visibilitychange', onVisibility);
  }, []);

  useEffect(() => {
    rootRef.current?.focus();
  }, []);

  const onKeyDown = (e: React.KeyboardEvent) => {
    const onButton = e.target instanceof HTMLElement && e.target.closest('button') !== null;
    if (e.key === 'Escape') onClose();
    else if (e.key === 'ArrowRight') go(index + 1);
    else if (e.key === 'ArrowLeft') go(index - 1);
    else if (e.key === ' ' && !onButton && !onEnd) setPlaying(p => !p);
    else return;
    e.preventDefault();
  };

  const setDrag = (dy: number) => {
    const stage = stageRef.current;
    if (!stage) return;
    stage.style.transform = dy > 0 ? `translate3d(0, ${dy}px, 0) scale(${1 - Math.min(dy, 400) / 4000})` : '';
  };

  const onPointerDown = (e: React.PointerEvent) => {
    if ((e.target as HTMLElement).closest('button')) return;
    const timer = window.setTimeout(() => {
      if (press.current) press.current.held = true;
      setHolding(true);
    }, HOLD_MS);
    press.current = { x: e.clientX, y: e.clientY, t: performance.now(), timer, held: false };
  };

  const onPointerMove = (e: React.PointerEvent) => {
    const p = press.current;
    if (!p) return;
    const dx = e.clientX - p.x;
    const dy = e.clientY - p.y;
    if (Math.abs(dx) > 10 || Math.abs(dy) > 10) window.clearTimeout(p.timer);
    if (dy > 0 && dy > Math.abs(dx)) setDrag(dy);
  };

  const onPointerUp = (e: React.PointerEvent) => {
    const p = press.current;
    press.current = null;
    if (!p) return;
    window.clearTimeout(p.timer);
    setDrag(0);
    if (p.held) {
      setHolding(false);
      return;
    }
    const dx = e.clientX - p.x;
    const dy = e.clientY - p.y;
    if (dy > CLOSE_PX && dy > Math.abs(dx)) onClose();
    else if (Math.abs(dx) > SWIPE_PX && Math.abs(dx) > Math.abs(dy)) go(index + (dx < 0 ? 1 : -1));
    else if (Math.abs(dx) < 12 && Math.abs(dy) < 12) {
      const width = e.currentTarget.getBoundingClientRect().width;
      go(e.clientX < width / 3 ? index - 1 : index + 1);
    }
  };

  const onPointerCancel = () => {
    const p = press.current;
    press.current = null;
    if (p) window.clearTimeout(p.timer);
    setDrag(0);
    setHolding(false);
  };

  const current = slides[index];
  // The current page, plus the next one once this page has settled: it is then already laid
  // out with its pictures loaded, and the next page change only switches its class.
  const mounted = preloaded > index && preloaded < slides.length && preloaded !== index ? [index, preloaded] : [index];
  const position = t('statistics.recapPosition', { current: Math.min(index + 1, slides.length), total: slides.length });

  return createPortal(
    <div
      ref={rootRef}
      className="mobile-rewind"
      role="dialog"
      aria-modal="true"
      aria-label={t('statistics.recapCardTitle', { year: data.year })}
      tabIndex={-1}
      onKeyDown={onKeyDown}
    >
      {onEnd ? (
        <MobileRewindEnd
          year={data.year}
          slides={slides}
          onReplay={() => go(0)}
          onClose={onClose}
        />
      ) : (
        <>
          <div className="mobile-rewind__progress" aria-hidden="true">
            {slides.map((s, i) => (
              <span key={s.key}>
                {i < index ? <i className="is-full" /> : null}
                {i === index ? (
                  <i
                    key={`fill-${index}`}
                    className="is-filling"
                    style={{
                      animationDuration: `${PAGE_DURATION_MS}ms`,
                      animationPlayState: running ? 'running' : 'paused',
                    }}
                    onAnimationEnd={() => go(index + 1)}
                  />
                ) : null}
              </span>
            ))}
          </div>
          <div className="mobile-rewind__bar">
            <PsysonicLogo className="mobile-rewind__logo" gradientIdSuffix="mobile-rewind" />
            <span className="mobile-rewind__year">Rewind {data.year}</span>
            <span className="mobile-rewind__spacer" />
            <button
              type="button"
              className="mobile-rewind__icon-btn"
              onClick={() => setPlaying(p => !p)}
              aria-label={playing ? t('statistics.recapPause') : t('statistics.recapPlay')}
            >
              {playing ? <Pause size={22} /> : <Play size={22} />}
            </button>
            <button
              type="button"
              className="mobile-rewind__icon-btn"
              onClick={onClose}
              aria-label={t('statistics.recapClose')}
            >
              <X size={24} />
            </button>
          </div>
          <div
            ref={stageRef}
            className="mobile-rewind__stage"
            onPointerDown={onPointerDown}
            onPointerMove={onPointerMove}
            onPointerUp={onPointerUp}
            onPointerCancel={onPointerCancel}
          >
            {mounted.map(i => (
              <div
                key={slides[i].key}
                className={i === index
                  ? `mobile-rewind__page mobile-rewind__page--${direction}`
                  : 'mobile-rewind__page mobile-rewind__page--waiting'}
                role={i === index ? 'group' : undefined}
                aria-roledescription={i === index ? t('statistics.mobileRewindPage') : undefined}
                aria-label={i === index ? `${position}: ${current.name}` : undefined}
                aria-hidden={i === index ? undefined : true}
              >
                <RecapSlideView slide={slides[i]} />
              </div>
            ))}
          </div>
          <p className="mobile-rewind__sr" aria-live={running ? 'off' : 'polite'}>
            {`${position}: ${current.name}`}
          </p>
        </>
      )}
    </div>,
    document.body,
  );
}

interface EndProps {
  year: number;
  slides: RecapSlide[];
  onReplay: () => void;
  onClose: () => void;
}

/** Last step: saves every page at once into the phone's photos (no previews: Frank, 05.12.2026). */
function MobileRewindEnd({ year, slides, onReplay, onClose }: EndProps) {
  const { t } = useTranslation();
  const [saved, setSaved] = useState<number | null>(null);
  const saving = saved !== null && saved < slides.length;

  const saveAll = async () => {
    if (saving) return;
    setSaved(0);
    try {
      await saveAllPages(
        slides,
        async (slide, position) => ({
          blob: await renderRecapSlideBlob(slide),
          name: `psysonic-rewind-${year}-${String(position).padStart(2, '0')}-${slide.key}.png`,
        }),
        done => setSaved(done),
      );
      showToast(t('statistics.mobileRewindSaved', { count: slides.length }), 3000, 'info');
    } catch (err) {
      setSaved(null);
      if (err instanceof GalleryPermissionError) {
        showToast(t('statistics.mobileRewindPermission'), 4500, 'info');
      } else {
        console.error('[rewind] saving pages failed', err);
        showToast(t('statistics.mobileRewindSaveFailed'), 3200, 'error');
      }
    }
  };

  const status = saved === null
    ? t('statistics.mobileRewindSaveHint')
    : saved < slides.length
      ? t('statistics.mobileRewindSaving', { done: saved, total: slides.length })
      : t('statistics.mobileRewindSaved', { count: slides.length });

  return (
    <section className="mobile-rewind-end" aria-labelledby="mobile-rewind-end-title">
      <div className="mobile-rewind-end__top">
        <button
          type="button"
          className="mobile-rewind__icon-btn mobile-rewind__icon-btn--surface"
          onClick={onClose}
          aria-label={t('statistics.recapClose')}
        >
          <X size={22} />
        </button>
      </div>
      <h2 id="mobile-rewind-end-title">{t('statistics.recapFinaleTitle', { year })}</h2>
      <p className="mobile-rewind-end__lead">{t('statistics.mobileRewindEndLead')}</p>
      <div className="mobile-rewind-end__actions">
        <button type="button" className="mobile-rewind-end__primary" onClick={saveAll} disabled={saving}>
          <Download size={20} aria-hidden="true" />
          {t('statistics.mobileRewindSaveAll', { count: slides.length })}
        </button>
        <p className="mobile-rewind-end__status" role="status">{status}</p>
        <button type="button" className="mobile-rewind-end__secondary" onClick={onReplay}>
          {t('statistics.mobileRewindReplay')}
        </button>
        <p className="mobile-rewind-end__privacy">{t('statistics.recapPrivacy')}</p>
      </div>
    </section>
  );
}
