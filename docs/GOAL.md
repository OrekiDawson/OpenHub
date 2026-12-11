# OpenHub R001 全局 Goal Prompt

继续 [OpenHub](https://github.com/OrekiDawson/OpenHub) 的既有 R001 Goal，继承累计计时、工作树、提交与已验证成果。Windows 优先使用 Git Bash。维护者身份必须核验为 `OrekiDawson`。最新任务与历史证据见 [任务书](TASKBOOK.md)，长期开发与交付约束见 [AGENTS.md](../AGENTS.md)。持续在本文件更新 Goal。

## 当前阶段

[v3.18.3](https://github.com/OrekiDawson/OpenHub/releases/tag/v3.18.3) 已正式发布。两份 Universal APK 的公开下载、v3.0 签名和 SHA-256 复核通过。API 37 x86_64、16 KB AVD 的公开更新器覆盖升级、数据保留和 fullName 正式安装均已通过。验收证据见 [任务书](TASKBOOK.md)。

唯一目标是完成本次正式发行及必要验收。冻结功能范围，停止新增功能、额外重构、扩大测试范围和无关技术债清理。收口必要 PR、CI、Kody 与发布阻断。保留已有有效测试，只补齐本次发行所需验收。首发使用 3.18.3（Android 版本代码 314），保留 3.18.2 的历史标签。

本次 ARM64 真机验收为 **SKIPPED（用户授权）**。豁免只适用于本次 3.18.3 首发，后续按长期真机验收规则执行。本次继续复用 Android 12L、API 37 x86_64、16 KB AVD 和候选升级的有效证据。调试或候选证书的覆盖安装证据只适用于对应测试包。

1. 核对正式版本、构建提交、更新日志、发行说明与现有 PR 的最新 HEAD、目标分支、CI、Kody、Ruleset 和审查线程。
2. 按维护者最新授权，使用受保护发行环境中的 `oreki.jks` 和 `oreki` 原有身份执行 v3.0 签名，并用 Android 官方工具核对签名及证书指纹。由通过 CI 的受保护 main 发行提交触发正式 CD。
3. 构建 normal 与 fullName 两种正式 Universal APK，各包含 `arm64-v8a` 与 `x86_64`。核对最终 APK 原生库、包名 `net.oreki.openhub`、版本名、版本代码、SDK、16 KB ZIP 对齐及 v3.0 签名。为每个正式 APK 自动生成并复核 SHA-256。两种变体保留更新器使用的资产名称。
4. 在 GitHub Releases 发布中文发行说明、正式 APK 及校验文件，顶部默认推荐 normal Universal APK。复核公开版本、标签指向、下载链接和下载内容的签名、原生库与 SHA-256。用真实 Release 验证更新器发现、下载、校验与安装。首次发行若缺少同包名、签名身份兼容的旧版安装基线，记录实际能验证的路径和真实升级缺项。
5. 合并满足实际门禁的必要 PR。清理已完成且已推送、干净、无人使用的工作树、分支及本次临时产物。保留未交付本地成果。正式发行及验收完成后结束当前 Goal，停止 OpenHub 开发及相关巡检，等待下一阶段指令。

## 长期产品范围

- 优先交付稳定的客户端体验。按用户影响处理崩溃、卡顿、死锁、资源泄漏、并发和核心功能缺陷。
- minSdk 32，compileSdk/targetSdk 37 或更高正式稳定版本，支持 arm64-v8a、x86_64 和 16 KB 页。维持独立应用身份与 GitHub Releases 更新闭环。
- 保留紧凑的 Material 3、Fluent 配色、默认强调色 `#0078D4`、完整取色器和 16 色预设；Matrix 保留总开关、可打印 ASCII、主题联动和生命周期安全。
- 简体和繁体 GUI 有效覆盖率均为 100%，保留完整英文与其他历史语言。中文 README 与真实产品状态一致。
- 保留免费在线和离线翻译、Koog 公共协议适配、原定 71 项预设及动态模型管理。原生或兼容协议能力按证据记录。长期维护 KimiArena 等内置供应商，KimiArena 独立于月之暗面，基础元数据、官网及能力按 [结构化目录](provider-catalog/README.md) 与 Twinny 核对。按用户选择接入，保留可编辑地址、模型和参数，无隐式切换或额外费用。OpenHub 开发凭据与客户端验收凭据独立。
- GitHub Token 与翻译 API Key 隔离，私有内容发送前有相应授权，多账号隔离并安全存储。保留有效上游功能、GPL-3.0 与作者署名。

## 长期工程与发布规范

- Java 与 Kotlin 可长期共存，新功能优先 Kotlin。实质收益明确时再迁移，保持接口、数据和用户行为。Java 与 Kotlin 均可编写 JUnit；保留真实质量门禁。语言比例、Java 归零、强制 Compose 与全量 RxJava 替换均不设为验收目标。
- 开发与 Kody 独立配置。本阶段用户授权当前 Kimi Arena 开发端点继续运行，Kody 使用 IKunCode；核验实际配置，不擅自切换 Provider、充值、改稳定网络、触发额外付费审查或泄露凭据。Kodus CLI 仅执行已确认免费的操作。
- 以 main 为审查、合并及发行基线。使用独立工作树、原子 PR，复用已有 PR，未关闭 PR 含 Draft 最多 5 个。超过 2 小时优先收口，超过 4 小时优先解决阻断。每 15～30 分钟检查真实增量，每小时重读任务书和长期规则。整点前后 5 分钟内推送具备交付条件的修改。保留 LF 索引，必要 Windows 原生脚本用 CRLF，保持全局 Git 配置。
- CI、Kody 与适用安全检查独立并行。按实际 Ruleset 校验可信检查、最新基线和审查线程，满足门禁后默认 squash。在授权范围内自主处理代码、PR、测试、提交、推送、合并与发行。保留仓库的所有权、可见性和门禁；提交、PR、Issue 与发行说明使用简体中文。
- 候选 APK 的构建、安装、启动及验收属于 CI；正式构建、签名、校验及发行属于 CD。按改动复用 Windows 构建、JUnit、Lint、GitHub-hosted Ubuntu AMD64 KVM、API 37 x86_64 AVD 与必要的 ARM64 真机验收。后台 AVD、浏览器、巡检不抢占桌面。所有正式发行必须提供覆盖项目全部 ABI 的 Universal APK，可另附分架构 APK。每个正式 APK 使用一致版本、包名和既有 v3.0 正式签名身份，并附 SHA-256。
- 工作树与 Windows 磁盘执行 [磁盘治理规则](../AGENTS.md#磁盘与工作树治理)。整点核对工作树占用，合并后回收已交付且无人使用的工作树，C 盘低于 100 GB 主动清理，低于 30 GB 暂停非必要的大规模构建。
- 定期依赖维护由 GitHub Dependabot 执行。常规版本每周检查、冷却 7 天、最多两个开放 PR。安全更新优先；项目最多五个开放 PR。可信补丁的自动合并与 Kody 许可证豁免遵循项目依赖规范，并保留 CI、安全与许可证检查。 [依赖维护规范](dependency-maintenance.md)
- 报告真实检查和发布状态，使用 **PASS、FAIL、BLOCKED、NOT RUN、UNKNOWN、N/A、SKIPPED**。SKIPPED 须记录原因。临时签名、模拟与候选验收不得作为正式签名、真实升级或真机通过的证据。只在实际发布与必要验收完成后关闭本次 Goal。
