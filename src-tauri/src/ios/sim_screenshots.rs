//! Debug builds only, for the iPad screenshot job (`.github/workflows/ios-ipad-sim.yml`).
//! `xcrun simctl` can neither turn a simulator nor type into the app, so the job hands over
//! what it needs when it launches the app (`SIMCTL_CHILD_*`):
//!
//! - `PSYSONIC_TEST_ORIENTATION=landscape`: the window scene turns to landscape,
//! - `PSYSONIC_TEST_LOGIN`: `{"url","username","password"}` of the job's own throwaway
//!   server; the login form is filled and sent when it shows,
//! - `PSYSONIC_TEST_ROUTE`: the page to open once logged in (`/album/<id>`).
//!
//! Without them nothing happens. Release builds (TestFlight) do not contain this module.
//! The page side is `sim_screenshots.js`, tested in
//! `src/features/mobileShell/ios/simScreenshots.test.ts`.

use std::time::Duration;

use block2::Block;
use objc2::rc::{Allocated, Retained};
use objc2::runtime::AnyObject;
use objc2::{class, msg_send};
use tauri::{AppHandle, Manager};

/// `UIInterfaceOrientationMaskLandscape` (both sides).
const MASK_LANDSCAPE: usize = (1 << 3) | (1 << 4);

/// The script is offered to the page this often and this many times: it runs once per page
/// load, as soon as there is a page.
const OFFER_EVERY: Duration = Duration::from_millis(1500);
const OFFERS: u32 = 40;

const PAGE_SCRIPT: &str = include_str!("sim_screenshots.js");

pub(crate) fn start(app: &AppHandle) {
    let landscape =
        std::env::var("PSYSONIC_TEST_ORIENTATION").is_ok_and(|value| value == "landscape");
    let login = std::env::var("PSYSONIC_TEST_LOGIN").ok();
    let route = std::env::var("PSYSONIC_TEST_ROUTE").ok();
    if !landscape && login.is_none() && route.is_none() {
        return;
    }
    let script = format!(
        "window.__psySimTest = {};\n{PAGE_SCRIPT}",
        serde_json::json!({ "login": login, "route": route })
    );
    let handle = app.clone();
    std::thread::spawn(move || {
        for offer in 0..OFFERS {
            std::thread::sleep(OFFER_EVERY);
            for window in handle.webview_windows().into_values() {
                if landscape && offer == 1 {
                    let _ = window.with_webview(|webview| {
                        // SAFETY: with_webview runs on the main thread, and the pointer is
                        // the window's live root view controller.
                        unsafe { turn_to_landscape(webview.view_controller().cast()) };
                    });
                }
                let _ = window.eval(script.as_str());
            }
        }
    });
}

/// # Safety
/// `controller` is null or tao's root view controller, and this runs on the main thread.
unsafe fn turn_to_landscape(controller: *mut AnyObject) {
    if controller.is_null() {
        return;
    }
    let view: *mut AnyObject = msg_send![controller, view];
    if view.is_null() {
        return;
    }
    let window: *mut AnyObject = msg_send![view, window];
    if window.is_null() {
        return;
    }
    let scene: *mut AnyObject = msg_send![window, windowScene];
    if scene.is_null() {
        return;
    }
    let preferences: Allocated<AnyObject> =
        msg_send![class!(UIWindowSceneGeometryPreferencesIOS), alloc];
    let preferences: Retained<AnyObject> =
        msg_send![preferences, initWithInterfaceOrientations: MASK_LANDSCAPE];
    let no_handler: Option<&Block<dyn Fn(*mut AnyObject)>> = None;
    let () = msg_send![
        scene,
        requestGeometryUpdateWithPreferences: &*preferences,
        errorHandler: no_handler
    ];
}
