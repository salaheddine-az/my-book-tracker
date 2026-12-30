package com.family.rawi.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.family.rawi.R
import com.family.rawi.data.Book
import com.family.rawi.data.Settings
import com.family.rawi.playback.Now

enum class Sheet { Speed, Sleep, Chapters, Menu, Edit, Cover, View, Settings }

class PlayerActions(
    val close: () -> Unit = {},
    val toggle: () -> Unit = {},
    val back: () -> Unit = {},
    val forward: () -> Unit = {},
    val previous: () -> Unit = {},
    val next: () -> Unit = {},
    val seek: (Long) -> Unit = {},
    val undo: () -> Unit = {},
    val bookmark: () -> Unit = {},
    val open: (Sheet) -> Unit = {},
)

@Composable
fun PlayerScreen(b: Book, now: Now, speed: Float, settings: Settings, act: PlayerActions, modifier: Modifier = Modifier) {
    val tone = toneOf(b.cover)
    CompositionLocalProvider(LocalContentColor provides tone.ink) {
        BoxWithConstraints(modifier.fillMaxSize().background(tone.field).windowInsetsPadding(WindowInsets.safeDrawing)) {
            if (maxWidth > maxHeight && maxHeight < 560.dp) {
                Row(Modifier.fillMaxSize().padding(horizontal = 12.dp, vertical = 8.dp), Arrangement.spacedBy(24.dp), Alignment.CenterVertically) {
                    IconTap(Icons.Down, stringResource(R.string.back_to_library), act.close, Modifier.align(Alignment.Top), iconSize = 26.dp)
                    Artwork(b, Modifier.weight(.8f).fillMaxHeight().padding(vertical = 8.dp))
                    Column(Modifier.weight(1.2f).fillMaxHeight(), Arrangement.SpaceBetween) {
                        Titles(b, now, tone, 1)
                        Chapter(b, now, tone, act)
                        Transport(now, settings, tone, act, 64.dp)
                        Tools(tone, speed, act)
                    }
                    IconTap(Icons.More, stringResource(R.string.more), { act.open(Sheet.Menu) }, Modifier.align(Alignment.Top))
                }
            } else {
                Column(Modifier.align(Alignment.Center).widthIn(max = 520.dp).fillMaxHeight().padding(start = 24.dp, end = 24.dp, top = 4.dp, bottom = 18.dp)) {
                    Top(now, tone, act)
                    Artwork(b, Modifier.weight(1f).fillMaxWidth().padding(top = 14.dp, bottom = 20.dp))
                    Titles(b, now, tone, 2)
                    Spacer(Modifier.height(8.dp))
                    Chapter(b, now, tone, act)
                    Spacer(Modifier.height(10.dp))
                    Transport(now, settings, tone, act, 84.dp)
                    Spacer(Modifier.height(14.dp))
                    Tools(tone, speed, act)
                    Spacer(Modifier.height(16.dp))
                    BookLine(b.chapters, now.positionMs, b.durationMs, tone.accent, tone.raised)
                    Row(Modifier.fillMaxWidth().padding(top = 9.dp), Arrangement.SpaceBetween) {
                        Text(if (b.chapters.size > 1) chapterOf(b, b.chapterAt(now.positionMs)) else "", style = Type.small, color = tone.muted)
                        Text(stringResource(R.string.time_left, span(((b.durationMs - now.positionMs) / speed).toLong())), style = Type.small, color = tone.muted)
                    }
                }
            }
        }
    }
}

@Composable
private fun Top(now: Now, tone: Tone, act: PlayerActions) {
    Box(Modifier.fillMaxWidth()) {
        IconTap(Icons.Down, stringResource(R.string.back_to_library), act.close, Modifier.align(Alignment.CenterStart).offset(x = (-12).dp), iconSize = 26.dp)
        val sleep = now.sleep
        if (sleep != null) {
            val left = sleep.remainingMs?.let { if (it < 60_000) clock(it) else span(it) } ?: stringResource(R.string.end_of_chapter)
            Tap({ act.open(Sheet.Sleep) }, Modifier.align(Alignment.Center).height(44.dp), color = tone.raised, label = stringResource(R.string.sleep_timer) + ", " + left) {
                Row(Modifier.padding(horizontal = 16.dp), Arrangement.spacedBy(8.dp), Alignment.CenterVertically) {
                    Icon(Icons.Moon, null, Modifier.size(18.dp))
                    Text(left, style = Type.strong)
                }
            }
        }
        IconTap(Icons.More, stringResource(R.string.more), { act.open(Sheet.Menu) }, Modifier.align(Alignment.CenterEnd).offset(x = 12.dp))
    }
}

/** The cover at its own shape, as large as the space allows. */
@Composable
private fun Artwork(b: Book, modifier: Modifier) {
    BoxWithConstraints(modifier, Alignment.Center) {
        val ratio = b.cover.aspect.coerceIn(.4f, 2f)
        val w = minOf(maxWidth, maxHeight * ratio, 420.dp)
        val shape = RoundedCornerShape(26.dp)
        CoverImage(b.cover, b.title, Modifier.size(w, w / ratio).shadow(22.dp, shape).clip(shape).background(LocalContentColor.current.copy(alpha = .06f)))
    }
}

@Composable
private fun Titles(b: Book, now: Now, tone: Tone, lines: Int) {
    val c = b.chapterAt(now.positionMs)
    // A book with one long, unnamed chapter is just the book.
    val plain = b.chapters.size == 1 && b.chapters[0].title.isEmpty()
    Column(Modifier.fillMaxWidth(), Arrangement.spacedBy(2.dp)) {
        Text(if (plain) b.title else chapterTitle(b.chapters[c], c), style = Type.title, maxLines = lines, overflow = TextOverflow.Ellipsis)
        Text(if (plain) b.author else b.title, style = Type.body, color = tone.muted, maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
}

@Composable
private fun Chapter(b: Book, now: Now, tone: Tone, act: PlayerActions) = Ltr {
    val c = b.chapters[b.chapterAt(now.positionMs)]
    Scrubber((now.positionMs - c.startMs).coerceIn(0, c.durationMs), c.durationMs, tone, { act.seek(c.startMs + it) }) { shown ->
        Box(Modifier.fillMaxWidth().heightIn(min = 32.dp)) {
            Text(clock(shown), Modifier.align(Alignment.TopStart), style = Type.small, color = tone.muted)
            Text("-" + clock(c.durationMs - shown), Modifier.align(Alignment.TopEnd), style = Type.small, color = tone.muted)
            now.undoTo?.let { from ->
                Tap(act.undo, Modifier.align(Alignment.Center).height(32.dp), color = tone.raised) {
                    Row(Modifier.padding(horizontal = 14.dp), Arrangement.spacedBy(6.dp), Alignment.CenterVertically) {
                        Icon(Icons.Restart, null, Modifier.size(16.dp))
                        Text(stringResource(R.string.go_back_to, clock(from)), style = Type.label)
                    }
                }
            }
        }
    }
}

/** Playback controls run left to right in every language, like the buttons on any player. */
@Composable
private fun Ltr(content: @Composable () -> Unit) = CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr, content = content)

@Composable
private fun Transport(now: Now, s: Settings, tone: Tone, act: PlayerActions, big: Dp) = Ltr {
    BoxWithConstraints(Modifier.fillMaxWidth()) {
        // The five buttons need 316 dp at full size; on a narrow phone they all shrink together.
        val k = (maxWidth / 316.dp).coerceIn(.7f, 1f)
        val edge = 10.dp * k
        Row(Modifier.fillMaxWidth(), Arrangement.SpaceBetween, Alignment.CenterVertically) {
            IconTap(Icons.Previous, stringResource(R.string.prev_chapter), act.previous, Modifier.offset(x = -edge), 56.dp * k, 30.dp * k)
            Skip(Icons.SkipBack, s.skipBack, stringResource(R.string.back_s, "${s.skipBack}"), k, act.back)
            IconTap(if (now.playing) Icons.Pause else Icons.Play, stringResource(if (now.playing) R.string.pause else R.string.play), act.toggle, size = big * k, iconSize = big * k * .48f, color = tone.accent, tint = tone.deep)
            Skip(Icons.SkipForward, s.skipForward, stringResource(R.string.fwd_s, "${s.skipForward}"), k, act.forward)
            IconTap(Icons.Next, stringResource(R.string.next_chapter), act.next, Modifier.offset(x = edge), 56.dp * k, 30.dp * k)
        }
    }
}

/** A text size that follows the phone's font setting only up to [most] times, for words that must fit a fixed space. */
@Composable
private fun capped(size: Float, most: Float) = (size * minOf(LocalDensity.current.fontScale, most) / LocalDensity.current.fontScale).sp

@Composable
private fun Skip(icon: ImageVector, seconds: Int, label: String, k: Float, onClick: () -> Unit) = Tap(onClick, Modifier.size(60.dp * k), label = label) {
    Icon(icon, null, Modifier.size(48.dp * k))
    Text("$seconds", Modifier.offset(y = 1.dp), style = Type.label.copy(fontSize = capped(13f * k, 1f), fontWeight = FontWeight.SemiBold))
}

@Composable
private fun Tools(tone: Tone, speed: Float, act: PlayerActions) {
    Row(Modifier.fillMaxWidth()) {
        val each = Modifier.weight(1f)
        Tool(stringResource(R.string.speed), each, { act.open(Sheet.Speed) }) { Text(speedLabel(speed), style = Type.button.copy(fontSize = 18.sp)) }
        Tool(stringResource(R.string.sleep), each, { act.open(Sheet.Sleep) }) { Icon(Icons.Moon, null) }
        Tool(stringResource(R.string.bookmark), each, act.bookmark) { Icon(Icons.Mark, null) }
        Tool(stringResource(R.string.chapters), each, { act.open(Sheet.Chapters) }) { Icon(Icons.Chapters, null) }
    }
}

@Composable
private fun Tool(name: String, modifier: Modifier, onClick: () -> Unit, icon: @Composable () -> Unit) =
    Tap(onClick, modifier.heightIn(min = 64.dp), RoundedCornerShape(20.dp)) {
        Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(5.dp)) {
            Box(Modifier.height(26.dp), Alignment.Center) { icon() }
            Text(name, style = Type.label.copy(fontSize = capped(13f, 1.1f)), maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
    }

/** A short message with one thing to do about it. */
class Notice(val text: String, val action: String? = null, val run: () -> Unit = {})

@Composable
fun NoticeBar(n: Notice, tone: Tone, done: () -> Unit, modifier: Modifier = Modifier) {
    Row(
        modifier.widthIn(max = 520.dp).fillMaxWidth().shadow(18.dp, RoundedCornerShape(26.dp)).background(tone.ink, RoundedCornerShape(26.dp)).heightIn(min = 56.dp).padding(start = 20.dp, end = 6.dp),
        Arrangement.spacedBy(8.dp), Alignment.CenterVertically,
    ) {
        Text(n.text, Modifier.weight(1f).padding(vertical = 10.dp), color = tone.deep, style = Type.strong)
        if (n.action != null) Tap({ n.run(); done() }, Modifier.heightIn(min = 44.dp), CircleShape, tone.field, tone.ink) { Text(n.action, Modifier.padding(horizontal = 18.dp), style = Type.strong) }
    }
}
