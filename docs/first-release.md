这是 OrekiDawson 维护的 OpenHub 独立分支首发。OpenHub 是一款开源的 Android GitHub 客户端，可浏览和管理仓库、审查 PR、处理 Issue、查看 Actions 日志及下载构建产物。

### 下载安装

- 支持 Android 12L（API 32）及以上，安装包包含 arm64-v8a 和 x86_64，可在使用 16 KB 内存页的设备上运行。
- 推荐下载 `app-normal-release.apk`，桌面名称为 OpenHub。需要 OpenHub for GitHub 桌面名称时可选择 `app-fullName-release.apk`。两种变体均为 Universal APK，使用同一正式签名，可用各自的 `.apk.sha256` 文件核对下载内容。
- 本分支的应用 ID 为 `net.oreki.openhub`，可与应用 ID 不同的上游版本并排安装。上游应用的登录状态和私有数据需在原应用中保留。
- 后续稳定版可在应用里检查更新。更新器按已安装的变体下载，在打开 Android 安装器前核对 SHA-256、包名、版本和签名。

### 本分支的主要变化

- 界面提供简体中文、繁体中文和英文，默认跟随系统语言与明暗模式。登录页采用紧凑的 Material 3 布局。
- 默认强调色为 `#0078D4`。外观设置提供完整取色器和 16 个预设。Matrix 特效默认关闭，可独立开启并调整颜色、速度、密度及不透明度。
- 支持翻译 README、Wiki、Issue、PR、讨论、提交说明和发行说明。Markdown 阅读器可长按选取正文，译文预览可切换原文、译文和双语。端侧翻译首次使用需下载语言包。云端翻译按 GitHub 账号隔离配置及密钥，发送前由用户确认。

本项目以 GPL-3.0 发布，沿用原项目及直接上游的署名。 [项目说明](https://github.com/OrekiDawson/OpenHub#readme) · [直接上游](https://github.com/nikakvo/OpenHub) · [原项目](https://github.com/ThirtyDegreesRay/OpenHub)
