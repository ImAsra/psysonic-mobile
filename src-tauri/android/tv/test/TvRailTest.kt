package dev.psysonic.player

import androidx.compose.ui.unit.dp
import org.junit.Assert.assertTrue
import org.junit.Test

class TvRailTest {

  @Test
  fun everyEntryFitsOnTheScreenWithoutScrolling() {
    val all = TvPage.entries.size
    assertTrue("rail ${TvRail.height(all)} for $all entries", TvRail.height(all) <= 540.dp)
  }

  @Test
  fun anEntryIsTallEnoughForItsPillAndTheNowPlayingLine() {
    assertTrue(TvRail.itemHeight(false) >= 32.dp)
    assertTrue(TvRail.itemHeight(true) > TvRail.itemHeight(false))
  }
}
