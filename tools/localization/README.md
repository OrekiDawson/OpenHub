# 简繁中文 GUI 本地化资源

`build_community_zh_resources.py` 先按值匹配社区词条，再按资源键应用界面语境补译，生成简体中国大陆 `values-b+zh+Hans+CN` 和繁体台湾 `values-b+zh+Hant+TW` Android 原生资源。补译表覆盖没有精确词库命中的字符串和复数项；不得把英文回退计入完成覆盖。

- 词库来源与版本见 [`来源记录.md`](../../localization/来源记录.md)。
- 简繁中文分别维护，资源包括源字符串和中文 `other` 复数项；新增源条目未补译时，`--check` 会失败。
- 译文必须保留占位符类型及编号。格式不匹配或任何 GUI 项缺译时，校验失败。
- 更新来源词库或补译表后运行 `python3 tools/localization/build_community_zh_resources.py`，CI 与本地使用 `--check` 验证生成内容及覆盖率。
- 模型补译依据源码和界面上下文生成，未经人工逐条复核；不得标为人工验证完成。
