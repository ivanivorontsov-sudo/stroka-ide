package org.ivanivorontsov.stroka.ui

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class ConsoleLangTest {
    @Test
    fun translatesConsolePhrasesToEnglishPolishAndSpanish() {
        assertEquals("Console", ConsoleLang.translate("Консоль", "en"))
        assertEquals("Konsola", ConsoleLang.translate("Консоль", "pl"))
        assertEquals("Consola", ConsoleLang.translate("Консоль", "es"))
        assertEquals("Random dance", ConsoleLang.translate("Случайный танец", "en"))
        assertEquals("Losowy taniec", ConsoleLang.translate("Случайный танец", "pl"))
        assertEquals("Baile aleatorio", ConsoleLang.translate("Случайный танец", "es"))
        assertEquals("Консоль", ConsoleLang.translate("Консоль", "ru"))
    }

    @Test
    fun keepsUnknownTextAndSupportsChromeLabels() {
        assertEquals("xyz-42", ConsoleLang.translate("xyz-42", "en"))
        assertEquals("Full screen", ConsoleLang.chrome("fullscreen", "en"))
        assertEquals("Preview", ConsoleLang.chrome("preview", "en"))
        assertTrue(ConsoleLang.langs.map { it.id }.containsAll(listOf("ru", "en", "pl", "es")))
    }
}
