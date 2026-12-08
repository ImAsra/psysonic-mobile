package dev.psysonic.player

/**
 * Keeps a requested Cast receiver through a short flicker of the route list.
 *
 * Right after a Cast route is selected, the Cast provider can publish an empty route list and,
 * about 200 ms later, the receiver again. MediaRouter falls back to the device's own route in
 * between, and the session that was starting ends. This remembers the receiver that was asked
 * for and, once it is listed again, names it for one more selection, a few times at most and
 * only shortly after the request. Free of Android objects, so the unit tests
 * (`test/CastReselectTest.kt`) run it on the JVM; `PsysonicGoogleCast` passes the clock and
 * the listed receivers in.
 */
class CastReselect(
  private val retries: Int = 2,
  val giveUpAfterMs: Long = 10_000,
) {
  private var receiver: String? = null
  private var requestedAt = 0L
  private var left = 0
  private var waiting = false

  /** The receiver asked for, until its session connects, the cast ends or it gives up. */
  val pending: String? get() = receiver

  /** A receiver was asked for (Cast sheet or hub). Every request starts with all tries. */
  fun requested(id: String, now: Long) {
    receiver = id
    requestedAt = now
    left = retries
    waiting = false
  }

  /** Its session connected, or the cast was ended or handed elsewhere: nothing to keep. */
  fun clear() {
    receiver = null
    waiting = false
  }

  /**
   * The session for the requested receiver ended before it connected. True while a try is
   * left: the receiver is selected again once it is listed (`next`).
   */
  fun lost(now: Long): Boolean {
    if (receiver == null || left <= 0 || now - requestedAt > giveUpAfterMs) {
      clear()
      return false
    }
    waiting = true
    return true
  }

  /** The receiver to select now, given the receivers listed at the moment; null for none. */
  fun next(listed: Collection<String>, now: Long): String? {
    val id = receiver ?: return null
    if (!waiting) return null
    if (now - requestedAt > giveUpAfterMs) {
      clear()
      return null
    }
    if (id !in listed) return null
    waiting = false
    left--
    return id
  }

  /**
   * True once, when the receiver was waited for and did not come back in time: the request
   * is dropped, and the caller reports the failed connection that the wait held back.
   */
  fun expired(now: Long): Boolean {
    if (receiver == null || !waiting || now - requestedAt <= giveUpAfterMs) return false
    clear()
    return true
  }
}
