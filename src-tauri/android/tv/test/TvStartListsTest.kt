package dev.psysonic.player

import dev.psysonic.player.TvRules.StartList
import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * The start page's rows: all of them the first time, Recently played and New again on every
 * return (measured on the projector: an album played meanwhile only showed up in
 * Recently played after the app was started anew).
 */
class TvStartListsTest {
  private val home = File("src/main/java/dev/psysonic/player/TvHome.kt").readText()

  @Test fun theFirstShowingLoadsEveryRow() {
    assertEquals(StartList.entries.toSet(), TvRules.startListsToLoad(loadedFor = null, loadKey = "s1|"))
  }

  @Test fun anotherServerOrSourceLoadsEveryRow() {
    assertEquals(StartList.entries.toSet(), TvRules.startListsToLoad(loadedFor = "s1|", loadKey = "s2|"))
    assertEquals(StartList.entries.toSet(), TvRules.startListsToLoad(loadedFor = "s1|", loadKey = "s1|lib-1"))
  }

  @Test fun aReturnLoadsRecentAndNewAgainButKeepsTheRandomRow() {
    assertEquals(setOf(StartList.Recent, StartList.Newest), TvRules.startListsToLoad(loadedFor = "s1|", loadKey = "s1|"))
  }

  @Test fun theStartPageAsksTheRuleEveryTimeItShows() {
    assertTrue(home.contains("TvRules.startListsToLoad(memory.loadedFor, loadKey)"))
    // No early return that would skip the reload when the page shows again.
    assertTrue(!home.contains("if (memory.loadedFor == loadKey) return@LaunchedEffect"))
  }
}
