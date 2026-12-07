package dev.psysonic.player

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import kotlin.math.pow
import org.junit.Assert.assertTrue
import org.junit.Test

/** The choices of 07.12.2026: Play filled in Mauve, a lighter dimming under the open rail. */
class TvThemeTest {

  private fun channel(c: Float): Double = if (c <= 0.04045f) c / 12.92 else ((c + 0.055) / 1.055).pow(2.4)

  private fun luminance(c: Color): Double = 0.2126 * channel(c.red) + 0.7152 * channel(c.green) + 0.0722 * channel(c.blue)

  /** WCAG contrast ratio of two opaque colours. */
  private fun contrast(a: Color, b: Color): Double {
    val (light, dark) = listOf(luminance(a), luminance(b)).sortedDescending()
    return (light + 0.05) / (dark + 0.05)
  }

  /** [top] with its alpha over the opaque [bottom], as the screen shows it. */
  private fun over(top: Color, bottom: Color): Color {
    val a = top.alpha
    return Color(
      red = top.red * a + bottom.red * (1 - a),
      green = top.green * a + bottom.green * (1 - a),
      blue = top.blue * a + bottom.blue * (1 - a),
    )
  }

  @Test
  fun theFilledPlayButtonIsClearAndStandsOutOfItsBlock() {
    // The icon on the fill: well above the 4.5:1 for text, not only the 3:1 for icons.
    assertTrue(contrast(TvColors.OnAccent, TvColors.Accent) >= 7.0)
    // The fill against the block it sits in, in the rail and on the album page, and against
    // the full-screen player's darkened backdrop.
    assertTrue(contrast(TvColors.Accent, TvColors.Base) >= 3.0)
    assertTrue(contrast(TvColors.Accent, TvColors.Mantle) >= 3.0)
    assertTrue(contrast(TvColors.Accent, TvColors.Crust) >= 3.0)
  }

  @Test
  fun aFocusedPlayButtonLooksLikeEveryOtherFocusedButton() {
    // Focused, the fill gives way to the one focus look: dark icon on light, a Mauve edge.
    assertTrue(contrast(TvFocus.content, TvFocus.container) >= 7.0)
    // The Mauve edge shows against the dark page around the button.
    assertTrue(contrast(TvColors.Mauve, TvColors.Base) >= 3.0)
  }

  @Test
  fun aFocusedMauveButtonGetsARingThatShowsOnEveryBackground() {
    // The ring sits outside, with a strip of the background in between (Psysonic's Vision
    // themes: 2px outline, 2px offset), so it never lies on the Mauve fill.
    assertTrue(TvFocus.ringWidth.value >= 2f)
    assertTrue(TvFocus.ringGap.value >= 2f)
    // The stroke sits centred on the inset: its inner edge leaves the gap, its outer edge is the reach.
    assertTrue(TvFocus.ringInset - TvFocus.ringWidth / 2 == TvFocus.ringGap)
    assertTrue(TvFocus.ringInset + TvFocus.ringWidth / 2 == TvFocus.ringReach)
    // Against the rail, the album page and the player's darkened backdrop at its brightest.
    val brightestBackdrop = TvBackdrops.MAX_BRIGHT / 255f
    val backdrop = Color(brightestBackdrop, brightestBackdrop, brightestBackdrop)
    for (background in listOf(TvColors.Base, TvColors.Mantle, TvColors.Crust, backdrop)) {
      assertTrue("ring on $background", contrast(TvColors.Accent, background) >= 3.0)
    }
  }

  @Test
  fun aRingKeepsAStripOfBackgroundToTheNextButton() {
    // Measured on the projector, 07.12.2026: in the rail's block the next button covered the
    // right half of Play's ring. With its room the ring, grown with the focus lift, stays clear.
    val size = TvButtonSize.player
    val gap = TvRail.nowButtonGap
    val reach = TvFocus.ringReach + size * ((TvFocus.scale - 1f) / 2f)
    val clear = gap + TvFocus.ringRoom(size, gap) - reach
    assertTrue("ring $clear from the next button", clear >= TvFocus.ringClearance)
    // Where the gap is wide enough already, nothing is added.
    assertTrue(TvFocus.ringRoom(TvButtonSize.playerBig, 8.dp).value == 0f)
  }

  @Test
  fun thePageUnderTheOpenRailStaysRecognisableButStepsBack() {
    val undimmed = contrast(TvColors.Text, TvColors.Base)
    val dimmed = contrast(over(TvColors.RailScrim, TvColors.Text), over(TvColors.RailScrim, TvColors.Base))
    // The page opened by resting on its entry can still be read...
    assertTrue("dimmed page text at $dimmed:1", dimmed >= 3.0)
    // ...and has lost at least half its contrast, so the opaque rail is what stands out.
    assertTrue("dimmed $dimmed:1 against $undimmed:1", dimmed <= undimmed / 2)
    // Lighter than under a panel, which takes the focus away from the page altogether.
    assertTrue(TvColors.RailScrim.alpha < TvColors.PanelScrim.alpha)
    assertTrue(TvColors.PanelScrim.alpha < TvColors.QuestionScrim.alpha)
  }
}
