package dev.psysonic.player

import org.junit.Assert.assertEquals
import org.junit.Test

class TvSpokenTest {
  @Test fun noteIsReadAfterTheLabel() {
    assertEquals("Crossfade, Songs blend into each other", TvRules.spoken("Crossfade", "Songs blend into each other"))
  }

  @Test fun emptyPartsAreLeftOut() {
    assertEquals("Off", TvRules.spoken("Off", null))
    assertEquals("Off", TvRules.spoken("Off", ""))
    assertEquals("Off", TvRules.spoken("Off", "  "))
  }

  @Test fun moreThanTwoParts() {
    assertEquals("3, Title, 4:05", TvRules.spoken("3", "Title", null, "4:05"))
  }
}
