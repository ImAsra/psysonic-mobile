package dev.psysonic.player

import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.focus.FocusRequester

/**
 * How a page was opened. A page opened by OK takes the focus to its first control; a page the
 * rail opened because the focus rested on its entry (07.12.2026, as on Google TV) only
 * shows itself: the focus stays in the rail, and the control the page wanted is kept for when
 * the user steps in.
 */
class TvPageEntry(val takeFocus: Boolean) {
  /** The control the page wanted the focus on while the focus stayed in the rail. */
  var parked: FocusRequester? = null
    private set

  /** A page's first focus: taken at once, or kept for later when the rail keeps the focus. */
  suspend fun focus(requester: FocusRequester, tries: Int = 20): Boolean {
    if (takeFocus) return focusWhenReady(requester, tries)
    parked = requester
    return true
  }
}

/** The open page's entry; outside the rail's pages a page always takes the focus. */
val LocalTvPageEntry = staticCompositionLocalOf { TvPageEntry(takeFocus = true) }

/** How long the focus rests on a rail entry before its page opens. Scrolling past opens nothing. */
const val TV_RAIL_DWELL_MS = 1000L

/**
 * Which focused rail entry may open its page by resting: only one reached by a move inside the
 * rail. The entry the focus lands on when it comes in from a page opens nothing (measured
 * 07.12.2026: from the player, the rail took the focus back to Genres and opened it 1 s later).
 */
class TvRailDwell {
  private var inside = false

  /** The focus landed on [entry] (null: a tile or the player block); what may open by resting. */
  fun focused(entry: TvPage?): TvPage? {
    val moved = inside
    inside = true
    return if (moved) entry else null
  }

  /** The focus left the rail. */
  fun left() {
    inside = false
  }
}
