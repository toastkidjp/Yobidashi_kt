/*
 * Copyright (c) 2019 toastkidjp.
 * All rights reserved. This program and the accompanying materials
 * are made available under the terms of the Eclipse Public License v1.0
 * which accompany this distribution.
 * The Eclipse Public License is available at http://www.eclipse.org/legal/epl-v10.html.
 */
package jp.toastkid.media.music

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.media.AudioManager
import android.os.Build
import androidx.media3.common.MediaItem
import androidx.media3.common.PlaybackException
import androidx.media3.common.PlaybackParameters
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.session.MediaSession
import androidx.media3.session.MediaSessionService
import com.google.common.util.concurrent.Futures
import com.google.common.util.concurrent.ListenableFuture
import jp.toastkid.lib.preference.PreferenceApplier
import jp.toastkid.media.music.notification.NotificationFactory
import timber.log.Timber

@UnstableApi
class MediaPlayerService : MediaSessionService() {

    private lateinit var player: ExoPlayer
    private lateinit var mediaSession: MediaSession
    private lateinit var preferenceApplier: PreferenceApplier
    private lateinit var notificationFactory: NotificationFactory

    private var audioNoisyReceiver: BroadcastReceiver? = null
    private var playbackSpeedReceiver: BroadcastReceiver? = null

    private val audioNoisyFilter = IntentFilter(AudioManager.ACTION_AUDIO_BECOMING_NOISY)
    private val audioSpeedFilter = IntentFilter(ACTION_CHANGE_SPEED)

    override fun onCreate() {
        super.onCreate()

        preferenceApplier = PreferenceApplier(this)
        notificationFactory = NotificationFactory(this) { mediaSession }

        player = ExoPlayer.Builder(this)
            .setAudioAttributes(
                androidx.media3.common.AudioAttributes.DEFAULT,
                false
            )
            .build().apply {
                repeatMode = Player.REPEAT_MODE_OFF
                addListener(object : Player.Listener {
                    override fun onIsPlayingChanged(isPlaying: Boolean) {
                        if (isPlaying) registerReceivers() else unregisterReceivers()
                    }

                    override fun onPlaybackStateChanged(state: Int) {
                        if (state == Player.STATE_ENDED && mediaItemCount > 0) {
                            val nextIndex = currentMediaItemIndex + 1
                            if (nextIndex < mediaItemCount) {
                                seekTo(nextIndex, 0)
                                playWhenReady = true
                            }
                        }
                    }

                    override fun onPlayerError(error: PlaybackException) {
                        if (mediaItemCount > 0) {
                            val nextIndex = currentMediaItemIndex + 1
                            if (nextIndex < mediaItemCount) {
                                seekTo(nextIndex, 0)
                                playWhenReady = true
                            }
                        }
                    }
                })
            }

        mediaSession = MediaSession.Builder(this, player)
            .setCallback(MediaSessionCallback())
            .build()
    }

    override fun onGetSession(controllerInfo: MediaSession.ControllerInfo): MediaSession = mediaSession

    override fun onTaskRemoved(rootIntent: Intent?) {
        if (!isPlaybackOngoing()) {
            unregisterReceivers()
            pauseAllPlayersAndStopSelf()
        }
    }

    override fun onDestroy() {
        unregisterReceivers()
        mediaSession.release()
        player.release()
        super.onDestroy()
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        notificationFactory()?.let {
            startForeground(NotificationFactory.NOTIFICATION_ID, it)
        }

        if (intent?.action == ACTION_PLAY_MEDIA) {
            val mediaUri = intent.getStringExtra("media_uri")
            if (mediaUri != null) {
                val newItem = MediaItem.fromUri(mediaUri)
                if (player.mediaItemCount == 0) {
                    player.setMediaItem(newItem)
                    player.prepare()
                } else {
                    player.addMediaItem(newItem)
                }
                player.playWhenReady = true
            }
            onUpdateNotification(mediaSession, true)
        }

        return super.onStartCommand(intent, flags, startId)
    }

    private inner class MediaSessionCallback : MediaSession.Callback {

        override fun onSetMediaItems(
            mediaSession: MediaSession,
            controller: MediaSession.ControllerInfo,
            mediaItems: List<MediaItem>,
            startIndex: Int,
            startPositionMs: Long
        ): ListenableFuture<MediaSession.MediaItemsWithStartPosition> {
            player.setMediaItems(mediaItems, startIndex, startPositionMs)
            player.prepare()
            player.playWhenReady = true
            return Futures.immediateFuture(
                MediaSession.MediaItemsWithStartPosition(mediaItems, startIndex, startPositionMs)
            )
        }
    }

    private fun registerReceivers() {
        initializeReceiversIfNeed()
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            registerReceiver(audioNoisyReceiver, audioNoisyFilter, RECEIVER_NOT_EXPORTED)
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
                    player.playWhenReady = false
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

    companion object {
        private const val ACTION_CHANGE_SPEED = "jp.toastkid.media.audio.speed"
        private const val CUSTOM_COMMAND_SPEED_CHANGE = "jp.toastkid.media.audio.speed_change"
        private const val KEY_EXTRA_SPEED = "speed"

        const val ACTION_PLAY_MEDIA = "jp.toastkid.media.PLAY_MEDIA"
        const val ACTION_PAUSE = "jp.toastkid.media.PAUSE"
        const val ACTION_PLAY = "jp.toastkid.media.PLAY"
        const val ACTION_STOP = "jp.toastkid.media.STOP"

        fun makeSpeedIntent(speed: Float) = Intent(ACTION_CHANGE_SPEED).also {
            it.putExtra(KEY_EXTRA_SPEED, speed)
        }

        fun makePauseIntent(context: Context): Intent {
            return Intent(context, MediaPlayerService::class.java).apply {
                action = ACTION_PAUSE
            }
        }

        fun makePlayIntent(context: Context): Intent {
            return Intent(context, MediaPlayerService::class.java).apply {
                action = ACTION_PLAY
            }
        }

        fun makeStopIntent(context: Context): Intent {
            return Intent(context, MediaPlayerService::class.java).apply {
                action = ACTION_STOP
            }
        }
    }
}