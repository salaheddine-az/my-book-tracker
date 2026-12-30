package com.family.rawi

import android.graphics.BitmapFactory
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.unit.dp
import coil3.ImageLoader
import coil3.imageDecoderEnabled
import coil3.SingletonImageLoader
import com.family.rawi.data.Book
import com.family.rawi.data.Chapter
import com.family.rawi.data.Cover
import com.family.rawi.data.CoverColors
import com.family.rawi.data.CoverSearch
import com.family.rawi.data.Covers
import com.family.rawi.data.FoundCover
import com.family.rawi.data.LibraryView
import com.family.rawi.data.Progress
import com.family.rawi.data.ScanState
import com.family.rawi.data.ScannedBook
import com.family.rawi.data.Settings
import com.family.rawi.data.Sound
import com.family.rawi.data.Track
import com.family.rawi.playback.Now
import com.family.rawi.playback.Sleep
import com.family.rawi.ui.ChaptersSheet
import com.family.rawi.ui.CoverSheetBody
import com.family.rawi.ui.LibraryActions
import com.family.rawi.ui.LibraryScreen
import com.family.rawi.ui.MenuSheet
import com.family.rawi.ui.Notice
import com.family.rawi.ui.NoticeBar
import com.family.rawi.ui.PlayerActions
import com.family.rawi.ui.PlayerScreen
import com.family.rawi.ui.RawiTheme
import com.family.rawi.ui.Results
import com.family.rawi.ui.SettingsSheet
import com.family.rawi.ui.SheetBody
import com.family.rawi.ui.SleepSheet
import com.family.rawi.ui.SpeedSheet
import com.family.rawi.ui.Tone
import com.family.rawi.ui.ViewSheet
import com.family.rawi.ui.toneOf
import com.github.takahirom.roborazzi.captureRoboImage
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import java.io.File
import kotlin.coroutines.EmptyCoroutineContext

/** Draws every screen with sample books. `gradle recordRoborazziDebug` writes them to app/build/shots. */
@RunWith(RobolectricTestRunner::class)
@Config(qualifiers = "w390dp-h844dp-xhdpi")
@kotlin.OptIn(coil3.annotation.DelicateCoilApi::class)
class ScreensTest {
    @get:Rule val rule = createComposeRule()

    @Before fun images() = SingletonImageLoader.setUnsafe { ImageLoader.Builder(it).interceptorCoroutineContext(EmptyCoroutineContext).fetcherCoroutineContext(EmptyCoroutineContext).decoderCoroutineContext(EmptyCoroutineContext).imageDecoderEnabled(false).build() }

    private fun cover(name: String): Cover {
        val f = File(javaClass.classLoader!!.getResource("covers/$name.jpg")!!.toURI())
        val (field, accent) = CoverColors.of(BitmapFactory.decodeFile(f.path))
        return Cover(f.path, field, accent, false)
    }

    private fun book(name: String?, title: String, author: String, chapters: List<Pair<String, Int>>, at: Double = 0.0, done: Boolean = false, played: Long = 0): Book {
        val c = name?.let(::cover) ?: Covers(RuntimeEnvironment.getApplication()).design(title.hashCode().toString(), title, author)
        val starts = chapters.runningFold(0L) { t, x -> t + x.second * 1000L }
        val total = starts.last()
        return Book(
            ScannedBook(title, "r", "u", "s", title, author, listOf(Track("u", "f", total)), chapters.mapIndexed { i, x -> Chapter(x.first, starts[i], starts[i + 1]) }, c),
            Progress((total * at).toLong(), played, done),
        )
    }

    private val hound by lazy {
        book("hound", "The Hound of the Baskervilles", "Arthur Conan Doyle", listOf(
            "Mr. Sherlock Holmes" to 910, "The Curse of the Baskervilles" to 1600, "The Problem" to 1385, "Sir Henry Baskerville" to 1788, "Three Broken Threads" to 1471,
            "Baskerville Hall" to 1166, "The Stapletons of Merripit House" to 1637, "First Report of Dr. Watson" to 887, "The Light upon the Moor" to 2064,
            "Extract from the Diary of Dr. Watson" to 1184, "The Man on the Tor" to 1448, "Death on the Moor" to 1377, "Fixing the Nets" to 1324, "The Hound of the Baskervilles" to 1353, "A Retrospection" to 1331,
        ), .5546, played = 9)
    }
    private val kalila by lazy { book("kalila", "كليلة ودمنة", "عبد الله بن المقفع", listOf("عرض الكتاب", "باب برزويه", "الفحص عن أمر دمنة", "باب الأسد والثور", "الحمامة المطوقة", "البوم والغربان", "القرد والغيلم", "الناسك وابن عرس").map { it to 2000 }, .42, played = 8) }
    private val now by lazy { Now(hound.id, hound.positionMs, true, Sleep(24 * 60_000L)) }
    private fun n(k: Int) = List(k) { "" to 1500 }
    private val books by lazy {
        listOf(
            hound, kalila, book("monte", "The Count of Monte Cristo", "Alexandre Dumas", n(117), .24, played = 7), book("boat", "Three Men in a Boat", "Jerome K. Jerome", n(19), .3, played = 6),
            book("nights", "ألف ليلة وليلة", "", n(30)), book("island", "Treasure Island", "Robert Louis Stevenson", n(34)), book("world", "Around the World in Eighty Days", "Jules Verne", n(37)),
            book(null, "Pride and Prejudice", "Jane Austen", n(61)), book(null, "موسم الهجرة إلى الشمال", "الطيب صالح", n(10)), book("time", "The Time Machine", "H. G. Wells", n(12), done = true),
        )
    }

    private fun shot(name: String, content: @Composable () -> Unit) {
        rule.setContent { RawiTheme(content) }
        rule.waitForIdle()
        rule.onRoot().captureRoboImage("build/shots/$name.png")
    }

    private fun sheet(name: String, b: Book, content: @Composable androidx.compose.foundation.layout.ColumnScope.(Tone) -> Unit) = shot(name) {
        val tone = toneOf(b.cover)
        Box(Modifier.fillMaxSize().background(tone.field), Alignment.BottomCenter) { Box(Modifier.clip(RoundedCornerShape(topStart = 34.dp, topEnd = 34.dp))) { SheetBody(tone) { content(tone) } } }
    }

    private fun library(name: String, current: Book?, view: LibraryView = LibraryView.Medium) = shot(name) { LibraryScreen(books, current, now.copy(playing = false), { 1.2f }, ScanState(), true, LibraryActions(), view) }
    private fun player(name: String, b: Book, n: Now) = shot(name) { PlayerScreen(b, n, 1.2f, Settings(), PlayerActions()) }

    @Test fun library() = library("library", hound)
    @Test @Config(qualifiers = "+ar-ldrtl") fun libraryArabic() = library("library-ar", kalila)
    @Test fun libraryLarge() = library("library-large", hound, LibraryView.Large)
    @Test fun librarySmall() = library("library-small", hound, LibraryView.Small)
    @Test fun libraryList() = library("library-list", hound, LibraryView.List)
    /** Covers from the internet are often tall. They are shown whole. */
    @Test fun libraryTallCovers() = shot("library-tall") {
        fun tall(b: Book): Book {
            val square = BitmapFactory.decodeFile(b.cover.path)
            val f = File.createTempFile("tall", ".jpg").apply { deleteOnExit(); outputStream().use { android.graphics.Bitmap.createScaledBitmap(square, 500, 780, true).compress(android.graphics.Bitmap.CompressFormat.JPEG, 90, it) } }
            return b.copy(scan = b.scan.copy(cover = b.cover.copy(path = f.path, aspect = 500 / 780f)))
        }
        LibraryScreen(books.map(::tall), tall(hound), now.copy(playing = false), { 1f }, ScanState(), true, LibraryActions())
    }
    @Test @Config(qualifiers = "+ar-ldrtl") fun libraryListArabic() = library("library-list-ar", kalila, LibraryView.List)
    @Test fun view() = sheet("view", hound) { ViewSheet(LibraryView.Medium, it) {} }
    @Test @Config(qualifiers = "+ar-ldrtl") fun viewArabic() = sheet("view-ar", kalila) { ViewSheet(LibraryView.List, it) {} }

    private fun covers(name: String, b: Book, results: Results) = sheet(name, b) {
        CoverSheetBody(b, it, CoverSearch.queryFor(b.title, b.author), results, null, false, {}, {}, {}, {}, {}, {})
    }
    @Test fun coverResults() = covers("covers", hound, Results.Covers(listOf("hound", "monte", "world", "time", "island", "frank", "boat", "nights").map { n -> cover(n).path.let { FoundCover("file://$it", it, n) } }))
    @Test @Config(qualifiers = "+ar-ldrtl") fun coverNone() = covers("covers-none-ar", kalila, Results.Covers(emptyList()))
    @Test fun coverOffline() = covers("covers-offline", hound, Results.Offline)
    @Test fun player() = player("player", hound, now)
    @Test fun playerPaused() = player("player-undo", hound, now.copy(playing = false, sleep = null, undoTo = 3_723_000))
    @Test @Config(qualifiers = "+ar-ldrtl") fun playerArabic() = player("player-ar", kalila, Now(kalila.id, kalila.positionMs, true, Sleep(24 * 60_000L)))
    @Test fun playerManyChapters() = books[2].let { player("player-monte", it, Now(it.id, it.positionMs)) }
    @Test fun playerNoCover() = books[7].let { player("player-designed", it, Now(it.id, 0)) }
    @Test @Config(qualifiers = "w320dp-h568dp-xhdpi", fontScale = 1.3f) fun playerSmallPhone() = player("player-small", hound, now)
    @Test @Config(qualifiers = "w844dp-h390dp-land-xhdpi") fun playerSideways() = player("player-land", hound, now)
    @Test fun speed() = sheet("speed", hound) { SpeedSheet(hound, now, Sound(1.2f, true), true, it, {}, {}, {}) }
    @Test fun sleep() = sheet("sleep", hound) { SleepSheet(hound, now.copy(sleep = null), 1.2f, Settings(), it, {}, {}, {}) }
    @Test @Config(qualifiers = "+ar-ldrtl") fun sleepArabic() = sheet("sleep-ar", kalila) { SleepSheet(kalila, now, 1.2f, Settings(sleepMinutes = 0), it, {}, {}, {}) }
    @Test fun chapters() = sheet("chapters", hound) { ChaptersSheet(hound, now, emptyList(), it, {}, {}) }
    @Test fun menu() = sheet("menu", hound) { MenuSheet(hound, it, {}, {}, {}, {}) }
    @Test fun settings() = sheet("settings", hound) { SettingsSheet(Settings(roots = listOf("content://x/tree/primary%3AAudiobooks%2FEnglish")), it, {}, {}, {}, {}) }
    @Test fun notice() = shot("notice") { Box(Modifier.fillMaxSize(), Alignment.BottomCenter) { PlayerScreen(hound, now, 1f, Settings(), PlayerActions()); NoticeBar(Notice("Bookmark saved", "Add note"), toneOf(hound.cover), {}) } }
    @Test fun welcome() = shot("welcome") { LibraryScreen(emptyList(), null, Now(), { 1f }, ScanState(), false, LibraryActions()) }
}
