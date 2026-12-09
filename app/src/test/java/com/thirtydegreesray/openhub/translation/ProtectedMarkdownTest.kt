package com.thirtydegreesray.openhub.translation

import org.junit.Assert.assertFalse
import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test

class ProtectedMarkdownTest {
    @Test
    fun 回填标题和表格正文时保留资源与代码() {
        val source = listOf(
            "# Installation",
            "",
            "Read the [guide](docs/start.md) and run `gradlew test`.",
            "",
            "![Build](https://example.com/badge.svg)",
            "",
            "```sh",
            "echo 'Keep me'",
            "```",
            "",
            "| Mode | Description |",
            "| --- | --- |",
            "| Fast | Runs quickly |",
            "",
            "<div>Do not send this</div>",
        ).joinToString("\r\n")
        val markdown = ProtectedMarkdown.create(source)
        val replacements = mapOf(
            "Installation" to "安装",
            "Read the" to "阅读",
            "and run" to "然后运行",
            "Mode" to "模式",
            "Description" to "说明",
            "Fast" to "快速",
            "Runs quickly" to "运行快速",
        )
        val result = markdown.restore(markdown.fragments.map { replacements.getValue(it) })
        assertTrue(result.startsWith("# 安装\r\n"))
        assertTrue(result.contains("[guide](docs/start.md)"))
        assertTrue(result.contains("`gradlew test`"))
        assertTrue(result.contains("![Build](https://example.com/badge.svg)"))
        assertTrue(result.contains("```sh\r\necho 'Keep me'\r\n```"))
        assertTrue(result.contains("| 快速 | 运行快速 |"))
        assertTrue(result.endsWith("<div>Do not send this</div>"))
        assertFalse(markdown.fragments.any { it.contains("docs/start.md") || it.contains("echo ") })
    }

    @Test
    fun 译文不能引入新的链接或换行() {
        val markdown = ProtectedMarkdown.create("Read this")
        assertThrows(IllegalArgumentException::class.java) {
            markdown.restore(listOf("[click](https://example.com)"))
        }
        assertThrows(IllegalArgumentException::class.java) { markdown.restore(listOf("First\nSecond")) }
        assertThrows(IllegalArgumentException::class.java) { markdown.restore(emptyList()) }
    }

    @Test
    fun 分段标记必须完整且顺序一致() {
        val markdown = ProtectedMarkdown.create("# Title\n\nOpen owner/repo in the client.")
        val batch = markdown.batches().single()
        assertEquals(batch.text, ProtectedMarkdown.create("# Title\n\nOpen owner/repo in the client.").batches().single().text)
        val lines = batch.text.lines()
        assertEquals(listOf("Title", "Open", "in the client."), batch.unpack(batch.text))
        assertFalse(batch.text.contains("owner/repo"))
        assertThrows(IllegalArgumentException::class.java) {
            batch.unpack(lines.drop(2).joinToString("\n"))
        }
        assertThrows(IllegalArgumentException::class.java) {
            batch.unpack((lines.drop(2) + lines.take(2)).joinToString("\n"))
        }
        assertThrows(IllegalArgumentException::class.java) { batch.unpack(batch.text + "\n" + lines.first()) }
    }
}
