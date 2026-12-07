package dev.psysonic.player

/**
 * The rail's own entries (07.12.2026): hidden and ordered in Settings › Personalisierung,
 * as desktop's sidebar is. Search, Settings and the now-playing block are always there and not
 * part of it.
 */
data class TvRailLayout(val order: List<TvPage>, val hidden: Set<TvPage> = emptySet()) {

  /** What the rail shows; Lucky Mix only where the server has AudioMuse. */
  fun shown(lucky: Boolean): List<TvPage> = order.filter { it !in hidden && (it != TvPage.Lucky || lucky) }

  /** On and off; the last entry the rail would still show stays on. */
  fun toggle(page: TvPage, lucky: Boolean): TvRailLayout {
    if (page !in order) return this
    if (page in hidden) return copy(hidden = hidden - page)
    if (shown(lucky).none { it != page }) return this
    return copy(hidden = hidden + page)
  }

  /** One place up ([by] < 0) or down; at the ends it stays. */
  fun move(page: TvPage, by: Int): TvRailLayout {
    val from = order.indexOf(page)
    if (from < 0) return this
    val to = (from + by).coerceIn(0, order.lastIndex)
    if (to == from) return this
    val next = order.toMutableList()
    next.removeAt(from)
    next.add(to, page)
    return copy(order = next)
  }

  /** Saved form: the names in order, a hidden one with a leading "-". */
  fun encode(): String = order.joinToString(",") { if (it in hidden) "-${it.name}" else it.name }

  companion object {
    /** The entries in their first order. */
    val movable: List<TvPage> = TvPage.entries.filter { it != TvPage.Search && it != TvPage.Settings && it != TvPage.NowPlaying }

    val default = TvRailLayout(movable)

    /** The saved form back; unknown names dropped, an entry new in an update added at the end. */
    fun decode(saved: String?): TvRailLayout {
      if (saved.isNullOrBlank()) return default
      val order = mutableListOf<TvPage>()
      val hidden = mutableSetOf<TvPage>()
      for (part in saved.split(',')) {
        val off = part.startsWith("-")
        val page = movable.firstOrNull { it.name == part.removePrefix("-") } ?: continue
        if (page in order) continue
        order += page
        if (off) hidden += page
      }
      order += movable.filter { it !in order }
      return TvRailLayout(order, hidden)
    }
  }
}
