import { useCastQueueView } from '../android/castQueueView';
import { useCastState } from '../android/googleCast';
import { CoverArtImage } from '@/cover/CoverArtImage';
import { usePlaybackTrackCoverRef } from '@/cover/useLibraryCoverRef';
import type { Track } from '@/lib/media/trackTypes';
import { useTranslation } from 'react-i18next';
import QueuePanel from '@/features/queue';

function CastQueueTrack({ track }: { track: Track }) {
  const coverRef = usePlaybackTrackCoverRef(track);
  return (
    <span className="queue-touch-now__row">
      <span className="queue-touch-now__cover">
        <CoverArtImage coverRef={coverRef} displayCssPx={48} surface="dense" alt="" />
      </span>
      <span className="queue-touch-now__text">
        <span className="queue-touch-now__title">{track.title}</span>
        <span className="queue-touch-now__artist">{track.artist}</span>
      </span>
    </span>
  );
}

/**
 * The queue as the touch shell shows it, wherever it stands (the phone's sheet, the
 * sidebar layouts' column and drawer): the queue panel's touch layout, or, while a cast
 * receiver plays, the receiver's queue.
 */
export default function MobileQueueContent({ onClose }: { onClose: () => void }) {
  const { t } = useTranslation();
  const casting = useCastState().status === 'connected';
  const queue = useCastQueueView(s => s.queue);
  if (!casting) return <QueuePanel touch onClose={onClose} />;
  const current = queue?.tracks[queue.index];
  const start = (queue?.index ?? -1) + 1;
  return (
    <div className="mobile-cast-queue">
      {current && <div className="queue-touch-now">
        <span className="queue-touch-label">{t('queue.touchNowPlaying')}</span>
        <CastQueueTrack track={current} />
      </div>}
      {queue && start < queue.tracks.length ? (
        <>
          <span className="queue-touch-label queue-touch-label--next">{t('queue.nextTracks')}</span>
          {queue.tracks.slice(start).map((track, offset) => (
            <button key={start + offset} type="button" onClick={() => queue.playIndex(start + offset)}>
              <CastQueueTrack track={track} />
            </button>
          ))}
        </>
      ) : !current && <p>{t('queue.emptyQueue')}</p>}
    </div>
  );
}
