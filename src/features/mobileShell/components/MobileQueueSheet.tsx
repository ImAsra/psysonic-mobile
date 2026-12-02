import { useCastQueueView } from '../android/castQueueView';
import { useCastState } from '../android/googleCast';
import { CoverArtImage } from '@/cover/CoverArtImage';
import { usePlaybackTrackCoverRef } from '@/cover/useLibraryCoverRef';
import type { Track } from '@/lib/media/trackTypes';
import { useTranslation } from 'react-i18next';
import QueuePanel from '@/features/queue';
import { useOrbitStore } from '@/features/orbit';
import MobileSheet from '@/features/mobileShell/components/MobileSheet';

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
 * The queue panel's touch layout in a full-height sheet: same actions as the
 * desktop panel (shuffle, playlist save/load, share, clear, transitions,
 * infinite queue, queue/playlist/timeline), and the Orbit guest queue.
 */
export default function MobileQueueSheet({ onClose }: { onClose: () => void }) {
  const { t } = useTranslation();
  const casting = useCastState().status === 'connected';
  const queue = useCastQueueView(s => s.queue);
  const current = queue?.tracks[queue.index];
  const start = (queue?.index ?? -1) + 1;
  // The queue's touch header brings its own title and Close; the Orbit guest
  // queue has no such header, so for a guest the sheet keeps its title row.
  const guest = useOrbitStore(s => s.role === 'guest');
  return (
    <MobileSheet
      title={t('queue.title')}
      hideTitle={!guest && !casting}
      onClose={onClose}
      className={`mobile-sheet--tall${casting ? '' : ` mobile-sheet--queue${guest ? ' mobile-sheet--queue-guest' : ''}`}`}
    >
      {casting ? (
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
      ) : <QueuePanel touch onClose={onClose} />}
    </MobileSheet>
  );
}
