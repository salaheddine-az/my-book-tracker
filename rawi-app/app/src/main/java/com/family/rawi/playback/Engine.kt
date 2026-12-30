package com.family.rawi.playback

import android.content.Context
import android.media.audiofx.LoudnessEnhancer
import android.net.Uri
import androidx.annotation.OptIn
import androidx.media3.common.AudioAttributes
import androidx.media3.common.C
import androidx.media3.common.ForwardingPlayer
import androidx.media3.common.MediaItem
import androidx.media3.common.MediaMetadata
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import androidx.media3.common.util.Util
import androidx.media3.datasource.DefaultDataSource
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.drm.DrmSessionManagerProvider
import androidx.media3.exoplayer.source.MediaSource
import androidx.media3.exoplayer.source.ProgressiveMediaSource
import androidx.media3.exoplayer.upstream.LoadErrorHandlingPolicy
import androidx.media3.extractor.DefaultExtractorsFactory
import androidx.media3.extractor.mp3.Mp3Extractor
import com.family.rawi.R
import com.family.rawi.data.Book
import com.family.rawi.data.Library
import com.family.rawi.data.SettingsStore
import com.family.rawi.data.Sound
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import java.io.File

/** [undoTo] is where a long jump started, offered for a few seconds in case it was a slip. */
data class Now(
    val bookId: String? = null,
    val positionMs: Long = 0,
    val playing: Boolean = false,
    val sleep: Sleep? = null,
    val undoTo: Long? = null,
    val failed: Boolean = false,
)

/** [remainingMs] counts down while playing; null means "until the end of the chapter", which is at [stopAt]. */
data class Sleep(val remainingMs: Long?, val stopAt: Long = 0)

/**
 * Plays a book as one long timeline, whether it is one file or two hundred. Everything that can start or stop
 * playback (the app, the lock screen, a headset) comes through here, so progress is saved the same way for all.
 */
@OptIn(UnstableApi::class)
class Engine(private val context: Context, private val scope: CoroutineScope, private val library: Library, private val settings: SettingsStore) {
    private val _now = MutableStateFlow(Now())
    val now: StateFlow<Now> = _now

    private var loaded: Book? = null
    private var started = false
    private var chapter = -1
    private var pausedAt = 0L
    private var saved = 0L
    private var ticker: Job? = null
    private var undoTimer: Job? = null
    private var booster: LoudnessEnhancer? = null
    private val shake = Shake(context) { restartSleep() }

    val book: Book? get() = library.book(_now.value.bookId)

    private val exo: ExoPlayer by lazy {
        val session = Util.generateAudioSessionIdV21(context)
        ExoPlayer.Builder(context, Sources(context))
            .setAudioAttributes(AudioAttributes.Builder().setUsage(C.USAGE_MEDIA).setContentType(C.AUDIO_CONTENT_TYPE_SPEECH).build(), true)
            .setHandleAudioBecomingNoisy(true)
            .setWakeMode(C.WAKE_MODE_LOCAL)
            .build().apply {
                started = true
                audioSessionId = session
                addListener(events)
            }
    }

    /** What the lock screen, headsets and cars control. Their next and previous buttons skip seconds, not files. */
    val sessionPlayer: Player by lazy {
        object : ForwardingPlayer(exo) {
            private var base: Player.Commands? = null
            private var offered = Player.Commands.EMPTY

            /** Asked for many times on every change, so it is only rebuilt when the player's own list changes. */
            override fun getAvailableCommands(): Player.Commands {
                val own = super.getAvailableCommands()
                if (own != base) {
                    base = own
                    offered = own.buildUpon().addAll(COMMAND_SEEK_BACK, COMMAND_SEEK_FORWARD, COMMAND_SEEK_TO_NEXT, COMMAND_SEEK_TO_PREVIOUS)
                        .removeAll(COMMAND_SEEK_TO_NEXT_MEDIA_ITEM, COMMAND_SEEK_TO_PREVIOUS_MEDIA_ITEM, COMMAND_SET_REPEAT_MODE, COMMAND_SET_SHUFFLE_MODE).build()
                }
                return offered
            }

            override fun isCommandAvailable(command: Int) = availableCommands.contains(command)
            override fun getSeekBackIncrement() = settings.now.skipBack * 1000L
            override fun getSeekForwardIncrement() = settings.now.skipForward * 1000L
            override fun seekBack() = skipBack()
            override fun seekForward() = skipForward()
            override fun seekToNext() = skipForward()
            override fun seekToPrevious() = skipBack()
            override fun play() = this@Engine.play()
            override fun setPlayWhenReady(playWhenReady: Boolean) = if (playWhenReady) this@Engine.play() else pause()
        }
    }

    init {
        // A new cover or title shows on the lock screen straight away, not at the next chapter.
        scope.launch {
            library.books.map { book?.run { Triple(id, title, cover.path) } }.distinctUntilChanged().collect { b ->
                if (b != null && b.first == loaded?.id) book?.let { describe(it, chapter) }
            }
        }
    }

    // ---- opening and playing

    /** Shows the last book without touching the audio system. */
    fun restore() {
        if (_now.value.bookId != null) return
        val b = library.book(settings.now.lastBook) ?: library.books.value?.filter { it.progress.lastPlayedAt > 0 }?.maxByOrNull { it.progress.lastPlayedAt } ?: return
        _now.value = Now(b.id, startOf(b))
        pausedAt = b.progress.lastPlayedAt
    }

    fun open(id: String, play: Boolean) {
        val b = library.book(id) ?: return
        if (_now.value.bookId != id) {
            save()
            if (loaded != null) exo.pause()
            endSleep()
            _now.value = Now(id, startOf(b))
            pausedAt = b.progress.lastPlayedAt
            settings.update { it.copy(lastBook = id) }
            loaded = null
        }
        if (play) play()
    }

    private fun startOf(b: Book) = if (b.progress.finished || b.positionMs >= b.durationMs - 1000) 0 else b.positionMs

    fun toggle() = if (_now.value.playing) pause() else play()

    fun play() {
        val b = book ?: return
        val at = resumePoint(b, _now.value.positionMs)
        load(b, at)
        if (exo.playbackState == Player.STATE_IDLE) exo.prepare()
        _now.update { it.copy(failed = false) }
        exo.play()
    }

    fun pause() { if (loaded != null) exo.pause() }

    /** After a break, step back a little so the listener can pick up the thread. Never into the chapter before. */
    private fun resumePoint(b: Book, pos: Long): Long {
        if (!settings.now.autoRewind || pausedAt == 0L || _now.value.playing) return pos
        val back = when (System.currentTimeMillis() - pausedAt) {
            in Long.MIN_VALUE..10_000 -> 0L
            in 0..60_000 -> 2_000
            in 0..3_600_000 -> 8_000
            else -> 20_000
        }
        return (pos - back).coerceAtLeast(b.chapters[b.chapterAt(pos)].startMs)
    }

    fun items(b: Book): List<MediaItem> {
        val c = b.chapterAt(_now.value.positionMs)
        val current = b.locate(_now.value.positionMs).first
        return b.tracks.mapIndexed { i, t ->
            val chapter = if (i == current) c else b.chapterAt(b.trackStarts[i])
            MediaItem.Builder().setMediaId(t.uri).setUri(t.uri).setTag(t.durationMs).setMediaMetadata(metadata(b, chapter)).build()
        }
    }

    private fun metadata(b: Book, c: Int) = MediaMetadata.Builder()
        .setTitle(b.chapters[c].title.ifEmpty { context.getString(R.string.chapter_n, "${c + 1}") })
        .setArtist(b.title).setAlbumTitle(b.title).setAlbumArtist(b.author)
        .setArtworkUri(Uri.fromFile(File(b.cover.path)))
        .setMediaType(MediaMetadata.MEDIA_TYPE_AUDIO_BOOK_CHAPTER).build()

    private fun load(b: Book, at: Long) {
        val (track, ms) = b.locate(at)
        if (loaded?.id == b.id && loaded?.tracks == b.tracks && exo.mediaItemCount == b.tracks.size) {
            if (at != position()) exo.seekTo(track, ms)
        } else {
            exo.setMediaItems(items(b), track, ms)
            exo.prepare()
        }
        loaded = b
        chapter = b.chapterAt(at)
        applySound()
        _now.update { it.copy(positionMs = at) }
    }

    private fun position(): Long {
        val b = loaded ?: return _now.value.positionMs
        val i = exo.currentMediaItemIndex.coerceIn(b.trackStarts.indices)
        return (b.trackStarts[i] + exo.currentPosition.coerceAtLeast(0)).coerceAtMost(b.durationMs)
    }

    // ---- moving around

    fun skipBack() = seekTo(_now.value.positionMs - settings.now.skipBack * 1000L)
    fun skipForward() = seekTo(_now.value.positionMs + settings.now.skipForward * 1000L)

    fun nextChapter() { book?.let { b -> b.chapters.getOrNull(b.chapterAt(_now.value.positionMs) + 1)?.let { jump(it.startMs) } } }

    fun previousChapter() {
        val b = book ?: return
        val pos = _now.value.positionMs
        val c = b.chapterAt(pos)
        jump(b.chapters[if (pos - b.chapters[c].startMs > 4000) c else (c - 1).coerceAtLeast(0)].startMs)
    }

    /** A deliberate move that might be a slip: remembers where it came from. */
    fun jump(to: Long) {
        val from = _now.value.positionMs
        seekTo(to)
        if (kotlin.math.abs(from - to) < 20_000) return
        _now.update { it.copy(undoTo = from) }
        undoTimer?.cancel()
        undoTimer = scope.launch { delay(9000); _now.update { it.copy(undoTo = null) } }
    }

    fun undoJump() {
        val to = _now.value.undoTo ?: return
        undoTimer?.cancel()
        _now.update { it.copy(undoTo = null) }
        seekTo(to)
    }

    fun seekTo(ms: Long) {
        val b = book ?: return
        val to = ms.coerceIn(0, (b.durationMs - 500).coerceAtLeast(0))
        if (loaded?.id == b.id) b.locate(to).let { (track, at) -> exo.seekTo(track, at) }
        // A move made while paused is where they want to start: don't rewind from it.
        if (!_now.value.playing) pausedAt = 0
        moved(b, to)
        _now.value.sleep?.let { s -> if (s.remainingMs == null) _now.update { it.copy(sleep = Sleep(null, chapterEnd(b, to))) } }
        save()
    }

    private fun moved(b: Book, pos: Long) {
        _now.update { it.copy(positionMs = pos) }
        val c = b.chapterAt(pos)
        if (c == chapter || loaded == null) return
        chapter = c
        describe(book ?: b, c)
    }

    /** Tells the lock screen and headsets what is playing. */
    private fun describe(b: Book, c: Int) {
        val i = exo.currentMediaItemIndex
        if (i < exo.mediaItemCount) exo.replaceMediaItem(i, exo.getMediaItemAt(i).buildUpon().setMediaMetadata(metadata(b, c)).build())
    }

    fun save() {
        val n = _now.value
        val id = n.bookId ?: return
        saved = System.currentTimeMillis()
        library.update(id) { it.copy(positionMs = n.positionMs, lastPlayedAt = if (n.playing || loaded != null) saved else it.lastPlayedAt) }
    }

    // ---- sound

    fun soundOf(b: Book?) = if (settings.now.soundPerBook) b?.progress?.sound ?: Sound() else settings.now.sound

    fun setSound(change: (Sound) -> Sound) {
        val b = book ?: return
        val s = change(soundOf(b))
        if (settings.now.soundPerBook) library.update(b.id) { it.copy(sound = s) } else settings.update { it.copy(sound = s) }
        applySound()
    }

    fun setSoundPerBook(on: Boolean) {
        val s = soundOf(book)
        settings.update { it.copy(soundPerBook = on) }
        setSound { s }
    }

    private fun applySound() {
        if (loaded == null) return
        val s = soundOf(book)
        if (exo.playbackParameters.speed != s.speed) exo.setPlaybackSpeed(s.speed)
        exo.skipSilenceEnabled = s.skipSilence
        if (s.boost && booster == null) booster = runCatching { LoudnessEnhancer(exo.audioSessionId).apply { setTargetGain(900) } }.getOrNull()
        runCatching { booster?.enabled = s.boost }
    }

    // ---- sleep

    /** [minutes] of 0 stops at the end of the chapter. */
    fun startSleep(minutes: Int) {
        val b = book ?: return
        settings.update { it.copy(sleepMinutes = minutes) }
        val pos = _now.value.positionMs
        _now.update { it.copy(sleep = if (minutes == 0) Sleep(null, chapterEnd(b, pos)) else Sleep(minutes * 60_000L)) }
        if (loaded != null) exo.volume = 1f
        if (settings.now.markSleep) scope.launch { library.addBookmark(b.id, pos, sleep = true) }
    }

    fun endSleep() {
        if (_now.value.sleep == null) return
        _now.update { it.copy(sleep = null) }
        if (loaded != null) exo.volume = 1f
        shake.stop()
    }

    private fun chapterEnd(b: Book, pos: Long) = b.chapters[b.chapterAt(pos)].endMs

    private fun restartSleep() {
        if (!settings.now.shake) return
        shake.stop()
        shake.confirm()
        startSleep(settings.now.sleepMinutes)
        play()
    }

    private fun tickSleep(elapsed: Long, pos: Long) {
        val s = _now.value.sleep ?: return
        // The last chapter ends with the book, which stops by itself and is then marked finished.
        if (s.remainingMs == null && s.stopAt >= (loaded?.durationMs ?: 0)) return
        val left = s.remainingMs?.minus(elapsed) ?: ((s.stopAt - pos) / exo.playbackParameters.speed).toLong()
        if (left <= 0 || s.remainingMs == null && left < TICK / 2) {
            exo.pause()
            _now.update { it.copy(sleep = null) }
            exo.volume = 1f
            // Land exactly on the next chapter, ready for tomorrow.
            if (s.remainingMs == null) seekTo(s.stopAt)
            // A shake can still bring it back for two minutes after it stops.
            if (settings.now.shake) shake.listen(120_000)
            return
        }
        if (s.remainingMs != null) {
            _now.update { it.copy(sleep = Sleep(left)) }
            exo.volume = if (left < FADE) (left / FADE.toFloat()).coerceIn(.08f, 1f) else 1f
        }
        if (left < 60_000 && settings.now.shake) shake.listen(left + 5_000)
    }

    // ---- events

    private val events = object : Player.Listener {
        override fun onIsPlayingChanged(isPlaying: Boolean) {
            if (isPlaying) loaded?.let { b -> library.update(b.id) { it.copy(finished = false) } }
            showPlaying()
        }

        /** Pausing or losing the sound to a call while still loading changes this, but not "is playing". */
        override fun onPlayWhenReadyChanged(playWhenReady: Boolean, reason: Int) = showPlaying()

        override fun onPlaybackStateChanged(state: Int) {
            showPlaying()
            if (state != Player.STATE_ENDED) return
            val b = loaded ?: return
            exo.pause()
            _now.update { it.copy(positionMs = 0, playing = false, sleep = null) }
            exo.volume = 1f
            exo.seekTo(0, 0)
            library.update(b.id) { it.copy(positionMs = 0, finished = true, lastPlayedAt = System.currentTimeMillis()) }
        }

        override fun onPlayerError(error: PlaybackException) {
            _now.update { it.copy(failed = true, playing = false) }
        }
    }

    /**
     * A book that is still loading counts as playing: the button should already offer "pause", and a hiccup in the
     * sound must not interrupt the sleep timer.
     */
    private fun showPlaying() {
        val on = exo.isPlaying || exo.playWhenReady && exo.playbackState == Player.STATE_BUFFERING
        _now.update { it.copy(playing = on) }
        if (on && ticker == null) startTicking()
        if (!on && ticker != null) {
            ticker?.cancel()
            ticker = null
            pausedAt = System.currentTimeMillis()
            _now.update { it.copy(positionMs = position()) }
            save()
        }
    }

    fun clearFailure() = _now.update { it.copy(failed = false) }

    private fun startTicking() {
        ticker = scope.launch {
            var last = android.os.SystemClock.elapsedRealtime()
            while (isActive) {
                delay(TICK)
                val t = android.os.SystemClock.elapsedRealtime()
                val b = loaded ?: continue
                val pos = position()
                moved(b, pos)
                tickSleep(t - last, pos)
                last = t
                if (System.currentTimeMillis() - saved > 5000) save()
            }
        }
    }

    /** The playback service has gone: free the decoder, keep the place. */
    fun release() {
        if (!started) return
        if (loaded != null) save()
        exo.stop()
        exo.clearMediaItems()
        booster?.release()
        booster = null
        loaded = null
        _now.update { it.copy(playing = false) }
    }

    /** What to play when a headset or the system asks for "whatever was last". */
    suspend fun resumption(): Triple<List<MediaItem>, Int, Long>? {
        library.load()
        library.books.first { it != null }
        restore()
        val b = book ?: return null
        val (track, ms) = b.locate(_now.value.positionMs)
        loaded = b
        chapter = b.chapterAt(_now.value.positionMs)
        applySound()
        return Triple(items(b), track, ms)
    }

    private companion object {
        const val TICK = 500L
        const val FADE = 20_000L
    }
}

/**
 * MP3s without a proper index report the wrong time after a jump, which would lose the listener's place. For files
 * up to three hours Rawi builds the index itself; beyond that the wait would be noticeable, so it estimates.
 */
@UnstableApi
private class Sources(context: Context) : MediaSource.Factory {
    private val data = DefaultDataSource.Factory(context)
    private val exact = ProgressiveMediaSource.Factory(data, DefaultExtractorsFactory().setMp3ExtractorFlags(Mp3Extractor.FLAG_ENABLE_INDEX_SEEKING).setConstantBitrateSeekingEnabled(true))
    private val quick = ProgressiveMediaSource.Factory(data, DefaultExtractorsFactory().setConstantBitrateSeekingEnabled(true))

    override fun createMediaSource(item: MediaItem): MediaSource {
        val ms = item.localConfiguration?.tag as? Long ?: 0
        return (if (ms in 1..10_800_000) exact else quick).createMediaSource(item)
    }

    override fun getSupportedTypes() = intArrayOf(C.CONTENT_TYPE_OTHER)
    override fun setDrmSessionManagerProvider(p: DrmSessionManagerProvider) = this
    override fun setLoadErrorHandlingPolicy(p: LoadErrorHandlingPolicy) = this
}
