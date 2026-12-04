package dev.psysonic.player

import android.graphics.BitmapFactory
import android.util.LruCache
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.PathParser
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.tv.material3.Border
import androidx.tv.material3.ClickableSurfaceDefaults
import androidx.tv.material3.MaterialTheme
import androidx.tv.material3.darkColorScheme
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.withContext
import java.net.HttpURLConnection
import java.net.URL

// Catppuccin Mocha, accent Mauve (the Psy apps' colours).
object TvColors {
  val Crust = Color(0xFF11111B)
  val Mantle = Color(0xFF181825)
  val Base = Color(0xFF1E1E2E)
  val Surface0 = Color(0xFF313244)
  val Surface1 = Color(0xFF45475A)
  val Overlay2 = Color(0xFF9399B2)
  val Subtext = Color(0xFFA6ADC8)
  val Text = Color(0xFFCDD6F4)
  val Mauve = Color(0xFFCBA6F7)
  val Blue = Color(0xFF89B4FA)
  val Green = Color(0xFFA6E3A1)
  val Red = Color(0xFFF38BA8)
  /** Mauve dark enough to read on the light focused surface. */
  val MauveDeep = Color(0xFF8839EF)
  /** Red dark enough to read on the light focused surface (Latte red). */
  val RedDeep = Color(0xFFD20F39)
}

@Composable
fun TvTheme(content: @Composable () -> Unit) {
  MaterialTheme(
    colorScheme = darkColorScheme(
      primary = TvColors.Mauve,
      onPrimary = TvColors.Base,
      background = TvColors.Base,
      onBackground = TvColors.Text,
      surface = TvColors.Surface0,
      onSurface = TvColors.Text,
      surfaceVariant = TvColors.Surface0,
      onSurfaceVariant = TvColors.Subtext,
      inverseSurface = TvColors.Text,
      inverseOnSurface = TvColors.Base,
    ),
    content = content,
  )
}

/**
 * The one focus look (look C, finer since 03.12.2026): the focused element turns light with
 * dark text, a thin Mauve edge and a slight lift, so focus never rests on colour alone.
 */
object TvFocus {
  val scale = 1.04f
  val edge = 2.dp

  @Composable
  fun colors(container: Color = Color.Transparent, content: Color = TvColors.Text) =
    ClickableSurfaceDefaults.colors(
      containerColor = container,
      contentColor = content,
      focusedContainerColor = TvColors.Text,
      focusedContentColor = TvColors.Base,
      pressedContainerColor = TvColors.Subtext,
      pressedContentColor = TvColors.Base,
    )

  @Composable
  fun border(shape: Shape) = ClickableSurfaceDefaults.border(
    focusedBorder = Border(BorderStroke(edge, TvColors.Mauve), inset = 0.dp, shape = shape),
  )

  @Composable
  fun scale() = ClickableSurfaceDefaults.scale(focusedScale = scale)
}

/**
 * Moves the focus to [requester] once it is attached: a lazy row's first card is composed
 * a frame or two after the data arrives, and a request before that goes nowhere.
 */
suspend fun focusWhenReady(requester: androidx.compose.ui.focus.FocusRequester, tries: Int = 20): Boolean {
  repeat(tries) {
    if (runCatching { requester.requestFocus() }.getOrDefault(false)) return true
    kotlinx.coroutines.delay(50)
  }
  return false
}

// ── Icons: Lucide path data (TvGraphics.kt) as image vectors, built once each.
private val iconCache = HashMap<String, ImageVector>()

fun tvIcon(path: String, filled: Boolean = false): ImageVector = iconCache.getOrPut(path + filled) {
  val nodes = PathParser().parsePathString(path).toNodes()
  ImageVector.Builder(defaultWidth = 24.dp, defaultHeight = 24.dp, viewportWidth = 24f, viewportHeight = 24f)
    .addPath(
      pathData = nodes,
      fill = if (filled) SolidColor(Color.Black) else null,
      stroke = if (filled) null else SolidColor(Color.Black),
      strokeLineWidth = 2f,
      strokeLineCap = StrokeCap.Round,
      strokeLineJoin = StrokeJoin.Round,
    )
    .build()
}

@Composable
fun TvIcon(path: String, tint: Color, size: Dp = 20.dp, filled: Boolean = false, modifier: Modifier = Modifier) {
  Image(
    imageVector = tvIcon(path, filled),
    contentDescription = null,
    colorFilter = ColorFilter.tint(tint),
    modifier = modifier.size(size),
  )
}

// ── The wordmark and the small P, in the Psysonic gradient (Mauve to Blue).
private fun logoVector(width: Float, height: Float, dx: Float, dy: Float, path: String): ImageVector =
  ImageVector.Builder(defaultWidth = width.dp, defaultHeight = height.dp, viewportWidth = width, viewportHeight = height)
    .addGroup(translationX = dx, translationY = dy)
    .addPath(
      pathData = PathParser().parsePathString(path).toNodes(),
      fill = Brush.linearGradient(
        listOf(TvColors.Mauve, TvColors.Blue),
        start = Offset(-dx, -dy),
        end = Offset(width - dx, height - dy),
      ),
    )
    .clearGroup()
    .build()

val TvWordmark: ImageVector by lazy {
  with(TvLogoPaths) { logoVector(WordmarkWidth, WordmarkHeight, WordmarkDx, WordmarkDy, WordmarkPath) }
}
val TvMark: ImageVector by lazy {
  with(TvLogoPaths) { logoVector(MarkWidth, MarkHeight, MarkDx, MarkDy, MarkPath) }
}

// ── Covers: the server's cover art, kept in memory while the app runs.
object TvCovers {
  private val cache = object : LruCache<String, ImageBitmap>(48 * 1024 * 1024) {
    override fun sizeOf(key: String, value: ImageBitmap) = value.width * value.height * 4
  }
  private val gate = Semaphore(4)

  private fun key(server: TvServer, coverArt: String, size: Int) = "${server.id}:$coverArt@$size"

  fun cached(server: TvServer, coverArt: String, size: Int): ImageBitmap? = cache.get(key(server, coverArt, size))

  suspend fun load(server: TvServer, coverArt: String, size: Int): ImageBitmap? {
    cached(server, coverArt, size)?.let { return it }
    return gate.withPermit {
      withContext(Dispatchers.IO) {
        runCatching {
          val conn = URL(TvSubsonic.coverUrl(server, coverArt, size)).openConnection() as HttpURLConnection
          try {
            conn.connectTimeout = 8000
            conn.readTimeout = 15000
            conn.inputStream.use { BitmapFactory.decodeStream(it) }?.asImageBitmap()
          } finally {
            conn.disconnect()
          }
        }.getOrNull()?.also { cache.put(key(server, coverArt, size), it) }
      }
    }
  }
}

@Composable
fun TvCover(
  server: TvServer,
  coverArt: String?,
  sizePx: Int,
  shape: Shape,
  description: String,
  modifier: Modifier = Modifier,
) {
  var image by remember(server.id, coverArt, sizePx) { mutableStateOf(coverArt?.let { TvCovers.cached(server, it, sizePx) }) }
  LaunchedEffect(server.id, coverArt, sizePx) {
    if (image == null && coverArt != null) image = TvCovers.load(server, coverArt, sizePx)
  }
  Box(
    modifier
      .clip(shape)
      .background(Brush.linearGradient(listOf(TvColors.Surface1, TvColors.Surface0)))
      .semantics { contentDescription = description },
  ) {
    image?.let { Image(it, contentDescription = null, contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize()) }
  }
}
