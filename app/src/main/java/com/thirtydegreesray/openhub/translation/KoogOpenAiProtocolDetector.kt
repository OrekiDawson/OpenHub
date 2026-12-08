package com.thirtydegreesray.openhub.translation

import ai.koog.http.client.KoogHttpClient
import ai.koog.http.client.KoogHttpClientException
import ai.koog.http.client.okhttp.OkHttpKoogHttpClient
import ai.koog.prompt.Prompt
import ai.koog.prompt.executor.clients.openai.OpenAIChatParams
import ai.koog.prompt.executor.clients.openai.OpenAIClientSettings
import ai.koog.prompt.executor.clients.openai.OpenAILLMClient
import ai.koog.prompt.executor.clients.openai.OpenAIResponsesParams
import ai.koog.prompt.executor.llms.MultiLLMPromptExecutor
import ai.koog.prompt.llm.LLMCapability
import ai.koog.prompt.llm.LLMProvider
import ai.koog.prompt.llm.LLModel
import ai.koog.prompt.message.MessagePart
import kotlinx.coroutines.CancellationException

/**
 * 在用户明确执行连接测试时探测服务实际支持的 OpenAI 协议。
 * 探测请求只发送固定短文本，不包含 GitHub 内容；调用方应在界面提示可能产生少量费用。
 */
class KoogOpenAiProtocolDetector(
    private val cache: ProtocolCapabilityCache,
    private val httpClientFactory: KoogHttpClient.Factory = OkHttpKoogHttpClient.Factory(),
) {
    suspend fun detect(account: TranslationAccount, apiKey: String): OpenAiProtocolCapability {
        require(account.protocol == TranslationProtocol.OPENAI_AUTO) { "仅自动模式需要协议探测" }
        OpenAiEndpointAddress.parse(account.baseUrl, account.allowLocalHttp)
        val key = account.capabilityKey()
        cache.get(key)?.let { return it }

        val preferred = if (account.providerId == "openai") {
            listOf(OpenAiProtocolCapability.RESPONSES, OpenAiProtocolCapability.CHAT_COMPLETIONS)
        } else {
            listOf(OpenAiProtocolCapability.CHAT_COMPLETIONS, OpenAiProtocolCapability.RESPONSES)
        }
        var unsupported: KoogHttpClientException? = null
        for (candidate in preferred) {
            try {
                probe(account, apiKey, candidate)
                cache.put(key, candidate)
                return candidate
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (failure: Throwable) {
                val response = failure.findKoogHttpException() ?: throw failure
                if (!response.isExplicitlyUnsupported(candidate)) throw failure
                unsupported = response
            }
        }
        throw IllegalStateException("此端点未明确支持 Chat Completions 或 Responses。", unsupported)
    }

    private suspend fun probe(
        account: TranslationAccount,
        apiKey: String,
        capability: OpenAiProtocolCapability,
    ) {
        val address = OpenAiEndpointAddress.parse(account.baseUrl, account.allowLocalHttp)
        val endpointCapability = when (capability) {
            OpenAiProtocolCapability.CHAT_COMPLETIONS -> LLMCapability.OpenAIEndpoint.Completions
            OpenAiProtocolCapability.RESPONSES -> LLMCapability.OpenAIEndpoint.Responses
        }
        val model = LLModel(LLMProvider.OpenAI, account.modelName, listOf(LLMCapability.Completion, endpointCapability))
        val params = when (capability) {
            OpenAiProtocolCapability.CHAT_COMPLETIONS -> OpenAIChatParams(maxTokens = 8)
            OpenAiProtocolCapability.RESPONSES -> OpenAIResponsesParams(maxTokens = 8)
        }
        val prompt = Prompt.build(id = "openhub-protocol-capability-check", params = params) {
            system("Translate the word hello into Chinese. Return only the translation.")
            user("hello")
        }
        val client = OpenAILLMClient(
            apiKey = apiKey,
            settings = OpenAIClientSettings(
                baseUrl = address.origin,
                chatCompletionsPath = address.chatCompletionsPath,
                responsesAPIPath = address.responsesPath,
                modelsPath = address.modelsPath,
            ),
            httpClientFactory = httpClientFactory,
        )
        try {
            val answer = MultiLLMPromptExecutor(client).execute(prompt, model)
            check(answer.parts.filterIsInstance<MessagePart.Text>().any { it.text.isNotBlank() }) {
                "协议探测响应未包含文本内容"
            }
        } finally {
            client.close()
        }
    }

    private fun Throwable.findKoogHttpException(): KoogHttpClientException? {
        var current: Throwable? = this
        while (current != null) {
            if (current is KoogHttpClientException) return current
            current = current.cause
        }
        return null
    }

    private fun KoogHttpClientException.isExplicitlyUnsupported(
        capability: OpenAiProtocolCapability,
    ): Boolean {
        val text = errorBody.orEmpty().lowercase()
        val path = when (capability) {
            OpenAiProtocolCapability.CHAT_COMPLETIONS -> "chat/completions"
            OpenAiProtocolCapability.RESPONSES -> "responses"
        }
        val unsupportedStatus = statusCode in setOf(404, 405, 501)
        val routeEvidence = listOf("endpoint", "route", "path", path).any(text::contains)
        val unsupportedEvidence = listOf("not found", "not supported", "unsupported", "unknown", "not implemented")
            .any(text::contains)
        return unsupportedStatus && routeEvidence && unsupportedEvidence
    }
}

internal fun TranslationAccount.capabilityKey() = ProtocolCapabilityKey(
    accountId = id,
    providerId = providerId,
    serviceRegionId = serviceRegionId,
    baseUrl = baseUrl,
    modelName = modelName,
    configVersion = configVersion,
)
