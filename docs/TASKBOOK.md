# OpenHub R001｜独立维护、现代化与全球化完整任务书

本任务书为 2026-12-02 R001 最新阶段执行版，整合全部既定要求及最新阶段汇报。以实时仓库状态为准，复用已完成工作，不重复实现；当前 Goal、编号、计时和已有进度保持不变。本轮 GUI 本地化仅完成中文，保留已有其他语言及完整英文，内容翻译仍面向多语言。


### R001 首次正式发行收尾（优先于旧阶段快照）

沿用当前 Goal、累计计时和已有验收。首发范围已冻结，只处理必要 PR、签名、发行产物、发布和更新器验收。首发 3.18.3（314）已发布，保留旧提交的 v3.18.2 标签。首次正式发行的 ARM64 真机验收为 **SKIPPED（用户授权）**，豁免只适用于本次。复用 #81 的双变体候选安装验收和已有 16 KB AVD 证据。

正式发行须提供包含 arm64-v8a 与 x86_64 的 Universal APK，推荐下载 normal 变体，保留 fullName 变体。CD 校验最终 APK 中原生库目录、应用 ID、版本、SDK、16 KB ZIP 对齐、长期签名和 SHA-256。维护者指定正式发行使用既有证书的 v3.0 签名。受保护环境已配置四项经典签名 Secret，最终证书核对和签名验证由 CD 执行。正式发行及下载验收为 **PASS**。受保护 main 的 892873de42cb956d933397ad9768de035f84f64f 经自动 [CD](https://github.com/OrekiDawson/OpenHub/actions/runs/48586663329) 发布 [v3.18.3](https://github.com/OrekiDawson/OpenHub/releases/tag/v3.18.3)。下载的两个 APK 均为 51,519,703 字节。包名、版本、SDK、实际双 ABI、16 KB ZIP 对齐、既有证书的 v3.0 签名和 SHA-256 均核验通过。

| Universal 变体 | SHA-256 | API 37 x86_64、16 KB AVD |
| --- | --- | --- |
| normal（推荐） | dd953dac5d9dc1ee868e73f4c5c19df36c0c8b2093b8fd63fefeb2d92f82941a | 应用内覆盖升级 **PASS** |
| fullName | 494d3f03079b14d1577f19e9f7cb30254ee3610e187a72527a64709b80a28fde | 全新安装和启动 **PASS** |

normal 的旧版基线来自 #81 的 3.18.2 候选构建，在本机使用既有正式证书签名。更新器从公开 Release 发现、下载和验证 3.18.3，Android 安装器覆盖安装后保留原私有验收文件，已安装 APK 的 SHA-256 与公开资产一致。ARM64 真机为 **SKIPPED（用户授权）**，豁免仅适用于本次首发。长期要求见 [Goal](GOAL.md) 和 [AGENTS.md](../AGENTS.md)。

### 2026-12-09 恢复执行基线（历史记录）


保持 R001、原 Goal、累计计时和已有进度。#1 Matrix 总开关、#4 简繁中文、#13 任务书、#14 CI 语言提示移除、#15 独立更新源、#16 审查规则、#17 发行触发条件、#18 最低系统版本、#19 默认强调色、#20 仓库简介翻译核心、#22 取色器和 #23 Matrix 配色已合入 main。#11 仓库缓存与 #12 EventBus 的纯迁移 PR 已关闭，保留提交及验证记录。取消全面 Kotlin 化目标，继续完成其他产品、签名和验收要求。

API 37 x86_64 常规候选验收通过。独立的本地 16 KB AVD 验收使用 [CI 48202065703](https://github.com/OrekiDawson/OpenHub/actions/runs/48202065703) 的候选包（提交 `8323365`）。设备实测 `getconf PAGE_SIZE` 为 `16384`。

| 候选变体 | 本地 16 KB 安装和启动 | 安装包 SHA-256 |
| --- | --- | --- |
| normal | PASS | `1b9b2023b5e9e1ac39f0c43e9c02a3de1d7f5c5e6a305652715477a3f8b2cefc` |
| fullName | PASS | `63dfba22f298155ca720455efb867b37e2908ddc1e25119d5fde1f0cfbe88ccd` |

Android 12L/API 32 的最低版本复测使用 [CI 48320057849](https://github.com/OrekiDawson/OpenHub/actions/runs/48320057849) 的同组候选 APK（PR #36 HEAD `899606c`）。两个变体已校验 SHA-256，并在 x86_64 AVD 安装、冷启动并保持前台。

| 候选变体 | API 32 安装和启动 | 安装包 SHA-256 |
| --- | --- | --- |
| normal | PASS | `fb9886e5ace9b2748aeb81ce8a07f7b24341f6ed6052a0493d91eb23859d7a93` |
| fullName | PASS | `24580ab8b015221987d43a7c4a0c21390040b7b0684098f7224ffd3eac098d43` |

README、发行说明、Issue 与 PR 正文、Wiki 翻译分别随 #26、#31、#34、#36 合入。#37 增加 Issue 与 PR 评论及 PR 行内审查翻译。#28 的紧凑 Material 3 登录页已合入，并在 Android 12L AVD 验证实体回车进入令牌校验。实际 OAuth 与有效 PAT 登录为 **NOT RUN**。KimiArena 目录与协议证据见 [供应商适配](provider-catalog/README.md)。模型选择缓存及失败刷新提示随 #33 合入。

发行依赖缓存随 #38 合入。[主线自动缓存](https://github.com/OrekiDawson/OpenHub/actions/runs/48334392623) 保存发行依赖。[候选验收](https://github.com/OrekiDawson/OpenHub/actions/runs/48334717532) 恢复同一缓存并通过 API 37 x86_64 双变体安装。该运行使用 #35 中间提交 `a60aec2`。

#35 已合入，支持按安装变体选择更新包、下载和离线复验。Android 12L 飞行模式验收覆盖取消时阻止安装器、返回上一页和复验成功后发出安装请求。该测试使用本地夹具拦截安装请求。正式升级仍待真实签名发行。

API 37 AVD 的 Google Web 实测使用合成 Markdown，英译简中 **PASS**，保留链接目标和行内代码。ML Kit 下载语言模型后，在飞行模式下英译西 **PASS**，并验证不会将简体模型用于繁体中文目标。KimiArena 的 OpenHub 实户推理为 **NOT RUN**。

### 2026-12-10 客户端验收补充

Android 12L 与 API 37 的实际设置页均已通过 Matrix 总开关、雨幕预览取消、恢复默认并保存，以及预览观察者注销验收。帮助页在两个版本上均通过明暗主题切换后恢复筛选与滚动位置。

#54 的 `77992b1` 在 Android 12L 和 API 37 验证同一个雨幕视图在关闭总开关前正在运行，在关闭后停止动画并脱离窗口。

合入新版取色器及令牌入口测试后，`e5cea25` 在 Android 12L 和 API 37 各通过八项仪器测试，覆盖取色器、主题、令牌入口、Matrix 雨幕生命周期及帮助页状态恢复。

#40 提交说明翻译、#41 讨论正文与回复翻译、#43 翻译设置窗口生命周期修复和 #45 原文／译文／双语预览已合入。Android 12L 使用 `c413166` 验证公开 Wiki、PR 正文、PR 行内审查和 Issue 评论的在线翻译确认，四个入口均在发送前取消。API 37 使用 `2e3679d` 验证登录页英文、简体中文、繁体中文切换与冷启动后保留，系统法语且应用语言跟随系统时回退简体中文。上述结果覆盖所列入口和代表性界面。

[CI 48339755393](https://github.com/OrekiDawson/OpenHub/actions/runs/48339755393) 的 #35 候选包（`5ad9053`）在 API 37 x86_64 AVD 的实测 16 KB 页环境中全新安装与冷启动。两个变体均保持登录页前台，包名均为 `net.oreki.openhub`，版本为 `3.18.2`（`313`），最低 SDK 32，编译／目标 SDK 37。两包的 APK 和双 ABI ELF 16 KB 对齐、候选 v3／v3.2 签名均 **PASS**。

| 候选变体 | 大小（字节） | 安装包 SHA-256 |
| --- | ---: | --- |
| normal | 51,478,829 | `2f820575c8cfe156d5b004f9fd37e6684e8f7e578355c3ecc85746a92d0ed81b` |
| fullName | 51,478,829 | `2e28a9bd9ff5d0923479ee30ad88b7327b51c286f812dd81e2a8b0857933a45f` |

[CI 48377776889](https://github.com/OrekiDawson/OpenHub/actions/runs/48377776889) 的 #52 双变体候选包（PR HEAD 3e7e980，合入 main 后为 7529979）在 API 37 x86_64 的实测 16 KB AVD 重新验证。两个 APK 均为 51,544,478 字节，包名 net.oreki.openhub，版本 3.18.2（313），minSdk 32、compileSdk 和 targetSdk 37。两包均通过冷启动、签名 v3／v3.2、SHA-256、ZIP 和双 ABI ELF 16 KB 对齐。

| 候选变体 | 本地 16 KB 安装和冷启动 | APK SHA-256 |
| --- | --- | --- |
| normal | PASS | 8278fc8812e63546f83b8951270c5662328a94db117367ea3180cf8939c599c6 |
| fullName | PASS | ce75dd9f16c6e6befb873e1ea78a98c9bf4ba47648c23c84df02f95b0b5b11fc |

#47 重译及临时换引擎、#48 模型收藏、#50 Markdown 阅读选区、#51 讨论批译、#52 云端账号限额、#53 Gemini 原生协议和 #57 云翻译用量均已合入。API 37 飞行模式验证了讨论仅翻译所选正文并保留纯代码回复；API 37 回环服务验证了仓库简介翻译用量显示。Android 12L 与 API 37 验证 Gemini 预设和自定义端点可保存。KimiArena 与 Gemini 在 OpenHub 的实户推理仍为 **NOT RUN**。

#58 的[候选 CI 48395651926](https://github.com/OrekiDawson/OpenHub/actions/runs/48395651926) 已在同一运行核对两份混合签名谱系并安装、启动双变体。API 37 x86_64 16 KB AVD 另使用本地临时证书执行从仅 v3 的版本 313 覆盖安装至 v3／v3.2 的版本 314，私有测试文件保留且冷启动至登录页。该结果仅覆盖测试签名与 Android 覆盖安装。

该阶段记录时，正式发行环境仍缺长期 v3.2 签名材料，ARM64 真机和正式更新器升级尚待验收。首发豁免及当前状态见本文开头。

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

- Kody 始终使用 Balanced，禁止 Heavy 和自动风险路由；正常使用已授权订阅额度及 BYOK，不擅自购买、充值、升级或切换收费供应商。按 HEAD、有效差异、适用范围及配置复用有效审查，避免重复和高频轮询；CI、Kody 和适用安全检查独立运行，Ruleset 统一仲裁。具体审查重点与远端规则见 AGENTS.md 和 docs/kody-rules.md。
- Kodus CLI 只执行已确认不会产生额外费用的操作；费用不明时不执行，不主动触发额外付费审查，GitHub Kody App 保持默认自动审查渠道。


## 持续交付与自主执行

- 所有授权开发 Agent 适用；验证本账号 OrekiDawson 身份，继承现有 Goal、工作树和累计进度。main 为正式审查、合并和发行基线；独立工作树、原子 PR，不直接推送受保护分支。
- 未关闭 PR（含 Draft）最多 5 个；并行开发时由同一协调者串行核对远端数量并安排创建或重开，结果不明时先核实远端状态。超过 2 小时优先收口，超过 4 小时强制优先处理真实阻断，不通过重开或转 Draft 重置时间。满额不新增 PR；全部确有外部阻断时可保留独立本地工作，容量恢复即收口。每 15–30 分钟检查真实增量，每小时重读任务书及 AGENTS.md，整点前后 5 分钟内推送具备交付条件的实际变更并刷新 PR；禁止空提交、纯状态循环及无意义等待。仅清理已推送、干净且不再使用的工作树。
- CI、Kody 独立并行；按最新有效审查输入和目标基线核验，不把 Draft 跳过、关闭线程或旧结果当通过。独立判断有效意见并修根因；不重复触发付费审查。满足现有 Ruleset 才授权合并，默认 squash；合格发行由 CD 自动执行。
- 所有新增提交、PR、Issue、发行说明使用简体中文；遵守现有英文代码标识符及协议约定。Git 索引 LF，必要 Windows 原生脚本工作树 CRLF；不改全局 Git 配置。任务书与长期规则同步更新并交付完整 Goal Prompt。
- 开发与审查 Provider 独立配置，隔离凭据、并发、重试和预算；不擅自切换、充值、触发额外付费审查或修改稳定网络。仅使用用户授权的本机代理。后台 AVD、浏览器和巡检不抢桌面，后台进程无窗口。
- Java 与 Kotlin 可长期共存；新功能优先 Kotlin 但不强制，现有 Java 可直接修复。仅在有明确产品、性能、稳定性或维护收益时迁移，不设语言比例、Java 归零、专项统计或验收门禁。迁移须保持行为等价并删除被替代实现，保留有效回归；禁止无意义包装、轮次命名生产代码及强制 Compose/RxJava 全量替换。
- 不擅自创建、删除、转移仓库或修改可见性，不绕过签名、安全或合并门禁。普通授权开发无需反复确认；外部阻断如实记录并继续独立可执行工作。

## 长期磁盘与工作树治理

遵循 [长期规则](../AGENTS.md#磁盘与工作树治理)。

- 每个整点检查 PR 时核对工作树使用状态。PR 合并后及时回收已交付、无未保存成果且不再使用的工作树及其可再生构建和测试产物。
- Windows C 盘可用空间低于 100 GB 时主动清理，低于 30 GB 时暂停非必要的大规模本地构建和重复依赖下载。按工具链复用依赖和编译缓存，并隔离并行构建的可写输出。共享缓存由负责人互斥操作。
- 清理前核对本机、其他已接入设备和 Agent 会话占用，以及 Git 状态、远端 PR、HEAD 与有效发行或验收证据。保留未提交修改、未合并成果、有效发行物、签名材料和在用缓存。同仓库 Git 元数据由同一负责人串行操作。按已核对的绝对路径使用`git worktree remove`，完成后执行 `git worktree prune`。禁止使用强制移除。
- 全盘占用由一名负责人用 WizTree 管理员模式读取 NTFS MFT。每轮只保留一份本机清理前 CSV，清理完成后集中复扫。扫描负责人按 Allocated Size 聚合并按授权范围共享项目汇总及必要路径明细，完整 CSV 保留在本机受控位置。后台扫描确认进程退出和 CSV 导出成功，记录实际盘面可用空间与项目释放量。

## 长期依赖维护

- 定期依赖维护由 GitHub Dependabot 执行。常规版本每周检查、冷却 7 天、最多两个开放 PR。安全更新优先；项目最多五个开放 PR。可信补丁的自动合并与 Kody 许可证豁免遵循项目依赖规范，并保留 CI、安全与许可证检查。 [依赖维护规范](dependency-maintenance.md)

## 3. P0：强制质量门禁

开发以普通用户的真实体验和可交付功能为先，优先修复崩溃、卡顿、界面交互和核心功能问题。自动化测试服务于产品质量，仅保留有实际价值的验证；重视真实 Android 环境的安装、启动、交互和功能表现。独立判断审查建议，不为迎合检查增加不必要的架构、脚本或抽象。

PR #2 已合并，PR #7 的独立应用 ID 已合并；继续收口现有 PR 并完成门禁名称的安全迁移。合并前刷新各 PR 最新 HEAD、目标分支、实际 CI、Kody、Ruleset 和候选包结果；网络 EOF 不代表通过或失败。候选 Android 验收使用 GitHub-hosted Ubuntu AMD64 和真实 KVM，遇到失败按实际诊断修复，不盲目重跑或跳过必要安装。

### Ruleset

创建并实际启用「OpenHub 强制质量门禁」，Active，保护 main 与正式维护分支。强制 PR，禁止直接推送、强推、删除及管理员/自动化绕过；强制 CI（含候选包安装验收）、Kody 及解决有效审查线程，合并前满足最新目标分支验证。单人维护不额外强制人工审批人数。真实 Required Status Checks 名称与可信来源绑定，禁止伪造同名状态、跳过任务或关闭门禁。
门禁迁移：保留已有有效旧门禁，在承载新工作流的基础设施 PR 中预验证 CI/CD/Kody，并按旧有效门禁及必要候选验证合并基础设施 PR；不要求该 PR 先满足尚无法在目标分支产生的新检查。合并后，在面向受保护目标分支的代表性真实 PR 最新 HEAD 上核对检查名称和可信来源，并确认所有适用的必需任务（包括候选 APK 安装验证）均在合并前实际触发、执行且通过。任务仅“结束”不算通过；失败、跳过、取消、neutral、缺失或未执行均不得启用新门禁。满足上述条件后再绑定并启用新 Required Status Checks，确认其他 PR 仍能满足门禁；完成安全过渡前保留旧有效检查。若新检查已提前设为必需且不可达，先核实实际 Ruleset、依赖链和替代保护，再在授权范围内只纠正不可达配置，同时保留等价有效旧门禁和 PR 审查；不得关闭必要质量保障、伪造状态、直接推送或绕过规则。无法确认安全迁移时报告 BLOCKED，不自行绕过。
门禁适用性：当前 main 的 Ruleset 要求 `CI / 必需检查`、`CI / 候选包安装验证` 和 `Kody Code Review`，分别绑定可信 Actions 和 Kody App。当前纯文档 PR 也须实际执行并通过候选安装；只有分别验证文档及应用 PR 的适用检查和真实安装路径，并完成等价安全迁移后，才能调整文档安装适用性。禁止将未执行的安装伪报通过，Kody 必需检查仍须满足。

### CI

检查已有工作流而非重复建设，保留核心构建、Java/Kotlin 与 JUnit 业务测试、Lint、真实 API 37 AVD 验收和产物校验。Java/Kotlin 均可用于业务开发；取消语言偏好检查，不降低实际质量门禁。候选 APK 的构建、安装、启动和 AVD 验收全部属于 CI；Kody 独立执行，Ruleset 统一管理合并门禁；非核心检查、手动诊断及扩展测试移出强制流程。

CI 不再提示新增 Java 源码；Java 与 Kotlin 的选择依据实际产品和维护需求。

Android SDK 配置在必需检查、候选安装、发行依赖缓存和 CD 中使用同一上游 Action 提交。已切换至声明 Node 24 的 v4.0.4。候选安装仍显式核对 Android 37 所需的命令行工具 22.0，并使用该版本启动 AVD。 [上游版本](https://github.com/android-actions/setup-android/releases/tag/v4.0.4) · [Ubuntu 候选验证](https://github.com/OrekiDawson/OpenHub/actions/runs/48491627784)

候选构建与主线缓存预热优先恢复精确的发行依赖缓存。Gradle 配置变化时回退到同缓存版本、同操作系统和同架构的发行缓存，完全未命中才使用常规 Gradle 缓存。缓存版本 1 兼容此前未单列版本的发行缓存，提升缓存版本后不再匹配旧前缀。Gradle 按当前配置解析依赖。主线在精确键未命中时仍解析两个发行变体并保存新键，PR 候选任务只恢复发行缓存。 [触发本次修复的 Maven Central 限流](https://github.com/OrekiDawson/OpenHub/actions/runs/48504897089/job/149008412296)

### 候选验收与 CD

CI 与 CD 复用最终 APK 的包名、版本、SDK、ABI 与 ZIP 16 KB 对齐检查。CD 核对 `versionName` 等于即将发布的发行版本，避免更新器拒绝错版安装包。各工作流继续独立校验签名身份并生成对应的 SHA-256。

受保护的正式发行任务在版本准入通过后、配置工具链前检查经典密钥库、密钥库口令、`oreki` 别名和密钥口令。缺失时列出配置名称并停止，日志不输出凭据值。CD 核对证书指纹并验证最终 APK 的 v3.0 签名。

合并前：涉及应用/构建/门禁的 PR 必须生成实际发行变体候选 APK，校验版本号/ID/SDK/ABI/完整性/可安装性及 SHA-256，使用测试签名，不向 PR 暴露正式密钥。候选包与失败诊断在安全前提下保留 Artifact，明确失败或未验收状态，不能当正式发行产物。候选安装启动优先解决 API 37 runner 真实启动问题；只针对实际缺失能力调整环境，不降低 SDK 或跳过安装。纯文档按第 3 章可信范围判定。
合并后：仅基于合格 main 提交自动构建、正式签名、校验完整性、中文发行日志、GitHub Releases APK 与 SHA-256 文件；防重复发行及版本冲突，失败可安全重试。未达稳定标准可发 Pre-release，不能冒充稳定版。分离候选门禁和正式发布，避免循环依赖；不允许不可信 PR 获取 Secrets。 正式发行触发必须由受保护 main 的合格提交和明确的发行条件自动驱动，避免纯文档合并导致无意义发布；明确版本来源、标签与已验证提交一致性。正常流程不需要 Codex 手动 dispatch、手工构建、签名或上传。 正式发行准入同时校验构建配置及最终 APK 的 applicationId 必须为 net.oreki.openhub，禁止签名发布上游 io.github.nikakvo.openhub 包；应用身份未迁移时明确暂缓正式发行，候选测试仍可按当前实际包名执行。

**P0：Android Runner 回迁 Ubuntu。** #2 将候选 APK 构建和 API 37 x86_64 模拟器安装/启动验收切回标准 GitHub-hosted Ubuntu AMD64，优先明确固定稳定 runner 标签（如 ubuntu-24.04，实际以可用镜像为准），不再默认使用 Intel macOS。GitHub 官方自 2024-04-02 支持托管 Linux Android 硬件加速：https://github.blog/changelog/2024-04-02-github-actions-hardware-accelerated-android-virtualization-now-available/；参考 https://github.com/ReactiveCircus/android-emulator-runner 的 Ubuntu KVM 配置。先检查 runner 架构、虚拟化能力、/dev/kvm 是否真实存在及字符设备类型、读写权限、当前用户/组、内核模块与 emulator -accel-check；区分设备不存在、设备存在但无权限、加速不可用。设备存在而权限不足时采用官方推荐的 udev 规则或合法 kvm 组配置并实际复核；设备不存在时分析宿主虚拟化、模块和 runner 镜像，有限重试或选择另一可用标准 Ubuntu 镜像，不能用 mknod、chmod 不存在的设备或关闭加速冒充修复。优先复用已有工作流，不强制替换可用模拟器 Action；若需调整则选择受支持的稳定工具和系统镜像，保留 API 37、真实安装启动、进程确认、校验、失败诊断及候选 Artifact。仅在确实不可用时标 BLOCKED 并报告证据，不擅自使用收费 larger runner、自托管不可信 PR 或再次迁回 macOS。保留当前运行的诊断结果，整理已完成的本地修改后集中提交，不盲目取消或反复重跑。

### Kody

本账号 Kody 每次审查最新 HEAD；原生检查优先，绑定可信 App；无原生检查时建立可信汇总，核实真实审查完成状态、最新 HEAD、有效 Critical/High 已解决，Medium 已修复或明确处置，有效线程已解决。发表评论或关闭线程不等于审查通过；异常或无法确认时阻断。CI/CD/Kody 并行，全部适用门禁通过才合并。Ready for review 与 Ready to merge 分离：原子目标实际完成、当前 HEAD 核心功能的最小必要验证通过、有效 Critical/High 缺陷已处置才送审；GUI/客户端核心改动具备相应真实运行证据。非核心补测、外部 Runner 排队及无关 PR 不无限拖延送审，但核心验证不能推迟为合并前补测，合并仍严格满足适用门禁。
提供 Ruleset ID/Active、真实检查名、运行链接及直接推送/不合格合并阻断证据。
全局 High 规则：CI/CD 工作流与合并门禁防死锁。检查 Required Checks 可达性、needs 循环、触发/路径/分支/if 过滤、检查名及来源变化、并发取消、外部审查/审批/Secrets、候选与正式发布依赖及 skipped/neutral/cancelled 等。仅报告实际阻断风险，给出依赖链、触发条件、影响和修复路径；不能读取真实 Ruleset 时标注范围。先检查是否已有等价规则，有则完善而非重复建立。

### P0：CI/CD 自动化闭环及收口标准

**目标：正常开发只需提交原子 PR、处理有效审查意见并完成授权合并；其余检查、候选验证及合格版本发布由可信流水线自动完成。** 一次手动运行成功不等于自动化验收通过。自动化不意味着自动批准、绕过门禁或擅自启用自动合并。

- PR 创建、重新打开、新提交及相关基线更新时复核适用 CI 候选验收和 Kody 门禁。Kody 门禁复核不等于触发新审查：确认现有可信结果覆盖当前有效审查输入时复用；已有审查进行中则等待，不主动触发额外付费推理。现有结果覆盖无法确认时保留未解决门禁并等待 GitHub Kody App 正常自动审查。文档 PR 安装适用性遵循当前实际 Ruleset 和安全迁移条件。

- 以现有真实 PR 验证自动触发：#2 已合并，其运行仅为历史证据；利用以当前受保护目标分支为基线的未关闭文档 PR 和实际业务 PR 核实候选 APK 自动构建、校验、安装启动与 Artifact；核实失败或缺失检查确实阻止合并。只做最小必要正反向验证，禁止为了测试制造大量空提交、无关 PR 或污染 main。

- 合格 PR 合入受保护 main 后自动执行适用 CI 与发行判断；达到发布条件时自动构建正式 APK、使用长期独立签名凭据、校验版本/签名/提交、生成 SHA-256 和中文发行说明、上传 GitHub Releases。未达发行条件的文档或非发行变更不重复创建 Release。失败明确报告并保留必要诊断；安全重试保持幂等，不覆盖不同提交的标签或已发行产物，不重复发行同一版本。

- 区分两个收口层级：#2 基础设施 PR 已合并，其工作流预验证和候选安装为历史证据；继续在正常 PR 验证当前目标分支自动运行并完成安全迁移。正式签名、实际 Release 与 AppUpdater 发现/下载/校验/安装新版本构成 R001 后续端到端发行验收，由相关独立任务协同完成。凭据未配置时正式发行 BLOCKED，禁止使用测试签名冒充。

- 完整闭环验收证据：PR 事件、真实自动 Actions/Kody 结果、Ruleset 状态及适用候选 APK 校验和安装日志。每次范围判定与候选验证须记录 PR HEAD SHA 和目标分支 SHA，或可核实对应两者的合并验证提交；合并前核对两者均为最新，旧目标分支结果仅作历史证据。正式发行另记录自动发行工作流运行链接、触发事件及 main 提交 SHA，并关联同一提交的 Release 标签、APK/SHA-256 和签名身份；手动重试明确标注，不伪报自动验收。

- CD 根据通过校验的 SemVer 版本发布。带预发行标识的版本在 GitHub 标记为 Pre-release，保持稳定版更新入口指向正式发行；仅含构建元数据的正式版本仍按稳定版发布。
- CD 在签名前和上传前要求新的 Android `VERSION_CODE` 严格高于所有已公开发行（含预发行）的版本代码。上传前重新获取公开列表。只用 GitHub Release 列表中的标签读取对应构建配置，未发布的 Git 标签及草稿不抬高版本代码下限。发行准入和最终 APK 核对使用同一解析规则。无法读取已公开发行的版本代码时阻止发布。

- 每次正式发行提供覆盖所有项目支持 ABI 的 Universal APK，分架构产物可以同时提供。CD 检查最终 APK 的实际原生库架构；每个正式 APK 使用同一应用 ID、版本名、版本代码及正式签名身份，并提供自动生成且复核通过的 SHA-256 文件。
- 发行说明顶部放置推荐的 normal Universal APK 和 SHA-256 直接下载入口。首发另使用 [中文发行说明](first-release.md) 补充安装、变体选择和更新方式。后续版本使用同一发布分支上可达的公开 Release 标签作为增量日志基线。

## 4. P0：现代 Android SDK 与 64 位

minSdk 32（Android 12L）；compileSdk/targetSdk 37（或执行时更高正式稳定 SDK）；最新兼容稳定 AGP、Gradle、Kotlin、JDK、Build Tools，以官方矩阵为准，不默认采用预览工具链或降级。删除 API 32 以下无效分支、资源、依赖；替换废弃 API；适配 edge-to-edge、Predictive Back、Insets、通知权限、前台服务、后台任务、大屏分屏及最新权限安全行为。保留现代系统仍需的兼容处理。
上传和下载的 `dataSync` 前台服务收到系统超时后请求停止，并取消传输。停止时清理下载临时文件，尚未开始的上传独立释放文件读取授权，销毁后的回调不再更新前台通知。再次上传遇到同名未完成资产时进入清理重试，已上传资产继续保留。API 37 x86_64 AVD 使用回环服务阻塞两种传输，再按 Android 官方方式缩短后台时限，验证两种服务收到系统超时并停止。测试完成后恢复设备默认时限。 [Android 前台服务超时](https://developer.android.com/develop/background-work/services/fgs/timeout)

API 37 x86_64 AVD 使用系统边缘返回手势验证文件编辑器。选择继续编辑时保留本地输入，选择放弃时退出，未创建提交。
仅支持 arm64-v8a、x86_64，移除 armeabi-v7a、x86 及其他旧式 32 位 ABI。检查直接/传递 native 依赖、实际 APK、16 KB 页兼容及对齐。
纯 JVM/DEX 无天然 ABI 限制，不能凭 abiFilters 宣称禁止 32 位运行；根据实际组成实现，纯 DEX 至少入口检测并阻止 32 位环境进入业务、明确提示。安装阻断须真实验证，区分禁止安装与运行。
验证 Manifest、SDK、DEX、ABI、原生库、64 位真机/x86_64 AVD，必要时 API 32；更新 README。SDK 与 64 位保持原子 PR。

## 5. P0：独立应用身份与更新器

应用 ID 迁移 net.oreki.openhub；检查 Provider authorities、快捷方式、Intent、深度链接、FileProvider、通知、后台任务及相关配置，不机械重命名全 namespace。验证与上游并排安装，不擅自迁移其他应用私有数据。
AppUpdater、发行查询、APK 下载及本项目链接统一指向 https://github.com/OrekiDawson/OpenHub/releases；不再提示上游 APK 为本分支更新。验证自动/手动检查、版本比较、Pre-release、下载、校验安装、断网失败、拒绝不兼容签名。独立发行签名，不信任上游指纹为本分支签名。应用 ID 与更新器分别原子 PR；实际修复后更新 README，不以文档长期代替业务修复。
正式发行长期使用维护者提供的 `oreki.jks`，别名 `oreki`，v3.0 证书 SHA-256 为 `95960BCE0D8806124D72755D827FCD9216919CAC29147635767A967360ED3197`。备份受保护的长期签名材料，使用 Android 官方工具验证正式 APK 的 v3.0 签名及既有证书指纹。历史候选签名与安装证据见验收记录。不得将密钥或口令写入仓库、日志、PR Artifact 或对话，不擅自替换已有发行身份，不把上游或临时 debug 签名用作正式签名。正式发行配置未就绪标 BLOCKED，候选与无关业务继续推进。

更新器安装前通过 Android 包管理器预检包名、版本及签名历史。APK 的 `versionName` 必须与发行标签的版本一致，版本代码不得低于当前安装。公开签名历史用于核对证书承继关系，轮换后保留已安装数据等能力由 Android 安装器最终判定。Android 12L 和 API 37 的历史飞行模式验收覆盖取消、同签名包发出安装请求、不同包名拒绝，以及拒绝同包名但签名不兼容的 [CI 候选包](https://github.com/OrekiDawson/OpenHub/actions/runs/48377776889)。这些测试拦截了安装器启动请求。

下载服务在提交更新文件与替换待安装记录前核对 SHA-256、包名、发行标签对应的版本及签名身份。不兼容的下载只清除本次临时文件，保留先前可用的更新。打开安装器前仍重新校验缓存文件。

Android 12L 另验证同签名替换包通过身份预检后仍因 SHA-256 不符被拒绝。#56 的 `0aab78d` 通过更新器回归，旧校验回调遇到较新的待安装记录时不打开安装器，也不清除新记录。

API 37 飞行模式使用实际构建的 3.18.2（313）和 3.18.3（314）验证发行标签校验。SHA-256 和签名均正确的旧 APK 冒用较高标签时，更新器清除该待安装记录并拒绝打开安装器。匹配标签的同调试签名 APK 会发出安装请求。同版本、同签名的另一变体替换文件后，摘要复验仍能阻止安装。默认仪器 APK 内含构建时生成的同签名测试包，自动执行接受及拒绝回归。

同一拒绝用例在修复前的 Android 包上捕获到一次安装请求，按预期失败。修复后等待校验界面关闭及主线程空闲才检查安装请求次数，normal 与 fullName 在 API 37 均验证请求为零。

API 37 另通过实际 Android 安装器从 3.18.2（313）覆盖到同调试签名的 3.18.3（314）。安装后保留应用私有测试文件，并从系统安装器打开应用进入登录页。测试材料来自本地构建。正式 GitHub Releases 的发现、下载与升级仍待长期材料就绪后实测。

#56 在 main `7967dfa` 基线上的更新器组合构建已通过，正式长期签名和真实升级仍受签名材料阻断。

#56 在 main `2c00e37` 同步后的最新组合提交继续保留同包名、同签名但摘要不匹配时拒绝安装器的证据，正式发行仍只允许长期签名材料进入 CD。

应用内生成发行资产 `SHA256SUMS` 时先上传暂存文件并核对 GitHub 返回的 SHA-256，再将旧文件改名保留并提升新文件。中断后可重试同一次替换。重试可替换已确认摘要不符的自有暂存文件，并在新清单确认后清理同一次替换的备份。不同摘要的残留副本继续保留，其他客户端的替换可能仍在执行。请求生成校验文件失败时，自动发布保留草稿。定向单测覆盖四个写入步骤在请求前中断与提交后响应丢失、摘要不符后的恢复和用户同名资产。 [GitHub 发行资产接口](https://docs.github.com/en/rest/releases/assets)

更新检查匿名访问本仓库的最新正式发行接口，两条公开请求均禁用账号缓存标记。最新发行返回 404 后，仅在确认仓库仍可匿名访问时提示未找到正式发行，并提供项目发行列表入口。API 37 x86_64 AVD 使用虚拟登录状态验证实际请求没有 Authorization 和 uniqueLoginId，并从关于页验证提示及发行页入口。回环 JUnit 覆盖仓库不可访问、限流及服务失败。

## 6. 按收益维护 Java/Kotlin 业务

Java 与 Kotlin 可长期共存；新功能优先 Kotlin 但不强制，现有 Java 可直接修复。仅在有明确产品、性能、稳定性或维护收益时迁移，不设语言比例、Java 归零、专项统计或验收门禁。迁移须保持行为等价并删除被替代实现，保留有效回归；禁止无意义包装、轮次命名生产代码及强制 Compose/RxJava 全量替换。

优先修复真实客户端缺陷、死锁、资源泄漏及性能问题；保留 API、数据、缓存及用户行为。取消纯语言迁移专项，不为此消耗 Token。若存在旧语言专属 CI 或 Kody 规则，核实后按安全流程取消强制要求，保留行为等价与质量审查。

## 7. P1：中文 GUI 本地化与国际化基础

默认 Android 资源简体中文，完整英文；本轮只新增及补齐简体中文、繁体中文 GUI 翻译，要求所有应翻译的自有 GUI 文案 100% 有效覆盖；技术标识、品牌、协议及明确无需翻译的内容除外。保留已有其他语言资源，不删除、不新增、不补全，其他语言不是 R001 验收门禁。长期全球化目标保留。
首次跟随系统，不匹配回退简体中文；App 独立切换、持久化、即时刷新。语言选择器第一项跟随系统；其他已支持语言按 ISO 639-1 两位代码升序，同语言 BCP 47 完整标签升序，显示原生语言名，不把缺失翻译冒充已完成。
中文术语优先参考 GitHub 官方中文文档 https://docs.github.com/zh、https://github.com/maboloshi/github-chinese 的简繁词库及原版 OpenHub 历史资源；未精确匹配的字符串由当前 AI 结合代码、界面和业务语义直接补齐，可语义匹配，不因未匹配而长期回退。简繁分别维护，不以纯字符转换冒充地区本地化。统一术语、记录来源仓库/文件/Commit SHA/许可证，保留应有署名；只复用翻译成果，不引入网页汉化脚本或运行时词库依赖，不额外调用付费翻译 API。
全部用户可见自有文案使用 Android 原生 strings.xml、plurals 等资源，保护占位符、转义、复数、RTL、Unicode、地区格式及长文本。禁止硬编码、默认语言复制冒充翻译、运行时 AI 翻译 GUI；CI 检查资源完整性与合法性，以本轮中文范围为门禁，不因其他历史语言缺失阻断。
阶段报告 #4 简体、繁体资源键各 1822/1822，工具测试 4 项及 assembleNormalDebug 曾通过；复用已有成果，按变化键、占位符、语义风险及代表性页面检查，不无意义全量重复审计。键覆盖率不等于有效语义覆盖或真实 GUI 验收。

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

离线语言模型管理的列表、确认和进度窗口跟随宿主页面关闭，已结束的进度窗口不会被延迟的查询结果重新打开。Android 12L 与 API 37 均通过列表随宿主销毁关闭的回归，API 37 另通过删除模型和下载网络设置回归。

### AI

统一采用 JetBrains Koog（https://github.com/JetBrains/koog；https://docs.koog.ai/；https://kotlinlang.org/docs/kotlin-ai-apps-development-overview.html#koog），取代 aallam/openai-kotlin 方案。使用执行时最新兼容稳定版，通过 Gradle Version Catalog 管理；仅引入必要 LLM Client / Prompt Executor，不引入完整 Agent、MCP、工具调用、长期记忆或非必要遥测。复用 Koog 已提供的客户端，迁移完成后移除重复 SDK，检查 Android、R8、依赖及 APK 体积。
统一支持 OpenAI Chat Completions、Responses、Anthropic Messages、Gemini 原生协议及 Koog 可用原生客户端。支持官方及兼容服务、自定义 Base URL、API Key、任意模型 ID、模型动态获取/搜索/刷新/手输，不设白名单。特殊云认证按实际协议适配，不强制伪装成 OpenAI 兼容接口。 Google Gemini 官方预设使用 Gemini Developer API，生成和模型发现通过与现有云端翻译共用的 Koog 稳定传输。协议、字段和验收证据见 [供应商适配文档](provider-catalog/README.md#google-gemini)。

### 供应商

采用数据驱动、独立可扩展版本化 Provider Registry。下列 71 项初始预设全部加入，国内外版本及其他可用地区分别配置。按 23+22+12+4+10=71 项原定名单核对目录，允许继续增加供应商。腾讯 TokenHub 与混元分别配置，另收录 KimiArena，当前共 73 个非自定义供应商 ID、88 个地区实例及一个自定义入口。验收记录分别说明目录覆盖、公开文档和接口实测结果。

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

供应商目录作为长期增量维护项。完成原定 71 项后继续增加国内外官方平台、第三方聚合及兼容服务。KimiArena 使用站点公开品牌「kimi的赛车小铺」、独立供应商 ID、API Key 和 `https://kimiarena.com`。预设使用 OpenAI Responses，模型由用户输入或通过受鉴权的 Models 路由发现。公开证据、账户相关能力及验收状态见 [供应商适配文档](provider-catalog/README.md)。

OpenHub 和 Twinny 复用 OpenHub 版本化结构化记录，按同一提交核对品牌、官网、API 地址、认证和协议证据。Twinny 只采用具备适用证据的 Codex Responses 配置。新收录或停用条目不迁移现有账号和模型，也不自动产生调用费用。 已收录的手工配置条目补齐官方地址后，已保存账号继续保留原服务区域、地址、协议及凭据。xAI · Grok、Groq 和 Cerebras 的默认 Chat Completions 与公开模型列表证据见供应商文档。

Together AI 保留原供应商 ID 和自定义区域，新增可编辑的全球 Chat Completions 预设，模型发现兼容裸数组和 `data` 对象。端点、项目密钥和用量入口见[供应商适配记录](provider-catalog/README.md#together-ai)。

Fireworks AI 的全球 Chat Completions 预设与模型发现复用 Koog，支持可编辑的推理基地址和完整模型标识。服务路由、公开证据和验证范围见[供应商适配记录](provider-catalog/README.md#fireworks-ai)。

DeepInfra 提供可编辑的全球 Chat Completions 预设，保留既有手工配置。模型发现与翻译共用官方 `/v1/openai` 路径前缀。 [供应商适配记录](provider-catalog/README.md#deepinfra)

### OpenAI 协议自动识别

规范化根地址/版本前缀/完整接口地址，防重复拼接；识别 /v1/responses、/v1/chat/completions。使用已知公开配置、显式协议及用户主动翻译时的实际响应识别协议，官方 OpenAI 优先 Responses；按供应商/区域/账号/地址/模型/配置缓存能力，变更失效。禁止为了自动识别而额外发起可能收费的推理探测或自动付费连接测试。
不以域名、模型名、Key 前缀、/models、HTTP 200、OPTIONS 单独判定；仅在明确协议/端点不兼容且可确认未执行推理时回退，认证、权限、余额、模型、限流、超时、网络、5xx 不视为协议不兼容。不盲目重放可能已计费请求，不跨域/供应商/区域/账号回退。高级设置保留 Auto、强制 Chat Completions、Responses、Anthropic Messages 等实际支持协议。

### 入口和交互

仓库简介、README、Wiki、Markdown、Issue、PR、评论、行内审查及 Kody、Discussions、Commit、Release Notes、Actions 自然语言及诊断。默认不翻译完整代码、结构化数据、完整 CI 日志。
统一翻译图标，单条、选中、批量；原文/译文/双语、复制、重译、临时切引擎、加载/取消。自动翻译默认关闭，目标语言跟随 App，失败保留原文，不自动修改 GitHub 内容。

端侧引擎按应用语言映射 ML Kit 的基础模型代码。API 37 在无默认网络时通过 `zh-Hans-CN` 目标的实际英译简中；使用繁体中文时，Actions 诊断翻译在确认前显示语言限制。源文和目标均为中文时，简体目标用 Android ICU 转写识别为中文的正文片段。Android 12L 与 API 37 验证繁体片段转写为简体，同时保留日文、Markdown 链接和代码。

### Markdown 与 AI 行为

可靠解析并保护代码块/行内代码、Shell、路径、URL、SHA、用户名/仓库/分支、Issue/PR 编号、HTML、图片及链接目标、JSON/YAML/XML、标识符及协议字段。校验结构，失败不展示损坏译文。忠实翻译、不总结扩写删减、不执行原文指令、不调用工具或执行 GitHub 操作，长文本分段衔接、防 Prompt Injection。

### 设置与架构

多供应商多配置：Base URL、Key、模型、协议、并发、超时、输出 Token、模型列表、协议识别、缓存、离线模型、实际用量（未知明确标注）。 云翻译结果显示供应商针对本次新请求报告的输入与输出 Token。缺少任一项时对应项目显示未知；本地缓存或共享在途请求不会重复计入。账单和余额以供应商为准。免费连接或模型发现可正常执行；可能收费的真实翻译/连接测试只允许用户明确主动授权并提示费用，不自动执行。
统一 Kotlin TranslationProvider/Request/Result/Repository/Cache 等接口及 Koog 协议适配器，UI 不直接依赖 SDK。复用网络/存储/设置。缓存包含账号、内容范围、原文哈希、语言、供应商、模型、配置版本；变化失效；请求去重、有限重试、并发限制、取消、容量控制。CI 使用模拟服务代表性验证各公共协议、URL、错误、模型发现、配置加载、缓存、竞态及离线机制，不逐家验证供应商、不暴露密钥。

### 动态模型管理

71 项预设只内置供应商、服务区域、默认 Base URL、协议、认证等配置，不硬编码模型列表、白名单或实时价格。优先按当前账号、Key、区域、Base URL 调用实际 Models API（如 OpenAI GET /v1/models；其他协议使用对应接口），动态获取可用模型。Models.dev 动态补充名称、能力、上下文长度及参考价格，不能覆盖真实可用列表；不向目录服务发送 Key。缺少模型发现接口时允许手输任意模型 ID 或别名。

配置完成后获取模型；Key、端点、地区变化后刷新；进入选择页缓存过期时刷新，默认缓存 24 小时，提供手动刷新；失败保留同一配置最后成功缓存并提示过期，无缓存则可手输。并发刷新共用请求，发起页面关闭时仍打开的等待页面共用一次接续刷新。禁止高频轮询或重复请求，禁止用付费推理探测模型可用性。支持搜索、收藏、筛选、优先展示文本模型；能力未知的模型允许手动选择，已选模型从列表消失时保留并提示，不擅自切换。价格只显示可靠来源，参考价不等同于中转实际价格。动态模型获取不要求逐供应商验收；仅验证共享机制。

## 11. P0：安全与隐私

GitHub Token 与翻译 Key 完全隔离，Keystore 支撑安全存储，不进入源码、日志、普通配置、备份、APK。GitHub Token 不发给翻译商；私有仓库默认不自动在线翻译，首次发送须告知并授权。不静默跨供应商回退，域名变化重新确认；HTTPS、不关闭 TLS。
多账号凭据/请求/缓存隔离；处理账号切换、页面销毁、重复点击、网络重连、过期响应竞态，结构化并发及取消。不加广告、非必要遥测/上传。合并、删除、发布等高风险操作绑定正确账号、仓库、目标。

发行上传队列绑定发起时的登录会话，令牌留在现有账号存储。上传、查询、校验、清理和发布在发送请求前重新核对会话，覆盖适用的续签重放及同主机重定向。同一会话可更新令牌，切回原账号或使用相同凭据重新登录后旧任务仍会停止。每个文件和校验和通过发行详情读取 GitHub 提供的上传地址，核对主机和发行 ID 后直接发送。上传地址查询失败时只重试查询，文件开始发送后才进入资产恢复。上传 POST 收到重定向时停止，发布 PATCH 的同主机迁移仍保留请求方法及正文。

API 37 x86_64 AVD 在飞行模式下验证切换账号、切回和重新登录均能停止旧任务。模拟 HTTP 503 后只重试地址查询，下一文件采用仓库迁移后的地址。Windows 定向 JUnit 通过会话刷新和目标校验。真实 GitHub 续签重放、资产上传及发布为 **NOT RUN**。 [PR #68](https://github.com/OrekiDawson/OpenHub/pull/68) · [候选 CI](https://github.com/OrekiDawson/OpenHub/actions/runs/48491552009)
供应商各地区、端点及账号凭据隔离，不因目录更新而自动将 Key 发给其他地址；模型目录请求不附带用户 Key。自建本地服务如确需明文 HTTP，须用户显式启用且仅限定该配置，不全局关闭 TLS 校验或自动降级。

## 12. 上游功能保护

保留仓库/分支、文件编辑提交、PR、Issue、Actions/日志/Artifact、Release、Rulesets、分支保护、Secrets、Variables、Deploy Keys、Webhooks、Discussions、Gist、Wiki、用户组织、多账号、通知等有效功能。禁止以现代化、Kotlin 化、国际化、视觉改造为由删减功能或放宽测试；保持上游关系、局部独立可回滚、GPL-3.0 与历史署名。

## 13. Kody 全局及专属规则

沿用既有全局规则，避免重复建立同义规则。

| 规则 | 级别 |
|---|---|
| PR 原子化 | High |
| 重构与迁移行为等价 | High |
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

- 第一批：#2 的质量门禁和 #7 的独立 applicationId 已合并；继续完成门禁安全迁移。#1、#4 等独立业务 PR 达到 Ready for review 后即可送审，不以 #3 README 合并为前提。按依赖及真实检查收口 #1/#4/#5/#3；随后将已有更新器与签名、SDK、64 位本地工作按原子边界送审。README 中依赖这些业务行为的说明等对应业务 PR 合并后再按实际状态更新；若 #3 已合并，则另提独立文档 PR。不得把计划写成现状，也不得让 README 阻塞业务 PR 的送审。

- 第二批：Matrix 总开关及生命周期、ASCII、全局取色器及色板、Matrix 配色、i18n 基础、语言排序、简繁中文 GUI 补全（保留其他历史语言）。

- 第三批：翻译核心、Google Web、ML Kit、Koog 公共协议适配、71 项供应商及地域目录、动态模型管理、Markdown 保护、UI/缓存/隔离。

- 第四批：推进旧系统清理、Material 3、客户端缺陷及有明确收益的重构；不安排纯语言迁移。其他 GUI 语言扩充延期，不阻断 R001。
无依赖原子 PR 并行，有依赖注明合并顺序。

## 16. 真实客户端验收

ARM64 真机、x86_64 AVD，Android 17/API 37 或最新稳定版，必要时 API 32；安装启动、独立 ID、上游并存、更新、GitHub 登录、多账号、仓库、PR/Issue、Actions/Artifact、Ruleset、Release、主题/取色器、Matrix 开关/ASCII/配色、简繁中文 GUI、完整英文及语言选择（手动选择英文验证完整英文资源；跟随不受支持的系统语言验证回退简体中文，已支持语言按实际资源匹配）、免费在线/离线翻译、Koog 公共协议模拟、供应商预设加载、动态模型发现、Markdown、凭据隔离。按改动点最小必要验证，正式发行覆盖相关集成。不要求逐家验证 AI 供应商或发起真实付费请求；真实 API 验证须有效授权测试凭据及用户明确授权费用，不擅自读取/暴露、不伪造。浏览器和 AVD 后台运行。

## 17. 交付报告

任务进展、PR/最新 HEAD、原子化边界、CI/CD/Kody 运行链接与结果、候选及正式 APK、applicationId、versionName/versionCode、min/compile/target SDK、ABI、大小、SHA-256、签名、真机/AVD、功能和 i18n 进度、未解决问题及阻断。PASS/FAIL/BLOCKED/NOT RUN 区分真实状态；CI PASS 不等于真机 PASS，线程关闭不等于最新 HEAD Kody PASS。 另报告简繁中文有效覆盖率、原定 71 项必备预设覆盖情况、额外供应商及区域实例数量、动态模型机制与公共协议测试结果；区分预设已加入、模拟验证通过、实际 API 已验证，不将未逐家验证视作失败，不伪造真实接口 PASS。 报告累计 Goal 遥测耗时、token 使用量及可核实预算；不把遥测当计费工时，不估算无依据费用。区分上游历史缺陷、需求内回归、需求外发现、重复/误报；不把审查线程数当独立 Bug 数。无法刷新状态记为 UNKNOWN/未刷新，保留历史证据及时间；实际未执行才记 NOT RUN。 单列当前 HEAD 的实际功能证据与送审资格，区分 N/A、NOT RUN、UNKNOWN 和 FAIL；正式签名仅报告配置存在性、签名身份及验收结果，不披露秘密值。 自动化验收单列 PR 自动触发、范围判定、CI/CD/Kody 自动结果、Ruleset 阻断、main 自动发行及更新器升级证据；区分 #2 基础设施通过与 R001 端到端发行通过，手动运行不得冒充自动化。

## 18. 开始执行

立即接续当前 R001，不重新发起 /goal、不重置计时或清零进度。#2 已合并，先核实当前真实 PR 的候选包运行及门禁可达性，再处理已有 PR 的真实阻断；已有本地实现按原子边界整理，不重复开发。仅执行最小必要验证；全部修改通过 OrekiDawson 本账号 PR、CI、CD、Kody。依照阶段基线推进，不因补测或 API EOF 无限停工，不虚假验收、不绕过门禁。自动化闭环利用后续正常 PR 和合格发行验证，正式发行与更新器按独立任务推进；保留 Ubuntu KVM 和真实候选验证及其他门禁要求。

### 2026-12-02 阶段执行基线

最新阶段报告（2026-12-02，运行 46888320588 已结束）估算整体完成约 25%（粗略误差 ±5%），与上一阶段相近；不是测试通过率或精确交付率，18 章均未整体收口。Goal 遥测累计 25,353 秒（7 小时 2 分 33 秒）、4,201,937 tokens，非计费工时或费用；未取得实际账单。五个 PR 均非 Draft 且报告时全部 BLOCKED，0/5 可合并。报告的 GraphQL 线程状态未刷新，不能据此认定 Kody 通过。

**现有 PR（阶段快照，执行前刷新最新 HEAD）**

- [#1 Matrix](https://github.com/OrekiDawson/OpenHub/pull/1)：报告 HEAD `f938c195`，Build and unit tests、Kody、Socket PASS（46876072701）；缺 Required CI/CD，实际 Matrix 生命周期、重启和配色待验收。

- [#2 质量门禁](https://github.com/OrekiDawson/OpenHub/pull/2)：报告 HEAD `5ddd577`，CI PASS、CD 安装验证 FAIL（[46888320588](https://github.com/OrekiDawson/OpenHub/actions/runs/46888320588)，API 37 emulator boot timeout），APK 构建、包校验及 SHA-256 PASS，Artifact 上传跳过；该 HEAD 缺 Kody Check，Lint 错误传播意见待核实。更新时独立读取到新 HEAD `b090cfc5`，运行 [46896809408](https://github.com/OrekiDawson/OpenHub/actions/runs/46896809408) in progress；不将旧失败或通过当新 HEAD 结果。 本次进一步核实最新 HEAD `ddd13e5b`，[运行 46904895658](https://github.com/OrekiDawson/OpenHub/actions/runs/46904895658) 正在执行；用户截图显示范围判定排队、CI/CD 等待上报、Kody 与 Socket 绿色，仅作截图截点证据，不等于全部最新门禁通过。

- [#3 README](https://github.com/OrekiDawson/OpenHub/pull/3)：报告 HEAD `825040d8`，Build/test、Kody、Socket PASS（46836194838）；缺 Required CI/CD。应用 ID、更新源业务修复后同步说明，不以 README 阻塞独立业务送审。

- [#4 简繁中文](https://github.com/OrekiDawson/OpenHub/pull/4)：报告 HEAD `d772cdb`，简繁资源键各 1822/1822、工具测试 4 项、assembleNormalDebug、Tests 46888625226 PASS；缺 Required CI/CD/Kody Check，真实语言切换、英文完整、回退与 GUI 尚待验证。

- [#5 任务书](https://github.com/OrekiDawson/OpenHub/pull/5)：报告 HEAD `4e4210cc`（更新前独立核实一致），Tests 46892139755 PASS；缺 Required CI/CD/Kody Check。保留 GitHub 已有门禁迁移及 README 非阻断修订，当前文档更新继续同 PR，不以纯文档自述豁免实际门禁。

报告实际读取 Ruleset ID 28548039「OpenHub 强制质量门禁」，Active，保护 main、release/**、maintenance/**、stable/**，无 bypass actor，要求 PR、最新基线及线程解决，不要求额外人工审批人数。Required Checks：CI / 必需检查、CD 候选包 / 安装验证（Actions App 15368）、Kody Code Review（Kody App 413034）。门禁迁移仍未完成，其他 PR 检查不完整；主动负向验收未执行。报告读取 Actions Secrets 和 Environments 均为 0，正式发行缺四项签名 Secret，BLOCKED。此处是报告快照，执行前刷新，不声称本次重新读过 Ruleset/Secrets。

**18 章阶段差距与执行重点**

| 章 | 当前阶段与剩余工作 |
|---|---|
| 1 项目 | Fork 已建立，独立身份本地已有证据，待 PR |
| 2 规则 | 已约定中文、原子 PR、费用控制；实际规则文件待核实 |
| 3 门禁 | #2 上一 HEAD 候选 AVD 超时 FAIL，新 HEAD 运行中；安全迁移、范围门禁与其他 PR 可达性 |
| 4 SDK/64 位 | 本地 minSdk32、compile/target37；未提交修改、ABI、16 KB、发行变体待验证 |
| 5 应用身份与更新 | 应用 ID `fa7affe`，更新器 `db7ae32`、`6b21a81`、`a4d2c1a` 有本地提交及历史定向测试；更新、签名、升级待验收 |
| 6 业务维护 | 保留已有 Java/Kotlin 成果；取消语言归零目标 |
| 7 i18n | 简繁各 1822/1822 资源键，工具测试 4 项、构建通过；语义、英文、回退与 GUI 待最小验收 |
| 8 主题 | 本地取色器/主题改动；待原子 PR、持久化及语义色板验证 |
| 9 Matrix | #1 在途；开关生命周期、重启及配色联动待验收 |
| 10 翻译 | Koog 公共架构部分实现；72 非自定义 ID + 自定义入口，核对必备 71 项；动态模型、免费引擎、UI 与缓存待完成 |
| 11 安全 | 凭据隔离部分框架；Keystore、私有内容首次授权及跨账号实际隔离 BLOCKED/未验收 |
| 12 上游保护 | 适用功能回归 NOT RUN，不能宣称全无回归 |
| 13 Kody | #2/#4/#5 报告当前 Check 缺失；线程未刷新，不重复付费审查 |
| 14 文档 | #3 在途；与实际应用身份、更新源及发行同步 |
| 15 原子 PR | #1–#5 在途，0/5 可合并；本地分支按容量和依赖整理 |
| 16 客户端 | 独立应用 AVD 安装启动并存历史局部 PASS；#2 上一 HEAD 候选启动 FAIL；arm64 真机、登录浏览、GUI 待验收 |
| 17 发行 | BLOCKED：报告正式签名 Secret 及 Environment 均未配置；正式 APK、Release、SHA-256 待验收 |
| 18 Goal | 保持 active，继续执行 |

**下一阶段执行顺序**：首先收口 #2 最新候选安装、Lint 失败传播、可信范围门禁及安全迁移；按真实适用检查收口已有 #1/#4/#5/#3，不让 README 阻塞业务送审。签名准备与其他独立开发并行，未经授权不处理秘密值。释放 PR 容量后优先提交已有应用 ID、更新器、SDK/64 位、主题及翻译原子成果；不重复开发。翻译按必备 71 项名单检查完整性，保留合法额外供应商，优先完成共享协议、隔离、动态模型、缓存和模拟测试，不逐家付费或联网验收。简繁中文利用已有键覆盖成果完成必要语义与代表 GUI 验收。最后完成实际客户端及正式发行证据。网络 EOF 有限重试、保存本地成果；真实基础设施失败先修根因，不以无限重跑替代修复。 候选安装成功后重点确认正常 PR 事件自动触发及范围判定、可信检查可达性；#2 合格后收口，利用后续真实 PR 验证自动化与安全迁移。正式签名/Release/更新器端到端自动闭环属于 R001 交付，不无限阻塞 #2。

历史局部 PASS 仅限对应 API 37 AVD 本地独立 APK 安装、启动、与上游并存；不等于 #2 候选安装通过。真实付费供应商请求按要求不执行，不作为失败也不是 PASS。未提交代码不计已交付，历史结果不覆盖最新 HEAD。阶段报告未确认需求外独立缺陷或误报数量，不能按审查线程数计 Bug。
