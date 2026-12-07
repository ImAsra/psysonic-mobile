package dev.psysonic.player

import androidx.compose.ui.unit.dp
import org.junit.Assert.assertTrue
import org.junit.Test

class TvRailTest {

  @Test
  fun everyEntryAndTheNowPlayingBlockFitOnTheScreenWithoutScrolling() {
    val all = TvRailLayout.movable.size
    assertTrue("rail ${TvRail.height(all)} for $all entries", TvRail.height(all) <= 540.dp)
  }

  @Test
  fun theNowPlayingButtonsFitTheOpenRailWithRoomForPlaysRing() {
    // Previous, Play, Next, open the player; Play with the room its focus ring needs.
    val inside = RailOpen - TvRail.side * 2 - TvRail.nowPadding * 2
    val row = TvButtonSize.round * 3 + TvButtonSize.player + TvRail.nowButtonGap * 3 +
      TvFocus.ringRoom(TvButtonSize.player, TvRail.nowButtonGap) * 2
    assertTrue("buttons $row in $inside", row <= inside)
  }

  @Test
  fun entriesAndTilesAreTallEnoughForTheirIconAndLabel() {
    assertTrue(TvRail.itemHeight >= 28.dp)
    assertTrue(TvRail.tile >= 32.dp)
  }
}
