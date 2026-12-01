/*
 * Copyright (c) 2024 toastkidjp.
 * All rights reserved. This program and the accompanying materials
 * are made available under the terms of the Eclipse Public License v1.0
 * which accompany this distribution.
 * The Eclipse Public License is available at http://www.eclipse.org/legal/epl-v10.html.
 */

package jp.toastkid.markdown.presentation

import androidx.compose.runtime.State
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.TextLayoutResult
import jp.toastkid.markdown.domain.service.LinkBehaviorService
import jp.toastkid.markdown.domain.service.LinkGenerator
import jp.toastkid.ui.text.KeywordHighlighter

class TextLineViewModel(private val linkBehaviorService: LinkBehaviorService) {

    private val lastLayoutResult = mutableStateOf<TextLayoutResult?>(null)

    private val linkGenerator = LinkGenerator()

    private val annotatedString = mutableStateOf(AnnotatedString(""))

    private val keywordHighlighter = KeywordHighlighter()

    private fun annotate(text: String, finderTarget: String? = null) = keywordHighlighter(text, finderTarget)

    fun annotatedString() = annotatedString.value

    fun launch(text: String) {
        annotatedString.value = annotate(linkGenerator.invoke(text))
    }

    fun putLayoutResult(layoutResult: TextLayoutResult) {
        lastLayoutResult.value = layoutResult
    }

    fun onClick(it: Int) {
        val stringRange = annotatedString
            .value
            .getStringAnnotations(tag = "URL", start = it, end = it)
            .firstOrNull() ?: return

        linkBehaviorService.invoke(stringRange.item)
    }

    fun onLongClick(it: Int) {
        val stringRange = annotatedString
            .value
            .getStringAnnotations(tag = "URL", start = it, end = it)
            .firstOrNull() ?: return

        setLongTapParameters(annotatedString.value.text, stringRange.item)
    }


    private val _longTapActionParameters = mutableStateOf(EMPTY_LONG_TAP_ACTION_PARAMETERS)

    val longTapActionParameters: State<Triple<String?, String?, String?>> = _longTapActionParameters

    fun setLongTapParameters(title: String?, anchor: String?) {
        _longTapActionParameters.value = Triple(title, anchor, null)
    }

    fun isOpenLongTapDialog() = longTapActionParameters.value !== EMPTY_LONG_TAP_ACTION_PARAMETERS

    fun clearLongTapParameters() {
        _longTapActionParameters.value = EMPTY_LONG_TAP_ACTION_PARAMETERS
    }

}

private val EMPTY_LONG_TAP_ACTION_PARAMETERS = Triple<String?, String?, String?>(null, null, null)
