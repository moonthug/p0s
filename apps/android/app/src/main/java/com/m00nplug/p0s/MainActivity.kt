package com.m00nplug.p0s

import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import com.m00nplug.p0s.ui.P0sTheme
import com.m00nplug.p0s.ui.SettingsScreen

class MainActivity : ComponentActivity() {
  override fun onCreate(savedInstanceState: Bundle?) {
    super.onCreate(savedInstanceState)
    enableEdgeToEdge()

    setContent {
      P0sTheme {
        SettingsScreen(
          settings = container.settings,
          client = container.client,
          onWriteReceipt = { startActivity(Intent(this, ShareActivity::class.java)) },
        )
      }
    }
  }
}
