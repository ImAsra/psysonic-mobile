package dev.psysonic.player

import org.junit.Assert.assertEquals
import org.junit.Test

/**
 * Cover memory (tv-speicher, measured 05.12.2026 on the projector): a fixed 48 MiB cache of
 * covers decoded at 300 px for a 232 px cell. The cache follows the app's memory class, and a
 * cover is asked for at the size it is shown, in 40 px steps so neighbouring sizes share it.
 */
class TvCoverBudgetTest {
  private val mib = 1024 * 1024

  @Test fun theBudgetIsAnEighthOfTheMemoryClass() {
    assertEquals(24 * mib, TvRules.coverCacheBytes(192))
  }

  @Test fun smallDevicesKeepAUsableCache() {
    assertEquals(16 * mib, TvRules.coverCacheBytes(96))
    assertEquals(16 * mib, TvRules.coverCacheBytes(0))
  }

  @Test fun largeDevicesStayAtTheOldCeiling() {
    assertEquals(48 * mib, TvRules.coverCacheBytes(512))
  }

  @Test fun aCoverIsAskedForAtItsShownSize() {
    assertEquals(240, TvRules.coverRequestPx(232)) // album grid, 116 dp at density 2
    assertEquals(440, TvRules.coverRequestPx(416)) // album page, 208 dp
    assertEquals(200, TvRules.coverRequestPx(200))
  }

  @Test fun tinyOrUnmeasuredCellsStillGetAPicture() {
    assertEquals(40, TvRules.coverRequestPx(1))
    assertEquals(40, TvRules.coverRequestPx(0))
  }
}
