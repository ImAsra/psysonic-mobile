package dev.psysonic.player

import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Down from a "Continue listening" card goes to the album under the card's left edge (measured
 * on the projector: from the first card the focus landed on the second album of New, from the
 * second card on the fourth, from the third on the sixth). A card is more than twice as wide as
 * an album, so Compose's own search, which compares centres, takes the album further right.
 * Compose focus needs a running UI, which these JVM tests do not have, so the wiring is checked
 * in the source; the behaviour itself on the projector.
 */
class TvContinueDownTest {
  private val home = File("src/main/java/dev/psysonic/player/TvHome.kt").readText()

  // Offsets in px from the start of each row at the projector's density: cards 572 apart, albums 280.
  private val albums = (0 until 7).map { "album-$it" to it * 280 }

  @Test fun eachCardGoesToTheAlbumUnderItsLeftEdge() {
    assertEquals("album-0", TvRules.albumBelowCard(0, albums))
    assertEquals("album-2", TvRules.albumBelowCard(572, albums))
    assertEquals("album-4", TvRules.albumBelowCard(1144, albums))
  }

  @Test fun aScrolledRowCountsWhereItsAlbumsStandNow() {
    // New scrolled by three albums: the fourth one stands at the row's start.
    val scrolled = (3 until 10).map { "album-$it" to (it - 3) * 280 }
    assertEquals("album-3", TvRules.albumBelowCard(0, scrolled))
    assertEquals("album-5", TvRules.albumBelowCard(572, scrolled))
  }

  @Test fun withoutAlbumsBelowThereIsNoTarget() {
    assertNull(TvRules.albumBelowCard(0, emptyList()))
  }

  @Test fun theCardsHandleDownThemselves() {
    assertTrue(
      Regex("""private fun TvContinueCard\([\s\S]{0,1200}onPreviewKeyEvent[\s\S]{0,200}KEYCODE_DPAD_DOWN[\s\S]{0,120}onDown\(\)""")
        .containsMatchIn(home),
    )
    assertTrue(home.contains("TvRules.albumBelowCard("))
  }

  @Test fun theNewRowListsOnlyTheRequestersOfComposedCards() {
    // Remembered per album (lint RememberInComposition) and taken out of the map with the card.
    assertTrue(home.contains("remember(album.id) { FocusRequester() }"))
    assertTrue(Regex("""focusById\[album\.id] = requester\s+onDispose \{ focusById\.remove\(album\.id\) }""").containsMatchIn(home))
  }
}
