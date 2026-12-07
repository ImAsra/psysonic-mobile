//! Keeps every web view on the app's own pages.
//!
//! A link in server-provided HTML (album notes, artist bios) would otherwise load
//! the remote site in the app's main frame: the app is gone, and the site can reach
//! the native bridges the Android shell adds to the web view. The frontend opens such
//! links in the system browser; this guard refuses whatever gets past it.

use tauri::{plugin::TauriPlugin, Runtime};
use url::Url;

/// Hosts the app's own pages and protocols are served from, per platform and in dev.
const APP_HOSTS: &[&str] = &[
    "tauri.localhost",
    "ipc.localhost",
    "asset.localhost",
    "localhost",
    "127.0.0.1",
];

/// True for the app's own pages: the bundled frontend, the dev server, and the
/// in-page schemes a web view navigates to without leaving the app.
pub(crate) fn is_app_url(url: &Url) -> bool {
    match url.scheme() {
        "tauri" | "asset" | "ipc" | "about" | "blob" | "data" => true,
        "http" | "https" => url.host_str().is_some_and(|host| APP_HOSTS.contains(&host)),
        _ => false,
    }
}

pub(crate) fn init<R: Runtime>() -> TauriPlugin<R> {
    tauri::plugin::Builder::new("navigation-guard")
        .on_navigation(|_webview, url| {
            let allowed = is_app_url(url);
            if !allowed {
                crate::app_eprintln!(
                    "[psysonic] navigation outside the app blocked: {}",
                    url.scheme()
                );
            }
            allowed
        })
        .build()
}

#[cfg(test)]
mod tests {
    use super::is_app_url;
    use url::Url;

    fn allowed(url: &str) -> bool {
        is_app_url(&Url::parse(url).unwrap())
    }

    #[test]
    fn app_pages_stay_allowed() {
        assert!(allowed("http://tauri.localhost/index.html"));
        assert!(allowed("https://tauri.localhost/#/album/1"));
        assert!(allowed("tauri://localhost/index.html"));
        assert!(allowed("http://localhost:1420/"));
        assert!(allowed("about:blank"));
    }

    #[test]
    fn remote_sites_and_other_schemes_are_refused() {
        assert!(!allowed("https://www.last.fm/music/Band"));
        assert!(!allowed("http://example.com/"));
        assert!(!allowed("https://tauri.localhost.example.com/"));
        assert!(!allowed("javascript:alert(1)"));
        assert!(!allowed("file:///etc/passwd"));
        assert!(!allowed("intent://scan/#Intent;scheme=zxing;end"));
    }
}
