package com.sonrakitren.app.schedule

import org.junit.Assert.assertEquals
import org.junit.Test

class NamesTest {
  @Test
  fun careless_spelling_becomesTheKnownName() {
    assertEquals("Özgüneş", properName("ozgunes "))
    assertEquals("Kayaş", properName("KAYAS"))
    assertEquals("Sincan", properName("SİNCAN"))
    assertEquals("Yıldırım", properName("yildirim"))
    assertEquals("Etlik", properName(" Etlik"))
  }

  @Test
  fun savedName_winsOverTheList() = assertEquals("Havaduragi", properName("havadurağı", listOf("Havaduragi")))

  @Test
  fun suggestions_followTyping() {
    assertEquals(listOf("Özgüneş"), suggestedNames("oz", emptyList()))
    assertEquals(listOf("Gazi", "Gazi Mahallesi"), suggestedNames("gaz", emptyList()))
    assertEquals(listOf("Kayaş", "Sincan"), suggestedNames("", listOf("Kayaş", "Sincan", "kayaş")))
    assertEquals(emptyList<String>(), suggestedNames("Özgüneş", emptyList()))
    assertEquals(emptyList<String>(), suggestedNames("Etlik", emptyList()))
  }
}
