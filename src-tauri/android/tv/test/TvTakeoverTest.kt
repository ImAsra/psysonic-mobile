package dev.psysonic.player

import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class TvTakeoverTest {

  private class Calls {
    var played = false
    var jumped = false
    var failedWith: String? = null
  }

  private fun takeover(loaded: Boolean, oldQueueThere: Boolean, fresh: Boolean = false): Calls = runBlocking {
    val calls = Calls()
    tvTakeover(
      fresh = fresh,
      load = { loaded },
      hasSong = { oldQueueThere },
      jumpToStart = { calls.jumped = true },
      play = { calls.played = true },
      fail = { calls.failedWith = it },
    )
    calls
  }

  @Test
  fun aQueueThatDidNotLoadIsReportedNotTheOldOnePlayed() {
    val calls = takeover(loaded = false, oldQueueThere = true)
    assertFalse(calls.played)
    assertEquals("queue_unavailable", calls.failedWith)
  }

  @Test
  fun theHandedOverQueuePlays() {
    val calls = takeover(loaded = true, oldQueueThere = true)
    assertTrue(calls.played)
    assertEquals(null, calls.failedWith)
  }

  @Test
  fun aFreshHandoverStartsAtTheTop() {
    val calls = takeover(loaded = true, oldQueueThere = true, fresh = true)
    assertTrue(calls.jumped)
    assertTrue(calls.played)
  }
}
