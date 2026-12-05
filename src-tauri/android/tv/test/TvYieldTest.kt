package dev.psysonic.player

import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class TvYieldTest {

  private class Calls {
    var paused = false
    var resumed = false
    var answered: Boolean? = null
  }

  private fun yieldWith(wasPlaying: Boolean, saved: Boolean): Calls = runBlocking {
    val calls = Calls()
    tvYield(
      wasPlaying = wasPlaying,
      pause = { calls.paused = true },
      save = { saved },
      resume = { calls.resumed = true },
      answer = { ok -> calls.answered = ok },
    )
    calls
  }

  @Test
  fun aHandoverThatCouldNotSaveKeepsTheMusicHere() {
    val calls = yieldWith(wasPlaying = true, saved = false)
    assertTrue(calls.resumed)
    assertEquals(false, calls.answered)
  }

  @Test
  fun aSavedHandoverStaysPaused() {
    val calls = yieldWith(wasPlaying = true, saved = true)
    assertTrue(calls.paused)
    assertFalse(calls.resumed)
    assertEquals(true, calls.answered)
  }

  @Test
  fun aPausedTvStaysPausedEvenWhenSavingFails() {
    val calls = yieldWith(wasPlaying = false, saved = false)
    assertFalse(calls.resumed)
    assertEquals(false, calls.answered)
  }
}
