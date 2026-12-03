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
)

/**
 * The few Subsonic calls the TV screens make themselves: the server's own album lists
 * (newest, recent, random: rankings the library index does not keep), cover and stream
 * addresses. Everything the index has comes through the web side instead (`TvWeb`).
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

  fun coverUrl(server: TvServer, coverArt: String, size: Int): String =
    "${base(server)}/rest/getCoverArt?id=${enc(coverArt)}&size=$size&${auth(server)}"

  fun streamUrl(server: TvServer, song: TvSong): String =
    "${base(server)}/rest/stream?id=${enc(song.id)}&${auth(server)}"
}
