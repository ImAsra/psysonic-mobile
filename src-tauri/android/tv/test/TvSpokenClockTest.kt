package dev.psysonic.player

import org.junit.Assert.assertEquals
import org.junit.Test

/**
 * The seek bar's spoken state (4.4, measured 05.12.2026 with TalkBack on the projector): it
 * changed with every progress tick, and TalkBack announced it again every ~3.6 s. It now
 * changes only when the bar gains focus or the user seeks.
 */
class TvSpokenClockTest {
  @Test fun playbackTicksDoNotChangeWhatIsSpoken() {
    val clock = TvSpokenClock()
    clock.renew("0:24 / 2:38")
    assertEquals("0:24 / 2:38", clock.spoken("0:25 / 2:38"))
    assertEquals("0:24 / 2:38", clock.spoken("0:31 / 2:38"))
  }

  @Test fun aSeekRenewsIt() {
    val clock = TvSpokenClock()
    clock.renew("0:24 / 2:38")
    clock.renew("0:34 / 2:38")
    assertEquals("0:34 / 2:38", clock.spoken("0:25 / 2:38"))
  }

  @Test fun beforeAnyRenewItSaysTheCurrentTime() {
    assertEquals("1:09 / 2:38", TvSpokenClock().spoken("1:09 / 2:38"))
  }
}
