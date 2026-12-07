//! Reopen CPAL/rodio output after system sleep/resume when the old stream can be silent
//! while the reported default device name is unchanged (Windows WASAPI, Linux PipeWire/ALSA, etc.).

#[cfg(not(target_os = "android"))]
use std::sync::Mutex;
use std::time::Duration;
#[cfg(not(target_os = "android"))]
use std::time::Instant;

use tauri::{AppHandle, Emitter, Manager};

use super::device_watcher::{reopen_output_stream_with_retry, ReopenNotify, ReopenOutcome};
use super::engine::{
    request_stream_release_after_attachments_locked, wait_for_stream_attachments_locked,
    AudioEngine,
};
use super::stream_idle::{output_stream_is_needed, teardown_playback_sinks_for_idle_release};

// Android coalesces its route losses itself (`output_lost_burst`).
#[cfg(not(target_os = "android"))]
static RESUME_REOPEN_DEBOUNCE: Mutex<Option<Instant>> = Mutex::new(None);
#[cfg(not(target_os = "android"))]
const DEBOUNCE: Duration = Duration::from_millis(900);

/// Returns false if this resume should be ignored (coalesce bursts from the OS).
#[cfg(not(target_os = "android"))]
pub fn debounce_allow_resume_reopen() -> bool {
    let mut g = RESUME_REOPEN_DEBOUNCE.lock().unwrap();
    let now = Instant::now();
    if let Some(t) = *g {
        if now.duration_since(t) < DEBOUNCE {
            return false;
        }
    }
    *g = Some(now);
    true
}

/// Delay so the audio stack re-enumerates before we open a new stream.
pub async fn reopen_audio_after_system_resume(app: &AppHandle) {
    tokio::time::sleep(Duration::from_millis(400)).await;

    if app.try_state::<AudioEngine>().is_none() {
        return;
    }

    // The locks and the wait for stream attachments block: on a blocking thread, not on one
    // of the async workers (those also run the IPC commands).
    let idle_app = app.clone();
    let handled_idle = tauri::async_runtime::spawn_blocking(move || {
        let state = idle_app.state::<AudioEngine>();
        let engine = state.inner();
        let _stream_guard = engine.stream_open_lock.lock().unwrap();
        if output_stream_is_needed(engine) {
            return false;
        }
        wait_for_stream_attachments_locked(engine);
        let _commit_guard = engine.playback_commit_lock.lock().unwrap();
        if output_stream_is_needed(engine) {
            return true;
        }
        if engine.stream_handle.lock().unwrap().is_some() {
            teardown_playback_sinks_for_idle_release(engine);
            let _ = request_stream_release_after_attachments_locked(engine);
            let _ = idle_app.emit("audio:output-released", ());
        }
        true
    })
    .await
    .unwrap_or(true);
    if handled_idle {
        return;
    }

    let Some(state) = app.try_state::<AudioEngine>() else {
        return;
    };
    let device_name = state.inner().selected_device.lock().unwrap().clone();

    match reopen_output_stream_with_retry(app, device_name, ReopenNotify::DeviceChanged).await {
        Ok(ReopenOutcome::Reopened) => {
            crate::app_eprintln!("[psysonic] audio output reopened after system resume")
        }
        Ok(ReopenOutcome::Superseded) => {}
        Err(error) => crate::app_eprintln!(
            "[psysonic] audio: stream reopen failed after system resume: {error}"
        ),
    }
}
