package dev.psysonic.player

import java.io.IOException
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.yield
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class TvAttemptTest {

  @Test
  fun leavingAPageWhileItLoadsIsNotAnEmptyAnswer() = runBlocking {
    var storedAsEmpty = false
    val load = launch(start = CoroutineStart.UNDISPATCHED) {
      val list = tvAttempt { delay(10_000); listOf("album") }.getOrDefault(emptyList())
      // Reached only if the cancellation was swallowed: the page would keep "nothing yet".
      storedAsEmpty = list.isEmpty()
    }
    yield()
    load.cancel()
    load.join()
    assertFalse(storedAsEmpty)
  }

  @Test
  fun oneNetworkHiccupIsTriedAgain() = runBlocking {
    var calls = 0
    val result = tvAttempt(retries = 1, retryDelayMs = 0) {
      calls++
      if (calls == 1) throw IOException("reset") else "page"
    }
    assertEquals("page", result.getOrNull())
    assertEquals(2, calls)
  }

  @Test
  fun aLastingFailureComesBackAsAFailure() = runBlocking {
    var calls = 0
    val result = tvAttempt(retries = 1, retryDelayMs = 0) { calls++; throw IOException("down") }
    assertTrue(result.isFailure)
    assertEquals(2, calls)
  }
}
