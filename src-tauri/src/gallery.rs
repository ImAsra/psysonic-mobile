//! Rewind's "save every page" on the iPhone: one PNG at a time into the photo library
//! (`ios/photos.rs`). Android saves through its own bridge (`PsysonicFiles.saveImageToGallery`)
//! and the desktop keeps its save dialog, so elsewhere this answers "unsupported".

/// Adds the PNG at `path` to the photo library (iOS only).
#[tauri::command]
#[specta::specta]
pub async fn save_image_to_photos(path: String) -> Result<(), String> {
    save(path).await
}

#[cfg(target_os = "ios")]
async fn save(path: String) -> Result<(), String> {
    tauri::async_runtime::spawn_blocking(move || crate::ios::photos::save_png(&path))
        .await
        .map_err(|e| e.to_string())?
}

#[cfg(not(target_os = "ios"))]
async fn save(path: String) -> Result<(), String> {
    let _ = path;
    Err("unsupported".to_string())
}
