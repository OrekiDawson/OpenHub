#!/usr/bin/env python3
"""校验公开发行的 SemVer 和 Android 版本代码。"""

from __future__ import annotations

import re
import subprocess
import sys
from dataclasses import dataclass
from pathlib import Path


VERSION_PATTERN = re.compile(
    r"^(0|[1-9][0-9]*)\.(0|[1-9][0-9]*)\.(0|[1-9][0-9]*)"
    r"(?:-((?:0|[1-9][0-9]*|[0-9A-Za-z-]*[A-Za-z-][0-9A-Za-z-]*)"
    r"(?:\.(?:0|[1-9][0-9]*|[0-9A-Za-z-]*[A-Za-z-][0-9A-Za-z-]*))*))?"
    r"(?:\+([0-9A-Za-z-]+(?:\.[0-9A-Za-z-]+)*))?$",
    re.ASCII,
)
VERSION_CODE_PATTERN = re.compile(r"^[ \t]*VERSION_CODE[ \t]*=[ \t]*\+?([0-9]+)[ \t]*$", re.MULTILINE)


@dataclass(frozen=True)
class SemanticVersion:
    major: int
    minor: int
    patch: int
    prerelease: tuple[str, ...]


def parse_version(value: str) -> SemanticVersion:
    match = VERSION_PATTERN.fullmatch(value)
    if match is None:
        raise ValueError(f"无效的 SemVer 2.0.0 版本号：{value}")
    major, minor, patch, prerelease, _build = match.groups()
    return SemanticVersion(
        int(major),
        int(minor),
        int(patch),
        tuple(prerelease.split(".")) if prerelease else (),
    )


def compare(left: SemanticVersion, right: SemanticVersion) -> int:
    left_core = (left.major, left.minor, left.patch)
    right_core = (right.major, right.minor, right.patch)
    if left_core != right_core:
        return 1 if left_core > right_core else -1
    if not left.prerelease and not right.prerelease:
        return 0
    if not left.prerelease:
        return 1
    if not right.prerelease:
        return -1
    for left_id, right_id in zip(left.prerelease, right.prerelease):
        if left_id == right_id:
            continue
        left_numeric = left_id.isascii() and left_id.isdigit()
        right_numeric = right_id.isascii() and right_id.isdigit()
        if left_numeric and right_numeric:
            return 1 if int(left_id) > int(right_id) else -1
        if left_numeric != right_numeric:
            return -1 if left_numeric else 1
        return 1 if left_id > right_id else -1
    if len(left.prerelease) == len(right.prerelease):
        return 0
    return 1 if len(left.prerelease) > len(right.prerelease) else -1


def compare_client_versions(left: SemanticVersion, right: SemanticVersion) -> int:
    """与已发行客户端的版本比较规则一致，避免发布后客户端识别不到升级。"""
    core_order = _compare_parts(
        (str(left.major), str(left.minor), str(left.patch)),
        (str(right.major), str(right.minor), str(right.patch)),
        pad_with_zero=True,
    )
    if core_order:
        return core_order
    if not left.prerelease and not right.prerelease:
        return 0
    if not left.prerelease:
        return 1
    if not right.prerelease:
        return -1
    left_parts = re.split(r"[.-]", ".".join(left.prerelease))
    right_parts = re.split(r"[.-]", ".".join(right.prerelease))
    return _compare_parts(left_parts, right_parts, pad_with_zero=False)


def _compare_parts(left: tuple[str, ...] | list[str], right: tuple[str, ...] | list[str], *, pad_with_zero: bool) -> int:
    count = max(len(left), len(right))
    for index in range(count):
        if not pad_with_zero and (index >= len(left) or index >= len(right)):
            return (len(left) > len(right)) - (len(left) < len(right))
        left_part = left[index] if index < len(left) else "0"
        right_part = right[index] if index < len(right) else "0"
        left_number = int(left_part) if left_part.isascii() and left_part.isdigit() else None
        right_number = int(right_part) if right_part.isascii() and right_part.isdigit() else None
        if left_number is not None and right_number is not None:
            order = (left_number > right_number) - (left_number < right_number)
        elif left_number is not None:
            order = -1
        elif right_number is not None:
            order = 1
        else:
            order = (left_part > right_part) - (left_part < right_part)
        if order:
            return order
    return 0


def check_release_version(value: str, published_tags: list[str]) -> tuple[int, str]:
    """仅用已公开发行版本判定优先级；仓库中未发布的 Git 标签不参与比较。"""
    try:
        candidate = parse_version(value)
    except ValueError as error:
        return 1, str(error)

    latest = None
    for tag in published_tags:
        try:
            published = parse_version(tag.removeprefix("v"))
        except ValueError:
            continue
        if latest is None or compare(published, latest[1]) > 0:
            latest = (tag, published)

    if latest is None:
        return 0, ""
    order = compare(candidate, latest[1])
    if order < 0:
        return 1, f"发行版本低于最新已公开版本 {latest[0]}。"
    if order == 0:
        return 2, f"版本优先级已由 {latest[0]} 公开发行；不创建重复发行版。"
    if compare_client_versions(candidate, latest[1]) <= 0:
        return 1, (
            f"已安装客户端无法识别 {value} 高于上一版 {latest[0]}；"
            "请使用点分隔的预发行标识或更高的主版本、次版本或修订版本。"
        )
    return 0, ""


def read_version_code(properties: str) -> int:
    values = VERSION_CODE_PATTERN.findall(properties)
    if len(values) != 1:
        raise ValueError("gradle.properties 必须包含一个有效的 VERSION_CODE。")
    code = int(values[0])
    if not 0 < code <= 2_147_483_647:
        raise ValueError("VERSION_CODE 超出正整数版本代码范围。")
    return code


def check_android_version_code(published_tags: list[str]) -> None:
    candidate_code = read_version_code(Path("gradle.properties").read_text(encoding="utf-8"))
    for tag in published_tags:
        if not tag:
            continue
        try:
            properties = subprocess.check_output(
                ["git", "show", f"refs/tags/{tag}^{{commit}}:gradle.properties"],
                encoding="utf-8", stderr=subprocess.DEVNULL,
            )
            previous_code = read_version_code(properties)
        except (subprocess.CalledProcessError, ValueError) as error:
            raise ValueError(f"无法从已公开发行 {tag} 的 Git 标签读取 VERSION_CODE。") from error
        if candidate_code <= previous_code:
            raise ValueError(
                f"VERSION_CODE {candidate_code} 必须高于已公开发行 {tag} 的 {previous_code}。"
            )


def main() -> int:
    if len(sys.argv) != 2:
        print("用法：validate_semver.py <VERSION_NAME>", file=sys.stderr)
        return 1
    published_tags = sys.stdin.read().splitlines()
    status, message = check_release_version(sys.argv[1], published_tags)
    if status == 0:
        try:
            check_android_version_code(published_tags)
        except (OSError, ValueError) as error:
            status, message = 1, str(error)
    if message:
        print(message, file=sys.stderr if status != 2 else sys.stdout)
    return status


if __name__ == "__main__":
    raise SystemExit(main())
