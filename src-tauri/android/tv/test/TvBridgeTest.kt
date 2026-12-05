package dev.psysonic.player

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class TvBridgeTest {
  private fun msg(vararg parts: String) = parts.joinToString(TvBridge.SEP.toString())

  @Test fun ownCallsPassWithTheirArguments() {
    assertEquals(TvBridge.Call("reply", listOf("7", "{\"ok\":true}")), TvBridge.parse(msg("reply", "7", "{\"ok\":true}")))
    assertEquals(TvBridge.Call("changed", listOf("{}")), TvBridge.parse(msg("changed", "{}")))
    assertEquals(TvBridge.Call("radioGone", emptyList()), TvBridge.parse("radioGone"))
  }

  @Test fun anEmptyArgumentStays() {
    assertEquals(TvBridge.Call("log", listOf("")), TvBridge.parse(msg("log", "")))
  }

  @Test fun unknownNamesAndWrongCountsAreDropped() {
    assertNull(TvBridge.parse(null))
    assertNull(TvBridge.parse(""))
    assertNull(TvBridge.parse(msg("install", "x")))
    assertNull(TvBridge.parse(msg("reply", "7")))
    assertNull(TvBridge.parse(msg("hub", "a", "b")))
    assertNull(TvBridge.parse(msg("radioGone", "x")))
  }
}
