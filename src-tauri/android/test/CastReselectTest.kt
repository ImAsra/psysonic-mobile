package dev.psysonic.player

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class CastReselectTest {

  private val tv = "192.0.2.10/Receiver"

  // ── The measured flicker: selected, gone for about 200 ms, listed again.

  @Test
  fun aReceiverThatFlickersRightAfterSelectingIsSelectedAgain() {
    val reselect = CastReselect()
    reselect.requested(tv, now = 0)
    assertTrue(reselect.lost(now = 60))
    assertNull(reselect.next(listed = emptyList(), now = 150))
    assertEquals(tv, reselect.next(listed = listOf(tv), now = 250))
  }

  @Test
  fun aLossIsAnsweredWithOneSelectionOnly() {
    val reselect = CastReselect()
    reselect.requested(tv, now = 0)
    reselect.lost(now = 60)
    assertEquals(tv, reselect.next(listed = listOf(tv), now = 250))
    // The route keeps changing while the new session starts: no second selection.
    assertNull(reselect.next(listed = listOf(tv), now = 300))
  }

  @Test
  fun anotherReceiverInTheListDoesNotCount() {
    val reselect = CastReselect()
    reselect.requested(tv, now = 0)
    reselect.lost(now = 60)
    assertNull(reselect.next(listed = listOf("192.0.2.20/Other receiver"), now = 250))
    assertEquals(tv, reselect.next(listed = listOf("192.0.2.20/Other receiver", tv), now = 400))
  }

  // ── Where it stops.

  @Test
  fun nothingIsSelectedWithoutALoss() {
    val reselect = CastReselect()
    reselect.requested(tv, now = 0)
    assertNull(reselect.next(listed = listOf(tv), now = 250))
  }

  @Test
  fun aConnectedSessionIsNotSelectedAgainWhenItEnds() {
    val reselect = CastReselect()
    reselect.requested(tv, now = 0)
    reselect.clear()
    assertFalse(reselect.lost(now = 60_000))
    assertNull(reselect.next(listed = listOf(tv), now = 60_100))
  }

  @Test
  fun itGivesUpAfterTheTriesAreUsed() {
    val reselect = CastReselect(retries = 2)
    reselect.requested(tv, now = 0)
    assertTrue(reselect.lost(now = 60))
    assertEquals(tv, reselect.next(listed = listOf(tv), now = 250))
    assertTrue(reselect.lost(now = 300))
    assertEquals(tv, reselect.next(listed = listOf(tv), now = 500))
    assertFalse(reselect.lost(now = 560))
    assertNull(reselect.pending)
  }

  @Test
  fun itGivesUpWhenTheReceiverStaysAwayTooLong() {
    val reselect = CastReselect(giveUpAfterMs = 10_000)
    reselect.requested(tv, now = 0)
    assertTrue(reselect.lost(now = 60))
    assertNull(reselect.next(listed = listOf(tv), now = 10_001))
    assertNull(reselect.pending)
  }

  @Test
  fun aLateLossIsNotRetried() {
    val reselect = CastReselect(giveUpAfterMs = 10_000)
    reselect.requested(tv, now = 0)
    assertFalse(reselect.lost(now = 12_000))
  }

  // ── A receiver that does not come back: the failure is reported after the wait.

  @Test
  fun aReceiverThatStaysAwayExpiresOnce() {
    val reselect = CastReselect(giveUpAfterMs = 10_000)
    reselect.requested(tv, now = 0)
    reselect.lost(now = 60)
    assertFalse(reselect.expired(now = 9_000))
    assertTrue(reselect.expired(now = 10_100))
    assertFalse(reselect.expired(now = 10_200))
    assertNull(reselect.pending)
  }

  @Test
  fun aReceiverThatCameBackDoesNotExpire() {
    val reselect = CastReselect(giveUpAfterMs = 10_000)
    reselect.requested(tv, now = 0)
    reselect.lost(now = 60)
    reselect.next(listed = listOf(tv), now = 250)
    assertFalse(reselect.expired(now = 10_100))
  }

  @Test
  fun aRequestWithoutALossDoesNotExpire() {
    val reselect = CastReselect(giveUpAfterMs = 10_000)
    reselect.requested(tv, now = 0)
    assertFalse(reselect.expired(now = 10_100))
  }

  @Test
  fun aNewRequestStartsWithAllTries() {
    val reselect = CastReselect(retries = 1)
    reselect.requested(tv, now = 0)
    reselect.lost(now = 60)
    reselect.next(listed = listOf(tv), now = 250)
    assertFalse(reselect.lost(now = 300))
    reselect.requested(tv, now = 20_000)
    assertTrue(reselect.lost(now = 20_060))
    assertEquals(tv, reselect.next(listed = listOf(tv), now = 20_250))
  }
}
