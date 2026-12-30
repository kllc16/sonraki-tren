package com.sonrakitren.app

import android.graphics.Bitmap
import android.net.Uri
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipeRight
import androidx.lifecycle.ViewModelProvider
import androidx.test.platform.app.InstrumentationRegistry
import com.sonrakitren.app.scan.FakeGemini
import com.sonrakitren.app.scan.GeminiClient
import com.sonrakitren.app.scan.ScannedDirection
import com.sonrakitren.app.scan.ScannedTable
import com.sonrakitren.app.schedule.Days
import java.io.File
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test

/** "Yapay zekâ ile dene" akışı, gerçek ekranlar ve sahte sunucuyla. Uygulamanın kayıtlarına yazar. */
class AiScanTest {
  @get:Rule val rule = createAndroidComposeRule<MainActivity>()

  private lateinit var server: FakeGemini
  @Volatile private var answer: Pair<Int, String>? = null
  private val model by lazy { ViewModelProvider(rule.activity)[AppViewModel::class.java] }

  @Before
  fun blankPhotoFails() {
    rule.waitForIdle()
    rule.onAllNodesWithText("Atla").apply { if (fetchSemanticsNodes().isNotEmpty()) onFirst().performClick() }
    server = FakeGemini { answer }
    val photo = File(rule.activity.cacheDir, "bos.jpg")
    photo.outputStream().use { Bitmap.createBitmap(4000, 1200, Bitmap.Config.ARGB_8888).apply { eraseColor(-1) }.compress(Bitmap.CompressFormat.JPEG, 90, it) }
    rule.runOnUiThread {
      model.gemini = GeminiClient(server.address)
      model.forgetAiKey()
      model.scan(Uri.fromFile(photo))
    }
    // Uygulama son yönde açılır; düğmeler ana ekrandadır.
    repeat(model.state.value.routes.size) { rule.onNodeWithTag("pages").performTouchInput { swipeRight() } }
    waitFor("Yapay zekâ ile dene")
  }

  @After
  fun clean() {
    rule.runOnUiThread {
      model.forgetAiKey()
      model.closeScan()
      model.state.value.routes.filter { it.station == "Deneme Durağı" }.forEach(model::delete)
    }
    server.close()
  }

  private fun waitFor(text: String) = rule.waitUntil(15_000) { rule.onAllNodes(hasText(text, substring = true)).fetchSemanticsNodes().isNotEmpty() }

  private fun shot(name: String) {
    rule.waitForIdle()
    Thread.sleep(500)
    val image = InstrumentationRegistry.getInstrumentation().uiAutomation.takeScreenshot()
    File(rule.activity.getExternalFilesDir(null), "$name.png").outputStream().use { image.compress(Bitmap.CompressFormat.PNG, 100, it) }
  }

  private fun enterKey() {
    rule.onNodeWithText("Yapay zekâ ile dene").performScrollTo().performClick()
    rule.onNodeWithText("Gönder").assertIsNotEnabled()
    rule.onNodeWithText("Gemini anahtarı").performTextInput("test-anahtari-0123456789")
    rule.onNodeWithText("Gönder").performClick()
  }

  @Test
  fun weekdayThenWeekend_areSaved() {
    answer =
      200 to
        FakeGemini.answerOf(
          """[{"days":"weekday","directions":[{"name":"KUZEY YÖNÜ","times":["06:05","06:40","07:02","bozuk"],"unsure":["06:40"]}]},
              {"days":"weekend","directions":[{"name":"Kuzey","times":["08:10","09:55"],"unsure":[]}]}]"""
        )
    shot("1_bulunamadi")
    rule.onNodeWithText("Yapay zekâ ile dene").performScrollTo().performClick()
    assertEquals("Anahtar girilmeden hiçbir şey gönderilmemeli", 0, server.requests.size)
    shot("2_anahtar")
    rule.onNodeWithText("Vazgeç").performClick()
    enterKey()
    waitFor("Bu saatleri yapay zekâ okudu")
    shot("3_kontrol")
    rule.onNodeWithText("Durak").performTextInput("Deneme Durağı")
    rule.onNodeWithText("Kaydet").performClick()
    waitFor("08:10")
    shot("4_hafta_sonu")
    rule.onNodeWithText("Kaydet").performClick()
    rule.waitForIdle()
    val saved = model.state.value.routes.single { it.station == "Deneme Durağı" }
    assertEquals(listOf(365, 400, 422), saved.weekday)
    assertEquals(listOf(490, 595), saved.weekend)
    assertEquals(1, server.requests.size)
  }

  @Test
  fun rejectedKey_isAskedAgain() {
    answer = 400 to FakeGemini.BAD_KEY
    enterKey()
    waitFor("kabul etmedi")
    shot("5_anahtar_yanlis")
    rule.onNodeWithText("Anahtarı yeniden gir").performScrollTo().performClick()
    rule.onNodeWithText("Gemini anahtarı").assertIsDisplayed()
  }

  @Test
  fun cancelling_returnsAtOnceAndKeyCanBeDeleted() {
    enterKey()
    waitFor("Yapay zekâ okuyor")
    shot("6_okuyor")
    rule.waitUntil(5_000) { server.requests.size == 1 }
    rule.onNodeWithText("Vazgeç").performClick()
    rule.waitUntil(2_000) { model.state.value.scan == ScanState.Idle }
    assertTrue(model.state.value.hasAiKey)
    rule.onNodeWithText("Anahtarı sil").performScrollTo()
    shot("7_anahtar_sil")
    rule.onNodeWithText("Anahtarı sil").performClick()
    rule.waitForIdle()
    assertFalse(model.state.value.hasAiKey)
  }

  @Test
  fun phoneReading_survivesAFailedAiTry() {
    answer = 503 to "{}"
    enterKey()
    waitFor("yanıt vermiyor")
    assertEquals(3, server.requests.size)
    val earlier = ScanState.Review(listOf(ScannedTable(listOf(ScannedDirection("Kuzey", emptyList())), Days.All)))
    rule.runOnUiThread { model.showForTest(ScanState.Failed(com.sonrakitren.app.scan.ScanProblem.Busy, earlier)) }
    rule.onNodeWithText("Yapay zekâ ile yeniden dene").performScrollTo().performClick()
    waitFor("Telefonun okuduğuna dön")
    rule.onNodeWithText("Telefonun okuduğuna dön").performScrollTo().performClick()
    rule.waitForIdle()
    assertEquals(earlier, model.state.value.scan)
    shot("8_ilk_okuma")
  }
}
