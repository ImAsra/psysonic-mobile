//! Debug builds only, for the iPad screenshot job (`.github/workflows/ios-ipad-sim.yml`).
//! `xcrun simctl` can neither turn a simulator nor type into the app, so the job hands over
//! what it needs when it launches the app (`SIMCTL_CHILD_*`):
//!
//! - `PSYSONIC_TEST_ORIENTATION=landscape`: the window scene turns to landscape; the
//!   scene's orientation before and after, and UIKit's refusal if any, go to the app log,
//!   which the job reads and keeps. On the iPad UIKit takes the request only from an app
//!   that requires full screen, which the job's build does,
//! - `PSYSONIC_TEST_LOGIN`: `{"url","username","password"}` of the job's own throwaway
//!   server; the login form is filled and sent when it shows,
//! - `PSYSONIC_TEST_ROUTE`: the page to open once logged in (`/album/<id>`).
//!
//! Without them nothing happens. Release builds (TestFlight) do not contain this module.
//! The page side is `sim_screenshots.js`, tested in
//! `src/features/mobileShell/ios/simScreenshots.test.ts`.

use std::time::Duration;

use block2::{Block, RcBlock};
use objc2::rc::{Allocated, Retained};
use objc2::runtime::AnyObject;
use objc2::{class, msg_send};
use objc2_foundation::NSString;
use tauri::{AppHandle, Manager};

/// `UIInterfaceOrientationMaskLandscapeRight`: one side only, so the scene always ends up as
/// `UIInterfaceOrientationLandscapeRight` (3) and the job knows which way to turn the
/// pictures back upright.
const MASK_LANDSCAPE: usize = 1 << 3;

/// The script is offered to the page this often and this many times: it runs once per page
/// load, as soon as there is a page.
const OFFER_EVERY: Duration = Duration::from_millis(1500);
const OFFERS: u32 = 40;
/// The offer that asks for landscape, and the later one that logs where the scene ended up.
const TURN_AT: u32 = 1;
const LOG_TURN_AT: u32 = 4;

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
                if landscape && offer == TURN_AT {
                    let _ = window.with_webview(|webview| {
                        // SAFETY: with_webview runs on the main thread, and the pointer is
                        // the window's live root view controller.
                        unsafe { turn_to_landscape(webview.view_controller().cast()) };
                    });
                }
                if landscape && offer == LOG_TURN_AT {
                    let _ = window.with_webview(|webview| {
                        // SAFETY: as above.
                        unsafe {
                            log_orientation("after the request", webview.view_controller().cast())
                        };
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
    log_orientation("before the request", controller);
    let scene = window_scene(controller);
    if scene.is_null() {
        return;
    }
    let preferences: Allocated<AnyObject> =
        msg_send![class!(UIWindowSceneGeometryPreferencesIOS), alloc];
    let preferences: Retained<AnyObject> =
        msg_send![preferences, initWithInterfaceOrientations: MASK_LANDSCAPE];
    let on_error: RcBlock<dyn Fn(*mut AnyObject)> = RcBlock::new(|error: *mut AnyObject| {
        crate::app_eprintln!(
            "[sim-screenshots] landscape refused: {}",
            describe_error(error)
        );
    });
    let handler: Option<&Block<dyn Fn(*mut AnyObject)>> = Some(&*on_error);
    let () = msg_send![
        scene,
        requestGeometryUpdateWithPreferences: &*preferences,
        errorHandler: handler
    ];
    crate::app_eprintln!("[sim-screenshots] landscape requested");
}

/// The window scene of tao's root view controller, or null.
///
/// # Safety
/// `controller` is null or tao's root view controller, and this runs on the main thread.
unsafe fn window_scene(controller: *mut AnyObject) -> *mut AnyObject {
    if controller.is_null() {
        return std::ptr::null_mut();
    }
    let view: *mut AnyObject = msg_send![controller, view];
    if view.is_null() {
        return std::ptr::null_mut();
    }
    let window: *mut AnyObject = msg_send![view, window];
    if window.is_null() {
        return std::ptr::null_mut();
    }
    msg_send![window, windowScene]
}

/// Logs the scene's `UIInterfaceOrientation` (1 upright, 3 and 4 landscape) and the
/// `UIInterfaceOrientationMask` the root view controller allows (landscape is 24).
///
/// # Safety
/// As `window_scene`.
unsafe fn log_orientation(when: &str, controller: *mut AnyObject) {
    let scene = window_scene(controller);
    if scene.is_null() {
        crate::app_eprintln!("[sim-screenshots] {when}: no window scene");
        return;
    }
    let geometry: *mut AnyObject = msg_send![scene, effectiveGeometry];
    let orientation: isize = if geometry.is_null() {
        0
    } else {
        msg_send![geometry, interfaceOrientation]
    };
    let allowed: usize = msg_send![controller, supportedInterfaceOrientations];
    crate::app_eprintln!(
        "[sim-screenshots] {when}: scene orientation {orientation}, controller allows {allowed}"
    );
}

/// `localizedDescription (domain code)` of an NSError.
fn describe_error(error: *mut AnyObject) -> String {
    if error.is_null() {
        return "no error given".to_string();
    }
    // SAFETY: UIKit hands the error handler an NSError.
    let (text, domain, code) = unsafe {
        let text: Option<Retained<NSString>> = msg_send![error, localizedDescription];
        let domain: Option<Retained<NSString>> = msg_send![error, domain];
        let code: isize = msg_send![error, code];
        (text, domain, code)
    };
    let text = text.map(|text| text.to_string()).unwrap_or_default();
    let domain = domain.map(|domain| domain.to_string()).unwrap_or_default();
    format!("{text} ({domain} {code})")
}
