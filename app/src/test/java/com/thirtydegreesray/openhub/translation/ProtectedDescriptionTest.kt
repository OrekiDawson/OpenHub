package com.thirtydegreesray.openhub.translation

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertThrows
import org.junit.Test

class ProtectedDescriptionTest {
    @Test
    fun 保留链接代码和引用并拒绝丢失标记() {
        val source = "See https://example.com/a and `git status` in owner/repo #42 by @alice"
        val secured = ProtectedDescription.create(source)
        assertFalse(secured.text.contains("https://example.com/a"))
        assertEquals(source, secured.restore(secured.text))
        assertThrows(IllegalArgumentException::class.java) { secured.restore("译文缺失标记") }
        assertThrows(IllegalArgumentException::class.java) { secured.restore(secured.text + secured.text) }
        assertThrows(IllegalArgumentException::class.java) { ProtectedDescription.create("代码：```\nrm -rf /\n```") }
        assertThrows(IllegalArgumentException::class.java) { ProtectedDescription.create("<a href='x'>链接</a>") }
    }
}
