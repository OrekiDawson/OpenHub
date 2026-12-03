# OpenHub

[![GitHub Releases](https://img.shields.io/github/v/release/OrekiDawson/OpenHub?include_prereleases&label=Release)](https://github.com/OrekiDawson/OpenHub/releases)
[![Android](https://img.shields.io/badge/Android-8.0%2B-0078D4)](#安装)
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

## 维护方向

我更看重日常使用时是否顺手，而不是功能列表看起来有多长。

- **中文优先，面向全球。** 简体中文作为主要开发语言，逐步补齐应用国际化。支持跟随系统语言及手动选择语言。
- **Kotlin 化。** 新增业务使用 Kotlin，逐模块迁移存量 Java，保留行为与数据兼容性，不为了换语言而重写整个应用。
- **界面现代化。** 采用 Material 3 的组件与语义色彩，保留管理工具需要的信息密度。计划以 `#0078D4`（RGB 0, 120, 212）作为默认强调色，提供低至中等饱和度预设和完整 RGB 取色器。
- **Matrix 个性化。** 计划将特效改为默认关闭的可选项，仅允许可打印 ASCII 装饰字符，支持独立配色或跟随应用强调色。
- **内容翻译。** 计划支持 README、Issue、PR、审查意见和发行说明的翻译，接入免费翻译方案及 OpenAI、Anthropic 兼容接口。OpenAI 协议自动识别，支持自定义供应商，并保护 Markdown 结构、代码片段与凭据。
- **持续交付。** 通过独立、原子化的 PR 迭代，建立强制 CI（含候选 APK 的安装与启动验收）、独立 Kody 审查及合并后的正式发行流程。

以上是开发方向，不代表已经全部实现或发布。请以本仓库已合并代码、实际构建结果及 Releases 为准。

## 安装

- 系统要求：Android 8.0（API 26）及以上。
- 本分支的发行入口：[GitHub Releases](https://github.com/OrekiDawson/OpenHub/releases)。
- **当前更新源：** 内置更新检查仍指向上游 `nikakvo/OpenHub`。启动时的自动检查和应用内手动检查可能提示下载上游 APK，无法发现本分支的新版本。更新源切换前，请关闭内置自动更新检查，并通过本仓库的 Releases 页面手动查看新版本。
- 如果尚无本分支的可用发行包，请自行构建或等待正式发行。不要将其他 Fork 的 APK 当成本分支的发行版本。
- **当前应用 ID：** 默认分支使用 `net.oreki.openhub`，可与应用 ID 不同的 nikakvo 上游版本并排安装。此前使用 `io.github.nikakvo.openhub` 的安装不会被覆盖，登录状态与私有数据也不会自动迁移。请保留旧应用，确认所需数据已转移后再决定是否卸载。
- **原地更新条件：** Android 要求应用 ID 与签名身份均兼容。请以对应发行产物的信息为准，不要用调试包覆盖正式安装。

OpenHub 继承了个人访问令牌（PAT）登录方式。浏览器 OAuth 登录是否可用取决于构建配置。建议按实际需要授予最小权限，不要将令牌交给不可信的应用或服务。

<a id="security-and-privacy"></a>

## 安全与隐私

本项目涉及仓库写入、合并、发布和凭据管理，因此安全性不能仅凭功能说明判断。

现有上游实现包括 Android Keystore 支撑的 GitHub 凭据保护、账号隔离、HTTPS 连接和敏感数据备份限制。本分支继续维护这些安全边界。

计划中的在线翻译必须由用户选择供应商；不得向翻译服务发送 GitHub Token，私有仓库内容不得默认自动发送。用户提供的第三方 API 服务有各自的隐私政策和安全风险。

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

新增业务使用 Kotlin。修改历史 Java 代码时优先渐进迁移，不进行无关的全仓库格式化。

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
