package com.family.rawi.ui

import android.app.LocaleManager
import android.net.Uri
import android.os.Build
import android.os.LocaleList
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import com.family.rawi.R
import com.family.rawi.data.Book
import com.family.rawi.data.Bookmark
import com.family.rawi.data.LibraryView
import com.family.rawi.data.Settings
import com.family.rawi.data.Shelf
import com.family.rawi.data.Sound
import com.family.rawi.playback.Now
import kotlin.math.roundToInt

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun BottomSheet(tone: Tone, close: () -> Unit, content: @Composable ColumnScope.() -> Unit) {
    ModalBottomSheet(
        close, sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true), sheetMaxWidth = 560.dp,
        shape = RoundedCornerShape(topStart = 34.dp, topEnd = 34.dp), containerColor = tone.deep, contentColor = tone.ink, scrimColor = Color.Black.copy(alpha = .5f),
        dragHandle = { Box(Modifier.padding(top = 12.dp, bottom = 16.dp).size(40.dp, 5.dp).background(tone.off, CircleShape)) },
    ) { SheetBody(tone, content) }
}

@Composable
fun SheetBody(tone: Tone, content: @Composable ColumnScope.() -> Unit) = CompositionLocalProvider(LocalContentColor provides tone.ink) {
    Column(Modifier.fillMaxWidth().background(tone.deep).padding(horizontal = 24.dp).padding(bottom = 20.dp).imePadding(), content = content)
}

@Composable
private fun Head(text: String, detail: String? = null, tone: Tone) {
    Text(text, style = Type.title)
    if (detail != null) Text(detail, color = tone.muted)
    Spacer(Modifier.height(16.dp))
}


// ---- speed

@Composable
fun ColumnScope.SpeedSheet(b: Book, now: Now, sound: Sound, perBook: Boolean, tone: Tone, set: ((Sound) -> Sound) -> Unit, setPerBook: (Boolean) -> Unit, close: () -> Unit) {
    fun speed(to: Float) = set { it.copy(speed = ((to * 20).roundToInt() / 20f).coerceIn(.5f, 3f)) }
    Column(Modifier.weight(1f, false).verticalScroll(rememberScrollState())) {
        Head(stringResource(R.string.speed_sound), tone = tone)
        Row(Modifier.fillMaxWidth(), Arrangement.SpaceBetween, Alignment.CenterVertically) {
            IconTap(Icons.Minus, stringResource(R.string.slower), { speed(sound.speed - .05f) }, size = 64.dp, iconSize = 26.dp, color = tone.well)
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Text(speedLabel(sound.speed), style = Type.number)
                Text(stringResource(R.string.finishes_in, span(((b.durationMs - now.positionMs) / sound.speed).toLong())), color = tone.muted)
            }
            IconTap(Icons.Plus, stringResource(R.string.faster), { speed(sound.speed + .05f) }, size = 64.dp, iconSize = 26.dp, color = tone.well)
        }
        Row(Modifier.fillMaxWidth().padding(top = 20.dp, bottom = 12.dp), Arrangement.spacedBy(8.dp)) {
            for (v in listOf(1f, 1.2f, 1.5f, 1.8f, 2f)) {
                val on = kotlin.math.abs(sound.speed - v) < .01f
                Tap({ speed(v) }, Modifier.weight(1f).height(48.dp), color = if (on) tone.accent else tone.well, content = if (on) tone.deep else tone.ink) { Text(speedLabel(v), style = Type.strong, maxLines = 1) }
            }
        }
        SwitchRow(stringResource(R.string.skip_silence), stringResource(R.string.skip_silence_d), sound.skipSilence, tone) { on -> set { it.copy(skipSilence = on) } }
        SwitchRow(stringResource(R.string.boost), stringResource(R.string.boost_d), sound.boost, tone) { on -> set { it.copy(boost = on) } }
        SwitchRow(stringResource(R.string.own_sound), stringResource(R.string.own_sound_d), perBook, tone, setPerBook)
    }
    Spacer(Modifier.height(14.dp))
    BigButton(stringResource(R.string.done), close, tone.ink, tone.deep)
}

// ---- sleep

@Composable
fun ColumnScope.SleepSheet(b: Book, now: Now, speed: Float, s: Settings, tone: Tone, change: ((Settings) -> Settings) -> Unit, start: (Int) -> Unit, stop: () -> Unit) {
    var pick by remember { mutableStateOf(s.sleepMinutes) }
    val sleep = now.sleep
    Column(Modifier.weight(1f, false).verticalScroll(rememberScrollState())) {
        Head(
            stringResource(R.string.sleep_timer),
            sleep?.let { if (it.remainingMs != null) stringResource(R.string.stops_in, if (it.remainingMs < 60_000) clock(it.remainingMs) else span(it.remainingMs)) else stringResource(R.string.stops_chapter) }, tone,
        )
        for (row in listOf(listOf(5, 15, 30), listOf(45, 60, 90))) {
            Row(Modifier.fillMaxWidth().padding(bottom = 10.dp), Arrangement.spacedBy(10.dp)) {
                for (m in row) {
                    val on = pick == m
                    Tap({ pick = m }, Modifier.weight(1f).heightIn(min = 84.dp), RoundedCornerShape(24.dp), if (on) tone.accent else tone.well, if (on) tone.deep else tone.ink) {
                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            Text("$m", style = Type.screen)
                            Text(minutesWord(m), style = Type.small)
                        }
                    }
                }
            }
        }
        val on = pick == 0
        Tap({ pick = 0 }, Modifier.fillMaxWidth().heightIn(min = 60.dp), RoundedCornerShape(24.dp), if (on) tone.accent else tone.well, if (on) tone.deep else tone.ink) {
            Row(Modifier.fillMaxWidth().padding(horizontal = 20.dp), Arrangement.SpaceBetween, Alignment.CenterVertically) {
                Text(stringResource(R.string.end_of_chapter), style = Type.strong)
                Text(stringResource(R.string.in_time, span(((b.chapters[b.chapterAt(now.positionMs)].endMs - now.positionMs) / speed).toLong())))
            }
        }
        Spacer(Modifier.height(10.dp))
        SwitchRow(stringResource(R.string.shake), stringResource(R.string.shake_d), s.shake, tone) { v -> change { it.copy(shake = v) } }
        SwitchRow(stringResource(R.string.doze), stringResource(R.string.doze_d), s.markSleep, tone) { v -> change { it.copy(markSleep = v) } }
    }
    Spacer(Modifier.height(14.dp))
    BigButton(stringResource(R.string.start_timer), { start(pick) }, tone.ink, tone.deep)
    if (sleep != null) {
        Spacer(Modifier.height(8.dp))
        BigButton(stringResource(R.string.stop_timer), stop, tone.well, tone.ink)
    }
}

// ---- chapters and bookmarks

@Composable
fun ColumnScope.ChaptersSheet(b: Book, now: Now, marks: List<Bookmark>, tone: Tone, jump: (Long) -> Unit, edit: (Bookmark) -> Unit) {
    var tab by remember { mutableStateOf(0) }
    Row(Modifier.fillMaxWidth().background(tone.well, CircleShape).padding(4.dp)) {
        for ((i, name) in listOf(R.string.chapters, R.string.bookmarks).withIndex()) {
            val on = tab == i
            Tap({ tab = i }, Modifier.weight(1f).height(44.dp), color = if (on) tone.ink else Color.Transparent, content = if (on) tone.deep else tone.ink) { Text(stringResource(name), style = Type.strong) }
        }
    }
    Spacer(Modifier.height(10.dp))
    val current = b.chapterAt(now.positionMs)
    // Both tabs keep the sheet the same height, so switching doesn't make it jump.
    val list = Modifier.fillMaxWidth().height(LocalConfiguration.current.screenHeightDp.dp * .68f)
    if (tab == 0) LazyColumn(list, rememberLazyListState((current - 2).coerceAtLeast(0))) {
        itemsIndexed(b.chapters) { i, c ->
            val on = i == current
            Tap({ if (!on) jump(c.startMs) }, Modifier.fillMaxWidth().padding(vertical = if (on) 4.dp else 0.dp), RoundedCornerShape(20.dp), if (on) tone.accent else Color.Transparent, if (on) tone.deep else if (i < current) tone.dim else tone.ink) {
                Column(Modifier.fillMaxWidth().padding(horizontal = if (on) 16.dp else 4.dp).heightIn(min = if (on) 76.dp else 54.dp), Arrangement.Center) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        val title = if (c.title.isEmpty()) chapterTitle(c, i) else if (c.title.first().isDigit()) c.title else "${i + 1}. ${c.title}"
                        Text(title, Modifier.weight(1f).padding(vertical = 6.dp), maxLines = 2, overflow = TextOverflow.Ellipsis, style = if (on) Type.button.copy(fontSize = Type.body.fontSize) else Type.body)
                        if (i < current) Icon(Icons.Check, null, Modifier.size(16.dp))
                        Text(clock(if (on) now.positionMs - c.startMs else c.durationMs), style = Type.body)
                    }
                    if (on) Bar((now.positionMs - c.startMs) / c.durationMs.toFloat(), tone.deep, tone.deep.copy(alpha = .22f), Modifier.padding(top = 5.dp))
                }
            }
        }
    } else if (marks.isEmpty()) Box(list, Alignment.TopCenter) { Text(stringResource(R.string.no_bookmarks), Modifier.padding(top = 48.dp), tone.muted, textAlign = TextAlign.Center) }
    else LazyColumn(list) {
        items(marks, key = { it.id }) { m ->
            val c = b.chapterAt(m.positionMs)
            val chapter = chapterTitle(b.chapters[c], c)
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Tap({ jump(m.positionMs) }, Modifier.weight(1f), RoundedCornerShape(20.dp)) {
                    Row(Modifier.fillMaxWidth().heightIn(min = 72.dp).padding(horizontal = 4.dp), Arrangement.spacedBy(14.dp), Alignment.CenterVertically) {
                        Icon(if (m.fromSleep) Icons.Moon else Icons.Mark, null, Modifier.size(22.dp))
                        Column(Modifier.weight(1f)) {
                            Text(m.note.ifEmpty { if (m.fromSleep) stringResource(R.string.sleep_mark) else chapter }, style = Type.strong, maxLines = 3, overflow = TextOverflow.Ellipsis)
                            val at = clock(m.positionMs - b.chapters[c].startMs)
                            Text(if (m.note.isEmpty() && !m.fromSleep) at else "$chapter · $at", style = Type.small, color = tone.muted, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        }
                    }
                }
                IconTap(Icons.Edit, stringResource(R.string.edit_bookmark), { edit(m) }, iconSize = 20.dp, tint = tone.muted)
            }
        }
    }
}

@Composable
fun ColumnScope.BookmarkSheet(m: Bookmark, tone: Tone, save: (String) -> Unit, delete: () -> Unit) {
    var note by remember { mutableStateOf(m.note) }
    Head(stringResource(R.string.edit_bookmark), tone = tone)
    Field(note, { note = it }, stringResource(R.string.note), Modifier.fillMaxWidth(), tone.well, tone.dim, lines = 5)
    Spacer(Modifier.height(16.dp))
    BigButton(stringResource(R.string.save), { save(note) }, tone.ink, tone.deep)
    Spacer(Modifier.height(8.dp))
    BigButton(stringResource(R.string.delete), delete, tone.well, tone.ink)
}

// ---- one book

@Composable
private fun Line(icon: ImageVector, text: String, onClick: () -> Unit) = Tap(onClick, Modifier.fillMaxWidth(), RoundedCornerShape(20.dp)) {
    Row(Modifier.fillMaxWidth().heightIn(min = 58.dp).padding(horizontal = 4.dp), Arrangement.spacedBy(16.dp), Alignment.CenterVertically) {
        Icon(icon, null)
        Text(text, Modifier.weight(1f), style = Type.strong)
    }
}

@Composable
fun ColumnScope.MenuSheet(b: Book, tone: Tone, cover: () -> Unit, edit: () -> Unit, finish: (Boolean) -> Unit, restart: () -> Unit) {
    Row(Modifier.fillMaxWidth().padding(bottom = 10.dp), Arrangement.spacedBy(16.dp), Alignment.CenterVertically) {
        CoverImage(b.cover, null, Modifier.size(72.dp).clip(RoundedCornerShape(16.dp)))
        Column(Modifier.weight(1f)) {
            Text(b.title, style = Type.book, maxLines = 2, overflow = TextOverflow.Ellipsis)
            if (b.author.isNotEmpty()) Text(b.author, color = tone.muted, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text(span(b.durationMs), color = tone.muted)
        }
    }
    Line(Icons.Picture, stringResource(R.string.change_cover), cover)
    Line(Icons.Edit, stringResource(R.string.edit_details), edit)
    val done = b.shelf == Shelf.Finished
    Line(if (done) Icons.Close else Icons.Check, stringResource(if (done) R.string.mark_unfinished else R.string.mark_finished)) { finish(!done) }
    Line(Icons.Restart, stringResource(R.string.start_over), restart)
}

@Composable
fun ColumnScope.EditSheet(b: Book, tone: Tone, save: (String, String) -> Unit) {
    var title by remember { mutableStateOf(b.title) }
    var author by remember { mutableStateOf(b.author) }
    Head(stringResource(R.string.edit_details), tone = tone)
    Column(Modifier.weight(1f, false).verticalScroll(rememberScrollState())) {
        Text(stringResource(R.string.book_title), Modifier.padding(start = 18.dp, bottom = 6.dp), tone.muted, style = Type.small)
        Field(title, { title = it }, stringResource(R.string.book_title), Modifier.fillMaxWidth(), tone.well, tone.dim)
        Text(stringResource(R.string.author), Modifier.padding(start = 18.dp, top = 14.dp, bottom = 6.dp), tone.muted, style = Type.small)
        Field(author, { author = it }, stringResource(R.string.author), Modifier.fillMaxWidth(), tone.well, tone.dim)
    }
    Spacer(Modifier.height(20.dp))
    BigButton(stringResource(R.string.save), { save(title, author) }, tone.ink, tone.deep)
}

// ---- library view

@Composable
fun ColumnScope.ViewSheet(selected: LibraryView, tone: Tone, pick: (LibraryView) -> Unit) {
    Head(stringResource(R.string.view), tone = tone)
    Row(Modifier.fillMaxWidth(), Arrangement.spacedBy(8.dp)) {
        for ((v, name) in listOf(LibraryView.Large to R.string.view_large, LibraryView.Medium to R.string.view_medium, LibraryView.Small to R.string.view_small, LibraryView.List to R.string.view_list)) {
            val on = v == selected
            Tap({ pick(v) }, Modifier.weight(1f).semantics { this.selected = on }, RoundedCornerShape(20.dp), if (on) tone.accent else tone.well, if (on) tone.deep else tone.ink) {
                Column(Modifier.padding(vertical = 16.dp), Arrangement.spacedBy(12.dp), Alignment.CenterHorizontally) {
                    ViewPicture(v)
                    Text(stringResource(name), style = Type.label, maxLines = 1)
                }
            }
        }
    }
}

/** A tiny drawing of the library in that view. */
@Composable
private fun ViewPicture(v: LibraryView) {
    val ink = LocalContentColor.current
    val rtl = LocalLayoutDirection.current == LayoutDirection.Rtl
    Canvas(Modifier.size(44.dp)) {
        val r = CornerRadius(2.5.dp.toPx())
        val gap = 4.dp.toPx()
        if (v == LibraryView.List) {
            val s = (size.height - 2 * gap) / 3
            for (i in 0..2) {
                val y = i * (s + gap)
                drawRoundRect(ink, Offset(if (rtl) size.width - s else 0f, y), Size(s, s), r)
                drawRoundRect(ink, Offset(if (rtl) 0f else s + gap, y + s / 2 - 2.dp.toPx()), Size(size.width - s - gap, 4.dp.toPx()), r)
            }
        } else {
            val n = when (v) { LibraryView.Large -> 2; LibraryView.Medium -> 3; else -> 4 }
            val s = (size.width - (n - 1) * gap) / n
            for (x in 0 until n) for (y in 0 until n) drawRoundRect(ink, Offset(x * (s + gap), y * (s + gap)), Size(s, s), r)
        }
    }
}

// ---- settings

@Composable
private fun Choices(title: String, options: List<Int>, selected: Int, tone: Tone, pick: (Int) -> Unit) {
    Text(title, Modifier.padding(top = 16.dp, bottom = 8.dp), style = Type.strong)
    Row(Modifier.fillMaxWidth(), Arrangement.spacedBy(8.dp)) {
        for (n in options) {
            val on = n == selected
            Tap({ pick(n) }, Modifier.weight(1f).height(48.dp), color = if (on) tone.accent else tone.well, content = if (on) tone.deep else tone.ink) { Text(stringResource(R.string.seconds_short, "$n"), style = Type.strong, maxLines = 1) }
        }
    }
}

/** "primary:Audiobooks/English" → "Audiobooks/English". */
fun folderName(root: String) = Uri.decode(root.substringAfterLast("/tree/")).substringAfter(':').ifEmpty { "SD" }

@Composable
fun ColumnScope.SettingsSheet(s: Settings, tone: Tone, change: ((Settings) -> Settings) -> Unit, add: () -> Unit, remove: (String) -> Unit, rescan: () -> Unit) {
    Column(Modifier.weight(1f, false).verticalScroll(rememberScrollState())) {
        Head(stringResource(R.string.settings), tone = tone)
        Text(stringResource(R.string.folders), style = Type.strong)
        for (r in s.roots) Row(Modifier.fillMaxWidth().heightIn(min = 52.dp), Arrangement.spacedBy(12.dp), Alignment.CenterVertically) {
            Icon(Icons.Folder, null, tint = tone.muted)
            Text(folderName(r), Modifier.weight(1f), tone.muted, maxLines = 1, overflow = TextOverflow.Ellipsis)
            IconTap(Icons.Close, stringResource(R.string.remove_folder, folderName(r)), { remove(r) }, Modifier.width(48.dp), iconSize = 20.dp, tint = tone.muted)
        }
        Row(Modifier.fillMaxWidth().padding(top = 6.dp), Arrangement.spacedBy(8.dp)) {
            for ((name, run) in listOf(R.string.add_folder to add, R.string.rescan to rescan))
                Tap(run, Modifier.weight(1f).heightIn(min = 52.dp), color = tone.well) { Text(stringResource(name), Modifier.padding(horizontal = 14.dp, vertical = 8.dp), style = Type.label, textAlign = TextAlign.Center) }
        }
        Choices(stringResource(R.string.skip_back), listOf(5, 10, 15, 30), s.skipBack, tone) { v -> change { it.copy(skipBack = v) } }
        Choices(stringResource(R.string.skip_forward), listOf(10, 15, 30, 60), s.skipForward, tone) { v -> change { it.copy(skipForward = v) } }
        Spacer(Modifier.height(10.dp))
        SwitchRow(stringResource(R.string.auto_rewind), stringResource(R.string.auto_rewind_d), s.autoRewind, tone) { v -> change { it.copy(autoRewind = v) } }
        if (Build.VERSION.SDK_INT >= 33) {
            val context = LocalContext.current
            val now = LocalConfiguration.current.locales[0].language
            Text(stringResource(R.string.language), Modifier.padding(top = 10.dp, bottom = 8.dp), style = Type.strong)
            Row(Modifier.fillMaxWidth(), Arrangement.spacedBy(8.dp)) {
                for ((tag, name) in listOf("en" to "English", "ar" to "العربية")) {
                    val on = (now == "ar") == (tag == "ar")
                    Tap({ context.getSystemService(LocaleManager::class.java).applicationLocales = LocaleList.forLanguageTags(tag) }, Modifier.weight(1f).height(48.dp), color = if (on) tone.accent else tone.well, content = if (on) tone.deep else tone.ink) { Text(name, style = Type.strong) }
                }
            }
        }
    }
}
