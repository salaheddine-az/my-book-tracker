package com.family.rawi.data

import android.net.Uri
import android.util.Base64
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.channelFlow
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.joinAll
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONArray
import org.json.JSONObject
import java.io.IOException
import java.util.concurrent.TimeUnit

/** A cover found online: [thumb] to show in the results, [full] to save. */
data class FoundCover(val thumb: String, val full: String, val title: String)

/** Looks for covers in free catalogues. The only part of Rawi that goes online, and only when asked. */
class CoverSearch {
    val http: OkHttpClient by lazy { OkHttpClient.Builder().callTimeout(20, TimeUnit.SECONDS).build() }

    private val sources = listOf<(String) -> List<FoundCover>>(
        { q -> apple(get("https://itunes.apple.com/search?media=audiobook&limit=30&term=${Uri.encode(q)}")) },
        { q -> openLibrary(get("https://openlibrary.org/search.json?fields=title,cover_i&limit=30&q=${Uri.encode(q)}")) },
    )

    /** Results so far, growing as each catalogue answers. Fails if there are none and a catalogue did not answer. */
    fun search(query: String): Flow<List<FoundCover>> = channelFlow {
        val lock = Mutex()
        var all = emptyList<FoundCover>()
        var failed = 0
        sources.map { source ->
            launch {
                // Both catalogues sometimes turn a request away when they are busy.
                val found = runCatching { source(query) }.recoverCatching { delay(700); source(query) }.recoverCatching { delay(1500); source(query) }
                lock.withLock {
                    all = (all + found.getOrDefault(emptyList())).distinctBy { it.full }
                    if (found.isFailure) failed++
                    if (all.isNotEmpty()) send(all)
                }
            }
        }.joinAll()
        if (all.isEmpty() && failed > 0) throw IOException("A catalogue did not answer")
        if (all.isEmpty()) send(all)
    }.flowOn(Dispatchers.IO)

    /** The picture at [url], which may also be written out inside the address itself, as search pages like to do. */
    suspend fun picture(url: String, page: String? = null): ByteArray? = withContext(Dispatchers.IO) {
        runCatching {
            if (url.startsWith("data:")) return@runCatching Base64.decode(url.substringAfter("base64,", ""), Base64.DEFAULT).takeIf { it.isNotEmpty() }
            val ask = Request.Builder().url(url.replaceFirst("http://", "https://")).apply { if (page != null) header("Referer", page) }.build()
            http.newCall(ask).execute().use { r ->
                if (!r.isSuccessful || r.body.contentLength() > MAX) null
                else r.body.source().let { s -> s.request(MAX + 1); if (s.buffer.size > MAX) null else s.buffer.readByteArray() }
            }
        }.getOrNull()
    }

    private fun get(url: String): String = http.newCall(Request.Builder().url(url).build()).execute().use { r ->
        if (!r.isSuccessful) throw IOException("HTTP ${r.code}")
        r.body.string()
    }

    companion object {
        private const val MAX = 25L * 1024 * 1024

        /** What to look for first: the title without notes such as "(Unabridged)", and the author. */
        fun queryFor(title: String, author: String) = "${plain(title)} $author".trim()
        fun plain(title: String) = title.replace(Regex("""\s*[(\[].*?[)\]]"""), "").trim().ifEmpty { title }

        fun apple(json: String): List<FoundCover> = JSONObject(json).optJSONArray("results").objects().mapNotNull { o ->
            val art = o.optString("artworkUrl100").ifEmpty { return@mapNotNull null }
            fun size(n: Int) = art.replace(Regex("""/\d+x\d+(bb)?"""), "/${n}x$n$1")
            FoundCover(size(300), size(1200), o.optString("collectionName"))
        }

        fun openLibrary(json: String): List<FoundCover> = JSONObject(json).optJSONArray("docs").objects().mapNotNull { o ->
            val id = o.optLong("cover_i").takeIf { it > 0 } ?: return@mapNotNull null
            fun size(s: String) = "https://covers.openlibrary.org/b/id/$id-$s.jpg?default=false"
            FoundCover(size("M"), size("L"), o.optString("title"))
        }

        private fun JSONArray?.objects() = if (this == null) emptyList() else (0 until length()).map(::getJSONObject)
    }
}
