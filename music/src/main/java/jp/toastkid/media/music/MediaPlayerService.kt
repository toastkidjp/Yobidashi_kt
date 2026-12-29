/*
 * Copyright (c) 2019 toastkidjp.
 * All rights reserved. This program and the accompanying materials
 * are made available under the terms of the Eclipse Public License v1.0
 * which accompany this distribution.
 * The Eclipse Public License is available at http://www.eclipse.org/legal/epl-v10.html.
 */
package jp.toastkid.media.music

import android.Manifest
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.PackageManager
import android.media.AudioManager
import android.os.Build
import android.os.Bundle
import androidx.core.app.ActivityCompat
import androidx.core.app.NotificationManagerCompat
import androidx.media3.common.MediaItem
import androidx.media3.common.PlaybackParameters
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.session.MediaSession
import androidx.media3.session.MediaSessionService
import androidx.media3.session.SessionCommand
import androidx.media3.session.SessionError
import androidx.media3.session.SessionResult
import com.google.common.util.concurrent.Futures
import com.google.common.util.concurrent.ListenableFuture
import jp.toastkid.lib.preference.PreferenceApplier
import jp.toastkid.media.music.notification.NotificationFactory
import timber.log.Timber

@UnstableApi
class MediaPlayerService : MediaSessionService() {

    private lateinit var player: ExoPlayer
    private lateinit var mediaSession: MediaSession
    private lateinit var notificationManager: NotificationManagerCompat
    private lateinit var preferenceApplier: PreferenceApplier
    private lateinit var notificationFactory: NotificationFactory

    private var audioNoisyReceiver: BroadcastReceiver? = null
    private var playbackSpeedReceiver: BroadcastReceiver? = null

    private val audioNoisyFilter = IntentFilter(AudioManager.ACTION_AUDIO_BECOMING_NOISY)
    private val audioSpeedFilter = IntentFilter(ACTION_CHANGE_SPEED)

    override fun onCreate() {
        super.onCreate()

        preferenceApplier = PreferenceApplier(this)
        notificationManager = NotificationManagerCompat.from(this)
        notificationFactory = NotificationFactory(this) { mediaSession }

        player = ExoPlayer.Builder(this).build().apply {
            repeatMode = Player.REPEAT_MODE_ONE
            addListener(object : Player.Listener {
                override fun onIsPlayingChanged(isPlaying: Boolean) {
                    updateNotification()
                    if (isPlaying) registerReceivers() else unregisterReceivers()
                }
            })
        }

        mediaSession = MediaSession.Builder(this, player)
            .setCallback(MediaSessionCallback())
            .build()
    }

    override fun onGetSession(controllerInfo: MediaSession.ControllerInfo): MediaSession = mediaSession

    override fun onTaskRemoved(rootIntent: Intent?) {
        unregisterReceivers()
        player.stop()
        player.clearMediaItems()
        notificationManager.cancel(NotificationFactory.NOTIFICATION_ID)
        stopSelf()
        super.onTaskRemoved(rootIntent)
    }

    override fun onDestroy() {
        unregisterReceivers()
        notificationManager.cancel(NotificationFactory.NOTIFICATION_ID)
        mediaSession.release()
        player.release()
        super.onDestroy()
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        when (intent?.action) {
            NotificationFactory.ACTION_PLAY -> player.play()
            NotificationFactory.ACTION_PAUSE -> player.pause()
            NotificationFactory.ACTION_SKIP_TO_NEXT -> player.seekToNext()
            NotificationFactory.ACTION_SKIP_TO_PREVIOUS -> player.seekToPrevious()
            NotificationFactory.ACTION_STOP -> {
                player.stop()
                stopForeground(STOP_FOREGROUND_REMOVE)
                stopSelf()
            }
        }
        return super.onStartCommand(intent, flags, startId)
    }

    private fun updateNotification() {
        val notification = notificationFactory() ?: return
        if (ActivityCompat.checkSelfPermission(this, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED) return

        if (player.isPlaying) {
            notificationManager.notify(NotificationFactory.NOTIFICATION_ID, notification)
        }
    }

    private fun registerReceivers() {
        initializeReceiversIfNeed()
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            registerReceiver(audioNoisyReceiver, audioNoisyFilter, Context.RECEIVER_NOT_EXPORTED)
            registerReceiver(playbackSpeedReceiver, audioSpeedFilter, Context.RECEIVER_NOT_EXPORTED)
        } else {
            registerReceiver(audioNoisyReceiver, audioNoisyFilter)
            registerReceiver(playbackSpeedReceiver, audioSpeedFilter)
        }
    }

    private fun initializeReceiversIfNeed() {
        if (audioNoisyReceiver == null) {
            audioNoisyReceiver = object : BroadcastReceiver() {
                override fun onReceive(context: Context, intent: Intent) {
                    player.pause()
                }
            }
        }
        if (playbackSpeedReceiver == null) {
            playbackSpeedReceiver = object : BroadcastReceiver() {
                override fun onReceive(context: Context, intent: Intent) {
                    val speed = intent.getFloatExtra(KEY_EXTRA_SPEED, 1f)
                    player.playbackParameters = PlaybackParameters(speed)
                }
            }
        }
    }

    private fun unregisterReceivers() {
        try {
            audioNoisyReceiver?.let { unregisterReceiver(it) }
            playbackSpeedReceiver?.let { unregisterReceiver(it) }
        } catch (e: IllegalArgumentException) {
            Timber.w(e)
        }
        audioNoisyReceiver = null
        playbackSpeedReceiver = null
    }

    private inner class MediaSessionCallback : MediaSession.Callback {
        override fun onConnect(
            session: MediaSession,
            controller: MediaSession.ControllerInfo
        ): MediaSession.ConnectionResult {
            val sessionCommands = MediaSession.ConnectionResult.DEFAULT_SESSION_COMMANDS.buildUpon()
                .add(SessionCommand(CUSTOM_COMMAND_SPEED_CHANGE, Bundle.EMPTY))
                .build()

            return MediaSession.ConnectionResult.AcceptedResultBuilder(session)
                .setAvailableSessionCommands(sessionCommands)
                .build()
        }

        override fun onCustomCommand(
            session: MediaSession,
            controller: MediaSession.ControllerInfo,
            customCommand: SessionCommand,
            args: Bundle
        ): ListenableFuture<SessionResult> {
            return when (customCommand.customAction) {
                CUSTOM_COMMAND_SPEED_CHANGE -> {
                    val speed = args.getFloat(KEY_EXTRA_SPEED, 1f)
                    player.playbackParameters = PlaybackParameters(speed)
                    Futures.immediateFuture(SessionResult(SessionResult.RESULT_SUCCESS))
                }
                else -> Futures.immediateFuture(SessionResult(SessionError.ERROR_NOT_SUPPORTED))
            }
        }

        override fun onAddMediaItems(
            mediaSession: MediaSession,
            controller: MediaSession.ControllerInfo,
            mediaItems: MutableList<MediaItem>
        ): ListenableFuture<MutableList<MediaItem>> {
            return Futures.immediateFuture(mediaItems)
        }

        override fun onSetMediaItems(
            mediaSession: MediaSession,
            controller: MediaSession.ControllerInfo,
            mediaItems: List<MediaItem>,
            startIndex: Int,
            startPositionMs: Long
        ): ListenableFuture<MediaSession.MediaItemsWithStartPosition> {
            if (mediaItems.isNotEmpty()) {
                player.setMediaItem(mediaItems[0])
                player.prepare()
                player.playWhenReady = true
            }
            return Futures.immediateFuture(
                MediaSession.MediaItemsWithStartPosition(mediaItems, startIndex, startPositionMs)
            )
        }

        /*override fun onPlaybackResumption(
            session: MediaSession,
            controller: MediaSession.ControllerInfo
        ): ListenableFuture<MediaSession.MediaItemsWithStartPosition> {
            val currentItems = (0 until player.mediaItemCount).map { player.getMediaItemAt(it) }
            val startIndex = if (currentItems.isNotEmpty()) player.currentMediaItemIndex else C.INDEX_UNSET
            val startPositionMs = player.currentPosition

            return Futures.immediateFuture(
                MediaSession.MediaItemsWithStartPosition(currentItems, startIndex, startPositionMs)
            )
        }*/
    }

    companion object {
        private const val ACTION_CHANGE_SPEED = "jp.toastkid.media.audio.speed"
        private const val CUSTOM_COMMAND_SPEED_CHANGE = "jp.toastkid.media.audio.speed_change"
        private const val KEY_EXTRA_SPEED = "speed"

        fun makeSpeedIntent(speed: Float) = Intent(ACTION_CHANGE_SPEED).also {
            it.putExtra(KEY_EXTRA_SPEED, speed)
        }
    }
}