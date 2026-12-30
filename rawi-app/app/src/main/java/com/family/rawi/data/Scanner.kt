package com.family.rawi.data

import android.content.Context
import android.media.MediaMetadataRetriever
import android.net.Uri
import android.provider.DocumentsContract
import java.io.FileInputStream
import java.security.MessageDigest

data class Entry(val uri: String, val name: String, val isDir: Boolean, val size: Long = 0, val modified: Long = 0)

data class Tags(val title: String?, val album: String?, val artist: String?, val durationMs: Long)

/** What a scan needs from the phone. Tests swap in their own. */
interface Files {
    fun root(tree: String): Entry?
    fun children(tree: String, dir: String): List<Entry>
    fun tags(uri: String): Tags?
    fun marks(uri: String): List<Mark>
    fun picture(uri: String): ByteArray?
    fun bytes(uri: String): ByteArray?
}

/**
 * Finds books in a folder. A folder of audio files is one book; "CD 1", "CD 2" folders belong to the book above them;
 * loose files at the top, and M4B files side by side, are separate books unless their tags say they belong together.
 */
class Scanner(private val files: Files, private val covers: CoverMaker) {
    interface CoverMaker {
        fun fromBytes(id: String, bytes: ByteArray): Cover?
        fun design(id: String, title: String, author: String): Cover
    }

    class Unit(val dir: Entry, val parent: String?, val isRoot: Boolean, val audio: List<Entry>, val images: List<Entry>) {
        val signature = hash(audio.joinToString { "${it.uri}|${it.size}|${it.modified}" } + images.joinToString { it.uri + it.size })
    }

    private class Read(val entry: Entry, val tags: Tags)

    /** Calls [found] for each book as soon as it is ready; [known] books whose files haven't changed are reused. */
    fun scan(tree: String, known: List<ScannedBook>, reading: (String) -> kotlin.Unit, found: (ScannedBook) -> kotlin.Unit) {
        val root = files.root(tree) ?: throw IllegalStateException("Folder can't be opened")
        val old = known.groupBy { it.unit }
        for (unit in units(tree, root)) {
            val same = old[unit.dir.uri].orEmpty()
            if (same.isNotEmpty() && same.all { it.signature == unit.signature }) { same.forEach(found); continue }
            reading(unit.dir.name)
            books(tree, unit).forEach(found)
        }
    }

    fun units(tree: String, root: Entry): List<Unit> {
        val out = ArrayList<Unit>()
        fun walk(dir: Entry, parent: String?, depth: Int) {
            val all = files.children(tree, dir.uri).filter { !it.name.startsWith(".") }.sortedWith(compareBy(Names.natural) { it.name })
            val subs = all.filter { it.isDir }
            val discs = if (depth > 0) subs.filter { Names.isDiscFolder(it.name) } else emptyList()
            val inDiscs = discs.map { files.children(tree, it.uri).filter { f -> !f.isDir && !f.name.startsWith(".") }.sortedWith(compareBy(Names.natural) { f -> f.name }) }
            val audio = all.filter(::isAudio) + inDiscs.flatten().filter(::isAudio)
            val images = (all + inDiscs.flatten()).filter { it.name.substringAfterLast('.').lowercase() in IMAGES }
            if (audio.isNotEmpty()) out += Unit(dir, parent, depth == 0, audio, images)
            if (depth < 8) for (s in subs) if (s !in discs) walk(s, if (depth == 0) null else dir.name, depth + 1)
        }
        walk(root, null, 0)
        return out
    }

    fun books(tree: String, unit: Unit): List<ScannedBook> {
        val read = unit.audio.mapNotNull { e -> files.tags(e.uri)?.takeIf { it.durationMs > 0 }?.let { Read(e, it) } }
        if (read.isEmpty()) return emptyList()
        return group(unit, read).map { build(tree, unit, it, !unit.isRoot && it.size == read.size) }
    }

    private fun group(unit: Unit, read: List<Read>): List<List<Read>> {
        val album = { r: Read -> r.tags.album?.trim()?.lowercase()?.ifEmpty { null } }
        val single = { r: Read -> album(r) ?: r.entry.uri }
        if (read.size == 1) return listOf(read)
        if (unit.isRoot) return read.groupBy(single).values.toList()
        val allM4b = read.all { it.entry.name.endsWith(".m4b", true) }
        val albums = read.map(album)
        val eachOwn = null !in albums && albums.toSet().size == read.size && read.all { it.tags.durationMs > 3_600_000 }
        return if (allM4b || eachOwn) read.groupBy(single).values.toList() else listOf(read)
    }

    private fun build(tree: String, unit: Unit, group: List<Read>, wholeFolder: Boolean): ScannedBook {
        val lone = group.singleOrNull()
        val id = hash(if (wholeFolder) unit.dir.uri else group.first().entry.uri)

        val album = group.mapNotNull { it.tags.album?.trim()?.ifEmpty { null } }.groupingBy { it }.eachCount().maxByOrNull { it.value }
            ?.takeIf { it.value * 2 > group.size }?.key
        var author = group.firstNotNullOfOrNull { it.tags.artist?.trim()?.ifEmpty { null } }
        var title = album ?: lone?.takeIf { !wholeFolder }?.let { it.tags.title?.trim()?.ifEmpty { null } ?: Names.withoutExtension(it.entry.name).replace('_', ' ') } ?: unit.dir.name
        if (author == null) {
            val split = title.split(" - ", " – ", limit = 2)
            if (split.size == 2) { author = split[0].trim(); title = split[1].trim() } else author = unit.parent
        }

        val titles = group.map { it.tags.title?.trim().orEmpty() }
        val useful = titles.toSet().size > group.size / 2
        val tracks = group.mapIndexed { i, r ->
            val t = titles[i].takeIf { useful && it.isNotEmpty() && !it.equals(title, true) && it.toIntOrNull() == null }
            Track(r.entry.uri, r.entry.name, r.tags.durationMs, t)
        }
        return ScannedBook(id, tree, unit.dir.uri, unit.signature, title, author.orEmpty(), tracks, chapters(tracks, title), cover(id, unit, group, wholeFolder, title, author.orEmpty()))
    }

    private fun chapters(tracks: List<Track>, book: String): List<Chapter> {
        val out = ArrayList<Chapter>()
        var at = 0L
        for (t in tracks) {
            val marks = files.marks(t.uri).filter { it.startMs < t.durationMs - 500 }
            if (marks.size > 1) {
                marks.forEachIndexed { i, m ->
                    val start = if (i == 0) 0 else m.startMs
                    out += Chapter(m.title, at + start, at + (marks.getOrNull(i + 1)?.startMs ?: t.durationMs))
                }
            } else {
                val name = t.title ?: if (tracks.size == 1) "" else Names.chapterFromFile(t.name, book)
                out += Chapter(name, at, at + t.durationMs)
            }
            at += t.durationMs
        }
        return out
    }

    private fun cover(id: String, unit: Unit, group: List<Read>, wholeFolder: Boolean, title: String, author: String): Cover {
        fun named(e: Entry) = Names.withoutExtension(e.name).lowercase()
        val base = Names.withoutExtension(group.first().entry.name).lowercase()
        val beside = unit.images.firstOrNull { named(it) == base }
            ?: if (wholeFolder) unit.images.firstOrNull { named(it) in setOf("cover", "folder", "front", "albumart") } ?: unit.images.maxByOrNull { it.size } else null
        return beside?.let { files.bytes(it.uri) }?.let { covers.fromBytes(id, it) }
            ?: files.picture(group.first().entry.uri)?.let { covers.fromBytes(id, it) }
            ?: covers.design(id, title, author)
    }

    companion object {
        private val AUDIO = setOf("mp3", "m4b", "m4a", "aac", "ogg", "oga", "opus", "flac", "wav", "mp4", "mka", "3gp", "amr", "awb")
        private val IMAGES = setOf("jpg", "jpeg", "png", "webp")
        fun isAudio(e: Entry) = !e.isDir && e.name.substringAfterLast('.', "").lowercase() in AUDIO
        fun hash(s: String) = MessageDigest.getInstance("SHA-1").digest(s.toByteArray()).take(10).joinToString("") { "%02x".format(it) }
    }
}

/** The phone's files, through the folder the person picked. */
class PhoneFiles(private val context: Context) : Files {
    private val resolver get() = context.contentResolver

    override fun root(tree: String): Entry? = runCatching {
        val t = Uri.parse(tree)
        val doc = DocumentsContract.buildDocumentUriUsingTree(t, DocumentsContract.getTreeDocumentId(t))
        resolver.query(doc, arrayOf(DocumentsContract.Document.COLUMN_DISPLAY_NAME), null, null, null)?.use { c ->
            if (c.moveToFirst()) Entry(doc.toString(), c.getString(0) ?: "", true) else null
        }
    }.getOrNull()

    override fun children(tree: String, dir: String): List<Entry> {
        val t = Uri.parse(tree)
        val kids = DocumentsContract.buildChildDocumentsUriUsingTree(t, DocumentsContract.getDocumentId(Uri.parse(dir)))
        val cols = arrayOf(
            DocumentsContract.Document.COLUMN_DOCUMENT_ID, DocumentsContract.Document.COLUMN_DISPLAY_NAME,
            DocumentsContract.Document.COLUMN_MIME_TYPE, DocumentsContract.Document.COLUMN_SIZE, DocumentsContract.Document.COLUMN_LAST_MODIFIED,
        )
        return resolver.query(kids, cols, null, null, null)?.use { c ->
            buildList {
                while (c.moveToNext()) add(
                    Entry(
                        DocumentsContract.buildDocumentUriUsingTree(t, c.getString(0)).toString(), c.getString(1) ?: continue,
                        c.getString(2) == DocumentsContract.Document.MIME_TYPE_DIR, c.getLong(3), c.getLong(4),
                    )
                )
            }
        }.orEmpty()
    }

    override fun tags(uri: String): Tags? = retrieve(uri) { m ->
        fun get(k: Int) = m.extractMetadata(k)?.let(Names::repair)?.trim()?.takeIf { it.isNotEmpty() && !it.equals("unknown", true) }
        Tags(
            get(MediaMetadataRetriever.METADATA_KEY_TITLE), get(MediaMetadataRetriever.METADATA_KEY_ALBUM),
            get(MediaMetadataRetriever.METADATA_KEY_ALBUMARTIST) ?: get(MediaMetadataRetriever.METADATA_KEY_ARTIST) ?: get(MediaMetadataRetriever.METADATA_KEY_AUTHOR),
            m.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)?.toLongOrNull() ?: 0,
        )
    }

    override fun picture(uri: String): ByteArray? = retrieve(uri) { it.embeddedPicture }

    private fun <T> retrieve(uri: String, read: (MediaMetadataRetriever) -> T): T? {
        val m = MediaMetadataRetriever()
        return try {
            m.setDataSource(context, Uri.parse(uri))
            read(m)
        } catch (_: Exception) {
            null
        } finally {
            m.release()
        }
    }

    override fun marks(uri: String): List<Mark> {
        val ext = Uri.decode(uri).substringAfterLast('.').lowercase()
        if (ext !in setOf("mp3", "m4b", "m4a", "mp4")) return emptyList()
        return runCatching {
            resolver.openFileDescriptor(Uri.parse(uri), "r")?.use { fd -> FileInputStream(fd.fileDescriptor).channel.use(ChapterParser::parse) }
        }.getOrNull().orEmpty()
    }

    override fun bytes(uri: String): ByteArray? = runCatching { resolver.openInputStream(Uri.parse(uri))?.use { it.readBytes() } }.getOrNull()
}
