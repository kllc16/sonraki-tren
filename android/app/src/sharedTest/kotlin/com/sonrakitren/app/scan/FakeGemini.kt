package com.sonrakitren.app.scan

import java.net.ServerSocket
import java.util.concurrent.CopyOnWriteArrayList
import kotlin.concurrent.thread
import org.json.JSONArray
import org.json.JSONObject

/** Gemini yerine geçen küçük sunucu. Her isteğe [answer] ile cevap verir; null dönerse bağlantı cevapsız kalır. */
class FakeGemini(private val answer: (Request) -> Pair<Int, String>?) : AutoCloseable {
  class Request(val headers: Map<String, String>, val body: JSONObject) {
    val model: String
      get() = body.getString("model")
  }

  private val socket = ServerSocket(0)
  val requests = CopyOnWriteArrayList<Request>()
  val address = "http://127.0.0.1:${socket.localPort}/v1beta/interactions"

  init {
    thread(isDaemon = true) { while (!socket.isClosed) runCatching { socket.accept() }.getOrNull()?.let { thread(isDaemon = true) { serve(it) } } }
  }

  private fun serve(client: java.net.Socket) {
    val input = client.getInputStream()
    fun line() = buildString { while (true) { val c = input.read(); if (c < 0 || c == '\n'.code) break; if (c != '\r'.code) append(c.toChar()) } }
    line()
    val headers = generateSequence { line().ifEmpty { null } }.associate { it.substringBefore(':').lowercase() to it.substringAfter(':').trim() }
    val body = ByteArray(headers.getValue("content-length").toInt())
    var read = 0
    while (read < body.size) read += input.read(body, read, body.size - read)
    val request = Request(headers, JSONObject(body.decodeToString()))
    requests += request
    val (status, text) = answer(request) ?: return
    val bytes = text.toByteArray()
    client.getOutputStream().apply {
      write("HTTP/1.1 $status X\r\nContent-Type: application/json\r\nContent-Length: ${bytes.size}\r\nConnection: close\r\n\r\n".toByteArray())
      write(bytes)
      flush()
    }
    client.close()
  }

  override fun close() = socket.close()

  companion object {
    /** Servisin cevap biçimi: önce düşünme adımı, sonra yazı. */
    fun answerOf(tables: String, status: String = "completed"): String =
      JSONObject()
        .put("object", "interaction")
        .put("status", status)
        .put(
          "steps",
          JSONArray()
            .put(JSONObject().put("type", "thought").put("signature", "x"))
            .put(JSONObject().put("type", "model_output").put("content", JSONArray().put(JSONObject().put("type", "text").put("text", """{"tables":$tables}""")))),
        )
        .toString()

    /** Gerçek serviste geçersiz anahtarla görülen cevap (25 Aralık 2026). */
    const val BAD_KEY =
      """[{"error":{"code":400,"message":"API key not valid. Please pass a valid API key.","status":"INVALID_ARGUMENT","details":[{"reason":"API_KEY_INVALID"}]}}]"""
  }
}
