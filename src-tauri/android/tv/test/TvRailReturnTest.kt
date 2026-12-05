package dev.psysonic.player

import java.io.File
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * From the rail to the right the focus returns to where it came from (5.4, measured
 * 05.12.2026 on the projector: it landed on the first card at the top). The page area is a
 * focus group with a restorer. Compose focus needs a running UI, which these JVM tests do not
 * have, so this checks the source; the behaviour itself is checked on the projector.
 */
class TvRailReturnTest {
  @Test fun thePageAreaRestoresItsFocus() {
    val home = File("src/main/java/dev/psysonic/player/TvHome.kt").readText()
    assertTrue(home.contains("Box(Modifier.fillMaxSize().padding(start = RailClosed).focusRestorer().focusGroup())"))
  }
}
