package dev.psysonic.player

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.tv.material3.Surface
import kotlinx.coroutines.launch
import org.json.JSONObject

/** One server the TV knows, as `serverList` answers it. */
data class TvServerItem(
  val id: String,
  val name: String,
  val url: String,
  val username: String,
  val active: Boolean,
  val tracks: Int?,
) {
  val host: String get() = url.removePrefix("https://").removePrefix("http://").trimEnd('/')
  val label: String get() = name.ifBlank { host }
}

fun tvServerItemsOf(a: org.json.JSONArray?): List<TvServerItem>? {
  if (a == null) return null
  return List(a.length()) { i ->
    a.getJSONObject(i).let {
      TvServerItem(
        id = it.optString("id"),
        name = it.optString("name"),
        url = it.optString("url"),
        username = it.optString("username"),
        active = it.optBoolean("active"),
        tracks = if (it.isNull("tracks")) null else it.optInt("tracks"),
      )
    }
  }
}

/**
 * Editing a server (draft A, 04.12.2026): the sign-in's fields, filled in; an empty password
 * keeps the saved one. The web side checks a changed address or user before it saves.
 */
@Composable
fun TvServerEditPage(web: TvWeb, server: TvServerItem, onDone: (saved: Boolean) -> Unit) {
  val scope = rememberCoroutineScope()
  var name by remember { mutableStateOf(server.name) }
  var url by remember { mutableStateOf(server.url) }
  var user by remember { mutableStateOf(server.username) }
  var password by remember { mutableStateOf("") }
  var busy by remember { mutableStateOf(false) }
  var error by remember { mutableStateOf<String?>(null) }
  val nameFocus = remember { FocusRequester() }
  val urlFocus = remember { FocusRequester() }
  val userFocus = remember { FocusRequester() }
  val passwordFocus = remember { FocusRequester() }
  val saveFocus = remember { FocusRequester() }

  LaunchedEffect(Unit) { focusWhenReady(nameFocus) }
  // Always ours: switched off while saving, Back went to the page behind and left the settings
  // with the save still running. While it saves, Back does nothing.
  BackHandler { if (!busy) onDone(false) }

  fun save() {
    if (busy || url.isBlank() || user.isBlank()) return
    busy = true
    error = null
    scope.launch {
      val args = JSONObject()
        .put("serverId", server.id)
        .put("name", name.trim())
        .put("url", url.trim())
        .put("username", user.trim())
        .put("password", password)
      val ok = runCatching { (web.call("serverUpdate", args) as? JSONObject)?.optBoolean("ok") == true }.getOrDefault(false)
      busy = false
      if (ok) onDone(true) else error = TvText.serverEditFailed
    }
  }

  Row(
    Modifier.fillMaxSize().background(TvColors.Base).padding(horizontal = 48.dp, vertical = 27.dp),
    horizontalArrangement = Arrangement.spacedBy(60.dp, Alignment.CenterHorizontally),
    verticalAlignment = Alignment.CenterVertically,
  ) {
    Column(Modifier.width(310.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
      TvLabel(
        TvText.serverEditTitle(server.label),
        fontSize = 24.sp, lineHeight = 30.sp, fontWeight = FontWeight.SemiBold, fontFamily = TvFonts.Display, color = TvColors.Text,
        modifier = Modifier.semantics { heading() },
      )
    }
    Column(Modifier.width(380.dp), verticalArrangement = Arrangement.spacedBy(11.dp)) {
      TvField(
        label = TvText.serverName, icon = TvIconPaths.Settings, value = name, onChange = { name = it },
        placeholder = server.host, keyboard = KeyboardType.Text, focus = nameFocus, next = urlFocus,
      )
      TvField(
        label = TvText.address, icon = TvIconPaths.Globe, value = url, onChange = { url = it },
        placeholder = "https://", keyboard = KeyboardType.Uri, focus = urlFocus, next = userFocus,
      )
      TvField(
        label = TvText.user, icon = TvIconPaths.User, value = user, onChange = { user = it },
        placeholder = "", keyboard = KeyboardType.Text, focus = userFocus, next = passwordFocus,
      )
      TvField(
        label = TvText.password, icon = TvIconPaths.Lock, value = password, onChange = { password = it },
        placeholder = TvText.passwordKeep, keyboard = KeyboardType.Password, focus = passwordFocus, next = saveFocus,
        hidden = true, done = { save() },
      )
      Surface(
        onClick = { save() },
        enabled = !busy,
        modifier = Modifier.fillMaxWidth().height(44.dp).focusRequester(saveFocus).speaks(if (busy) TvText.saving else TvText.save),
        shape = ClickableShape(9),
        colors = TvFocus.colors(container = TvColors.Mauve, content = TvColors.Base),
        border = TvFocus.border(RoundedCornerShape(9.dp)),
        scale = TvFocus.scale(),
      ) {
        Row(Modifier.fillMaxSize().silent(), horizontalArrangement = Arrangement.Center, verticalAlignment = Alignment.CenterVertically) {
          TvLabel(if (busy) TvText.saving else TvText.save, fontSize = 16.sp, fontWeight = FontWeight.SemiBold)
        }
      }
      TvLabel(error ?: "", fontSize = 13.sp, color = TvColors.Text, modifier = Modifier.height(20.dp).padding(top = 0.dp))
    }
  }
}
