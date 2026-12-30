package com.sonrakitren.app.scan

import java.io.IOException
import java.net.HttpURLConnection
import java.net.SocketTimeoutException
import java.net.URL
import kotlin.concurrent.thread
import kotlin.coroutines.resumeWithException
import kotlinx.coroutines.suspendCancellableCoroutine

/** İlki dolu ya da kaldırılmışsa sıradaki denenir; hepsinin ücretsiz kullanımı var. */
private val Models = listOf("gemini-3.8-flash", "gemini-3.6-flash", "gemini-flash-latest")

/** Fotoğrafı Google'ın Gemini servisine gönderir. Yalnızca kullanıcı "Yapay zekâ ile dene"ye basınca çağrılır. */
class GeminiClient(private val address: String = "https://generativelanguage.googleapis.com/v1beta/interactions") {
  suspend fun read(jpeg: ByteArray, key: String): List<ScannedTable> {
    var firstProblem: ScanException? = null
    for (model in Models) {
      val (status, body) = post(geminiRequest(model, jpeg), key)
      if (status in 200..299) return parseGeminiAnswer(body)
      val problem = ScanException(problemOf(status, body), "HTTP $status, $model")
      val anotherModelMayWork = status == 404 || status == 429 || status >= 500
      if (!anotherModelMayWork) throw problem
      if (firstProblem == null) firstProblem = problem
    }
    throw checkNotNull(firstProblem)
  }

  private suspend fun post(request: String, key: String): Pair<Int, String> = suspendCancellableCoroutine { continuation ->
    val connection = URL(address).openConnection() as HttpURLConnection
    // Vazgeçilince bağlantı kapanır. Kapatmak da ağ işidir, ana iş parçacığında yapılamaz.
    continuation.invokeOnCancellation { thread { connection.disconnect() } }
    thread(name = "gemini") {
      val result = runCatching { connection.send(request.toByteArray(), key) }
      result.fold(
        { answer -> continuation.resume(answer) { _, _, _ -> } },
        { error ->
          continuation.resumeWithException(
            when (error) {
              is SocketTimeoutException -> ScanException(ScanProblem.Busy, "zaman aşımı")
              is IOException -> ScanException(ScanProblem.Offline, error.javaClass.simpleName)
              else -> error
            }
          )
        },
      )
    }
  }

  private fun HttpURLConnection.send(body: ByteArray, key: String): Pair<Int, String> =
    try {
      requestMethod = "POST"
      connectTimeout = 15_000
      // Sık yazılmış bir tabelayı okumak bir dakikayı bulabilir.
      readTimeout = 120_000
      doOutput = true
      instanceFollowRedirects = false
      setFixedLengthStreamingMode(body.size)
      setRequestProperty("Content-Type", "application/json")
      setRequestProperty("x-goog-api-key", key)
      outputStream.use { it.write(body) }
      val status = responseCode
      val stream = if (status in 200..299) inputStream else errorStream
      status to stream?.use { it.readBytes().decodeToString() }.orEmpty()
    } finally {
      disconnect()
    }
}

/** Geçersiz anahtarda servis, belgede yazan 401 yerine 400 ve API_KEY_INVALID döndürüyor. */
internal fun problemOf(status: Int, body: String): ScanProblem =
  when {
    status == 401 || status == 403 || "API_KEY_INVALID" in body -> ScanProblem.BadKey
    status == 429 || status == 402 -> ScanProblem.Quota
    status >= 500 -> ScanProblem.Busy
    else -> ScanProblem.AiFailed
  }
