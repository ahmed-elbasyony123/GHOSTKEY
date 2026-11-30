package com.ghostkey.app.util

import android.net.Uri
import java.io.File

fun deleteTemporaryCameraMedia(uri: Uri) {
    if (uri.scheme == "file") {
        uri.path?.let(::File)?.delete()
    }
}
