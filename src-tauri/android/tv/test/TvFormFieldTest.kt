package dev.psysonic.player

import android.view.KeyEvent
import androidx.compose.ui.focus.FocusDirection
import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * A form's text field (sign-in, server, hub) lets Up and Down go to the next control with the
 * keyboard closed (measured on the projector: Down stayed in the address field).
 */
class TvFormFieldTest {
  private val login = File("src/main/java/dev/psysonic/player/TvLogin.kt").readText()

  @Test fun upAndDownLeaveTheField() {
    assertEquals(FocusDirection.Down, TvRules.formFieldMove(KeyEvent.KEYCODE_DPAD_DOWN))
    assertEquals(FocusDirection.Up, TvRules.formFieldMove(KeyEvent.KEYCODE_DPAD_UP))
  }

  @Test fun leftAndRightStayForTheCursor() {
    assertNull(TvRules.formFieldMove(KeyEvent.KEYCODE_DPAD_LEFT))
    assertNull(TvRules.formFieldMove(KeyEvent.KEYCODE_DPAD_RIGHT))
    assertNull(TvRules.formFieldMove(KeyEvent.KEYCODE_DPAD_CENTER))
  }

  @Test fun theFieldMovesTheFocusOnKeyDown() {
    assertTrue(
      Regex("""fun TvField\([\s\S]{0,2500}TvRules\.formFieldMove\(code\)[\s\S]{0,500}ACTION_DOWN -> focusManager\.moveFocus\(move\)""")
        .containsMatchIn(login),
    )
  }
}
