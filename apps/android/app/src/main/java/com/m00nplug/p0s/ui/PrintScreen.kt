package com.m00nplug.p0s.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Tab
import androidx.compose.material3.TabRow
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.m00nplug.p0s.PrintPhase
import com.m00nplug.p0s.PrintUiState
import com.m00nplug.p0s.PrintViewModel
import kotlinx.coroutines.delay

private const val PREVIEW_TAB = 0
private const val EDIT_TAB = 1

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PrintScreen(viewModel: PrintViewModel, onClose: () -> Unit) {
  val state by viewModel.state.collectAsStateWithLifecycle()
  var tab by rememberSaveable { mutableIntStateOf(if (state.note.isEmpty && !state.hasFiles) EDIT_TAB else PREVIEW_TAB) }

  // Done: get out of the way and land back in Keep.
  LaunchedEffect(state.phase) {
    if (state.phase == PrintPhase.Printed) {
      delay(1200)
      onClose()
    }
  }

  Scaffold(
    topBar = {
      TopAppBar(
        title = { Text("Print to p0s") },
        navigationIcon = {
          IconButton(onClick = onClose) { Icon(Icons.Filled.Close, contentDescription = "Close") }
        },
      )
    },
    bottomBar = {
      PrintBar(
        state = state,
        onIncludeAttachments = viewModel::setIncludeAttachments,
        onPrint = viewModel::print,
      )
    },
  ) { padding ->
    Column(Modifier.padding(padding).fillMaxSize()) {
      TabRow(selectedTabIndex = tab) {
        Tab(selected = tab == PREVIEW_TAB, onClick = { tab = PREVIEW_TAB }, text = { Text("Preview") })
        Tab(selected = tab == EDIT_TAB, onClick = { tab = EDIT_TAB }, text = { Text("Edit") })
      }

      when (tab) {
        PREVIEW_TAB -> PreviewTab(state, Modifier.weight(1f))
        else -> EditTab(state, viewModel::editTitle, viewModel::editBody, Modifier.weight(1f))
      }
    }
  }
}

@Composable
private fun PreviewTab(state: PrintUiState, modifier: Modifier) {
  val errors = listOfNotNull(state.noteError, state.attachmentError)
  val waitingForNote = !state.note.isEmpty && state.notePreview == null && state.noteError == null

  Column(modifier.fillMaxSize()) {
    errors.forEach {
      Text(it, color = MaterialTheme.colorScheme.error, modifier = Modifier.padding(16.dp, 12.dp, 16.dp, 0.dp))
    }

    when {
      state.receipts.isNotEmpty() -> ReceiptPreview(state.receipts, Modifier.weight(1f).fillMaxWidth())
      state.loadingAttachments || waitingForNote ->
        Box(Modifier.weight(1f).fillMaxWidth(), contentAlignment = Alignment.Center) { CircularProgressIndicator() }
      errors.isEmpty() -> Message("Nothing to print yet. Write something in Edit.", Modifier.weight(1f))
    }
  }
}

@Composable
private fun EditTab(
  state: PrintUiState,
  onTitle: (String) -> Unit,
  onBody: (String) -> Unit,
  modifier: Modifier,
) {
  Column(modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
    OutlinedTextField(
      value = state.note.title,
      onValueChange = onTitle,
      label = { Text("Title") },
      singleLine = true,
      modifier = Modifier.fillMaxWidth(),
    )
    OutlinedTextField(
      value = state.note.body,
      onValueChange = onBody,
      label = { Text("Note") },
      modifier = Modifier.fillMaxWidth().weight(1f),
    )
  }
}

@Composable
private fun PrintBar(state: PrintUiState, onIncludeAttachments: (Boolean) -> Unit, onPrint: () -> Unit) {
  Surface(tonalElevation = 3.dp) {
    Column(Modifier.navigationBarsPadding().padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
      val attachments = state.attachments.orEmpty()

      if (!state.note.isEmpty && attachments.isNotEmpty()) {
        Row(verticalAlignment = Alignment.CenterVertically) {
          Checkbox(checked = state.includeAttachments, onCheckedChange = onIncludeAttachments)
          Text("Also print ${receiptCount(attachments.size)} from the shared files")
        }
      }

      PhaseText(state.phase)

      Button(onClick = onPrint, enabled = state.canPrint, modifier = Modifier.fillMaxWidth()) {
        if (state.phase == PrintPhase.Sending) {
          CircularProgressIndicator(Modifier.size(18.dp), strokeWidth = 2.dp)
        } else {
          Text(if (state.phase is PrintPhase.Failed) "Try again" else "Print")
        }
      }
    }
  }
}

@Composable
private fun PhaseText(phase: PrintPhase) {
  val (text, isError) = when (phase) {
    PrintPhase.Editing -> return
    PrintPhase.Sending -> "Printing…" to false
    PrintPhase.Printed -> "Printed" to false
    is PrintPhase.Queued -> "Queued: ${phase.reason}. It prints when the printer is ready." to false
    is PrintPhase.Failed -> phase.message to true
  }

  Text(
    text,
    style = MaterialTheme.typography.bodyMedium,
    color = if (isError) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurfaceVariant,
  )
}

@Composable
private fun Message(text: String, modifier: Modifier, isError: Boolean = false) {
  Box(modifier.fillMaxSize().padding(24.dp), contentAlignment = Alignment.Center) {
    Text(
      text,
      textAlign = TextAlign.Center,
      color = if (isError) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurfaceVariant,
    )
  }
}

private fun receiptCount(n: Int): String {
  return if (n == 1) "1 receipt" else "$n receipts"
}
