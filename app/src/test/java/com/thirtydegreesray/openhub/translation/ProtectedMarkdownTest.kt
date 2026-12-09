package com.thirtydegreesray.openhub.translation

import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withContext
import com.sun.net.httpserver.HttpServer
import com.thirtydegreesray.openhub.http.GitDataService
import com.thirtydegreesray.openhub.util.GitHubLinks
import com.thirtydegreesray.openhub.util.MarkdownHtml
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withContext
import okhttp3.ResponseBody.Companion.toResponseBody
import okhttp3.ResponseBody
import retrofit2.Call
import retrofit2.Retrofit
import retrofit2.await
import java.net.InetSocketAddress
import java.util.concurrent.atomic.AtomicReference

import org.junit.Assert.assertFalse
import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test

class ProtectedMarkdownTest {
    @Test
    fun README请求使用原始格式并保留分支参数() = runBlocking {
        val server = HttpServer.create(InetSocketAddress("127.0.0.1", 0), 0)
        val request = AtomicReference<Pair<String, String>>()
        val markdown = "# 安装\r\n\r\nUse `gradlew`."
        server.createContext("/repos/owner/repo/readme") { exchange ->
            request.set(exchange.requestHeaders.getFirst("Accept") to exchange.requestURI.query)
            val bytes = markdown.toByteArray(Charsets.UTF_8)
            exchange.sendResponseHeaders(200, bytes.size.toLong())
            exchange.responseBody.use { it.write(bytes) }
        }
        server.start()
        try {
            val service = Retrofit.Builder().baseUrl("http://127.0.0.1:${server.address.port}/")
                .build().create(GitDataService::class.java)
            val call: Call<ResponseBody> = service.getReadmeMarkdown("owner", "repo", "release/test+1")
            val source = call.await().use(MarkdownTranslationDialog::readMarkdown)
            assertEquals("application/vnd.github.raw+json" to "ref=release/test+1", request.get())
            assertEquals(markdown, source)
            assertEquals(listOf("安装", "Use"), ProtectedMarkdown.create(source).fragments)
        } finally {
            server.stop(0)
        }
    }

    @Test
    fun README拒绝超限或无效编码的响应() {
        assertThrows(IllegalArgumentException::class.java) {
            ByteArray(192_001).toResponseBody().use(MarkdownTranslationDialog::readMarkdown)
        }
        assertThrows(java.nio.charset.CharacterCodingException::class.java) {
            byteArrayOf(0xC3.toByte(), 0x28).toResponseBody().use(MarkdownTranslationDialog::readMarkdown)
        }
    }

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
    fun Wiki正文保留页面链接目标和代码() {
        val source = GitHubLinks.wikiMarkdown("Read [[guide|Start Here#setup]].\n\n`[[Example]]`")
        val markdown = ProtectedMarkdown.create(source)
        assertEquals(listOf("Read"), markdown.fragments)
        val translation = markdown.restore(listOf("阅读"))
        assertEquals("阅读 [guide](Start-Here#setup).\n\n`[[Example]]`", translation)
        val html = GitHubLinks.wikiHtml(MarkdownHtml.renderSafePreview(translation), "owner", "repo")
        assertTrue(html.contains("href=\"https://github.com/owner/repo/wiki/Start-Here#setup\""))
        assertTrue(html.contains("<code>[[Example]]</code>"))
    }

    @Test
    fun 选中文字保留段落和链接目标() {
        val selection = ProtectedMarkdown.createPlainText("First paragraph.\r\n\r\n  Read https://example.org")
        assertEquals(listOf("First paragraph.", "Read"), selection.fragments)
        assertEquals("第一段。\r\n\r\n  阅读 https://example.org",
            selection.restorePlainText(listOf("第一段。", "阅读")))
    }

    @Test
    fun 长度合规的多行选区可以超过Markdown片段限制() {
        val text = List(121) { "Phrase" }.joinToString("\n")
        val document = ProtectedMarkdown.createPlainText(text)
        assertEquals(121, document.fragments.size)
        assertEquals(List(121) { "短语" }.joinToString("\n"), document.restorePlainText(List(121) { "短语" }))
    }

    @Test
    fun 纯文本短行使用紧凑标记并校验顺序() {
        val text = List(500) { "Row" }.joinToString("\n")
        val selection = ProtectedMarkdown.createPlainText(text)
        val batches = selection.batches()
        assertTrue(batches.size <= 3)
        assertEquals(List(500) { "Row" }, batches.flatMap { it.unpack(it.text) })
        val first = batches.first()
        val lines = first.text.lines().toMutableList()
        val marker = lines[0]
        lines[0] = lines[2]
        lines[2] = marker
        assertThrows(IllegalArgumentException::class.java) { first.unpack(lines.joinToString("\n")) }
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
    fun 诊断纯文本回填保留路径且不转义标点() {
        val document = ProtectedMarkdown.createPlainText("    Unable to read /tmp/build.log")
        assertEquals(listOf("Unable to read"), document.fragments)
        assertEquals("    Permission denied. /tmp/build.log", document.restorePlainText(listOf("Permission denied.")))
        val markdown = ProtectedMarkdown.create("Unable to read /tmp/build.log")
        assertEquals("Permission denied\\. /tmp/build.log", markdown.restore(listOf("Permission denied.")))
        assertThrows(IllegalArgumentException::class.java) {
            document.restorePlainText(listOf("First\nSecond"))
        }
    }

    @Test
    fun 讨论分开解析后合并正文并保留纯代码回复() {
        val code = "```sh\necho 'keep this'\n```"
        val post = ProtectedMarkdown.create("# First post")
        val codeReply = ProtectedMarkdown.create(code, allowEmpty = true)
        val reply = ProtectedMarkdown.create("Second reply. ![badge](https://example.org/badge.png)")
        val batch = ProtectedMarkdown.batches(listOf(post, codeReply, reply)).single()
        assertEquals(listOf("First post", "Second reply."), batch.unpack(batch.text))
        assertFalse(batch.text.contains("keep this"))
        assertFalse(batch.text.contains("example.org"))
        assertEquals(code, codeReply.restore(emptyList()))
        assertTrue(ProtectedMarkdown.batches(listOf(codeReply)).isEmpty())
        assertThrows(IllegalArgumentException::class.java) { ProtectedMarkdown.create(code) }

        val longDocuments = List(3) { index -> ProtectedMarkdown.create("Part " + index + "a".repeat(1_900)) }
        val batches = ProtectedMarkdown.batches(longDocuments)
        val documentsWithEditedReply = longDocuments.dropLast(1) + ProtectedMarkdown.create("Updated reply " + "a".repeat(200))
        assertEquals(batches.first().text, ProtectedMarkdown.batches(documentsWithEditedReply).first().text)
        assertEquals(batches.first().text, ProtectedMarkdown.batches(longDocuments.dropLast(1)).single().text)
        assertEquals(2, batches.size)
        assertTrue(batches.all { it.text.length <= 4_000 })
        assertEquals(longDocuments.flatMap { it.fragments }, batches.flatMap { it.unpack(it.text) })
    }

    @Test
    fun 恰好四千字符的正文只使用一个请求() {
        val documents = listOf(ProtectedMarkdown.create("a".repeat(1_950)),
            ProtectedMarkdown.create("b".repeat(1_951)))
        val batch = ProtectedMarkdown.batches(documents).single()
        assertEquals(4_000, batch.text.length)
        assertEquals(documents.flatMap { it.fragments }, batch.unpack(batch.text))
    }

    @Test
    fun 拒绝缓存丢失标记的讨论批次() = runBlocking {
        val batch = ProtectedMarkdown.create("Translate this").batches().single()
        val account = TranslationAccount("account", "owner", "custom", "global", "https://example.com/v1",
            "model", TranslationProtocol.OPENAI_CHAT_COMPLETIONS, "secret", 1)
        val request = TranslationRequest(account, batch.text, "en", "zh", 200,
            TranslationSource("owner", "discussion-batch/test", TranslationVisibility.PUBLIC))
        var requests = 0
        val repository = TranslationRepository(object : TranslationProvider {
            override suspend fun translate(request: TranslationRequest): TranslationResult {
                val text = if (++requests == 1) "译文缺少标记" else batch.text
                return TranslationResult(text, account.providerId, account.modelName, account.protocol)
            }
        }, BoundedTranslationCache())
        assertThrows(IllegalArgumentException::class.java) {
            runBlocking { repository.translate(request) { batch.unpack(it.text) } }
        }
        assertEquals(batch.text, repository.translate(request) { batch.unpack(it.text) }.text)
        assertEquals(batch.text, repository.translate(request) { batch.unpack(it.text) }.text)
        assertEquals(2, requests)
    }

    @Test
    fun 清理已缓存的无效译文并用一次正常请求恢复() = runBlocking {
        val batch = ProtectedMarkdown.create("Translate this").batches().single()
        val account = TranslationAccount("account", "owner", "custom", "global", "https://example.com/v1",
            "model", TranslationProtocol.OPENAI_CHAT_COMPLETIONS, "secret", 1)
        val request = TranslationRequest(account, batch.text, "en", "zh", 200,
            TranslationSource("owner", "discussion-batch/test", TranslationVisibility.PUBLIC))
        var calls = 0
        val cache = BoundedTranslationCache()
        val provider = object : TranslationProvider {
            override suspend fun translate(request: TranslationRequest): TranslationResult {
                val text = if (++calls == 1) batch.text.substringBefore('\n') else batch.text
                return TranslationResult(text, account.providerId, account.modelName, account.protocol, inputTokens = 16, outputTokens = 8)
            }
        }
        // 模拟启用校验之前已写入同一请求键的缓存。
        assertEquals(batch.text.substringBefore('\n'), TranslationRepository(provider, cache).translate(request).text)
        val repository = TranslationRepository(provider, cache)
        val usage = TranslationUsage()
        withContext(usage) {
            assertEquals(batch.text, repository.translate(request) { batch.unpack(it.text) }.text)
            assertEquals(batch.text, repository.translate(request) { batch.unpack(it.text) }.text)
        }
        assertEquals(16L, usage.inputTokens)
        assertEquals(8L, usage.outputTokens)
        assertEquals(2, calls)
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
