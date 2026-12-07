package dev.psysonic.player

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Test

class TvAlbumMetaTest {

  @Test
  fun theArtistHasItsOwnLineAndTheDetailsFollow() {
    assertEquals(
      listOf("Band", "2024 · 13 tracks · 41 min"),
      tvAlbumMeta("Band", 2024, "13 tracks", "41 min"),
    )
  }

  @Test
  fun noPartCanBeSplitOverTwoLines() {
    val details = tvAlbumMeta("Band", 2024, "13 Titel", "41 min")[1]
    for (part in details.split(" · ")) assertFalse("'$part' may break", part.contains(' '))
  }

  @Test
  fun missingPartsLeaveNoEmptyLineOrDot() {
    assertEquals(listOf("1 track · 3 min"), tvAlbumMeta("", null, "1 track", "3 min"))
  }
}
