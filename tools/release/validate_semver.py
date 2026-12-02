#!/usr/bin/env python3
"""校验 SemVer 2.0.0 发行版本，并要求优先级高于所有现有发行标签。"""

from __future__ import annotations

import re
import sys
from dataclasses import dataclass


VERSION_PATTERN = re.compile(
    r"^(0|[1-9][0-9]*)\.(0|[1-9][0-9]*)\.(0|[1-9][0-9]*)"
    r"(?:-((?:0|[1-9][0-9]*|[0-9A-Za-z-]*[A-Za-z-][0-9A-Za-z-]*)"
    r"(?:\.(?:0|[1-9][0-9]*|[0-9A-Za-z-]*[A-Za-z-][0-9A-Za-z-]*))*))?"
    r"(?:\+([0-9A-Za-z-]+(?:\.[0-9A-Za-z-]+)*))?$",
    re.ASCII,
)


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
    return 0, ""


def main() -> int:
    if len(sys.argv) != 2:
        print("用法：validate_semver.py <VERSION_NAME>", file=sys.stderr)
        return 2
    status, message = check_release_version(sys.argv[1], sys.stdin.read().splitlines())
    if message:
        print(message, file=sys.stderr if status != 2 else sys.stdout)
    return status


if __name__ == "__main__":
    raise SystemExit(main())
