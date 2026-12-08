#!/usr/bin/env python3
"""按英文资源精确匹配社区词条，生成简繁中文 Android 字符串资源。"""

from __future__ import annotations

import argparse
from collections import Counter
import json
import re
import sys
import xml.etree.ElementTree as ET
from pathlib import Path


ROOT = Path(__file__).resolve().parents[2]
RESOURCE_DIR = ROOT / "app/src/main/res"
ENGLISH_RESOURCE_DIR = RESOURCE_DIR / "values-en"
FORMAT_TOKEN = re.compile(r"%(?:[1-9]\d*\$)?(?:-?[1-9]\d*)?%|%n|%(?:(\d+)\$)?([-#+ 0,(]*)(\d*)(?:\.(\d+))?([sdif])")
# Android 资源中使用的 Java Formatter 转换；普通 String 不支持 %s 的 # 标志。
FORMAT_FLAGS = {"s": "-", "d": "-+ 0,(", "f": "-#+ 0,("}
LOCALES = {
    "zh-Hans-CN": (
        "values-b+zh+Hans+CN",
        "localization/community/zh-Hans.json",
        "localization/ai/zh-Hans-CN.json",
        "localization/ai/zh-Hans-plurals.json",
    ),
    "zh-Hant-TW": (
        "values-b+zh+Hant+TW",
        "localization/community/zh-Hant.json",
        "localization/ai/zh-Hant-TW.json",
        "localization/ai/zh-Hant-plurals.json",
    ),
}


def placeholder_bindings(value: str, *, strict: bool = False) -> Counter[tuple[int, str, str, str | None]]:
    """按实参位置、转换类型、宽度和精度比较，占位符可显式换序。"""
    next_implicit_position = 1
    bindings: Counter[tuple[int, str, str, str | None]] = Counter()
    cursor = 0
    while (start := value.find("%", cursor)) >= 0:
        match = FORMAT_TOKEN.match(value, start)
        if match is None:
            if strict:
                raise ValueError(f"无法解析或未转义的百分号（第 {start + 1} 个字符）")
            cursor = start + 1
            continue
        cursor = match.end()
        if match.group().endswith("%") or match.group() == "%n":
            continue
        position, flags, width, precision, kind = match.groups()
        # 百分比后的词首误匹配不算参数；合法数值占位符后直接跟单位时保留。
        after = value[match.end():match.end() + 1]
        follows_number = start > 0 and value[start - 1].isdecimal()
        if (not strict and position is None and flags == " " and not width and precision is None
            and after.isascii() and after.isalpha()
            and (" " not in FORMAT_FLAGS.get(kind, "") or follows_number)):
            continue
        if (
            kind not in FORMAT_FLAGS
            or any(flag not in FORMAT_FLAGS[kind] for flag in flags)
            or len(flags) != len(set(flags))
            or ("+" in flags and " " in flags)
            or ("-" in flags and "0" in flags)
            or (not width and ("-" in flags or "0" in flags))
            or (kind == "d" and precision is not None)
            or (position is not None and int(position) == 0)
        ):
            raise ValueError(f"不合法的 Java 格式占位符：{match.group()}")
        if position:
            argument_position = int(position)
        else:
            argument_position = next_implicit_position
            next_implicit_position += 1
        bindings[(argument_position, kind, width, precision)] += 1
    return bindings


def placeholders_match(source: str, translated: str) -> bool:
    source_bindings = placeholder_bindings(source)
    source_ascii_percent = sum(match.group().endswith("%") for match in FORMAT_TOKEN.finditer(source))
    if source_bindings or source_ascii_percent:
        # Formatter 可用 %% 或带宽度的 %2% 输出半角百分号；全角百分号也保留单位。
        return (
            placeholder_bindings(source, strict=True) == placeholder_bindings(translated, strict=True)
            and source_ascii_percent + source.count("％") == translated.count("％")
            + sum(match.group().endswith("%") for match in FORMAT_TOKEN.finditer(translated))
        )
    return source_bindings == placeholder_bindings(translated)


def emitted_resource_keys(content: bytes) -> set[tuple[str, str, str]]:
    """一次解析生成的 XML，索引实际输出的资源键及数组项。"""
    keys = set()
    for element in ET.fromstring(content):
        name = element.get("name")
        if not name:
            continue
        if element.tag == "string":
            keys.add((element.tag, name, ""))
        elif element.tag == "plurals":
            keys.update((element.tag, name, item.get("quantity", "")) for item in element.findall("item"))
        elif element.tag in ("string-array", "array"):
            keys.update((element.tag, name, str(index)) for index, _ in enumerate(element.findall("item")))
    return keys


def collect_resources() -> list[tuple[Path, str, str, str, str]]:
    result = []
    for path in sorted(ENGLISH_RESOURCE_DIR.glob("strings*.xml")):
        root = ET.parse(path).getroot()
        for element in root:
            if element.get("translatable") == "false":
                continue
            name = element.get("name", "")
            if element.tag == "string":
                result.append((path, "string", name, "", "".join(element.itertext())))
            elif element.tag == "plurals":
                # 中文复数规则只有 other；Android 按目标语言规则选择该项。
                for item in element.findall("item"):
                    if item.get("quantity") == "other":
                        result.append((path, "plurals", name, "other", "".join(item.itertext())))
            elif element.tag in ("string-array", "array"):
                for index, item in enumerate(element.findall("item")):
                    result.append((path, element.tag, name, str(index), "".join(item.itertext())))
    return result


def render(locale_dir: str, dictionary_path: Path, ai_path: Path, plural_path: Path) -> dict[Path, bytes]:
    translations = json.loads(dictionary_path.read_text(encoding="utf-8"))
    contextual = json.loads(ai_path.read_text(encoding="utf-8"))
    contextual.update(json.loads(plural_path.read_text(encoding="utf-8")))
    translated: dict[Path, list[tuple[str, str]]] = {}
    for source_path, kind, name, variant, source_value in collect_resources():
        key = name if kind == "string" else f"{kind}:{name}:{variant}"
        if key in contextual:
            value = contextual[key]
        else:
            value = translations.get(source_value)
            if value == source_value:
                value = None
        if value is None:
            continue
        try:
            bindings_match = placeholders_match(source_value, value)
        except ValueError as exc:
            raise ValueError(f"{locale_dir}/{source_path.name}:{key}：{exc}") from exc
        if not bindings_match:
            raise ValueError(f"占位符不匹配：{locale_dir}/{source_path.name}:{key}")
        translated.setdefault(source_path, []).append((kind, name, variant, value))

    outputs: dict[Path, bytes] = {}
    target_dirs = [RESOURCE_DIR / locale_dir]
    if locale_dir == "values-b+zh+Hans+CN":
        # 简体中文为 Android 默认资源；英语由 values-en 明确选择。
        target_dirs.append(RESOURCE_DIR / "values")
    for source_path, entries in translated.items():
        root = ET.Element("resources")
        for kind, name, variant, value in entries:
            if kind == "string":
                element = ET.SubElement(root, "string", {"name": name})
                element.text = value
            elif kind == "plurals":
                element = next((node for node in root.findall("plurals") if node.get("name") == name), None)
                if element is None:
                    element = ET.SubElement(root, "plurals", {"name": name})
                item = ET.SubElement(element, "item", {"quantity": variant})
                item.text = value
            else:
                element = next((node for node in root.findall(kind) if node.get("name") == name), None)
                if element is None:
                    element = ET.SubElement(root, kind, {"name": name})
                item = ET.SubElement(element, "item")
                item.text = value
        source_root = ET.parse(source_path).getroot()
        for source_element in source_root:
            if source_element.get("translatable") == "false":
                preserved = ET.fromstring(ET.tostring(source_element, encoding="unicode"))
                root.append(preserved)
        ET.indent(root, space="    ")
        body = ET.tostring(root, encoding="unicode", xml_declaration=False)
        content = ("<?xml version=\"1.0\" encoding=\"utf-8\"?>\n" + body + "\n").encode("utf-8")
        for target_dir in target_dirs:
            outputs[target_dir / source_path.name] = content
    return outputs


def resource_matches(path: Path, content: bytes) -> bool:
    return path.is_file() and path.read_bytes().replace(b"\r\n", b"\n") == content.replace(b"\r\n", b"\n")


def main() -> int:
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("--check", action="store_true", help="检查资源一致性及完整 GUI 覆盖")
    args = parser.parse_args()
    differences = []
    for locale, (directory, relative_dictionary, relative_ai, relative_plurals) in LOCALES.items():
        dictionary = ROOT / relative_dictionary
        ai_dictionary = ROOT / relative_ai
        plural_dictionary = ROOT / relative_plurals
        if not dictionary.is_file():
            parser.error(f"缺少来源词库：{relative_dictionary}")
        if not ai_dictionary.is_file():
            parser.error(f"缺少语境补译表：{relative_ai}")
        if not plural_dictionary.is_file():
            parser.error(f"缺少复数补译表：{relative_plurals}")
        source_resources = collect_resources()
        contextual = json.loads(ai_dictionary.read_text(encoding="utf-8"))
        contextual.update(json.loads(plural_dictionary.read_text(encoding="utf-8")))
        community = json.loads(dictionary.read_text(encoding="utf-8"))
        outputs = render(directory, dictionary, ai_dictionary, plural_dictionary)
        emitted_by_file = {
            path: emitted_resource_keys(content)
            for path, content in outputs.items()
        }
        translated_keys = set()
        target_dirs = [RESOURCE_DIR / directory]
        if directory == "values-b+zh+Hans+CN":
            target_dirs.append(RESOURCE_DIR / "values")
        for source_path, kind, name, variant, _ in source_resources:
            key = name if kind == "string" else f"{kind}:{name}:{variant}"
            emitted_key = (kind, name, variant)
            if all(emitted_key in emitted_by_file.get(target_dir / source_path.name, set()) for target_dir in target_dirs):
                translated_keys.add(key)
        required_keys = {
            name if kind == "string" else f"{kind}:{name}:{variant}"
            for _, kind, name, variant, _ in source_resources
        }
        missing = sorted(required_keys - translated_keys)
        if missing:
            print(f"{locale}: 缺少 {len(missing)} 项有效 GUI 翻译：{', '.join(missing[:20])}", file=sys.stderr)
            return 1
        for path, content in outputs.items():
            if args.check:
                if not resource_matches(path, content):
                    differences.append(path.relative_to(ROOT).as_posix())
            else:
                path.parent.mkdir(parents=True, exist_ok=True)
                path.write_bytes(content)
        print(f"{locale}: GUI 资源覆盖 {len(required_keys)}/{len(required_keys)}")
    if differences:
        print("资源与词库不一致：" + ", ".join(differences), file=sys.stderr)
        return 1
    return 0


if __name__ == "__main__":
    raise SystemExit(main())
