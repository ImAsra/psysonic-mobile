package dev.psysonic.player

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class TvGroupSubtitleTest {

  @Test
  fun theSetValuesAreJoined() {
    assertEquals("Gapless · Equalizer Rock", tvGroupSubtitle("Gapless", "Equalizer Rock"))
  }

  @Test
  fun aValueNotLoadedYetIsLeftOut() {
    assertEquals("English", tvGroupSubtitle("English", null))
    assertEquals("Band photo", tvGroupSubtitle(null, "", "Band photo"))
  }

  @Test
  fun nothingKnownMeansNoSubtitleLine() {
    assertNull(tvGroupSubtitle(null))
    assertNull(tvGroupSubtitle(null, " "))
  }
}
