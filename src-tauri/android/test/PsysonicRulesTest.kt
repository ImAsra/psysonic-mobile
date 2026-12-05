package dev.psysonic.player

import android.media.AudioManager
import dev.psysonic.player.PsysonicRules.FocusAnswer
import dev.psysonic.player.PsysonicRules.IdleRelease
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class PsysonicRulesTest {

  // ── Idle release of the media service (a long call).

  @Test
  fun aCallHoldingThePauseKeepsTheService() {
    assertEquals(IdleRelease.Postpone, PsysonicRules.idleRelease(playing = false, resumeOnFocusGain = true))
  }

  @Test
  fun aPlainLongPauseReleasesTheService() {
    assertEquals(IdleRelease.Release, PsysonicRules.idleRelease(playing = false, resumeOnFocusGain = false))
  }

  @Test
  fun playingMusicIsNeverReleased() {
    assertEquals(IdleRelease.Skip, PsysonicRules.idleRelease(playing = true, resumeOnFocusGain = false))
    assertEquals(IdleRelease.Skip, PsysonicRules.idleRelease(playing = true, resumeOnFocusGain = true))
  }

  // ── Audio focus request.

  private fun answer(result: Int) = PsysonicRules.focusAnswer(
    result,
    granted = AudioManager.AUDIOFOCUS_REQUEST_GRANTED,
    delayed = AudioManager.AUDIOFOCUS_REQUEST_DELAYED,
  )

  @Test
  fun grantedFocusPlays() {
    assertEquals(FocusAnswer.Play, answer(AudioManager.AUDIOFOCUS_REQUEST_GRANTED))
  }

  @Test
  fun delayedFocusDuringACallWaitsAndThenPlays() {
    assertEquals(FocusAnswer.WaitForCall, answer(AudioManager.AUDIOFOCUS_REQUEST_DELAYED))
  }

  @Test
  fun refusedFocusPauses() {
    assertEquals(FocusAnswer.Pause, answer(AudioManager.AUDIOFOCUS_REQUEST_FAILED))
  }

  @Test
  fun onlyAShortLossDuringPlaybackResumes() {
    assertTrue(PsysonicRules.resumeAfterLoss(transient = true, playing = true))
    assertFalse(PsysonicRules.resumeAfterLoss(transient = true, playing = false))
    assertFalse(PsysonicRules.resumeAfterLoss(transient = false, playing = true))
  }

  // ── Who may browse the car service.

  private val own = "dev.psysonic.player"
  private val cars = setOf("com.google.android.projection.gearhead", "com.android.car.media")

  private fun trusted(client: String, uid: Int, systemApp: Boolean = false) =
    PsysonicRules.trustedBrowser(client, uid, own, ownUid = 10100, systemUid = 1000, carClients = cars) { systemApp }

  @Test
  fun theCarAndTheAppBrowse() {
    assertTrue(trusted("com.google.android.projection.gearhead", 10200))
    assertTrue(trusted(own, 10100))
  }

  @Test
  fun systemAppsBrowse() {
    assertTrue(trusted("android", 1000))
    assertTrue(trusted("com.android.systemui", 10300, systemApp = true))
  }

  @Test
  fun anyOtherAppGetsNoLists() {
    assertFalse(trusted("com.example.reader", 10400))
  }

  // ── Widget and tile actions.

  @Test
  fun anActionNeedsTheInstallationToken() {
    assertTrue(PsysonicRules.actionAllowed("secret", "secret"))
    assertFalse(PsysonicRules.actionAllowed(null, "secret"))
    assertFalse(PsysonicRules.actionAllowed("guess", "secret"))
    assertFalse(PsysonicRules.actionAllowed("", ""))
  }
}
