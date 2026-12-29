/*
 * Copyright (c) 2019 toastkidjp.
 * All rights reserved. This program and the accompanying materials
 * are made available under the terms of the Eclipse Public License v1.0
 * which accompany this distribution.
 * The Eclipse Public License is available at http://www.eclipse.org/legal/epl-v10.html.
 */
package jp.toastkid.media.music.popup

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshots.SnapshotStateList
import androidx.media3.common.MediaItem

/**
 * @author toastkidjp
 */
class MediaPlayerPopupViewModel {

    private val _musics = mutableStateListOf<MediaItem>()

    val musics: SnapshotStateList<MediaItem> = _musics

    fun nextMusics(musics: List<MediaItem>) {
        _musics.clear()
        _musics.addAll(musics)
    }

    var playing by mutableStateOf(false)

    val current = mutableStateOf<MediaItem?>(null)

    fun previous(): MediaItem? {
        val currentIndex = _musics.indexOf(current.value)
        if (currentIndex == -1) {
            return null
        }

        return _musics[calculateCorrectIndex(currentIndex - 1)]
    }

    fun next(): MediaItem? {
        val currentIndex = _musics.indexOf(current.value)
        if (currentIndex == -1) {
            return null
        }

        return _musics[calculateCorrectIndex(currentIndex + 1)]
    }

    private fun calculateCorrectIndex(candidateIndex: Int) =
        when {
            candidateIndex < 0 -> _musics.size - 1
            _musics.size <= candidateIndex -> 0
            else -> candidateIndex
        }

}