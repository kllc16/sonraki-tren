package com.sonrakitren.app.ui

import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextInput
import com.sonrakitren.app.ScanState
import com.sonrakitren.app.scan.Certainty
import com.sonrakitren.app.scan.ScannedDirection
import com.sonrakitren.app.scan.ScannedTable
import com.sonrakitren.app.scan.SolvedTime
import com.sonrakitren.app.schedule.Route
import com.sonrakitren.app.schedule.SampleRoutes
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test

/** Kırpılmış ya da eksik fotoğraftan sonra kullanıcının gördüğü ve düzelttiği şeyler. */
class ReviewTest {
  @get:Rule val rule = createComposeRule()
  private var saved: List<Route>? = null
  private val kayas = SampleRoutes[0].weekday!!

  private fun times(minutes: List<Int>) = minutes.map { SolvedTime(it % 1440, Certainty.Read) }

  private fun show(vararg directions: ScannedDirection) =
    rule.setContent {
      SignTheme { ReviewScreen(ScanState.Review(listOf(ScannedTable(directions.toList()))), emptyList(), { routes, _ -> saved = routes }, {}, {}) }
    }

  private fun field(label: String) = rule.onNode(hasSetTextAction() and hasText(label))

  @Test
  fun croppedPhoto_isNamedWithTwoTouches() {
    show(ScannedDirection(null, times(kayas)))
    rule.onNodeWithText("Bu hangi yön?").assertExists()
    rule.onNodeWithText("Fotoğrafa göre", substring = true).assertDoesNotExist()
    field("Durak").performTextInput("oz")
    rule.onNodeWithText("Özgüneş").performClick()
    rule.onNodeWithText("Yön adını yaz").assertExists()
    rule.onNodeWithText("Kayaş").performClick()
    rule.onNodeWithText("Kayaş yönü").assertExists()
    rule.onNodeWithText("Kaydet").performClick()
    assertEquals(listOf("Özgüneş" to "Kayaş"), saved?.map { it.station to it.direction })
  }

  @Test
  fun missingPart_isToldAndUnwantedDirectionLeftOut() {
    show(ScannedDirection("Kayaş", times(kayas.take(25))), ScannedDirection(null, times(kayas.takeLast(4))))
    rule.onNodeWithText("son tren 11:27", substring = true).assertExists()
    field("Durak").performTextInput("ozgunes")
    rule.onNodeWithText("Yön adını yaz").performClick()
    rule.onNodeWithText("Bu hangi yön?").assertExists()
    rule.onNode(hasText("Çıkar") and isBeside("Bu hangi yön?")).performClick()
    rule.onNodeWithText("Geri al").assertExists()
    rule.onNodeWithText("Çıkar").assertDoesNotExist()
    rule.onNodeWithText("Kaydet").performClick()
    assertEquals(listOf("Özgüneş" to "Kayaş"), saved?.map { it.station to it.direction })
  }

  private fun isBeside(text: String) = androidx.compose.ui.test.hasAnySibling(hasText(text))
}
