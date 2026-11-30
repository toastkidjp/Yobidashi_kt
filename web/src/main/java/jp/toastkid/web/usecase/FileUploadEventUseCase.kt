package jp.toastkid.web.usecase

import android.app.Activity
import android.content.Intent
import android.net.Uri
import android.webkit.ValueCallback
import android.webkit.WebChromeClient.FileChooserParams
import java.util.concurrent.atomic.AtomicReference

class FileUploadEventUseCase {

    private val callbackReference = AtomicReference<ValueCallback<Array<Uri>>?>(null)

    fun setResult(data: Intent?, resultCode: Int) {
        val uris = when {
            resultCode == Activity.RESULT_OK && data?.clipData != null -> {
                val count = data.clipData!!.itemCount
                Array(count) { i -> data.clipData!!.getItemAt(i).uri }
            }
            resultCode == Activity.RESULT_OK && data?.data != null -> {
                arrayOf(data.data!!)
            }
            else -> null
        }
        callbackReference.get()?.onReceiveValue(uris)
        callbackReference.set(null)
    }

    fun setCallback(filePathCallback: ValueCallback<Array<Uri>>?) {
        callbackReference.get()?.onReceiveValue(null)
        callbackReference.set(filePathCallback)
    }

    fun makeIntent(fileChooserParams: FileChooserParams?): Intent {
        return fileChooserParams?.createIntent() ?: Intent(Intent.ACTION_GET_CONTENT).apply {
            type = "*/*"
            addCategory(Intent.CATEGORY_OPENABLE)
        }
    }

    fun clearReference() {
        callbackReference.set(null)
    }

}