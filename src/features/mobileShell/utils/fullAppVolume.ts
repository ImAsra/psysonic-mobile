import { usePlayerStore } from '@/features/playback';

/**
 * On the phone the volume buttons set how loud the app plays, and the touch shell has no
 * volume slider of its own. The player's own level therefore stays at full: otherwise it
 * would keep the desktop default (80 %) or a level left over from a fade or a hub remote, and
 * play quieter than other apps at the same system volume. Sent to the audio core even when the
 * stored level is already full, so a core left at another level is reset too.
 */
export function pinFullAppVolume(): void {
  usePlayerStore.getState().setVolume(1);
}
