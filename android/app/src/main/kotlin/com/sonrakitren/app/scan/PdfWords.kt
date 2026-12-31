package com.sonrakitren.app.scan

import com.tom_roush.pdfbox.pdmodel.PDDocument
import com.tom_roush.pdfbox.text.PDFTextStripper
import com.tom_roush.pdfbox.text.TextPosition
import java.io.InputStream

/** PDF'in her sayfasındaki yatay kelimeler ve yerleri. Kenardaki dik yazılar tablonun satırlarına karışmasın diye alınmaz. */
internal fun pdfWords(input: InputStream): List<List<TextBox>> =
  PDDocument.load(input).use { document ->
    (1..document.numberOfPages).map { page ->
      WordCollector()
        .apply {
          startPage = page
          endPage = page
          getText(document)
        }
        .words
    }
  }

private class WordCollector : PDFTextStripper() {
  val words = mutableListOf<TextBox>()

  override fun writeString(text: String, textPositions: List<TextPosition>) {
    var word = mutableListOf<TextPosition>()
    for (letter in textPositions) {
      if (letter.unicode.isNullOrBlank()) {
        add(word)
        word = mutableListOf()
      } else word += letter
    }
    add(word)
  }

  private fun add(letters: List<TextPosition>) {
    if (letters.isEmpty() || letters.any { it.dir != 0f }) return
    val left = letters.minOf { it.xDirAdj }
    val right = letters.maxOf { it.xDirAdj + it.widthDirAdj }
    val height = letters.maxOf { it.heightDir }
    // Harflerin boyu değişir, tabanı değişmez: satır tabandan bulunsun diye bütün kutular tabana ortalanır.
    words += TextBox(letters.joinToString("") { it.unicode }, left, letters.first().yDirAdj - height / 2, right - left, height)
  }
}
