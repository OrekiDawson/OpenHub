# OpenHub 供应商适配

## 增量维护

OpenHub 维护供应商 ID、品牌、官网、区域、端点、认证和协议证据。每次新增或修订同步更新结构化记录及预设，保留来源、核对日期和验收结果。服务变更时更新其元数据，已有账号继续使用用户保存的地址、模型及凭据。收录仅提供配置入口，供应商的资格、服务质量和适用性由用户判断。

新条目使用本目录的供应商 JSON。`authenticated_route` 表示目标路由无凭据时明确返回 API Key 认证错误，`public_client_confirmed` 表示公开网页的客户端代码展示了接口和用途。真实授权调用的记录单独维护。OpenHub 的目录测试检查预设与共用记录的品牌、地址、认证和默认协议。Twinny 可按 OpenHub 的提交 SHA 读取同一 JSON，将公开字段导入其 Responses 配置并记录来源提交，构建和运行均无需实时读取另一个仓库。两侧使用自身协议适配器与验收记录。

模型由账户在线发现或用户手工填写。定价、分组倍率和上下文限制随服务变化，静态目录不维护这些数据。真实验证仅使用明确授权给测试的凭据，按最小费用和调用范围执行。供应商配置的保存阶段不发起推理。

## KimiArena

[结构化记录](kimiarena.json) · [官网](https://kimiarena.com/) · [接入指南](https://kimiarena.com/custom/codex-guide) · [公开站点配置](https://kimiarena.com/api/v1/settings/public) · [Key 用量查询](https://kimiarena.com/key-usage)

2026-12-09 核对。站点显示品牌为「kimi的赛车小铺」，属于第三方模型 API 聚合服务，在 OpenHub 使用独立的 `kimiarena` 预设。接入指南只对登录用户开放，正文 **BLOCKED**。OpenHub 默认地址为 `https://kimiarena.com`，默认选择 OpenAI Responses，也可选已实测的 Chat Completions。默认主机与当前 Codex 端点一致。OpenHub 通过适配器使用 `/v1`。站点同时提供 `/responses` 与 `/v1/responses`，两者均返回明确的鉴权响应；Twinny 的 Codex 预设采用 `/v1`。地址、协议、模型和 Key 可编辑。

| 能力 | 核对结果 |
| --- | --- |
| OpenAI Responses | `POST /v1/responses` 返回 `401 invalid_api_key`。维护者确认当前 Codex 会话使用该供应商。本地配置为 Responses，Twinny 的官方 Codex 0.174.0 实测 **PASS**。OpenHub 真实推理 **NOT RUN**。 |
| OpenAI Chat Completions | `POST /v1/chat/completions` 返回 `401 invalid_api_key`。Twinny 测试账户返回 `200` 和文本 **PASS**。 |
| Anthropic Messages | `POST /v1/messages` 返回 `401 invalid_api_key`。Twinny 测试账户返回 `403`，该账户 **FAIL**，其他账户能力 **UNKNOWN**。 |
| Gemini 原生 API | `GET /v1beta/models` 返回 `401 invalid_api_key`。Twinny 测试 Key 返回 `400`；其他账户及生成支持 **UNKNOWN**。 |
| OpenAI 模型列表 | `GET /v1/models` 返回 `401 invalid_api_key`。Twinny 的鉴权列表 **PASS**；OpenHub 实户请求 **NOT RUN**。 |
| 流式输出 | Twinny 通过官方 Codex 验证 Responses 流式输出 **PASS**。 |
| 工具调用 | Responses 返回带调用 ID 的函数调用 **PASS**。实际执行工具和提交工具结果 **NOT RUN**。 |
| 推理强度 | Responses 接受并回显 `reasoning.effort=low` **PASS**。实际强度和其他档位 **UNKNOWN**。 |
| 余额和额度 | 公开 Key 用量页面以 Bearer API Key 请求 `GET /v1/usage`，展示钱包余额或配额。匿名请求返回 `401 invalid_api_key`，实户查询 **NOT RUN**。 |

跨项目实测来源为 [Twinny 流式和模型列表验收](https://github.com/OrekiDawson/Twinny/commit/ca37f6ec7e17a3733cbd70ada58f79e76129e8d2)及[协议与工具调用验收](https://github.com/OrekiDawson/Twinny/commit/3f59530c6e4d55e4f4edfe8dec8855ff24f41dcc)。

OpenHub 在 API 37 AVD 验证了 KimiArena 的预设选择、默认地址与协议，以及自定义地址和模型的保存。Android 12L 的同项测试使用 [#43](https://github.com/OrekiDawson/OpenHub/pull/43) 候选实现 **PASS**。这两次配置测试均使用虚拟凭据。

用量页面只是站点参考链接，OpenHub 不代为读取余额。协议适配器的模拟验证用于检查路径和响应处理，授权成功、模型可用性与计费仍以真实账号的验证为准。

## Google Gemini

[结构化记录](google-gemini.json) · [生成接口](https://ai.google.dev/api/generate-content) · [模型列表](https://ai.google.dev/api/models)

2026-12-10 核对。官方 Google AI Studio 预设使用原生 Gemini Developer API。可编辑 Base URL，可通过 API Key 分页发现模型或手动输入模型 ID。模型列表提供的上下文信息优先于第三方目录。仅有 generateContent 方法时，文本输出能力仍待确认。请求通过 x-goog-api-key 标头传递密钥，配置和在线发送沿用 OpenHub 的账号隔离与确认流程。

Gemini 客户端模块目前仅发布 beta。OpenHub 使用现有稳定版 Koog 的 HTTP 传输，按官方协议发送非流式翻译和模型列表请求。Windows 定向 JUnit 已验证模型分页、原生生成、认证标头、输出上限和取消发送。Android 12L AVD 已通过预设选择和编辑保存，使用虚拟凭据。官方真实推理 **NOT RUN**。KimiArena 原生 Gemini 支持仍以其独立证据记录为准。

## xAI · Grok、Groq 与 Cerebras

2026-12-10 核对。三个已有目录条目提供可编辑的官方 Base URL、Bearer API Key、模型列表与 Chat Completions。为已保存的手工账户保留原服务区域、地址、协议和密钥。设置页显示已有公开链接的供应商官网、接入文档和 API Key 管理入口。仅提供服务控制台时，使用控制台入口。供应商有公开计费或用量页面时也提供入口。 多地区供应商仅在已核对对应地区账单地址时展示该入口。Android 12L 已验证旧 Groq 配置可编辑，以及新选择才带入官方默认地址和协议。

| 供应商 | Base URL | 匿名模型列表 / 空生成请求 | 证据 |
| --- | --- | --- | --- |
| xAI · Grok | https://api.x.ai/v1 | 401 / 400 | [结构化记录](xai.json)、[生成](https://docs.grok.com/developers/rest-api-reference/inference/chat-completions)、[模型](https://docs.grok.com/developers/rest-api-reference/inference/models) |
| Groq | https://api.groq.com/openai/v1 | 401 / 401 | [结构化记录](groq.json)、[兼容说明](https://console.groq.com/docs/openai)、[模型](https://console.groq.com/docs/api-reference) |
| Cerebras | https://api.cerebras.ai/v1 | 403 / 401 | [结构化记录](cerebras.json)、[生成](https://inference-docs.cerebras.ai/api-reference/chat-completions)、[模型](https://inference-docs.cerebras.ai/api-reference/models/list-models) |

匿名状态只记录 HTTP 响应。官方实户推理、流式、工具调用及额度查询 **NOT RUN**。Groq Responses 为 beta。xAI 文档提供 Responses，默认保存请求和响应供后续检索，本预设采用 Chat Completions。Twinny 可复用公开元数据，并按自身 Responses 验收决定是否启用。

`888ffbb` 的目录回归验证百炼六个地区均使用同一个已核对的账单控制台，地区各有独立账单地址的条目仍按地区展示。该提交的简体和繁体 GUI 资源覆盖均为 1978/1978。

在 main `7967dfa` 基线上的 #55 组合验收使用 API 37 AVD，再次通过模型筛选、KimiArena 自定义地址与模型、官方 Gemini 配置及 Groq 旧账号兼容四项设置测试。测试使用虚拟凭据，未发起真实推理。

## Together AI

[结构化记录](together.json) · [官方兼容说明](https://docs.together.ai/docs/inference/openai-compatibility) · [项目密钥](https://docs.together.ai/docs/api-keys-authentication)

2026-12-10 核对。全球预设采用 `https://api.together.ai/v1`、Bearer API Key 和 Chat Completions。模型列表兼容裸数组和 `data` 对象，过滤明确用于图片、嵌入或其他非对话用途的类型，保留能力未知的有效模型。非空响应没有有效 ID 时保留上次成功的模型列表。账号可编辑地址、模型和协议，已有自定义端点保留。项目用量入口打开供应商控制台。

全球模型列表和空 Chat Completions 请求的匿名 HTTP 状态均为 401。全球 Responses 有官方说明，空请求返回 400 缺少模型，OpenHub 预设仅开启 Chat Completions。美国域的模型列表和空 Chat Completions 匿名请求返回 404，地区接入等待进一步核验。真实鉴权、推理和项目计费数据查询均为 **NOT RUN**。

## Fireworks AI

[结构化记录](fireworks.json) · [官网](https://fireworks.ai/) · [密钥管理](https://app.fireworks.ai/settings/users/api-keys)

2026-12-10 核对。全球预设使用 `https://api.fireworks.ai/inference/v1`、Bearer API Key 和 Chat Completions。已有手工账号保留原服务区域、地址、模型和凭据。模型目录从同一推理基地址请求 `/models`。模型也可手工填写，包含斜杠的完整标识按原样传递。 [官方兼容说明](https://docs.fireworks.ai/tools-sdks/openai-compatibility)

推理模型列表的匿名请求返回 401，明确要求 API Key。回环测试使用公开报告中的 `data` 响应形状，覆盖路径、鉴权和完整模型标识。官方账号管理目录使用 `/v1/accounts/{account_id}/models`。 [公开响应形状](https://github.com/NousResearch/hermes-agent/issues/68628) · [官方管理接口](https://docs.fireworks.ai/api-reference/list-models)

空 Chat Completions 和 Responses 请求均匿名返回 400。官方文档记录流式输出、工具和推理参数，具体行为取决于协议和模型。OpenHub 预设启用非流式 Chat Completions 翻译，Responses 的官方说明供 Twinny 评估。真实鉴权、推理和用量查询为 **NOT RUN**。 [Chat Completions](https://docs.fireworks.ai/api-reference/post-chatcompletions) · [Responses](https://docs.fireworks.ai/guides/response-api)

## DeepInfra

[结构化记录](deepinfra.json) · [官网](https://deepinfra.com/) · [密钥管理](https://deepinfra.com/dash/keys)

2026-12-10 核对。全球预设使用 `https://api.deepinfra.com/v1/openai`、Bearer API Key 和 Chat Completions。现有账号保留手工地区和已保存配置。官方端点的模型发现和翻译均保留该前缀，自建网关沿用现有版本补全规则。 [Chat Completions](https://docs.deepinfra.com/chat/overview) · [认证](https://docs.deepinfra.com/account/authentication)

公开模型列表返回 200 和 OpenAI `data` 对象，包含带命名空间的模型 ID。公开目录不代表当前 Key 有权调用所有模型，支持单独填写模型 ID。空 Chat Completions 和 Responses 请求均匿名返回 401。预设默认使用 Chat Completions，官方 Responses 文档供 Twinny 评估。真实鉴权、推理和用量查询为 **NOT RUN**。 [公开模型列表](https://api.deepinfra.com/v1/openai/models) · [Responses](https://docs.deepinfra.com/apis/responses)

## SambaNova

[结构化记录](sambanova.json) · [官网](https://sambanova.ai/) · [SambaCloud 控制台与接入指南](https://cloud.sambanova.ai/dashboard) · [密钥管理](https://cloud.sambanova.ai/apis)

2026-12-10 核对。SambaCloud 全球预设使用 `https://api.sambanova.ai/v1`、Bearer API Key 和 Chat Completions。现有账号保留手工地区和已保存配置。公开模型列表返回 200 和 OpenAI `data` 对象，缺少标准 SDK 类型所需的 `created`。OpenHub 通过已有 Koog HTTP 传输读取模型 ID 和有效上下文长度，用户还可手工输入模型。 [公开模型列表](https://api.sambanova.ai/v1/models)

空 Chat Completions 和 Responses 请求均匿名返回 400。OpenHub 预设默认使用 Chat Completions。官方 Responses 证据供 Twinny 评估。OpenHub 的真实鉴权、推理与用量查询均为 **NOT RUN**。 [官方 Responses 说明](https://sambanova.ai/blog/build-faster-coding-agents-with-sambanovas-responses-api)
