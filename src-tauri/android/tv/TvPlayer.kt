package dev.psysonic.player

import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import org.json.JSONObject

/**
 * Android TV build only: the queue. On a TV the native screens own it, the web side keeps
 * none (`features/tvNative/TvNativeApp.tsx`), so this is the one place that starts tracks.
 * The engine itself stays the Rust core's (`TvCore`); its events come in four times a second.
 */
object TvPlayer {
  data class State(
    val queue: List<TvSong> = emptyList(),
    val index: Int = -1,
    val playing: Boolean = false,
    val position: Double = 0.0,
    val duration: Double = 0.0,
    val buffering: Boolean = false,
    val error: String? = null,
  ) {
    val current: TvSong? get() = queue.getOrNull(index)
  }

  /**
   * The playback settings the queue needs per song (from the web side's `settings`).
   * [transition]: off, gapless or crossfade. [levelling]: off, track, album or auto (ReplayGain).
   */
  data class Audio(
    val transition: String = "off",
    val levelling: String = "off",
    val preGainDb: Double = 0.0,
    val fallbackDb: Double = 0.0,
  )

  @Volatile var audio = Audio()
    private set

  /** Takes the playback part of a `settings` answer. */
  fun applySettings(o: JSONObject?) {
    if (o == null || !o.has("transition")) return
    audio = Audio(
      transition = o.optString("transition", "off"),
      levelling = o.optString("levelling", "off"),
      preGainDb = o.optDouble("replayGainPreGainDb", 0.0),
      fallbackDb = o.optDouble("replayGainFallbackDb", 0.0),
    )
  }

  /** Gapless: the queue index handed to the engine to follow the playing song, or -1. */
  @Volatile private var chained = -1

  private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
  private val _state = MutableStateFlow(State())
  val state: StateFlow<State> = _state
  private var server: TvServer? = null
  /** The server the queue plays from (for the system's now-playing cover). */
  val currentServer: TvServer? get() = server
  private var started = false

  fun start() {
    if (started) return
    started = true
    scope.launch {
      while (true) {
        for (e in runCatching { TvCore.events() }.getOrDefault(emptyList())) onEvent(e)
        delay(250)
      }
    }
  }

  private fun onEvent(e: JSONObject) {
    when (e.optString("event")) {
      "audio:playing" -> _state.update { s ->
        val d = e.optDouble("payload", 0.0)
        s.copy(playing = true, error = null, duration = if (d > 0) d else s.duration)
      }
      "audio:progress" -> e.optJSONObject("payload")?.let { p ->
        _state.update { s ->
          val d = p.optDouble("duration", 0.0)
          s.copy(
            position = p.optDouble("current_time", s.position),
            duration = if (d > 0) d else s.duration,
            buffering = p.optBoolean("buffering", false),
          )
        }
        maybeChainNext()
      }
      "audio:ended" -> {
        val s = _state.value
        android.util.Log.i("PsysonicTv", "track ended at ${s.index + 1}/${s.queue.size}")
        // The queue's own next song: with crossfade on, the engine ends the song early and
        // fades the next one in.
        if (s.index + 1 < s.queue.size) playAt(s.index + 1, manual = false)
        else _state.update { it.copy(playing = false, position = it.duration) }
      }
      "audio:track_switched" -> {
        val next = chained
        chained = -1
        val s = _state.value
        if (next == s.index + 1 && next < s.queue.size) {
          val d = e.optDouble("payload", 0.0)
          android.util.Log.i("PsysonicTv", "gapless switch to ${next + 1}/${s.queue.size}")
          _state.update { it.copy(index = next, position = 0.0, duration = if (d > 0) d else it.queue[next].duration) }
        }
      }
      "audio:error" -> _state.update { it.copy(playing = false, error = e.opt("payload")?.toString()) }
    }
  }

  fun playQueue(server: TvServer, songs: List<TvSong>, start: Int = 0) {
    if (songs.isEmpty()) return
    this.server = server
    _state.value = State(queue = songs, index = start.coerceIn(0, songs.lastIndex))
    playAt(_state.value.index)
  }

  /** [manual]: a pick, which starts at once; the queue running on passes false. */
  private fun playAt(index: Int, manual: Boolean = true) {
    val server = server ?: return
    val song = _state.value.queue.getOrNull(index) ?: return
    chained = -1
    _state.update { it.copy(index = index, position = 0.0, duration = song.duration, buffering = true) }
    scope.launch {
      runCatching {
        TvCore.call(
          "play",
          withGain(JSONObject(), index)
            .put("url", TvSubsonic.streamUrl(server, song))
            .put("duration", song.duration)
            .put("suffix", song.suffix ?: JSONObject.NULL)
            .put("manual", manual),
        )
      }.onFailure { err -> _state.update { it.copy(playing = false, error = err.message) } }
    }
  }

  /** Gapless: in the last 30 s, hands the next song to the engine once. */
  private fun maybeChainNext() {
    if (audio.transition != "gapless") return
    val s = _state.value
    val next = s.index + 1
    val remaining = s.duration - s.position
    if (next >= s.queue.size || chained == next || remaining <= 0 || remaining >= 30 || s.buffering) return
    val server = server ?: return
    val song = s.queue[next]
    chained = next
    scope.launch {
      runCatching {
        TvCore.call(
          "chain",
          withGain(JSONObject(), next)
            .put("url", TvSubsonic.streamUrl(server, song))
            .put("duration", song.duration),
        )
      }.onFailure { chained = -1 }
    }
  }

  /**
   * ReplayGain for the song at [index], as the web player picks it (`resolveReplayGainDb`):
   * album gain on "album", and on "auto" when a neighbour in the queue is from the same album.
   */
  private fun withGain(o: JSONObject, index: Int): JSONObject {
    val a = audio
    val queue = _state.value.queue
    val song = queue.getOrNull(index) ?: return o
    if (a.levelling == "off") return o
    val useAlbum = when (a.levelling) {
      "album" -> true
      "track" -> false
      else -> song.albumId != null &&
        (queue.getOrNull(index - 1)?.albumId == song.albumId || queue.getOrNull(index + 1)?.albumId == song.albumId)
    }
    val db = if (useAlbum) song.gainAlbum ?: song.gainTrack else song.gainTrack
    db?.let { o.put("gainDb", it) }
    song.gainPeak?.let { o.put("gainPeak", it) }
    return o.put("preGainDb", a.preGainDb).put("fallbackDb", a.fallbackDb)
  }

  /** Plays the queue's song at [index] (a pick in the queue). */
  fun jumpTo(index: Int) {
    if (index in _state.value.queue.indices) playAt(index)
  }

  fun toggle() {
    val s = _state.value
    if (s.current == null) return
    scope.launch {
      runCatching { TvCore.call(if (s.playing) "pause" else "resume", JSONObject()) }
        .onSuccess { _state.update { it.copy(playing = !s.playing) } }
    }
  }

  fun play() {
    if (!_state.value.playing) toggle()
  }

  fun pause() {
    if (_state.value.playing) toggle()
  }

  /** Jumps [seconds] forward (or back when negative) within the song. */
  fun skipBy(seconds: Double) {
    val s = _state.value
    if (s.current == null) return
    val target = (s.position + seconds).coerceIn(0.0, if (s.duration > 0) s.duration else Double.MAX_VALUE)
    seek(target)
  }

  fun next() {
    val s = _state.value
    if (s.index + 1 < s.queue.size) playAt(s.index + 1)
  }

  fun previous() {
    val s = _state.value
    if (s.position > 3 || s.index == 0) seek(0.0) else playAt(s.index - 1)
  }

  fun seek(seconds: Double) {
    scope.launch { runCatching { TvCore.call("seek", JSONObject().put("seconds", seconds.coerceAtLeast(0.0))) } }
  }
}
