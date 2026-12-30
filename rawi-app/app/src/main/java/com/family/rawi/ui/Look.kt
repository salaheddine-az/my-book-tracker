package com.family.rawi.ui

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.LocalTextStyle
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.addPathNodes
import androidx.compose.ui.text.PlatformTextStyle
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.graphics.ColorUtils
import com.family.rawi.R
import com.family.rawi.data.Cover
import com.family.rawi.data.CoverColors

val Readex = FontFamily(
    Font(R.font.readex_400, FontWeight.Normal), Font(R.font.readex_500, FontWeight.Medium),
    Font(R.font.readex_600, FontWeight.SemiBold), Font(R.font.readex_700, FontWeight.Bold),
)

val Night = Color(0xFF0C0D11)
val NightRaised = Color(0xFF1C1E25)
val NightMuted = Color(0xFFA3A6AE)
val Coral = Color(0xFFFF8A66)

/** Every colour on a book's screens, worked out from the two its cover gave. */
@Immutable
class Tone(val field: Color, val accent: Color) {
    private val f = FloatArray(3).also { ColorUtils.colorToHSL(field.toArgb(), it) }
    private val a = FloatArray(3).also { ColorUtils.colorToHSL(accent.toArgb(), it) }
    private fun hsl(h: Float, s: Float, l: Float) = Color(CoverColors.hsl(h, s.coerceIn(0f, 1f), l))
    val raised = hsl(f[0], f[1] * .82f, .235f)
    val deep = hsl(f[0], f[1] * 1.05f, .095f)
    val well = hsl(f[0], f[1] * .95f, .142f)
    val off = hsl(f[0], f[1] * .6f, .26f)
    val ink = hsl(a[0], a[1] * .9f, .965f)
    val muted = hsl(f[0], f[1] * .38f, .77f)
    val dim = hsl(f[0], f[1] * .30f, .63f)
}

val DefaultTone = Tone(Color(CoverColors.DEFAULT_FIELD), Color(CoverColors.DEFAULT_ACCENT))

@Composable
fun toneOf(cover: Cover?): Tone {
    val field by animateColorAsState(cover?.let { Color(it.field) } ?: DefaultTone.field, tween(500), label = "field")
    val accent by animateColorAsState(cover?.let { Color(it.accent) } ?: DefaultTone.accent, tween(500), label = "accent")
    return remember(field, accent) { Tone(field, accent) }
}

private fun style(size: Int, line: Int, weight: FontWeight) = TextStyle(
    fontFamily = Readex, fontSize = size.sp, lineHeight = line.sp, fontWeight = weight, platformStyle = PlatformTextStyle(includeFontPadding = false),
)

object Type {
    val number = style(60, 66, FontWeight.SemiBold)
    val screen = style(26, 32, FontWeight.SemiBold)
    val title = style(24, 31, FontWeight.SemiBold)
    val book = style(20, 25, FontWeight.SemiBold)
    val button = style(16, 22, FontWeight.SemiBold)
    val strong = style(15, 21, FontWeight.Medium)
    val body = style(15, 21, FontWeight.Normal)
    val small = style(13, 18, FontWeight.Normal)
    val label = style(13, 18, FontWeight.Medium)
}

@Composable
fun RawiTheme(content: @Composable () -> Unit) {
    MaterialTheme(colorScheme = darkColorScheme(primary = Coral, background = Night, surface = Night)) {
        CompositionLocalProvider(LocalTextStyle provides Type.body, LocalContentColor provides Color.White, content = content)
    }
}

object Icons {
    private fun icon(vararg strokes: String, fills: List<String> = emptyList(), width: Float = 1.9f, mirror: Boolean = false) =
        ImageVector.Builder(defaultWidth = 24.dp, defaultHeight = 24.dp, viewportWidth = 24f, viewportHeight = 24f, autoMirror = mirror).apply {
            for (s in strokes) addPath(addPathNodes(s), stroke = SolidColor(Color.White), strokeLineWidth = width, strokeLineCap = StrokeCap.Round, strokeLineJoin = StrokeJoin.Round)
            for (f in fills) addPath(addPathNodes(f), fill = SolidColor(Color.White))
        }.build()

    private fun circle(x: Float, y: Float, r: Float) = "M${x - r},$y a$r,$r 0 1,0 ${2 * r},0 a$r,$r 0 1,0 ${-2 * r},0 Z"

    val Search = icon(circle(11f, 11f, 6.5f), "M16,16 L20,20")
    val Settings = icon("M4,8 H13 M19,8 H20 M4,16 H5 M11,16 H20", circle(16f, 8f, 2.6f), circle(8f, 16f, 2.6f))
    val Down = icon("M6,9.5 L12,15.5 L18,9.5")
    val More = icon(fills = listOf(circle(5.5f, 12f, 1.7f), circle(12f, 12f, 1.7f), circle(18.5f, 12f, 1.7f)))
    val Moon = icon("M19.5,14.5 A8,8 0 0 1 9.5,4.5 a8,8 0 1 0 10,10 Z")
    val Mark = icon("M7,4 h10 v16 l-5,-4 l-5,4 Z")
    val Chapters = icon("M9,6 H20 M9,12 H20 M9,18 H20", fills = listOf(circle(4.6f, 6f, 1.2f), circle(4.6f, 12f, 1.2f), circle(4.6f, 18f, 1.2f)), mirror = true)
    val Check = icon("M5,12.5 L9.5,17 L19,7.5", width = 2.6f)
    val Views = icon("M5.5,4.500 h4 a1,1 0 0 1 1,1 v4 a1,1 0 0 1 -1,1 h-4 a1,1 0 0 1 -1,-1 v-4 a1,1 0 0 1 1,-1 Z", "M14.500,4.500 h4 a1,1 0 0 1 1,1 v4 a1,1 0 0 1 -1,1 h-4 a1,1 0 0 1 -1,-1 v-4 a1,1 0 0 1 1,-1 Z", "M5.500,13.500 h4 a1,1 0 0 1 1,1 v4 a1,1 0 0 1 -1,1 h-4 a1,1 0 0 1 -1,-1 v-4 a1,1 0 0 1 1,-1 Z", "M14.500,13.500 h4 a1,1 0 0 1 1,1 v4 a1,1 0 0 1 -1,1 h-4 a1,1 0 0 1 -1,-1 v-4 a1,1 0 0 1 1,-1 Z")
    val Picture = icon("M6,4.500 h12 a1.500,1.500 0 0 1 1.500,1.500 v12 a1.500,1.500 0 0 1 -1.500,1.500 h-12 a1.500,1.500 0 0 1 -1.500,-1.500 v-12 a1.500,1.500 0 0 1 1.500,-1.500 Z", "M5,16.500 L9.500,12 L16.500,19", circle(15f, 9f, 1.4f))
    val Close = icon("M6.5,6.5 L17.5,17.5 M17.5,6.5 L6.5,17.5")
    val Plus = icon("M12,5 V19 M5,12 H19")
    val Minus = icon("M5,12 H19")
    val Edit = icon("M5,19 l1,-4 L16,5 l3,3 L9,18 Z")
    val Folder = icon("M3.5,7 a1.5,1.5 0 0 1 1.5,-1.500 h4 l2,2.500 h8 a1.500,1.500 0 0 1 1.500,1.500 v8 a1.500,1.500 0 0 1 -1.500,1.500 h-14 a1.500,1.500 0 0 1 -1.500,-1.500 Z")
    val Refresh = icon("M18.8,8.3 A8,8 0 1 0 20,12.8", "M19.4,4.2 v4.4 h-4.4")
    val Restart = icon("M5.2,8.3 A8,8 0 1 1 4,12.8", "M4.6,4.2 v4.4 h4.4")
    val SkipBack = icon("M5.2,8.3 A8,8 0 1 1 4,12.8", "M4.6,4.2 v4.4 h4.4", width = 1.5f)
    val SkipForward = icon("M18.8,8.3 A8,8 0 1 0 20,12.8", "M19.4,4.2 v4.4 h-4.4", width = 1.5f)
    val Play = icon(fills = listOf("M8.2,5.3 v13.4 a0.9,0.9 0 0 0 1.4,0.75 l10,-6.7 a0.9,0.9 0 0 0 0,-1.5 l-10,-6.7 a0.9,0.9 0 0 0 -1.4,0.75 Z"))
    val Pause = icon(fills = listOf("M7.9,5 h1.2 a1.4,1.4 0 0 1 1.4,1.4 v11.2 a1.4,1.4 0 0 1 -1.4,1.4 h-1.2 a1.4,1.4 0 0 1 -1.4,-1.4 v-11.2 a1.4,1.4 0 0 1 1.4,-1.4 Z", "M14.9,5 h1.2 a1.4,1.4 0 0 1 1.4,1.4 v11.2 a1.4,1.4 0 0 1 -1.4,1.4 h-1.2 a1.4,1.4 0 0 1 -1.4,-1.4 v-11.2 a1.4,1.4 0 0 1 1.4,-1.4 Z"))
    val Previous = icon("M6.5,6.5 v11", "M18,6.5 v11 l-8.5,-5.5 Z", fills = listOf("M18,6.5 v11 l-8.5,-5.5 Z"))
    val Next = icon("M17.5,6.5 v11", "M6,6.5 v11 l8.5,-5.5 Z", fills = listOf("M6,6.5 v11 l8.5,-5.5 Z"))
}
