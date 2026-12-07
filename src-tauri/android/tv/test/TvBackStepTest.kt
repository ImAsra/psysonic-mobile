package dev.psysonic.player

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

/**
 * Back on the page level (5.8, measured 05.12.2026 on the projector: Back in Albums jumped
 * straight to the start page). Back first moves the focus into the rail; a second Back, in
 * the rail, goes to the start page; on the start page it leaves the app to the background.
 */
class TvBackStepTest {
  @Test fun backOnAPageGoesToTheRailFirst() {
    assertEquals(TvBack.Rail, TvRules.backStep(TvPage.Albums, railOpen = false, playerFrom = null))
  }

  @Test fun backInTheRailGoesToTheStartPage() {
    assertEquals(TvBack.Page(TvPage.Start), TvRules.backStep(TvPage.Albums, railOpen = true, playerFrom = null))
  }

  @Test fun theStartPageKeepsItsWay() {
    assertEquals(TvBack.Rail, TvRules.backStep(TvPage.Start, railOpen = false, playerFrom = null))
    assertNull(TvRules.backStep(TvPage.Start, railOpen = true, playerFrom = null))
  }

  @Test fun thePlayerOpenedFromAPageReturnsThere() {
    assertEquals(TvBack.Page(TvPage.Playlists), TvRules.backStep(TvPage.NowPlaying, railOpen = false, playerFrom = TvPage.Playlists))
  }

  @Test fun thePlayerOpenedFromTheRailBehavesLikeAPage() {
    assertEquals(TvBack.Rail, TvRules.backStep(TvPage.NowPlaying, railOpen = false, playerFrom = null))
  }
}
