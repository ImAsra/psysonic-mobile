// ⚠️ Android territory. Copied into the generated project by `patch-gen.mjs`.
//
// Files the user picks or saves through Android's document picker come as `content://`
// addresses, which neither Rust nor the web view can open as files. Backups can be large,
// so they are not passed through the web view as bytes (that ran the app out of memory):
// this copies between such an address and a file in the app's own folders, streamed on a
// background thread. The web view asks through `PsysonicAndroidFiles` and hears back on
// `window.__psyFileCopied(id, error, path)` (`lib/util/exportFile.ts`).
package dev.psysonic.player

import android.content.ContentValues
import android.content.Context
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.os.Handler
import android.os.Looper
import android.provider.MediaStore
import android.provider.OpenableColumns
import android.webkit.JavascriptInterface
import android.webkit.WebView
import org.json.JSONObject
import java.io.File
import kotlin.concurrent.thread

class PsysonicFiles(
  private val context: Context,
  private val view: WebView,
  /** Only for Android 9's storage permission request. */
  private val activity: android.app.Activity? = null,
) {
  private val main = Handler(Looper.getMainLooper())

  /**
   * Picked document → a file in `dir` named after the document (import). The name comes
   * from the provider: addresses like `…/document/19` carry none, and the import tells
   * backup kinds apart by their extension. Android names a second save of a file
   * `a.psyfull (1)`; the counter moves in front of the extension.
   */
  @JavascriptInterface
  fun copyIn(id: Int, uri: String, dir: String) = copy(id) {
    val source = Uri.parse(uri)
    val name = (displayName(source)?.replace('/', '_') ?: "import")
      .replace(Regex("""^(.*)(\.[A-Za-z0-9]+) \((\d+)\)$"""), "$1 ($3)$2")
    // Earlier copies are done with (an import reloads the app); a full backup is large.
    File(dir).listFiles { file -> file.name.startsWith("picked-") }?.forEach { it.delete() }
    val target = File(dir, "picked-${System.currentTimeMillis()}-$name")
    val input = context.contentResolver.openInputStream(source) ?: error("cannot open $uri")
    input.use { src -> target.outputStream().use { dst -> src.copyTo(dst) } }
    target.path
  }

  private fun displayName(uri: Uri): String? =
    context.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { row ->
      if (row.moveToFirst()) row.getString(0) else null
    }

  /** File → document the picker created (export). */
  @JavascriptInterface
  fun copyOut(id: Int, path: String, uri: String) = copy(id) {
    // "wt": replace whatever the document held.
    val output = context.contentResolver.openOutputStream(Uri.parse(uri), "wt") ?: error("cannot open $uri")
    output.use { dst -> File(path).inputStream().use { src -> src.copyTo(dst) } }
    uri
  }

  /**
   * PNG file in the app's own folders → the phone's gallery, album "Psysonic" (Rewind's
   * "save every page"). Android 10+ needs no permission for its own pictures; Android 9
   * writes to shared storage only with WRITE_EXTERNAL_STORAGE (maxSdkVersion 28, asked
   * for on the first save; that save then answers "permission" and the user taps again).
   */
  @JavascriptInterface
  fun saveImageToGallery(id: Int, path: String, name: String) = copy(id) {
    if (Build.VERSION.SDK_INT < Build.VERSION_CODES.Q) {
      val permission = android.Manifest.permission.WRITE_EXTERNAL_STORAGE
      if (context.checkSelfPermission(permission) != PackageManager.PERMISSION_GRANTED) {
        activity?.runOnUiThread { activity.requestPermissions(arrayOf(permission), 4711) }
        error("permission")
      }
    }
    val values = ContentValues().apply {
      put(MediaStore.MediaColumns.DISPLAY_NAME, name)
      put(MediaStore.MediaColumns.MIME_TYPE, "image/png")
      if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
        put(MediaStore.MediaColumns.RELATIVE_PATH, "${Environment.DIRECTORY_PICTURES}/Psysonic")
        put(MediaStore.MediaColumns.IS_PENDING, 1)
      }
    }
    val resolver = context.contentResolver
    val target = resolver.insert(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, values) ?: error("cannot create $name")
    try {
      resolver.openOutputStream(target, "w").use { dst ->
        dst ?: error("cannot open $target")
        File(path).inputStream().use { src -> src.copyTo(dst) }
      }
      if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
        resolver.update(target, ContentValues().apply { put(MediaStore.MediaColumns.IS_PENDING, 0) }, null, null)
      }
    } catch (e: Exception) {
      resolver.delete(target, null, null)
      throw e
    }
    File(path).delete()
    target.toString()
  }

  private fun copy(id: Int, work: () -> String) {
    thread(name = "psysonic-file-copy") {
      val result = runCatching(work)
      val error = result.exceptionOrNull()?.let { JSONObject.quote(it.message ?: it.toString()) } ?: "null"
      val path = result.getOrNull()?.let(JSONObject::quote) ?: "null"
      main.post {
        view.evaluateJavascript("window.__psyFileCopied && window.__psyFileCopied($id, $error, $path)", null)
      }
    }
  }
}
