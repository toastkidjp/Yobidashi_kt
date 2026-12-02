/*
 * Copyright (c) 2022 toastkidjp.
 * All rights reserved. This program and the accompanying materials
 * are made available under the terms of the Eclipse Public License v1.0
 * which accompany this distribution.
 * The Eclipse Public License is available at http://www.eclipse.org/legal/epl-v10.html.
 */
package jp.toastkid.web.view.dialog

private fun makeTitleText(title: String?, anchor: String?, imageUrl: String?) =
    when {
        !title.isNullOrBlank() -> title
        !anchor.isNullOrBlank() -> "Link to: $anchor"
        else -> "Image: $imageUrl"
    }
