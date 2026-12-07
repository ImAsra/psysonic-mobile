package dev.psysonic.player

import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class TvTakeoverTest {

  private class Calls {
    var played = false
    var startedAt: Int? = null
    var failedWith: String? = null
  }

  private fun takeover(loaded: Boolean, oldQueueThere: Boolean, fresh: Boolean = false, loadedIndex: Int = 0): Calls = runBlocking {
    val calls = Calls()
    tvTakeover(
      fresh = fresh,
      load = { loaded },
      hasSong = { oldQueueThere },
      loadedIndex = { loadedIndex },
      startAt = { calls.startedAt = it },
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
    assertEquals(null, calls.startedAt)
    assertEquals(null, calls.failedWith)
  }

  @Test
  fun aFreshHandoverStartsTheSongItsQueueStandsOn() {
    // The desktop saves the album with the clicked song as the current one (here the 5th):
    // that song plays, from its start, as on the phone. The TV played the 1st (06.12.2026).
    val calls = takeover(loaded = true, oldQueueThere = true, fresh = true, loadedIndex = 4)
    assertEquals(4, calls.startedAt)
    assertTrue(calls.played)
  }

  @Test
  fun aFreshHandoverOfACardStartsAtTheTop() {
    val calls = takeover(loaded = true, oldQueueThere = true, fresh = true, loadedIndex = 0)
    assertEquals(0, calls.startedAt)
  }
}
