package com.m00nplug.p0s

/** One receipt's worth of a shared file. */
sealed interface Printable {
  /** What to call it on screen, e.g. "menu.pdf, page 2 of 3". */
  val label: String

  /** Printed with `/print/image`: pictures, SVGs (the server draws them), and PDF pages rendered on the phone. */
  class Image(val bytes: ByteArray, val mimeType: String, override val label: String) : Printable

  /** Printed with `/print/text`, so server modules can convert it (BeerXML becomes a recipe card). */
  class Text(val text: String, override val label: String) : Printable
}
