package com.m00nplug.p0s

import android.net.Uri
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import kotlin.time.Duration.Companion.milliseconds
import kotlinx.coroutines.FlowPreview
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.debounce
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

sealed interface PrintPhase {
  data object Editing : PrintPhase

  data object Sending : PrintPhase

  data object Printed : PrintPhase

  /** Accepted by the server but not printed within the wait, e.g. the printer is out of paper. */
  data class Queued(val reason: String) : PrintPhase

  data class Failed(val message: String) : PrintPhase
}

data class PrintUiState(
  val note: Note,
  val images: List<Uri>,
  val includeImages: Boolean = true,
  val previewSvg: String? = null,
  val previewError: String? = null,
  val phase: PrintPhase = PrintPhase.Editing,
) {
  val canPrint: Boolean
    get() = phase !is PrintPhase.Sending && (!note.isEmpty || (includeImages && images.isNotEmpty()))
}

@OptIn(FlowPreview::class)
class PrintViewModel(
  private val client: P0sClient,
  private val imageLoader: ImageLoader,
  note: Note,
  images: List<Uri>,
) : ViewModel() {
  private val _state = MutableStateFlow(PrintUiState(note, images))
  val state: StateFlow<PrintUiState> = _state.asStateFlow()

  init {
    viewModelScope.launch {
      _state.map { it.note }
        .distinctUntilChanged()
        .debounce(400.milliseconds)
        .collect { refreshPreview(it) }
    }
  }

  fun editTitle(title: String) {
    _state.update { it.copy(note = it.note.copy(title = title), phase = PrintPhase.Editing) }
  }

  fun editBody(body: String) {
    _state.update { it.copy(note = it.note.copy(body = body), phase = PrintPhase.Editing) }
  }

  fun setIncludeImages(include: Boolean) {
    _state.update { it.copy(includeImages = include) }
  }

  fun print() {
    val snapshot = _state.value

    if (!snapshot.canPrint) {
      return
    }

    _state.update { it.copy(phase = PrintPhase.Sending) }

    viewModelScope.launch {
      val phase = try {
        val jobs = submit(snapshot)
        val results = jobs.map { client.awaitJob(it) }

        outcome(results)
      } catch (e: P0sException) {
        PrintPhase.Failed(e.message ?: "Printing failed")
      }

      _state.update { it.copy(phase = phase) }
    }
  }

  /** The note first, then each picture as its own receipt. */
  private suspend fun submit(state: PrintUiState): List<Job> {
    val jobs = mutableListOf<Job>()

    if (!state.note.isEmpty) {
      jobs += client.print(NoteDocument.build(state.note))
    }

    if (state.includeImages) {
      for (uri in state.images) {
        val image = imageLoader.load(uri)
        jobs += client.printImage(image.bytes, image.mimeType)
      }
    }

    return jobs
  }

  private suspend fun outcome(results: List<Job>): PrintPhase {
    results.firstOrNull { it.status == "failed" || it.status == "cancelled" }?.let {
      return PrintPhase.Failed(it.error ?: "The job was ${it.status}")
    }

    if (results.none { it.isPending }) {
      return PrintPhase.Printed
    }

    val reason = runCatching { client.status() }.getOrNull()?.let { it.printer.notReadyReason() ?: it.waiting }

    return PrintPhase.Queued(reason ?: "still in the queue")
  }

  private suspend fun refreshPreview(note: Note) {
    if (note.isEmpty) {
      _state.update { it.copy(previewSvg = null, previewError = null) }

      return
    }

    try {
      val svg = client.preview(NoteDocument.build(note))
      _state.update { it.copy(previewSvg = svg, previewError = null) }
    } catch (e: P0sException) {
      _state.update { it.copy(previewError = e.message) }
    }
  }
}
