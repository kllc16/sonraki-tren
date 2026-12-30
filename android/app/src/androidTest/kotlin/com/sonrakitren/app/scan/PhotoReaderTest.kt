package com.sonrakitren.app.scan

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.Typeface
import android.net.Uri
import androidx.test.platform.app.InstrumentationRegistry
import com.sonrakitren.app.schedule.MINUTES_PER_DAY
import com.sonrakitren.app.schedule.SampleRoutes
import com.sonrakitren.app.schedule.formatTime
import java.io.File
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Test

/** Çizilmiş bir tabelayı gerçek yazı okuyucudan geçirir. */
class PhotoReaderTest {
  private val context = InstrumentationRegistry.getInstrumentation().targetContext
  private val kayas = SampleRoutes[0].weekday!!.map { it % MINUTES_PER_DAY }

  private val sign =
    Bitmap.createBitmap(700, 1720, Bitmap.Config.ARGB_8888).also { bitmap ->
      val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply { textSize = 38f; color = Color.BLACK; typeface = Typeface.DEFAULT_BOLD }
      Canvas(bitmap).run {
        drawColor(Color.WHITE)
        drawText("KAYAŞ YÖNÜ", 60f, 60f, paint)
        kayas.forEachIndexed { i, minute -> drawText(formatTime(minute), 60f + i / 25 * 210, 150f + i % 25 * 62, paint) }
      }
    }

  private fun assertRead(degrees: Float) {
    val turned = Bitmap.createBitmap(sign, 0, 0, sign.width, sign.height, Matrix().apply { postRotate(degrees) }, true)
    val file = File(context.cacheDir, "deneme_tabela.png")
    try {
      file.outputStream().use { turned.compress(Bitmap.CompressFormat.PNG, 100, it) }
      val result = runBlocking { PhotoReader(context).read(Uri.fromFile(file)) }
      assertEquals("$degrees derece", listOf("Kayaş" to kayas), result.map { d -> d.direction to d.times.map { it.minuteOfDay } })
    } finally {
      file.delete()
    }
  }

  @Test fun upright() = assertRead(0f)

  @Test fun sideways() = listOf(90f, 270f).forEach(::assertRead)

  @Test fun upsideDown() = assertRead(180f)
}
