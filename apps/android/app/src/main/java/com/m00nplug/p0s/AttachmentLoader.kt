package com.m00nplug.p0s

import android.content.ContentResolver
import android.graphics.Bitmap
import android.graphics.Color
import android.graphics.Matrix
import android.graphics.pdf.PdfRenderer
import android.net.Uri
import android.os.ParcelFileDescriptor
import android.provider.OpenableColumns
import android.webkit.MimeTypeMap
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.IOException
import kotlin.math.roundToInt
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/** Reads shared files into [Printable]s. The share's URI grant lasts as long as the receiving activity. */
class AttachmentLoader(private val resolver: ContentResolver, private val cacheDir: File) {
  suspend fun load(uris: List<Uri>): List<Printable> {
    return withContext(Dispatchers.IO) { uris.flatMap(::load) }
  }

  private fun load(uri: Uri): List<Printable> {
    val name = displayName(uri)
    val type = typeOf(uri, name)

    return when {
      type == "application/pdf" -> pdfPages(uri, name)
      type.startsWith("image/") -> listOf(Printable.Image(read(uri, name), type, name))
      type.startsWith("text/") || type.endsWith("/xml") || type.endsWith("+xml") ->
        listOf(Printable.Text(read(uri, name).decodeToString(), name))
      else -> throw P0sException("Can't print $name: p0s doesn't know what to do with $type")
    }
  }

  /**
   * The server can't read PDFs, so each page is drawn here at twice the paper's 576 dots (the server scales it down
   * and turns it black and white). PdfRenderer needs a seekable file, which a shared stream may not be.
   */
  private fun pdfPages(uri: Uri, name: String): List<Printable> {
    val file = File.createTempFile("share", ".pdf", cacheDir)

    try {
      file.writeBytes(read(uri, name))

      return ParcelFileDescriptor.open(file, ParcelFileDescriptor.MODE_READ_ONLY).use { fd ->
        PdfRenderer(fd).use { pdf ->
          if (pdf.pageCount > MAX_PDF_PAGES) {
            throw P0sException("$name has ${pdf.pageCount} pages; p0s prints up to $MAX_PDF_PAGES at a time")
          }

          (0 until pdf.pageCount).map { index ->
            val label = if (pdf.pageCount == 1) name else "$name, page ${index + 1} of ${pdf.pageCount}"

            pdf.openPage(index).use { page -> Printable.Image(render(page), "image/png", label) }
          }
        }
      }
    } catch (e: SecurityException) {
      throw P0sException("$name is password-protected", e)
    } catch (e: IOException) {
      throw P0sException("Couldn't open $name: ${e.message}", e)
    } finally {
      file.delete()
    }
  }

  private fun render(page: PdfRenderer.Page): ByteArray {
    val scale = PDF_RENDER_WIDTH.toFloat() / page.width
    val bitmap = Bitmap.createBitmap(PDF_RENDER_WIDTH, (page.height * scale).roundToInt(), Bitmap.Config.ARGB_8888)

    try {
      bitmap.eraseColor(Color.WHITE)
      page.render(bitmap, null, Matrix().apply { setScale(scale, scale) }, PdfRenderer.Page.RENDER_MODE_FOR_PRINT)

      return ByteArrayOutputStream().also { bitmap.compress(Bitmap.CompressFormat.PNG, 100, it) }.toByteArray()
    } finally {
      bitmap.recycle()
    }
  }

  private fun read(uri: Uri, name: String): ByteArray {
    return resolver.openInputStream(uri)?.use { it.readBytes() } ?: throw P0sException("Couldn't read $name")
  }

  /** Providers often call any file they don't recognise application/octet-stream; the extension knows better. */
  private fun typeOf(uri: Uri, name: String): String {
    val reported = resolver.getType(uri)

    if (reported != null && reported != "application/octet-stream") {
      return reported
    }

    val extension = name.substringAfterLast('.', "").lowercase()

    return MimeTypeMap.getSingleton().getMimeTypeFromExtension(extension) ?: reported.orEmpty()
  }

  private fun displayName(uri: Uri): String {
    val name = runCatching {
      resolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { cursor ->
        if (cursor.moveToFirst()) cursor.getString(0) else null
      }
    }.getOrNull()

    return name ?: uri.lastPathSegment ?: "the shared file"
  }

  private companion object {
    const val PDF_RENDER_WIDTH = 1152
    const val MAX_PDF_PAGES = 20
  }
}
