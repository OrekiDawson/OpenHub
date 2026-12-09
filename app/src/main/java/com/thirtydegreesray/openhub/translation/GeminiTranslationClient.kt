package com.thirtydegreesray.openhub.translation

import ai.koog.http.client.KoogHttpClient
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonArray
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.longOrNull
import kotlinx.serialization.json.put
import java.net.URI

/** 通过 Koog 的稳定 HTTP 传输访问 Gemini 原生协议。 */
internal class GeminiTranslationClient(
    private val account: TranslationAccount,
    private val apiKey: String,
    private val factory: KoogHttpClient.Factory,
) {
    private val origin = OpenAiEndpointAddress.parse(account.baseUrl, account.allowLocalHttp).origin
    private val modelsPath = modelsPath(account.baseUrl)

    suspend fun translate(request: TranslationRequest, instructions: String, content: String): TranslationResult {
        val model = account.modelName.trim().removePrefix("models/")
        require(model.matches(modelId)) { "Gemini 模型 ID 格式无效" }
        val body = buildJsonObject {
            put("systemInstruction", parts(instructions))
            put("contents", buildJsonArray { add(parts(content, "user")) })
            put("generationConfig", buildJsonObject { put("maxOutputTokens", request.outputTokenLimit) })
        }
        return client().use { client ->
            val response = client.post("$modelsPath/$model:generateContent", body, JsonObject::class, JsonObject::class)
            val candidate = (response["candidates"] as? JsonArray)?.firstOrNull() as? JsonObject
            if (candidate?.string("finishReason") == "MAX_TOKENS") throw TranslationOutputLimitException()
            check(candidate?.string("finishReason") == "STOP") { "Gemini 未返回完整译文" }
            val parts = ((candidate["content"] as? JsonObject)?.get("parts") as? JsonArray).orEmpty()
            val translation = parts.filterIsInstance<JsonObject>()
                .filterNot { it.string("thought") == "true" }
                .mapNotNull { it.string("text") }
                .joinToString("").trim()
            check(translation.isNotEmpty()) { "Gemini 未返回译文" }
            val usage = response["usageMetadata"] as? JsonObject
            TranslationResult(
                translation, account.providerId, account.modelName, TranslationProtocol.GEMINI_NATIVE,
                (usage?.get("promptTokenCount") as? JsonPrimitive)?.longOrNull,
                (usage?.get("candidatesTokenCount") as? JsonPrimitive)?.longOrNull,
            )
        }
    }

    suspend fun discover(): List<TranslationModelOption> = client().use { client ->
        val models = mutableListOf<TranslationModelOption>()
        val seenTokens = mutableSetOf<String>()
        var pageToken: String? = null
        do {
            val params = pageToken?.let { mapOf("pageToken" to it) }.orEmpty() + ("pageSize" to "100")
            val response = client.get(modelsPath, JsonObject::class, parameters = params)
            val entries = response["models"] as? JsonArray
            require(entries != null || response.isEmpty()) { "Gemini 模型列表响应无效" }
            for (entry in entries.orEmpty().filterIsInstance<JsonObject>()) {
                val id = entry.string("name")?.removePrefix("models/") ?: continue
                if (!id.matches(modelId)) continue
                val methods = entry["supportedGenerationMethods"] as? JsonArray
                models.add(TranslationModelOption(id, account.providerId, account.serviceRegionId,
                    displayName = entry.string("displayName"),
                    // 生成方法说明模型可接收请求，不能确定输出是否为文本。
                    supportsTextTranslation = false.takeIf { methods != null &&
                        methods.none { (it as? JsonPrimitive)?.contentOrNull == "generateContent" } },
                    contextLength = (entry["inputTokenLimit"] as? JsonPrimitive)?.longOrNull,
                ))
            }
            pageToken = response.string("nextPageToken")?.takeIf(String::isNotBlank)
            require(pageToken == null || (seenTokens.size < 20 && seenTokens.add(pageToken))) { "Gemini 模型列表分页异常" }
        } while (pageToken != null)
        models.distinctBy(TranslationModelOption::id).sortedBy(TranslationModelOption::id)
    }

    private fun client() = factory.create(
        clientName = "Gemini",
        baseUrl = origin,
        headers = mapOf("x-goog-api-key" to apiKey),
    )

    private fun parts(text: String, role: String? = null) = buildJsonObject {
        if (role != null) put("role", role)
        put("parts", buildJsonArray { add(buildJsonObject { put("text", text) }) })
    }

    private fun JsonObject.string(key: String) = (get(key) as? JsonPrimitive)?.contentOrNull

    companion object {
        private val modelId = Regex("[a-zA-Z0-9][a-zA-Z0-9._-]*")
        private val apiVersion = Regex("v[0-9]+(?:beta[0-9]*|alpha[0-9]*)?")

        private fun modelsPath(baseUrl: String): String {
            val segments = URI(baseUrl.trim()).rawPath.orEmpty().split('/').filter(String::isNotBlank).toMutableList()
            if (segments.lastOrNull() == "models") return segments.joinToString("/")
            if (segments.lastOrNull()?.matches(apiVersion) != true) segments.add("v1beta")
            return (segments + "models").joinToString("/")
        }
    }
}
