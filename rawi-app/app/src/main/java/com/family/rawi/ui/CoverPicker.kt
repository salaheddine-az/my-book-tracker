package com.family.rawi.ui

import android.annotation.SuppressLint
import android.net.Uri
import android.view.MotionEvent
import android.webkit.RenderProcessGoneDetail
import android.webkit.WebResourceRequest
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import coil3.compose.AsyncImage
import com.family.rawi.R
import com.family.rawi.data.Book
import com.family.rawi.data.CoverSearch
import com.family.rawi.data.FoundCover
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.json.JSONArray

sealed interface Results {
    data object Looking : Results
    data object Offline : Results
    data class Covers(val list: List<FoundCover>, val more: Boolean = false) : Results
}

/** [use] saves the picture and answers whether it could be read. */
class CoverActions(
    val search: (String) -> Flow<List<FoundCover>>,
    val fetch: suspend (String) -> ByteArray?,
    val use: suspend (ByteArray) -> Boolean,
    val original: () -> Unit,
    val web: (String) -> Unit,
)

@Composable
fun ColumnScope.CoverSheet(b: Book, tone: Tone, act: CoverActions) {
    val first = remember(b.id) { CoverSearch.queryFor(b.title, b.author) }
    var text by remember(b.id) { mutableStateOf(first) }
    var query by remember(b.id) { mutableStateOf(first) }
    var attempt by remember { mutableStateOf(0) }
    var results by remember { mutableStateOf<Results>(Results.Looking) }
    var taking by remember { mutableStateOf<String?>(null) }
    var failed by remember { mutableStateOf(false) }
    val scope = rememberCoroutineScope()
    val keyboard = LocalSoftwareKeyboardController.current
    val resolver = LocalContext.current.contentResolver

    LaunchedEffect(query, attempt) {
        results = Results.Looking
        failed = false
        try {
            var found = emptyList<FoundCover>()
            act.search(query).collect { found = it; results = Results.Covers(it, true) }
            // Few for title and author together: the title alone may find more.
            val title = CoverSearch.plain(b.title)
            if (found.size < 6 && query == first && title != first) {
                val some = found
                try { act.search(title).collect { found = (some + it).distinctBy(FoundCover::full); results = Results.Covers(found, true) } } catch (e: java.io.IOException) { if (found.isEmpty()) throw e }
            }
            results = Results.Covers(found)
        } catch (_: java.io.IOException) { results = Results.Offline }
    }

    fun take(key: String, bytes: suspend () -> ByteArray?) {
        if (taking != null) return
        taking = key
        failed = false
        scope.launch {
            failed = bytes()?.let { act.use(it) } != true
            taking = null
        }
    }
    val pick = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri: Uri? ->
        if (uri != null) take("phone") { withContext(Dispatchers.IO) { runCatching { resolver.openInputStream(uri)?.use { it.readBytes() } }.getOrNull() } }
    }

    CoverSheetBody(
        b, tone, text, results, taking, failed, { text = it }, { keyboard?.hide(); if (text.isNotBlank()) { query = text.trim(); attempt++ } },
        { c -> take(c.full) { act.fetch(c.full) ?: act.fetch(c.thumb) } }, act.original,
        { pick.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)) }, { act.web(text.ifBlank { first }) },
    )
}

@Composable
fun ColumnScope.CoverSheetBody(
    b: Book, tone: Tone, text: String, results: Results, taking: String?, failed: Boolean, type: (String) -> Unit, search: () -> Unit,
    take: (FoundCover) -> Unit, original: () -> Unit, phone: () -> Unit, web: () -> Unit,
) {
    Text(stringResource(R.string.change_cover), style = Type.title)
    Spacer(Modifier.height(14.dp))
    Field(text, type, stringResource(R.string.search_hint), Modifier.fillMaxWidth(), tone.well, tone.dim, Icons.Search, onSearch = search)
    LazyVerticalGrid(
        GridCells.Adaptive(92.dp), Modifier.fillMaxWidth().weight(1f), contentPadding = PaddingValues(vertical = 16.dp),
        horizontalArrangement = Arrangement.spacedBy(12.dp), verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        if (b.progress.cover != null) item(key = "original") {
            Tap(original, Modifier.fillMaxWidth().aspectRatio(1f), RoundedCornerShape(14.dp), tone.well) {
                CoverImage(b.scan.cover, null, Modifier.fillMaxSize())
                Text(stringResource(R.string.original_cover), Modifier.align(Alignment.BottomCenter).fillMaxWidth().background(Color.Black.copy(alpha = .62f)).padding(vertical = 5.dp), Color.White, style = Type.small, textAlign = TextAlign.Center, maxLines = 1)
            }
        }
        if (results is Results.Covers) items(results.list, key = { it.full }) { c ->
            Tap({ take(c) }, Modifier.fillMaxWidth().aspectRatio(1f), RoundedCornerShape(14.dp), tone.well, label = c.title) {
                AsyncImage(c.thumb, null, Modifier.fillMaxSize(), contentScale = ContentScale.Fit)
                if (taking == c.full) Box(Modifier.fillMaxSize().background(Color.Black.copy(alpha = .5f)), Alignment.Center) { CircularProgressIndicator(Modifier.size(30.dp), Color.White) }
            }
        }
        val note = when {
            results == Results.Offline -> R.string.covers_offline
            results is Results.Covers && results.list.isEmpty() && !results.more -> R.string.covers_none
            else -> null
        }
        if (note != null) item(span = { GridItemSpan(maxLineSpan) }, key = "note") { Text(stringResource(note), Modifier.padding(vertical = 40.dp, horizontal = 8.dp), tone.muted, textAlign = TextAlign.Center) }
        if (results == Results.Looking || results is Results.Covers && results.more) item(span = { GridItemSpan(maxLineSpan) }, key = "wait") {
            Box(Modifier.padding(vertical = 40.dp), Alignment.Center) { CircularProgressIndicator(Modifier.size(32.dp), tone.accent) }
        }
    }
    if (failed) Text(stringResource(R.string.cover_failed), Modifier.fillMaxWidth().padding(bottom = 12.dp), tone.accent, textAlign = TextAlign.Center)
    Row(Modifier.fillMaxWidth(), Arrangement.spacedBy(8.dp)) {
        for ((name, run) in listOf(R.string.from_phone to phone, R.string.search_web to web))
            Tap(run, Modifier.weight(1f).heightIn(min = 54.dp), color = tone.raised) { Text(stringResource(name), Modifier.padding(horizontal = 14.dp, vertical = 8.dp), style = Type.strong, textAlign = TextAlign.Center) }
    }
}

/** A web picture search inside Rawi. Holding any picture offers it as the cover. */
@SuppressLint("SetJavaScriptEnabled", "ClickableViewAccessibility")
@Composable
fun CoverWeb(address: String, tone: Tone, fetch: suspend (url: String, page: String?) -> ByteArray?, use: suspend (ByteArray) -> Boolean, close: () -> Unit) {
    val scope = rememberCoroutineScope()
    val haptic = LocalHapticFeedback.current
    var web by remember { mutableStateOf<WebView?>(null) }
    var picked by remember { mutableStateOf<ByteArray?>(null) }
    var busy by remember { mutableStateOf(false) }
    var failed by remember { mutableStateOf(false) }
    // The browser engine takes a moment to start, so this screen is drawn first.
    var ready by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) { withFrameNanos {}; withFrameNanos {}; ready = true }
    var crashes by remember { mutableIntStateOf(0) }

    fun pick(src: String, page: String?) {
        if (busy) return
        haptic.performHapticFeedback(HapticFeedbackType.LongPress)
        busy = true
        failed = false
        scope.launch { picked = fetch(src, page); failed = picked == null; busy = false }
    }

    fun back() { if (picked != null) picked = null else if (web?.canGoBack() == true) web?.goBack() else close() }
    BackHandler { back() }

    CompositionLocalProvider(LocalContentColor provides tone.ink) {
        Column(Modifier.fillMaxSize().background(tone.deep).statusBarsPadding().navigationBarsPadding().imePadding()) {
            Row(Modifier.fillMaxWidth().padding(start = 20.dp, end = 8.dp, top = 6.dp, bottom = 10.dp), Arrangement.spacedBy(8.dp), Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text(stringResource(if (failed) R.string.cover_failed else R.string.hold_picture), style = Type.strong, color = if (failed) tone.accent else tone.ink)
                    Text(stringResource(R.string.hold_picture_d), style = Type.small, color = tone.muted)
                }
                if (busy) CircularProgressIndicator(Modifier.size(24.dp), tone.accent, strokeWidth = 3.dp)
                IconTap(Icons.Close, stringResource(R.string.close), close)
            }
            Box(Modifier.weight(1f)) {
                if (ready) key(crashes) {
                    AndroidView(
                        { context ->
                            WebView(context).apply {
                                settings.javaScriptEnabled = true
                                settings.domStorageEnabled = true
                                settings.allowFileAccess = false
                                settings.allowContentAccess = false
                                webViewClient = object : WebViewClient() {
                                    // Stay on web pages: links that open other apps are ignored.
                                    override fun shouldOverrideUrlLoading(v: WebView, r: WebResourceRequest) = r.url.scheme !in setOf("https", "http")

                                    // Unhandled, a page that runs out of memory would close Rawi and stop the book.
                                    override fun onRenderProcessGone(v: WebView, detail: RenderProcessGoneDetail): Boolean {
                                        web = null
                                        if (crashes++ > 0) close()
                                        return true
                                    }
                                }
                                var x = 0f
                                var y = 0f
                                setOnTouchListener { _, e -> if (e.actionMasked == MotionEvent.ACTION_DOWN) { x = e.x / width; y = e.y / height }; false }
                                setOnLongClickListener {
                                    val hit = hitTestResult
                                    if (hit.type == WebView.HitTestResult.EDIT_TEXT_TYPE) return@setOnLongClickListener false
                                    val image = hit.type == WebView.HitTestResult.IMAGE_TYPE || hit.type == WebView.HitTestResult.SRC_IMAGE_ANCHOR_TYPE
                                    val src = hit.extra.takeIf { image }
                                    if (src != null) pick(src, url)
                                    // Picture searches often lay something clear over their pictures. Look underneath it.
                                    else evaluateJavascript(pictureAt(x, y)) { found -> runCatching { JSONArray("[$found]").getString(0) }.getOrNull()?.takeIf { it.isNotEmpty() && it != "null" }?.let { pick(it, url) } }
                                    true
                                }
                                loadUrl(address)
                                web = this
                            }
                        },
                        Modifier.fillMaxSize(), onRelease = { it.destroy() },
                    )
                }
                androidx.compose.animation.AnimatedVisibility(picked != null, Modifier.align(Alignment.BottomCenter), slideInVertically { it }, slideOutVertically { it }) {
                    // Kept while the panel slides away.
                    val shown = remember { picked }
                    Row(Modifier.fillMaxWidth().background(tone.deep, RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp)).padding(20.dp), Arrangement.spacedBy(16.dp), Alignment.CenterVertically) {
                        AsyncImage(shown, null, Modifier.size(104.dp).clip(RoundedCornerShape(16.dp)).background(tone.well), contentScale = ContentScale.Fit)
                        Column(Modifier.weight(1f), Arrangement.spacedBy(8.dp)) {
                            BigButton(stringResource(R.string.use_cover), { val p = picked; if (p != null && !busy) { busy = true; scope.launch { failed = !use(p); busy = false; picked = null } } }, tone.accent, tone.deep)
                            Tap({ picked = null }, Modifier.fillMaxWidth().height(44.dp), CircleShape) { Text(stringResource(R.string.cancel), style = Type.strong) }
                        }
                    }
                }
            }
        }
    }
}

/** Finds the picture at a place on the page, given as fractions of the visible part. */
private fun pictureAt(x: Float, y: Float) = """(function() {
    var v = window.visualViewport, at = document.elementsFromPoint(v.offsetLeft + v.width * $x, v.offsetTop + v.height * $y);
    for (var i = 0; i < at.length; i++) if (at[i].tagName === 'IMG') return at[i].currentSrc || at[i].src;
    return '';
})()"""
