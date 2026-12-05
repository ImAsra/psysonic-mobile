package dev.psysonic.player

import org.junit.Assert.assertEquals
import org.junit.Test

/**
 * Seek steps (5.7, measured 05.12.2026 on the projector): three fast "forward" presses moved
 * 10 s, because each one counted from the position the engine had not updated yet.
 */
class TvSeekAimTest {
  @Test fun fastStepsAddUp() {
    val aim = TvSeekAim()
    assertEquals(79.0, aim.next(position = 69.0, step = 10.0, duration = 158.0, now = 0), 0.0)
    assertEquals(89.0, aim.next(position = 69.0, step = 10.0, duration = 158.0, now = 200), 0.0)
    assertEquals(99.0, aim.next(position = 69.0, step = 10.0, duration = 158.0, now = 400), 0.0)
  }

  @Test fun aStepAfterAPauseStartsFromThePlayingPosition() {
    val aim = TvSeekAim()
    aim.next(position = 69.0, step = 10.0, duration = 158.0, now = 0)
    assertEquals(95.0, aim.next(position = 85.0, step = 10.0, duration = 158.0, now = 5_000), 0.0)
  }

  @Test fun stepsStayInsideTheSong() {
    val aim = TvSeekAim()
    assertEquals(158.0, aim.next(position = 150.0, step = 10.0, duration = 158.0, now = 0), 0.0)
    assertEquals(158.0, aim.next(position = 150.0, step = 10.0, duration = 158.0, now = 100), 0.0)
    assertEquals(0.0, TvSeekAim().next(position = 4.0, step = -10.0, duration = 158.0, now = 0), 0.0)
  }

  @Test fun backAndForthCancelOut() {
    val aim = TvSeekAim()
    aim.next(position = 60.0, step = 10.0, duration = 0.0, now = 0)
    assertEquals(60.0, aim.next(position = 60.0, step = -10.0, duration = 0.0, now = 300), 0.0)
  }
}
