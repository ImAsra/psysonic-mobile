package dev.psysonic.player

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder
import java.security.MessageDigest
import java.security.SecureRandom

data class TvAlbum(
  val id: String,
  val name: String,
  val artist: String,
  val coverArt: String?,
  val songCount: Int,
  val duration: Double,
  val artistId: String? = null,
  val year: Int? = null,
  val starred: Boolean = false,
)

data class TvSong(
  val id: String,
  val title: String,
  val artist: String,
  val album: String,
  val albumId: String?,
  val coverArt: String?,
  val duration: Double,
  val suffix: String?,
  val track: Int? = null,
  val starred: Boolean = false,
  /** ReplayGain in dB from the tags, when the server knows them. */
  val gainTrack: Double? = null,
  val gainAlbum: Double? = null,
  val gainPeak: Double? = null,
)

/**
 * The few Subsonic calls the TV screens make themselves: the server's own album lists
 * (newest, recent, random: rankings the library index does not keep), popular and similar
 * songs (enrichment the index has no data for), cover and stream addresses. Everything the index has comes through the web side instead (`TvWeb`).
 * Nothing here stores or logs the sign-in.
 */
object TvSubsonic {
  private const val API = "1.16.1"
  private const val CLIENT = "psysonic-tv"

  private fun auth(server: TvServer): String {
    val salt = ByteArray(8).also { SecureRandom().nextBytes(it) }.joinToString("") { "%02x".format(it) }
    val token = MessageDigest.getInstance("MD5")
      .digest((server.password + salt).toByteArray())
      .joinToString("") { "%02x".format(it) }
    val user = URLEncoder.encode(server.username, "UTF-8")
    return "u=$user&t=$token&s=$salt&v=$API&c=$CLIENT"
  }

  private fun base(server: TvServer): String =
    (if (server.url.startsWith("http")) server.url else "http://${server.url}").trimEnd('/')

  private fun enc(value: String) = URLEncoder.encode(value, "UTF-8")

  private suspend fun get(server: TvServer, method: String, query: String): JSONObject = withContext(Dispatchers.IO) {
    val conn = URL("${base(server)}/rest/$method?$query&f=json&${auth(server)}").openConnection() as HttpURLConnection
    try {
      conn.connectTimeout = 8000
      conn.readTimeout = 15000
      val body = conn.inputStream.bufferedReader().use { it.readText() }
      val reply = JSONObject(body).getJSONObject("subsonic-response")
      if (reply.optString("status") != "ok") {
        throw IllegalStateException(reply.optJSONObject("error")?.optString("message") ?: "server error")
      }
      reply
    } finally {
      conn.disconnect()
    }
  }

  /**
   * The queue other devices see and continue (`savePlayQueue`, as desktop and phone keep it).
   * A form POST, so a long queue does not overflow the address; GET when the server refuses it.
   * [positionMs]: where the current song stands.
   */
  suspend fun savePlayQueue(server: TvServer, ids: List<String>, current: String?, positionMs: Long) = withContext(Dispatchers.IO) {
    val body = buildString {
      append(auth(server)).append("&f=json")
      for (id in ids) append("&id=").append(enc(id))
      if (current != null) append("&current=").append(enc(current)).append("&position=").append(positionMs)
    }
    val conn = URL("${base(server)}/rest/savePlayQueue.view").openConnection() as HttpURLConnection
    val posted = try {
      conn.connectTimeout = 8000
      conn.readTimeout = 15000
      conn.requestMethod = "POST"
      conn.doOutput = true
      conn.setRequestProperty("Content-Type", "application/x-www-form-urlencoded")
      conn.outputStream.use { it.write(body.toByteArray()) }
      val reply = JSONObject(conn.inputStream.bufferedReader().use { it.readText() }).getJSONObject("subsonic-response")
      reply.optString("status") == "ok"
    } catch (_: Exception) {
      false
    } finally {
      conn.disconnect()
    }
    if (!posted) get(server, "savePlayQueue.view", body.substringAfter("&f=json").trimStart('&'))
  }

  /** The queue as another device left it (`getPlayQueue`): songs, current song id, position in ms. */
  suspend fun playQueue(server: TvServer): Triple<List<TvSong>, String?, Long> {
    val q = get(server, "getPlayQueue.view", "").optJSONObject("playQueue") ?: return Triple(emptyList(), null, 0L)
    return Triple(songsOf(q.optJSONArray("entry")), q.optString("current").ifEmpty { null }, q.optLong("position", 0L))
  }

  /** `type`: newest, recent, frequent, random, starred … (`getAlbumList2`). */
  suspend fun albumList(server: TvServer, type: String, size: Int = 20, offset: Int = 0): List<TvAlbum> {
    val reply = get(server, "getAlbumList2", "type=${enc(type)}&size=$size&offset=$offset")
    val list = reply.optJSONObject("albumList2")?.optJSONArray("album") ?: return emptyList()
    return List(list.length()) { i ->
      val a = list.getJSONObject(i)
      TvAlbum(
        id = a.getString("id"),
        name = a.optString("name", a.optString("title")),
        artist = a.optString("artist"),
        coverArt = a.optString("coverArt").ifEmpty { null },
        songCount = a.optInt("songCount"),
        duration = a.optDouble("duration", 0.0),
      )
    }
  }

  /** All artists A–Z in one answer (`getArtists`, already sorted by the server's index). */
  suspend fun artists(server: TvServer): List<TvArtist> {
    val indexes = get(server, "getArtists", "").optJSONObject("artists")?.optJSONArray("index") ?: return emptyList()
    val out = ArrayList<TvArtist>()
    for (i in 0 until indexes.length()) {
      val list = indexes.getJSONObject(i).optJSONArray("artist") ?: continue
      for (j in 0 until list.length()) {
        val a = list.getJSONObject(j)
        out.add(
          TvArtist(
            id = a.getString("id"),
            name = a.optString("name"),
            coverArt = a.optString("coverArt").ifEmpty { null },
            albumCount = a.optInt("albumCount"),
          ),
        )
      }
    }
    return out
  }

  private fun songsOf(list: org.json.JSONArray?): List<TvSong> =
    if (list == null) emptyList() else List(list.length()) { i ->
      val s = list.getJSONObject(i)
      TvSong(
        id = s.getString("id"),
        title = s.optString("title"),
        artist = s.optString("artist"),
        album = s.optString("album"),
        albumId = s.optString("albumId").ifEmpty { null },
        coverArt = s.optString("coverArt").ifEmpty { null },
        duration = s.optDouble("duration", 0.0),
        suffix = s.optString("suffix").ifEmpty { null },
        track = s.optInt("track").takeIf { it > 0 },
        starred = s.has("starred"),
        gainTrack = s.optJSONObject("replayGain")?.takeIf { it.has("trackGain") }?.optDouble("trackGain"),
        gainAlbum = s.optJSONObject("replayGain")?.takeIf { it.has("albumGain") }?.optDouble("albumGain"),
        gainPeak = s.optJSONObject("replayGain")?.takeIf { it.has("trackPeak") }?.optDouble("trackPeak"),
      )
    }

  /** The server's popular songs of an artist (`getTopSongs`, from Last.fm on Navidrome). */
  suspend fun topSongs(server: TvServer, artist: String, count: Int): List<TvSong> =
    songsOf(get(server, "getTopSongs", "artist=${enc(artist)}&count=$count").optJSONObject("topSongs")?.optJSONArray("song"))

  /** Songs similar to an artist (`getSimilarSongs2`). */
  suspend fun similarSongs(server: TvServer, artistId: String, count: Int): List<TvSong> =
    songsOf(get(server, "getSimilarSongs2", "id=${enc(artistId)}&count=$count").optJSONObject("similarSongs2")?.optJSONArray("song"))

  fun coverUrl(server: TvServer, coverArt: String, size: Int): String =
    "${base(server)}/rest/getCoverArt?id=${enc(coverArt)}&size=$size&${auth(server)}"

  /** `stream.view` like the app: the engine's analysis checks the original by this path. */
  fun streamUrl(server: TvServer, song: TvSong): String =
    "${base(server)}/rest/stream.view?id=${enc(song.id)}&${auth(server)}"
}
