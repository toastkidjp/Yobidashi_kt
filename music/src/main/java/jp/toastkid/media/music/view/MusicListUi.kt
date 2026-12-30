/*
 * Copyright (c) 2022 toastkidjp.
 * All rights reserved. This program and the accompanying materials
 * are made available under the terms of the Eclipse Public License v1.0
 * which accompany this distribution.
 * The Eclipse Public License is available at http://www.eclipse.org/legal/epl-v10.html.
 */

package jp.toastkid.media.music.view

import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.media.MediaMetadataRetriever
import android.net.Uri
import androidx.activity.ComponentActivity
import androidx.activity.compose.LocalActivity
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshots.SnapshotStateList
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import androidx.core.net.toUri
import androidx.lifecycle.ViewModelProvider
import androidx.media3.common.MediaItem
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import androidx.media3.session.MediaController
import androidx.media3.session.SessionToken
import jp.toastkid.lib.ContentViewModel
import jp.toastkid.media.R
import jp.toastkid.media.music.MediaPlayerService
import jp.toastkid.media.music.MusicFileFinder
import jp.toastkid.media.music.popup.MediaPlayerPopupViewModel
import jp.toastkid.media.music.popup.playback.speed.PlayingSpeed
import jp.toastkid.ui.image.EfficientImage
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

@androidx.annotation.OptIn(UnstableApi::class)
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun MusicListUi() {
    val activity = LocalActivity.current as? ComponentActivity ?: return
    val context = LocalContext.current
    val mediaPlayerPopupViewModel = remember { MediaPlayerPopupViewModel() }
    val coroutineScope = rememberCoroutineScope()
    var mediaController by remember { mutableStateOf<MediaController?>(null) }

    DisposableEffect(Unit) {
        val sessionToken = SessionToken(context, ComponentName(context, MediaPlayerService::class.java))
        val controllerFuture = MediaController.Builder(context, sessionToken).buildAsync()

        controllerFuture.addListener({
            val controller = controllerFuture.get()
            mediaController = controller

            controller.addListener(object : Player.Listener {
                override fun onIsPlayingChanged(isPlaying: Boolean) {
                    mediaPlayerPopupViewModel.playing = isPlaying
                }

                override fun onMediaItemTransition(mediaItem: MediaItem?, reason: Int) {
                    if (reason == Player.MEDIA_ITEM_TRANSITION_REASON_PLAYLIST_CHANGED) return
                    mediaPlayerPopupViewModel.current.value = mediaItem
                }
            })

            coroutineScope.launch(Dispatchers.IO) {
                val musics = MusicFileFinder(context.contentResolver).invoke(context)
                withContext(Dispatchers.Main) {
                    mediaPlayerPopupViewModel.nextMusics(musics)
                }
            }

        }, ContextCompat.getMainExecutor(context))

        onDispose {
            MediaController.releaseFuture(controllerFuture)
            mediaController = null
        }
    }

    val state = rememberModalBottomSheetState()

    ModalBottomSheet(
        sheetState = state,
        onDismissRequest = {
            ViewModelProvider(activity).get(ContentViewModel::class.java).switchMusicListUi()
        },
        tonalElevation = 1.dp,
        containerColor = MaterialTheme.colorScheme.primary,
    ) {
        MusicList(
            onClickItem = { item ->
                playWithQueueViaService(context, mediaController, item, mediaPlayerPopupViewModel)
            },
            onClickLyrics = {
                ViewModelProvider(activity)
                    .get(ContentViewModel::class.java)
                    .open("https://www.google.com/search?q=$it Lyrics".toUri())
            },
            previous = {
                mediaController?.let { controller ->
                    if (controller.hasPreviousMediaItem()) {
                        controller.seekToPreviousMediaItem()
                    } else {
                        controller.seekTo(controller.mediaItemCount - 1, 0)
                    }
                }
            },
            next = {
                mediaController?.let { controller ->
                    if (controller.hasNextMediaItem()) {
                        controller.seekToNextMediaItem()
                    } else {
                        controller.seekTo(0, 0)
                    }
                }
            },
            stop = {
                val intent = MediaPlayerService.makeStopIntent(context)
                ContextCompat.startForegroundService(context, intent)
                mediaPlayerPopupViewModel.playing = false
                mediaPlayerPopupViewModel.current.value = null
            },
            switchState = {
                mediaController?.let { controller ->
                    if (controller.isPlaying) {
                        val intent = MediaPlayerService.makePauseIntent(context)
                        ContextCompat.startForegroundService(context, intent)
                    } else {
                        val intent = MediaPlayerService.makePlayIntent(context)
                        ContextCompat.startForegroundService(context, intent)
                    }
                }
            },
            shuffle = {
                val random = mediaPlayerPopupViewModel.musics.random()
                playWithQueueViaService(context, mediaController, random, mediaPlayerPopupViewModel)
            },
            close = {
                coroutineScope.launch {
                    state.hide()
                    ViewModelProvider(activity).get(ContentViewModel::class.java).switchMusicListUi()
                }
            },
            mediaItems = mediaPlayerPopupViewModel.musics,
            playing = mediaPlayerPopupViewModel.playing
        )
    }
}

@androidx.annotation.OptIn(UnstableApi::class)
@Composable
internal fun MusicList(
    onClickItem: (MediaItem) -> Unit,
    onClickLyrics: (String) -> Unit,
    previous: () -> Unit,
    next: () -> Unit,
    stop: () -> Unit,
    switchState: () -> Unit,
    shuffle: () -> Unit,
    close: () -> Unit,
    mediaItems: SnapshotStateList<MediaItem>,
    playing: Boolean
) {
    val context = LocalContext.current
    var expanded by remember { mutableStateOf(false) }
    var currentSpeed by remember { mutableIntStateOf(PlayingSpeed.getDefault().textId) }

    Column {
        val primaryColor = MaterialTheme.colorScheme.primary
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier
                .fillMaxWidth()
                .height(52.dp)
                .drawBehind { drawRect(primaryColor) }
        ) {
            Icon(
                painterResource(id = R.drawable.ic_stop),
                contentDescription = stringResource(id = R.string.action_stop),
                tint = MaterialTheme.colorScheme.onPrimary,
                modifier = Modifier
                    .width(44.dp)
                    .fillMaxHeight()
                    .clickable(onClick = stop)
            )
            Icon(
                painterResource(R.drawable.ic_previous_media),
                contentDescription = stringResource(id = R.string.action_skip_to_previous),
                tint = MaterialTheme.colorScheme.onPrimary,
                modifier = Modifier
                    .width(44.dp)
                    .fillMaxHeight()
                    .clickable(onClick = previous)
            )
            Icon(
                painterResource(if (playing) R.drawable.ic_pause else R.drawable.ic_play_media),
                contentDescription = stringResource(id = if (playing) R.string.action_pause else R.string.action_play),
                tint = MaterialTheme.colorScheme.onPrimary,
                modifier = Modifier
                    .width(44.dp)
                    .fillMaxHeight()
                    .clickable(onClick = switchState)
            )
            Icon(
                painterResource(R.drawable.ic_next_media),
                contentDescription = stringResource(id = R.string.action_skip_to_next),
                tint = MaterialTheme.colorScheme.onPrimary,
                modifier = Modifier
                    .width(44.dp)
                    .fillMaxHeight()
                    .clickable(onClick = next)
            )
            Icon(
                painterResource(R.drawable.ic_shuffle),
                contentDescription = stringResource(id = R.string.action_shuffle),
                tint = MaterialTheme.colorScheme.onPrimary,
                modifier = Modifier
                    .width(44.dp)
                    .fillMaxHeight()
                    .clickable(onClick = shuffle)
            )

            Box(
                modifier = Modifier
                    .width(88.dp)
                    .fillMaxHeight()
                    .padding(8.dp)
                    .clickable { expanded = true }
            ) {
                Text(
                    text = stringResource(id = currentSpeed),
                    style = TextStyle(MaterialTheme.colorScheme.onPrimary, fontWeight = FontWeight.Bold),
                    fontSize = 20.sp,
                    modifier = Modifier.align(Alignment.Center)
                )
                DropdownMenu(
                    expanded = expanded,
                    onDismissRequest = { expanded = false }
                ) {
                    val values = PlayingSpeed.entries
                    values.forEachIndexed { index, _ ->
                        DropdownMenuItem(
                            text = {
                                Text(
                                    stringResource(id = values[index].textId),
                                    fontSize = 20.sp
                                )
                            },
                            onClick = {
                                currentSpeed = values[index].textId
                                context.sendBroadcast(MediaPlayerService.makeSpeedIntent(values[index].speed))
                                expanded = false
                            }
                        )
                    }
                }
            }

            Icon(
                painterResource(id = jp.toastkid.lib.R.drawable.ic_close),
                contentDescription = stringResource(id = jp.toastkid.lib.R.string.close),
                tint = MaterialTheme.colorScheme.onPrimary,
                modifier = Modifier
                    .width(44.dp)
                    .fillMaxHeight()
                    .clickable(onClick = close)
            )
        }

        LazyColumn {
            items(mediaItems, { it.mediaId }) { music ->
                Surface(
                    shadowElevation = 4.dp,
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(start = 8.dp, end = 8.dp, top = 2.dp, bottom = 2.dp)
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier
                            .clickable { onClickItem(music) }
                            .padding(4.dp)
                    ) {
                        val artwork = rememberArtworkBitmap(music)

                        EfficientImage(
                            artwork,
                            contentDescription = "TODO",
                            contentScale = ContentScale.FillBounds,
                            alignment = Alignment.Center,
                            placeholder = painterResource(id = R.drawable.ic_music),
                            modifier = Modifier
                                .size(44.dp)
                                .fillMaxHeight()
                                .padding(end = 4.dp)
                        )
                        Column(
                            modifier = Modifier
                                .weight(1f)
                                .fillMaxHeight()
                        ) {
                            Text(
                                text = music.mediaMetadata.title?.toString() ?: "",
                                fontSize = 18.sp,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                text = music.mediaMetadata.artist?.toString() ?: "",
                                fontSize = 12.sp,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                        Icon(
                            painterResource(id = R.drawable.ic_lyrics),
                            contentDescription = "TODO",
                            tint = MaterialTheme.colorScheme.onPrimary,
                            modifier = Modifier
                                .width(36.dp)
                                .fillMaxHeight()
                                .clickable {
                                    onClickLyrics(music.mediaMetadata.title?.toString() ?: "")
                                }
                        )
                    }
                }
            }
        }
    }
}

@androidx.annotation.OptIn(UnstableApi::class)
private fun playWithQueueViaService(
    context: Context,
    controller: MediaController?,
    mediaItem: MediaItem,
    viewModel: MediaPlayerPopupViewModel
) {
    controller ?: return
    val uri = mediaItem.localConfiguration?.uri
    if (uri == null || uri == Uri.EMPTY) return

    val exists = viewModel.musics.any { it.mediaId == mediaItem.mediaId }
    if (!exists) return

    val targetIndex = viewModel.musics.indexOfFirst { it.mediaId == mediaItem.mediaId }
    if (targetIndex == -1) return

    val serviceIntent = Intent(context, MediaPlayerService::class.java)
    ContextCompat.startForegroundService(context, serviceIntent)

    if (controller.playbackState == Player.STATE_IDLE || controller.mediaItemCount == 0) {
        val queue = viewModel.musics.toList()
        controller.setMediaItems(queue, targetIndex, 0)
        controller.prepare()
        controller.play()
    } else {
        val idxInPlayer = (0 until controller.mediaItemCount).find { i ->
            controller.getMediaItemAt(i).mediaId == mediaItem.mediaId
        }
        if (idxInPlayer != null) {
            controller.seekTo(idxInPlayer, 0)
            controller.play()
        } else {
            controller.addMediaItem(mediaItem)
            controller.seekTo(controller.mediaItemCount - 1, 0)
            controller.play()
        }
    }
    viewModel.current.value = mediaItem
}


@Composable
fun rememberArtworkBitmap(mediaItem: MediaItem): Bitmap? {
    val context = LocalContext.current
    var bitmap by remember(mediaItem.mediaId) { mutableStateOf<Bitmap?>(null) }

    LaunchedEffect(mediaItem.mediaId) {
        withContext(Dispatchers.IO) {
            val uri = mediaItem.localConfiguration?.uri ?: return@withContext
            val retriever = MediaMetadataRetriever()
            try {
                retriever.setDataSource(context, uri)
                retriever.embeddedPicture?.let {
                    bitmap = BitmapFactory.decodeByteArray(it, 0, it.size)
                }
            } catch (_: Exception) {
            } finally {
                try { retriever.release() } catch (_: Exception) {}
            }
        }
    }
    return bitmap
}