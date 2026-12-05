//! Rewind saves its pages as pictures to the photo library ("save every page" on the phone).
//! Only adding is asked for (add-only access): the app never reads the library. The first
//! save asks the user; a refusal answers "permission" so the page can say where to allow it.

use std::sync::mpsc;

use block2::RcBlock;
use objc2_foundation::{NSString, NSURL};
use objc2_photos::{
    PHAccessLevel, PHAssetCreationRequest, PHAssetResourceType, PHAuthorizationStatus,
    PHPhotoLibrary,
};

/// Adds the PNG at `path` to the photo library. Blocks until it is written: call it off the
/// main thread (the waiting would freeze the UI, and the permission prompt needs that thread).
pub(crate) fn save_png(path: &str) -> Result<(), String> {
    authorize()?;
    let url = NSURL::fileURLWithPath(&NSString::from_str(path));
    let change = RcBlock::new(move || {
        // SAFETY: called by PhotoKit inside its change block, the only place a creation
        // request may be made; the URL is a file URL to a finished PNG.
        unsafe {
            let request = PHAssetCreationRequest::creationRequestForAsset();
            request.addResourceWithType_fileURL_options(PHAssetResourceType::Photo, &url, None);
        }
    });
    // SAFETY: the shared library is a framework singleton; the block pointer stays valid
    // because `change` lives until this synchronous call returns.
    unsafe {
        PHPhotoLibrary::sharedPhotoLibrary()
            .performChangesAndWait_error(RcBlock::as_ptr(&change))
            .map_err(|e| e.localizedDescription().to_string())
    }
}

fn authorize() -> Result<(), String> {
    let level = PHAccessLevel::AddOnly;
    // SAFETY: plain status query on the framework class.
    let mut status = unsafe { PHPhotoLibrary::authorizationStatusForAccessLevel(level) };
    if status == PHAuthorizationStatus::NotDetermined {
        let (tx, rx) = mpsc::channel();
        let handler = RcBlock::new(move |answer: PHAuthorizationStatus| {
            let _ = tx.send(answer);
        });
        // SAFETY: the handler block is retained by PhotoKit until it has answered.
        unsafe { PHPhotoLibrary::requestAuthorizationForAccessLevel_handler(level, &handler) };
        status = rx.recv().map_err(|e| e.to_string())?;
    }
    if status == PHAuthorizationStatus::Authorized || status == PHAuthorizationStatus::Limited {
        Ok(())
    } else {
        Err("permission".to_string())
    }
}
