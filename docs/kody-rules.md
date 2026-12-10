# Kody 规则快照

本文件是 2026-12-09 通过官方 Kodus CLI 回读的快照，实际生效规则和继承以远端配置为准。Pending 为待处理建议，不代表已启用。

## 全局

### Oreki 全局审查基线

- UUID：`6b9b0794-457a-427c-8a07-ff348a8574ce`；状态：active；严重程度：high；范围：pull-request；路径：`**/*`

审查时按目标仓库实际适用的 AGENTS.md 和规范，基于最新 HEAD、有效差异及必要关联代码判断。A 类为低风险文档或非行为变更，核对事实、链接及敏感信息；B 类为构建、CI/CD、审查、发布或共享基础设施，按影响检查权限、并发、幂等、恢复及门禁可达性；C 类为影响核心功能、数据、安全、兼容性或用户关键路径的变更，按实际风险深入审查并核对必要证据。混合变更按影响分别判断，不以扩展名或单一项目业务决定风险。相同 HEAD、有效差异、适用范围和配置已有有效审查时不重复；新增风险和有效变更按需复审。优先有证据的真实缺陷，不以纯风格或无关历史问题阻断。区分 PASS、FAIL、BLOCKED、NOT RUN；审查不等于运行验收。Kody 始终 Balanced，禁止 Heavy 和风险自动路由；正常使用授权额度及 BYOK，禁止擅自购买、充值、升级或切换收费供应商。CI、Kody 和适用安全检查独立运行，由 Ruleset 仲裁，不降低门禁。

### 全局-中文命名与源码治理

- UUID：`723d0b80-caee-4102-9132-daaa987c4eac`；状态：active；严重程度：medium；范围：file；路径：`**/*`

新增的人工维护文件夹、文件名及自主业务代码，在编程语言、编译器、运行时、工具链和跨平台兼容性允许的情况下，默认采用准确、统一、易理解的简体中文命名。
中文命名范围包括文件夹、文件、类、结构体、枚举、接口、Trait、方法、函数、变量、常量、属性、参数及测试用例。
自主业务代码的注释、文档注释及人工维护的技术说明默认使用简体中文，注释应解释必要的设计意图及业务约束，避免无意义注释。
文档、报告、测试证据、截图和归档材料采用准确、统一、可理解的名称。禁止新增含义不明的文件名及程序标识符，避免在项目根目录随意堆积日志、临时文件、构建产物和历史报告。
技术兼容性优先于中文化。外部 API、ABI、FFI、协议字段、序列化字段、反射入口、第三方接口、上游兼容标识符、框架约定、生成代码、原有混淆标识符、环境变量、命令行参数、依赖路径、URL 及工具链约定名称必须保持兼容。
[README.md](http://README.md)、[AGENTS.md](http://AGENTS.md)、Cargo.toml、package.json、src、.github 等标准名称不得强制翻译。
对于不支持中文标识符，或中文命名可能影响编译、链接、打包、调试、跨平台兼容性及外部调用的场景，允许使用清晰的英文语义化命名，不得仅因使用英文而判定存在缺陷。
国际化资源、面向国际用户的内容及外部开源贡献遵循目标语言和上游项目规范。
仅检查当前 PR 新增或实际修改的相关内容，不要求重命名历史代码，不扩大 PR 范围，不引入无意义重构。不得因正常英文技术缩写、版本号、标准接口名称或必要兼容标识符产生误报。
仅针对实际存在且有证据的问题提出行内评论，不重复报告已解决问题。纯语言风格问题不得阻碍快速迭代、原子化 PR 和持续交付。

### 全局-文件迁移与引用兼容

- UUID：`2eb5e1cf-535c-4b9c-89ad-c021f47d8cef`；状态：active；严重程度：high；范围：pull-request；路径：`**/*`

审查目录移动和文件重命名是否导致文档链接、README/AGENTS 索引、脚本硬编码路径、构建测试配置、GitHub Actions、CI/CD、部署配置、Wiki 站内链接、GitHub Pages 路由或静态资源引用失效。检查 Git 跟踪文件是否被误删或遗漏，以及用户数据、历史证据、重要存档或不可再生资料是否丢失；区分合法删除、重构和意外丢失。引用迁移无法可靠完成时应保留原技术路径并记录原因。仅在存在可确认的实际问题时提出审查意见，不把纯命名偏好升级为构建阻断问题；文件迁移的真实性、完整性和兼容性属于 High 风险。

### 全局-PR原子化与AI审查友好

- UUID：`c6cba54d-b280-4ec4-943e-15db4dd3835d`；状态：active；严重程度：high；范围：pull-request；路径：`**/*`

每个 PR 必须对应一个独立目标，并可由该目标独立审查和验收。检查 PR 是否混入多个独立任务/任务编号、其他 Agent 未完成改动或无关模块；多个 Commit 不等于多个 PR。目标有效变更建议不超过 400 行和 15 个文件，超过 800 行应拆分或在 PR 中给出不可拆分的原子依赖、验证和回滚理由；锁文件、生成代码、批量格式化、纯移动和可再生产物单独统计，不得仅凭行数阻断。Draft 中间更新不反复请求完整审查，Ready for Review 后按 Head SHA、审查配置和范围去重；修复一批 Review Threads 后做必要复审。对明确包含多个互不依赖目标的 PR，要求拆分后再进入正式合并；Stacked PR 每层只含本层 Diff，上游合并后更新基线与实际 Diff。大型既有 PR 可因不可拆分依赖保留，但必须记录独立变更组、依赖、验证和替代关系，替代 PR 验证前不得关闭原 PR。

### 全局-任务编号单层化

- UUID：`afafa277-9563-423c-aa1c-a73c99420e67`；状态：active；严重程度：high；范围：pull-request；路径：`**/*`

ChatGPT 是所有项目任务编号的唯一分配者。Lead 只能使用 ChatGPT 已明确分配的编号；Subagent 继承当前编号；Codex、DeepSeek、其他开发 Agent、GitHub Actions、调度器和自动化系统不得自行创建、推算、递增或生成任务编号；Kody 只审查规范，不分配编号。所有新任务必须采用单层 R整数格式，例如 R122、R123；禁止新增 R122-01、R122.1、R122-A 等子编号。用户说继续开发时沿用当前编号，中途新增需求默认纳入当前任务；只有 ChatGPT 明确分配新编号才能开启新任务，多 Agent、多 PR、多阶段验证不构成新编号理由。检查 PR 标题、正文、分支名、任务文件、报告和交付文档中的新增正式任务编号，仅对新增或修改内容中的违规与未授权编号提出问题并给出文件与行号。历史 R121-01 等编号保持不变，不评审历史 Git 提交、未改动文件或既有证据；GitHub 自动生成的 PR、Issue、Run 编号保持原样。发现自行分配、推算、递增、未授权启用或新增子编号时按阻断性规则问题处理。

### 全局-大文件与构建产物提交治理

- UUID：`d20983e4-74f6-48fd-a758-004a119aea36`；状态：active；严重程度：medium；范围：pull-request；路径：`**/*`

审查 PR 中新增或修改的大型二进制、压缩包、APK/XAPK/AAB、DEX/JAR、日志、Trace、截图以及构建缓存或产物。仅当文件并非必要源码、锁定依赖、正式发布资产或唯一测试证据，或未说明用途、体积、生成方式、可追溯引用和保留期限时提出审查问题。提示维护者改用交付归档或可再生成构建目录，避免仓库与评审上下文无意义膨胀；不得建议删除签名、存档、用户数据、不可再生证据或必要发布物。Kody 不负责本地磁盘清理，也不要求 Agent 在无关 PR 中执行清理。

### 全局-Kody审查配额隔离

- UUID：`3070c16d-e493-4862-a582-22c69d728070`；状态：active；严重程度：high；范围：pull-request；路径：`**/*`

Android 与 Web 的 Kody 主动审查请求共享每个 UTC+8 自然日 100 次额度，80 次预警、100 次拒绝新增；计入仓库仅限 OrekiDawson/AD-Oreki-Edition-Android 与 OrekiDawson/AD-Oreki-Edition-Web。OrekiDawson/AD-Oreki-Wiki 使用独立审查统计，不得写入、读取或扣减 Android/Web 共享计数，也不得因 Wiki 审查减少两端剩余额度。审查配额脚本、Actions、测试和文档改动时，检查共享计数仅接受 Android/Web 仓库，Wiki 评论证据不得写入共享状态，历史 Wiki 记录可保留但不得计数；Android/Web 达到 100 次时，Wiki 请求应失败关闭为 not-shared-quota-repository，而不是 daily-quota-exhausted；按 GitHub 原始主动请求评论 ID 去重，Webhook 重试不重复计数，80/100 边界与并发 CAS 不得回退。Wiki 仍受用户最新授权、Balanced 模式、平台额度和计费限制，独立统计不是无限审查。本规则不授权新增自动审查循环、不改变平台计费、不授权 Heavy；仅对 PR 中可确认的实际配额或隔离缺陷提出问题。

### CI/CD 工作流与合并门禁防死锁

- UUID：`a790c7b1-42bb-4e4c-958a-ed2273150884`；状态：active；严重程度：high；范围：pull-request；路径：`**/*`

审查 CI/CD 工作流、分支保护、Rulesets 和合并门禁相关变更，防止循环依赖、永久等待及无法满足的合并条件。必须基于仓库实际配置和真实运行证据，逐项核验：
1. 每个 Required Status Check 是否存在真实、可达的执行路径；检查名及可信 GitHub App 来源是否与实际 Check Run 或 Commit Status 一致。
2. 新增必需检查是否先在 PR 中完成部署和验证，再启用强制门禁；旧检查到新检查的切换必须有可验证的安全过渡。
3. 工作流 needs 依赖是否存在循环。
4. 触发事件、路径或分支过滤、if 条件是否导致必需检查永远无法上报。
5. 合并前候选包验收与合并后正式发行是否形成循环依赖。
6. 工作流或 Job 改名后 Ruleset 是否仍要求旧检查名。
7. 并发取消策略是否会使最新 HEAD 永远无法完成检查。
8. 外部审查服务、部署审批、环境保护和 Secrets 是否形成无法满足的依赖。
9. 初始基础设施部署和后续门禁迁移是否具备合法、可验证的路径。
10. skipped、neutral、cancelled、缺失或未执行的关键任务是否被错误视为通过；不得仅凭状态名称判断，无法确认时保持阻断并标记验证状态。
只报告有实际证据的阻断风险，不因理论低概率情况过度审计。发现问题时必须说明具体依赖链、触发条件、阻断位置、实际影响及可执行修复方案。禁止伪造状态检查、添加无条件成功任务、删除必要检查、永久关闭安全门禁或绕过 Ruleset。若无法读取实际 Ruleset 或完整运行证据，明确标注未验证范围，不得声称门禁一致性检查已完成。

### 全局-GitHub 中文协作治理

- UUID：`056081bb-6d7c-482d-b3b3-791509e68fb5`；状态：active；严重程度：low；范围：pull-request；路径：``

GitHub 人工维护的工程协作内容默认使用准确、简洁、自然的简体中文。
适用范围包括：
- Commit 提交标题及正文。
- PR 标题、描述、变更说明、验收条件及人工编写的审查回复。
- Issue 标题、正文、任务清单及验收条件。
- Release 标题、发行说明及 CHANGELOG。
- CI/CD 工作流显示名称、任务显示名称及面向开发者的说明。
- 项目任务书、开发报告、测试报告及验收证据说明。
采用 Conventional Commits 时，feat、fix、refactor、docs、test、ci、build、chore 等标准类型前缀保持英文，描述部分使用简体中文。
提交信息及 PR 描述应准确反映实际变更，禁止含义不明的描述、虚假验收结果及与实际修改不一致的说明。
保留必要的英文技术术语、专业缩写、程序标识符、命令、路径、版本号、协议字段及错误信息原文。
自动生成的提交、机器人消息、第三方工具输出、上游原始内容及外部开源贡献不强制翻译。面向国际用户的内容遵循目标语言及项目国际化规范。
仅检查当前 PR 及实际可获取的关联提交、Issue 和发行内容，不要求重写历史提交，不要求修改无关历史记录，不因缺少上下文而推测存在违规。
同一 PR 的语言治理问题集中在一条审查评论中反馈，不逐文件重复评论，不重复报告已解决问题。
纯语言风格问题仅作为改进建议，不得单独阻塞合并，不得要求反复提交或重新审查。
跨项目统一遵循本规范，项目特殊要求仅作必要补充。工程协作治理应服务于快速迭代、原子化 PR 和持续交付。

### 全局-并发、恢复与跨平台兼容

- UUID：`1764dfc1-e91e-48c2-ba85-580a22898ba5`；状态：active；严重程度：high；范围：pull-request；路径：`**/*`

针对实际变更检查并发和资源生命周期：死锁、竞态、线程安全、异步取消、回调生命周期、状态所有权、跨线程访问和资源泄漏。检查重复操作及未知副作用、幂等、有限重试、原子写入、失败恢复与数据一致性。跨平台变更保护原生接口、ABI、FFI、路径、权限、进程与平台生命周期；一个平台通过不代表其他平台通过。根据受影响范围要求必要验证，不强制无关平台重复测试；仅报告有证据的实际风险。

### 全局-现行事实、用户文档与文本兼容

- UUID：`911f55fa-3024-42fe-b426-2f815d25bfcb`；状态：active；严重程度：medium；范围：pull-request；路径：`**/*`

审查当前变更涉及的源码、注释、文档、测试、配置、界面及 CI/CD 是否反映当前有效设计与行为；修改相关模块时处理实际涉及的废弃实现、重复逻辑及过期说明，保留必要兼容、有效测试与历史证据，不要求无关全仓重构。README 面向真实用户准确说明产品；已有多语言版本保持功能、安装与兼容事实一致，不强制新增语言版本。自有文本在 Git 索引中采用 LF；平台脚本按实际兼容需求检出和发行，保护二进制、第三方代码及精确字节夹具，不要求批量改写历史文件。仅报告可确认且与差异相关的问题。

## OpenHub

### OpenHub 业务代码与测试

- UUID：`e0988b18-f95b-40f1-89fb-1906404a210f`；状态：active；严重程度：medium；范围：pull-request；路径：`**/*`

Java 与 Kotlin 可长期共存，新功能优先 Kotlin 但不强制，现有 Java 允许直接维护。业务测试可用 Java 或 Kotlin 与 JUnit。仅在具备明确产品、性能、稳定性或维护收益时迁移，并保持行为等价。Shell 用于构建、文件检测和流程编排，不承载业务测试。不因语言选择阻断交付。

### OpenHub 正式发行签名身份

维护者已将正式签名要求更新为 APK Signature Scheme v3.0，见 [AGENTS.md](../AGENTS.md)。下文保留远端旧规则快照。该旧规则中的 v3.2 要求已不适用于 OpenHub 正式发行。

- UUID：`f0935f37-1196-4a70-8f36-8b9855c85166`；状态：active；严重程度：high；范围：pull-request；路径：`**/*`

审查 OpenHub 正式发行及签名变更时，正式 APK 必须使用维护者指定的 oreki.jks 身份作为 v3.0 签名者，证书 SHA-256 为 95960BCE0D8806124D72755D827FCD9216919CAC29147635767A967360ED3197；必须使用 Android 官方签名工具验证 v3.0 与 v3.2、受保护的长期签名者指纹及签名历史。不得替换既有正式身份、泄露私钥或口令，签名材料缺失或校验失败须阻止正式发布。候选安装验收可使用临时测试密钥，不得将其当作正式发行身份。仅在变更影响正式签名或发布行为且有具体违规证据时报告。

### Load required CI policy from a protected revision

- UUID：`2a08c252-0a04-4170-ac4e-8f148435a4d3`；状态：pending；严重程度：high；范围：file；路径：``

### Exercise production Git pathspecs with real commits

- UUID：`15dbc372-1b08-410f-8811-570348fb5570`；状态：pending；严重程度：high；范围：file；路径：``

### Verify the APK signer, not the Source Stamp

- UUID：`8b17eefe-1b7f-464c-8ca0-51b0147ec9a0`；状态：pending；严重程度：high；范围：file；路径：``

### Compare complete decoded certificate CNs

- UUID：`d7c28a7c-3d55-4127-a22e-f652f6731f5b`；状态：pending；严重程度：high；范围：file；路径：``

### Check release commit freshness with bounded, fail-closed requests

- UUID：`7eca67d1-17e7-4c99-bc98-be93a9ca6884`；状态：pending；严重程度：high；范围：file；路径：``

### Keep workflow subscriptions aligned with workflow names

- UUID：`c0aa8f63-b67c-43cb-a0a6-4a121fdda609`；状态：pending；严重程度：high；范围：file；路径：``

### Use native checks for current-HEAD code review

- UUID：`7a2bfb2d-2054-404f-b2b2-868e10f1d2f0`；状态：pending；严重程度：high；范围：file；路径：``

### Label ephemeral-signed candidate APKs as clean-install only

- UUID：`18ecaace-6fd6-458c-abfa-978791de9c77`；状态：pending；严重程度：medium；范围：file；路径：``

### Select changelog baselines from reachable published releases

- UUID：`d8458139-119f-4e83-a19b-21e16c0b1b5f`；状态：pending；严重程度：high；范围：file；路径：``

### Validate release versions against SemVer and deployed clients

- UUID：`6ae9b7ba-ff71-4521-a8e6-130ab3421b53`；状态：pending；严重程度：high；范围：file；路径：``

### Check candidate and release APK IDs against one independent expectation

- UUID：`4af9fec6-9c90-4c45-a90b-b4d9a9c2dd87`；状态：pending；严重程度：high；范围：file；路径：``

### Document installation and update behavior from the shipped Android build

- UUID：`cba0ffce-7713-4a7b-a571-276d2e280f51`；状态：pending；严重程度：medium；范围：file；路径：``

### OpenHub Android 用户体验、数据与生命周期

- UUID：`9485beaf-a7e2-4d70-9d74-d6d8cad049c0`；状态：active；严重程度：high；范围：pull-request；路径：`**/*`

审查 Android 变更涉及的生命周期、协程取消、线程安全、资源释放、主线程阻塞、ANR、死锁、锁竞争和实际性能；检查网络分页、重复请求、过期响应及切换账号竞态。保护 GitHub OAuth、Token、权限、账号隔离和日志脱敏；检查数据库、缓存和配置的完整性、迁移及失败恢复。涉及 APK 时检查安装升级、长期签名身份和实际正式发行验证；检查 GUI 状态、错误提示及真实用户体验。Java 与 Kotlin 可长期共存，不以语言比例或迁移作为门禁；仅按受影响路径和风险要求必要验证。
