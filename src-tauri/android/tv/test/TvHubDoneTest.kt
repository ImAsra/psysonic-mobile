package dev.psysonic.player

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class TvHubDoneTest {
  @Test fun shortWithoutScreenReader() {
    assertEquals(1_200L, TvRules.hubDoneMs(screenReader = false))
  }

  @Test fun screenReaderGetsTimeToReadIt() {
    assertTrue(TvRules.hubDoneMs(screenReader = true) >= 5_000L)
  }
}
