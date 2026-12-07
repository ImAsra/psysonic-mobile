package dev.psysonic.player

import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Test

class TvSerialTest {

  @Test
  fun aSlowCommandIsNotOvertakenByTheNextOne() = runBlocking {
    val done = mutableListOf<String>()
    val holder = launch {}
    val serial = TvSerial(this)
    // "yield" saves the queue (slow), "takeover" comes right after: it must wait.
    serial.submit { delay(100); done += "yield" }
    serial.submit { done += "takeover" }
    delay(300)
    assertEquals(listOf("yield", "takeover"), done)
    serial.close()
    holder.cancelAndJoin()
  }

  @Test
  fun aFailingCommandDoesNotStopTheOnesAfterIt() = runBlocking {
    val done = mutableListOf<String>()
    val serial = TvSerial(this)
    serial.submit { error("boom") }
    serial.submit { done += "next" }
    delay(100)
    assertEquals(listOf("next"), done)
    serial.close()
  }
}
