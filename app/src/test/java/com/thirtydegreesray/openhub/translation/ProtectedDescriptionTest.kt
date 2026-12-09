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

    @Test
    fun 保留完整提交哈希和文件路径() {
        val sha = "0123456789abcdef0123456789abcdef01234567"
        val digest = "0123456789abcdef".repeat(4)
        val source = "Commit $sha $digest in src/main/file.kt and /data/app/file or C:\\work\\file.txt"
        val secured = ProtectedDescription.create(source)
        assertFalse(secured.text.contains(sha))
        assertFalse(secured.text.contains(digest))
        assertFalse(secured.text.contains("src/main/file.kt"))
        assertFalse(secured.text.contains("/data/app/file"))
        assertFalse(secured.text.contains("C:\\work\\file.txt"))
        assertEquals(source, secured.restore(secured.text))
    }
}
