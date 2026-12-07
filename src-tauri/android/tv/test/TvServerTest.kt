package dev.psysonic.player

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class TvServerTest {

  private val server = TvServer(
    id = "srv-1",
    name = "Home",
    url = "https://music.example",
    username = "listener",
    password = "secret-pass-123",
    indexKey = "key-1",
  )

  @Test
  fun aServerInALogLineNeverShowsItsPassword() {
    val text = server.toString()
    assertFalse(text.contains("secret-pass-123"))
    assertTrue(text.contains("srv-1"))
  }

  @Test
  fun aCopyKeepsThePassword() {
    assertTrue(server.copy(name = "Other").password == "secret-pass-123")
  }
}
