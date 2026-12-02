# OpenHub R001｜独立维护、现代化与全球化完整任务书

本任务书为 2026-12-02 R001 阶段汇报后的执行更新版，整合全部既定要求并继承当前实际进度。以实时仓库状态为准，复用已完成工作，不重复实现；当前 Goal、编号、计时和已有进度保持不变。本轮 GUI 本地化仅完成中文，全球化基础设施保留，内容翻译仍面向多语言。

## 1. 项目基本信息

- 项目：OpenHub；维护者 OrekiDawson；仓库 https://github.com/OrekiDawson/OpenHub

- 直接上游 https://github.com/nikakvo/OpenHub；原始项目 https://github.com/ThirtyDegreesRay/OpenHub；GPL-3.0。

- 中文主导、全球发行；独立 applicationId 为 net.oreki.openhub；默认强调色 #0078D4。

- 快速迭代、PR 原子化、强制 PR/CI/CD/Kody。继承上游有效功能，不从零重写。

## 2. 全局开发规则

维护根目录 AGENTS.md，沿用已有全局规则。

- 中文开发：新增及修改注释、技术文档、Commit、PR、Issue、工作流可读名称与诊断、发行日志使用简体中文；代码标识符、资源键及协议字段用规范英文；保留历史未改代码、版权及署名。

- PR 原子化：一 PR 一明确目标或不可分割功能，必要测试、资源、关联文档一并提交。禁止混入无关功能、重构、依赖及基础设施变更；独立审查、验证、合并、回滚；明确依赖顺序，不机械碎片化。已有对应 PR 直接修复，不重复创建。有效 Kody 意见修根因。

- 快速迭代：按改动范围最小必要验证，避免过度审计与无效重复测试；浏览器/AVD 尽量后台运行，不抢占用户桌面。禁止伪造任何结果，未执行标 NOT RUN。

- Kodus CLI 仅禁止产生额外费用的指令；免费读取已有审查意见、状态及结果，认证、规则和配置管理均允许。无法确认是否额外收费时不自动执行。GitHub Kody App 仍为默认自动审查渠道，不重复触发付费审查，不高频轮询。

## 3. P0：强制质量门禁

优先收口现有 PR #2（CI/CD 基础设施），同时允许其他已达到 Ready for review 的独立 PR 继续审查，不让门禁修复或 README 排序阻塞送审。先刷新各 PR 最新 HEAD、实际 CI/CD、Kody、Ruleset 和候选包结果；不把 GitHub API EOF 当作检查失败或通过。当前 PR #2 HEAD 为 `5ddd577`，将候选构建与 API 37 x86_64 AVD 安装迁移到 Intel macOS runner。前一提交 `3d82efc` 的 [运行 46885957837](https://github.com/OrekiDawson/OpenHub/actions/runs/46885957837) 中 CI 和 APK 构建/包名/版本/签名校验通过，但标准 `ubuntu-latest` 没有可读写 `/dev/kvm`，KVM 检查失败，模拟器安装步骤被跳过；新 HEAD 的检查等待 GitHub 实际结果，不预判通过。

### Ruleset

创建并实际启用「OpenHub 强制质量门禁」，Active，保护 main 与正式维护分支。强制 PR，禁止直接推送、强推、删除及管理员/自动化绕过；强制 CI、CD 候选包、Kody 及解决有效审查线程，合并前满足最新目标分支验证。单人维护不额外强制人工审批人数。真实 Required Status Checks 名称与可信来源绑定，禁止伪造同名状态、跳过任务或关闭门禁。
门禁迁移：保留已有有效旧门禁，在承载新工作流的基础设施 PR 中预验证 CI/CD/Kody，并按旧有效门禁及必要候选验证合并基础设施 PR；不要求该 PR 先满足尚无法在目标分支产生的新检查。合并后，在面向受保护目标分支的代表性真实 PR 最新 HEAD 上核对检查名称和可信来源，并确认所有适用的必需任务（包括候选 APK 安装验证）均在合并前实际触发、执行且通过。任务仅“结束”不算通过；失败、跳过、取消、neutral、缺失或未执行均不得启用新门禁。满足上述条件后再绑定并启用新 Required Status Checks，确认其他 PR 仍能满足门禁；完成安全过渡前保留旧有效检查。若新检查已提前设为必需且不可达，先核实实际 Ruleset、依赖链和替代保护，再在授权范围内只纠正不可达配置，同时保留等价有效旧门禁和 PR 审查；不得关闭必要质量保障、伪造状态、直接推送或绕过规则。无法确认安全迁移时报告 BLOCKED，不自行绕过。

### CI

检查已有工作流而非重复建设，PR 创建、重新打开、新增提交及 main 合并触发相应验证。核实 Wrapper、工具链、缓存；Kotlin/Java 编译、发行变体构建、Lint、单元及必要回归测试、i18n、Matrix ASCII、禁止新增 Java 业务、Manifest/SDK/ABI/应用 ID、候选 APK 完整性。建立稳定唯一汇总门禁，必需任务实际执行且通过；禁止 continue-on-error、skipped/neutral/NOT RUN 冒充 PASS。失败修复根因。

### CD

合并前：实际发行变体候选 APK、版本号/ID/SDK/ABI/完整性/可安装性、SHA-256、上传 Artifact；使用测试签名，不向 PR 暴露正式密钥。
合并后：仅基于合格 main 提交自动构建、正式签名、校验完整性、中文发行日志、GitHub Releases APK 与 SHA-256 文件；防重复发行及版本冲突，失败可安全重试。未达稳定标准可发 Pre-release，不能冒充稳定版。分离候选门禁和正式发布，避免循环依赖；不允许不可信 PR 获取 Secrets。

### Kody

本账号 Kody 每次审查最新 HEAD；原生检查优先，绑定可信 App；无原生检查时建立可信汇总，核实真实审查完成状态、最新 HEAD、有效 Critical/High 已解决，Medium 已修复或明确处置，有效线程已解决。发表评论或关闭线程不等于审查通过；异常或无法确认时阻断。CI/CD/Kody 并行，全部适用门禁通过才合并。Ready for review 与 Ready to merge 分离：目标基本完成、足够供审查且无已知阻断审阅的严重缺陷即可送审；排队、非阻断补测及无关 PR 不无限拖延送审，合并仍严格满足适用门禁。
提供 Ruleset ID/Active、真实检查名、运行链接及直接推送/不合格合并阻断证据。
全局 High 规则：CI/CD 工作流与合并门禁防死锁。检查 Required Checks 可达性、needs 循环、触发/路径/分支/if 过滤、检查名及来源变化、并发取消、外部审查/审批/Secrets、候选与正式发布依赖及 skipped/neutral/cancelled 等。仅报告实际阻断风险，给出依赖链、触发条件、影响和修复路径；不能读取真实 Ruleset 时标注范围。先检查是否已有等价规则，有则完善而非重复建立。

## 4. P0：现代 Android SDK 与 64 位

minSdk 32（Android 12L）；compileSdk/targetSdk 37（或执行时更高正式稳定 SDK）；最新兼容稳定 AGP、Gradle、Kotlin、JDK、Build Tools，以官方矩阵为准，不默认采用预览工具链或降级。删除 API 32 以下无效分支、资源、依赖；替换废弃 API；适配 edge-to-edge、Predictive Back、Insets、通知权限、前台服务、后台任务、大屏分屏及最新权限安全行为。保留现代系统仍需的兼容处理。
仅支持 arm64-v8a、x86_64，移除 armeabi-v7a、x86 及其他旧式 32 位 ABI。检查直接/传递 native 依赖、实际 APK、16 KB 页兼容及对齐。
纯 JVM/DEX 无天然 ABI 限制，不能凭 abiFilters 宣称禁止 32 位运行；根据实际组成实现，纯 DEX 至少入口检测并阻止 32 位环境进入业务、明确提示。安装阻断须真实验证，区分禁止安装与运行。
验证 Manifest、SDK、DEX、ABI、原生库、64 位真机/x86_64 AVD，必要时 API 32；更新 README。SDK 与 64 位保持原子 PR。

## 5. P0：独立应用身份与更新器

应用 ID 迁移 net.oreki.openhub；检查 Provider authorities、快捷方式、Intent、深度链接、FileProvider、通知、后台任务及相关配置，不机械重命名全 namespace。验证与上游并排安装，不擅自迁移其他应用私有数据。
AppUpdater、发行查询、APK 下载及本项目链接统一指向 https://github.com/OrekiDawson/OpenHub/releases；不再提示上游 APK 为本分支更新。验证自动/手动检查、版本比较、Pre-release、下载、校验安装、断网失败、拒绝不兼容签名。独立发行签名，不信任上游指纹为本分支签名。应用 ID 与更新器分别原子 PR；实际修复后更新 README，不以文档长期代替业务修复。

## 6. P1：全面 Kotlin 化

最终自有 Java 业务源码归零。新增业务、UI、网络、数据、工具类、测试使用 Kotlin；禁止新增 Java 业务文件，修改历史 Java 时原则上迁移完整类；历史未迁移、第三方及生成代码可暂留。
逐模块迁移入口、网络、数据、Repository、认证、GitHub 业务、设置主题、UI 导航、后台任务、更新器；保持 API、数据、数据库、缓存、异常、用户行为等价。优先 Kotlin 空安全、data class、sealed interface、扩展函数、结构化并发；避免大量 !!、无意义 nullable、GlobalScope、无界任务、机械冗余包装、重复逻辑及删除异常处理。无需一次性替换 RxJava；Kotlin 化不等于 Compose 化。

## 7. P1：中文 GUI 本地化与国际化基础

默认 Android 资源简体中文，完整英文；本轮只新增及补齐简体中文、繁体中文 GUI 翻译，要求所有应翻译的自有 GUI 文案 100% 有效覆盖；技术标识、品牌、协议及明确无需翻译的内容除外。保留已有其他语言资源，不删除、不新增、不补全，其他语言不是 R001 验收门禁。长期全球化目标保留。
首次跟随系统，不匹配回退简体中文；App 独立切换、持久化、即时刷新。语言选择器第一项跟随系统；其他已支持语言按 ISO 639-1 两位代码升序，同语言 BCP 47 完整标签升序，显示原生语言名，不把缺失翻译冒充已完成。
中文术语优先参考 GitHub 官方中文文档 https://docs.github.com/zh、https://github.com/maboloshi/github-chinese 的简繁词库及原版 OpenHub 历史资源；未精确匹配的字符串由当前 AI 结合代码、界面和业务语义直接补齐，可语义匹配，不因未匹配而长期回退。简繁分别维护，不以纯字符转换冒充地区本地化。统一术语、记录来源仓库/文件/Commit SHA/许可证，保留应有署名；只复用翻译成果，不引入网页汉化脚本或运行时词库依赖，不额外调用付费翻译 API。
全部用户可见自有文案使用 Android 原生 strings.xml、plurals 等资源，保护占位符、转义、复数、RTL、Unicode、地区格式及长文本。禁止硬编码、默认语言复制冒充翻译、运行时 AI 翻译 GUI；CI 检查资源完整性与合法性，以本轮中文范围为门禁，不因其他历史语言缺失阻断。

## 8. P1：Material 3 与 Fluent 配色

Material 3 组件与紧凑布局，保留功能和信息密度。默认强调色统一常量 #0078D4，RGB(0,120,212)，ARGB #FF0078D4；首次安装使用，明暗跟随系统，保留浅/深/AMOLED、可选系统动态配色；恢复默认回该值，升级保留自定义色。
原位替换 Settings → Appearance → Theme Accent Color 固定色板，不加重复入口。保留右侧预览；HSV 色盘、色相滑块、RGB/HEX 精确输入、完整 24 位 RGB、实时预览、确认/取消、最近颜色、恢复默认、快捷预设。移除旧实现，兼容旧值。
新版 16 色预设彻底替换高饱和旧色板：

| 名称 | HEX |
|---|---|
| 经典蓝 | #0078D4 |
| 海洋蓝 | #2878A8 |
| 靛青 | #5665A8 |
| 雾霾蓝 | #607D9B |
| 青绿色 | #258A8A |
| 翡翠绿 | #32856A |
| 森林绿 | #527D46 |
| 橄榄绿 | #858B48 |
| 琥珀色 | #BB923E |
| 陶土橙 | #C47C45 |
| 砖红色 | #B85B52 |
| 玫瑰色 | #B56183 |
| 薰衣草 | #9275B5 |
| 灰紫色 | #78658F |
| 暖棕色 | #927563 |
| 石板灰 | #697580 |

预设不限制自定义色域。种子色生成浅深语义色板，覆盖工具栏、导航、按钮、开关、卡片、弹窗、Markdown 链接、加载、选中、系统栏；保留成功/失败/警告、CI 和 Git Diff 增删语义色。XML 与可能采用的 Compose 共享状态，实时更新，确保无障碍对比度；不强制全量 Compose 重写。

## 9. P1：Matrix 独立特效

总开关默认关闭并持久化，覆盖侧栏、工具栏、标题、设置、关于及彩蛋；关闭停止动画、回调、渲染，已有页面刷新，修复 Activity/ContextWrapper/生命周期问题。
所有装饰字符仅可打印 ASCII U+0020–U+007E，禁止片假名、平假名、全角、Emoji、Unicode 数学符号等；统一字符池，CI 检查字符集及生成结果。正常标题原文、用户内容、国际化及译文不受限。
默认跟随全局强调色，可独立取色、经典绿、新预设；速度、密度、透明度、预览、即时生效、恢复默认。复用全局取色器，独立持久化，不反向覆盖全局色；禁止硬编码绿及分散字符池。

## 10. P1：多引擎内容翻译中心

与界面 i18n 独立。

### 免费翻译

Google Translate Web：无 Key，标注非官方免费接口，自动识别语言，分段、限流、超时及异常处理，不绕过访问限制。Google ML Kit：免费端侧离线翻译、语言检测、模型下载/删除/空间管理、仅 Wi-Fi 可选、官方署名。按实际引擎能力展示语言，失败保留原文。

### AI

统一采用 JetBrains Koog（https://github.com/JetBrains/koog；https://docs.koog.ai/；https://kotlinlang.org/docs/kotlin-ai-apps-development-overview.html#koog），取代 aallam/openai-kotlin 方案。使用执行时最新兼容稳定版，通过 Gradle Version Catalog 管理；仅引入必要 LLM Client / Prompt Executor，不引入完整 Agent、MCP、工具调用、长期记忆或非必要遥测。复用 Koog 已提供的客户端，迁移完成后移除重复 SDK，检查 Android、R8、依赖及 APK 体积。
统一支持 OpenAI Chat Completions、Responses、Anthropic Messages、Gemini 原生协议及 Koog 可用原生客户端。支持官方及兼容服务、自定义 Base URL、API Key、任意模型 ID、模型动态获取/搜索/刷新/手输，不设白名单。特殊云认证按实际协议适配，不强制伪装成 OpenAI 兼容接口。

### 供应商

采用数据驱动、独立可扩展版本化 Provider Registry。下列 71 项初始预设全部加入，不是上限；国内外版本和其他可用区域分别配置。预设加入不代表真实 API 已验证，不要求逐家核实文档、注册账号、获取 Key、连通性、鉴权、模型获取或真实翻译测试。 先补齐目录完整性及公共注册/加载机制，按 23+22+12+4+10=71 项自动检查；地区实例另计。不把未验证的端点、价格或供应商连接标记为 PASS。

**官方模型平台（23 项）**

中国厂商（15）：DeepSeek、阿里云百炼/Qwen（中国站、国际站及可用地域）、智谱 BigModel/Z.ai、月之暗面 Kimi（中国/国际）、MiniMax（中国/国际）、火山引擎方舟/BytePlus、百度千帆、腾讯 TokenHub/混元、阶跃星辰、小米 MiMo、美团 LongCat、百川智能、零一万物、科大讯飞星火、商汤日日新。

海外（8）：OpenAI、Anthropic、Google Gemini/AI Studio、xAI、Mistral AI、Cohere、Perplexity、AI21 Labs。

**云平台及推理托管（22 项）**

Azure OpenAI/Foundry、Google Vertex AI、Amazon Bedrock、GitHub Models、NVIDIA NIM、Cloudflare Workers AI、Hugging Face Inference Providers、Groq、Cerebras、Together AI、Fireworks AI、DeepInfra、SambaNova、Nebius Token Factory、Novita AI、Replicate、华为云 ModelArts、ModelScope、PPIO、七牛云 AI、天翼云息壤、蓝耘 MaaS。

**商业聚合平台（12 项）**

OpenRouter、SiliconFlow（中国/国际）、AiHubMix、DMXAPI、302.AI、PixMind、Vercel AI Gateway、Poe、CherryIN、BurnCloud、AIOnly、ocoolAI。

**第三方中转站（4 项）**

IKunCode（https://www.ikuncode.cc/）、毛利 API（https://openkun.xyz/）、KKAI（https://kkai-api.apifox.cn/）、兔子 API（https://api.tu-zi.com/）。中转标识明确，不标为官方；可编辑 Base URL，以控制台及已知配置为准。PixMind 官网 https://www.pixmind.io/zh/api-platform/models；OpenAI 兼容 Base URL https://aihub-admin.aimix.pro/api-platform/v1；Anthropic Base URL https://aihub-admin.aimix.pro/api-platform/anthropic；不因 Responses 不支持而判定整体不可用。

**自建网关及本地推理（10 项）**

New API、One API、LiteLLM、Ollama、LM Studio、vLLM、SGLang、llama.cpp、LocalAI、GPUStack。连接用户自建服务，不打包大型推理引擎；保留自定义供应商入口。

**配置与来源**

优先复用 https://github.com/anomalyco/models.dev、https://models.dev/api.json、https://github.com/CherryHQ/cherry-studio、https://github.com/farion1231/cc-switch、https://github.com/anomalyco/opencode 的公开供应商配置，遵守许可证与署名。无需逐家重新核实；无可靠默认端点可留空由用户填写，不猜测。只导入供应商配置，不将模型列表打包进 APK。保留离线内置目录，可版本化更新；不静默修改用户已保存的地址或凭据。官网、控制台、Key 申请、文档、计费余额入口有可靠资料时提供，系统浏览器/Custom Tabs；不代理登录、读取 Cookie、内置邀请码或广告。

品牌、服务区域、协议、账号及模型解耦；国内、国际及多个地域等地位，配置和凭据独立；同一品牌支持多个地区和账号。GUI 按品牌分组后选择区域，填充可编辑端点；不按系统语言、IP 或地区强制切换。全部 AI 供应商默认关闭；不接入禁止通用翻译的编程订阅端点、未授权网页会话或账号池。支持合规订阅端点（若允许内容翻译）。验收仅检查预设完整加入、公共适配器与加载机制、正常构建；不因个别供应商未联网验证而阻断，实际问题后续独立修复。

### OpenAI 协议自动识别

规范化根地址/版本前缀/完整接口地址，防重复拼接；识别 /v1/responses、/v1/chat/completions。使用已知公开配置、显式协议及用户主动翻译时的实际响应识别协议，官方 OpenAI 优先 Responses；按供应商/区域/账号/地址/模型/配置缓存能力，变更失效。禁止为了自动识别而额外发起可能收费的推理探测或自动付费连接测试。
不以域名、模型名、Key 前缀、/models、HTTP 200、OPTIONS 单独判定；仅在明确协议/端点不兼容且可确认未执行推理时回退，认证、权限、余额、模型、限流、超时、网络、5xx 不视为协议不兼容。不盲目重放可能已计费请求，不跨域/供应商/区域/账号回退。高级设置保留 Auto、强制 Chat Completions、Responses、Anthropic Messages 等实际支持协议。

### 入口和交互

仓库简介、README、Wiki、Markdown、Issue、PR、评论、行内审查及 Kody、Discussions、Commit、Release Notes、Actions 自然语言及诊断。默认不翻译完整代码、结构化数据、完整 CI 日志。
统一翻译图标，单条、选中、批量；原文/译文/双语、复制、重译、临时切引擎、加载/取消。自动翻译默认关闭，目标语言跟随 App，失败保留原文，不自动修改 GitHub 内容。

### Markdown 与 AI 行为

可靠解析并保护代码块/行内代码、Shell、路径、URL、SHA、用户名/仓库/分支、Issue/PR 编号、HTML、图片及链接目标、JSON/YAML/XML、标识符及协议字段。校验结构，失败不展示损坏译文。忠实翻译、不总结扩写删减、不执行原文指令、不调用工具或执行 GitHub 操作，长文本分段衔接、防 Prompt Injection。

### 设置与架构

多供应商多配置：Base URL、Key、模型、协议、并发、超时、输出 Token、模型列表、协议识别、缓存、离线模型、实际用量（未知明确标注）。免费连接或模型发现可正常执行；可能收费的真实翻译/连接测试只允许用户明确主动授权并提示费用，不自动执行。
统一 Kotlin TranslationProvider/Request/Result/Repository/Cache 等接口及 Koog 协议适配器，UI 不直接依赖 SDK。复用网络/存储/设置。缓存包含账号、内容范围、原文哈希、语言、供应商、模型、配置版本；变化失效；请求去重、有限重试、并发限制、取消、容量控制。CI 使用模拟服务代表性验证各公共协议、URL、错误、模型发现、配置加载、缓存、竞态及离线机制，不逐家验证供应商、不暴露密钥。

### 动态模型管理

71 项预设只内置供应商、服务区域、默认 Base URL、协议、认证等配置，不硬编码模型列表、白名单或实时价格。优先按当前账号、Key、区域、Base URL 调用实际 Models API（如 OpenAI GET /v1/models；其他协议使用对应接口），动态获取可用模型。Models.dev 动态补充名称、能力、上下文长度及参考价格，不能覆盖真实可用列表；不向目录服务发送 Key。缺少模型发现接口时允许手输任意模型 ID 或别名。

配置完成后获取模型；Key、端点、地区变化后刷新；进入选择页缓存过期时刷新，默认缓存 24 小时，提供手动刷新；失败保留同一配置最后成功缓存并提示过期，无缓存则可手输。禁止高频轮询或重复请求，禁止用付费推理探测模型可用性。支持搜索、收藏、筛选、优先展示文本模型；能力未知的模型允许手动选择，已选模型从列表消失时保留并提示，不擅自切换。价格只显示可靠来源，参考价不等同于中转实际价格。动态模型获取不要求逐供应商验收；仅验证共享机制。

## 11. P0：安全与隐私

GitHub Token 与翻译 Key 完全隔离，Keystore 支撑安全存储，不进入源码、日志、普通配置、备份、APK。GitHub Token 不发给翻译商；私有仓库默认不自动在线翻译，首次发送须告知并授权。不静默跨供应商回退，域名变化重新确认；HTTPS、不关闭 TLS。
多账号凭据/请求/缓存隔离；处理账号切换、页面销毁、重复点击、网络重连、过期响应竞态，结构化并发及取消。不加广告、非必要遥测/上传。合并、删除、发布等高风险操作绑定正确账号、仓库、目标。
供应商各地区、端点及账号凭据隔离，不因目录更新而自动将 Key 发给其他地址；模型目录请求不附带用户 Key。自建本地服务如确需明文 HTTP，须用户显式启用且仅限定该配置，不全局关闭 TLS 校验或自动降级。

## 12. 上游功能保护

保留仓库/分支、文件编辑提交、PR、Issue、Actions/日志/Artifact、Release、Rulesets、分支保护、Secrets、Variables、Deploy Keys、Webhooks、Discussions、Gist、Wiki、用户组织、多账号、通知等有效功能。禁止以现代化、Kotlin 化、国际化、视觉改造为由删减功能或放宽测试；保持上游关系、局部独立可回滚、GPL-3.0 与历史署名。

## 13. Kody 全局及专属规则

沿用既有全局规则，避免重复建立同义规则。

| 规则 | 级别 |
|---|---|
| PR 原子化 | High |
| 禁止新增 Java 业务 | High |
| Kotlin 迁移行为等价 | High |
| 中文开发规范 | Medium |
| 中文 GUI 资源完整性与术语一致性 | High |
| 语言代码排序 | Medium |
| 上游功能保护 | Critical |
| 并发与生命周期安全 | High |
| 账号与凭据安全 | Critical |
| 防止 AI 代码膨胀 | High |
| Matrix ASCII 限制 | High |
| Matrix 开关及配色一致性 | High |
| 全局主题一致性 | Medium |
| SDK 与 ABI 基线 | High |
| 更新源与发行身份 | High |
| 上游同步兼容性 | High |
| 真实验收与发布 | High |
| CI/CD 工作流与合并门禁防死锁（全局） | High |
| Kodus CLI 额外费用控制（全局） | High |
| 动态模型管理与供应商凭据隔离 | High |

意见须说明文件、位置、触发条件、实际影响、修复方向，不重复同一根因；确定性规则交 CI，减少无意义审查，不关闭规则掩盖问题。

## 14. README 与项目文档

以重写的中文 README 为基础，OrekiDawson 维护者视角自然表达，非机械翻译及营销文风；精简堆砌，区分继承/已实现/规划；本仓库发行、Issue、PR、Actions 链接；准确 SDK、64 位、ID、签名、更新源，保留上游署名。业务缺陷实际修复，合并后更新临时限制。

## 15. 原子 PR 拆分及顺序

不是固定 PR 编号，先查实时状态，优先收口，控制挂起数量，不重复创建。五个 PR 已在途时优先收口，不继续新增；本地已完成代码按原子边界保留，待有容量后提交。各 PR 独立送审，不等待无关功能。

- 第一批：优先完成现有 #2 的质量门禁预验证、合并及安全迁移；#1、#4 等独立业务 PR 达到 Ready for review 后即可送审，不以 #3 README 合并为前提。按依赖及真实检查收口 #1/#4/#5/#3；随后将已有 applicationId、更新器与签名、SDK、64 位本地工作按原子边界送审。README 中依赖这些业务行为的说明等对应业务 PR 合并后再按实际状态更新；若 #3 已合并，则另提独立文档 PR。不得把计划写成现状，也不得让 README 阻塞业务 PR 的送审。

- 第二批：Matrix 总开关及生命周期、ASCII、全局取色器及色板、Matrix 配色、i18n 基础、语言排序、简繁中文 GUI 补全（保留其他历史语言）。

- 第三批：翻译核心、Google Web、ML Kit、Koog 公共协议适配、71 项供应商及地域目录、动态模型管理、Markdown 保护、UI/缓存/隔离。

- 第四批：逐模块 Kotlin 化、旧系统清理、Material 3、客户端缺陷。其他 GUI 语言扩充延期，不阻断 R001。
无依赖原子 PR 并行，有依赖注明合并顺序。

## 16. 真实客户端验收

ARM64 真机、x86_64 AVD，Android 17/API 37 或最新稳定版，必要时 API 32；安装启动、独立 ID、上游并存、更新、GitHub 登录、多账号、仓库、PR/Issue、Actions/Artifact、Ruleset、Release、主题/取色器、Matrix 开关/ASCII/配色、简繁中文 GUI、完整英文及语言选择（手动选择英文验证完整英文资源；跟随不受支持的系统语言验证回退简体中文，已支持语言按实际资源匹配）、免费在线/离线翻译、Koog 公共协议模拟、供应商预设加载、动态模型发现、Markdown、凭据隔离。按改动点最小必要验证，正式发行覆盖相关集成。不要求逐家验证 AI 供应商或发起真实付费请求；真实 API 验证须有效授权测试凭据及用户明确授权费用，不擅自读取/暴露、不伪造。浏览器和 AVD 后台运行。

## 17. 交付报告

任务进展、PR/最新 HEAD、原子化边界、CI/CD/Kody 运行链接与结果、候选及正式 APK、applicationId、versionName/versionCode、min/compile/target SDK、ABI、大小、SHA-256、签名、真机/AVD、Kotlin 化和 i18n 进度、未解决问题及阻断。PASS/FAIL/BLOCKED/NOT RUN 区分真实状态；CI PASS 不等于真机 PASS，线程关闭不等于最新 HEAD Kody PASS。 另报告简繁中文有效覆盖率、71 项预设及区域数量、动态模型机制与公共协议测试结果；区分预设已加入、模拟验证通过、实际 API 已验证，不将未逐家验证视作失败，不伪造真实接口 PASS。 报告累计 Goal 遥测耗时、token 使用量及可核实预算；不把遥测当计费工时，不估算无依据费用。区分上游历史缺陷、需求内回归、需求外发现、重复/误报；不把审查线程数当独立 Bug 数。无法刷新状态记为 UNKNOWN/未刷新，保留历史证据及时间；实际未执行才记 NOT RUN。

## 18. 开始执行

立即接续当前 R001，不重新发起 /goal、不重置计时或清零进度。先核实 #2 最新候选包运行并收口门禁，再处理已有 PR 的真实阻断；已有本地实现按原子边界整理，不重复开发。仅执行最小必要验证；全部修改通过 OrekiDawson 本账号 PR、CI、CD、Kody。依照阶段基线推进，不因补测或 API EOF 无限停工，不虚假验收、不绕过门禁。

### 2026-12-02 阶段执行基线

本阶段报告估算整体完成约 25%，没有任何一章可据现有证据认定整体完成。25% 为开发代理结合 18 章实现、验证、交付估算，不是精确验收通过率。更新本基线时 Goal 遥测为 23,512 秒（6 小时 31 分 52 秒）、3,919,158 tokens；是会话遥测，不是计费工时或费用证明。

**现有 PR（阶段快照，执行前刷新最新 HEAD）**

- [#1 Matrix](https://github.com/OrekiDawson/OpenHub/pull/1)：报告 HEAD `f938c195`，历史基础构建/Kody/Socket 有通过记录；最新门禁、实际候选验证及线程状态待核实。

- [#2 质量门禁](https://github.com/OrekiDawson/OpenHub/pull/2)：最新已推送 HEAD `5ddd577`。`3d82efc` 的运行 46885957837 显示 CI 汇总及 Kody 成功，但候选 APK 安装验证因标准 Linux runner 缺少可读写 `/dev/kvm` 而失败，模拟器安装步骤未执行。新 HEAD 的 CI 已通过；运行 [46888320588](https://github.com/OrekiDawson/OpenHub/actions/runs/46888320588) 候选安装步骤仍在 API 37 模拟器上执行，尚无结论；不得沿用旧 HEAD 结果。Kody 当前 HEAD 的 Required Check 尚未观察到通过状态，继续等待 GitHub App 自动审查，不手动触发。

正式发行配置核对：仓库级 Actions Secrets 当前为 0，仓库 Environments 也为 0；正式发行 Job 需要 Keystore Base64、Store Password、Key Alias、Key Password 四项 Secret，且未绑定 Environment。因此正式签名 Release 目前为 BLOCKED，候选包 CI 通过不能替代正式签名及发布。不得把密钥写入仓库；需由维护者安全配置后才能验证正式发行。

- [#3 README](https://github.com/OrekiDawson/OpenHub/pull/3)：报告 HEAD `825040d8`，保持实际已实现和规划区分，应用 ID、更新源业务修复后同步说明。

- [#4 简繁中文](https://github.com/OrekiDawson/OpenHub/pull/4)：最新已推送 HEAD `d772cdb`；本地 Python 资源工具测试 4 项、简繁资源检查各 `1822/1822`、`assembleNormalDebug` 和 `git diff --check` 通过；GitHub [Tests 运行 46888625226](https://github.com/OrekiDawson/OpenHub/actions/runs/46888625226) 成功。该 HEAD 当前 Check Runs 未包含 Ruleset 所需的 CD 候选安装和 Kody 检查；Kody 当前 HEAD 结论及 GUI 真机/AVD 视觉验收未确认，故不能合并。

- [#5 任务书](https://github.com/OrekiDawson/OpenHub/pull/5)：当前 GitHub HEAD `318dd1d6`；本地正在按 Kody 对“启用前必须通过全部必需任务”和“README 不得阻塞业务 PR 送审”的意见修订本任务书。修订尚未推送，不作为远端已解决证据。五个 PR 均非 Draft，但不代表可合并。

本轮通过 GitHub REST API 实际读取 Ruleset ID `28548039`，名称「OpenHub 强制质量门禁」，`enforcement=active`，无 bypass actor，保护 `main`、`release/**`、`maintenance/**`、`stable/**`，要求 PR、最新基线及审查线程解决。Required Status Checks 为 `CI / 必需检查` 与 `CD 候选包 / 安装验证`（Actions App `15368`）、`Kody Code Review`（Kody App `413034`）。PR #4 最新 HEAD 的 Check Runs 暂未包含后两项；quality-gates 工作流尚未进入 main，因此现有 PR 目前不能满足该 Ruleset。PR #2 的新工作流正由其自身 PR 事件运行；必须先使该 PR 的全部检查真实通过，再按安全迁移规则合并并更新其他 PR 基线。正式签名凭据尚未配置，正式发行仍被阻断。未执行直接推送阻断或拒绝合并的主动负向验收，不声称已验证这些行为。

**18 章阶段差距与执行重点**

| 章 | 当前阶段与剩余工作 |
|---|---|
| 1 项目 | Fork 已建立，独立身份本地已有证据，待 PR |
| 2 规则 | 已约定中文、原子 PR、费用控制；实际规则文件待核实 |
| 3 门禁 | Ruleset `28548039` 已实读为 Active；#2 新 HEAD `5ddd577` 候选运行 `46888320588` 尚未得出结论；其他 PR 尚无可满足的全部 Required Checks，需在 #2 验证通过并合入后更新基线 |
| 4 SDK/64 位 | 本地实现；SDK、ABI、16 KB、发行变体待验证 |
| 5 应用身份与更新 | API 37 AVD 独立包安装启动并存已报告 PASS；更新、签名、升级待验证 |
| 6 Kotlin | 更新器已有迁移工作，自有 Java 业务归零未证明 |
| 7 i18n | #4 HEAD `d772cdb` 的资源检查简繁各 1822/1822、GitHub Tests PASS；完整英文、语言回退 GUI、最新 Kody 与实际视觉验收待验证 |
| 8 主题 | 本地取色器/主题改动；待原子 PR、持久化及语义色板验证 |
| 9 Matrix | #1 在途；开关生命周期、重启及配色联动待验收 |
| 10 翻译 | Koog 公共架构部分实现；71 项目录、动态模型、免费引擎、UI 与缓存待完成 |
| 11 安全 | 凭据隔离部分设计；Keystore、私有内容授权及实际客户端隔离待验收 |
| 12 上游保护 | 未完成适用回归，不能宣称全无回归 |
| 13 Kody | 部分历史通过；按最新 HEAD 核实有效意见，不重复付费审查 |
| 14 文档 | #3 在途；与实际应用身份、更新源及发行同步 |
| 15 原子 PR | #1–#5 在途；本地分支按容量和依赖整理 |
| 16 客户端 | AVD 独立安装启动/共存仅有局部历史 PASS；PR #2 `3d82efc` 候选构建及包校验 PASS，但模拟器安装任务因缺少 `/dev/kvm` 未执行；新 Intel macOS runner 等待验证；arm64 真机、登录浏览及 GUI 仍待验收 |
| 17 发行 | 正式签名 APK、Release、SHA-256 与交付清单未验证 |
| 18 Goal | 保持 active，继续执行 |

**下一阶段执行顺序**：先收口 #2 候选 APK 与门禁迁移，刷新 #1/#4/#3/#5 最新状态，优先合并符合门禁的现有 PR；再交付独立应用 ID/更新器、SDK/64 位和主题原子 PR。翻译中心优先完成共享协议、隔离、目录加载、动态模型及模拟验收，完整加入 71 项预设，不逐家联网测试，不发起未授权付费推理。最后按改动范围完成真实客户端、正式签名及发行证据。网络 EOF 时保存本地工作与明确阻断，使用可用合法连接有限重试，禁止假成功。

局部 PASS 仅限报告所述本地 API 37 AVD APK 的安装、启动、与上游并存，不代表正式候选包或全部功能。真实供应商 API 测试按要求不执行，不算失败，也不是 PASS。未提交本地代码不计已交付；未刷新的历史结果与当前 HEAD 区分。
