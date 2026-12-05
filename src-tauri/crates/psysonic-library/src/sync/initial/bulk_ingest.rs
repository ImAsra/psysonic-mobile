use crate::bulk_ingest::{
    refresh_track_planner_stats, restore_track_secondary_index, suspend_track_secondary_indexes,
    TRACK_SECONDARY_INDEX_NAMES,
};
use crate::store::LibraryStore;
use crate::sync::error::SyncError;
use crate::track_fts::{
    rebuild_track_fts_from_content, restore_track_fts_triggers, suspend_track_fts_triggers,
};

/// WAL pages after which a bulk-ingest commit checkpoints (passively). Without a cap the
/// WAL of a full resync grew to several GB, and the final checkpoint ran inside the
/// finalize write. At 4 KiB pages this is about 64 MiB.
const BULK_WAL_AUTOCHECKPOINT_PAGES: i64 = 16_384;

#[derive(Debug, Clone, Copy)]
pub(super) struct BulkIngestPragmas {
    pub(super) synchronous: i64,
    pub(super) wal_autocheckpoint: i64,
    pub(super) cache_size: i64,
}

impl BulkIngestPragmas {
    pub(super) fn capture(conn: &rusqlite::Connection) -> rusqlite::Result<Self> {
        Ok(Self {
            synchronous: conn.pragma_query_value(None, "synchronous", |row| row.get(0))?,
            wal_autocheckpoint: conn
                .pragma_query_value(None, "wal_autocheckpoint", |row| row.get(0))?,
            cache_size: conn.pragma_query_value(None, "cache_size", |row| row.get(0))?,
        })
    }
}

fn remember_first_error(first_error: &mut Option<rusqlite::Error>, result: rusqlite::Result<()>) {
    if first_error.is_none() {
        if let Err(error) = result {
            *first_error = Some(error);
        }
    }
}

/// Suspends FTS + write-heavy secondary indexes for IS-3. Successful runs must
/// call `finish`; `Drop` only retries cleanup after cancellation or failure.
pub(super) struct BulkIngestGuard<'a> {
    store: &'a LibraryStore,
    pragmas: BulkIngestPragmas,
    finalized: bool,
}

impl<'a> BulkIngestGuard<'a> {
    pub(super) fn begin(store: &'a LibraryStore) -> Result<Self, SyncError> {
        let pragmas = store
            .with_conn("bulk.capture_pragmas", BulkIngestPragmas::capture)
            .map_err(SyncError::Storage)?;
        store.set_bulk_ingest_active(true);
        let guard = Self {
            store,
            pragmas,
            finalized: false,
        };

        store
            .with_conn_mut("bulk.begin", |conn| {
                let tx = conn.unchecked_transaction()?;
                suspend_track_fts_triggers(&tx)?;
                suspend_track_secondary_indexes(&tx)?;
                tx.commit()?;

                conn.pragma_update(None, "synchronous", "OFF")?;
                conn.pragma_update(None, "wal_autocheckpoint", BULK_WAL_AUTOCHECKPOINT_PAGES)?;
                conn.pragma_update(None, "cache_size", -128_000)?;
                Ok(())
            })
            .map_err(SyncError::Storage)?;

        Ok(guard)
    }

    /// Restores what `begin` suspended. Every step takes the writer on its own: each index
    /// build reads the whole `track` table, and in one write they held the lock for over a
    /// minute on phones and TV boxes. A process stopped between steps leaves the same state
    /// as one stopped during ingest, which the open-time repair restores
    /// (`ensure_track_secondary_indexes`, `ensure_track_fts_triggers`). The FTS rebuild and
    /// the trigger restore stay in one transaction, so no write slips between them.
    fn finalize_inner(&self) -> Result<(), String> {
        let mut first_error: Option<String> = None;
        let mut keep = |result: Result<(), String>| {
            if first_error.is_none() {
                if let Err(error) = result {
                    first_error = Some(error);
                }
            }
        };
        keep(self.store.with_conn_mut("bulk.finalize.pragmas", |conn| {
            let mut first_error = None;
            remember_first_error(
                &mut first_error,
                conn.pragma_update(None, "synchronous", self.pragmas.synchronous),
            );
            remember_first_error(
                &mut first_error,
                conn.pragma_update(None, "wal_autocheckpoint", self.pragmas.wal_autocheckpoint),
            );
            first_error.map_or(Ok(()), Err)
        }));
        for name in TRACK_SECONDARY_INDEX_NAMES {
            keep(self.store.with_conn_mut("bulk.finalize.index", |conn| {
                restore_track_secondary_index(conn, name)
            }));
        }
        keep(self.store.with_conn_mut("bulk.finalize.fts", |conn| {
            let tx = conn.unchecked_transaction()?;
            rebuild_track_fts_from_content(&tx)?;
            restore_track_fts_triggers(&tx)?;
            tx.commit()
        }));
        keep(self.store.with_conn_mut("bulk.finalize.analyze", |conn| {
            refresh_track_planner_stats(conn)
        }));
        keep(
            self.store
                .with_conn_mut("bulk.finalize.checkpoint", |conn| {
                    let mut first_error = None;
                    remember_first_error(
                        &mut first_error,
                        conn.query_row("PRAGMA wal_checkpoint(TRUNCATE)", [], |row| {
                            let _: (i32, i32, i32) = (row.get(0)?, row.get(1)?, row.get(2)?);
                            Ok(())
                        }),
                    );
                    remember_first_error(
                        &mut first_error,
                        conn.pragma_update(None, "cache_size", self.pragmas.cache_size),
                    );
                    first_error.map_or(Ok(()), Err)
                }),
        );
        first_error.map_or(Ok(()), Err)
    }

    pub(super) fn finish(mut self) -> Result<(), String> {
        let start = std::time::Instant::now();
        self.finalize_inner()?;
        self.finalized = true;
        self.store.set_bulk_ingest_active(false);
        crate::app_eprintln!(
            "[library-sync] bulk ingest finalized in {}ms (indexes + WAL + FTS)",
            start.elapsed().as_millis()
        );
        Ok(())
    }
}

impl Drop for BulkIngestGuard<'_> {
    fn drop(&mut self) {
        if self.finalized {
            return;
        }
        let start = std::time::Instant::now();
        match self.finalize_inner() {
            Ok(()) => {
                self.store.set_bulk_ingest_active(false);
                crate::app_eprintln!(
                    "[library-sync] emergency bulk ingest cleanup finished in {}ms",
                    start.elapsed().as_millis()
                );
            }
            Err(e) => {
                crate::app_eprintln!("[library-sync] emergency bulk ingest cleanup failed: {e}")
            }
        }
    }
}
