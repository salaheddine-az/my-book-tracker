package com.family.rawi.data

import android.content.ContentValues
import android.content.Context
import android.database.Cursor
import android.database.sqlite.SQLiteDatabase
import android.database.sqlite.SQLiteOpenHelper
import org.json.JSONArray
import org.json.JSONObject

/** Scan results, progress and bookmarks. Progress and bookmarks are never deleted by a scan. */
class Store(context: Context, name: String? = "rawi.db") : SQLiteOpenHelper(context, name, null, 1) {
    override fun onCreate(db: SQLiteDatabase) {
        db.execSQL("CREATE TABLE book(id TEXT PRIMARY KEY, root TEXT NOT NULL, unit TEXT NOT NULL, sig TEXT NOT NULL, json TEXT NOT NULL)")
        db.execSQL("CREATE TABLE progress(id TEXT PRIMARY KEY, pos INTEGER NOT NULL, played INTEGER NOT NULL, finished INTEGER NOT NULL, added INTEGER NOT NULL, json TEXT NOT NULL)")
        db.execSQL("CREATE TABLE bookmark(id INTEGER PRIMARY KEY AUTOINCREMENT, book TEXT NOT NULL, pos INTEGER NOT NULL, note TEXT NOT NULL, sleep INTEGER NOT NULL, created INTEGER NOT NULL)")
        db.execSQL("CREATE INDEX bookmark_book ON bookmark(book, pos)")
    }

    override fun onUpgrade(db: SQLiteDatabase, from: Int, to: Int) = Unit

    private fun <T> query(sql: String, vararg args: String, row: (Cursor) -> T): List<T> =
        readableDatabase.rawQuery(sql, args).use { c -> buildList { while (c.moveToNext()) add(row(c)) } }

    // ---- scan results

    fun books(): List<ScannedBook> = query("SELECT id, root, unit, sig, json FROM book") { c ->
        val j = JSONObject(c.getString(4))
        ScannedBook(
            c.getString(0), c.getString(1), c.getString(2), c.getString(3),
            j.getString("title"), j.getString("author"),
            j.getJSONArray("tracks").map { t -> Track(t.getString(0), t.getString(1), t.getLong(2), t.optString(3).ifEmpty { null }) },
            j.getJSONArray("chapters").map { t -> Chapter(t.getString(0), t.getLong(1), t.getLong(2)) },
            cover(j.getJSONObject("cover")),
        )
    }

    fun put(b: ScannedBook) {
        val j = JSONObject()
            .put("title", b.title).put("author", b.author).put("cover", json(b.cover))
            .put("tracks", JSONArray(b.tracks.map { JSONArray(listOf(it.uri, it.name, it.durationMs, it.title.orEmpty())) }))
            .put("chapters", JSONArray(b.chapters.map { JSONArray(listOf(it.title, it.startMs, it.endMs)) }))
        writableDatabase.replace("book", null, ContentValues().apply {
            put("id", b.id); put("root", b.root); put("unit", b.unit); put("sig", b.signature); put("json", j.toString())
        })
    }

    fun removeBook(id: String) { writableDatabase.delete("book", "id=?", arrayOf(id)) }

    // ---- progress

    fun progress(): Map<String, Progress> = query("SELECT id, pos, played, finished, added, json FROM progress") { c ->
        val j = JSONObject(c.getString(5))
        c.getString(0) to Progress(
            c.getLong(1), c.getLong(2), c.getInt(3) == 1,
            j.optJSONArray("sound")?.let { Sound(it.getDouble(0).toFloat(), it.getBoolean(1), it.getBoolean(2)) },
            j.optString("title").ifEmpty { null },
            if (j.has("author")) j.getString("author") else null,
            j.optJSONObject("cover")?.let(::cover),
            c.getLong(4),
        )
    }.toMap()

    fun put(id: String, p: Progress) {
        val j = JSONObject()
        p.sound?.let { j.put("sound", JSONArray(listOf(it.speed.toString().toDouble(), it.skipSilence, it.boost))) }
        p.title?.let { j.put("title", it) }
        p.author?.let { j.put("author", it) }
        p.cover?.let { j.put("cover", json(it)) }
        writableDatabase.replace("progress", null, ContentValues().apply {
            put("id", id); put("pos", p.positionMs); put("played", p.lastPlayedAt); put("finished", if (p.finished) 1 else 0)
            put("added", p.addedAt); put("json", j.toString())
        })
    }

    // ---- bookmarks

    fun bookmarks(): List<Bookmark> = query("SELECT id, book, pos, note, sleep, created FROM bookmark ORDER BY pos DESC") { c ->
        Bookmark(c.getLong(0), c.getString(1), c.getLong(2), c.getString(3), c.getInt(4) == 1, c.getLong(5))
    }

    fun addBookmark(book: String, pos: Long, note: String, sleep: Boolean, now: Long): Long {
        if (sleep) writableDatabase.delete("bookmark", "book=? AND sleep=1", arrayOf(book))
        return writableDatabase.insertOrThrow("bookmark", null, ContentValues().apply {
            put("book", book); put("pos", pos); put("note", note); put("sleep", if (sleep) 1 else 0); put("created", now)
        })
    }

    fun setNote(id: Long, note: String) {
        writableDatabase.update("bookmark", ContentValues().apply { put("note", note) }, "id=?", arrayOf("$id"))
    }

    fun deleteBookmark(id: Long) { writableDatabase.delete("bookmark", "id=?", arrayOf("$id")) }

    private fun json(c: Cover) = JSONObject().put("path", c.path).put("field", c.field).put("accent", c.accent).put("gen", c.generated).put("aspect", c.aspect.toDouble())
    private fun cover(j: JSONObject) = Cover(j.getString("path"), j.getInt("field"), j.getInt("accent"), j.getBoolean("gen"), j.optDouble("aspect", 1.0).toFloat())
    private inline fun <T> JSONArray.map(f: (JSONArray) -> T) = List(length()) { f(getJSONArray(it)) }
}
