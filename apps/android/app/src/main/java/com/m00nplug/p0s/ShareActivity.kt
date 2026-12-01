package com.m00nplug.p0s

import android.content.Intent
import android.net.Uri
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.core.content.IntentCompat
import androidx.lifecycle.viewmodel.compose.viewModel
import com.m00nplug.p0s.ui.P0sTheme
import com.m00nplug.p0s.ui.PrintScreen

/** Receives shares (a Keep note, any text, pictures) and prints them. Also opened empty from the launcher app. */
class ShareActivity : ComponentActivity() {
  override fun onCreate(savedInstanceState: Bundle?) {
    super.onCreate(savedInstanceState)
    enableEdgeToEdge()

    val note = Note.fromShare(
      intent.getStringExtra(Intent.EXTRA_SUBJECT),
      intent.getCharSequenceExtra(Intent.EXTRA_TEXT)?.toString(),
    )
    val images = sharedImages()

    setContent {
      P0sTheme {
        val viewModel = viewModel { PrintViewModel(container.client, ImageLoader(contentResolver), note, images) }

        PrintScreen(viewModel, onClose = ::finish)
      }
    }
  }

  private fun sharedImages(): List<Uri> {
    val uris = when (intent.action) {
      Intent.ACTION_SEND -> listOfNotNull(IntentCompat.getParcelableExtra(intent, Intent.EXTRA_STREAM, Uri::class.java))
      Intent.ACTION_SEND_MULTIPLE ->
        IntentCompat.getParcelableArrayListExtra(intent, Intent.EXTRA_STREAM, Uri::class.java).orEmpty()
      else -> emptyList()
    }

    return uris.filter { contentResolver.getType(it)?.startsWith("image/") == true }
  }
}
