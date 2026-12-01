package com.m00nplug.p0s.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.m00nplug.p0s.P0sClient
import com.m00nplug.p0s.P0sException
import com.m00nplug.p0s.Settings
import kotlinx.coroutines.launch

private data class Connection(val text: String, val ok: Boolean)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SettingsScreen(settings: Settings, client: P0sClient, onWriteReceipt: () -> Unit) {
  val scope = rememberCoroutineScope()
  var url by remember { mutableStateOf<String?>(null) }
  var connection by remember { mutableStateOf<Connection?>(null) }

  suspend fun check() {
    connection = Connection("Checking…", ok = true)
    connection = try {
      val reason = client.status().printer.notReadyReason()

      if (reason == null) Connection("Connected. The printer is ready.", ok = true) else Connection("Connected, but $reason.", ok = false)
    } catch (e: P0sException) {
      Connection(e.message ?: "Can't reach p0s", ok = false)
    }
  }

  LaunchedEffect(Unit) {
    url = settings.currentServerUrl()
    check()
  }

  Scaffold(topBar = { TopAppBar(title = { Text("p0s") }) }) { padding ->
    Column(
      Modifier.padding(padding).padding(16.dp).fillMaxSize(),
      verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
      Text(
        "Share a note from Google Keep (⋮ → Send) and choose “Print receipt”.",
        style = MaterialTheme.typography.bodyLarge,
      )

      OutlinedTextField(
        value = url.orEmpty(),
        onValueChange = { url = it },
        label = { Text("Server") },
        supportingText = { Text("The API's address, e.g. http://berry.local:8080/api or https://berry.local/api") },
        singleLine = true,
        enabled = url != null,
        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Uri),
        modifier = Modifier.fillMaxWidth(),
      )

      Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        Button(onClick = {
          scope.launch {
            settings.setServerUrl(url.orEmpty())
            url = settings.currentServerUrl()
            check()
          }
        }) { Text("Save and check") }

        OutlinedButton(onClick = onWriteReceipt) { Text("Write a receipt") }
      }

      connection?.let {
        Text(it.text, color = if (it.ok) MaterialTheme.colorScheme.onSurfaceVariant else MaterialTheme.colorScheme.error)
      }
    }
  }
}
