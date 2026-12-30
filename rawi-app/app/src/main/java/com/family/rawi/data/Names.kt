package com.family.rawi.data

import java.nio.charset.Charset

/** Turns file names and tags into titles people would write. */
object Names {
    private val disc = Regex("""^(cd|disc|disk|part|vol|volume|side|جزء|الجزء|قرص|القرص)?[\s._-]*\d{1,3}$""", RegexOption.IGNORE_CASE)
    private val digits = Regex("""\d+""")

    fun isDiscFolder(name: String) = disc.matches(name.trim())

    /** "2.mp3" sorts before "10.mp3". */
    val natural = Comparator<String> { a, b ->
        val x = split(a)
        val y = split(b)
        for (i in 0 until minOf(x.size, y.size)) {
            val p = x[i]
            val q = y[i]
            val c = if (p[0].isDigit() && q[0].isDigit()) p.toBigInteger().compareTo(q.toBigInteger()) else p.compareTo(q, ignoreCase = true)
            if (c != 0) return@Comparator c
        }
        x.size - y.size
    }

    private fun split(s: String): List<String> {
        val out = ArrayList<String>()
        var at = 0
        for (m in digits.findAll(s)) {
            if (m.range.first > at) out += s.substring(at, m.range.first)
            out += m.value
            at = m.range.last + 1
        }
        if (at < s.length) out += s.substring(at)
        return out
    }

    fun withoutExtension(name: String) = name.substringBeforeLast('.', name)

    /** "01 - The Beginning.mp3" → "The Beginning". Empty when the name is only a number or repeats the book. */
    fun chapterFromFile(file: String, book: String): String {
        var s = withoutExtension(file).replace('_', ' ').trim()
        if (book.length > 3) s = s.replace(book, "", ignoreCase = true)
        s = s.replace(Regex("""^[\s\-–.,()\[\]]*\d{1,4}[\s\-–.,()\[\]]+(?=\S)"""), "")
        s = s.trim(' ', '-', '–', '.', ',', '(', ')', '[', ']')
        val bare = s.replace(Regex("""^(chapter|track|part|cd|disc|ch|الفصل|فصل|الجزء|جزء|مقطع)?[\s\d\-–._]*$""", RegexOption.IGNORE_CASE), "")
        return bare
    }

    /** Old Arabic MP3 tags are often Windows-1256 text labelled as Latin-1, which reads as "ÇáÝÕá". */
    fun repair(s: String): String {
        if (s.isEmpty() || s.any { it.code > 0xFF }) return s
        val letters = s.count { it.isLetter() }
        if (letters < 3 || s.count { it.code in 0xC0..0xFF } < letters * 0.6) return s
        return runCatching {
            val fixed = String(s.toByteArray(Charsets.ISO_8859_1), Charset.forName("windows-1256"))
            if (fixed.count { it in '\u0600'..'\u06FF' } >= letters * 0.6) fixed else s
        }.getOrDefault(s)
    }
}
