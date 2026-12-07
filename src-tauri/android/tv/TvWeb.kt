package dev.psysonic.player

import android.content.pm.ApplicationInfo
import android.os.Handler
import android.os.Looper
import android.webkit.JavascriptInterface
import android.webkit.WebView
import androidx.webkit.WebViewCompat
import androidx.webkit.WebViewFeature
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
) {
  /** Without the password: a server in a log line or a crash report must not carry it. */
  override fun toString(): String = "TvServer(id=$id, name=$name, url=$url, username=$username)"
}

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
/** Web answers slower than this land in the log. */
private const val SLOW_CALL_MS = 500L

class TvWeb(private val webView: WebView) {
  private val main = Handler(Looper.getMainLooper())
  private val nextId = AtomicLong()
  private val pending = ConcurrentHashMap<String, CompletableDeferred<JSONObject>>()
  private val _state = MutableStateFlow<TvWebState?>(null)

  /** `null` until the web side has started and sent its first state. */
  val state: StateFlow<TvWebState?> = _state

  /**
   * The web side reaches these methods through `PsysonicTvNative` (`tvNativeHost.ts`). On a
   * current WebView a message listener that only the app's own page in the main frame reaches;
   * any other script (a frame, a page navigated to) gets nothing. An old WebView without it
   * keeps the JavaScript interface.
   */
  fun install() {
    if (!WebViewFeature.isFeatureSupported(WebViewFeature.WEB_MESSAGE_LISTENER)) {
      android.util.Log.w("PsysonicTv", "web view without message listener, bridge as JavaScript interface")
      webView.addJavascriptInterface(this, "PsysonicTvNative")
      return
    }
    // The app's page; a debug build may load it from the dev server instead.
    val debug = webView.context.applicationInfo.flags and ApplicationInfo.FLAG_DEBUGGABLE != 0
    val origins = if (debug) setOf("*") else setOf("http://tauri.localhost", "https://tauri.localhost")
    WebViewCompat.addWebMessageListener(webView, "PsysonicTvNative", origins) { _, message, _, isMainFrame, _ ->
      if (!isMainFrame) return@addWebMessageListener
      val call = TvBridge.parse(message.data) ?: return@addWebMessageListener
      val a = call.args
      // On the main thread now: a broken message must not take the app down.
      runCatching {
        when (call.name) {
          "reply" -> reply(a[0], a[1])
          "changed" -> changed(a[0])
          "hub" -> hub(a[0])
          "log" -> log(a[0])
          "radioGone" -> radioGone()
        }
      }.onFailure { android.util.Log.w("PsysonicTv", "bridge ${call.name} failed: ${tvLogReason(it)}") }
    }
  }

  @JavascriptInterface
  fun reply(id: String, json: String) {
    pending.remove(id)?.complete(JSONObject(json))
  }

  /** A line for the log from the web side (no names or addresses). */
  @JavascriptInterface
  fun log(message: String) {
    android.util.Log.i("PsysonicTv", message.take(300))
  }

  /** A command from the hub for the native player (`tvHubLink.ts`). */
  @JavascriptInterface
  fun hub(json: String) {
    TvHubBridge.onCommand(json)
  }

  /** The station went away by itself (`watchTvRadio` in `tvMixPages.ts`). */
  @JavascriptInterface
  fun radioGone() {
    main.post { TvRadio.onGone() }
  }

  @JavascriptInterface
  fun changed(json: String) {
    val o = JSONObject(json)
    TvText.load(o.optJSONObject("i18n"))
    val next = parseState(o)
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
    val asked = System.currentTimeMillis()
    main.post { webView.evaluateJavascript(script, null) }
    val result = try {
      withTimeout(timeoutMs) { answer.await() }
    } catch (e: Exception) {
      android.util.Log.w("PsysonicTv", "call $name failed after ${System.currentTimeMillis() - asked} ms: ${tvLogReason(e)}")
      throw e
    } finally {
      pending.remove(id)
    }
    // Slow answers in the log: which screen waits on the web side, and how long.
    val took = System.currentTimeMillis() - asked
    if (took >= SLOW_CALL_MS) android.util.Log.i("PsysonicTv", "call $name took $took ms")
    if (!result.optBoolean("ok")) {
      // The web side's error text can hold a request URL with the sign-in: kept out of the log.
      android.util.Log.w("PsysonicTv", "call $name answered an error after $took ms")
      throw IllegalStateException(result.optString("error", "failed"))
    }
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
