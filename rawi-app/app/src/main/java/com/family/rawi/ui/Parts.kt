package com.family.rawi.ui

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.Text
import androidx.compose.material3.ripple
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.ProgressBarRangeInfo
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.progressBarRangeInfo
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.setProgress
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import coil3.compose.AsyncImage
import com.family.rawi.R
import com.family.rawi.data.Book
import com.family.rawi.data.Chapter
import com.family.rawi.data.Cover
import java.util.Locale

// ---- words for time

fun clock(ms: Long): String {
    val s = (ms / 1000).coerceAtLeast(0)
    return if (s >= 3600) String.format(Locale.US, "%d:%02d:%02d", s / 3600, s / 60 % 60, s % 60) else String.format(Locale.US, "%d:%02d", s / 60, s % 60)
}

@Composable
fun span(ms: Long): String {
    val m = ((ms + 30_000) / 60_000).coerceAtLeast(1)
    return if (m >= 60) stringResource(R.string.h_m, "${m / 60}", "${m % 60}") else stringResource(R.string.m_only, "$m")
}

/** Isolated as left-to-right so Arabic text keeps the × after the number. */
fun speedLabel(v: Float) = "\u2066" + String.format(Locale.US, "%.2f", v).trimEnd('0').trimEnd('.') + "×\u2069"

@Composable
fun chapterTitle(c: Chapter, index: Int) = c.title.ifEmpty { stringResource(R.string.chapter_n, "${index + 1}") }

@Composable
fun chapterOf(b: Book, index: Int) = stringResource(R.string.chapter_of, "${index + 1}", "${b.chapters.size}")

@Composable
fun minutesWord(n: Int) = LocalResources.current.getQuantityString(R.plurals.minutes_word, n)

// ---- pressing things

@Composable
fun Tap(onClick: () -> Unit, modifier: Modifier = Modifier, shape: Shape = CircleShape, color: Color = Color.Transparent, content: Color = LocalContentColor.current, label: String? = null, inner: @Composable BoxScope.() -> Unit) {
    val touch = remember { MutableInteractionSource() }
    val pressed by touch.collectIsPressedAsState()
    val scale by animateFloatAsState(if (pressed) .95f else 1f, label = "press")
    Box(
        modifier.graphicsLayer { scaleX = scale; scaleY = scale }.clip(shape).background(color)
            .clickable(touch, ripple(color = content), role = Role.Button, onClick = onClick)
            .semantics { if (label != null) contentDescription = label },
        contentAlignment = Alignment.Center,
    ) { CompositionLocalProvider(LocalContentColor provides content) { inner() } }
}

@Composable
fun IconTap(icon: ImageVector, label: String, onClick: () -> Unit, modifier: Modifier = Modifier, size: Dp = 48.dp, iconSize: Dp = 24.dp, color: Color = Color.Transparent, tint: Color = LocalContentColor.current) =
    Tap(onClick, modifier.size(size), color = color, content = tint, label = label) { Icon(icon, null, Modifier.size(iconSize)) }

@Composable
fun BigButton(text: String, onClick: () -> Unit, color: Color, content: Color, modifier: Modifier = Modifier, icon: ImageVector? = null) =
    Tap(onClick, modifier.fillMaxWidth().heightIn(min = 56.dp), color = color, content = content) {
        Row(Modifier.padding(horizontal = 20.dp, vertical = 10.dp), Arrangement.spacedBy(8.dp), Alignment.CenterVertically) {
            if (icon != null) Icon(icon, null)
            Text(text, style = Type.button)
        }
    }

@Composable
fun SwitchRow(title: String, detail: String, on: Boolean, tone: Tone, onChange: (Boolean) -> Unit) {
    Row(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(18.dp)).toggleable(on, role = Role.Switch, onValueChange = onChange).heightIn(min = 64.dp).padding(vertical = 8.dp),
        Arrangement.spacedBy(16.dp), Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f)) {
            Text(title, style = Type.strong)
            Text(detail, style = Type.small, color = tone.muted)
        }
        val track by animateColorAsState(if (on) tone.accent else tone.off, label = "track")
        val at by animateDpAsState(if (on) 20.dp else 0.dp, label = "knob")
        Box(Modifier.size(52.dp, 32.dp).background(track, CircleShape).padding(4.dp)) {
            Box(Modifier.offset(x = at).size(24.dp).background(if (on) tone.deep else tone.ink, CircleShape))
        }
    }
}

// ---- covers

/** A tall or wide cover is shown whole on its own colour, because a square crop would cut its title off. */
@Composable
fun CoverImage(cover: Cover, description: String?, modifier: Modifier = Modifier) {
    val square = cover.aspect in .88f..1.14f
    AsyncImage(java.io.File(cover.path), description, if (square) modifier else modifier.background(Color(cover.field)), contentScale = if (square) ContentScale.Crop else ContentScale.Fit)
}

// ---- progress

@Composable
fun Bar(fraction: Float, on: Color, off: Color, modifier: Modifier = Modifier) {
    val rtl = LocalLayoutDirection.current == LayoutDirection.Rtl
    Canvas(modifier.fillMaxWidth().height(4.dp)) {
        val r = CornerRadius(size.height / 2)
        drawRoundRect(off, cornerRadius = r)
        val w = (size.width * fraction.coerceIn(0f, 1f)).coerceAtLeast(size.height)
        drawRoundRect(on, Offset(if (rtl) size.width - w else 0f, 0f), Size(w, size.height), r)
    }
}

/** The whole book, one segment per chapter, each as wide as the chapter is long. */
@Composable
fun BookLine(chapters: List<Chapter>, positionMs: Long, totalMs: Long, on: Color, off: Color, modifier: Modifier = Modifier) {
    val rtl = LocalLayoutDirection.current == LayoutDirection.Rtl
    Canvas(modifier.fillMaxWidth().height(6.dp)) {
        if (totalMs <= 0) return@Canvas
        val gap = 3.dp.toPx()
        val room = size.width - gap * (chapters.size - 1)
        val split = chapters.size > 1 && room / chapters.size > 4.dp.toPx()
        val parts = if (split) chapters else listOf(Chapter("", 0, totalMs))
        val r = CornerRadius(size.height / 2)
        var x = 0f
        for (c in parts) {
            val w = (if (split) room else size.width) * c.durationMs / totalMs
            val left = if (rtl) size.width - x - w else x
            drawRoundRect(off, Offset(left, 0f), Size(w, size.height), r)
            val f = ((positionMs - c.startMs) / c.durationMs.toFloat()).coerceIn(0f, 1f)
            if (f > 0) clipRect(if (rtl) left + w * (1 - f) else left, 0f, if (rtl) left + w else left + w * f, size.height) {
                drawRoundRect(on, Offset(left, 0f), Size(w, size.height), r)
            }
            x += w + gap
        }
    }
}

/** Drag or tap to move within the chapter. Nothing jumps until the finger lifts. */
@Composable
fun Scrubber(positionMs: Long, durationMs: Long, tone: Tone, onSeek: (Long) -> Unit, modifier: Modifier = Modifier, under: @Composable (shown: Long) -> Unit) {
    var drag by remember { mutableStateOf<Float?>(null) }
    val seek by rememberUpdatedState(onSeek)
    val length by rememberUpdatedState(durationMs)
    val shown = drag?.let { (it * durationMs).toLong() } ?: positionMs
    val label = stringResource(R.string.position)
    val thumb by animateDpAsState(if (drag != null) 28.dp else 22.dp, label = "thumb")
    Column(modifier) {
        Canvas(
            Modifier.fillMaxWidth().height(40.dp)
                .semantics {
                    contentDescription = label
                    stateDescription = clock(shown)
                    progressBarRangeInfo = ProgressBarRangeInfo(shown.toFloat(), 0f..durationMs.coerceAtLeast(1).toFloat())
                    setProgress { seek(it.toLong()); true }
                }
                .pointerInput(Unit) { detectTapGestures { seek((it.x / size.width * length).toLong().coerceIn(0, length)) } }
                .pointerInput(Unit) {
                    detectHorizontalDragGestures(
                        onDragStart = { drag = (it.x / size.width).coerceIn(0f, 1f) },
                        onDragEnd = { drag?.let { f -> seek((f * length).toLong()) }; drag = null },
                        onDragCancel = { drag = null },
                    ) { change, _ -> change.consume(); drag = (change.position.x / size.width).coerceIn(0f, 1f) }
                },
        ) {
            val h = 8.dp.toPx()
            val top = (size.height - h) / 2
            val f = if (durationMs > 0) (shown / durationMs.toFloat()).coerceIn(0f, 1f) else 0f
            val r = thumb.toPx() / 2
            val x = r + (size.width - 2 * r) * f
            drawRoundRect(tone.raised, Offset(0f, top), Size(size.width, h), CornerRadius(h / 2))
            drawRoundRect(tone.accent, Offset(0f, top), Size(x, h), CornerRadius(h / 2))
            drawCircle(tone.accent, r, Offset(x, size.height / 2))
        }
        under(shown)
    }
}
