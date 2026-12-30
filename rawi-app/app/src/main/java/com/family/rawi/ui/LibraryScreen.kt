package com.family.rawi.ui

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.displayCutout
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.layout.layout
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.family.rawi.R
import com.family.rawi.data.Book
import com.family.rawi.data.LibraryView
import com.family.rawi.data.Names
import com.family.rawi.data.ScanState
import com.family.rawi.data.Shelf
import com.family.rawi.playback.Now

class LibraryActions(
    val play: (Book) -> Unit = {},
    val openPlayer: () -> Unit = {},
    val toggle: () -> Unit = {},
    val menu: (Book) -> Unit = {},
    val views: () -> Unit = {},
    val settings: () -> Unit = {},
    val addFolder: () -> Unit = {},
)

private val GUTTER = 13.dp

/** The narrowest a book may be, which decides how many fit side by side. */
private val LibraryView.width get() = when (this) { LibraryView.Large -> 146.dp; LibraryView.Medium -> 100.dp; LibraryView.Small -> 76.dp; LibraryView.List -> 320.dp }

/** Lets a row reach the screen's edges from inside the grid's side padding. */
private fun Modifier.bleed(by: androidx.compose.ui.unit.Dp) = layout { m, c ->
    val extra = by.roundToPx() * 2
    val p = m.measure(c.copy(minWidth = c.maxWidth + extra, maxWidth = c.maxWidth + extra))
    layout(c.maxWidth, p.height) { p.place(-extra / 2, 0) }
}

/** Started books first, most recent at the front; then new ones by title; finished ones last. */
fun arrange(books: List<Book>): List<Book> = books.sortedWith(
    compareBy<Book> { when (it.shelf) { Shelf.Started -> 0; Shelf.New -> 1; Shelf.Finished -> 2 } }
        .thenByDescending { if (it.shelf == Shelf.New) 0 else it.progress.lastPlayedAt }
        .thenComparing({ it.title }, Names.natural)
)

@Composable
fun LibraryScreen(books: List<Book>, current: Book?, now: Now, speedOf: (Book) -> Float, scan: ScanState, hasFolder: Boolean, act: LibraryActions, view: LibraryView = LibraryView.Medium) {
    if (books.isEmpty()) return Welcome(scan, hasFolder, act)
    var shelf by rememberSaveable { mutableStateOf<Shelf?>(null) }
    var query by rememberSaveable { mutableStateOf<String?>(null) }
    val grid = rememberLazyGridState()
    val tone = toneOf(current?.cover)
    BackHandler(query != null) { query = null }

    val q = query?.trim().orEmpty()
    // The book at the top isn't repeated right below itself.
    val top = current?.id
    val shown = remember(books, shelf, query, top) {
        arrange(books.filter { b -> if (query != null) q.split(' ').all { b.title.contains(it, true) || b.author.contains(it, true) } else if (shelf == null) b.id != top else b.shelf == shelf })
    }
    val heroGone by remember { derivedStateOf { grid.firstVisibleItemIndex > 0 || query != null } }

    Box(Modifier.fillMaxSize().background(Night)) {
        val bottom = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()
        LazyVerticalGrid(
            GridCells.Adaptive(view.width), Modifier.fillMaxSize(), grid,
            PaddingValues(start = GUTTER, end = GUTTER, bottom = bottom + 96.dp),
        ) {
            item(span = { GridItemSpan(maxLineSpan) }, key = "head") {
                Column(Modifier.bleed(GUTTER)) {
                    if (query != null) SearchHead(query.orEmpty(), { query = it }) { query = null }
                    else Hero(current, now, current?.let(speedOf) ?: 1f, tone, act) { query = "" }
                }
            }
            if (query == null) item(span = { GridItemSpan(maxLineSpan) }, key = "shelves") { Box(Modifier.bleed(GUTTER)) { Shelves(shelf) { shelf = it } } }
            if (shown.isEmpty() && (query != null || shelf != null)) item(span = { GridItemSpan(maxLineSpan) }, key = "none") {
                Text(
                    if (query != null) stringResource(R.string.nothing_found, q) else stringResource(when (shelf) { Shelf.Started -> R.string.none_started; Shelf.New -> R.string.none_new; else -> R.string.none_finished }),
                    Modifier.padding(horizontal = 24.dp, vertical = 48.dp).fillMaxWidth(), NightMuted, textAlign = TextAlign.Center,
                )
            }
            items(shown, key = { it.id }) { b ->
                if (view == LibraryView.List) BookRow(b, speedOf(b), Modifier.animateItem(), { act.play(b) }) { act.menu(b) }
                else BookTile(b, speedOf(b), view, Modifier.animateItem().padding(horizontal = if (view == LibraryView.Small) 4.dp else 7.dp).padding(bottom = if (view == LibraryView.Small) 8.dp else 18.dp), { act.play(b) }) { act.menu(b) }
            }
        }
        AnimatedVisibility(heroGone && current != null, Modifier.align(Alignment.BottomCenter), slideInVertically { it } + fadeIn(), slideOutVertically { it } + fadeOut()) {
            if (current != null) MiniBar(current, now, tone, act)
        }
    }
}

@Composable
private fun Hero(b: Book?, now: Now, speed: Float, tone: Tone, act: LibraryActions, search: () -> Unit) {
    CompositionLocalProvider(LocalContentColor provides tone.ink) {
        Column(
            Modifier.fillMaxWidth().clip(RoundedCornerShape(bottomStart = 36.dp, bottomEnd = 36.dp)).background(tone.field).statusBarsPadding()
                .windowInsetsPadding(WindowInsets.displayCutout).padding(start = 20.dp, end = 20.dp, top = 8.dp, bottom = 24.dp),
            Arrangement.spacedBy(14.dp), Alignment.CenterHorizontally,
        ) {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Text(stringResource(R.string.library), Modifier.weight(1f), style = Type.screen)
                IconTap(Icons.Search, stringResource(R.string.search), search)
                IconTap(Icons.Views, stringResource(R.string.view), act.views)
                IconTap(Icons.Settings, stringResource(R.string.settings), act.settings)
            }
            if (b != null) {
                val done = b.progress.finished && !now.playing
                Row(Modifier.widthIn(max = 560.dp).fillMaxWidth(), Arrangement.spacedBy(18.dp), Alignment.CenterVertically) {
                    Tap(act.openPlayer, Modifier.size(158.dp * if (b.cover.aspect < .88f) b.cover.aspect.coerceAtLeast(.6f) else 1f, 158.dp).shadow(16.dp, RoundedCornerShape(20.dp)), RoundedCornerShape(20.dp), label = b.title) {
                        CoverImage(b.cover, null, Modifier.fillMaxSize())
                    }
                    Column(Modifier.weight(1f), Arrangement.spacedBy(6.dp)) {
                        Text(b.title, style = Type.book, maxLines = 4, overflow = TextOverflow.Ellipsis)
                        if (done) Text(stringResource(R.string.book_finished), style = Type.body, color = tone.muted)
                        else {
                            if (b.chapters.size > 1) Text(chapterOf(b, b.chapterAt(now.positionMs)), style = Type.body, color = tone.muted)
                            Text(stringResource(R.string.time_left, span(((b.durationMs - now.positionMs) / speed).toLong())), style = Type.body, color = tone.muted)
                        }
                    }
                }
                Spacer(Modifier.height(2.dp))
                BigButton(
                    stringResource(if (now.playing) R.string.pause else if (done) R.string.listen_again else R.string.continue_listening), act.toggle, tone.accent, tone.deep,
                    Modifier.widthIn(max = 560.dp), if (now.playing) Icons.Pause else Icons.Play,
                )
            }
        }
    }
}

@Composable
private fun SearchHead(query: String, onChange: (String) -> Unit, close: () -> Unit) {
    val focus = remember { FocusRequester() }
    LaunchedEffect(Unit) { focus.requestFocus() }
    Row(Modifier.fillMaxWidth().statusBarsPadding().padding(start = 20.dp, end = 8.dp, top = 8.dp, bottom = 20.dp), verticalAlignment = Alignment.CenterVertically) {
        Field(query, onChange, stringResource(R.string.search_hint), Modifier.weight(1f).focusRequester(focus), NightRaised, NightMuted, Icons.Search)
        IconTap(Icons.Close, stringResource(R.string.close), close)
    }
}

@Composable
fun Field(value: String, onChange: (String) -> Unit, hint: String, modifier: Modifier, color: Color, hintColor: Color, icon: androidx.compose.ui.graphics.vector.ImageVector? = null, lines: Int = 1, onSearch: (() -> Unit)? = null) {
    val ink = LocalContentColor.current
    BasicTextField(
        value, onChange, modifier, textStyle = Type.body.copy(color = ink), singleLine = lines == 1, maxLines = lines, cursorBrush = SolidColor(ink),
        keyboardOptions = if (onSearch != null) KeyboardOptions(imeAction = ImeAction.Search) else KeyboardOptions.Default, keyboardActions = KeyboardActions(onSearch = { onSearch?.invoke() }),
        decorationBox = { inner ->
            Row(Modifier.heightIn(min = 52.dp).background(color, RoundedCornerShape(26.dp)).padding(horizontal = 18.dp, vertical = 14.dp), Arrangement.spacedBy(10.dp), Alignment.CenterVertically) {
                if (icon != null) Icon(icon, null, Modifier.size(20.dp), hintColor)
                Box(Modifier.weight(1f)) { if (value.isEmpty()) Text(hint, color = hintColor, maxLines = 1, overflow = TextOverflow.Ellipsis); inner() }
            }
        },
    )
}

@Composable
private fun Shelves(selected: Shelf?, pick: (Shelf?) -> Unit) {
    Row(Modifier.horizontalScroll(rememberScrollState()).padding(start = 20.dp, end = 20.dp, top = 18.dp, bottom = 16.dp), Arrangement.spacedBy(8.dp)) {
        for ((s, name) in listOf(null to R.string.all, Shelf.Started to R.string.started, Shelf.New to R.string.new_books, Shelf.Finished to R.string.finished)) {
            val on = s == selected
            Box(
                Modifier.height(44.dp).clip(CircleShape).background(if (on) Color.White else NightRaised).selectable(on, role = Role.Tab) { pick(s) }.padding(horizontal = 17.dp),
                Alignment.Center,
            ) { Text(stringResource(name), style = Type.strong.copy(fontSize = Type.label.fontSize * 1.08f), color = if (on) Night else Color(0xFFD5D7DC)) }
        }
    }
}

/** Tap to listen, hold for more. */
@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun Modifier.book(onClick: () -> Unit, onHold: () -> Unit): Modifier {
    val haptic = LocalHapticFeedback.current
    return combinedClickable(onLongClickLabel = stringResource(R.string.more), onLongClick = { haptic.performHapticFeedback(HapticFeedbackType.LongPress); onHold() }, onClick = onClick)
}

@Composable
private fun timeOf(b: Book, speed: Float) = when (b.shelf) {
    Shelf.Finished -> stringResource(R.string.book_finished)
    Shelf.Started -> stringResource(R.string.time_left, span(((b.durationMs - b.positionMs) / speed).toLong()))
    Shelf.New -> span(b.durationMs)
}

@Composable
private fun Cover(b: Book, corner: androidx.compose.ui.unit.Dp, modifier: Modifier) = Box(modifier) {
    CoverImage(b.cover, null, Modifier.fillMaxWidth().aspectRatio(1f).clip(RoundedCornerShape(corner)).background(NightRaised))
    if (b.shelf == Shelf.Finished) Box(Modifier.align(Alignment.BottomEnd).padding(corner * .4f).size(22.dp).background(Color.White, CircleShape), Alignment.Center) { Icon(Icons.Check, null, Modifier.size(15.dp), Night) }
}

@Composable
private fun Place(b: Book, modifier: Modifier = Modifier) = Bar(b.positionMs / b.durationMs.toFloat(), Coral, Color(0xFF2C2E36), modifier)

@Composable
private fun BookTile(b: Book, speed: Float, view: LibraryView, modifier: Modifier, onClick: () -> Unit, onHold: () -> Unit) {
    val small = view == LibraryView.Small
    val large = view == LibraryView.Large
    val corner = if (large) 20.dp else if (small) 12.dp else 14.dp
    Column(modifier.clip(RoundedCornerShape(corner, corner, if (small) 0.dp else 4.dp, if (small) 0.dp else 4.dp)).book(onClick, onHold).semantics { if (small) contentDescription = b.title }, Arrangement.spacedBy(if (small) 5.dp else 8.dp)) {
        Cover(b, corner, Modifier)
        if (b.shelf == Shelf.Started) Place(b)
        // Small shows covers alone, so more of them fit.
        if (!small) Column {
            Text(b.title, style = if (large) Type.strong else Type.label, maxLines = if (large) 2 else 1, overflow = TextOverflow.Ellipsis)
            Text(timeOf(b, speed), style = Type.small, color = NightMuted, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
    }
}

@Composable
private fun BookRow(b: Book, speed: Float, modifier: Modifier, onClick: () -> Unit, onHold: () -> Unit) {
    Row(modifier.clip(RoundedCornerShape(20.dp)).book(onClick, onHold).padding(horizontal = 7.dp, vertical = 8.dp), Arrangement.spacedBy(14.dp), Alignment.CenterVertically) {
        Cover(b, 14.dp, Modifier.size(72.dp))
        Column(Modifier.weight(1f), Arrangement.spacedBy(2.dp)) {
            Text(b.title, style = Type.strong, maxLines = 2, overflow = TextOverflow.Ellipsis)
            // Each part keeps its own direction, so an Arabic author can sit beside an English time.
            Text(listOf(b.author, timeOf(b, speed)).filter { it.isNotEmpty() }.joinToString(" · ") { "\u2068$it\u2069" }, style = Type.small, color = NightMuted, maxLines = 1, overflow = TextOverflow.Ellipsis)
            if (b.shelf == Shelf.Started) Place(b, Modifier.padding(top = 5.dp))
        }
    }
}

@Composable
private fun MiniBar(b: Book, now: Now, tone: Tone, act: LibraryActions) {
    Box(Modifier.navigationBarsPadding().padding(12.dp).widthIn(max = 560.dp).fillMaxWidth().shadow(18.dp, RoundedCornerShape(26.dp))) {
        Tap(act.openPlayer, Modifier.fillMaxWidth(), RoundedCornerShape(26.dp), tone.field, tone.ink) {
            Row(Modifier.fillMaxWidth().padding(8.dp), Arrangement.spacedBy(12.dp), Alignment.CenterVertically) {
                CoverImage(b.cover, null, Modifier.size(56.dp).clip(RoundedCornerShape(18.dp)))
                Column(Modifier.weight(1f)) {
                    Text(b.title, style = Type.strong, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    val c = b.chapterAt(now.positionMs)
                    Text(chapterTitle(b.chapters[c], c), style = Type.small, color = tone.muted, maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
                IconTap(if (now.playing) Icons.Pause else Icons.Play, stringResource(if (now.playing) R.string.pause else R.string.play), act.toggle, size = 52.dp, iconSize = 26.dp, color = tone.accent, tint = tone.deep)
            }
        }
    }
}

@Composable
private fun Welcome(scan: ScanState, hasFolder: Boolean, act: LibraryActions) {
    val t = DefaultTone
    CompositionLocalProvider(LocalContentColor provides t.ink) {
        Column(Modifier.fillMaxSize().background(t.field).systemBarsPadding().verticalScroll(rememberScrollState()).padding(24.dp), Arrangement.SpaceBetween, Alignment.CenterHorizontally) {
            Column(Modifier.widthIn(max = 480.dp), Arrangement.spacedBy(14.dp)) {
                Image(painterResource(R.drawable.ic_fg), null, Modifier.size(260.dp).align(Alignment.CenterHorizontally))
                if (scan.running) {
                    Text(stringResource(R.string.scanning), style = Type.screen)
                    Text(scan.reading?.let { stringResource(R.string.scanning_n, it) }.orEmpty(), color = t.muted, maxLines = 2, overflow = TextOverflow.Ellipsis)
                } else {
                    Text(stringResource(if (hasFolder) R.string.no_books_title else R.string.welcome_title), style = Type.screen)
                    Text(stringResource(if (hasFolder) R.string.no_books_body else R.string.welcome_body), color = t.muted)
                    if (!hasFolder) Text(stringResource(R.string.welcome_tip), color = t.muted)
                }
            }
            Box(Modifier.widthIn(max = 480.dp).padding(top = 28.dp)) {
                if (scan.running) CircularProgressIndicator(color = t.accent, trackColor = t.raised)
                else BigButton(stringResource(if (hasFolder) R.string.choose_other else R.string.choose_folder), act.addFolder, t.accent, t.deep, icon = Icons.Folder)
            }
        }
    }
}
