//! Calls the app makes around the engine's output stream. iOS activates its audio session
//! only when the output opens and gives it back when the idle output is released: activated
//! at process start, it stopped other apps' audio as soon as Psysonic merely opened.

use std::sync::OnceLock;

struct Hooks {
    opening: fn(),
    released: fn(),
}

static HOOKS: OnceLock<Hooks> = OnceLock::new();

/// Set once at startup; later calls are ignored.
pub fn set_output_hooks(opening: fn(), released: fn()) {
    let _ = HOOKS.set(Hooks { opening, released });
}

/// The output stream is about to open (stream thread).
pub(crate) fn output_opening() {
    if let Some(h) = HOOKS.get() {
        (h.opening)();
    }
}

/// The idle output stream was released.
pub(crate) fn output_released() {
    if let Some(h) = HOOKS.get() {
        (h.released)();
    }
}
