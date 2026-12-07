package dev.psysonic.player

import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * From the rail to the right the focus returns to the card it came from (5.4, measured
 * 05.12.2026 on the projector: it landed on the first card at the top). A restorer on the
 * page area did not help (measured with build 1057031): it only remembers its direct child,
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

  @Test fun onlyRightGoesBackToTheCard() {
    assertTrue(TvRules.railExitTarget(right = true, remembered = "new:album-1"))
    assertFalse(TvRules.railExitTarget(right = false, remembered = "new:album-1"))
    assertFalse(TvRules.railExitTarget(right = true, remembered = null))
  }
}
