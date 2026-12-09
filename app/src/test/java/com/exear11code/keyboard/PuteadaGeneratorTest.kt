package com.exear11code.keyboard

import com.exear11code.keyboard.tools.PuteadaGenerator
import com.exear11code.keyboard.tools.PuteadaLang
import org.junit.Assert.assertTrue
import org.junit.Test

class PuteadaGeneratorTest {

    @Test
    fun generatesNonEmptyPhraseForAllLanguages() {
        for (lang in PuteadaLang.entries) {
            val phrase = PuteadaGenerator.generar(lang)
            assertTrue("Expected non-empty phrase for $lang", phrase.isNotBlank())
        }
    }
}
