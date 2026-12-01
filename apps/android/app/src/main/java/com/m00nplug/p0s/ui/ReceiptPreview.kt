package com.m00nplug.p0s.ui

import android.webkit.WebView
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.viewinterop.AndroidView

/**
 * Shows the server's SVG rendering of a receipt. A WebView draws SVG without an extra library; the 600px layout
 * width fits the 576-dot receipt, and overview mode scales that to the screen.
 */
@Composable
fun ReceiptPreview(svg: String, modifier: Modifier = Modifier) {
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
    update = { it.loadDataWithBaseURL(null, page(svg), "text/html", "utf-8", null) },
  )
}

private fun page(svg: String): String {
  return """
    <!doctype html>
    <meta name="viewport" content="width=600">
    <style>
      body { margin: 0; padding: 12px 0; background: #e8e6e3; display: flex; justify-content: center; }
      .paper { background: #fff; padding: 12px; box-shadow: 0 1px 4px rgba(0, 0, 0, 0.25); }
    </style>
    <div class="paper">$svg</div>
  """.trimIndent()
}
