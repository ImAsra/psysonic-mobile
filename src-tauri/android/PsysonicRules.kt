package dev.psysonic.player

/**
 * The decisions behind playback, focus and access, free of Android objects so the unit tests
 * (`src-tauri/android/test`) can run them on the JVM. The callers pass Android's values in.
 */
object PsysonicRules {

  enum class IdleRelease { Skip, Postpone, Release }

  /**
   * A pause long past releases the media service. Not while music plays, and not while a call
   * holds the pause: released then, the service could not start again from the background
   * when the call ended, and the music played on without its notification.
   */
  fun idleRelease(playing: Boolean, resumeOnFocusGain: Boolean): IdleRelease = when {
    playing -> IdleRelease.Skip
    resumeOnFocusGain -> IdleRelease.Postpone
    else -> IdleRelease.Release
  }

  enum class FocusAnswer { Play, WaitForCall, Pause }

  /**
   * What the answer to a focus request means for playback. `delayed` comes during a call:
   * focus follows when the call ends, until then the music waits. Anything else refused it.
   */
  fun focusAnswer(result: Int, granted: Int, delayed: Int): FocusAnswer = when (result) {
    granted -> FocusAnswer.Play
    delayed -> FocusAnswer.WaitForCall
    else -> FocusAnswer.Pause
  }

  /** A lost focus resumes on its return only if it was a short loss (a call) during playback. */
  fun resumeAfterLoss(transient: Boolean, playing: Boolean): Boolean = transient && playing

  /**
   * Who may browse the car service's lists: the car, the app itself and system apps (the
   * system's media resumption). Any other app gets an empty root and can only control.
   */
  fun trustedBrowser(
    client: String,
    clientUid: Int,
    ownPackage: String,
    ownUid: Int,
    systemUid: Int,
    carClients: Set<String>,
    isSystemApp: () -> Boolean,
  ): Boolean = when {
    client == ownPackage || client in carClients -> true
    clientUid == systemUid || clientUid == ownUid -> true
    else -> isSystemApp()
  }

  /** A widget or tile action runs only with the installation's own token. */
  fun actionAllowed(given: String?, expected: String): Boolean =
    given != null && expected.isNotEmpty() && given == expected

  /** Android's line between a phone and a large screen (tablet, unfolded foldable). */
  const val LARGE_SCREEN_DP = 600

  /**
   * The orientation the activity asks for. A large screen turns freely, as the iPad does
   * (Android 16 ignores a lock there anyway). A phone stays upright unless the web layer
   * allows landscape (the full-screen player). Checked again on every screen change, so a
   * foldable gets the right one folded and unfolded.
   */
  fun screenOrientation(smallestWidthDp: Int, landscapeAllowed: Boolean, free: Int, user: Int, portrait: Int): Int =
    when {
      smallestWidthDp >= LARGE_SCREEN_DP -> free
      landscapeAllowed -> user
      else -> portrait
    }
}
