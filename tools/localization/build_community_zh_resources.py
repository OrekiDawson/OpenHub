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
PLACEHOLDER = re.compile(r"%(?:(\d+)\$)?([sdif])")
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
        source_placeholders = PLACEHOLDER.findall(source_value)
        target_placeholders = PLACEHOLDER.findall(value)
        source_types = Counter(kind for _, kind in source_placeholders)
        target_types = Counter(kind for _, kind in target_placeholders)
        source_positional = Counter(source_placeholders)
        target_positional = Counter(target_placeholders)
        uses_positions = any(position for position, _ in source_placeholders)
        positions_valid = not uses_positions or source_positional == target_positional
        if source_types != target_types or not positions_valid:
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
        translated_keys = set(contextual)
        for _, kind, name, variant, source in source_resources:
            community_value = community.get(source)
            if community_value is not None and community_value != source:
                translated_keys.add(name if kind == "string" else f"{kind}:{name}:{variant}")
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
                if not path.is_file() or path.read_bytes() != content:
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
