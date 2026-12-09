# OpenHub 供应商适配

## 增量维护

OpenHub 维护供应商 ID、品牌、官网、区域、端点、认证和协议证据。每次新增或修订同步更新结构化记录及预设，保留来源、核对日期和验收结果。服务变更时更新其元数据，已有账号继续使用用户保存的地址、模型及凭据。收录仅提供配置入口，供应商的资格、服务质量和适用性由用户判断。

新条目使用本目录的供应商 JSON。`authenticated_route` 表示目标路由无凭据时明确返回 API Key 认证错误，`public_client_confirmed` 表示公开网页的客户端代码展示了接口和用途。真实授权调用的记录单独维护。OpenHub 的目录测试检查预设与共用记录的品牌、地址、认证和默认协议。Twinny 可按 OpenHub 的提交 SHA 读取同一 JSON，将公开字段导入其 Responses 配置并记录来源提交，构建和运行均无需实时读取另一个仓库。两侧使用自身协议适配器与验收记录。

模型由账户在线发现或用户手工填写。定价、分组倍率和上下文限制随服务变化，静态目录不维护这些数据。真实验证仅使用明确授权给测试的凭据，按最小费用和调用范围执行。供应商配置的保存阶段不发起推理。

## KimiArena

[结构化记录](kimiarena.json) · [官网](https://kimiarena.com/) · [接入指南](https://kimiarena.com/custom/codex-guide) · [公开站点配置](https://kimiarena.com/api/v1/settings/public) · [Key 用量查询](https://kimiarena.com/key-usage)

2026-12-09 核对。站点显示品牌为「kimi的赛车小铺」，属于第三方模型 API 聚合服务，在 OpenHub 使用独立的 `kimiarena` 预设。接入指南只对登录用户开放，正文 **BLOCKED**。OpenHub 默认地址为 `https://kimiarena.com`，默认选择 OpenAI Responses，与本地已授权的 Codex 端点配置一致。OpenHub 通过适配器使用 `/v1`。站点同时提供 `/responses` 与 `/v1/responses`，两者均返回明确的鉴权响应；Twinny 的 Codex 预设采用 `/v1`。地址、协议、模型和 Key 可编辑。

| 能力 | 核对结果 |
| --- | --- |
| OpenAI Responses | `POST /v1/responses` 返回 `401 invalid_api_key`。维护者确认当前 Codex 会话使用该供应商。本地配置为 Responses，Twinny 的官方 Codex 0.174.0 实测 **PASS**。OpenHub 真实推理 **NOT RUN**。 |
| OpenAI Chat Completions | `POST /v1/chat/completions` 返回 `401 invalid_api_key`。实际请求能力 **UNKNOWN**。 |
| Anthropic Messages | `POST /v1/messages` 返回 `401 invalid_api_key`。适用组别及认证头 **UNKNOWN**。 |
| Gemini 原生 API | `GET /v1beta/models` 返回 `401 invalid_api_key`。Twinny 测试 Key 返回 `400`；其他账户及生成支持 **UNKNOWN**。 |
| OpenAI 模型列表 | `GET /v1/models` 返回 `401 invalid_api_key`。Twinny 的鉴权列表 **PASS**；OpenHub 实户请求 **NOT RUN**。 |
| 流式输出 | Twinny 通过官方 Codex 验证 Responses 流式输出 **PASS**。 |
| 工具调用、推理强度 | 当前没有可核实的字段级实测证据，均为 **UNKNOWN**。 |
| 余额和额度 | 公开 Key 用量页面以 Bearer API Key 请求 `GET /v1/usage`，展示钱包余额或配额。匿名请求返回 `401 invalid_api_key`，实户查询 **NOT RUN**。 |

跨项目实测来源为 [Twinny 验收提交](https://github.com/OrekiDawson/Twinny/commit/ca37f6ec7e17a3733cbd70ada58f79e76129e8d2)。

用量页面只是站点参考链接，OpenHub 不代为读取余额。协议适配器的模拟验证用于检查路径和响应处理，授权成功、模型可用性与计费仍以真实账号的验证为准。
