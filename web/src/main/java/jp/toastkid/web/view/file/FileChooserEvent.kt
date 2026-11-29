package jp.toastkid.web.view.file

import android.net.Uri
import android.webkit.ValueCallback
import android.webkit.WebChromeClient.FileChooserParams

data class FileChooserEvent(
    val filePathCallback: ValueCallback<Array<Uri>>?,
    val fileChooserParams: FileChooserParams?
) {
}