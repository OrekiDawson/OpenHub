package com.thirtydegreesray.openhub.translation

import com.google.gson.JsonArray
import com.google.gson.JsonPrimitive
import com.sun.net.httpserver.HttpServer
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test
import java.net.InetSocketAddress
import java.net.URLDecoder
import java.util.concurrent.CopyOnWriteArrayList
import java.util.concurrent.atomic.AtomicBoolean

class GoogleWebTranslationTest {
    @Test
    fun 长文本分段时保留标记和Unicode且不发送账号凭据() = runBlocking {
        val parts = CopyOnWriteArrayList<String>()
        val targets = CopyOnWriteArrayList<String>()
        val credentials = CopyOnWriteArrayList<String>()
        val server = HttpServer.create(InetSocketAddress("127.0.0.1", 0), 0)
        server.createContext("/translate") { exchange ->
            val query = exchange.requestURI.rawQuery.split('&').associate { entry ->
                val pair = entry.split('=', limit = 2)
                pair[0] to URLDecoder.decode(pair.getOrElse(1) { "" }, "UTF-8")
            }
            parts.add(query.getValue("q"))
            targets.add(query.getValue("tl"))
            credentials.add(exchange.requestHeaders.getFirst("Authorization").orEmpty() + exchange.requestHeaders.getFirst("Cookie").orEmpty())
            val segment = JsonArray().apply { add(JsonPrimitive(query.getValue("q"))) }
            val response = JsonArray().apply { add(JsonArray().apply { add(segment) }) }.toString().toByteArray(Charsets.UTF_8)
            exchange.sendResponseHeaders(200, response.size.toLong())
            exchange.responseBody.use { it.write(response) }
        }
        server.start()
        try {
            val marker = "OPENHUB" + "a".repeat(32) + "TOKEN0END"
            val input = "中".repeat(198) + marker + "🙂".repeat(50) + " end"
            val provider = GoogleWebTranslation("http://127.0.0.1:${server.address.port}/translate", 0)
            assertEquals(input, provider.translate(input, "zh-Hant-TW"))
            assertTrue(parts.size > 1)
            assertEquals(1, parts.count { it.contains(marker) })
            assertFalse(parts.any { it.contains('\uFFFD') })
            assertTrue(targets.all { it == "zh-TW" })
            assertTrue(credentials.all { it.isEmpty() })

            parts.clear()
            val markerLikeProse = "OHabcdefX" + "1".repeat(650) + "END"
            val shortMarker = "OH1234abX254END"
            val selection = markerLikeProse + "中".repeat(197) + shortMarker + " trailing text"
            assertEquals(selection, provider.translate(selection, "en"))
            assertTrue(parts.size > 1)
            assertTrue(parts.all { it.toByteArray(Charsets.UTF_8).size <= 600 })
            assertEquals(1, parts.count { it.contains(shortMarker) })
        } finally {
            server.stop(0)
        }
    }

    @Test
    fun 长文本优先在词语边界分段() = runBlocking {
        val parts = CopyOnWriteArrayList<String>()
        val server = HttpServer.create(InetSocketAddress("127.0.0.1", 0), 0)
        server.createContext("/translate") { exchange ->
            val query = exchange.requestURI.rawQuery.split('&').first { it.startsWith("q=") }.substringAfter('=')
            val text = URLDecoder.decode(query, "UTF-8")
            parts.add(text)
            val segment = JsonArray().apply { add(JsonPrimitive(text)) }
            val response = JsonArray().apply { add(JsonArray().apply { add(segment) }) }.toString().toByteArray(Charsets.UTF_8)
            exchange.sendResponseHeaders(200, response.size.toLong())
            exchange.responseBody.use { it.write(response) }
        }
        server.start()
        try {
            val source = ("OpenHub translates repository descriptions safely. ").repeat(18).trim()
            val provider = GoogleWebTranslation("http://127.0.0.1:${server.address.port}/translate", 0)
            assertEquals(source, provider.translate(source, "en"))
            assertTrue(parts.size > 1)
            assertTrue(parts.dropLast(1).all { it.last().isWhitespace() || it.last() in ".!?;" })
            assertTrue(parts.all { it.toByteArray(Charsets.UTF_8).size <= 600 })
        } finally {
            server.stop(0)
        }
    }

    @Test
    fun 服务裁去分段边缘空白时仍保留句间空格() = runBlocking {
        val parts = CopyOnWriteArrayList<String>()
        val server = HttpServer.create(InetSocketAddress("127.0.0.1", 0), 0)
        server.createContext("/translate") { exchange ->
            val query = exchange.requestURI.rawQuery.split('&').first { it.startsWith("q=") }.substringAfter('=')
            val text = URLDecoder.decode(query, "UTF-8")
            parts.add(text)
            val segment = JsonArray().apply { add(JsonPrimitive(text.trim())) }
            val response = JsonArray().apply { add(JsonArray().apply { add(segment) }) }.toString().toByteArray(Charsets.UTF_8)
            exchange.sendResponseHeaders(200, response.size.toLong())
            exchange.responseBody.use { it.write(response) }
        }
        server.start()
        try {
            val source = "  " + ("First sentence. Second sentence! Third sentence? ").repeat(15).trim() +
                " ".repeat(650) + "Last paragraph.\n"
            val provider = GoogleWebTranslation("http://127.0.0.1:${server.address.port}/translate", 0)
            assertEquals(source, provider.translate(source, "en"))
            assertTrue(parts.size > 1)
            assertTrue(parts.all { !it.first().isWhitespace() && !it.last().isWhitespace() })
            assertTrue(parts.all { it.toByteArray(Charsets.UTF_8).size <= 600 })
        } finally {
            server.stop(0)
        }
    }

    @Test
    fun 会话失效后不发送后续分段() = runBlocking {
        val current = AtomicBoolean(true)
        val calls = CopyOnWriteArrayList<String>()
        val server = HttpServer.create(InetSocketAddress("127.0.0.1", 0), 0)
        server.createContext("/translate") { exchange ->
            calls.add(exchange.requestURI.path)
            current.set(false)
            val response = """[[["first response"]]]""".toByteArray(Charsets.UTF_8)
            exchange.sendResponseHeaders(200, response.size.toLong())
            exchange.responseBody.use { it.write(response) }
        }
        server.start()
        try {
            val provider = GoogleWebTranslation("http://127.0.0.1:${server.address.port}/translate", 0)
            assertThrows(CancellationException::class.java) {
                runBlocking { provider.translate("First sentence. ".repeat(50), "en") { current.get() } }
            }
            assertEquals(1, calls.size)
        } finally {
            server.stop(0)
        }
    }

    @Test
    fun 限流错误不会重试或返回部分译文() = runBlocking {
        val calls = CopyOnWriteArrayList<String>()
        val server = HttpServer.create(InetSocketAddress("127.0.0.1", 0), 0)
        server.createContext("/translate") { exchange ->
            calls.add(exchange.requestURI.path)
            exchange.sendResponseHeaders(429, -1)
            exchange.close()
        }
        server.start()
        try {
            val provider = GoogleWebTranslation("http://127.0.0.1:${server.address.port}/translate", 0)
            assertThrows(GoogleWebRateLimitException::class.java) { runBlocking { provider.translate("hello", "en") } }
            assertEquals(1, calls.size)
        } finally {
            server.stop(0)
        }
    }
}
