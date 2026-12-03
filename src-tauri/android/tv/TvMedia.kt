package dev.psysonic.player

import android.content.Context
import android.graphics.Bitmap
import androidx.compose.ui.graphics.asAndroidBitmap
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File

/**
 * Android TV build only: tells the system what the native TV screens play, through the
 * phone's own `PsysonicMedia` session. With a playing session the system keeps the app alive
 * (foreground service, wake lock, audio focus) instead of letting the beamer fall asleep and
 * cut the music (Frank, 03.12.2026), and the session's buttons come back to `TvPlayer`.
 */
object TvMedia {
  private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main)
  private var started = false

  /** What the session last heard; reported again only on a change, or a jump in position. */
  private data class Report(val songId: String?, val playing: Boolean, val index: Int)

  fun start(context: Context, server: () -> TvServer?) {
    if (started) return
    started = true
    val app = context.applicationContext
    PsysonicMedia.nativeCommands = { name, seconds ->
      when (name) {
        "play" -> TvPlayer.play()
        "pause", "stop" -> TvPlayer.pause()
        "next" -> TvPlayer.next()
        "prev" -> TvPlayer.previous()
        "seek" -> TvPlayer.seek(seconds)
      }
    }

    // A new song: title, artist, album and cover to the session.
    scope.launch {
      TvPlayer.state.map { it.current }.distinctUntilChanged { a, b -> a?.id == b?.id }.collect { song ->
        if (song == null) return@collect
        val coverPath = server()?.let { s -> song.coverArt?.let { coverFile(app, s, it) } } ?: ""
        PsysonicMedia.showNative(song.title, song.artist, song.album, song.duration, coverPath)
      }
    }

    // Playing or paused, and the position when that changes or the user jumps.
    scope.launch {
      var last: Report? = null
      var lastPosition = 0.0
      TvPlayer.state.collect { s ->
        val report = Report(s.current?.id, s.playing, s.index)
        val jumped = kotlin.math.abs(s.position - lastPosition) > 3.0
        lastPosition = s.position
        if (s.current == null || (report == last && !jumped)) return@collect
        last = report
        PsysonicMedia.reportNative(s.playing, (s.position * 1000).toLong())
      }
    }
  }

  /** The cover as a file in the app's cache: the session only takes covers from there. */
  private suspend fun coverFile(context: Context, server: TvServer, coverArt: String): String? {
    val image = TvCovers.load(server, coverArt, 512) ?: return null
    return withContext(Dispatchers.IO) {
      runCatching {
        val file = File(context.cacheDir, "tv-now-cover.jpg")
        file.outputStream().use { image.asAndroidBitmap().compress(Bitmap.CompressFormat.JPEG, 90, it) }
        file.absolutePath
      }.getOrNull()
    }
  }
}
