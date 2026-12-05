import { useEffect, useState } from 'react';
import { useTranslation } from 'react-i18next';
import { showToast } from '@/lib/dom/toast';
import MobileRewindStory from '@/features/stats/mobile/MobileRewindStory';
import { rewindYear, useRewindAnnouncementStore, useRewindStoryStore, useRewindVisible } from '@/features/stats/store/rewindStore';
import { useYearRecapData } from '@/features/stats/hooks/useYearRecapData';

/**
 * Touch shell: renders the Rewind story when the statistics card, the header ring
 * or the announcement opens it (the desktop's `RewindStoryHost`, with the phone story).
 * Opening it counts as having seen the announcement.
 */
export default function MobileRewindStoryHost() {
  const { t } = useTranslation();
  const openYear = useRewindStoryStore(s => s.openYear);
  const close = useRewindStoryStore(s => s.close);
  const closeAnnouncement = useRewindAnnouncementStore(s => s.closeAnnouncement);
  const [requestId, setRequestId] = useState(0);
  const visible = useRewindVisible();
  const year = openYear ?? rewindYear();
  const recap = useYearRecapData(year, requestId);

  useEffect(() => {
    if (openYear === null) return;
    closeAnnouncement(openYear);
    // React Compiler set-state-in-effect rule: each open request bumps the load gate once.
    // eslint-disable-next-line react-hooks/set-state-in-effect
    setRequestId(id => id + 1);
  }, [openYear, closeAnnouncement]);

  useEffect(() => {
    if (openYear !== null && recap.error) {
      showToast(t('statistics.rewindAnnounceLoadFailed'), 3200, 'error');
      close();
    }
  }, [openYear, recap.error, close, t]);

  if (!visible || openYear === null || !recap.data) return null;
  return <MobileRewindStory data={recap.data} onClose={close} />;
}
