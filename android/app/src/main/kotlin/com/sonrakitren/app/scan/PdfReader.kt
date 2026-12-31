package com.sonrakitren.app.scan

import android.content.Context
import android.net.Uri
import com.sonrakitren.app.schedule.Timetable
import com.tom_roush.pdfbox.android.PDFBoxResourceLoader
import java.io.IOException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/** Tarife PDF'ini telefonun içinde okur; internete bir şey göndermez. */
class PdfReader(private val context: Context) {
  suspend fun read(pdf: Uri): Timetable =
    withContext(Dispatchers.Default) {
      PDFBoxResourceLoader.init(context)
      val pages =
        try {
          context.contentResolver.openInputStream(pdf)?.use(::pdfWords)
        } catch (e: IOException) {
          // Bozuk ya da şifreli dosya.
          throw ScanException(ScanProblem.BadPdf, e.toString())
        }
      PdfTimetableParser.parse(pages ?: throw ScanException(ScanProblem.BadPdf, "Dosya açılamadı"))
    }
}
