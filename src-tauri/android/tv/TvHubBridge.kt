package dev.psysonic.player

import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import org.json.JSONArray
import org.json.JSONObject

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
    scope.launch { reportLoop() }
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
  private suspend fun reportLoop() {
    val reporter = TvHubReport()
    var reportedTo: TvWeb? = null
    TvPlayer.state.collect { s ->
      // Always the current web view: a recreated activity brings a new one, the old is dead.
      val web = web ?: return@collect
      if (web !== reportedTo) {
        reporter.reset()
        reportedTo = web
      }
      val song = s.current
      val report = reporter.decide(song?.id, s.playing, s.index, s.queue.map { it.id }, s.position, System.currentTimeMillis())
        ?: return@collect
      val args = JSONObject()
        .put("track", song?.let(::trackJson) ?: JSONObject.NULL)
        .put("positionSec", s.position)
        .put("playing", s.playing)
        .put("index", s.index)
        .put("seeked", report.seeked)
      if (report.withQueue) args.put("queue", JSONArray().apply { s.queue.forEach { put(trackJson(it)) } })
      if (tvAttempt { web.call("hubReport", args, timeoutMs = 5_000) }.isSuccess) reporter.delivered(report)
    }
  }

  /** One command from the hub (`{ action, ... }`), on the main thread. */
  fun onCommand(json: String) {
    val o = runCatching { JSONObject(json) }.getOrNull() ?: return
    if (o.optString("action") == "playOn") {
      _playOn.value = tvPlayOnOf(o.optJSONObject("state"))
      return
    }
    commands.submit { handle(o) }
  }

  /** The hub's commands in their order: a takeover waits for the yield before it. */
  private val commands = TvSerial(scope) { e -> android.util.Log.w("PsysonicTv", "hub command failed: ${tvLogReason(e)}") }

  private suspend fun handle(o: JSONObject) {
    val web = web ?: return
    // What came in, without ids or names: which command reached the player is the first thing
    // to know when a remote's press does not do what it should.
    android.util.Log.i(
      "PsysonicTv",
      "hub ${o.optString("action")}" + when (o.optString("action")) {
        "takeover" -> " fresh=${o.optBoolean("fresh")} playing=${o.optBoolean("playing")}"
        "playItem" -> " mode=${o.optString("mode")} songs=${o.optJSONArray("songs")?.length() ?: 0}"
        else -> ""
      },
    )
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
        tvYield(
          wasPlaying = TvPlayer.state.value.playing,
          pause = { TvPlayer.pause() },
          save = { TvPlayer.saveQueueNow() },
          resume = { TvPlayer.play() },
          answer = { ok ->
            val answer = JSONObject().put("to", o.opt("to") ?: JSONObject.NULL).put("ok", ok)
            if (!ok) answer.put("reason", "queue_save_failed")
            tvAttempt { web.call("hubYielded", answer) }
          },
        )
      }
      "takeover" -> {
        // This TV takes over: the queue the other device just saved, then play.
        val server = web.state.value?.activeServer
        tvTakeover(
          fresh = o.optBoolean("fresh"),
          load = {
            val loaded = server != null && TvPlayer.takeOverServerQueue(server)
            if (loaded) {
              // The hub's position over the server's older one, for the same song.
              val s = TvPlayer.state.value
              TvRules.handoverPosition(
                fresh = o.optBoolean("fresh"),
                hubTrackId = o.optString("trackId").ifEmpty { null },
                hubSec = o.optDouble("positionSec").takeIf { !it.isNaN() },
                hubPlaying = o.optBoolean("playing"),
                ageMs = o.optLong("ageMs", 0),
                trackId = s.current?.id,
                duration = s.current?.duration ?: 0.0,
              )?.let(TvPlayer::seek)
            }
            loaded
          },
          hasSong = { TvPlayer.state.value.current != null },
          loadedIndex = { TvPlayer.state.value.index },
          startAt = TvPlayer::jumpTo,
          play = { TvPlayer.play() },
          fail = { reason -> tvAttempt { web.call("hubTakeoverFailed", JSONObject().put("reason", reason)) } },
        )
      }
    }
  }
}
