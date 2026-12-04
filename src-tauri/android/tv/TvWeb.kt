package dev.psysonic.player

import android.os.Handler
import android.os.Looper
import android.webkit.JavascriptInterface
import android.webkit.WebView
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.withTimeout
import org.json.JSONObject
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.atomic.AtomicLong

/** One signed-in server as the web side keeps it (`features/tvNative/tvNativeBridge.ts`). */
data class TvServer(
  val id: String,
  val name: String,
  val url: String,
  val username: String,
  val password: String,
  /** The library index's key for this server. */
  val indexKey: String,
)

data class TvWebState(
  val loggedIn: Boolean,
  val activeServerId: String?,
  /** The web side's migration phase; the library is ready once it is `completed`. */
  val migration: String,
  val servers: List<TvServer>,
) {
  val activeServer: TvServer? get() = servers.firstOrNull { it.id == activeServerId }
}

/**
 * Android TV build only: the native screens' line to the web side, which runs there without
 * a page and keeps sign-in, migrations and the library sync. Calls go out through
 * `window.__psysonicTv.call`, answers and changes come back through this JavaScript interface.
 */
class TvWeb(private val webView: WebView) {
  private val main = Handler(Looper.getMainLooper())
  private val nextId = AtomicLong()
  private val pending = ConcurrentHashMap<String, CompletableDeferred<JSONObject>>()
  private val _state = MutableStateFlow<TvWebState?>(null)

  /** `null` until the web side has started and sent its first state. */
  val state: StateFlow<TvWebState?> = _state

  fun install() {
    webView.addJavascriptInterface(this, "PsysonicTvNative")
  }

  @JavascriptInterface
  fun reply(id: String, json: String) {
    pending.remove(id)?.complete(JSONObject(json))
  }

  /** A command from the hub for the native player (`tvHubLink.ts`). */
  @JavascriptInterface
  fun hub(json: String) {
    TvHubBridge.onCommand(json)
  }

  @JavascriptInterface
  fun changed(json: String) {
    val next = parseState(JSONObject(json))
    TvServers.byId = next.servers.associateBy { it.id }
    _state.value = next
  }

  /** Calls `name` on the web side; throws when it fails or does not answer in time. */
  suspend fun call(name: String, args: JSONObject = JSONObject(), timeoutMs: Long = 30_000): Any? {
    val id = nextId.incrementAndGet().toString()
    val answer = CompletableDeferred<JSONObject>()
    pending[id] = answer
    val script = "window.__psysonicTv && window.__psysonicTv.call(" +
      "${JSONObject.quote(id)}, ${JSONObject.quote(name)}, ${JSONObject.quote(args.toString())})"
    main.post { webView.evaluateJavascript(script, null) }
    val result = try {
      withTimeout(timeoutMs) { answer.await() }
    } finally {
      pending.remove(id)
    }
    if (!result.optBoolean("ok")) throw IllegalStateException(result.optString("error", "failed"))
    return result.opt("value")
  }

  private fun parseState(o: JSONObject): TvWebState {
    val list = o.optJSONArray("servers")
    val servers = (0 until (list?.length() ?: 0)).mapNotNull { i ->
      val s = list!!.optJSONObject(i) ?: return@mapNotNull null
      TvServer(
        id = s.optString("id"),
        name = s.optString("name"),
        url = s.optString("url"),
        username = s.optString("username"),
        password = s.optString("password"),
        indexKey = s.optString("indexKey"),
      )
    }
    return TvWebState(
      loggedIn = o.optBoolean("loggedIn"),
      activeServerId = if (o.isNull("activeServerId")) null else o.optString("activeServerId"),
      migration = o.optString("migration"),
      servers = servers,
    )
  }
}
