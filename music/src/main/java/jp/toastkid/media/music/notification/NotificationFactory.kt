/*
 * Copyright (c) 2019 toastkidjp.
 * All rights reserved. This program and the accompanying materials
 * are made available under the terms of the Eclipse Public License v1.0
 * which accompany this distribution.
 * The Eclipse Public License is available at http://www.eclipse.org/legal/epl-v10.html.
 */
package jp.toastkid.media.music.notification

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.graphics.BitmapFactory
import android.os.Build
import androidx.annotation.OptIn
import androidx.annotation.RequiresApi
import androidx.core.app.NotificationCompat
import androidx.media3.common.util.UnstableApi
import androidx.media3.session.MediaSession
import androidx.media3.session.MediaStyleNotificationHelper
import jp.toastkid.lib.preference.PreferenceApplier
import jp.toastkid.media.R
import jp.toastkid.media.music.AlbumArtFinder
import jp.toastkid.media.music.MediaPlayerService
import java.io.ByteArrayInputStream

class NotificationFactory(
    private val context: Context,
    private val mediaSessionSupplier: () -> MediaSession
) {

    private val preferenceApplier = PreferenceApplier(context)

    private val albumArtFinder = AlbumArtFinder(context.contentResolver)

    private val previousAction = NotificationCompat.Action(
        R.drawable.ic_previous_media,
        context.getString(R.string.action_skip_to_previous),
        buildServicePendingIntent(ACTION_SKIP_TO_PREVIOUS)
    )

    private val playAction = NotificationCompat.Action(
        R.drawable.ic_play_media,
        context.getString(R.string.action_play),
        buildServicePendingIntent(ACTION_PLAY)
    )

    private val pauseAction = NotificationCompat.Action(
        R.drawable.ic_pause,
        context.getString(R.string.action_pause),
        buildServicePendingIntent(ACTION_PAUSE)
    )

    private val nextAction = NotificationCompat.Action(
        R.drawable.ic_next_media,
        context.getString(R.string.action_skip_to_next),
        buildServicePendingIntent(ACTION_SKIP_TO_NEXT)
    )

    @OptIn(UnstableApi::class)
    operator fun invoke(): Notification? {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            createNotificationChannel()
        }

        val mediaMetadata = mediaSessionSupplier().player.currentMediaItem?.mediaMetadata ?: return null

        val icon = mediaMetadata.artworkData?.let {
            ByteArrayInputStream(it).use {
                BitmapFactory.decodeStream(it)
            }
        }
        val notificationBuilder = NotificationCompat.Builder(context, CHANNEL_ID)
            .setStyle(
                MediaStyleNotificationHelper.MediaStyle(mediaSessionSupplier())
                    .setShowActionsInCompactView(0, 1, 2)
            )
            .setColor(preferenceApplier.color)
            .setSmallIcon(R.drawable.ic_music)
            .setLargeIcon(icon)
            .setContentTitle(mediaMetadata.title)
            .setContentText(mediaMetadata.artist)
            .setVisibility(NotificationCompat.VISIBILITY_PUBLIC)
            .setDeleteIntent(buildServicePendingIntent(ACTION_STOP))

        notificationBuilder.addAction(previousAction)
        notificationBuilder.addAction(if (isPlaying()) pauseAction else playAction)
        notificationBuilder.addAction(nextAction)
        return notificationBuilder.build()
    }

    private fun isPlaying() = mediaSessionSupplier().player.isPlaying

    @OptIn(UnstableApi::class)
    private fun buildServicePendingIntent(action: String): PendingIntent {
        val intent = Intent(context, MediaPlayerService::class.java).apply {
            this.action = action
        }
        return PendingIntent.getService(
            context,
            action.hashCode(),
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
    }

    @RequiresApi(Build.VERSION_CODES.O)
    private fun createNotificationChannel() {
        val manager = context.getSystemService(NotificationManager::class.java)
        if (manager?.getNotificationChannel(CHANNEL_ID) == null) {
            val channel = NotificationChannel(
                CHANNEL_ID,
                context.getString(R.string.title_audio_player),
                NotificationManager.IMPORTANCE_LOW
            ).apply {
                description = context.getString(R.string.title_audio_player)
            }
            manager?.createNotificationChannel(channel)
        }
    }

    companion object {
        private const val CHANNEL_ID = "music"

        const val ACTION_PLAY = "jp.toastkid.media.action.PLAY"
        const val ACTION_PAUSE = "jp.toastkid.media.action.PAUSE"
        const val ACTION_SKIP_TO_PREVIOUS = "jp.toastkid.media.action.SKIP_TO_PREVIOUS"
        const val ACTION_SKIP_TO_NEXT = "jp.toastkid.media.action.SKIP_TO_NEXT"
        const val ACTION_STOP = "jp.toastkid.media.action.STOP"

        const val NOTIFICATION_ID = 1665433
    }
}