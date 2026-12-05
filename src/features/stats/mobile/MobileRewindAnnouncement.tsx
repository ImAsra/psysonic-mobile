import { useEffect, useMemo, useRef } from 'react';
import { createPortal } from 'react-dom';
import { useLocation } from 'react-router';
import { useTranslation } from 'react-i18next';
import { X } from 'lucide-react';
import { usableLocale } from '@/lib/format/localeTag';
import RecapSlideView from '@/features/stats/components/RecapSlideView';
import { buildRecapSlides, type RecapSlide } from '@/features/stats/utils/recapSlides/model';
import { rewindYear, useRewindAnnouncementStore, useRewindStoryStore, useRewindVisible } from '@/features/stats/store/rewindStore';
import { useRewindAvailable } from '@/features/stats/hooks/useRewindAvailable';
import { useYearRecapData } from '@/features/stats/hooks/useYearRecapData';

/** Left, centre, right card of the fan (the desktop pop-up's choice). */
const FAN_PREFERENCE: string[][] = [
  ['calendar', 'persona', 'genres'],
  ['time'],
  ['artist', 'album', 'tracks'],
];

function fanSlides(slides: RecapSlide[]): RecapSlide[] {
  const used = new Set<string>();
  const pick = (keys: string[]) => {
    const s = slides.find(sl => keys.includes(sl.key) && !used.has(sl.key));
    if (s) used.add(s.key);
    return s;
  };
  return FAN_PREFERENCE.map(pick).filter((s): s is RecapSlide => s !== undefined);
}

/**
 * Touch shell: the Rewind announcement as a full-screen notice over the Mainstage,
 * once per year. "Later", ×, the back key or Escape close it; the header ring stays
 * for the whole season. Opening Rewind from here starts the story.
 */
export default function MobileRewindAnnouncement() {
  const { t, i18n } = useTranslation();
  const locale = usableLocale(i18n.resolvedLanguage ?? i18n.language) ?? 'en';
  const location = useLocation();
  const year = rewindYear();
  const announcedYear = useRewindAnnouncementStore(s => s.announcedYear);
  const closeAnnouncement = useRewindAnnouncementStore(s => s.closeAnnouncement);
  const openStory = useRewindStoryStore(s => s.open);
  const storyOpen = useRewindStoryStore(s => s.openYear !== null);
  const season = useRewindVisible();
  const wanted = season && announcedYear !== year && location.pathname === '/' && !storyOpen;
  const available = useRewindAvailable(year, wanted);
  const recap = useYearRecapData(year, available ? 1 : 0);
  const openRef = useRef<HTMLButtonElement | null>(null);
  const fan = useMemo(
    () => (recap.data ? fanSlides(buildRecapSlides(recap.data, { t, locale, funFact: null })) : []),
    [recap.data, t, locale],
  );
  const visible = wanted && available && recap.data !== null;

  useEffect(() => {
    if (visible) openRef.current?.focus();
  }, [visible]);

  if (!visible) return null;
  const later = () => closeAnnouncement(year);

  return createPortal(
    <section
      className="mobile-rewind-announce"
      role="dialog"
      aria-modal="true"
      aria-labelledby="mobile-rewind-announce-title"
      aria-describedby="mobile-rewind-announce-body"
      onKeyDown={e => {
        if (e.key === 'Escape') {
          e.preventDefault();
          later();
        }
      }}
    >
      <button
        type="button"
        className="mobile-rewind__icon-btn mobile-rewind__icon-btn--surface mobile-rewind-announce__close"
        onClick={later}
        aria-label={t('statistics.rewindAnnounceClose')}
      >
        <X size={22} />
      </button>
      <div className="mobile-rewind-announce__fan" aria-hidden="true">
        {fan.map((slide, i) => (
          <div
            key={slide.key}
            className={`mobile-rewind-announce__card mobile-rewind-announce__card--${fan.length === 3 ? ['left', 'center', 'right'][i] : 'center'}`}
          >
            <RecapSlideView slide={slide} />
          </div>
        ))}
      </div>
      <div className="mobile-rewind-announce__text">
        <span className="mobile-rewind-announce__kicker">{t('statistics.rewindAnnounceKicker')}</span>
        <h2 id="mobile-rewind-announce-title">{t('statistics.rewindAnnounceTitle', { year })}</h2>
        <p id="mobile-rewind-announce-body">{t('statistics.rewindAnnounceBody')}</p>
        <div className="mobile-rewind-announce__actions">
          <button ref={openRef} type="button" className="mobile-rewind-end__primary" onClick={() => openStory(year)}>
            {t('statistics.rewindAnnounceOpen')}
          </button>
          <button type="button" className="mobile-rewind-end__secondary" onClick={later}>
            {t('statistics.rewindAnnounceLater')}
          </button>
        </div>
      </div>
    </section>,
    document.body,
  );
}
