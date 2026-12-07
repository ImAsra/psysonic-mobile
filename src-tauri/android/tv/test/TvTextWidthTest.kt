package dev.psysonic.player

import org.junit.Assert.assertEquals
import org.junit.Test

/**
 * Large text (4.9, measured 05.12.2026 on the projector at font size 2.0): the rail cut
 * "Einstellungen", the settings tabs cut "Personalisierung", the continue cards lost a line.
 * Boxes with text grow with the font size by the part of their width that holds text.
 */
class TvTextWidthTest {
  @Test fun atNormalSizeNothingChanges() {
    assertEquals(210f, TvRules.textWidth(210f, textPart = 150f, fontScale = 1f), 0.01f)
  }

  @Test fun theTextPartGrowsWithTheFont() {
    assertEquals(360f, TvRules.textWidth(210f, textPart = 150f, fontScale = 2f), 0.01f)
    assertEquals(255f, TvRules.textWidth(210f, textPart = 150f, fontScale = 1.3f), 0.01f)
  }

  @Test fun smallerFontsKeepTheBaseAndHugeOnesStopAtDouble() {
    assertEquals(210f, TvRules.textWidth(210f, textPart = 150f, fontScale = 0.85f), 0.01f)
    assertEquals(360f, TvRules.textWidth(210f, textPart = 150f, fontScale = 3f), 0.01f)
  }
}
