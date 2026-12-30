package com.family.rawi.data

import android.content.Context
import android.content.Intent
import android.net.Uri
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withContext

/** [reading] is the folder being read right now; null while only looking. */
data class ScanState(val running: Boolean = false, val reading: String? = null)

/** The books, and everything that changes them. Kept in memory; written to [Store] behind the scenes. */
class Library(
    private val context: Context,
    private val scope: CoroutineScope,
    private val settings: SettingsStore,
    private val store: Store = Store(context),
    private val files: Files = PhoneFiles(context),
) {
    private val io = Dispatchers.IO.limitedParallelism(1)
    /** Reading folders can take minutes the first time; saving progress and bookmarks must not wait for it. */
    private val scanIo = Dispatchers.IO.limitedParallelism(1)
    private val covers = Covers(context)
    private val _books = MutableStateFlow<List<Book>?>(null)
    private val _bookmarks = MutableStateFlow<List<Bookmark>>(emptyList())
    private val _scan = MutableStateFlow(ScanState())

    /** Null until the saved library has loaded. */
    val books: StateFlow<List<Book>?> = _books
    val bookmarks: StateFlow<List<Bookmark>> = _bookmarks
    val scan: StateFlow<ScanState> = _scan
    private var scanning: Job? = null

    fun book(id: String?): Book? = _books.value?.firstOrNull { it.id == id }

    suspend fun load() = withContext(io) {
        if (_books.value != null) return@withContext
        val progress = store.progress()
        _bookmarks.value = store.bookmarks()
        _books.value = store.books().filter { it.root in settings.now.roots }.map { Book(it, progress[it.id] ?: Progress()) }
    }

    /** For a headset button pressed while the app isn't running. */
    fun loadNow() = runBlocking { load() }

    // ---- folders

    fun addRoot(uri: Uri) {
        runCatching { context.contentResolver.takePersistableUriPermission(uri, Intent.FLAG_GRANT_READ_URI_PERMISSION) }
        settings.update { it.copy(roots = (it.roots + uri.toString()).distinct()) }
        rescan()
    }

    fun removeRoot(root: String) {
        runCatching { context.contentResolver.releasePersistableUriPermission(Uri.parse(root), Intent.FLAG_GRANT_READ_URI_PERMISSION) }
        settings.update { it.copy(roots = it.roots - root) }
        _books.update { all -> all?.filter { it.scan.root != root } }
    }

    fun rescan() {
        val before = scanning
        scanning = scope.launch(scanIo) {
            before?.join()
            load()
            _scan.value = ScanState(true)
            try { settings.now.roots.forEach(::scanRoot) } finally { _scan.value = ScanState() }
            covers.deleteUnused(_books.value.orEmpty().flatMap { listOfNotNull(it.scan.cover.path, it.progress.cover?.path) }.toSet() +
                store.books().map { it.cover.path } + store.progress().values.mapNotNull { it.cover?.path })
        }
    }

    private fun scanRoot(root: String) {
        val known = store.books().filter { it.root == root }
        val seen = HashSet<String>()
        val saved = store.progress()
        // If the folder can't be opened (an SD card is out, say), keep showing what we had.
        val ok = runCatching {
            Scanner(files, covers).scan(root, known, { _scan.value = ScanState(true, it) }) { b ->
                if (!seen.add(b.id)) return@scan
                if (known.none { it == b }) store.put(b)
                val p = book(b.id)?.progress ?: saved[b.id] ?: Progress(addedAt = System.currentTimeMillis()).also { store.put(b.id, it) }
                _books.update { all ->
                    val list = all.orEmpty()
                    val i = list.indexOfFirst { it.id == b.id }
                    when {
                        root !in settings.now.roots -> list
                        i < 0 -> list + Book(b, p)
                        list[i].scan == b -> list
                        else -> list.toMutableList().also { it[i] = Book(b, list[i].progress) }
                    }
                }
            }
        }.isSuccess
        if (!ok) return
        known.filter { it.id !in seen }.forEach { store.removeBook(it.id) }
        _books.update { all -> all?.filter { it.scan.root != root || it.id in seen } }
    }

    // ---- progress

    fun update(id: String, change: (Progress) -> Progress) {
        val old = book(id) ?: return
        val p = change(old.progress)
        if (p == old.progress) return
        _books.update { all -> all?.map { if (it.id == id) Book(it.scan, change(it.progress)) else it } }
        scope.launch(io) { store.put(id, book(id)?.progress ?: p) }
    }

    fun edit(id: String, title: String, author: String) {
        scope.launch(io) {
            val b = book(id) ?: return@launch
            val t = title.trim().ifEmpty { b.scan.title }
            val cover = if (b.cover.generated && (t != b.title || author.trim() != b.author)) covers.design(id, t, author.trim()) else b.progress.cover
            update(id) { it.copy(title = t.takeIf { x -> x != b.scan.title }, author = author.trim().takeIf { x -> x != b.scan.author }, cover = cover) }
        }
    }

    /** Gives a book the picture in [bytes] as its cover. False if they aren't a picture. */
    suspend fun setCover(id: String, bytes: ByteArray): Boolean = withContext(io) {
        val cover = runCatching { covers.fromBytes(id, bytes) }.getOrNull() ?: return@withContext false
        update(id) { it.copy(cover = cover) }
        true
    }

    // ---- bookmarks

    suspend fun addBookmark(book: String, pos: Long, sleep: Boolean = false): Long = withContext(io) {
        store.addBookmark(book, pos, "", sleep, System.currentTimeMillis()).also { _bookmarks.value = store.bookmarks() }
    }

    fun setNote(id: Long, note: String) { scope.launch(io) { store.setNote(id, note.trim()); _bookmarks.value = store.bookmarks() } }

    fun deleteBookmark(id: Long) { scope.launch(io) { store.deleteBookmark(id); _bookmarks.value = store.bookmarks() } }
}
