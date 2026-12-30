package com.family.rawi

import com.family.rawi.data.Book
import com.family.rawi.data.ChapterParser
import com.family.rawi.data.Cover
import com.family.rawi.data.Entry
import com.family.rawi.data.Files
import com.family.rawi.data.Mark
import com.family.rawi.data.Names
import com.family.rawi.data.Progress
import com.family.rawi.data.ScannedBook
import com.family.rawi.data.Scanner
import com.family.rawi.data.Tags
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import java.io.RandomAccessFile

class ScanTest {
    private fun marks(name: String) = RandomAccessFile(File(javaClass.classLoader!!.getResource(name)!!.toURI()), "r").use { ChapterParser.parse(it.channel) }

    @Test fun `chapters are read from m4b and mp3 files`() {
        val want = listOf(Mark(0, "Opening"), Mark(2000, "الفصل الثاني"), Mark(5000, "The end"))
        assertEquals(want, marks("chapters.m4b"))
        assertEquals(want, marks("chapters23.mp3"))
        assertEquals(want, marks("chapters24.mp3"))
    }

    @Test fun `a damaged file has no chapters rather than a crash`() {
        val bytes = File(javaClass.classLoader!!.getResource("chapters.m4b")!!.toURI()).readBytes()
        for (cut in listOf(0, 5, 40, bytes.size / 2, bytes.size - 90)) {
            val f = File.createTempFile("cut", ".m4b").apply { writeBytes(bytes.copyOf(cut)); deleteOnExit() }
            RandomAccessFile(f, "r").use { ChapterParser.parse(it.channel) }
        }
        val noisy = bytes.clone().also { b -> val r = java.util.Random(4); repeat(400) { b[r.nextInt(b.size)] = r.nextInt().toByte() } }
        val f = File.createTempFile("noise", ".m4b").apply { writeBytes(noisy); deleteOnExit() }
        RandomAccessFile(f, "r").use { ChapterParser.parse(it.channel) }
    }

    @Test fun `names become titles`() {
        assertEquals(listOf("1.mp3", "2.mp3", "10.mp3"), listOf("10.mp3", "2.mp3", "1.mp3").sortedWith(Names.natural))
        assertEquals("The Beginning", Names.chapterFromFile("01 - The Beginning.mp3", "Some Book"))
        assertEquals("باب الأسد والثور", Names.chapterFromFile("3 - باب الأسد والثور.mp3", "كليلة ودمنة"))
        assertEquals("", Names.chapterFromFile("Dracula 07.mp3", "Dracula"))
        assertEquals("", Names.chapterFromFile("Chapter 12.mp3", "Dracula"))
        assertEquals("", Names.chapterFromFile("014.mp3", "Dracula"))
        assertEquals("1984 begins", Names.chapterFromFile("02_1984 begins.mp3", "x"))
        assertTrue(Names.isDiscFolder("CD 1") && Names.isDiscFolder("Disc02") && Names.isDiscFolder("3"))
        assertTrue(!Names.isDiscFolder("Dracula") && !Names.isDiscFolder("1984"))
    }

    @Test fun `mislabelled Arabic tags are repaired and French ones left alone`() {
        val broken = String("الفصل الأول".toByteArray(charset("windows-1256")), Charsets.ISO_8859_1)
        assertEquals("الفصل الأول", Names.repair(broken))
        assertEquals("L'Étranger à la fenêtre", Names.repair("L'Étranger à la fenêtre"))
        assertEquals("كتاب", Names.repair("كتاب"))
    }

    /** A folder made of "path" to tags. */
    private class Fake(val audio: Map<String, Tags>, val marks: Map<String, List<Mark>> = emptyMap()) : Files {
        var tagReads = 0
        override fun root(tree: String) = Entry("r", "Books", true)
        override fun children(tree: String, dir: String): List<Entry> {
            val base = if (dir == "r") "" else dir.removePrefix("r/") + "/"
            return audio.keys.filter { it.startsWith(base) }.map { it.removePrefix(base) }.groupBy { it.substringBefore('/') }
                .map { (n, rest) -> Entry("r/$base$n", n, rest.any { '/' in it }, 10, 1) }
        }
        override fun tags(uri: String) = audio[uri.removePrefix("r/")].also { tagReads++ }
        override fun marks(uri: String) = marks[uri.removePrefix("r/")].orEmpty()
        override fun picture(uri: String): ByteArray? = null
        override fun bytes(uri: String): ByteArray? = null
    }

    private val covers = object : Scanner.CoverMaker {
        override fun fromBytes(id: String, bytes: ByteArray): Cover? = null
        override fun design(id: String, title: String, author: String) = Cover("c", 0, 0, true)
    }

    private fun scan(f: Files, known: List<ScannedBook> = emptyList()) = buildList { Scanner(f, covers).scan("t", known, {}) { add(it) } }
    private fun tag(min: Int = 10, title: String? = null, album: String? = null, artist: String? = null) = Tags(title, album, artist, min * 60_000L)

    @Test fun `folders, discs and loose files become the right books`() {
        val found = scan(Fake(mapOf(
            "Dickens/Hard Times/2.mp3" to tag(), "Dickens/Hard Times/10.mp3" to tag(), "Dickens/Hard Times/1.mp3" to tag(),
            "Treasure Island/CD 1/a.mp3" to tag(), "Treasure Island/CD 2/a.mp3" to tag(),
            "Loose one.m4b" to tag(300, album = "Emma", artist = "Jane Austen"), "Loose two.m4b" to tag(300),
            "Mary Shelley - Frankenstein.mp3" to tag(500),
            "Series/One.m4b" to tag(400, album = "One"), "Series/Two.m4b" to tag(400, album = "Two"),
        )))
        val by = found.associateBy { it.title }
        assertEquals(setOf("Hard Times", "Treasure Island", "Emma", "Loose two", "Frankenstein", "One", "Two"), by.keys)
        assertEquals("Dickens", by["Hard Times"]!!.author)
        assertEquals(listOf("1.mp3", "2.mp3", "10.mp3"), by["Hard Times"]!!.tracks.map { it.name })
        assertEquals(2, by["Treasure Island"]!!.tracks.size)
        assertEquals("Jane Austen", by["Emma"]!!.author)
        assertEquals("Mary Shelley", by["Frankenstein"]!!.author)
        assertEquals(found.size, found.map { it.id }.toSet().size)
    }

    @Test fun `chapters run on across files and positions map back to them`() {
        val b = Book(scan(Fake(
            mapOf("B/1.mp3" to tag(10), "B/2.mp3" to tag(20)), mapOf("B/2.mp3" to listOf(Mark(0, "x"), Mark(300_000, "y"))),
        )).single(), Progress())
        assertEquals(listOf(0L to 600_000L, 600_000L to 900_000L, 900_000L to 1_800_000L), b.chapters.map { it.startMs to it.endMs })
        assertEquals(1 to 100L, b.locate(600_100))
        assertEquals(0 to 599_999L, b.locate(599_999))
        assertEquals(1 to 1_200_000L, b.locate(9_999_999))
        assertEquals(listOf(0, 1, 2, 2), listOf(0L, 600_000L, 900_000L, 1_800_000L).map(b::chapterAt))
    }

    @Test fun `unchanged folders aren't read again, and a new file keeps the same book`() {
        val one = Fake(mapOf("B/1.mp3" to tag(), "C/1.mp3" to tag()))
        val first = scan(one)
        one.tagReads = 0
        assertEquals(first, scan(one, first))
        assertEquals(0, one.tagReads)
        val more = scan(Fake(one.audio + ("B/2.mp3" to tag())), first).first { it.title == "B" }
        assertEquals(first.first { it.title == "B" }.id, more.id)
        assertEquals(2, more.tracks.size)
        assertNotEquals(first.first { it.title == "B" }.signature, more.signature)
    }
}
