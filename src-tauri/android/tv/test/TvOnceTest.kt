package dev.psysonic.player

import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.async
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.yield
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class TvOnceTest {
  @Test fun secondPressWhileTheFirstWorksIsDropped() = runBlocking {
    val once = TvOnce()
    val gate = CompletableDeferred<Unit>()
    var runs = 0
    val first = async { once.run { runs++; gate.await() } }
    yield()
    val second = async { once.run { runs++ } }
    assertFalse(second.await())
    gate.complete(Unit)
    assertTrue(first.await())
    assertEquals(1, runs)
  }

  @Test fun runsAgainAfterwardsAlsoAfterAFailure() = runBlocking {
    val once = TvOnce()
    runCatching { once.run { error("boom") } }
    var ran = false
    assertTrue(once.run { ran = true })
    assertTrue(ran)
  }
}
