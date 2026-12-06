package dev.psysonic.player

import java.io.File
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * The continue card's kind icon (Frank, 05.12.2026, screenshot on the projector): top right
 * the title ran into it. It sits at the bottom right, in the "x of y" line, and the title has
 * the full width. Compose layout needs a running UI, which these JVM tests do not have, so
 * this checks the source; the look is checked on the projector at font size 1.0 and 2.0.
 */
class TvContinueCardTest {
  private val card: String = run {
    val text = File("src/main/java/dev/psysonic/player/TvHome.kt").readText()
    val start = text.indexOf("private fun TvContinueCard(")
    assertTrue(start >= 0)
    val next = Regex("\n(@Composable|fun |private fun |object |class )").find(text, start + 1)
    text.substring(start, next?.range?.first ?: text.length)
  }

  @Test fun nothingSitsInTheTopRightCorner() {
    assertFalse(card.contains("Alignment.TopEnd"))
  }

  @Test fun theIconSharesTheLastLine() {
    val line = card.indexOf("TvLabel(line,")
    val icon = card.indexOf("TvIcon(kindIcon")
    assertTrue(line >= 0 && icon > line)
    assertTrue(card.substring(line, icon).length < 300)
  }
}
