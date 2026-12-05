package dev.psysonic.player

import dev.psysonic.player.TvRules.AfterFailure
import dev.psysonic.player.TvRules.Toggle
import org.junit.Assert.assertEquals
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
}
