package com.exear11code.keyboard

import com.exear11code.keyboard.dictionary.ExearDictionary
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class ExearDictionaryTest {

    @Test
    fun autoCorrectRestoresAccentsAndPreservesCase() {
        assertEquals("también", ExearDictionary.autoCorrectOnCommit("tambien"))
        assertEquals("También", ExearDictionary.autoCorrectOnCommit("Tambien"))
        assertEquals("después", ExearDictionary.autoCorrectOnCommit("despues"))
        assertEquals("Tucumán", ExearDictionary.autoCorrectOnCommit("tucuman"))
    }

    @Test
    fun suggestsArgentineAndQuechuaWords() {
        val argMatches = ExearDictionary.suggestCorrections("labur", limit = 3).map { it.word.lowercase() }
        assertTrue(argMatches.any { it.startsWith("labur") })

        val quechuaMatches = ExearDictionary.suggestCorrections("qhell", limit = 3).map { it.word.lowercase() }
        assertTrue(quechuaMatches.contains("qhella"))
    }

    @Test
    fun swipePathFindsExpectedWords() {
        val matches = ExearDictionary.matchSwipePath(listOf('h', 'o', 'l', 'a'), limit = 3)
        assertTrue(matches.any { it.equals("hola", ignoreCase = true) })
    }
}
