package dev.psysonic.player

import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** The genre page's mix button says how many songs it plays (it said 50 for a genre of 20). */
class TvGenreMixTest {
  private val more = File("src/main/java/dev/psysonic/player/TvMore.kt").readText()

  @Test fun aSmallGenreGivesAllOfItsSongs() {
    assertEquals(20, TvRules.genreMixSongs(songCount = 20, mixSize = 50))
    assertEquals(1, TvRules.genreMixSongs(songCount = 1, mixSize = 50))
  }

  @Test fun aLargeGenreGivesTheMixSize() {
    assertEquals(50, TvRules.genreMixSongs(songCount = 50, mixSize = 50))
    assertEquals(50, TvRules.genreMixSongs(songCount = 4000, mixSize = 50))
  }

  @Test fun anUnknownCountKeepsTheMixSize() {
    assertEquals(50, TvRules.genreMixSongs(songCount = 0, mixSize = 50))
  }

  @Test fun theButtonShowsTheCountOfTheChosenGenre() {
    assertTrue(more.contains("TvText.tracks(TvRules.genreMixSongs(chosen.songCount))"))
    assertFalse(more.contains("TvText.tracks(TV_GENRE_MIX_SIZE)"))
  }
}
