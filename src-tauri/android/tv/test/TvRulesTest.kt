package dev.psysonic.player

import dev.psysonic.player.TvRules.AfterFailure
import dev.psysonic.player.TvRules.Toggle
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class TvRulesTest {

  @Test
  fun aFailedSongMovesOnToTheNext() {
    assertEquals(AfterFailure.SkipToNext, TvRules.afterFailure(failuresInRow = 1, hasNext = true))
  }

  @Test
  fun theLastSongFailingStopsTheQueue() {
    assertEquals(AfterFailure.Stop, TvRules.afterFailure(failuresInRow = 1, hasNext = false))
  }

  @Test
  fun aDeadNetworkStopsAfterAFewSongs() {
    assertEquals(AfterFailure.SkipToNext, TvRules.afterFailure(TvRules.MAX_FAILURES_IN_ROW - 1, hasNext = true))
    assertEquals(AfterFailure.Stop, TvRules.afterFailure(TvRules.MAX_FAILURES_IN_ROW, hasNext = true))
  }

  @Test
  fun playAfterAFailedSongStartsItAnew() {
    assertEquals(Toggle.Restart, TvRules.toggle(playing = false, needsStart = true))
  }

  @Test
  fun plainPauseAndResume() {
    assertEquals(Toggle.Pause, TvRules.toggle(playing = true, needsStart = false))
    assertEquals(Toggle.Pause, TvRules.toggle(playing = true, needsStart = true))
    assertEquals(Toggle.Resume, TvRules.toggle(playing = false, needsStart = false))
  }

  // ── Radio and the media session.

  @Test
  fun aPlayingStationHoldsTheSession() {
    assertEquals(TvRules.Session.ShowStation, TvRules.session(radioOn = true, queuePlaying = false))
  }

  @Test
  fun aStoppedStationHandsBackToTheQueueOrPauses() {
    assertEquals(TvRules.Session.ShowSong, TvRules.session(radioOn = false, queuePlaying = true))
    assertEquals(TvRules.Session.Paused, TvRules.session(radioOn = false, queuePlaying = false))
  }

  @Test
  fun theRemotesPauseStopsTheStation() {
    assertEquals(TvRules.Command.StopRadio, TvRules.command("pause", radioOn = true))
    assertEquals(TvRules.Command.StopRadio, TvRules.command("stop", radioOn = true))
    assertEquals(TvRules.Command.Ignore, TvRules.command("next", radioOn = true))
    assertEquals(TvRules.Command.Queue, TvRules.command("pause", radioOn = false))
  }

  // ── Removing a server.

  @Test
  fun removingTheQueuesServerStopsIt() {
    assertTrue(TvRules.removalStopsQueue("a", queueServerId = "a", songServerIds = listOf(null, null)))
  }

  @Test
  fun aSongOfTheRemovedServerMixedInStopsIt() {
    assertTrue(TvRules.removalStopsQueue("b", queueServerId = "a", songServerIds = listOf(null, "b")))
  }

  @Test
  fun anotherServerLeavesTheQueuePlaying() {
    assertFalse(TvRules.removalStopsQueue("c", queueServerId = "a", songServerIds = listOf(null, "b")))
  }
}
