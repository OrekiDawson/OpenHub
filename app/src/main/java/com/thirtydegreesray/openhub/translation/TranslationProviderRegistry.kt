package com.thirtydegreesray.openhub.translation

enum class TranslationProviderCategory {
    OFFICIAL_PLATFORM,
    CLOUD_PLATFORM,
    AGGREGATOR,
    THIRD_PARTY_RELAY,
    SELF_HOSTED,
    CUSTOM,
}

enum class TranslationPresetStatus {
    METADATA_VERIFIED,
    NEEDS_VERIFICATION,
    LEGACY_ENDPOINT,
}

enum class TranslationValidationState {
    NOT_RUN,
    MOCK_VERIFIED,
    REAL_API_VERIFIED,
}

data class TranslationServiceRegion(
    val id: String,
    val nativeName: String,
    val baseUrl: String,
    val apiConsoleUrl: String,
    val apiKeyUrl: String,
    val documentationUrl: String,
    val protocols: Set<TranslationProtocol>,
    val sourceUrl: String,
    val protocolBaseUrls: Map<TranslationProtocol, String> = emptyMap(),
    val authentication: TranslationAuthentication = TranslationAuthentication.BEARER_API_KEY,
    val requiresWorkspaceHost: Boolean = false,
    val status: TranslationPresetStatus = TranslationPresetStatus.NEEDS_VERIFICATION,
    val validationState: TranslationValidationState = TranslationValidationState.NOT_RUN,
    val defaultProtocol: TranslationProtocol? = null,
    val billingUrl: String? = null,
)

enum class TranslationAuthentication {
    BEARER_API_KEY,
    ANTHROPIC_API_KEY_HEADER,
    GOOGLE_API_KEY_HEADER,
    CUSTOM,
}

data class TranslationProviderPreset(
    val id: String,
    val brandName: String,
    val category: TranslationProviderCategory,
    val iconResourceName: String,
    val officialWebsite: String,
    val billingUrl: String?,
    val regions: List<TranslationServiceRegion>,
    val status: TranslationPresetStatus = TranslationPresetStatus.NEEDS_VERIFICATION,
    val validationState: TranslationValidationState = TranslationValidationState.NOT_RUN,
) {
    /** 多地区账号只使用明确对应所选地区的账单地址。 */
    internal fun billingPage(region: TranslationServiceRegion?): String? =
        region?.billingUrl ?: billingUrl?.takeIf {
            region != null && (regions.singleOrNull()?.id == region.id || it == region.apiConsoleUrl)
        }
}

/**
 * 版本化服务目录。它只提供可核对的初始地址；不会限制模型名称，也不覆盖用户保存的账号配置。
 * 订阅类编码套餐未预置，因为其条款未确认允许在 OpenHub 内用于内容翻译。
 */
object TranslationProviderRegistry {
    const val CATALOG_VERSION = 4

    private val openAiProtocols = setOf(TranslationProtocol.OPENAI_AUTO)
    private val chatProtocol = setOf(TranslationProtocol.OPENAI_CHAT_COMPLETIONS)
    private val geminiProtocol = setOf(TranslationProtocol.GEMINI_NATIVE)
    private val chatAndResponses = setOf(
        TranslationProtocol.OPENAI_CHAT_COMPLETIONS,
        TranslationProtocol.OPENAI_RESPONSES,
    )
    private val anthropicProtocol = setOf(TranslationProtocol.ANTHROPIC_MESSAGES)

    val providers: List<TranslationProviderPreset> = listOf(
        TranslationProviderPreset(
            id = "openai",
            brandName = "OpenAI",
            category = TranslationProviderCategory.OFFICIAL_PLATFORM,
            iconResourceName = "provider_openai",
            officialWebsite = "https://openai.com/",
            billingUrl = "https://platform.openai.com/settings/organization/billing/overview",
            regions = listOf(region("global", "Global", "https://api.openai.com/v1", "https://platform.openai.com/", "https://platform.openai.com/api-keys", "https://platform.openai.com/docs/api-reference", openAiProtocols + chatAndResponses, "https://platform.openai.com/docs/api-reference")),
        ),
        TranslationProviderPreset(
            id = "anthropic",
            brandName = "Anthropic",
            category = TranslationProviderCategory.OFFICIAL_PLATFORM,
            iconResourceName = "provider_anthropic",
            officialWebsite = "https://www.anthropic.com/",
            billingUrl = "https://console.anthropic.com/settings/billing",
            regions = listOf(region("global", "Global", "https://api.anthropic.com", "https://console.anthropic.com/", "https://console.anthropic.com/settings/keys", "https://docs.anthropic.com/en/api", anthropicProtocol, "https://docs.anthropic.com/en/api", authentication = TranslationAuthentication.ANTHROPIC_API_KEY_HEADER)),
        ),
        TranslationProviderPreset(
            id = "google-gemini",
            brandName = "Google Gemini",
            category = TranslationProviderCategory.OFFICIAL_PLATFORM,
            iconResourceName = "provider_generic",
            officialWebsite = "https://ai.google.dev/",
            billingUrl = null,
            regions = listOf(region(
                "global", "Global", "https://generativelanguage.googleapis.com", "https://aistudio.google.com/",
                "https://aistudio.google.com/api-keys", "https://ai.google.dev/api", geminiProtocol,
                "https://ai.google.dev/api/generate-content", authentication = TranslationAuthentication.GOOGLE_API_KEY_HEADER,
                status = TranslationPresetStatus.METADATA_VERIFIED,
            ).copy(defaultProtocol = TranslationProtocol.GEMINI_NATIVE)),
            status = TranslationPresetStatus.METADATA_VERIFIED,
        ),
        TranslationProviderPreset(
            id = "qwen-bailian",
            brandName = "阿里云百炼（通义千问）",
            category = TranslationProviderCategory.OFFICIAL_PLATFORM,
            iconResourceName = "provider_qwen",
            officialWebsite = "https://www.alibabacloud.com/zh/product/modelstudio",
            billingUrl = "https://bailian.console.aliyun.com/",
            regions = listOf(
                region("cn-beijing", "中国大陆 · 北京", "https://dashscope.aliyuncs.com/compatible-mode/v1", "https://bailian.console.aliyun.com/", "https://bailian.console.aliyun.com/", "https://help.aliyun.com/zh/model-studio/base-url", openAiProtocols + chatProtocol, "https://help.aliyun.com/zh/model-studio/base-url", mapOf(TranslationProtocol.ANTHROPIC_MESSAGES to "https://dashscope.aliyuncs.com/apps/anthropic")),
                region("ap-southeast-1", "新加坡", "https://dashscope-intl.aliyuncs.com/compatible-mode/v1", "https://bailian.console.aliyun.com/", "https://bailian.console.aliyun.com/", "https://help.aliyun.com/zh/model-studio/base-url", openAiProtocols + chatProtocol, "https://help.aliyun.com/zh/model-studio/base-url", mapOf(TranslationProtocol.ANTHROPIC_MESSAGES to "https://dashscope-intl.aliyuncs.com/apps/anthropic")),
                region("us-east-1", "美国 · 弗吉尼亚", "https://dashscope-us.aliyuncs.com/compatible-mode/v1", "https://bailian.console.aliyun.com/", "https://bailian.console.aliyun.com/", "https://help.aliyun.com/zh/model-studio/base-url", openAiProtocols + chatProtocol, "https://help.aliyun.com/zh/model-studio/base-url", mapOf(TranslationProtocol.ANTHROPIC_MESSAGES to "https://dashscope-us.aliyuncs.com/apps/anthropic")),
                region("cn-hongkong", "中国香港", "https://cn-hongkong.dashscope.aliyuncs.com/compatible-mode/v1", "https://bailian.console.aliyun.com/", "https://bailian.console.aliyun.com/", "https://help.aliyun.com/zh/model-studio/base-url", openAiProtocols + chatProtocol, "https://help.aliyun.com/zh/model-studio/base-url", mapOf(TranslationProtocol.ANTHROPIC_MESSAGES to "https://cn-hongkong.dashscope.aliyuncs.com/apps/anthropic")),
                region("ap-northeast-1", "日本 · 东京", "https://{WorkspaceId}.ap-northeast-1.maas.aliyuncs.com/compatible-mode/v1", "https://bailian.console.aliyun.com/", "https://bailian.console.aliyun.com/", "https://help.aliyun.com/zh/model-studio/regions/", chatProtocol, "https://help.aliyun.com/zh/model-studio/regions/", requiresWorkspaceHost = true),
                region("eu-central-1", "德国 · 法兰克福", "https://{WorkspaceId}.eu-central-1.maas.aliyuncs.com/compatible-mode/v1", "https://bailian.console.aliyun.com/", "https://bailian.console.aliyun.com/", "https://help.aliyun.com/zh/model-studio/regions/", chatProtocol, "https://help.aliyun.com/zh/model-studio/regions/", requiresWorkspaceHost = true),
            ),
        ),
        TranslationProviderPreset(
            id = "zhipu-glm",
            brandName = "智谱 GLM",
            category = TranslationProviderCategory.OFFICIAL_PLATFORM,
            iconResourceName = "provider_zhipu",
            officialWebsite = "https://www.zhipuai.cn/",
            billingUrl = null,
            regions = listOf(
                region("mainland", "中国大陆", "https://open.bigmodel.cn/api/paas/v4", "https://bigmodel.cn/", "https://bigmodel.cn/", "https://docs.bigmodel.cn/", chatProtocol, "https://docs.bigmodel.cn/cn/best-practice/case/ai-search-engine")
                    .copy(billingUrl = "https://bigmodel.cn/finance/balance"),
                region("international", "国际 · Z.AI", "https://api.z.ai/api/paas/v4", "https://z.ai/", "https://z.ai/", "https://docs.z.ai/", chatProtocol, "https://docs.z.ai/"),
            ),
            status = TranslationPresetStatus.METADATA_VERIFIED,
        ),
        TranslationProviderPreset(
            id = "moonshot-kimi",
            brandName = "月之暗面 Kimi",
            category = TranslationProviderCategory.OFFICIAL_PLATFORM,
            iconResourceName = "provider_kimi",
            officialWebsite = "https://www.moonshot.cn/",
            billingUrl = "https://platform.kimi.com/",
            regions = listOf(
                region("mainland", "中国大陆", "https://api.moonshot.cn/v1", "https://platform.moonshot.cn/", "https://platform.moonshot.cn/", "https://platform.moonshot.cn/docs", chatProtocol, "https://www.kimi.ai/help/kimi-api/api-troubleshooting"),
                region("international", "国际", "https://api.moonshot.ai/v1", "https://platform.moonshot.ai/", "https://platform.moonshot.ai/", "https://platform.moonshot.ai/docs", chatProtocol, "https://www.kimi.ai/help/kimi-api/api-troubleshooting"),
            ),
        ),
        TranslationProviderPreset(
            id = "siliconflow",
            brandName = "硅基流动",
            category = TranslationProviderCategory.AGGREGATOR,
            iconResourceName = "provider_siliconflow",
            officialWebsite = "https://www.siliconflow.cn/",
            billingUrl = null,
            regions = listOf(
                region("mainland", "中国大陆", "https://api.siliconflow.cn/v1", "https://cloud.siliconflow.cn/", "https://cloud.siliconflow.cn/account/ak", "https://docs.siliconflow.cn/docs/userguide/quickstart", chatProtocol, "https://docs.siliconflow.cn/docs/userguide/quickstart")
                    .copy(billingUrl = "https://cloud.siliconflow.cn/account/expense"),
                region("international", "International", "https://api.siliconflow.com/v1",
                    "https://cloud.siliconflow.com/", "https://cloud.siliconflow.com/account/ak",
                    "https://docs.siliconflow.com/en/api-reference/chat-completions/chat-completions", chatProtocol,
                    "https://docs.siliconflow.com/en/api-reference/chat-completions/chat-completions",
                    status = TranslationPresetStatus.METADATA_VERIFIED),
            ),
        ),
        TranslationProviderPreset(
            id = "hunyuan",
            brandName = "腾讯混元",
            category = TranslationProviderCategory.OFFICIAL_PLATFORM,
            iconResourceName = "provider_hunyuan",
            officialWebsite = "https://hunyuan.tencent.com/",
            billingUrl = "https://console.cloud.tencent.com/hunyuan",
            regions = listOf(region("mainland-legacy", "中国大陆 · 旧版 OpenAI 兼容入口", "https://api.hunyuan.cloud.tencent.com/v1", "https://console.cloud.tencent.com/hunyuan", "https://console.cloud.tencent.com/hunyuan", "https://cloud.tencent.com/document/product/1729/111007", chatProtocol, "https://cloud.tencent.com/document/product/1729/111007")),
            status = TranslationPresetStatus.LEGACY_ENDPOINT,
        ),
        TranslationProviderPreset(
            id = "deepseek",
            brandName = "DeepSeek",
            category = TranslationProviderCategory.OFFICIAL_PLATFORM,
            iconResourceName = "provider_deepseek",
            officialWebsite = "https://www.deepseek.com/",
            billingUrl = "https://platform.deepseek.com/",
            regions = listOf(region("global", "Global", "https://api.deepseek.com", "https://platform.deepseek.com/", "https://platform.deepseek.com/api_keys", "https://api-docs.deepseek.com/", chatAndResponses, "https://api-docs.deepseek.com/guides/responses_api/")),
        ),
        TranslationProviderPreset(
            id = "openrouter",
            brandName = "OpenRouter",
            category = TranslationProviderCategory.AGGREGATOR,
            iconResourceName = "provider_openrouter",
            officialWebsite = "https://openrouter.ai/",
            billingUrl = "https://openrouter.ai/credits",
            regions = listOf(region("global", "Global", "https://openrouter.ai/api/v1", "https://openrouter.ai/", "https://openrouter.ai/settings/keys", "https://openrouter.ai/docs", chatProtocol, "https://openrouter.ai/docs")),
        ),
        TranslationProviderPreset(
            id = "kimiarena",
            brandName = "kimi的赛车小铺",
            category = TranslationProviderCategory.AGGREGATOR,
            iconResourceName = "provider_generic",
            officialWebsite = "https://kimiarena.com/",
            billingUrl = "https://kimiarena.com/key-usage",
            regions = listOf(TranslationServiceRegion(
                id = "default",
                nativeName = "KimiArena",
                baseUrl = "https://kimiarena.com",
                apiConsoleUrl = "https://kimiarena.com/",
                apiKeyUrl = "",
                documentationUrl = "https://kimiarena.com/custom/codex-guide",
                protocols = chatAndResponses,
                sourceUrl = "https://kimiarena.com/api/v1/settings/public",
                status = TranslationPresetStatus.METADATA_VERIFIED,
                defaultProtocol = TranslationProtocol.OPENAI_RESPONSES,
            )),
            status = TranslationPresetStatus.METADATA_VERIFIED,
        ),
        TranslationProviderPreset(
            id = "minimax-cn",
            brandName = "MiniMax",
            category = TranslationProviderCategory.OFFICIAL_PLATFORM,
            iconResourceName = "provider_minimax",
            officialWebsite = "https://www.minimaxi.com/",
            billingUrl = null,
            regions = listOf(
                region("mainland", "中国大陆", "https://api.minimax.chat/v1", "https://platform.minimaxi.com/", "https://platform.minimaxi.com/", "https://platform.minimaxi.com/document/对话?key=36954880539f4e2ab8b13067", chatProtocol, "https://platform.minimaxi.com/document/对话?key=36954880539f4e2ab8b13067")
                    .copy(billingUrl = "https://platform.minimaxi.com/"),
                region("international", "International", "https://api.minimax.io/v1",
                    "https://platform.minimax.io/", "https://platform.minimax.io/user-center/basic-information/interface-key",
                    "https://platform.minimax.io/docs/api-reference/text-openai-api", chatProtocol,
                    "https://platform.minimax.io/docs/api-reference/text-openai-api",
                    status = TranslationPresetStatus.METADATA_VERIFIED),
            ),
        ),
        TranslationProviderPreset(
            id = "ikun-code",
            brandName = "IKunCode（ikun-code）",
            category = TranslationProviderCategory.THIRD_PARTY_RELAY,
            iconResourceName = "provider_ikun_code",
            officialWebsite = "https://www.ikuncode.cc/",
            billingUrl = "https://api.ikuncode.cc/",
            regions = listOf(region("default", "默认渠道", "https://api.ikuncode.cc", "https://api.ikuncode.cc/", "https://api.ikuncode.cc/", "https://docs.ikuncode.ai/", openAiProtocols + anthropicProtocol, "https://docs.ikuncode.ai/")),
        ),
        TranslationProviderPreset(
            id = "maoli-api",
            brandName = "毛利 API",
            category = TranslationProviderCategory.THIRD_PARTY_RELAY,
            iconResourceName = "provider_maoli",
            officialWebsite = "https://openkun.xyz/",
            billingUrl = null,
            regions = listOf(region("custom-channel", "按渠道配置", "", "", "", "", openAiProtocols + anthropicProtocol, "")),
        ),
        TranslationProviderPreset(
            id = "custom",
            brandName = "自定义供应商",
            category = TranslationProviderCategory.CUSTOM,
            iconResourceName = "provider_custom",
            officialWebsite = "",
            billingUrl = null,
            regions = emptyList(),
        ),
        chatPreset("xai", "xAI · Grok", TranslationProviderCategory.OFFICIAL_PLATFORM,
            "https://x.ai/api", "https://api.x.ai/v1", "https://console.x.ai/", "https://console.x.ai/",
            "https://docs.grok.com/developers/rest-api-reference/inference/chat-completions"),
        chatPreset("groq", "Groq", TranslationProviderCategory.CLOUD_PLATFORM,
            "https://groq.com/", "https://api.groq.com/openai/v1", "https://console.groq.com/", "https://console.groq.com/keys",
            "https://console.groq.com/docs/openai"),
        chatPreset("cerebras", "Cerebras", TranslationProviderCategory.CLOUD_PLATFORM,
            "https://www.cerebras.ai/", "https://api.cerebras.ai/v1", "https://cloud.cerebras.ai/", "https://cloud.cerebras.ai/",
            "https://inference-docs.cerebras.ai/api-reference/chat-completions"),
        // 以下条目先进入目录；官方端点、授权用途和认证方式未核实前不提供可调用预设。
        pending("volcengine-byteplus", "火山引擎 / BytePlus", TranslationProviderCategory.OFFICIAL_PLATFORM),
        pending("baidu-qianfan", "百度千帆", TranslationProviderCategory.OFFICIAL_PLATFORM),
        pending("tencent-tokenhub", "腾讯 TokenHub", TranslationProviderCategory.OFFICIAL_PLATFORM),
        pending("stepfun", "阶跃星辰", TranslationProviderCategory.OFFICIAL_PLATFORM),
        pending("xiaomi-mimo", "小米 MiMo", TranslationProviderCategory.OFFICIAL_PLATFORM),
        pending("meituan-longcat", "美团 LongCat", TranslationProviderCategory.OFFICIAL_PLATFORM),
        pending("baichuan", "百川智能", TranslationProviderCategory.OFFICIAL_PLATFORM),
        pending("01ai", "零一万物", TranslationProviderCategory.OFFICIAL_PLATFORM),
        pending("iflytek-spark", "科大讯飞星火", TranslationProviderCategory.OFFICIAL_PLATFORM),
        pending("sense-nova", "商汤日日新", TranslationProviderCategory.OFFICIAL_PLATFORM),
        pending("mistral", "Mistral AI", TranslationProviderCategory.OFFICIAL_PLATFORM),
        pending("cohere", "Cohere", TranslationProviderCategory.OFFICIAL_PLATFORM),
        pending("perplexity", "Perplexity", TranslationProviderCategory.OFFICIAL_PLATFORM),
        pending("ai21", "AI21 Labs", TranslationProviderCategory.OFFICIAL_PLATFORM),
        pending("azure-foundry", "Azure OpenAI / Foundry", TranslationProviderCategory.CLOUD_PLATFORM),
        pending("vertex-ai", "Google Vertex AI", TranslationProviderCategory.CLOUD_PLATFORM),
        pending("amazon-bedrock", "Amazon Bedrock", TranslationProviderCategory.CLOUD_PLATFORM),
        pending("github-models", "GitHub Models", TranslationProviderCategory.CLOUD_PLATFORM),
        pending("nvidia-nim", "NVIDIA NIM", TranslationProviderCategory.CLOUD_PLATFORM),
        pending("cloudflare-workers-ai", "Cloudflare Workers AI", TranslationProviderCategory.CLOUD_PLATFORM),
        pending("huggingface", "Hugging Face", TranslationProviderCategory.CLOUD_PLATFORM),

        chatPreset("together", "Together AI", TranslationProviderCategory.CLOUD_PLATFORM,
            "https://www.together.ai/", "https://api.together.ai/v1", "https://api.together.ai/",
            "https://api.together.ai/settings/projects/~current/api-keys",
            "https://docs.together.ai/docs/inference/openai-compatibility",
            "https://api.together.ai/settings/projects/~current/cost-analytics"),
        chatPreset("fireworks", "Fireworks AI", TranslationProviderCategory.CLOUD_PLATFORM,
            "https://fireworks.ai/", "https://api.fireworks.ai/inference/v1", "https://app.fireworks.ai/",
            "https://app.fireworks.ai/settings/users/api-keys",
            "https://docs.fireworks.ai/tools-sdks/openai-compatibility"),
        chatPreset("deepinfra", "DeepInfra", TranslationProviderCategory.CLOUD_PLATFORM,
            "https://deepinfra.com/", "https://api.deepinfra.com/v1/openai", "https://deepinfra.com/dash",
            "https://deepinfra.com/dash/keys", "https://docs.deepinfra.com/chat/overview"),
        chatPreset("sambanova", "SambaNova", TranslationProviderCategory.CLOUD_PLATFORM,
            "https://sambanova.ai/", "https://api.sambanova.ai/v1", "https://cloud.sambanova.ai/dashboard",
            "https://cloud.sambanova.ai/apis", "https://cloud.sambanova.ai/dashboard"),
        pending("nebius", "Nebius", TranslationProviderCategory.CLOUD_PLATFORM),
        pending("novita", "Novita AI", TranslationProviderCategory.CLOUD_PLATFORM),
        pending("replicate", "Replicate", TranslationProviderCategory.CLOUD_PLATFORM),
        pending("huaweicloud-modelarts", "华为云 ModelArts", TranslationProviderCategory.CLOUD_PLATFORM),
        pending("modelscope", "ModelScope", TranslationProviderCategory.CLOUD_PLATFORM),
        pending("ppio", "PPIO", TranslationProviderCategory.CLOUD_PLATFORM),
        pending("qiniu-maas", "七牛云", TranslationProviderCategory.CLOUD_PLATFORM),
        pending("ctyun-xirang", "天翼云息壤", TranslationProviderCategory.CLOUD_PLATFORM),
        pending("lanyun-maas", "蓝耘 MaaS", TranslationProviderCategory.CLOUD_PLATFORM),
        pending("aihubmix", "AiHubMix", TranslationProviderCategory.AGGREGATOR),
        pending("dmxapi", "DMXAPI", TranslationProviderCategory.AGGREGATOR),
        pending("302ai", "302.AI", TranslationProviderCategory.AGGREGATOR),
        pending("pixmind", "PixMind", TranslationProviderCategory.AGGREGATOR),
        pending("vercel-ai-gateway", "Vercel AI Gateway", TranslationProviderCategory.AGGREGATOR),
        pending("poe", "Poe", TranslationProviderCategory.AGGREGATOR),
        pending("cherryin", "CherryIN", TranslationProviderCategory.AGGREGATOR),
        pending("burncloud", "BurnCloud", TranslationProviderCategory.AGGREGATOR),
        pending("aionly", "AIOnly", TranslationProviderCategory.AGGREGATOR),
        pending("ocoolai", "ocoolAI", TranslationProviderCategory.AGGREGATOR),
        pending("kkai", "KKAI", TranslationProviderCategory.THIRD_PARTY_RELAY),
        pending("rabbit-api", "兔子 API", TranslationProviderCategory.THIRD_PARTY_RELAY),
        pending("new-api", "New API", TranslationProviderCategory.SELF_HOSTED),
        pending("one-api", "One API", TranslationProviderCategory.SELF_HOSTED),
        pending("litellm", "LiteLLM", TranslationProviderCategory.SELF_HOSTED),
        pending("ollama", "Ollama", TranslationProviderCategory.SELF_HOSTED),
        pending("lm-studio", "LM Studio", TranslationProviderCategory.SELF_HOSTED),
        pending("vllm", "vLLM", TranslationProviderCategory.SELF_HOSTED),
        pending("sglang", "SGLang", TranslationProviderCategory.SELF_HOSTED),
        pending("llama-cpp", "llama.cpp", TranslationProviderCategory.SELF_HOSTED),
        pending("localai", "LocalAI", TranslationProviderCategory.SELF_HOSTED),
        pending("gpustack", "GPUStack", TranslationProviderCategory.SELF_HOSTED),
    )

    fun find(providerId: String): TranslationProviderPreset? = providers.firstOrNull { it.id == providerId }

    private fun region(
        id: String,
        nativeName: String,
        baseUrl: String,
        apiConsoleUrl: String,
        apiKeyUrl: String,
        documentationUrl: String,
        protocols: Set<TranslationProtocol>,
        sourceUrl: String,
        protocolBaseUrls: Map<TranslationProtocol, String> = emptyMap(),
        authentication: TranslationAuthentication = TranslationAuthentication.BEARER_API_KEY,
        requiresWorkspaceHost: Boolean = false,
        status: TranslationPresetStatus = TranslationPresetStatus.NEEDS_VERIFICATION,
    ) = TranslationServiceRegion(id, nativeName, baseUrl, apiConsoleUrl, apiKeyUrl, documentationUrl, protocols, sourceUrl, protocolBaseUrls, authentication, requiresWorkspaceHost, status)

    private fun chatPreset(
        id: String,
        brandName: String,
        category: TranslationProviderCategory,
        website: String,
        baseUrl: String,
        console: String,
        apiKeys: String,
        docs: String,
        billing: String? = null,
    ) = TranslationProviderPreset(
        id = id,
        brandName = brandName,
        category = category,
        iconResourceName = "provider_generic",
        officialWebsite = website,
        billingUrl = null,
        regions = listOf(
            region("global", "Global", baseUrl, console, apiKeys, docs, chatProtocol, docs,
                status = TranslationPresetStatus.METADATA_VERIFIED)
                .copy(defaultProtocol = TranslationProtocol.OPENAI_CHAT_COMPLETIONS, billingUrl = billing),
            manualRegion("custom-endpoint", "自定义服务区域"),
        ),
        status = TranslationPresetStatus.METADATA_VERIFIED,
    )

    private fun pending(
        id: String,
        brandName: String,
        category: TranslationProviderCategory,
    ) = TranslationProviderPreset(
        id = id,
        brandName = brandName,
        category = category,
        iconResourceName = "provider_generic",
        officialWebsite = "",
        billingUrl = null,
        regions = listOf(manualRegion("custom-endpoint", "自定义服务区域")),
        status = TranslationPresetStatus.NEEDS_VERIFICATION,
    )

    private fun manualRegion(id: String, name: String) = TranslationServiceRegion(
        id = id,
        nativeName = name,
        baseUrl = "",
        apiConsoleUrl = "",
        apiKeyUrl = "",
        documentationUrl = "",
        protocols = openAiProtocols + chatProtocol + chatAndResponses + anthropicProtocol + geminiProtocol,
        sourceUrl = "",
        status = TranslationPresetStatus.NEEDS_VERIFICATION,
    )
}
