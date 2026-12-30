package com.family.rawi.ui

import android.net.Uri
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.SizeTransform
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.spring
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.Orientation
import androidx.compose.foundation.gestures.draggable
import androidx.compose.foundation.gestures.rememberDraggableState
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.family.rawi.R
import com.family.rawi.RawiApp
import com.family.rawi.data.Book
import com.family.rawi.data.Bookmark
import com.family.rawi.data.Progress
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

@Composable
fun RawiUi(app: RawiApp, openPlayer: Int) {
    val library = app.library
    val engine = app.engine
    val scope = rememberCoroutineScope()
    val books by library.books.collectAsStateWithLifecycle()
    val marks by library.bookmarks.collectAsStateWithLifecycle()
    val scan by library.scan.collectAsStateWithLifecycle()
    val now by engine.now.collectAsStateWithLifecycle()
    val settings by app.settings.flow.collectAsStateWithLifecycle()

    var player by rememberSaveable { mutableStateOf(false) }
    var sheet by rememberSaveable { mutableStateOf<Sheet?>(null) }
    var menuFor by rememberSaveable { mutableStateOf<String?>(null) }
    var editing by remember { mutableStateOf<Bookmark?>(null) }
    var notice by remember { mutableStateOf<Notice?>(null) }
    /** What to search the web for, while its page is open. */
    var web by rememberSaveable { mutableStateOf<String?>(null) }

    // Nothing is drawn until the last book is known, so the page doesn't jump when it appears.
    var ready by remember { mutableStateOf(now.bookId != null) }
    LaunchedEffect(Unit) { library.load() }
    LaunchedEffect(books != null) { if (books != null) { engine.restore(); ready = true } }
    LaunchedEffect(openPlayer) { if (openPlayer > 0) player = true }

    val pickFolder = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocumentTree()) { uri: Uri? -> if (uri != null) { sheet = null; library.addRoot(uri) } }
    val list = books?.takeIf { ready } ?: return Box(Modifier.fillMaxSize().background(Night))
    val current = remember(list, now.bookId) { list.firstOrNull { it.id == now.bookId } }
    val sound = engine.soundOf(current)

    LaunchedEffect(current?.id == null) { if (current == null) { player = false; if (now.bookId == null) engine.restore() } }

    val failed = stringResource(R.string.cant_play)
    LaunchedEffect(now.failed) { if (now.failed) { notice = Notice(failed); engine.clearFailure() } }
    LaunchedEffect(notice) { if (notice != null) { delay(5000); notice = null } }

    val changed = stringResource(R.string.cover_changed)
    val undo = stringResource(R.string.undo)

    /** [b] is the book as it was before. */
    fun coverChanged(b: Book) {
        sheet = null
        web = null
        notice = Notice(changed, undo) { library.update(b.id) { it.copy(cover = b.progress.cover) } }
    }
    suspend fun useCover(b: Book, bytes: ByteArray) = library.setCover(b.id, bytes).also { if (it) coverChanged(b) }

    BoxWithConstraints(Modifier.fillMaxSize().background(Night)) {
        LibraryScreen(
            list, current, now, { engine.soundOf(it).speed }, scan, settings.roots.isNotEmpty(),
            LibraryActions(
                play = { b -> if (b.id != now.bookId || !now.playing) engine.open(b.id, true); player = true },
                openPlayer = { player = true }, toggle = engine::toggle,
                menu = { menuFor = it.id; sheet = Sheet.Menu }, views = { sheet = Sheet.View }, settings = { sheet = Sheet.Settings }, addFolder = { pickFolder.launch(null) },
            ),
            settings.view,
        )

        // The player slides over the library and can be thrown back down.
        val height = constraints.maxHeight.toFloat()
        val away = remember { Animatable(if (player) 0f else 1f) }
        val visible by remember { derivedStateOf { away.value < 1f } }
        LaunchedEffect(player) { away.animateTo(if (player) 0f else 1f, spring(dampingRatio = .92f, stiffness = 420f)) }
        BackHandler(player) { player = false }
        if (current != null && (visible || player)) {
            val saved = stringResource(R.string.bookmark_saved)
            val note = stringResource(R.string.add_note)
            PlayerScreen(
                current, now, sound.speed, settings,
                PlayerActions(
                    { player = false }, engine::toggle, engine::skipBack, engine::skipForward, engine::previousChapter, engine::nextChapter, engine::jump, engine::undoJump,
                    bookmark = {
                        scope.launch {
                            val id = library.addBookmark(current.id, now.positionMs)
                            notice = Notice(saved, note) { editing = library.bookmarks.value.firstOrNull { it.id == id } }
                        }
                    },
                    open = { if (it == Sheet.Menu) menuFor = current.id; sheet = it },
                ),
                Modifier.graphicsLayer { translationY = away.value * size.height }
                    .draggable(
                        rememberDraggableState { d -> scope.launch { away.snapTo((away.value + d / height).coerceIn(0f, 1f)) } }, Orientation.Vertical,
                        onDragStopped = { v ->
                            if (away.value > .25f || v > 1400f) player = false
                            else away.animateTo(0f, spring(dampingRatio = .92f, stiffness = 420f))
                        },
                    ),
            )
        }

        val forWeb = web?.let { list.firstOrNull { b -> b.id == menuFor } }
        if (forWeb != null) CoverWeb(
            "https://www.google.com/search?udm=2&q=" + Uri.encode(web), toneOf(forWeb.cover), app.coverSearch::picture, { useCover(forWeb, it) }, { web = null; sheet = Sheet.Cover },
        )

        AnimatedContent(
            notice, Modifier.align(Alignment.BottomCenter).navigationBarsPadding().padding(12.dp), label = "notice",
            transitionSpec = { (slideInVertically { it } + fadeIn()) togetherWith (slideOutVertically { it } + fadeOut()) using SizeTransform(clip = false) },
        ) { n -> if (n != null) NoticeBar(n, toneOf(current?.cover), { notice = null }) }
    }

    val close = { sheet = null }
    editing?.let { m ->
        BottomSheet(toneOf(list.firstOrNull { it.id == m.bookId }?.cover), { editing = null }) {
            BookmarkSheet(m, toneOf(current?.cover), { library.setNote(m.id, it); editing = null }) { library.deleteBookmark(m.id); editing = null }
        }
        return
    }
    val s = sheet ?: return
    if (s == Sheet.Settings) return BottomSheet(DefaultTone, close) {
        SettingsSheet(settings, DefaultTone, app.settings::update, { pickFolder.launch(null) }, library::removeRoot) { sheet = null; library.rescan() }
    }
    if (s == Sheet.View) return BottomSheet(DefaultTone, close) { ViewSheet(settings.view, DefaultTone) { v -> app.settings.update { it.copy(view = v) }; sheet = null } }
    val b = (if (s == Sheet.Menu || s == Sheet.Edit || s == Sheet.Cover) list.firstOrNull { it.id == menuFor } else current) ?: return
    val tone = toneOf(b.cover)
    val finished = stringResource(R.string.marked_finished)
    val unfinished = stringResource(R.string.marked_unfinished)
    val over = stringResource(R.string.started_over)

    /** Changes a book's progress and offers the way back. */
    fun changeWithUndo(text: String, position: Long?, change: (Progress) -> Progress) {
        val before = b.progress.let { if (b.id == now.bookId) it.copy(positionMs = now.positionMs) else it }
        library.update(b.id, change)
        if (position != null && b.id == now.bookId) engine.seekTo(position)
        notice = Notice(text, undo) {
            if (position != null && b.id == now.bookId) engine.seekTo(before.positionMs)
            library.update(b.id) { it.copy(positionMs = before.positionMs, finished = before.finished, lastPlayedAt = before.lastPlayedAt) }
        }
        sheet = null
    }
    BottomSheet(tone, close) {
        when (s) {
            Sheet.Speed -> SpeedSheet(b, now, sound, settings.soundPerBook, tone, engine::setSound, engine::setSoundPerBook, close)
            Sheet.Sleep -> SleepSheet(b, now, sound.speed, settings, tone, app.settings::update, { engine.startSleep(it); sheet = null }) { engine.endSleep(); sheet = null }
            Sheet.Chapters -> ChaptersSheet(b, now, marks.filter { it.bookId == b.id }, tone, { engine.jump(it); sheet = null }) { editing = it }
            Sheet.Menu -> MenuSheet(b, tone, { sheet = Sheet.Cover }, { sheet = Sheet.Edit }, { on ->
                if (on) engine.takeIf { b.id == now.bookId }?.pause()
                changeWithUndo(if (on) finished else unfinished, null) { it.copy(finished = on) }
            }) { changeWithUndo(over, 0) { it.copy(positionMs = 0, finished = false) } }
            Sheet.Edit -> EditSheet(b, tone) { t, a -> library.edit(b.id, t, a); sheet = null }
            Sheet.Cover -> CoverSheet(b, tone, CoverActions(
                app.coverSearch::search, app.coverSearch::picture, use = { useCover(b, it) },
                original = { library.update(b.id) { it.copy(cover = null) }; coverChanged(b) },
                web = { web = it; sheet = null },
            ))
            Sheet.Settings, Sheet.View -> Unit
        }
    }
}
