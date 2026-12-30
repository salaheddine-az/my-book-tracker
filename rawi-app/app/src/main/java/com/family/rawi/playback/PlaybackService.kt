package com.family.rawi.playback

import android.app.PendingIntent
import android.content.Intent
import androidx.annotation.OptIn
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import androidx.media3.session.CommandButton
import androidx.media3.session.DefaultMediaNotificationProvider
import androidx.media3.session.MediaSession
import androidx.media3.session.MediaSessionService
import com.family.rawi.MainActivity
import com.family.rawi.R
import com.family.rawi.rawi
import com.google.common.util.concurrent.ListenableFuture
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.guava.future
import kotlinx.coroutines.launch

/** Keeps a book playing when the app is closed, and puts it on the lock screen, headset and car controls. */
@OptIn(UnstableApi::class)
class PlaybackService : MediaSessionService() {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private var session: MediaSession? = null

    override fun onCreate() {
        super.onCreate()
        val open = PendingIntent.getActivity(
            this, 0, Intent(this, MainActivity::class.java).putExtra(MainActivity.OPEN_PLAYER, true),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )
        session = MediaSession.Builder(this, rawi.engine.sessionPlayer).setSessionActivity(open).setCallback(callback)
            .setMediaButtonPreferences(buttons()).build()
        setMediaNotificationProvider(DefaultMediaNotificationProvider.Builder(this).setChannelName(R.string.ch_playback).build().apply { setSmallIcon(R.drawable.ic_stat) })
        scope.launch {
            rawi.settings.flow.map { it.skipBack to it.skipForward }.distinctUntilChanged().collect { session?.setMediaButtonPreferences(buttons()) }
        }
    }

    private fun buttons(): List<CommandButton> {
        val s = rawi.settings.now
        val back = when (s.skipBack) { 5 -> CommandButton.ICON_SKIP_BACK_5; 10 -> CommandButton.ICON_SKIP_BACK_10; 15 -> CommandButton.ICON_SKIP_BACK_15; 30 -> CommandButton.ICON_SKIP_BACK_30; else -> CommandButton.ICON_SKIP_BACK }
        val forward = when (s.skipForward) { 10 -> CommandButton.ICON_SKIP_FORWARD_10; 15 -> CommandButton.ICON_SKIP_FORWARD_15; 30 -> CommandButton.ICON_SKIP_FORWARD_30; else -> CommandButton.ICON_SKIP_FORWARD }
        return listOf(
            CommandButton.Builder(back).setPlayerCommand(Player.COMMAND_SEEK_BACK).setDisplayName(getString(R.string.back_s, "${s.skipBack}")).setSlots(CommandButton.SLOT_BACK).build(),
            CommandButton.Builder(forward).setPlayerCommand(Player.COMMAND_SEEK_FORWARD).setDisplayName(getString(R.string.fwd_s, "${s.skipForward}")).setSlots(CommandButton.SLOT_FORWARD).build(),
        )
    }

    private val callback = object : MediaSession.Callback {
        override fun onPlaybackResumption(mediaSession: MediaSession, controller: MediaSession.ControllerInfo, isForPlayback: Boolean): ListenableFuture<MediaSession.MediaItemsWithStartPosition> =
            scope.future {
                val (items, index, ms) = rawi.engine.resumption() ?: throw UnsupportedOperationException()
                MediaSession.MediaItemsWithStartPosition(items, index, ms)
            }
    }

    override fun onGetSession(controllerInfo: MediaSession.ControllerInfo) = session

    override fun onDestroy() {
        session?.release()
        session = null
        rawi.engine.release()
        scope.cancel()
        super.onDestroy()
    }
}
