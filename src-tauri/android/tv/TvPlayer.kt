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
      }
      "audio:ended" -> {
        val s = _state.value
        android.util.Log.i("PsysonicTv", "track ended at ${s.index + 1}/${s.queue.size}")
        if (s.index + 1 < s.queue.size) playAt(s.index + 1)
        else _state.update { it.copy(playing = false, position = it.duration) }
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

  private fun playAt(index: Int) {
    val server = server ?: return
    val song = _state.value.queue.getOrNull(index) ?: return
    _state.update { it.copy(index = index, position = 0.0, duration = song.duration, buffering = true) }
    scope.launch {
      runCatching {
        TvCore.call(
          "play",
          JSONObject()
            .put("url", TvSubsonic.streamUrl(server, song))
            .put("duration", song.duration)
            .put("suffix", song.suffix ?: JSONObject.NULL),
        )
      }.onFailure { err -> _state.update { it.copy(playing = false, error = err.message) } }
    }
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
