package com.bmindfull.app.overlay

import org.junit.Assert.assertEquals
import org.junit.Test

class DictationTest {
    @Test
    fun appendsToExistingTextWithOneSpace() {
        assertEquals("I was bored and then", appendDictation("I was bored  ", " and then "))
    }

    @Test
    fun startsFromBlankAndIgnoresEmptySpeech() {
        assertEquals("hello", appendDictation("", "hello"))
        assertEquals("hello", appendDictation("hello", "   "))
    }
}
