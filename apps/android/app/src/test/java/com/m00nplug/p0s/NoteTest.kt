package com.m00nplug.p0s

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class NoteTest {
  @Test
  fun `drops the title Keep repeats at the top of the text`() {
    val note = Note.fromShare("Shopping", "Shopping\n\nMilk\nEggs\n")

    assertEquals(Note("Shopping", "Milk\nEggs"), note)
  }

  @Test
  fun `keeps a first line that differs from the title`() {
    val note = Note.fromShare("Ideas", "Print a calendar\nPrint a menu")

    assertEquals(Note("Ideas", "Print a calendar\nPrint a menu"), note)
  }

  @Test
  fun `handles text with no subject and CRLF line ends`() {
    val note = Note.fromShare(null, "one\r\ntwo")

    assertEquals(Note("", "one\ntwo"), note)
  }

  @Test
  fun `a file's name sent as the subject is not a note`() {
    assertTrue(Note.fromShare("Brewfather_BeerXML_KingofK_20261201.xml", null, withFiles = true).isEmpty)
  }

  @Test
  fun `text shared with files is still a note`() {
    val note = Note.fromShare("Recipe", "Brew day Saturday", withFiles = true)

    assertEquals(Note("Recipe", "Brew day Saturday"), note)
  }

  @Test
  fun `nothing shared is empty`() {
    assertTrue(Note.fromShare(null, null).isEmpty)
  }
}
