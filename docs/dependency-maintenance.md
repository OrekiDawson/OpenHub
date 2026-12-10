# OpenHub 依赖维护

Gradle 与 GitHub Actions 由仓库的 Dependabot 管理。Gradle 包含应用、更新器测试夹具、版本目录、构建插件和 Wrapper。Python 工具使用标准库。仓库没有 Cargo 或 pip 依赖清单。Highlight.js 的 npm 清单随预构建资源分发，应用不通过 npm 安装它。更新该资源需要同步替换资源和核对许可证及摘要。

## 更新节奏与队列

- Gradle 和 GitHub Actions 各自每周检查，常规版本发布满 7 天后纳入更新。每个生态最多保留 1 个常规版本 PR，仓库合计最多 2 个。各生态分别合并 patch 和 minor，major 单独开 PR。
- 安全更新使用 GitHub 的独立通道，优先处理。Gradle 依赖图由受保护的 main 通过官方 Gradle 操作提交。GitHub 安全更新有独立的原生上限。维护者按全仓最多 5 个未关闭 PR 的规则协调队列，遇到安全更新时优先收口其他 PR。
- 复用现有 PR、CI 和安全检查。配置或依赖更新只验证受影响范围。版本与安全更新均保持真实 CI、许可证核对与适用测试。

## 自动合并与 Kody 许可豁免

- 仅允许 GitHub 认证、提交签名验证通过的同仓库 Dependabot PR 进入自动流程。当前低风险范围为只修改版本目录里 jsoup 的单个补丁版本且维护者无变化的 PR。major、minor、构建插件、原生依赖、工作流及其他文件的改动由维护者审核。
- 自动流程直接核对 Maven Central 中更新前后的 MIT 许可证声明，等待相同 HEAD 的必需 CI、候选安装、Socket 结果和 Kody。仅在官方 Kody App 报告作者未获得许可证并返回 SKIPPED 时适用许可豁免，记录原始状态。真实审查失败、缺少来源或不明跳过原因均需人工处理。
- CI 完成后触发合并评估。GitHub 原生每日任务补查外部检查晚于 CI 完成的 PR。自动合并使用 GitHub 原生 squash 并锁定已核对的 HEAD，合并后派发受保护 main 上的依赖图更新。Ruleset 继续要求 PR、最新基线、CI、Kody 和审查线程处理。高权限自动合并工作流仅通过 GitHub API 和可信元数据核对，禁止检出或运行 PR 代码。
- main 对应的发行标记尚未发布时，暂停自动合并。补丁合并后更新受保护 main 的依赖图。版本号、正式发行标记与发行流程由独立的版本 PR 管理。
- 基础设施独立于业务开发任务运行。验收应引用实际 Dependabot PR 的检查结果和分支状态。配置校验通过与线上安全更新、自动合并结果分别记录。
