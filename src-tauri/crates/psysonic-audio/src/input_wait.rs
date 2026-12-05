//! When a stream reader last waited for network data. The output watchdog uses it to tell
//! buffering (the reader is asked for data and has none) from a dead output (nobody asks).

use std::sync::atomic::{AtomicU64, Ordering};
use std::sync::OnceLock;
use std::time::{Duration, Instant};

fn base() -> Instant {
    static BASE: OnceLock<Instant> = OnceLock::new();
    *BASE.get_or_init(Instant::now)
}

/// Milliseconds since `base()` at the last wait, plus one (0 = never).
static LAST_WAIT: AtomicU64 = AtomicU64::new(0);

/// A reader found no data and is about to sleep.
pub(crate) fn note_input_waiting() {
    let ms = base().elapsed().as_millis() as u64 + 1;
    LAST_WAIT.store(ms, Ordering::Relaxed);
}

/// True when a reader waited for data within the last `window`.
pub(crate) fn input_waited_within(window: Duration) -> bool {
    let last = LAST_WAIT.load(Ordering::Relaxed);
    if last == 0 {
        return false;
    }
    let now = base().elapsed().as_millis() as u64 + 1;
    now.saturating_sub(last) <= window.as_millis() as u64
}

#[cfg(test)]
mod tests {
    use super::*;

    #[test]
    fn a_wait_counts_for_the_window() {
        note_input_waiting();
        assert!(input_waited_within(Duration::from_secs(4)));
    }
}
