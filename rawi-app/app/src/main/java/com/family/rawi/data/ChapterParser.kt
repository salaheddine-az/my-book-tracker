package com.family.rawi.data

import java.nio.ByteBuffer
import java.nio.channels.FileChannel

/** A chapter mark inside one file. */
data class Mark(val startMs: Long, val title: String)

/**
 * Reads the chapter list stored inside a file: QuickTime chapter tracks and Nero lists in M4B/M4A,
 * and CHAP frames in MP3. Android's own metadata reader doesn't expose any of them.
 */
object ChapterParser {
    private const val MAX_CHAPTERS = 5000

    fun parse(ch: FileChannel): List<Mark> = runCatching {
        val r = Reader(ch)
        val marks = when {
            r.size > 12 && r.type(4) == "ftyp" -> mp4(r)
            r.size > 10 && r.latin(0, 3) == "ID3" -> id3(r)
            else -> emptyList()
        }
        marks.sortedBy { it.startMs }.distinctBy { it.startMs }
    }.getOrDefault(emptyList())

    private class Reader(val ch: FileChannel) {
        val size: Long = ch.size()
        fun bytes(at: Long, n: Int): ByteArray {
            require(n in 0..(1 shl 24) && at >= 0 && at + n <= size)
            val b = ByteBuffer.allocate(n)
            while (b.hasRemaining()) if (ch.read(b, at + b.position()) < 0) break
            return b.array()
        }
        fun u8(at: Long) = bytes(at, 1)[0].toInt() and 0xff
        fun u32(at: Long) = ByteBuffer.wrap(bytes(at, 4)).int.toLong() and 0xffffffffL
        fun u64(at: Long) = ByteBuffer.wrap(bytes(at, 8)).long
        fun latin(at: Long, n: Int) = String(bytes(at, n), Charsets.ISO_8859_1)
        fun type(at: Long) = latin(at, 4)
    }

    // ---- MP4

    private class Atom(val type: String, val start: Long, val end: Long)

    private fun atoms(r: Reader, from: Long, to: Long): List<Atom> {
        val out = ArrayList<Atom>()
        var p = from
        while (p + 8 <= to && out.size < 2000) {
            var len = r.u32(p)
            val type = r.type(p + 4)
            var head = 8
            if (len == 1L) { len = r.u64(p + 8); head = 16 } else if (len == 0L) len = to - p
            if (len < head || p + len > to) break
            out += Atom(type, p + head, p + len)
            p += len
        }
        return out
    }

    private fun Atom.child(r: Reader, vararg path: String): Atom? =
        path.fold(this as Atom?) { a, t -> a?.let { atoms(r, it.start, it.end).firstOrNull { c -> c.type == t } } }

    private fun mp4(r: Reader): List<Mark> {
        val moov = atoms(r, 0, r.size).firstOrNull { it.type == "moov" } ?: return emptyList()
        val traks = atoms(r, moov.start, moov.end).filter { it.type == "trak" }
        val ids = traks.firstNotNullOfOrNull { t ->
            t.child(r, "tref", "chap")?.let { c -> (c.start until c.end - 3 step 4).map { r.u32(it) } }
        }.orEmpty()
        val fromTracks = traks.filter { trackId(r, it) in ids }.map { textTrack(r, it) }.maxByOrNull { it.size }
        if (fromTracks != null && fromTracks.size > 1) return fromTracks
        return moov.child(r, "udta", "chpl")?.let { nero(r, it) }.orEmpty()
    }

    private fun trackId(r: Reader, trak: Atom): Long {
        val tkhd = trak.child(r, "tkhd") ?: return -1
        return r.u32(tkhd.start + if (r.u8(tkhd.start) == 1) 20 else 12)
    }

    private fun textTrack(r: Reader, trak: Atom): List<Mark> {
        val mdhd = trak.child(r, "mdia", "mdhd") ?: return emptyList()
        val hdlr = trak.child(r, "mdia", "hdlr") ?: return emptyList()
        if (r.type(hdlr.start + 8) !in setOf("text", "sbtl")) return emptyList()
        val scale = r.u32(mdhd.start + if (r.u8(mdhd.start) == 1) 20 else 12).coerceAtLeast(1)
        val stbl = trak.child(r, "mdia", "minf", "stbl") ?: return emptyList()
        val parts = atoms(r, stbl.start, stbl.end).associateBy { it.type }

        val stts = parts["stts"] ?: return emptyList()
        val times = ArrayList<Long>()
        var t = 0L
        for (i in 0 until r.u32(stts.start + 4).toInt().coerceAtMost(MAX_CHAPTERS)) {
            val at = stts.start + 8 + i * 8L
            repeat(r.u32(at).toInt().coerceAtMost(MAX_CHAPTERS - times.size)) { times += t * 1000 / scale; t += r.u32(at + 4) }
        }
        val stsz = parts["stsz"] ?: return emptyList()
        val fixed = r.u32(stsz.start + 4)
        val count = minOf(r.u32(stsz.start + 8).toInt(), times.size)
        val sizes = List(count) { if (fixed > 0) fixed else r.u32(stsz.start + 12 + it * 4L) }

        val chunkAtom = parts["stco"] ?: parts["co64"] ?: return emptyList()
        val wide = chunkAtom.type == "co64"
        val chunks = r.u32(chunkAtom.start + 4).toInt()
        val stsc = parts["stsc"] ?: return emptyList()
        val runs = List(r.u32(stsc.start + 4).toInt().coerceAtMost(MAX_CHAPTERS)) {
            r.u32(stsc.start + 8 + it * 12L) to r.u32(stsc.start + 12 + it * 12L)
        }
        val out = ArrayList<Mark>()
        var s = 0
        for (c in 0 until chunks) {
            if (s >= count) break
            var at = if (wide) r.u64(chunkAtom.start + 8 + c * 8L) else r.u32(chunkAtom.start + 8 + c * 4L)
            val per = runs.lastOrNull { it.first <= c + 1 }?.second ?: 1
            for (k in 0 until per) {
                if (s >= count) break
                out += Mark(times[s], sampleText(r, at, sizes[s]))
                at += sizes[s]
                s++
            }
        }
        return out
    }

    private fun sampleText(r: Reader, at: Long, size: Long): String {
        if (size < 2) return ""
        val n = minOf((r.u8(at) shl 8) or r.u8(at + 1), (size - 2).toInt())
        val b = r.bytes(at + 2, n)
        val utf16 = n >= 2 && ((b[0].toInt() and 0xff) == 0xFE && (b[1].toInt() and 0xff) == 0xFF || (b[0].toInt() and 0xff) == 0xFF && (b[1].toInt() and 0xff) == 0xFE)
        return String(b, if (utf16) Charsets.UTF_16 else Charsets.UTF_8).trim()
    }

    private fun nero(r: Reader, chpl: Atom): List<Mark> {
        var p = chpl.start + if (r.u8(chpl.start) == 0) 4 else 8
        val n = r.u8(p++)
        val out = ArrayList<Mark>()
        repeat(n) {
            if (p + 9 > chpl.end) return out
            val start = r.u64(p) / 10_000
            val len = r.u8(p + 8)
            out += Mark(start, String(r.bytes(p + 9, len), Charsets.UTF_8).trim())
            p += 9 + len
        }
        return out
    }

    // ---- MP3

    private fun synchsafe(b: ByteArray, i: Int) =
        (b[i].toLong() and 0x7f shl 21) or (b[i + 1].toLong() and 0x7f shl 14) or (b[i + 2].toLong() and 0x7f shl 7) or (b[i + 3].toLong() and 0x7f)

    private fun id3(r: Reader): List<Mark> {
        val head = r.bytes(0, 10)
        val version = head[3].toInt()
        if (version < 3) return emptyList()
        val end = minOf(10 + synchsafe(head, 6), r.size)
        var p = 10L
        if (head[5].toInt() and 0x40 != 0) p += if (version == 4) synchsafe(r.bytes(p, 4), 0) else 4 + r.u32(p)
        val out = ArrayList<Mark>()
        while (p + 10 <= end && out.size < MAX_CHAPTERS) {
            val h = r.bytes(p, 10)
            if (h[0].toInt() == 0) break
            val id = String(h, 0, 4, Charsets.ISO_8859_1)
            val size = if (version == 4) synchsafe(h, 4) else ByteBuffer.wrap(h, 4, 4).int.toLong() and 0xffffffffL
            if (size <= 0 || p + 10 + size > end) break
            if (id == "CHAP" && size < (1 shl 22)) chap(r.bytes(p + 10, size.toInt()), version)?.let { out += it }
            p += 10 + size
        }
        return out
    }

    private fun chap(b: ByteArray, version: Int): Mark? {
        val idEnd = b.indexOf(0)
        if (idEnd < 0 || idEnd + 17 > b.size) return null
        val start = ByteBuffer.wrap(b, idEnd + 1, 4).int.toLong() and 0xffffffffL
        var p = idEnd + 17
        while (p + 10 < b.size) {
            val size = (if (version == 4) synchsafe(b, p + 4) else ByteBuffer.wrap(b, p + 4, 4).int.toLong()).toInt()
            if (size <= 0 || p + 10 + size > b.size) break
            if (String(b, p, 4, Charsets.ISO_8859_1) == "TIT2") return Mark(start, id3Text(b, p + 10, size))
            p += 10 + size
        }
        return Mark(start, "")
    }

    private fun id3Text(b: ByteArray, at: Int, size: Int): String {
        val cs = when (b[at].toInt()) { 1 -> Charsets.UTF_16; 2 -> Charsets.UTF_16BE; 3 -> Charsets.UTF_8; else -> Charsets.ISO_8859_1 }
        return Names.repair(String(b, at + 1, size - 1, cs)).trim(' ', '\u0000')
    }
}
