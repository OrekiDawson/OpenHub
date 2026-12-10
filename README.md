# OpenHub

[![GitHub Releases](https://img.shields.io/github/v/release/OrekiDawson/OpenHub?include_prereleases&label=Release)](https://github.com/OrekiDawson/OpenHub/releases)
[![Android](https://img.shields.io/badge/Android-12L%2B-0078D4)](#安装)
[![License](https://img.shields.io/badge/License-GPL--3.0-0078D4)](LICENSE)

**把 GitHub 仓库管理装进口袋。**

OpenHub 是一款开源的 Android GitHub 客户端。这个仓库是我（[OrekiDawson](https://github.com/OrekiDawson)）维护的独立分支，建立在已有 OpenHub 项目的基础上。

我希望它不只是用来看看仓库、收收通知的客户端。人在电脑前可以完成的日常 GitHub 管理工作，离开电脑后也应该尽可能顺手地完成：查看 CI 日志、处理 PR 审查意见、管理分支、修改 Ruleset、下载构建产物，乃至发布版本。

我选择继续维护 OpenHub，而不是从零重写一款客户端。它已经积累了不少实用功能，值得保留下来。接下来的工作是让它更易读、更好维护，也更适合不同语言的用户。

[下载与发行](https://github.com/OrekiDawson/OpenHub/releases) · [反馈问题](https://github.com/OrekiDawson/OpenHub/issues) · [查看 PR](https://github.com/OrekiDawson/OpenHub/pulls) · [构建记录](https://github.com/OrekiDawson/OpenHub/actions)

## 现有功能

以下是本分支继承的主要功能范围。实际操作受 GitHub API、仓库权限、账号权限以及 GitHub 服务端策略限制。

| 模块 | 能做什么 |
| --- | --- |
| 仓库 | 创建、浏览、搜索、收藏、Fork、同步 Fork、管理设置与分支 |
| 代码 | 查看、编辑、上传、重命名、删除文件，提交变更，查看历史、Blame 与 Diff |
| Pull Request | 创建与编辑、草稿、逐行审查、提交建议、解决讨论、查看检查状态及合并 |
| Issue | 创建与编辑、评论、子 Issue、关联关系、标签、负责人和里程碑 |
| GitHub Actions | 查看工作流、运行记录、Job、日志与 Artifact，触发、取消和重新运行工作流 |
| Releases | 创建、编辑、发布版本，上传与下载资产，查看校验值和版本通知 |
| 仓库治理 | 分支保护、Rulesets、Secrets、Variables、Deploy Keys、Webhooks 与安全告警 |
| 其他 | Discussions、Gist、Wiki、用户与组织、通知、多个账号、Markdown 与离线缓存 |

这些是继续维护的基础，而不是本次 Fork 新增功能的清单。

## 当前主线

- 界面支持简体中文、繁体中文和英文。可以跟随系统语言，也可以通过 Android 的应用语言设置选择。
- 新安装的主题跟随系统明暗，仍可手动选择浅色、深色或 AMOLED。默认强调色为 `#0078D4`。在设置的外观分组可用 HSV 色盘、HEX 或 RGB 选择颜色，也可以选择 16 个预设、查看最近使用的颜色或恢复默认。
- Matrix 雨幕和解码文字默认关闭。开启后，装饰字符使用可打印 ASCII，颜色可跟随主题或单独设置。雨幕速度、密度和不透明度可在外观设置预览和调整。
- 仓库简介、README、Wiki、Issue 和 PR 的正文与评论、PR 行内审查、讨论正文与回复、提交说明以及发行说明已提供翻译。Markdown 阅读器支持长按选取正文翻译，讨论页支持批量翻译所选帖子与回复，Actions 诊断支持端侧翻译。预览可切换原文、译文和双语，也可以重新翻译或临时更换引擎。目标语言跟随界面语言。
- 可选云端供应商、非官方 Google 翻译网页接口或 Google ML Kit 端侧翻译。ML Kit 首次使用需下载相应模型，暂不支持繁体中文目标。云端支持 OpenAI Chat Completions、Responses、Anthropic Messages 和 Gemini 原生 API。可按供应商和地区选择预设或填写自定义地址与模型，按账号设置超时、并发数和输出上限。模型列表可刷新及收藏，云端预览显示供应商为本次请求报告的 Token 用量。各供应商的实际支持情况见[适配文档](docs/provider-catalog/README.md)。
- CI 构建 normal 和 fullName 候选包，并在 API 37 x86_64 AVD 安装和启动。候选包另通过了实测 16 KB 页 AVD 的安装和冷启动。主线 CD 使用长期 v3.0 签名身份构建和校验正式 Universal APK。正式发行说明默认推荐 normal 变体，并提供对应的 SHA-256。

登录页已采用紧凑的 Material 3 布局。

## 安装

- 系统要求：Android 12L（API 32）及以上。
- 本分支的发行入口：[GitHub Releases](https://github.com/OrekiDawson/OpenHub/releases)。
- 内置更新器匿名查询本仓库的 GitHub Releases，按当前安装变体下载并校验 SHA-256。仓库可访问且暂无正式发行时，手动检查会提供项目发行页。已下载的更新包可离线复验。打开 Android 安装器前会核对 APK 的版本与发行标签、包名及签名。API 37 模拟器已验证 normal 从本地用正式证书签名的 3.18.2 候选包覆盖升级至 3.18.3。fullName 已通过全新安装和启动。 [正式发行](https://github.com/OrekiDawson/OpenHub/releases/tag/v3.18.3)
- 如果尚无本分支的可用发行包，请自行构建或等待正式发行。不要将其他 Fork 的 APK 当成本分支的发行版本。
- **当前应用 ID：** 默认分支使用 `net.oreki.openhub`，可与应用 ID 不同的 nikakvo 上游版本并排安装。此前使用 `io.github.nikakvo.openhub` 的安装不会被覆盖，登录状态与私有数据也不会自动迁移。请保留旧应用，确认所需数据已转移后再决定是否卸载。
- **原地更新条件：** Android 要求应用 ID 与签名身份均兼容。请以对应发行产物的信息为准，不要用调试包覆盖正式安装。

OpenHub 继承了个人访问令牌（PAT）登录方式。浏览器 OAuth 登录是否可用取决于构建配置。建议按实际需要授予最小权限，不要将令牌交给不可信的应用或服务。

<a id="security-and-privacy"></a>

## 安全与隐私

本项目涉及仓库写入、合并、发布和凭据管理，因此安全性不能仅凭功能说明判断。

现有上游实现包括 Android Keystore 支撑的 GitHub 凭据保护、账号隔离、HTTPS 连接和敏感数据备份限制。本分支继续维护这些安全边界。

翻译服务配置按 GitHub 账号隔离，API Key 使用独立的 Keystore 存储。在线翻译由用户选择引擎并确认发送。GitHub Token 仅供 GitHub 请求使用。

安全问题请通过 [SECURITY.md](SECURITY.md) 所述方式私下报告，不要将密钥、令牌或私有仓库内容放到公开 Issue 中。

## 从源码构建

持续集成使用 JDK 25 和 Android SDK Platform 37；Java 源码及字节码目标仍为 17。建议使用与 CI 相同的 JDK。安装工具后：

```bash
git clone https://github.com/OrekiDawson/OpenHub.git
cd OpenHub
./gradlew assembleNormalDebug
```

Windows 可使用 `gradlew.bat` 替代 `./gradlew`。

运行单元测试与 Lint：

```bash
./gradlew testNormalDebugUnitTest lintNormalDebug
```

默认 Debug APK 位于：

```text
app/build/outputs/apk/normal/debug/
```

当前构建包含 `normal`（OpenHub）和 `fullName`（OpenHub for GitHub）两个产品变体。

如需配置浏览器 OAuth 登录，可自行创建 [GitHub OAuth App](https://github.com/settings/developers)，回调地址为 `net.oreki.openhub://login`，在本地未纳入版本控制的 `local.properties` 中填写：

```properties
openhub_client_id=your_client_id
openhub_client_secret=your_client_secret
```

请注意，移动端 APK 中打包的 OAuth 客户端密钥不能视为真正的服务端秘密。不要提交真实凭据。

自定义发行签名可通过本地 `local.properties` 中的 `sign_path`、`store_password`、`key_alias`、`key_password` 配置。未配置发行密钥时，通过 Gradle 构建的 Release APK 保持未签名，不能直接安装。

在 Linux 或 macOS 的 Bash 中，可显式指定自己的密钥库、别名和输出目录。以下命令不加载口令文件，也不使用继承的口令环境变量，脚本会交互询问口令。先替换示例中的路径和别名。

```bash
env -u KEYSTORE_PASSWORD -u KEY_PASSWORD SIGNING_ENV=/dev/null \
  KEYSTORE="$HOME/keys/openhub-local.jks" KEY_ALIAS=openhub-local \
  OUT_DIR="$PWD/app/build/local-release" bash ./build.sh
```

如确需口令文件，请注意 `build.sh` 会把它当 Bash 脚本执行，权限过宽时也只警告、不拒绝。只加载自己创建、仅本人可读写（如 `0600`）、且其他用户无法替换的文件，文件里只设 `KEYSTORE_PASSWORD` 和 `KEY_PASSWORD`，不要重设密钥库或别名。无法保证这些条件时，使用上面的交互方式。

安装前，用 Android SDK Build Tools 的 `apksigner verify --print-certs` 核对 APK 签名证书的 SHA-256 指纹是否与预期一致。不要把密钥或口令提交到 Git。自行签名的 APK 不等于项目正式发行包，也不能覆盖采用不同签名的安装。

## 开发与贡献

欢迎通过 Issue 报告问题，也欢迎提交 PR。

本分支的默认开发语言是简体中文，代码标识符和公共协议字段保持规范英文。每个 PR 只负责一个明确目标，独立测试、审查与合并。功能改造、依赖升级、重构和 CI/CD 基础设施变更不随意混在一起。

Java 和 Kotlin 都可用于业务和 JUnit 测试。新功能优先考虑 Kotlin，语言迁移以能改善产品、性能、稳定性或维护为前提。

提交问题时尽量附上应用版本、Android 版本、复现步骤和必要的脱敏日志。提交 PR 时说明实际改动及验证结果，未运行的测试明确标注。

## 上游与致谢

OpenHub 并非由我从零开发。这份代码来自多年累积的开源工作：

- [ThirtyDegreesRay / OpenHub](https://github.com/ThirtyDegreesRay/OpenHub)：原始 OpenHub 项目。
- [yxj-github-437 / OpenHub](https://github.com/yxj-github-437/OpenHub)：持续维护与现代化工作。
- [nikakvo / OpenHub](https://github.com/nikakvo/OpenHub)：本分支直接继承的上游项目。
- [Kosh / FastHub](https://github.com/k0shk0sh/FastHub)：部分代码来源。

感谢原项目的翻译、测试、修复及其他贡献者：

* [moriel5](https://github.com/moriel5)：希伯来语翻译
* [Henry2o1o](https://github.com/Henry2o1o), [squeezer11](https://github.com/squeezer11), [ropaha](https://github.com/ropaha)：德语翻译
* [Edfgdz](https://github.com/Edfgdz)：测试与建议
* [pzhlkj6612](https://github.com/pzhlkj6612)：中文 README 改进
* [hiteshnayak305](https://github.com/hiteshnayak305)：印地语翻译
* [KcNirvana](https://github.com/KcNirvana)：葡萄牙语翻译
* [sclickk](https://github.com/sclickk)：英文翻译改进
* [Zazsona](https://github.com/Zazsona)：AMOLED 主题
* [Aqueminivan](https://github.com/Aqueminivan)：英文 README 改进
* [XF-zhjnc](https://github.com/XF-zhjnc)：缺陷修复
* [fergthh](https://github.com/fergthh)：西班牙语翻译
* [chiyi4488](https://github.com/chiyi4488)：繁体中文翻译
* [left4j](https://github.com/left4j)：俄语翻译
* [TheParanoik](https://github.com/TheParanoik)：波兰语翻译
* [X1nto](https://github.com/X1nto)：格鲁吉亚语翻译
* [MerkeX](https://github.com/MerkeX)：意大利语翻译
* [Vistaus](https://github.com/Vistaus)：荷兰语翻译
* [pkubanek](https://github.com/pkubanek)：捷克语翻译
* [LouisUnnoficial](https://github.com/LouisUnnoficial)：巴西葡萄牙语翻译

感谢本项目使用的开源库与参考项目：[Room](https://developer.android.com/training/data-storage/room)、[RxJava](https://github.com/ReactiveX/RxJava)、[RxAndroid](https://github.com/ReactiveX/RxAndroid)、[Retrofit](https://github.com/square/retrofit)、[Dagger](https://github.com/google/dagger)、[Glide](https://github.com/bumptech/glide)、[DataAutoAccess](https://github.com/ThirtyDegreesRay/DataAutoAccess)、[GitHub-Trending](https://github.com/thedillonb/GitHub-Trending)、[commonmark-java](https://github.com/commonmark/commonmark-java)、[Media3 ExoPlayer](https://github.com/androidx/media)、[jsoup](https://github.com/jhy/jsoup)、[OctoDroid](https://github.com/slapperwan/gh4a)、[FastHub](https://github.com/k0shk0sh/FastHub)、[highlight.js](https://github.com/highlightjs/highlight.js)、[github-markdown-css](https://github.com/sindresorhus/github-markdown-css)、[highlightjs-line-numbers.js](https://github.com/yauhenipakala/highlightjs-line-numbers.js)。

## 许可证

本项目继续采用 [GPL-3.0](LICENSE) 许可证。保留上游版权、署名与 Git 历史。

ThirtyDegreesRay:
> Copyright (C) 2017 ThirtyDegreesRay.
> Licensed under the [GPL-3.0](https://www.gnu.org/licenses/gpl.html).
> (See the [LICENSE](https://github.com/ThirtyDegreesRay/OpenHub/blob/master/LICENSE) file for the whole license text.)

nikakvo 分支的修改：
> Copyright (C) 2026 Tears Burn (nikakvo).
> Licensed under the [GPL-3.0](https://www.gnu.org/licenses/gpl.html).

Kosh（上游注明有 13 个文件包含来自 FastHub 的代码）：
> Copyright (C) 2017 Kosh.
> Licensed under the [GPL-3.0](https://www.gnu.org/licenses/gpl.html) license.
> (See the [LICENSE](https://github.com/k0shk0sh/FastHub/blob/master/LICENSE) file for the whole license text.)
