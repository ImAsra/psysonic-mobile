use reqwest::Client;
use std::collections::HashMap;
use std::path::PathBuf;
use std::sync::atomic::{AtomicU64, AtomicUsize, Ordering};
use std::sync::Arc;
use std::time::Duration;
use tauri::{AppHandle, Manager};
use tokio::sync::{Mutex, Semaphore};

/// Cap concurrent cover HTTP fetches for visible UI routes (library backfill uses its own pool).
pub(super) const COVER_HTTP_CONCURRENCY: usize = 16;
/// UI-visible decode + WebP encode (grid, hero, player) — not shared with library backfill.
pub(super) const COVER_CPU_UI_CONCURRENCY: usize = 2;
/// Library backfill encode ladder — separate pool so bulk warm-up cannot starve the webview.
/// Default only; runtime-tunable from the perf probe via `set_backfill_cpu_parallel`.
const COVER_CPU_BACKFILL_CONCURRENCY: usize = 2;
/// Upper bound for the runtime encode-pool knob (matches the worker cap).
const COVER_CPU_BACKFILL_MAX: usize = 16;
/// External providers (fanart.tv) get their own low-concurrency HTTP lane so
/// they can never starve Navidrome cover / getArtistInfo2 fetches (§26).
pub(super) const FANART_HTTP_CONCURRENCY: usize = 4;
/// External album providers (iTunes / Last.fm §5) get their own low-concurrency
/// lane too, so the library-wide server-miss fallback can never starve the
/// Navidrome cover fetch / getArtistInfo2 lanes.
const ALBUM_HTTP_CONCURRENCY: usize = 4;
/// Cover disk budget. A phone keeps covers for a library of ~15k albums (measured
/// 05.12.2026: ~117 KB per album with all tiers); a desktop has room for far more.
#[cfg(mobile)]
const DEFAULT_MAX_BYTES: u64 = 2 * 1024 * 1024 * 1024;
#[cfg(not(mobile))]
const DEFAULT_MAX_BYTES: u64 = 10 * 1024 * 1024 * 1024;

pub struct CoverCacheState {
    pub root: PathBuf,
    pub client: Client,
    pub max_bytes: u64,
    pub high_watermark_pct: u64,
    pub resume_watermark_pct: u64,
    pub http_sem: Arc<Semaphore>,
    pub cover_cpu_ui_sem: Arc<Semaphore>,
    pub cover_cpu_backfill_sem: Arc<Semaphore>,
    /// External-provider (fanart.tv) HTTP lane — separate from `http_sem` so
    /// external fetches never starve Navidrome cover / getArtistInfo2 (§26).
    pub fanart_http_sem: Arc<Semaphore>,
    /// External album-provider (iTunes / Last.fm §5) HTTP lane — separate from
    /// `http_sem` and `fanart_http_sem` so the library-wide server-miss fallback
    /// can never starve the Navidrome cover / getArtistInfo2 lanes.
    pub album_http_sem: Arc<Semaphore>,
    /// MusicBrainz name→MBID lane — a single permit, so the §19 resolver runs
    /// strictly serially and the caller's ≥1s spacing keeps us under MB's rate
    /// limit (their ToS).
    pub musicbrainz_sem: Arc<Semaphore>,
    /// One flight per cover dir: serializes concurrent `ensure_inner` calls
    /// for the same album so a quiet/opts-less flight (library backfill,
    /// background hook) can never interleave its writes with an in-flight
    /// external chain. `Weak` entries evaporate once the last flight drops.
    pub inflight_dirs: std::sync::Mutex<HashMap<PathBuf, std::sync::Weak<tokio::sync::Mutex<()>>>>,
    /// Live permit count of `cover_cpu_backfill_sem` (the semaphore itself only
    /// exposes *available* permits, not the configured ceiling).
    cover_cpu_backfill_max: AtomicUsize,
    /// Cover bytes on disk at the last measurement (stats, evict tick); 0 until measured.
    last_bytes: AtomicU64,
}

impl CoverCacheState {
    pub fn new(root: PathBuf) -> Result<Self, String> {
        std::fs::create_dir_all(&root).map_err(|e| e.to_string())?;
        let client = Client::builder()
            .timeout(Duration::from_secs(25))
            .connect_timeout(Duration::from_secs(10))
            .build()
            .map_err(|e| e.to_string())?;
        Ok(Self {
            root,
            client,
            max_bytes: DEFAULT_MAX_BYTES,
            high_watermark_pct: 90,
            resume_watermark_pct: 85,
            http_sem: Arc::new(Semaphore::new(COVER_HTTP_CONCURRENCY)),
            cover_cpu_ui_sem: Arc::new(Semaphore::new(COVER_CPU_UI_CONCURRENCY)),
            cover_cpu_backfill_sem: Arc::new(Semaphore::new(COVER_CPU_BACKFILL_CONCURRENCY)),
            fanart_http_sem: Arc::new(Semaphore::new(FANART_HTTP_CONCURRENCY)),
            album_http_sem: Arc::new(Semaphore::new(ALBUM_HTTP_CONCURRENCY)),
            musicbrainz_sem: Arc::new(Semaphore::new(1)),
            inflight_dirs: std::sync::Mutex::new(HashMap::new()),
            cover_cpu_backfill_max: AtomicUsize::new(COVER_CPU_BACKFILL_CONCURRENCY),
            last_bytes: AtomicU64::new(0),
        })
    }

    /// Current configured ceiling of the backfill encode pool.
    pub fn cover_backfill_cpu_parallel(&self) -> usize {
        self.cover_cpu_backfill_max.load(Ordering::Relaxed).max(1)
    }

    /// Retune the backfill encode pool to match the worker's download
    /// concurrency. Grows/shrinks the semaphore permits in place.
    pub fn set_backfill_cpu_parallel(&self, threads: usize) {
        let next = threads.clamp(1, COVER_CPU_BACKFILL_MAX);
        let prev = self.cover_cpu_backfill_max.swap(next, Ordering::SeqCst);
        if next > prev {
            self.cover_cpu_backfill_sem.add_permits(next - prev);
        } else if next < prev {
            let sem = self.cover_cpu_backfill_sem.clone();
            let surplus = prev - next;
            tauri::async_runtime::spawn(async move {
                for _ in 0..surplus {
                    if let Ok(permit) = sem.acquire().await {
                        permit.forget();
                    }
                }
            });
        }
    }

    pub(super) fn cpu_sem_for(&self, library_bulk: bool) -> Arc<Semaphore> {
        if library_bulk {
            self.cover_cpu_backfill_sem.clone()
        } else {
            self.cover_cpu_ui_sem.clone()
        }
    }

    /// `ok` below the high watermark; `pressure` from there, `full` past the budget. Automatic
    /// downloads (library backfill) stop under pressure; covers the UI asks for still load.
    pub(super) fn pressure_from_bytes(&self, bytes: u64) -> (String, bool) {
        let max = self.max_bytes.max(1);
        let pct = (bytes as u128 * 100 / max as u128) as u64;
        if bytes > max {
            ("full".into(), false)
        } else if pct >= self.high_watermark_pct {
            ("pressure".into(), false)
        } else {
            ("ok".into(), true)
        }
    }

    pub(super) fn note_bytes(&self, bytes: u64) {
        self.last_bytes.store(bytes, Ordering::Relaxed);
    }

    pub(super) fn last_bytes(&self) -> u64 {
        self.last_bytes.load(Ordering::Relaxed)
    }

    /// Bytes to evict down to once past the budget.
    pub(super) fn resume_bytes(&self) -> u64 {
        (self.max_bytes as u128 * self.resume_watermark_pct as u128 / 100) as u64
    }
}

pub(super) fn state(app: &AppHandle) -> Result<Arc<Mutex<CoverCacheState>>, String> {
    app.try_state::<Arc<Mutex<CoverCacheState>>>()
        .map(|s| s.inner().clone())
        .ok_or_else(|| "cover cache not initialized".into())
}
