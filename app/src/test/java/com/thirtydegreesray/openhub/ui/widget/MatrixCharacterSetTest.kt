package com.thirtydegreesray.openhub.ui.widget

import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.Random

class MatrixCharacterSetTest {
    @Test
    fun configuredPoolContainsOnlyPrintableAscii() {
        assertTrue(MatrixCharacterSet.containsOnlyPrintableAscii(MatrixCharacterSet.GLYPHS))
        assertTrue(MatrixCharacterSet.GLYPHS.contains("ABCDEFGHIJKLMNOPQRSTUVWXYZ"))
        assertTrue(MatrixCharacterSet.GLYPHS.contains("abcdefghijklmnopqrstuvwxyz"))
        assertTrue(MatrixCharacterSet.GLYPHS.contains("0123456789"))
    }

    @Test
    fun randomMatrixGlyphsRemainPrintableAscii() {
        val random = Random(20261202L)
        repeat(100_000) {
            val glyph = MatrixCharacterSet.randomGlyph(random)
            assertTrue(glyph.code in 0x20..0x7E)
            assertTrue(glyph in MatrixCharacterSet.GLYPHS)
        }
    }
}
