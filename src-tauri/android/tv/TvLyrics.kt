package dev.psysonic.player

import org.json.JSONArray
import org.json.JSONObject

/** One timed lyrics line; times in seconds. [words] is set where the source has word timing. */
data class TvLyricsLine(val time: Double, val text: String, val words: List<TvLyricsWord> = emptyList())

data class TvLyricsWord(val time: Double, val duration: Double, val text: String)

/** The playing song's lyrics: timed [lines] (karaoke when they carry words) or only [plain] text. */
data class TvLyrics(val source: String?, val lines: List<TvLyricsLine>, val plain: String?, val off: Boolean = false) {
  val synced get() = lines.isNotEmpty()
  val karaoke get() = lines.any { it.words.isNotEmpty() }
  val empty get() = lines.isEmpty() && plain.isNullOrBlank()

  /** Index of the line being sung at [position] seconds, or -1 before the first one. */
  fun lineAt(position: Double): Int {
    var low = 0
    var high = lines.lastIndex
    var found = -1
    while (low <= high) {
      val mid = (low + high) ushr 1
      if (lines[mid].time <= position) {
        found = mid
        low = mid + 1
      } else {
        high = mid - 1
      }
    }
    return found
  }

  companion object {
    val None = TvLyrics(null, emptyList(), null)
  }
}

/**
 * The lyrics come from the web side's shared loader (`TvLyricsHost`): same sources, same
 * order and same caches as on the phone and the desktop.
 */
suspend fun tvLyrics(web: TvWeb, server: TvServer, song: TvSong): TvLyrics {
  val args = JSONObject()
    .put("serverId", server.id)
    .put("id", song.id)
    .put("title", song.title)
    .put("artist", song.artist)
    .put("album", song.album)
    .put("albumId", song.albumId ?: "")
    .put("duration", song.duration)
  val o = runCatching { web.call("lyrics", args, timeoutMs = 20_000) as? JSONObject }.getOrNull() ?: return TvLyrics.None
  return tvLyricsOf(o)
}

fun tvLyricsOf(o: JSONObject): TvLyrics {
  val words = o.optJSONArray("words").objects().map { w ->
    TvLyricsLine(
      time = w.optDouble("time", 0.0),
      text = w.optString("text"),
      words = w.optJSONArray("words").objects().map {
        TvLyricsWord(it.optDouble("time", 0.0), it.optDouble("duration", 0.0), it.optString("text"))
      },
    )
  }
  val lines = words.ifEmpty {
    o.optJSONArray("synced").objects().map { TvLyricsLine(it.optDouble("time", 0.0), it.optString("text")) }
  }
  val plain = if (o.isNull("plain")) null else o.optString("plain").ifBlank { null }
  val source = if (o.isNull("source")) null else o.optString("source").ifEmpty { null }
  return TvLyrics(source, lines.sortedBy { it.time }, plain, off = o.optBoolean("off"))
}

/** Favorite on or off for one song, through the web side so the favorites follow. */
suspend fun tvSetSongStarred(web: TvWeb, server: TvServer, songId: String, starred: Boolean): Boolean =
  runCatching {
    web.call("setSongStarred", JSONObject().put("serverId", server.id).put("songId", songId).put("starred", starred))
    true
  }.getOrDefault(false)

private fun JSONArray?.objects(): List<JSONObject> =
  if (this == null) emptyList() else List(length()) { getJSONObject(it) }
