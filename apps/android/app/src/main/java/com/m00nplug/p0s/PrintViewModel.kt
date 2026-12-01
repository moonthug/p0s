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

/** One receipt as the server would print it. [label] names the file it came from; the note has none. */
data class ReceiptView(val label: String?, val svg: String, val lengthCm: Double? = null)

data class PrintUiState(
  val note: Note,
  /** Files were shared; they're loading until [attachments] is set or [attachmentError] says why not. */
  val hasFiles: Boolean,
  val attachments: List<Printable>? = null,
  val attachmentPreviews: List<ReceiptView> = emptyList(),
  val attachmentError: String? = null,
  val includeAttachments: Boolean = true,
  val notePreview: String? = null,
  val noteError: String? = null,
  val phase: PrintPhase = PrintPhase.Editing,
) {
  val loadingAttachments: Boolean
    get() = hasFiles && attachments == null && attachmentError == null

  val attachmentsToPrint: List<Printable>
    get() = if (includeAttachments) attachments.orEmpty() else emptyList()

  val receipts: List<ReceiptView>
    get() {
      val note = notePreview?.takeUnless { note.isEmpty }?.let { ReceiptView(null, it) }

      return listOfNotNull(note) + if (includeAttachments) attachmentPreviews else emptyList()
    }

  val canPrint: Boolean
    get() = phase !is PrintPhase.Sending && !loadingAttachments && (!note.isEmpty || attachmentsToPrint.isNotEmpty())
}

@OptIn(FlowPreview::class)
class PrintViewModel(
  private val client: P0sClient,
  private val loader: AttachmentLoader,
  note: Note,
  files: List<Uri>,
) : ViewModel() {
  private val _state = MutableStateFlow(PrintUiState(note, hasFiles = files.isNotEmpty()))
  val state: StateFlow<PrintUiState> = _state.asStateFlow()

  init {
    viewModelScope.launch {
      _state.map { it.note }
        .distinctUntilChanged()
        .debounce(400.milliseconds)
        .collect { refreshNotePreview(it) }
    }

    if (files.isNotEmpty()) {
      viewModelScope.launch { loadAttachments(files) }
    }
  }

  fun editTitle(title: String) {
    _state.update { it.copy(note = it.note.copy(title = title), phase = PrintPhase.Editing) }
  }

  fun editBody(body: String) {
    _state.update { it.copy(note = it.note.copy(body = body), phase = PrintPhase.Editing) }
  }

  fun setIncludeAttachments(include: Boolean) {
    _state.update { it.copy(includeAttachments = include) }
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

  /** The note first, then each file (or PDF page) as its own receipt. */
  private suspend fun submit(state: PrintUiState): List<Job> {
    val jobs = mutableListOf<Job>()

    if (!state.note.isEmpty) {
      jobs += client.print(NoteDocument.build(state.note))
    }

    for (item in state.attachmentsToPrint) {
      jobs += when (item) {
        is Printable.Image -> client.printImage(item.bytes, item.mimeType)
        is Printable.Text -> client.printText(item.text)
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

  private suspend fun loadAttachments(files: List<Uri>) {
    try {
      val attachments = loader.load(files)
      _state.update { it.copy(attachments = attachments) }

      val previews = attachments.map { preview(it) }
      _state.update { it.copy(attachmentPreviews = previews) }
    } catch (e: P0sException) {
      _state.update { it.copy(attachmentError = e.message) }
    }
  }

  private suspend fun preview(item: Printable): ReceiptView {
    return when (item) {
      is Printable.Image -> client.previewImage(item.bytes, item.mimeType).let { ReceiptView(item.label, it.svg, it.lengthCm) }
      is Printable.Text -> ReceiptView(item.label, client.previewText(item.text))
    }
  }

  private suspend fun refreshNotePreview(note: Note) {
    if (note.isEmpty) {
      _state.update { it.copy(notePreview = null, noteError = null) }

      return
    }

    try {
      val svg = client.preview(NoteDocument.build(note))
      _state.update { it.copy(notePreview = svg, noteError = null) }
    } catch (e: P0sException) {
      _state.update { it.copy(noteError = e.message) }
    }
  }
}
