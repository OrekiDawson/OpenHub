package com.thirtydegreesray.openhub.translation

import com.google.gson.JsonArray
import com.google.gson.JsonPrimitive
import com.sun.net.httpserver.HttpServer
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test
import java.net.InetSocketAddress
import java.net.URLDecoder
import java.util.concurrent.CopyOnWriteArrayList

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
