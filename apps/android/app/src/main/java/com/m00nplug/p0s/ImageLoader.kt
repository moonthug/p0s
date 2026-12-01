package com.m00nplug.p0s

import android.content.ContentResolver
import android.net.Uri
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

class SharedImage(val bytes: ByteArray, val mimeType: String)

/** Reads images handed over in a share. The share's URI grant lasts as long as the receiving activity. */
class ImageLoader(private val resolver: ContentResolver) {
  suspend fun load(uri: Uri): SharedImage {
    return withContext(Dispatchers.IO) {
      val bytes = resolver.openInputStream(uri)?.use { it.readBytes() }
        ?: throw P0sException("Couldn't read the shared picture")

      SharedImage(bytes, resolver.getType(uri) ?: "image/jpeg")
    }
  }
}
