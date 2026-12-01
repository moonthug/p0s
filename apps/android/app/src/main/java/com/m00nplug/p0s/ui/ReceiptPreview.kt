package com.m00nplug.p0s.ui

import android.text.Html
import android.webkit.WebView
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.viewinterop.AndroidView
import com.m00nplug.p0s.ReceiptView
import java.util.Locale

/**
 * Shows the server's SVG renderings of the receipts, one under another, as separate strips of paper. A WebView draws
 * SVG without an extra library; the 600px layout width fits the 576-dot receipt, and overview mode scales it to fit.
 */
@Composable
fun ReceiptPreview(receipts: List<ReceiptView>, modifier: Modifier = Modifier) {
  AndroidView(
    modifier = modifier,
    factory = { context ->
      WebView(context).apply {
        settings.javaScriptEnabled = false
        settings.useWideViewPort = true
        settings.loadWithOverviewMode = true
        settings.builtInZoomControls = true
        settings.displayZoomControls = false
      }
    },
    update = { it.loadDataWithBaseURL(null, page(receipts), "text/html", "utf-8", null) },
  )
}

private fun page(receipts: List<ReceiptView>): String {
  val strips = receipts.joinToString("\n") { receipt ->
    val caption = listOfNotNull(
      receipt.label?.let { Html.escapeHtml(it) },
      receipt.lengthCm?.let { String.format(Locale.UK, "%.1f cm", it) },
    ).joinToString(" · ")

    """${if (caption.isEmpty()) "" else "<p>$caption</p>"}<div class="paper">${receipt.svg}</div>"""
  }

  return """
    <!doctype html>
    <meta name="viewport" content="width=600">
    <style>
      body { margin: 0; padding: 12px 0 24px; background: #e8e6e3; display: flex; flex-direction: column; align-items: center; }
      p { width: 576px; margin: 16px 0 6px; font: 20px sans-serif; color: #555; overflow-wrap: anywhere; }
      .paper { background: #fff; padding: 12px; box-shadow: 0 1px 4px rgba(0, 0, 0, 0.25); }
      .paper + .paper { margin-top: 16px; }
    </style>
    $strips
  """.trimIndent()
}
