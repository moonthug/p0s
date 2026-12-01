package com.m00nplug.p0s

import org.junit.Assert.assertEquals
import org.junit.Test

class NoteDocumentTest {
  @Test
  fun `prints the title big and bold above a rule, then the body left-aligned`() {
    val doc = NoteDocument.build(Note("Shopping", "Milk\nEggs"))

    assertEquals("^^^\"Shopping\n-\n|Milk |\n|Eggs |", doc)
  }

  @Test
  fun `leaves out the title block when there is no title`() {
    assertEquals("|hello |", NoteDocument.build(Note("", "hello")))
  }

  @Test
  fun `escapes ReceiptLine markup so text prints literally`() {
    assertEquals("a \\| b \\{c\\} \\-\\- \\_x\\_ \\\"q\\\" \\^ \\=\\~ \\` \\\\", NoteDocument.escape("a | b {c} -- _x_ \"q\" ^ =~ ` \\"))
  }

  @Test
  fun `turns Keep checkboxes into ASCII ones`() {
    val doc = NoteDocument.build(Note("", "☐ Milk\n☑ Eggs\n  ☐ nested"))

    assertEquals("|[ ] Milk |\n|[x] Eggs |\n|\u00A0\u00A0[ ] nested |", doc)
  }

  @Test
  fun `keeps blank lines and tab indents`() {
    assertEquals("|a |\n| |\n|\u00A0\u00A0\u00A0\u00A0b |", NoteDocument.build(Note("", "a\n\n\tb")))
  }

  @Test
  fun `drops emoji the printer can't draw`() {
    assertEquals("Party  time", NoteDocument.escape("Party 🎉 time"))
    assertEquals("ok", NoteDocument.escape("ok❤️"))
  }
}
