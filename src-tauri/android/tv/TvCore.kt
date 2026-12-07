package dev.psysonic.player

import org.json.JSONArray
import org.json.JSONObject

/**
 * Android TV build only: the native TV screens' line to the Rust core
 * (`src-tauri/src/android/tv_bridge.rs`). The library is the app's own, already loaded by
 * Tauri. Both calls block briefly; call them off the main thread.
 */
object TvCore {
  @JvmStatic private external fun invoke(name: String, args: String): String
  @JvmStatic private external fun poll(): String

  /** Runs a core command; throws with the core's message when it fails. */
  fun call(name: String, args: JSONObject = JSONObject()): Any? {
    val reply = JSONObject(invoke(name, args.toString()))
    if (reply.has("error")) throw IllegalStateException(reply.getString("error"))
    return reply.opt("ok")
  }

  /** The core's events since the last call: `{event, payload}` each. */
  fun events(): List<JSONObject> {
    val all = JSONArray(poll())
    return List(all.length()) { all.getJSONObject(it) }
  }
}
