package com.family.rawi.data

/** One audio file. [title] is the file's own title tag, if it has a useful one. */
data class Track(val uri: String, val name: String, val durationMs: Long, val title: String? = null)

/** A chapter on the book's own timeline, whichever file it lives in. An empty title shows as "Chapter N". */
data class Chapter(val title: String, val startMs: Long, val endMs: Long) {
    val durationMs get() = endMs - startMs
}

data class Sound(val speed: Float = 1f, val skipSilence: Boolean = false, val boost: Boolean = false)

data class Bookmark(val id: Long, val bookId: String, val positionMs: Long, val note: String, val fromSleep: Boolean, val createdAt: Long)

/** What a scan found. Everything here can be rebuilt from the files. */
data class ScannedBook(
    val id: String,
    val root: String,
    val unit: String,
    val signature: String,
    val title: String,
    val author: String,
    val tracks: List<Track>,
    val chapters: List<Chapter>,
    val cover: Cover,
)

data class Cover(val path: String, val field: Int, val accent: Int, val generated: Boolean, val aspect: Float = 1f)

/** What the listener did. Kept apart from the scan, so progress survives moved folders and rescans. */
data class Progress(
    val positionMs: Long = 0,
    val lastPlayedAt: Long = 0,
    val finished: Boolean = false,
    val sound: Sound? = null,
    val title: String? = null,
    val author: String? = null,
    val cover: Cover? = null,
    val addedAt: Long = 0,
)

enum class Shelf { New, Started, Finished }

data class Book(val scan: ScannedBook, val progress: Progress) {
    val id get() = scan.id
    val title get() = progress.title ?: scan.title
    val author get() = progress.author ?: scan.author
    val cover get() = progress.cover ?: scan.cover
    val tracks get() = scan.tracks
    val chapters get() = scan.chapters
    val durationMs = scan.tracks.sumOf { it.durationMs }
    val positionMs get() = progress.positionMs.coerceIn(0, durationMs)
    val shelf get() = when {
        progress.finished -> Shelf.Finished
        progress.positionMs > 0 -> Shelf.Started
        else -> Shelf.New
    }

    /** Where each file starts on the book's timeline. */
    val trackStarts: List<Long> = scan.tracks.runningFold(0L) { t, track -> t + track.durationMs }.dropLast(1)

    fun chapterAt(ms: Long): Int = indexAt(chapters.size) { chapters[it].startMs <= ms }

    fun locate(ms: Long): Pair<Int, Long> {
        val i = indexAt(tracks.size) { trackStarts[it] <= ms }
        return i to (ms - trackStarts[i]).coerceIn(0, tracks[i].durationMs)
    }

    private inline fun indexAt(size: Int, startsBefore: (Int) -> Boolean): Int {
        var lo = 0
        var hi = size - 1
        while (lo < hi) {
            val mid = (lo + hi + 1) / 2
            if (startsBefore(mid)) lo = mid else hi = mid - 1
        }
        return lo.coerceAtLeast(0)
    }
}
