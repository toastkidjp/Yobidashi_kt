package jp.toastkid.editor.view.quick

import android.content.Context
import androidx.activity.ComponentActivity
import androidx.activity.compose.LocalActivity
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.visible
import androidx.compose.foundation.text.input.setTextAndPlaceCursorAtEnd
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import jp.toastkid.editor.R
import jp.toastkid.editor.view.EditorTabViewModel
import jp.toastkid.editor.view.component.Editor
import jp.toastkid.editor.view.component.EditorMenuItem
import jp.toastkid.lib.ContentViewModel
import jp.toastkid.lib.clip.Clipboard
import jp.toastkid.lib.intent.ShareIntentFactory
import jp.toastkid.lib.preference.PreferenceApplier
import jp.toastkid.ui.dialog.DestructiveChangeConfirmDialog
import kotlinx.coroutines.delay
import java.io.File
import kotlin.time.Duration.Companion.milliseconds

@Composable
fun QuickMemoView(modifier: Modifier = Modifier) {
    val viewModel = remember { EditorTabViewModel() }
    val context = LocalActivity.current as? ComponentActivity ?: return
    val contentViewModel = viewModel(ContentViewModel::class.java, context)

    Surface(
        shadowElevation = 4.dp,
        modifier = modifier.height(viewModel.height().collectAsStateWithLifecycle().value.dp)
    ) {
        Box {
            Editor(viewModel, modifier)

            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier
                    .height(40.dp)
                    .align(Alignment.BottomCenter)
                    .visible(viewModel.isMenuVisible().collectAsStateWithLifecycle().value)
            ) {
                EditorMenuItem(jp.toastkid.lib.R.string.clip, jp.toastkid.lib.R.drawable.ic_clip, {
                    Clipboard.clip(context, viewModel.content().text.toString())
                })

                EditorMenuItem(jp.toastkid.lib.R.string.share, jp.toastkid.lib.R.drawable.ic_share, {
                    context.startActivity(ShareIntentFactory().invoke(viewModel.content().text.toString()))
                })

                EditorMenuItem(jp.toastkid.lib.R.string.clear_all, jp.toastkid.lib.R.drawable.ic_clear_form, viewModel::openConfirmDialog)

                Box {
                    EditorMenuItem(R.string.label_height_menu_quick_memo, R.drawable.ic_height, viewModel::openHeightChooser)

                    DropdownMenu(viewModel.isOpenHeightChooser().collectAsStateWithLifecycle().value, viewModel::hideHeightChooser) {
                        viewModel.presetHeights().forEach {
                            DropdownMenuItem(
                                {
                                    Text("${it}dp")
                                },
                                {
                                    viewModel.setHeight(it)
                                    viewModel.hideHeightChooser()
                                }
                            )
                        }
                    }
                }

                EditorMenuItem(jp.toastkid.lib.R.string.close, jp.toastkid.lib.R.drawable.ic_close, {
                    contentViewModel.switchQuickMemo()
                })
            }

            if (viewModel.isMenuVisible().collectAsStateWithLifecycle().value.not()) {
                EditorMenuItem(jp.toastkid.lib.R.string.title_option_menu, jp.toastkid.lib.R.drawable.ic_option_menu, {
                    viewModel.showMenu()
                }, modifier = Modifier.align(Alignment.BottomEnd))
            }
        }
    }

    if (viewModel.isOpenConfirmDialog()) {
        DestructiveChangeConfirmDialog(
            titleId = R.string.title_clear_text,
            onDismissRequest = viewModel::closeConfirmDialog,
            onClickOk = viewModel::clearText
        )
    }

    LaunchedEffect(Unit) {
        viewModel.setPreference(PreferenceApplier(context))

        val file = File(context.filesDir, "quick_memo.txt")
        if (file.exists().not()) {
            return@LaunchedEffect
        }

        context.openFileInput("quick_memo.txt").use { input ->
            val text = input.bufferedReader().use { it.readText() }
            viewModel.content().setTextAndPlaceCursorAtEnd(text)
        }
    }

    LaunchedEffect(viewModel.isMenuVisible().collectAsStateWithLifecycle().value) {
        delay(4000L.milliseconds)
        viewModel.hideMenu()
    }

    DisposableEffect(Unit) {
        onDispose {
            context.openFileOutput("quick_memo.txt", Context.MODE_PRIVATE).use { output ->
                output.write(viewModel.content().text.toString().toByteArray())
            }
        }
    }
}
