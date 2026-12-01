package com.m00nplug.p0s

/**
 * Turns a [Note] into a ReceiptLine document: a big bold title (centred), a rule, then the body left-aligned and
 * printed literally. Mirrors `ReceiptRenderer.escape` in the API, plus Keep's checkbox characters, which the printer's
 * code page can't draw.
 */
object NoteDocument {
  /** Characters ReceiptLine treats as markup in text. */
  private val SPECIAL = Regex("""[\\|{}\-=~_"`^]""")

  private val UNCHECKED = Regex("""^(\s*)[☐□◻⬜]️?\s?""")
  private val CHECKED = Regex("""^(\s*)[☑☒✓✔✅]️?\s?""")

  fun build(note: Note): String {
    val lines = mutableListOf<String>()

    if (note.title.isNotBlank()) {
      lines += "^^^\"${escape(note.title.trim())}"
      lines += "-"
    }

    lines += note.body.lines().map { bodyLine(it) }

    return lines.joinToString("\n")
  }

  /**
   * One left-aligned line. `{align:left}` doesn't do it: a plain line is a full-width column whose text is centred,
   * so the text has to touch the column's left edge ("|text |"). ReceiptLine trims leading spaces, so indentation
   * is kept as no-break spaces (0xFF in the printer's code page).
   */
  private fun bodyLine(line: String): String {
    val text = escape(checkbox(line))
    val indent = text.takeWhile { it == ' ' || it == '\t' }
    val nbsp = indent.replace("\t", "    ").replace(' ', ' ')

    return "|$nbsp${text.substring(indent.length)} |"
  }

  fun checkbox(line: String): String {
    return line.replace(UNCHECKED, "$1[ ] ").replace(CHECKED, "$1[x] ")
  }

  /** Escape text so ReceiptLine prints it literally, dropping characters the printer can't draw. */
  fun escape(text: String): String {
    val printable = buildString {
      text.codePoints().forEach { cp -> if (!isPictograph(cp)) appendCodePoint(cp) }
    }

    return printable.replace(SPECIAL) { "\\" + it.value }
  }

  private fun isPictograph(cp: Int): Boolean {
    return cp in 0x1F000..0x1FAFF ||
      cp in 0x2600..0x27BF ||
      cp in 0x2B00..0x2BFF ||
      cp in 0xE0020..0xE007F ||
      cp == 0xFE0F ||
      cp == 0x200D
  }
}
