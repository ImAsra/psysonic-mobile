package dev.psysonic.player

import android.os.Bundle
import android.text.SpannableString
import android.text.Spanned
import android.text.style.LocaleSpan
import android.view.View
import android.view.ViewGroup
import android.view.accessibility.AccessibilityEvent
import androidx.core.view.AccessibilityDelegateCompat
import androidx.core.view.ViewCompat
import androidx.core.view.accessibility.AccessibilityNodeInfoCompat
import androidx.core.view.accessibility.AccessibilityNodeProviderCompat
import java.util.Locale
import java.util.concurrent.ConcurrentHashMap
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.boundsInWindow
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalView

/**
 * Text fields' labels in the app's language. A text field's own text is what was typed, so it
 * needs a label of its own, and Compose cannot give it one TalkBack reads: a `contentDescription`
 * lands on a separate, unfocusable node (measured on the projector, 06.12.2026, also with
 * `mergeDescendants`), and the hint property is internal in Compose 1.13. TalkBack then read the
 * placeholder in the system's voice. So each field tells this object where it is on the screen
 * and what it is called ([fieldLabel]); a wrapper around the Compose view's accessibility
 * delegate gives the editable node at that place its label as a hint, marked with the app's
 * language (a LocaleSpan). Everything else passes through unchanged.
 */
object TvFieldSpeech {
  private val places = ConcurrentHashMap<Any, TvRules.FieldPlace>()
  private val labels = ConcurrentHashMap<Any, String>()

  /** On the ComposeView: its inner view (and any later one) gets the wrapper. */
  fun install(compose: ViewGroup) {
    for (i in 0 until compose.childCount) wrap(compose.getChildAt(i))
    compose.setOnHierarchyChangeListener(object : ViewGroup.OnHierarchyChangeListener {
      override fun onChildViewAdded(parent: View?, child: View) = wrap(child)
      override fun onChildViewRemoved(parent: View?, child: View?) = Unit
    })
  }

  private fun wrap(view: View) {
    val inner = ViewCompat.getAccessibilityDelegate(view) ?: return
    if (inner is Wrapper) return
    ViewCompat.setAccessibilityDelegate(view, Wrapper(inner))
  }

  /** On a text field: the label TalkBack reads for it, in the app's language. */
  @Composable
  fun Modifier.fieldLabel(label: String): Modifier {
    val key = remember { Any() }
    val view = LocalView.current
    SideEffect { labels[key] = label }
    DisposableEffect(key) { onDispose { places.remove(key); labels.remove(key) } }
    return onGloballyPositioned { c ->
      val b = c.boundsInWindow()
      val at = IntArray(2).also { view.getLocationOnScreen(it) }
      places[key] = TvRules.FieldPlace(key, b.left.toInt() + at[0], b.top.toInt() + at[1], b.right.toInt() + at[0], b.bottom.toInt() + at[1])
    }
  }

  /** [text] marked as spoken in [tag]; text that already names its language stays as it is. */
  private fun tagged(text: CharSequence?, tag: String): CharSequence? {
    if (text.isNullOrEmpty() || text is Spanned) return text
    return SpannableString(text).apply { setSpan(LocaleSpan(Locale.forLanguageTag(tag)), 0, length, 0) }
  }

  private fun tag(info: AccessibilityNodeInfoCompat) {
    val tag = TvRules.fieldSpeechLanguage(info.isEditable, TvText.language) ?: return
    if (info.hintText.isNullOrEmpty()) {
      val r = android.graphics.Rect().also { info.getBoundsInScreen(it) }
      val key = TvRules.fieldAt(places.values, r.centerX(), r.centerY())
      info.hintText = key?.let { labels[it] }
    }
    info.contentDescription = tagged(info.contentDescription, tag)
    info.hintText = tagged(info.hintText, tag)
  }

  private class Wrapper(private val inner: AccessibilityDelegateCompat) : AccessibilityDelegateCompat() {
    override fun getAccessibilityNodeProvider(host: View): AccessibilityNodeProviderCompat? =
      inner.getAccessibilityNodeProvider(host)?.let { Provider(it) }

    override fun sendAccessibilityEvent(host: View, eventType: Int) = inner.sendAccessibilityEvent(host, eventType)
    override fun sendAccessibilityEventUnchecked(host: View, event: AccessibilityEvent) = inner.sendAccessibilityEventUnchecked(host, event)
    override fun dispatchPopulateAccessibilityEvent(host: View, event: AccessibilityEvent) = inner.dispatchPopulateAccessibilityEvent(host, event)
    override fun onPopulateAccessibilityEvent(host: View, event: AccessibilityEvent) = inner.onPopulateAccessibilityEvent(host, event)
    override fun onInitializeAccessibilityEvent(host: View, event: AccessibilityEvent) = inner.onInitializeAccessibilityEvent(host, event)
    override fun onInitializeAccessibilityNodeInfo(host: View, info: AccessibilityNodeInfoCompat) = inner.onInitializeAccessibilityNodeInfo(host, info)
    override fun onRequestSendAccessibilityEvent(host: ViewGroup, child: View, event: AccessibilityEvent) = inner.onRequestSendAccessibilityEvent(host, child, event)
    override fun performAccessibilityAction(host: View, action: Int, args: Bundle?) = inner.performAccessibilityAction(host, action, args)
  }

  private class Provider(private val inner: AccessibilityNodeProviderCompat) : AccessibilityNodeProviderCompat() {
    override fun createAccessibilityNodeInfo(virtualViewId: Int): AccessibilityNodeInfoCompat? =
      inner.createAccessibilityNodeInfo(virtualViewId)?.also { tag(it) }

    override fun findAccessibilityNodeInfosByText(text: String, virtualViewId: Int): MutableList<AccessibilityNodeInfoCompat>? =
      inner.findAccessibilityNodeInfosByText(text, virtualViewId)

    override fun findFocus(focus: Int): AccessibilityNodeInfoCompat? = inner.findFocus(focus)?.also { tag(it) }

    override fun performAction(virtualViewId: Int, action: Int, arguments: Bundle?): Boolean =
      inner.performAction(virtualViewId, action, arguments)

    override fun addExtraDataToAccessibilityNodeInfo(virtualViewId: Int, info: AccessibilityNodeInfoCompat, extraDataKey: String, arguments: Bundle?) =
      inner.addExtraDataToAccessibilityNodeInfo(virtualViewId, info, extraDataKey, arguments)
  }
}
