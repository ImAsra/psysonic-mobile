package dev.psysonic.player

import java.io.IOException
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Test

class TvLogReasonTest {

  @Test
  fun aFailureIsLoggedByItsKindNotItsText() {
    val error = IOException("https://music.example/rest/stream?u=user&t=token&s=salt")
    val line = tvLogReason(error)
    assertEquals("IOException", line)
    assertFalse("token" in line || "music.example" in line)
  }

  @Test
  fun noAnswerSaysSo() {
    assertEquals("no answer", tvLogReason(null))
  }
}
