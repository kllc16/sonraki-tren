package com.sonrakitren.app.ui

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.test.SemanticsNodeInteraction
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.unit.Density
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.platform.LocalDensity
import androidx.test.espresso.Espresso
import com.sonrakitren.app.schedule.ColorLimits
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test

/** Tanıtımdaki her deneme gerçekten yapılabilmeli; anlatılan hareket çalışmazsa kullanıcı uygulamayı bozuk sanır. */
class TourTest {
  @get:Rule val rule = createComposeRule()
  private var finished = 0

  private fun show(limits: ColorLimits = ColorLimits(), fontScale: Float = 1f) {
    rule.setContent {
      SignTheme {
        CompositionLocalProvider(LocalDensity provides Density(LocalDensity.current.density, fontScale)) { TourScreen(limits, { finished++ }) }
      }
    }
  }

  private fun goTo(step: Int) = repeat(step - 1) { rule.onNodeWithText("Devam").performClick(); rule.waitForIdle() }

  private fun text(part: String): SemanticsNodeInteraction = rule.onNodeWithText(part, substring = true)

  @Test
  fun everyStep_canBeTriedAsTold() {
    show()
    rule.onNodeWithContentDescription("Fotoğraf çek").performClick()
    text("Oldu!").assertIsDisplayed()
    text("Sincan yönü").assertIsDisplayed()

    rule.onNodeWithText("Devam").performClick()
    text("Dene:").assertIsDisplayed()
    text("Acele et").performClick()
    rule.onNodeWithContentDescription("3 dakika kaldı").assertIsDisplayed()
    text("Oldu!").assertIsDisplayed()

    rule.onNodeWithText("Devam").performClick()
    rule.onNodeWithTag("pages").performTouchInput {
      down(Offset(width * 0.8f, height * 0.5f))
      repeat(10) { moveBy(Offset(-width * 0.06f, 0f), 16) }
      up()
    }
    text("Oldu!").assertIsDisplayed()
    text("3/5").assertIsDisplayed()

    rule.onNodeWithText("Devam").performClick()
    rule.onNodeWithContentDescription("12:37 treni. 12:37 treni kalkmadan haber ver").performClick()
    text("Trene 10 dk kaldı").assertIsDisplayed()
    text("Oldu!").assertIsDisplayed()

    rule.onNodeWithText("Devam").performClick()
    rule.onNodeWithTag("pages").performTouchInput {
      down(Offset(width * 0.6f, height * 0.2f))
      repeat(12) { moveBy(Offset(0f, height * 0.05f), 16) }
      up()
    }
    text("Oldu!").assertIsDisplayed()
    rule.onNodeWithTag("overview").assertIsDisplayed()
    // Geri tuşu önce paneli kapatır, tanıtımı bitirmez.
    Espresso.pressBack()
    rule.waitForIdle()
    text("5/5").assertIsDisplayed()

    rule.onNodeWithText("Başla").performClick()
    assertEquals(1, finished)
  }

  @Test
  fun backAndSkip() {
    show()
    goTo(3)
    rule.onNodeWithText("Geri").performClick()
    text("2/5").assertIsDisplayed()
    Espresso.pressBack()
    rule.waitForIdle()
    text("1/5").assertIsDisplayed()
    rule.onNodeWithText("Atla").performClick()
    assertEquals(1, finished)
  }

  @Test
  fun swipingOutsideThePhone_changesStep() {
    show()
    rule.onNodeWithText("Fotoğraf çek").performTouchInput {
      down(Offset(width * 0.9f, height / 2f))
      repeat(8) { moveBy(Offset(-width * 0.09f, 0f), 16) }
      up()
    }
    text("2/5").assertIsDisplayed()
  }

  @Test
  fun largeTextAndExtremeLimits_stillFit() {
    show(ColorLimits(yellowFrom = 60, redFrom = 59), fontScale = 1.5f)
    rule.onNodeWithText("Devam").assertIsDisplayed()
    goTo(2)
    text("58 dk").performClick()
    rule.onNodeWithContentDescription("58 dakika kaldı").assertIsDisplayed()
    text("60 dk").performClick()
    rule.onNodeWithText("Devam").assertIsDisplayed()
    assertEquals(0, rule.onAllNodesWithText("Seferler bitti").fetchSemanticsNodes().size)
  }
}
