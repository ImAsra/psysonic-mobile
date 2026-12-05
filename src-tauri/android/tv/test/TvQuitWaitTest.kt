package dev.psysonic.player

import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** Quitting must not wait for a save that blocks in the network (TvNative.quit). */
class TvQuitWaitTest {

  /** Stands in for a blocking HTTP call that does not answer (no cancellation point). */
  private suspend fun blockingSave() = withContext(Dispatchers.IO) { Thread.sleep(2_000); true }

  @Test
  fun waitingOnADetachedSaveGivesUpInTime() = runBlocking {
    val started = System.currentTimeMillis()
    val save = CoroutineScope(Dispatchers.IO).async { blockingSave() }
    withTimeoutOrNull(200) { save.await() }
    assertTrue(System.currentTimeMillis() - started < 1_000)
  }

  @Test
  fun aTimeoutAroundTheBlockingSaveItselfWaitsItOut() = runBlocking {
    // How quitting waited before: the timeout cannot interrupt the blocked call.
    val started = System.currentTimeMillis()
    withTimeoutOrNull(200) { blockingSave() }
    assertTrue(System.currentTimeMillis() - started >= 1_900)
  }
}
