package com.m00nplug.p0s

/** A note to print: a title (may be empty) and a plain-text body. */
data class Note(val title: String, val body: String) {
  val isEmpty: Boolean
    get() = title.isBlank() && body.isBlank()

  companion object {
    val EMPTY = Note("", "")

    /**
     * Builds a note from a share. Keep sends the title as EXTRA_SUBJECT and repeats it as the first line of
     * EXTRA_TEXT, so a leading line equal to the subject is dropped rather than printed twice.
     *
     * When files are shared ([withFiles]), a subject with no text is just the sharing app's name for the file
     * (Brewfather sends the .xml file name), so there's no note to print.
     */
    fun fromShare(subject: String?, text: String?, withFiles: Boolean = false): Note {
      if (withFiles && text.isNullOrBlank()) {
        return EMPTY
      }

      val title = subject?.trim().orEmpty()
      var lines = text.orEmpty().replace(Regex("\r\n?"), "\n").lines()

      if (title.isNotEmpty() && lines.firstOrNull()?.trim() == title) {
        lines = lines.drop(1)
      }

      return Note(title, lines.dropWhile { it.isBlank() }.dropLastWhile { it.isBlank() }.joinToString("\n"))
    }
  }
}
