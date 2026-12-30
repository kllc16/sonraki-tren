package com.sonrakitren.app.scan

import com.sonrakitren.app.schedule.Days
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

private const val KEY = "test-anahtari-0123456789"

class GeminiTest {
  private fun parse(tables: String) = parseGeminiAnswer(FakeGemini.answerOf(tables))

  private fun problem(block: () -> Unit): ScanProblem =
    try {
      block()
      throw AssertionError("hata bekleniyordu")
    } catch (e: ScanException) {
      e.problem
    }

  private fun readFrom(server: FakeGemini) = runBlocking { GeminiClient(server.address).read(byteArrayOf(1, 2, 3), KEY) }

  @Test
  fun sendsPhotoKeyAndAsksNotToStore() {
    FakeGemini { 200 to FakeGemini.answerOf("""[{"days":"all","directions":[{"name":"KAYAŞ YÖNÜ","times":["06:12","06:24"],"unsure":["06:24"]}]}]""") }.use { server ->
      val direction = readFrom(server).single().directions.single()
      assertEquals("Kayaş", direction.direction)
      assertEquals(listOf(SolvedTime(372, Certainty.Read), SolvedTime(384, Certainty.Completed)), direction.times)

      val request = server.requests.single()
      assertEquals(KEY, request.headers["x-goog-api-key"])
      assertFalse(request.body.toString().contains(KEY))
      assertFalse(request.body.getBoolean("store"))
      val image = request.body.getJSONArray("input").getJSONObject(1)
      assertArrayEquals(byteArrayOf(1, 2, 3), java.util.Base64.getDecoder().decode(image.getString("data")))
      assertEquals("application/json", request.body.getJSONObject("response_format").getString("mime_type"))
    }
  }

  @Test
  fun weekdayAndWeekendStayApart() {
    val tables =
      parse(
        """[{"days":"weekend","directions":[{"name":"Kayaş","times":["08:00"],"unsure":[]}]},
            {"days":"weekday","directions":[{"name":"Kayaş","times":["06:00"],"unsure":[]}]},
            {"days":"weekday","directions":[{"name":"kayaş yönü","times":["06:30","06:00"],"unsure":[]},{"name":null,"times":["07:00"],"unsure":[]}]}]"""
      )
    assertEquals(listOf(Days.Weekday, Days.Weekend), tables.map { it.days })
    assertEquals(listOf(360, 390), tables[0].directions[0].times.map { it.minuteOfDay })
    assertNull(tables[0].directions[1].direction)
  }

  @Test
  fun nonsenseIsDroppedAndCounted() {
    val table = parse("""[{"days":"all","directions":[{"name":"","times":["6:05","24:07","25:00","12:60","her 15 dk","07.30"],"unsure":[]},{"name":"Boş","times":[],"unsure":[]}]}]""").single()
    assertEquals(listOf(365, 7, 450), table.directions.single().times.map { it.minuteOfDay })
    assertNull(table.directions.single().direction)
    assertEquals(3, table.skipped)
  }

  @Test
  fun emptyCutOrBrokenAnswers() {
    assertEquals(ScanProblem.NoTimes, problem { parse("[]") })
    assertEquals(ScanProblem.NoTimes, problem { parse("""[{"days":"all","directions":[{"name":"A","times":[],"unsure":[]}]}]""") })
    assertEquals(ScanProblem.AiFailed, problem { parseGeminiAnswer(FakeGemini.answerOf("[]", status = "incomplete")) })
    assertEquals(ScanProblem.AiFailed, problem { parseGeminiAnswer("<html>") })
    assertEquals(ScanProblem.AiFailed, problem { parseGeminiAnswer("""{"status":"completed","steps":[]}""") })
    assertEquals(ScanProblem.AiFailed, problem { parse("""[{"days":"all"}]""") })
  }

  @Test
  fun badKeyStopsAtOnce() {
    FakeGemini { 400 to FakeGemini.BAD_KEY }.use { server ->
      assertEquals(ScanProblem.BadKey, problem { readFrom(server) })
      assertEquals(1, server.requests.size)
    }
    assertEquals(ScanProblem.BadKey, problemOf(401, "{}"))
    assertEquals(ScanProblem.AiFailed, problemOf(400, "{}"))
  }

  @Test
  fun busyModelFallsBackToTheNext() {
    FakeGemini { if (it.model == "gemini-3.8-flash") 503 to "{}" else 200 to FakeGemini.answerOf("""[{"days":"all","directions":[{"name":"A","times":["06:00"],"unsure":[]}]}]""") }.use { server ->
      assertEquals(1, readFrom(server).size)
      assertEquals(listOf("gemini-3.8-flash", "gemini-3.6-flash"), server.requests.map { it.model })
    }
    FakeGemini { 429 to "{}" }.use { server ->
      assertEquals(ScanProblem.Quota, problem { readFrom(server) })
      assertEquals(3, server.requests.size)
    }
  }

  @Test
  fun noServerMeansOffline() {
    val address = FakeGemini { null }.use { it.address }
    assertEquals(ScanProblem.Offline, problem { runBlocking { GeminiClient(address).read(byteArrayOf(1), KEY) } })
  }

  @Test
  fun givingUpDoesNotWaitForTheServer() {
    FakeGemini { null }.use { server ->
      runBlocking {
        val job = CoroutineScope(Dispatchers.Default).launch { GeminiClient(server.address).read(byteArrayOf(1), KEY) }
        while (server.requests.isEmpty()) delay(10)
        withTimeout(1_000) { job.cancel(); job.join() }
        assertTrue(job.isCancelled)
      }
    }
  }

  @Test
  fun pastedKeyIsCleaned() {
    assertEquals(KEY, cleanGeminiKey("  test-anahtari-\n0123456789 "))
    assertNull(cleanGeminiKey("kısa"))
    assertNull(cleanGeminiKey("https://aistudio.google.com/apikey"))
    assertNull(cleanGeminiKey(""))
  }
}
