package dev.psysonic.player

import androidx.compose.ui.focus.FocusDirection
import androidx.compose.ui.focus.FocusRequester
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Test

/** The rail (07.12.2026): hide and order the entries, pages open when the focus rests. */
class TvRailLayoutTest {

  @Test
  fun searchSettingsAndThePlayerAreNoEntriesOfTheirOwn() {
    val movable = TvRailLayout.movable
    assertFalse(TvPage.Search in movable)
    assertFalse(TvPage.Settings in movable)
    assertFalse(TvPage.NowPlaying in movable)
    assertEquals(TvPage.Start, movable.first())
    assertEquals(10, movable.size)
  }

  @Test
  fun hiddenEntriesAndLuckyWithoutAudioMuseAreLeftOut() {
    val layout = TvRailLayout.default.toggle(TvPage.Playlists, lucky = true)
    assertFalse(TvPage.Playlists in layout.shown(lucky = true))
    assertTrue(TvPage.Lucky in layout.shown(lucky = true))
    assertFalse(TvPage.Lucky in layout.shown(lucky = false))
    assertTrue(TvPage.Playlists in layout.toggle(TvPage.Playlists, lucky = true).shown(lucky = true))
  }

  @Test
  fun theLastShownEntryStaysOn() {
    var layout = TvRailLayout.default
    for (p in TvRailLayout.movable.drop(1)) layout = layout.toggle(p, lucky = true)
    assertEquals(listOf(TvPage.Start), layout.shown(lucky = true))
    assertEquals(layout, layout.toggle(TvPage.Start, lucky = true))
    // Lucky does not count where the server has no AudioMuse: it cannot be the last one shown.
    val luckyAndStart = TvRailLayout.default.let { l ->
      TvRailLayout.movable.filter { it != TvPage.Start && it != TvPage.Lucky }.fold(l) { acc, p -> acc.toggle(p, lucky = false) }
    }
    assertEquals(luckyAndStart, luckyAndStart.toggle(TvPage.Start, lucky = false))
  }

  @Test
  fun anEntryMovesOnePlaceAndStopsAtTheEnds() {
    val down = TvRailLayout.default.move(TvPage.Start, 1)
    assertEquals(listOf(TvPage.RandomMix, TvPage.Start), down.order.take(2))
    assertEquals(TvRailLayout.default, TvRailLayout.default.move(TvPage.Start, -1))
    val last = TvRailLayout.movable.last()
    assertEquals(TvRailLayout.default, TvRailLayout.default.move(last, 1))
    assertEquals(last, TvRailLayout.default.move(last, -1).order[TvRailLayout.movable.lastIndex - 1])
  }

  @Test
  fun theSavedFormComesBackAndSurvivesAnUpdate() {
    val layout = TvRailLayout.default.move(TvPage.Radio, -3).toggle(TvPage.New, lucky = true)
    assertEquals(layout, TvRailLayout.decode(layout.encode()))
    assertEquals(TvRailLayout.default, TvRailLayout.decode(null))
    assertEquals(TvRailLayout.default, TvRailLayout.decode(""))
    // Unknown, doubled and always-there names are dropped; entries missing from it come at the end.
    val old = TvRailLayout.decode("Albums,-Radio,Gone,Albums,Search")
    assertEquals(listOf(TvPage.Albums, TvPage.Radio), old.order.take(2))
    assertEquals(setOf(TvPage.Radio), old.hidden)
    assertEquals(TvRailLayout.movable.toSet(), old.order.toSet())
    assertEquals(TvRailLayout.movable.size, old.order.size)
  }

  @Test
  fun restingOnAnEntryOpensAnotherPageButNeverLuckyMix() {
    assertTrue(TvRules.dwellOpens(TvPage.Albums, page = TvPage.Start))
    assertFalse(TvRules.dwellOpens(TvPage.Start, page = TvPage.Start))
    assertFalse(TvRules.dwellOpens(TvPage.Lucky, page = TvPage.Start))
    assertTrue(TV_RAIL_DWELL_MS in 800L..1500L)
  }

  @Test
  fun theClosedRailShowsTheTileOfTheOpenPage() {
    assertEquals(TvPage.Search, TvRules.railTiles(open = false, page = TvPage.Albums).first())
    assertEquals(TvPage.Settings, TvRules.railTiles(open = false, page = TvPage.Settings).first())
    // Open, the order is always Search, Settings.
    assertEquals(listOf(TvPage.Search, TvPage.Settings), TvRules.railTiles(open = true, page = TvPage.Settings))
  }

  @Test
  fun upAndDownNeverLeaveTheRail() {
    assertFalse(TvRules.railLetsGo(FocusDirection.Up))
    assertFalse(TvRules.railLetsGo(FocusDirection.Down))
    assertTrue(TvRules.railLetsGo(FocusDirection.Right))
  }

  @Test
  fun theEntryTheFocusComesInOnOpensNothingByItself() {
    val dwell = TvRailDwell()
    // In from the player: the rail's first focus is no choice of the user's.
    assertNull(dwell.focused(TvPage.Genres))
    assertEquals(TvPage.Albums, dwell.focused(TvPage.Albums))
    // From a tile down to an entry is a move inside the rail as well.
    assertNull(dwell.focused(null))
    assertEquals(TvPage.Start, dwell.focused(TvPage.Start))
    dwell.left()
    assertNull(dwell.focused(TvPage.Radio))
  }

  @Test
  fun aPageOpenedByRestingKeepsItsFocusForLater() = runBlocking {
    val entry = TvPageEntry(takeFocus = false)
    assertNull(entry.parked)
    val field = FocusRequester()
    assertTrue(entry.focus(field))
    assertSame(field, entry.parked)
  }
}
