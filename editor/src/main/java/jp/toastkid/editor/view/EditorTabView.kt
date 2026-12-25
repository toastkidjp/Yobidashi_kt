/*
 * Copyright (c) 2024 toastkidjp.
 * All rights reserved. This program and the accompanying materials
 * are made available under the terms of the Eclipse Public License v1.0
 * which accompany this distribution.
 * The Eclipse Public License is available at http://www.eclipse.org/legal/epl-v10.html.
 */

package jp.toastkid.editor.view

import android.app.Activity
import android.content.Intent
import android.net.Uri
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.LocalActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.ActivityResultLauncher
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.viewmodel.compose.viewModel
import jp.toastkid.editor.R
import jp.toastkid.editor.load.LoadFromStorageDialogUi
import jp.toastkid.editor.load.StorageFilesFinder
import jp.toastkid.editor.usecase.FileActionUseCase
import jp.toastkid.editor.view.component.Editor
import jp.toastkid.editor.view.component.EditorMenuItem
import jp.toastkid.lib.ContentViewModel
import jp.toastkid.lib.clip.Clipboard
import jp.toastkid.lib.intent.GetContentIntentFactory
import jp.toastkid.lib.intent.ShareIntentFactory
import jp.toastkid.lib.preference.PreferenceApplier
import jp.toastkid.lib.viewmodel.event.content.ShareEvent
import jp.toastkid.lib.viewmodel.event.content.ToBottomEvent
import jp.toastkid.lib.viewmodel.event.content.ToTopEvent
import jp.toastkid.lib.viewmodel.event.finder.FindInPageEvent
import jp.toastkid.ui.dialog.ConfirmDialog
import jp.toastkid.ui.dialog.DestructiveChangeConfirmDialog
import jp.toastkid.ui.dialog.InputFileNameDialogUi
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.debounce
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.filter
import kotlinx.coroutines.flow.flowOn
import java.io.File
import kotlin.math.min

@Composable
fun EditorTabView(path: String?, initialScrolled: Int, modifier: Modifier) {
    val context = LocalActivity.current as? ComponentActivity ?: return

    val contentViewModel = viewModel(ContentViewModel::class.java, context)

    val viewModel = remember(path) { EditorTabViewModel() }

    val coroutineScope = rememberCoroutineScope()

    val fileActionUseCase = remember {
        FileActionUseCase(
            context,
            contentViewModel,
            mutableStateOf(path ?: ""),
            { viewModel.content().text.toString() },
            {
                viewModel.clearText()
                viewModel.content().edit {
                    append(it)
                    selection = TextRange(min(initialScrolled, length))
                }
            },
            { contentViewModel.saveEditorTab(it, viewModel.content().selection.start) },
            viewModel::setLastSaved
        )
    }

    LaunchedEffect(key1 = LocalLifecycleOwner.current, block = {
        contentViewModel.event.collect {
            when (it) {
                is ToTopEvent -> viewModel.scrollToTop()
                is ToBottomEvent -> viewModel.scrollToBottom()
                is ShareEvent -> {
                    val title =
                        if (path?.contains("/") == true) path.substring(path.lastIndexOf("/") + 1)
                        else path
                    val content = viewModel.content().text.toString()
                    if (content.isEmpty()) {
                        contentViewModel.snackShort(R.string.error_content_is_empty)
                        return@collect
                    }
                    context.startActivity(ShareIntentFactory().invoke(content, title))
                }
                is FindInPageEvent -> {
                    if (it.upward) {
                        viewModel.findUp(it.word)
                    } else {
                        viewModel.findDown(it.word)
                    }
                }
                else -> Unit
            }
        }
    })

    LaunchedEffect(key1 = Unit, block = {
        viewModel.setPreference(PreferenceApplier(context))

        contentViewModel.clearOptionMenus()
        contentViewModel.showAppBar(coroutineScope)

        contentViewModel.replaceAppBarContent {
            AppBarContent(
                viewModel::lastSaved,
                viewModel::contentLength,
                { fileActionUseCase.save(viewModel::openInputFileNameDialog) },
                viewModel::openConfirmDialog,
                viewModel::openInputFileNameDialog,
                viewModel::openLoadFromStorageDialog,
                fileActionUseCase,
                contentViewModel.tabCount.value,
                contentViewModel::switchTabList,
                contentViewModel::openNewTab
            )
        }
    })

    Editor(viewModel)

    if (viewModel.isOpenExitDialog()) {
        ConfirmDialog(
            stringResource(jp.toastkid.lib.R.string.confirmation),
            stringResource(jp.toastkid.lib.R.string.message_confirm_exit),
            onDismissRequest = viewModel::closeExitDialog,
            onClickOk = context::finish
        )
    }

    BackHandler {
        viewModel.openExitDialog()
    }

    LaunchedEffect(Unit) {
        snapshotFlow { viewModel.verticalScrollState().value }
            .collect { _ ->
                viewModel.adjustLineNumberState()
            }
    }

    LaunchedEffect(viewModel.content()) {
        snapshotFlow(viewModel::calculateConversionTrigger)
            .distinctUntilChanged()
            .filter { it.third }
            .debounce(100)
            .flowOn(Dispatchers.Default)
            .collect { _ ->
                viewModel.applyStyle()
            }
    }

    val localLifecycle = LocalLifecycleOwner.current.lifecycle

    DisposableEffect(key1 = path) {
        fileActionUseCase.readCurrentFile()
        viewModel.initialScroll(coroutineScope)

        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_PAUSE) {
                fileActionUseCase.save(viewModel::openInputFileNameDialog, false)
            }
        }

        localLifecycle.addObserver(observer)

        onDispose {
            fileActionUseCase.save(viewModel::openInputFileNameDialog, false)
            contentViewModel.saveEditorTab(File(path), viewModel.content().selection.start)
            localLifecycle.removeObserver(observer)
            viewModel.dispose()
        }
    }

    if (viewModel.isOpenConfirmDialog()) {
        DestructiveChangeConfirmDialog(
            titleId = R.string.title_clear_text,
            onDismissRequest = viewModel::closeConfirmDialog,
            onClickOk = viewModel::clearText
        )
    }

    if (viewModel.isOpenLoadFromStorageDialog()) {
        LoadFromStorageDialogUi(
            files = StorageFilesFinder().invoke(context),
            onDismissRequest = viewModel::closeLoadFromStorageDialog,
            onSelect = { fileActionUseCase.readFromFileUri(Uri.fromFile(it)) }
        )
    }

    if (viewModel.isOpenInputFileNameDialog()) {
        InputFileNameDialogUi(
            onCommit = { fileActionUseCase.makeNewFileWithName(it, viewModel::openInputFileNameDialog) },
            onDismissRequest = viewModel::closeInputFileNameDialog
        )
    }
}

@Composable
private fun AppBarContent(
    lastSavedProvider: () -> CharSequence,
    contentLengthProvider: () -> Int,
    saveFile: () -> Unit,
    openConfirmDialog: () -> Unit,
    openInputFileNameDialog: () -> Unit,
    openLoadFromStorageDialog: () -> Unit,
    fileActionUseCase: FileActionUseCase,
    tabCount: Int,
    switchTabList: () -> Unit,
    openNewTab: () -> Unit
) {
    val loadAs: ActivityResultLauncher<Intent> =
        rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) {
            if (it.resultCode != Activity.RESULT_OK) {
                return@rememberLauncherForActivityResult
            }

            it.data?.data?.let { uri ->
                fileActionUseCase.readFromFileUri(uri)
                openInputFileNameDialog()
            }
        }

    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier
            .height(72.dp)
            .fillMaxWidth()
            .horizontalScroll(rememberScrollState())
    ) {
        EditorMenuItem(jp.toastkid.lib.R.string.load, R.drawable.ic_load, {
            loadAs.launch(GetContentIntentFactory()("text/plain"))
        })

        EditorMenuItem(
            jp.toastkid.lib.R.string.save,
            R.drawable.ic_save, saveFile
        )

        EditorMenuItem(
            R.string.save_as, R.drawable.ic_save_as,
            openInputFileNameDialog
        )

        Box(
            contentAlignment = Alignment.Center,
            modifier = Modifier
                .width(60.dp)
                .fillMaxHeight()
                .combinedClickable(
                    true,
                    onClick = switchTabList,
                    onLongClick = openNewTab
                )
        ) {
            Image(
                painterResource(jp.toastkid.lib.R.drawable.ic_tab),
                contentDescription = stringResource(id = jp.toastkid.lib.R.string.tab_list),
                colorFilter = ColorFilter.tint(MaterialTheme.colorScheme.onPrimary, BlendMode.SrcIn),
                modifier = Modifier
                    .fillMaxWidth()
                    .fillMaxHeight()
                    .padding(12.dp)
            )
            Text(
                text = "$tabCount",
                color = MaterialTheme.colorScheme.onPrimary,
                fontSize = 12.sp,
                modifier = Modifier.padding(start = 2.dp, bottom = 2.dp)
            )
        }

        EditorMenuItem(
            R.string.load_from_storage,
            R.drawable.ic_load,
            openLoadFromStorageDialog
        )

        LastSaved(
            lastSavedProvider,
            Modifier
                .padding(start = 4.dp, end = 4.dp)
                .align(Alignment.CenterVertically)
        )

        ContentLength(
            contentLengthProvider,
            Modifier
                .padding(start = 4.dp, end = 4.dp)
                .align(Alignment.CenterVertically)
        )

        EditorMenuItem(jp.toastkid.lib.R.string.clear_all, jp.toastkid.lib.R.drawable.ic_clear_form, openConfirmDialog)
    }
}

@Composable
private fun LastSaved(lastSavedProvider: () -> CharSequence, modifier: Modifier) {
    val context = LocalContext.current
    val lastSaved = lastSavedProvider()
    val history = remember { mutableStateListOf<CharSequence>() }
    val open = remember { mutableStateOf(false) }
    Box {
        Text(
            text = stringResource(R.string.last_saved) + lastSaved,
            color = MaterialTheme.colorScheme.onPrimary,
            fontSize = 14.sp,
            maxLines = 2,
            modifier = modifier.clickable {
                open.value = true
            }
        )
        DropdownMenu(open.value, { open.value = false }) {
            history.forEach { item ->
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(item.toString())
                    Icon(
                        painterResource(jp.toastkid.lib.R.drawable.ic_clip),
                        contentDescription = stringResource(jp.toastkid.lib.R.string.clip),
                        tint = MaterialTheme.colorScheme.secondary,
                        modifier = Modifier.clickable {
                            Clipboard.clip(context, item.toString())
                        }.padding(horizontal = 4.dp)
                    )
                }
            }
        }
    }

    LaunchedEffect(lastSaved) {
        history.add(lastSaved)
    }
}

@Composable
private fun ContentLength(contentLengthProvider: () -> Int, modifier: Modifier) {
    Text(
        text = stringResource(jp.toastkid.lib.R.string.message_character_count, contentLengthProvider()),
        color = MaterialTheme.colorScheme.onPrimary,
        fontSize = 14.sp,
        maxLines = 2,
        modifier = modifier
    )
}
