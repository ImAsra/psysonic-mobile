//! Disk budget for the cover cache: once the covers pass `max_bytes`, the entity dirs written
//! longest ago go first, down to the resume watermark.
//!
//! "Longest ago" is the newest file in the dir: a hit does not touch the files, so this is
//! first-in-first-out. The library backfill stops at the high watermark (`pressure_from_bytes`),
//! so the budget is only passed by covers the UI asked for.

use psysonic_core::cover_cache_layout::SEGMENT_KINDS;
use std::path::{Path, PathBuf};
use std::time::SystemTime;

/// One removed cover dir, as the `cover:evicted` event names it.
#[derive(Debug, Clone, PartialEq, Eq)]
pub(crate) struct EvictedEntry {
    /// The server bucket's dir name (the sanitized server index key).
    pub server_dir: String,
    pub cache_kind: &'static str,
    pub cache_entity_id: String,
}

struct Candidate {
    path: PathBuf,
    server_dir: String,
    cache_kind: &'static str,
    cache_entity_id: String,
    bytes: u64,
    written: SystemTime,
}

fn dir_bytes_and_newest(dir: &Path) -> (u64, SystemTime) {
    let mut bytes = 0u64;
    let mut newest = SystemTime::UNIX_EPOCH;
    let Ok(entries) = std::fs::read_dir(dir) else {
        return (bytes, newest);
    };
    for ent in entries.flatten() {
        let Ok(meta) = ent.metadata() else { continue };
        if meta.is_dir() {
            let (b, n) = dir_bytes_and_newest(&ent.path());
            bytes += b;
            newest = newest.max(n);
        } else {
            if ent.path().extension().and_then(|s| s.to_str()) == Some("webp") {
                bytes += meta.len();
            }
            if let Ok(m) = meta.modified() {
                newest = newest.max(m);
            }
        }
    }
    (bytes, newest)
}

fn candidates(root: &Path) -> Vec<Candidate> {
    let mut out = Vec::new();
    let Ok(servers) = std::fs::read_dir(root) else {
        return out;
    };
    for server in servers.flatten() {
        let server_dir = server.file_name().to_string_lossy().into_owned();
        if server_dir.starts_with('.') || !server.path().is_dir() {
            continue;
        }
        for kind in SEGMENT_KINDS {
            let Ok(entities) = std::fs::read_dir(server.path().join(kind)) else {
                continue;
            };
            for ent in entities.flatten() {
                let path = ent.path();
                if !path.is_dir() {
                    continue;
                }
                let (bytes, written) = dir_bytes_and_newest(&path);
                out.push(Candidate {
                    path,
                    server_dir: server_dir.clone(),
                    cache_kind: kind,
                    cache_entity_id: ent.file_name().to_string_lossy().into_owned(),
                    bytes,
                    written,
                });
            }
        }
    }
    out
}

/// Removes the oldest cover dirs under `root` until `total` (the measured `.webp` bytes) is at
/// or below `target`. `busy` dirs (a flight is writing them) are left alone. Returns the removed
/// dirs and the bytes left.
pub(crate) fn evict_oldest(
    root: &Path,
    total: u64,
    target: u64,
    busy: &dyn Fn(&Path) -> bool,
) -> (Vec<EvictedEntry>, u64) {
    let mut removed = Vec::new();
    if total <= target {
        return (removed, total);
    }
    let mut list = candidates(root);
    list.sort_by_key(|c| c.written);
    let mut left = total;
    for c in list {
        if left <= target {
            break;
        }
        if busy(&c.path) || std::fs::remove_dir_all(&c.path).is_err() {
            continue;
        }
        left = left.saturating_sub(c.bytes);
        removed.push(EvictedEntry {
            server_dir: c.server_dir,
            cache_kind: c.cache_kind,
            cache_entity_id: c.cache_entity_id,
        });
    }
    (removed, left)
}

#[cfg(test)]
mod tests {
    use super::*;
    use crate::cover_cache::test_support::{age_file, fresh_tmpdir};
    use std::fs;

    fn put(root: &Path, kind: &str, id: &str, bytes: usize, age_s: u64) {
        let dir = root.join("srv").join(kind).join(id);
        fs::create_dir_all(&dir).unwrap();
        let file = dir.join("512.webp");
        fs::write(&file, vec![0u8; bytes]).unwrap();
        age_file(&file, age_s);
    }

    #[test]
    fn removes_oldest_until_target() {
        let root = fresh_tmpdir("evict-oldest");
        put(&root, "album", "old", 100, 300);
        put(&root, "artist", "mid", 100, 200);
        put(&root, "album", "new", 100, 100);
        let (gone, left) = evict_oldest(&root, 300, 150, &|_| false);
        assert_eq!(left, 100);
        let ids: Vec<_> = gone.iter().map(|e| e.cache_entity_id.as_str()).collect();
        assert_eq!(ids, ["old", "mid"]);
        assert_eq!(gone[1].cache_kind, "artist");
        assert_eq!(gone[0].server_dir, "srv");
        assert!(root.join("srv/album/new").exists());
        assert!(!root.join("srv/album/old").exists());
        let _ = fs::remove_dir_all(&root);
    }

    #[test]
    fn under_target_and_busy_dirs_stay() {
        let root = fresh_tmpdir("evict-busy");
        put(&root, "album", "old", 100, 300);
        put(&root, "album", "new", 100, 100);
        assert!(evict_oldest(&root, 200, 200, &|_| false).0.is_empty());
        let (gone, _) = evict_oldest(&root, 200, 100, &|p| p.ends_with("old"));
        assert_eq!(gone.len(), 1);
        assert_eq!(gone[0].cache_entity_id, "new");
        assert!(root.join("srv/album/old").exists());
        let _ = fs::remove_dir_all(&root);
    }
}
