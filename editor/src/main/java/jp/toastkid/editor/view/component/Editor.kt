package jp.toastkid.editor.view.component

import androidx.activity.ComponentActivity
import androidx.activity.compose.LocalActivity
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.scrollBy
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.wrapContentSize
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.contextmenu.modifier.appendTextContextMenuComponents
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.material3.VerticalDivider
import androidx.compose.runtime.Composable
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.style.LineHeightStyle
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
import androidx.lifecycle.viewmodel.compose.viewModel
import jp.toastkid.editor.view.EditorTabViewModel
import jp.toastkid.editor.view.menu.ContextMenuBuilder
import jp.toastkid.lib.ContentViewModel
import kotlinx.coroutines.launch

@Composable
fun Editor(viewModel: EditorTabViewModel, modifier: Modifier = Modifier) {
    val context = LocalActivity.current as? ComponentActivity ?: return

    val contentViewModel = viewModel(ContentViewModel::class.java, context)

    val coroutineScope = rememberCoroutineScope()

    BasicTextField(
        state = viewModel.content(),
        onTextLayout = {
            val textLayoutResult = it.invoke() ?: return@BasicTextField
            viewModel.setMultiParagraph(textLayoutResult.multiParagraph)
        },
        outputTransformation = viewModel.visualTransformation(),
        decorator = {
            Row(
                modifier = Modifier
                    .drawBehind {
                        val currentLineOffset = viewModel.currentLineOffset()
                        if (currentLineOffset != Offset.Unspecified) {
                            drawRect(
                                viewModel.currentLineHighlightColor(),
                                topLeft = currentLineOffset,
                                size = Size(Float.MAX_VALUE, 24.sp.toPx())
                            )
                        }
                    }
            ) {
                Column(
                    modifier = Modifier
                        .verticalScroll(viewModel.lineNumberScrollState())
                        .wrapContentSize(unbounded = true)
                ) {
                    viewModel.lineNumbers().forEach { (lineNumber, lineNumberText) ->
                        Box(
                            contentAlignment = Alignment.CenterEnd,
                            modifier = Modifier
                                .clickable {
                                    viewModel.onClickLineNumber(lineNumber)
                                }
                                .semantics {
                                    contentDescription = "Line number $lineNumberText"
                                }
                        ) {
                            Text(
                                lineNumberText,
                                color = viewModel.fontColor(),
                                fontSize = viewModel.fontSize(),
                                fontFamily = FontFamily.Monospace,
                                textAlign = TextAlign.End,
                                style = TextStyle(
                                    lineHeight = 1.5.em,
                                    lineHeightStyle = LineHeightStyle(
                                        alignment = LineHeightStyle.Alignment.Center,
                                        trim = LineHeightStyle.Trim.None
                                    )
                                )
                            )
                        }
                    }
                }
                VerticalDivider(
                    modifier = Modifier.padding(end = 1.dp)
                )
                it()
            }
        },
        textStyle = TextStyle(
            color = viewModel.fontColor(),
            fontSize = viewModel.fontSize(),
            fontFamily = FontFamily.Monospace,
            lineHeight = 1.5.em,
            lineHeightStyle = LineHeightStyle(
                alignment = LineHeightStyle.Alignment.Center,
                trim = LineHeightStyle.Trim.None
            ),
            background = Color.Transparent
        ),
        cursorBrush = SolidColor(viewModel.cursorColor()),
        scrollState = viewModel.verticalScrollState(),
        modifier = modifier
            .focusRequester(viewModel.focusRequester())
            .fillMaxWidth()
            .drawBehind {
                drawRect(viewModel.backgroundColor())
            }
            .padding(start = 2.dp, end = 2.dp)
            .semantics { contentDescription = "Editor input area" }
            .appendTextContextMenuComponents(
                ContextMenuBuilder(
                    viewModel,
                    contentViewModel
                ).invoke()
            )
            .nestedScroll(
                object : NestedScrollConnection {
                    override fun onPreScroll(
                        available: Offset,
                        source: NestedScrollSource
                    ): Offset {
                        coroutineScope.launch {
                            viewModel
                                .lineNumberScrollState()
                                .scrollBy(-available.y)
                        }
                        return super.onPreScroll(available, source)
                    }
                },
                viewModel.nestedScrollDispatcher()
            )
    )
}