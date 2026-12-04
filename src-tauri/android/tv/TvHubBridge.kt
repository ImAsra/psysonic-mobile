package dev.psysonic.player

import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import org.json.JSONArray
import org.json.JSONObject
import kotlin.math.abs

/**
 * The TV as a hub device, native half: reports the player to the web side's hub link
 * (`tvHubLink.ts`, `hubReport`) and carries out the hub's commands it passes on through
 * `PsysonicTvNative.hub`. The hub connection and its token live on the web side.
 */
object TvHubBridge {
  private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main)
  private var web: TvWeb? = null
  private var started = false

  /** The hub's players for the player's "Wiedergeben auf" button; pushed by the web side. */
  private val _playOn = kotlinx.coroutines.flow.MutableStateFlow(TvPlayOn())
  val playOn: kotlinx.coroutines.flow.StateFlow<TvPlayOn> = _playOn

  fun start(web: TvWeb) {
    this.web = web
    if (started) return
    started = true
    scope.launch { reportLoop(web) }
  }

  private fun trackJson(song: TvSong) = JSONObject()
    .put("id", song.id)
    .put("title", song.title)
    .put("artist", song.artist)
    .put("album", song.album)
    .put("albumId", song.albumId ?: JSONObject.NULL)
    .put("coverArt", song.coverArt ?: JSONObject.NULL)
    .put("durationSec", song.duration)

  /**
   * A report on a new song, play/pause, a jump in the song, a changed queue, and every 5 s
   * while it plays (the position for the remotes). The state flow ticks four times a second.
   */
  private suspend fun reportLoop(web: TvWeb) {
    var lastKey = ""
    var lastQueue: List<String>? = null
    var lastPos = 0.0
    var lastAt = 0L
    var lastSent = 0L
    TvPlayer.state.collect { s ->
      val now = System.currentTimeMillis()
      val song = s.current
      val key = "${song?.id}|${s.playing}|${s.index}"
      val ids = s.queue.map { it.id }
      val queueChanged = ids != lastQueue
      val expected = lastPos + if (s.playing && lastAt > 0) (now - lastAt) / 1000.0 else 0.0
      val seeked = key == lastKey && abs(s.position - expected) > 3
      lastPos = s.position
      lastAt = now
      if (key == lastKey && !queueChanged && !seeked && !(s.playing && now - lastSent > 5000)) return@collect
      lastKey = key
      lastSent = now
      val args = JSONObject()
        .put("track", song?.let(::trackJson) ?: JSONObject.NULL)
        .put("positionSec", s.position)
        .put("playing", s.playing)
        .put("index", s.index)
        .put("seeked", seeked)
      if (queueChanged) {
        lastQueue = ids
        args.put("queue", JSONArray().apply { s.queue.forEach { put(trackJson(it)) } })
      }
      runCatching { web.call("hubReport", args, timeoutMs = 5_000) }
    }
  }

  /** One command from the hub (`{ action, ... }`), on the main thread. */
  fun onCommand(json: String) {
    val o = runCatching { JSONObject(json) }.getOrNull() ?: return
    if (o.optString("action") == "playOn") {
      _playOn.value = tvPlayOnOf(o.optJSONObject("state"))
      return
    }
    scope.launch { handle(o) }
  }

  private suspend fun handle(o: JSONObject) {
    val web = web ?: return
    when (o.optString("action")) {
      "play" -> TvPlayer.play()
      "pause" -> TvPlayer.pause()
      "toggle" -> TvPlayer.toggle()
      "next" -> TvPlayer.next()
      "prev" -> TvPlayer.previous()
      "seek" -> o.optDouble("positionSec").takeIf { !it.isNaN() }?.let { TvPlayer.seek(it) }
      "playIndex" -> {
        val index = o.optInt("index", -1)
        val q = TvPlayer.state.value.queue
        // Ignored when the queue changed since the remote saw it.
        if (index in q.indices && (o.isNull("trackId") || q[index].id == o.optString("trackId"))) TvPlayer.jumpTo(index)
      }
      "playItem" -> {
        val songs = o.optJSONArray("songs").mapObjects(::tvSongOf)
        if (songs.isEmpty()) return
        when (o.optString("mode")) {
          "next" -> TvPlayer.insertNext(songs)
          "add" -> TvPlayer.append(songs)
          else -> {
            val server = web.state.value?.activeServer ?: return
            TvPlayer.playQueue(server, songs, start = o.optInt("index", 0).coerceIn(0, songs.lastIndex))
          }
        }
      }
      "yield" -> {
        // Another device takes over: pause here, then the queue and position to the server.
        TvPlayer.pause()
        val ok = TvPlayer.saveQueueNow()
        val answer = JSONObject().put("to", o.opt("to") ?: JSONObject.NULL).put("ok", ok)
        if (!ok) answer.put("reason", "queue_save_failed")
        runCatching { web.call("hubYielded", answer) }
      }
      "takeover" -> {
        // This TV takes over: the queue the other device just saved, then play.
        val server = web.state.value?.activeServer
        if (server != null) runCatching { TvPlayer.adoptServerQueue(server) }
        if (server == null || TvPlayer.state.value.current == null) {
          runCatching { web.call("hubTakeoverFailed", JSONObject().put("reason", "queue_unavailable")) }
          return
        }
        if (o.optBoolean("fresh")) TvPlayer.jumpTo(0)
        TvPlayer.play()
      }
    }
  }
}
