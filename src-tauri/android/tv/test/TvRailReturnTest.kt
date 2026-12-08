package dev.psysonic.player

import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * From the rail to the right the focus returns to the card it came from (5.4, measured
 * on the projector: it landed on the first card at the top). A restorer on the
 * page area did not help (measured): it only remembers its direct child,
 * the whole list. The page now remembers the last focused card by key, and the rail's exit to
 * the right goes there. Compose focus needs a running UI, which these JVM tests do not have,
 * so the wiring is checked in the source; the behaviour itself on the projector.
 */
class TvRailReturnTest {
  private val home = File("src/main/java/dev/psysonic/player/TvHome.kt").readText()

  @Test fun theMemoryKeepsTheLastFocusedCard() {
    val memory = TvFocusMemory()
    assertNull(memory.key)
    memory.focused("new:album-1")
    memory.focused("recent:album-2")
    assertTrue(memory.holds("recent:album-2"))
    assertFalse(memory.holds("new:album-1"))
    assertEquals("recent:album-2", memory.key)
  }

  @Test fun theRailLeavesToTheRememberedCard() {
    assertTrue(home.contains("TvRules.railExitTarget("))
    assertFalse(home.contains(".focusRestorer().focusGroup()"))
  }

  @Test fun cardsTellThePageTheyHaveTheFocus() {
    assertTrue(Regex("""fun TvAlbumCard\([^)]*\)[\s\S]{0,400}tvRemembered\(""").containsMatchIn(home))
    assertTrue(Regex("""private fun TvContinueCard\([\s\S]{0,600}tvRemembered\(""").containsMatchIn(home))
  }

  @Test fun fromThePlayerTheRailOpensOnItsOpenPlayerButton() {
    // Measured on the projector: the "open player" button only existed in the open
    // rail, so the focus first took Genres, and TalkBack pulled it back there from the button.
    // The closed rail now holds the same block, showing only that button.
    assertTrue(home.contains("collapsed = !open,"))
    assertFalse(home.contains("if (open) {\n        TvNowBarView("))
    // The button comes after what only the open block shows, so it stays the same node (and
    // keeps the focus) when the rail opens.
    val bar = File("src/main/java/dev/psysonic/player/TvNowBar.kt").readText()
    assertTrue(
      Regex("""Row\([^\n]*\) \{\s*if \(!collapsed\) \{[\s\S]*?\n      \}\s*(//[^\n]*\n\s*)*if \(bar is TvNowBar\.Here\) \{[\s\S]{0,200}TvOpenPlayerButton\(collapsed""")
        .containsMatchIn(bar),
    )
  }

  @Test fun rightPastThePlayerBlockGoesToTheRememberedCardFirst() {
    assertEquals(TvRules.RailBlockRight.RememberedCard, TvRules.railBlockRight(remembered = "recent:album-2", parked = true))
    assertEquals(TvRules.RailBlockRight.RememberedCard, TvRules.railBlockRight(remembered = "recent:album-2", parked = false))
  }

  @Test fun rightPastThePlayerBlockTakesTheParkedControlWithoutACard() {
    assertEquals(TvRules.RailBlockRight.ParkedControl, TvRules.railBlockRight(remembered = null, parked = true))
  }

  @Test fun rightPastThePlayerBlockGoesAcrossFromAnEntryOtherwise() {
    assertEquals(TvRules.RailBlockRight.ViaEntry, TvRules.railBlockRight(remembered = null, parked = false))
  }

  @Test fun thePlayerBlockHandlesRightItself() {
    // Compose finds no page to the right of the block's buttons (the page starts left of
    // them, behind the open rail), so the block sends the focus on by itself.
    assertTrue(
      Regex("""TvNowBarView\(\s*modifier = Modifier[\s\S]{0,300}onPreviewKeyEvent[\s\S]{0,200}KEYCODE_DPAD_RIGHT[\s\S]{0,120}blockRight\(\)""")
        .containsMatchIn(home),
    )
    assertTrue(home.contains("TvRules.railBlockRight("))
    assertTrue(home.contains("Modifier.focusRequester(firstEntryFocus)"))
  }

  @Test fun onlyRightGoesBackToTheCard() {
    assertTrue(TvRules.railExitTarget(right = true, remembered = "new:album-1"))
    assertFalse(TvRules.railExitTarget(right = false, remembered = "new:album-1"))
    assertFalse(TvRules.railExitTarget(right = true, remembered = null))
  }
}
