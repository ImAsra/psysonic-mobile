/**
 * Statistics feature — listening stats dashboard (player-stats heatmap, recent
 * days, library aggregates) and its recording-enabled gate. The `Statistics`
 * page is loaded lazily by the router via its deep path, so it is intentionally
 * not re-exported here.
 */
export { usePlayerStatsRecordingEnabled } from './hooks/usePlayerStatsRecordingEnabled';
export { default as RewindReminderBanner } from './components/RewindReminderBanner';
// The touch shell's header ring (the phone's Rewind lives in `./mobile`).
export { default as MobileRewindRing } from './mobile/MobileRewindRing';
