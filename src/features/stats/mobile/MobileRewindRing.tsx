import { useTranslation } from 'react-i18next';
import { rewindYear, useRewindAnnouncementStore, useRewindStoryStore, useRewindVisible } from '@/features/stats/store/rewindStore';
import { useRewindAvailable } from '@/features/stats/hooks/useRewindAvailable';

/**
 * Touch shell: the Rewind ring in the Mainstage header, for the whole season, like a
 * story circle. The dot marks a Rewind not yet watched to the end (shape, not only colour).
 */
export default function MobileRewindRing() {
  const { t } = useTranslation();
  const year = rewindYear();
  const season = useRewindVisible();
  const available = useRewindAvailable(year, season);
  const finishedYear = useRewindAnnouncementStore(s => s.reminderDismissedYear);
  const open = useRewindStoryStore(s => s.open);
  if (!available) return null;
  const unseen = finishedYear !== year;
  return (
    <button
      type="button"
      className="mobile-rewind-ring"
      onClick={() => open(year)}
      aria-label={t('statistics.mobileRewindRingLabel', { year })}
    >
      <span className="mobile-rewind-ring__inner" aria-hidden="true">{`’${String(year).slice(-2)}`}</span>
      {unseen ? <span className="mobile-rewind-ring__dot" aria-hidden="true" /> : null}
    </button>
  );
}
