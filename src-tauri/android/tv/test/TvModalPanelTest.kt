package dev.psysonic.player

import java.io.File
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Panels over a dimmed page hold the remote's focus (5.1, measured 05.12.2026 on the
 * projector: LEFT in the source panel went into the rail behind the dim). Each panel's
 * focus group carries tvModalPanel(), which cancels any move out of it. Compose focus needs
 * a running UI, which these JVM tests do not have, so this checks the panels' sources;
 * the behaviour itself was checked on the projector.
 */
class TvModalPanelTest {
  private val sources = File("src/main/java/dev/psysonic/player")

  private fun source(name: String) = File(sources, name).readText()

  /** The text from `fun name(` to the next top-level declaration. */
  private fun body(file: String, function: String): String {
    val text = source(file)
    val start = text.indexOf("fun $function(")
    assertTrue("$function not found in $file", start >= 0)
    val next = Regex("\n(@Composable|fun |private fun |object |class )").find(text, start + 1)
    return text.substring(start, next?.range?.first ?: text.length)
  }

  @Test fun theSourcePanelHoldsTheFocus() {
    assertTrue(body("TvSource.kt", "TvSourcePanel").contains(".tvModalPanel()"))
  }

  @Test fun theSettingsSheetHoldsTheFocus() {
    assertTrue(body("TvSettings.kt", "TvSheetPanel").contains(".tvModalPanel()"))
  }

  @Test fun theQuitSheetHoldsTheFocus() {
    assertTrue(body("TvSettings.kt", "TvQuitSheet").contains(".tvModalPanel()"))
  }

  @Test fun thePlayOnPanelHoldsTheFocus() {
    assertTrue(body("TvPlayOn.kt", "TvPlayOnSheet").contains(".tvModalPanel()"))
  }
}
