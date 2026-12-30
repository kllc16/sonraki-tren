package com.sonrakitren.app.scan

import android.content.Context
import android.graphics.Bitmap
import android.graphics.ImageDecoder
import android.graphics.Matrix
import android.net.Uri
import com.google.mlkit.vision.common.InputImage
import com.google.mlkit.vision.text.TextRecognition
import com.google.mlkit.vision.text.latin.TextRecognizerOptions
import java.io.ByteArrayOutputStream
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException
import kotlin.math.roundToInt
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext

/** Fotoğrafın uzun kenarı bundan büyükse küçültülür: saatler okunaklı kalır, bellek dolmaz. */
private const val MAX_SIDE = 4096

/** İnternete giden fotoğraf daha küçük olsun; yapay zekâ zaten bundan fazlasını kullanmıyor. */
private const val MAX_UPLOAD_SIDE = 3072

/** Tabela fotoğrafını telefonun içinde okur; [read] internete bir şey göndermez. ML Kit, Google'a yalnızca kullanım istatistiği yollayabilir. */
class PhotoReader(private val context: Context) {
  suspend fun read(photo: Uri): List<ScannedDirection> =
    withContext(Dispatchers.Default) {
      val bitmap = decode(photo)
      val words = wordsIn(bitmap)
      val turns = quarterTurns(words)
      // Yan ya da ters duran fotoğraf düzeltilip yeniden okunur.
      TimetableParser.parse((if (turns == 0) words else wordsIn(bitmap.turned(-90f * turns))).map { it.box })
    }

  /** Fotoğrafın gönderilecek kopyası. Yeniden kaydedildiği için çekildiği yer ve telefon bilgisi içinde kalmaz. */
  suspend fun jpeg(photo: Uri): ByteArray =
    withContext(Dispatchers.Default) {
      ByteArrayOutputStream().also { decode(photo, MAX_UPLOAD_SIDE).compress(Bitmap.CompressFormat.JPEG, 90, it) }.toByteArray()
    }

  private fun decode(photo: Uri, maxSide: Int = MAX_SIDE): Bitmap =
    ImageDecoder.decodeBitmap(ImageDecoder.createSource(context.contentResolver, photo)) { decoder, info, _ ->
      decoder.allocator = ImageDecoder.ALLOCATOR_SOFTWARE
      val longSide = maxOf(info.size.width, info.size.height)
      if (longSide > maxSide) {
        val scale = maxSide.toFloat() / longSide
        decoder.setTargetSize((info.size.width * scale).toInt(), (info.size.height * scale).toInt())
      }
    }

  private class Word(val box: TextBox, val angle: Float)

  /** Durak adları tabelada zaten yan yazılı olduğundan yalnız saatlerin duruşuna bakılır. */
  private fun quarterTurns(words: List<Word>): Int {
    val angles = words.filter { TimetableParser.readTime(it.box.text) != null }.map { it.angle }.sorted()
    return if (angles.isEmpty()) 0 else (angles[angles.size / 2] / 90).roundToInt()
  }

  private fun Bitmap.turned(degrees: Float) = Bitmap.createBitmap(this, 0, 0, width, height, Matrix().apply { postRotate(degrees) }, true)

  private suspend fun wordsIn(bitmap: Bitmap): List<Word> {
    val recognizer = TextRecognition.getClient(TextRecognizerOptions.DEFAULT_OPTIONS)
    try {
      val text = suspendCancellableCoroutine { continuation ->
        recognizer
          .process(InputImage.fromBitmap(bitmap, 0))
          .addOnSuccessListener { continuation.resume(it) }
          .addOnFailureListener { continuation.resumeWithException(it) }
      }
      return text.textBlocks
        .flatMap { it.lines }
        .flatMap { it.elements }
        .mapNotNull { element ->
          element.boundingBox?.let {
            Word(TextBox(element.text, it.left.toFloat(), it.top.toFloat(), it.width().toFloat(), it.height().toFloat()), element.angle)
          }
        }
    } finally {
      recognizer.close()
    }
  }
}
