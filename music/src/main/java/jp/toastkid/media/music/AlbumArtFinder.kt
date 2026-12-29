/*
 * Copyright (c) 2019 toastkidjp.
 * All rights reserved. This program and the accompanying materials
 * are made available under the terms of the Eclipse Public License v1.0
 * which accompany this distribution.
 * The Eclipse Public License is available at http://www.eclipse.org/legal/epl-v10.html.
 */
package jp.toastkid.media.music

import android.content.ContentResolver
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.media.MediaMetadataRetriever
import android.net.Uri
import timber.log.Timber

/**
 * @author toastkidjp
 */
class AlbumArtFinder(private val contentResolver: ContentResolver) {

    operator fun invoke(mediaUri: Uri): Bitmap? {
        val retriever = MediaMetadataRetriever()
        return try {
            retriever.setDataSource(contentResolver.openFileDescriptor(mediaUri, "r")?.fileDescriptor)
            val art = retriever.embeddedPicture
            art?.let { BitmapFactory.decodeByteArray(it, 0, it.size) }
        } catch (e: Exception) {
            Timber.w(e)
            null
        } finally {
            try {
                retriever.release()
            } catch (e: Exception) {
                Timber.w(e)
            }
        }
    }

}